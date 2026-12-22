package com.jellymusic.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.ui.RediscoverCard
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent
import com.jellymusic.player.ui.theme.Ti

/** The "Redescobrir" row at the top of Início: a carousel of suggestion cards
 * (albums, playlists and tracks), each tagged with why it is there. */
@Composable
fun RediscoverRow(
    cards: List<RediscoverCard>,
    imageUrl: (BaseItemDto) -> String,
    onOpen: (BaseItemDto) -> Unit,
    onPlay: (BaseItemDto) -> Unit,
    onShuffle: () -> Unit,
    header: @Composable (title: String, onAction: () -> Unit) -> Unit,
) {
    header("Redescobrir", onShuffle)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(cards, key = { it.item.id }) { card ->
            RediscoverCardView(card, imageUrl(card.item), onClick = { onOpen(card.item) }, onPlay = { onPlay(card.item) })
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun RediscoverCardView(card: RediscoverCard, imageUrl: String, onClick: () -> Unit, onPlay: () -> Unit) {
    val item = card.item
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .width(150.dp)
            .shadow(2.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            PlaceholderArt(item.name ?: "", letterSize = 40.sp)
            if (imageUrl.isNotEmpty()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                card.reason.chip,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(AccentGreen)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Ti.Play, contentDescription = "Reproduzir", tint = OnAccent, modifier = Modifier.size(18.dp))
            }
        }
        Text(
            item.name ?: "",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp),
        )
        val kind = when (item.type) {
            "Playlist" -> "Lista"
            "Audio" -> "Faixa"
            else -> "Álbum"
        }
        val artist = item.displayArtist
        Text(
            if (item.type == "Playlist" || artist.isEmpty()) kind else "$kind · $artist",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
