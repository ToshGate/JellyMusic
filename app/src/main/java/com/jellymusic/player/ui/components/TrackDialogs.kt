package com.jellymusic.player.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jellymusic.player.network.model.BaseItemDto

/** "Informações da música": directory, bitrate, size, pulled from the
 * track's MediaSources. [details] is null while still loading. */
@Composable
fun SongInfoDialog(
    trackName: String,
    details: BaseItemDto?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    /** Length measured by the player for this track, when it is the one
     * playing - shown beside the server's, to spot a wrong stored length. */
    playerDurationMs: Long? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(trackName) },
        text = {
            if (isLoading) {
                CircularProgressIndicator()
            } else {
                val source = details?.mediaSources?.firstOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoRow("Diretório", source?.path ?: "Não disponível")
                    InfoRow("Formato", source?.container?.uppercase() ?: "Não disponível")
                    InfoRow("Bitrate", source?.bitrate?.let { "${it / 1000} kbps" } ?: "Não disponível")
                    InfoRow("Tamanho", source?.size?.let { formatBytes(it) } ?: "Não disponível")
                    val serverTicks = details?.runTimeTicks ?: source?.runTimeTicks
                    InfoRow("Duração (servidor)", serverTicks?.let { formatDuration(it / 10_000L) } ?: "Não disponível")
                    if (playerDurationMs != null && playerDurationMs > 0L) {
                        InfoRow("Duração (leitor)", formatDuration(playerDurationMs))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

private fun formatBytes(bytes: Long): String {
    val mb = bytes / 1024.0 / 1024.0
    return if (mb >= 1024) "%.2f GB".format(mb / 1024.0) else "%.1f MB".format(mb)
}

/** "Adicionar a lista": pick an existing playlist or create a new one with
 * this track in it. */
@Composable
fun AddToPlaylistDialog(
    playlists: List<BaseItemDto>,
    onDismiss: () -> Unit,
    onAddToExisting: (playlistId: String) -> Unit,
    onCreateNew: (name: String) -> Unit,
) {
    var newPlaylistName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar a lista") },
        text = {
            Column {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nova lista") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (playlists.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Text(
                        "Ou escolhe uma lista existente:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn {
                        items(playlists, key = { it.id }) { playlist ->
                            Text(
                                playlist.name ?: "",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddToExisting(playlist.id)
                                        onDismiss()
                                    }
                                    .padding(vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (newPlaylistName.isNotBlank()) onCreateNew(newPlaylistName) },
                enabled = newPlaylistName.isNotBlank(),
            ) { Text("Criar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
