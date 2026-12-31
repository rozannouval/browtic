package id.browtic.mobile.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.browtic.mobile.agent.AgentHudMode
import id.browtic.mobile.agent.TabAgentSessionState
import id.browtic.mobile.ui.theme.BrowticMotion
import id.browtic.mobile.ui.theme.GeminiSweepColors

/**
 * 3-Mode Collapsible Agent HUD:
 * - EXPANDED: full Pixel M3 Expressive status card with Pause, Minimize-to-Orb, Hide, and Stop
 * - MINIMIZED_ORB: compact floating circular icon with rotating Gemini gradient border (tap to expand, long-press to hide)
 * - HIDDEN: invisible (only the navbar GeminiTabsIcon rotating border stays active)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AgentHudOverlay(
    session: TabAgentSessionState?,
    hudMode: AgentHudMode,
    reduceMotion: Boolean,
    onSetHudMode: (AgentHudMode) -> Unit,
    onTogglePause: () -> Unit,
    onSendReply: (String) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = session != null && hudMode != AgentHudMode.HIDDEN,
        enter = fadeIn(tween(180)) + scaleIn(BrowticMotion.expressiveSpring(), initialScale = 0.88f),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.88f),
        modifier = modifier
    ) {
        if (session == null) return@AnimatedVisibility

        AnimatedContent(
            targetState = hudMode,
            transitionSpec = {
                (scaleIn(BrowticMotion.expressiveSpring(), 0.78f) + fadeIn(tween(160))) togetherWith
                    (scaleOut(tween(110), 0.82f) + fadeOut(tween(110)))
            },
            label = "hud_mode"
        ) { mode ->
            when (mode) {
                AgentHudMode.MINIMIZED_ORB -> {
                    val infinite = rememberInfiniteTransition(label = "orb_ring")
                    val rot by infinite.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing), RepeatMode.Restart),
                        label = "orb_angle"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 16.dp, bottom = 18.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = { onSetHudMode(AgentHudMode.EXPANDED) },
                                    onLongClick = { onSetHudMode(AgentHudMode.HIDDEN) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = CircleShape,
                                shadowElevation = 8.dp,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (session.isPaused) Icons.Rounded.Pause else Icons.Rounded.AutoAwesome,
                                        contentDescription = "Perluas status AI (tahan untuk sembunyikan)",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Canvas(modifier = Modifier.size(52.dp)) {
                                val angle = if (reduceMotion || session.isPaused) 0f else rot
                                rotate(angle) {
                                    drawCircle(
                                        brush = Brush.sweepGradient(GeminiSweepColors),
                                        style = Stroke(width = 2.8.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }

                AgentHudMode.EXPANDED -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(28.dp),
                        tonalElevation = 6.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!session.isPaused) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    val countSuffix = when {
                                        session.targetCount > 0 -> " · ${session.verifiedCount}/${session.targetCount}"
                                        session.maxSteps > 0 && session.stepCount > 0 -> " · ${session.stepCount}/${session.maxSteps}"
                                        else -> ""
                                    }
                                    val stateLabel = if (session.taskStatus != id.browtic.mobile.agent.TaskStatus.RUNNING) {
                                        " · ${session.taskStatus.label}"
                                    } else ""
                                    Text(
                                        text = "${session.kind.label}$stateLabel$countSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (session.taskStatus == id.browtic.mobile.agent.TaskStatus.NEEDS_USER ||
                                            session.taskStatus == id.browtic.mobile.agent.TaskStatus.PARTIAL) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = session.status,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = onTogglePause, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        if (session.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = if (session.isPaused) "Lanjutkan" else "Jeda",
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(onClick = { onSetHudMode(AgentHudMode.MINIMIZED_ORB) }, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        Icons.Rounded.CloseFullscreen,
                                        contentDescription = "Perkecil jadi ikon",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { onSetHudMode(AgentHudMode.HIDDEN) }, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        Icons.Rounded.VisibilityOff,
                                        contentDescription = "Sembunyikan kartu",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = onStop, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        Icons.Rounded.Stop,
                                        contentDescription = "Hentikan",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (!session.isPaused && session.activeModelName.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (session.roleTag.isNotBlank()) "${session.activeModelName} · ${session.roleTag}" else session.activeModelName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    val speedText = when {
                                        session.tokensPerSec > 0.0 -> "%.1f tok/s · %d tok".format(session.tokensPerSec, session.generatedTokens)
                                        session.elapsedMs >= 300L -> "%.1f dtk".format(session.elapsedMs / 1000.0)
                                        else -> ""
                                    }
                                    if (speedText.isNotEmpty()) {
                                        Text(
                                            text = speedText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            modifier = Modifier.padding(start = 8.dp)
                                        )
                                    }
                                }
                            }

                            if (!session.isPaused && session.maxSteps > 0 && session.stepCount > 0) {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (session.stepCount.toFloat() / session.maxSteps).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }

                            if (session.isPaused || session.kind == id.browtic.mobile.agent.AgentTaskKind.AUTOPILOT) {
                                var replyText by remember(session.tabId) { mutableStateOf("") }
                                val sendReply = {
                                    val clean = replyText.trim()
                                    if (clean.isNotEmpty()) {
                                        replyText = ""
                                        onSendReply(clean)
                                    }
                                }
                                if (!session.pausedReason.isNullOrBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        session.pausedReason,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            if (replyText.isEmpty()) {
                                                Text(
                                                    "Arahan atau domain pengganti",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            BasicTextField(
                                                value = replyText,
                                                onValueChange = { replyText = it },
                                                singleLine = true,
                                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                                keyboardActions = KeyboardActions(onSend = { sendReply() }),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (replyText.isNotBlank()) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.surfaceContainerHighest
                                                )
                                                .clickable(enabled = replyText.isNotBlank(), onClick = sendReply),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.ArrowUpward,
                                                contentDescription = "Kirim arahan ke AI",
                                                tint = if (replyText.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                if (session.isPaused) Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    FilledTonalButton(onClick = onTogglePause, shape = RoundedCornerShape(999.dp)) {
                                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Lanjutkan saja")
                                    }
                                }
                            }
                        }
                    }
                }

                AgentHudMode.HIDDEN -> Unit
            }
        }
    }
}
