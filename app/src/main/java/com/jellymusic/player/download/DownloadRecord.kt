package com.jellymusic.player.download

import kotlinx.serialization.Serializable

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
}

/**
 * One entry per track the user has asked to keep offline. [downloadManagerId]
 * is the id Android's [android.app.DownloadManager] assigned to the request -
 * that's how the completion broadcast (which only carries this id) gets
 * matched back to a Jellyfin item.
 */
@Serializable
data class DownloadRecord(
    val itemId: String,
    val downloadManagerId: Long,
    val title: String,
    val artist: String,
    val album: String?,
    /** Needed to resolve artwork when playing back from downloads and a
     * track has no artwork of its own cached locally (see
     * localArtworkPath below) - lets the same "fall back to the album's
     * art" chain used elsewhere in the app work here too, when online.
     * Only set for downloads made after this field was added, same
     * caveat as trackNumber below. */
    val albumId: String? = null,
    val status: DownloadStatus,
    val localUri: String? = null,
    /** Path to a locally cached copy of the artwork, saved alongside the
     * audio so it's still available with no network at all - separate from
     * Coil's own opportunistic cache, which isn't guaranteed to still have
     * it (could get evicted, or never got fetched if this track's art was
     * never shown on screen before downloading). */
    val localArtworkPath: String? = null,
    /** Track number within its album (Jellyfin's IndexNumber), if known -
     * only set for downloads made after this field was added, since it's
     * not something we can recover for anything downloaded earlier.
     * Lets offline browsing sort an album's tracks correctly instead of
     * falling back to alphabetical order. */
    val trackNumber: Int? = null,
    /** The track's first artist (Jellyfin id) and a local copy of that
     * artist's picture, saved with the first download of that artist so the
     * offline artist screen can show the real portrait. Only set for
     * downloads made after this field was added. */
    val artistId: String? = null,
    val artistArtworkPath: String? = null,
    val addedAtMs: Long = System.currentTimeMillis(),
)
