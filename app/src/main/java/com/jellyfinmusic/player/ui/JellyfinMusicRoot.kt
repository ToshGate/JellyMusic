package com.jellyfinmusic.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.jellyfinmusic.player.JellyfinMusicApp
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.ui.components.AppTab
import com.jellyfinmusic.player.ui.components.BottomNavBar
import com.jellyfinmusic.player.ui.components.MiniPlayerBar
import com.jellyfinmusic.player.ui.components.AddToPlaylistDialog
import com.jellyfinmusic.player.ui.components.SongInfoDialog
import com.jellyfinmusic.player.ui.components.TrackAction
import com.jellyfinmusic.player.ui.screens.AlbumScreen
import com.jellyfinmusic.player.ui.screens.ArtistScreen
import com.jellyfinmusic.player.ui.screens.DownloadsManagementScreen
import com.jellyfinmusic.player.ui.screens.HomeScreen
import com.jellyfinmusic.player.ui.screens.LibraryScreen
import com.jellyfinmusic.player.ui.screens.LibraryTab
import com.jellyfinmusic.player.ui.screens.LoginScreen
import com.jellyfinmusic.player.ui.screens.OfflineModeScreen
import com.jellyfinmusic.player.ui.screens.PlayerDisplayMode
import com.jellyfinmusic.player.ui.screens.PlayerScreen
import com.jellyfinmusic.player.ui.screens.SearchScreen
import com.jellyfinmusic.player.ui.screens.SettingsScreen
import com.jellyfinmusic.player.ui.theme.AccentColorStore
import com.jellyfinmusic.player.ui.theme.JellyfinMusicTheme
import com.jellyfinmusic.player.network.model.NameIdPair
import kotlinx.coroutines.launch

private sealed class Screen {
    data class AlbumDetail(val item: BaseItemDto) : Screen()
    data class ArtistDetail(val item: BaseItemDto) : Screen()
    object DownloadsManagement : Screen()
    object OfflineMode : Screen()
}

@Composable
fun JellyfinMusicRoot(viewModel: AppViewModel) {
    val settings by viewModel.settings.collectAsState()

    // Kept in sync with the saved preference here (once, at the root) so
    // every place that reads AccentGreen recomposes when the user changes it
    // in Definições, without threading the value through every screen.
    LaunchedEffect(settings.accentColor) {
        AccentColorStore.current =
            androidx.compose.ui.graphics.Color(settings.accentColor.argb)
    }

    JellyfinMusicTheme(themeMode = settings.themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            JellyfinMusicContent(viewModel)
        }
    }
}

