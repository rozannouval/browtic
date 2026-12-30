package id.browtic.mobile.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.browtic.mobile.agent.PendingAutopilotApproval
import id.browtic.mobile.data.PendingDownload

@Composable
fun DownloadConfirmDialog(
    pending: PendingDownload,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val sizeText = if (pending.contentLength > 0L) {
        val mb = pending.contentLength / (1024.0 * 1024.0)
        if (mb >= 1.0) "%.1f MB".format(mb) else "${(pending.contentLength / 1024L).coerceAtLeast(1)} KB"
    } else "Ukuran tidak diketahui"

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = { Icon(Icons.Rounded.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Unduh file ini?") },
        text = {
            Column {
                Text(
                    text = pending.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Sumber: ${pending.domain}\nPerkiraan ukuran: $sizeText\n\nFile akan disimpan di folder Download dan bisa dipantau dari menu Download di dalam Browtic.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        confirmButton = {
            Button(onClick = onConfirm, shape = RoundedCornerShape(999.dp)) {
                Text("Unduh")
            }
        }
    )
}

@Composable
fun AutopilotApprovalDialog(
    approval: PendingAutopilotApproval,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Jalankan Agen AI?") },
        text = {
            Column {
                Text(
                    text = "“${approval.prompt}”",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = approval.summary + "\n\nAnda dapat mengatur mode persetujuan (Tanya Dulu / Otomatis / Turbo) di Setelan → Agentic AI.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        confirmButton = {
            Button(onClick = approval.onApprove, shape = RoundedCornerShape(999.dp)) {
                Text("Jalankan")
            }
        }
    )
}
