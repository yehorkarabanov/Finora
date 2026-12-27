package com.yehor.finora.designsystem.dots

import androidx.compose.animation.core.Animatable
import com.yehor.finora.designsystem.motion.FinoraMotion

/** What the dots of a figure do when it appears and when it changes. Without motion the end state is there at once. */
enum class FigureMotion {
    None,

    /** An amount that is told: it lights up dot by dot, later only the digits that changed. */
    Value,

    /** An amount that is typed: it is there, and only what is typed lights up, or goes out. */
    Typed,
}

/**
 * For every character of [new] the place in [old] of the one that stays lit as it, null when it has to light up. Digits of
 * an amount are matched by what they stand for, so from the right; [typed] ones by what the change left before and after it. A
 * [separator] between them comes and goes by itself, and stays lit between the same two digits.
 */
internal fun <K> keptGlyphs(old: List<K>, new: List<K>, typed: Boolean, separator: (K) -> Boolean = { false }): List<Int?> {
    if (typed && (old.any(separator) || new.any(separator))) {
        val (oldDigits, newDigits) = listOf(old, new).map { all -> all.indices.filterNot { separator(all[it]) } }
        val kept = keptGlyphs(oldDigits.map { old[it] }, newDigits.map { new[it] }, typed = true)
        val all = arrayOfNulls<Int>(new.size)
        kept.forEachIndexed { at, from -> all[newDigits[at]] = from?.let(oldDigits::get) }
        new.indices.filter { separator(new[it]) }.forEach { at ->
            val left = all.getOrNull(at - 1) ?: return@forEach
            if (all.getOrNull(at + 1) == left + 2 && old[left + 1] == new[at]) all[at] = left + 1
        }
        return all.toList()
    }
    val longer = old.size - new.size
    if (!typed) return new.indices.map { index -> (index + longer).takeIf { it in old.indices && old[it] == new[index] } }
    val shorter = minOf(old.size, new.size)
    val before = (0 until shorter).takeWhile { old[it] == new[it] }.size
    val after = (1..shorter - before).takeWhile { old[old.size - it] == new[new.size - it] }.size
    return new.indices.map { index ->
        when {
            index < before -> index
            index >= new.size - after -> index + longer
            else -> null
        }
    }
}

/** What may stand between the thousands; a space is no character of a figure. */
private val Separators = setOf(",", ".")

/** A character that lights up [begins] ms after the start of its scene, or began before it. */
private class GlyphLight(val begins: Float, val pace: DotPace) {
    fun at(column: Int, row: Int, ms: Float): Float = pace.light(column.toFloat(), row.toFloat(), ms - begins)
}

/** A character on its way out, [shift] px from where it was, and how lit it was when it had to go. */
internal class GoneGlyph(val glyph: FigureDrawing.Glyph, val shift: Float, private val was: (column: Int, row: Int) -> Float) {
    fun light(column: Int, row: Int, ms: Float): Float = was(column, row) * (1f - eased(ms, FinoraMotion.Dots.OUT_MS))
}

/** A [drawing] of [text] and how it comes to be seen: [clock] runs from 0 to [wholeMs]. */
internal class FigureScene private constructor(
    val drawing: FigureDrawing,
    val text: String,
    /** Null where the whole figure is lit from the start. */
    private val lights: List<GlyphLight>?,
    /** How far from its place every character begins, px. */
    private val shifts: List<Float>?,
    val gone: List<GoneGlyph>,
) {
    val clock = Animatable(0f)

    val wholeMs: Float = if (lights == null) 0f else maxOf(
        lights.indices.maxOfOrNull { lights[it].begins + lights[it].pace.length(drawing.glyphs[it].columns.toFloat()) } ?: 0f,
        if (gone.isEmpty()) 0f else FinoraMotion.Dots.OUT_MS.toFloat(),
        if (shifts?.any { it != 0f } == true) FinoraMotion.Dots.SLIDE_MS.toFloat() else 0f,
    )

    fun light(glyph: Int, column: Int, row: Int, ms: Float): Float = lights?.get(glyph)?.at(column, row, ms) ?: 1f

    fun shift(glyph: Int, ms: Float): Float = (shifts?.get(glyph) ?: 0f) * (1f - eased(ms, FinoraMotion.Dots.SLIDE_MS))

    /** This one gives way to [next] right now, however far it is. */
    fun next(next: FigureDrawing, text: String, motion: FigureMotion): FigureScene {
        if (motion == FigureMotion.None) return lit(next, text)
        val now = clock.value
        val typed = motion == FigureMotion.Typed
        val old = drawing.glyphs
        val kept = keptGlyphs(old.map { it.key }, next.glyphs.map { it.key }, typed) { !it.small && it.text in Separators }
        val shifts = next.glyphs.indices.map { index ->
            // Typed digits are at their places at once, as fast as they come; so are those of a figure that only got other room.
            val from = kept[index].takeIf { !typed && text != this.text } ?: return@map 0f
            old[from].left + shift(from, now) - next.glyphs[index].left
        }
        val lights = next.glyphs.indices.map { index ->
            val from = kept[index]
            when {
                from != null -> GlyphLight((lights?.get(from)?.begins ?: LONG_AGO) - now, lights?.get(from)?.pace ?: FinoraMotion.Dots.Changed)
                typed -> GlyphLight(0f, FinoraMotion.Dots.Typed)
                else -> GlyphLight(FinoraMotion.Dots.CHANGED_WAIT_MS.toFloat(), FinoraMotion.Dots.Changed)
            }
        }
        val gone = (old.indices - kept.filterNotNull().toSet()).map { index ->
            // A deleted digit goes out beside the one before it, wherever that is now.
            val beside = if (typed) kept.indices.lastOrNull { at -> kept[at].let { it != null && it < index } } else null
            val shift = if (beside != null) next.glyphs[beside].left - old[kept[beside]!!].left else shift(index, now)
            GoneGlyph(old[index], shift) { column, row -> light(index, column, row, now) }
        }
        return FigureScene(next, text, lights, shifts, gone)
    }

    companion object {
        /** Any light that began then is full. */
        private const val LONG_AGO = -1e6f

        fun lit(drawing: FigureDrawing, text: String) = FigureScene(drawing, text, null, null, emptyList())

        /** Dark at the start, lit from left to right. */
        fun lightingUp(drawing: FigureDrawing, text: String): FigureScene {
            val pace = FinoraMotion.Dots.Figure
            return FigureScene(drawing, text, drawing.glyphs.map { GlyphLight(it.left / drawing.step * pace.columnMs, pace) }, null, emptyList())
        }
    }
}
