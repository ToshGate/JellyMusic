package com.jellymusic.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.jellymusic.player.JellyMusicApp
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.ui.components.AppTab
import com.jellymusic.player.ui.components.BottomNavBar
import com.jellymusic.player.ui.components.MiniPlayerBar
import com.jellymusic.player.ui.components.AddToPlaylistDialog
import com.jellymusic.player.ui.components.SongInfoDialog
import com.jellymusic.player.ui.components.TrackAction
import com.jellymusic.player.ui.screens.AlbumScreen
import com.jellymusic.player.ui.screens.ArtistScreen
import com.jellymusic.player.ui.screens.DownloadsManagementScreen
import com.jellymusic.player.ui.screens.HomeScreen
import com.jellymusic.player.ui.screens.LibraryScreen
import com.jellymusic.player.ui.screens.LibraryTab
import com.jellymusic.player.ui.screens.SearchUiState
import com.jellymusic.player.ui.screens.LoginScreen
import com.jellymusic.player.ui.screens.OfflineTab
import com.jellymusic.player.ui.screens.groupDownloadsByAlbum
import com.jellymusic.player.ui.screens.groupDownloadsByArtist
import com.jellymusic.player.ui.screens.OfflineAlbumGroup
import com.jellymusic.player.ui.screens.OfflineAlbumScreen
import com.jellymusic.player.ui.screens.OfflineArtistGroup
import com.jellymusic.player.ui.screens.OfflineArtistScreen
import com.jellymusic.player.ui.screens.OfflineModeScreen
import com.jellymusic.player.ui.screens.PlayerDisplayMode
import com.jellymusic.player.ui.screens.PlayerScreen
import com.jellymusic.player.ui.screens.PodcastScreen
import com.jellymusic.player.ui.screens.SearchScreen
import com.jellymusic.player.ui.screens.SettingsScreen
import com.jellymusic.player.ui.screens.VideoScreen
import com.jellymusic.player.ui.theme.AccentColorStore
import com.jellymusic.player.ui.theme.JellyMusicTheme
import com.jellymusic.player.network.model.NameIdPair
import kotlinx.coroutines.launch

private sealed class Screen {
    data class AlbumDetail(val item: BaseItemDto) : Screen()
    data class ArtistDetail(val item: BaseItemDto) : Screen()
    data class PodcastDetail(val item: BaseItemDto) : Screen()
    object DownloadsManagement : Screen()
    object OfflineMode : Screen()
    data class OfflineAlbumDetail(val album: OfflineAlbumGroup) : Screen()
    data class OfflineArtistDetail(val artist: OfflineArtistGroup) : Screen()
}

@Composable
fun JellyMusicRoot(viewModel: AppViewModel) {
    val settings by viewModel.settings.collectAsState()

    // Kept in sync with the saved preference here (once, at the root) so
    // every place that reads AccentGreen recomposes when the user changes it
    // in Definições, without threading the value through every screen.
    LaunchedEffect(settings.accentColor) {
        AccentColorStore.option = settings.accentColor
    }

    JellyMusicTheme(themeMode = settings.themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            JellyMusicContent(viewModel)
        }
    }
}

