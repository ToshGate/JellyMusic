package com.jellyfinmusic.player.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.imageLoader
import coil.request.ImageRequest
import com.jellyfinmusic.player.data.JellyfinRepository
import com.jellyfinmusic.player.network.model.BaseItemDto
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
)

/** How many tracks ahead of the current one to warm the artwork cache for. */
private const val ARTWORK_PREFETCH_COUNT = 3

/**
 * Thin wrapper around a [MediaController] bound to [PlaybackService]. Owns
 * the Jellyfin -> Media3 [MediaItem] mapping and republishes playback state
 * as a [StateFlow] for Compose to collect.
 */
class PlayerController(
    private val context: Context,
    private val repository: JellyfinRepository,
    private val downloadsManager: com.jellyfinmusic.player.download.DownloadsManager,
    private val stateStore: PlaybackStateStore,
) {
    private var controller: MediaController? = null
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var progressReportJob: Job? = null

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

    fun playQueue(items: List<BaseItemDto>, startIndex: Int, autoPlay: Boolean = true, startPositionMs: Long = 0L) {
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
        _nowPlaying.value = _nowPlaying.value.copy(queue = items, queueIndex = startIndex, positionMs = startPositionMs)
        val mediaItems = items.map { toMediaItem(it) }
        val chunks = mediaItems.chunked(QUEUE_BATCH_SIZE)
        controller?.apply {
            setMediaItems(chunks.first(), startIndex, startPositionMs)
            chunks.drop(1).forEach { addMediaItems(it) }
            prepare()
            if (autoPlay) play()
        }
        prefetchArtwork(items, startIndex)
    }

    /** Adds more tracks to the end of whatever's already playing, without
     * interrupting it - lets "play all albums" start on just the first
     * album's tracks and grow the queue in the background as the rest
     * arrive, instead of making the user wait for every album to load
     * before hearing anything. No-op if nothing is currently playing. */
    fun appendToQueue(items: List<BaseItemDto>) {
        if (items.isEmpty()) return
        val mediaItems = items.map { toMediaItem(it) }
        mediaItems.chunked(QUEUE_BATCH_SIZE).forEach { controller?.addMediaItems(it) }
        val current = _nowPlaying.value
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
        val itemId = _nowPlaying.value.itemId
        val positionMs = _nowPlaying.value.positionMs
        stopProgressReporting()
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

    fun skipNext() = controller?.seekToNextMediaItem()
    fun skipPrevious() = controller?.seekToPreviousMediaItem()
    fun seekTo(positionMs: Long) = controller?.seekTo(positionMs)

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
                delay(10_000)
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

    private fun toMediaItem(item: BaseItemDto): MediaItem {
        val artwork = resolveArtworkUrl(item)
        val metadata = MediaMetadata.Builder()
            .setTitle(item.name)
            .setArtist(item.displayArtist)
            .setAlbumTitle(item.album)
            .setArtworkUri(if (artwork.isNotEmpty()) android.net.Uri.parse(artwork) else null)
            .build()
        return MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(downloadsManager.getLocalUri(item.id) ?: repository.streamUrl(item.id))
            .setMediaMetadata(metadata)
            .build()
    }

    private val playerListener = object : Player.Listener {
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

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Captured before updateState() below overwrites _nowPlaying
            // with the new track's info - this is what "stopped" gets
            // reported against.
            val previousItemId = _nowPlaying.value.itemId
            val previousPositionMs = _nowPlaying.value.positionMs

            // A new track started - any previous error no longer applies.
            _nowPlaying.value = _nowPlaying.value.copy(error = null)
            updateState()
            val state = _nowPlaying.value
            if (state.queue.isNotEmpty()) prefetchArtwork(state.queue, state.queueIndex)
            saveCurrentState()

            stopProgressReporting()
            scope.launch {
                if (previousItemId != null) repository.reportPlaybackStopped(previousItemId, previousPositionMs)
                val newItemId = state.itemId
                if (newItemId != null) {
                    repository.reportPlaybackStart(newItemId, state.positionMs)
                    if (state.isPlaying) startProgressReporting()
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            updateState()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            updateState()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            updateState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            updateState()
        }

        override fun onPlayerError(error: PlaybackException) {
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
    }

    private fun updateState() {
        val c = controller ?: return
        val md = c.mediaMetadata
        val currentQueue = _nowPlaying.value.queue
        val index = c.currentMediaItemIndex
        _nowPlaying.value = _nowPlaying.value.copy(
            itemId = c.currentMediaItem?.mediaId,
            title = md.title?.toString() ?: "",
            artist = md.artist?.toString() ?: "",
            album = md.albumTitle?.toString() ?: "",
            artworkUrl = md.artworkUri?.toString() ?: "",
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.coerceAtLeast(0),
            queueIndex = if (index >= 0) index else currentQueue.indexOfFirst { it.id == c.currentMediaItem?.mediaId }.coerceAtLeast(0),
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            shuffledOrder = if (c.shuffleModeEnabled) computeShuffledOrder(c) else emptyList(),
        )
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
                    SavedTrack(id = it.id, title = it.name ?: "", artist = it.displayArtist, album = it.album, albumId = it.albumId)
                },
                queueIndex = state.queueIndex,
                positionMs = state.positionMs,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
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
            BaseItemDto(
                id = track.id,
                name = track.title,
                type = "Audio",
                album = track.album,
                albumId = track.albumId,
                artists = listOfNotNull(track.artist.takeIf { it.isNotBlank() }),
            )
        }
        if (items.isEmpty()) return
        playQueue(
            items,
            saved.queueIndex.coerceIn(0, items.size - 1),
            autoPlay = false,
            startPositionMs = saved.positionMs.coerceAtLeast(0),
        )
        if (saved.shuffleEnabled) controller?.shuffleModeEnabled = true
        if (saved.repeatMode != Player.REPEAT_MODE_OFF) controller?.repeatMode = saved.repeatMode
    }
}
