package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.ui.unit.IntOffset
import com.yehor.finora.designsystem.component.display.splitAmount

/** Rows of every drawing. */
internal const val DOT_ROWS = 7

/** Where the dots of a line of text are: x is the column, y the row from the top. */
internal class DotLayout(
    val dots: List<IntOffset>,
    /** Up to the last dot; the gap after a character is counted only between two of them. */
    val columns: Int,
    /** The first column of every character, and at the end [columns]. */
    val starts: List<Int>,
)

/** Our own drawings of digits, money signs and the letters of the wordmark, 5 dots by 7. */
internal object DotMatrix {
    /** Columns of a space, which has no gap of its own. */
    private const val SPACE = 3
    private const val GAP = 1

    /** After a plus or a minus, which would stick to its number. */
    const val SIGN_GAP = 3
    private const val SIGNS = "+−-"

    /** A drawing: its columns without the gap, and the dots. */
    private class Glyph(val columns: Int, val dots: List<IntOffset>)

    /** Null when [text] has a character without a drawing. */
    fun layout(text: String): DotLayout? {
        val dots = mutableListOf<IntOffset>()
        val starts = mutableListOf<Int>()
        var column = 0
        var end = 0
        for (char in text) {
            starts += column
            if (char in Spaces) {
                column += SPACE
                end = column
            } else {
                val glyph = Glyphs[char] ?: return null
                glyph.dots.mapTo(dots) { IntOffset(it.x + column, it.y) }
                end = column + glyph.columns
                column = end + if (char in SIGNS) SIGN_GAP else GAP
            }
        }
        return DotLayout(dots, end, starts + end)
    }

    private val Spaces = setOf(' ', '\u00A0', '\u202F')

    /** Row by row, from the top. */
    private fun glyph(rows: String) = Glyph(5, rows.indices.filter { rows[it] == '1' }.map { IntOffset(it % 5, it / 5) })

    private val Zero = glyph("01110100011000110001100011000101110")

    private val Minus = Glyph(4, List(4) { IntOffset(it, 3) })

    private val Glyphs: Map<Char, Glyph> = mapOf(
        '0' to Zero,
        '1' to glyph("00100011000010000100001000010001110"),
        '2' to glyph("01110100010000100110010001000011111"),
        '3' to glyph("11110000010000101110000010000111110"),
        '4' to glyph("00010001100101010010111110001000010"),
        '5' to glyph("11111100001111000001000011000101110"),
        '6' to glyph("01110100001000011110100011000101110"),
        '7' to glyph("11111000010001000100010000100001000"),
        '8' to glyph("01110100011000101110100011000101110"),
        '9' to glyph("01110100011000101111000010000101110"),
        '+' to glyph("00000001000010011111001000010000000"),
        '−' to Minus,
        // Plain decimal text has a hyphen for a minus.
        '-' to Minus,
        '.' to Glyph(1, listOf(IntOffset(0, 6))),
        ',' to Glyph(2, listOf(IntOffset(1, 5), IntOffset(0, 6))),
        '%' to glyph("11000110010001000100010001001100011"),
        '/' to glyph("00001000010001000100010001000010000"),
        '≈' to glyph("00000010011011000000010011011000000"),
        '$' to glyph("00100011111010001110001011111000100"),
        '€' to glyph("00111010001111001000111100100000111"),
        '₴' to glyph("01110000011111100100111111000001110"),
        '₽' to glyph("01110010010100101110010001111001000"),
        'z' to glyph("00000000001111100010001000100011111"),
        'ł' to glyph("01100001000011000100011000010001110"),
        'F' to glyph("11111100001000011110100001000010000"),
        'I' to glyph("01110001000010000100001000010001110"),
        'N' to glyph("10001110011100110101100111001110001"),
        'O' to Zero,
        'R' to glyph("11110100011000111110101001001010001"),
        'A' to glyph("01110100011000111111100011000110001"),
    )
}

/** A piece of a figure: [text] at [offset] of the whole, with its [dots], or null for a symbol in the text font. A [quiet] one is grey. */
internal class FigurePart(val text: String, val offset: Int, val small: Boolean, val dots: DotLayout?, val quiet: Boolean = false)

/** Before a converted amount. */
private const val ABOUT = "≈ "

/** The number, and what follows it without being a part of it: a currency symbol. */
private val NumberThenSymbol = Regex("""^(.*\d[.,]?)(\D*)$""")

/**
 * [text] and [symbol] as the pieces a figure is drawn from: a quiet "≈", the whole number, its small decimals, the small symbol. Null when
 * the dots cannot spell the number: it would have a hole.
 */
internal fun figureParts(text: String, symbol: String?): List<FigurePart>? {
    val (number, tail) = NumberThenSymbol.matchEntire(text)?.destructured?.toList() ?: listOf(text, "")
    val (whole, fraction) = splitAmount(number)
    val parts = mutableListOf<FigurePart>()
    fun add(piece: String, offset: Int, small: Boolean, dots: DotLayout?) {
        if (piece.isNotEmpty()) parts += FigurePart(piece, offset, small, dots)
    }
    val about = if (whole.startsWith(ABOUT)) ABOUT.length else 0
    if (about > 0) parts += FigurePart(ABOUT, 0, small = false, DotMatrix.layout(ABOUT), quiet = true)
    add(whole.drop(about), about, small = false, dots = DotMatrix.layout(whole.drop(about)) ?: return null)
    add(fraction, whole.length, small = true, dots = DotMatrix.layout(fraction) ?: return null)
    val inText = tail.trim()
    add(inText, number.length + tail.indexOfFirst { !it.isWhitespace() }, small = true, dots = DotMatrix.layout(inText))
    if (symbol != null) add(symbol, text.length + 1, small = true, dots = DotMatrix.layout(symbol))
    return parts
}
