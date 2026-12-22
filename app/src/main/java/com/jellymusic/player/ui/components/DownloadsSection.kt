package com.jellymusic.player.ui.components

import com.jellymusic.player.ui.theme.Ti

import com.jellymusic.player.ui.LocalBottomInset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.jellymusic.player.R
import com.jellymusic.player.download.DownloadRecord
import com.jellymusic.player.download.DownloadStatus
import com.jellymusic.player.ui.theme.AccentGreen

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
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomInset.current)) {
        items(sorted, key = { it.itemId }) { record ->
            val isCompleted = record.status == DownloadStatus.COMPLETED
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = isCompleted) { onPlay(record) }
                    .heightIn(min = 64.dp)
                    .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val artShape = RoundedCornerShape(12.dp)
                Box(
                    Modifier.size(48.dp).shadow(3.dp, artShape).clip(artShape),
                    contentAlignment = Alignment.Center,
                ) {
                    PlaceholderArt(record.album ?: record.title, letterSize = 20.sp)
                    if (record.localArtworkPath != null) {
                        AsyncImage(
                            model = record.localArtworkPath,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        record.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        record.artist.ifEmpty { downloadStatusLabel(record.status) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when (record.status) {
                    DownloadStatus.COMPLETED -> Icon(Ti.CircleCheck, contentDescription = stringResource(R.string.download_status_completed), tint = AccentGreen, modifier = Modifier.size(22.dp))
                    DownloadStatus.FAILED -> Icon(Ti.AlertCircle, contentDescription = stringResource(R.string.download_status_failed), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
                    else -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = AccentGreen)
                }
                IconButton(onClick = { onRemove(record) }) {
                    Icon(Ti.Trash, contentDescription = stringResource(R.string.track_menu_download_remove), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
