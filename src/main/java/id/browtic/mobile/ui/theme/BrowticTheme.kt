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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.browtic.mobile.data.AppThemeMode

// Bespoke Obsidian-Indigo + Electric Periwinkle + Ice Cyan palette (anti-AI-slop, inspired by Pixel M3 Expressive)
private val BrowticDarkScheme = darkColorScheme(
    primary = Color(0xFFB5BCFF),
    onPrimary = Color(0xFF14184A),
    primaryContainer = Color(0xFF282E63),
    onPrimaryContainer = Color(0xFFE0E3FF),
    secondary = Color(0xFF7BE3EA),
    onSecondary = Color(0xFF00363A),
    secondaryContainer = Color(0xFF1A3A47),
    onSecondaryContainer = Color(0xFFC2F5F8),
    tertiary = Color(0xFFC9B4FA),
    onTertiary = Color(0xFF2F1D5C),
    background = Color(0xFF0D0E1B),
    onBackground = Color(0xFFF0EFFA),
    surface = Color(0xFF111222),
    onSurface = Color(0xFFF0EFFA),
    surfaceVariant = Color(0xFF22243A),
    onSurfaceVariant = Color(0xFFB8B9CF),
    surfaceContainerLowest = Color(0xFF090A14),
    surfaceContainerLow = Color(0xFF141628),
    surfaceContainer = Color(0xFF1A1C31),
    surfaceContainerHigh = Color(0xFF23263E),
    surfaceContainerHighest = Color(0xFF2E314C),
    outline = Color(0xFF474A68),
    outlineVariant = Color(0xFF2F324B),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF691E1C),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val BrowticLightScheme = lightColorScheme(
    primary = Color(0xFF4A54C8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3E6FF),
    onPrimaryContainer = Color(0xFF131954),
    secondary = Color(0xFF0A7D8C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC7F3F7),
    onSecondaryContainer = Color(0xFF002D33),
    tertiary = Color(0xFF664CA8),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF8F8FC),
    onBackground = Color(0xFF161724),
    surface = Color(0xFFF8F8FC),
    onSurface = Color(0xFF161724),
    surfaceVariant = Color(0xFFEAEBF4),
    onSurfaceVariant = Color(0xFF4A4C63),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3FA),
    surfaceContainer = Color(0xFFECEDF6),
    surfaceContainerHigh = Color(0xFFE5E7F2),
    surfaceContainerHighest = Color(0xFFDEE0EE),
    outline = Color(0xFF797C96),
    outlineVariant = Color(0xFFD0D2E2),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val BrowticIncognitoScheme = darkColorScheme(
    primary = Color(0xFFB6C4E6),
    onPrimary = Color(0xFF1B2438),
    primaryContainer = Color(0xFF2A344B),
    onPrimaryContainer = Color(0xFFDCE4F8),
    secondary = Color(0xFF9EB0D8),
    onSecondary = Color(0xFF1B253A),
    background = Color(0xFF10131A),
    onBackground = Color(0xFFECEFF6),
    surface = Color(0xFF141821),
    onSurface = Color(0xFFECEFF6),
    surfaceVariant = Color(0xFF242A37),
    onSurfaceVariant = Color(0xFFB0B8C9),
    surfaceContainerLowest = Color(0xFF0C0E14),
    surfaceContainerLow = Color(0xFF171C26),
    surfaceContainer = Color(0xFF1D2330),
    surfaceContainerHigh = Color(0xFF262D3C),
    surfaceContainerHighest = Color(0xFF303849),
    outline = Color(0xFF495266),
    outlineVariant = Color(0xFF30384A)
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

object BrowticMotion {
    fun <T> expressiveSpring() = spring<T>(
        dampingRatio = 0.72f,
        stiffness = 420f
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.82f,
        stiffness = 620f
    )

    fun <T> softSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

private val BrowticTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.7).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)

private val BrowticShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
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
