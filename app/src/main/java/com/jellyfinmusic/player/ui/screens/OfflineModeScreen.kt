package com.jellyfinmusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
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
import com.jellyfinmusic.player.download.DownloadRecord
import com.jellyfinmusic.player.download.DownloadStatus
import com.jellyfinmusic.player.ui.theme.AccentGreen

/** A "for when there's no connection at all" browsing screen: unlike
 * Transferências (which is about *managing* downloads - status, removing
 * them), this is about *listening* to what's already downloaded, grouped
 * by album like the online library, built entirely from the local
 * download registry - no network call anywhere in this screen. */
@Composable
fun OfflineModeScreen(
    downloads: List<DownloadRecord>,
    onBack: () -> Unit,
    onPlay: (DownloadRecord) -> Unit,
    onPlayAll: () -> Unit,
    onPlayShuffled: () -> Unit,
) {
    val completed = downloads.filter { it.status == DownloadStatus.COMPLETED }
    val groups = completed
        .groupBy { it.album?.takeIf { album -> album.isNotBlank() } ?: it.artist.ifBlank { "Outras músicas" } }
        .toSortedMap()

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
            }
            Text("Modo offline", style = MaterialTheme.typography.headlineMedium)
        }

        if (completed.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Ainda não tens música transferida para ouvir offline.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPlayAll,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(AccentGreen),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Reproduzir tudo", tint = Color.Black)
            }
            OutlinedIconButton(onClick = onPlayShuffled, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Shuffle, contentDescription = "Reproduzir aleatoriamente")
            }
            Text(
                "${completed.size} música(s) transferida(s)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 100.dp)) {
            groups.forEach { (albumName, tracks) ->
                item {
                    Text(
                        albumName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(
                    tracks.sortedWith(compareBy({ it.trackNumber ?: Int.MAX_VALUE }, { it.title })),
                    key = { it.itemId },
                ) { record ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPlay(record) }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (record.localArtworkPath != null) {
                                AsyncImage(
                                    model = record.localArtworkPath,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(Modifier.padding(horizontal = 12.dp)) {
                            Text(record.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                record.artist,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
