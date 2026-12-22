package com.jellymusic.player.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.session.MediaSession
import com.jellymusic.player.data.JellyfinRepository
import com.jellymusic.player.data.ResolvedStream
import com.jellymusic.player.download.DownloadsManager
import com.jellymusic.player.network.model.BaseItemDto
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What Android Auto (and the Assistant) see of the app: a small tree to browse
 * - Álbuns, Artistas, Listas, Favoritos, Recentes - built from the Jellyfin
 * library, voice search, and the conversion of what they ask to play (a track
 * id, or a spoken search) into queue items the player can play.
 *
 * Tracks keep their plain Jellyfin id as media id, exactly like the queues the
 * app builds itself, so the app's own screens understand a queue started from
 * the car. Folders get a prefix ("album:", "artist:", "playlist:") or are one
 * of the fixed ids below.
 */
class AutoLibrary(
    private val repository: JellyfinRepository,
    private val downloads: DownloadsManager,
) {

    companion object {
        const val ROOT_ID = "[root]"
        const val ALBUMS_ID = "[albums]"
        const val ARTISTS_ID = "[artists]"
        const val PLAYLISTS_ID = "[playlists]"
        const val FAVORITES_ID = "[favorites]"
        const val RECENT_ID = "[recent]"
        const val ALBUM_PREFIX = "album:"
        const val ARTIST_PREFIX = "artist:"
        const val PLAYLIST_PREFIX = "playlist:"

        /** The car shows few rows at a time and limits very long lists. */
        private const val LIST_LIMIT = 100
        private const val SEARCH_PLAY_LIMIT = 50
        private const val START_RESOLVE_TIMEOUT_MS = 2_000L
        private const val EXTRA_ALBUM_ID = "albumId"
    }

    /** The tracks of the list the car showed last. When one of them is picked,
     * the car only sends that track's id; the rest of the list becomes the queue. */
    @Volatile
    private var lastTracks: List<MediaItem> = emptyList()

    fun rootItem(): MediaItem = folder(ROOT_ID, "JellyMusic", null, null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    /** The items under [parentId], or null when the car asks about something unknown. */
    suspend fun children(parentId: String): List<MediaItem>? = when {
        parentId == ROOT_ID -> listOf(
            folder(ALBUMS_ID, "Álbuns", null, null, MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
            folder(ARTISTS_ID, "Artistas", null, null, MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
            folder(PLAYLISTS_ID, "Listas", null, null, MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
            folder(FAVORITES_ID, "Favoritos", null, null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            folder(RECENT_ID, "Recentes", null, null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
        )
        parentId == ALBUMS_ID -> repository.getAlbums(limit = LIST_LIMIT).mapNotNull(::toMediaItem)
        parentId == ARTISTS_ID -> repository.getArtists(limit = LIST_LIMIT).mapNotNull(::toMediaItem)
        parentId == PLAYLISTS_ID -> repository.getPlaylists(limit = LIST_LIMIT).mapNotNull(::toMediaItem)
        parentId == FAVORITES_ID -> remember(repository.getFavorites(limit = LIST_LIMIT).mapNotNull(::toMediaItem))
        parentId == RECENT_ID -> remember(repository.getRecentlyPlayedHistory(limit = 50).mapNotNull(::toMediaItem))
        parentId.startsWith(ALBUM_PREFIX) ->
            remember(repository.getTracksForAlbum(parentId.removePrefix(ALBUM_PREFIX)).mapNotNull(::toMediaItem))
        parentId.startsWith(ARTIST_PREFIX) ->
            repository.getAlbumsByArtist(parentId.removePrefix(ARTIST_PREFIX)).mapNotNull(::toMediaItem)
        parentId.startsWith(PLAYLIST_PREFIX) ->
            remember(repository.getPlaylistItems(parentId.removePrefix(PLAYLIST_PREFIX)).mapNotNull(::toMediaItem))
        else -> null
    }

    suspend fun item(mediaId: String): MediaItem? {
        if (mediaId == ROOT_ID) return rootItem()
        lastTracks.firstOrNull { it.mediaId == mediaId }?.let { return it }
        // The car asks about every folder it lists, to show its title: the top-level
        // folders are rebuilt, and an album / artist / playlist is looked up by its own id.
        if (mediaId.startsWith("[")) return children(ROOT_ID)?.firstOrNull { it.mediaId == mediaId }
        for (prefix in listOf(ALBUM_PREFIX, ARTIST_PREFIX, PLAYLIST_PREFIX)) {
            if (mediaId.startsWith(prefix)) {
                return repository.getItemDetails(mediaId.removePrefix(prefix))?.let(::toMediaItem)
            }
        }
        if (mediaId.contains(':')) return null
        return repository.getItemDetails(mediaId)?.let(::toMediaItem)
    }

    /** What the car shows for a typed or spoken search. */
    suspend fun search(query: String): List<MediaItem> =
        // The car's keyboard can send double spaces ("wan  show"): collapsed, so it still matches.
        remember(repository.search(query.trim().replace(Regex("\\s+"), " ")).mapNotNull(::toMediaItem))

    /**
     * Turns what a controller asked to play into queue items with a URL.
     * - a spoken search ("play X"): the best matching tracks (an album's, or an
     *   artist's, when nothing matches as a track);
     * - one track picked from a list the car just showed: that whole list,
     *   starting at it;
     * - anything else: the items as given.
     */
    suspend fun expandForPlayback(
        items: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): MediaSession.MediaItemsWithStartPosition {
        val first = items.firstOrNull() ?: error("Nada para reproduzir")
        if (items.size == 1) {
            val query = first.requestMetadata.searchQuery
            if (first.mediaId.isEmpty() && query != null) {
                val found = searchForPlayback(query)
                if (found.isEmpty()) error("Sem resultados para \"$query\"")
                return MediaSession.MediaItemsWithStartPosition(withUrls(found, 0), 0, C.TIME_UNSET)
            }
            val position = lastTracks.indexOfFirst { it.mediaId == first.mediaId }
            if (position >= 0) {
                return MediaSession.MediaItemsWithStartPosition(withUrls(lastTracks, position), position, startPositionMs)
            }
        }
        val start = if (startIndex in items.indices) startIndex else 0
        return MediaSession.MediaItemsWithStartPosition(withUrls(items.map(::withMetadata), start), startIndex, startPositionMs)
    }

    private suspend fun searchForPlayback(query: String): List<MediaItem> {
        if (query.isBlank()) {
            return repository.getRandomTracks(limit = SEARCH_PLAY_LIMIT).mapNotNull(::toMediaItem)
        }
        val found = repository.search(query)
        val tracks = found.filter { it.type == "Audio" }
        if (tracks.isNotEmpty()) return tracks.take(SEARCH_PLAY_LIMIT).mapNotNull(::toMediaItem)
        found.firstOrNull { it.type == "MusicAlbum" }?.let { album ->
            return repository.getTracksForAlbum(album.id).mapNotNull(::toMediaItem)
        }
        found.firstOrNull { it.type == "MusicArtist" }?.let { artist ->
            return repository.getRandomTracks(artistId = artist.id, limit = SEARCH_PLAY_LIMIT).mapNotNull(::toMediaItem)
        }
        return emptyList()
    }

    /** An item that only carries an id gets its title, artist and artwork from
     * the list the car showed (or the server), so the player and the app know it. */
    private fun withMetadata(item: MediaItem): MediaItem {
        if (item.localConfiguration != null || item.mediaMetadata.title != null) return item
        return lastTracks.firstOrNull { it.mediaId == item.mediaId } ?: item
    }

    /** Gives every item a URL. The one that starts is asked about first when a
     * quality limit is set (so a transcode gets the right URL from the start);
     * on Automático it starts at once. The service's [StreamCoordinator] takes
     * care of the ones after it. */
    private suspend fun withUrls(items: List<MediaItem>, startIndex: Int): List<MediaItem> {
        val startId = items.getOrNull(startIndex)?.mediaId
        val startStream: ResolvedStream? = when {
            startId == null || downloads.getLocalUri(startId) != null -> null
            !repository.isQualityLimited() -> repository.cachedStream(startId)
            else -> withTimeoutOrNull(START_RESOLVE_TIMEOUT_MS) { repository.resolveStream(startId) }
        }
        return items.mapIndexed { index, item ->
            if (item.localConfiguration != null) {
                item
            } else {
                withUrl(item, if (index == startIndex) startStream else repository.cachedStream(item.mediaId))
            }
        }
    }

    private fun withUrl(item: MediaItem, stream: ResolvedStream?): MediaItem {
        val builder = item.buildUpon()
        val localUri = downloads.getLocalUri(item.mediaId)
        when {
            localUri != null -> builder.setUri(localUri)
            stream != null -> {
                builder.setUri(stream.url)
                if (stream.isHls) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            else -> builder.setUri(repository.streamUrl(item.mediaId))
        }
        return builder.build()
    }

    private fun remember(items: List<MediaItem>): List<MediaItem> {
        val tracks = items.filter { it.mediaMetadata.isPlayable == true }
        if (tracks.isNotEmpty()) lastTracks = tracks
        return items
    }

    private fun toMediaItem(dto: BaseItemDto): MediaItem? {
        val artwork = repository.resolveArtworkUrl(dto).takeIf { it.isNotEmpty() }
        return when (dto.type) {
            "Audio" -> track(dto, artwork)
            "MusicAlbum" -> folder(ALBUM_PREFIX + dto.id, dto.name ?: "", dto.displayArtist.ifEmpty { null }, artwork, MediaMetadata.MEDIA_TYPE_ALBUM)
            "MusicArtist" -> folder(ARTIST_PREFIX + dto.id, dto.name ?: "", null, artwork, MediaMetadata.MEDIA_TYPE_ARTIST)
            "Playlist" -> folder(PLAYLIST_PREFIX + dto.id, dto.name ?: "", null, artwork, MediaMetadata.MEDIA_TYPE_PLAYLIST)
            else -> null
        }
    }

    private fun track(dto: BaseItemDto, artwork: String?): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(dto.name ?: "")
            .setArtist(dto.displayArtist)
            .setAlbumTitle(dto.album)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        artwork?.let { metadata.setArtworkUri(Uri.parse(it)) }
        dto.indexNumber?.let { metadata.setTrackNumber(it) }
        dto.runTimeTicks?.let { metadata.setDurationMs(it / 10_000) }
        dto.albumId?.let { metadata.setExtras(Bundle().apply { putString(EXTRA_ALBUM_ID, it) }) }
        return MediaItem.Builder().setMediaId(dto.id).setMediaMetadata(metadata.build()).build()
    }

    private fun folder(id: String, title: String, subtitle: String?, artwork: String?, type: Int): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(type)
        subtitle?.let { metadata.setSubtitle(it) }
        artwork?.let { metadata.setArtworkUri(Uri.parse(it)) }
        return MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata.build()).build()
    }
}
