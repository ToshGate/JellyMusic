package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.res.painterResource
import com.jellymusic.player.R
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.components.SmoothArtwork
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
import com.jellymusic.player.download.DownloadStatus
import com.jellymusic.player.lyrics.LyricsState
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.player.NowPlaying
import com.jellymusic.player.ui.components.LyricsPanel
import com.jellymusic.player.ui.components.QueuePanel
import com.jellymusic.player.ui.components.AddToPlaylistSheet
import com.jellymusic.player.ui.components.PlayerOptionsSheet
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent
import com.jellymusic.player.ui.theme.FavoriteRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
    /** The header opens the playlist when the queue came from one. */
    onOpenPlaylist: () -> Unit = {},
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
    playlists: List<BaseItemDto> = emptyList(),
    onLoadPlaylists: () -> Unit = {},
    onAddToPlaylist: (playlistId: String) -> Unit = {},
    onCreatePlaylist: (name: String) -> Unit = {},
    onShowInfo: () -> Unit = {},
    /** Podcast episode: no lyrics; a video episode gets a switch between
     * picture and audio only in the lyrics button's place. */
    isEpisode: Boolean = false,
    onOpenPodcast: () -> Unit = {},
    hasVideo: Boolean = false,
    videoActive: Boolean = false,
    videoSize: androidx.media3.common.VideoSize = androidx.media3.common.VideoSize.UNKNOWN,
    onToggleVideo: () -> Unit = {},
    onAttachVideoSurface: (android.view.SurfaceView?, android.view.SurfaceView?) -> Unit = { _, _ -> },
    onOpenFullscreen: () -> Unit = {},
    playbackSpeed: Float = 1f,
    onCycleSpeed: () -> Unit = {},
) {
    // Polling more often than once a second matters visually on a high
    // refresh-rate screen (e.g. 120Hz): a 1s step made the seek bar and the
    // lyrics highlight visibly "jump" instead of gliding. 200ms is still
    // cheap (Media3 position reads + a data class copy) but five times
    // smoother, and is paired with a short tween on the slider below so the
    // bar glides between polls instead of snapping.
    // Stops while the app is not on screen (screen off / another app): the
    // 200ms ticks only matter to someone looking at the seek bar.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(nowPlaying.isPlaying, isEpisode, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            if (nowPlaying.isPlaying) onPoll()
            while (nowPlaying.isPlaying) {
                // An episode lasts hours: the bar moves a pixel in ~10 s and the counter
                // shows whole seconds, so once a second is as smooth as it can look.
                delay(if (isEpisode) 1000 else 200)
                onPoll()
            }
        }
    }

    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    // Where the user just seeked to, held until playback really gets there so the bar does not jump back first.
    var pendingSeek by remember { mutableStateOf<Float?>(null) }
    var displayMode by remember { mutableStateOf(initialDisplayMode) }
    // The two bottom sheets: the "⋮" menu and "Adicionar à lista".
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var playlistSheetFromHeart by remember { mutableStateOf(false) }
    val sheetContext = androidx.compose.ui.platform.LocalContext.current
    fun openPlaylistSheet(fromHeart: Boolean) {
        playlistSheetFromHeart = fromHeart
        onLoadPlaylists()
        showPlaylistSheet = true
    }
    // Heart: favourites the track and offers to put it in a playlist; if it
    // already is a favourite, a tap just removes it again.
    val onHeartClick = {
        val wasFavorite = isFavorite
        onToggleFavorite()
        if (!wasFavorite) openPlaylistSheet(fromHeart = true)
    }

    // The lyrics view is for reading along: do not let the screen dim or lock.
    val hostView = androidx.compose.ui.platform.LocalView.current
    val keepAwake = displayMode == PlayerDisplayMode.LYRICS || videoActive
    DisposableEffect(keepAwake) {
        hostView.keepScreenOn = keepAwake
        onDispose { hostView.keepScreenOn = false }
    }
    // A podcast has no lyrics.
    LaunchedEffect(isEpisode, displayMode) {
        if (isEpisode && displayMode == PlayerDisplayMode.LYRICS) displayMode = PlayerDisplayMode.ART
    }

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
            .background(
                // Soft tint of the app's accent fading into the normal
                // background (shorter on Fila / Letra, where the text needs
                // more calm space).
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to lerp(MaterialTheme.colorScheme.background, AccentGreen, 0.20f),
                        (if (displayMode == PlayerDisplayMode.ART) 0.7f else 0.48f) to MaterialTheme.colorScheme.background,
                        1f to MaterialTheme.colorScheme.background,
                    ),
                ),
            )
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Ti.ChevronDown, contentDescription = "Fechar", modifier = Modifier.size(28.dp))
            }
            // The only place the album shows: "A reproduzir do álbum" + its name.
            Column(
                Modifier
                    .weight(1f)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .clickable(
                        enabled = displayMode != PlayerDisplayMode.LYRICS &&
                            (displayAlbum.isNotEmpty() || nowPlaying.sourcePlaylistId != null || isEpisode),
                        onClick = when {
                            isEpisode -> onOpenPodcast
                            nowPlaying.sourcePlaylistId != null -> onOpenPlaylist
                            else -> onOpenAlbum
                        },
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              if (displayMode == PlayerDisplayMode.LYRICS) {
                // On the lyrics view the header is just what is playing - the
                // text itself takes the screen.
                Text(
                    displayTitle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    displayArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
              } else {
                // From a playlist the header names the list, not the track's own album.
                val fromPlaylist = nowPlaying.sourcePlaylistId != null
                Text(
                    when {
                        isEpisode -> "A reproduzir do podcast"
                        fromPlaylist -> "A reproduzir a lista"
                        displayAlbum.isNotEmpty() -> "A reproduzir do álbum"
                        else -> "A reproduzir"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val headerName = when {
                    isEpisode -> displayArtist
                    fromPlaylist -> nowPlaying.sourcePlaylistName.orEmpty()
                    else -> displayAlbum
                }
                if (headerName.isNotEmpty()) {
                    Text(
                        headerName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
              }
            }
            IconButton(onClick = { showOptionsSheet = true }) {
                Icon(Ti.DotsVertical, contentDescription = "Mais opções", modifier = Modifier.size(26.dp))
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
                LyricsPanel(
                    state = lyricsState,
                    positionMs = displayPositionMs,
                    modifier = Modifier.weight(1f),
                )
            } else if (displayMode == PlayerDisplayMode.QUEUE) {
                CompactTrackHeader(displayTitle, displayArtist, displayAlbum, displayArtworkUrl, if (isEpisode) onOpenPodcast else onOpenArtist, isFavorite, onHeartClick, showHeart = !isEpisode)
                Spacer(Modifier.height(14.dp))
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
                val videoAspect = if (videoSize.width > 0 && videoSize.height > 0) {
                    (videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height).coerceIn(0.6f, 2.4f)
                } else {
                    16f / 9f
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        // Always the artwork's square, so title, artist and controls
                        // stay where they are; the picture is centred in it.
                        .aspectRatio(1f)
                        // Same rounded square for the artwork and for the picture; a picture
                        // that is not square gets black bars around it.
                        .shadow(20.dp, androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                        .then(if (isEpisode) Modifier else Modifier.pointerInput(Unit) {
                            // Swipe right-to-left = next, left-to-right = previous.
                            // (Not for podcast episodes: there the swipe is off.)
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
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    // Only the picture fades while swiping, so the rounded shadow
                    // never turns into a grey square.
                    if (videoActive) {
                        // The picture takes the artwork's place, centred in the square on black.
                        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .then(if (videoAspect >= 1f) Modifier.fillMaxWidth() else Modifier.fillMaxHeight())
                                    .aspectRatio(videoAspect),
                            ) {
                                androidx.compose.ui.viewinterop.AndroidView(
                                    modifier = Modifier.fillMaxSize(),
                                    factory = { ctx -> android.view.SurfaceView(ctx).also { onAttachVideoSurface(it, null) } },
                                    onRelease = { onAttachVideoSurface(null, it) },
                                )
                            }
                            IconButton(
                                onClick = onOpenFullscreen,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                            ) {
                                Icon(Ti.Maximize, contentDescription = "Ecrã inteiro", tint = androidx.compose.ui.graphics.Color.White)
                            }
                        }
                    } else {
                        SmoothArtwork(
                            url = displayArtworkUrl,
                            title = displayAlbum.ifEmpty { displayTitle },
                            letterSize = 120.sp,
                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = artAlpha.value },
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            displayTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            displayArtist,
                            style = MaterialTheme.typography.bodyLarge,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(onClick = if (isEpisode) onOpenPodcast else onOpenArtist),
                        )
                    }
                    // Favourite: right-aligned, between the title and the artist.
                    // A podcast episode is not something to favourite.
                    if (!isEpisode) HeartButton(isFavorite, onHeartClick)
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

        Spacer(Modifier.height(8.dp))
        val duration = displayDurationMs.coerceAtLeast(1L)
        val rawFraction = (displayPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        // Animate towards each new poll instead of snapping to it, so the bar
        // reads as continuous motion between updates rather than five visible
        // steps per second. While the user is actively dragging, sliderPosition
        // is non-null and used directly for zero-latency feedback under the finger.
        val animatedFraction by animateFloatAsState(
            targetValue = pendingSeek ?: rawFraction,
            animationSpec = if (pendingSeek != null) snap() else tween(durationMillis = 200, easing = LinearEasing),
            label = "playback_position",
        )
        val currentFraction = sliderPosition ?: animatedFraction
        // Back / forward 15 s: taps pile up and the seek happens one second after
        // the last tap, so several taps are one seek. Meanwhile the counter and
        // the bar already show where it will go.
        var skipTargetMs by remember { mutableStateOf<Long?>(null) }
        fun skipBy(deltaMs: Long) {
            val end = displayDurationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
            val target = ((skipTargetMs ?: displayPositionMs) + deltaMs).coerceIn(0L, end)
            skipTargetMs = target
            pendingSeek = (target.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        }
        LaunchedEffect(skipTargetMs) {
            val target = skipTargetMs ?: return@LaunchedEffect
            delay(1000)
            onSeek(target)
            onPoll()
            skipTargetMs = null
        }

        LaunchedEffect(pendingSeek) {
            if (pendingSeek != null) {
                delay(1500)
                pendingSeek = null
            }
        }
        LaunchedEffect(rawFraction) {
            val target = pendingSeek
            if (target != null && kotlin.math.abs(rawFraction - target) < 0.015f) pendingSeek = null
        }
        val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
        Slider(
            value = currentFraction.coerceIn(0f, 1f),
            onValueChange = { sliderPosition = it },
            onValueChangeFinished = {
                sliderPosition?.let {
                    pendingSeek = it
                    onSeek((it * duration).roundToInt().toLong())
                    // Refresh the position even while paused (no polling then).
                    onPoll()
                }
                sliderPosition = null
            },
            // Thin 5dp bar with a small 16dp round thumb, as in the design.
            thumb = {
                Box(
                    Modifier
                        .size(16.dp)
                        .shadow(3.dp, androidx.compose.foundation.shape.CircleShape)
                        .background(AccentGreen, androidx.compose.foundation.shape.CircleShape),
                )
            },
            track = { state ->
                val range = state.valueRange.endInclusive - state.valueRange.start
                val frac = if (range > 0f) ((state.value - state.valueRange.start) / range).coerceIn(0f, 1f) else 0f
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                        .background(trackColor),
                ) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(AccentGreen))
                }
            },
            colors = SliderDefaults.colors(thumbColor = AccentGreen, activeTrackColor = AccentGreen),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // While dragging, the counter shows where the song / episode would resume.
            val shownPositionMs = sliderPosition?.let { (it * duration).toLong() } ?: skipTargetMs ?: displayPositionMs
            Text(formatMs(shownPositionMs), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatMs(displayDurationMs), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isEpisode) {
                SkipSecondsButton(forward = false) { skipBy(-15_000L) }
            } else {
                IconButton(onClick = onToggleShuffle, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Ti.Shuffle,
                        contentDescription = "Baralhar",
                        tint = if (nowPlaying.shuffleEnabled) AccentGreen else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                Icon(Ti.SkipBack, contentDescription = "Anterior", modifier = Modifier.size(32.dp))
            }
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(76.dp)
                    .shadow(10.dp, androidx.compose.foundation.shape.CircleShape, ambientColor = AccentGreen, spotColor = AccentGreen)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(AccentGreen),
            ) {
                Icon(
                    if (displayIsPlaying) Ti.Pause else Ti.Play,
                    contentDescription = if (displayIsPlaying) "Pausa" else "Reproduzir",
                    tint = OnAccent,
                    modifier = Modifier.size(36.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                Icon(Ti.SkipForward, contentDescription = "Seguinte", modifier = Modifier.size(32.dp))
            }
            if (isEpisode) {
                SkipSecondsButton(forward = true) { skipBy(15_000L) }
            } else {
                IconButton(onClick = onCycleRepeat, modifier = Modifier.size(48.dp)) {
                    val displayRepeatMode = if (isCastConnected) castRepeatMode else nowPlaying.repeatMode
                    Icon(
                        if (displayRepeatMode == Player.REPEAT_MODE_ONE) Ti.RepeatOnce else Ti.Repeat,
                        contentDescription = "Repetir",
                        tint = if (displayRepeatMode != Player.REPEAT_MODE_OFF) AccentGreen else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        // Cast at the left edge (as far from it as the queue button is from the right one);
        // lyrics and queue under the repeat button (lyrics to the queue's left).
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The box keeps the left slot (and so the right group's place) when there is no Cast.
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (com.jellymusic.player.ui.components.CAST_UI_ENABLED && isCastAvailable) {
                    com.jellymusic.player.ui.components.CastButton(modifier = Modifier.size(48.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
            if (isEpisode) {
                // Podcast: speed (to the left of the picture / audio button), then that button.
                // Not on Cast: the speaker plays at normal speed.
                if (!isCastConnected) PlayerTopButton(active = playbackSpeed != 1f, size = 48.dp, onClick = onCycleSpeed) {
                    val speedIcon = when (playbackSpeed) {
                        1f -> Ti.Multiplier1x
                        1.25f -> Ti.Multiplier125x
                        1.5f -> Ti.Multiplier15x
                        2f -> Ti.Multiplier2x
                        else -> null
                    }
                    val speedTint = if (playbackSpeed != 1f) AccentGreen else MaterialTheme.colorScheme.onSurface
                    if (speedIcon != null) {
                        Icon(speedIcon, contentDescription = "Velocidade ${speedLabel(playbackSpeed)}", tint = speedTint)
                    } else {
                        Text(speedLabel(playbackSpeed), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = speedTint)
                    }
                }
                // Switch between picture and audio only (only for a video episode).
                if (hasVideo) {
                    PlayerTopButton(active = videoActive, size = 48.dp, onClick = onToggleVideo) {
                        Icon(
                            if (videoActive) Ti.Headphones else Ti.Video,
                            contentDescription = if (videoActive) "Só áudio" else "Ver vídeo",
                            tint = if (videoActive) AccentGreen else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } else {
                PlayerTopButton(
                    active = displayMode == PlayerDisplayMode.LYRICS,
                    size = 48.dp,
                    onClick = { displayMode = if (displayMode == PlayerDisplayMode.LYRICS) PlayerDisplayMode.ART else PlayerDisplayMode.LYRICS },
                ) {
                    Icon(
                        Ti.Lyrics,
                        contentDescription = if (displayMode == PlayerDisplayMode.LYRICS) "Ver capa" else "Ver letra",
                        tint = if (displayMode == PlayerDisplayMode.LYRICS) AccentGreen else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            PlayerTopButton(
                active = displayMode == PlayerDisplayMode.QUEUE,
                size = 48.dp,
                onClick = { displayMode = if (displayMode == PlayerDisplayMode.QUEUE) PlayerDisplayMode.ART else PlayerDisplayMode.QUEUE },
            ) {
                Icon(
                    Ti.Queue,
                    contentDescription = if (displayMode == PlayerDisplayMode.QUEUE) "Ver capa" else "Ver lista de reprodução",
                    tint = if (displayMode == PlayerDisplayMode.QUEUE) AccentGreen else MaterialTheme.colorScheme.onSurface,
                )
            }
            }
        }
    }

    if (showOptionsSheet) {
        PlayerOptionsSheet(
            title = displayTitle,
            artist = displayArtist,
            downloadStatus = downloadStatus,
            onDismiss = { showOptionsSheet = false },
            onInfo = onShowInfo,
            onGoToArtist = onOpenArtist,
            onGoToAlbum = onOpenAlbum,
            isEpisode = isEpisode,
            onGoToPodcast = onOpenPodcast,
            onToggleDownload = onToggleDownload,
            onAddToPlaylist = { openPlaylistSheet(fromHeart = false) },
        )
    }
    if (showPlaylistSheet) {
        AddToPlaylistSheet(
            playlists = playlists,
            justFavorited = playlistSheetFromHeart,
            onDismiss = { showPlaylistSheet = false },
            onAddToExisting = { playlist ->
                onAddToPlaylist(playlist.id)
                android.widget.Toast.makeText(sheetContext, "Adicionada a «${playlist.name ?: ""}»", android.widget.Toast.LENGTH_SHORT).show()
                showPlaylistSheet = false
            },
            onCreateNew = { name ->
                onCreatePlaylist(name)
                android.widget.Toast.makeText(sheetContext, "Lista «$name» criada", android.widget.Toast.LENGTH_SHORT).show()
                showPlaylistSheet = false
            },
        )
    }
}

/** The favourite heart (44dp), red when the track is a favourite. */
@Composable
private fun HeartButton(isFavorite: Boolean, onClick: () -> Unit) {
    PlayerTopButton(active = false, onClick = onClick) {
        Icon(
            if (isFavorite) Ti.HeartFilled else Ti.Heart,
            contentDescription = if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
            tint = if (isFavorite) FavoriteRed else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 44dp round button of the player's top bar; the active view (Fila / Letra)
 * gets a soft accent-tinted background. */
@Composable
private fun PlayerTopButton(active: Boolean, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 44.dp, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (active) AccentGreen.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Fila / Letra header: small rounded cover + title, artist, album. */
@Composable
private fun CompactTrackHeader(
    title: String,
    artist: String,
    album: String,
    artworkUrl: String,
    onOpenArtist: () -> Unit,
    isFavorite: Boolean,
    onHeartClick: () -> Unit,
    showHeart: Boolean = true,
) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(64.dp)
                .shadow(8.dp, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            SmoothArtwork(artworkUrl, album.ifEmpty { title }, 26.sp, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(),
            )
            Text(
                artist,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpenArtist),
            )
        }
        if (showHeart) HeartButton(isFavorite, onHeartClick)
    }
}

/** Back / forward 15 seconds (podcasts), in the place of shuffle and repeat. */
@Composable
private fun SkipSecondsButton(forward: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            if (forward) Ti.Forward15 else Ti.Back15,
            contentDescription = if (forward) "Avançar 15 segundos" else "Recuar 15 segundos",
            modifier = Modifier.size(28.dp),
        )
    }
}

private fun formatMs(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    // Long items (podcasts) go to hours: 3:02:54, not 182:54.
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

enum class PlayerDisplayMode { ART, LYRICS, QUEUE }
