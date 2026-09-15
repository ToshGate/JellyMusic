package com.jellyfinmusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jellyfinmusic.player.R
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.ui.LibraryUiState
import com.jellyfinmusic.player.ui.components.LibraryCard
import com.jellyfinmusic.player.ui.theme.AccentGreen
import kotlinx.coroutines.launch

enum class LibraryTab { ALBUMS, ARTISTS, PLAYLISTS, FAVORITES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    imageUrl: (BaseItemDto) -> String,
    onOpenAlbum: (BaseItemDto) -> Unit,
    onOpenArtist: (BaseItemDto) -> Unit,
    onPlayFavorite: (BaseItemDto) -> Unit = {},
    onPlayAllFavorites: () -> Unit = {},
    onPlayFavoritesShuffled: () -> Unit = {},
    onPlayAllAlbums: () -> Unit = {},
    onPlayAlbumsShuffled: () -> Unit = {},
    // Hoisted rather than remembered internally: this composable is fully
    // disposed and recreated when the user opens an artist/album and comes
    // back (it's a different branch of the root's navigation `when`), so any
    // state kept with a plain `remember` here would reset to ALBUMS every
    // time instead of returning to the tab the user was actually on.
    selectedTab: LibraryTab = LibraryTab.ALBUMS,
    onTabSelected: (LibraryTab) -> Unit = {},
    gridState: LazyGridState = rememberLazyGridState(),
    onRefresh: () -> Unit = {},
) {
    val tab = selectedTab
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
                modifier = Modifier.padding(20.dp),
            )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LibraryTab.entries.forEach { t ->
                val label = stringResource(
                    when (t) {
                        LibraryTab.ALBUMS -> R.string.library_tab_albums
                        LibraryTab.ARTISTS -> R.string.library_tab_artists
                        LibraryTab.PLAYLISTS -> R.string.library_tab_playlists
                        LibraryTab.FAVORITES -> R.string.library_tab_favorites
                    },
                )
                FilterChip(
                    selected = tab == t,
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
                    label = {
                        Text(
                            label,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentGreen,
                        selectedLabelColor = Color.Black,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(8.dp))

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

        val items = when (tab) {
            LibraryTab.ALBUMS -> state.albums
            LibraryTab.ARTISTS -> state.artists
            LibraryTab.PLAYLISTS -> state.playlists
            LibraryTab.FAVORITES -> state.favorites
        }

        if ((tab == LibraryTab.FAVORITES || tab == LibraryTab.ALBUMS) && items.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = if (tab == LibraryTab.FAVORITES) onPlayAllFavorites else onPlayAllAlbums,
                    modifier = Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(AccentGreen),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.action_play_all), tint = Color.Black)
                }
                OutlinedIconButton(
                    onClick = if (tab == LibraryTab.FAVORITES) onPlayFavoritesShuffled else onPlayAlbumsShuffled,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = stringResource(R.string.action_shuffle))
                }
                Text(
                    if (tab == LibraryTab.FAVORITES) {
                        stringResource(R.string.library_favorites_count, items.size)
                    } else {
                        stringResource(R.string.library_albums_count, items.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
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

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(items, key = { it.id }) { item ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LibraryCard(
                        title = item.name ?: "",
                        subtitle = if (tab == LibraryTab.ALBUMS || tab == LibraryTab.FAVORITES) item.displayArtist.ifEmpty { null } else null,
                        imageUrl = imageUrl(item),
                        circular = tab == LibraryTab.ARTISTS,
                        onClick = {
                            when {
                                tab == LibraryTab.ARTISTS -> onOpenArtist(item)
                                tab == LibraryTab.FAVORITES && item.type == "Audio" -> onPlayFavorite(item)
                                else -> onOpenAlbum(item)
                            }
                        },
                    )
                }
            }
        }
    }
    }
}
