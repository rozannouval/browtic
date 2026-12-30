package id.browtic.mobile.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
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
import id.browtic.mobile.ui.components.SiteFaviconTile

/**
 * Pure Google Chrome / Pixel Material 3 Home Screen:
 * generous whitespace, effortless single omnibox, quiet tonal pills, clean circular favicons.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    engine: SearchEngine,
    autopilotMode: AutopilotMode,
    isIncognito: Boolean,
    shortcuts: List<HomeShortcut>,
    favicons: Map<String, Bitmap>,
    chatCount: Int,
    voiceText: String?,
    onConsumeVoiceText: () -> Unit,
    onNavigate: (String) -> Unit,
    onPromptAi: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onOpenIncognito: () -> Unit,
    onOpenNormal: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenChat: () -> Unit,
    onTogglePinShortcut: (String) -> Unit,
    onDismissShortcut: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var aiMode by remember { mutableStateOf(false) }

    if (!voiceText.isNullOrEmpty()) {
        query = voiceText
        onConsumeVoiceText()
    }

    val submit = {
        val clean = query.trim()
        if (clean.isNotEmpty()) {
            query = ""
            if (aiMode && !isIncognito) onPromptAi(clean) else onNavigate(clean)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(64.dp))

        if (isIncognito) {
            Icon(
                Icons.Rounded.VisibilityOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Tab samaran",
                fontSize = 26.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Histori dan cookie tidak disimpan.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = if (engine == SearchEngine.CUSTOM) "Browtic" else engine.label,
                fontSize = 42.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = (-1.2).sp,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(Modifier.height(36.dp))

        // Single pure Google Chrome pill omnibox (Voice + AI toggle cleanly embedded)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (aiMode) Icons.Rounded.AutoAwesome else Icons.Rounded.Search,
                    contentDescription = null,
                    tint = if (aiMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (aiMode) "Minta AI lakukan tugas…" else "Telusuri atau ketik URL",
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
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { submit() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (query.isBlank()) {
                    IconButton(onClick = onVoiceClick, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Mic, "Suara", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    if (!isIncognito) {
                        IconButton(
                            onClick = { aiMode = !aiMode },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (aiMode) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = "Mode AI",
                                tint = if (aiMode) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(onClick = submit),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, "Kirim", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Quiet Google-style single row chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            if (!isIncognito) {
                QuietChip(
                    label = if (aiMode) "AI · ${autopilotMode.label}" else "Mode AI",
                    icon = Icons.Rounded.AutoAwesome,
                    selected = aiMode,
                    onClick = { aiMode = !aiMode }
                )
            }
            QuietChip(
                label = if (isIncognito) "Biasa" else "Samaran",
                icon = Icons.Rounded.VisibilityOff,
                selected = isIncognito,
                onClick = if (isIncognito) onOpenNormal else onOpenIncognito
            )
            QuietChip(
                label = "Download",
                icon = Icons.Rounded.Download,
                selected = false,
                onClick = onOpenDownloads
            )
            if (!isIncognito && chatCount > 0) {
                QuietChip(
                    label = "Chat",
                    icon = Icons.Rounded.Forum,
                    selected = false,
                    onClick = onOpenChat
                )
            }
        }

        Spacer(Modifier.height(32.dp))

        // Pure Chrome Circular Favicon Grid
        if (!isIncognito && shortcuts.isNotEmpty()) {
            val rows = shortcuts.chunked(4)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                rows.forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        rowItems.forEach { sc ->
                            var menuOpen by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .combinedClickable(
                                            onClick = { onNavigate(sc.url) },
                                            onLongClick = { menuOpen = true }
                                        )
                                        .padding(vertical = 6.dp, horizontal = 4.dp)
                                ) {
                                    Box {
                                        SiteFaviconTile(
                                            favicon = favicons[sc.host],
                                            host = sc.host,
                                            title = sc.title,
                                            size = 48.dp,
                                            cornerRadius = 24.dp
                                        )
                                        if (sc.pinned) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(8.dp))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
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
                                        text = { Text("Hapus shortcut") },
                                        onClick = { menuOpen = false; onDismissShortcut(sc.host) }
                                    )
                                }
                            }
                        }
                        repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuietChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .height(36.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                icon,
                null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
