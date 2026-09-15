package com.jellyfinmusic.player.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jellyfinmusic.player.R
import com.jellyfinmusic.player.download.DownloadRecord
import com.jellyfinmusic.player.download.DownloadStatus
import com.jellyfinmusic.player.ui.components.DownloadsList
import kotlinx.coroutines.delay

/** Full page for managing downloads - kept separate from Definições instead
 * of an inline list there, since that list has no upper bound (a user with
 * a lot of downloaded tracks/albums would otherwise end up with an
 * unreasonably long Definições screen). */
@Composable
fun DownloadsManagementScreen(
    downloads: List<DownloadRecord>,
    onRemoveDownload: (DownloadRecord) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit = {},
    onPlay: (DownloadRecord) -> Unit = {},
) {
    // Re-checks DownloadManager's real status every few seconds while this
    // screen is open - both to actually pick up a status change live
    // (rather than only at the next app start) and to make it obvious in
    // Logcat whether a stuck download's status is truly not changing.
    LaunchedEffect(Unit) {
        while (true) {
            onRefresh()
            delay(4000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Text(stringResource(R.string.downloads_title), style = MaterialTheme.typography.headlineMedium)
        }

        if (downloads.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.downloads_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }

        val completed = downloads.count { it.status == DownloadStatus.COMPLETED }
        Text(
            stringResource(R.string.downloads_summary, completed, downloads.size),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 8.dp),
        )
        HorizontalDivider()

        DownloadsList(
            downloads = downloads,
            onRemove = onRemoveDownload,
            onPlay = onPlay,
            modifier = Modifier.weight(1f),
        )
    }
}
