package com.bondhu.agent.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.bondhu.agent.data.theme.ThemeConfig
import com.bondhu.agent.data.theme.ThemeFont
import com.bondhu.agent.data.theme.ThemeMode

private val LightColors = lightColorScheme(
    primary = PinkLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E5),
    onPrimaryContainer = Color(0xFF3D0020),
    secondary = Teal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC7F6EF),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = Amber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE3B0),
    onTertiaryContainer = Color(0xFF2E1A00),
    background = CanvasLight,
    onBackground = Ink,
    surface = Color(0xFFFFFFFF),
    onSurface = Ink,
    surfaceVariant = Color(0xFFF5E7EF),
    onSurfaceVariant = Color(0xFF5C4B55),
    outline = Color(0xFF9C8A94),
    outlineVariant = Color(0xFFE7D6DF),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColors = darkColorScheme(
    primary = PinkDark,
    onPrimary = Color(0xFF3D0020),
    primaryContainer = Color(0xFF5C2040),
    onPrimaryContainer = Color(0xFFFFD9E5),
    secondary = TealLight,
    onSecondary = Color(0xFF00201C),
    secondaryContainer = Color(0xFF00504A),
    onSecondaryContainer = Color(0xFFC7F6EF),
    tertiary = AmberLight,
    onTertiary = Color(0xFF2E1A00),
    tertiaryContainer = Color(0xFF5B3A00),
    onTertiaryContainer = Color(0xFFFFE3B0),
    background = CanvasDark,
    onBackground = Color(0xFFF3E7F0),
    surface = SurfaceDark,
    onSurface = Color(0xFFF3E7F0),
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = Color(0xFFD6C4CF),
    outline = Color(0xFF9C8A94),
    outlineVariant = Color(0xFF3D3047),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

/** Text colour that stays readable on a user-picked colour. */
fun readableOn(color: Color): Color =
    if (color.luminance() > 0.5f) Color(0xFF1A1A1A) else Color.White

fun bondhuTypography(font: ThemeFont): Typography =
    typographyWithFamilies(font)

@Composable
fun BondhuTheme(
    config: ThemeConfig = ThemeConfig(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val dark = when (config.mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> darkTheme
    }
    val accent = Color(config.accent)
    val secondary = Color(config.secondary)
    val onAccent = readableOn(accent)
    val onSecondary = readableOn(secondary)

    val base = if (dark) DarkColors else LightColors
    val scheme = base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accent.copy(alpha = if (dark) 0.35f else 0.16f),
        onPrimaryContainer = if (dark) Color.White else accent,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondary.copy(alpha = if (dark) 0.35f else 0.16f),
        onSecondaryContainer = if (dark) Color.White else secondary,
        tertiary = if (dark) AmberLight else Amber,
        background = Color(config.background),
        surface = Color(config.surface),
        onBackground = readableOn(Color(config.background)),
        onSurface = readableOn(Color(config.surface)),
        surfaceVariant = if (dark) SurfaceVariantDark else Color(config.surface)
    )

    val gradients = if (config.gradientEnabled) {
        BondhuGradientSet(
            hero = listOf(accent, secondary),
            fresh = listOf(secondary, accent),
            warm = listOf(secondary, accent),
            night = listOf(accent, secondary)
        )
    } else {
        BondhuGradientSet(
            hero = listOf(accent),
            fresh = listOf(secondary),
            warm = listOf(secondary),
            night = listOf(accent)
        )
    }

    CompositionLocalProvider(LocalBondhuGradients provides gradients) {
        MaterialTheme(
            colorScheme = scheme,
            typography = bondhuTypography(config.font),
            shapes = bondhuShapes(config.cornerRadiusDp),
            content = content
        )
    }
}
