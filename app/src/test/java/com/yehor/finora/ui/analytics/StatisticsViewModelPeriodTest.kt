package com.yehor.finora.ui.analytics

import androidx.lifecycle.SavedStateHandle
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * StatisticsViewModel needs concrete repositories and no fakes exist, so this proves isolation at the
 * level the ViewModel uses: one PeriodHolder per instance over its own SavedStateHandle, whose
 * period feeds AnalyticsEnvironment.observe.
 */
class StatisticsViewModelPeriodTest {
    private fun holder(initial: PeriodState? = null) =
        PeriodHolder(SavedStateHandle(), initial) { LocalDate.of(2026, 11, 20) }

    @Test
    fun changingOnePeriodLeavesTheOtherUntouched() {
        val first = holder()
        val second = holder()
        first.select(PeriodKind.YEAR)
        first.shift(-1)
        assertEquals(PeriodState(), second.period.value)
        second.setCustom(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2))
        assertEquals(PeriodState(PeriodKind.YEAR, offset = -1), first.period.value)
    }

    @Test
    fun startPeriodFromKeyIsInheritedThenIndependent() {
        val parent = holder()
        parent.select(PeriodKind.WEEK)
        val child = holder(PeriodStateCodec.decode(PeriodStateCodec.encode(parent.period.value)))
        assertEquals(parent.period.value, child.period.value)
        child.select(PeriodKind.YEAR)
        assertEquals(PeriodState.preset(PeriodKind.WEEK), parent.period.value)
    }
}
