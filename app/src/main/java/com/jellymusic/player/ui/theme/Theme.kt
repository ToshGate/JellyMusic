package com.jellymusic.player.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.jellymusic.player.data.ThemeMode

private fun darkScheme(): ColorScheme {
    val accent = AccentGreen
    return darkColorScheme(
        primary = accent,
        onPrimary = Color.Black,
        primaryContainer = lerp(SurfaceDark, accent, 0.28f),
        onPrimaryContainer = TextPrimary,
        secondary = AccentGreenDark,
        // Selected-item pill of the navigation bar, chips, etc.
        secondaryContainer = lerp(SurfaceDark, accent, 0.28f),
        onSecondaryContainer = TextPrimary,
        background = AppBackground,
        onBackground = TextPrimary,
        surface = SurfaceDark,
        onSurface = TextPrimary,
        surfaceVariant = SurfaceElevated,
        onSurfaceVariant = TextSecondary,
        surfaceContainerLowest = AppBackground,
        surfaceContainerLow = SurfaceDark,
        surfaceContainer = SurfaceDark,
        surfaceContainerHigh = SurfaceElevated,
        surfaceContainerHighest = SurfaceElevated,
        outline = Divider,
        outlineVariant = Divider,
    )
}

private fun lightScheme(): ColorScheme {
    val accent = AccentGreen
    return lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = lerp(Color.White, accent, 0.14f),
        onPrimaryContainer = TextPrimaryLight,
        secondary = accent,
        secondaryContainer = lerp(Color.White, accent, 0.14f),
        onSecondaryContainer = TextPrimaryLight,
        background = AppBackgroundLight,
        onBackground = TextPrimaryLight,
        surface = SurfaceLight,
        onSurface = TextPrimaryLight,
        surfaceVariant = SurfaceElevatedLight,
        onSurfaceVariant = TextSecondaryLight,
        surfaceContainerLowest = SurfaceLight,
        surfaceContainerLow = AppBackgroundLight,
        surfaceContainer = SurfaceLight,
        surfaceContainerHigh = SurfaceElevatedLight,
        surfaceContainerHighest = SurfaceElevatedLight,
        // The "pill" (snackbar) in the light theme.
        inverseSurface = Color(0xFF1F2A3D),
        inverseOnSurface = Color.White,
        outline = DividerLight,
        outlineVariant = DividerLight,
    )
}

// Rounder corners everywhere (dialogs, menus, cards, text fields, sheets).
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun JellyMusicTheme(themeMode: ThemeMode = ThemeMode.DEFAULT, content: @Composable () -> Unit) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    // The accent has a different tone per theme, so the store must know which
    // one is showing before the schemes are built (set synchronously here so
    // the very first frame already has the right tone).
    if (AccentColorStore.dark != useDark) AccentColorStore.dark = useDark
    val colorScheme = if (useDark) darkScheme() else lightScheme()

    // enableEdgeToEdge() (set in MainActivity) already handles making the
    // system bars transparent/content-behind, so only the icon appearance
    // (light vs dark icons) needs to be set here to match the resolved theme.
    val view = LocalView.current
    if (!view.isInEditMode) {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !useDark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !useDark
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = JellyfinTypography,
        shapes = AppShapes,
        content = content,
    )
}
