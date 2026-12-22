package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import com.jellymusic.player.ui.LocalBottomInset
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jellymusic.player.download.DownloadRecord
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.components.HeaderArt
import com.jellymusic.player.ui.components.PlaceholderArt
import com.jellymusic.player.ui.components.PlayPill
import com.jellymusic.player.ui.components.RoundAction
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent

/** One downloaded album's track list, laid out like the online AlbumScreen
 * (large header art, title/artist, play/shuffle actions, then the track
 * list) - built entirely from [album], no network call. */
@Composable
fun OfflineAlbumScreen(
    album: OfflineAlbumGroup,
    onBack: () -> Unit,
    onPlay: (DownloadRecord) -> Unit,
    onPlayAll: () -> Unit,
    onPlayShuffled: () -> Unit,
    onRemoveDownloads: () -> Unit = {},
) {
    var showRemoveConfirm by remember { mutableStateOf(false) }
    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text("Remover transferências?") },
            text = { Text("As ${album.tracks.size} músicas transferidas de \"${album.name}\" vão ser apagadas deste telemóvel.") },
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

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomInset.current)) {
            item {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp)) {
                        HeaderArt(
                            title = album.name,
                            imageUrl = album.artworkPath,
                            shape = RoundedCornerShape(20.dp),
                            size = 132.dp,
                            letterSize = 52.sp,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f).align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                album.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontSize = 22.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(24.dp).clip(CircleShape)) {
                                    PlaceholderArt(album.artist, letterSize = 11.sp)
                                    val artistPic = album.tracks.firstNotNullOfOrNull { it.artistArtworkPath }
                                    if (artistPic != null) {
                                        AsyncImage(
                                            model = artistPic,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(album.artist, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                "${album.tracks.size} faixas · transferido",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayPill(onClick = onPlayAll)
                        RoundAction(Ti.Shuffle, "Reproduzir aleatoriamente", onPlayShuffled)
                    }
                }
            }

            itemsIndexed(album.tracks, key = { _, track -> track.itemId }) { index, track ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onPlay(track) }
                        .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (track.trackNumber ?: (index + 1)).toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        track.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Ti.CircleCheck,
                        contentDescription = "Transferida",
                        tint = AccentGreen,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
