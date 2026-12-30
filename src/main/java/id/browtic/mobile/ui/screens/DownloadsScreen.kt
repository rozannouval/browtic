package id.browtic.mobile.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.browtic.mobile.data.DownloadItem
import id.browtic.mobile.data.DownloadStatus
import id.browtic.mobile.data.DownloadStore
import id.browtic.mobile.ui.theme.expressiveItemShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    items: List<DownloadItem>,
    onBack: () -> Unit,
    onOpen: (DownloadItem) -> Unit,
    onShare: (DownloadItem) -> Unit,
    onCancel: (DownloadItem) -> Unit,
    onRetry: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var filter by remember { mutableStateOf("Semua") }
    val filtered = remember(items, filter) {
        when (filter) {
            "Berjalan" -> items.filter { it.status == DownloadStatus.PENDING || it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PAUSED }
            "Selesai" -> items.filter { it.status == DownloadStatus.COMPLETED }
            else -> items
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = { Text("Download") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Semua", "Berjalan", "Selesai").forEach { label ->
                    FilterChip(selected = filter == label, onClick = { filter = label }, label = { Text(label) })
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Icon(Icons.Rounded.Download, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Belum ada unduhan", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "File yang diunduh manual atau lewat agen AI tampil dan berjalan langsung di sini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(filtered, key = { _, it -> it.id }) { idx, item ->
                        DownloadRowCard(
                            item = item,
                            shape = expressiveItemShape(idx, filtered.size),
                            onOpen = { onOpen(item) },
                            onShare = { onShare(item) },
                            onCancel = { onCancel(item) },
                            onRetry = { onRetry(item) },
                            onDelete = { onDelete(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRowCard(
    item: DownloadItem,
    shape: Shape,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val active = item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.PENDING || item.status == DownloadStatus.PAUSED
    val progress = if (item.totalBytes > 0L) (item.bytesDownloaded.toFloat() / item.totalBytes).coerceIn(0f, 1f) else null

    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = shape, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(
                    imageVector = fileIconFor(item.fileName, item.mimeType),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.fileName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = buildString {
                            append(item.domain)
                            append(" · ")
                            append(
                                when (item.status) {
                                    DownloadStatus.PENDING -> "Menghubungkan…"
                                    DownloadStatus.RUNNING -> buildString {
                                        append(formatSize(item.bytesDownloaded))
                                        if (item.totalBytes > 0) {
                                            append(" / ${formatSize(item.totalBytes)}")
                                            append(" · ${(item.bytesDownloaded * 100 / item.totalBytes).coerceIn(0, 100)}%")
                                        }
                                        if (item.speedBytesPerSec > 0) append(" · ${DownloadStore.formatSpeed(item.speedBytesPerSec)}")
                                    }
                                    DownloadStatus.PAUSED -> "Dijeda"
                                    DownloadStatus.COMPLETED -> if (item.totalBytes > 0) "Selesai · ${formatSize(item.totalBytes)}" else "Selesai"
                                    DownloadStatus.FAILED -> item.errorMessage.ifBlank { "Gagal" }
                                }
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, "Hapus", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (active) {
                Spacer(Modifier.height(10.dp))
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)))
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)))
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (item.status) {
                    DownloadStatus.COMPLETED -> {
                        AssistChip(onClick = onOpen, label = { Text("Buka") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp)) })
                        AssistChip(onClick = onShare, label = { Text("Bagikan") }, leadingIcon = { Icon(Icons.Rounded.Share, null, Modifier.size(16.dp)) })
                    }
                    DownloadStatus.FAILED -> {
                        AssistChip(onClick = onRetry, label = { Text("Ulangi") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp)) })
                    }
                    else -> {
                        AssistChip(onClick = onCancel, label = { Text("Batal") })
                    }
                }
            }
        }
    }
}

private fun fileIconFor(name: String, mime: String): ImageVector {
    val l = "$name $mime".lowercase()
    return when {
        Regex("\\.(mp4|mkv|avi|webm)|video").containsMatchIn(l) -> Icons.Rounded.VideoFile
        Regex("\\.(mp3|flac|m4a|wav)|audio").containsMatchIn(l) -> Icons.Rounded.AudioFile
        Regex("\\.(jpg|jpeg|png|webp|gif)|image").containsMatchIn(l) -> Icons.Rounded.Image
        Regex("\\.(zip|rar|7z|tar)").containsMatchIn(l) -> Icons.Rounded.FolderZip
        Regex("\\.apk|android").containsMatchIn(l) -> Icons.Rounded.Android
        else -> Icons.Rounded.Description
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) "%.1f MB".format(mb) else "${(bytes / 1024L).coerceAtLeast(1)} KB"
}
