package com.jellyfinmusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Badge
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.ui.components.LibraryCard
import com.jellyfinmusic.player.ui.theme.AccentGreen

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
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(140.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF333333)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (headerImageUrl.isNotEmpty()) {
                        AsyncImage(
                            model = headerImageUrl,
                            contentDescription = name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Default.Person, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(56.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                if (!isLoading) {
                    Text(
                        if (albums.isEmpty()) "" else "${albums.size} álbuns e singles",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    // 1. Reprodução: every album's tracks, sequentially.
                    IconButton(
                        onClick = onPlaySequential,
                        enabled = albums.isNotEmpty(),
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(AccentGreen),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Reproduzir tudo", tint = Color.Black)
                    }
                    // 2. Random: same tracks, shuffled order.
                    OutlinedIconButton(
                        onClick = onPlayRandom,
                        enabled = albums.isNotEmpty(),
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = "Reproduzir aleatoriamente")
                    }
                    // 3. Gosto (favorite the artist itself).
                    OutlinedIconButton(onClick = onToggleFavorite, modifier = Modifier.size(38.dp)) {
                        Icon(
                            if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                            tint = if (isFavorite) AccentGreen else LocalContentColor.current,
                        )
                    }
                    // 4. Download do artista - badged when new albums/singles
                    // have appeared since the last time this page was viewed.
                    BadgedBox(
                        badge = { if (hasNewReleases) Badge(containerColor = AccentGreen) },
                    ) {
                        OutlinedIconButton(
                            onClick = onDownloadArtist,
                            enabled = albums.isNotEmpty(),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = "Transferir tudo deste artista")
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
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
                        onClick = { onOpenAlbum(album) },
                    )
                }
            }
        }
    }
    }
}
