package id.browtic.mobile.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import id.browtic.mobile.data.DownloadItem
import id.browtic.mobile.data.DownloadStatus
import id.browtic.mobile.ui.flutter.BrowserPane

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
    val data = remember(items) {
        mapOf("page" to "downloads", "items" to items.map { item ->
            mapOf(
                "id" to item.id, "name" to item.fileName, "domain" to item.domain,
                "status" to item.status.name, "done" to item.bytesDownloaded,
                "total" to item.totalBytes, "speed" to item.speedBytesPerSec,
                "error" to item.errorMessage
            )
        })
    }
    BrowserPane(data, emptyMap()) { action, id ->
        val item = items.find { it.id == id }
        if (action == "back") onBack()
        else if (item != null) {
            when (item.status) {
                DownloadStatus.COMPLETED -> when (action) {
                    "open" -> onOpen(item)
                    "share" -> onShare(item)
                    "remove" -> onDelete(item)
                    else -> Unit
                }
                DownloadStatus.FAILED -> when (action) {
                    "retry" -> onRetry(item)
                    "remove" -> onDelete(item)
                    else -> Unit
                }
                else -> if (action == "cancel") onCancel(item)
            }
        }
    }
}
