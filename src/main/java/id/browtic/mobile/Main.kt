package id.browtic.mobile

import android.accounts.AccountManager
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import id.browtic.mobile.browser.BrowserController
import id.browtic.mobile.ui.AppOverlay
import id.browtic.mobile.ui.BrowticApp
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

    override fun onCreate(savedInstanceState: Bundle?) {
        val isIncognito = this is Private
        if (isIncognito) Private.initStorage()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        browser = BrowserController(applicationContext, isIncognito)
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
                        if (rm.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                            browser.showToast("Browtic sudah menjadi browser default.")
                        } else {
                            runCatching { startActivity(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER)) }
                        }
                    } else {
                        startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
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
        browser.persistTabs()
    }

    override fun onStop() {
        super.onStop()
        browser.persistTabs()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND || level == TRIM_MEMORY_RUNNING_CRITICAL) {
            runCatching { browser.localLlmEngine.release() }
        }
    }

    override fun onDestroy() {
        agent.shutdown()
        browser.destroy()
        super.onDestroy()
    }
}
