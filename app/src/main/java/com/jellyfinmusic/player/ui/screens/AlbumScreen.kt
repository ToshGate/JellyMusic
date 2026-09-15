package com.jellyfinmusic.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jellyfinmusic.player.download.DownloadStatus
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.ui.components.TrackAction
import com.jellyfinmusic.player.ui.components.TrackOptionsMenu
import com.jellyfinmusic.player.ui.theme.AccentGreen

@Composable
fun AlbumScreen(
    title: String,
    artistName: String,
    releaseInfo: String,
    headerImageUrl: String,
    artistImageUrl: String,
    tracks: List<BaseItemDto>,
    isLoading: Boolean,
    onPlayTrack: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onPlayShuffled: () -> Unit = {},
    onDownloadAll: () -> Unit = {},
    onOpenArtist: () -> Unit = {},
    isAlbumFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    isFavorite: (BaseItemDto) -> Boolean = { false },
    downloadStatus: (BaseItemDto) -> DownloadStatus? = { null },
    onTrackAction: (BaseItemDto, Int, TrackAction) -> Unit = { _, _, _ -> },
    isPlaylist: Boolean = false,
    onDeletePlaylist: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    onClose: () -> Unit = {},
) {
    // The header (art/title/buttons) is entirely inside the first LazyColumn
    // item, so once that's scrolled past - either a later item is at the top,
    // or item 0 has scrolled up a good distance - the dock takes over as the
    // compact way to see the title and still be able to hit play.
    val showDock by remember {
        derivedStateOf {
            // Only once the header item (index 0 - art, title, and its own
            // play/shuffle buttons) has scrolled completely out of view.
            // The previous version also triggered early based on scroll
            // offset while still on the header item, which could show the
            // dock's play button and the header's own play button on
            // screen at the same time.
            listState.firstVisibleItemIndex > 0
        }
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 100.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                    // Cover stays centered with its own wider, symmetric
                    // margin (56dp) - not narrowed/inset on just one side -
                    // so the back arrow has room to sit in that margin,
                    // to the cover's left, without overlapping it at all.
                    Box(Modifier.fillMaxWidth()) {
                        Box(
                            Modifier
                                .padding(horizontal = 56.dp)
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF333333)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (headerImageUrl.isNotEmpty()) {
                                AsyncImage(
                                    model = headerImageUrl,
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.6f))
                            }
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.align(Alignment.TopStart),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        Spacer(Modifier.height(16.dp))
                        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(onClick = onOpenArtist),
                        ) {
                            Box(
                                Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF333333)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (artistImageUrl.isNotEmpty()) {
                                    AsyncImage(
                                        model = artistImageUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(artistName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(releaseInfo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(16.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onToggleFavorite) {
                                    Icon(
                                        if (isAlbumFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = if (isAlbumFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                                        tint = if (isAlbumFavorite) AccentGreen else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                IconButton(onClick = onDownloadAll, enabled = tracks.isNotEmpty()) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = "Transferir tudo")
                                }
                                var albumMenuExpanded by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { albumMenuExpanded = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Mais opções")
                                    }
                                    DropdownMenu(expanded = albumMenuExpanded, onDismissRequest = { albumMenuExpanded = false }) {
                                        DropdownMenuItem(text = { Text("Ir para o Artista") }, onClick = { albumMenuExpanded = false; onOpenArtist() })
                                        if (isPlaylist) {
                                            DropdownMenuItem(
                                                text = { Text("Apagar lista") },
                                                onClick = { albumMenuExpanded = false; showDeleteConfirm = true },
                                            )
                                        }
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onPlayShuffled, enabled = tracks.isNotEmpty()) {
                                    Icon(Icons.Default.Shuffle, contentDescription = "Reproduzir aleatoriamente")
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = onPlayAll,
                                    enabled = tracks.isNotEmpty(),
                                    modifier = Modifier.size(44.dp).clip(CircleShape).background(AccentGreen),
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Reproduzir tudo", tint = Color.Black)
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            }

            run {
                // Disc headers only make sense when the album genuinely has
                // more than one disc - a normal single-disc album shouldn't
                // show a redundant "Disco 1" above its tracks.
                val hasMultipleDiscs = tracks.map { it.parentIndexNumber ?: 1 }.distinct().size > 1
                var lastDisc: Int? = null
                tracks.forEachIndexed { index, track ->
                    val discNumber = track.parentIndexNumber ?: 1
                    if (hasMultipleDiscs && discNumber != lastDisc) {
                        lastDisc = discNumber
                        item {
                            Text(
                                "Disco $discNumber",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = if (index == 0) 0.dp else 16.dp, bottom = 4.dp),
                            )
                        }
                    }
                    item(key = track.playlistItemId ?: track.id) {
                        var menuExpanded by remember { mutableStateOf(false) }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTrack(index) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${track.indexNumber ?: (index + 1)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(28.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.name ?: "",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (track.displayArtist.isNotEmpty()) {
                                    Text(
                                        track.displayArtist,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Mais opções")
                                }
                                TrackOptionsMenu(
                                    expanded = menuExpanded,
                                    onDismiss = { menuExpanded = false },
                                    isFavorite = isFavorite(track),
                                    downloadStatus = downloadStatus(track),
                                    onAction = { action -> onTrackAction(track, index, action) },
                                    showRemoveFromPlaylist = isPlaylist,
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showDock,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .size(44.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (headerImageUrl.isNotEmpty()) {
                            AsyncImage(
                                model = headerImageUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.7f),
                    )
                    IconButton(
                        onClick = onPlayAll,
                        enabled = tracks.isNotEmpty(),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(AccentGreen),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Reproduzir tudo", tint = Color.Black)
                    }
                }
            }
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text("Apagar \"$title\"?") },
                text = { Text("Esta lista de reprodução vai ser apagada do teu servidor Jellyfin. Esta ação não pode ser desfeita.") },
                confirmButton = {
                    TextButton(onClick = { showDeleteConfirm = false; onDeletePlaylist() }) {
                        Text("Apagar", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
                },
            )
        }
    }
}
