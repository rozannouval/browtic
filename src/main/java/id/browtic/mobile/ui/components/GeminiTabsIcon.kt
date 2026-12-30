package id.browtic.mobile.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.browtic.mobile.ui.theme.BrowticMotion
import id.browtic.mobile.ui.theme.GeminiSweepColors

/**
 * Signature Tabs switcher counter button.
 * When AI agents are running (single or multi-tab multitasking), its border morphs into a
 * smoothly rotating multi-color Gemini sweep gradient ring with a subtle breathing halo.
 */
@Composable
fun GeminiTabsIcon(
    tabCount: Int,
    activeAgentCount: Int,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAgentActive = activeAgentCount > 0
    val borderColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelColor = if (isAgentActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    val infinite = rememberInfiniteTransition(label = "gemini_tabs")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_angle"
    )
    val glowAlpha by infinite.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_glow"
    )

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .semantics {
                contentDescription = if (isAgentActive) {
                    "$tabCount tab terbuka, $activeAgentCount agen AI berjalan"
                } else "$tabCount tab terbuka"
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(28.dp)) {
            val boxSize = 22.dp.toPx()
            val inset = (size.width - boxSize) / 2f
            val corner = CornerRadius(6.5.dp.toPx())

            if (isAgentActive) {
                val rot = if (reduceMotion) 0f else angle
                // Outer soft halo
                rotate(rot) {
                    drawRoundRect(
                        brush = Brush.sweepGradient(GeminiSweepColors),
                        topLeft = Offset(inset - 1.5.dp.toPx(), inset - 1.5.dp.toPx()),
                        size = Size(boxSize + 3.dp.toPx(), boxSize + 3.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                        alpha = if (reduceMotion) 0.4f else glowAlpha,
                        style = Stroke(width = 3.2.dp.toPx())
                    )
                }
                // Crisp rotating Gemini gradient border
                rotate(rot) {
                    drawRoundRect(
                        brush = Brush.sweepGradient(GeminiSweepColors),
                        topLeft = Offset(inset, inset),
                        size = Size(boxSize, boxSize),
                        cornerRadius = corner,
                        style = Stroke(width = 2.4.dp.toPx())
                    )
                }
            } else {
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(inset, inset),
                    size = Size(boxSize, boxSize),
                    cornerRadius = corner,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
        }

        AnimatedContent(
            targetState = if (tabCount > 99) ":D" else tabCount.toString(),
            transitionSpec = {
                scaleIn(BrowticMotion.snappySpring()) togetherWith scaleOut(tween(90))
            },
            label = "tab_count"
        ) { countText ->
            Text(
                text = countText,
                color = labelColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp
            )
        }

        // Multitasking dot badge when 2+ agents operate concurrently
        if (activeAgentCount > 1) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-7).dp, y = 7.dp)
                    .size(8.dp)
            ) {
                drawCircle(color = Color(0xFF5CE1E6))
            }
        }
    }
}
