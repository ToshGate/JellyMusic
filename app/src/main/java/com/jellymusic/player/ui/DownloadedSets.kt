package com.jellymusic.player.ui

import com.jellymusic.player.download.DownloadRecord
import com.jellymusic.player.download.DownloadStatus

/** What is (at least partly) downloaded, for the corner checks on cards. */
data class DownloadedSets(
    val albumIds: Set<String>,
    val artistIds: Set<String>,
    val artistNames: Set<String>,
) {
    fun hasAlbum(id: String) = id in albumIds
    fun hasArtist(id: String, name: String?) = id in artistIds || (name != null && name.lowercase() in artistNames)

    companion object {
        val Empty = DownloadedSets(emptySet(), emptySet(), emptySet())

        fun of(downloads: List<DownloadRecord>): DownloadedSets {
            val done = downloads.filter { it.status == DownloadStatus.COMPLETED }
            return DownloadedSets(
                albumIds = done.mapNotNull { it.albumId }.toSet(),
                artistIds = done.mapNotNull { it.artistId }.toSet(),
                artistNames = done.map { it.artist.lowercase() }.filter { it.isNotBlank() }.toSet(),
            )
        }
    }
}

/** Completed downloads that belong to [artist] (by id when known, else by name). */
fun artistDownloads(artist: com.jellymusic.player.network.model.BaseItemDto, downloads: List<DownloadRecord>): List<DownloadRecord> =
    downloads.filter {
        it.status == DownloadStatus.COMPLETED &&
            (it.artistId == artist.id || (artist.name != null && it.artist.equals(artist.name, ignoreCase = true)))
    }
