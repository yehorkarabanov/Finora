package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodSwipeTest {
    private val today = LocalDate.of(2026, 11, 27)
    private val zone = ZoneId.of("UTC")
    private val monday = DayOfWeek.MONDAY

    private fun PeriodState.range() = resolve(today, zone, monday).let { it.fromDate to it.toDateInclusive }

    @Test fun leftDragPastThresholdGoesForward() = assertEquals(1, periodSwipeStep(-60f, 0f, 48f, 100f, true))

    @Test fun rightDragPastThresholdGoesBack() = assertEquals(-1, periodSwipeStep(60f, 0f, 48f, 100f, true))

    @Test fun shortSlowDragDoesNothing() = assertEquals(0, periodSwipeStep(-20f, -50f, 48f, 100f, true))

    @Test fun shortFastFlingCounts() = assertEquals(1, periodSwipeStep(-20f, -400f, 48f, 100f, true))

    @Test fun forwardSwipeBlockedAtCurrentPeriod() {
        assertEquals(0, periodSwipeStep(-60f, 0f, 48f, 100f, false))
        assertEquals(-1, periodSwipeStep(60f, 0f, 48f, 100f, false))
    }

    @Test fun monthStepsOneMonth() = assertEquals(
        LocalDate.of(2026, 10, 1) to LocalDate.of(2026, 10, 31),
        PeriodState().shifted(-1, today).range(),
    )

    @Test fun yearStepsOneYear() = assertEquals(
        LocalDate.of(2025, 1, 1) to LocalDate.of(2025, 12, 31),
        PeriodState.preset(PeriodKind.YEAR).shifted(-1, today).range(),
    )

    @Test fun customStepsByItsOwnLength() = assertEquals(
        LocalDate.of(2026, 10, 22) to LocalDate.of(2026, 10, 31),
        PeriodState.custom(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10)).shifted(-1, today).range(),
    )

    @Test fun currentPeriodCannotGoForward() {
        assertEquals(false, PeriodState().canShiftForward(today, zone, monday))
        assertEquals(false, PeriodState.preset(PeriodKind.YEAR).canShiftForward(today, zone, monday))
        assertEquals(
            false,
            PeriodState.custom(LocalDate.of(2026, 11, 20), today).canShiftForward(today, zone, monday),
        )
        assertEquals(true, PeriodState(offset = -1).canShiftForward(today, zone, monday))
    }
}
