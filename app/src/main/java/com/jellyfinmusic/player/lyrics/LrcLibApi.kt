package com.jellyfinmusic.player.lyrics

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Public, unauthenticated API at lrclib.net. No API key, no account -
 * just track metadata sent per request. Only called when the user has
 * explicitly opted in via Settings ([com.jellyfinmusic.player.data.SettingsManager.setLrclibEnabled]).
 */
interface LrcLibApi {

    @GET("api/get")
    suspend fun getLyrics(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String,
        @Query("album_name") albumName: String? = null,
        @Query("duration") durationSeconds: Int? = null,
    ): Response<LrcLibTrack>

    /** Looser fallback used when the exact /api/get lookup (which requires a
     * close duration match) comes back empty. */
    @GET("api/search")
    suspend fun searchLyrics(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String? = null,
    ): Response<List<LrcLibTrack>>
}
