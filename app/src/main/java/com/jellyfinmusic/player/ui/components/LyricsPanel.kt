package com.jellyfinmusic.player.ui.components

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jellyfinmusic.player.lyrics.LyricLine
import com.jellyfinmusic.player.lyrics.LyricsState
import com.jellyfinmusic.player.ui.theme.AccentGreen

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

    LaunchedEffect(currentIndex) {
        // Keep the active line a little above center rather than pinned to the top.
        listState.animateScrollToItem(index = (currentIndex - 2).coerceAtLeast(0))
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 120.dp, horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(lines, key = { _, line -> line.timeMs }) { index, line ->
            val isCurrent = index == currentIndex
            Text(
                text = line.text,
                style = if (isCurrent) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrent) AccentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
