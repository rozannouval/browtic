package id.browtic.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserMenuSheet(
    canGoBack: Boolean,
    canGoForward: Boolean,
    hasOpenPage: Boolean,
    isBookmarked: Boolean,
    isIncognito: Boolean,
    reportsCount: Int,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onBookmark: () -> Unit,
    onShare: () -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onGroupTab: () -> Unit,
    onOpenAiPrompt: () -> Unit,
    onSolveQuiz: () -> Unit,
    onSummarize: () -> Unit,
    onOpenResults: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenClearData: () -> Unit,
    onOpenSettings: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 26.dp)
        ) {
            // Top Chrome-style quick toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = { onDismiss(); onBack() }, enabled = canGoBack) {
                    Icon(Icons.Rounded.ArrowBack, "Kembali")
                }
                IconButton(onClick = { onDismiss(); onForward() }, enabled = canGoForward) {
                    Icon(Icons.Rounded.ArrowForward, "Maju")
                }
                IconButton(onClick = { onDismiss(); onReload() }, enabled = hasOpenPage) {
                    Icon(Icons.Rounded.Refresh, "Muat ulang")
                }
                IconButton(onClick = { onDismiss(); onBookmark() }, enabled = hasOpenPage && !isIncognito) {
                    Icon(
                        if (isBookmarked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        "Bookmark",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = { onDismiss(); onShare() }, enabled = hasOpenPage) {
                    Icon(Icons.Rounded.Share, "Bagikan")
                }
            }

            // Expressive Agentic AI Hero Card inside Menu
            if (!isIncognito) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        MenuRow("Agentic AI (Perintah Langsung)", Icons.Rounded.AutoAwesome, accent = true) {
                            onDismiss(); onOpenAiPrompt()
                        }
                        if (hasOpenPage) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onDismiss(); onSolveQuiz() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Checklist, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text("Kerjakan soal", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onDismiss(); onSummarize() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Summarize, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text("Ringkas", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                        if (reportsCount > 0) {
                            MenuRow("Hasil AI ($reportsCount)", Icons.Rounded.AutoStories) {
                                onDismiss(); onOpenResults()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            MenuRow("Tab baru", Icons.Rounded.Add) { onDismiss(); onNewTab() }
            MenuRow("Tab samaran baru", Icons.Rounded.VisibilityOff) { onDismiss(); onNewPrivateTab() }
            MenuRow("Tambahkan tab ke grup", Icons.Rounded.CreateNewFolder) { onDismiss(); onGroupTab() }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

            MenuRow("Download", Icons.Rounded.Download) { onDismiss(); onOpenDownloads() }
            if (!isIncognito) {
                MenuRow("Histori", Icons.Rounded.History) { onDismiss(); onOpenHistory() }
                MenuRow("Bookmark", Icons.Rounded.Bookmark) { onDismiss(); onOpenBookmarks() }
            }
            MenuRow("Hapus data penjelajahan", Icons.Rounded.DeleteSweep) { onDismiss(); onOpenClearData() }
            MenuRow("Setelan", Icons.Rounded.Settings) { onDismiss(); onOpenSettings() }
        }
    }
}

@Composable
private fun MenuRow(
    title: String,
    icon: ImageVector,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(22.dp)
                .then(
                    if (accent) Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                    else Modifier
                )
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}
