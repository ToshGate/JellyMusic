package com.jellymusic.player.data

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** One alphabetical order for every list that shows an A-Z index, so the
 * order on screen and the letter each item is filed under can never
 * disagree (the server's own SortName can strip leading words such as
 * "The", which would put "The Beatles" among the B's but under T).
 *
 * Items are grouped by [letterOf] first - '#' (digits, symbols, non-Latin
 * scripts) before 'A'..'Z' - then ordered by name ignoring case and accents.
 * That keeps every letter's items contiguous, which the index relies on. */
object AlphabeticalOrder {
    const val OTHER = '#'

    /** The index shown for the strip: '#' then A-Z. */
    val LETTERS: List<Char> = listOf(OTHER) + ('A'..'Z').toList()

    private val collator: Collator = Collator.getInstance(Locale.getDefault()).apply {
        strength = Collator.PRIMARY
    }

    /** The first letter or digit of [name], ignoring leading punctuation. */
    private fun significantStart(name: String?): String =
        name.orEmpty().trim().dropWhile { !it.isLetterOrDigit() }

    /** 'A'..'Z' for names starting with a Latin letter (accents ignored, so
     * "Édith" files under E), otherwise '#'. */
    fun letterOf(name: String?): Char {
        val first = significantStart(name).firstOrNull() ?: return OTHER
        val base = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).firstOrNull() ?: return OTHER
        val upper = base.uppercaseChar()
        return if (upper in 'A'..'Z') upper else OTHER
    }

    private val comparator: Comparator<String?> = Comparator { a, b ->
        val letterA = letterOf(a)
        val letterB = letterOf(b)
        if (letterA != letterB) {
            letterA.compareTo(letterB) // '#' (35) sorts before 'A' (65)
        } else {
            collator.compare(significantStart(a), significantStart(b))
        }
    }

    fun <T> sort(items: List<T>, name: (T) -> String?): List<T> =
        items.sortedWith { x, y -> comparator.compare(name(x), name(y)) }
}
