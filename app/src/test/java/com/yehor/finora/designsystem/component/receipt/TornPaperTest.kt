package com.yehor.finora.designsystem.component.receipt

import com.yehor.finora.designsystem.motion.FinoraMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a saved receipt is while it flies away. */
class TornPaperTest {
    private fun at(ms: Int, reduced: Boolean = false) = TornPaper(ms.toFloat(), reduced)

    @Test fun `it starts in its place`() {
        assertEquals(0f, at(0).offset(sink = 7f, height = 500f, top = 88f), 0f)
        assertEquals(0f, at(0).tilt, 0f)
    }

    @Test fun `it sinks before it goes up`() = assertEquals(7f, at(FinoraMotion.RECEIPT_LOOSE_MS).offset(7f, 500f, 88f), 0.01f)

    @Test fun `it leaves the whole screen, also a low one over a keyboard`() =
        listOf(200f, 1_500f).forEach { height -> assertTrue(at(FinoraMotion.RECEIPT_TEAR_MS).offset(7f, height, 160f) <= -(height + 160f)) }

    @Test fun `without motion it fades where it is`() {
        assertEquals(0f, at(FinoraMotion.RECEIPT_FADE_MS, reduced = true).offset(7f, 500f, 88f), 0f)
        assertEquals(0f, at(FinoraMotion.RECEIPT_FADE_MS, reduced = true).paperAlpha, 0f)
    }
}
