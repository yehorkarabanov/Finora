package com.yehor.finora.ui.analytics

import androidx.lifecycle.SavedStateHandle
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PeriodHolderTest {
    private val today = LocalDate.of(2026, 11, 20)
    private fun holder(saved: SavedStateHandle = SavedStateHandle(), initial: PeriodState? = null) =
        PeriodHolder(saved, initial) { today }

    @Test
    fun startsAtThisMonth() {
        assertEquals(PeriodState(), holder().period.value)
    }

    @Test
    fun selectGoesToPreset() {
        val h = holder()
        h.shift(-3)
        h.select(PeriodKind.YEAR)
        assertEquals(PeriodState.preset(PeriodKind.YEAR), h.period.value)
    }

    @Test
    fun setCustomAndShift() {
        val h = holder()
        val range = PeriodState.custom(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 10))
        h.setCustom(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 10))
        assertEquals(range, h.period.value)
        h.shift(-1)
        assertEquals(range.shifted(-1, today), h.period.value)
        h.select(PeriodKind.MONTH)
        h.shift(-2)
        assertEquals(PeriodState(offset = -2), h.period.value)
    }

    @Test
    fun setStoresExactState() {
        val h = holder()
        val s = PeriodState(PeriodKind.WEEK, offset = 4)
        h.set(s)
        assertEquals(s, h.period.value)
    }

    @Test
    fun everyChangeIsSavedAndRestored() {
        val saved = SavedStateHandle()
        val h = holder(saved)
        h.select(PeriodKind.WEEK)
        assertEquals(PeriodStateCodec.encode(h.period.value), saved.get<String>(PeriodHolder.KEY))
        h.shift(-1)
        assertEquals(PeriodStateCodec.encode(h.period.value), saved.get<String>(PeriodHolder.KEY))
        h.setCustom(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 5))
        assertEquals(PeriodStateCodec.encode(h.period.value), saved.get<String>(PeriodHolder.KEY))
        assertEquals(h.period.value, holder(saved).period.value)
    }

    @Test
    fun initialUsedOnlyWithoutSavedValue() {
        val initial = PeriodState(PeriodKind.YEAR)
        assertEquals(initial, holder(initial = initial).period.value)
        val saved = SavedStateHandle()
        holder(saved).select(PeriodKind.WEEK)
        assertEquals(PeriodState.preset(PeriodKind.WEEK), holder(saved, initial).period.value)
    }

    @Test
    fun resetGoesBackToThisMonth() {
        val saved = SavedStateHandle()
        val h = holder(saved)
        h.select(PeriodKind.YEAR)
        h.resetToDefault()
        assertEquals(PeriodState(), h.period.value)
        assertEquals(PeriodState(), holder(saved).period.value)
    }
}
