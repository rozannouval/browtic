package id.browtic.mobile.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.browtic.mobile.data.AiProviderPreset
import id.browtic.mobile.data.SearchEngine
import kotlin.math.abs

@Composable
fun BrowticEmblem(size: Dp = 36.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1F1A45), Color(0xFF0C0D1A))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.76f)) {
            val w = this.size.width
            val h = this.size.height
            val stroke = w * 0.145f
            val inset = stroke * 0.65f
            val arcSize = Size(w - inset * 2, h - inset * 2)
            val topLeft = Offset(inset, inset)
            val arcColor = Color(0xFFF6F4FF)

            // 4 crisp optical aperture arcs leaving upper-right channel open for cursor
            drawArc(arcColor, 200f, 68f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
            drawArc(arcColor, 286f, 38f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
            drawArc(arcColor, 2f, 70f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
            drawArc(arcColor, 90f, 82f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))

            val pointer = Path().apply {
                moveTo(w * 0.92f, h * 0.08f)
                lineTo(w * 0.28f, h * 0.50f)
                lineTo(w * 0.50f, h * 0.52f)
                lineTo(w * 0.52f, h * 0.74f)
                close()
            }
            drawPath(
                pointer,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF7C8CFF), Color(0xFF5CE1E6)),
                    start = Offset(w * 0.28f, h * 0.74f),
                    end = Offset(w * 0.92f, h * 0.08f)
                )
            )
        }
    }
}

@Composable
fun SearchEngineLogo(engine: SearchEngine, size: Dp = 36.dp, modifier: Modifier = Modifier) {
    val bg = when (engine) {
        SearchEngine.GOOGLE -> Color.White
        SearchEngine.DUCKDUCKGO -> Color(0xFFDE5833)
        SearchEngine.BING -> Color(0xFFEAF6FA)
        SearchEngine.BRAVE -> Color(0xFFFFF0EB)
        SearchEngine.ECOSIA -> Color(0xFFE8F7EE)
        SearchEngine.STARTPAGE -> Color(0xFFEBF0FF)
        SearchEngine.CUSTOM -> MaterialTheme.colorScheme.primaryContainer
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.30f))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
            val w = this.size.width
            val h = this.size.height
            val sw = w * 0.22f
            val inset = sw * 0.55f
            val box = Size(w - inset * 2, h - inset * 2)
            val tl = Offset(inset, inset)
            when (engine) {
                SearchEngine.GOOGLE -> {
                    drawArc(Color(0xFFEA4335), 210f, 108f, false, tl, box, style = Stroke(sw))
                    drawArc(Color(0xFFFBBC05), 140f, 72f, false, tl, box, style = Stroke(sw))
                    drawArc(Color(0xFF34A853), 40f, 102f, false, tl, box, style = Stroke(sw))
                    drawArc(Color(0xFF4285F4), -6f, 48f, false, tl, box, style = Stroke(sw))
                    drawLine(
                        Color(0xFF4285F4),
                        Offset(w * 0.50f, h * 0.50f),
                        Offset(w * 0.92f, h * 0.50f),
                        strokeWidth = sw * 0.95f
                    )
                }
                SearchEngine.DUCKDUCKGO -> {
                    // Stylized minimalist duck head + bowtie
                    drawCircle(Color.White, radius = w * 0.30f, center = Offset(w * 0.48f, h * 0.38f))
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w * 0.26f, h * 0.58f),
                        size = Size(w * 0.46f, h * 0.32f),
                        cornerRadius = CornerRadius(w * 0.14f)
                    )
                    drawOval(
                        color = Color(0xFFFED019),
                        topLeft = Offset(w * 0.52f, h * 0.38f),
                        size = Size(w * 0.36f, h * 0.16f)
                    )
                    drawCircle(Color(0xFF1F2A44), radius = w * 0.055f, center = Offset(w * 0.54f, h * 0.31f))
                }
                SearchEngine.BING -> {
                    val p = Path().apply {
                        moveTo(w * 0.24f, h * 0.10f)
                        lineTo(w * 0.44f, h * 0.20f)
                        lineTo(w * 0.44f, h * 0.72f)
                        lineTo(w * 0.76f, h * 0.52f)
                        lineTo(w * 0.56f, h * 0.42f)
                        lineTo(w * 0.78f, h * 0.34f)
                        lineTo(w * 0.82f, h * 0.62f)
                        lineTo(w * 0.40f, h * 0.90f)
                        lineTo(w * 0.24f, h * 0.80f)
                        close()
                    }
                    drawPath(
                        p,
                        Brush.linearGradient(listOf(Color(0xFF1FA2FF), Color(0xFF0078D4), Color(0xFF00B4D8)))
                    )
                }
                SearchEngine.BRAVE -> {
                    val shield = Path().apply {
                        moveTo(w * 0.50f, h * 0.08f)
                        lineTo(w * 0.86f, h * 0.26f)
                        lineTo(w * 0.78f, h * 0.70f)
                        lineTo(w * 0.50f, h * 0.92f)
                        lineTo(w * 0.22f, h * 0.70f)
                        lineTo(w * 0.14f, h * 0.26f)
                        close()
                    }
                    drawPath(shield, Brush.verticalGradient(listOf(Color(0xFFFB542B), Color(0xFFE12726))))
                    val inner = Path().apply {
                        moveTo(w * 0.50f, h * 0.24f)
                        lineTo(w * 0.70f, h * 0.42f)
                        lineTo(w * 0.50f, h * 0.74f)
                        lineTo(w * 0.30f, h * 0.42f)
                        close()
                    }
                    drawPath(inner, Color.White.copy(alpha = 0.94f))
                }
                SearchEngine.ECOSIA -> {
                    drawCircle(Color(0xFF36AC57), radius = w * 0.42f, center = Offset(w * 0.5f, h * 0.5f))
                    val leaf = Path().apply {
                        moveTo(w * 0.50f, h * 0.18f)
                        quadraticTo(w * 0.80f, h * 0.40f, w * 0.50f, h * 0.82f)
                        quadraticTo(w * 0.20f, h * 0.40f, w * 0.50f, h * 0.18f)
                        close()
                    }
                    drawPath(leaf, Color.White)
                    drawLine(Color(0xFF36AC57), Offset(w * 0.5f, h * 0.32f), Offset(w * 0.5f, h * 0.78f), strokeWidth = w * 0.06f)
                }
                SearchEngine.STARTPAGE -> {
                    drawCircle(Color(0xFF2057B5), radius = w * 0.30f, center = Offset(w * 0.44f, h * 0.44f), style = Stroke(sw * 0.85f))
                    drawLine(
                        Color(0xFF6573FF),
                        Offset(w * 0.66f, h * 0.66f),
                        Offset(w * 0.88f, h * 0.88f),
                        strokeWidth = sw * 0.95f,
                        cap = StrokeCap.Round
                    )
                }
                SearchEngine.CUSTOM -> {
                    drawCircle(Color(0xFF4A54C8), radius = w * 0.36f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(w * 0.12f))
                    val n = Path().apply {
                        moveTo(w * 0.5f, h * 0.20f)
                        lineTo(w * 0.62f, h * 0.5f)
                        lineTo(w * 0.5f, h * 0.80f)
                        lineTo(w * 0.38f, h * 0.5f)
                        close()
                    }
                    drawPath(n, Color(0xFF0A7D8C))
                }
            }
        }
    }
}

