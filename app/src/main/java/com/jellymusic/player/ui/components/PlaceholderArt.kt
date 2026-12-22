package com.jellymusic.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

private val placeholderGradients = listOf(
    Color(0xFF0F766E) to Color(0xFF2DD4BF),
    Color(0xFFBE185D) to Color(0xFFF472B6),
    Color(0xFF1D4ED8) to Color(0xFF60A5FA),
    Color(0xFF6D28D9) to Color(0xFFC4B5FD),
    Color(0xFFB45309) to Color(0xFFFBBF24),
    Color(0xFF15803D) to Color(0xFF86EFAC),
)

/**
 * What shows for an album/artist/track with no artwork (or while it loads):
 * a diagonal gradient, always the same one for the same title, with the
 * title's initial on top. Drawn behind the image, so an image that fails to
 * load simply leaves this visible.
 */
@Composable
fun PlaceholderArt(title: String, letterSize: TextUnit = 32.sp, modifier: Modifier = Modifier.fillMaxSize()) {
    val key = title.trim().lowercase()
    val (from, to) = placeholderGradients[Math.floorMod(key.hashCode(), placeholderGradients.size)]
    Box(modifier.background(Brush.linearGradient(listOf(from, to))), contentAlignment = Alignment.Center) {
        val initial = title.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
        if (initial != null) {
            Text(initial.toString(), color = Color.White, fontSize = letterSize, fontWeight = FontWeight.ExtraBold)
        }
    }
}
