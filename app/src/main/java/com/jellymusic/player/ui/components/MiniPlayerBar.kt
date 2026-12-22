package com.jellymusic.player.ui.components

import com.jellymusic.player.ui.theme.Ti

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.theme.AccentColorStore
import com.jellymusic.player.ui.theme.AccentGreen
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jellymusic.player.player.NowPlaying
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A floating "dock" rather than a full-width flush bar: rounded corners,
 * elevated shadow, and margin on all sides so it reads as a card sitting
 * above the content/nav bar instead of a strip stuck to the screen edges.
 */
@Composable
fun MiniPlayerBar(
    nowPlaying: NowPlaying,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onClick: () -> Unit,
    onDismiss: () -> Unit = {},
    isCastConnected: Boolean = false,
    isCastPlaying: Boolean = false,
    // Cast-aware overrides - while casting, the Cast device can
    // autonomously advance to the next queue item without any local
    // skipNext() call happening, so nowPlaying's own title/artist/artwork
    // can be stale (see PlayerScreen's own castCurrent for the same
    // reasoning). Default to nowPlaying's own values, matching this
    // component's previous (Cast-unaware) behavior, for any caller that
    // doesn't pass these.
    displayTitle: String = nowPlaying.title,
    displayArtist: String = nowPlaying.artist,
    displayArtworkUrl: String = nowPlaying.artworkUrl,
    // The playback position in nowPlaying only moves when something asks the
    // player for it (the full player does, five times a second). While the
    // full player is closed, this bar asks once a second for its progress line.
    onPoll: () -> Unit = {},
    pollEnabled: Boolean = true,
    // A video episode with the player closed: the picture takes the place of the artwork.
    videoActive: Boolean = false,
    videoSize: androidx.media3.common.VideoSize = androidx.media3.common.VideoSize.UNKNOWN,
    onAttachVideoSurface: (android.view.SurfaceView?, android.view.SurfaceView?) -> Unit = { _, _ -> },
) {
    if (displayTitle.isEmpty()) return

    val isPlayingLocally = nowPlaying.isPlaying && !isCastConnected
    // Only while the app is on screen: with the screen off nobody sees the
    // progress line, so polling there would only wake the CPU for nothing.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(isPlayingLocally, pollEnabled, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            // One read right away: after seeking in the full player while paused,
            // nothing else would refresh the position until playback resumed.
            if (pollEnabled) onPoll()
            while (isPlayingLocally && pollEnabled) {
                delay(1000)
                onPoll()
            }
        }
    }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 120.dp.toPx() }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .offset { IntOffset(offsetX.value.roundToInt(), 0) }
            .graphicsLayer { alpha = 1f - (offsetX.value / dismissThresholdPx).coerceIn(0f, 0.7f) }
            .pointerInput(Unit) {
                // Left-to-right only: a swipe the other way is ignored
                // (offset is clamped to never go negative), so this never
                // fights with anything else on the screen.
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (offsetX.value > dismissThresholdPx) {
                            scope.launch {
                                offsetX.animateTo(1500f, animationSpec = tween(200))
                                onDismiss()
                            }
                        } else {
                            scope.launch { offsetX.animateTo(0f, animationSpec = tween(200)) }
                        }
                    },
                    onDragCancel = {
                        scope.launch { offsetX.animateTo(0f, animationSpec = tween(200)) }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch { offsetX.snapTo((offsetX.value + dragAmount).coerceAtLeast(0f)) }
                    },
                )
            },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        // A tint of the accent colour over the theme's surface: ~13% in the
        // light theme, a bit stronger in the dark one.
        color = lerp(
            MaterialTheme.colorScheme.surface,
            AccentGreen,
            if (AccentColorStore.dark) 0.2f else 0.13f,
        ),
        shadowElevation = 8.dp,
        tonalElevation = 0.dp,
    ) {
        Box {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (videoActive) {
                    val aspect = if (videoSize.width > 0 && videoSize.height > 0) {
                        (videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height).coerceIn(0.6f, 2.4f)
                    } else {
                        16f / 9f
                    }
                    androidx.compose.ui.viewinterop.AndroidView(
                        modifier = Modifier.fillMaxSize().wrapContentSize().aspectRatio(aspect),
                        factory = { ctx -> android.view.SurfaceView(ctx).also { onAttachVideoSurface(it, null) } },
                        onRelease = { onAttachVideoSurface(null, it) },
                    )
                } else if (displayArtworkUrl.isNotEmpty()) {
                    AsyncImage(
                        model = displayArtworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Ti.Music, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            ) {
                Text(
                    displayTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    displayArtist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onTogglePlay) {
                Icon(
                    if (if (isCastConnected) isCastPlaying else nowPlaying.isPlaying) Ti.Pause else Ti.Play,
                    contentDescription = null,
                )
            }
            IconButton(onClick = onSkipNext) {
                Icon(Ti.SkipForward, contentDescription = null)
            }
        }
        // Thin progress line along the bottom edge (local playback only; the
        // Cast position is not tracked here).
        if (!isCastConnected && nowPlaying.durationMs > 0) {
            val target = (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f)
            // Glides between the one-second polls instead of jumping.
            // A big change (seek, new track) snaps instead of sweeping across.
            var lastTarget by remember { mutableFloatStateOf(target) }
            val bigChange = kotlin.math.abs(target - lastTarget) > 0.02f
            SideEffect { lastTarget = target }
            val progress by animateFloatAsState(
                target,
                if (bigChange) snap() else tween(1000, easing = LinearEasing),
                label = "mini_progress",
            )
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(AccentGreen.copy(alpha = 0.18f)),
            ) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(AccentGreen))
            }
        }
        }
    }
}
