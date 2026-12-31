package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import com.yehor.finora.designsystem.component.display.FigureMotion
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a figure lights up when it changes, character by character. */
class FigureSceneTest {

    /** These numbers are dots alone, so nothing is measured. */
    private fun drawing(text: String) = FigureDrawing(figureParts(text, null)!!, step = 8f, small = 5f, TextStyle.Default, mockk(), Density(1f))

    /** The places of the characters that are not lit when [old] gives way to [new]. */
    private fun relit(old: String, new: String, motion: FigureMotion = FigureMotion.Value): List<Int> {
        val scene = FigureScene.lit(drawing(old), old).next(drawing(new), new, motion)
        return scene.drawing.glyphs.indices.filter { scene.light(it, 0, 0, ms = 0f) < 1f }
    }

    @Test
    fun `only the digit that changed lights up again`() = assertEquals(listOf(3), relit("54.45", "54.95"))

    @Test
    fun `the same amount stays as it is`() = assertEquals(emptyList<Int>(), relit("54.45", "54.45"))

    @Test
    fun `a new place lights up with the digit that changed`() = assertEquals(listOf(0, 1), relit("9", "10"))

    @Test
    fun `without motion nothing is dark`() = assertEquals(emptyList<Int>(), relit("9", "10", FigureMotion.None))
}
