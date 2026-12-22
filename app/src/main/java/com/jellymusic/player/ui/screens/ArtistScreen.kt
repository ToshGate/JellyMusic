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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jellymusic.player.network.model.BaseItemDto
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.components.HeaderArt
import com.jellymusic.player.ui.components.LibraryCard
import com.jellymusic.player.ui.components.PlayPill
import com.jellymusic.player.ui.components.RoundAction
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent
import com.jellymusic.player.ui.theme.FavoriteRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistScreen(
    name: String,
    headerImageUrl: String,
    albums: List<BaseItemDto>,
    isLoading: Boolean,
    imageUrl: (BaseItemDto) -> String,
    onOpenAlbum: (BaseItemDto) -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onPlaySequential: () -> Unit = {},
    onPlayRandom: () -> Unit = {},
    onDownloadArtist: () -> Unit = {},
    /** True when this artist has an album/single that wasn't there the last
     * time this page was opened - badges the download button so it's
     * obvious there's something new to grab. */
    hasNewReleases: Boolean = false,
    // Hoisted by the caller (keyed per artist) rather than remembered here:
    // this composable is fully disposed and recreated when the user opens an
    // album from this list and comes back, so a plain `rememberLazyGridState()`
    // would always reset to the top instead of restoring where they were.
    gridState: LazyGridState = rememberLazyGridState(),
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onClose: () -> Unit = {},
    // Downloaded music of this artist: how many tracks, which albums, and removal.
    downloadedCount: Int = 0,
    downloadedAlbumIds: Set<String> = emptySet(),
    onRemoveDownloads: () -> Unit = {},
) {
    var showRemoveConfirm by remember { mutableStateOf(false) }
    if (showRemoveConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text("Remover transferências?") },
            text = { Text("As $downloadedCount músicas transferidas de $name vão ser apagadas deste telemóvel. Continuam no servidor.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showRemoveConfirm = false; onRemoveDownloads() }) {
                    Text("Remover", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { showRemoveConfirm = false }) { Text("Cancelar") } },
        )
    }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = LocalBottomInset.current),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(onClick = onClose, modifier = Modifier.offset(x = (-12).dp)) {
                        Icon(Ti.ArrowLeft, contentDescription = "Voltar")
                    }
                    if (downloadedCount > 0) {
                        var menuExpanded by remember { mutableStateOf(false) }
                        Box(Modifier.offset(x = 12.dp)) {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Ti.DotsVertical, contentDescription = "Mais opções")
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("Remover transferências") },
                                    onClick = { menuExpanded = false; showRemoveConfirm = true },
                                )
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    HeaderArt(
                        title = name,
                        imageUrl = headerImageUrl,
                        shape = CircleShape,
                        size = 112.dp,
                        letterSize = 44.sp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            name,
                            style = MaterialTheme.typography.headlineMedium,
                            fontSize = 28.sp,
                            lineHeight = 33.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        if (!isLoading && albums.isNotEmpty()) {
                            Text(
                                "${albums.size} álbuns e singles",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (downloadedCount > 0) {
                            Text(
                                if (downloadedCount == 1) "1 música transferida" else "$downloadedCount músicas transferidas",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentGreen,
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayPill(onClick = onPlaySequential, enabled = albums.isNotEmpty())
                    RoundAction(Ti.Shuffle, "Reproduzir aleatoriamente", onPlayRandom, enabled = albums.isNotEmpty())
                    RoundAction(
                        if (isFavorite) Ti.HeartFilled else Ti.Heart,
                        if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                        onToggleFavorite,
                        tint = if (isFavorite) FavoriteRed else MaterialTheme.colorScheme.onSurface,
                    )
                    // Badged when new albums/singles have appeared since the
                    // last time this page was viewed.
                    BadgedBox(badge = { if (hasNewReleases) Badge(containerColor = AccentGreen) }) {
                        RoundAction(
                            if (downloadedCount > 0) Ti.CloudCheck else Ti.CloudDownload,
                            "Transferir tudo deste artista",
                            onDownloadArtist,
                            enabled = albums.isNotEmpty(),
                            tint = if (downloadedCount > 0) AccentGreen else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (albums.isNotEmpty() && !isLoading) {
                    Text(
                        "Álbuns e singles",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }

        if (isLoading) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (albums.isEmpty()) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Sem álbuns encontrados para este artista.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(albums, key = { it.id }) { album ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LibraryCard(
                        title = album.name ?: "",
                        subtitle = album.productionYear?.toString(),
                        imageUrl = imageUrl(album),
                        downloaded = album.id in downloadedAlbumIds,
                        onClick = { onOpenAlbum(album) },
                    )
                }
            }
        }
    }
    }
}
