package com.yehor.finora.designsystem.nothing.chart

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareDotsTest {

    @Test
    fun `the largest fills the row and the others their part of it`() = assertEquals(listOf(30, 15, 3), listOf(1f, 0.5f, 0.1f).map { shareDots(it, 30) })

    @Test
    fun `a share too small for a dot has one`() = assertEquals(1, shareDots(0.001f, 30))

    @Test
    fun `nothing has none`() = assertEquals(listOf(0, 0, 0), listOf(0f, -1f, Float.NaN).map { shareDots(it, 30) })

    @Test
    fun `it stays inside the row`() = assertEquals(listOf(30, 0), listOf(shareDots(1.4f, 30), shareDots(1f, 0)))
}
