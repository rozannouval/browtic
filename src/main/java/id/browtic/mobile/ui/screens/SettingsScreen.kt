package id.browtic.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.browtic.mobile.browser.StorageSummary
import id.browtic.mobile.data.AiProviderPreset
import id.browtic.mobile.data.AppThemeMode
import id.browtic.mobile.data.AutopilotMode
import id.browtic.mobile.data.BrowserSettings
import id.browtic.mobile.data.LocalLlmEngine
import id.browtic.mobile.data.LocalModelSpec
import id.browtic.mobile.data.LocalModelsUiState
import id.browtic.mobile.data.ModelConfig
import id.browtic.mobile.data.SearchEngine
import id.browtic.mobile.data.UpdateChecker
import id.browtic.mobile.data.UpdateInfo
import id.browtic.mobile.ui.components.AiProviderLogo
import id.browtic.mobile.ui.components.BrowticEmblem
import id.browtic.mobile.ui.components.ExpressiveGroupedColumn
import id.browtic.mobile.ui.components.ExpressiveSectionTitle
import id.browtic.mobile.ui.components.ExpressiveSettingRow
import id.browtic.mobile.ui.components.ExpressiveSwitchRow
import id.browtic.mobile.ui.components.SearchEngineLogo
import id.browtic.mobile.ui.theme.expressiveItemShape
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

@OptIn(ExperimentalMaterial3Api::class)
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
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MediumTopAppBar(
                title = {
                    Text(
                        text = page.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (page) {
                SettingsPage.ROOT -> SettingsRootList(
                    settings = settings,
                    profileName = profileName,
                    isIncognito = isIncognito,
                    blockedAdsCount = blockedAdsCount,
                    onNavigate = onNavigatePage,
                    onSetDefaultBrowser = onSetDefaultBrowser,
                    onOpenAutofill = onOpenAutofill,
                    onOpenSystemNotifications = onOpenSystemNotifications
                )
                SettingsPage.ENGINE -> EngineSettingsView(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onToast = onToast
                )
                SettingsPage.AGENT -> AgentSettingsView(
                    settings = settings,
                    models = models,
                    offlineDownloadedCount = localModelsState.downloadedIds.size,
                    isIncognito = isIncognito,
                    onUpdateSettings = onUpdateSettings,
                    onEditModel = onEditModel,
                    onOpenOfflineModels = { onNavigatePage(SettingsPage.OFFLINE_MODELS) }
                )
                SettingsPage.OFFLINE_MODELS -> OfflineModelsScreen(
                    uiState = localModelsState,
                    useGpu = settings.localLlmUseGpu,
                    onToggleGpu = { enabled -> onUpdateSettings { it.copy(localLlmUseGpu = enabled) } },
                    onStartDownload = onStartLocalDownload,
                    onCancelDownload = onCancelLocalDownload,
                    onDeleteModel = onDeleteLocalModel,
                    onUseForAllRoles = onUseLocalForAllRoles,
                    onImportUri = onImportLocalModelUri
                )
                SettingsPage.MODEL_EDIT -> ModelEditView(
                    existing = editingModel,
                    onSave = { id, name, url, model, key ->
                        val res = onSaveModel(id, name, url, model, key)
                        if (res.isSuccess) {
                            onToast("Model disimpan")
                            onBack()
                        } else {
                            onToast(res.exceptionOrNull()?.message ?: "Gagal menyimpan model")
                        }
                    },
                    onDelete = { id ->
                        onDeleteModel(id)
                        onToast("Model dihapus")
                        onBack()
                    }
                )
                SettingsPage.APPEARANCE -> AppearanceSettingsView(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
                SettingsPage.PRIVACY -> PrivacySettingsView(
                    settings = settings,
                    blockedAdsCount = blockedAdsCount,
                    onUpdateSettings = onUpdateSettings,
                    onOpenClearData = onOpenClearData
                )
                SettingsPage.STORAGE -> StorageSettingsView(
                    onMeasureStorage = onMeasureStorage,
                    onClearWebCache = onClearWebCache,
                    onClearAiShaderCache = onClearAiShaderCache,
                    onClearFaviconCache = onClearFaviconCache,
                    onClearAllCaches = onClearAllCaches,
                    onOpenOfflineModels = { onNavigatePage(SettingsPage.OFFLINE_MODELS) },
                    onOpenClearData = onOpenClearData,
                    onToast = onToast
                )
                SettingsPage.PROFILE -> ProfileSettingsView(
                    profileName = profileName,
                    isIncognito = isIncognito,
                    onChoose = onChooseProfile,
                    onLogout = onLogoutProfile
                )
                SettingsPage.ABOUT -> AboutSettingsView(
                    onOpenDemoQuiz = onOpenDemoQuiz,
                    onOpenUrlExternal = onOpenUrlExternal
                )
            }
        }
    }
}

private data class RootEntry(
    val title: String,
    val keywords: String,
    val icon: ImageVector? = null,
    val leading: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit
)

@Composable
private fun SettingsRootList(
    settings: BrowserSettings,
    profileName: String,
    isIncognito: Boolean,
    blockedAdsCount: Int,
    onNavigate: (SettingsPage) -> Unit,
    onSetDefaultBrowser: () -> Unit,
    onOpenAutofill: () -> Unit,
    onOpenSystemNotifications: () -> Unit
) {
    var search by remember { mutableStateOf("") }

    val coreGroup = listOf(
        RootEntry(
            title = "Agentic AI",
            keywords = "autopilot ai model offline local api key kuis soal ${settings.autopilotMode.label}",
            icon = Icons.Rounded.AutoAwesome,
            onClick = { onNavigate(SettingsPage.AGENT) }
        ),
        RootEntry(
            title = "Mesin telusur",
            keywords = "search engine google duckduckgo bing brave ecosia ${settings.engine.label}",
            leading = { SearchEngineLogo(settings.engine, size = 26.dp) },
            onClick = { onNavigate(SettingsPage.ENGINE) }
        ),
        RootEntry(
            title = "Tampilan",
            keywords = "tema gelap terang sistem dynamic color font ukuran teks animasi ${settings.theme.label}",
            icon = Icons.Rounded.Palette,
            onClick = { onNavigate(SettingsPage.APPEARANCE) }
        )
    )

    val privacyGroup = listOf(
        RootEntry(
            title = "Privasi & keamanan",
            keywords = "adblock iklan popup unduhan download histori cookie javascript safe browsing $blockedAdsCount",
            icon = Icons.Rounded.Shield,
            onClick = { onNavigate(SettingsPage.PRIVACY) }
        ),
        RootEntry(
            title = "Penyimpanan",
            keywords = "storage cache hapus penyimpanan ruang memori model shader",
            icon = Icons.Rounded.Storage,
            onClick = { onNavigate(SettingsPage.STORAGE) }
        ),
        RootEntry(
            title = "Profil lokal",
            keywords = "akun profil google samaran $profileName ${if (isIncognito) "samaran" else ""}",
            icon = Icons.Rounded.Person,
            onClick = { onNavigate(SettingsPage.PROFILE) }
        ),
        RootEntry(
            title = "Browser default",
            keywords = "default tautan link aplikasi sistem",
            icon = Icons.Rounded.Language,
            onClick = onSetDefaultBrowser
        ),
        RootEntry(
            title = "Isi otomatis & sandi",
            keywords = "autofill password sandi android",
            icon = Icons.Rounded.Key,
            onClick = onOpenAutofill
        ),
        RootEntry(
            title = "Notifikasi",
            keywords = "notif download unduhan ai latar belakang",
            icon = Icons.Rounded.Notifications,
            onClick = onOpenSystemNotifications
        )
    )

    val appGroup = listOf(
        RootEntry(
            title = "Tentang Browtic",
            keywords = "versi update pembaruan github demo soal 0.8.0",
            leading = { BrowticEmblem(size = 26.dp) },
            onClick = { onNavigate(SettingsPage.ABOUT) }
        )
    )

    val q = search.trim().lowercase()
    val filteredAll = (coreGroup + privacyGroup + appGroup).filter {
        q.isEmpty() || it.title.lowercase().contains(q) || it.keywords.lowercase().contains(q)
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(bottom = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (search.isEmpty()) {
                            Text("Telusuri setelan", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BasicTextField(
                            value = search,
                            onValueChange = { search = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        val chevron: @Composable () -> Unit = {
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }

        if (q.isNotEmpty()) {
            item { ExpressiveSectionTitle("Hasil pencarian") }
            item {
                ExpressiveGroupedColumn(itemCount = filteredAll.size) { idx, shape ->
                    val e = filteredAll[idx]
                    ExpressiveSettingRow(e.title, icon = e.icon, leadingContent = e.leading, trailingContent = chevron, shape = shape, onClick = e.onClick)
                }
            }
        } else {
            item { ExpressiveSectionTitle("Penjelajahan & AI") }
            item {
                ExpressiveGroupedColumn(itemCount = coreGroup.size) { idx, shape ->
                    val e = coreGroup[idx]
                    ExpressiveSettingRow(e.title, icon = e.icon, leadingContent = e.leading, trailingContent = chevron, shape = shape, onClick = e.onClick)
                }
            }
            item { ExpressiveSectionTitle("Privasi & Sistem") }
            item {
                ExpressiveGroupedColumn(itemCount = privacyGroup.size) { idx, shape ->
                    val e = privacyGroup[idx]
                    ExpressiveSettingRow(e.title, icon = e.icon, leadingContent = e.leading, trailingContent = chevron, shape = shape, onClick = e.onClick)
                }
            }
            item { ExpressiveSectionTitle("Aplikasi") }
            item {
                ExpressiveGroupedColumn(itemCount = appGroup.size) { idx, shape ->
                    val e = appGroup[idx]
                    ExpressiveSettingRow(e.title, icon = e.icon, leadingContent = e.leading, trailingContent = chevron, shape = shape, onClick = e.onClick)
                }
            }
        }
        item { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun EngineSettingsView(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onToast: (String) -> Unit
) {
    var customUrl by remember(settings.customEngineTemplate) { mutableStateOf(settings.customEngineTemplate) }
    val engines = SearchEngine.entries

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        ExpressiveGroupedColumn(itemCount = engines.size) { idx, shape ->
            val eng = engines[idx]
            val selected = settings.engine == eng
            ExpressiveSettingRow(
                title = eng.label,
                leadingContent = { SearchEngineLogo(eng, size = 30.dp) },
                trailingContent = if (selected) {
                    { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
                } else null,
                shape = shape,
                onClick = { onUpdateSettings { it.copy(engine = eng) } }
            )
        }

        ExpressiveSectionTitle("URL Mesin Telusur Kustom")
        OutlinedTextField(
            value = customUrl,
            onValueChange = { customUrl = it },
            placeholder = { Text("https://contoh.id/cari?q=%s") },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                val u = customUrl.trim()
                if (!u.startsWith("https://") || !u.contains("%s")) {
                    onToast("Gunakan URL HTTPS dengan %s sebagai penanda kata kunci.")
                } else {
                    onUpdateSettings { it.copy(engine = SearchEngine.CUSTOM, customEngineTemplate = u) }
                    onToast("Mesin telusur kustom disimpan")
                }
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text("Gunakan URL kustom") }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgentSettingsView(
    settings: BrowserSettings,
    models: List<ModelConfig>,
    offlineDownloadedCount: Int,
    isIncognito: Boolean,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onEditModel: (ModelConfig?) -> Unit,
    onOpenOfflineModels: () -> Unit
) {
    if (isIncognito) {
        Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
            Text("Agentic AI dinonaktifkan pada mode Samaran.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        ExpressiveSectionTitle("Mode Autopilot", modifier = Modifier.padding(top = 6.dp))
        val modes = AutopilotMode.entries
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            modes.forEachIndexed { idx, mode ->
                SegmentedButton(
                    selected = settings.autopilotMode == mode,
                    onClick = { onUpdateSettings { it.copy(autopilotMode = mode) } },
                    shape = SegmentedButtonDefaults.itemShape(idx, modes.size)
                ) {
                    Text(mode.label, maxLines = 1)
                }
            }
        }

        ExpressiveSectionTitle("Eksekusi & Kuis")
        ExpressiveGroupedColumn(itemCount = 3) { idx, shape ->
            when (idx) {
                0 -> ExpressiveSwitchRow(
                    title = "Tampilkan proses AI",
                    icon = Icons.Rounded.Visibility,
                    checked = settings.watchAgent,
                    shape = shape
                ) { v -> onUpdateSettings { it.copy(watchAgent = v) } }
                1 -> ExpressiveSwitchRow(
                    title = "Isi jawaban soal di situs",
                    icon = Icons.Rounded.Checklist,
                    checked = settings.autoFillQuiz,
                    shape = shape
                ) { v -> onUpdateSettings { it.copy(autoFillQuiz = v) } }
                else -> ExpressiveSwitchRow(
                    title = "Kirim / Submit otomatis",
                    icon = Icons.Rounded.Send,
                    checked = settings.autoSubmit,
                    shape = shape
                ) { v -> onUpdateSettings { it.copy(autoSubmit = v) } }
            }
        }

        ExpressiveSectionTitle("Kapasitas Agen")
        val parallelOpts = listOf(2, 3, 4, 5)
        Text("Tab riset paralel", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            parallelOpts.forEachIndexed { idx, n ->
                SegmentedButton(
                    selected = settings.maxConcurrentAgents == n,
                    onClick = { onUpdateSettings { it.copy(maxConcurrentAgents = n) } },
                    shape = SegmentedButtonDefaults.itemShape(idx, parallelOpts.size)
                ) { Text("$n tab") }
            }
        }
        Spacer(Modifier.height(12.dp))
        val stepOpts = listOf(8, 15, 20, 30)
        Text("Maksimal langkah autopilot", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            stepOpts.forEachIndexed { idx, n ->
                SegmentedButton(
                    selected = settings.maxAgentSteps == n,
                    onClick = { onUpdateSettings { it.copy(maxAgentSteps = n) } },
                    shape = SegmentedButtonDefaults.itemShape(idx, stepOpts.size)
                ) { Text("$n") }
            }
        }

        ExpressiveSectionTitle("Model & API Key")
        val cloudModels = models.filterNot { id.browtic.mobile.data.LocalModelCatalog.isLocalModelId(it.id) }
        ExpressiveGroupedColumn(itemCount = cloudModels.size + 2) { idx, shape ->
            when {
                idx == 0 -> ExpressiveSettingRow(
                    title = if (offlineDownloadedCount > 0) "Model Offline ($offlineDownloadedCount)" else "Model Offline (Lokal)",
                    icon = Icons.Rounded.Download,
                    trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    shape = shape,
                    onClick = onOpenOfflineModels
                )
                idx <= cloudModels.size -> {
                    val m = cloudModels[idx - 1]
                    val preset = AiProviderPreset.matchEndpoint(m.endpoint)
                    ExpressiveSettingRow(
                        title = m.name,
                        leadingContent = { AiProviderLogo(preset, size = 30.dp) },
                        trailingContent = { Icon(Icons.Rounded.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) },
                        shape = shape,
                        onClick = { onEditModel(m) }
                    )
                }
                else -> ExpressiveSettingRow(
                    title = "Tambah model cloud",
                    icon = Icons.Rounded.Add,
                    shape = shape,
                    onClick = { onEditModel(null) }
                )
            }
        }

        if (models.isNotEmpty()) {
            ExpressiveSectionTitle("Model per Tugas")
            val roles = listOf(0 to "Autopilot & Navigasi", 1 to "Ringkas & Riset", 2 to "Kerjakan Soal")
            ExpressiveGroupedColumn(itemCount = roles.size) { idx, shape ->
                val (role, label) = roles[idx]
                val backups = settings.backupsFor(role)
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = shape, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                        ModelDropdown("Utama", settings.primaryModelFor(role), models) { id ->
                            onUpdateSettings { it.withRoleModel(role, isBackup = false, modelId = id) }
                        }
                        backups.forEachIndexed { bIdx, bModelId ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ModelDropdown("Cadangan ${bIdx + 1}", bModelId, models) { id ->
                                        val nextList = backups.toMutableList()
                                        if (id.isBlank()) nextList.removeAt(bIdx)
                                        else nextList[bIdx] = id
                                        onUpdateSettings { it.withBackupsFor(role, nextList) }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val nextList = backups.toMutableList().apply { removeAt(bIdx) }
                                        onUpdateSettings { it.withBackupsFor(role, nextList) }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, "Hapus cadangan", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (models.size > 1 && backups.size < models.size) {
                            OutlinedButton(
                                onClick = {
                                    val used = setOf(settings.primaryModelFor(role)) + backups
                                    val pick = models.firstOrNull { it.id !in used }?.id ?: models.first().id
                                    onUpdateSettings { it.withBackupsFor(role, backups + pick) }
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Tambah cadangan")
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ModelDropdown(label: String, selectedId: String, models: List<ModelConfig>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = models.firstOrNull { it.id == selectedId }
    Box {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().clickable { open = true }
        ) {
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$label: ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(current?.name ?: "Otomatis", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Otomatis / Tidak dipilih") }, onClick = { open = false; onSelect("") })
            models.forEach { m ->
                DropdownMenuItem(text = { Text("${m.name} (${m.model})") }, onClick = { open = false; onSelect(m.id) })
            }
        }
    }
}

@Composable
private fun ModelEditView(
    existing: ModelConfig?,
    onSave: (id: String, name: String, url: String, model: String, key: String) -> Unit,
    onDelete: (String) -> Unit
) {
    val initialPreset = remember(existing) {
        if (existing != null) AiProviderPreset.matchEndpoint(existing.endpoint) else AiProviderPreset.GEMINI
    }
    var preset by remember { mutableStateOf(initialPreset) }
    var endpoint by remember { mutableStateOf(existing?.endpoint ?: initialPreset.endpoint) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var modelId by remember { mutableStateOf(existing?.model ?: "") }
    var apiKey by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExpressiveSectionTitle("Penyedia AI", modifier = Modifier.padding(top = 4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AiProviderPreset.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { p ->
                        val selected = preset == p
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    preset = p
                                    if (p != AiProviderPreset.CUSTOM) endpoint = p.endpoint
                                    if (modelId.isBlank() && p != AiProviderPreset.CUSTOM) modelId = p.modelHint
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AiProviderLogo(p, size = 26.dp)
                                Text(p.id, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Endpoint HTTPS") }, singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama tampilan") }, placeholder = { Text("Mis. Groq Llama 70B") }, singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = modelId, onValueChange = { modelId = it }, label = { Text("ID Model") }, placeholder = { Text(preset.modelHint) }, singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text(if (existing != null) "API Key (kosongkan untuk pertahankan)" else "API Key") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "API key dienkripsi dengan Android Keystore (AES-256-GCM). Layar ini terlindungi dari tangkapan layar.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = { onSave(existing?.id.orEmpty(), name, endpoint, modelId, apiKey) },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text("Simpan model") }

        if (existing != null) {
            OutlinedButton(
                onClick = { onDelete(existing.id) },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Hapus model")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSettingsView(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        ExpressiveSectionTitle("Tema Warna", modifier = Modifier.padding(top = 4.dp))
        val themes = AppThemeMode.entries
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            themes.forEachIndexed { idx, mode ->
                SegmentedButton(
                    selected = settings.theme == mode,
                    onClick = { onUpdateSettings { it.copy(theme = mode) } },
                    shape = SegmentedButtonDefaults.itemShape(idx, themes.size)
                ) { Text(mode.label) }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            themes.forEach { mode ->
                val selected = settings.theme == mode
                val cardBg = when (mode) {
                    AppThemeMode.LIGHT -> Color(0xFFF5F6FA)
                    AppThemeMode.DARK -> Color(0xFF0E0F13)
                    AppThemeMode.SYSTEM -> Color(0xFF20232C)
                }
                val bar = when (mode) {
                    AppThemeMode.LIGHT -> Color(0xFFDFE3EE)
                    AppThemeMode.DARK -> Color(0xFF242832)
                    AppThemeMode.SYSTEM -> Color(0xFF3E4558)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(62.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(cardBg)
                        .then(
                            if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                            else Modifier
                        )
                        .clickable { onUpdateSettings { it.copy(theme = mode) } }
                        .padding(10.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(99.dp)).background(bar))
                    Box(modifier = Modifier.fillMaxWidth(0.6f).height(14.dp).align(Alignment.BottomStart).clip(RoundedCornerShape(7.dp)).background(bar))
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        ExpressiveGroupedColumn(itemCount = 2) { idx, shape ->
            if (idx == 0) {
                ExpressiveSwitchRow(
                    title = "Warna dinamis (Material You)",
                    icon = Icons.Rounded.Palette,
                    checked = settings.dynamicColor,
                    shape = shape
                ) { v -> onUpdateSettings { it.copy(dynamicColor = v) } }
            } else {
                ExpressiveSwitchRow(
                    title = "Kurangi animasi",
                    icon = Icons.Rounded.MotionPhotosOff,
                    checked = settings.reduceMotion,
                    shape = shape
                ) { v -> onUpdateSettings { it.copy(reduceMotion = v) } }
            }
        }

        ExpressiveSectionTitle("Ukuran Teks Situs (${settings.textZoom}%)")
        val zooms = listOf(90, 100, 115, 130, 150)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            zooms.forEachIndexed { idx, z ->
                SegmentedButton(
                    selected = settings.textZoom == z,
                    onClick = { onUpdateSettings { it.copy(textZoom = z) } },
                    shape = SegmentedButtonDefaults.itemShape(idx, zooms.size)
                ) { Text("$z%", maxLines = 1) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PrivacySettingsView(
    settings: BrowserSettings,
    blockedAdsCount: Int,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onOpenClearData: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        ExpressiveSectionTitle("Iklan & Unduhan", modifier = Modifier.padding(top = 4.dp))
        ExpressiveGroupedColumn(itemCount = 2) { idx, shape ->
            if (idx == 0) {
                ExpressiveSwitchRow(
                    title = "Pemblokir iklan & popup",
                    icon = Icons.Rounded.Shield,
                    checked = settings.adBlockEnabled,
                    shape = shape
                ) { v -> onUpdateSettings { it.copy(adBlockEnabled = v) } }
            } else {
                ExpressiveSwitchRow(
                    title = "Konfirmasi sebelum mengunduh",
                    icon = Icons.Rounded.Download,
                    checked = settings.confirmBeforeDownload,
                    shape = shape
                ) { v -> onUpdateSettings { it.copy(confirmBeforeDownload = v) } }
            }
        }

        ExpressiveSectionTitle("Privasi Penjelajahan")
        ExpressiveGroupedColumn(itemCount = if (settings.saveHistory) 5 else 4) { idx, shape ->
            when {
                idx == 0 -> ExpressiveSwitchRow("Simpan histori & shortcut", null, Icons.Rounded.History, settings.saveHistory, shape) { v ->
                    onUpdateSettings { it.copy(saveHistory = v) }
                }
                settings.saveHistory && idx == 1 -> ExpressiveSwitchRow("Pulihkan tab terakhir", null, Icons.Rounded.Restore, settings.restoreTabs, shape) { v ->
                    onUpdateSettings { it.copy(restoreTabs = v) }
                }
                (settings.saveHistory && idx == 2) || (!settings.saveHistory && idx == 1) -> ExpressiveSwitchRow("Cookie pihak ketiga", null, Icons.Rounded.Cookie, settings.thirdPartyCookies, shape) { v ->
                    onUpdateSettings { it.copy(thirdPartyCookies = v) }
                }
                (settings.saveHistory && idx == 3) || (!settings.saveHistory && idx == 2) -> ExpressiveSwitchRow("JavaScript", null, Icons.Rounded.Code, settings.javaScriptEnabled, shape) { v ->
                    onUpdateSettings { it.copy(javaScriptEnabled = v) }
                }
                else -> ExpressiveSwitchRow("Safe Browsing", null, Icons.Rounded.Shield, settings.safeBrowsing, shape) { v ->
                    onUpdateSettings { it.copy(safeBrowsing = v) }
                }
            }
        }

        ExpressiveSectionTitle("Hapus Data")
        ExpressiveSettingRow(
            title = "Hapus data penjelajahan",
            icon = Icons.Rounded.DeleteSweep,
            trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) },
            shape = expressiveItemShape(0, 1),
            onClick = onOpenClearData
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun StorageSettingsView(
    onMeasureStorage: suspend () -> StorageSummary,
    onClearWebCache: suspend () -> Unit,
    onClearAiShaderCache: suspend () -> Unit,
    onClearFaviconCache: suspend () -> Unit,
    onClearAllCaches: suspend () -> Unit,
    onOpenOfflineModels: () -> Unit,
    onOpenClearData: () -> Unit,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf(StorageSummary()) }
    var busy by remember { mutableStateOf(false) }

    val refresh: () -> Unit = {
        scope.launch { summary = onMeasureStorage() }
    }
    LaunchedEffect(Unit) { summary = onMeasureStorage() }

    val sizePill: @Composable (Long) -> Unit = { bytes ->
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = LocalLlmEngine.formatSize(bytes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = expressiveItemShape(0, 1),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Rounded.Storage, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(LocalLlmEngine.formatSize(summary.totalBytes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
                    Text("Total ruang terpakai", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        ExpressiveSectionTitle("Cache & File")
        ExpressiveGroupedColumn(itemCount = 4) { idx, shape ->
            when (idx) {
                0 -> ExpressiveSettingRow(
                    title = "Cache web & aplikasi",
                    icon = Icons.Rounded.Language,
                    trailingContent = { sizePill(summary.webCacheBytes) },
                    shape = shape,
                    onClick = {
                        if (busy) return@ExpressiveSettingRow
                        busy = true
                        scope.launch {
                            onClearWebCache()
                            summary = onMeasureStorage()
                            busy = false
                            onToast("Cache web dibersihkan")
                        }
                    }
                )
                1 -> ExpressiveSettingRow(
                    title = "Cache shader AI",
                    icon = Icons.Rounded.Memory,
                    trailingContent = { sizePill(summary.aiShaderCacheBytes) },
                    shape = shape,
                    onClick = {
                        if (busy) return@ExpressiveSettingRow
                        busy = true
                        scope.launch {
                            onClearAiShaderCache()
                            summary = onMeasureStorage()
                            busy = false
                            onToast("Cache shader AI dibersihkan")
                        }
                    }
                )
                2 -> ExpressiveSettingRow(
                    title = "Cache ikon situs",
                    icon = Icons.Rounded.Image,
                    trailingContent = { sizePill(summary.faviconCacheBytes) },
                    shape = shape,
                    onClick = {
                        if (busy) return@ExpressiveSettingRow
                        busy = true
                        scope.launch {
                            onClearFaviconCache()
                            summary = onMeasureStorage()
                            busy = false
                            onToast("Cache ikon situs dibersihkan")
                        }
                    }
                )
                else -> ExpressiveSettingRow(
                    title = "Model AI offline",
                    icon = Icons.Rounded.Download,
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            sizePill(summary.offlineModelsBytes)
                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    },
                    shape = shape,
                    onClick = onOpenOfflineModels
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (busy) return@Button
                busy = true
                scope.launch {
                    onClearAllCaches()
                    summary = onMeasureStorage()
                    busy = false
                    onToast("Semua cache dibersihkan")
                }
            },
            enabled = !busy,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(if (busy) "Membersihkan…" else "Hapus semua cache (${LocalLlmEngine.formatSize(summary.totalCacheBytes)})")
        }

        ExpressiveSectionTitle("Data Penjelajahan")
        ExpressiveSettingRow(
            title = "Hapus histori & cookie",
            icon = Icons.Rounded.DeleteSweep,
            trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) },
            shape = expressiveItemShape(0, 1),
            onClick = onOpenClearData
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ProfileSettingsView(
    profileName: String,
    isIncognito: Boolean,
    onChoose: () -> Unit,
    onLogout: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (isIncognito) {
            Text("Profil lokal tidak tersedia dalam mode Samaran.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = expressiveItemShape(0, 1), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(profileName.ifBlank { "Profil default perangkat" }, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Histori, bookmark, dan shortcut otomatis dipisahkan secara lokal per profil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Button(onClick = onChoose, shape = RoundedCornerShape(999.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("Pilih akun Google perangkat")
        }
        if (profileName.isNotBlank()) {
            OutlinedButton(onClick = onLogout, shape = RoundedCornerShape(999.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("Lepaskan profil")
            }
        }
    }
}

@Composable
private fun AboutSettingsView(
    onOpenDemoQuiz: () -> Unit,
    onOpenUrlExternal: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(10.dp))
        BrowticEmblem(size = 76.dp)
        Spacer(Modifier.height(12.dp))
        Text("Browtic 0.8.0", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(22.dp))

        ExpressiveGroupedColumn(itemCount = 2) { idx, shape ->
            if (idx == 0) {
                ExpressiveSettingRow(
                    title = if (checking) "Memeriksa pembaruan…" else "Periksa pembaruan",
                    subtitle = statusText,
                    icon = Icons.Rounded.SystemUpdate,
                    shape = shape,
                    onClick = {
                        if (checking) return@ExpressiveSettingRow
                        checking = true
                        statusText = null
                        scope.launch {
                            val res = UpdateChecker.checkLatestRelease("0.8.0")
                            checking = false
                            res.onSuccess { info ->
                                updateInfo = info
                                statusText = if (info.hasUpdate) "Pembaruan tersedia: v${info.latestVersion}" else "Versi terbaru sudah terpasang"
                            }.onFailure { err ->
                                statusText = err.message ?: "Gagal memeriksa pembaruan"
                            }
                        }
                    }
                )
            } else {
                ExpressiveSettingRow(
                    title = "Coba dua halaman soal",
                    icon = Icons.Rounded.Checklist,
                    shape = shape,
                    onClick = onOpenDemoQuiz
                )
            }
        }

        updateInfo?.takeIf { it.hasUpdate }?.let { info ->
            Spacer(Modifier.height(14.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tersedia Browtic v${info.latestVersion}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (info.releaseNotes.isNotBlank()) {
                        Text(info.releaseNotes.take(280), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Button(
                        onClick = { onOpenUrlExternal(info.releaseUrl) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Unduh di GitHub Release") }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}
