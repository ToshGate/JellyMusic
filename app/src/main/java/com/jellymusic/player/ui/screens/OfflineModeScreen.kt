package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import com.jellymusic.player.ui.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.components.PlayPill
import com.jellymusic.player.ui.components.RoundAction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jellymusic.player.download.DownloadRecord
import com.jellymusic.player.download.DownloadStatus
import com.jellymusic.player.ui.components.LibraryCard
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent

enum class OfflineTab { ARTISTS, ALBUMS }

/** A "for when there's no connection at all" browsing screen: unlike
 * Transferências (which is about *managing* downloads - status, removing
 * them), this is about *listening* to what's already downloaded - grouped
 * into albums and artists and laid out the same way as the online
 * Biblioteca (same grid, same card component), rather than the plain flat
 * list this used to be, so moving between online and offline browsing
 * doesn't feel like a different, more basic app. Built entirely from the
 * local download registry - no network call anywhere in this screen or
 * the album/artist detail screens it opens into. */
@Composable
fun OfflineModeScreen(
    downloads: List<DownloadRecord>,
    onOpenAlbum: (OfflineAlbumGroup) -> Unit,
    onOpenArtist: (OfflineArtistGroup) -> Unit,
    onPlayAll: () -> Unit,
    onPlayShuffled: () -> Unit,
    selectedTab: OfflineTab = OfflineTab.ARTISTS,
    onTabSelected: (OfflineTab) -> Unit = {},
    onBack: (() -> Unit)? = null,
    title: String = "Modo offline",
    // Hoisted by the caller: this screen is disposed when an album/artist is
    // opened, so remembering the scroll here would always reset it.
    albumsGridState: androidx.compose.foundation.lazy.grid.LazyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(),
    artistsGridState: androidx.compose.foundation.lazy.grid.LazyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(),
) {
    val albums = groupDownloadsByAlbum(downloads)
    val artists = groupDownloadsByArtist(downloads)

    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Ti.ArrowLeft, contentDescription = "Voltar")
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
        }

        if (albums.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Ainda não tens música transferida para ouvir offline.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayPill(onClick = onPlayAll)
            RoundAction(Ti.Shuffle, "Reproduzir aleatoriamente", onPlayShuffled)
            val total = downloads.count { it.status == DownloadStatus.COMPLETED }
            Text(
                "$total música(s)\ntransferida(s)",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        // Artistas | Álbuns as pills, same look as in the Biblioteca.
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OfflineTabPill("Artistas", selectedTab == OfflineTab.ARTISTS) { onTabSelected(OfflineTab.ARTISTS) }
            OfflineTabPill("Álbuns", selectedTab == OfflineTab.ALBUMS) { onTabSelected(OfflineTab.ALBUMS) }
        }

        LazyVerticalGrid(
            state = if (selectedTab == OfflineTab.ALBUMS) albumsGridState else artistsGridState,
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = LocalBottomInset.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            when (selectedTab) {
                // The first track's id: unique per album group by construction, unlike
                // name + artist (two different albums can share both).
                OfflineTab.ALBUMS -> items(albums, key = { it.tracks.first().itemId }) { album ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        LibraryCard(
                            title = album.name,
                            subtitle = album.artist,
                            imageUrl = album.artworkPath ?: "",
                            fillWidth = true,
                            titleSize = 13.sp,
                            subtitleSize = 12.sp,
                            letterSize = 34.sp,
                            onClick = { onOpenAlbum(album) },
                        )
                    }
                }
                OfflineTab.ARTISTS -> items(artists, key = { it.name }) { artist ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        LibraryCard(
                            title = artist.name,
                            subtitle = null,
                            imageUrl = artist.artistArtworkPath ?: "",
                            circular = true,
                            fillWidth = true,
                            centerText = true,
                            titleSize = 13.sp,
                            letterSize = 34.sp,
                            onClick = { onOpenArtist(artist) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineTabPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (selected) AccentGreen else MaterialTheme.colorScheme.surface)
            .then(if (selected) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) OnAccent else MaterialTheme.colorScheme.onSurface,
        )
    }
}
