package com.jellymusic.player.cast

import android.content.Context
import android.net.Uri
import com.jellymusic.player.util.AppLog
import androidx.media3.common.Player
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.CastState
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.images.WebImage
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
import java.util.concurrent.TimeUnit

private const val TAG = "JellyfinCast"

/** How long to wait for a queueLoad response before treating it as
 * failed. Deliberately well above the slowest *successful* load observed
 * in practice (up to ~30s) - this should only ever fire for a request
 * that's genuinely stalled, not cut off one that's just slow but still
 * working. */
private const val QUEUE_LOAD_TIMEOUT_SECONDS = 45L

/** Everything CastManager needs to cast a track - deliberately just plain
 * strings rather than depending on BaseItemDto, so this file doesn't need
 * to know anything about the network layer. */
data class CastTrackInfo(
    val title: String,
    val artist: String,
    val streamUrl: String,
    val artworkUrl: String,
    /** A podcast episode: [streamUrl] is an audio-only HLS playlist (seekable, so the
     * Chromecast can start at any point at once) instead of a progressive MP3. */
    val isEpisode: Boolean = false,
    val durationMs: Long = 0L,
    /** Declared to the receiver; must match the bytes of [streamUrl]. */
    val contentType: String = "audio/mpeg",
)

/** Wraps the Google Cast SDK for phase-1 ("simple") support, as scoped in
 * conversation: casting the single currently-playing track, with basic
 * play/pause/seek - not the app's full queue/shuffle/repeat system, which
 * stays local-only for now. Deliberately kept separate from
 * PlayerController rather than merged into one Player abstraction, so a
 * problem here can't take down local playback, and so the failure surface
 * stays small and easy to diagnose without a physical Cast device to test
 * against directly - hence the generous logging throughout. */
class CastManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var positionPollJob: Job? = null

    // Cast SDK setup can fail on devices without (or with outdated) Google
    // Play Services - caught here rather than left to crash the whole app,
    // since casting is optional functionality, not core to the app working
    // at all.
    // Not even created while the Cast UI is switched off (CAST_UI_ENABLED):
    // an initialised CastContext keeps discovering devices on the network in
    // the background, which costs battery for a feature nobody can use.
    private val castContext: CastContext? = (if (!com.jellymusic.player.ui.components.CAST_UI_ENABLED) null else runCatching { CastContext.getSharedInstance(appContext) }
        .onSuccess { AppLog.d(TAG, "CastContext initialized successfully") }
        .onFailure { AppLog.w(TAG, "CastContext unavailable (Play Services missing/outdated?): ${it.message}") }
        .getOrNull())

    private val _isAvailable = MutableStateFlow(castContext != null)
    /** Whether Cast is usable at all on this device - false typically
     * means Play Services is missing or too old. Used to decide whether
     * to even show a Cast button. */
    val isAvailable: StateFlow<Boolean> = _isAvailable

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private val _deviceName = MutableStateFlow<String?>(null)
    val deviceName: StateFlow<String?> = _deviceName

    private val _isCastPlaying = MutableStateFlow(false)
    val isCastPlaying: StateFlow<Boolean> = _isCastPlaying

    /** Non-null right after a [queueLoad] request genuinely fails or times
     * out - previously, a failed load only logged a warning with nothing
     * user-visible, so a stale "still playing" state (left over from
     * before the failed attempt) could linger with no indication anything
     * had gone wrong. Cleared back to null on the next successful load. A
     * plain string (not an enum/sealed type) since the only consumer is a
     * one-shot message shown to the person, not any further app logic. */
    private val _castError = MutableStateFlow<String?>(null)
    val castError: StateFlow<String?> = _castError

    private val _castPositionMs = MutableStateFlow(0L)
    val castPositionMs: StateFlow<Long> = _castPositionMs

    private val _castDurationMs = MutableStateFlow(0L)
    val castDurationMs: StateFlow<Long> = _castDurationMs

    /** Content ID (= CastTrackInfo.streamUrl) of the currently-playing
     * queue item, as reported by Cast. Callers use this to find the
     * track's ABSOLUTE position within their own full queue list, by
     * matching identity (contentId/streamUrl) rather than trusting any
     * numeric index Cast itself reports.
     *
     * MediaStatus.getIndexById() was tried for this originally and
     * abandoned: in practice it seemed to return a position relative to
     * Cast's own limited status-reporting window (the same small window
     * discovered earlier - see queueLoad's doc comment - that only
     * covers a few items around the current one), not the absolute
     * position in the full queue this app actually sent. Symptom
     * confirmed by testing: the reported index stayed essentially fixed
     * around the middle of that small window regardless of which track
     * was genuinely playing, making the queue panel and lyrics look
     * "stuck" on whatever track happened to be at that position in the
     * app's own list. Matching by content ID sidesteps this entirely -
     * getQueueItemById() looks an item up directly by its ID, without
     * needing to enumerate or index into Cast's own (possibly windowed)
     * queue representation. */
    private val _castCurrentContentId = MutableStateFlow<String?>(null)
    val castCurrentContentId: StateFlow<String?> = _castCurrentContentId

    /** Mirrors this app's own Player.REPEAT_MODE_OFF/ONE/ALL, translated
     * from whatever the Cast device itself reports - see
     * fromCastRepeatMode's doc comment for the translation rules. */
    private val _castRepeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val castRepeatMode: StateFlow<Int> = _castRepeatMode

    private var currentSession: CastSession? = null

    private val remoteMediaClientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            val client = currentSession?.remoteMediaClient ?: return
            logReceiverState(client)
            _isCastPlaying.value = client.isPlaying
            val status = client.mediaStatus
            val newContentId = status?.getQueueItemById(status.currentItemId)?.media?.contentId
            val trackChanged = newContentId != _castCurrentContentId.value
            // This callback can fire more than once during a single
            // transition - client.mediaInfo/approximateStreamPosition are
            // tied to whatever Cast's underlying media session is
            // currently loaded with, and can still describe the track
            // that just ended even after the queue's own current-item
            // pointer has already moved to the new one. Only trust
            // position/duration once mediaInfo's own contentId agrees
            // with what the queue reports as current - otherwise this
            // specific update is caught mid-transition, and a later call
            // (still part of the same transition) could otherwise
            // overwrite an already-correct reset with a stale pairing.
            val mediaInfoIsCurrent = client.mediaInfo?.contentId == newContentId
            when {
                trackChanged -> {
                    // A different track just became active - reset
                    // instead of trusting client.approximateStreamPosition/
                    // mediaInfo right now, which can momentarily pair a
                    // stale, near-end position from the track that just
                    // finished with the new track's (possibly shorter)
                    // duration, making the progress bar flash "almost
                    // done" for a track that's actually just starting.
                    _castPositionMs.value = 0L
                    _castDurationMs.value = 0L
                }
                mediaInfoIsCurrent -> {
                    _castPositionMs.value = client.approximateStreamPosition
                    _castDurationMs.value = client.mediaInfo?.streamDuration ?: 0L
                }
                // else: same track as before, but mediaInfo hasn't caught
                // up to it yet this update - hold whatever was already
                // showing rather than risk pairing stale values; the next
                // update (there's always another one shortly, either
                // Cast's own follow-up status or the periodic poll)
                // resolves it.
            }
            _castCurrentContentId.value = newContentId
            if (status != null) {
                _castRepeatMode.value = fromCastRepeatMode(status.queueRepeatMode)
            }
        }
    }

    private var lastLoggedReceiverState: String? = null

    /** What the Chromecast itself reports (player state, why it went idle, which item, any
     * media error), written to the log only when it changes. */
    private fun logReceiverState(client: RemoteMediaClient) {
        val status = client.mediaStatus
        val state = when (client.playerState) {
            com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE -> "IDLE"
            com.google.android.gms.cast.MediaStatus.PLAYER_STATE_PLAYING -> "PLAYING"
            com.google.android.gms.cast.MediaStatus.PLAYER_STATE_PAUSED -> "PAUSED"
            com.google.android.gms.cast.MediaStatus.PLAYER_STATE_BUFFERING -> "BUFFERING"
            com.google.android.gms.cast.MediaStatus.PLAYER_STATE_LOADING -> "LOADING"
            else -> "UNKNOWN(${client.playerState})"
        }
        val idle = when (client.idleReason) {
            com.google.android.gms.cast.MediaStatus.IDLE_REASON_NONE -> "-"
            com.google.android.gms.cast.MediaStatus.IDLE_REASON_FINISHED -> "FINISHED"
            com.google.android.gms.cast.MediaStatus.IDLE_REASON_CANCELED -> "CANCELED"
            com.google.android.gms.cast.MediaStatus.IDLE_REASON_INTERRUPTED -> "INTERRUPTED"
            com.google.android.gms.cast.MediaStatus.IDLE_REASON_ERROR -> "ERROR"
            else -> "?(${client.idleReason})"
        }
        val item = status?.currentItemId
        val text = "recetor: estado=$state, motivo de inatividade=$idle, item=$item, " +
            "posição=${client.approximateStreamPosition} ms, conteúdo=${client.mediaInfo?.contentId}"
        if (text.substringBefore(", posição") != lastLoggedReceiverState) {
            lastLoggedReceiverState = text.substringBefore(", posição")
            AppLog.d(TAG, text)
        }
    }

    /** Cast's undocumented numeric codes, with whatever name the SDK has for them. */
    private fun describeCastCode(code: Int): String {
        val status = runCatching { com.google.android.gms.cast.CastStatusCodes.getStatusCodeString(code) }.getOrNull()
        val reason = runCatching {
            val reasonCode = castContext?.getCastReasonCodeForCastStatusCode(code)
            com.google.android.gms.cast.framework.CastReasonCodes::class.java.fields
                .firstOrNull { it.type == Int::class.javaPrimitiveType && it.getInt(null) == reasonCode }?.name
                ?: reasonCode?.toString()
        }.getOrNull()
        return "$code (estado=$status, motivo=$reason)"
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) = onSessionActive(session, "started")
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = onSessionActive(session, "resumed")
        override fun onSessionEnded(session: CastSession, error: Int) = onSessionInactive("ended (error=${describeCastCode(error)})")
        override fun onSessionSuspended(session: CastSession, reason: Int) = onSessionInactive("suspended (reason=${describeCastCode(reason)})")
        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            AppLog.w(TAG, "onSessionStartFailed: error=${describeCastCode(error)}")
        }
        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            AppLog.w(TAG, "onSessionResumeFailed: error=${describeCastCode(error)}")
        }

        private fun onSessionActive(session: CastSession, reason: String) {
            currentSession = session
            _deviceName.value = session.castDevice?.friendlyName
            session.remoteMediaClient?.registerCallback(remoteMediaClientCallback)
            startPositionPolling()
            // Set last, not first - AppViewModel reacts to this changing
            // via a coroutine that can run near-immediately
            // (Dispatchers.Main.immediate), which could interrupt this
            // function mid-way through and trigger queueLoad() before the
            // lines above had actually run yet. Confirmed on a real
            // device: logs showed "queueLoad: loading N items on null"
            // (device name still unset) followed only afterwards by this
            // function's own "session started" log line - meaning the
            // status-update callback wasn't registered and position
            // polling hadn't started yet at the moment the queue was
            // already being loaded, so the very first status report (with
            // the correct initial position/duration) could be silently
            // missed with nothing listening for it yet.
            _isConnected.value = true
            AppLog.d(TAG, "session $reason: device=${_deviceName.value}")
        }

        private fun onSessionInactive(reason: String) {
            currentSession?.remoteMediaClient?.unregisterCallback(remoteMediaClientCallback)
            currentSession = null
            _isConnected.value = false
            _deviceName.value = null
            _isCastPlaying.value = false
            _castPositionMs.value = 0L
            _castDurationMs.value = 0L
            _castCurrentContentId.value = null
            _castRepeatMode.value = Player.REPEAT_MODE_OFF
            positionPollJob?.cancel()
            positionPollJob = null
            AppLog.d(TAG, "session $reason")
        }
    }

    init {
        castContext?.sessionManager?.addSessionManagerListener(sessionListener, CastSession::class.java)
        // Diagnostic only: MediaRouteButton is designed to hide itself
        // when CastState is NO_DEVICES_AVAILABLE - this confirms whether
        // that's genuinely what's happening (no Cast devices found on the
        // network) versus something else being wrong. Fires once
        // immediately with the current state upon registration, then
        // again on every change.
        castContext?.let { ctx ->
            AppLog.d(TAG, "Current CastState right now: ${castStateName(ctx.castState)}")
        }
        castContext?.addCastStateListener { state ->
            AppLog.d(TAG, "CastState changed: ${castStateName(state)}")
        }
    }

    /** onStatusUpdated (registered above) only fires on discrete state
     * changes - play/pause, buffering, media change - not continuously
     * while something is simply playing normally. Without this, position
     * only ever updated at those moments (e.g. when the user paused),
     * which is exactly the bug this fixes: actively querying the
     * position on a timer keeps it advancing smoothly during normal
     * playback too, the same way the local player's own position display
     * is kept fresh by polling rather than waiting for events. */
    private fun startPositionPolling() {
        positionPollJob?.cancel()
        positionPollJob = scope.launch {
            while (isActive) {
                val client = currentSession?.remoteMediaClient
                if (client != null) {
                    _castPositionMs.value = client.approximateStreamPosition
                    _castDurationMs.value = client.mediaInfo?.streamDuration ?: 0L
                }
                delay(500)
            }
        }
    }

    private fun castStateName(state: Int): String = when (state) {
        CastState.NO_DEVICES_AVAILABLE -> "NO_DEVICES_AVAILABLE"
        CastState.NOT_CONNECTED -> "NOT_CONNECTED"
        CastState.CONNECTING -> "CONNECTING"
        CastState.CONNECTED -> "CONNECTED"
        else -> "UNKNOWN($state)"
    }

    /** Loads and starts playing [track] on the connected Cast device -
     * replaces whatever was casting before, the same way tapping a new
     * track locally replaces whatever was playing. No-ops (logged, not
     * thrown) if there's no active session, since this can legitimately
     * be called from UI that doesn't itself track connection state. */
    /** Shared by [castTrack] (single track, phase 1) and [queueLoad]
     * (whole queue, phase 2) - builds the same MediaInfo either way, just
     * called once per track for a queue instead of once overall. */
    private fun buildMediaInfo(track: CastTrackInfo): MediaInfo {
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
            putString(MediaMetadata.KEY_TITLE, track.title)
            putString(MediaMetadata.KEY_ARTIST, track.artist)
            if (track.artworkUrl.isNotEmpty()) {
                runCatching { addImage(WebImage(Uri.parse(track.artworkUrl))) }
                    .onFailure { AppLog.w(TAG, "buildMediaInfo: bad artwork URL, continuing without it: ${it.message}") }
            }
        }
        if (track.isEpisode) {
            return MediaInfo.Builder(track.streamUrl)
                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                .setContentType("application/x-mpegURL")
                // Audio packed in MPEG-TS (what the server's audio-only HLS sends).
                .setHlsSegmentFormat("ts_aac")
                .apply { if (track.durationMs > 0L) setStreamDuration(track.durationMs) }
                .setMetadata(metadata)
                .build()
        }
        return MediaInfo.Builder(track.streamUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            // Matches buildCastStreamUrl's forced MP3 output exactly - see
            // its doc comment for why this can't just mirror whatever
            // format local playback happens to be using.
            .setContentType(track.contentType)
            .setMetadata(metadata)
            .build()
    }

    /** No single-track load method anymore - queueLoad (below) with a
     * one-item list covers that case too, and having only one path to
     * load media onto Cast means there's nothing to keep in sync between
     * two parallel implementations. */

    /** Phase 2: loads the whole queue onto the Cast device natively,
     * instead of one track at a time - the receiver itself now advances
     * between tracks and honors [repeatMode], surviving the sender app
     * being backgrounded or a brief network hiccup, unlike the old
     * approach of the app manually detecting "track ended" and reloading.
     *
     * [items] should already be in the exact order they should play in -
     * the caller is expected to pre-shuffle if needed (matching identity,
     * not raw index, when preserving the current track across a
     * reshuffle - see AppViewModel's playQueueRespectingCast/
     * observeShuffleForCast for the full reasoning), rather than this
     * function or the Cast device doing any shuffling of its own.
     *
     * Cast does have a native combined REPEAT_ALL_AND_SHUFFLE mode - this
     * was tried (see git history / CHANGELOG 1.20.0-1.20.1) and reverted:
     * the Cast device only reports back a small window of the queue
     * (observed: 3 items) via MediaStatus, not the whole thing, which is
     * a genuine SDK/default-receiver limitation - the queue panel could
     * never show more than a handful of upcoming tracks with that
     * approach, incompatible with showing a full album/playlist. Back to
     * this app owning and sending the full, already-ordered list, so the
     * queue panel always has everything to show regardless of size.
     *
     * [repeatMode] uses this app's own Player.REPEAT_MODE_OFF/ONE/ALL
     * constants (same ones NowPlaying.repeatMode already mirrors),
     * translated to Cast's own constants internally - callers don't need
     * to know Cast has a different set of repeat-mode values. */
    fun queueLoad(items: List<CastTrackInfo>, startIndex: Int, repeatMode: Int, positionMs: Long = 0L) {
        val client = currentSession?.remoteMediaClient
        if (client == null) {
            AppLog.w(TAG, "queueLoad: no active session/remoteMediaClient - ignoring")
            return
        }
        if (items.isEmpty()) return
        // Set explicitly, not left to onStatusUpdated's own track-change
        // detection - that only resets position/duration when the
        // *content ID* changes, which doesn't happen here: a reload
        // triggered by toggling shuffle plays the same track, just
        // reordered around it, so content ID stays the same and that
        // detection never fires. Without this, a stale position from
        // before the reload (or a transient value while the reload is
        // still in flight) could linger and pair with whatever duration
        // arrives once the reload's own status comes back, making the
        // progress bar look "stuck" until something else happens to
        // refresh it.
        _castPositionMs.value = positionMs
        _castDurationMs.value = 0L
        val queueItems = items.map { track ->
            MediaQueueItem.Builder(buildMediaInfo(track)).setAutoplay(true).build()
        }.toTypedArray()
        AppLog.d(TAG, "queueLoad: loading ${queueItems.size} items on ${_deviceName.value}, startIndex=$startIndex")
        items.getOrNull(startIndex)?.let { AppLog.d(TAG, "queueLoad: URL da faixa inicial: ${it.streamUrl}") }
        client.queueLoad(queueItems, startIndex, toCastRepeatMode(repeatMode), positionMs, null)
            .setResultCallback(
                { result ->
                    if (result.status.isSuccess) {
                        AppLog.d(TAG, "queueLoad: aceite pelo recetor")
                        _castError.value = null
                    } else {
                        // Previously only logged - nothing user-visible
                        // happened, so a stale "still playing" state left
                        // over from before this failed attempt could
                        // linger with no indication anything had gone
                        // wrong. This covers both a genuine failure
                        // response and - thanks to the timeout below - a
                        // request that never got any response at all,
                        // which otherwise could leave the app looking
                        // like it's still trying to connect indefinitely.
                        val timedOut = result.status.statusCode == CommonStatusCodes.TIMEOUT
                        AppLog.w(TAG, "queueLoad: failed - status=${describeCastCode(result.status.statusCode)} ${result.status}, timedOut=$timedOut")
                        _isCastPlaying.value = false
                        _castError.value = if (timedOut) {
                            "A transmissão demorou demasiado tempo a responder"
                        } else {
                            "Não foi possível iniciar a transmissão"
                        }
                    }
                },
                QUEUE_LOAD_TIMEOUT_SECONDS,
                TimeUnit.SECONDS,
            )
    }

    /** Native queue navigation - the receiver moves to the next/previous
     * item itself, rather than the app recomputing an index and calling
     * [castTrack] again with a freshly-built single-track load (the old
     * phase-1 approach, which is what caused the "playing music
     * restarted" class of bugs - a fresh load always restarts from
     * position 0). Only meaningful once a queue has actually been loaded
     * via [queueLoad]; a no-op otherwise since there's nothing to
     * navigate between. */
    fun queueNext() {
        currentSession?.remoteMediaClient?.queueNext(null)
    }

    fun queuePrevious() {
        currentSession?.remoteMediaClient?.queuePrev(null)
    }

    /** Jumps directly to a specific position in the queue (tapping an
     * item in the queue panel), as opposed to [queueNext]/[queuePrevious]
     * which only move one step. No-ops if the index is out of range or
     * there's no active queue - e.g. [castTrack]'s single-track phase-1
     * path was used instead of [queueLoad]. */
    fun queueJumpToIndex(index: Int) {
        val client = currentSession?.remoteMediaClient ?: return
        val itemId = client.mediaStatus?.getQueueItem(index)?.itemId ?: return
        client.queueJumpToItem(itemId, null)
    }

    /** Changes repeat mode on an already-loaded queue - e.g. the user
     * toggling repeat mid-session, not just at queue-load time. */
    fun setQueueRepeatMode(repeatMode: Int) {
        currentSession?.remoteMediaClient?.queueSetRepeatMode(toCastRepeatMode(repeatMode), null)
    }

    /** This app's Player.REPEAT_MODE_OFF/ONE/ALL <-> Cast's
     * MediaStatus.REPEAT_MODE_REPEAT_OFF/SINGLE/ALL. Deliberately never
     * produces REPEAT_MODE_REPEAT_ALL_AND_SHUFFLE - see queueLoad's doc
     * comment for why the native combined shuffle mode isn't used. If
     * the Cast device ever reports it anyway (e.g. some other sender app
     * on the same session set it), it's treated the same as plain
     * REPEAT_ALL on this app's side. */
    private fun toCastRepeatMode(playerRepeatMode: Int): Int = when (playerRepeatMode) {
        Player.REPEAT_MODE_ALL -> MediaStatus.REPEAT_MODE_REPEAT_ALL
        Player.REPEAT_MODE_ONE -> MediaStatus.REPEAT_MODE_REPEAT_SINGLE
        else -> MediaStatus.REPEAT_MODE_REPEAT_OFF
    }

    private fun fromCastRepeatMode(castRepeatMode: Int): Int = when (castRepeatMode) {
        MediaStatus.REPEAT_MODE_REPEAT_ALL, MediaStatus.REPEAT_MODE_REPEAT_ALL_AND_SHUFFLE -> Player.REPEAT_MODE_ALL
        MediaStatus.REPEAT_MODE_REPEAT_SINGLE -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }

    fun play() {
        currentSession?.remoteMediaClient?.play()
    }

    fun pause() {
        currentSession?.remoteMediaClient?.pause()
    }

    fun seekTo(positionMs: Long) {
        val client = currentSession?.remoteMediaClient ?: return
        client.seek(MediaSeekOptions.Builder().setPosition(positionMs).build())
    }

    /** Ends the Cast session entirely (not just pausing) - used when the
     * user explicitly disconnects, distinct from pausing playback while
     * staying connected. */
    fun disconnect() {
        castContext?.sessionManager?.endCurrentSession(true)
    }

    /** Without this, the periodic position-polling job (every 500ms while
     * connected) kept running indefinitely - never actually stopped, just
     * orphaned once nothing else referenced this CastManager. */
    fun release() {
        scope.cancel()
    }
}
