package com.jellymusic.player.ui.components

import com.jellymusic.player.ui.theme.Ti

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent

/**
 * Artwork for the Álbum / Artista headers: a gradient with the title's
 * initial underneath, the real picture (when there is one) on top, all
 * clipped to [shape] and lifted with a soft shadow.
 */
@Composable
fun HeaderArt(
    title: String,
    imageUrl: String?,
    shape: Shape,
    size: androidx.compose.ui.unit.Dp,
    letterSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(size)
            .shadow(8.dp, shape)
            .clip(shape),
        contentAlignment = Alignment.Center,
    ) {
        PlaceholderArt(title, letterSize = letterSize)
        if (!imageUrl.isNullOrEmpty()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The big labelled "Reproduzir" pill used in the Álbum / Artista headers. */
@Composable
fun PlayPill(onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (enabled) AccentGreen else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .height(48.dp)
            .padding(start = 16.dp, end = 20.dp),
    ) {
        Icon(Ti.Play, contentDescription = null, tint = if (enabled) OnAccent else LocalContentColor.current, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text("Reproduzir", color = if (enabled) OnAccent else LocalContentColor.current, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
    }
}

/** 48dp round secondary action (shuffle, favourite, download). */
@Composable
fun RoundAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .requiredSize(48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
    }
}
