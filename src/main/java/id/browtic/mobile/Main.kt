package id.browtic.mobile

import android.accounts.AccountManager
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import id.browtic.mobile.agent.AgentOrchestrator
import id.browtic.mobile.agent.AgentTaskKind
import id.browtic.mobile.agent.Domains
import id.browtic.mobile.agent.QuizOptions
import id.browtic.mobile.browser.BrowserController
import id.browtic.mobile.ui.AppOverlay
import id.browtic.mobile.ui.BrowticApp
import id.browtic.mobile.ui.flutter.BrowserEngineHost
import id.browtic.mobile.ui.screens.SettingsPage

open class Main : ComponentActivity() {
    private lateinit var browser: BrowserController
    private lateinit var agent: AgentOrchestrator
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null

    private val externalOverlayRequest = mutableStateOf<AppOverlay?>(null)
    private val voiceTextState = mutableStateOf<String?>(null)

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            matches?.firstOrNull()?.let { voiceTextState.value = it }
        }
    }

    private val accountLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val name = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (name != null) browser.switchProfile(name) { agent.clearReports() }
        }
    }

    private val fileChooserLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uris = if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            res.data?.data?.let { arrayOf(it) }
                ?: res.data?.clipData?.let { cd -> Array(cd.itemCount) { cd.getItemAt(it).uri } }
        } else null
        fileChooserCallback?.onReceiveValue(uris)
        fileChooserCallback = null
    }

    private val defaultBrowserLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                browser.showToast("Browtic sekarang menjadi browser default.")
            }
        }
    }

    private val agentPanel = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data ?: return@registerForActivityResult
        if (result.resultCode != Activity.RESULT_OK || browser.isIncognito) return@registerForActivityResult
        val tab = browser.getTabById(data.getIntExtra("tab", -1)) ?: return@registerForActivityResult
        val kind = data.getStringExtra("kind")
        if (tab.id != browser.state.value.activeTabId ||
            (kind != "correct" && tab.navigationEpoch != data.getLongExtra("epoch", -1))) {
            browser.showToast("Halaman berubah. Buka panel lagi.")
            return@registerForActivityResult
        }
        val goal = data.getStringExtra("goal").orEmpty()
        when (kind) {
            "quiz" -> agent.startSolveQuiz(tab.id, options = QuizOptions(
                allPages = data.getStringExtra("all") == "true",
                limit = data.getStringExtra("limit")?.toIntOrNull(),
                write = data.getStringExtra("write") != "false"
            ))
            "correct" -> if (agent.state.value.sessions[tab.id]?.kind == AgentTaskKind.AUTOPILOT) {
                agent.resumeWithUserReply(tab.id, goal)
            } else browser.showToast("Tugas sebelumnya sudah berakhir.")
            "navigate" -> agent.submitPrompt(goal, tab.id, data.getStringExtra("backup"), navigationOnly = true)
        }
    }

    private fun openAgentPanel() {
        if (browser.isIncognito) return
        val tab = browser.getActiveTab() ?: return
        val session = agent.state.value.sessions[tab.id]
        if (session != null && session.kind != AgentTaskKind.AUTOPILOT) {
            browser.showToast("Selesaikan tugas di tab ini dahulu.")
            return
        }
        agentPanel.launch(Intent(this, AgentActivity::class.java)
            .putExtra("tab", tab.id).putExtra("epoch", tab.navigationEpoch)
            .putExtra("host", Domains.host(tab.url))
            .putExtra("autoFill", browser.state.value.settings.autoFillQuiz.toString())
            .putExtra("provider", if (tab.url.startsWith("https://demo.invalid/")) "Demo lokal" else agent.quizProvider())
            .putExtra("running", (session != null).toString()))
    }

    private val stabilityHandler = Handler(Looper.getMainLooper())
    private val clearCrashCounter = Runnable {
        getSharedPreferences("stability", MODE_PRIVATE).edit().putInt("quick_crash_count", 0).apply()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val isIncognito = this is Private
        if (isIncognito) Private.initStorage()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (!isIncognito) {
            val sp = getSharedPreferences("stability", MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastLaunch = sp.getLong("last_launch_ts", 0L)
            var count = sp.getInt("quick_crash_count", 0)
            count = if (lastLaunch > 0L && now - lastLaunch < 8_000L) count + 1 else 0
            if (count >= 2) {
                // Recover automatically from any rapid crash loop (bad saved tab or GPU driver)
                val settingsSp = getSharedPreferences("settings", MODE_PRIVATE)
                val profile = settingsSp.getString("profile", "") ?: ""
                val prefsJson = runCatching { org.json.JSONObject(settingsSp.getString("prefs", "{}") ?: "{}") }.getOrNull()
                prefsJson?.put("localLlmUseGpu", false)
                settingsSp.edit()
                    .remove("local:$profile:tabs")
                    .apply { if (prefsJson != null) putString("prefs", prefsJson.toString()) }
                    .apply()
                count = 0
            }
            sp.edit().putLong("last_launch_ts", now).putInt("quick_crash_count", count).apply()
            stabilityHandler.postDelayed(clearCrashCounter, 10_000L)
        }

        browser = BrowserController(applicationContext, isIncognito, webViewContext = this)
        agent = AgentOrchestrator(
            context = applicationContext,
            browser = browser,
            onRequestOpenSettingsAgent = { externalOverlayRequest.value = AppOverlay.Settings(SettingsPage.AGENT) },
            onRequestOpenResults = { externalOverlayRequest.value = AppOverlay.Results }
        )

        browser.onFileChooser = { callback, params ->
            fileChooserCallback?.onReceiveValue(null)
            fileChooserCallback = callback
            runCatching {
                fileChooserLauncher.launch(params.createIntent())
                true
            }.getOrDefault(false)
        }

        if (isIncognito) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }

        handleIncomingIntent(intent, isInitial = true)

        setContent {
            BrowticApp(
                browser = browser,
                agent = agent,
                onAgentPanel = ::openAgentPanel,
                externalOverlayRequest = externalOverlayRequest.value,
                onClearOverlayRequest = { externalOverlayRequest.value = null },
                voiceText = voiceTextState.value,
                onConsumeVoiceText = { voiceTextState.value = null },
                onVoiceClick = {
                    runCatching {
                        voiceLauncher.launch(
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        )
                    }.onFailure { browser.showToast("Penelusuran suara tidak tersedia di perangkat ini.") }
                },
                onShareUrl = { url ->
                    if (url.isNotBlank()) {
                        startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url),
                                "Bagikan tautan"
                            )
                        )
                    }
                },
                onOpenPrivate = {
                    if (isIncognito) browser.addTab("", select = true)
                    else startActivity(Intent(this, Private::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
                onOpenNormal = {
                    if (isIncognito) startActivity(Intent(this, Main::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
                onChooseProfile = {
                    if (!isIncognito) {
                        runCatching {
                            accountLauncher.launch(
                                AccountManager.newChooseAccountIntent(
                                    null, null, arrayOf("com.google"), "Pilih profil lokal Browtic", null, null, null
                                )
                            )
                        }
                    }
                },
                onSetDefaultBrowser = {
                    if (Build.VERSION.SDK_INT >= 29) {
                        val rm = getSystemService(RoleManager::class.java)
                        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER) && !rm.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                            runCatching {
                                defaultBrowserLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                            }.onFailure {
                                runCatching { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                            }
                        } else {
                            // Already default (or role unavailable): open Android Default Apps so user can switch browser freely
                            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                                .onFailure { browser.showToast("Buka Setelan HP → Aplikasi Default → Browser.") }
                        }
                    } else {
                        runCatching { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                    }
                },
                onOpenAutofill = {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:$packageName")))
                    }
                },
                onOpenSystemNotifications = {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                },
                onSecureFlagChanged = { secure ->
                    if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                },
                onExitApp = {
                    if (isIncognito) finish() else moveTaskToBack(true)
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent, isInitial = false)
    }

    private fun handleIncomingIntent(intent: Intent?, isInitial: Boolean) {
        if (intent == null) return
        if (intent.getBooleanExtra("downloads", false)) {
            externalOverlayRequest.value = AppOverlay.Downloads
            return
        }
        if (intent.getBooleanExtra("results", false)) {
            externalOverlayRequest.value = AppOverlay.Results
            return
        }
        val dataUrl = intent.dataString
        if (!dataUrl.isNullOrBlank() && this !is Private) {
            if (!isInitial || browser.getActiveTab()?.url?.isNotEmpty() == true) {
                browser.addTab(dataUrl, select = true)
            } else {
                browser.navigate(dataUrl)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (::browser.isInitialized) browser.persistTabs()
    }

    override fun onStop() {
        super.onStop()
        if (::browser.isInitialized) browser.persistTabs()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::browser.isInitialized && (level >= TRIM_MEMORY_BACKGROUND || level == TRIM_MEMORY_UI_HIDDEN)) {
            runCatching { browser.localLlmEngine.release() }
        }
    }

    override fun onDestroy() {
        stabilityHandler.removeCallbacks(clearCrashCounter)
        if (::agent.isInitialized) agent.shutdown()
        if (::browser.isInitialized) browser.destroy()
        BrowserEngineHost.release()
        super.onDestroy()
    }
}
