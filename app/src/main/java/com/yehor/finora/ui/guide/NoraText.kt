package com.yehor.finora.ui.guide

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.ui.common.NBSP

/** Lines of about the same length, and no single word on the last one. */
internal fun TextStyle.forWords(): TextStyle = copy(lineBreak = LineBreak.Paragraph.copy(strategy = LineBreak.Strategy.Balanced))

internal fun TextStyle.forTitle(): TextStyle = copy(lineBreak = LineBreak.Heading)

/** What Nora says, with its short words kept off the ends of lines. A large text has room for fewer letters. */
@Composable
internal fun String.tidied(): String {
    val longest = if (isLargeText()) 14 else 24
    return remember(this, longest) { withShortWordsKept(this, longest) }
}

/** Up to this length a word does not end a line: "а", "в", "не", "I", "to". */
private const val SHORT_WORD = 2

/** The first word of a sentence may be longer: "Вот" or "The" alone at the end of a line looks left behind. */
private const val SHORT_START = 4

/** Russian and Ukrainian particles belong to the word before them. */
private val PARTICLES = setOf("бы", "би", "б", "же", "ж", "ли", "ль")
private const val DASHES = "—–"
private const val SENTENCE_ENDS = ".!?…\n"
private const val OPENING_MARKS = "«“„\"("

/**
 * [text] with spaces that don't break a line where a short word would be left at its end, before a dash and before a
 * particle. No more than [longest] letters are kept together: what is wider than the line would break inside a word. The
 * result is as long as [text].
 */
internal fun withShortWordsKept(text: String, longest: Int): String {
    val result = StringBuilder(text)
    // Where the words that are already kept together begin.
    var start = 0
    text.forEachIndexed { i, char ->
        if (char == '\n') start = i + 1
        if (char != ' ') return@forEachIndexed
        val end = text.wordEnd(i + 1)
        if (text.belongTogether(i, end) && end - start <= longest) result[i] = NBSP else start = i + 1
    }
    return result.toString()
}

private fun String.wordEnd(from: Int): Int = (from until length).firstOrNull { this[it].isWhitespace() } ?: length

/** Whether the words around the space at [space] stay on one line; the second one ends at [end]. */
private fun String.belongTogether(space: Int, end: Int): Boolean {
    val next = substring(space + 1, end)
    if (next.isEmpty()) return false
    if (next.all { it in DASHES } || next.trimEnd { !it.isLetter() }.lowercase() in PARTICLES) return true
    val from = (space - 1 downTo 0).firstOrNull { this[it].isWhitespace() }?.plus(1) ?: 0
    val word = substring(from, space).trimStart { it in OPENING_MARKS }
    if (word.isEmpty() || word.lowercase() in PARTICLES || !word.all { it.isLetterOrDigit() }) return false
    val startsSentence = from == 0 || this[from - 1] == '\n' || substring(0, from).trimEnd(' ').lastOrNull()?.let { it in SENTENCE_ENDS } == true
    return word.length <= if (startsSentence) SHORT_START else SHORT_WORD
}
