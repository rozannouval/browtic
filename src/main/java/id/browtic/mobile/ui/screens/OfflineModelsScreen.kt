package id.browtic.mobile.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.browtic.mobile.data.DownloadStore
import id.browtic.mobile.data.LocalLlmEngine
import id.browtic.mobile.data.LocalModelCatalog
import id.browtic.mobile.data.LocalModelSpec
import id.browtic.mobile.data.LocalModelsUiState
import id.browtic.mobile.ui.components.ExpressiveGroupedColumn
import id.browtic.mobile.ui.components.ExpressiveSectionTitle
import id.browtic.mobile.ui.components.ExpressiveSettingRow
import id.browtic.mobile.ui.theme.expressiveItemShape

@Composable
fun OfflineModelsScreen(
    uiState: LocalModelsUiState,
    onStartDownload: (LocalModelSpec) -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteModel: (String) -> Unit,
    onUseForAllRoles: (String) -> Unit,
    onImportUri: (android.net.Uri) -> Unit
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportUri(uri)
    }

    val catalog = LocalModelCatalog.models
    val hasCustom = LocalModelCatalog.CUSTOM_IMPORT_ID in uiState.downloadedIds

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
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Rounded.Memory, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Engine LiteRT-LM Offline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    Text(
                        "Tanpa API key & tanpa limit harian. Untuk Pixel 7 (8 GB RAM), paling ideal memilih Gemma 3 1B atau Qwen 3.5 2B.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uiState.loadedModelId != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Aktif di memori: ${uiState.loadedModelId} (${uiState.activeBackend})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        ExpressiveSectionTitle("Model Resmi (Ungated · LiteRT-LM)")
        ExpressiveGroupedColumn(itemCount = catalog.size) { idx, shape ->
            val spec = catalog[idx]
            val downloaded = spec.id in uiState.downloadedIds
            val activeDl = uiState.activeDownload?.takeIf { it.modelId == spec.id }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = shape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spec.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "${spec.sizeLabel} · ${spec.badge}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (spec.recommendedFor8Gb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (downloaded) {
                            Icon(Icons.Rounded.CheckCircle, "Terpasang", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(spec.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (activeDl != null) {
                        Spacer(Modifier.height(10.dp))
                        val progress = if (activeDl.totalBytes > 0L) (activeDl.bytesDownloaded.toFloat() / activeDl.totalBytes).coerceIn(0f, 1f) else null
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp))
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "${LocalLlmEngine.formatSize(activeDl.bytesDownloaded)}" +
                                    (if (activeDl.totalBytes > 0L) " / ${LocalLlmEngine.formatSize(activeDl.totalBytes)}" else "") +
                                    " · ${DownloadStore.formatSpeed(activeDl.speedBps)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            AssistChip(
                                onClick = onCancelDownload,
                                label = { Text("Batal") },
                                leadingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(16.dp)) }
                            )
                        }
                    } else {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (downloaded) {
                                Button(
                                    onClick = { onUseForAllRoles(LocalModelCatalog.virtualModelId(spec.id)) },
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("Gunakan")
                                }
                                IconButton(onClick = { onDeleteModel(spec.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Hapus model", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                AssistChip(
                                    onClick = { onStartDownload(spec) },
                                    enabled = uiState.activeDownload == null,
                                    label = { Text("Unduh (${spec.sizeLabel})") },
                                    leadingIcon = { Icon(Icons.Rounded.Download, null, Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
                }
            }
        }

        ExpressiveSectionTitle("Model Kustom")
        ExpressiveGroupedColumn(itemCount = if (hasCustom) 2 else 1) { idx, shape ->
            if (idx == 0) {
                ExpressiveSettingRow(
                    title = "Impor file .litertlm",
                    subtitle = "Pilih file model yang sudah diunduh ke penyimpanan HP",
                    icon = Icons.Rounded.FolderOpen,
                    shape = shape,
                    onClick = { picker.launch(arrayOf("*/*")) }
                )
            } else {
                ExpressiveSettingRow(
                    title = "Model Lokal Impor",
                    subtitle = "Ketuk untuk dipakai di semua tugas AI",
                    icon = Icons.Rounded.CheckCircle,
                    trailingContent = {
                        IconButton(onClick = { onDeleteModel(LocalModelCatalog.CUSTOM_IMPORT_ID) }) {
                            Icon(Icons.Rounded.DeleteOutline, "Hapus")
                        }
                    },
                    shape = shape,
                    onClick = { onUseForAllRoles(LocalModelCatalog.virtualModelId(LocalModelCatalog.CUSTOM_IMPORT_ID)) }
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}
