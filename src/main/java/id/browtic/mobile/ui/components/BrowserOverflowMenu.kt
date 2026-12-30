package id.browtic.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * Chrome-style anchored overflow dropdown menu attached directly to the ⋮ toolbar button.
 */
@Composable
fun BrowserOverflowMenu(
    expanded: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    hasOpenPage: Boolean,
    isBookmarked: Boolean,
    isIncognito: Boolean,
    adBlockEnabled: Boolean,
    blockedAdsCount: Int,
    chatCount: Int,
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
    onOpenChat: () -> Unit,
    onFindInPage: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenClearData: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onOpenSettings: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = DpOffset(x = (-6).dp, y = (-4).dp),
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        modifier = Modifier.width(272.dp)
    ) {
        // Top 5 Chrome-style quick navigation icon row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            IconButton(onClick = { onDismiss(); onBack() }, enabled = canGoBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { onDismiss(); onForward() }, enabled = canGoForward, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Maju", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { onDismiss(); onReload() }, enabled = hasOpenPage, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.Refresh, "Muat ulang", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { onDismiss(); onBookmark() }, enabled = hasOpenPage && !isIncognito, modifier = Modifier.size(40.dp)) {
                Icon(
                    if (isBookmarked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    "Bookmark",
                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = { onDismiss(); onShare() }, enabled = hasOpenPage, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.Share, "Bagikan", modifier = Modifier.size(20.dp))
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = 4.dp))

        DropdownRow("Tab baru", Icons.Rounded.Add) { onDismiss(); onNewTab() }
        DropdownRow("Tab samaran baru", Icons.Rounded.VisibilityOff) { onDismiss(); onNewPrivateTab() }
        DropdownRow("Tambahkan ke grup", Icons.Rounded.CreateNewFolder) { onDismiss(); onGroupTab() }

        if (!isIncognito) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = 4.dp))
            DropdownRow("Agentic AI", Icons.Rounded.AutoAwesome, highlight = true) { onDismiss(); onOpenAiPrompt() }
            if (hasOpenPage) {
                DropdownRow("Kerjakan soal", Icons.Rounded.Checklist) { onDismiss(); onSolveQuiz() }
                DropdownRow("Ringkas halaman", Icons.Rounded.Summarize) { onDismiss(); onSummarize() }
            }
            DropdownRow(
                label = if (chatCount > 0) "Chat & Hasil AI ($chatCount)" else "Chat & Hasil AI",
                icon = Icons.Rounded.Forum
            ) { onDismiss(); onOpenChat() }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = 4.dp))

        if (hasOpenPage) {
            DropdownRow("Cari di halaman", Icons.Rounded.FindInPage) { onDismiss(); onFindInPage() }
        }
        DropdownRow("Download", Icons.Rounded.Download) { onDismiss(); onOpenDownloads() }
        if (!isIncognito) {
            DropdownRow("Histori", Icons.Rounded.History) { onDismiss(); onOpenHistory() }
            DropdownRow("Bookmark", Icons.Rounded.Bookmark) { onDismiss(); onOpenBookmarks() }
        }
        DropdownRow("Hapus data penjelajahan", Icons.Rounded.DeleteSweep) { onDismiss(); onOpenClearData() }
        DropdownRow(
            label = if (adBlockEnabled) "Blokir iklan: ON ($blockedAdsCount)" else "Blokir iklan: OFF",
            icon = Icons.Rounded.Shield,
            trailingAccent = adBlockEnabled
        ) { onToggleAdBlock() }
        DropdownRow("Setelan", Icons.Rounded.Settings) { onDismiss(); onOpenSettings() }
    }
}

@Composable
private fun DropdownRow(
    label: String,
    icon: ImageVector,
    highlight: Boolean = false,
    trailingAccent: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlight) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                highlight || trailingAccent -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
