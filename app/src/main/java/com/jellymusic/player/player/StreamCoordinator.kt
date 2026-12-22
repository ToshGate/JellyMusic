package com.jellymusic.player.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import com.jellymusic.player.data.JellyfinRepository
import com.jellymusic.player.data.ResolvedStream
import com.jellymusic.player.download.DownloadsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** The same item with the URL (and, for HLS, the type) the server answered with. */
internal fun MediaItem.withStream(stream: ResolvedStream): MediaItem =
    buildUpon()
        .setUri(stream.url)
        .setMimeType(if (stream.isHls) MimeTypes.APPLICATION_M3U8 else null)
        .build()

/**
 * Keeps the queue's URLs right while it plays. It lives in the service, next
 * to the real player, so it works whoever started the queue: the app, Android
 * Auto, the Assistant or a headset button.
 *
 * - **Look-ahead:** whenever the current track changes (or the queue, the
 *   shuffle/repeat mode or the quality changes), the next [UPCOMING] tracks in
 *   the order the player will really play them are asked about with
 *   PlaybackInfo, in parallel, and their URLs swapped in the queue - the
 *   server says whether a track plays as is or as an HLS transcode, and the
 *   player then gets the right URL and type before it gets there. The track
 *   that is playing is never touched by this (swapping it would restart it).
 * - **Retry:** if the current track fails to play (it was reached before its
 *   answer arrived, or the answer went stale), the server is asked again, the
 *   URL swapped and playback resumes at the same position - once per track.
 *
 * Everything runs on the main thread (the player's application thread).
 */
class StreamCoordinator(
    private val player: ExoPlayer,
    private val repository: JellyfinRepository,
    private val downloads: DownloadsManager,
    private val shuffle: ShuffleStartCoordinator,
    private val scope: CoroutineScope,
) : Player.Listener {

    private var windowJob: Job? = null
    private val retried = HashSet<String>()

    /** True while this class itself swaps an item, so the timeline change that
     * causes is not taken for a new queue. */
    private var swapping = false

    fun start() {
        player.addListener(this)
        // The video screen opening or closing (see JellyfinRepository.videoMode).
        scope.launch { repository.videoMode.collect { applyVideoMode(it) } }
        // The picture track on or off: no change of stream, so no gap in the sound.
        scope.launch {
            repository.pictureVisible.collect { visible ->
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !visible)
                    .build()
            }
        }
    }

    /** Picture on or off. The picture track is only enabled while the video
     * screen is open; the episode that is playing is swapped, at the same
     * position, to the stream that has (or has not) the picture. */
    private fun applyVideoMode(on: Boolean) {
        val itemId = player.currentMediaItem?.mediaId
        if (itemId != null && repository.isVideoEpisode(itemId)) {
            val index = player.currentMediaItemIndex
            scope.launch {
                // A still valid answer is reused; the server is only asked when there is none.
                val stream = repository.resolveStream(itemId) ?: return@launch
                if (index >= player.mediaItemCount || player.getMediaItemAt(index).mediaId != itemId) return@launch
                // Another episode was chosen meanwhile (from the same list, so this
                // one is still in the queue): seeking back to it would undo that.
                if (player.currentMediaItemIndex != index || player.currentMediaItem?.mediaId != itemId) return@launch
                if (repository.videoMode.value != on) return@launch
                // Already playing this very stream (Wi-Fi: it never changes): no swap, no gap.
                if (player.getMediaItemAt(index).localConfiguration?.uri?.toString() == stream.url) return@launch
                // Read now, not before asking the server: the episode kept playing
                // while the answer came, and going back to the old position would
                // repeat that stretch of sound.
                val positionMs = player.currentPosition.coerceAtLeast(0L)
                val shouldPlay = player.playWhenReady
                swap(index, player.getMediaItemAt(index).withStream(stream))
                player.seekTo(index, positionMs)
                player.prepare()
                if (shouldPlay) player.play()
            }
        }
        resolveUpcoming()
    }

    fun release() {
        windowJob?.cancel()
        player.removeListener(this)
    }

    /** The quality changed: what was answered for the old one no longer counts. */
    fun refresh() = resolveUpcoming()

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // A real change of track ends the "retried once" memory; swapping the
        // URL of the current track (the retry itself) does not.
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) retried.clear()
        resolveUpcoming()
        // Episodes are not asked about ahead of time (they last hours): a video episode
        // reached by itself or by "next" in video mode gets its stream with the picture now.
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && repository.videoMode.value) {
            applyVideoMode(true)
        }
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (!swapping && reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) resolveUpcoming()
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = resolveUpcoming()

    override fun onRepeatModeChanged(repeatMode: Int) = resolveUpcoming()

    override fun onPlayerError(error: PlaybackException) {
        val itemId = player.currentMediaItem?.mediaId ?: return
        if (downloads.getLocalUri(itemId) != null) return
        // A file this device cannot decode will not be fixed by asking again.
        if (error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
        ) {
            return
        }
        if (!retried.add(itemId)) return
        val index = player.currentMediaItemIndex
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val shouldPlay = player.playWhenReady
        scope.launch {
            val stream = repository.resolveStream(itemId, forceRefresh = true) ?: return@launch
            if (index >= player.mediaItemCount || player.getMediaItemAt(index).mediaId != itemId) return@launch
            swap(index, player.getMediaItemAt(index).withStream(stream))
            player.seekTo(index, positionMs)
            player.prepare()
            if (shouldPlay) player.play()
        }
    }

    /** Asks the server about the next tracks, in the order the player will
     * really play them (shuffle and repeat included). Waits a moment first, so
     * a queue handed over in several pieces triggers one round, not several. */
    private fun resolveUpcoming() {
        windowJob?.cancel()
        windowJob = scope.launch {
            delay(DEBOUNCE_MS)
            val timeline = player.currentTimeline
            if (timeline.isEmpty) return@launch
            val current = player.currentMediaItemIndex
            val upcoming = ArrayList<Int>()
            var index = current
            while (upcoming.size < UPCOMING) {
                index = timeline.getNextWindowIndex(index, player.repeatMode, player.shuffleModeEnabled)
                if (index == C.INDEX_UNSET || index == current || upcoming.contains(index)) break
                upcoming.add(index)
            }
            upcoming.forEach { target -> launch { resolveAndReplace(target) } }
        }
    }

    private suspend fun resolveAndReplace(index: Int) {
        if (index < 0 || index >= player.mediaItemCount) return
        val itemId = player.getMediaItemAt(index).mediaId
        if (downloads.getLocalUri(itemId) != null) return
        // A podcast episode is not asked about in advance: its audio stream is built
        // on the spot and a video one is asked for when it starts.
        if (repository.isKnownEpisode(itemId)) return
        val stream = repository.resolveStream(itemId) ?: return
        currentCoroutineContext().ensureActive()
        // Re-read after the (slow) network call: the queue may have changed.
        if (index >= player.mediaItemCount || index == player.currentMediaItemIndex) return
        val existing = player.getMediaItemAt(index)
        if (existing.mediaId != itemId) return
        if (existing.localConfiguration?.uri?.toString() == stream.url) return
        swap(index, existing.withStream(stream))
    }

    private fun swap(index: Int, item: MediaItem) {
        swapping = true
        try {
            shuffle.replaceItemKeepingOrder(index, item)
        } finally {
            swapping = false
        }
    }

    private companion object {
        /** How many of the tracks that play next are asked about ahead of time
         * (Jellify's default look-ahead is the same). */
        const val UPCOMING = 3
        const val DEBOUNCE_MS = 100L
    }
}
