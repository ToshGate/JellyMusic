package com.jellymusic.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jellymusic.player.lyrics.LyricLine
import com.jellymusic.player.lyrics.LyricsState
import com.jellymusic.player.ui.theme.AccentGreen

/**
 * Shows synced lyrics highlighted in step with playback, auto-scrolling to
 * keep the current line in view - the "sing along" view for the player.
 */
@Composable
fun LyricsPanel(state: LyricsState, positionMs: Long, modifier: Modifier = Modifier) {
    when (state) {
        is LyricsState.Disabled -> LyricsMessage(
            "Ativa \"Obter letras do LRCLIB\" nas Definições para veres a letra desta música.",
            modifier,
        )
        is LyricsState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentGreen)
        }
        is LyricsState.Unavailable -> LyricsMessage(
            "Letra não disponível para esta música.",
            modifier,
        )
        is LyricsState.PlainOnly -> Box(modifier.fillMaxSize()) {
            Text(
                text = state.text,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
        is LyricsState.Synced -> SyncedLyricsList(state.lines, positionMs, modifier)
    }
}

@Composable
private fun LyricsMessage(text: String, modifier: Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
    }
}

@Composable
private fun SyncedLyricsList(lines: List<LyricLine>, positionMs: Long, modifier: Modifier) {
    if (lines.isEmpty()) {
        LyricsMessage("Letra não disponível para esta música.", modifier)
        return
    }

    val listState = rememberLazyListState()
    // Plain recomputation, not derivedStateOf: positionMs is an ordinary
    // parameter (not a State object), so wrapping it in derivedStateOf keyed
    // on `lines` only evaluated it once per song and then never updated -
    // this is what made the highlighted line freeze instead of tracking
    // playback. Recomposing this composable already happens automatically
    // whenever positionMs changes, so a plain val is both correct and cheap.
    val currentIndex = lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)

    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize().fadingEdges(LYRICS_FADE)) {
        // The current line sits about a third of the way down the panel (not in
        // the middle): scrolling it to the start of the content area, which
        // begins that far down, puts it there, with the next lines under it
        // and the last ones still able to come up to it.
        val topPadding = maxHeight * 0.3f
        val bottomPadding = maxHeight * 0.7f
        LaunchedEffect(currentIndex, topPadding) {
            listState.animateScrollToItem(index = currentIndex)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding, start = 4.dp, end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Position, not the timestamp: two lines can share a timestamp
            // (and duplicate keys crash a LazyColumn). The lines never change
            // for a given song, so the position is just as stable.
            itemsIndexed(lines, key = { index, _ -> index }) { index, line ->
                val isCurrent = index == currentIndex
                // The further from the current line, the fainter.
                val distance = kotlin.math.abs(index - currentIndex)
                val alpha = when {
                    isCurrent -> 1f
                    distance == 1 -> if (index > currentIndex) 0.55f else 0.42f
                    distance == 2 -> if (index > currentIndex) 0.4f else 0.3f
                    else -> 0.28f
                }
                Text(
                    text = line.text,
                    fontSize = if (isCurrent) 19.sp else 16.sp,
                    lineHeight = if (isCurrent) 25.sp else 21.sp,
                    fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (isCurrent) AccentGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private val LYRICS_FADE = 26.dp

/** Fades the content out over [edge] at the top and at the bottom, so lines
 * leaving the panel dissolve instead of being cut. It fades the content
 * itself (not a coloured overlay), so it works over the player's gradient. */
private fun Modifier.fadingEdges(edge: androidx.compose.ui.unit.Dp): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fraction = (edge.toPx() / size.height).coerceIn(0f, 0.5f)
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    fraction to Color.Black,
                    1f - fraction to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
