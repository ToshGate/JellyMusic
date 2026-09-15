package com.jellyfinmusic.player.lyrics

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Response shape from https://lrclib.net/api/get and /api/search. */
@Serializable
data class LrcLibTrack(
    @SerialName("id") val id: Long? = null,
    @SerialName("trackName") val trackName: String? = null,
    @SerialName("artistName") val artistName: String? = null,
    @SerialName("albumName") val albumName: String? = null,
    @SerialName("duration") val duration: Double? = null,
    @SerialName("instrumental") val instrumental: Boolean = false,
    @SerialName("plainLyrics") val plainLyrics: String? = null,
    @SerialName("syncedLyrics") val syncedLyrics: String? = null,
)
