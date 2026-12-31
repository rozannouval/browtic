package id.browtic.mobile.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import id.browtic.mobile.browser.StorageSummary
import id.browtic.mobile.data.AiProviderPreset
import id.browtic.mobile.data.AppThemeMode
import id.browtic.mobile.data.AutopilotMode
import id.browtic.mobile.data.BrowserSettings
import id.browtic.mobile.data.ConnectionTestResult
import id.browtic.mobile.data.LocalModelCatalog
import id.browtic.mobile.data.LocalModelSpec
import id.browtic.mobile.data.LocalModelsUiState
import id.browtic.mobile.data.ModelConfig
import id.browtic.mobile.data.SearchEngine
import id.browtic.mobile.ui.flutter.BrowserPane
import kotlinx.coroutines.launch

enum class SettingsPage(val title: String) {
    ROOT("Setelan"),
    ENGINE("Mesin telusur"),
    AGENT("Agentic AI"),
    OFFLINE_MODELS("Model offline"),
    MODEL_EDIT("Model cloud"),
    APPEARANCE("Tampilan"),
    PRIVACY("Privasi & keamanan"),
    STORAGE("Penyimpanan"),
    PROFILE("Profil lokal"),
    ABOUT("Tentang Browtic")
}

@Composable
fun SettingsScreen(
    page: SettingsPage,
    settings: BrowserSettings,
    models: List<ModelConfig>,
    localModelsState: LocalModelsUiState,
    editingModel: ModelConfig?,
    profileName: String,
    isIncognito: Boolean,
    blockedAdsCount: Int,
    onNavigatePage: (SettingsPage) -> Unit,
    onEditModel: (ModelConfig?) -> Unit,
    onBack: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSaveModel: (id: String, name: String, url: String, model: String, key: String) -> Result<Unit>,
    onDeleteModel: (String) -> Unit,
    onTestModel: suspend (ModelConfig) -> ConnectionTestResult = { ConnectionTestResult(false, 0L, "Tidak didukung") },
    onDiscoverModels: suspend (endpoint: String, key: String) -> Result<List<String>> = { _, _ -> Result.failure(IllegalStateException()) },
    onPairSharedHost: suspend (String) -> Result<String> = { Result.failure(IllegalStateException()) },
    onStartLocalDownload: (LocalModelSpec) -> Unit,
    onCancelLocalDownload: () -> Unit,
    onDeleteLocalModel: (String) -> Unit,
    onUseLocalForAllRoles: (String) -> Unit,
    onImportLocalModelUri: (android.net.Uri) -> Unit,
    onChooseProfile: () -> Unit,
    onLogoutProfile: () -> Unit,
    onSetDefaultBrowser: () -> Unit,
    onOpenAutofill: () -> Unit,
    onOpenSystemNotifications: () -> Unit,
    onOpenClearData: () -> Unit,
    onMeasureStorage: suspend () -> StorageSummary,
    onClearWebCache: suspend () -> Unit,
    onClearAiShaderCache: suspend () -> Unit,
    onClearFaviconCache: suspend () -> Unit,
    onClearAllCaches: suspend () -> Unit,
    onOpenDemoQuiz: () -> Unit,
    onOpenUrlExternal: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var storage by remember { mutableStateOf(StorageSummary()) }
    var testStatus by remember { mutableStateOf("") }
    var discovered by remember(editingModel?.id) { mutableStateOf<List<String>>(emptyList()) }

    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportLocalModelUri(uri)
    }

    LaunchedEffect(page) {
        if (page == SettingsPage.STORAGE) {
            storage = onMeasureStorage()
        }
    }

    val flutterPage = when (page) {
        SettingsPage.ROOT -> "settings_root"
        SettingsPage.ENGINE -> "settings_engine"
        SettingsPage.AGENT -> "settings_agent"
        SettingsPage.OFFLINE_MODELS -> "settings_offline"
        SettingsPage.MODEL_EDIT -> "settings_model_edit"
        SettingsPage.APPEARANCE -> "settings_appearance"
        SettingsPage.PRIVACY -> "settings_privacy"
        SettingsPage.STORAGE -> "settings_storage"
        SettingsPage.PROFILE -> "settings_profile"
        SettingsPage.ABOUT -> "settings_about"
    }

    val data = remember(
        page, settings, models, localModelsState, editingModel,
        profileName, isIncognito, blockedAdsCount, storage, testStatus, discovered
    ) {
        val modelMaps = models.map { m ->
            mapOf(
                "id" to m.id,
                "name" to m.name,
                "model" to m.model,
                "local" to LocalModelCatalog.isLocalModelId(m.id),
                "shared" to m.endpoint.endsWith("/browtic/v1/chat/completions")
            )
        }
        val byId = models.associateBy { it.id }
        val roles = listOf(
            0 to "Autopilot & Navigasi",
            1 to "Ringkas & Riset",
            2 to "Kerjakan Soal"
        ).map { (idx, label) ->
            mapOf(
                "index" to idx,
                "label" to label,
                "primary" to settings.primaryModelFor(idx),
                "backups" to settings.backupsFor(idx).mapNotNull { id ->
                    byId[id]?.let { mapOf("id" to it.id, "name" to it.name) }
                }
            )
        }
        mapOf(
            "page" to flutterPage,
            "title" to page.title,
            "version" to "0.9.0-alpha.5",
            "profile" to profileName,
            "private" to isIncognito,
            "blockedAds" to blockedAdsCount,
            "engine" to settings.engine.label,
            "engineId" to settings.engine.id,
            "customTemplate" to settings.customEngineTemplate,
            "engines" to SearchEngine.entries.map { mapOf("id" to it.id, "label" to it.label, "hint" to it.domainHint) },
            "theme" to settings.theme.id,
            "dynamicColor" to settings.dynamicColor,
            "reduceMotion" to settings.reduceMotion,
            "zoom" to settings.textZoom,
            "adBlock" to settings.adBlockEnabled,
            "saveHistory" to settings.saveHistory,
            "restoreTabs" to settings.restoreTabs,
            "thirdPartyCookies" to settings.thirdPartyCookies,
            "javaScript" to settings.javaScriptEnabled,
            "safeBrowsing" to settings.safeBrowsing,
            "systemAutofill" to settings.systemAutofill,
            "confirmDownload" to settings.confirmBeforeDownload,
            "notifyOnDone" to settings.notifyOnDone,
            "webBytes" to storage.webCacheBytes,
            "shaderBytes" to storage.aiShaderCacheBytes,
            "faviconBytes" to storage.faviconCacheBytes,
            "modelBytes" to storage.offlineModelsBytes,
            "autopilot" to settings.autopilotMode.id,
            "autopilotLabel" to settings.autopilotMode.label,
            "autoFillQuiz" to settings.autoFillQuiz,
            "watchAgent" to settings.watchAgent,
            "offlineCount" to localModelsState.downloadedIds.size,
            "models" to modelMaps,
            "roles" to roles,
            "testStatus" to testStatus,
            "useGpu" to settings.localLlmUseGpu,
            "loadedId" to (localModelsState.loadedModelId ?: ""),
            "backend" to localModelsState.activeBackend,
            "activeDownloadId" to localModelsState.activeDownload?.modelId,
            "dlDone" to (localModelsState.activeDownload?.bytesDownloaded ?: 0L),
            "dlTotal" to (localModelsState.activeDownload?.totalBytes ?: 0L),
            "dlSpeed" to (localModelsState.activeDownload?.speedBps ?: 0L),
            "catalog" to LocalModelCatalog.models.map { spec ->
                mapOf(
                    "id" to spec.id,
                    "name" to spec.name,
                    "size" to spec.sizeLabel,
                    "badge" to spec.badge,
                    "description" to spec.description,
                    "downloaded" to (spec.id in localModelsState.downloadedIds)
                )
            },
            "id" to (editingModel?.id ?: ""),
            "modelName" to (editingModel?.name ?: ""),
            "endpoint" to (editingModel?.endpoint ?: ""),
            "modelId" to (editingModel?.model ?: ""),
            "hasKey" to (editingModel != null),
            "discovered" to discovered,
            "presets" to AiProviderPreset.entries.filter { it != AiProviderPreset.CUSTOM }.map {
                mapOf("label" to it.label, "endpoint" to it.endpoint, "modelHint" to it.modelHint)
            }
        )
    }

    BrowserPane(data, emptyMap()) { action, value ->
        when (action) {
            "back" -> onBack()
            "nav" -> runCatching { SettingsPage.valueOf(value) }.getOrNull()?.let(onNavigatePage)
            "setEngine" -> onUpdateSettings { it.copy(engine = SearchEngine.fromId(value)) }
            "setCustomEngine" -> {
                if (value.startsWith("https://") && value.contains("%s")) {
                    onUpdateSettings { it.copy(engine = SearchEngine.CUSTOM, customEngineTemplate = value) }
                    onToast("Template mesin telusur disimpan")
                } else onToast("Gunakan URL HTTPS yang memuat %s")
            }
            "setTheme" -> onUpdateSettings { it.copy(theme = AppThemeMode.fromId(value)) }
            "setZoom" -> value.toIntOrNull()?.let { z -> onUpdateSettings { it.copy(textZoom = z.coerceIn(75, 200)) } }
            "setAutopilot" -> onUpdateSettings { it.copy(autopilotMode = AutopilotMode.fromId(value)) }
            "toggle" -> {
                val (key, flagRaw) = value.split(':', limit = 2).let { it[0] to (it.getOrNull(1) == "true") }
                onUpdateSettings { s ->
                    when (key) {
                        "dynamicColor" -> s.copy(dynamicColor = flagRaw)
                        "reduceMotion" -> s.copy(reduceMotion = flagRaw)
                        "adBlock" -> s.copy(adBlockEnabled = flagRaw)
                        "saveHistory" -> s.copy(saveHistory = flagRaw)
                        "restoreTabs" -> s.copy(restoreTabs = flagRaw)
                        "thirdPartyCookies" -> s.copy(thirdPartyCookies = flagRaw)
                        "javaScript" -> s.copy(javaScriptEnabled = flagRaw)
                        "safeBrowsing" -> s.copy(safeBrowsing = flagRaw)
                        "systemAutofill" -> s.copy(systemAutofill = flagRaw)
                        "confirmDownload" -> s.copy(confirmBeforeDownload = flagRaw)
                        "notifyOnDone" -> s.copy(notifyOnDone = flagRaw)
                        "autoFillQuiz" -> s.copy(autoFillQuiz = flagRaw)
                        "watchAgent" -> s.copy(watchAgent = flagRaw)
                        "localGpu" -> s.copy(localLlmUseGpu = flagRaw)
                        else -> s
                    }
                }
            }
            "clearCache" -> scope.launch {
                when (value) {
                    "web" -> onClearWebCache()
                    "shader" -> onClearAiShaderCache()
                    "favicon" -> onClearFaviconCache()
                    else -> onClearAllCaches()
                }
                storage = onMeasureStorage()
                onToast("Cache dibersihkan")
            }
            "openClearData" -> onOpenClearData()
            "setDefaultBrowser" -> onSetDefaultBrowser()
            "openAutofill" -> onOpenAutofill()
            "openNotifications" -> onOpenSystemNotifications()
            "chooseProfile" -> onChooseProfile()
            "logoutProfile" -> onLogoutProfile()
            "openDemoQuiz" -> onOpenDemoQuiz()
            "openExternal" -> if (value.startsWith("https://")) onOpenUrlExternal(value)
            "editModel" -> onEditModel(models.find { it.id == value })
            "deleteModel" -> {
                onDeleteModel(value)
                onToast("Model dihapus")
                if (page == SettingsPage.MODEL_EDIT) onBack()
            }
            "saveModel" -> {
                val parts = value.split('\n', limit = 5)
                if (parts.size == 5) {
                    val res = onSaveModel(parts[0], parts[1], parts[2], parts[3], parts[4])
                    if (res.isSuccess) {
                        onToast("Model disimpan")
                        onBack()
                    } else onToast(res.exceptionOrNull()?.message ?: "Gagal menyimpan model")
                }
            }
            "testModel" -> models.find { it.id == value }?.let { cfg ->
                testStatus = "Menguji ${cfg.name}…"
                scope.launch {
                    val res = onTestModel(cfg)
                    testStatus = res.message
                    onToast(res.message)
                }
            }
            "discoverModels" -> {
                val parts = value.split('\n', limit = 2)
                if (parts.size == 2) {
                    scope.launch {
                        val res = onDiscoverModels(parts[0], parts[1])
                        res.onSuccess {
                            discovered = it
                            onToast("${it.size} model ditemukan")
                        }.onFailure {
                            onToast(it.message ?: "Gagal mendeteksi model")
                        }
                    }
                }
            }
            "pairShared" -> scope.launch {
                testStatus = "Menghubungkan laptop…"
                val res = onPairSharedHost(value)
                res.onSuccess { msg ->
                    testStatus = msg
                    onToast(msg)
                }.onFailure {
                    testStatus = it.message ?: "Pairing gagal"
                    onToast(testStatus)
                }
            }
            "setRole" -> {
                val (idxRaw, id) = value.split(':', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                idxRaw.toIntOrNull()?.let { idx ->
                    onUpdateSettings { it.withRoleModel(idx, false, id) }
                }
            }
            "addBackup" -> {
                val (idxRaw, id) = value.split(':', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                idxRaw.toIntOrNull()?.let { idx ->
                    onUpdateSettings { s -> s.withBackupsFor(idx, s.backupsFor(idx) + id) }
                }
            }
            "removeBackup" -> {
                val (idxRaw, id) = value.split(':', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                idxRaw.toIntOrNull()?.let { idx ->
                    onUpdateSettings { s -> s.withBackupsFor(idx, s.backupsFor(idx) - id) }
                }
            }
            "downloadLocal" -> LocalModelCatalog.specById(value)?.let(onStartLocalDownload)
            "cancelLocal" -> onCancelLocalDownload()
            "deleteLocal" -> onDeleteLocalModel(value)
            "useLocalAll" -> onUseLocalForAllRoles(value)
            "importLocal" -> modelPicker.launch(arrayOf("*/*"))
        }
    }
}
