package com.jellymusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jellymusic.player.R
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.ui.LocalBottomInset
import com.jellymusic.player.ui.components.HeaderArt
import com.jellymusic.player.ui.components.PlaceholderArt
import com.jellymusic.player.ui.components.PlayPill
import com.jellymusic.player.ui.components.RoundAction
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.Ti

/**
 * One podcast (a series): its picture and name on top, like an artist, then
 * its episodes, newest first. Tapping an episode plays it and queues the ones
 * that follow it in the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastScreen(
    name: String,
    headerImageUrl: String,
    episodes: List<BaseItemDto>,
    isLoading: Boolean,
    imageUrl: (BaseItemDto) -> String,
    onPlayEpisode: (index: Int) -> Unit,
    onPlayAll: () -> Unit,
    onClose: () -> Unit,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = LocalBottomInset.current),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(Modifier.fillMaxWidth()) {
                    IconButton(onClick = onClose, modifier = Modifier.offset(x = (-12).dp)) {
                        Icon(Ti.ArrowLeft, contentDescription = "Voltar")
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        HeaderArt(title = name, imageUrl = headerImageUrl, shape = CircleShape, size = 112.dp, letterSize = 44.sp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                name,
                                style = MaterialTheme.typography.headlineMedium,
                                fontSize = 28.sp,
                                lineHeight = 33.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!isLoading && episodes.isNotEmpty()) {
                                Text(
                                    stringResource(R.string.podcast_episodes_count, episodes.size),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlayPill(onClick = onPlayAll, enabled = episodes.isNotEmpty())
                    }
                    if (episodes.isNotEmpty() && !isLoading) {
                        Text(
                            "Episódios",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                        )
                    }
                }
            }
            if (isLoading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            } else if (episodes.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("Sem episódios.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                itemsIndexed(episodes, key = { _, e -> e.id }) { index, episode ->
                    EpisodeRow(episode, imageUrl(episode), onClick = { onPlayEpisode(index) })
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(episode: BaseItemDto, imageUrl: String, onClick: () -> Unit) {
    val played = episode.userData?.played == true
    val fraction = episode.playedFraction
    val minutes = ((episode.runTimeTicks ?: 0L) / 600_000_000L).toInt()
    val kind = if (episode.hasVideo) "vídeo" else "áudio"
    val details = buildList {
        if (minutes >= 60) add("%d h %02d min".format(minutes / 60, minutes % 60))
        else if (minutes > 0) add("$minutes min")
        add(kind)
        if (played) add("ouvido")
    }.joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            PlaceholderArt(episode.name ?: "", letterSize = 22.sp)
            if (imageUrl.isNotEmpty()) {
                AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                episode.name ?: "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (played) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(details, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (fraction > 0.01f && !played) {
                Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(AccentGreen))
                }
            }
        }
    }
}
