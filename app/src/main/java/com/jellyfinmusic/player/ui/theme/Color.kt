package com.jellyfinmusic.player.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Holds the user's chosen accent colour as Compose state, so every place in
 * the app that reads [AccentGreen] recomposes automatically when the user
 * changes it in Definições - Cor de destaque. Initialized from the saved
 * setting once at app start (see [com.jellyfinmusic.player.ui.JellyfinMusicRoot]).
 */
object AccentColorStore {
    var current: Color by mutableStateOf(Color(0xFF1ED760))
}

/** Kept as "AccentGreen" for minimal churn across the many places that
 * already reference it, even though it's no longer necessarily green - it's
 * the app's single accent colour, user-configurable in Definições. */
val AccentGreen: Color get() = AccentColorStore.current
val AccentGreenDark: Color get() = lerp(AccentColorStore.current, Color.Black, 0.35f)

// ---- Dark theme (default) ----
val AppBackground = Color(0xFF0A0A0A)
val SurfaceDark = Color(0xFF181818)
val SurfaceElevated = Color(0xFF242424)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFB3B3B3)
val Divider = Color(0xFF2A2A2A)

// ---- Light theme ----
val AppBackgroundLight = Color(0xFFFAFAFA)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceElevatedLight = Color(0xFFF0F0F0)
val TextPrimaryLight = Color(0xFF171717)
val TextSecondaryLight = Color(0xFF5C5C5C)
val DividerLight = Color(0xFFE0E0E0)
