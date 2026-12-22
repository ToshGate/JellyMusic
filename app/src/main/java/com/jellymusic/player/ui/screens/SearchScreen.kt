package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import com.jellymusic.player.ui.LocalBottomInset
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jellymusic.player.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.ui.components.LibraryCard
import com.jellymusic.player.ui.components.LibraryTile
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent
import kotlinx.coroutines.delay

/**
 * Everything Procurar shows that must survive opening a result and coming
 * back: the root keeps one of these (this screen is disposed when another
 * screen is pushed on top of it), so the query, the results, the chosen
 * genre and the scroll positions are all still there on return.
 */
@Stable
class SearchUiState {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<BaseItemDto>>(emptyList())
    /** The query [results] belong to, so coming back does not search again. */
    var resultsFor by mutableStateOf("")
    var genres by mutableStateOf<List<BaseItemDto>>(emptyList())
    var genresLoaded by mutableStateOf(false)
    var selectedGenre by mutableStateOf<BaseItemDto?>(null)
    var genreAlbums by mutableStateOf<List<BaseItemDto>>(emptyList())
    var genreAlbumsFor by mutableStateOf<String?>(null)
    val resultsListState = LazyListState()
    val genresGridState = LazyGridState()
    val genreAlbumsGridState = LazyGridState()

    /** Back to an empty Procurar (used when the user leaves the tab). */
    fun reset() {
        query = ""
        results = emptyList()
        resultsFor = ""
        selectedGenre = null
        genreAlbums = emptyList()
        genreAlbumsFor = null
    }
}

@Composable
private fun SearchSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
}

@Composable
fun SearchScreen(
    ui: SearchUiState,
    imageUrl: (BaseItemDto) -> String,
    onSearch: suspend (String) -> List<BaseItemDto>,
    onOpenResult: (BaseItemDto) -> Unit,
    onLoadGenres: suspend () -> List<BaseItemDto> = { emptyList() },
    onLoadGenreAlbums: suspend (String) -> List<BaseItemDto> = { emptyList() },
    onPlayGenre: (genreName: String, albums: List<BaseItemDto>, shuffled: Boolean) -> Unit = { _, _, _ -> },
) {
    var loading by remember { mutableStateOf(false) }
    var genresLoading by remember { mutableStateOf(!ui.genresLoaded) }
    var genreAlbumsLoading by remember { mutableStateOf(false) }

    // Registered here (deeper in composition than the root's own back
    // handling) so it takes priority: leaving a genre steps back to the
    // genre grid first, instead of immediately falling through to the app's
    // own tab-switch/exit back handling.
    BackHandler(enabled = ui.selectedGenre != null) { ui.selectedGenre = null }

    LaunchedEffect(Unit) {
        if (ui.genresLoaded) return@LaunchedEffect
        genresLoading = true
        ui.genres = loadOrEmpty { onLoadGenres().sortedBy { g -> g.name?.lowercase() } }
        ui.genresLoaded = true
        genresLoading = false
    }

    LaunchedEffect(ui.query) {
        val q = ui.query
        if (q.length < 2) {
            ui.results = emptyList()
            ui.resultsFor = ""
            return@LaunchedEffect
        }
        // Back from a result: these are already the results of this query.
        if (q == ui.resultsFor) return@LaunchedEffect
        loading = true
        delay(350) // debounce
        ui.results = loadOrEmpty { onSearch(q) }
        ui.resultsFor = q
        loading = false
    }

    LaunchedEffect(ui.selectedGenre) {
        val genre = ui.selectedGenre ?: return@LaunchedEffect
        if (ui.genreAlbumsFor == genre.id) return@LaunchedEffect
        genreAlbumsLoading = true
        ui.genreAlbums = loadOrEmpty { onLoadGenreAlbums(genre.name ?: "") }
        ui.genreAlbumsFor = genre.id
        genreAlbumsLoading = false
    }

    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
        Text(
            stringResource(R.string.search_title),
            style = MaterialTheme.typography.headlineMedium,
            fontSize = 26.sp,
            modifier = Modifier.padding(bottom = 14.dp),
        )
        // Pill-shaped field on a white surface with a soft shadow.
        val fieldShape = RoundedCornerShape(26.dp)
        OutlinedTextField(
            value = ui.query,
            onValueChange = { ui.query = it },
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = { Icon(Ti.Search, contentDescription = null) },
            trailingIcon = {
                if (ui.query.isNotEmpty()) {
                    IconButton(onClick = { ui.query = "" }) {
                        Icon(Ti.Close, contentDescription = stringResource(R.string.search_clear))
                    }
                }
            },
            singleLine = true,
            shape = fieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = AccentGreen,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .shadow(2.dp, fieldShape),
        )
        Spacer(Modifier.height(18.dp))

        if (ui.query.length >= 2) {
            // Normal search results take over as soon as there's a real query.
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            val noResults = !loading && ui.results.isEmpty()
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
                LazyColumn(state = ui.resultsListState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = LocalBottomInset.current)) {
                    // Music as before; podcasts (shows, then episodes) after it,
                    // each under its own small heading.
                    val shows = ui.results.filter { it.type == "Series" }
                    val episodes = ui.results.filter { it.type == "Episode" }
                    val music = ui.results.filter { it.type != "Series" && it.type != "Episode" }
                    items(music, key = { it.id }) { item ->
                        LibraryTile(
                            title = item.name ?: "",
                            imageUrl = imageUrl(item),
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                            circularArt = item.type == "MusicArtist",
                            insetArt = item.type != "MusicArtist",
                            onClick = { onOpenResult(item) },
                        )
                    }
                    if (shows.isNotEmpty()) {
                        item(key = "podcasts-header") { SearchSectionTitle(stringResource(R.string.search_section_podcasts)) }
                        items(shows, key = { it.id }) { item ->
                            LibraryTile(
                                title = item.name ?: "",
                                imageUrl = imageUrl(item),
                                modifier = Modifier.fillMaxWidth().height(64.dp),
                                circularArt = true,
                                onClick = { onOpenResult(item) },
                            )
                        }
                    }
                    if (episodes.isNotEmpty()) {
                        item(key = "episodes-header") { SearchSectionTitle("Episódios") }
                        items(episodes, key = { it.id }) { item ->
                            LibraryTile(
                                title = item.name ?: "",
                                subtitle = listOfNotNull(item.seriesName, if (item.hasVideo) "vídeo" else "áudio").joinToString(" · "),
                                imageUrl = imageUrl(item),
                                modifier = Modifier.fillMaxWidth().height(64.dp),
                                insetArt = true,
                                onClick = { onOpenResult(item) },
                            )
                        }
                    }
                }
            }
        } else if (ui.selectedGenre != null) {
            // Browsing albums inside one genre.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                IconButton(onClick = { ui.selectedGenre = null }) {
                    Icon(Ti.ArrowLeft, contentDescription = stringResource(R.string.search_back_to_genres))
                }
                Text(
                    ui.selectedGenre?.name ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onPlayGenre(ui.selectedGenre?.name ?: "", ui.genreAlbums, false) },
                    enabled = ui.genreAlbums.isNotEmpty(),
                    modifier = Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(AccentGreen),
                ) {
                    Icon(Ti.Play, contentDescription = stringResource(R.string.genre_play), tint = OnAccent)
                }
                Spacer(Modifier.width(8.dp))
                OutlinedIconButton(
                    onClick = { onPlayGenre(ui.selectedGenre?.name ?: "", ui.genreAlbums, true) },
                    enabled = ui.genreAlbums.isNotEmpty(),
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Ti.Shuffle, contentDescription = stringResource(R.string.genre_shuffle))
                }
            }
            if (genreAlbumsLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (ui.genreAlbums.isEmpty()) {
                Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.search_no_albums_in_genre), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    state = ui.genreAlbumsGridState,
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = LocalBottomInset.current),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(ui.genreAlbums, key = { it.id }) { album ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            LibraryCard(
                                title = album.name ?: "",
                                subtitle = album.displayArtist,
                                imageUrl = imageUrl(album),
                                fillWidth = true,
                                titleLines = 2,
                                titleSize = 13.sp,
                                subtitleSize = 11.sp,
                                letterSize = 34.sp,
                                onClick = { onOpenResult(album) },
                            )
                        }
                    }
                }
            }
        } else {
            // Default (blank query): browse by genre, alphabetically, 2 per row.
            Text(
                stringResource(R.string.search_explore_genres),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            if (genresLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (ui.genres.isEmpty()) {
                Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.search_no_genres), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    state = ui.genresGridState,
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = LocalBottomInset.current),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(ui.genres, key = { it.id }) { genre ->
                        GenreChip(name = genre.name ?: "", onClick = { ui.selectedGenre = genre })
                    }
                }
            }
        }
    }
}

