package com.yehor.finora.ui.operations

import com.yehor.finora.designsystem.component.display.FigureMotion
import com.yehor.finora.designsystem.component.display.FigureSize
import org.junit.Assert.assertEquals
import org.junit.Test

/** What is typed lights up as it is typed, wherever that is; over the details the amount is only shown. */
class AmountMotionTest {

    @Test
    fun `the amount on the keypad and a share in a sheet are typed`() {
        assertEquals(FigureMotion.Typed, amountMotion(FigureSize.Keypad))
        assertEquals(FigureMotion.Typed, amountMotion(FigureSize.Hero))
    }

    @Test
    fun `the amount over the details is there`() = assertEquals(FigureMotion.None, amountMotion(FigureSize.Details))
}
