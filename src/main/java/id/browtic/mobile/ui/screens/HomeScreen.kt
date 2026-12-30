package id.browtic.mobile.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.browtic.mobile.data.AutopilotMode
import id.browtic.mobile.data.HomeShortcut
import id.browtic.mobile.data.SearchEngine
import id.browtic.mobile.ui.components.BrowticEmblem
import id.browtic.mobile.ui.components.SiteFaviconTile
import id.browtic.mobile.ui.theme.GeminiSweepColors

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    engine: SearchEngine,
    autopilotMode: AutopilotMode,
    isIncognito: Boolean,
    shortcuts: List<HomeShortcut>,
    favicons: Map<String, Bitmap>,
    reportsCount: Int,
    activeAgentCount: Int,
    voiceText: String?,
    onConsumeVoiceText: () -> Unit,
    onNavigate: (String) -> Unit,
    onPromptAi: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onOpenIncognito: () -> Unit,
    onOpenNormal: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenResults: () -> Unit,
    onOpenTabs: () -> Unit,
    onCycleAutopilot: () -> Unit,
    onTogglePinShortcut: (String) -> Unit,
    onDismissShortcut: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var aiMode by remember { mutableStateOf(false) }

    if (voiceText != null && voiceText.isNotEmpty()) {
        query = voiceText
        onConsumeVoiceText()
    }

    val pillBorderColor by animateColorAsState(
        targetValue = if (aiMode) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "pill_border"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(28.dp))

        // Editorial Brand Header
        if (isIncognito) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Mode Samaran",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Histori, cookie, dan data AI tidak disimpan.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        } else {
            BrowticEmblem(size = 56.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Browtic",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Browser Agentic · ${engine.label}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(28.dp))

        // Hero Floating Omnibox / AI Command Pill
        val submitAction = {
            val trimmed = query.trim()
            if (trimmed.isNotEmpty()) {
                query = ""
                if (aiMode && !isIncognito) onPromptAi(trimmed) else onNavigate(trimmed)
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(32.dp),
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .then(
                    if (aiMode) {
                        Modifier.border(
                            width = 2.dp,
                            brush = Brush.linearGradient(GeminiSweepColors),
                            shape = RoundedCornerShape(32.dp)
                        )
                    } else {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(32.dp))
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (aiMode) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        .clickable {
                            if (!isIncognito) aiMode = !aiMode
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (aiMode) Icons.Rounded.AutoAwesome else Icons.Rounded.Search,
                        contentDescription = if (aiMode) "Mode AI aktif" else "Aktifkan AI",
                        tint = if (aiMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Spacer(Modifier.width(10.dp))

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (aiMode) "Perintahkan AI di browser..." else "Telusuri ${engine.label} atau URL",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { submitAction() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (query.isBlank()) {
                    IconButton(onClick = onVoiceClick) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = "Suara",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(onClick = submitAction),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            contentDescription = "Kirim",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Quick Expressive Action Pills
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (!isIncognito) {
                QuickPill(
                    label = if (aiMode) "AI Aktif" else "Mode AI",
                    icon = Icons.Rounded.AutoAwesome,
                    selected = aiMode,
                    onClick = { aiMode = !aiMode }
                )
                QuickPill(
                    label = autopilotMode.label,
                    icon = null,
                    selected = false,
                    onClick = onCycleAutopilot
                )
            }
            QuickPill(
                label = if (isIncognito) "Tab Biasa" else "Samaran",
                icon = Icons.Rounded.VisibilityOff,
                selected = isIncognito,
                onClick = if (isIncognito) onOpenNormal else onOpenIncognito
            )
            QuickPill(
                label = "Download",
                icon = Icons.Rounded.Download,
                selected = false,
                onClick = onOpenDownloads
            )
            if (reportsCount > 0 && !isIncognito) {
                QuickPill(
                    label = "Hasil AI ($reportsCount)",
                    icon = Icons.Rounded.AutoStories,
                    selected = false,
                    onClick = onOpenResults
                )
            }
        }

        if (activeAgentCount > 0 && !isIncognito) {
            Spacer(Modifier.height(14.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenTabs)
                    .border(1.4.dp, Brush.linearGradient(GeminiSweepColors), RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = "$activeAgentCount agen AI sedang bekerja paralel. Ketuk untuk lihat tab.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Auto-Frequent Shortcuts Card with Real Fetched Favicons
        if (!isIncognito && shortcuts.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 18.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sering Dikunjungi",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Otomatis",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(14.dp))

                    val rows = shortcuts.chunked(4)
                    rows.forEachIndexed { rIdx, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            rowItems.forEach { sc ->
                                var menuOpen by remember { mutableStateOf(false) }
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .combinedClickable(
                                                onClick = { onNavigate(sc.url) },
                                                onLongClick = { menuOpen = true }
                                            )
                                            .padding(horizontal = 4.dp, vertical = 8.dp)
                                    ) {
                                        Box {
                                            SiteFaviconTile(
                                                favicon = favicons[sc.host],
                                                host = sc.host,
                                                title = sc.title,
                                                size = 48.dp,
                                                cornerRadius = 16.dp
                                            )
                                            if (sc.pinned) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .align(Alignment.TopEnd)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.PushPin,
                                                        null,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(7.dp))
                                        Text(
                                            text = sc.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text(if (sc.pinned) "Lepas sematan" else "Sematkan") },
                                            onClick = { menuOpen = false; onTogglePinShortcut(sc.host) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Hapus dari beranda") },
                                            onClick = { menuOpen = false; onDismissShortcut(sc.host) }
                                        )
                                    }
                                }
                            }
                            repeat(4 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                        if (rIdx < rows.lastIndex) Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
