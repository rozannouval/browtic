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
            .padding(horizontal = 20.dp)
            .padding(bottom = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(52.dp))

        // Calm, iconic Chrome/Pixel wordmark (zero clutter, zero AI-slop)
        if (isIncognito) {
            Icon(
                Icons.Rounded.VisibilityOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Tab samaran",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Aktivitas tidak disimpan di perangkat ini.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = if (engine == SearchEngine.CUSTOM) "Browtic" else engine.label,
                fontSize = 44.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-1.6).sp,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(Modifier.height(34.dp))

        // Authentic Pixel/Chrome Search Pill (tonal elevation, calm & tactile)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(999.dp),
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (!isIncognito) aiMode = !aiMode },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (aiMode) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.0f)
                        )
                ) {
                    Icon(
                        imageVector = if (aiMode) Icons.Rounded.AutoAwesome else Icons.Rounded.Search,
                        contentDescription = "Mode AI",
                        tint = if (aiMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(Modifier.width(4.dp))

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (aiMode) "Beri perintah ke AI…" else "Telusuri atau ketik URL",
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
                    IconButton(onClick = onVoiceClick) {
                        Icon(Icons.Rounded.Mic, "Suara", tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            "Buka",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Quiet, balanced quick actions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isIncognito) {
                HomeActionButton(
                    label = if (aiMode) "AI Aktif (${autopilotMode.label})" else "Mode AI",
                    icon = Icons.Rounded.AutoAwesome,
                    active = aiMode,
                    onClick = { aiMode = !aiMode },
                    modifier = Modifier.weight(1f)
                )
            }
            HomeActionButton(
                label = if (isIncognito) "Biasa" else "Samaran",
                icon = Icons.Rounded.VisibilityOff,
                active = isIncognito,
                onClick = if (isIncognito) onOpenNormal else onOpenIncognito,
                modifier = Modifier.weight(1f)
            )
            HomeActionButton(
                label = "Download",
                icon = Icons.Rounded.Download,
                active = false,
                onClick = onOpenDownloads,
                modifier = Modifier.weight(1f)
            )
        }

        if (!isIncognito && chatCount > 0) {
            Spacer(Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenChat)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Forum, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        "Lanjutkan percakapan di Chat AI ($chatCount pesan)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        // Auto-Frequent Shortcuts (clean borderless Chrome-like 4x2 grid)
        if (!isIncognito && shortcuts.isNotEmpty()) {
            val rows = shortcuts.chunked(4)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                        .padding(vertical = 8.dp, horizontal = 4.dp)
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
                                                    .size(15.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(9.dp))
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
private fun HomeActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier.height(40.dp).clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(
                icon,
                null,
                tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
