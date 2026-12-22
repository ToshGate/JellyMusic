package com.jellymusic.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.ui.theme.AccentGreen

@Composable
fun QueuePanel(
    queue: List<BaseItemDto>,
    currentIndex: Int,
    onJumpTo: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
) {
    if (queue.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Nada em reprodução.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    // Wide enough for the biggest position number in this queue. A fixed
    // 24dp box cut off "1000" and up (a library-wide shuffle is ~2000
    // tracks); one width for the whole list keeps the titles aligned.
    val numberWidth = when {
        queue.size >= 1000 -> 40.dp
        queue.size >= 100 -> 32.dp
        else -> 24.dp
    }

    val listState = rememberLazyListState()
    LaunchedEffect(currentIndex) {
        listState.animateScrollToItem(index = (currentIndex - 2).coerceAtLeast(0))
    }

    Box(modifier.fillMaxSize()) {
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 36.dp)) {
        // Position + id, not just the id: the same track can legitimately
        // appear more than once in a queue (a playlist with a repeated
        // song, favorites that overlap with favorited albums...), and a
        // LazyColumn crashes outright on two items with the same key -
        // which animateScrollToItem above makes easy to hit, since it
        // composes everything between the old and new position.
        itemsIndexed(queue, key = { index, track -> "$index-${track.id}" }) { index, track ->
            val isCurrent = index == currentIndex
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 1.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isCurrent) AccentGreen.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onJumpTo(index) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(numberWidth).height(24.dp), contentAlignment = Alignment.CenterStart) {
                    if (isCurrent) {
                        NowPlayingEqualizer(isPlaying = isPlaying)
                    } else {
                        Text(
                            (index + 1).toString(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        track.name ?: "",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrent) AccentGreen else MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitle = listOfNotNull(track.album?.takeIf { it.isNotBlank() }, track.displayArtist.takeIf { it.isNotBlank() })
                        .joinToString(" · ")
                    if (subtitle.isNotEmpty()) {
                        Text(
                            subtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    // Soft fade at the bottom, as in the design.
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(36.dp)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.background.copy(alpha = 0f), MaterialTheme.colorScheme.background),
                ),
            ),
    )
    }
}

/** The classic "now playing" indicator most music apps use: a few thin
 * bars bouncing at slightly different, non-synchronized rates so it
 * reads as organic rather than mechanical. Settles to a low, static
 * height while paused instead of continuing to bounce, so the icon
 * itself hints at play state without needing a separate play/pause
 * glyph here. */
@Composable
private fun NowPlayingEqualizer(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val bar1 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar3",
    )
    val fractions = if (isPlaying) listOf(bar1, bar2, bar3) else listOf(0.35f, 0.35f, 0.35f)
    val maxBarHeight = 16.dp

    Row(modifier, verticalAlignment = Alignment.Bottom) {
        fractions.forEachIndexed { i, fraction ->
            if (i > 0) Box(Modifier.width(2.dp))
            val animatedHeight by animateFloatAsState(fraction, label = "barHeight$i")
            Box(
                Modifier
                    .width(3.dp)
                    .height(maxBarHeight * animatedHeight)
                    .clip(RoundedCornerShape(1.dp))
                    .background(AccentGreen),
            )
        }
    }
}
