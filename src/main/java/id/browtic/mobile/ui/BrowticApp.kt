package id.browtic.mobile.ui

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import id.browtic.mobile.agent.AgentHudMode
import id.browtic.mobile.agent.AgentOrchestrator
import id.browtic.mobile.browser.BrowserController
import id.browtic.mobile.data.AutopilotMode
import id.browtic.mobile.data.ModelConfig
import id.browtic.mobile.ui.components.AgentHudOverlay
import id.browtic.mobile.ui.components.QuizBar
import id.browtic.mobile.ui.components.QuizOptionsSheet
import id.browtic.mobile.agent.QuizOptions
import id.browtic.mobile.ui.components.AutopilotApprovalDialog
import id.browtic.mobile.ui.components.BrowserOverflowMenu
import id.browtic.mobile.ui.components.BrowserTopBar
import id.browtic.mobile.ui.components.DownloadConfirmDialog
import id.browtic.mobile.ui.screens.AddressOverlay
import id.browtic.mobile.ui.screens.AiChatScreen
import id.browtic.mobile.ui.screens.BookmarksScreen
import id.browtic.mobile.ui.screens.ClearDataScreen
import id.browtic.mobile.ui.screens.DownloadsScreen
import id.browtic.mobile.ui.screens.HistoryScreen
import id.browtic.mobile.ui.screens.HomeScreen
import id.browtic.mobile.ui.screens.SettingsPage
import id.browtic.mobile.ui.screens.SettingsScreen
import id.browtic.mobile.ui.screens.SummaryBottomSheet
import id.browtic.mobile.ui.screens.TabSwitcherScreen
import id.browtic.mobile.ui.theme.BrowticMotion
import id.browtic.mobile.ui.theme.BrowticTheme

sealed class AppOverlay {
    data object None : AppOverlay()
    data class Address(val aiMode: Boolean) : AppOverlay()
    data object Tabs : AppOverlay()
    data object Downloads : AppOverlay()
    data object History : AppOverlay()
    data object Bookmarks : AppOverlay()
    data object Results : AppOverlay()
    data object ClearData : AppOverlay()
    data class Settings(val page: SettingsPage = SettingsPage.ROOT) : AppOverlay()
}

