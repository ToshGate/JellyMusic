package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import com.jellymusic.player.ui.LocalBottomInset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.jellymusic.player.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jellymusic.player.download.DownloadStatus
import com.jellymusic.player.network.model.BaseItemDto
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.components.HeaderArt
import com.jellymusic.player.ui.components.PlaceholderArt
import com.jellymusic.player.ui.components.PlayPill
import com.jellymusic.player.ui.components.RoundAction
import com.jellymusic.player.ui.components.TrackAction
import com.jellymusic.player.ui.components.TrackOptionsMenu
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent
import com.jellymusic.player.ui.theme.FavoriteRed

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
    // For the now-playing indicator on the track list - whichever track
    // this returns true for (normally just one, or none if what's
    // currently playing isn't part of this album at all) shows the
    // play/pause icon in place of its track number, with its title
    // tinted the app's accent color.
    isCurrentTrack: (BaseItemDto) -> Boolean = { false },
    isPlaying: Boolean = false,
    isFavorite: (BaseItemDto) -> Boolean = { false },
    downloadStatus: (BaseItemDto) -> DownloadStatus? = { null },
    onTrackAction: (BaseItemDto, Int, TrackAction) -> Unit = { _, _, _ -> },
    isPlaylist: Boolean = false,
    // Ids of tracks fully downloaded (reactive), for the "transferido" state.
    downloadedTrackIds: Set<String> = emptySet(),
    downloadingTrackIds: Set<String> = emptySet(),
    onRemoveDownloads: () -> Unit = {},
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
    var showRemoveDownloadsConfirm by remember { mutableStateOf(false) }
    val downloadedCount = tracks.count { it.id in downloadedTrackIds }
    val allDownloaded = tracks.isNotEmpty() && downloadedCount == tracks.size

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = LocalBottomInset.current)) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                    // Top bar: back (left) and the overflow menu (right) -
                    // moved up here now that the header below is a side-by-
                    // side row rather than a centered, stacked one with its
                    // own margin for the back button to sit in.
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(Ti.ArrowLeft, contentDescription = "Voltar")
                        }
                        var albumMenuExpanded by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { albumMenuExpanded = true }) {
                                Icon(Ti.DotsVertical, contentDescription = "Mais opções")
                            }
                            DropdownMenu(expanded = albumMenuExpanded, onDismissRequest = { albumMenuExpanded = false }) {
                                DropdownMenuItem(text = { Text("Ir para o Artista") }, onClick = { albumMenuExpanded = false; onOpenArtist() })
                                if (downloadedCount > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Remover transferências") },
                                        onClick = { albumMenuExpanded = false; showRemoveDownloadsConfirm = true },
                                    )
                                }
                                if (isPlaylist) {
                                    DropdownMenuItem(
                                        text = { Text("Apagar lista") },
                                        onClick = { albumMenuExpanded = false; showDeleteConfirm = true },
                                    )
                                }
                            }
                        }
                    }

                    // Artwork (gradient with the initial when there is none)
                    // beside title / artist / release info.
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp)) {
                        HeaderArt(
                            title = title,
                            imageUrl = headerImageUrl,
                            shape = RoundedCornerShape(20.dp),
                            size = 132.dp,
                            letterSize = 52.sp,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f).align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontSize = 22.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable(onClick = onOpenArtist),
                            ) {
                                Box(Modifier.size(24.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                                    if (isPlaylist && artistImageUrl.isEmpty()) {
                                        // A playlist has no artist: the Jellyfin logo stands in.
                                        Box(
                                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Image(
                                                painter = painterResource(R.drawable.ic_jellyfin_logo),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    } else {
                                        PlaceholderArt(artistName, letterSize = 11.sp)
                                    }
                                    if (artistImageUrl.isNotEmpty()) {
                                        AsyncImage(
                                            model = artistImageUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(artistName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(releaseInfo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (downloadedCount > 0) {
                                Text(
                                    if (allDownloaded) "Transferido" else "$downloadedCount de ${tracks.size} transferidas",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AccentGreen,
                                )
                            }
                        }
                    }

                    // Pill "Reproduzir" plus round secondary actions.
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlayPill(onClick = onPlayAll, enabled = tracks.isNotEmpty())
                        RoundAction(Ti.Shuffle, "Reproduzir aleatoriamente", onPlayShuffled, enabled = tracks.isNotEmpty())
                        RoundAction(
                            if (isAlbumFavorite) Ti.HeartFilled else Ti.Heart,
                            if (isAlbumFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                            onToggleFavorite,
                            tint = if (isAlbumFavorite) FavoriteRed else MaterialTheme.colorScheme.onSurface,
                        )
                        RoundAction(
                            if (allDownloaded) Ti.CloudCheck else Ti.CloudDownload,
                            if (allDownloaded) "Tudo transferido" else "Transferir tudo",
                            onDownloadAll,
                            enabled = tracks.isNotEmpty() && !allDownloaded,
                            tint = if (allDownloaded) AccentGreen else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            if (isLoading) {
                item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            }

            run {
                // Disc headers only make sense when the album genuinely has
                // more than one disc - a normal single-disc album shouldn't
                // show a redundant "Disco 1" above its tracks. A playlist never
                // has discs: its tracks come from many albums, so their own
                // disc numbers would only produce meaningless headers.
                val hasMultipleDiscs = !isPlaylist && tracks.map { it.parentIndexNumber ?: 1 }.distinct().size > 1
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
                        val isNowPlaying = isCurrentTrack(track)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isNowPlaying) AccentGreen.copy(alpha = 0.10f) else Color.Transparent)
                                .clickable { onPlayTrack(index) }
                                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                                if (isNowPlaying) {
                                    Icon(
                                        if (isPlaying) Ti.Pause else Ti.Play,
                                        contentDescription = if (isPlaying) "A tocar" else "Em pausa",
                                        tint = AccentGreen,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Text(
                                        // A playlist mixes albums, so a track's own album number means
                                        // nothing there: it is numbered in list order (1, 2, 3...).
                                        "${if (isPlaylist) index + 1 else track.indexNumber ?: (index + 1)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.name ?: "",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isNowPlaying) AccentGreen else MaterialTheme.colorScheme.onSurface,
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
                            // Which tracks are on the phone: a check once downloaded,
                            // a small spinner while downloading.
                            if (track.id in downloadedTrackIds) {
                                Icon(
                                    Ti.CloudCheck,
                                    contentDescription = "Transferida",
                                    tint = AccentGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else if (track.id in downloadingTrackIds) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = AccentGreen,
                                )
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Ti.DotsVertical, contentDescription = "Mais opções")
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
                            .clip(RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlaceholderArt(title, letterSize = 18.sp)
                        if (headerImageUrl.isNotEmpty()) {
                            AsyncImage(
                                model = headerImageUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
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
                        Icon(Ti.Play, contentDescription = "Reproduzir tudo", tint = OnAccent)
                    }
                }
            }
        }

        if (showRemoveDownloadsConfirm) {
            AlertDialog(
                onDismissRequest = { showRemoveDownloadsConfirm = false },
                title = { Text("Remover transferências?") },
                text = { Text("As $downloadedCount músicas transferidas de \"$title\" vão ser apagadas deste telemóvel. O álbum continua no servidor.") },
                confirmButton = {
                    TextButton(onClick = { showRemoveDownloadsConfirm = false; onRemoveDownloads() }) {
                        Text("Remover", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = { showRemoveDownloadsConfirm = false }) { Text("Cancelar") } },
            )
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
