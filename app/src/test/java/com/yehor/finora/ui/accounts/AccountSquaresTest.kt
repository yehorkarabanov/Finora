package com.yehor.finora.ui.accounts

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountSquaresTest {

    @Test
    fun `the last of an odd number is alone`() = assertEquals(listOf(2, 2, 1), squareRows(List(5) { it }, 2).map { it.size })

    @Test
    fun `no accounts give no rows`() = assertEquals(emptyList<List<Int>>(), squareRows(emptyList<Int>(), 2))

    @Test
    fun `one column has a row for each`() = assertEquals(listOf(listOf("a"), listOf("b")), squareRows(listOf("a", "b"), 1))
}
