package com.jellyfinmusic.player.data

import android.util.Log
import com.jellyfinmusic.player.network.JellyfinApiFactory
import com.jellyfinmusic.player.network.model.AuthRequest
import com.jellyfinmusic.player.network.model.BaseItemDto
import com.jellyfinmusic.player.network.model.PlaybackProgressInfo
import com.jellyfinmusic.player.network.model.PlaybackStartInfo
import com.jellyfinmusic.player.network.model.PlaybackStopInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

private const val TAG = "JellyfinArtistAlbums"

sealed class LoginResult {
    data class Success(val session: Session) : LoginResult()
    data class Error(val message: String) : LoginResult()
}

class JellyfinRepository(
    private val sessionManager: SessionManager,
    private val apiFactory: JellyfinApiFactory,
    private val settingsManager: SettingsManager,
) {

    /** Unauthenticated client, only used to sign in. */
    suspend fun login(serverUrlRaw: String, username: String, password: String): LoginResult =
        withContext(Dispatchers.IO) {
            val normalized = apiFactory.normalizeServerUrl(serverUrlRaw)
                ?: return@withContext LoginResult.Error(
                    "O endereço do servidor tem de começar por https://",
                )
            try {
                val api = apiFactory.buildApi(normalized)
                // Sanity check the server exists before attempting auth, so
                // connection errors are reported clearly.
                val infoResponse = api.getPublicSystemInfo()
                if (!infoResponse.isSuccessful) {
                    return@withContext LoginResult.Error(
                        "Não foi possível contactar o servidor Jellyfin (HTTP ${infoResponse.code()}).",
                    )
                }
                val serverName = infoResponse.body()?.serverName ?: normalized

                val deviceId = sessionManager.deviceId
                val authHeader = "MediaBrowser Client=\"JellyfinMusic\", Device=\"Android\", " +
                    "DeviceId=\"$deviceId\", Version=\"${com.jellyfinmusic.player.BuildConfig.VERSION_NAME}\""
                val response = api.authenticateByName(authHeader, AuthRequest(username, password))
                if (response.isSuccessful) {
                    val body = response.body()!!
                    val session = Session(
                        serverUrl = normalized,
                        userId = body.user.id,
                        accessToken = body.accessToken,
                        username = body.user.name,
                        serverName = serverName,
                    )
                    sessionManager.save(session)
                    LoginResult.Success(session)
                } else if (response.code() == 401) {
                    LoginResult.Error("Utilizador ou palavra-passe incorretos.")
                } else {
                    LoginResult.Error("Falha na autenticação (HTTP ${response.code()}).")
                }
            } catch (e: java.net.UnknownHostException) {
                LoginResult.Error("Servidor não encontrado. Verifique o endereço.")
            } catch (e: javax.net.ssl.SSLException) {
                LoginResult.Error("Ligação HTTPS/TLS falhou. Verifique o certificado do servidor.")
            } catch (e: java.io.IOException) {
                LoginResult.Error("Sem ligação ao servidor. Verifique a rede.")
            } catch (e: Exception) {
                LoginResult.Error("Erro inesperado: ${e.message}")
            }
        }

    fun logout() = sessionManager.clear()

    /** Signs out of a single saved server without touching the others. */
    fun removeServer(profileId: String) = sessionManager.removeServer(profileId)

    /** Switches the active server among the ones already signed into. No
     * network call needed - the saved token for that server is reused. */
    fun switchServer(profileId: String) = sessionManager.setActive(profileId)

    val servers get() = sessionManager.serversFlow

    private fun requireSession() = sessionManager.currentSession
        ?: error("Sem sessão iniciada")

    private fun authedApi() = with(requireSession()) {
        apiFactory.buildApi(serverUrl) { sessionManager.currentSession?.accessToken }
    }

    /** Reports playback lifecycle events to the Jellyfin server - without
     * these, the server never learns anything was played at all, which
     * silently breaks both "Continua a ouvir" (needs partial-playback
     * records to exist) and "Tocadas recentemente" (needs DatePlayed to
     * actually update). All three tolerate failure silently (network
     * hiccup, server restart mid-session, no active session, etc.) - a
     * failed report shouldn't interrupt playback, it just means the
     * server's record of what's playing/was played stays a little stale
     * until the next successful call. PositionTicks is Jellyfin's own
     * unit (1 ms = 10,000 ticks), converted from our millisecond
     * positions at the call site here rather than asking every caller to
     * remember the conversion. */
    suspend fun reportPlaybackStart(itemId: String, positionMs: Long = 0L) = withContext(Dispatchers.IO) {
        runCatching {
            authedApi().reportPlaybackStart(PlaybackStartInfo(itemId = itemId, positionTicks = positionMs * 10_000))
        }
    }

    suspend fun reportPlaybackProgress(itemId: String, positionMs: Long, isPaused: Boolean) = withContext(Dispatchers.IO) {
        runCatching {
            authedApi().reportPlaybackProgress(
                PlaybackProgressInfo(itemId = itemId, positionTicks = positionMs * 10_000, isPaused = isPaused),
            )
        }
    }

    suspend fun reportPlaybackStopped(itemId: String, positionMs: Long) = withContext(Dispatchers.IO) {
        runCatching {
            authedApi().reportPlaybackStopped(PlaybackStopInfo(itemId = itemId, positionTicks = positionMs * 10_000))
        }
    }

    /** Despite the name, this is actually "Continue Listening" data (uses
     * Jellyfin's /Items/Resume endpoint - items with partial playback
     * progress), not a general play-history query. Kept as-is rather than
     * renamed to avoid touching every existing call site for a name-only
     * change - see [getRecentlyPlayedHistory] below for a genuinely
     * different, newly added "recently played" (played items regardless
     * of whether finished, sorted by when they were last played). */
    suspend fun getRecentlyPlayed(): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getResumeItems(session.userId).body()?.items ?: emptyList()
    }

    /** Genuinely "recently played", unlike [getRecentlyPlayed] above -
     * items that have been played at all (Filters=IsPlayed), regardless
     * of whether they were finished, sorted by when they were last
     * played (SortBy=DatePlayed). Used for the configurable Início shelf
     * (see HomeShelfMode). */
    suspend fun getRecentlyPlayedHistory(limit: Int = 10): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio",
            sortBy = "DatePlayed",
            sortOrder = "Descending",
            filters = "IsPlayed",
            limit = limit,
        ).body()?.items ?: emptyList()
    }

    /** Jellyfin only tracks "last played" at the individual track level,
     * not the album - confirmed via a known Jellyfin server issue
     * (playing every track in an album doesn't mark the album itself as
     * played), so asking the server directly for "albums sorted by
     * DatePlayed" wouldn't work. Built client-side instead: fetch
     * recently-played tracks (with generous headroom, since several
     * recent tracks often share the same album), derive the unique
     * album IDs in recency order, then fetch those actual album objects
     * - not the tracks themselves, which would have the wrong id/artwork
     * for "open this album" to work correctly. */
    suspend fun getRecentlyPlayedAlbums(limit: Int = 10): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        val tracks = authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio",
            sortBy = "DatePlayed",
            sortOrder = "Descending",
            filters = "IsPlayed",
            limit = limit * 5,
        ).body()?.items ?: emptyList()

        val uniqueAlbumIds = tracks.mapNotNull { it.albumId }.distinct().take(limit)
        if (uniqueAlbumIds.isEmpty()) return@withContext emptyList()

        val albums = authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "MusicAlbum",
            ids = uniqueAlbumIds.joinToString(","),
        ).body()?.items ?: emptyList()

        // The Ids-filtered query doesn't guarantee the response preserves
        // that order, so re-sort to match the actual recency order
        // derived above.
        albums.sortedBy { uniqueAlbumIds.indexOf(it.id) }
    }

    suspend fun getAlbums(parentId: String? = null, limit: Int? = 30): List<BaseItemDto> =
        withContext(Dispatchers.IO) {
            val session = requireSession()
            authedApi().getItems(
                userId = session.userId,
                parentId = parentId,
                includeItemTypes = "MusicAlbum",
                sortBy = "DateCreated",
                sortOrder = "Descending",
                limit = limit,
            ).body()?.items ?: emptyList()
        }

    /** Albums and singles by a given artist. Jellyfin doesn't treat an artist
     * as a "parent folder" of its albums - it has to be looked up via
     * ArtistIds instead of ParentId. Using ParentId here (as with a real
     * album/playlist) would incorrectly recurse into every track under the
     * artist and return them flattened instead of grouped by release.
     *
     * Jellyfin actually tracks two separate fields: "Artist" (any performing/
     * contributing artist) and "Album Artist" (who the release is filed
     * under). A soundtrack or compilation is often tagged with the band as
     * one but not the other - querying only ArtistIds silently misses those
     * albums even though they show up fine in a general search, which
     * searches both. So both filters are queried and merged here.
     *
     * A third fallback (by [artistName], a plain search term rather than an
     * id) is also merged in. This covers a case no id-based filter can:
     * Jellyfin libraries sometimes end up with two separate MusicArtist
     * records that display the same name but have different internal ids
     * (e.g. one artist tag scanned from track metadata, another from
     * album-artist metadata, never reconciled into one entry) - an album
     * can be correctly tagged with "AC/DC" on both fields and still be
     * invisible to an id-based lookup if it's actually pointing at the
     * *other* AC/DC record. Searching by name sidesteps the id mismatch
     * entirely, the same way it already works when searching manually. */
    /** Strips everything except letters and digits, lowercased - used only
     * to detect when two different MusicArtist entries are really "the
     * same artist" despite different Ids/spelling, never for exact display. */
    private fun normalizeArtistName(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

    suspend fun getAlbumsByArtist(artistId: String, artistName: String = "", limit: Int = 100): List<BaseItemDto> =
        withContext(Dispatchers.IO) {
            val session = requireSession()
            val api = authedApi()
            Log.d(TAG, "getAlbumsByArtist: artistId=$artistId artistName=\"$artistName\"")
            val byArtistDeferred = async {
                api.getItems(
                    userId = session.userId,
                    artistIds = artistId,
                    includeItemTypes = "MusicAlbum",
                    sortBy = "PremiereDate,SortName",
                    sortOrder = "Descending",
                    limit = limit,
                ).body()?.items ?: emptyList()
            }
            val byAlbumArtistDeferred = async {
                api.getItems(
                    userId = session.userId,
                    albumArtistIds = artistId,
                    includeItemTypes = "MusicAlbum",
                    sortBy = "PremiereDate,SortName",
                    sortOrder = "Descending",
                    limit = limit,
                ).body()?.items ?: emptyList()
            }
            val byNameDeferred = async {
                if (artistName.isNotBlank()) {
                    api.getItems(
                        userId = session.userId,
                        includeItemTypes = "MusicAlbum",
                        searchTerm = artistName,
                        limit = limit,
                    ).body()?.items
                        // The search term matches album titles too, not just
                        // artist name, so this result set needs a client-side
                        // check that the artist name actually appears in the
                        // album's own artist/album-artist fields before trusting it.
                        ?.filter { album ->
                            album.displayArtist.equals(artistName, ignoreCase = true) ||
                                album.artists.any { it.equals(artistName, ignoreCase = true) }
                        } ?: emptyList()
                } else {
                    emptyList()
                }
            }
            val byArtist = byArtistDeferred.await()
            val byAlbumArtist = byAlbumArtistDeferred.await()
            val byName = byNameDeferred.await()
            Log.d(
                TAG,
                "getAlbumsByArtist: byArtistIds=${byArtist.size} byAlbumArtistIds=${byAlbumArtist.size} " +
                    "byNameSearch=${byName.size} (raw name-search results before this filter would need a " +
                    "separate log if this is 0 and you expected matches)",
            )
            val direct = (byArtist + byAlbumArtist + byName).distinctBy { it.id }

            if (direct.isNotEmpty() || artistName.isBlank()) {
                Log.d(TAG, "getAlbumsByArtist: returning ${direct.size} album(s) from direct lookups, no twin search needed")
                return@withContext direct.sortedByDescending { it.productionYear ?: -1 }
            }

            // Nothing found via this artist's own Id or name. Jellyfin can end
            // up with two separate MusicArtist entries for the same real
            // artist when the name contains a character that isn't safe in a
            // folder name (e.g. "AC/DC" - a "/" can't appear in a folder, so
            // library scanning creates a sanitized "ACDC" entry alongside the
            // one derived from the actual file tags). Albums stay linked to
            // whichever entry the file tags matched, so the other one shows
            // up in the library with no albums linked to its own Id at all,
            // and searching by ITS (possibly sanitized) name doesn't find
            // them either - comparing normalized names against the full
            // artist list is what finally connects the two.
            val targetNormalized = normalizeArtistName(artistName)
            Log.d(TAG, "getAlbumsByArtist: direct lookups empty, trying twin search - normalized target=\"$targetNormalized\"")
            val allArtists = getArtists(limit = 2000)
            Log.d(TAG, "getAlbumsByArtist: fetched ${allArtists.size} artist(s) total to scan for a twin")
            val twins = allArtists.filter { it.id != artistId && normalizeArtistName(it.name ?: "") == targetNormalized }
            Log.d(
                TAG,
                "getAlbumsByArtist: found ${twins.size} twin(s): " +
                    twins.joinToString { "id=${it.id} name=\"${it.name}\"" }.ifEmpty { "(none)" },
            )
            val twinIds = twins.map { it.id }
            if (twinIds.isEmpty()) {
                return@withContext direct
            }

            val twinAlbums = twinIds.flatMap { twinId ->
                coroutineScope {
                    val a = async {
                        api.getItems(
                            userId = session.userId,
                            artistIds = twinId,
                            includeItemTypes = "MusicAlbum",
                            limit = limit,
                        ).body()?.items ?: emptyList()
                    }
                    val b = async {
                        api.getItems(
                            userId = session.userId,
                            albumArtistIds = twinId,
                            includeItemTypes = "MusicAlbum",
                            limit = limit,
                        ).body()?.items ?: emptyList()
                    }
                    a.await() + b.await()
                }
            }
            Log.d(TAG, "getAlbumsByArtist: twin search found ${twinAlbums.size} album(s) via twin Id(s) ${twinIds.joinToString()}")
            (direct + twinAlbums).distinctBy { it.id }.sortedByDescending { it.productionYear ?: -1 }
        }

    /** Uses Jellyfin's dedicated /Artists endpoint rather than the generic
     * /Items?IncludeItemTypes=MusicArtist query - confirmed by testing that
     * the generic query can miss artists that only exist as metadata
     * references on albums/tracks (e.g. a real "AC/DC" whose file tags say
     * "AC/DC", alongside a separate folder-derived "ACDC" entry with no
     * albums of its own, since "/" isn't allowed in a folder name) - the
     * dedicated endpoint is what actually surfaces both. */
    suspend fun getArtists(parentId: String? = null, limit: Int? = 30, sortBy: String = "SortName"): List<BaseItemDto> =
        withContext(Dispatchers.IO) {
            val session = requireSession()
            authedApi().getArtistsEndpoint(
                userId = session.userId,
                parentId = parentId,
                sortBy = sortBy,
                limit = limit,
            ).body()?.items ?: emptyList()
        }

    suspend fun getPlaylists(limit: Int? = 30): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Playlist",
            sortBy = "SortName",
            limit = limit,
        ).body()?.items ?: emptyList()
    }

    /** Favorites are always read back from the server - nothing is cached
     * locally as the source of truth, so this reflects reality even if the
     * user favorited something from another device or Jellyfin Web. */
    suspend fun getFavorites(limit: Int? = 40): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio,MusicAlbum",
            filters = "IsFavorite",
            sortBy = "SortName",
            limit = limit,
        ).body()?.items ?: emptyList()
    }

    /** Toggles the favorite flag for [itemId] on the server and returns the
     * new state. Throws on network/HTTP failure so the caller can revert an
     * optimistic UI update. */
    suspend fun setFavorite(itemId: String, favorite: Boolean): Boolean = withContext(Dispatchers.IO) {
        val session = requireSession()
        val response = if (favorite) {
            authedApi().addFavorite(session.userId, itemId)
        } else {
            authedApi().removeFavorite(session.userId, itemId)
        }
        if (!response.isSuccessful) {
            error("Falha ao atualizar favorito (HTTP ${response.code()})")
        }
        favorite
    }

    suspend fun getTracksForAlbum(albumId: String): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        val items = authedApi().getItems(
            userId = session.userId,
            parentId = albumId,
            includeItemTypes = "Audio",
            // Asking Jellyfin to sort by IndexNumber alone doesn't account
            // for multi-disc albums - disc 2 track 1 could sort before disc
            // 1 track 3 if the server only compares track numbers. Also
            // re-sorted client-side below as a safety net regardless of
            // what the server actually returns, since this order is what
            // "play all" plays back, not just what's displayed.
            sortBy = "ParentIndexNumber,IndexNumber",
        ).body()?.items ?: emptyList()
        items.sortedWith(compareBy({ it.parentIndexNumber ?: 1 }, { it.indexNumber ?: 0 }))
    }

    /** Every track across a list of albums, fetched concurrently for speed
     * but returned concatenated in the given album order (album 1's tracks,
     * then album 2's, etc.) - what "play this artist" needs for sequential
     * playback across their whole discography. */
    /** Every track across a list of albums, fetched concurrently for speed
     * but returned concatenated in the given album order (album 1's tracks,
     * then album 2's, etc.) - what "play this artist" needs for sequential
     * playback across their whole discography.
     *
     * Each album is fetched defensively: a single network hiccup (a
     * timeout, a dropped connection, etc.) on any one album used to
     * propagate straight through awaitAll() uncaught and crash the whole
     * app - now it's swallowed and that album is silently skipped instead,
     * since one missing album's tracks is a far smaller problem than the
     * entire "play all" feature taking the app down with it. */
    suspend fun getAllTracksForAlbums(albumIds: List<String>): List<BaseItemDto> = coroutineScope {
        albumIds
            .map { id -> async { runCatching { getTracksForAlbum(id) }.getOrDefault(emptyList()) } }
            .awaitAll()
            .flatten()
    }

    /** All tracks across every album in [genre], fetched in a single query
     * and shuffled client-side over the complete set - same proven
     * pattern as [getAllTracksShuffled] below (see its own doc comment
     * for why client-side shuffle over one big fetch, not server-side
     * random sort), just scoped to one genre instead of the whole
     * library. Fixes genre shuffle-play grouping all of one album's
     * tracks together before moving to the next album (previously
     * fetched and shuffled per-album via [getAllTracksForAlbums]) -
     * fetching everything in one request and shuffling the whole result
     * gives a genuine cross-album shuffle instead. */
    suspend fun getAllTracksForGenre(genre: String, limit: Int = 2000): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio",
            genres = genre,
            sortBy = "SortName",
            limit = limit,
        ).body()?.items ?: emptyList()
    }

    /** Same fix as [getAllTracksForGenre] above, for an artist's shuffled
     * "play all" instead of a genre's. */
    suspend fun getAllTracksForArtist(artistId: String, limit: Int = 2000): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio",
            artistIds = artistId,
            sortBy = "SortName",
            limit = limit,
        ).body()?.items ?: emptyList()
    }

    /** Every track in the library, shuffled client-side over the complete
     * set - a genuine shuffle across everything (not clustered by album,
     * unlike fetching album by album and shuffling each one separately).
     *
     * Investigated and ruled out as fixable client-side: fetching this
     * many full items just takes a few seconds on a real library (~2250
     * tracks measured at 4.7-6.1s consistently), regardless of whether the
     * server does the sorting (SortBy=Random), a normal indexed sort
     * (SortBy=SortName), or whether the UserData field is requested at
     * all - none of those changed the timing meaningfully. It's server-
     * side cost preparing/serializing that many full items, not something
     * this app can work around without a fundamentally different approach
     * (e.g. silently prefetching this in the background before the user
     * asks for it, which has its own cost - unsolicited network use).
     *
     * Limit standardized to 2000 (was 5000) to match
     * getAllTracksForGenre/getAllTracksForArtist below, and because
     * raising or removing it would only make the delay above worse - it
     * scales with how many items get fetched/serialized, not with how
     * they're sorted. 2000 was judged plenty for a shuffled session in
     * practice. */
    suspend fun getAllTracksShuffled(limit: Int = 2000): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio",
            sortBy = "SortName",
            limit = limit,
        ).body()?.items?.shuffled() ?: emptyList()
    }

    /** Every music genre in the library, alphabetically - used for the
     * Procurar screen's default (blank query) browse-by-genre view. Uses
     * the dedicated /MusicGenres endpoint: the generic Items query with
     * IncludeItemTypes=MusicGenre silently returns nothing unless a
     * music-library ParentId is also supplied, which this sidesteps. */
    suspend fun getMusicGenres(): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getMusicGenres(userId = session.userId).body()?.items ?: emptyList()
    }

    suspend fun getAlbumsByGenre(genre: String, limit: Int = 60): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "MusicAlbum",
            genres = genre,
            sortBy = "SortName",
            limit = limit,
        ).body()?.items ?: emptyList()
    }

    suspend fun search(term: String): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio,MusicAlbum,MusicArtist",
            searchTerm = term,
            limit = 40,
        ).body()?.items ?: emptyList()
    }

    fun imageUrl(itemId: String, tag: String?): String {
        val session = sessionManager.currentSession ?: return ""
        return apiFactory.buildImageUrl(session.serverUrl, itemId, tag)
    }

    /** Fallback chain: the item's own art if it has one, otherwise the
     * album's, otherwise the artist's - shared between playback (now
     * playing artwork) and downloads (so a downloaded track can cache its
     * artwork locally too). */
    fun resolveArtworkUrl(item: BaseItemDto): String {
        val artistImageId = item.artistItems.firstOrNull()?.id
        return when {
            item.hasPrimaryImage -> imageUrl(item.id, item.imageTags["Primary"])
            item.albumId != null -> imageUrl(item.albumId, null)
            artistImageId != null -> imageUrl(artistImageId, null)
            else -> ""
        }
    }

    fun streamUrl(itemId: String): String {
        val session = sessionManager.currentSession ?: return ""
        val maxBitrate = settingsManager.current.playbackQuality.maxBitrateBps
        return apiFactory.buildStreamUrl(session.serverUrl, session.userId, itemId, session.accessToken, maxBitrate)
    }

    /** See [JellyfinApiFactory.buildCastStreamUrl] - forces a single known
     * format so the MIME type declared to the Cast receiver is always
     * correct. */
    fun castStreamUrl(itemId: String): String {
        val session = sessionManager.currentSession ?: return ""
        return apiFactory.buildCastStreamUrl(session.serverUrl, session.userId, itemId, session.accessToken)
    }

    /** URL for permanently saving a track's original file - see [JellyfinApiFactory.buildDownloadUrl]. */
    fun downloadUrl(itemId: String): String {
        val session = sessionManager.currentSession ?: return ""
        return apiFactory.buildDownloadUrl(session.serverUrl, itemId, session.accessToken)
    }

    /** Full item detail including MediaSources (path/bitrate/size), for the
     * "Informações da música" dialog. */
    suspend fun getItemDetails(itemId: String): BaseItemDto? = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItemDetails(session.userId, itemId).body()
    }

    /** Creates a brand new playlist containing just this one track. */
    suspend fun createPlaylistWithTrack(name: String, itemId: String): Boolean = withContext(Dispatchers.IO) {
        val session = requireSession()
        val response = authedApi().createPlaylist(
            com.jellyfinmusic.player.network.model.CreatePlaylistRequest(
                name = name,
                ids = listOf(itemId),
                userId = session.userId,
            ),
        )
        response.isSuccessful
    }

    /** Adds a track to an existing playlist. */
    suspend fun addToPlaylist(playlistId: String, itemId: String): Boolean = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().addToPlaylist(playlistId, itemId, session.userId).isSuccessful
    }

    /** Tracks inside a playlist, including each entry's PlaylistItemId -
     * needed instead of [getTracksForAlbum] whenever the caller might need
     * to remove a track from the playlist afterwards. */
    suspend fun getPlaylistItems(playlistId: String): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getPlaylistItems(playlistId, session.userId).body()?.items ?: emptyList()
    }

    suspend fun removeFromPlaylist(playlistId: String, playlistItemId: String): Boolean = withContext(Dispatchers.IO) {
        authedApi().removeFromPlaylist(playlistId, playlistItemId).isSuccessful
    }

    suspend fun deletePlaylist(playlistId: String): Boolean = withContext(Dispatchers.IO) {
        authedApi().deleteItem(playlistId).isSuccessful
    }
}
