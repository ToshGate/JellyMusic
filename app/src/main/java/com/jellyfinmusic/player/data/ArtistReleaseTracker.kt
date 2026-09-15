package com.jellyfinmusic.player.data

import android.content.Context
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Tracks, per artist, which album ids were already visible the last time the
 * user opened that artist's page. Used only to badge the artist screen's
 * icon when new albums/singles have appeared since - non-sensitive, local
 * bookkeeping, so plain SharedPreferences is enough (no encryption needed).
 */
class ArtistReleaseTracker(context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("artist_releases_seen", Context.MODE_PRIVATE)

    /** True if [currentAlbumIds] contains any id not present the last time
     * this artist was marked seen (or if the artist has never been seen
     * before and already has releases - a first-time "new to you" signal). */
    fun hasNewReleases(artistId: String, currentAlbumIds: Set<String>): Boolean {
        if (currentAlbumIds.isEmpty()) return false
        val seen = loadSeen(artistId) ?: return true
        return currentAlbumIds.any { it !in seen }
    }

    /** Call once the user has actually viewed the artist's current album
     * list, so the badge clears until something genuinely new appears. */
    fun markSeen(artistId: String, currentAlbumIds: Set<String>) {
        prefs.edit().putString(artistId, json.encodeToString(currentAlbumIds.toList())).apply()
    }

    private fun loadSeen(artistId: String): Set<String>? {
        val raw = prefs.getString(artistId, null) ?: return null
        return runCatching { json.decodeFromString<List<String>>(raw).toSet() }.getOrNull()
    }
}
