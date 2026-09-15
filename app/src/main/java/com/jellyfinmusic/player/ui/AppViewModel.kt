package com.jellyfinmusic.player.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.jellyfinmusic.player.JellyfinMusicApp
import com.jellyfinmusic.player.data.AccentColorOption
import com.jellyfinmusic.player.data.AppLanguage
import com.jellyfinmusic.player.data.AppSettings
import com.jellyfinmusic.player.data.ArtistReleaseTracker
import com.jellyfinmusic.player.data.HomeShelfMode
import com.jellyfinmusic.player.data.JellyfinRepository
import com.jellyfinmusic.player.data.LoginResult
import com.jellyfinmusic.player.data.PlaybackQuality
import com.jellyfinmusic.player.data.Session
import com.jellyfinmusic.player.data.SessionManager
import com.jellyfinmusic.player.data.SettingsManager
import com.jellyfinmusic.player.data.ThemeMode
import com.jellyfinmusic.player.lyrics.LyricsRepository
import com.jellyfinmusic.player.lyrics.LyricsState
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.player.NowPlaying
import com.jellyfinmusic.player.player.PlaybackStateStore
import com.jellyfinmusic.player.player.PlayerController
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    /** True only while a pull-to-refresh is in flight - unlike [isLoading],
     * existing content stays on screen instead of being replaced by a
     * full-screen spinner. */
    val isRefreshing: Boolean = false,
    val recentlyPlayed: List<BaseItemDto> = emptyList(),
    val recentAlbums: List<BaseItemDto> = emptyList(),
    /** Holds whichever content the "third shelf" setting picked - artists
     * by default, but could be continue-listening or recently-played
     * items instead (see [homeShelfMode], which HomeScreen uses to
     * decide how to render/handle taps on these). */
    val artists: List<BaseItemDto> = emptyList(),
    val homeShelfMode: HomeShelfMode = HomeShelfMode.ARTISTS,
    val playlists: List<BaseItemDto> = emptyList(),
    /** Favorited tracks/albums, read fresh from the server on every load. */
    val favorites: List<BaseItemDto> = emptyList(),
    val error: String? = null,
)

/** The full library, for the Biblioteca screen - deliberately separate from
 * [HomeUiState], whose lists are capped small on purpose (just enough for a
 * few "recent" shelves on the home screen). Reusing that capped state here
 * was the bug that made albums/artists past the cap invisible until
 * searched for. */
