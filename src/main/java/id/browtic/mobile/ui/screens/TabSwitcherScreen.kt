package id.browtic.mobile.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import id.browtic.mobile.browser.BrowserTabUi
import id.browtic.mobile.ui.components.BrowticEmblem
import id.browtic.mobile.ui.components.SiteFaviconTile
import id.browtic.mobile.ui.theme.BrowticMotion
import id.browtic.mobile.ui.theme.GeminiSweepColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TabSwitcherScreen(
    tabs: List<BrowserTabUi>,
    activeTabId: Int,
    isIncognito: Boolean,
    reduceMotion: Boolean,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onNewTab: () -> Unit,
    onSwitchNormal: () -> Unit,
    onSwitchPrivate: () -> Unit,
    onDismiss: () -> Unit
) {
    val groups = remember(tabs) { tabs.map { it.group }.filter { it.isNotBlank() }.distinct() }
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    val visibleTabs = remember(tabs, selectedGroup) {
        if (selectedGroup == null) tabs else tabs.filter { it.group == selectedGroup }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewTab,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("Tab baru") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Clean minimal Google Chrome Android M3 top switcher bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onNewTab) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tab baru")
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        ModeSegment(
                            label = if (!isIncognito) "${tabs.size}" else "Biasa",
                            icon = Icons.Rounded.Public,
                            selected = !isIncognito,
                            onClick = onSwitchNormal,
                            modifier = Modifier.width(88.dp)
                        )
                        ModeSegment(
                            label = "",
                            icon = Icons.Rounded.VisibilityOff,
                            selected = isIncognito,
                            onClick = onSwitchPrivate,
                            modifier = Modifier.width(58.dp)
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                }
            }

            if (groups.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedGroup == null,
                            onClick = { selectedGroup = null },
                            label = { Text("Semua") }
                        )
                    }
                    items(groups) { g ->
                        FilterChip(
                            selected = selectedGroup == g,
                            onClick = { selectedGroup = if (selectedGroup == g) null else g },
                            label = { Text(g) }
                        )
                    }
                }
            }

            Text(
                text = "Geser kartu ke samping untuk menutup tab",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleTabs, key = { it.id }) { tab ->
                    SwipeableTabCard(
                        tab = tab,
                        isSelected = tab.id == activeTabId,
                        reduceMotion = reduceMotion,
                        onSelect = { onSelectTab(tab.id) },
                        onClose = { onCloseTab(tab.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            if (label.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SwipeableTabCard(
    tab: BrowserTabUi,
    isSelected: Boolean,
    reduceMotion: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val offsetX = remember { Animatable(0f) }
    val swipeThreshold = 190f
    val progress = (abs(offsetX.value) / swipeThreshold).coerceIn(0f, 1f)

    val infinite = rememberInfiniteTransition(label = "tab_agent_ring")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart),
        label = "tab_phase"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.76f)
    ) {
        // Subtle red reveal indicator behind card while dragging
        if (abs(offsetX.value) > 12f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = (0.35f + progress * 0.65f))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Tutup tab",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        val borderModifier = when {
            tab.agentBadge.isActive -> Modifier.border(
                width = 2.4.dp,
                brush = Brush.linearGradient(
                    colors = if (reduceMotion) GeminiSweepColors
                    else GeminiSweepColors.drop((phase * 4).toInt()) + GeminiSweepColors.take((phase * 4).toInt())
                ),
                shape = RoundedCornerShape(22.dp)
            )
            isSelected -> Modifier.border(
                width = 2.2.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(22.dp)
            )
            else -> Modifier.border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(22.dp)
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(22.dp),
            tonalElevation = if (isSelected) 4.dp else 1.dp,
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .rotate(offsetX.value * 0.028f)
                .alpha((1f - progress * 0.55f).coerceIn(0.35f, 1f))
                .then(borderModifier)
                .pointerInput(tab.id) {
                    detectHorizontalDragGestures(
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(0f, BrowticMotion.expressiveSpring()) }
                        },
                        onDragEnd = {
                            if (abs(offsetX.value) >= swipeThreshold) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val target = if (offsetX.value > 0) 700f else -700f
                                scope.launch {
                                    offsetX.animateTo(target, tween(160))
                                    onClose()
                                }
                            } else {
                                scope.launch { offsetX.animateTo(0f, BrowticMotion.expressiveSpring()) }
                            }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                        }
                    )
                }
                .clickable(onClick = onSelect)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Card header: favicon + title + X button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    SiteFaviconTile(
                        favicon = tab.favicon,
                        host = tab.displayHost,
                        title = tab.title,
                        size = 20.dp,
                        cornerRadius = 6.dp
                    )
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Tutup tab",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Real live Webpage Thumbnail preview!
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    val thumb = tab.thumbnail
                    when {
                        thumb != null -> {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = tab.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        tab.isHome -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                BrowticEmblem(size = 44.dp)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Beranda",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                SiteFaviconTile(
                                    favicon = tab.favicon,
                                    host = tab.displayHost,
                                    title = tab.title,
                                    size = 52.dp,
                                    cornerRadius = 16.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    tab.displayHost,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Active Agent live status pill overlaid cleanly at bottom of card thumbnail
                    if (tab.agentBadge.isActive) {
                        Surface(
                            color = Color(0xCC0D0E1B),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF5CE1E6), modifier = Modifier.size(12.dp))
                                Text(
                                    text = tab.agentBadge.shortStatus.ifBlank { "AI aktif" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else if (tab.group.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                        ) {
                            Text(
                                tab.group,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
