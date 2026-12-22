package com.jellymusic.player.lyrics

import com.jellymusic.player.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

private const val TAG = "JellyfinLyrics"

/**
 * Talks to the public LRCLIB API (https://lrclib.net) to fetch synced
 * lyrics. This is entirely separate from [com.jellymusic.player.data.JellyfinRepository]:
 * it has nothing to do with the user's Jellyfin server, and the caller is
 * responsible for only invoking it when the user has opted in via Settings
 * (see [com.jellymusic.player.data.SettingsManager.setLrclibEnabled]).
 *
 * Results are cached in memory per Jellyfin item id for the lifetime of the
 * process, so replaying a track or reopening the player doesn't re-hit the
 * network every time.
 */
class LyricsRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "JellyMusic Android (https://github.com)")
                .build()
            chain.proceed(request)
        }
        .build()

    private val api: LrcLibApi = Retrofit.Builder()
        .baseUrl("https://lrclib.net/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(LrcLibApi::class.java)

    private val cache = mutableMapOf<String, LyricsState>()

    suspend fun getLyrics(
        itemId: String,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
    ): LyricsState = withContext(Dispatchers.IO) {
        cache[itemId]?.let { return@withContext it }

        if (title.isBlank()) {
            AppLog.d(TAG, "getLyrics: blank title, skipping (itemId=$itemId)")
            return@withContext LyricsState.Unavailable
        }

        val durationSeconds = (durationMs / 1000).toInt().takeIf { it > 0 }
        AppLog.d(TAG, "getLyrics: querying title=\"$title\" artist=\"$artist\" album=\"$album\" durationSeconds=$durationSeconds")

        val result = runCatching {
            val exact = api.getLyrics(
                trackName = title,
                artistName = artist,
                albumName = album,
                durationSeconds = durationSeconds,
            )
            AppLog.d(TAG, "getLyrics: /api/get -> HTTP ${exact.code()} (successful=${exact.isSuccessful})")
            val track = if (exact.isSuccessful) exact.body() else null
            track ?: run {
                // Fall back to a looser search when the exact/duration-matched
                // lookup has nothing - common for live/alternate versions.
                val search = api.searchLyrics(trackName = title, artistName = artist.ifBlank { null })
                AppLog.d(TAG, "getLyrics: /api/search -> HTTP ${search.code()} (successful=${search.isSuccessful}, results=${search.body()?.size ?: 0})")
                if (search.isSuccessful) search.body()?.firstOrNull() else null
            }
        }.onFailure { e ->
            AppLog.w(TAG, "getLyrics: request threw for \"$title\": ${e.javaClass.simpleName}: ${e.message}")
        }.getOrNull()

        val state = when {
            result == null -> LyricsState.Unavailable
            result.instrumental -> LyricsState.Unavailable
            !result.syncedLyrics.isNullOrBlank() -> LyricsState.Synced(LrcParser.parse(result.syncedLyrics))
            !result.plainLyrics.isNullOrBlank() -> LyricsState.PlainOnly(result.plainLyrics)
            else -> LyricsState.Unavailable
        }
        val summary = when (state) {
            is LyricsState.Synced -> "sincronizada (${state.lines.size} linhas)"
            is LyricsState.PlainOnly -> "só texto"
            else -> "sem letra"
        }
        AppLog.d(TAG, "getLyrics: $summary para \"$title\"")
        cache[itemId] = state
        state
    }
}
