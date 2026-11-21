package com.yehor.finora.designsystem.chart

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawInTest {
    @Test fun firstDrawOfValuesAnimates() = assertEquals(0f, drawInStart(false, false, null, 7))

    @Test fun repeatOfDrawnValuesSkipsDrawIn() = assertEquals(1f, drawInStart(false, false, 7, 7))

    @Test fun differentValuesAnimate() = assertEquals(0f, drawInStart(false, false, 6, 7))

    @Test fun instantSkipsDrawIn() = assertEquals(1f, drawInStart(true, false, null, 7))

    @Test fun followingSkipsDrawIn() = assertEquals(1f, drawInStart(false, true, null, 7))
}
