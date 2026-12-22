package com.jellymusic.player.data

import com.jellymusic.player.util.AppLog
import com.jellymusic.player.network.JellyfinApiFactory
import com.jellymusic.player.network.model.AuthRequest
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.network.model.PlaybackProgressInfo
import com.jellymusic.player.network.model.PlaybackStartInfo
import com.jellymusic.player.network.model.PlaybackStopInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

private const val TAG = "JellyfinArtistAlbums"

/** How many tracks a server-side "play random" asks for. */
const val RANDOM_QUEUE_LIMIT = 500

/** How long a PlaybackInfo answer is reused before the server is asked again.
 * Not a server rule (the server stores nothing about the answer) - a safety
 * margin, copied from Jellify, since the answer carries a PlaySessionId and,
 * for transcodes, a URL tied to it. */
const val PLAYBACK_INFO_TTL_MS = 5 * 60_000L

/** How the server said a track will be played (answer of PlaybackInfo). */
data class ResolvedStream(
    val url: String,
    /** True when [url] is an HLS playlist (needs the HLS MIME type). */
    val isHls: Boolean,
    val playSessionId: String?,
    /** "DirectPlay" (the file as is) or "Transcode". */
    val playMethod: String,
    /** The quality ceiling this answer was asked for (null = Automático). */
    val maxBitrateBps: Int?,
    val resolvedAtMs: Long,
)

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
                val authHeader = "MediaBrowser Client=\"JellyMusic\", Device=\"Android\", " +
                    "DeviceId=\"$deviceId\", Version=\"${com.jellymusic.player.BuildConfig.VERSION_NAME}\""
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
        val stream = activeStream(itemId)
        runCatching {
            authedApi().reportPlaybackStart(
                PlaybackStartInfo(
                    itemId = itemId,
                    positionTicks = positionMs * 10_000,
                    playMethod = stream?.playMethod ?: "DirectPlay",
                    playSessionId = stream?.playSessionId,
                ),
            )
        }
    }

    /** Jellyfin keeps an episode marked as watched while it is heard again (its play state
     * only changes when it ends), so one being heard would still show as watched. Called
     * before the playback is reported: if the server has it as watched, it is unmarked
     * (it is marked again by itself when it ends). */
    suspend fun unmarkEpisodeIfWatched(itemId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val session = requireSession()
            val watched = authedApi().getItemDetails(session.userId, itemId).body()?.userData?.played == true
            if (watched) authedApi().markUnplayed(session.userId, itemId)
        }
    }

    /** Where each item was last reported to be (progress / stop), so starting it
     * again can resume at once, without asking the server first. */
    private val lastPositionsMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun lastKnownPositionMs(itemId: String): Long? = lastPositionsMs[itemId]

    suspend fun reportPlaybackProgress(itemId: String, positionMs: Long, isPaused: Boolean) = withContext(Dispatchers.IO) {
        lastPositionsMs[itemId] = positionMs
        val stream = activeStream(itemId)
        runCatching {
            authedApi().reportPlaybackProgress(
                PlaybackProgressInfo(
                    itemId = itemId,
                    positionTicks = positionMs * 10_000,
                    isPaused = isPaused,
                    playMethod = stream?.playMethod ?: "DirectPlay",
                    playSessionId = stream?.playSessionId,
                ),
            )
        }
    }

    suspend fun reportPlaybackStopped(itemId: String, positionMs: Long) = withContext(Dispatchers.IO) {
        lastPositionsMs[itemId] = positionMs
        val stream = activeStream(itemId)
        runCatching {
            authedApi().reportPlaybackStopped(
                PlaybackStopInfo(
                    itemId = itemId,
                    positionTicks = positionMs * 10_000,
                    playSessionId = stream?.playSessionId,
                ),
            )
        }
    }

    // --- Stream resolution (PlaybackInfo) -----------------------------------
    // Instead of a fixed URL that leaves the direct-play / transcode decision
    // to the server only once the player has already asked for the audio (and
    // an HLS answer cannot be read as a plain file), each track is first
    // asked about with POST PlaybackInfo - the way Jellify does it. The
    // answer is either the original file or a TranscodingUrl (HLS), and
    // carries the PlaySessionId used in the progress reports.
    private val resolvedStreams = java.util.concurrent.ConcurrentHashMap<String, ResolvedStream>()

    /** Podcast episodes seen in a list: id -> has a picture track. A video
     * episode is played as audio only (the server sends no picture); an audio
     * one goes through the normal PlaybackInfo path. */
    private val knownEpisodes = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    /** Registers an episode that did not come from a list (a restored queue). */
    fun rememberEpisode(itemId: String, hasVideo: Boolean) {
        knownEpisodes[itemId] = hasVideo
    }

    /** For a known episode: whether it has a picture track; null when the id is not a known episode. */
    fun episodeHasVideo(itemId: String): Boolean? = knownEpisodes[itemId]

    /** True while the video screen is open: video episodes are then played with
     * their picture (see [resolveVideoStream]); the player service reacts to
     * this changing by swapping the stream of the episode that is playing. */
    val videoMode = MutableStateFlow(false)

    /** Whether the picture is shown. Switching it off with the button only
     * turns the picture track off - the same stream keeps playing, so the
     * sound does not stop. The stream itself goes back to audio only (see
     * [videoMode]) when the player is closed or the app is left. */
    val pictureVisible = MutableStateFlow(false)

    /** True when [itemId] has to be asked about before it can start (a video
     * episode in video mode), instead of starting from a guessed URL. */
    fun isVideoEpisode(itemId: String): Boolean = knownEpisodes[itemId] == true

    fun isKnownEpisode(itemId: String): Boolean = knownEpisodes.containsKey(itemId)

    fun mustResolve(itemId: String): Boolean = videoMode.value && knownEpisodes[itemId] == true

    /** What is being played for [itemId] right now (answered or built). */
    private fun activeStream(itemId: String): ResolvedStream? {
        if (knownEpisodes[itemId] == true) {
            return if (videoMode.value) resolvedStreams["$itemId#v"] else episodeAudioStream(itemId)
        }
        return resolvedStreams[itemId]
    }

    /** Asks the server how to play a video episode with its picture: the file
     * as is when the phone can play it, otherwise an HLS transcode. */
    private suspend fun resolveVideoStream(itemId: String, forceRefresh: Boolean): ResolvedStream? {
        val key = "$itemId#v"
        val maxBitrate = settingsManager.current.playbackQuality.maxBitrateBps
        if (!forceRefresh) {
            resolvedStreams[key]?.let { cached ->
                val fresh = System.currentTimeMillis() - cached.resolvedAtMs < PLAYBACK_INFO_TTL_MS
                if (fresh && cached.maxBitrateBps == maxBitrate) return cached
            }
        }
        val session = sessionManager.currentSession ?: return null
        return try {
            val response = authedApi().getPlaybackInfo(
                itemId,
                session.userId,
                apiFactory.buildVideoPlaybackInfoRequest(session.userId, maxBitrate),
            )
            val body = response.body()
            val source = body?.mediaSources?.firstOrNull()
            if (!response.isSuccessful || body == null || source == null || body.errorCode != null) {
                AppLog.w(TAG, "Video PlaybackInfo for $itemId: HTTP ${response.code()} error=${body?.errorCode}")
                return null
            }
            val transcodingUrl = source.transcodingUrl
            val resolved = if (transcodingUrl != null) {
                ResolvedStream(
                    url = apiFactory.buildTranscodingUrl(session.serverUrl, transcodingUrl, session.accessToken),
                    isHls = source.transcodingSubProtocol.equals("hls", ignoreCase = true),
                    playSessionId = body.playSessionId,
                    playMethod = "Transcode",
                    maxBitrateBps = maxBitrate,
                    resolvedAtMs = System.currentTimeMillis(),
                )
            } else {
                ResolvedStream(
                    url = apiFactory.buildOriginalFileUrl(session.serverUrl, itemId, source.id, session.accessToken, body.playSessionId, video = true),
                    isHls = false,
                    playSessionId = body.playSessionId,
                    playMethod = "DirectPlay",
                    maxBitrateBps = maxBitrate,
                    resolvedAtMs = System.currentTimeMillis(),
                )
            }
            if (resolved.url.isEmpty()) return null
            resolvedStreams[key] = resolved
            resolved
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Video PlaybackInfo for $itemId failed: ${e.message}")
            null
        }
    }

    /** The audio-only HLS answer for a video episode (nothing to ask the
     * server, so it is built on the spot), or null for anything else. */
    private fun episodeAudioStream(itemId: String): ResolvedStream? {
        if (knownEpisodes[itemId] != true) return null
        val session = sessionManager.currentSession ?: return null
        val maxBitrate = settingsManager.current.playbackQuality.maxBitrateBps
        val url = apiFactory.buildEpisodeAudioUrl(session.serverUrl, session.userId, itemId, session.accessToken, maxBitrate)
        if (url.isEmpty()) return null
        return ResolvedStream(
            url = url,
            isHls = true,
            playSessionId = null,
            playMethod = "Transcode",
            maxBitrateBps = maxBitrate,
            resolvedAtMs = System.currentTimeMillis(),
        )
    }

    /** True when a quality ceiling is set (anything but Automático). */
    fun isQualityLimited(): Boolean = settingsManager.current.playbackQuality.maxBitrateBps != null

    /** An answer for [itemId] that is still valid and was asked for the
     * current quality, or null (never resolved, too old, or the quality
     * changed since). */
    fun cachedStream(itemId: String): ResolvedStream? {
        // The audio-only stream of a video episode is built on the spot.
        if (knownEpisodes[itemId] == true && !videoMode.value) return episodeAudioStream(itemId)
        val stream = activeStream(itemId) ?: return null
        val fresh = System.currentTimeMillis() - stream.resolvedAtMs < PLAYBACK_INFO_TTL_MS
        val sameQuality = stream.maxBitrateBps == settingsManager.current.playbackQuality.maxBitrateBps
        return if (fresh && sameQuality) stream else null
    }

    /** Asks the server how to play [itemId] (or reuses a valid cached answer
     * unless [forceRefresh]). Returns null when the server cannot be asked or
     * gives no usable answer - the caller then uses [streamUrl]. */
    suspend fun resolveStream(itemId: String, forceRefresh: Boolean = false): ResolvedStream? =
        withContext(Dispatchers.IO) {
            if (knownEpisodes[itemId] == true) {
                // A video episode: the stream with the picture when it is wanted,
                // only its sound otherwise.
                return@withContext if (videoMode.value) resolveVideoStream(itemId, forceRefresh) else episodeAudioStream(itemId)
            }
            if (!forceRefresh) cachedStream(itemId)?.let { return@withContext it }
            val session = sessionManager.currentSession ?: return@withContext null
            val maxBitrate = settingsManager.current.playbackQuality.maxBitrateBps
            try {
                val response = authedApi().getPlaybackInfo(
                    itemId,
                    session.userId,
                    apiFactory.buildPlaybackInfoRequest(session.userId, maxBitrate),
                )
                val body = response.body()
                val source = body?.mediaSources?.firstOrNull()
                if (!response.isSuccessful || body == null || source == null || body.errorCode != null) {
                    AppLog.w(TAG, "PlaybackInfo for $itemId: HTTP ${response.code()} error=${body?.errorCode}")
                    return@withContext null
                }
                val transcodingUrl = source.transcodingUrl
                val resolved = if (transcodingUrl != null) {
                    ResolvedStream(
                        url = apiFactory.buildTranscodingUrl(session.serverUrl, transcodingUrl, session.accessToken),
                        isHls = source.transcodingSubProtocol.equals("hls", ignoreCase = true),
                        playSessionId = body.playSessionId,
                        playMethod = "Transcode",
                        maxBitrateBps = maxBitrate,
                        resolvedAtMs = System.currentTimeMillis(),
                    )
                } else {
                    ResolvedStream(
                        url = apiFactory.buildOriginalFileUrl(
                            session.serverUrl,
                            itemId,
                            source.id,
                            session.accessToken,
                            body.playSessionId,
                        ),
                        isHls = false,
                        playSessionId = body.playSessionId,
                        playMethod = "DirectPlay",
                        maxBitrateBps = maxBitrate,
                        resolvedAtMs = System.currentTimeMillis(),
                    )
                }
                if (resolved.url.isEmpty()) return@withContext null
                resolvedStreams[itemId] = resolved
                resolved
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "PlaybackInfo for $itemId failed: ${e.message}")
                null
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

    /** Albums that were played, but longest ago ("Redescobrir"). As with
     * [getRecentlyPlayedAlbums], the server only knows when each *track* was
     * played, so this takes the tracks played longest ago, derives their
     * albums, and returns a random [limit] of them - a different handful every
     * time, not always the very same oldest ones. */
    suspend fun getLongUnheardAlbums(limit: Int = 6): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        val tracks = authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio",
            sortBy = "DatePlayed",
            sortOrder = "Ascending",
            filters = "IsPlayed",
            limit = 150,
        ).body()?.items ?: emptyList()
        val albumIds = tracks.mapNotNull { it.albumId }.distinct().shuffled().take(limit)
        if (albumIds.isEmpty()) return@withContext emptyList()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "MusicAlbum",
            ids = albumIds.joinToString(","),
        ).body()?.items ?: emptyList()
    }

    /** Albums not played all the way through yet, in random order ("Redescobrir"). */
    suspend fun getUnplayedAlbums(limit: Int = 6): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "MusicAlbum",
            filters = "IsUnplayed",
            sortBy = "Random",
            limit = limit,
        ).body()?.items ?: emptyList()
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
            AppLog.d(TAG, "getAlbumsByArtist: artistId=$artistId artistName=\"$artistName\"")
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
            AppLog.d(
                TAG,
                "getAlbumsByArtist: byArtistIds=${byArtist.size} byAlbumArtistIds=${byAlbumArtist.size} " +
                    "byNameSearch=${byName.size} (raw name-search results before this filter would need a " +
                    "separate log if this is 0 and you expected matches)",
            )
            val direct = (byArtist + byAlbumArtist + byName).distinctBy { it.id }

            if (direct.isNotEmpty() || artistName.isBlank()) {
                AppLog.d(TAG, "getAlbumsByArtist: returning ${direct.size} album(s) from direct lookups, no twin search needed")
                return@withContext AlphabeticalOrder.sort(direct) { it.name }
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
            AppLog.d(TAG, "getAlbumsByArtist: direct lookups empty, trying twin search - normalized target=\"$targetNormalized\"")
            val allArtists = getArtists(limit = 2000)
            AppLog.d(TAG, "getAlbumsByArtist: fetched ${allArtists.size} artist(s) total to scan for a twin")
            val twins = allArtists.filter { it.id != artistId && normalizeArtistName(it.name ?: "") == targetNormalized }
            AppLog.d(
                TAG,
                "getAlbumsByArtist: found ${twins.size} twin(s): " +
                    twins.joinToString { "id=${it.id} name=\"${it.name}\"" }.ifEmpty { "(none)" },
            )
            val twinIds = twins.map { it.id }
            if (twinIds.isEmpty()) {
                return@withContext AlphabeticalOrder.sort(direct) { it.name }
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
            AppLog.d(TAG, "getAlbumsByArtist: twin search found ${twinAlbums.size} album(s) via twin Id(s) ${twinIds.joinToString()}")
            AlphabeticalOrder.sort((direct + twinAlbums).distinctBy { it.id }) { it.name }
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
    /** Every successful favourite change, wherever it was made (the app, the
     * notification's heart): the app's hearts and the notification both follow it. */
    val favoriteChanges = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 16)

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
        favoriteChanges.tryEmit(itemId to favorite)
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

    /** Every track across a list of albums, in the given album order (album
     * 1's tracks by disc and track number, then album 2's, etc.) - what
     * "play this artist" needs.
     *
     * One server query per batch of 50 albums (`AlbumIds` takes a
     * comma-separated list - checked against a live Jellyfin server)
     * instead of one concurrent request per album. Failures now throw to
     * the caller instead of silently dropping an album. */
    suspend fun getAllTracksForAlbums(albumIds: List<String>): List<BaseItemDto> = withContext(Dispatchers.IO) {
        if (albumIds.isEmpty()) return@withContext emptyList()
        val session = requireSession()
        val api = authedApi()
        val albumOrder = albumIds.withIndex().associate { it.value to it.index }
        albumIds.chunked(50).flatMap { chunk ->
            val response = api.getItems(
                userId = session.userId,
                albumIds = chunk.joinToString(","),
                includeItemTypes = "Audio",
                sortBy = "ParentIndexNumber,IndexNumber",
            )
            if (!response.isSuccessful) error("Falha ao obter faixas (HTTP ${response.code()})")
            response.body()?.items ?: emptyList()
        }.sortedWith(
            compareBy<BaseItemDto>({ albumOrder[it.albumId] ?: Int.MAX_VALUE }, { it.parentIndexNumber ?: 1 }, { it.indexNumber ?: 0 }),
        )
    }

    /** A random selection of tracks, chosen and ordered by the server
     * (`SortBy=Random`), so the app just plays what it receives. Limited
     * to [limit] tracks: the cost is the server serializing that many
     * items (measured ~4.7-6.1 s for ~2250, regardless of sort), so a
     * smaller sample starts faster. Unlike the previous "first 2000 by
     * name, then shuffle", the sample is drawn from the whole set. */
    suspend fun getRandomTracks(
        genre: String? = null,
        artistId: String? = null,
        limit: Int = RANDOM_QUEUE_LIMIT,
    ): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        val response = authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio",
            genres = genre,
            artistIds = artistId,
            sortBy = "Random",
            limit = limit,
        )
        if (!response.isSuccessful) error("Falha ao obter faixas (HTTP ${response.code()})")
        response.body()?.items ?: emptyList()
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

    suspend fun search(term: String, podcastLibraryIds: Set<String> = emptySet()): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        val music = authedApi().getItems(
            userId = session.userId,
            includeItemTypes = "Audio,MusicAlbum,MusicArtist",
            searchTerm = term,
            limit = 40,
        ).body()?.items ?: emptyList()
        if (podcastLibraryIds.isEmpty()) return@withContext music
        // Only inside the libraries chosen as podcasts.
        val podcasts = podcastLibraryIds.flatMap { libraryId ->
            runCatching {
                authedApi().getItems(
                    userId = session.userId,
                    parentId = libraryId,
                    includeItemTypes = "Series,Episode",
                    searchTerm = term,
                    limit = 30,
                    fields = "UserData,MediaSources",
                ).body()?.items ?: emptyList()
            }.getOrDefault(emptyList())
        }
        podcasts.forEach { if (it.isEpisode) knownEpisodes[it.id] = it.hasVideo }
        music + podcasts
    }

    // --- Podcasts (Séries libraries) ----------------------------------------

    /** The server's libraries that hold series, i.e. what can be chosen as
     * podcasts in the settings. */
    suspend fun getPodcastLibraries(): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getViews(session.userId).body()?.items.orEmpty()
            .filter { it.collectionType.equals("tvshows", ignoreCase = true) }
    }

    /** The server's music libraries, for the "Update library" action in the settings. */
    suspend fun getMusicLibraries(): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        authedApi().getViews(session.userId).body()?.items.orEmpty()
            .filter { it.collectionType.equals("music", ignoreCase = true) }
    }

    /** Starts a scan of one library on the server; returns the HTTP status (204 = started,
     * 401/403 = the account is not an administrator). The scan itself runs on the server. */
    suspend fun refreshLibrary(libraryId: String): Int = withContext(Dispatchers.IO) {
        authedApi().refreshItem(libraryId).code()
    }

    /** Every show (series) of the chosen libraries. */
    suspend fun getPodcastShows(libraryIds: Set<String>): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        libraryIds.flatMap { libraryId ->
            authedApi().getItems(
                userId = session.userId,
                parentId = libraryId,
                includeItemTypes = "Series",
                sortBy = "SortName",
                fields = "UserData,ChildCount,RecursiveItemCount",
            ).body()?.items ?: emptyList()
        }.distinctBy { it.id }
    }

    /** The episodes of one show, newest first. */
    suspend fun getPodcastEpisodes(seriesId: String): List<BaseItemDto> = withContext(Dispatchers.IO) {
        val session = requireSession()
        val episodes = authedApi().getItems(
            userId = session.userId,
            parentId = seriesId,
            includeItemTypes = "Episode",
            sortBy = "PremiereDate,SortName",
            sortOrder = "Descending",
            fields = "UserData,MediaSources",
        ).body()?.items ?: emptyList()
        episodes.forEach { knownEpisodes[it.id] = it.hasVideo }
        episodes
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
            item.seriesId != null -> imageUrl(item.seriesId, null)
            artistImageId != null -> imageUrl(artistImageId, null)
            else -> ""
        }
    }

    /** The fixed, unresolved URL: used for tracks whose PlaybackInfo has not
     * been answered (yet), and as the last resort when it cannot be. Works
     * as is for files the server plays unchanged; a track the server has to
     * transcode answers with an HLS playlist the player cannot read from
     * this URL - the player then asks again through [resolveStream]. */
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

    /** What to send the Chromecast for a music track, with the content type to declare: the
     * original file when it is a format the Chromecast plays (FLAC, Ogg, M4A / AAC, WAV);
     * otherwise the MP3 the server makes (see [castStreamUrl]). The playback quality of
     * Definições does not apply to the Chromecast. */
    fun castMusicSource(item: BaseItemDto): Pair<String, String> {
        val session = sessionManager.currentSession ?: return "" to "audio/mpeg"
        val source = item.mediaSources.firstOrNull()
        val container = source?.container?.lowercase()
        val codec = source?.mediaStreams?.firstOrNull { it.type == "Audio" }?.codec?.lowercase()
        if (container != null) {
            val type = when {
                container == "flac" -> "audio/flac"
                container == "wav" -> "audio/wav"
                container == "ogg" && codec in setOf("vorbis", "opus") -> "audio/ogg"
                container in setOf("m4a", "mp4") && codec == "aac" -> "audio/mp4"
                else -> null
            }
            if (type != null) {
                return apiFactory.buildCastOriginalUrl(session.serverUrl, item.id, session.accessToken) to type
            }
        }
        return castStreamUrl(item.id) to "audio/mpeg"
    }

    /** The audio-only HLS playlist of a podcast episode for the Chromecast: the same stream the
     * phone plays, under its own device id so the two never share a transcode. */
    fun castEpisodeUrl(itemId: String): String {
        val session = sessionManager.currentSession ?: return ""
        val maxBitrate = settingsManager.current.playbackQuality.maxBitrateBps
        return apiFactory.buildEpisodeAudioUrl(
            session.serverUrl, session.userId, itemId, session.accessToken, maxBitrate,
            deviceId = sessionManager.deviceId + "-cast",
        )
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
            com.jellymusic.player.network.model.CreatePlaylistRequest(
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
