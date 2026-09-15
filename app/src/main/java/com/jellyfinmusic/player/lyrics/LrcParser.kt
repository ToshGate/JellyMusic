package com.jellyfinmusic.player.lyrics

/** A single synced lyric line, ready to be highlighted against playback position. */
data class LyricLine(val timeMs: Long, val text: String)

/**
 * Parses the standard LRC line format used by LRCLIB's `syncedLyrics` field:
 * `[mm:ss.xx] lyric text`, one per line. Lines that don't match the timestamp
 * pattern (e.g. blank separators, `[ar:]`/`[ti:]` metadata tags) are skipped.
 */
object LrcParser {

    private val LINE_REGEX = Regex("""^\[(\d{1,2}):(\d{2})([.:](\d{1,3}))?]\s?(.*)$""")

    fun parse(raw: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (rawLine in raw.lineSequence()) {
            val match = LINE_REGEX.find(rawLine.trim()) ?: continue
            val minutes = match.groupValues[1].toLongOrNull() ?: continue
            val seconds = match.groupValues[2].toLongOrNull() ?: continue
            val fraction = match.groupValues[4]
            val fractionMs = when (fraction.length) {
                0 -> 0L
                1 -> fraction.toLong() * 100
                2 -> fraction.toLong() * 10
                else -> fraction.take(3).toLong()
            }
            val text = match.groupValues[5]
            val timeMs = (minutes * 60_000L) + (seconds * 1000L) + fractionMs
            lines.add(LyricLine(timeMs, text))
        }
        return lines.sortedBy { it.timeMs }
    }
}