@Composable
fun BrowticApp(
    browser: BrowserController,
    agent: AgentOrchestrator,
    onAgentPanel: () -> Unit,
    externalOverlayRequest: AppOverlay?,
    onClearOverlayRequest: () -> Unit,
    voiceText: String?,
    onConsumeVoiceText: () -> Unit,
    onVoiceClick: () -> Unit,
    onShareUrl: (String) -> Unit,
    onOpenPrivate: () -> Unit,
    onOpenNormal: () -> Unit,
    onChooseProfile: () -> Unit,
    onSetDefaultBrowser: () -> Unit,
    onOpenAutofill: () -> Unit,
    onOpenSystemNotifications: () -> Unit,
    onSecureFlagChanged: (Boolean) -> Unit,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val browserState by browser.state.collectAsState()
    val agentState by agent.state.collectAsState()
    val localModelsState by browser.localLlmEngine.state.collectAsState()
    val favicons by browser.faviconCache.icons.collectAsState()
    val downloads by browser.downloadStore.items.collectAsState()
    val pendingDownload by browser.downloadStore.pending.collectAsState()

    var overlay by remember { mutableStateOf<AppOverlay>(AppOverlay.None) }
    var menuOpen by remember { mutableStateOf(false) }
    var groupDialogOpen by remember { mutableStateOf(false) }
    var editingModel by remember { mutableStateOf<ModelConfig?>(null) }

    LaunchedEffect(externalOverlayRequest) {
        if (externalOverlayRequest != null) {
            overlay = externalOverlayRequest
            onClearOverlayRequest()
        }
    }

    val isEditingSecret = overlay == AppOverlay.Settings(SettingsPage.MODEL_EDIT) ||
        overlay == AppOverlay.Settings(SettingsPage.AGENT)
    LaunchedEffect(isEditingSecret, browser.isIncognito) {
        onSecureFlagChanged(browser.isIncognito || isEditingSecret)
    }

    val activeTab = browserState.activeTab ?: return
    val currentSession = agentState.sessions[activeTab.id]
    var showQuiz by remember(activeTab.id, activeTab.url) { mutableStateOf(false) }
    var quizSheet by remember(activeTab.id, activeTab.url) { mutableStateOf(false) }
    var quizOptions by remember(activeTab.id, activeTab.url) { mutableStateOf(QuizOptions()) }
    val provider = if (activeTab.url.startsWith("https://demo.invalid/")) "Demo lokal" else agent.quizProvider()
    var approved by remember(activeTab.id, activeTab.url, provider) { mutableStateOf(false) }
    LaunchedEffect(activeTab.id, activeTab.url, activeTab.isLoading, browserState.isIncognito, currentSession == null) {
        if (activeTab.url.isEmpty() || browserState.isIncognito || activeTab.isLoading || currentSession != null) return@LaunchedEffect
        for (wait in listOf(0L, 350L, 1100L, 2500L)) {
            kotlinx.coroutines.delay(wait)
            showQuiz = agent.hasQuestions(activeTab.id)
            if (showQuiz) break
        }
    }
    if (quizSheet && !browserState.isIncognito) {
        QuizOptionsSheet(quizOptions, provider, browserState.settings.autoFillQuiz, { quizSheet = false }) { options, start ->
            quizOptions = options
            quizSheet = false
            showQuiz = true
            if (start) {
                approved = true
                agent.startSolveQuiz(activeTab.id, options = options)
            }
        }
    }
    val snackbarHost = remember { SnackbarHostState() }

    LaunchedEffect(browserState.toastMessage) {
        val msg = browserState.toastMessage ?: return@LaunchedEffect
        snackbarHost.showSnackbar(msg)
        browser.dismissToast()
    }

    LaunchedEffect(browserState.closedTabUndo) {
        val undo = browserState.closedTabUndo ?: return@LaunchedEffect
        val res = snackbarHost.showSnackbar(
            message = "Tab ditutup · ${undo.title.take(24)}",
            actionLabel = "Urungkan"
        )
        if (res == SnackbarResult.ActionPerformed) browser.undoCloseTab()
    }

    val cycleAutopilot: () -> Unit = {
        val entries = AutopilotMode.entries
        val next = entries[(entries.indexOf(browserState.settings.autopilotMode) + 1) % entries.size]
        browser.updateSettings { it.copy(autopilotMode = next) }
        browser.showToast("Mode Autopilot: ${next.label}")
    }

    val handleBack: () -> Unit = {
        when {
            menuOpen -> menuOpen = false
            groupDialogOpen -> groupDialogOpen = false
            agentState.activeSummarySheet != null -> agent.dismissSummarySheet()
            agentState.pendingApproval != null -> agent.dismissApproval()
            overlay is AppOverlay.Settings -> {
                val ov = overlay as AppOverlay.Settings
                if (ov.page == SettingsPage.MODEL_EDIT || ov.page == SettingsPage.OFFLINE_MODELS) overlay = AppOverlay.Settings(SettingsPage.AGENT)
                else if (ov.page != SettingsPage.ROOT) overlay = AppOverlay.Settings(SettingsPage.ROOT)
                else overlay = AppOverlay.None
            }
            overlay != AppOverlay.None -> overlay = AppOverlay.None
            else -> {
                if (!browser.goBack()) onExitApp()
            }
        }
    }
    BackHandler(enabled = true, onBack = handleBack)

    BrowticTheme(
        themeMode = browserState.settings.theme,
        dynamicColor = browserState.settings.dynamicColor,
        incognito = browserState.isIncognito
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                BrowserTopBar(
                    tab = activeTab,
                    tabCount = browserState.tabs.size,
                    activeAgentCount = agentState.activeAgentCount,
                    isIncognito = browserState.isIncognito,
                    profileName = browserState.profile,
                    reduceMotion = browserState.settings.reduceMotion,
                    findActive = browserState.findInPageActive,
                    findQuery = browserState.findQuery,
                    findActiveMatch = browserState.findActiveMatch,
                    findTotalMatches = browserState.findTotalMatches,
                    onFindQueryChange = { browser.updateFindQuery(it) },
                    onFindNext = { browser.findNext(it) },
                    onCloseFind = { browser.closeFindInPage() },
                    onHomeClick = { browser.goHome() },
                    onAddressClick = { overlay = AppOverlay.Address(aiMode = false) },
                    onAiClick = onAgentPanel,
                    onNewTabClick = { browser.addTab("", select = true) },
                    onTabsClick = {
                        browser.captureAllActiveThumbnail()
                        overlay = AppOverlay.Tabs
                    },
                    onMenuClick = { menuOpen = true },
                    onProfileClick = { overlay = AppOverlay.Settings(SettingsPage.PROFILE) },
                    onSwipeTab = { delta -> browser.switchAdjacentTab(delta) },
                    overflowMenuContent = {
                        BrowserOverflowMenu(
                            expanded = menuOpen,
                            canGoBack = activeTab.canGoBack || !activeTab.isHome,
                            canGoForward = activeTab.canGoForward,
                            hasOpenPage = !activeTab.isHome,
                            isBookmarked = browserState.isCurrentBookmarked,
                            isIncognito = browserState.isIncognito,
                            adBlockEnabled = browserState.settings.adBlockEnabled,
                            blockedAdsCount = browserState.blockedAdsCount,
                            chatCount = agentState.chatMessages.size,
                            autopilotLabel = browserState.settings.autopilotMode.label,
                            onDismiss = { menuOpen = false },
                            onBack = { browser.goBack() },
                            onForward = { browser.goForward() },
                            onReload = { browser.reload() },
                            onBookmark = { browser.toggleBookmark() },
                            onShare = { onShareUrl(activeTab.url) },
                            onNewTab = { browser.addTab("", select = true) },
                            onNewPrivateTab = onOpenPrivate,
                            onGroupTab = { groupDialogOpen = true },
                            onOpenAiPrompt = onAgentPanel,
                            onSolveQuiz = { quizSheet = true },
                            onSummarize = { agent.startSummarize(activeTab.id) },
                            onOpenChat = { overlay = AppOverlay.Results },
                            onFindInPage = { browser.openFindInPage() },
                            onOpenDownloads = { overlay = AppOverlay.Downloads },
                            onOpenHistory = { overlay = AppOverlay.History },
                            onOpenBookmarks = { overlay = AppOverlay.Bookmarks },
                            onOpenClearData = { overlay = AppOverlay.ClearData },
                            onToggleAdBlock = {
                                val next = !browserState.settings.adBlockEnabled
                                browser.updateSettings { it.copy(adBlockEnabled = next) }
                                browser.showToast(if (next) "Pemblokir iklan diaktifkan" else "Pemblokir iklan dimatikan")
                            },
                            onOpenSettings = { overlay = AppOverlay.Settings(SettingsPage.ROOT) }
                        )
                    }
                )

                if (showQuiz && !browserState.isIncognito && !browserState.findInPageActive) {
                    QuizBar(quizOptions, provider, browserState.settings.autoFillQuiz, currentSession != null,
                        onStart = {
                            if (!approved && (provider.startsWith("Cloud") || provider.startsWith("Laptop"))) quizSheet = true
                            else agent.startSolveQuiz(activeTab.id, options = quizOptions)
                        },
                        onOptions = { quizSheet = true })
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { container ->
                            val raw = browser.getTabById(activeTab.id)
                            val activeWv = if (raw != null && !raw.isHome) browser.ensureWebView(raw) else null
                            // Short-circuit so recompositions during keyboard animation NEVER disturb focused WebView!
                            if (activeWv != null && container.childCount == 1 && container.getChildAt(0) === activeWv) {
                                return@AndroidView
                            }
                            for (i in container.childCount - 1 downTo 0) {
                                val child = container.getChildAt(i)
                                if (child !== activeWv) container.removeViewAt(i)
                            }
                            if (activeWv != null && activeWv.parent !== container) {
                                (activeWv.parent as? ViewGroup)?.removeView(activeWv)
                                container.addView(
                                    activeWv,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (activeTab.isHome) {
                        HomeScreen(
                            tabId = activeTab.id,
                            profile = browserState.profile,
                            engine = browserState.settings.engine,
                            autopilotMode = browserState.settings.autopilotMode,
                            isIncognito = browserState.isIncognito,
                            shortcuts = browserState.shortcuts,
                            favicons = favicons,
                            chatCount = agentState.chatMessages.size,
                            voiceText = voiceText,
                            onConsumeVoiceText = onConsumeVoiceText,
                            onNavigate = { browser.navigate(it) },
                            onPromptAi = { agent.submitPrompt(it) },
                            onVoiceClick = onVoiceClick,
                            onOpenIncognito = onOpenPrivate,
                            onOpenNormal = onOpenNormal,
                            onOpenDownloads = { overlay = AppOverlay.Downloads },
                            onOpenChat = { overlay = AppOverlay.Results },
                            onOpenTasks = onAgentPanel,
                            onTogglePinShortcut = { browser.pinOrUnpinShortcut(it) },
                            onDismissShortcut = { browser.dismissShortcut(it) },
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    }

                    AgentHudOverlay(
                        session = currentSession,
                        hudMode = agentState.hudMode,
                        reduceMotion = browserState.settings.reduceMotion,
                        onSetHudMode = { agent.setHudMode(it) },
                        onTogglePause = { agent.togglePause(activeTab.id) },
                        onSendReply = { reply -> agent.resumeWithUserReply(activeTab.id, reply) },
                        onStop = { agent.stopTab(activeTab.id) },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            AnimatedVisibility(
                visible = overlay != AppOverlay.None,
                enter = slideInVertically(BrowticMotion.expressiveSpring()) { it / 12 } + fadeIn(),
                exit = slideOutVertically { it / 14 } + fadeOut()
            ) {
                when (val ov = overlay) {
                    is AppOverlay.Address -> AddressOverlay(
                        initialUrl = activeTab.url,
                        initialTitle = activeTab.title,
                        initialAiMode = ov.aiMode,
                        hasOpenPage = !activeTab.isHome,
                        autopilotMode = browserState.settings.autopilotMode,
                        history = browserState.history,
                        favicons = favicons,
                        isIncognito = browserState.isIncognito,
                        onCycleAutopilot = cycleAutopilot,
                        onCopyUrl = { url ->
                            context.getSystemService(android.content.ClipboardManager::class.java)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("URL", url))
                            browser.showToast("Tautan disalin")
                        },
                        onShareUrl = onShareUrl,
                        onDismiss = { overlay = AppOverlay.None },
                        onNavigate = { browser.navigate(it) },
                        onPromptAi = { agent.submitPrompt(it) }
                    )
                    AppOverlay.Tabs -> TabSwitcherScreen(
                        tabs = browserState.tabs,
                        activeTabId = activeTab.id,
                        isIncognito = browserState.isIncognito,
                        reduceMotion = browserState.settings.reduceMotion,
                        onSelectTab = { id ->
                            browser.selectTab(id)
                            if (agentState.sessions.containsKey(id) && agentState.hudMode == AgentHudMode.HIDDEN) {
                                agent.setHudMode(AgentHudMode.EXPANDED)
                            }
                            overlay = AppOverlay.None
                        },
                        onCloseTab = { id -> browser.closeTab(id, onAllClosedIncognito = onExitApp) },
                        onNewTab = { browser.addTab("", select = true); overlay = AppOverlay.None },
                        onSwitchNormal = { if (browserState.isIncognito) onOpenNormal() },
                        onSwitchPrivate = { if (!browserState.isIncognito) onOpenPrivate() },
                        onDismiss = { overlay = AppOverlay.None }
                    )
                    AppOverlay.Downloads -> DownloadsScreen(
                        items = downloads,
                        onBack = { overlay = AppOverlay.None },
                        onOpen = { item ->
                            if (!browser.downloadStore.openFile(item)) browser.showToast("Tidak ada aplikasi untuk membuka file ini.")
                        },
                        onShare = { browser.downloadStore.shareFile(it) },
                        onCancel = { browser.downloadStore.cancel(it) },
                        onRetry = {
                            browser.downloadStore.retry(it)
                            browser.showToast("Mengulang unduhan…")
                        },
                        onDelete = { browser.downloadStore.delete(it, deleteFile = false) }
                    )
                    AppOverlay.History -> HistoryScreen(
                        items = browserState.history,
                        favicons = favicons,
                        onBack = { overlay = AppOverlay.None },
                        onOpenUrl = { url -> browser.navigate(url); overlay = AppOverlay.None },
                        onRemove = { browser.removeHistoryItem(it) },
                        onOpenClearData = { overlay = AppOverlay.ClearData }
                    )
                    AppOverlay.Bookmarks -> BookmarksScreen(
                        items = browserState.bookmarks,
                        favicons = favicons,
                        onBack = { overlay = AppOverlay.None },
                        onOpenUrl = { url -> browser.navigate(url); overlay = AppOverlay.None },
                        onRemove = { browser.removeBookmark(it) }
                    )
                    AppOverlay.Results -> AiChatScreen(
                        messages = agentState.chatMessages,
                        checkpoints = agentState.pendingCheckpoints,
                        detectedLanguage = agentState.detectedLanguageHint,
                        hasOpenPage = !activeTab.isHome,
                        onBack = { overlay = AppOverlay.None },
                        onSendPrompt = { agent.sendChatFollowUp(it) },
                        onSummarizeCurrent = { agent.startSummarize(activeTab.id) },
                        onSolveCurrent = { overlay = AppOverlay.None; quizSheet = true },
                        onOpenUrl = { url -> browser.addTab(url, select = true); overlay = AppOverlay.None },
                        onResumeCheckpoint = { runId -> agent.resumeCheckpoint(runId); overlay = AppOverlay.None },
                        onDismissCheckpoint = { runId -> agent.dismissCheckpoint(runId) },
                        onClearAll = { agent.clearReports() },
                        onCopied = { browser.showToast("Disalin ke clipboard") }
                    )
                    AppOverlay.ClearData -> ClearDataScreen(
                        onBack = { overlay = AppOverlay.None },
                        onConfirmClear = { h, c, ca, r ->
                            browser.clearData(h, c, ca) { if (r) agent.clearReports() }
                            overlay = AppOverlay.None
                        }
                    )
                    is AppOverlay.Settings -> SettingsScreen(
                        page = ov.page,
                        settings = browserState.settings,
                        models = browserState.models,
                        localModelsState = localModelsState,
                        editingModel = editingModel,
                        profileName = browserState.profile,
                        isIncognito = browserState.isIncognito,
                        blockedAdsCount = browserState.blockedAdsCount,
                        onNavigatePage = { overlay = AppOverlay.Settings(it) },
                        onEditModel = { m -> editingModel = m; overlay = AppOverlay.Settings(SettingsPage.MODEL_EDIT) },
                        onBack = handleBack,
                        onUpdateSettings = { browser.updateSettings(it) },
                        onSaveModel = { id, name, url, model, key -> browser.saveModel(id, name, url, model, key) },
                        onDeleteModel = { browser.deleteModel(it) },
                        onTestModel = { cfg -> browser.modelStore.testConnection(cfg) },
                        onDiscoverModels = { url, key -> browser.modelStore.discoverModels(url, key) },
                        onPairSharedHost = { uri ->
                            id.browtic.mobile.data.SharedAiClient.pair(uri).map { paired ->
                                browser.modelStore.saveModel(
                                    id = "shared-${paired.deviceId}",
                                    name = "Laptop (${paired.model.take(20)})",
                                    endpoint = paired.endpoint,
                                    modelId = paired.model,
                                    plainApiKey = paired.token,
                                    certPinSha256 = paired.certPinSha256
                                )
                                id.browtic.mobile.data.ModelCapabilitiesRegistry.record(
                                    "shared-${paired.deviceId}",
                                    id.browtic.mobile.data.ModelCapabilities(
                                        supportsVision = paired.vision,
                                        maxContextTokens = paired.maxContext,
                                        isShared = true
                                    )
                                )
                                browser.emitState()
                                "Laptop terhubung (${paired.model})"
                            }
                        },
                        onStartLocalDownload = { spec ->
                            browser.localLlmEngine.startDownload(spec) { ok, msg ->
                                browser.emitState()
                                browser.showToast(msg)
                            }
                        },
                        onCancelLocalDownload = { browser.localLlmEngine.cancelDownload() },
                        onDeleteLocalModel = { id ->
                            browser.localLlmEngine.deleteModel(id)
                            browser.emitState()
                            browser.showToast("Model offline dihapus")
                        },
                        onUseLocalForAllRoles = { virtualId ->
                            browser.updateSettings { it.copy(role0 = virtualId, role1 = virtualId, role2 = virtualId) }
                            browser.showToast("Model offline diaktifkan untuk semua tugas AI")
                            overlay = AppOverlay.Settings(SettingsPage.AGENT)
                        },
                        onImportLocalModelUri = { uri ->
                            browser.localLlmEngine.importModelFromUri(uri) { ok, msg ->
                                browser.emitState()
                                browser.showToast(msg)
                            }
                        },
                        onChooseProfile = onChooseProfile,
                        onLogoutProfile = { browser.switchProfile("") { agent.clearReports() } },
                        onSetDefaultBrowser = onSetDefaultBrowser,
                        onOpenAutofill = onOpenAutofill,
                        onOpenSystemNotifications = onOpenSystemNotifications,
                        onOpenClearData = { overlay = AppOverlay.ClearData },
                        onMeasureStorage = { browser.measureStorage() },
                        onClearWebCache = { browser.clearWebCache() },
                        onClearAiShaderCache = { browser.clearAiShaderCache() },
                        onClearFaviconCache = { browser.clearFaviconCache() },
                        onClearAllCaches = { browser.clearAllCaches() },
                        onOpenDemoQuiz = { browser.addTab("https://demo.invalid/?page=1", select = true); overlay = AppOverlay.None },
                        onOpenUrlExternal = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        onToast = { browser.showToast(it) }
                    )
                    AppOverlay.None -> Unit
                }
            }

            SnackbarHost(
                hostState = snackbarHost,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (currentSession != null) 92.dp else 14.dp, start = 14.dp, end = 14.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        }

        if (groupDialogOpen) {
            var groupInput by remember(activeTab.group) { mutableStateOf(activeTab.group) }
            AlertDialog(
                onDismissRequest = { groupDialogOpen = false },
                shape = RoundedCornerShape(26.dp),
                title = { Text("Tambahkan tab ke grup") },
                text = {
                    OutlinedTextField(
                        value = groupInput,
                        onValueChange = { groupInput = it },
                        label = { Text("Nama grup") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                dismissButton = { TextButton(onClick = { groupDialogOpen = false }) { Text("Batal") } },
                confirmButton = {
                    Button(onClick = {
                        browser.setTabGroup(activeTab.id, groupInput)
                        groupDialogOpen = false
                        browser.showToast(if (groupInput.isBlank()) "Tab dilepas dari grup" else "Grup: $groupInput")
                    }) { Text("Simpan") }
                }
            )
        }

        pendingDownload?.let { req ->
            DownloadConfirmDialog(
                pending = req,
                onDismiss = { browser.downloadStore.dismissConfirmation() },
                onConfirm = {
                    browser.downloadStore.confirmAndStart(req)
                    browser.showToast("Mengunduh ${req.fileName}…")
                }
            )
        }

        agentState.pendingApproval?.let { approval ->
            AutopilotApprovalDialog(approval = approval, onDismiss = { agent.dismissApproval() })
        }

        agentState.activeSummarySheet?.let { report ->
            SummaryBottomSheet(
                report = report,
                onDismiss = { agent.dismissSummarySheet() },
                onOpenUrl = { url -> browser.addTab(url, select = true) },
                onCopied = { browser.showToast("Ringkasan disalin") }
            )
        }
    }
}
