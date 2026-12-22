package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.theme.AccentGreen
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import com.jellymusic.player.R
import com.jellymusic.player.download.DownloadRecord
import com.jellymusic.player.download.DownloadStatus
import com.jellymusic.player.ui.components.DownloadsList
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
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                onRefresh()
                delay(4000)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Ti.ArrowLeft, contentDescription = stringResource(R.string.action_back))
            }
            Text(
                stringResource(R.string.downloads_title),
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
            )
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
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.downloads_summary, completed, downloads.size),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Overall progress: how many of the queued tracks are done.
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(AccentGreen.copy(alpha = 0.16f)),
            ) {
                Box(Modifier.fillMaxWidth(completed.toFloat() / downloads.size).fillMaxHeight().background(AccentGreen))
            }
        }

        DownloadsList(
            downloads = downloads,
            onRemove = onRemoveDownload,
            onPlay = onPlay,
            modifier = Modifier.weight(1f),
        )
    }
}
