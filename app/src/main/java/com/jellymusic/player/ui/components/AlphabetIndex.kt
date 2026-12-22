package com.jellymusic.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Vertical "# A B C ... Z" strip that filters a list by first letter.
 *
 * Tapping a letter calls [onLetterTap]; the caller decides what that means
 * (here: show only that letter, and tapping the selected letter again shows
 * everything). The [selected] letter is highlighted. Letters with nothing
 * under them ([available]) are dimmed and ignore taps.
 *
 * Place it at the end of a Box that also holds the list. */
@Composable
fun AlphabetIndex(
    letters: List<Char>,
    available: Set<Char>,
    selected: Char?,
    onLetterTap: (Char) -> Unit,
    modifier: Modifier = Modifier,
) {
    var heightPx by remember { mutableStateOf(0) }
    // The tap handler below lives inside pointerInput, which is only
    // restarted when `letters`/`available` change - without this it would
    // keep calling the first onLetterTap it ever saw, whose idea of which
    // letter is selected is long out of date (so tapping the selected
    // letter again never cleared the filter).
    val currentOnLetterTap by rememberUpdatedState(onLetterTap)

    Box(modifier = modifier.fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(28.dp)
                .onSizeChanged { heightPx = it.height }
                .pointerInput(letters, available) {
                    detectTapGestures { offset ->
                        if (heightPx > 0) {
                            val slot = (offset.y / heightPx * letters.size).toInt().coerceIn(0, letters.lastIndex)
                            val letter = letters[slot]
                            if (letter in available) currentOnLetterTap(letter)
                        }
                    }
                },
        ) {
            letters.forEach { letter ->
                val isSelected = letter == selected
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = letter.toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .alpha(if (letter in available) 1f else 0.3f)
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                            .width(22.dp),
                    )
                }
            }
        }
    }
}