@Composable
private fun JellyMusicContent(viewModel: AppViewModel) {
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
        var libraryTab by remember { mutableStateOf(LibraryTab.ARTISTS) }
        // Procurar's query, results, genre and scroll positions: the screen is
        // disposed when a result is opened, this brings it back as it was.
        val searchUi = remember { SearchUiState() }
        // A-Z filter of Biblioteca; cleared whenever the tab changes.
        var libraryLetter by remember { mutableStateOf<Char?>(null) }
        // Height of the mini player + nav bar drawn over the bottom of the screen.
        var bottomBarHeightPx by remember { mutableStateOf(0) }
        var offlineTab by remember { mutableStateOf(OfflineTab.ARTISTS) }
        val offlineAlbumsGrid = remember { androidx.compose.foundation.lazy.grid.LazyGridState() }
        val offlineArtistsGrid = remember { androidx.compose.foundation.lazy.grid.LazyGridState() }
        val offlineArtistDetailStates = remember { mutableMapOf<String, androidx.compose.foundation.lazy.grid.LazyGridState>() }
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
        var showVideo by remember { mutableStateOf(false) }
        val videoSize by viewModel.videoSize.collectAsState()
        val pictureVisible by viewModel.pictureVisible.collectAsState()
        var podcastEpisodes by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
        var podcastLoading by remember { mutableStateOf(false) }
        var podcastRefreshing by remember { mutableStateOf(false) }
        val podcastListStates = remember { mutableMapOf<String, androidx.compose.foundation.lazy.LazyListState>() }
        val podcastLibraries by viewModel.podcastLibraries.collectAsState()
        val musicLibraries by viewModel.musicLibraries.collectAsState()
        val scanningLibraries by viewModel.scanningLibraries.collectAsState()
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
        val rediscoverCards by viewModel.rediscover.collectAsState()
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
        val downloadedSets = remember(downloads) { DownloadedSets.of(downloads) }
        val downloadingTrackIds = remember(downloads) {
            downloads.filter { it.status == com.jellymusic.player.download.DownloadStatus.QUEUED || it.status == com.jellymusic.player.download.DownloadStatus.DOWNLOADING }.map { it.itemId }.toSet()
        }
        val downloadedTrackIds = remember(downloads) { downloads.filter { it.status == com.jellymusic.player.download.DownloadStatus.COMPLETED }.map { it.itemId }.toSet() }
        val favoriteIds by viewModel.favoriteIds.collectAsState()
        val castError by viewModel.castError.collectAsState()
        val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
        LaunchedEffect(castError) {
            castError?.let { snackbarHostState.showSnackbar(it) }
        }
        val messageContext = LocalContext.current
        LaunchedEffect(Unit) {
            viewModel.userMessages.collect { snackbarHostState.showSnackbar(messageContext.getString(it)) }
        }

        // The track actually relevant for display/actions right now - from
        // Cast's own queue state when connected (since Cast can
        // autonomously advance without local nowPlaying updating), falling
        // back to the local queue otherwise. Computed once here so both
        // MiniPlayerBar and the full PlayerScreen use the same value,
        // rather than each recomputing (and previously, MiniPlayerBar not
        // doing this at all - it showed nowPlaying's own, possibly stale,
        // title/artist/artwork while casting).
        val playerCurrentTrack = if (isCastConnected && castQueueIndex >= 0) {
            castQueueOrder.getOrNull(castQueueIndex)
        } else {
            nowPlaying.queue.getOrNull(nowPlaying.queueIndex)
        }
        val lyricsState by viewModel.lyricsState.collectAsState()
        val settings by viewModel.settings.collectAsState()
        val loginState by viewModel.loginState.collectAsState()

        val app = LocalContext.current.applicationContext as JellyMusicApp
        val scope = rememberCoroutineScope()

        // Launcher long-press menu (res/xml/shortcuts.xml): go straight to the chosen place.
        val shortcut by viewModel.pendingShortcut.collectAsState()
        LaunchedEffect(shortcut) {
            val action = shortcut ?: return@LaunchedEffect
            viewModel.consumeShortcut()
            screenStack = emptyList()
            showVideo = false
            libraryLetter = null
            when (action) {
                "FAVORITES" -> { showPlayer = false; tab = AppTab.LIBRARY; libraryTab = LibraryTab.FAVORITES }
                "PODCASTS" -> {
                    showPlayer = false
                    tab = AppTab.LIBRARY
                    libraryTab = if (settings.podcastLibraryIds.isNotEmpty()) LibraryTab.PODCASTS else LibraryTab.ARTISTS
                }
                "SEARCH" -> { showPlayer = false; searchUi.reset(); tab = AppTab.SEARCH }
                "CONTINUE" -> {
                    // Consuming the shortcut changes this effect's key and cancels it, so the
                    // wait for the restored session runs in its own scope.
                    scope.launch {
                        val ready = kotlinx.coroutines.withTimeoutOrNull(6000) {
                            snapshotFlow { nowPlaying.queue.isNotEmpty() }.first { it }
                        }
                        if (ready != null) {
                            showPlayer = true
                            // The restored queue reaches the player a moment after it shows up
                            // here, so ask for playback a few times until it really starts.
                            var tries = 0
                            while (!nowPlaying.isPlaying && tries < 12) {
                                viewModel.togglePlayPause()
                                kotlinx.coroutines.delay(500)
                                tries++
                            }
                            com.jellymusic.player.util.AppLog.i("Atalho", "Continuar: a tocar=${nowPlaying.isPlaying} após $tries tentativas")
                        } else {
                            com.jellymusic.player.util.AppLog.w("Atalho", "Continuar: sem sessão guardada")
                            tab = AppTab.HOME
                        }
                    }
                }
            }
        }

        LaunchedEffect(tab) {
            if (tab == AppTab.LIBRARY) viewModel.loadLibraryIfNeeded()
            if (tab == AppTab.SETTINGS) viewModel.loadPodcastLibraries()
        }

        // System Back: close the full-screen player first if it's open, then
        // pop one level off the detail-screen stack (Album -> Artist -> tab
        // content), then jump back to the Início tab if on a different one,
        // and only once none of that applies - i.e. already on Início with
        // nothing else open - ask for a second press before actually exiting.
        val context = LocalContext.current
        var lastBackPressAt by remember { mutableLongStateOf(0L) }
        BackHandler(enabled = showPlayer) { showPlayer = false }
        // Minimising the player keeps the picture, in the mini player's artwork;
        // only the full screen closes with it.
        LaunchedEffect(showPlayer) {
            if (!showPlayer) showVideo = false
        }
        // Leaving the app (Home, lock screen) is audio only.
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        var resumeTick by remember { mutableIntStateOf(0) }
        DisposableEffect(lifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                    viewModel.leaveVideo()
                    showVideo = false
                }
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        // What was heard (bars, "ouvido") is the server's: reload the show's page when the
        // player is closed or the app comes back, since the list was loaded before listening.
        LaunchedEffect(showPlayer, resumeTick) {
            val top = screenStack.lastOrNull()
            if (!showPlayer && top is Screen.PodcastDetail && !podcastLoading && !podcastRefreshing) {
                podcastEpisodes = viewModel.loadPodcastEpisodes(top.item.id).ifEmpty { podcastEpisodes }
            }
        }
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

        /** A podcast: its episodes, newest first. */
        fun openPodcast(item: BaseItemDto) {
            screenStack = screenStack + Screen.PodcastDetail(item)
            podcastLoading = true
            podcastEpisodes = emptyList()
            scope.launch {
                podcastEpisodes = viewModel.loadPodcastEpisodes(item.id)
                podcastLoading = false
            }
        }

        fun refreshPodcast(item: BaseItemDto) {
            podcastRefreshing = true
            scope.launch {
                podcastEpisodes = viewModel.loadPodcastEpisodes(item.id)
                podcastRefreshing = false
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
                "Series" -> openPodcast(item)
                "Episode" -> {
                    if (item.hasVideo) viewModel.showPicture(true)
                    viewModel.playEpisodes(listOf(item), 0)
                    showPlayer = true
                }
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

        // Overlay height (mini player + nav bar) plus a small margin: what
        // every scrolling screen reserves at its bottom, and where the
        // snackbar sits.
        val bottomInsetDp = with(LocalDensity.current) { bottomBarHeightPx.toDp() } + 16.dp
        androidx.compose.runtime.CompositionLocalProvider(LocalBottomInset provides bottomInsetDp) {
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
                            viewModel.playTrackList(albumTracks, index, s.item.id.takeIf { s.item.type == "Playlist" }, s.item.name.takeIf { s.item.type == "Playlist" })
                            showPlayer = true
                        },
                        onPlayAll = {
                            if (albumTracks.isNotEmpty()) {
                                viewModel.playTrackList(albumTracks, 0, s.item.id.takeIf { s.item.type == "Playlist" }, s.item.name.takeIf { s.item.type == "Playlist" })
                                showPlayer = true
                            }
                        },
                        onPlayShuffled = {
                            if (albumTracks.isNotEmpty()) {
                                viewModel.playTrackList(albumTracks.shuffled(), 0, s.item.id.takeIf { s.item.type == "Playlist" }, s.item.name.takeIf { s.item.type == "Playlist" })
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
                        isFavorite = { favoriteIds.contains(it.id) },
                        isAlbumFavorite = favoriteIds.contains(s.item.id),
                        onToggleFavorite = { viewModel.toggleFavorite(s.item) },
                        downloadStatus = { viewModel.downloadStatus(it) },
                        downloadedTrackIds = downloadedTrackIds,
                        downloadingTrackIds = downloadingTrackIds,
                        onRemoveDownloads = { viewModel.removeDownloads(albumTracks.map { t -> t.id }.filter { id -> id in downloadedTrackIds }) },
                        onTrackAction = { track, index, action -> handleTrackAction(track, albumTracks, index, action) },
                        isPlaylist = s.item.type == "Playlist",
                        onDeletePlaylist = { deleteCurrentPlaylist() },
                        listState = albumScrollStates.getOrPut(s.item.id) { androidx.compose.foundation.lazy.LazyListState() },
                        isCurrentTrack = { playerCurrentTrack?.id == it.id },
                        isPlaying = if (isCastConnected) isCastPlaying else nowPlaying.isPlaying,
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
                    is Screen.OfflineMode -> {
                        OfflineModeScreen(
                        downloads = downloads,
                        onBack = { screenStack = screenStack.dropLast(1) },
                        onOpenAlbum = { screenStack = screenStack + Screen.OfflineAlbumDetail(it) },
                        onOpenArtist = { screenStack = screenStack + Screen.OfflineArtistDetail(it) },
                        // In the grid's own order (albums by name, each album's
                        // tracks in track order), not by download date.
                        onPlayAll = {
                            viewModel.playDownloadedTracks(groupDownloadsByAlbum(downloads).flatMap { it.tracks })
                            showPlayer = true
                        },
                        onPlayShuffled = {
                            viewModel.playDownloadedTracks(groupDownloadsByAlbum(downloads).flatMap { it.tracks }, shuffled = true)
                            showPlayer = true
                        },
                        selectedTab = offlineTab,
                        onTabSelected = { offlineTab = it },
                        albumsGridState = offlineAlbumsGrid,
                        artistsGridState = offlineArtistsGrid,
                    )
                    }
                    is Screen.OfflineAlbumDetail -> OfflineAlbumScreen(
                        album = s.album,
                        onBack = { screenStack = screenStack.dropLast(1) },
                        onPlay = {
                            viewModel.playDownloadedTracks(s.album.tracks, startItemId = it.itemId)
                            showPlayer = true
                        },
                        onPlayAll = {
                            viewModel.playDownloadedTracks(s.album.tracks)
                            showPlayer = true
                        },
                        onPlayShuffled = {
                            viewModel.playDownloadedTracks(s.album.tracks, shuffled = true)
                            showPlayer = true
                        },
                        onRemoveDownloads = {
                            viewModel.removeDownloads(s.album.tracks.map { t -> t.itemId })
                            screenStack = screenStack.dropLast(1)
                        },
                    )
                    is Screen.OfflineArtistDetail -> {
                    // Live group: albums removed from inside it disappear from the list.
                    val liveArtist = groupDownloadsByArtist(downloads).firstOrNull { it.name == s.artist.name }
                    if (liveArtist == null) {
                        LaunchedEffect(Unit) { screenStack = screenStack.dropLast(1) }
                    } else OfflineArtistScreen(
                        artist = liveArtist,
                        gridState = offlineArtistDetailStates.getOrPut(s.artist.name) { androidx.compose.foundation.lazy.grid.LazyGridState() },
                        onBack = { screenStack = screenStack.dropLast(1) },
                        onOpenAlbum = { screenStack = screenStack + Screen.OfflineAlbumDetail(it) },
                        onPlayTrack = {
                            viewModel.playDownloadedTracks(liveArtist.looseTracks, startItemId = it.itemId)
                            showPlayer = true
                        },
                        // No explicit pop: once nothing is left, the check above
                        // closes this screen (a second pop went back to Definições).
                        onRemoveDownloads = {
                            viewModel.removeDownloads((liveArtist.albums.flatMap { a -> a.tracks } + liveArtist.looseTracks).map { t -> t.itemId })
                        },
                        onPlayAll = {
                            viewModel.playDownloadedTracks(liveArtist.albums.flatMap { a -> a.tracks } + liveArtist.looseTracks)
                            showPlayer = true
                        },
                        onPlayShuffled = {
                            viewModel.playDownloadedTracks(liveArtist.albums.flatMap { a -> a.tracks } + liveArtist.looseTracks, shuffled = true)
                            showPlayer = true
                        },
                    )
                    }
                    is Screen.PodcastDetail -> PodcastScreen(
                        name = s.item.name ?: "",
                        headerImageUrl = app.repository.imageUrl(s.item.id, s.item.imageTags["Primary"]),
                        episodes = podcastEpisodes,
                        isLoading = podcastLoading,
                        imageUrl = { viewModel.imageUrl(it) },
                        onPlayEpisode = { index ->
                            // A video episode starts with its picture in the player.
                            if (podcastEpisodes.getOrNull(index)?.hasVideo == true) viewModel.showPicture(true)
                            viewModel.playEpisodes(podcastEpisodes, index, newerNext = true)
                            showPlayer = true
                        },
                        onPlayAll = {
                            viewModel.playEpisodes(podcastEpisodes, 0)
                            showPlayer = true
                        },
                        onClose = { screenStack = screenStack.dropLast(1) },
                        isRefreshing = podcastRefreshing,
                        onRefresh = { refreshPodcast(s.item) },
                        listState = podcastListStates.getOrPut(s.item.id) { androidx.compose.foundation.lazy.LazyListState() },
                    )
                    is Screen.ArtistDetail -> ArtistScreen(
                        name = s.item.name ?: "",
                        headerImageUrl = app.repository.imageUrl(s.item.id, s.item.imageTags["Primary"]),
                        albums = artistAlbums,
                        isLoading = artistLoading,
                        imageUrl = { viewModel.imageUrl(it) },
                        onOpenAlbum = { openAlbum(it) },
                        isFavorite = favoriteIds.contains(s.item.id),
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
                        onClose = { screenStack = screenStack.dropLast(1) },
                        downloadedCount = artistDownloads(s.item, downloads).size,
                        downloadedAlbumIds = downloadedSets.albumIds,
                        onRemoveDownloads = { viewModel.removeDownloads(artistDownloads(s.item, downloads).map { r -> r.itemId }) },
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
                            isFavorite = { favoriteIds.contains(it.id) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onOpenLibraryTab = { requestedTab ->
                                libraryTab = requestedTab
                                libraryLetter = null
                                tab = AppTab.LIBRARY
                            },
                            onRefresh = { viewModel.loadHome(isRefresh = true) },
                            username = session?.username ?: "",
                            showRecentAlbums = settings.recentAlbumsEnabled,
                            rediscover = rediscoverCards,
                            onPlayRediscover = {
                                viewModel.playRediscoverItem(it)
                                showPlayer = true
                            },
                            onRefreshRediscover = { viewModel.loadRediscover() },
                        )
                        AppTab.SEARCH -> SearchScreen(
                            ui = searchUi,
                            imageUrl = { viewModel.imageUrl(it) },
                            onSearch = { term -> viewModel.search(term) },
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
                            onOpenPodcast = { openPodcast(it) },
                            showPodcasts = settings.podcastLibraryIds.isNotEmpty(),
                            onPlayFavorite = { openOrPlay(it) },
                            selectedTab = libraryTab,
                            onTabSelected = { libraryTab = it; libraryLetter = null },
                            bottomInset = with(LocalDensity.current) { bottomBarHeightPx.toDp() },
                            selectedLetter = libraryLetter,
                            onLetterSelected = { libraryLetter = it },
                            gridState = libraryGridStates.getOrPut(libraryTab) { androidx.compose.foundation.lazy.grid.LazyGridState() },
                            onRefresh = { viewModel.refreshLibrary() },
                            downloaded = downloadedSets,
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            server = session,
                            settings = settings,
                            onSetQuality = { viewModel.setPlaybackQuality(it) },
                            onSetWifiOnly = { viewModel.setDownloadOnWifiOnly(it) },
                            downloads = downloads,
                            onManageDownloads = { screenStack = screenStack + Screen.DownloadsManagement },
                            onOpenOfflineMode = { screenStack = screenStack + Screen.OfflineMode },
                            onSetLrclibEnabled = { viewModel.setLrclibEnabled(it) },
                            onSetThemeMode = { viewModel.setThemeMode(it) },
                            onSetHomeShelfMode = { viewModel.setHomeShelfMode(it) },
                            onSetRecentAlbumsEnabled = { viewModel.setRecentAlbumsEnabled(it) },
                            onSetRediscoverEnabled = { viewModel.setRediscoverEnabled(it) },
                            onSetRediscoverReason = { reason, on -> viewModel.setRediscoverReason(reason, on) },
                            podcastLibraries = podcastLibraries,
                            onSetPodcastLibrary = { id, on -> viewModel.setPodcastLibrary(id, on) },
                            musicLibraries = musicLibraries,
                            scanningLibraries = scanningLibraries,
                            onRefreshMusicLibrary = { viewModel.refreshMusicLibrary(it) },
                            onSetAccentColor = { viewModel.setAccentColor(it) },
                            onSetLanguage = { viewModel.setLanguage(it) },
                            onSetArtworkCacheMb = { viewModel.setArtworkCacheMb(it) },
                            onSetLoggingEnabled = { viewModel.setLoggingEnabled(it) },
                            onSignOut = { viewModel.logout() },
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
                    .onSizeChanged { bottomBarHeightPx = it.height }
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
                val miniPlayerArtworkUrl = playerCurrentTrack?.let { viewModel.imageUrl(it) }?.takeIf { it.isNotEmpty() } ?: nowPlaying.artworkUrl
                MiniPlayerBar(
                    nowPlaying = nowPlaying,
                    onTogglePlay = { if (isCastConnected) viewModel.castTogglePlayPause() else viewModel.togglePlayPause() },
                    onSkipNext = { if (isCastConnected) viewModel.castNext() else viewModel.skipNext() },
                    onClick = { showPlayer = true },
                    onDismiss = { viewModel.leaveVideo(); viewModel.stopPlayback() },
                    videoActive = !isCastConnected && !showPlayer && !showVideo && pictureVisible &&
                        playerCurrentTrack?.let { it.isEpisode && it.hasVideo } == true,
                    videoSize = videoSize,
                    onAttachVideoSurface = { view, previous -> viewModel.attachVideoSurface(view, previous) },
                    isCastConnected = isCastConnected,
                    isCastPlaying = isCastPlaying,
                    displayTitle = playerCurrentTrack?.name ?: nowPlaying.title,
                    displayArtist = playerCurrentTrack?.displayArtist?.takeIf { it.isNotBlank() } ?: nowPlaying.artist,
                    displayArtworkUrl = miniPlayerArtworkUrl,
                    onPoll = { viewModel.pollPosition() },
                    pollEnabled = !showPlayer,
                )
                BottomNavBar(selected = tab, onSelect = { if (it != tab) searchUi.reset(); tab = it; screenStack = emptyList() })
            }
            // A pill that is only as wide as its text and centred, instead of
            // the stock snackbar that stretches across the screen.
            androidx.compose.material3.SnackbarHost(
                snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = bottomInsetDp),
                snackbar = { data ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            modifier = Modifier.padding(horizontal = 24.dp),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            shadowElevation = 6.dp,
                        ) {
                            Text(
                                data.visuals.message,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                },
            )
        }
        }

        // A plain `if` (not AnimatedVisibility) so that closing the player always
        // fully discards its composition - guaranteeing the drag-to-dismiss
        // offset resets to 0 the next time it's reopened. PlayerScreen owns its
        // own open/close animation now instead of sharing it with a second,
        // competing animation system.
        if (showPlayer) {
            PlayerScreen(
                nowPlaying = nowPlaying,
                lyricsState = lyricsState,
                isFavorite = playerCurrentTrack?.let { favoriteIds.contains(it.id) } ?: false,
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
                isEpisode = playerCurrentTrack?.isEpisode == true,
                // On Cast the speaker plays the sound only: no picture, no video button.
                hasVideo = !isCastConnected && playerCurrentTrack?.let { it.isEpisode && it.hasVideo } == true,
                videoActive = !isCastConnected && pictureVisible && playerCurrentTrack?.let { it.isEpisode && it.hasVideo } == true,
                videoSize = videoSize,
                onToggleVideo = { viewModel.showPicture(!pictureVisible) },
                onAttachVideoSurface = { view, previous -> viewModel.attachVideoSurface(view, previous) },
                onOpenFullscreen = { showVideo = true },
                playbackSpeed = settings.podcastSpeed,
                onCycleSpeed = { viewModel.cyclePodcastSpeed() },
                onOpenPodcast = {
                    val current = playerCurrentTrack
                    val seriesId = current?.seriesId
                    if (seriesId != null) {
                        showPlayer = false
                        openPodcast(BaseItemDto(id = seriesId, name = current.seriesName, type = "Series"))
                    }
                },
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
                onOpenPlaylist = {
                    val playlistId = nowPlaying.sourcePlaylistId
                    if (playlistId != null) {
                        showPlayer = false
                        openAlbum(BaseItemDto(id = playlistId, name = nowPlaying.sourcePlaylistName, type = "Playlist"))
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
                playlists = playlistDialogOptions,
                onLoadPlaylists = { scope.launch { playlistDialogOptions = app.repository.getPlaylists() } },
                onAddToPlaylist = { playlistId ->
                    val current = playerCurrentTrack
                    if (current != null) scope.launch { app.repository.addToPlaylist(playlistId, current.id) }
                },
                onCreatePlaylist = { name ->
                    val current = playerCurrentTrack
                    if (current != null) {
                        scope.launch {
                            app.repository.createPlaylistWithTrack(name, current.id)
                            viewModel.reloadLibrary()
                        }
                    }
                },
                onShowInfo = {
                    val current = playerCurrentTrack
                    if (current != null) handleTrackAction(current, listOf(current), 0, TrackAction.INFO)
                },
            )
        }

        if (showVideo && !isCastConnected) {
            VideoScreen(
                nowPlaying = nowPlaying,
                videoSize = videoSize,
                onAttachSurface = { view, previous -> viewModel.attachVideoSurface(view, previous) },
                onTogglePlay = { viewModel.togglePlayPause() },
                onNext = { viewModel.skipNext() },
                onPrevious = { viewModel.skipPrevious() },
                onSeek = { viewModel.seekTo(it) },
                onPoll = { viewModel.pollPosition() },
                speed = settings.podcastSpeed,
                onCycleSpeed = { viewModel.cyclePodcastSpeed() },
                onClose = { showVideo = false },
                onAudioOnly = {
                    showVideo = false
                    viewModel.showPicture(false)
                },
            )
        }

        if (infoDialogTrack != null) {
            SongInfoDialog(
                trackName = infoDialogTrack?.name ?: "",
                details = infoDialogDetails,
                isLoading = infoDialogLoading,
                onDismiss = { infoDialogTrack = null },
                playerDurationMs = nowPlaying.durationMs.takeIf { infoDialogTrack?.id == nowPlaying.itemId },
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
