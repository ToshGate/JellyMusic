package com.jellyfinmusic.player.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jellyfinmusic.player.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jellyfinmusic.player.data.HomeShelfMode
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.ui.HomeUiState
import com.jellyfinmusic.player.ui.components.LibraryCard
import com.jellyfinmusic.player.ui.components.LibraryTile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    imageUrl: (BaseItemDto) -> String,
    onOpenAlbum: (BaseItemDto) -> Unit,
    onOpenArtist: (BaseItemDto) -> Unit,
    onPlayRecentTrack: (BaseItemDto) -> Unit,
    onOpenFavorite: (BaseItemDto) -> Unit,
    isFavorite: (BaseItemDto) -> Boolean,
    onToggleFavorite: (BaseItemDto) -> Unit,
    onOpenLibraryTab: (LibraryTab) -> Unit = {},
    onRefresh: () -> Unit = {},
    username: String = "",
) {
    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (state.error != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.home_load_error, state.error ?: ""), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        return
    }

    // Pulling down both refreshes the recently-played/albums/playlists
    // shelves and reshuffles the random artists shelf (see loadHome in the
    // ViewModel, which re-queries artists with SortBy=Random every time).
    Column(Modifier.fillMaxSize()) {
        Text(
            if (username.isNotBlank()) stringResource(R.string.home_welcome_named, username.trim().substringBefore(' ')) else stringResource(R.string.home_welcome),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(20.dp),
        )
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumnHome(state, imageUrl, onOpenAlbum, onOpenArtist, onPlayRecentTrack, onOpenFavorite, isFavorite, onToggleFavorite, onOpenLibraryTab)
        }
    }
}

@Composable
private fun LazyColumnHome(
    state: HomeUiState,
    imageUrl: (BaseItemDto) -> String,
    onOpenAlbum: (BaseItemDto) -> Unit,
    onOpenArtist: (BaseItemDto) -> Unit,
    onPlayRecentTrack: (BaseItemDto) -> Unit,
    onOpenFavorite: (BaseItemDto) -> Unit,
    isFavorite: (BaseItemDto) -> Boolean,
    onToggleFavorite: (BaseItemDto) -> Unit,
    onOpenLibraryTab: (LibraryTab) -> Unit,
) {
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp),
    ) {
        if (state.recentlyPlayed.isNotEmpty()) {
            item {
                // 2-column grid of small horizontal tiles, mirroring the reference screenshot.
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    userScrollEnabled = false,
                ) {
                    items(state.recentlyPlayed.take(8), key = { it.id }) { track ->
                        LibraryTile(
                            title = track.name ?: "",
                            imageUrl = imageUrl(track),
                            modifier = Modifier.height(56.dp),
                            onClick = { onPlayRecentTrack(track) },
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }

        if (state.recentAlbums.isNotEmpty()) {
            item { ShelfHeader(stringResource(R.string.home_recent_albums)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.recentAlbums, key = { it.id }) { album ->
                        LibraryCard(
                            title = album.name ?: "",
                            subtitle = album.displayArtist,
                            imageUrl = imageUrl(album),
                            isFavorite = isFavorite(album),
                            onToggleFavorite = { onToggleFavorite(album) },
                            onClick = { onOpenAlbum(album) },
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }

        if (state.artists.isNotEmpty()) {
            item {
                val shelfTitle = when (state.homeShelfMode) {
                    HomeShelfMode.ARTISTS -> stringResource(R.string.home_artists)
                    HomeShelfMode.CONTINUE_LISTENING -> stringResource(R.string.home_continue_listening)
                    HomeShelfMode.RECENTLY_PLAYED -> stringResource(R.string.home_recently_played)
                    HomeShelfMode.RECENTLY_PLAYED_ALBUMS -> stringResource(R.string.home_recently_played_albums)
                }
                ShelfHeader(
                    shelfTitle,
                    onClick = if (state.homeShelfMode == HomeShelfMode.ARTISTS) {
                        { onOpenLibraryTab(LibraryTab.ARTISTS) }
                    } else {
                        null
                    },
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.artists, key = { it.id }) { item ->
                        when (state.homeShelfMode) {
                            HomeShelfMode.ARTISTS -> LibraryCard(
                                title = item.name ?: "",
                                subtitle = null,
                                imageUrl = imageUrl(item),
                                circular = true,
                                onClick = { onOpenArtist(item) },
                            )
                            HomeShelfMode.RECENTLY_PLAYED_ALBUMS -> LibraryCard(
                                title = item.name ?: "",
                                subtitle = item.displayArtist.ifEmpty { null },
                                imageUrl = imageUrl(item),
                                onClick = { onOpenAlbum(item) },
                            )
                            else -> LibraryCard(
                                title = item.name ?: "",
                                subtitle = item.displayArtist.ifEmpty { null },
                                imageUrl = imageUrl(item),
                                onClick = { onPlayRecentTrack(item) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }

        // Server-side favorites only: this section is entirely absent when
        // the account has no favorited tracks/albums on this Jellyfin server.
        if (state.favorites.isNotEmpty()) {
            item { ShelfHeader(stringResource(R.string.library_tab_favorites), onClick = { onOpenLibraryTab(LibraryTab.FAVORITES) }) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.favorites, key = { it.id }) { fav ->
                        LibraryCard(
                            title = fav.name ?: "",
                            subtitle = fav.displayArtist.ifEmpty { null },
                            imageUrl = imageUrl(fav),
                            isFavorite = isFavorite(fav),
                            onToggleFavorite = { onToggleFavorite(fav) },
                            onClick = { onOpenFavorite(fav) },
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }

        if (state.playlists.isNotEmpty()) {
            item { ShelfHeader(stringResource(R.string.home_playlists), onClick = { onOpenLibraryTab(LibraryTab.PLAYLISTS) }) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.playlists, key = { it.id }) { playlist ->
                        LibraryCard(
                            title = playlist.name ?: "",
                            subtitle = stringResource(R.string.label_playlist),
                            imageUrl = imageUrl(playlist),
                            onClick = { onOpenAlbum(playlist) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfHeader(title: String, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
