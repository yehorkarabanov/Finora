package com.yehor.finora.ui.payments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "1 of 3" and the order of the stack. */
class PaymentStackStateTest {
    private val state = PaymentStackState()

    private fun count(vararg waiting: String): StackCount? {
        val count = stackCount(state.seen, waiting.toList())
        state.show(waiting.toList())
        assertEquals("the same once it is remembered", count, stackCount(state.seen, waiting.toList()))
        return count
    }

    @Test
    fun `a decision goes on, an undo goes back`() {
        assertEquals(StackCount(1, 3), count("a", "b", "c"))
        assertEquals(StackCount(2, 3), count("b", "c"))
        assertEquals(StackCount(3, 3), count("c"))
        assertEquals(StackCount(2, 3), count("b", "c"))
    }

    @Test
    fun `the last one can come back`() {
        count("a", "b")
        count("b")
        assertNull(count())
        assertEquals(StackCount(2, 2), count("b"))
    }

    @Test
    fun `a new payment makes the total larger`() {
        count("a", "b")
        count("b")
        assertEquals(StackCount(2, 3), count("n", "b"))
    }

    @Test
    fun `one payment is not counted`() {
        assertNull(count())
        assertNull(count("a"))
    }

    @Test
    fun `after everything was decided it starts anew`() {
        count("a", "b")
        count()
        assertNull(count("n"))
        assertEquals(StackCount(1, 2), count("m", "n"))
    }

    private fun order(front: String?) = stackOrder(sampleStack(), front).map { it.id }

    @Test
    fun `the picked one is in front, the others keep their order`() {
        assertEquals(listOf("1", "3", "2"), order(null))
        assertEquals(listOf("2", "1", "3"), order("2"))
        assertEquals("it was decided", listOf("1", "3", "2"), order("gone"))
    }

    /** The one picked before it must not take the place while the undone one is on its way. */
    @Test
    fun `an undone payment comes back in front of the picked one`() {
        val all = sampleStack()
        state.settle("3")
        state.returning = "2"
        val before = state.order(all.filter { it.id != "2" })
        assertEquals("3", before.first().id)
        state.settle(before.first().id)
        assertEquals("2", state.order(all).first().id)
        state.settle("2")
        assertEquals("2", state.order(all).first().id)
        assertNull(state.returning)
    }
}
