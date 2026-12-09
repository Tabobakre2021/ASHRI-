package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class AshriGlassPalette(
    val isDark: Boolean,
    val backgroundBase: Color,
    val ambientBlobPrimary: Color,
    val ambientBlobGold: Color,
    val ambientBlobBlush: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassTinted: Color,
    val glassBorderHighlight: Color,
    val glassBorderSubtle: Color,
    val glassSheen: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentGold: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val shadowColor: Color
)

private val LightGlassPalette = AshriGlassPalette(
    isDark = false,
    backgroundBase = LightBackground,
    ambientBlobPrimary = Color(0x52D9A0AA),
    ambientBlobGold = Color(0x4AC6A16B),
    ambientBlobBlush = Color(0xB8F8E8E9),
    glassSurface = LightSurfaceGlass,
    glassSurfaceStrong = LightSurfaceGlassStrong,
    glassTinted = LightSurfaceBlushGlass,
    glassBorderHighlight = LightGlassRimTop,
    glassBorderSubtle = LightGlassRimBottom,
    glassSheen = LightGlassSheen,
    accentPrimary = AshriBurgundy,
    accentSecondary = AshriDustyRose,
    accentGold = AshriChampagneGold,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    shadowColor = Color(0x228D1525)
)

private val DarkGlassPalette = AshriGlassPalette(
    isDark = true,
    backgroundBase = DarkBackground,
    ambientBlobPrimary = Color(0x598D1525),
    ambientBlobGold = Color(0x3BC6A16B),
    ambientBlobBlush = Color(0x3BD9A0AA),
    glassSurface = DarkSurfaceGlass,
    glassSurfaceStrong = DarkSurfaceGlassStrong,
    glassTinted = DarkSurfaceBlushGlass,
    glassBorderHighlight = DarkGlassRimTop,
    glassBorderSubtle = DarkGlassRimBottom,
    glassSheen = DarkGlassSheen,
    accentPrimary = AshriDustyRose,
    accentSecondary = AshriBurgundy,
    accentGold = AshriChampagneGold,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    shadowColor = Color(0x80000000)
)

val LocalAshriGlass = staticCompositionLocalOf { LightGlassPalette }

private val LightColorScheme = lightColorScheme(
    primary = AshriBurgundy,
    onPrimary = AshriWarmIvory,
    primaryContainer = AshriSoftBlush,
    onPrimaryContainer = AshriBurgundyDeep,
    secondary = AshriChampagneGold,
    onSecondary = AshriWarmIvory,
    secondaryContainer = Color(0xFFF6EFE4),
    onSecondaryContainer = Color(0xFF4A381D),
    tertiary = AshriDustyRose,
    onTertiary = Color(0xFF3E1820),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurfaceGlassStrong,
    onSurface = LightTextPrimary,
    surfaceVariant = AshriSoftBlush,
    onSurfaceVariant = LightTextSecondary,
    outline = Color(0xFFDDC5CA)
)

private val DarkColorScheme = darkColorScheme(
    primary = AshriDustyRose,
    onPrimary = Color(0xFF2B0E15),
    primaryContainer = Color(0xFF4F1420),
    onPrimaryContainer = AshriSoftBlush,
    secondary = AshriChampagneGold,
    onSecondary = Color(0xFF241A0B),
    secondaryContainer = Color(0xFF3A2E1B),
    onSecondaryContainer = Color(0xFFF5E6CF),
    tertiary = AshriBurgundy,
    onTertiary = AshriWarmIvory,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurfaceCharcoal,
    onSurface = DarkTextPrimary,
    surfaceVariant = Color(0xFF2E2027),
    onSurfaceVariant = DarkTextSecondary,
    outline = Color(0xFF533942)
)

val AshriShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AshriBoutiqueTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val targetPalette = if (darkTheme) DarkGlassPalette else LightGlassPalette
    val animSpec = tween<Color>(280)

    val bgBase by animateColorAsState(targetPalette.backgroundBase, animSpec, label = "bgBase")
    val glassSurface by animateColorAsState(targetPalette.glassSurface, animSpec, label = "glassSurface")
    val glassStrong by animateColorAsState(targetPalette.glassSurfaceStrong, animSpec, label = "glassStrong")
    val glassTinted by animateColorAsState(targetPalette.glassTinted, animSpec, label = "glassTinted")
    val textPrimary by animateColorAsState(targetPalette.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(targetPalette.textSecondary, animSpec, label = "textSecondary")

    val glassPalette = targetPalette.copy(
        backgroundBase = bgBase,
        glassSurface = glassSurface,
        glassSurfaceStrong = glassStrong,
        glassTinted = glassTinted,
        textPrimary = textPrimary,
        textSecondary = textSecondary
    )
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalAshriGlass provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AshriShapes,
            content = content
        )
    }
}
