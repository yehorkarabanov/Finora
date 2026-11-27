package com.yehor.finora.designsystem.component.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChipsRowTest {
    @Test fun overflowUnderLimit() = assertEquals(3 to 0, chipsOverflow(3, 6))
    @Test fun overflowOverLimit() = assertEquals(6 to 3, chipsOverflow(9, 6))
    @Test fun overflowEmpty() = assertEquals(0 to 0, chipsOverflow(0, 6))
    @Test fun overflowByOne() = assertEquals(6 to 1, chipsOverflow(7, 6))
    @Test fun stateEmptyIsNull() = assertNull(chipsStateDescription(emptyList()))
    @Test fun stateLabels() = assertEquals("work, trip", chipsStateDescription(listOf("work", "trip")))
}
