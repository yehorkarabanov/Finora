package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PeriodStateCodecTest {

    @Test
    fun roundTripsEveryKind() {
        for (kind in PeriodKind.entries) {
            val state = if (kind == PeriodKind.CUSTOM) {
                PeriodState.custom(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 9))
            } else {
                PeriodState(kind = kind, offset = -2)
            }
            assertEquals(state, PeriodStateCodec.decode(PeriodStateCodec.encode(state)))
        }
    }

    @Test
    fun roundTripsDefaultAndArbitraryCustomRange() {
        val default = PeriodState()
        assertEquals(default, PeriodStateCodec.decode(PeriodStateCodec.encode(default)))
        val custom = PeriodState.custom(LocalDate.of(2019, 12, 31), LocalDate.of(2027, 1, 2))
        assertEquals(custom, PeriodStateCodec.decode(PeriodStateCodec.encode(custom)))
    }

    @Test
    fun garbageDecodesToNull() {
        assertNull(PeriodStateCodec.decode("garbage"))
        assertNull(PeriodStateCodec.decode(""))
        assertNull(PeriodStateCodec.decode("NOPE|0||"))
        assertNull(PeriodStateCodec.decode("MONTH|x||"))
        assertNull(PeriodStateCodec.decode("CUSTOM|0|bad|bad"))
    }
}
