package com.jellymusic.player.player

import com.jellymusic.player.util.AppLog
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import coil.imageLoader
import coil.request.ImageRequest
import com.jellymusic.player.data.JellyfinRepository
import com.jellymusic.player.data.ResolvedStream
import com.jellymusic.player.network.model.BaseItemDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class NowPlaying(
    val itemId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUrl: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val queue: List<BaseItemDto> = emptyList(),
    val queueIndex: Int = 0,
    val shuffleEnabled: Boolean = false,
    /** The actual play order Media3 uses internally when shuffle is on -
     * each entry is an index into [queue]. Empty when shuffle is off (the
     * queue's own order already applies then). Needed because Media3
     * reorders playback internally without ever reordering the queue list
     * we already have - without this, the Fila view kept showing tracks in
     * their original order even while shuffle was genuinely playing them
     * out of order. */
    val shuffledOrder: List<Int> = emptyList(),
    /** Mirrors Media3's Player.REPEAT_MODE_OFF/ONE/ALL directly, so no
     * translation is needed when reading from or writing to the player. */
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Set when Media3 fails to play the current track (e.g. an
     * unsupported/corrupt file, or a network error) - previously this
     * failed silently with no feedback at all. Cleared on the next
     * successful transition. */
    val error: String? = null,
    /** Set when the queue was started from a playlist (null for an album or
     * anything else): the player then says "A reproduzir a lista" + its name. */
    val sourcePlaylistId: String? = null,
    val sourcePlaylistName: String? = null,
)

/** How many tracks ahead of the current one to warm the artwork cache for. */
private const val ARTWORK_PREFETCH_COUNT = 3

/** Longest the start of a new queue waits for the server's answer about the
 * first track before falling back to the plain URL. Only used when a quality
 * limit is set: on Automático the track starts at once (the server plays the
 * file as is, and the rare track that needs a transcode is retried). */
private const val START_RESOLVE_TIMEOUT_MS = 2_000L

/** How long after the app itself changes the queue it is not compared with the player's. */
private const val OWN_QUEUE_CHANGE_MS = 15_000L

/** How long an error is held back: the service retries the track once on its
 * own (see StreamCoordinator), so the error is only shown if it is still there. */
private const val ERROR_GRACE_MS = 2_500L

/**
 * Thin wrapper around a [MediaController] bound to [PlaybackService]. Owns
 * the Jellyfin -> Media3 [MediaItem] mapping and republishes playback state
 * as a [StateFlow] for Compose to collect.
 */
