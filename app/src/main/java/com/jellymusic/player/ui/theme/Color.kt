package com.jellymusic.player.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.jellymusic.player.data.AccentColorOption

/**
 * Holds the user's chosen accent colour as Compose state, so every place in
 * the app that reads [AccentGreen] recomposes automatically when the user
 * changes it in Definições - Cor de destaque. Initialized from the saved
 * setting once at app start (see [com.jellymusic.player.ui.JellyMusicRoot]).
 */
object AccentColorStore {
    // Derived from AccentColorOption.DEFAULT (see SettingsManager), the
    // single source of truth for the app's default accent color - not an
    // independently-hardcoded value. This initial value only matters for
    // the brief instant before JellyMusicRoot's own
    // LaunchedEffect(settings.accentColor) sets the real value from the
    // user's saved setting (or its default), so it existing at all is
    // just to give Compose *some* starting value, not a second place that
    // needs to be kept in sync by hand.
    var option: AccentColorOption by mutableStateOf(AccentColorOption.DEFAULT)

    /** True while the dark theme is showing; set by [JellyMusicTheme]. The
     * accent has a lighter tone for the dark theme and a darker one for the
     * light theme, so [current] depends on it. */
    var dark: Boolean by mutableStateOf(true)

    val current: Color get() = Color(option.argb(dark))
}


/** Kept as "AccentGreen" for minimal churn across the many places that
 * already reference it, even though it's no longer necessarily green - it's
 * the app's single accent colour, user-configurable in Definições. */
val AccentGreen: Color get() = AccentColorStore.current
val AccentGreenDark: Color get() = lerp(AccentColorStore.current, Color.Black, 0.35f)

/** Colour for text and icons drawn ON the accent colour (play buttons, the
 * selected chip, the login button): black on the light accents of the dark
 * theme, white on the darkened accents of the light theme. */
val OnAccent: Color get() = if (AccentColorStore.dark) Color.Black else Color.White

/** The favorite (heart) icon's "on" color - deliberately a plain,
 * hardcoded constant rather than derived from any theme, so it stays the
 * same red everywhere regardless of the user's chosen accent color -
 * favorited status should read the same way no matter what else is going
 * on around it. */
val FavoriteRed = Color(0xFFE53935)

// ---- Dark theme (default) ----
val AppBackground = Color(0xFF0A0A0A)
val SurfaceDark = Color(0xFF181818)
val SurfaceElevated = Color(0xFF242424)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFB3B3B3)
val Divider = Color(0xFF2A2A2A)

// ---- Light theme ----
val AppBackgroundLight = Color(0xFFF5F7FB)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceElevatedLight = Color(0xFFE8ECF3)
val TextPrimaryLight = Color(0xFF0F1A2B)
val TextSecondaryLight = Color(0xFF5A667A)
val DividerLight = Color(0xFFDDE3EC)