data class LibraryUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val loaded: Boolean = false,
    val albums: List<BaseItemDto> = emptyList(),
    val artists: List<BaseItemDto> = emptyList(),
    val playlists: List<BaseItemDto> = emptyList(),
    val favorites: List<BaseItemDto> = emptyList(),
    val error: String? = null,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val app get() = getApplication<JellyfinMusicApp>()
    private val repository: JellyfinRepository get() = app.repository
    private val sessionManager: SessionManager get() = app.sessionManager
    private val settingsManager: SettingsManager get() = app.settingsManager
    private val downloadsManager: com.jellyfinmusic.player.download.DownloadsManager get() = app.downloadsManager
    private val artistReleaseTracker: ArtistReleaseTracker get() = app.artistReleaseTracker

    val session: StateFlow<Session?> = sessionManager.sessionFlow

    /** All servers the user has ever signed into on this device, so Settings
     * can offer a switcher instead of forcing a fresh login every time. */
    val servers: StateFlow<List<Session>> = repository.servers

    val settings: StateFlow<AppSettings> = settingsManager.settingsFlow

    private val playbackStateStore = PlaybackStateStore(application)
    private val playerController = PlayerController(application, repository, downloadsManager, playbackStateStore)
    private val castManager = com.jellyfinmusic.player.cast.CastManager(application)
    val nowPlaying: StateFlow<NowPlaying> = playerController.nowPlaying

    /** Every track the user has downloaded or is downloading, for the
     * downloads UI and for showing per-track download status. */
    val downloads: StateFlow<List<com.jellyfinmusic.player.download.DownloadRecord>> = downloadsManager.downloads
    fun refreshDownloads() = downloadsManager.reconcileAll()

    private val _loginState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val loginState: StateFlow<LoginUiState> = _loginState

    private val _home = MutableStateFlow(HomeUiState())
    val home: StateFlow<HomeUiState> = _home

    private val _library = MutableStateFlow(LibraryUiState())
    val library: StateFlow<LibraryUiState> = _library

    /** Locally-tracked favorite ids, seeded from the server on load and kept
     * in sync optimistically as the user taps the heart icon. This is a
     * view of server state, not a separate local store: every toggle is
     * written straight through to Jellyfin via [JellyfinRepository.setFavorite]. */
    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds

    private val lyricsRepository = LyricsRepository()

    /** Synced lyrics for whatever is currently playing, refetched whenever the
     * track changes or the user flips the LRCLIB setting. Nothing is fetched
     * while the setting is off. */
    private val _lyricsState = MutableStateFlow<LyricsState>(LyricsState.Disabled)
    val lyricsState: StateFlow<LyricsState> = _lyricsState

    /** Exactly what was last sent to Cast via queueLoad, in the order
     * sent - not necessarily the same order as nowPlaying.queue, since
     * that stays in original (unshuffled) order locally (Media3's own
     * convention - shuffle is applied internally to *playback* order,
     * not to the queue list itself), while Cast needs the queue
     * pre-shuffled into actual play order (see queueLoad's doc comment
     * in CastManager for why - Cast's own native shuffle mode was tried
     * and reverted, since it only reports a small window of the queue
     * back to senders, not enough to show a full album/playlist). Used
     * by display logic (now-playing info, lyrics, queue panel) while
     * casting, instead of nowPlaying.queue/queueIndex.
     *
     * Declared here, before init{} below, rather than further down the
     * file where it conceptually belongs alongside playQueueRespectingCast
     * - observeLyrics() (called from init{}) references it inside a
     * viewModelScope.launch{} block, and viewModelScope uses
     * Dispatchers.Main.immediate, which can run eagerly/synchronously
     * during this same constructor call if already on the main thread.
     * Declaring it later in the file caused exactly that: a crash on
     * every app launch from referencing this property before Kotlin's
     * property-initialization order had gotten to it yet. */
    private val _castQueueOrder = MutableStateFlow<List<BaseItemDto>>(emptyList())
    val castQueueOrder: StateFlow<List<BaseItemDto>> = _castQueueOrder

    /** Position of the currently-playing track within [castQueueOrder] -
     * computed by matching CastManager's own reported content ID
     * (castCurrentContentId) against this app's own queue list, rather
     * than a raw numeric index from Cast (see CastManager's doc comment
     * on castCurrentContentId for why that approach was abandoned - it
     * appeared to be relative to Cast's own limited status window, not
     * an absolute position in this app's full queue, making the queue
     * panel and lyrics look permanently "stuck" on whatever track
     * happened to sit at that position). -1 when there's no match (e.g.
     * nothing loaded yet). */
    val castQueueIndex: StateFlow<Int> = combine(castManager.castCurrentContentId, castQueueOrder) { contentId, queue ->
        if (contentId == null) -1 else queue.indexOfFirst { it.toCastTrackInfo().streamUrl == contentId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, -1)

    /** Continuously updated snapshot of "wherever Cast currently is" -
     * kept independently of CastManager's own state rather than read
     * directly from it at disconnect time, since onSessionInactive resets
     * CastManager's position/content-id fields as part of the same
     * function that notifies isConnected=false, and depending on the
     * exact order those two things happen in relative to each other
     * would be fragile (this app has already hit more than one bug from
     * that same class of timing assumption). Used by
     * resumeLocallyFromCastPosition to sync local playback to match
     * wherever Cast was, when disconnecting. */
    private var lastKnownCastTrack: BaseItemDto? = null
    private var lastKnownCastPositionMs: Long = 0L

    init {
        playerController.connect()
        if (sessionManager.currentSession != null) loadHome()
        observeLyrics()
        observeCastConnection()
        observeShuffleForCast()
    }

    /** Auto-casts the current track the moment a Cast connection is
     * genuinely established - kept here rather than in PlayerScreen
     * (which gets fully disposed and recreated every time it's closed
     * and reopened) specifically because reopening the player while
     * already connected was being treated as a brand new connection each
     * time, restarting the track from the beginning on every open. This
     * survives PlayerScreen's own lifecycle, and drop(1) means only a
     * genuine false-to-true transition triggers a (re)cast - not
     * whatever the connection state happens to already be when this
     * starts collecting. */
    private fun observeCastConnection() {
        viewModelScope.launch {
            castManager.isConnected
                .drop(1)
                .collect { connected -> if (connected) castCurrentTrack() else resumeLocallyFromCastPosition() }
        }
        // Keeps lastKnownCastTrack/lastKnownCastPositionMs fresh
        // throughout the whole session - not just read once at disconnect
        // time, since by then CastManager's own equivalent fields may
        // already have been reset (see the doc comment on those
        // properties for why this matters).
        viewModelScope.launch {
            combine(castManager.isConnected, castQueueIndex, castManager.castPositionMs) { connected, index, positionMs ->
                Triple(connected, index, positionMs)
            }.collect { (connected, index, positionMs) ->
                if (connected && index >= 0) {
                    lastKnownCastTrack = castQueueOrder.value.getOrNull(index)
                    lastKnownCastPositionMs = positionMs
                }
            }
        }
    }

    /** Syncs local playback to match wherever Cast was, when
     * disconnecting - without this, local playback stayed frozen at
     * whatever position/track it had when casting STARTED (it's paused
     * throughout the whole session and never learns what actually played
     * on Cast, whether from manual navigation or a track ending
     * naturally), so disconnecting always resumed from a stale position -
     * or position 0, if Cast had moved on to a track that was never even
     * loaded locally to begin with. Matches the target track by identity
     * within the local queue (not by index - shuffle order can differ
     * between the two), then seeks and resumes playing there. No-ops if
     * there's no known Cast state, or the track somehow isn't in the
     * local queue at all. */
    private fun resumeLocallyFromCastPosition() {
        val track = lastKnownCastTrack ?: return
        val localIndex = nowPlaying.value.queue.indexOfFirst { it.id == track.id }
        if (localIndex < 0) return
        playerController.seekToQueueIndexAndPosition(localIndex, lastKnownCastPositionMs)
        playerController.play()
    }

    /** Reacts to the local shuffle toggle changing while casting -
     * without this, toggling shuffle mid-session only reordered LOCAL
     * playback (which stays paused/inactive while casting anyway); the
     * already-loaded Cast queue never learned about it, so neither the
     * queue display nor actual playback order on the Cast device changed
     * at all. Re-sends the whole queue to Cast (respecting the new
     * shuffle state) whenever it changes while connected.
     *
     * Reacts to the change rather than computing the new order directly
     * inside a Cast-aware toggleShuffle() wrapper (the same approach used
     * for repeat mode) because shuffle order itself is computed
     * internally by Media3 (via PlayerController's computeShuffledOrder)
     * and only becomes available asynchronously, through
     * onShuffleModeEnabledChanged - there's no simple 3-value cycle to
     * predict independently here, unlike repeat mode. */
    /** Reacts to the local shuffle toggle changing while casting -
     * mirrors it onto the Cast device's own native shuffle mode. A
     * single lightweight call (see CastManager.setQueueRepeatMode) - no
     * queue reload, no index to compute, nothing that can get out of
     * sync, unlike the earlier approach of pre-shuffling and resending
     * the whole queue (which caused a string of real bugs - see
     * queueLoad's doc comment in CastManager for the full story). */
    /** Reacts to the local shuffle toggle changing while casting -
     * without this, toggling shuffle mid-session only reordered LOCAL
     * playback (which stays paused/inactive while casting anyway); the
     * already-loaded Cast queue never learned about it, so neither the
     * queue display nor actual playback order on the Cast device changed
     * at all. Re-sends the whole queue to Cast (respecting the new
     * shuffle state) whenever it changes while connected.
     *
     * A full reload, not a lightweight mode change - Cast's own native
     * shuffle mode (REPEAT_MODE_REPEAT_ALL_AND_SHUFFLE) was tried and
     * reverted (see queueLoad's doc comment in CastManager for why), so
     * this app owns and resends the whole pre-ordered list on every
     * toggle. Uses identity matching (not index translation) to find the
     * currently-playing track's new position, and Cast's own live
     * position (not the local player's, frozen while casting) to resume
     * from the right spot - both fixed after real bugs (see CHANGELOG
     * 1.19.4/1.19.5) that this reload approach had before those fixes. */
    private fun observeShuffleForCast() {
        viewModelScope.launch {
            nowPlaying
                .map { it.shuffleEnabled to it.shuffledOrder }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    if (!castManager.isConnected.value) return@collect
                    val np = nowPlaying.value
                    val ordered = playOrderedQueue(np)
                    if (ordered.isEmpty()) return@collect
                    // The actual currently-playing track, from Cast's own
                    // state - not np.queueIndex, which stays frozen at
                    // whatever it was when casting started and never
                    // updates when the Cast device advances on its own
                    // (native next/prev, or a track ending naturally),
                    // since none of that touches the local player at all.
                    // Matched by id within the freshly-reordered list
                    // rather than trusting any index translation, since
                    // that's the one thing guaranteed not to change when
                    // only the order changes.
                    val currentCastTrack = _castQueueOrder.value.getOrNull(castQueueIndex.value)
                    val newIndex = currentCastTrack
                        ?.let { track -> ordered.indexOfFirst { it.id == track.id } }
                        ?.takeIf { it >= 0 }
                        ?: playOrderedIndex(np)
                    _castQueueOrder.value = ordered
                    // castManager.castPositionMs, not np.positionMs - the
                    // local player stays frozen at whatever position it
                    // was when casting started (it's paused throughout),
                    // so using it here would restart playback from that
                    // stale position instead of resuming where the Cast
                    // device actually is right now.
                    castManager.queueLoad(
                        ordered.map { it.toCastTrackInfo() },
                        newIndex,
                        np.repeatMode,
                        castManager.castPositionMs.value,
                    )
                }
        }
    }

    private fun observeLyrics() {
        viewModelScope.launch {
            combine(
                combine(playerController.nowPlaying, settingsManager.settingsFlow) { np, cfg -> np to cfg },
                castManager.isConnected,
                castManager.castDurationMs,
                castQueueIndex,
                castQueueOrder,
            ) { (np, cfg), castConnected, castDuration, castIndex, castOrder ->
                LyricsContext(np, cfg, castConnected, castDuration, castIndex, castOrder)
            }
                .distinctUntilChanged { old, new ->
                    val sameSettings = old.cfg.lrclibEnabled == new.cfg.lrclibEnabled
                    if (!sameSettings) return@distinctUntilChanged false
                    val oldCurrent = old.currentTrack()
                    val newCurrent = new.currentTrack()
                    if (oldCurrent?.id != newCurrent?.id) return@distinctUntilChanged false
                    // Same track and settings - only treat as "nothing to
                    // do" if the title we'd actually use hasn't changed
                    // from blank to populated, and the duration we'd
                    // actually use hasn't changed either.
                    //
                    // Title: nowPlaying's queue/queueIndex and its own
                    // title field don't always update in the same instant
                    // - logs confirmed the very first lyrics lookup of a
                    // session firing with a genuinely blank title, which
                    // then never got retried once the title became
                    // available for that same track (only reopening the
                    // player, a real itemId change, ever tried again).
                    //
                    // Duration: while casting, castDurationMs starts at 0
                    // and only becomes accurate once the Cast device
                    // finishes reporting it back (slower for a session's
                    // very first track, since the connection itself is
                    // still being established at that point, not just the
                    // media load).
                    //
                    // Letting either transition through here means a
                    // second, corrected attempt fires automatically once
                    // the real value arrives, instead of being stuck with
                    // whatever was available the instant the track changed.
                    val oldTitle = oldCurrent?.name ?: old.np.title
                    val newTitle = newCurrent?.name ?: new.np.title
                    if (oldTitle.isBlank() != newTitle.isBlank()) return@distinctUntilChanged false
                    val oldDuration = if (old.castConnected) old.castDuration else 0L
                    val newDuration = if (new.castConnected) new.castDuration else 0L
                    oldDuration == newDuration
                }
                .collect { ctx ->
                    val current = ctx.currentTrack()
                    // Falls back to np.itemId when there's no resolved
                    // current track (e.g. queue/castOrder momentarily
                    // empty) - matches the old behavior for that edge case.
                    val itemId = current?.id ?: ctx.np.itemId
                    if (!ctx.cfg.lrclibEnabled || itemId == null) {
                        _lyricsState.value = LyricsState.Disabled
                        return@collect
                    }
                    val title = current?.name ?: ctx.np.title
                    if (title.isBlank()) {
                        // Title not resolved yet for this track - wait for
                        // the next update instead of firing a lookup
                        // already known to find nothing (the
                        // distinctUntilChanged above lets a blank-to
                        // -populated transition through once it arrives).
                        return@collect
                    }
                    _lyricsState.value = LyricsState.Loading
                    val artist = current?.displayArtist?.takeIf { it.isNotBlank() } ?: ctx.np.artist
                    val album = current?.album
                    // The local player sits paused (never fully preparing)
                    // while casting, so its own duration reads as 0/unset -
                    // LRCLIB matches lyrics using duration, so a wrong or
                    // missing one was likely why lyrics never came back at
                    // all while casting. Cast's own reported duration is
                    // the reliable one in that case.
                    val durationMs = if (ctx.castConnected) ctx.castDuration else ctx.np.durationMs
                    _lyricsState.value = lyricsRepository.getLyrics(
                        itemId = itemId,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                    )
                }
        }
    }

    /** Groups everything observeLyrics needs to react to in one place,
     * with named fields (unlike the generic Quadruple this replaced) -
     * castIndex/castOrder are needed alongside castConnected/castDuration
     * because the currently-playing track itself needs to come from Cast
     * while connected, not just its duration: the Cast device can
     * autonomously advance to the next queue item (native queue
     * navigation - see CastManager.queueNext's doc comment) without any
     * local skipNext() call happening, so local nowPlaying's own
     * itemId/queue position can be stale while casting. */
    private data class LyricsContext(
        val np: NowPlaying,
        val cfg: AppSettings,
        val castConnected: Boolean,
        val castDuration: Long,
        val castIndex: Int,
        val castOrder: List<BaseItemDto>,
    ) {
        fun currentTrack(): BaseItemDto? =
            if (castConnected && castIndex >= 0) castOrder.getOrNull(castIndex)
            else np.queue.getOrNull(np.queueIndex)
    }

    fun login(serverUrl: String, username: String, password: String) {
        _loginState.value = LoginUiState.Loading
        viewModelScope.launch {
            when (val result = repository.login(serverUrl, username, password)) {
                is LoginResult.Success -> {
                    _loginState.value = LoginUiState.Idle
                    loadHome()
                }
                is LoginResult.Error -> _loginState.value = LoginUiState.Error(result.message)
            }
        }
    }

    /** Signs out of every saved server. */
    fun logout() {
        repository.logout()
        _home.value = HomeUiState()
        _favoriteIds.value = emptySet()
    }

    /** Switches the active connection to an already-authenticated server
     * without a new login round-trip, then reloads the library for it. */
    fun switchServer(profileId: String) {
        repository.switchServer(profileId)
        loadHome()
    }

    /** Removes a single saved server. If it was active, the app falls back
     * to another saved server (if any) or back to the login screen. */
    fun removeServer(profileId: String) {
        repository.removeServer(profileId)
        if (sessionManager.currentSession != null) loadHome() else _home.value = HomeUiState()
    }

    fun setPlaybackQuality(quality: PlaybackQuality) = settingsManager.setPlaybackQuality(quality)
    fun setDownloadOnWifiOnly(enabled: Boolean) = settingsManager.setDownloadOnWifiOnly(enabled)
    fun setLrclibEnabled(enabled: Boolean) = settingsManager.setLrclibEnabled(enabled)
    fun setThemeMode(mode: ThemeMode) = settingsManager.setThemeMode(mode)
    fun setAccentColor(color: AccentColorOption) = settingsManager.setAccentColor(color)
    fun setLanguage(language: AppLanguage) = settingsManager.setLanguage(language)

    /** Re-fetches the Início screen immediately so the shelf swap is
     * visible right away, rather than only on the next app launch or
     * manual pull-to-refresh. */
    fun setHomeShelfMode(mode: HomeShelfMode) {
        settingsManager.setHomeShelfMode(mode)
        loadHome()
    }

    fun downloadStatus(item: BaseItemDto): com.jellyfinmusic.player.download.DownloadStatus? =
        downloadsManager.statusFor(item.id)

    fun isDownloaded(item: BaseItemDto): Boolean = downloadsManager.isDownloaded(item.id)

    /** Queues [item] for offline download using the original file (not a
     * transcoded stream) and the "Wi-Fi only" preference from Settings. */
    fun downloadTrack(item: BaseItemDto) {
        val url = repository.downloadUrl(item.id)
        val artworkUrl = repository.resolveArtworkUrl(item)
        downloadsManager.enqueue(item, url, settingsManager.current.downloadOnWifiOnly, artworkUrl)
    }

    fun downloadTracks(items: List<BaseItemDto>) {
        items.forEach { downloadTrack(it) }
    }

    /** Plays a track tapped in the Transferências list, queuing every other
     * *completed* download alongside it (in the same order shown there) so
     * skip next/previous work too - built entirely from the local download
     * registry, no network call needed at all, which is what makes this
     * work with no connection. [PlayerController] already prefers each
     * track's local file over streaming whenever one exists, so these
     * stub items resolve to their downloaded files automatically. */
    fun playFromDownloads(startItemId: String, allDownloads: List<com.jellyfinmusic.player.download.DownloadRecord>) {
        val completed = allDownloads
            .filter { it.status == com.jellyfinmusic.player.download.DownloadStatus.COMPLETED }
            .sortedByDescending { it.addedAtMs }
        val items = completed.map { record ->
            BaseItemDto(
                id = record.itemId,
                name = record.title,
                type = "Audio",
                album = record.album,
                albumId = record.albumId,
                artists = listOfNotNull(record.artist.takeIf { it.isNotBlank() }),
            )
        }
        val startIndex = items.indexOfFirst { it.id == startItemId }.coerceAtLeast(0)
        if (items.isEmpty()) return
        playQueueRespectingCast(items, startIndex)
    }

    /** Central choke point for starting new playback - every "play X"
     * function below routes through this instead of calling
     * playerController.playQueue() directly. Without this, starting
     * something new from anywhere in the app (an album, an artist,
     * favorites, etc.) always started local audio on the phone
     * regardless of whether Cast was connected - the local queue got
     * updated correctly, but Cast itself was never told about the new
     * content, leaving the old track still playing there while a
     * completely separate, new local playback started in parallel on the
     * phone. autoPlay=false while casting still loads/tracks the queue
     * locally (needed for castNext/castPrevious to keep working) without
     * actually starting local audio. */
    /** The queue in actual play order - if shuffle is active locally,
     * reordered per Media3's own precomputed shuffle order
     * (np.shuffledOrder, a list of original indices in play order),
     * otherwise just np.queue unchanged. Sent to Cast as-is (see
     * queueLoad's doc comment in CastManager for why this app owns and
     * sends the full pre-ordered list, rather than relying on Cast's own
     * native shuffle mode). */
    private fun playOrderedQueue(np: NowPlaying): List<BaseItemDto> =
        if (np.shuffleEnabled && np.shuffledOrder.isNotEmpty()) {
            np.shuffledOrder.mapNotNull { np.queue.getOrNull(it) }
        } else {
            np.queue
        }

    /** Finds the currently-playing track's position within
     * [playOrderedQueue]'s result, by matching track identity - not by
     * translating np.queueIndex through np.shuffledOrder's raw index
     * values, which silently broke whenever that translation came back
     * "not found" (coerced to 0, i.e. "whatever track happens to be
     * first in the newly-shuffled order" - not necessarily the track
     * that was actually playing; this was a real, shipped bug - see
     * CHANGELOG 1.19.5). Identity matching can't have that failure mode:
     * either the track is found at its real position, or (only if the
     * queue is genuinely empty or the current track was somehow removed)
     * falls back to 0. */
    private fun playOrderedIndex(np: NowPlaying): Int {
        val currentTrack = np.queue.getOrNull(np.queueIndex) ?: return 0
        return playOrderedQueue(np).indexOfFirst { it.id == currentTrack.id }.takeIf { it >= 0 } ?: 0
    }

    private fun playQueueRespectingCast(items: List<BaseItemDto>, startIndex: Int) {
        val casting = isCastConnected.value
        playerController.playQueue(items, startIndex, autoPlay = !casting)
        if (casting) {
            // Read back fresh state rather than reusing the items/startIndex
            // params directly - playQueue() updates nowPlaying
            // synchronously above, so this reflects any shuffle order
            // Media3 may have just computed for this freshly-loaded queue.
            val np = nowPlaying.value
            val ordered = playOrderedQueue(np)
            if (ordered.isEmpty()) return
            _castQueueOrder.value = ordered
            castManager.queueLoad(ordered.map { it.toCastTrackInfo() }, playOrderedIndex(np), np.repeatMode)
        }
    }

    /** "Reproduzir tudo"/"Aleatório" from the Modo Offline screen - every
     * completed download, built the same way as [playFromDownloads] but
     * starting from the top (or shuffled) instead of a specific track. */
    fun playAllDownloads(allDownloads: List<com.jellyfinmusic.player.download.DownloadRecord>, shuffled: Boolean = false) {
        val completed = allDownloads
            .filter { it.status == com.jellyfinmusic.player.download.DownloadStatus.COMPLETED }
            .sortedByDescending { it.addedAtMs }
        val items = completed.map { record ->
            BaseItemDto(
                id = record.itemId,
                name = record.title,
                type = "Audio",
                album = record.album,
                albumId = record.albumId,
                artists = listOfNotNull(record.artist.takeIf { it.isNotBlank() }),
            )
        }
        if (items.isEmpty()) return
        playQueueRespectingCast(if (shuffled) items.shuffled() else items, 0)
    }

    fun removeDownload(item: BaseItemDto) = downloadsManager.remove(item.id)

    fun removeDownloadById(itemId: String) = downloadsManager.remove(itemId)

    fun loadHome(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _home.value = if (isRefresh) {
                _home.value.copy(isRefreshing = true, error = null)
            } else {
                _home.value.copy(isLoading = true, error = null)
            }
            try {
                // Every shelf is an independent network call - fetching them
                // concurrently instead of one after another is a big chunk of
                // why the Início screen used to feel slow to open.
                val shelfMode = settingsManager.current.homeShelfMode
                val (recentlyPlayed, albums, artistsShelfContent, playlists, favorites) = kotlinx.coroutines.coroutineScope {
                    val recentlyPlayedDeferred = async { repository.getRecentlyPlayed() }
                    val albumsDeferred = async { repository.getAlbums(limit = 20) }
                    // Random on purpose when in ARTISTS mode: this is a
                    // "discover" shelf, not a browsing list (Biblioteca
                    // already covers alphabetical browsing) - each refresh
                    // (including pull-to-refresh) should surface a
                    // different set of artists. The other two modes are
                    // deterministic (server-ordered), which is correct for
                    // them - "random continue listening" wouldn't make
                    // sense.
                    val artistsShelfDeferred = async {
                        when (shelfMode) {
                            HomeShelfMode.ARTISTS -> repository.getArtists(limit = 10, sortBy = "Random")
                            HomeShelfMode.CONTINUE_LISTENING -> repository.getRecentlyPlayed()
                            HomeShelfMode.RECENTLY_PLAYED -> repository.getRecentlyPlayedHistory(limit = 10)
                            HomeShelfMode.RECENTLY_PLAYED_ALBUMS -> repository.getRecentlyPlayedAlbums(limit = 10)
                        }
                    }
                    val playlistsDeferred = async { repository.getPlaylists(limit = 10) }
                    // Tolerated failing on its own: some very old servers may
                    // not support the IsFavorite filter, and a failure here
                    // shouldn't blank out the rest of the home screen.
                    val favoritesDeferred = async { runCatching { repository.getFavorites() }.getOrDefault(emptyList()) }
                    listOf(
                        recentlyPlayedDeferred.await(),
                        albumsDeferred.await(),
                        artistsShelfDeferred.await(),
                        playlistsDeferred.await(),
                        favoritesDeferred.await(),
                    )
                }
                _favoriteIds.value = favorites.map { it.id }.toSet() +
                    (recentlyPlayed + albums + artistsShelfContent + playlists)
                        .filter { it.isFavoriteInitially }
                        .map { it.id }
                _home.value = HomeUiState(
                    isLoading = false,
                    isRefreshing = false,
                    recentlyPlayed = recentlyPlayed,
                    recentAlbums = albums,
                    artists = artistsShelfContent,
                    homeShelfMode = shelfMode,
                    playlists = playlists,
                    favorites = favorites,
                )
            } catch (e: Exception) {
                _home.value = _home.value.copy(isLoading = false, isRefreshing = false, error = e.message)
            }
        }
    }

    /** Loads the full library (no cap) for the Biblioteca screen, once - the
     * home screen's shelves use a small capped fetch on purpose, which is
     * why reusing that state for Biblioteca made anything past the cap
     * invisible until searched for. Called lazily the first time the user
     * opens the Biblioteca tab, so app startup doesn't pay for fetching a
     * potentially large library nobody asked to browse yet. */
    fun loadLibraryIfNeeded() {
        if (_library.value.loaded || _library.value.isLoading) return
        loadLibrary()
    }

    fun reloadLibrary() = loadLibrary()

    fun refreshLibrary() = loadLibrary(isRefresh = true)

    private fun loadLibrary(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _library.value = if (isRefresh) {
                _library.value.copy(isRefreshing = true, error = null)
            } else {
                _library.value.copy(isLoading = true, error = null)
            }
            try {
                val (albums, artists, playlists, favorites) = kotlinx.coroutines.coroutineScope {
                    val albumsDeferred = async { repository.getAlbums(limit = null) }
                    val artistsDeferred = async { repository.getArtists(limit = null) }
                    val playlistsDeferred = async { repository.getPlaylists(limit = null) }
                    val favoritesDeferred = async { runCatching { repository.getFavorites(limit = null) }.getOrDefault(emptyList()) }
                    listOf(
                        albumsDeferred.await(),
                        artistsDeferred.await(),
                        playlistsDeferred.await(),
                        favoritesDeferred.await(),
                    )
                }
                _library.value = LibraryUiState(
                    isLoading = false,
                    isRefreshing = false,
                    loaded = true,
                    albums = albums,
                    artists = artists,
                    playlists = playlists,
                    favorites = favorites,
                )
            } catch (e: Exception) {
                _library.value = _library.value.copy(isLoading = false, isRefreshing = false, error = e.message)
            }
        }
    }

    fun imageUrl(item: BaseItemDto): String =
        if (item.hasPrimaryImage) repository.imageUrl(item.id, item.imageTags["Primary"]) else ""

    fun isFavorite(item: BaseItemDto): Boolean = _favoriteIds.value.contains(item.id)

    /** Optimistically flips the heart icon, then confirms with the server;
     * reverts on failure so the UI never lies about what's actually saved
     * server-side. */
    fun toggleFavorite(item: BaseItemDto) {
        val currentlyFavorite = _favoriteIds.value.contains(item.id)
        val newValue = !currentlyFavorite
        _favoriteIds.value = if (newValue) _favoriteIds.value + item.id else _favoriteIds.value - item.id
        viewModelScope.launch {
            try {
                repository.setFavorite(item.id, newValue)
            } catch (e: Exception) {
                // Revert the optimistic update - the server is the single
                // source of truth for favorites, never the device.
                _favoriteIds.value = if (newValue) _favoriteIds.value - item.id else _favoriteIds.value + item.id
            }
        }
    }

    /** Plays every track across a list of albums, back to back. Progressive
     * on purpose: with a lot of albums (e.g. "play all" on a big library),
     * waiting for every single one to load its tracks before starting
     * playback made the button feel unresponsive for several seconds. This
     * instead starts on just the first album's tracks - audible almost
     * immediately - then fetches the rest concurrently in the background
     * and appends them to the still-playing queue as soon as they're ready.
     *
     * Shuffled mode shuffles the first album's tracks and the remainder
     * separately rather than the whole set together - not a perfectly even
     * global shuffle, but close enough in practice, and it's what makes the
     * instant-start possible at all (a true whole-set shuffle needs every
     * track loaded first). */
    /** Sequential (album-by-album, in original order) multi-album
     * playback - starts with the first album's tracks immediately while
     * the rest load in the background, then appends them once ready.
     * There is no shuffled variant of this function anymore: it used to
     * take a `shuffled` flag, but that path only ever shuffled tracks
     * *within* fixed album groupings (first album alone, then the rest),
     * never a true cross-album shuffle - every call site was updated to
     * use playGenreShuffled/playArtistShuffled instead (below), which
     * fetch everything in one query and shuffle the whole result
     * together, so the flag and its dead branches were removed rather
     * than left unreachable. */
    fun playArtist(albums: List<BaseItemDto>) {
        if (albums.isEmpty()) return
        viewModelScope.launch {
            try {
                val firstTracks = repository.getAllTracksForAlbums(listOf(albums.first().id))
                if (firstTracks.isEmpty()) return@launch
                playQueueRespectingCast(firstTracks, 0)

                if (albums.size > 1) {
                    launch {
                        try {
                            val restTracks = repository.getAllTracksForAlbums(albums.drop(1).map { it.id })
                            playerController.appendToQueue(restTracks)
                        } catch (e: Exception) {
                            // The first album is already playing - a failure
                            // fetching the rest just means the queue stays
                            // shorter than expected, not a crash.
                        }
                    }
                }
            } catch (e: Exception) {
                // Network hiccup fetching the first album - nothing was
                // playing yet, so there's nothing to recover visually; just
                // don't take the whole app down over it.
            }
        }
    }

    /** True cross-album shuffle for a genre's "play random" - fetches
     * every track for the genre in one query and shuffles the whole
     * result together, rather than fetching and shuffling per album (see
     * playArtist above for why that groups all of one album's tracks
     * together first). A genre is a much smaller, bounded set than the
     * whole library, so this doesn't run into the server-side performance
     * issue getAllTracksShuffled's doc comment describes for a
     * library-wide shuffle - it isn't using server-side random sort
     * either way, just one bigger client-side-shuffled fetch instead of
     * several small ones. */
    fun playGenreShuffled(genre: String) {
        viewModelScope.launch {
            try {
                val tracks = repository.getAllTracksForGenre(genre).shuffled()
                if (tracks.isEmpty()) return@launch
                playQueueRespectingCast(tracks, 0)
            } catch (e: Exception) {
                // Network hiccup - nothing was playing yet, so there's
                // nothing to recover visually.
            }
        }
    }

    /** Same fix as playGenreShuffled above, for an artist's "play random"
     * instead of a genre's. */
    fun playArtistShuffled(artistId: String) {
        viewModelScope.launch {
            try {
                val tracks = repository.getAllTracksForArtist(artistId).shuffled()
                if (tracks.isEmpty()) return@launch
                playQueueRespectingCast(tracks, 0)
            } catch (e: Exception) {
                // Network hiccup - nothing was playing yet, so there's
                // nothing to recover visually.
            }
        }
    }

    /** "Reproduzir aleatoriamente" for the Library's Álbuns tab specifically:
     * a genuine server-side shuffle across every track in the library in
     * one request (see [JellyfinRepository.getAllTracksShuffled]), instead
     * of [playArtist]'s per-album-cluster shuffle - which technically
     * isn't a real shuffle (every album's own tracks stay clustered
     * together, just internally reordered). */
    fun playAllAlbumsShuffled() {
        viewModelScope.launch {
            try {
                val tracks = repository.getAllTracksShuffled()
                if (tracks.isEmpty()) return@launch
                playQueueRespectingCast(tracks, 0)
            } catch (e: Exception) {
                // Network hiccup - nothing was playing yet, so there's
                // nothing to recover visually; just don't crash over it.
            }
        }
    }

    fun downloadArtist(albums: List<BaseItemDto>) {
        if (albums.isEmpty()) return
        viewModelScope.launch {
            try {
                val tracks = repository.getAllTracksForAlbums(albums.map { it.id })
                downloadTracks(tracks)
            } catch (e: Exception) {
                // Nothing to download this time; a retry from the UI covers it.
            }
        }
    }

    /** "Reproduzir todos os favoritos": favorited tracks play as-is, and any
     * favorited album gets flattened into its own tracks first, then
     * everything plays back to back.
     *
     * Sequential (shuffled=false) stays progressive, same reasoning as
     * [playArtist]: standalone favorited tracks need no network call at all
     * and start instantly; if there aren't any, playback starts on the
     * first favorited album's tracks while the rest load in the
     * background - order doesn't suffer from this, it's still just
     * playing everything in sequence.
     *
     * Shuffled fetches everything first and shuffles it all together as
     * one pool before starting playback - same fix as playGenreShuffled
     * above and playArtist's own doc comment describe: splitting into
     * "starts first" vs "rest" groups (to start playback faster) means
     * each group can only be shuffled within itself, never truly mixed
     * with the other - so shuffled trades a bit of startup latency for a
     * genuine cross-album, cross-track shuffle instead. */
    fun playFavorites(favorites: List<BaseItemDto>, shuffled: Boolean = false) {
        if (favorites.isEmpty()) return
        viewModelScope.launch {
            try {
                val favoriteTracks = favorites.filter { it.type == "Audio" }
                val favoriteAlbums = favorites.filter { it.type == "MusicAlbum" }

                if (shuffled) {
                    val albumTracks = if (favoriteAlbums.isNotEmpty()) {
                        repository.getAllTracksForAlbums(favoriteAlbums.map { it.id })
                    } else {
                        emptyList()
                    }
                    val allTracks = (favoriteTracks + albumTracks).shuffled()
                    if (allTracks.isEmpty()) return@launch
                    playQueueRespectingCast(allTracks, 0)
                } else if (favoriteTracks.isNotEmpty()) {
                    playQueueRespectingCast(favoriteTracks, 0)
                    if (favoriteAlbums.isNotEmpty()) {
                        launch {
                            try {
                                val albumTracks = repository.getAllTracksForAlbums(favoriteAlbums.map { it.id })
                                playerController.appendToQueue(albumTracks)
                            } catch (e: Exception) {
                                // Already playing the favorited tracks - a failure
                                // appending the albums just means a shorter queue.
                            }
                        }
                    }
                } else if (favoriteAlbums.isNotEmpty()) {
                    val firstTracks = repository.getAllTracksForAlbums(listOf(favoriteAlbums.first().id))
                    if (firstTracks.isEmpty()) return@launch
                    playQueueRespectingCast(firstTracks, 0)
                    if (favoriteAlbums.size > 1) {
                        launch {
                            try {
                                val restTracks = repository.getAllTracksForAlbums(favoriteAlbums.drop(1).map { it.id })
                                playerController.appendToQueue(restTracks)
                            } catch (e: Exception) {
                                // Already playing the first album - a failure
                                // appending the rest just means a shorter queue.
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Network hiccup before anything started playing - don't
                // take the whole app down over it.
            }
        }
    }

    /** Checks whether this artist has any album/single not seen the last
     * time their page was opened, then immediately records the current list
     * as "seen" for next time. The returned value reflects *this* visit
     * (computed before the update), so the badge still shows for the visit
     * that actually reveals the new release. */
    fun checkArtistHasNewReleases(artistId: String, albums: List<BaseItemDto>): Boolean {
        val ids = albums.map { it.id }.toSet()
        val hasNew = artistReleaseTracker.hasNewReleases(artistId, ids)
        artistReleaseTracker.markSeen(artistId, ids)
        return hasNew
    }

    fun playTrackList(tracks: List<BaseItemDto>, startIndex: Int) {
        playQueueRespectingCast(tracks, startIndex)
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    // --- Chromecast (phase 1: current track only, no queue sync - see
    // conversation this was scoped in) ---
    val isCastAvailable: StateFlow<Boolean> = castManager.isAvailable
    val isCastConnected: StateFlow<Boolean> = castManager.isConnected
    val castDeviceName: StateFlow<String?> = castManager.deviceName
    val isCastPlaying: StateFlow<Boolean> = castManager.isCastPlaying
    val castPositionMs: StateFlow<Long> = castManager.castPositionMs
    val castDurationMs: StateFlow<Long> = castManager.castDurationMs
    val castRepeatMode: StateFlow<Int> = castManager.castRepeatMode

    /** Casts the currently-playing track and pauses it locally, so only
     * one side is ever actually producing audio - casting is meant to
     * replace local playback, not run alongside it. */
    /** Loads the whole queue onto the just-connected Cast device (pre-
     * ordered per shuffle if active) and pauses locally, so only one side
     * is ever actually producing audio - casting is meant to replace
     * local playback, not run alongside it. Called when a genuine new
     * Cast connection is established (see observeCastConnection). */
    /** Loads the whole queue onto the just-connected Cast device, in
     * original (unshuffled) order - shuffle, if active locally, is
     * handled by Cast's own native shuffle mode (see queueLoad's doc
     * comment in CastManager for why), not by pre-shuffling this list.
     * Pauses locally, so only one side is ever actually producing audio -
     * casting is meant to replace local playback, not run alongside it.
     * Called when a genuine new Cast connection is established (see
     * observeCastConnection). */
    /** Loads the whole queue onto the just-connected Cast device (pre-
     * ordered per shuffle if active) and pauses locally, so only one side
     * is ever actually producing audio - casting is meant to replace
     * local playback, not run alongside it. Called when a genuine new
     * Cast connection is established (see observeCastConnection). */
    private fun castCurrentTrack() {
        val np = nowPlaying.value
        val ordered = playOrderedQueue(np)
        if (ordered.isEmpty()) return
        playerController.pause()
        _castQueueOrder.value = ordered
        castManager.queueLoad(ordered.map { it.toCastTrackInfo() }, playOrderedIndex(np), np.repeatMode, np.positionMs)
    }

    fun castTogglePlayPause() {
        if (isCastPlaying.value) castManager.pause() else castManager.play()
    }

    fun castSeekTo(positionMs: Long) = castManager.seekTo(positionMs)

    /** Advances the local queue pointer (so it's still correct if the user
     * later disconnects and resumes locally) and casts the new current
     * track - computed directly from the queue already in hand rather
     * than re-reading nowPlaying right after skipNext(), since that
     * StateFlow update comes from a Media3 callback that isn't guaranteed
     * to have landed yet at this point. No-ops past either end of the
     * queue, same as the local skip buttons already do. */
    /** Native queue navigation on the Cast device itself - see
     * CastManager.queueNext's doc comment for why this replaced the old
     * approach of manually computing the next track and reloading it
     * fresh (which always restarted from position 0). Local
     * skipNext/skipPrevious are still called too, to keep the local
     * queue pointer roughly in sync for if the user disconnects and
     * resumes locally later. */
    fun castNext() {
        playerController.skipNext()
        castManager.queueNext()
    }

    fun castPrevious() {
        playerController.skipPrevious()
        castManager.queuePrevious()
    }

    private fun BaseItemDto.toCastTrackInfo() = com.jellyfinmusic.player.cast.CastTrackInfo(
        title = name ?: "",
        artist = displayArtist,
        streamUrl = repository.castStreamUrl(id),
        artworkUrl = repository.resolveArtworkUrl(this),
    )


    fun stopPlayback() {
        if (isCastConnected.value) castManager.disconnect()
        playerController.stop()
    }
    fun toggleShuffle() = playerController.toggleShuffle()
    /** Cycles local repeat mode, and mirrors the change to Cast when
     * connected. The next mode is computed independently here (mirroring
     * PlayerController.cycleRepeatMode's own OFF->ALL->ONE->OFF logic)
     * rather than reading nowPlaying back after cycling locally, since
     * Media3's own repeat-mode update arrives via an async listener
     * callback, not synchronously right after this call. */
    fun cycleRepeatMode() {
        val next = when (nowPlaying.value.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        playerController.cycleRepeatMode()
        if (isCastConnected.value) castManager.setQueueRepeatMode(next)
    }
    fun skipNext() = playerController.skipNext()
    fun skipPrevious() = playerController.skipPrevious()
    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)
    fun jumpToQueueIndex(index: Int) = playerController.jumpToQueueIndex(index)
    fun castJumpToQueueIndex(index: Int) = castManager.queueJumpToIndex(index)
    fun pollPosition() = playerController.pollPosition()

    override fun onCleared() {
        playerController.release()
        castManager.release()
        super.onCleared()
    }
}

sealed class LoginUiState {
    object Idle : LoginUiState()
    object Loading : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}
