package com.yehor.finora.designsystem.component.guide

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One letter appears after another at this pace: faster than reading, so nobody waits for the text. */
internal const val LETTER_MS = 14L

/** Her mouth keeps a shape for this many letters, 84 ms: a syllable at this pace, and long enough not to flicker. */
private const val FRAME_LETTERS = 6

/** She draws a breath between two sentences. */
private const val SENTENCE_PAUSE_MS = 140L

/** And a shorter one at a comma, a colon or a dash. */
private const val COMMA_PAUSE_MS = 60L

/** What may stand between the end of a sentence and the space behind it. */
private const val CLOSING_MARKS = "»”\")"

/** The shapes of Nora's mouth while she speaks, in the order of the cells in a drawing's mouth strip. */
internal enum class NoraMouth { SHUT, SMALL, WIDE, ROUND }

/** Lets Nora speak: remember one and give it to [SpokenText], which says the words, and to [Nora], whose mouth follows. */
@Stable
class NoraVoice {
    /** The shape of her mouth now; null while she says nothing and the drawing has its own. */
    internal var mouth: NoraMouth? by mutableStateOf(null)
}

/** The letters up to [end] appear while her mouth has the shape [mouth]; it keeps it for [pauseMs] after the last one. */
internal data class SpokenFrame(val end: Int, val mouth: NoraMouth, val pauseMs: Long = 0)

/**
 * How [text] is said: which letters appear with which shape of her mouth. A pause ends its frame early and shuts her
 * mouth, so she opens it again with the next word. The last frame is shut too and lasts as long as any other, however
 * few letters are left for it: from there she goes back to the drawing's own mouth.
 */
internal fun spokenFrames(text: String): List<SpokenFrame> = buildList {
    var start = 0
    while (start < text.length) {
        val full = minOf(start + FRAME_LETTERS, text.length)
        val pause = (start until full).firstOrNull { pauseAfter(text, it) > 0 }
        val end = if (pause == null) full else pause + 1
        add(
            when {
                end == text.length -> SpokenFrame(end, NoraMouth.SHUT, (FRAME_LETTERS - (end - start)) * LETTER_MS)
                pause != null -> SpokenFrame(end, NoraMouth.SHUT, pauseAfter(text, pause))
                else -> SpokenFrame(end, shapeOf(text.substring(start, end)).unlike(lastOrNull()?.mouth))
            },
        )
        start = end
    }
}

/** The pause after the letter at [index]: only at a mark with a space behind it, so never inside 3,50 or 1.5. */
private fun pauseAfter(text: String, index: Int): Long {
    if (text.getOrNull(index + 1)?.isWhitespace() != true) return 0
    val mark = if (text[index] in CLOSING_MARKS) text.getOrNull(index - 1) else text[index]
    return when (mark) {
        '.', '!', '?', '…' -> SENTENCE_PAUSE_MS
        ',', ';', ':', '—', '–' -> COMMA_PAUSE_MS
        else -> 0
    }
}

/** The shape of the last vowel, the one still heard when the frame ends. Without one, as in a number, her mouth is shut. */
private fun shapeOf(letters: String): NoraMouth = letters.reversed().firstNotNullOfOrNull(::vowelShape) ?: NoraMouth.SHUT

private fun vowelShape(letter: Char): NoraMouth? = when (letter.lowercaseChar()) {
    'а', 'я', 'э', 'a' -> NoraMouth.WIDE
    'о', 'ё', 'у', 'ю', 'o', 'u' -> NoraMouth.ROUND
    'е', 'и', 'ы', 'є', 'і', 'ї', 'e', 'i', 'y' -> NoraMouth.SMALL
    else -> null
}

/** The same shape twice in a row would look frozen: the second time her mouth goes halfway, or shuts if it is there. */
private fun NoraMouth.unlike(before: NoraMouth?): NoraMouth = when {
    this != before -> this
    this == NoraMouth.SMALL -> NoraMouth.SHUT
    else -> NoraMouth.SMALL
}
