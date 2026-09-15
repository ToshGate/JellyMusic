package com.jellyfinmusic.player.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jellyfinmusic.player.R
import com.jellyfinmusic.player.download.DownloadStatus
import com.jellyfinmusic.player.ui.theme.AccentGreen

enum class TrackAction { PLAY, ADD_TO_PLAYLIST, TOGGLE_FAVORITE, GO_TO_ARTIST, VIEW_LYRICS, TOGGLE_DOWNLOAD, INFO, REMOVE_FROM_PLAYLIST }

/**
 * The per-track overflow menu, in the requested order: Reproduzir, Adicionar
 * a lista, Adicionar aos favoritos, Ir para o Artista, Ver letra, Transferir,
 * Informações da música. "Remover da lista" is appended at the end, only
 * when [showRemoveFromPlaylist] is true (i.e. this track is being viewed
 * inside a playlist, not a regular album).
 */
@Composable
fun TrackOptionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isFavorite: Boolean,
    downloadStatus: DownloadStatus?,
    onAction: (TrackAction) -> Unit,
    showRemoveFromPlaylist: Boolean = false,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.track_menu_play)) },
            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
            onClick = { onDismiss(); onAction(TrackAction.PLAY) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.track_menu_add_to_playlist)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
            onClick = { onDismiss(); onAction(TrackAction.ADD_TO_PLAYLIST) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(if (isFavorite) R.string.track_menu_remove_from_favorites else R.string.track_menu_add_to_favorites)) },
            leadingIcon = {
                Icon(
                    if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFavorite) AccentGreen else androidx.compose.ui.graphics.Color.Unspecified,
                )
            },
            onClick = { onDismiss(); onAction(TrackAction.TOGGLE_FAVORITE) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.track_menu_go_to_artist)) },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
            onClick = { onDismiss(); onAction(TrackAction.GO_TO_ARTIST) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.track_menu_view_lyrics)) },
            leadingIcon = { Icon(Icons.Default.Lyrics, contentDescription = null) },
            onClick = { onDismiss(); onAction(TrackAction.VIEW_LYRICS) },
        )
        DropdownMenuItem(
            text = { Text(downloadLabel(downloadStatus)) },
            leadingIcon = {
                Icon(
                    if (downloadStatus == DownloadStatus.COMPLETED) Icons.Default.Delete else Icons.Default.CloudDownload,
                    contentDescription = null,
                )
            },
            onClick = { onDismiss(); onAction(TrackAction.TOGGLE_DOWNLOAD) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.track_menu_info)) },
            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
            onClick = { onDismiss(); onAction(TrackAction.INFO) },
        )
        if (showRemoveFromPlaylist) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.track_menu_remove_from_playlist)) },
                leadingIcon = { Icon(Icons.Default.PlaylistRemove, contentDescription = null) },
                onClick = { onDismiss(); onAction(TrackAction.REMOVE_FROM_PLAYLIST) },
            )
        }
    }
}

@Composable
private fun downloadLabel(status: DownloadStatus?): String = when (status) {
    DownloadStatus.COMPLETED -> stringResource(R.string.track_menu_download_remove)
    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> stringResource(R.string.track_menu_downloading)
    DownloadStatus.FAILED -> stringResource(R.string.track_menu_download_retry)
    null -> stringResource(R.string.track_menu_download)
}
