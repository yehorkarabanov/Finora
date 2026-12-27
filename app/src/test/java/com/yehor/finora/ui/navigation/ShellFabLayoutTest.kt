package com.yehor.finora.ui.navigation

import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.navigation.AddFabBottomOffsetDp
import com.yehor.finora.designsystem.component.navigation.AddFabHeightDp
import com.yehor.finora.designsystem.component.navigation.MeltAbove
import com.yehor.finora.designsystem.component.navigation.PillRoom
import com.yehor.finora.designsystem.component.navigation.circlesRoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellFabLayoutTest {
    private val fabTop = (AddFabBottomOffsetDp + AddFabHeightDp).dp
    private val circles = circlesRoom(labelLine = 16.dp, gap = 20.dp)

    @Test
    fun lastListRowClearsTheFabWithAGap() {
        val contentEnd = PillRoom.content + fabClearance(PillRoom)
        assertTrue("content must end above the FAB top", contentEnd >= fabTop + 16.dp)
        assertEquals(72.dp, fabClearance(PillRoom))
        assertEquals(ShellContentBottomPaddingDp.dp, PillRoom.content)
    }

    @Test
    fun shellSnackbarSitsAboveTheFabOnlyWhenOneIsBound() {
        assertEquals(fabTop + 8.dp, PillRoom.message(overButton = true))
        assertEquals(80.dp, PillRoom.message(overButton = false))
    }

    /** A bar of circles without a system bar under it: 88dp, as in the mockup, and 14dp to whatever stands on it. */
    @Test
    fun nothingTouchesTheCircles() {
        assertEquals(88.dp, circles.top)
        assertEquals(102.dp, circles.buttonBottom)
        assertEquals(102.dp, circles.message(overButton = false))
        assertEquals(164.dp, circles.message(overButton = true))
        assertTrue("the last row ends before it melts", circles.content >= circles.top + MeltAbove)
        assertEquals("the same gap over the button as with the pill", 24.dp, circles.content + fabClearance(circles) - circles.buttonBottom - circles.buttonHeight)
    }
}
