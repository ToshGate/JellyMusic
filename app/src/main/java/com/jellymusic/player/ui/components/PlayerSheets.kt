package com.jellymusic.player.ui.components

import com.jellymusic.player.ui.theme.Ti

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jellymusic.player.R
import com.jellymusic.player.download.DownloadStatus
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.FavoriteRed

/**
 * The player's "⋮" menu, as a sheet that slides up from the bottom: song
 * information, go to the artist, go to the album, download, add to a playlist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOptionsSheet(
    title: String,
    artist: String,
    downloadStatus: DownloadStatus?,
    onDismiss: () -> Unit,
    onInfo: () -> Unit,
    onGoToArtist: () -> Unit,
    onGoToAlbum: () -> Unit,
    onToggleDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    // Only for a video episode: shows its picture.
    onShowVideo: (() -> Unit)? = null,
    // Podcast episode: "Ir para o podcast" instead of artist and album.
    isEpisode: Boolean = false,
    onGoToPodcast: () -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (artist.isNotBlank()) {
                    Text(artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            if (onShowVideo != null) SheetRow(Ti.Play, "Ver vídeo") { onDismiss(); onShowVideo() }
            SheetRow(Ti.InfoCircle, stringResource(R.string.track_menu_info)) { onDismiss(); onInfo() }
            if (isEpisode) {
                SheetRow(Ti.Music, "Ir para o podcast") { onDismiss(); onGoToPodcast() }
            } else {
                SheetRow(Ti.User, stringResource(R.string.track_menu_go_to_artist)) { onDismiss(); onGoToArtist() }
                SheetRow(Ti.Disc, "Ir para o álbum") { onDismiss(); onGoToAlbum() }
            }
            SheetRow(
                when (downloadStatus) {
                    DownloadStatus.COMPLETED -> Ti.Trash
                    else -> Ti.CloudDownload
                },
                when (downloadStatus) {
                    DownloadStatus.COMPLETED -> stringResource(R.string.track_menu_download_remove)
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> stringResource(R.string.track_menu_downloading)
                    DownloadStatus.FAILED -> stringResource(R.string.track_menu_download_retry)
                    null -> stringResource(R.string.track_menu_download)
                },
            ) { onDismiss(); onToggleDownload() }
            SheetRow(Ti.PlaylistAdd, stringResource(R.string.track_menu_add_to_playlist)) { onDismiss(); onAddToPlaylist() }
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * "Adicionar à lista" as a bottom sheet: create a new playlist on the spot or
 * pick an existing one. [justFavorited] shows a small confirmation line when
 * the sheet was opened by tapping the heart.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    playlists: List<BaseItemDto>,
    justFavorited: Boolean,
    onDismiss: () -> Unit,
    onAddToExisting: (BaseItemDto) -> Unit,
    onCreateNew: (name: String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
            Text(
                "Adicionar à lista",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            if (justFavorited) {
                Row(
                    Modifier.padding(horizontal = 24.dp).padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Ti.HeartFilled, contentDescription = null, tint = FavoriteRed, modifier = Modifier.size(16.dp))
                    Text("Adicionada aos favoritos", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))

            if (!creating) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clickable { creating = true }
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(
                        Ti.Plus,
                        contentDescription = null,
                        tint = AccentGreen,
                        modifier = Modifier.size(40.dp).clip(CircleShape).padding(8.dp),
                    )
                    Text("Nova lista", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AccentGreen)
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Nome da lista") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { if (newName.isNotBlank()) onCreateNew(newName.trim()) },
                        enabled = newName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                    ) { Text("Criar") }
                }
            }

            if (playlists.isNotEmpty()) {
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { onAddToExisting(playlist) }
                                .padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Icon(
                                Ti.PlaylistAdd,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp).padding(8.dp),
                            )
                            Text(
                                playlist.name ?: "",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
