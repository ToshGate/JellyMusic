package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti
import com.jellymusic.player.ui.RediscoverCard
import com.jellymusic.player.ui.components.RediscoverRow

import com.jellymusic.player.ui.LocalBottomInset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jellymusic.player.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jellymusic.player.data.HomeShelfMode
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.ui.HomeUiState
import com.jellymusic.player.ui.components.LibraryCard
import com.jellymusic.player.ui.components.LibraryTile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    imageUrl: (BaseItemDto) -> String,
    onOpenAlbum: (BaseItemDto) -> Unit,
    onOpenArtist: (BaseItemDto) -> Unit,
    onPlayRecentTrack: (BaseItemDto) -> Unit,
    onOpenFavorite: (BaseItemDto) -> Unit,
    isFavorite: (BaseItemDto) -> Boolean,
    onToggleFavorite: (BaseItemDto) -> Unit,
    onOpenLibraryTab: (LibraryTab) -> Unit = {},
    onRefresh: () -> Unit = {},
    username: String = "",
    showRecentAlbums: Boolean = true,
    rediscover: List<RediscoverCard> = emptyList(),
    onPlayRediscover: (BaseItemDto) -> Unit = {},
    onRefreshRediscover: () -> Unit = {},
) {
    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (state.error != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.home_load_error, state.error ?: ""), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        return
    }

    // Pulling down both refreshes the recently-played/albums/playlists
    // shelves and reshuffles the random artists shelf (see loadHome in the
    // ViewModel, which re-queries artists with SortBy=Random every time).
    Column(Modifier.fillMaxSize()) {
        val greeting = stringResource(
            when (rememberDayPeriod()) {
                DayPeriod.MORNING -> R.string.home_greeting_morning
                DayPeriod.AFTERNOON -> R.string.home_greeting_afternoon
                DayPeriod.EVENING -> R.string.home_greeting_evening
            },
        )
        val firstName = username.trim().substringBefore(' ').replaceFirstChar { it.uppercase() }
        // The greeting is lighter (medium weight, secondary colour) and the
        // name stands out in the title's own extra-bold.
        val greetingColor = MaterialTheme.colorScheme.onSurfaceVariant
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = greetingColor)) {
                    append(if (firstName.isNotEmpty()) "$greeting, " else greeting)
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(firstName) }
            },
            style = MaterialTheme.typography.headlineMedium,
            fontSize = 26.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
        )
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumnHome(state, imageUrl, onOpenAlbum, onOpenArtist, onPlayRecentTrack, onOpenFavorite, isFavorite, onToggleFavorite, onOpenLibraryTab, rediscover, onPlayRediscover, onRefreshRediscover, showRecentAlbums)
        }
    }
}

