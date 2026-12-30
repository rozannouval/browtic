package id.browtic.mobile.ui.theme

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.browtic.mobile.data.AppThemeMode

// Authentic Android 16/17 Google Pixel neutral Obsidian & clean Porcelain tonal palette
private val BrowticDarkScheme = darkColorScheme(
    primary = Color(0xFFAEC6FF),
    onPrimary = Color(0xFF0A2458),
    primaryContainer = Color(0xFF213A6E),
    onPrimaryContainer = Color(0xFFD9E4FF),
    secondary = Color(0xFFBFC6DB),
    onSecondary = Color(0xFF293041),
    secondaryContainer = Color(0xFF343C50),
    onSecondaryContainer = Color(0xFFDCE2F7),
    tertiary = Color(0xFFB8C4E8),
    onTertiary = Color(0xFF222E4D),
    background = Color(0xFF0E0F13),
    onBackground = Color(0xFFECEDF2),
    surface = Color(0xFF0E0F13),
    onSurface = Color(0xFFECEDF2),
    surfaceVariant = Color(0xFF232630),
    onSurfaceVariant = Color(0xFFC1C5D2),
    surfaceContainerLowest = Color(0xFF090A0D),
    surfaceContainerLow = Color(0xFF16181F),
    surfaceContainer = Color(0xFF1C1F27),
    surfaceContainerHigh = Color(0xFF252832),
    surfaceContainerHighest = Color(0xFF2F333F),
    outline = Color(0xFF565B6B),
    outlineVariant = Color(0xFF303441),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF691E1C),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val BrowticLightScheme = lightColorScheme(
    primary = Color(0xFF2E58C8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE5FF),
    onPrimaryContainer = Color(0xFF08205B),
    secondary = Color(0xFF535E78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE2F5),
    onSecondaryContainer = Color(0xFF121C32),
    tertiary = Color(0xFF4F5D88),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF3F4F8),
    onBackground = Color(0xFF16181F),
    surface = Color(0xFFF3F4F8),
    onSurface = Color(0xFF16181F),
    surfaceVariant = Color(0xFFE2E5EE),
    onSurfaceVariant = Color(0xFF464B5A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEBEDF3),
    surfaceContainerHigh = Color(0xFFE3E6EE),
    surfaceContainerHighest = Color(0xFFDADEE8),
    outline = Color(0xFF74798A),
    outlineVariant = Color(0xFFCBCFE0),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val BrowticIncognitoScheme = darkColorScheme(
    primary = Color(0xFFB9C6E4),
    onPrimary = Color(0xFF1A2336),
    primaryContainer = Color(0xFF2A344B),
    onPrimaryContainer = Color(0xFFDCE4F8),
    secondary = Color(0xFF9EB0D8),
    onSecondary = Color(0xFF1B253A),
    background = Color(0xFF111318),
    onBackground = Color(0xFFECEFF6),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFECEFF6),
    surfaceVariant = Color(0xFF242934),
    onSurfaceVariant = Color(0xFFB3BACB),
    surfaceContainerLowest = Color(0xFF0C0E12),
    surfaceContainerLow = Color(0xFF181C24),
    surfaceContainer = Color(0xFF1F242E),
    surfaceContainerHigh = Color(0xFF282E3A),
    surfaceContainerHighest = Color(0xFF323947),
    outline = Color(0xFF4C5466),
    outlineVariant = Color(0xFF313847)
)

val GeminiSweepColors = listOf(
    Color(0xFF4285F4),
    Color(0xFF7C8CFF),
    Color(0xFF9B72CB),
    Color(0xFFD96570),
    Color(0xFFF4B400),
    Color(0xFF5CE1E6),
    Color(0xFF4285F4)
)

/**
 * Signature Android 16/17 Pixel Material 3 Expressive connected card group shape:
 * outer corners are generous 24dp, inner adjacent corners tighten to 6dp.
 */
fun expressiveItemShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(24.dp)
    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    index == count - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(6.dp)
}

object BrowticMotion {
    fun <T> expressiveSpring() = spring<T>(dampingRatio = 0.72f, stiffness = 420f)
    fun <T> snappySpring() = spring<T>(dampingRatio = 0.84f, stiffness = 620f)
    fun <T> softSpring() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
}

private val BrowticTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-1.2).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.5.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 16.sp, letterSpacing = 0.15.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 15.sp, letterSpacing = 0.2.sp)
)

private val BrowticShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BrowticTheme(
    themeMode: AppThemeMode,
    dynamicColor: Boolean,
    incognito: Boolean,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = incognito || when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }
    val context = LocalContext.current

    val colorScheme = when {
        incognito -> BrowticIncognitoScheme
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> BrowticDarkScheme
        else -> BrowticLightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BrowticTypography,
        shapes = BrowticShapes,
        content = content
    )
}