@Composable
fun AiProviderLogo(preset: AiProviderPreset, size: Dp = 36.dp, modifier: Modifier = Modifier) {
    val bg = when (preset) {
        AiProviderPreset.GEMINI -> Color(0xFF151936)
        AiProviderPreset.OPENAI -> Color(0xFF111111)
        AiProviderPreset.OPENROUTER -> Color(0xFF1E2235)
        AiProviderPreset.GROQ -> Color(0xFF2B1810)
        AiProviderPreset.MISTRAL -> Color(0xFF22160D)
        AiProviderPreset.CUSTOM -> MaterialTheme.colorScheme.secondaryContainer
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.30f))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
            val w = this.size.width
            val h = this.size.height
            when (preset) {
                AiProviderPreset.GEMINI -> {
                    val star = Path().apply {
                        moveTo(w * 0.5f, 0f)
                        quadraticTo(w * 0.55f, h * 0.45f, w, h * 0.5f)
                        quadraticTo(w * 0.55f, h * 0.55f, w * 0.5f, h)
                        quadraticTo(w * 0.45f, h * 0.55f, 0f, h * 0.5f)
                        quadraticTo(w * 0.45f, h * 0.45f, w * 0.5f, 0f)
                        close()
                    }
                    drawPath(
                        star,
                        Brush.linearGradient(
                            listOf(Color(0xFF4285F4), Color(0xFF9B72CB), Color(0xFF5CE1E6))
                        )
                    )
                }
                AiProviderPreset.OPENAI -> {
                    drawCircle(Color.White, radius = w * 0.28f, center = Offset(w * 0.5f, h * 0.34f), style = Stroke(w * 0.09f))
                    drawCircle(Color.White, radius = w * 0.28f, center = Offset(w * 0.34f, h * 0.62f), style = Stroke(w * 0.09f))
                    drawCircle(Color.White, radius = w * 0.28f, center = Offset(w * 0.66f, h * 0.62f), style = Stroke(w * 0.09f))
                }
                AiProviderPreset.OPENROUTER -> {
                    drawLine(Color(0xFF95A4FF), Offset(w * 0.14f, h * 0.5f), Offset(w * 0.52f, h * 0.5f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
                    drawLine(Color(0xFF5CE1E6), Offset(w * 0.52f, h * 0.5f), Offset(w * 0.86f, h * 0.22f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
                    drawLine(Color(0xFFC9B4FA), Offset(w * 0.52f, h * 0.5f), Offset(w * 0.86f, h * 0.78f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
                    drawCircle(Color.White, w * 0.11f, Offset(w * 0.14f, h * 0.5f))
                    drawCircle(Color(0xFF5CE1E6), w * 0.11f, Offset(w * 0.86f, h * 0.22f))
                    drawCircle(Color(0xFFC9B4FA), w * 0.11f, Offset(w * 0.86f, h * 0.78f))
                }
                AiProviderPreset.GROQ -> {
                    val bolt = Path().apply {
                        moveTo(w * 0.58f, h * 0.08f)
                        lineTo(w * 0.20f, h * 0.54f)
                        lineTo(w * 0.48f, h * 0.54f)
                        lineTo(w * 0.42f, h * 0.92f)
                        lineTo(w * 0.80f, h * 0.44f)
                        lineTo(w * 0.52f, h * 0.44f)
                        close()
                    }
                    drawPath(bolt, Color(0xFFF55036))
                }
                AiProviderPreset.MISTRAL -> {
                    val bars = listOf(
                        Color(0xFFFFD800) to RectDef(0.08f, 0.20f, 0.16f, 0.60f),
                        Color(0xFFFFD800) to RectDef(0.76f, 0.20f, 0.16f, 0.60f),
                        Color(0xFFFF9200) to RectDef(0.26f, 0.34f, 0.16f, 0.30f),
                        Color(0xFFFF9200) to RectDef(0.58f, 0.34f, 0.16f, 0.30f),
                        Color(0xFFFF4F00) to RectDef(0.42f, 0.48f, 0.16f, 0.28f)
                    )
                    bars.forEach { (c, r) ->
                        drawRect(c, Offset(w * r.x, h * r.y), Size(w * r.w, h * r.h))
                    }
                }
                AiProviderPreset.CUSTOM -> {
                    drawRoundRect(
                        Color(0xFF0A7D8C),
                        Offset(w * 0.10f, h * 0.18f),
                        Size(w * 0.80f, h * 0.64f),
                        CornerRadius(w * 0.14f),
                        style = Stroke(w * 0.11f)
                    )
                    drawLine(Color(0xFF0A7D8C), Offset(w * 0.28f, h * 0.40f), Offset(w * 0.44f, h * 0.52f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                    drawLine(Color(0xFF0A7D8C), Offset(w * 0.44f, h * 0.52f), Offset(w * 0.28f, h * 0.64f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                    drawLine(Color(0xFF0A7D8C), Offset(w * 0.54f, h * 0.62f), Offset(w * 0.72f, h * 0.62f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

private data class RectDef(val x: Float, val y: Float, val w: Float, val h: Float)

@Composable
fun SiteFaviconTile(
    favicon: Bitmap?,
    host: String,
    title: String,
    size: Dp = 44.dp,
    cornerRadius: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    val palette = listOf(
        Color(0xFF3949AB), Color(0xFF00838F), Color(0xFF5E35B1),
        Color(0xFF2E7D32), Color(0xFFC62828), Color(0xFFAD1457),
        Color(0xFFEF6C00), Color(0xFF1565C0)
    )
    val accent = palette[abs(host.hashCode()) % palette.size]

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                if (favicon != null) Color.White
                else accent.copy(alpha = 0.16f)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (favicon != null) {
            Image(
                bitmap = favicon.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize(0.68f)
                    .clip(RoundedCornerShape(cornerRadius * 0.45f))
            )
        } else if (host.isNotBlank() && !host.endsWith(".invalid")) {
            Text(
                text = host.removePrefix("www.").firstOrNull()?.uppercaseChar()?.toString() ?: "W",
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}
