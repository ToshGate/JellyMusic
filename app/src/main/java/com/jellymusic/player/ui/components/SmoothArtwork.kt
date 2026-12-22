package com.jellymusic.player.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.TextUnit
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay

/**
 * Artwork that does not flash the gradient placeholder while a picture loads:
 * the previous picture stays until the new one is ready (then cross-fades),
 * and the gradient with the initial only shows when there is truly no
 * picture (no URL for a moment longer, or the load failed).
 */
@Composable
fun SmoothArtwork(
    url: String,
    title: String,
    letterSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Last picture that was successfully shown (or the requested one on first composition).
    var shownUrl by remember { mutableStateOf(url) }
    var failed by remember(url) { mutableStateOf(false) }

    // A momentarily empty URL (metadata still arriving) keeps the old picture;
    // only if it stays empty is the gradient used.
    LaunchedEffect(url) {
        if (url.isEmpty()) {
            delay(700)
            shownUrl = ""
        }
    }

    fun request(u: String) = ImageRequest.Builder(context).data(u).crossfade(true).build()

    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val noPicture = (url.isEmpty() && shownUrl.isEmpty()) || failed
        if (noPicture) {
            PlaceholderArt(title, letterSize = letterSize)
        }
        if (shownUrl.isNotEmpty() && !failed) {
            AsyncImage(
                model = request(shownUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { if (shownUrl == url) failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (url.isNotEmpty() && url != shownUrl) {
            AsyncImage(
                model = request(url),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { shownUrl = url },
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
