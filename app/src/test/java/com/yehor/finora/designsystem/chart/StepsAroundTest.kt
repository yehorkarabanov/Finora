package com.yehor.finora.designsystem.chart

import org.junit.Assert.assertEquals
import org.junit.Test

class StepsAroundTest {
    private fun steps(past: Int, ahead: Int) =
        List(past) { TimeStep("p$it", StepMark.Done) } + List(ahead) { TimeStep("n$it", if (it == 0) StepMark.Next else StepMark.Later) }

    private fun shown(past: Int, ahead: Int) = stepsAround(steps(past, ahead), 5).map { it.label }

    @Test
    fun `the next one is in the middle when there is enough on both sides`() = assertEquals(listOf("p2", "p3", "n0", "n1", "n2"), shown(4, 5))

    @Test
    fun `without a past it begins with the next one`() = assertEquals(listOf("n0", "n1", "n2", "n3", "n4"), shown(0, 5))

    @Test
    fun `of what has ended the last ones are left`() = assertEquals(listOf("p1", "p2", "p3", "p4", "p5"), shown(6, 0))

    @Test
    fun `few are all shown`() = assertEquals(listOf("p0", "n0"), shown(1, 1))
}