class PlayerController(
    private val context: Context,
    private val repository: JellyfinRepository,
    private val downloadsManager: com.jellymusic.player.download.DownloadsManager,
    private val stateStore: PlaybackStateStore,
) {
    private var controller: MediaController? = null
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var progressReportJob: Job? = null

    /** The coroutine that resolves the first track and then hands a new queue
     * to the player - cancelled when another queue is started meanwhile. */
    private var playQueueJob: Job? = null

    /** While this app is itself changing the queue (a new one, or more tracks
     * at the end), the player's queue and [NowPlaying.queue] differ for a
     * moment; [syncQueueFromPlayer] stays out of it until this time. */
    private var ownQueueChangeUntilMs = 0L

    private val _nowPlaying = MutableStateFlow(NowPlaying())
    val nowPlaying: StateFlow<NowPlaying> = _nowPlaying

    fun connect(onReady: () -> Unit = {}) {
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener({
            controller = future.get()
            controller?.addListener(playerListener)
            // Without this, reopening the app while a track is already
            // playing in the background (service kept running after the
            // app was closed) left the UI showing nothing at all - the
            // listener above only fires on *future* changes, and if
            // nothing changes right after reconnecting (the same track
            // just keeps playing steadily), no callback ever arrives to
            // tell the UI what's already happening.
            updateState()
            // If nothing came back from the reconnect above, the service
            // itself was killed while we were away (not just backgrounded -
            // a genuinely running service would have restored nowPlaying
            // above). Restore straight from what was last saved to disk,
            // paused and ready - rather than making the user tap a banner
            // first to get back to where they were.
            if (_nowPlaying.value.title.isEmpty()) {
                restoreSavedSession()
            }
            onReady()
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        // Without this, the periodic progress-reporting job (and any
        // other coroutine launched on this scope) kept running
        // indefinitely - never actually stopped, just orphaned once
        // nothing else referenced this controller.
        scope.cancel()
    }

    /** Android's Binder IPC has a transaction size ceiling (historically
     * ~1MB, shared across everything in flight at once, so the safe
     * practical limit per call is much smaller) - MediaController talks to
     * PlaybackService across exactly this kind of transaction, even within
     * the same process, since Media3 sessions are built to support both
     * same- and cross-process controllers uniformly. A "play all albums" on
     * a large library can mean thousands of tracks in one list; sending
     * them all in a single setMediaItems/addMediaItems call risked a
     * TransactionTooLargeException, which tends to crash the app outright
     * rather than surface as a catchable, visible error. Chunking keeps
     * every individual call safely small regardless of total queue size. */
    private val QUEUE_BATCH_SIZE = 100

    fun playQueue(
        items: List<BaseItemDto>,
        startIndex: Int,
        autoPlay: Boolean = true,
        startPositionMs: Long = 0L,
        // Off while casting: the Cast queue is rebuilt from this player's
        // shuffle order, and changing that order a moment after the queue
        // is set makes AppViewModel's observeShuffleForCast reload the
        // Cast queue a second time - not something to introduce into the
        // Chromecast path without looking at it on its own (see TODO.md).
        shuffleStartFirst: Boolean = true,
        // Runs on the main thread once the queue has actually been handed
        // to the player. The queue is applied a moment after this function
        // returns (the first track is asked about first), so anything that
        // needs the player to already hold the new queue - restoring a
        // saved shuffle order, reading the new shuffle order for Cast -
        // goes here instead of right after the call.
        onQueueReady: () -> Unit = {},
        sourcePlaylistId: String? = null,
        sourcePlaylistName: String? = null,
    ) {
        // Set first, not after, calling into the controller below:
        // setMediaItems() can synchronously fire onMediaItemTransition as
        // a side effect (Media3's own listener callback), which reads
        // this same _nowPlaying.value.queue/queueIndex to prefetch
        // upcoming artwork - if the update happened after, that callback
        // would see the NEW queueIndex (from Media3's own tracking)
        // paired with the OLD, still-stale queue (whatever was playing
        // before), which could be smaller than the new index - producing
        // a subList() range with fromIndex past the old list's size,
        // crashing prefetchArtwork with an IllegalArgumentException.
        // What was playing is stopped (reported) here, with its own position: the state
        // below is about to be overwritten with the new queue's start position, and the
        // "stopped" sent on the transition would then carry the new episode's position
        // for the old one (Jellyfin could mark it as watched, or put it back at 0).
        updateState()
        val leavingId = _nowPlaying.value.itemId
        val leavingPositionMs = _nowPlaying.value.positionMs
        if (leavingId != null) {
            stopAlreadyReportedFor = leavingId
            scope.launch { repository.reportPlaybackStopped(leavingId, leavingPositionMs) }
        }
        ownQueueChangeUntilMs = System.currentTimeMillis() + OWN_QUEUE_CHANGE_MS
        _nowPlaying.value = _nowPlaying.value.copy(
            queue = items,
            queueIndex = startIndex,
            positionMs = startPositionMs,
            sourcePlaylistId = sourcePlaylistId,
            sourcePlaylistName = sourcePlaylistName,
        )
        playQueueJob?.cancel()
        playQueueJob = scope.launch {
            // Only the track that is about to start is waited for: the
            // server says whether it plays as is or is transcoded (HLS),
            // so the player gets the right URL and type from the start.
            // Everything else in the queue keeps the plain URL until the
            // service (StreamCoordinator) reaches it a few tracks ahead.
            // Downloaded tracks play from their file and need no answer.
            val startItem = items.getOrNull(startIndex)
            val startStream: ResolvedStream? = when {
                startItem == null || downloadsManager.getLocalUri(startItem.id) != null -> null
                // A video episode in video mode: its picture stream first.
                repository.mustResolve(startItem.id) -> withTimeoutOrNull(START_RESOLVE_TIMEOUT_MS * 3) { repository.resolveStream(startItem.id) }
                // Automático: no extra round trip before the first sound.
                !repository.isQualityLimited() -> repository.cachedStream(startItem.id)
                else -> withTimeoutOrNull(START_RESOLVE_TIMEOUT_MS) { repository.resolveStream(startItem.id) }
            }
            val mediaItems = items.mapIndexed { index, item ->
                toMediaItem(item, if (index == startIndex) startStream else repository.cachedStream(item.id))
            }
            controller?.apply {
                setQueueInBatches(mediaItems, startIndex, startPositionMs, QUEUE_BATCH_SIZE)
                prepare()
                if (autoPlay) play()
                // Media3's own default shuffle order generation has no notion
                // of "this index should play first" - if shuffle is already
                // on, the just-started track can land anywhere in that random
                // order, and anything before it there becomes unreachable by
                // normal forward playback. MediaController itself has no way
                // to fix this directly (setShuffleOrder is ExoPlayer-specific,
                // not part of the shared Player interface it's limited to),
                // so this asks the service - which does have the real
                // ExoPlayer - to rebuild it instead. See ShuffleStartCoordinator
                // for the actual fix (and why it can't just act the moment the
                // command arrives).
                if (shuffleStartFirst && shuffleModeEnabled && startIndex in mediaItems.indices) {
                    // Carries the queue's total size and the starting track's
                    // id, not just the index: this command can reach the
                    // service before the queue itself has been applied to the
                    // player (confirmed against real Media3 1.5.1 - it saw 0
                    // items), so the service needs a way to recognize *which*
                    // queue this is about, to apply the order once it's there.
                    sendCustomCommand(
                        SessionCommand(PlaybackSessionCallback.ACTION_SET_SHUFFLE_START, Bundle.EMPTY),
                        PlaybackSessionCallback.startFirstArgs(startIndex, mediaItems.size, mediaItems[startIndex].mediaId),
                    )
                }
            }
            prefetchArtwork(items, startIndex)
            onQueueReady()
        }
    }

    /** Adds more tracks to the end of whatever's already playing, without
     * interrupting it - lets "play all albums" start on just the first
     * album's tracks and grow the queue in the background as the rest
     * arrive, instead of making the user wait for every album to load
     * before hearing anything. No-op if nothing is currently playing. */
    fun appendToQueue(items: List<BaseItemDto>) {
        if (items.isEmpty()) return
        val mediaItems = items.map { toMediaItem(it, repository.cachedStream(it.id)) }
        mediaItems.chunked(QUEUE_BATCH_SIZE).forEach { controller?.addMediaItems(it) }
        val current = _nowPlaying.value
        ownQueueChangeUntilMs = System.currentTimeMillis() + OWN_QUEUE_CHANGE_MS
        _nowPlaying.value = current.copy(queue = current.queue + items)
    }

    fun togglePlayPause() {
        controller?.let { c -> if (c.isPlaying) c.pause() else c.play() }
    }

    /** Unlike [togglePlayPause], always pauses regardless of current state -
     * needed so casting can reliably stop local playback when it takes
     * over, without depending on a toggle's current-state guess. */
    fun pause() {
        controller?.pause()
    }

    /** Mirrors [pause] - always resumes/starts playback regardless of
     * current state, needed so disconnecting from Cast can reliably
     * resume local playback without depending on a toggle's
     * current-state guess. */
    fun play() {
        controller?.play()
    }

    /** Toggles Media3's own shuffle mode - it reorders playback internally
     * (and un-reorders it when turned back off) rather than us needing to
     * shuffle/track a separate copy of the queue ourselves. */
    /** A queue of podcast episodes plays in order, once: the shuffle and repeat modes a
     * music queue left on cannot be changed from an episode (the buttons are not there). */
    fun resetShuffleAndRepeat() {
        controller?.let {
            it.shuffleModeEnabled = false
            it.repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    /** Cycles Off -> Repeat all (the whole queue loops) -> Repeat one (the
     * current track loops) -> back to Off. */
    fun cycleRepeatMode() {
        controller?.let { c ->
            c.repeatMode = when (c.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    /** Fully stops playback and clears the queue - used by swiping away the
     * mini player dock, which should end playback rather than just pause
     * it (pausing would leave the dock visible with nothing to resume). */
    fun stop() {
        updateState()
        val itemId = _nowPlaying.value.itemId
        val positionMs = _nowPlaying.value.positionMs
        stopProgressReporting()
        playQueueJob?.cancel()
        if (itemId != null) {
            scope.launch { repository.reportPlaybackStopped(itemId, positionMs) }
        }
        controller?.apply {
            stop()
            clearMediaItems()
        }
        _nowPlaying.value = NowPlaying()
        stateStore.clear()
    }

    /** Same as [stop], for signing out: the "stopped" report is awaited (at most
     * 2 s) because it needs the session, which is cleared right after. */
    suspend fun stopAndReport() {
        updateState()
        val itemId = _nowPlaying.value.itemId
        val positionMs = _nowPlaying.value.positionMs
        stopProgressReporting()
        playQueueJob?.cancel()
        controller?.apply {
            stop()
            clearMediaItems()
        }
        _nowPlaying.value = NowPlaying()
        stateStore.clear()
        if (itemId != null) withTimeoutOrNull(2_000L) { repository.reportPlaybackStopped(itemId, positionMs) }
    }

    // --- Video (podcast episodes) ---
    private val _videoSize = MutableStateFlow(androidx.media3.common.VideoSize.UNKNOWN)
    /** Size of the picture being played (UNKNOWN when there is none). */
    val videoSize: StateFlow<androidx.media3.common.VideoSize> = _videoSize

    /** Picture views that exist right now, oldest first (the player page, the mini player, the
     * full-screen page). The last one is the one that is drawn on; when it goes away the one
     * before it takes over again. Without this, leaving full screen left the player page with a
     * view nobody had connected to the video. */
    private val videoSurfaces = mutableListOf<android.view.SurfaceView>()

    /** Draws the picture on [view] (null to let go of the surface [previous]). */
    fun setVideoSurface(view: android.view.SurfaceView?, previous: android.view.SurfaceView? = null) {
        if (view != null) {
            videoSurfaces.remove(view)
            videoSurfaces.add(view)
            AppLog.d("Video", "Imagem ligada a uma vista (${videoSurfaces.size} vista(s))")
            controller?.setVideoSurfaceView(view)
        } else if (previous != null) {
            val wasLast = videoSurfaces.lastOrNull() === previous
            videoSurfaces.remove(previous)
            controller?.clearVideoSurfaceView(previous)
            val next = videoSurfaces.lastOrNull()
            AppLog.d("Video", "Vista solta (${videoSurfaces.size} restante(s), era a ativa: $wasLast)")
            if (next != null) controller?.setVideoSurfaceView(next)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
    }

    /** The speed the user chose for podcast episodes; music always plays at 1x. */
    @Volatile
    var episodeSpeed: Float = 1f
        private set

    /** Saves the chosen episode speed and applies it now when an episode is playing. */
    fun setEpisodeSpeed(speed: Float) {
        episodeSpeed = speed
        val s = _nowPlaying.value
        if (s.queue.getOrNull(s.queueIndex)?.isEpisode == true) controller?.setPlaybackSpeed(speed)
    }

    /** Episodes at the chosen speed, everything else at normal speed. */
    private fun applySpeedFor(state: NowPlaying) {
        val wanted = if (state.queue.getOrNull(state.queueIndex)?.isEpisode == true) episodeSpeed else 1f
        val c = controller ?: return
        if (c.playbackParameters.speed != wanted) c.setPlaybackSpeed(wanted)
    }

    fun initEpisodeSpeed(speed: Float) { episodeSpeed = speed }

    fun skipNext() = controller?.seekToNextMediaItem()
    fun skipPrevious() = controller?.seekToPreviousMediaItem()
    /** Seeks to [positionMs] on the real (server) time scale; see [lengthMismatch]. */
    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val serverDuration = serverDurationFor(c.currentMediaItem?.mediaId)
        val playerDuration = c.duration.coerceAtLeast(0)
        if (lengthMismatch(playerDuration, serverDuration)) {
            // Assume bytes grow in proportion to time: the same fraction of
            // the file in the player's (wrong) scale. The difference becomes
            // the offset used to show the real position afterwards.
            val target = (positionMs.toDouble() * playerDuration / serverDuration).toLong()
            seekOffsetMs = target - positionMs
            c.seekTo(target)
        } else {
            seekOffsetMs = 0L
            c.seekTo(positionMs)
        }
    }

    // --- Wrong track length from ExoPlayer -------------------------------
    // Some MP3s have no usable VBR header, or begin with a frame whose bitrate
    // is far from the average. ExoPlayer then estimates the total length as
    // size / bitrate-of-first-frame, e.g. 17:54 for a 2:57 track (while the
    // server, Jellyfin's app and web know the right value). Playback itself
    // is fine and the position runs in real time; only the length (and where
    // a seek lands) is off. So when the server's stored length disagrees a
    // lot, the server's length is shown and seeks are rescaled.
    private val serverDurations = HashMap<String, Long>()
    private val serverDurationRequested = HashSet<String>()
    private var seekOffsetMs = 0L

    private fun lengthMismatch(playerDurationMs: Long, serverDurationMs: Long): Boolean =
        playerDurationMs > 0 && serverDurationMs > 0 &&
            kotlin.math.abs(playerDurationMs - serverDurationMs) > maxOf(3_000L, serverDurationMs * 3 / 100)

    /** The server's stored length of a track in ms, or 0 while unknown (it is
     * then looked up once in the background and the state refreshed). */
    private fun serverDurationFor(itemId: String?): Long {
        if (itemId == null) return 0L
        serverDurations[itemId]?.let { return it }
        val fromQueue = _nowPlaying.value.queue.firstOrNull { it.id == itemId }?.runTimeTicks?.div(10_000L) ?: 0L
        if (fromQueue > 0) {
            serverDurations[itemId] = fromQueue
            return fromQueue
        }
        if (serverDurationRequested.add(itemId)) {
            scope.launch {
                val details = runCatching { repository.getItemDetails(itemId) }.getOrNull()
                val ticks = details?.runTimeTicks ?: details?.mediaSources?.firstOrNull()?.runTimeTicks
                if (ticks != null && ticks > 0) {
                    serverDurations[itemId] = ticks / 10_000L
                    updateState()
                }
            }
        }
        return 0L
    }

    /** Jumps straight to a track elsewhere in the current queue (from the
     * queue view) instead of stepping through with next/previous. */
    fun jumpToQueueIndex(index: Int) = controller?.seekTo(index, 0L)

    /** Same as [jumpToQueueIndex], but to a specific position within that
     * track rather than always the start - used to resume local playback
     * exactly where Cast left off when disconnecting mid-session, not at
     * position 0. A single seekTo(index, positionMs) call, not a jump
     * followed by a separate seek, so there's no intermediate state where
     * the track has changed but the position briefly resets to 0. */
    fun seekToQueueIndexAndPosition(index: Int, positionMs: Long) = controller?.seekTo(index, positionMs)

    /** Fallback chain: the track's own art if it has one, otherwise the
     * album's, otherwise the artist's - many tracks aren't individually
     * tagged with artwork even when their album/artist is. */
    /** Fallback chain: the track's own art if it has one, otherwise the
     * album's, otherwise the artist's - many tracks aren't individually
     * tagged with artwork even when their album/artist is. Also checks for
     * a locally cached copy first (downloaded tracks cache their artwork
     * alongside the audio), so this works fully offline too. */
    private fun resolveArtworkUrl(item: BaseItemDto): String {
        downloadsManager.getLocalArtworkUri(item.id)?.let { return it }
        return repository.resolveArtworkUrl(item)
    }

    /** Warms Coil's cache for the next few tracks' artwork ahead of time, so
     * it's already there by the time playback reaches them instead of
     * popping in - the "load the next 3 tracks' art in advance" ask. The
     * audio itself doesn't need this treatment: the whole queue is already
     * handed to ExoPlayer up front via [MediaController.setMediaItems],
     * which buffers ahead on its own. */
    /** Keeps the server's own record of "how far into this track" fresh
     * while actively playing - without this, the only reports would be
     * at track start/stop, and the server would think you were still at
     * position 0 the whole time in between (harmless for "Tocadas
     * recentemente", but would make "Continua a ouvir" always resume from
     * the very beginning instead of where you actually left off). Runs
     * only while genuinely playing - paused/stopped states don't need a
     * ticking timer, their own single report already captures the
     * correct position. */
    private fun startProgressReporting() {
        progressReportJob?.cancel()
        progressReportJob = scope.launch {
            while (isActive) {
                delay(30_000)
                // The screen may be off (nobody polls the position then): read it now,
                // or the server would be told where the track was when the screen went off.
                updateState()
                val current = _nowPlaying.value
                val itemId = current.itemId ?: continue
                repository.reportPlaybackProgress(itemId, current.positionMs, isPaused = !current.isPlaying)
            }
        }
    }

    private fun stopProgressReporting() {
        progressReportJob?.cancel()
        progressReportJob = null
    }

    private fun prefetchArtwork(items: List<BaseItemDto>, fromIndex: Int) {
        if (items.isEmpty()) return
        val safeFrom = fromIndex.coerceIn(0, items.size - 1)
        val upcoming = items.subList(safeFrom, (safeFrom + 1 + ARTWORK_PREFETCH_COUNT).coerceAtMost(items.size))
        val loader = context.imageLoader
        for (item in upcoming) {
            val url = resolveArtworkUrl(item)
            if (url.isNotEmpty()) {
                loader.enqueue(ImageRequest.Builder(context).data(url).build())
            }
        }
    }

    private fun toMediaItem(item: BaseItemDto, stream: ResolvedStream? = null): MediaItem {
        val artwork = resolveArtworkUrl(item)
        val metadata = MediaMetadata.Builder()
            .setTitle(item.name)
            .setArtist(item.displayArtist)
            .setAlbumTitle(item.album)
            .setArtworkUri(if (artwork.isNotEmpty()) android.net.Uri.parse(artwork) else null)
            .build()
        val builder = MediaItem.Builder()
            .setMediaId(item.id)
            .setMediaMetadata(metadata)
        val localUri = downloadsManager.getLocalUri(item.id)
        when {
            // Downloaded: played from the file, no server involved.
            localUri != null -> builder.setUri(localUri)
            // The server's answer: the file as is, or an HLS transcode,
            // which the player can only read when told it is HLS.
            stream != null -> {
                builder.setUri(stream.url)
                if (stream.isHls) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            // Not asked about yet (or the server could not be asked).
            else -> builder.setUri(repository.streamUrl(item.id))
        }
        return builder.build()
    }

    private fun showError(error: PlaybackException) {
        val message = when (error.errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            -> "Não foi possível reproduzir este ficheiro (formato não suportado neste dispositivo)."
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            -> "Não foi possível contactar o servidor para reproduzir esta faixa."
            else -> "Erro ao reproduzir: ${error.errorCodeName}"
        }
        _nowPlaying.value = _nowPlaying.value.copy(error = message)
    }

    private val playerListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            _videoSize.value = videoSize
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateState()
            // Saved on pause specifically, not on every play/pause toggle:
            // pausing is exactly the moment a paused/idle service becomes
            // eligible for the OS to reclaim, so that's when a snapshot is
            // actually needed on disk in case it happens.
            if (!isPlaying) saveCurrentState()

            val current = _nowPlaying.value
            val itemId = current.itemId
            if (itemId != null) {
                scope.launch { repository.reportPlaybackProgress(itemId, current.positionMs, isPaused = !isPlaying) }
            }
            if (isPlaying) startProgressReporting() else stopProgressReporting()
        }

        /** The track that just ended and where (item id, position), set by the
         * position discontinuity that comes right before a transition. */
        private var endedTrack: Pair<String, Long>? = null

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            val oldId = oldPosition.mediaItem?.mediaId ?: return
            if (oldId != newPosition.mediaItem?.mediaId) endedTrack = oldId to oldPosition.positionMs
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            shuffleOrderDirty = true
            // The service swaps the URL of the track that is playing when it
            // retries it after an error. That shows up here as a "transition"
            // to the same track: not a new play, so nothing is reported.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                mediaItem != null &&
                mediaItem.mediaId == _nowPlaying.value.itemId
            ) {
                stopAlreadyReportedFor = null
                updateState()
                return
            }
            // Captured before updateState() below overwrites _nowPlaying
            // with the new track's info - this is what "stopped" gets
            // reported against.
            val previousItemId = _nowPlaying.value.itemId
            val stopAlreadyReported = previousItemId != null && previousItemId == stopAlreadyReportedFor
            stopAlreadyReportedFor = null
            // Where the previous track really ended (Media3 says it just before the
            // transition); the last polled position can be minutes old with the screen off.
            val ended = endedTrack
            endedTrack = null
            val previousPositionMs = when {
                ended != null && ended.first == previousItemId && seekOffsetMs == 0L -> ended.second
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && _nowPlaying.value.durationMs > 0 -> _nowPlaying.value.durationMs
                else -> _nowPlaying.value.positionMs
            }

            // A new track started - any previous error no longer applies.
            seekOffsetMs = 0L
            _nowPlaying.value = _nowPlaying.value.copy(error = null)
            updateState()
            val state = _nowPlaying.value
            applySpeedFor(state)
            if (state.queue.isNotEmpty()) prefetchArtwork(state.queue, state.queueIndex)
            saveCurrentState()

            resumeEpisodeIfNeeded(reason, state)

            stopProgressReporting()
            scope.launch {
                // (Same id as the new track: the state was already moved to it by the timeline
                // change that came first, so there is no "previous" to report.)
                if (previousItemId != null && !stopAlreadyReported && previousItemId != state.itemId) {
                    repository.reportPlaybackStopped(previousItemId, previousPositionMs)
                }
                val newItemId = state.itemId
                if (newItemId != null) {
                    if (state.queue.getOrNull(state.queueIndex)?.isEpisode == true) {
                        repository.unmarkEpisodeIfWatched(newItemId)
                    }
                    repository.reportPlaybackStart(newItemId, state.positionMs)
                    if (state.isPlaying) startProgressReporting()
                }
            }
        }

        /** Skipping to a podcast episode (next / previous / the previous one
         * ending) resumes it where it was left, like opening it from the list
         * does, instead of from 0. */
        private fun resumeEpisodeIfNeeded(reason: Int, state: NowPlaying) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
            ) return
            val episode = state.queue.getOrNull(state.queueIndex)?.takeIf { it.isEpisode && it.id == state.itemId } ?: return
            val durationMs = (episode.runTimeTicks ?: 0L) / 10_000
            val known = repository.lastKnownPositionMs(episode.id)
            val positionMs = known ?: ((episode.userData?.playbackPositionTicks ?: 0L) / 10_000)
            val played = known == null && episode.userData?.played == true
            val resumeMs = if (played || positionMs < 5_000L || (durationMs > 0 && positionMs > durationMs - 15_000L)) 0L else positionMs
            if (resumeMs > 0L && (controller?.currentPosition ?: 0L) < 2_000L) controller?.seekTo(resumeMs)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            updateState()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            shuffleOrderDirty = true
            updateState()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            shuffleOrderDirty = true
            updateState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            updateState()
        }

        override fun onPlayerError(error: PlaybackException) {
            // The service retries the track once on its own; this is only
            // shown if the error is still there afterwards.
            scope.launch {
                delay(ERROR_GRACE_MS)
                if (controller?.playerError != null) showError(error)
            }
        }
    }

    private fun updateState() {
        val c = controller ?: return
        syncQueueFromPlayer(c)
        val md = c.mediaMetadata
        val currentQueue = _nowPlaying.value.queue
        val index = c.currentMediaItemIndex
        val currentItemId = c.currentMediaItem?.mediaId
        val playerDuration = c.duration.coerceAtLeast(0)
        val serverDuration = serverDurationFor(currentItemId)
        val wrongLength = lengthMismatch(playerDuration, serverDuration)
        val rawPosition = c.currentPosition.coerceAtLeast(0)
        _nowPlaying.value = _nowPlaying.value.copy(
            itemId = currentItemId,
            title = md.title?.toString() ?: "",
            artist = md.artist?.toString() ?: "",
            album = md.albumTitle?.toString() ?: "",
            artworkUrl = md.artworkUri?.toString() ?: "",
            isPlaying = c.isPlaying,
            positionMs = if (wrongLength) (rawPosition - seekOffsetMs).coerceIn(0L, serverDuration) else rawPosition,
            durationMs = if (wrongLength) serverDuration else playerDuration,
            queueIndex = if (index >= 0) index else currentQueue.indexOfFirst { it.id == c.currentMediaItem?.mediaId }.coerceAtLeast(0),
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            shuffledOrder = if (c.shuffleModeEnabled) shuffledOrderOf(c) else emptyList(),
        )
    }

    /** The order only changes with the queue, the shuffle mode or a new track, but
     * the state is refreshed several times a second: walking the whole queue every
     * time was wasted work, so it is only redone after one of those. */
    /** The track [playQueue] already reported as stopped (so the transition does not). */
    private var stopAlreadyReportedFor: String? = null

    private var shuffledOrderCache: List<Int> = emptyList()
    private var shuffleOrderDirty = true

    private fun shuffledOrderOf(c: Player): List<Int> {
        if (shuffleOrderDirty || shuffledOrderCache.size != c.mediaItemCount) {
            shuffledOrderCache = computeShuffledOrder(c)
            shuffleOrderDirty = false
        }
        return shuffledOrderCache
    }

    /** The queue can also be set by someone else - Android Auto, the Assistant.
     * The list kept here would then describe a queue that is no longer playing
     * (and would be saved as the one to restore), so it is rebuilt from the
     * player's own items. Does nothing while this app is changing the queue. */
    private fun syncQueueFromPlayer(c: Player) {
        if (System.currentTimeMillis() < ownQueueChangeUntilMs) return
        val count = c.mediaItemCount
        if (count == 0) return
        val queue = _nowPlaying.value.queue
        val sameQueue = queue.size == count && queue.getOrNull(c.currentMediaItemIndex)?.id == c.currentMediaItem?.mediaId
        if (sameQueue) return
        val rebuilt = List(count) { i ->
            val item = c.getMediaItemAt(i)
            val md = item.mediaMetadata
            // What this app already knows about the item (an episode's type, show and
            // picture track) is kept: the player's own copy only has the music basics,
            // and rebuilding from it made a restored episode look like a song.
            queue.firstOrNull { it.id == item.mediaId }?.let { return@List it }
            repository.episodeHasVideo(item.mediaId)?.let { hasVideo ->
                return@List BaseItemDto(
                    id = item.mediaId,
                    name = md.title?.toString(),
                    artists = emptyList(),
                    type = "Episode",
                    seriesName = md.artist?.toString()?.takeIf { it.isNotBlank() },
                    mediaType = if (hasVideo) "Video" else null,
                    runTimeTicks = md.durationMs?.let { it * 10_000 },
                )
            }
            BaseItemDto(
                id = item.mediaId,
                name = md.title?.toString(),
                album = md.albumTitle?.toString(),
                albumId = md.extras?.getString("albumId"),
                artists = listOfNotNull(md.artist?.toString()?.takeIf { it.isNotBlank() }),
                type = "Audio",
                runTimeTicks = md.durationMs?.let { it * 10_000 },
            )
        }
        // A queue changed from outside (the car, the Assistant) is no longer the playlist.
        _nowPlaying.value = _nowPlaying.value.copy(queue = rebuilt, sourcePlaylistId = null, sourcePlaylistName = null)
    }

    /** Walks Media3's Timeline in shuffle order, following the same
     * "next window" chain the player itself uses to decide what plays
     * after what - the only reliable way to know the real shuffled order,
     * since Media3 never reorders the queue list itself, only its internal
     * playback traversal. */
    private fun computeShuffledOrder(c: Player): List<Int> {
        val timeline = c.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val order = mutableListOf<Int>()
        var index = timeline.getFirstWindowIndex(true)
        var guard = 0
        while (index != C.INDEX_UNSET && guard < timeline.windowCount) {
            order.add(index)
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
            guard++
        }
        return order
    }

    /** Call periodically (e.g. every second) from the UI to refresh the seek position. */
    fun pollPosition() = updateState()

    private fun saveCurrentState() {
        val state = _nowPlaying.value
        if (state.queue.isEmpty()) return
        stateStore.save(
            SavedPlaybackState(
                queue = state.queue.map {
                    SavedTrack(
                        id = it.id,
                        title = it.name ?: "",
                        artist = it.displayArtist,
                        album = it.album,
                        albumId = it.albumId,
                        type = it.type.takeIf { type -> type == "Episode" },
                        seriesId = it.seriesId,
                        seriesName = it.seriesName,
                        hasVideo = it.isEpisode && it.hasVideo,
                    )
                },
                queueIndex = state.queueIndex,
                positionMs = state.positionMs,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
                shuffleOrder = if (state.shuffleEnabled) state.shuffledOrder else emptyList(),
                sourcePlaylistId = state.sourcePlaylistId,
                sourcePlaylistName = state.sourcePlaylistName,
            ),
        )
    }

    /** Restores exactly where the last session left off, straight from the
     * disk snapshot - called automatically from [connect] when the service
     * was found dead on reconnect, so the app opens directly into the
     * paused, ready-to-play state rather than asking the user to tap
     * something first. See [saveCurrentState] for what's saved and when. */
    private fun restoreSavedSession() {
        val saved = stateStore.load() ?: return
        val items = saved.queue.map { track ->
            val episode = track.type == "Episode"
            // Tell the repository this is an episode, so it is played the way
            // episodes are (audio-only stream for a video one), not as music.
            if (episode) repository.rememberEpisode(track.id, track.hasVideo)
            BaseItemDto(
                id = track.id,
                name = track.title,
                type = if (episode) "Episode" else "Audio",
                album = track.album,
                albumId = track.albumId,
                artists = if (episode) emptyList() else listOfNotNull(track.artist.takeIf { it.isNotBlank() }),
                seriesId = track.seriesId,
                seriesName = track.seriesName ?: if (episode) track.artist.takeIf { it.isNotBlank() } else null,
                mediaType = if (track.hasVideo) "Video" else null,
            )
        }
        if (items.isEmpty()) return
        val queueIndex = saved.queueIndex.coerceIn(0, items.size - 1)
        playQueue(
            items,
            queueIndex,
            autoPlay = false,
            startPositionMs = saved.positionMs.coerceAtLeast(0),
            // The saved shuffle/repeat state is applied once the restored queue
            // is really in the player (it is handed over a moment later, after
            // the current track has been asked about).
            onQueueReady = {
                if (saved.shuffleEnabled) {
                    controller?.shuffleModeEnabled = true
                    // The saved order only counts if it still describes this exact
                    // queue (same size, valid permutation) - otherwise fall back to
                    // whatever order ExoPlayer made, as before.
                    if (saved.shuffleOrder.size == items.size) {
                        controller?.sendCustomCommand(
                            SessionCommand(PlaybackSessionCallback.ACTION_SET_SHUFFLE_ORDER, Bundle.EMPTY),
                            PlaybackSessionCallback.exactOrderArgs(saved.shuffleOrder.toIntArray(), queueIndex, items[queueIndex].id),
                        )
                    }
                }
                if (saved.repeatMode != Player.REPEAT_MODE_OFF) controller?.repeatMode = saved.repeatMode
            },
            sourcePlaylistId = saved.sourcePlaylistId,
            sourcePlaylistName = saved.sourcePlaylistName,
        )
    }
}
