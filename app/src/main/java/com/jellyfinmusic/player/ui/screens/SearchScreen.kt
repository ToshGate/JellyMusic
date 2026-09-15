package com.jellyfinmusic.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jellyfinmusic.player.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.ui.components.LibraryCard
import com.jellyfinmusic.player.ui.components.LibraryTile
import com.jellyfinmusic.player.ui.theme.AccentGreen
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(
    imageUrl: (BaseItemDto) -> String,
    onSearch: suspend (String) -> List<BaseItemDto>,
    onOpenResult: (BaseItemDto) -> Unit,
    onLoadGenres: suspend () -> List<BaseItemDto> = { emptyList() },
    onLoadGenreAlbums: suspend (String) -> List<BaseItemDto> = { emptyList() },
    onPlayGenre: (genreName: String, albums: List<BaseItemDto>, shuffled: Boolean) -> Unit = { _, _, _ -> },
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    var genres by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var genresLoading by remember { mutableStateOf(true) }
    var selectedGenre by remember { mutableStateOf<BaseItemDto?>(null) }
    var genreAlbums by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var genreAlbumsLoading by remember { mutableStateOf(false) }

    // Hoisted here rather than left as each LazyVerticalGrid's own default
    // state: the genre grid and the per-genre album grid are two branches of
    // the same if/else below, so leaving a genre and coming back removes and
    // re-adds that branch from composition - without hoisting, that reset
    // the scroll position back to the top every time.
    val genresGridState = rememberLazyGridState()
    val genreAlbumsGridState = rememberLazyGridState()

    // Registered here (deeper in composition than the root's own back
    // handling) so it takes priority: leaving a genre steps back to the
    // genre grid first, instead of immediately falling through to the app's
    // own tab-switch/exit back handling.
    BackHandler(enabled = selectedGenre != null) { selectedGenre = null }

    LaunchedEffect(Unit) {
        genresLoading = true
        genres = onLoadGenres().sortedBy { it.name?.lowercase() }
        genresLoading = false
    }

    LaunchedEffect(query) {
        if (query.length < 2) {
            results = emptyList()
            return@LaunchedEffect
        }
        loading = true
        delay(350) // debounce
        results = onSearch(query)
        loading = false
    }

    LaunchedEffect(selectedGenre) {
        val genre = selectedGenre ?: return@LaunchedEffect
        genreAlbumsLoading = true
        genreAlbums = onLoadGenreAlbums(genre.name ?: "")
        genreAlbumsLoading = false
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(stringResource(R.string.search_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))

        if (query.length >= 2) {
            // Normal search results take over as soon as there's a real query.
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            val noResults = !loading && results.isEmpty()
            if (noResults) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.search_no_results),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 100.dp)) {
                    items(results, key = { it.id }) { item ->
                        LibraryTile(
                            title = item.name ?: "",
                            imageUrl = imageUrl(item),
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                            onClick = { onOpenResult(item) },
                        )
                    }
                }
            }
        } else if (selectedGenre != null) {
            // Browsing albums inside one genre.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                IconButton(onClick = { selectedGenre = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.search_back_to_genres))
                }
                Text(
                    selectedGenre?.name ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onPlayGenre(selectedGenre?.name ?: "", genreAlbums, false) },
                    enabled = genreAlbums.isNotEmpty(),
                    modifier = Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(AccentGreen),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.genre_play), tint = androidx.compose.ui.graphics.Color.Black)
                }
                Spacer(Modifier.width(8.dp))
                OutlinedIconButton(
                    onClick = { onPlayGenre(selectedGenre?.name ?: "", genreAlbums, true) },
                    enabled = genreAlbums.isNotEmpty(),
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = stringResource(R.string.genre_shuffle))
                }
            }
            if (genreAlbumsLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (genreAlbums.isEmpty()) {
                Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.search_no_albums_in_genre), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    state = genreAlbumsGridState,
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 100.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(genreAlbums, key = { it.id }) { album ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            LibraryCard(
                                title = album.name ?: "",
                                subtitle = album.displayArtist,
                                imageUrl = imageUrl(album),
                                onClick = { onOpenResult(album) },
                            )
                        }
                    }
                }
            }
        } else {
            // Default (blank query): browse by genre, alphabetically, 3 per row.
            if (genresLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (genres.isEmpty()) {
                Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.search_no_genres), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    state = genresGridState,
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 100.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(genres, key = { it.id }) { genre ->
                        GenreChip(name = genre.name ?: "", onClick = { selectedGenre = genre })
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreChip(name: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AccentGreen.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
