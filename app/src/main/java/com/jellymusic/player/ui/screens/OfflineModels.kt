package com.jellymusic.player.ui.screens

import com.jellymusic.player.download.DownloadRecord
import com.jellymusic.player.download.DownloadStatus

/** One downloaded album, grouped from individual track [DownloadRecord]s -
 * built entirely from local data, never a network fetch. [tracks] is
 * pre-sorted by track number (falling back to title for anything
 * downloaded before track numbers were recorded - see
 * [DownloadRecord.trackNumber]'s own doc comment). */
data class OfflineAlbumGroup(
    val name: String,
    val artist: String,
    val artworkPath: String?,
    val tracks: List<DownloadRecord>,
)

/** One artist with at least one downloaded track, grouped into their own
 * albums (see [OfflineAlbumGroup]) plus any downloaded tracks that aren't
 * part of a named album, kept separate under [looseTracks] rather than
 * forced into a fake "album". */
data class OfflineArtistGroup(
    val name: String,
    val artworkPath: String?,
    /** The artist's own picture, saved with their first download (null for older downloads). */
    val artistArtworkPath: String? = null,
    val albums: List<OfflineAlbumGroup>,
    val looseTracks: List<DownloadRecord>,
)

/** Groups completed downloads into albums. Prefers [DownloadRecord.albumId]
 * as the grouping key when available (unambiguous - two different albums
 * that happen to share a name, by different artists, never merge), falling
 * back to an (album name, artist) pair for downloads made before that field
 * existed. A track with no album name at all is treated as its own
 * single-track "album" (its own title standing in for the album name),
 * rather than being merged into a catch-all bucket that would mix unrelated
 * loose tracks from the same artist together under one fake cover. */
fun groupDownloadsByAlbum(downloads: List<DownloadRecord>): List<OfflineAlbumGroup> {
    val completed = downloads.filter { it.status == DownloadStatus.COMPLETED }
    val withAlbum = completed.filter { !it.album.isNullOrBlank() }
    val withoutAlbum = completed.filter { it.album.isNullOrBlank() }

    val albumGroups = withAlbum
        .groupBy { it.albumId ?: "${it.album}|${it.artist}" }
        .map { (_, tracks) ->
            val sorted = tracks.sortedWith(compareBy({ it.trackNumber ?: Int.MAX_VALUE }, { it.title }))
            OfflineAlbumGroup(
                name = tracks.first().album!!,
                artist = tracks.first().artist,
                artworkPath = sorted.firstNotNullOfOrNull { it.localArtworkPath },
                tracks = sorted,
            )
        }

    val looseAsAlbums = withoutAlbum.map { track ->
        OfflineAlbumGroup(
            name = track.title,
            artist = track.artist,
            artworkPath = track.localArtworkPath,
            tracks = listOf(track),
        )
    }

    return (albumGroups + looseAsAlbums).sortedBy { it.name.lowercase() }
}

/** Groups completed downloads into artists, each carrying their own albums
 * (see [groupDownloadsByAlbum]) and any tracks that don't belong to a named
 * album. [OfflineArtistGroup.artworkPath] is necessarily just one of that
 * artist's own tracks' artwork (offline data has no separate artist photo
 * concept) - not a real artist portrait, but still gives each tile a
 * distinct, recognizable image rather than a blank placeholder. */
fun groupDownloadsByArtist(downloads: List<DownloadRecord>): List<OfflineArtistGroup> {
    val completed = downloads.filter { it.status == DownloadStatus.COMPLETED }
    return completed
        .groupBy { it.artist.ifBlank { "Artista desconhecido" } }
        .map { (artistName, tracks) ->
            val albums = groupDownloadsByAlbum(tracks).filter { it.tracks.size > 1 || !it.tracks.first().album.isNullOrBlank() }
            val looseTracks = tracks
                .filter { it.album.isNullOrBlank() }
                .sortedBy { it.title.lowercase() }
            OfflineArtistGroup(
                name = artistName,
                artworkPath = tracks.firstNotNullOfOrNull { it.localArtworkPath },
                artistArtworkPath = tracks.firstNotNullOfOrNull { it.artistArtworkPath },
                albums = albums,
                looseTracks = looseTracks,
            )
        }
        .sortedBy { it.name.lowercase() }
}
