package com.yehor.finora.designsystem.component.list

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which threads of a tree go on under each of its rows. */
class ThreadedRowTest {
    @Test
    fun `a row without a parent has no thread`() = assertEquals(listOf(emptyList<Boolean>(), emptyList()), threadsOf(listOf(0, 0)))

    @Test
    fun `it goes on to the next child and ends at the last one`() =
        assertEquals(listOf(emptyList(), listOf(true), listOf(false), emptyList()), threadsOf(listOf(0, 1, 1, 0)))

    /** Food › Cafes › Coffee, Food › Groceries: the thread of Food passes Coffee on its way to Groceries. */
    @Test
    fun `the thread of a grandparent passes`() =
        assertEquals(listOf(emptyList(), listOf(true), listOf(true, false), listOf(false)), threadsOf(listOf(0, 1, 2, 1)))

    @Test
    fun `it does not reach the children of another parent`() =
        assertEquals(listOf(emptyList(), listOf(false), emptyList(), listOf(false)), threadsOf(listOf(0, 1, 0, 1)))
}
