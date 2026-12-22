package com.jellymusic.player.ui.components

import com.jellymusic.player.ui.theme.Ti

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** Small horizontal tile: square art on the left, title on the right - as seen in the reference screenshot's grid. */
@Composable
fun LibraryTile(
    title: String,
    imageUrl: String,
    modifier: Modifier = Modifier,
    // Artists: the picture sits inside a circle (with some room around it)
    // instead of filling the left end of the tile.
    circularArt: Boolean = false,
    // Albums in lists: rounded square inset with room around, not clipped by the tile corner.
    insetArt: Boolean = false,
    // Second, smaller line under the title (a podcast episode's show).
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .shadow(3.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = if (circularArt) {
                Modifier.padding(start = 8.dp).size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
            } else if (insetArt) {
                Modifier.padding(start = 8.dp).size(48.dp).clip(RoundedCornerShape(10.dp))
            } else {
                Modifier.size(56.dp)
            },
            contentAlignment = Alignment.Center,
        ) {
            PlaceholderArt(title, letterSize = 22.sp)
            if (imageUrl.isNotEmpty()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = if (subtitle != null) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Vertical card: large square art on top, title + subtitle below - used in horizontal shelves. */
@Composable
fun LibraryCard(
    title: String,
    subtitle: String?,
    imageUrl: String,
    modifier: Modifier = Modifier,
    circular: Boolean = false,
    isFavorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    // Grid layout: the card takes the width of its cell and the art is a
    // square of that width (shelves keep the fixed 96 dp card).
    fillWidth: Boolean = false,
    centerText: Boolean = false,
    titleLines: Int = 1,
    titleSize: TextUnit = TextUnit.Unspecified,
    subtitleSize: TextUnit = TextUnit.Unspecified,
    letterSize: TextUnit = 36.sp,
    // Small accent check in the corner: something from this item is downloaded.
    downloaded: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(96.dp))
            .clickable(onClick = onClick),
    ) {
        val artShape = if (circular) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(16.dp)
        Box(
            modifier = (if (fillWidth) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.size(96.dp))
                .shadow(4.dp, artShape)
                .clip(artShape),
            contentAlignment = Alignment.Center,
        ) {
            PlaceholderArt(title, letterSize = letterSize)
            if (imageUrl.isNotEmpty()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (downloaded) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(com.jellymusic.player.ui.theme.AccentGreen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Ti.Check,
                        contentDescription = "Transferido",
                        tint = com.jellymusic.player.ui.theme.OnAccent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            if (isFavorite != null && onToggleFavorite != null) {
                androidx.compose.material3.IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(28.dp)
                        // A soft radial fade rather than a flat, hard-edged
                        // circle - keeps the heart legible over any artwork
                        // color without looking like a pasted-on shadow.
                        .background(
                            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                            ),
                        ),
                ) {
                    Icon(
                        if (isFavorite) Ti.HeartFilled else Ti.Heart,
                        contentDescription = if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                        tint = if (isFavorite) com.jellymusic.player.ui.theme.FavoriteRed else Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontSize = titleSize,
            fontWeight = if (fillWidth && !centerText) FontWeight.Bold else null,
            lineHeight = if (titleSize != TextUnit.Unspecified) (titleSize.value + 3).sp else TextUnit.Unspecified,
            textAlign = if (centerText) TextAlign.Center else null,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            modifier = if (centerText) Modifier.fillMaxWidth() else Modifier,
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = subtitleSize,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
