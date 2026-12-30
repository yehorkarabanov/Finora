package com.yehor.finora.ui.navigation

import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.navigation.PillRoom
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.component.navigation.capsuleRoom
import com.yehor.finora.designsystem.theme.FinoraSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellFabLayoutTest {
    private val fabTop = Dimens.Navigation.AddFabBottom + Dimens.Navigation.AddFabHeight
    private val capsule = capsuleRoom(gap = 20.dp)

    @Test
    fun lastListRowClearsTheFabWithAGap() {
        val contentEnd = PillRoom.content + fabClearance(PillRoom)
        assertTrue("content must end above the FAB top", contentEnd >= fabTop + 16.dp)
        assertEquals(72.dp, fabClearance(PillRoom))
        assertEquals(88.dp, PillRoom.content)
    }

    @Test
    fun shellSnackbarSitsAboveTheFabOnlyWhenOneIsBound() {
        assertEquals(fabTop + 8.dp, PillRoom.message(overButton = true))
        assertEquals(80.dp, PillRoom.message(overButton = false))
    }

    /** A capsule without a system bar under it: 84dp, and 16dp to whatever stands on it. */
    @Test
    fun nothingTouchesTheCapsule() {
        assertEquals(84.dp, capsule.top)
        assertEquals(100.dp, capsule.buttonBottom)
        assertEquals(100.dp, capsule.message(overButton = false))
        assertEquals(164.dp, capsule.message(overButton = true))
        assertTrue("the last row ends over the capsule", capsule.content >= capsule.top + FinoraSpacing.lg)
        assertEquals("the same gap over the button as with the pill", 24.dp, capsule.content + fabClearance(capsule) - capsule.buttonBottom - capsule.buttonHeight)
    }
}
