package com.jellyfinmusic.player.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.jellyfinmusic.player.download.DownloadStatus
import com.jellyfinmusic.player.lyrics.LyricsState
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.player.NowPlaying
import com.jellyfinmusic.player.ui.components.LyricsPanel
import com.jellyfinmusic.player.ui.components.QueuePanel
import com.jellyfinmusic.player.ui.theme.AccentGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PlayerScreen(
    nowPlaying: NowPlaying,
    lyricsState: LyricsState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    downloadStatus: DownloadStatus?,
    onToggleDownload: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onPoll: () -> Unit,
    onClose: () -> Unit,
    onJumpToQueue: (Int) -> Unit = {},
    onCastJumpToQueue: (Int) -> Unit = {},
    initialDisplayMode: PlayerDisplayMode = PlayerDisplayMode.ART,
    onOpenArtist: () -> Unit = {},
    onOpenAlbum: () -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    isCastAvailable: Boolean = false,
    isCastConnected: Boolean = false,
    castDeviceName: String? = null,
    isCastPlaying: Boolean = false,
    castPositionMs: Long = 0L,
    castDurationMs: Long = 0L,
    castQueueIndex: Int = -1,
    castQueueOrder: List<BaseItemDto> = emptyList(),
    castRepeatMode: Int = Player.REPEAT_MODE_OFF,
    imageUrl: (BaseItemDto) -> String = { "" },
) {
    // Polling more often than once a second matters visually on a high
    // refresh-rate screen (e.g. 120Hz): a 1s step made the seek bar and the
    // lyrics highlight visibly "jump" instead of gliding. 200ms is still
    // cheap (Media3 position reads + a data class copy) but five times
    // smoother, and is paired with a short tween on the slider below so the
    // bar glides between polls instead of snapping.
    LaunchedEffect(nowPlaying.isPlaying) {
        while (nowPlaying.isPlaying) {
            delay(200)
            onPoll()
        }
    }

    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var displayMode by remember { mutableStateOf(initialDisplayMode) }

    // While casting, position/duration/playing-state come from the Cast
    // device's own reported status (kept fresh reactively by
    // CastManager's RemoteMediaClient callback) instead of the local
    // player - the local player is paused during casting, so its own
    // position would otherwise sit frozen at wherever it was when casting
    // started.
    val displayPositionMs = if (isCastConnected) castPositionMs else nowPlaying.positionMs
    val displayDurationMs = if (isCastConnected) castDurationMs else nowPlaying.durationMs
    val displayIsPlaying = if (isCastConnected) isCastPlaying else nowPlaying.isPlaying

    // Same reasoning, extended to the track itself: while casting, the
    // Cast device can autonomously advance to the next queue item (native
    // queue navigation) without any local skipNext() call happening, so
    // local nowPlaying's own title/artist/album/artwork/queue-position
    // can be stale while casting - the Cast device's own queue state is
    // the source of truth in that case.
    val castCurrent = if (isCastConnected && castQueueIndex >= 0) castQueueOrder.getOrNull(castQueueIndex) else null
    val displayQueue = if (isCastConnected) {
        castQueueOrder
    } else if (nowPlaying.shuffleEnabled && nowPlaying.shuffledOrder.isNotEmpty() && nowPlaying.queue.isNotEmpty()) {
        nowPlaying.shuffledOrder.map { nowPlaying.queue[it] }
    } else {
        nowPlaying.queue
    }
    val displayQueueIndex = if (isCastConnected) {
        castQueueIndex
    } else if (nowPlaying.shuffleEnabled && nowPlaying.shuffledOrder.isNotEmpty() && nowPlaying.queue.isNotEmpty()) {
        val currentTrack = nowPlaying.queue.getOrNull(nowPlaying.queueIndex)
        displayQueue.indexOfFirst { it.id == currentTrack?.id }.takeIf { it >= 0 } ?: 0
    } else {
        nowPlaying.queueIndex
    }
    val displayTitle = castCurrent?.name ?: nowPlaying.title
    val displayArtist = castCurrent?.displayArtist?.takeIf { it.isNotBlank() } ?: nowPlaying.artist
    val displayAlbum = castCurrent?.album ?: nowPlaying.album
    val displayArtworkUrl = castCurrent?.let { imageUrl(it) }?.takeIf { it.isNotEmpty() } ?: nowPlaying.artworkUrl

    // System Back while viewing Letra/Fila returns to the default Capa view
    // first, instead of immediately closing the player - only once already
    // on Capa does Back fall through to the app's own handling (which
    // closes the player).
    androidx.activity.compose.BackHandler(enabled = displayMode != PlayerDisplayMode.ART) {
        displayMode = PlayerDisplayMode.ART
    }

    // Drag-to-dismiss AND the opening slide-up animation both live on this one
    // Animatable now (previously the opening slide was owned by an outer
    // AnimatedVisibility, which could end up fighting with this drag animation
    // and leave the player unable to reopen - see beta5/beta6 notes).
    val density = LocalDensity.current
    val offscreenPx = with(density) { 2000.dp.toPx() }
    val offsetY = remember { Animatable(offscreenPx) }
    val dragScope = rememberCoroutineScope()
    val dismissThresholdPx = with(density) { 120.dp.toPx() }

    LaunchedEffect(Unit) {
        offsetY.animateTo(0f, animationSpec = tween(300))
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .offset { IntOffset(0, offsetY.value.roundToInt()) }
            .graphicsLayer {
                alpha = 1f - (offsetY.value / offscreenPx).coerceIn(0f, 0.5f)
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragScope.launch {
                            offsetY.snapTo((offsetY.value + dragAmount).coerceAtLeast(0f))
                        }
                    },
                    onDragEnd = {
                        dragScope.launch {
                            if (offsetY.value > dismissThresholdPx) {
                                offsetY.animateTo(offscreenPx, animationSpec = tween(200))
                                onClose()
                            } else {
                                offsetY.animateTo(0f)
                            }
                        }
                    },
                )
            }
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.ExpandMore, contentDescription = "Fechar")
            }
            Row {
                if (isCastAvailable) {
                    com.jellyfinmusic.player.ui.components.CastButton(modifier = Modifier.size(48.dp))
                }
                IconButton(onClick = { displayMode = if (displayMode == PlayerDisplayMode.QUEUE) PlayerDisplayMode.ART else PlayerDisplayMode.QUEUE }) {
                    Icon(
                        Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = if (displayMode == PlayerDisplayMode.QUEUE) "Ver capa" else "Ver lista de reprodução",
                        tint = if (displayMode == PlayerDisplayMode.QUEUE) AccentGreen else MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = { displayMode = if (displayMode == PlayerDisplayMode.LYRICS) PlayerDisplayMode.ART else PlayerDisplayMode.LYRICS }) {
                    Icon(
                        Icons.Default.Lyrics,
                        contentDescription = if (displayMode == PlayerDisplayMode.LYRICS) "Ver capa" else "Ver letra",
                        tint = if (displayMode == PlayerDisplayMode.LYRICS) AccentGreen else MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = onToggleDownload) {
                    when (downloadStatus) {
                        DownloadStatus.COMPLETED -> Icon(Icons.Default.CheckCircle, contentDescription = "Transferido - toca para remover", tint = AccentGreen)
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = AccentGreen)
                        DownloadStatus.FAILED -> Icon(Icons.Default.CloudDownload, contentDescription = "Falhou - toca para tentar de novo", tint = MaterialTheme.colorScheme.error)
                        null -> Icon(Icons.Default.CloudDownload, contentDescription = "Transferir", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                        tint = if (isFavorite) AccentGreen else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        if (isCastConnected) {
            Text(
                "A transmitir para $castDeviceName",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(16.dp))

        // All three modes share this same weight(1f) wrapper now, so the
        // slider/controls below always sit at the same vertical position no
        // matter which mode is active - previously only Lyrics/Queue used
        // weight(1f) here while Capa (art) used a fixed-height block, which
        // made the controls visibly jump position when switching modes.
        Column(Modifier.weight(1f)) {
            if (displayMode == PlayerDisplayMode.LYRICS) {
                Text(
                displayTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(),
            )
                Text(
                    displayArtist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onOpenArtist),
                )
                if (displayAlbum.isNotEmpty()) {
                    Text(
                        displayAlbum,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onOpenAlbum),
                    )
                }
                Spacer(Modifier.height(4.dp))
                LyricsPanel(
                    state = lyricsState,
                    positionMs = displayPositionMs,
                    modifier = Modifier.weight(1f),
                )
            } else if (displayMode == PlayerDisplayMode.QUEUE) {
                Text(
                displayTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(),
            )
                Text(
                    displayArtist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onOpenArtist),
                )
                if (displayAlbum.isNotEmpty()) {
                    Text(
                        displayAlbum,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onOpenAlbum),
                    )
                }
                Spacer(Modifier.height(4.dp))
                QueuePanel(
                    queue = displayQueue,
                    currentIndex = displayQueueIndex,
                    onJumpTo = { index ->
                        if (isCastConnected) {
                            onCastJumpToQueue(index)
                        } else {
                            val realIndex = if (nowPlaying.shuffleEnabled && nowPlaying.shuffledOrder.isNotEmpty() && nowPlaying.queue.isNotEmpty()) {
                                nowPlaying.shuffledOrder[index]
                            } else {
                                index
                            }
                            onJumpToQueue(realIndex)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    isPlaying = displayIsPlaying,
                )
            } else {
                var horizontalDragAccum by remember { mutableFloatStateOf(0f) }
                // Guards against a single continuous swipe re-crossing the
                // threshold and firing onNext()/onPrevious() a second time
                // before the finger is even lifted - that was skipping two
                // tracks per swipe, with the first one flashing on screen
                // for a fraction of a second before the real target loaded.
                var hasSkippedThisDrag by remember { mutableStateOf(false) }
                val swipeThresholdPx = with(density) { 80.dp.toPx() }
                val artAlpha = remember { Animatable(1f) }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer { alpha = artAlpha.value }
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(Unit) {
                            // Swipe right-to-left = next, left-to-right = previous.
                            // Scoped to just the artwork (not the full screen) so it
                            // never competes with the vertical drag-to-dismiss on the
                            // rest of the screen or the horizontal seek Slider below.
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    horizontalDragAccum = 0f
                                    hasSkippedThisDrag = false
                                },
                                onDragEnd = {
                                    horizontalDragAccum = 0f
                                    hasSkippedThisDrag = false
                                    dragScope.launch { artAlpha.animateTo(1f, animationSpec = tween(200)) }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    horizontalDragAccum += dragAmount
                                    dragScope.launch {
                                        artAlpha.snapTo(1f - (kotlin.math.abs(horizontalDragAccum) / swipeThresholdPx).coerceIn(0f, 0.2f))
                                    }
                                    if (!hasSkippedThisDrag && horizontalDragAccum < -swipeThresholdPx) {
                                        onNext()
                                        hasSkippedThisDrag = true
                                        dragScope.launch { artAlpha.animateTo(1f, animationSpec = tween(250)) }
                                    } else if (!hasSkippedThisDrag && horizontalDragAccum > swipeThresholdPx) {
                                        onPrevious()
                                        hasSkippedThisDrag = true
                                        dragScope.launch { artAlpha.animateTo(1f, animationSpec = tween(250)) }
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (displayArtworkUrl.isNotEmpty()) {
                        AsyncImage(
                            model = displayArtworkUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(96.dp))
                    }
                }
                Spacer(Modifier.height(32.dp))
                Text(
                displayTitle,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(),
            )
                Spacer(Modifier.height(4.dp))
                Text(
                displayArtist,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = onOpenArtist),
            )
                if (displayAlbum.isNotEmpty()) {
                    Text(
                        displayAlbum,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onOpenAlbum),
                    )
                }
                if (nowPlaying.error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        nowPlaying.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        val duration = displayDurationMs.coerceAtLeast(1L)
        val rawFraction = (displayPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        // Animate towards each new poll instead of snapping to it, so the bar
        // reads as continuous motion between updates rather than five visible
        // steps per second. While the user is actively dragging, sliderPosition
        // is non-null and used directly for zero-latency feedback under the finger.
        val animatedFraction by animateFloatAsState(
            targetValue = rawFraction,
            animationSpec = tween(durationMillis = 200, easing = LinearEasing),
            label = "playback_position",
        )
        val currentFraction = sliderPosition ?: animatedFraction
        Slider(
            value = currentFraction.coerceIn(0f, 1f),
            onValueChange = { sliderPosition = it },
            onValueChangeFinished = {
                sliderPosition?.let { onSeek((it * duration).roundToInt().toLong()) }
                sliderPosition = null
            },
            colors = SliderDefaults.colors(thumbColor = AccentGreen, activeTrackColor = AccentGreen),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatMs(displayPositionMs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatMs(displayDurationMs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleShuffle, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Default.Shuffle,
                    contentDescription = "Baralhar",
                    tint = if (nowPlaying.shuffleEnabled) AccentGreen else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.SkipPrevious, contentDescription = null, modifier = Modifier.size(36.dp))
            }
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).background(AccentGreen),
            ) {
                Icon(
                    if (displayIsPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(40.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = onCycleRepeat, modifier = Modifier.size(48.dp)) {
                val displayRepeatMode = if (isCastConnected) castRepeatMode else nowPlaying.repeatMode
                Icon(
                    if (displayRepeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Repetir",
                    tint = if (displayRepeatMode != Player.REPEAT_MODE_OFF) AccentGreen else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

enum class PlayerDisplayMode { ART, LYRICS, QUEUE }
