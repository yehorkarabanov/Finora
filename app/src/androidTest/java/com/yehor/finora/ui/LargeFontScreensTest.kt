package com.yehor.finora.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.accounts.AccountRow
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.accounts.AccountsTotalHeader
import com.yehor.finora.ui.accounts.AccountsUiState
import com.yehor.finora.ui.accounts.ValuationCardState
import com.yehor.finora.ui.analytics.HomeChart
import com.yehor.finora.ui.analytics.HomeHero
import com.yehor.finora.ui.analytics.HomeMode
import com.yehor.finora.ui.analytics.HomePeriod
import com.yehor.finora.ui.analytics.StatsSectionTitle
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Room of a list on a 360dp wide phone. */
private val SCREEN = 328.dp

/** Parts of the main screens that lost text at font scale 2.0 on a 360dp wide phone (#95). */
@RunWith(AndroidJUnit4::class)
class LargeFontScreensTest {

    @get:Rule
    val rule = createComposeRule()

    private val uah = CurrencyRegistry.get("UAH")

    private val account = AccountWithBalance(
        Account(1, "Main card", uah, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0),
        Balance.Value(Money(11_469_625, uah)),
    )

    private fun show(content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Column(Modifier.requiredWidth(SCREEN)) { content() }
            }
        }
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val node = rule.onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.single()
    }

    /** The whole amount, its currency symbol included, is inside the screen. */
    private fun assertWholeAmount(text: String) {
        assertFalse(layoutOf(text).hasVisualOverflow)
        // As drawn: the plain semantics bounds ignore the scale of a shrunk amount.
        val node = rule.onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode().layoutInfo.coordinates
        val root = node.findRootCoordinates()
        val drawn = root.localBoundingBoxOf(node, clipBounds = false)
        assertTrue("$drawn", drawn.left >= -1f && drawn.right <= with(rule.density) { SCREEN.toPx() } + 1f)
    }

    @Test
    fun accountsTotalKeepsItsCurrency() {
        val total = Estimate(18_528_086, uah, EstimateBasis.NATIVE)
        show { AccountsTotalHeader(AccountsUiState(active = List(8) { account }), ValuationCardState(total, emptyList(), null)) }
        assertWholeAmount("185280.86")
    }

    @Test
    fun aLongHomeFigureIsScaledDownNotCut() {
        val today = LocalDate.of(2026, 11, 20)
        fun cell(minor: Long) = Cell(Estimate(minor, uah, EstimateBasis.NATIVE), 3, emptySet(), overflowed = false, oldestFetchedAt = null)
        val chart = HomeChart(BucketUnit.DAY, emptyList(), emptyList(), cell(1_234_567_890), cell(1_333_333_333), cell(98_765_443), currencyApprox = false)
        show { HomeHero(HomePeriod.current(HomeMode.DAYS, today), today, chart) {} }
        assertWholeAmount("12345678")
        assertFalse(layoutOf("987654").isLineEllipsized(0))
        assertWholeAmount("987654")
    }

    @Test
    fun accountNameIsReadable() {
        show { AccountRow(account, AccountTrend(listOf(1, 2, 3), -110_000), onOpen = {}, onRestore = null) }
        val name = layoutOf("Main card")
        assertFalse((0 until name.lineCount).any(name::isLineEllipsized))
    }

    @Test
    fun statisticsTitleIsNotBrokenByItsLink() {
        show { StatsSectionTitle("Категории", link = "Показать операции", onLink = {}) }
        assertEquals(1, layoutOf("Категории").lineCount)
    }
}
