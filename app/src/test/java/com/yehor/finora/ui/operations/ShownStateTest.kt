package com.yehor.finora.ui.operations

import org.junit.Assert.assertEquals
import org.junit.Test

/** What is on the receipt while it flies away after "Add another". */
class ShownStateTest {
    private fun shown(before: String? = "54.45", saved: Int = 1, handled: Int = 0, tears: Boolean = true) =
        shownState(current = "", before = before, savedCount = saved, handledCount = handled, tears = tears)

    @Test fun `the saved entry stays on it while it flies`() = assertEquals("54.45", shown())

    @Test fun `once it is gone the next entry is shown`() = assertEquals("", shown(handled = 1))

    @Test fun `without a flight there is nothing to wait for`() = assertEquals("", shown(tears = false))

    @Test fun `a screen that was recreated knows only the new entry`() = assertEquals("", shown(before = null))
}
