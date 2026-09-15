package com.jellyfinmusic.player.lyrics

sealed class LyricsState {
    /** The user hasn't enabled "Obter letras do LRCLIB" in Settings. */
    object Disabled : LyricsState()
    object Loading : LyricsState()
    /** Looked up on LRCLIB but no match was found for this track. */
    object Unavailable : LyricsState()
    /** LRCLIB has the track but only unsynced (plain) lyrics. */
    data class PlainOnly(val text: String) : LyricsState()
    /** Line-synced lyrics, ready to highlight against playback position. */
    data class Synced(val lines: List<LyricLine>) : LyricsState()
}
