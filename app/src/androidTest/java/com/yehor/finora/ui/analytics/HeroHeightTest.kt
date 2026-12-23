package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.Delta
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** The big figure of Home and Statistics keeps its height while its data loads or is missing, so nothing below jumps (#96). */
@RunWith(AndroidJUnit4::class)
class HeroHeightTest {

    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate.of(2026, 11, 20)

    private fun estimate(minor: Long) = Estimate(minor, CurrencyRegistry.get("UAH"), EstimateBasis.NATIVE)

    private fun cell(minor: Long) = Cell(estimate(minor), 3, emptySet(), overflowed = false, oldestFetchedAt = null)

    private fun month(month: Int): ResolvedPeriod {
        val from = LocalDate.of(2026, month, 1)
        return ResolvedPeriod(PeriodState().toPeriod(from), from, from.plusMonths(1).minusDays(1), 0, 1)
    }

    private fun show(hero: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = false) {
            Column {
                hero()
                Box(Modifier.testTag("below"))
            }
        }
    }

    private fun belowTop(): Float {
        rule.waitForIdle()
        return rule.onNodeWithTag("below").getUnclippedBoundsInRoot().top.value
    }

    @Test
    fun homeHeroIsAsTallWhileLoading() {
        var chart by mutableStateOf<HomeChart?>(null)
        show { HomeHero(HomePeriod.current(HomeMode.DAYS, today), today, chart) {} }
        val loading = belowTop()
        chart = HomeChart(BucketUnit.DAY, emptyList(), emptyList(), cell(120_000), cell(300_000), cell(180_000), currencyApprox = false)
        assertEquals(loading, belowTop(), 0.5f)
    }

    @Test
    fun statsHeroIsAsTallWithNothingToCompare() {
        var delta by mutableStateOf<Delta?>(Delta(estimate(-5_000), -80))
        show { StatsHero(Measure.EXPENSE, PeriodState(), month(11), month(10), today, cell(180_000), delta) }
        val compared = belowTop()
        delta = null
        // "↘" comes from a fallback font whose line is a pixel or two taller.
        assertEquals(compared, belowTop(), 1f)
    }
}
