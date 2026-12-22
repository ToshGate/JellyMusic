package com.jellymusic.player.player

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SavedTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    /** Needed to resolve artwork on resume - a rebuilt stub item has no
     * image info of its own, so this is what lets [JellyfinRepository]'s
     * existing "fall back to the album's art" chain still work for
     * streamed (non-downloaded) tracks. Downloaded tracks resolve their
     * own cached artwork via [id] alone and don't need this. */
    val albumId: String? = null,
    /** A podcast episode keeps what ties it to its show and to the server's
     * way of playing it (audio-only stream, "Ir para o podcast", artwork,
     * no lyrics / heart): without these a restored episode looked like music. */
    val type: String? = null,
    val seriesId: String? = null,
    val seriesName: String? = null,
    val hasVideo: Boolean = false,
)

@Serializable
data class SavedPlaybackState(
    val queue: List<SavedTrack>,
    val queueIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    /** Indices into [queue] in the order they play with shuffle on. Without
     * this, restoring after the app was killed let ExoPlayer pick a brand
     * new random order, so the queue no longer matched what had been on
     * screen. Empty when shuffle was off, or in states saved before this
     * existed (which just restore with a fresh random order, as before). */
    val shuffleOrder: List<Int> = emptyList(),
    /** The playlist the queue was started from (null for an album or anything
     * else), so the player can say "A reproduzir a lista" after a restart. */
    val sourcePlaylistId: String? = null,
    val sourcePlaylistName: String? = null,
)

/** Local-only snapshot of "what was playing and where", so the app can
 * offer to resume even after the background playback service has been
 * fully killed by the OS - not just backgrounded. This is a real gap: a
 * *paused* track has no active foreground notification to justify Android
 * keeping the service alive, so it can be reclaimed for memory at any
 * time, unlike a track that's actively playing. Deliberately lightweight
 * (just enough per track to rebuild a playable queue - id, title, artist,
 * album) rather than storing full BaseItemDto objects, matching the same
 * approach already used for the downloads registry. */
class PlaybackStateStore(context: Context) {
    private val prefs = context.getSharedPreferences("playback_state", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun save(state: SavedPlaybackState) {
        prefs.edit().putString(KEY_STATE, json.encodeToString(SavedPlaybackState.serializer(), state)).apply()
    }

    fun load(): SavedPlaybackState? {
        val raw = prefs.getString(KEY_STATE, null) ?: return null
        return runCatching { json.decodeFromString(SavedPlaybackState.serializer(), raw) }.getOrNull()
    }

    fun clear() {
        prefs.edit().remove(KEY_STATE).apply()
    }

    private companion object {
        const val KEY_STATE = "last_session"
    }
}
