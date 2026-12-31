package id.browtic.mobile.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceError
import id.browtic.mobile.agent.LoadProblem
import android.webkit.WebViewDatabase
import id.browtic.mobile.data.BookmarkEntry
import id.browtic.mobile.data.BrowserPrefs
import id.browtic.mobile.data.BrowserSettings
import id.browtic.mobile.data.DownloadStore
import id.browtic.mobile.data.FaviconCache
import id.browtic.mobile.data.HistoryEntry
import id.browtic.mobile.data.HomeShortcut
import id.browtic.mobile.data.LocalLlmEngine
import id.browtic.mobile.data.ModelConfig
import id.browtic.mobile.data.ModelStore
import id.browtic.mobile.data.SavedTabSnapshot
import id.browtic.mobile.data.VisitTracker
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

data class BrowserUiState(
    val tabs: List<BrowserTabUi> = emptyList(),
    val activeTabId: Int = -1,
    val isIncognito: Boolean = false,
    val profile: String = "",
    val settings: BrowserSettings = BrowserSettings(),
    val history: List<HistoryEntry> = emptyList(),
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val shortcuts: List<HomeShortcut> = emptyList(),
    val models: List<ModelConfig> = emptyList(),
    val blockedAdsCount: Int = 0,
    val findInPageActive: Boolean = false,
    val findQuery: String = "",
    val findActiveMatch: Int = 0,
    val findTotalMatches: Int = 0,
    val toastMessage: String? = null,
    val closedTabUndo: ClosedTabUndo? = null
) {
    val activeTab: BrowserTabUi? get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    val isCurrentBookmarked: Boolean
        get() {
            val u = activeTab?.url ?: return false
            return u.isNotEmpty() && bookmarks.any { it.url == u }
        }
}

data class StorageSummary(
    val webCacheBytes: Long = 0L,
    val aiShaderCacheBytes: Long = 0L,
    val faviconCacheBytes: Long = 0L,
    val offlineModelsBytes: Long = 0L
) {
    val totalCacheBytes: Long get() = webCacheBytes + aiShaderCacheBytes + faviconCacheBytes
    val totalBytes: Long get() = totalCacheBytes + offlineModelsBytes
}

