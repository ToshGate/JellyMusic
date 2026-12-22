package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import com.jellymusic.player.ui.LocalBottomInset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.components.HeaderArt
import com.jellymusic.player.ui.components.PlayPill
import com.jellymusic.player.ui.components.RoundAction
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jellymusic.player.download.DownloadRecord
import com.jellymusic.player.ui.components.LibraryCard

/** One artist's downloaded albums (grid, same card as everywhere else) plus
 * any downloaded tracks that aren't part of a named album, laid out like
 * the online ArtistScreen - built entirely from [artist], no network call. */
@Composable
fun OfflineArtistScreen(
    artist: OfflineArtistGroup,
    onBack: () -> Unit,
    onOpenAlbum: (OfflineAlbumGroup) -> Unit,
    onPlayTrack: (DownloadRecord) -> Unit,
    onPlayAll: () -> Unit = {},
    onPlayShuffled: () -> Unit = {},
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(),
    onRemoveDownloads: () -> Unit = {},
) {
    var showRemoveConfirm by remember { mutableStateOf(false) }
    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text("Remover transferências?") },
            text = { Text("As músicas transferidas de ${artist.name} (${artist.albums.sumOf { it.tracks.size } + artist.looseTracks.size}) vão ser apagadas deste telemóvel.") },
            confirmButton = {
                TextButton(onClick = { showRemoveConfirm = false; onRemoveDownloads() }) {
                    Text("Remover", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showRemoveConfirm = false }) { Text("Cancelar") } },
        )
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Ti.ArrowLeft, contentDescription = "Voltar")
            }
            var menuExpanded by remember { mutableStateOf(false) }
            Box {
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

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = LocalBottomInset.current),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        HeaderArt(
                            title = artist.name,
                            imageUrl = artist.artistArtworkPath,
                            shape = CircleShape,
                            size = 112.dp,
                            letterSize = 44.sp,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                artist.name,
                                style = MaterialTheme.typography.headlineMedium,
                                fontSize = 28.sp,
                                lineHeight = 33.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (artist.albums.isNotEmpty()) {
                                Text(
                                    "${artist.albums.size} álbuns transferidos",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 22.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayPill(onClick = onPlayAll)
                        RoundAction(Ti.Shuffle, "Reproduzir aleatoriamente", onPlayShuffled)
                    }
                }
            }
            if (artist.albums.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Álbuns",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                // First track's id, not name + artist - two different albums can share both.
                items(artist.albums, key = { it.tracks.first().itemId }) { album ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        LibraryCard(
                            title = album.name,
                            subtitle = null,
                            imageUrl = album.artworkPath ?: "",
                            onClick = { onOpenAlbum(album) },
                        )
                    }
                }
            }

            if (artist.looseTracks.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Outras faixas",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                }
                items(artist.looseTracks, key = { it.itemId }, span = { GridItemSpan(maxLineSpan) }) { track ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPlayTrack(track) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            track.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }
    }
}