@Composable
private fun LazyColumnHome(
    state: HomeUiState,
    imageUrl: (BaseItemDto) -> String,
    onOpenAlbum: (BaseItemDto) -> Unit,
    onOpenArtist: (BaseItemDto) -> Unit,
    onPlayRecentTrack: (BaseItemDto) -> Unit,
    onOpenFavorite: (BaseItemDto) -> Unit,
    isFavorite: (BaseItemDto) -> Boolean,
    onToggleFavorite: (BaseItemDto) -> Unit,
    onOpenLibraryTab: (LibraryTab) -> Unit,
    rediscover: List<RediscoverCard>,
    onPlayRediscover: (BaseItemDto) -> Unit,
    onRefreshRediscover: () -> Unit,
    showRecentAlbums: Boolean,
) {
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current),
    ) {
        if (rediscover.isNotEmpty()) {
            item {
                RediscoverRow(
                    cards = rediscover,
                    imageUrl = imageUrl,
                    onOpen = onOpenFavorite,
                    onPlay = onPlayRediscover,
                    onShuffle = onRefreshRediscover,
                    header = { title, onAction -> ShelfHeader(title, actionLabel = "Outras", onAction = onAction) },
                )
            }
        }

        if (state.recentlyPlayed.isNotEmpty()) {
            item {
                // 2-column grid of small horizontal tiles, mirroring the reference screenshot.
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    userScrollEnabled = false,
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(state.recentlyPlayed.take(8), key = { it.id }) { track ->
                        LibraryTile(
                            title = track.name ?: "",
                            imageUrl = imageUrl(track),
                            modifier = Modifier.height(56.dp),
                            onClick = { onPlayRecentTrack(track) },
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        if (showRecentAlbums && state.recentAlbums.isNotEmpty()) {
            item { ShelfHeader(stringResource(R.string.home_recent_albums)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.recentAlbums, key = { it.id }) { album ->
                        LibraryCard(
                            title = album.name ?: "",
                            subtitle = album.displayArtist,
                            imageUrl = imageUrl(album),
                            isFavorite = isFavorite(album),
                            onToggleFavorite = { onToggleFavorite(album) },
                            onClick = { onOpenAlbum(album) },
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        if (state.artists.isNotEmpty()) {
            item {
                val shelfTitle = when (state.homeShelfMode) {
                    HomeShelfMode.ARTISTS -> stringResource(R.string.home_artists)
                    HomeShelfMode.CONTINUE_LISTENING -> stringResource(R.string.home_continue_listening)
                    HomeShelfMode.RECENTLY_PLAYED -> stringResource(R.string.home_recently_played)
                    HomeShelfMode.RECENTLY_PLAYED_ALBUMS -> stringResource(R.string.home_recently_played_albums)
                    HomeShelfMode.PLAYLISTS -> stringResource(R.string.home_playlists)
                }
                ShelfHeader(
                    shelfTitle,
                    onClick = when (state.homeShelfMode) {
                        HomeShelfMode.ARTISTS -> ({ onOpenLibraryTab(LibraryTab.ARTISTS) })
                        HomeShelfMode.PLAYLISTS -> ({ onOpenLibraryTab(LibraryTab.PLAYLISTS) })
                        else -> null
                    },
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.artists, key = { it.id }) { item ->
                        when (state.homeShelfMode) {
                            HomeShelfMode.ARTISTS -> LibraryCard(
                                title = item.name ?: "",
                                subtitle = null,
                                imageUrl = imageUrl(item),
                                circular = true,
                                onClick = { onOpenArtist(item) },
                            )
                            HomeShelfMode.RECENTLY_PLAYED_ALBUMS -> LibraryCard(
                                title = item.name ?: "",
                                subtitle = item.displayArtist.ifEmpty { null },
                                imageUrl = imageUrl(item),
                                onClick = { onOpenAlbum(item) },
                            )
                            HomeShelfMode.PLAYLISTS -> LibraryCard(
                                title = item.name ?: "",
                                subtitle = stringResource(R.string.label_playlist),
                                imageUrl = imageUrl(item),
                                onClick = { onOpenAlbum(item) },
                            )
                            else -> LibraryCard(
                                title = item.name ?: "",
                                subtitle = item.displayArtist.ifEmpty { null },
                                imageUrl = imageUrl(item),
                                onClick = { onPlayRecentTrack(item) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        // Server-side favorites only: this section is entirely absent when
        // the account has no favorited tracks/albums on this Jellyfin server.
        if (state.favorites.isNotEmpty()) {
            item { ShelfHeader(stringResource(R.string.library_tab_favorites), onClick = { onOpenLibraryTab(LibraryTab.FAVORITES) }) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.favorites, key = { it.id }) { fav ->
                        LibraryCard(
                            title = fav.name ?: "",
                            subtitle = fav.displayArtist.ifEmpty { null },
                            imageUrl = imageUrl(fav),
                            isFavorite = isFavorite(fav),
                            onToggleFavorite = { onToggleFavorite(fav) },
                            onClick = { onOpenFavorite(fav) },
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        // When the third shelf is already "Listas", the dedicated shelf at the
        // bottom would just repeat it.
        if (state.playlists.isNotEmpty() && state.homeShelfMode != HomeShelfMode.PLAYLISTS) {
            item { ShelfHeader(stringResource(R.string.home_playlists), onClick = { onOpenLibraryTab(LibraryTab.PLAYLISTS) }) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.playlists, key = { it.id }) { playlist ->
                        LibraryCard(
                            title = playlist.name ?: "",
                            subtitle = stringResource(R.string.label_playlist),
                            imageUrl = imageUrl(playlist),
                            onClick = { onOpenAlbum(playlist) },
                        )
                    }
                }
            }
        }
    }
}

private enum class DayPeriod { MORNING, AFTERNOON, EVENING }

// Bom dia 06:00-11:59, Boa tarde 12:00-19:59, Boa noite 20:00-05:59.
private fun periodFor(hour: Int) = when (hour) {
    in 6..11 -> DayPeriod.MORNING
    in 12..19 -> DayPeriod.AFTERNOON
    else -> DayPeriod.EVENING
}

/**
 * The part of the day for the greeting. It is recomputed when the app comes
 * back to the foreground (the screen can stay composed overnight) and also
 * while the app stays open, when a boundary (06:00, 12:00, 20:00) passes.
 */
@Composable
private fun rememberDayPeriod(): DayPeriod {
    var period by remember { mutableStateOf(periodFor(LocalTime.now().hour)) }
    val lifecycleOwner = LocalView.current.findViewTreeLifecycleOwner()
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) period = periodFor(LocalTime.now().hour)
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(period) {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val next = listOf(6, 12, 20)
            .map { today.atTime(it, 0) }
            .firstOrNull { it.isAfter(now) }
            ?: today.plusDays(1).atTime(6, 0)
        delay(Duration.between(now, next).toMillis() + 1000)
        period = periodFor(LocalTime.now().hour)
    }
    return period
}

@Composable
private fun ShelfHeader(
    title: String,
    onClick: (() -> Unit)? = null,
    /** A small text button at the right end (instead of the chevron). */
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (actionLabel != null && onAction != null) {
            Row(
                Modifier.clickable(onClick = onAction).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ti.Refresh, contentDescription = null, tint = com.jellymusic.player.ui.theme.AccentGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = com.jellymusic.player.ui.theme.AccentGreen, fontWeight = FontWeight.SemiBold)
            }
        } else if (onClick != null) {
            Icon(
                Ti.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