@Composable
private fun JellyfinMusicContent(viewModel: AppViewModel) {
    val session by viewModel.session.collectAsState()

    if (session == null) {
        val loginState by viewModel.loginState.collectAsState()
        LoginScreen(
            loginState = loginState,
            onLogin = { server, user, pass -> viewModel.login(server, user, pass) },
        )
        return
    }

        var tab by remember { mutableStateOf(AppTab.HOME) }
        var libraryTab by remember { mutableStateOf(LibraryTab.ALBUMS) }
        // Keyed per item id (not a single shared state) so each artist/album
        // remembers its own scroll position independently, and survives that
        // screen being disposed when the user navigates away and back - see
        // the same fix already applied to the Biblioteca tab selection.
        val artistScrollStates = remember { mutableMapOf<String, androidx.compose.foundation.lazy.grid.LazyGridState>() }
        val albumScrollStates = remember { mutableMapOf<String, androidx.compose.foundation.lazy.LazyListState>() }
        val libraryGridStates = remember { mutableMapOf<LibraryTab, androidx.compose.foundation.lazy.grid.LazyGridState>() }
        val settingsScrollState = androidx.compose.foundation.lazy.rememberLazyListState()
        // A real back stack (not just a single "current screen"): pushing Album
        // from inside Artist and then going back must land on Artist again,
        // not jump all the way to Home.
        var screenStack by remember { mutableStateOf<List<Screen>>(emptyList()) }
        var showPlayer by remember { mutableStateOf(false) }
        var albumTracks by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
        var albumLoading by remember { mutableStateOf(false) }
        var artistAlbums by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
        var artistLoading by remember { mutableStateOf(false) }
        var artistRefreshing by remember { mutableStateOf(false) }
        var artistHasNewReleases by remember { mutableStateOf(false) }
        var playerInitialMode by remember { mutableStateOf(PlayerDisplayMode.ART) }
        var infoDialogTrack by remember { mutableStateOf<BaseItemDto?>(null) }
        var infoDialogDetails by remember { mutableStateOf<BaseItemDto?>(null) }
        var infoDialogLoading by remember { mutableStateOf(false) }
        var playlistDialogTrack by remember { mutableStateOf<BaseItemDto?>(null) }
        var playlistDialogOptions by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
        // Non-null only when the open AlbumScreen is actually showing a
        // playlist (not a real album) - needed for "Remover da lista" and
        // "Apagar lista", which only make sense in that context.
        var currentPlaylistId by remember { mutableStateOf<String?>(null) }

        val homeState by viewModel.home.collectAsState()
        val libraryState by viewModel.library.collectAsState()
        val nowPlaying by viewModel.nowPlaying.collectAsState()
        val isCastAvailable by viewModel.isCastAvailable.collectAsState()
        val isCastConnected by viewModel.isCastConnected.collectAsState()
        val castDeviceName by viewModel.castDeviceName.collectAsState()
        val isCastPlaying by viewModel.isCastPlaying.collectAsState()
        val castPositionMs by viewModel.castPositionMs.collectAsState()
        val castDurationMs by viewModel.castDurationMs.collectAsState()
        val castQueueIndex by viewModel.castQueueIndex.collectAsState()
        val castQueueOrder by viewModel.castQueueOrder.collectAsState()
        val castRepeatMode by viewModel.castRepeatMode.collectAsState()
        val downloads by viewModel.downloads.collectAsState()
        val favoriteIds by viewModel.favoriteIds.collectAsState()
        val lyricsState by viewModel.lyricsState.collectAsState()
        val servers by viewModel.servers.collectAsState()
        val settings by viewModel.settings.collectAsState()
        val loginState by viewModel.loginState.collectAsState()

        val app = LocalContext.current.applicationContext as JellyfinMusicApp
        val scope = rememberCoroutineScope()

        LaunchedEffect(tab) {
            if (tab == AppTab.LIBRARY) viewModel.loadLibraryIfNeeded()
        }

        // System Back: close the full-screen player first if it's open, then
        // pop one level off the detail-screen stack (Album -> Artist -> tab
        // content), then jump back to the Início tab if on a different one,
        // and only once none of that applies - i.e. already on Início with
        // nothing else open - ask for a second press before actually exiting.
        val context = LocalContext.current
        var lastBackPressAt by remember { mutableLongStateOf(0L) }
        BackHandler(enabled = showPlayer) { showPlayer = false }
        BackHandler(enabled = !showPlayer && screenStack.isNotEmpty()) {
            screenStack = screenStack.dropLast(1)
        }
        BackHandler(enabled = !showPlayer && screenStack.isEmpty() && tab != AppTab.HOME) {
            tab = AppTab.HOME
        }
        BackHandler(enabled = !showPlayer && screenStack.isEmpty() && tab == AppTab.HOME) {
            val now = System.currentTimeMillis()
            if (now - lastBackPressAt < 2000) {
                (context as? android.app.Activity)?.finish()
            } else {
                lastBackPressAt = now
                android.widget.Toast.makeText(context, "Prima novamente para sair", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        fun openAlbum(item: BaseItemDto) {
            screenStack = screenStack + Screen.AlbumDetail(item)
            albumLoading = true
            albumTracks = emptyList()
            currentPlaylistId = if (item.type == "Playlist") item.id else null
            scope.launch {
                albumTracks = if (item.type == "Playlist") {
                    app.repository.getPlaylistItems(item.id)
                } else {
                    app.repository.getTracksForAlbum(item.id)
                }
                albumLoading = false
            }
        }

        fun deleteCurrentPlaylist() {
            val playlistId = currentPlaylistId ?: return
            scope.launch {
                app.repository.deletePlaylist(playlistId)
                screenStack = screenStack.dropLast(1)
                viewModel.reloadLibrary()
            }
        }

        /** Shows the artist's albums/singles grouped, instead of dumping every
         * track under them flattened together. */
        fun openArtist(item: BaseItemDto) {
            screenStack = screenStack + Screen.ArtistDetail(item)
            artistLoading = true
            artistAlbums = emptyList()
            artistHasNewReleases = false
            scope.launch {
                val albums = app.repository.getAlbumsByArtist(item.id, item.name ?: "")
                artistAlbums = albums
                artistLoading = false
                artistHasNewReleases = viewModel.checkArtistHasNewReleases(item.id, albums)
            }
        }

        fun refreshArtist(item: BaseItemDto) {
            artistRefreshing = true
            scope.launch {
                val albums = app.repository.getAlbumsByArtist(item.id, item.name ?: "")
                artistAlbums = albums
                artistRefreshing = false
                artistHasNewReleases = viewModel.checkArtistHasNewReleases(item.id, albums)
            }
        }

        /** Plays a favorite/search result directly if it's a single track, opens
         * grouped albums for an artist, or opens the track list for an album/playlist. */
        fun openOrPlay(item: BaseItemDto) {
            when (item.type) {
                "Audio" -> {
                    viewModel.playTrackList(listOf(item), 0)
                    showPlayer = true
                }
                "MusicArtist" -> openArtist(item)
                else -> openAlbum(item)
            }
        }

        /** Handles every action from a track's "..." menu, in the requested
         * order: Reproduzir, Adicionar a lista, Adicionar aos favoritos, Ir
         * para o Artista, Ver letra, Transferir, Informações da música.
         * [contextTracks]/[index] give the surrounding queue (e.g. the rest
         * of the album) so Play/Ver letra keep playing through it, not just
         * the single tapped track. */
        fun handleTrackAction(track: BaseItemDto, contextTracks: List<BaseItemDto>, index: Int, action: TrackAction) {
            when (action) {
                TrackAction.PLAY -> {
                    playerInitialMode = PlayerDisplayMode.ART
                    viewModel.playTrackList(contextTracks, index)
                    showPlayer = true
                }
                TrackAction.ADD_TO_PLAYLIST -> {
                    playlistDialogTrack = track
                    scope.launch { playlistDialogOptions = app.repository.getPlaylists() }
                }
                TrackAction.TOGGLE_FAVORITE -> viewModel.toggleFavorite(track)
                TrackAction.GO_TO_ARTIST -> {
                    val artistRef: NameIdPair? = track.artistItems.firstOrNull()
                    if (artistRef?.id != null) {
                        openArtist(BaseItemDto(id = artistRef.id, name = artistRef.name, type = "MusicArtist"))
                    }
                }
                TrackAction.VIEW_LYRICS -> {
                    playerInitialMode = PlayerDisplayMode.LYRICS
                    viewModel.playTrackList(contextTracks, index)
                    showPlayer = true
                }
                TrackAction.TOGGLE_DOWNLOAD -> {
                    if (viewModel.isDownloaded(track)) viewModel.removeDownload(track) else viewModel.downloadTrack(track)
                }
                TrackAction.INFO -> {
                    infoDialogTrack = track
                    infoDialogDetails = null
                    infoDialogLoading = true
                    scope.launch {
                        infoDialogDetails = app.repository.getItemDetails(track.id)
                        infoDialogLoading = false
                    }
                }
                TrackAction.REMOVE_FROM_PLAYLIST -> {
                    val playlistId = currentPlaylistId
                    val entryId = track.playlistItemId
                    if (playlistId != null && entryId != null) {
                        // Optimistic: drop it from the visible list right away,
                        // the server call runs in the background.
                        albumTracks = albumTracks.filterNot { it.playlistItemId == entryId }
                        scope.launch { app.repository.removeFromPlaylist(playlistId, entryId) }
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize()) {
            // Every screen used to get this for free from Scaffold's own
            // window-insets handling - lost when 1.8.0 moved away from it
            // for the floating bottom controls. Applied once here instead
            // of screen-by-screen, so nothing can silently lose it again.
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Crossfade(
                    targetState = screenStack.lastOrNull(),
                    animationSpec = tween(200),
                    label = "screenContent",
                ) { s ->
                when (s) {
                    is Screen.AlbumDetail -> AlbumScreen(
                        title = s.item.name ?: "",
                        artistName = s.item.displayArtist,
                        releaseInfo = when {
                            s.item.type == "Playlist" -> "Lista de reprodução"
                            s.item.productionYear != null -> "Álbum • ${s.item.productionYear}"
                            else -> "Álbum"
                        },
                        headerImageUrl = app.repository.imageUrl(s.item.id, s.item.imageTags["Primary"]),
                        artistImageUrl = s.item.artistItems.firstOrNull()?.id?.let { app.repository.imageUrl(it, null) } ?: "",
                        tracks = albumTracks,
                        isLoading = albumLoading,
                        onPlayTrack = { index ->
                            playerInitialMode = PlayerDisplayMode.ART
                            viewModel.playTrackList(albumTracks, index)
                            showPlayer = true
                        },
                        onPlayAll = {
                            if (albumTracks.isNotEmpty()) {
                                viewModel.playTrackList(albumTracks, 0)
                                showPlayer = true
                            }
                        },
                        onPlayShuffled = {
                            if (albumTracks.isNotEmpty()) {
                                viewModel.playTrackList(albumTracks.shuffled(), 0)
                                showPlayer = true
                            }
                        },
                        onDownloadAll = { viewModel.downloadTracks(albumTracks) },
                        onOpenArtist = {
                            val artistRef = s.item.artistItems.firstOrNull()
                            if (artistRef?.id != null) {
                                openArtist(BaseItemDto(id = artistRef.id, name = artistRef.name, type = "MusicArtist"))
                            }
                        },
                        isFavorite = { viewModel.isFavorite(it) },
                        isAlbumFavorite = viewModel.isFavorite(s.item),
                        onToggleFavorite = { viewModel.toggleFavorite(s.item) },
                        downloadStatus = { viewModel.downloadStatus(it) },
                        onTrackAction = { track, index, action -> handleTrackAction(track, albumTracks, index, action) },
                        isPlaylist = s.item.type == "Playlist",
                        onDeletePlaylist = { deleteCurrentPlaylist() },
                        listState = albumScrollStates.getOrPut(s.item.id) { androidx.compose.foundation.lazy.LazyListState() },
                        onClose = { screenStack = screenStack.dropLast(1) },
                    )
                    is Screen.DownloadsManagement -> DownloadsManagementScreen(
                        downloads = downloads,
                        onRemoveDownload = { viewModel.removeDownloadById(it.itemId) },
                        onBack = { screenStack = screenStack.dropLast(1) },
                        onRefresh = { viewModel.refreshDownloads() },
                        onPlay = {
                            viewModel.playFromDownloads(it.itemId, downloads)
                            showPlayer = true
                        },
                    )
                    is Screen.OfflineMode -> OfflineModeScreen(
                        downloads = downloads,
                        onBack = { screenStack = screenStack.dropLast(1) },
                        onPlay = {
                            viewModel.playFromDownloads(it.itemId, downloads)
                            showPlayer = true
                        },
                        onPlayAll = {
                            viewModel.playAllDownloads(downloads)
                            showPlayer = true
                        },
                        onPlayShuffled = {
                            viewModel.playAllDownloads(downloads, shuffled = true)
                            showPlayer = true
                        },
                    )
                    is Screen.ArtistDetail -> ArtistScreen(
                        name = s.item.name ?: "",
                        headerImageUrl = app.repository.imageUrl(s.item.id, s.item.imageTags["Primary"]),
                        albums = artistAlbums,
                        isLoading = artistLoading,
                        imageUrl = { viewModel.imageUrl(it) },
                        onOpenAlbum = { openAlbum(it) },
                        isFavorite = viewModel.isFavorite(s.item),
                        onToggleFavorite = { viewModel.toggleFavorite(s.item) },
                        onPlaySequential = {
                            viewModel.playArtist(artistAlbums)
                            showPlayer = true
                        },
                        onPlayRandom = {
                            viewModel.playArtistShuffled(s.item.id)
                            showPlayer = true
                        },
                        onDownloadArtist = { viewModel.downloadArtist(artistAlbums) },
                        hasNewReleases = artistHasNewReleases,
                        gridState = artistScrollStates.getOrPut(s.item.id) { androidx.compose.foundation.lazy.grid.LazyGridState() },
                        isRefreshing = artistRefreshing,
                        onRefresh = { refreshArtist(s.item) },
                    )
                    null -> when (tab) {
                        AppTab.HOME -> HomeScreen(
                            state = homeState,
                            imageUrl = { viewModel.imageUrl(it) },
                            onOpenAlbum = { openAlbum(it) },
                            onOpenArtist = { openArtist(it) },
                            onOpenFavorite = { openOrPlay(it) },
                            onPlayRecentTrack = {
                                viewModel.playTrackList(listOf(it), 0)
                                showPlayer = true
                            },
                            isFavorite = { viewModel.isFavorite(it) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onOpenLibraryTab = { requestedTab ->
                                libraryTab = requestedTab
                                tab = AppTab.LIBRARY
                            },
                            onRefresh = { viewModel.loadHome(isRefresh = true) },
                            username = session?.username ?: "",
                        )
                        AppTab.SEARCH -> SearchScreen(
                            imageUrl = { viewModel.imageUrl(it) },
                            onSearch = { term -> app.repository.search(term) },
                            onOpenResult = { openOrPlay(it) },
                            onLoadGenres = { app.repository.getMusicGenres() },
                            onLoadGenreAlbums = { genre -> app.repository.getAlbumsByGenre(genre) },
                            onPlayGenre = { genreName, albums, shuffled ->
                                if (shuffled) viewModel.playGenreShuffled(genreName) else viewModel.playArtist(albums)
                                showPlayer = true
                            },
                        )
                        AppTab.LIBRARY -> LibraryScreen(
                            state = libraryState,
                            imageUrl = { viewModel.imageUrl(it) },
                            onOpenAlbum = { openAlbum(it) },
                            onOpenArtist = { openArtist(it) },
                            onPlayFavorite = { openOrPlay(it) },
                            onPlayAllFavorites = { viewModel.playFavorites(libraryState.favorites); showPlayer = true },
                            onPlayFavoritesShuffled = { viewModel.playFavorites(libraryState.favorites, shuffled = true); showPlayer = true },
                            onPlayAllAlbums = { viewModel.playArtist(libraryState.albums); showPlayer = true },
                            onPlayAlbumsShuffled = { viewModel.playAllAlbumsShuffled(); showPlayer = true },
                            selectedTab = libraryTab,
                            onTabSelected = { libraryTab = it },
                            gridState = libraryGridStates.getOrPut(libraryTab) { androidx.compose.foundation.lazy.grid.LazyGridState() },
                            onRefresh = { viewModel.refreshLibrary() },
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            servers = servers,
                            activeServerId = session?.profileId,
                            settings = settings,
                            onSwitchServer = { viewModel.switchServer(it) },
                            onRemoveServer = { viewModel.removeServer(it) },
                            onAddServer = { server, user, pass -> viewModel.login(server, user, pass) },
                            addServerError = (loginState as? LoginUiState.Error)?.message,
                            isAddingServer = loginState is LoginUiState.Loading,
                            onSetQuality = { viewModel.setPlaybackQuality(it) },
                            onSetWifiOnly = { viewModel.setDownloadOnWifiOnly(it) },
                            downloads = downloads,
                            onManageDownloads = { screenStack = screenStack + Screen.DownloadsManagement },
                            onOpenOfflineMode = { screenStack = screenStack + Screen.OfflineMode },
                            onSetLrclibEnabled = { viewModel.setLrclibEnabled(it) },
                            onSetThemeMode = { viewModel.setThemeMode(it) },
                            onSetHomeShelfMode = { viewModel.setHomeShelfMode(it) },
                            onSetAccentColor = { viewModel.setAccentColor(it) },
                            onSetLanguage = { viewModel.setLanguage(it) },
                            onSignOutAll = { viewModel.logout() },
                            listState = settingsScrollState,
                        )
                    }
                }
                }
            }

            // Floating over the content above rather than reserving its own
            // row of space - the content Column fills the whole screen and
            // scrolls underneath. The gradient scrim (transparent fading to
            // the theme's background) keeps the text/icons readable
            // regardless of what's scrolling behind them - without it,
            // light content behind dark text (or vice versa) would be
            // illegible depending on where the user has scrolled to.
            //
            // Fixed pixel distance rather than fractional colorStops: this
            // Column's total height changes depending on whether the mini
            // player is showing (it collapses to nothing when nothing is
            // playing) - fractional stops scale with that height, so the
            // same fraction meant a different fade distance in each case,
            // making the scrim visibly change shape when the mini player
            // opened/closed. A fixed distance from the top always looks
            // the same regardless of the container's total height.
            val fadeHeightPx = with(LocalDensity.current) { 90.dp.toPx() }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0f),
                                MaterialTheme.colorScheme.background,
                            ),
                            startY = 0f,
                            endY = fadeHeightPx,
                        ),
                    ),
            ) {
                MiniPlayerBar(
                    nowPlaying = nowPlaying,
                    onTogglePlay = { if (isCastConnected) viewModel.castTogglePlayPause() else viewModel.togglePlayPause() },
                    onSkipNext = { if (isCastConnected) viewModel.castNext() else viewModel.skipNext() },
                    onClick = { showPlayer = true },
                    onDismiss = { viewModel.stopPlayback() },
                    isCastConnected = isCastConnected,
                    isCastPlaying = isCastPlaying,
                )
                BottomNavBar(selected = tab, onSelect = { tab = it; screenStack = emptyList() })
            }
        }

        // A plain `if` (not AnimatedVisibility) so that closing the player always
        // fully discards its composition - guaranteeing the drag-to-dismiss
        // offset resets to 0 the next time it's reopened. PlayerScreen owns its
        // own open/close animation now instead of sharing it with a second,
        // competing animation system.
        if (showPlayer) {
            val playerCurrentTrack = if (isCastConnected && castQueueIndex >= 0) {
                castQueueOrder.getOrNull(castQueueIndex)
            } else {
                nowPlaying.queue.getOrNull(nowPlaying.queueIndex)
            }
            PlayerScreen(
                nowPlaying = nowPlaying,
                lyricsState = lyricsState,
                isFavorite = playerCurrentTrack?.let { viewModel.isFavorite(it) } ?: false,
                onToggleFavorite = {
                    val current = playerCurrentTrack
                    if (current != null) viewModel.toggleFavorite(current)
                },
                downloadStatus = playerCurrentTrack?.let { current -> downloads.firstOrNull { it.itemId == current.id }?.status },
                onToggleDownload = {
                    val current = playerCurrentTrack
                    if (current != null) {
                        if (viewModel.isDownloaded(current)) viewModel.removeDownload(current) else viewModel.downloadTrack(current)
                    }
                },
                onTogglePlay = { if (isCastConnected) viewModel.castTogglePlayPause() else viewModel.togglePlayPause() },
                onNext = { if (isCastConnected) viewModel.castNext() else viewModel.skipNext() },
                onPrevious = { if (isCastConnected) viewModel.castPrevious() else viewModel.skipPrevious() },
                onToggleShuffle = { viewModel.toggleShuffle() },
                onCycleRepeat = { viewModel.cycleRepeatMode() },
                onSeek = { if (isCastConnected) viewModel.castSeekTo(it) else viewModel.seekTo(it) },
                onPoll = { viewModel.pollPosition() },
                onClose = { showPlayer = false },
                onOpenArtist = {
                    val artistRef = playerCurrentTrack?.artistItems?.firstOrNull()
                    if (artistRef?.id != null) {
                        showPlayer = false
                        openArtist(BaseItemDto(id = artistRef.id, name = artistRef.name, type = "MusicArtist"))
                    }
                },
                onOpenAlbum = {
                    val current = playerCurrentTrack
                    val albumId = current?.albumId
                    if (albumId != null) {
                        showPlayer = false
                        openAlbum(
                            BaseItemDto(
                                id = albumId,
                                name = current.album,
                                type = "MusicAlbum",
                                artists = listOfNotNull(current.displayArtist.takeIf { it.isNotBlank() }),
                                artistItems = current.artistItems,
                            ),
                        )
                    }
                },
                onJumpToQueue = { viewModel.jumpToQueueIndex(it) },
                onCastJumpToQueue = { viewModel.castJumpToQueueIndex(it) },
                initialDisplayMode = playerInitialMode,
                isCastAvailable = isCastAvailable,
                isCastConnected = isCastConnected,
                castDeviceName = castDeviceName,
                isCastPlaying = isCastPlaying,
                castPositionMs = castPositionMs,
                castDurationMs = castDurationMs,
                castQueueIndex = castQueueIndex,
                castQueueOrder = castQueueOrder,
                castRepeatMode = castRepeatMode,
                imageUrl = { viewModel.imageUrl(it) },
            )
        }

        if (infoDialogTrack != null) {
            SongInfoDialog(
                trackName = infoDialogTrack?.name ?: "",
                details = infoDialogDetails,
                isLoading = infoDialogLoading,
                onDismiss = { infoDialogTrack = null },
            )
        }

        if (playlistDialogTrack != null) {
            val trackForDialog = playlistDialogTrack!!
            AddToPlaylistDialog(
                playlists = playlistDialogOptions,
                onDismiss = { playlistDialogTrack = null },
                onAddToExisting = { playlistId ->
                    scope.launch { app.repository.addToPlaylist(playlistId, trackForDialog.id) }
                },
                onCreateNew = { name ->
                    scope.launch {
                        app.repository.createPlaylistWithTrack(name, trackForDialog.id)
                        viewModel.reloadLibrary()
                    }
                    playlistDialogTrack = null
                },
            )
        }
}
