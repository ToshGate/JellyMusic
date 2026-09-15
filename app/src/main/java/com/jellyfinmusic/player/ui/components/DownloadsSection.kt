package com.jellyfinmusic.player.ui.components

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jellyfinmusic.player.R
import com.jellyfinmusic.player.download.DownloadRecord
import com.jellyfinmusic.player.download.DownloadStatus
import com.jellyfinmusic.player.ui.theme.AccentGreen

/** The list of downloaded/downloading tracks with a remove action. A real
 * LazyColumn (virtualized) rather than a plain Column + forEach, since a
 * user with a lot of downloads shouldn't pay for rendering all of them at
 * once - lives on its own dedicated screen (see DownloadsManagementScreen),
 * reached from a compact summary in Definições rather than being inlined
 * there directly. */
@Composable
fun DownloadsList(
    downloads: List<DownloadRecord>,
    onRemove: (DownloadRecord) -> Unit,
    modifier: Modifier = Modifier,
    onPlay: (DownloadRecord) -> Unit = {},
) {
    if (downloads.isEmpty()) {
        Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.downloads_empty_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val sorted = downloads.sortedByDescending { it.addedAtMs }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 100.dp)) {
        items(sorted, key = { it.itemId }) { record ->
            val isCompleted = record.status == DownloadStatus.COMPLETED
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = isCompleted) { onPlay(record) }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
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
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Box(Modifier.padding(start = 10.dp)) {
                    when (record.status) {
                        DownloadStatus.COMPLETED -> Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                        DownloadStatus.FAILED -> Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        else -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentGreen)
                    }
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(record.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        record.artist.ifEmpty { downloadStatusLabel(record.status) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onRemove(record) }) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.track_menu_download_remove))
                }
            }
        }
    }
}

@Composable
fun downloadStatusLabel(status: DownloadStatus): String = when (status) {
    DownloadStatus.QUEUED -> stringResource(R.string.download_status_queued)
    DownloadStatus.DOWNLOADING -> stringResource(R.string.track_menu_downloading)
    DownloadStatus.COMPLETED -> stringResource(R.string.download_status_completed)
    DownloadStatus.FAILED -> stringResource(R.string.download_status_failed)
}
