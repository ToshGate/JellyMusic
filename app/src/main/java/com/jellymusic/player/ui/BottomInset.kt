package com.jellymusic.player.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Space a scrolling screen must leave at its bottom so its last item ends
 * above the mini player + navigation bar drawn over the content. The root
 * measures that overlay (it changes when the mini player appears or
 * disappears) and adds a small margin; every screen uses this instead of a
 * fixed number. The default only applies outside the root (previews).
 */
val LocalBottomInset = compositionLocalOf<Dp> { 100.dp }