class BrowserController(
    private val appContext: Context,
    val isIncognito: Boolean,
    private val webViewContext: Context = appContext
) {
    private val errHandler = CoroutineExceptionHandler { _, t ->
        android.util.Log.e("BrowticBrowser", "Unhandled coroutine error", t)
    }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + errHandler)
    val prefs = BrowserPrefs(appContext, isIncognito)
    val localLlmEngine = LocalLlmEngine(appContext)
    val modelStore = ModelStore(prefs.store, isIncognito, localEngine = localLlmEngine)
    val faviconCache = FaviconCache(appContext, scope)
    val downloadStore = DownloadStore(appContext, scope)
    private val visitTracker = VisitTracker()
    private val domScript by lazy { readAsset("agent_dom.js") }

    private val rawTabs = mutableListOf<BrowserTab>()
    private var nextTabId = 1
    private var activeTabId = -1
    private var profile = prefs.loadProfile()
    private var settings = prefs.loadSettings()
    private var history = prefs.loadHistory(profile).toMutableList()
    private var bookmarks = prefs.loadBookmarks(profile).toMutableList()
    private var blockedAdsCount = 0

    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    var onFileChooser: FileChooserHandler? = null
    var onAgentForgetTab: ((Int) -> Unit)? = null
    var onPageFinishedListeners = mutableListOf<(Int, String) -> Unit>()

    private var undoDismissJob: Job? = null
    private var toastDismissJob: Job? = null

    init {
        localLlmEngine.preferGpu = settings.localLlmUseGpu
        CookieManager.getInstance().setAcceptCookie(true)
        visitTracker.loadFromJson(prefs.loadVisitsJson(profile))
        visitTracker.topShortcuts(8).forEach { faviconCache.getOrFetch(it.host) }

        scope.launch {
            faviconCache.icons.collect { icons ->
                rawTabs.forEach { t ->
                    val host = VisitTracker.extractHost(t.url)
                    if (host != null && t.favicon == null) {
                        icons[host]?.let { t.favicon = it }
                    }
                }
                emitState()
            }
        }

        if (!restoreTabsIfEnabled()) {
            addTab("", select = true)
        }
    }

    fun getTabById(id: Int): BrowserTab? = rawTabs.firstOrNull { it.id == id && it.alive }
    fun getActiveTab(): BrowserTab? = getTabById(activeTabId) ?: rawTabs.firstOrNull { it.alive }

    fun emitState() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            scope.launch(Dispatchers.Main.immediate) { emitState() }
            return
        }
        val iconMap = faviconCache.icons.value
        val uiTabs = rawTabs.toList().map { t ->
            val host = VisitTracker.extractHost(t.url)
            t.toUi(faviconFallback = if (host != null) iconMap[host] else null)
        }
        _state.update {
            it.copy(
                tabs = uiTabs,
                activeTabId = activeTabId,
                isIncognito = isIncognito,
                profile = profile,
                settings = settings,
                history = history.toList(),
                bookmarks = bookmarks.toList(),
                shortcuts = visitTracker.topShortcuts(8),
                models = modelStore.listAllSelectableModels(),
                blockedAdsCount = blockedAdsCount
            )
        }
    }

    fun showToast(msg: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            scope.launch(Dispatchers.Main.immediate) { showToast(msg) }
            return
        }
        toastDismissJob?.cancel()
        _state.update { it.copy(toastMessage = msg) }
        toastDismissJob = scope.launch {
            delay(3200)
            _state.update { if (it.toastMessage == msg) it.copy(toastMessage = null) else it }
        }
    }

    fun dismissToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        val prevGpu = settings.localLlmUseGpu
        settings = transform(settings)
        prefs.saveSettings(settings)
        if (prevGpu != settings.localLlmUseGpu) {
            localLlmEngine.preferGpu = settings.localLlmUseGpu
            localLlmEngine.release()
        }
        if (!isIncognito && !settings.restoreTabs) {
            prefs.clearSavedTabs(profile)
        }
        rawTabs.forEach { applySettingsToWebView(it.webView) }
        emitState()
    }

    fun saveModel(id: String, name: String, endpoint: String, modelId: String, apiKey: String): Result<Unit> =
        runCatching {
            modelStore.saveModel(id, name, endpoint, modelId, apiKey) { firstId ->
                updateSettings { it.copy(role0 = firstId, role1 = firstId, role2 = firstId) }
            }
            emitState()
        }

    fun deleteModel(id: String) {
        modelStore.deleteModel(id)
        updateSettings { s -> s.removeModelEverywhere(id) }
        emitState()
    }

    // ---------- Storage & Cache Management ----------
    suspend fun measureStorage(): StorageSummary = withContext(Dispatchers.IO) {
        val aiDir = java.io.File(appContext.cacheDir, "litertlm_cache")
        val favDir = java.io.File(appContext.cacheDir, "favicons")
        val modelDir = java.io.File(appContext.filesDir, "offline_models")
        val generalCache = appContext.cacheDir.listFiles()
            ?.filter { it.name != "litertlm_cache" && it.name != "favicons" }
            ?.sumOf { dirSize(it) } ?: 0L
        val webViewCacheDir = java.io.File(appContext.dataDir, "app_webview/Default")
        val wvCache = listOf("Cache", "Code Cache", "GPUCache")
            .sumOf { dirSize(java.io.File(webViewCacheDir, it)) }
        StorageSummary(
            webCacheBytes = generalCache + wvCache,
            aiShaderCacheBytes = dirSize(aiDir),
            faviconCacheBytes = dirSize(favDir),
            offlineModelsBytes = dirSize(modelDir)
        )
    }

    suspend fun clearWebCache() {
        withContext(Dispatchers.Main.immediate) {
            rawTabs.firstOrNull { it.webView != null }?.webView?.clearCache(true)
        }
        withContext(Dispatchers.IO) {
            appContext.cacheDir.listFiles()
                ?.filter { it.name != "litertlm_cache" && it.name != "favicons" }
                ?.forEach { runCatching { it.deleteRecursively() } }
            val wvDef = java.io.File(appContext.dataDir, "app_webview/Default")
            listOf("Cache", "Code Cache", "GPUCache").forEach {
                runCatching { java.io.File(wvDef, it).deleteRecursively() }
            }
        }
    }

    suspend fun clearAiShaderCache() {
        localLlmEngine.release()
        withContext(Dispatchers.IO) {
            java.io.File(appContext.cacheDir, "litertlm_cache").listFiles()?.forEach {
                runCatching { it.deleteRecursively() }
            }
        }
    }

    suspend fun clearFaviconCache() {
        withContext(Dispatchers.IO) {
            java.io.File(appContext.cacheDir, "favicons").listFiles()?.forEach {
                runCatching { it.deleteRecursively() }
            }
        }
    }

    suspend fun clearAllCaches() {
        clearWebCache()
        clearAiShaderCache()
        clearFaviconCache()
    }

    private fun dirSize(f: java.io.File): Long {
        if (!f.exists()) return 0L
        if (f.isFile) return f.length()
        var sum = 0L
        f.listFiles()?.forEach { sum += dirSize(it) }
        return sum
    }

    // ---------- Find in Page (Chrome-style) ----------
    fun openFindInPage() {
        val tab = getActiveTab() ?: return
        if (tab.isHome) return
        _state.update { it.copy(findInPageActive = true) }
        if (_state.value.findQuery.isNotEmpty()) {
            tab.webView?.findAllAsync(_state.value.findQuery)
        }
    }

    fun updateFindQuery(query: String) {
        _state.update { it.copy(findQuery = query, findActiveMatch = 0, findTotalMatches = 0) }
        val wv = getActiveTab()?.webView ?: return
        if (query.isEmpty()) wv.clearMatches()
        else wv.findAllAsync(query)
    }

    fun findNext(forward: Boolean) {
        getActiveTab()?.webView?.findNext(forward)
    }

    fun closeFindInPage() {
        getActiveTab()?.webView?.clearMatches()
        _state.update { it.copy(findInPageActive = false, findQuery = "", findActiveMatch = 0, findTotalMatches = 0) }
    }

    // ---------- Tab Operations ----------
    fun addTab(url: String = "", group: String = "", select: Boolean = true, parentTabId: Int? = null): BrowserTab {
        if (rawTabs.size >= 32) {
            showToast("Maksimal 32 tab terbuka. Tutup beberapa tab terlebih dahulu.")
            return getActiveTab()!!
        }
        if (select) {
            getActiveTab()?.captureThumbnail()
            if (_state.value.findInPageActive) closeFindInPage()
        }
        val tab = BrowserTab(id = nextTabId++, url = "", title = "Tab baru", group = group, parentTabId = parentTabId)
        rawTabs.add(tab)
        if (select) activeTabId = tab.id
        if (url.isNotBlank()) {
            loadUrlInTab(tab, normalizeInputToUrl(url))
        } else {
            persistTabs()
            emitState()
        }
        return tab
    }

    fun selectTab(tabId: Int) {
        val target = getTabById(tabId) ?: return
        if (activeTabId != tabId) {
            getActiveTab()?.captureThumbnail()
            if (_state.value.findInPageActive) closeFindInPage()
            activeTabId = tabId
        }
        if (target.webView == null && target.url.isNotEmpty()) {
            loadUrlInTab(target, target.url)
        }
        persistTabs()
        emitState()
    }

    fun switchAdjacentTab(delta: Int): Boolean {
        if (rawTabs.size <= 1) return false
        val idx = rawTabs.indexOfFirst { it.id == activeTabId }
        if (idx < 0) return false
        val nextIdx = (idx + delta).coerceIn(0, rawTabs.lastIndex)
        if (nextIdx == idx) return false
        selectTab(rawTabs[nextIdx].id)
        return true
    }

    fun captureAllActiveThumbnail() {
        getActiveTab()?.captureThumbnail()
        emitState()
    }

    fun closeTab(
        tabId: Int,
        allowUndo: Boolean = true,
        returnToTabId: Int? = null,
        onAllClosedIncognito: (() -> Unit)? = null
    ) {
        val idx = rawTabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return
        val tab = rawTabs[idx]
        onAgentForgetTab?.invoke(tabId)

        val undo = if (allowUndo && tab.url.isNotEmpty()) {
            ClosedTabUndo(tab.url, tab.title, tab.group, idx)
        } else null

        rawTabs.removeAt(idx)
        destroyTabWebView(tab)

        if (rawTabs.isEmpty()) {
            if (isIncognito) {
                onAllClosedIncognito?.invoke()
                return
            }
            addTab("", select = true)
        } else if (activeTabId == tabId) {
            val next = (returnToTabId?.let { pid -> rawTabs.firstOrNull { it.id == pid && it.alive } })
                ?: rawTabs[idx.coerceAtMost(rawTabs.lastIndex)]
            activeTabId = next.id
            if (next.webView == null && next.url.isNotEmpty()) {
                loadUrlInTab(next, next.url)
            }
        }

        if (undo != null) {
            undoDismissJob?.cancel()
            _state.update { it.copy(closedTabUndo = undo) }
            undoDismissJob = scope.launch {
                delay(5000)
                _state.update { if (it.closedTabUndo == undo) it.copy(closedTabUndo = null) else it }
            }
        }
        persistTabs()
        emitState()
    }

    fun undoCloseTab() {
        val undo = _state.value.closedTabUndo ?: return
        undoDismissJob?.cancel()
        _state.update { it.copy(closedTabUndo = null) }
        val tab = addTab(undo.url, group = undo.group, select = true)
        tab.title = undo.title
        emitState()
    }

    fun setTabGroup(tabId: Int, group: String) {
        val tab = getTabById(tabId) ?: return
        tab.group = group.trim().take(48)
        emitState()
    }

    fun updateTabAgentBadge(tabId: Int, badge: TabAgentBadge) {
        val tab = getTabById(tabId) ?: return
        tab.agentBadge = badge
        emitState()
    }

    fun navigate(input: String, tabId: Int = activeTabId) {
        val tab = getTabById(tabId) ?: return
        val target = normalizeInputToUrl(input)
        if (!isSafeWebUrl(target)) {
            showToast("Alamat URL tidak valid.")
            return
        }
        loadUrlInTab(tab, target)
    }

    fun goHome(tabId: Int = activeTabId) {
        val tab = getTabById(tabId) ?: return
        if (_state.value.findInPageActive) closeFindInPage()
        onAgentForgetTab?.invoke(tabId)
        destroyTabWebView(tab)
        tab.alive = true
        tab.url = ""
        tab.title = "Tab baru"
        tab.progress = 100
        tab.isLoading = false
        tab.canGoBack = false
        tab.canGoForward = false
        tab.favicon = null
        tab.thumbnail = null
        tab.parentTabId = null
        persistTabs()
        emitState()
    }

    fun goBack(): Boolean {
        if (_state.value.findInPageActive) {
            closeFindInPage()
            return true
        }
        val tab = getActiveTab() ?: return false
        val wv = tab.webView
        if (wv != null && wv.canGoBack()) {
            val bf = wv.copyBackForwardList()
            val curIdx = bf.currentIndex
            val curClean = bf.getItemAtIndex(curIdx)?.url.orEmpty()
                .removePrefix("https://").removePrefix("http://").trimEnd('/')
            var steps = -1
            while (curIdx + steps >= 0) {
                val itemUrl = bf.getItemAtIndex(curIdx + steps)?.url.orEmpty()
                val itemClean = itemUrl.removePrefix("https://").removePrefix("http://").trimEnd('/')
                val isSkippable = itemUrl.isBlank() ||
                    itemUrl.startsWith("about:blank") ||
                    (itemClean.isNotEmpty() && itemClean == curClean)
                if (!isSkippable) break
                steps--
            }
            if (curIdx + steps >= 0 && wv.canGoBackOrForward(steps)) {
                wv.goBackOrForward(steps)
                tab.canGoBack = wv.canGoBack()
                tab.canGoForward = wv.canGoForward()
                emitState()
                return true
            }
        }
        val parentId = tab.parentTabId
        if (parentId != null && rawTabs.any { it.id == parentId && it.alive }) {
            closeTab(tab.id, allowUndo = false, returnToTabId = parentId)
            return true
        }
        return if (tab.url.isNotEmpty()) {
            goHome(tab.id)
            true
        } else if (rawTabs.size > 1) {
            closeTab(tab.id, allowUndo = false)
            true
        } else {
            false
        }
    }

    fun goForward() {
        getActiveTab()?.webView?.takeIf { it.canGoForward() }?.goForward()
    }

    fun reload() {
        val tab = getActiveTab() ?: return
        if (tab.webView != null) tab.webView?.reload()
        else if (tab.url.isNotEmpty()) loadUrlInTab(tab, tab.url)
    }

    fun toggleBookmark() {
        if (isIncognito) {
            showToast("Bookmark tidak tersedia di tab samaran.")
            return
        }
        val tab = getActiveTab() ?: return
        if (tab.url.isEmpty()) return
        val existingIdx = bookmarks.indexOfFirst { it.url == tab.url }
        if (existingIdx >= 0) {
            bookmarks.removeAt(existingIdx)
            showToast("Bookmark dihapus")
        } else {
            bookmarks.add(0, BookmarkEntry(tab.title.ifBlank { tab.url }, tab.url))
            if (bookmarks.size > 300) bookmarks.removeAt(bookmarks.lastIndex)
            showToast("Bookmark tersimpan")
        }
        prefs.saveBookmarks(profile, bookmarks)
        emitState()
    }

    fun removeBookmark(url: String) {
        bookmarks.removeAll { it.url == url }
        prefs.saveBookmarks(profile, bookmarks)
        emitState()
    }

    fun removeHistoryItem(url: String) {
        history.removeAll { it.url == url }
        prefs.saveHistory(profile, history)
        emitState()
    }

    fun pinOrUnpinShortcut(host: String) {
        visitTracker.togglePin(host)
        prefs.saveVisitsJson(profile, visitTracker.toJson())
        emitState()
    }

    fun dismissShortcut(host: String) {
        visitTracker.dismiss(host)
        prefs.saveVisitsJson(profile, visitTracker.toJson())
        emitState()
    }

    fun clearData(clearHistory: Boolean, clearCookies: Boolean, clearCache: Boolean, onClearReports: () -> Unit) {
        if (clearHistory) {
            history.clear()
            visitTracker.clearAll()
            prefs.saveHistory(profile, history)
            prefs.saveVisitsJson(profile, visitTracker.toJson())
            prefs.clearSavedTabs(profile)
            updateSettings { it.copy(restoreTabs = false) }
            rawTabs.forEach { it.webView?.clearHistory() }
        }
        if (clearCache) {
            rawTabs.firstOrNull { it.webView != null }?.webView?.clearCache(true)
        }
        if (clearCookies) {
            rawTabs.forEach {
                onAgentForgetTab?.invoke(it.id)
                destroyTabWebView(it)
            }
            rawTabs.clear()
            CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush() }
            WebStorage.getInstance().deleteAllData()
            WebViewDatabase.getInstance(appContext).clearHttpAuthUsernamePassword()
            addTab("", select = true)
        }
        onClearReports()
        emitState()
        showToast("Data penjelajahan dihapus.")
    }

    fun switchProfile(newName: String, onClearReports: () -> Unit) {
        if (isIncognito || newName == profile) return
        onClearReports()
        rawTabs.forEach { destroyTabWebView(it) }
        rawTabs.clear()
        profile = newName
        prefs.saveProfile(newName)
        history = prefs.loadHistory(profile).toMutableList()
        bookmarks = prefs.loadBookmarks(profile).toMutableList()
        visitTracker.loadFromJson(prefs.loadVisitsJson(profile))
        addTab("", select = true)
        showToast(if (newName.isEmpty()) "Profil dilepas" else "Profil: $newName")
    }

    fun persistTabs() {
        if (isIncognito || !settings.restoreTabs) return
        runCatching {
            val snapshots = rawTabs.toList().filter { it.url.length < 4096 }.map {
                SavedTabSnapshot(it.url, it.title, it.group, it.id == activeTabId)
            }
            prefs.saveTabs(profile, snapshots)
        }
    }

    private fun restoreTabsIfEnabled(): Boolean {
        if (isIncognito || !settings.restoreTabs) return false
        val saved = prefs.loadTabs(profile)
        if (saved.isEmpty()) return false
        var selectedId = -1
        saved.forEach { snap ->
            if (snap.url.isNotEmpty() && !isSafeWebUrl(snap.url)) return@forEach
            val tab = BrowserTab(
                id = nextTabId++,
                url = snap.url,
                title = snap.title.ifBlank { "Tab baru" },
                group = snap.group
            )
            rawTabs.add(tab)
            if (snap.active) selectedId = tab.id
        }
        if (rawTabs.isEmpty()) return false
        activeTabId = if (selectedId > 0) selectedId else rawTabs.first().id
        emitState()
        // Defer WebView creation until after initial Compose frame so startup stays instant & non-blocking
        getActiveTab()?.let { active ->
            if (active.url.isNotEmpty()) {
                scope.launch {
                    runCatching {
                        if (active.alive && active.url.isNotEmpty() && active.webView == null) {
                            loadUrlInTab(active, active.url)
                        }
                    }
                }
            }
        }
        return true
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureWebView(tab: BrowserTab): WebView {
        tab.webView?.let { return it }
        // Use Activity Context (WindowToken) so Android 14–17 IME/keyboard NEVER auto-dismisses on Google AI Overview!
        val wv = WebView(webViewContext)
        wv.isFocusable = true
        wv.isFocusableInTouchMode = true
        wv.settings.apply {
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)
            if (isIncognito) cacheMode = WebSettings.LOAD_NO_CACHE
            // Clean Chrome-compatible mobile User-Agent so Google Forms, OAuth & modern apps work 100%
            val rawUa = userAgentString ?: ""
            userAgentString = rawUa
                .replace("; wv", "")
                .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
                .trim()
        }
        applySettingsToWebView(wv)

        wv.setFindListener { activeOrdinal, numberOfMatches, _ ->
            _state.update {
                it.copy(
                    findActiveMatch = if (numberOfMatches > 0) activeOrdinal + 1 else 0,
                    findTotalMatches = numberOfMatches
                )
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val target = request.url.toString()
                if (request.isForMainFrame && !request.hasGesture() && tab.navigationAllowed?.invoke(target) == false) {
                    // An old redirect must not mark a newly corrected page as failed.
                    if (tab.navigationAllowed?.invoke(tab.url) == false) tab.loadProblem = LoadProblem.MANUAL
                    return true
                }
                if (target.startsWith("about:") || target.startsWith("data:") || target.startsWith("blob:")) return false

                // Handle Android intent:// links gracefully via fallback URL
                if (target.startsWith("intent://")) {
                    val fallback = runCatching {
                        Intent.parseUri(target, Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url")
                    }.getOrNull()
                    if (!fallback.isNullOrBlank() && isSafeWebUrl(fallback)) {
                        if (!(settings.adBlockEnabled && AdBlocker.isAdOrTrackerUrl(fallback, tab.url))) {
                            view.loadUrl(fallback)
                        }
                    }
                    return true
                }

                // Brave-style ad / popunder redirect shield on main frame
                if (request.isForMainFrame && settings.adBlockEnabled && tab.url.isNotEmpty()) {
                    if (AdBlocker.isAdOrTrackerUrl(target, tab.url)) {
                        blockedAdsCount++
                        emitState()
                        return true
                    }
                }

                if (target.startsWith("http://")) {
                    if (!request.isForMainFrame) return false
                    view.loadUrl("https://" + target.substring(7))
                    return true
                }

                return !isSafeWebUrl(target)
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val reqUrl = request.url.toString()
                if (request.url.host == "demo.invalid") {
                    val isTwo = request.url.getQueryParameter("page") == "2"
                    val html = readAsset(if (isTwo) "two.html" else "one.html")
                    return WebResourceResponse(
                        "text/html",
                        "UTF-8",
                        ByteArrayInputStream(html.toByteArray(StandardCharsets.UTF_8))
                    )
                }
                if (settings.adBlockEnabled && !request.isForMainFrame) {
                    if (AdBlocker.isAdOrTrackerUrl(reqUrl, tab.url)) {
                        blockedAdsCount++
                        return AdBlocker.emptyBlockedResponse()
                    }
                }
                return null
            }

            private fun mainRequest(view: WebView, req: WebResourceRequest): Boolean =
                req.isForMainFrame && tab.alive && view === tab.webView &&
                    req.url.toString().substringBefore('#').trimEnd('/') == tab.url.substringBefore('#').trimEnd('/')

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (!mainRequest(view, request)) return
                tab.loadProblem = when (error.errorCode) {
                    ERROR_HOST_LOOKUP, ERROR_CONNECT, ERROR_TIMEOUT, ERROR_IO, ERROR_REDIRECT_LOOP -> LoadProblem.UNREACHABLE
                    else -> LoadProblem.MANUAL
                }
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (mainRequest(view, request)) {
                    tab.loadProblem = LoadProblem.http(response.statusCode, request.url.path.orEmpty())
                }
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: android.webkit.SslErrorHandler,
                error: android.net.http.SslError
            ) {
                handler.cancel()
                if (tab.alive && view === tab.webView) {
                    tab.loadProblem = LoadProblem.TLS
                    tab.isLoading = false
                    emitState()
                }
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (!tab.alive || view !== tab.webView || url == null) return
                if (url.startsWith("about:") || url.startsWith("data:")) return
                if (!isSafeWebUrl(url) || tab.navigationAllowed?.invoke(url) == false) return
                tab.navigationEpoch++
                tab.loadProblem = null
                tab.url = url
                tab.isLoading = true
                tab.progress = 12
                tab.canGoBack = view.canGoBack()
                tab.canGoForward = view.canGoForward()
                faviconCache.getOrFetch(url)?.let { tab.favicon = it }
                if (favicon != null) {
                    tab.favicon = favicon
                    faviconCache.storeFromWebView(url, favicon)
                }
                emitState()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                if (!tab.alive || view !== tab.webView || url == null) return
                if (isSafeWebUrl(url) && tab.navigationAllowed?.invoke(url) != false) {
                    tab.url = url
                    tab.canGoBack = view.canGoBack()
                    tab.canGoForward = view.canGoForward()
                    emitState()
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (!tab.alive || view !== tab.webView || url == null) return
                if (url.startsWith("about:") || url.startsWith("data:")) return
                if (tab.navigationAllowed?.invoke(url) == false) return
                if (tab.navigationAllowed != null && view.url != null && view.url != url && tab.url != url) return
                tab.url = url
                tab.isLoading = false
                tab.progress = 100
                tab.canGoBack = view.canGoBack()
                tab.canGoForward = view.canGoForward()
                view.title?.takeIf { it.isNotBlank() }?.let { tab.title = it.take(120) }

                if (!isIncognito && settings.saveHistory && !tab.suppressHistory &&
                    !url.startsWith("https://demo.invalid/") &&
                    !url.contains("html.duckduckgo.com/html/", ignoreCase = true)
                ) {
                    val entry = HistoryEntry(tab.title, url.take(4096), System.currentTimeMillis())
                    history.removeAll { it.url == entry.url }
                    history.add(0, entry)
                    if (history.size > 400) history.removeAt(history.lastIndex)
                    prefs.saveHistory(profile, history)

                    visitTracker.recordVisit(url, tab.title)
                    prefs.saveVisitsJson(profile, visitTracker.toJson())
                    faviconCache.getOrFetch(url)
                }
                persistTabs()

                // Brave-style cosmetic ad & sticky overlay cleaner right after load
                if (settings.adBlockEnabled && !url.startsWith("https://demo.invalid/")) {
                    view.evaluateJavascript("($domScript)('clean_ads', {})", null)
                }

                // Refresh live tab thumbnail silently (do NOT emitState here so focused inputs never recompose)
                scope.launch {
                    delay(260)
                    if (tab.alive && tab.id == activeTabId) {
                        tab.captureThumbnail()
                    }
                }
                emitState()
                onPageFinishedListeners.toList().forEach { it(tab.id, url) }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                // Keep the tab & its URL alive — only recycle the crashed WebView!
                val savedUrl = tab.url
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                runCatching { view.destroy() }
                if (tab.webView === view) tab.webView = null
                tab.alive = true
                tab.isLoading = false
                if (savedUrl.isNotEmpty() && tab.id == activeTabId) {
                    scope.launch {
                        delay(200)
                        if (tab.alive && tab.webView == null && tab.url == savedUrl) {
                            loadUrlInTab(tab, savedUrl)
                        }
                    }
                    showToast("Tab dipulihkan setelah halaman berhenti.")
                }
                persistTabs()
                emitState()
                return true
            }
        }

        var lastEmittedProgress = -1
        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (!tab.alive || view !== tab.webView) return
                tab.progress = newProgress
                tab.isLoading = newProgress < 100
                // Throttle Compose recompositions during page load to keep keyboard/IME rock solid.
                if (newProgress == 100 || newProgress <= 15 || kotlin.math.abs(newProgress - lastEmittedProgress) >= 10) {
                    lastEmittedProgress = newProgress
                    emitState()
                }
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!tab.alive || view !== tab.webView || title.isNullOrBlank()) return
                tab.title = title.take(120)
                emitState()
            }

            override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
                if (!tab.alive || view !== tab.webView || icon == null) return
                tab.favicon = icon
                faviconCache.storeFromWebView(tab.url, icon)
                emitState()
            }

            // Brave-style popup / fake-close tab-hijack shield!
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (resultMsg == null) return false
                // Block unsolicited non-user-gesture popups immediately!
                if (settings.adBlockEnabled && !isUserGesture) {
                    blockedAdsCount++
                    emitState()
                    return false
                }
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                val probe = WebView(appContext)
                val handled = AtomicBoolean(false)
                val safeDestroy: (WebView) -> Unit = { v ->
                    // NEVER destroy a WebView synchronously inside its own WebViewClient callback!
                    v.post { runCatching { v.stopLoading(); v.destroy() } }
                }
                probe.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                        if (!handled.compareAndSet(false, true)) return true
                        val target = req.url.toString()
                        if (settings.adBlockEnabled && AdBlocker.isSuspiciousPopupUrl(target, tab.url)) {
                            blockedAdsCount++
                            showToast("Popup iklan diblokir ($blockedAdsCount)")
                            emitState()
                        } else if (isSafeWebUrl(target)) {
                            addTab(target, select = true, parentTabId = tab.id)
                        }
                        safeDestroy(v)
                        return true
                    }

                    override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                        if (!handled.compareAndSet(false, true)) return
                        val target = url.orEmpty()
                        if (settings.adBlockEnabled && AdBlocker.isSuspiciousPopupUrl(target, tab.url)) {
                            blockedAdsCount++
                            showToast("Popup iklan diblokir ($blockedAdsCount)")
                            emitState()
                        } else if (isSafeWebUrl(target)) {
                            addTab(target, select = true, parentTabId = tab.id)
                        }
                        safeDestroy(v)
                    }
                }
                transport.webView = probe
                resultMsg.sendToTarget()
                return true
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                return onFileChooser?.invoke(filePathCallback, fileChooserParams) ?: false
            }
        }

        wv.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
            if (!isSafeWebUrl(url)) {
                showToast("Format tautan unduhan tidak didukung.")
                return@setDownloadListener
            }
            downloadStore.requestOrStartDownload(
                url = url,
                userAgent = userAgent.orEmpty(),
                contentDisposition = contentDisposition.orEmpty(),
                mimeType = mimetype.orEmpty(),
                referer = tab.url,
                contentLength = contentLength,
                confirmBeforeDownload = settings.confirmBeforeDownload,
                onStartedImmediately = { name ->
                    showToast("Mengunduh $name…")
                }
            )
        }

        tab.webView = wv
        return wv
    }

    private fun applySettingsToWebView(wv: WebView?) {
        wv ?: return
        wv.settings.javaScriptEnabled = settings.javaScriptEnabled
        wv.settings.safeBrowsingEnabled = settings.safeBrowsing
        wv.settings.textZoom = settings.textZoom
        wv.importantForAutofill = if (!isIncognito && settings.systemAutofill) {
            View.IMPORTANT_FOR_AUTOFILL_AUTO
        } else {
            View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !isIncognito && settings.thirdPartyCookies)
    }

    fun loadUrlInTab(tab: BrowserTab, url: String) {
        if (!isSafeWebUrl(url)) return
        tab.loadProblem = null
        tab.navigationEpoch++
        tab.url = url
        tab.title = runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull() ?: url
        tab.isLoading = true
        tab.progress = 8
        val wv = ensureWebView(tab)
        wv.loadUrl(url)
        faviconCache.getOrFetch(url)
        persistTabs()
        emitState()
    }

    private fun destroyTabWebView(tab: BrowserTab) {
        tab.alive = false
        tab.webView?.let { wv ->
            (wv.parent as? android.view.ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
        tab.webView = null
    }

    fun readAsset(name: String): String = runCatching {
        appContext.assets.open(name).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }.getOrDefault("")

    fun normalizeInputToUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true)) return "https://" + trimmed.substring(7)
        if (trimmed.startsWith("https://", ignoreCase = true)) return trimmed
        val looksLikeHost = !trimmed.contains(' ') && trimmed.contains('.') && !trimmed.startsWith(".")
        return if (looksLikeHost) "https://$trimmed" else settings.buildSearchUrl(trimmed)
    }

    fun destroy() {
        rawTabs.forEach { destroyTabWebView(it) }
        rawTabs.clear()
        localLlmEngine.release()
        if (isIncognito) {
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }
        scope.cancel()
    }

    companion object {
        // Uses permissive android.net.Uri so Google Forms / OAuth / complex query strings ALWAYS work!
        fun isSafeWebUrl(raw: String): Boolean = runCatching {
            val u = Uri.parse(raw.trim())
            val scheme = u.scheme?.lowercase()
            (scheme == "https" || scheme == "http") && !u.host.isNullOrBlank()
        }.getOrDefault(false)
    }
}
