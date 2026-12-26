package com.yehor.finora.designsystem.component.list

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.StyleId
import org.junit.Assert.assertEquals
import org.junit.Test

/** A day of operations: one card with lines between its rows, or a stack of slices, as the look has it. */
class ListSliceTest {

    @Test
    fun `joined slices make one card with lines between its rows`() {
        val style = StyleId.NOTHING
        assertEquals(SliceLook(top = 20.dp, bottom = 0.dp, gap = 0.dp, divider = true), slice(style, 0, 3))
        assertEquals(SliceLook(top = 0.dp, bottom = 0.dp, gap = 0.dp, divider = true), slice(style, 1, 3))
        assertEquals(SliceLook(top = 0.dp, bottom = 20.dp, gap = 0.dp, divider = false), slice(style, 2, 3))
        assertEquals(SliceLook(top = 20.dp, bottom = 20.dp, gap = 0.dp, divider = false), slice(style, 0, 1))
    }

    @Test
    fun `slices of the first look stand apart`() {
        val style = StyleId.FINORA
        assertEquals(SliceLook(top = 24.dp, bottom = 4.dp, gap = 0.dp, divider = false), slice(style, 0, 3))
        assertEquals(SliceLook(top = 4.dp, bottom = 4.dp, gap = FinoraSpacing.xs, divider = false), slice(style, 1, 3))
        assertEquals(SliceLook(top = 4.dp, bottom = 24.dp, gap = FinoraSpacing.xs, divider = false), slice(style, 2, 3))
        assertEquals(SliceLook(top = 24.dp, bottom = 24.dp, gap = 0.dp, divider = false), slice(style, 0, 1))
    }

    private fun slice(id: StyleId, index: Int, count: Int): SliceLook {
        val style = FinoraStyle.of(id, dark = true)
        val outer: Dp = style.shapes.xl
        return sliceLook(index, count, joined = style.traits.joinedRows, outer = outer, inner = style.shapes.xs)
    }
}
