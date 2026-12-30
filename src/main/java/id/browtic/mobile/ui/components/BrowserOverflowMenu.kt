package id.browtic.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * Redesigned Google Chrome / Pixel Material 3 overflow menu:
 * - Soft pill quick-action strip at the top
 * - Clean monochrome icons with zero loud background blocks
 * - Side-by-side compact page AI actions (Kerjakan soal + Ringkas halaman)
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
    autopilotLabel: String,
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
        offset = DpOffset(x = (-6).dp, y = 4.dp),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier.width(288.dp)
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            // Top Chrome quick-action strip inside a soft tonal pill
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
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
            }

            if (!isIncognito) {
                MenuRow(
                    label = "Agentic AI",
                    icon = Icons.Rounded.AutoAwesome,
                    iconTint = MaterialTheme.colorScheme.primary,
                    badge = autopilotLabel
                ) { onDismiss(); onOpenAiPrompt() }

                if (hasOpenPage) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactActionPill(
                            label = "Kerjakan soal",
                            icon = Icons.Rounded.Checklist,
                            modifier = Modifier.weight(1f),
                            onClick = { onDismiss(); onSolveQuiz() }
                        )
                        CompactActionPill(
                            label = "Ringkas",
                            icon = Icons.Rounded.Summarize,
                            modifier = Modifier.weight(1f),
                            onClick = { onDismiss(); onSummarize() }
                        )
                    }
                }

                MenuRow(
                    label = "Chat AI",
                    icon = Icons.Rounded.Forum,
                    badge = if (chatCount > 0) "$chatCount" else null
                ) { onDismiss(); onOpenChat() }

                MenuDivider()
            }

            MenuRow("Tab baru", Icons.Rounded.Add) { onDismiss(); onNewTab() }
            MenuRow("Tab samaran baru", Icons.Rounded.VisibilityOff) { onDismiss(); onNewPrivateTab() }
            MenuRow("Kelompokkan tab", Icons.Rounded.CreateNewFolder) { onDismiss(); onGroupTab() }

            MenuDivider()

            if (hasOpenPage) {
                MenuRow("Cari di halaman", Icons.Rounded.FindInPage) { onDismiss(); onFindInPage() }
            }
            MenuRow("Download", Icons.Rounded.Download) { onDismiss(); onOpenDownloads() }
            if (!isIncognito) {
                MenuRow("Histori", Icons.Rounded.History) { onDismiss(); onOpenHistory() }
                MenuRow("Bookmark", Icons.Rounded.Bookmark) { onDismiss(); onOpenBookmarks() }
            }
            MenuRow("Hapus data", Icons.Rounded.DeleteSweep) { onDismiss(); onOpenClearData() }

            MenuDivider()

            MenuRow(
                label = "Pemblokir iklan",
                icon = Icons.Rounded.Shield,
                iconTint = if (adBlockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                badge = if (adBlockEnabled) "ON · $blockedAdsCount" else "OFF",
                badgeActive = adBlockEnabled
            ) { onToggleAdBlock() }
            MenuRow("Setelan", Icons.Rounded.Settings) { onDismiss(); onOpenSettings() }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
    )
}

@Composable
private fun CompactActionPill(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .height(40.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    icon: ImageVector,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    badge: String? = null,
    badgeActive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!badge.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (badgeActive) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = if (badgeActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
