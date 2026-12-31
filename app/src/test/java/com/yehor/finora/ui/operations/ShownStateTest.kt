package com.yehor.finora.ui.operations

import org.junit.Assert.assertEquals
import org.junit.Test

/** What is on the receipt from the save until it has flown away. */
class ShownStateTest {
    private fun shown(before: String? = "54.45", saving: Boolean = true, tears: Boolean = true) =
        shownState(current = "", before = before, saving = saving, tears = tears)

    @Test fun `the saved entry stays on it while it flies`() = assertEquals("54.45", shown())

    @Test fun `once it is gone, or the save was refused, the form is shown`() = assertEquals("", shown(saving = false))

    @Test fun `without a flight there is nothing to wait for`() = assertEquals("", shown(tears = false))

    @Test fun `a screen that was recreated knows only the new entry`() = assertEquals("", shown(before = null))
}
