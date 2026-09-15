package com.jellyfinmusic.player.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.jellyfinmusic.player.data.ThemeMode

private fun darkScheme() = darkColorScheme(
    primary = AccentGreen,
    onPrimary = Color.Black,
    secondary = AccentGreenDark,
    background = AppBackground,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = Divider,
)

private fun lightScheme() = lightColorScheme(
    primary = AccentGreenDark,
    onPrimary = Color.White,
    secondary = AccentGreen,
    background = AppBackgroundLight,
    onBackground = TextPrimaryLight,
    surface = SurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceElevatedLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = DividerLight,
)

@Composable
fun JellyfinMusicTheme(themeMode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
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
        content = content,
    )
}