// Dark-to-light diagonal gradients for the genre tiles; a genre always gets
// the same one (picked from its name).
private val genreGradients = listOf(
    Color(0xFF7C2D12) to Color(0xFFEA580C),
    Color(0xFF1E3A8A) to Color(0xFF3B82F6),
    Color(0xFF6D28D9) to Color(0xFFA78BFA),
    Color(0xFFB45309) to Color(0xFFF59E0B),
    Color(0xFFBE185D) to Color(0xFFF472B6),
    Color(0xFF0E7490) to Color(0xFF22D3EE),
    Color(0xFF4338CA) to Color(0xFF818CF8),
    Color(0xFF7F1D1D) to Color(0xFFDC2626),
    Color(0xFF065F46) to Color(0xFF10B981),
    Color(0xFF334155) to Color(0xFF64748B),
    Color(0xFF15803D) to Color(0xFF84CC16),
    Color(0xFF9A3412) to Color(0xFFFB923C),
    Color(0xFFC026D3) to Color(0xFFF0ABFC),
    Color(0xFF991B1B) to Color(0xFFF87171),
    Color(0xFF0F766E) to Color(0xFF2DD4BF),
)

@Composable
private fun GenreChip(name: String, onClick: () -> Unit) {
    val (from, to) = genreGradients[Math.floorMod(name.trim().lowercase().hashCode(), genreGradients.size)]
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .shadow(4.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(from, to)))
            .clickable(onClick = onClick),
    ) {
        // Decorative ring in the top-right corner.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 24.dp, y = (-24).dp)
                .size(80.dp)
                .border(12.dp, Color.White.copy(alpha = 0.2f), CircleShape),
        )
        Text(
            name,
            style = MaterialTheme.typography.titleMedium.copy(
                shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 6f),
            ),
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        )
    }
}

/** Runs [load], returning an empty list instead of crashing the screen if
 * it fails (e.g. no network connection, server unreachable) - used for
 * every network call this screen makes, none of which should be able to
 * take the whole app down just because the request couldn't complete.
 * Explicitly re-throws [kotlinx.coroutines.CancellationException] rather
 * than swallowing it like a plain `runCatching { }.getOrDefault(...)`
 * would - this runs inside a `LaunchedEffect` restarted on every
 * keystroke/selection change, so a *cancelled* (superseded) call needs to
 * actually stop, not keep running to completion and overwrite a newer,
 * still-relevant result with a stale empty one. */
private suspend fun <T> loadOrEmpty(load: suspend () -> List<T>): List<T> =
    try {
        load()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }
