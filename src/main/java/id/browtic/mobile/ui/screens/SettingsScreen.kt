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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import id.browtic.mobile.data.AiProviderPreset
import id.browtic.mobile.data.AppThemeMode
import id.browtic.mobile.data.AutopilotMode
import id.browtic.mobile.data.BrowserSettings
import id.browtic.mobile.data.ModelConfig
import id.browtic.mobile.data.SearchEngine
import id.browtic.mobile.ui.components.AiProviderLogo
import id.browtic.mobile.ui.components.BrowticEmblem
import id.browtic.mobile.ui.components.SearchEngineLogo

enum class SettingsPage(val title: String) {
    ROOT("Setelan"),
    ENGINE("Mesin telusur"),
    AGENT("Agentic AI"),
    MODEL_EDIT("Model AI"),
    APPEARANCE("Tampilan"),
    PRIVACY("Privasi & keamanan"),
    PROFILE("Profil lokal"),
    ABOUT("Tentang Browtic")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    page: SettingsPage,
    settings: BrowserSettings,
    models: List<ModelConfig>,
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
    onChooseProfile: () -> Unit,
    onLogoutProfile: () -> Unit,
    onSetDefaultBrowser: () -> Unit,
    onOpenAutofill: () -> Unit,
    onOpenSystemNotifications: () -> Unit,
    onOpenClearData: () -> Unit,
    onOpenDemoQuiz: () -> Unit,
    onOpenUrlExternal: (String) -> Unit,
    onToast: (String) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(page.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (page) {
                SettingsPage.ROOT -> SettingsRootList(
                    settings = settings,
                    profileName = profileName,
                    isIncognito = isIncognito,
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
                    isIncognito = isIncognito,
                    onUpdateSettings = onUpdateSettings,
                    onEditModel = onEditModel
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

@Composable
private fun SettingsRootList(
    settings: BrowserSettings,
    profileName: String,
    isIncognito: Boolean,
    onNavigate: (SettingsPage) -> Unit,
    onSetDefaultBrowser: () -> Unit,
    onOpenAutofill: () -> Unit,
    onOpenSystemNotifications: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    data class RowSpec(val title: String, val sub: String, val icon: ImageVector, val leading: (@Composable () -> Unit)? = null, val onClick: () -> Unit)

    val rows = listOf(
        RowSpec("Agentic AI", "Autopilot: ${settings.autopilotMode.label} · Auto-Submit ${if (settings.autoSubmit) "ON" else "OFF"}", Icons.Rounded.AutoAwesome) {
            onNavigate(SettingsPage.AGENT)
        },
        RowSpec("Mesin telusur", settings.engine.label, Icons.Rounded.Search, leading = { SearchEngineLogo(settings.engine, size = 34.dp) }) {
            onNavigate(SettingsPage.ENGINE)
        },
        RowSpec("Tampilan", "${settings.theme.label} · ${settings.textZoom}%", Icons.Rounded.Palette) {
            onNavigate(SettingsPage.APPEARANCE)
        },
        RowSpec("Privasi & keamanan", "HTTPS · Safe Browsing ${if (settings.safeBrowsing) "Aktif" else "Mati"}", Icons.Rounded.Shield) {
            onNavigate(SettingsPage.PRIVACY)
        },
        RowSpec("Profil lokal", if (isIncognito) "Mode samaran" else profileName.ifBlank { "Pilih akun perangkat" }, Icons.Rounded.Person) {
            onNavigate(SettingsPage.PROFILE)
        },
        RowSpec("Browser default", "Buka tautan dari aplikasi lain di Browtic", Icons.Rounded.Language, onClick = onSetDefaultBrowser),
        RowSpec("Isi otomatis & sandi", "Gunakan layanan isi otomatis Android", Icons.Rounded.Key, onClick = onOpenAutofill),
        RowSpec("Notifikasi", "Pemberitahuan tugas AI selesai", Icons.Rounded.Notifications, onClick = onOpenSystemNotifications),
        RowSpec("Tentang Browtic", "Versi 0.4.0 · Cek pembaruan & demo", Icons.Rounded.Info, leading = { BrowticEmblem(size = 34.dp) }) {
            onNavigate(SettingsPage.ABOUT)
        }
    )

    val filtered = remember(search, rows) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) rows else rows.filter { it.title.lowercase().contains(q) || it.sub.lowercase().contains(q) }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Telusuri setelan") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
        }
        items(filtered) { item ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().clickable(onClick = item.onClick)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (item.leading != null) {
                        item.leading.invoke()
                    } else {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(item.icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(19.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                        Text(item.sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EngineSettingsView(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onToast: (String) -> Unit
) {
    var customUrl by remember(settings.customEngineTemplate) { mutableStateOf(settings.customEngineTemplate) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "Pilih mesin telusur utama dengan logo masing-masing penyedia.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
            Column {
                SearchEngine.entries.forEachIndexed { idx, eng ->
                    val selected = settings.engine == eng
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdateSettings { it.copy(engine = eng) } }
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SearchEngineLogo(eng, size = 40.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(eng.label, style = MaterialTheme.typography.titleMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                            Text(eng.domainHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (selected) {
                            Box(
                                modifier = Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (idx < SearchEngine.entries.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = customUrl,
            onValueChange = { customUrl = it },
            label = { Text("URL mesin telusur kustom") },
            placeholder = { Text("https://contoh.id/cari?q=%s") },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val u = customUrl.trim()
                if (!u.startsWith("https://") || !u.contains("%s")) {
                    onToast("Masukkan URL HTTPS dengan %s sebagai penanda kata kunci.")
                } else {
                    onUpdateSettings { it.copy(engine = SearchEngine.CUSTOM, customEngineTemplate = u) }
                    onToast("Mesin telusur kustom diaktifkan")
                }
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Gunakan URL kustom")
        }
    }
}

@Composable
private fun AgentSettingsView(
    settings: BrowserSettings,
    models: List<ModelConfig>,
    isIncognito: Boolean,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onEditModel: (ModelConfig?) -> Unit
) {
    if (isIncognito) {
        Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
            Text(
                "Pengaturan & eksekusi Agentic AI dinonaktifkan pada mode Samaran.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionLabel("Mode Autopilot")
        AutopilotMode.entries.forEach { mode ->
            val selected = settings.autopilotMode == mode
            Surface(
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .clickable { onUpdateSettings { it.copy(autopilotMode = mode) } }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mode.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(mode.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        SectionLabel("Kontrol Eksekusi & Kuis")
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
            Column {
                SwitchRow("Tampilkan proses AI", "Beralih ke tab yang sedang dibuka agen", settings.watchAgent) { v ->
                    onUpdateSettings { it.copy(watchAgent = v) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow("Isi jawaban soal di situs", "Deteksi pilihan ganda, custom card, & essay otomatis", settings.autoFillQuiz) { v ->
                    onUpdateSettings { it.copy(autoFillQuiz = v) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow(
                    "Kirim / Submit soal otomatis",
                    "Mati secara default. Aktifkan hanya jika ingin agen menekan tombol Kirim/Selesai.",
                    settings.autoSubmit
                ) { v ->
                    onUpdateSettings { it.copy(autoSubmit = v) }
                }
            }
        }

        SectionLabel("Kapasitas Multitasking")
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(22.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tab paralel riset AI: ${settings.maxConcurrentAgents} tab", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4, 5).forEach { n ->
                        FilterChip(
                            selected = settings.maxConcurrentAgents == n,
                            onClick = { onUpdateSettings { it.copy(maxConcurrentAgents = n) } },
                            label = { Text("$n") }
                        )
                    }
                }
                Text("Maksimal langkah autopilot per tugas: ${settings.maxAgentSteps}", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(8, 15, 20, 30).forEach { n ->
                        FilterChip(
                            selected = settings.maxAgentSteps == n,
                            onClick = { onUpdateSettings { it.copy(maxAgentSteps = n) } },
                            label = { Text("$n") }
                        )
                    }
                }
            }
        }

        SectionLabel("Model & API Key")
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
            Column {
                models.forEach { m ->
                    val preset = AiProviderPreset.matchEndpoint(m.endpoint)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditModel(m) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AiProviderLogo(preset, size = 38.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.titleMedium)
                            Text("${preset.label} · ${m.model}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditModel(null) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Text("Tambah model AI", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (models.isNotEmpty()) {
            SectionLabel("Penetapan Model per Tugas")
            listOf(0 to "Autopilot & Navigasi", 1 to "Ringkas & Riset", 2 to "Kerjakan Soal").forEach { (role, label) ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        ModelDropdown("Utama", settings.primaryModelFor(role), models) { id ->
                            onUpdateSettings { it.withRoleModel(role, isBackup = false, modelId = id) }
                        }
                        ModelDropdown("Cadangan", settings.backupModelFor(role), models) { id ->
                            onUpdateSettings { it.withRoleModel(role, isBackup = true, modelId = id) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ModelDropdown(
    label: String,
    selectedId: String,
    models: List<ModelConfig>,
    onSelect: (String) -> Unit
) {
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
                Text(current?.name ?: "Otomatis / Tidak dipilih", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Tidak dipilih") }, onClick = { open = false; onSelect("") })
            models.forEach { m ->
                DropdownMenuItem(
                    text = { Text("${m.name} (${m.model})") },
                    onClick = { open = false; onSelect(m.id) }
                )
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionLabel("Pilih Penyedia AI")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AiProviderPreset.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { p ->
                        val selected = preset == p
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    RoundedCornerShape(18.dp)
                                )
                                .clickable {
                                    preset = p
                                    if (p != AiProviderPreset.CUSTOM) endpoint = p.endpoint
                                    if (modelId.isBlank() && p != AiProviderPreset.CUSTOM) modelId = p.modelHint
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AiProviderLogo(p, size = 30.dp)
                                Text(p.id, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Endpoint Chat Completions HTTPS") }, singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama tampilan") }, placeholder = { Text("Mis. Gemini Flash Cepat") }, singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth())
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
            "API key dienkripsi menggunakan Android Keystore (AES-256-GCM) dan layar ini terlindungi dari screenshot.",
            style = MaterialTheme.typography.labelSmall,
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
    }
}

@Composable
private fun AppearanceSettingsView(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionLabel("Tema Warna")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            AppThemeMode.entries.forEach { mode ->
                val selected = settings.theme == mode
                val cardBg = when (mode) {
                    AppThemeMode.LIGHT -> Color(0xFFF6F6FB)
                    AppThemeMode.DARK -> Color(0xFF101120)
                    AppThemeMode.SYSTEM -> Color(0xFF23253D)
                }
                val barColor = when (mode) {
                    AppThemeMode.LIGHT -> Color(0xFFDFE1F2)
                    AppThemeMode.DARK -> Color(0xFF292C49)
                    AppThemeMode.SYSTEM -> Color(0xFF4F5588)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            if (selected) 2.2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(22.dp)
                        )
                        .clickable { onUpdateSettings { it.copy(theme = mode) } }
                ) {
                    Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .padding(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(barColor)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.65f)
                                    .height(16.dp)
                                    .align(Alignment.Center)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(barColor)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(mode.label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
            Column {
                SwitchRow("Warna dinamis (Material You)", "Selaraskan palet dengan wallpaper Pixel/Android 12+", settings.dynamicColor) { v ->
                    onUpdateSettings { it.copy(dynamicColor = v) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow("Kurangi animasi", "Matikan transisi berputar dan animasi pegas", settings.reduceMotion) { v ->
                    onUpdateSettings { it.copy(reduceMotion = v) }
                }
            }
        }

        SectionLabel("Ukuran Teks Situs (${settings.textZoom}%)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(90, 100, 115, 130, 150).forEach { z ->
                FilterChip(
                    selected = settings.textZoom == z,
                    onClick = { onUpdateSettings { it.copy(textZoom = z) } },
                    label = { Text("$z%") }
                )
            }
        }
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionLabel("Iklan & Unduhan")
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
            Column {
                SwitchRow(
                    "Pemblokir iklan & popup (gaya Brave)",
                    "Otomatis memblokir iklan, overlay, & tab popup bandel ($blockedAdsCount diblokir)",
                    settings.adBlockEnabled
                ) { v -> onUpdateSettings { it.copy(adBlockEnabled = v) } }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow(
                    "Konfirmasi sebelum mengunduh",
                    "Matikan agar file langsung diunduh tanpa dialog izin",
                    settings.confirmBeforeDownload
                ) { v -> onUpdateSettings { it.copy(confirmBeforeDownload = v) } }
            }
        }
        SectionLabel("Privasi")
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
            Column {
                SwitchRow("Simpan histori & shortcut otomatis", "Catat situs yang paling sering dikunjungi", settings.saveHistory) { v ->
                    onUpdateSettings { it.copy(saveHistory = v) }
                }
                if (settings.saveHistory) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    SwitchRow("Pulihkan tab saat aplikasi dibuka", "Membuka kembali URL dan grup tab terakhir", settings.restoreTabs) { v ->
                        onUpdateSettings { it.copy(restoreTabs = v) }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow("Cookie pihak ketiga", "Diperlukan beberapa situs login & player video", settings.thirdPartyCookies) { v ->
                    onUpdateSettings { it.copy(thirdPartyCookies = v) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow("JavaScript", "Wajib untuk situs modern dan Agentic AI", settings.javaScriptEnabled) { v ->
                    onUpdateSettings { it.copy(javaScriptEnabled = v) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow("Safe Browsing", "Perlindungan terhadap situs berbahaya", settings.safeBrowsing) { v ->
                    onUpdateSettings { it.copy(safeBrowsing = v) }
                }
            }
        }
        Button(
            onClick = onOpenClearData,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text("Hapus data penjelajahan") }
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
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(profileName.ifBlank { "Profil default perangkat" }, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Profil memisahkan histori, bookmark, dan shortcut otomatis secara lokal.",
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
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<id.browtic.mobile.data.UpdateInfo?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        BrowticEmblem(size = 80.dp)
        Text("Browtic 0.4.0", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Agentic Mobile Browser · Material 3 Expressive · Instant Downloader · Brave-style AdBlocker",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                checking = true
                statusText = null
                scope.launch {
                    val res = id.browtic.mobile.data.UpdateChecker.checkLatestRelease("0.4.0")
                    checking = false
                    res.onSuccess { info ->
                        updateInfo = info
                        statusText = if (info.hasUpdate) {
                            "Pembaruan tersedia: v${info.latestVersion}"
                        } else {
                            "Browtic 0.4.0 sudah versi terbaru!"
                        }
                    }.onFailure { err ->
                        statusText = err.message ?: "Gagal memeriksa pembaruan."
                    }
                }
            },
            enabled = !checking,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(if (checking) "Memeriksa…" else "Periksa pembaruan")
        }

        if (statusText != null) {
            Surface(
                color = if (updateInfo?.hasUpdate == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(statusText!!, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    updateInfo?.takeIf { it.hasUpdate }?.let { info ->
                        if (info.releaseNotes.isNotBlank()) {
                            Text(info.releaseNotes.take(280), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = { onOpenUrlExternal(info.releaseUrl) },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buka GitHub Release v${info.latestVersion}")
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenDemoQuiz)
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Checklist, null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Coba dua halaman soal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Demo lokal tanpa API key", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
