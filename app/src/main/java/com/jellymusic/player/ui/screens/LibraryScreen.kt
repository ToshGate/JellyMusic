package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import com.jellymusic.player.ui.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jellymusic.player.R
import com.jellymusic.player.data.AlphabeticalOrder
import com.jellymusic.player.ui.components.AlphabetIndex
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.ui.LibraryUiState
import com.jellymusic.player.ui.components.LibraryCard
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent
import kotlinx.coroutines.launch

enum class LibraryTab { ARTISTS, ALBUMS, PLAYLISTS, FAVORITES, PODCASTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    imageUrl: (BaseItemDto) -> String,
    onOpenAlbum: (BaseItemDto) -> Unit,
    onOpenArtist: (BaseItemDto) -> Unit,
    onOpenPodcast: (BaseItemDto) -> Unit = {},
    // The Podcasts pill only exists when a library was chosen in the settings.
    showPodcasts: Boolean = false,
    onPlayFavorite: (BaseItemDto) -> Unit = {},
    // Hoisted rather than remembered internally: this composable is fully
    // disposed and recreated when the user opens an artist/album and comes
    // back (it's a different branch of the root's navigation `when`), so any
    // state kept with a plain `remember` here would reset to ALBUMS every
    // time instead of returning to the tab the user was actually on.
    selectedTab: LibraryTab = LibraryTab.ARTISTS,
    onTabSelected: (LibraryTab) -> Unit = {},
    // Hoisted for the same reason as selectedTab: the filter should still be
    // on after opening an album and coming back. Null = show everything.
    selectedLetter: Char? = null,
    onLetterSelected: (Char?) -> Unit = {},
    gridState: LazyGridState = rememberLazyGridState(),
    onRefresh: () -> Unit = {},
    downloaded: com.jellymusic.player.ui.DownloadedSets = com.jellymusic.player.ui.DownloadedSets.Empty,
    // Height of whatever the root draws over the bottom of the screen (mini
    // player + nav bar), so the A-Z strip ends above it instead of running
    // underneath, where its last letters were hidden.
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val tab = if (selectedTab == LibraryTab.PODCASTS && !showPodcasts) LibraryTab.ARTISTS else selectedTab
    val tabs = LibraryTab.entries.filter { it != LibraryTab.PODCASTS || showPodcasts }
    val scope = rememberCoroutineScope()

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Text(
                stringResource(R.string.library_title),
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 26.sp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp),
            )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEach { t ->
                val label = stringResource(
                    when (t) {
                        LibraryTab.PODCASTS -> R.string.library_tab_podcasts
                        LibraryTab.ALBUMS -> R.string.library_tab_albums
                        LibraryTab.ARTISTS -> R.string.library_tab_artists
                        LibraryTab.PLAYLISTS -> R.string.library_tab_playlists
                        LibraryTab.FAVORITES -> R.string.library_tab_favorites
                    },
                )
                // Pill: accent fill when selected, white with a hairline when not.
                val selectedPill = tab == t
                Surface(
                    onClick = {
                        if (tab == t) {
                            // Already on this tab - tapping it again scrolls
                            // the list back to the top instead of doing
                            // nothing, matching the common "tap the active
                            // tab" convention.
                            scope.launch { gridState.animateScrollToItem(0) }
                        } else {
                            onTabSelected(t)
                        }
                    },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                    color = if (selectedPill) AccentGreen else MaterialTheme.colorScheme.surface,
                    border = if (selectedPill) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.weight(1f).height(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                            fontSize = if (tabs.size > 4) 12.sp else 14.sp,
                            fontWeight = if (selectedPill) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (selectedPill) OnAccent else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        if (state.error != null) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.library_load_error, state.error),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            return@Column
        }

        val rawItems = when (tab) {
            LibraryTab.ALBUMS -> state.albums
            LibraryTab.ARTISTS -> state.artists
            LibraryTab.PLAYLISTS -> state.playlists
            LibraryTab.FAVORITES -> state.favorites
            LibraryTab.PODCASTS -> state.podcasts
        }
        // Every tab is shown A-Z with one shared order (see AlphabeticalOrder).
        // The index to the right filters by first letter: tap a letter to show
        // only those items, tap it again (or another letter) to change.
        val allItems = remember(rawItems) { AlphabeticalOrder.sort(rawItems) { it.name } }
        val availableLetters = remember(allItems) { allItems.map { AlphabeticalOrder.letterOf(it.name) }.toSet() }
        // A selection that no longer matches anything (e.g. after a refresh) is ignored.
        val activeLetter = selectedLetter?.takeIf { it in availableLetters }
        val items = remember(allItems, activeLetter) {
            if (activeLetter == null) allItems else allItems.filter { AlphabeticalOrder.letterOf(it.name) == activeLetter }
        }
        // Back to the top when the filter changes - but not on first
        // composition or tab switch, which would throw away the scroll
        // position restored after coming back from an album.
        var previousLetter by remember(tab) { mutableStateOf(activeLetter) }
        LaunchedEffect(tab, activeLetter) {
            if (previousLetter != activeLetter) {
                previousLetter = activeLetter
                gridState.scrollToItem(0)
            }
        }

        // Total count under the tabs (not filtered by the A-Z letter). No play /
        // shuffle buttons here (Albuns: see CHANGELOG 1.29.6; Favoritos: 1.30.0).
        if (items.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tab == LibraryTab.FAVORITES) {
                    Icon(
                        Ti.HeartFilled,
                        contentDescription = null,
                        tint = com.jellymusic.player.ui.theme.FavoriteRed,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    when (tab) {
                        LibraryTab.ARTISTS -> stringResource(R.string.library_artists_count, allItems.size)
                        LibraryTab.ALBUMS -> stringResource(R.string.library_albums_count, allItems.size)
                        LibraryTab.PLAYLISTS -> stringResource(R.string.library_playlists_count, allItems.size)
                        LibraryTab.FAVORITES -> stringResource(R.string.library_favorites_count, allItems.size)
                        LibraryTab.PODCASTS -> stringResource(R.string.library_podcasts_count, allItems.size)
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (tab == LibraryTab.FAVORITES) stringResource(R.string.library_empty_favorites) else stringResource(R.string.library_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }

        Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            // Lists are bigger cards, two per row; everything else three.
            columns = GridCells.Fixed(if (tab == LibraryTab.PLAYLISTS) 2 else 3),
            // Extra end padding keeps the last column clear of the A-Z strip.
            contentPadding = PaddingValues(start = 20.dp, end = 40.dp, top = 8.dp, bottom = LocalBottomInset.current),
            horizontalArrangement = Arrangement.spacedBy(if (tab == LibraryTab.PLAYLISTS) 14.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (tab == LibraryTab.PLAYLISTS) 20.dp else 18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(items, key = { it.id }) { item ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val isPlaylist = tab == LibraryTab.PLAYLISTS
                    LibraryCard(
                        title = item.name ?: "",
                        subtitle = when (tab) {
                            LibraryTab.ALBUMS, LibraryTab.FAVORITES -> item.displayArtist.ifEmpty { null }
                            LibraryTab.PODCASTS -> item.episodeCount.takeIf { it > 0 }
                                ?.let { stringResource(R.string.podcast_episodes_count, it) }
                            else -> null
                        },
                        imageUrl = imageUrl(item),
                        circular = tab == LibraryTab.ARTISTS || tab == LibraryTab.PODCASTS,
                        fillWidth = true,
                        centerText = tab == LibraryTab.ARTISTS || tab == LibraryTab.PODCASTS,
                        titleLines = if (tab == LibraryTab.ALBUMS || tab == LibraryTab.FAVORITES) 2 else 1,
                        titleSize = if (isPlaylist) 14.sp else 13.sp,
                        subtitleSize = 11.sp,
                        letterSize = if (isPlaylist) 48.sp else 34.sp,
                        downloaded = when {
                            tab == LibraryTab.ARTISTS -> downloaded.hasArtist(item.id, item.name)
                            tab == LibraryTab.ALBUMS || (tab == LibraryTab.FAVORITES && item.type == "MusicAlbum") -> downloaded.hasAlbum(item.id)
                            else -> false
                        },
                        onClick = {
                            when {
                                tab == LibraryTab.ARTISTS -> onOpenArtist(item)
                                tab == LibraryTab.PODCASTS -> onOpenPodcast(item)
                                tab == LibraryTab.FAVORITES && item.type == "Audio" -> onPlayFavorite(item)
                                else -> onOpenAlbum(item)
                            }
                        },
                    )
                }
            }
        }
        AlphabetIndex(
            letters = AlphabeticalOrder.LETTERS,
            available = availableLetters,
            selected = activeLetter,
            onLetterTap = { letter -> onLetterSelected(if (letter == activeLetter) null else letter) },
            modifier = Modifier.align(Alignment.CenterEnd).padding(top = 8.dp, bottom = bottomInset),
        )
        }
    }
    }
}
