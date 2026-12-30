package id.browtic.mobile.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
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
import android.webkit.WebViewDatabase
import id.browtic.mobile.data.BookmarkEntry
import id.browtic.mobile.data.BrowserPrefs
import id.browtic.mobile.data.BrowserSettings
import id.browtic.mobile.data.DownloadStore
import id.browtic.mobile.data.FaviconCache
import id.browtic.mobile.data.HistoryEntry
import id.browtic.mobile.data.HomeShortcut
import id.browtic.mobile.data.ModelConfig
import id.browtic.mobile.data.ModelStore
import id.browtic.mobile.data.SavedTabSnapshot
import id.browtic.mobile.data.VisitTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.net.URI
import java.nio.charset.StandardCharsets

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

class BrowserController(
    private val appContext: Context,
    val isIncognito: Boolean
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = BrowserPrefs(appContext, isIncognito)
    val modelStore = ModelStore(prefs.store, isIncognito)
    val faviconCache = FaviconCache(appContext, scope)
    val downloadStore = DownloadStore(appContext, scope)
    private val visitTracker = VisitTracker()

    private val rawTabs = mutableListOf<BrowserTab>()
    private var nextTabId = 1
    private var activeTabId = -1
    private var profile = prefs.loadProfile()
    private var settings = prefs.loadSettings()
    private var history = prefs.loadHistory(profile).toMutableList()
    private var bookmarks = prefs.loadBookmarks(profile).toMutableList()

    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    var onFileChooser: FileChooserHandler? = null
    var onAgentForgetTab: ((Int) -> Unit)? = null
    var onPageFinishedListeners = mutableListOf<(Int, String) -> Unit>()

    private var undoDismissJob: Job? = null
    private var toastDismissJob: Job? = null

    init {
        visitTracker.loadFromJson(prefs.loadVisitsJson(profile))
        // Pre-warm starter favicons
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
    fun getAllTabs(): List<BrowserTab> = rawTabs.toList()

    fun emitState() {
        val iconMap = faviconCache.icons.value
        val uiTabs = rawTabs.map { t ->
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
                models = modelStore.listModels()
            )
        }
    }

    fun showToast(msg: String) {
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
        settings = transform(settings)
        prefs.saveSettings(settings)
        if (!isIncognito && (!settings.saveHistory || !settings.restoreTabs)) {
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
        updateSettings { s ->
            s.copy(
                role0 = if (s.role0 == id) "" else s.role0,
                role1 = if (s.role1 == id) "" else s.role1,
                role2 = if (s.role2 == id) "" else s.role2,
                backup0 = if (s.backup0 == id) "" else s.backup0,
                backup1 = if (s.backup1 == id) "" else s.backup1,
                backup2 = if (s.backup2 == id) "" else s.backup2
            )
        }
        emitState()
    }

    fun addTab(url: String = "", group: String = "", select: Boolean = true): BrowserTab {
        if (rawTabs.size >= 32) {
            showToast("Maksimal 32 tab terbuka. Tutup beberapa tab terlebih dahulu.")
            return getActiveTab()!!
        }
        // Snapshot outgoing tab thumbnail cleanly before switching
        if (select) getActiveTab()?.captureThumbnail()

        val tab = BrowserTab(id = nextTabId++, url = "", title = "Tab baru", group = group)
        rawTabs.add(tab)
        if (select) activeTabId = tab.id
        if (url.isNotBlank()) {
            loadUrlInTab(tab, normalizeInputToUrl(url))
        } else {
            emitState()
        }
        return tab
    }

    fun selectTab(tabId: Int) {
        val target = getTabById(tabId) ?: return
        if (activeTabId != tabId) {
            getActiveTab()?.captureThumbnail()
            activeTabId = tabId
        }
        if (target.webView == null && target.url.isNotEmpty()) {
            loadUrlInTab(target, target.url)
        }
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

    fun closeTab(tabId: Int, allowUndo: Boolean = true, onAllClosedIncognito: (() -> Unit)? = null) {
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
            val next = rawTabs[idx.coerceAtMost(rawTabs.lastIndex)]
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
        if (!isSafeHttpsUrl(target)) {
            showToast("Alamat URL HTTPS tidak valid.")
            return
        }
        loadUrlInTab(tab, target)
    }

    fun goHome(tabId: Int = activeTabId) {
        val tab = getTabById(tabId) ?: return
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
        emitState()
    }

    fun goBack(): Boolean {
        val tab = getActiveTab() ?: return false
        val wv = tab.webView
        return if (wv != null && wv.canGoBack()) {
            wv.goBack()
            true
        } else if (!tab.url.isEmpty()) {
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
        if (isIncognito || !settings.restoreTabs || !settings.saveHistory) return
        val snapshots = rawTabs.filter { it.url.length < 4096 }.map {
            SavedTabSnapshot(it.url, it.title, it.group, it.id == activeTabId)
        }
        prefs.saveTabs(profile, snapshots)
    }

    private fun restoreTabsIfEnabled(): Boolean {
        if (isIncognito || !settings.restoreTabs || !settings.saveHistory) return false
        val saved = prefs.loadTabs(profile)
        if (saved.isEmpty()) return false
        var selectedId = -1
        saved.forEach { snap ->
            if (snap.url.isNotEmpty() && !isSafeHttpsUrl(snap.url)) return@forEach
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
        getActiveTab()?.let { if (it.url.isNotEmpty()) loadUrlInTab(it, it.url) }
        emitState()
        return true
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureWebView(tab: BrowserTab): WebView {
        tab.webView?.let { return it }
        val wv = WebView(appContext)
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
            if (isIncognito) cacheMode = WebSettings.LOAD_NO_CACHE
            // Clean modern mobile user agent (strip "; wv" marker so sites don't degrade layouts)
            val baseUa = userAgentString ?: ""
            userAgentString = baseUa.replace("; wv", "")
        }
        applySettingsToWebView(wv)

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val target = request.url.toString()
                if (target.startsWith("http://")) {
                    view.loadUrl("https://" + target.substring(7))
                    return true
                }
                return !isSafeHttpsUrl(target)
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.url.host == "demo.invalid") {
                    val isTwo = request.url.getQueryParameter("page") == "2"
                    val html = readAsset(if (isTwo) "two.html" else "one.html")
                    return WebResourceResponse(
                        "text/html",
                        "UTF-8",
                        ByteArrayInputStream(html.toByteArray(StandardCharsets.UTF_8))
                    )
                }
                return null
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (!tab.alive || view !== tab.webView || url == null) return
                if (!isSafeHttpsUrl(url)) {
                    view.stopLoading()
                    return
                }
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
                if (isSafeHttpsUrl(url)) {
                    tab.url = url
                    tab.canGoBack = view.canGoBack()
                    tab.canGoForward = view.canGoForward()
                    emitState()
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (!tab.alive || view !== tab.webView || url == null) return
                if (!isSafeHttpsUrl(url)) return
                tab.url = url
                tab.isLoading = false
                tab.progress = 100
                tab.canGoBack = view.canGoBack()
                tab.canGoForward = view.canGoForward()
                view.title?.takeIf { it.isNotBlank() }?.let { tab.title = it.take(120) }

                if (!isIncognito && settings.saveHistory && !url.startsWith("https://demo.invalid/")) {
                    val entry = HistoryEntry(tab.title, url.take(4096), System.currentTimeMillis())
                    history.removeAll { it.url == entry.url }
                    history.add(0, entry)
                    if (history.size > 400) history.removeAt(history.lastIndex)
                    prefs.saveHistory(profile, history)

                    visitTracker.recordVisit(url, tab.title)
                    prefs.saveVisitsJson(profile, visitTracker.toJson())
                    faviconCache.getOrFetch(url)
                }

                // Capture fresh live thumbnail slightly after layout settles
                scope.launch {
                    delay(280)
                    if (tab.alive && tab.id == activeTabId) {
                        tab.captureThumbnail()
                        emitState()
                    }
                }
                emitState()
                onPageFinishedListeners.toList().forEach { it(tab.id, url) }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (tab.alive) closeTab(tab.id, allowUndo = false)
                return true
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (!tab.alive || view !== tab.webView) return
                tab.progress = newProgress
                tab.isLoading = newProgress < 100
                emitState()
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

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                return onFileChooser?.invoke(filePathCallback, fileChooserParams) ?: false
            }
        }

        wv.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
            if (!isSafeHttpsUrl(url)) {
                showToast("Format tautan unduhan tidak didukung.")
                return@setDownloadListener
            }
            downloadStore.requestConfirmation(
                url = url,
                userAgent = userAgent.orEmpty(),
                contentDisposition = contentDisposition.orEmpty(),
                mimeType = mimetype.orEmpty(),
                referer = tab.url,
                contentLength = contentLength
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
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !isIncognito && settings.thirdPartyCookies)
    }

    fun loadUrlInTab(tab: BrowserTab, url: String) {
        if (!isSafeHttpsUrl(url)) return
        tab.url = url
        tab.title = runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull() ?: url
        tab.isLoading = true
        tab.progress = 8
        val wv = ensureWebView(tab)
        wv.loadUrl(url)
        faviconCache.getOrFetch(url)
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
        if (isIncognito) {
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }
        scope.cancel()
    }

    companion object {
        fun isSafeHttpsUrl(raw: String): Boolean = try {
            val u = URI(raw)
            u.scheme == "https" && !u.host.isNullOrBlank() && u.rawUserInfo == null && !raw.contains('\\')
        } catch (_: Exception) {
            false
        }
    }
}
