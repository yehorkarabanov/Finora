package com.yehor.finora.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.LabeledFigure
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.OpeningBalance
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.ExportLine
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.ui.accounts.AccountHeaderCard
import com.yehor.finora.ui.accounts.AccountRow
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.accounts.AccountsTotalHeader
import com.yehor.finora.ui.accounts.AccountsUiState
import com.yehor.finora.ui.accounts.TotalTypesContent
import com.yehor.finora.ui.accounts.TypeTotal
import com.yehor.finora.ui.accounts.ValuationCardState
import com.yehor.finora.ui.analytics.HomeChart
import com.yehor.finora.ui.analytics.HomeHero
import com.yehor.finora.ui.analytics.HomeMode
import com.yehor.finora.ui.analytics.HomePeriod
import com.yehor.finora.ui.analytics.StatsSectionTitle
import com.yehor.finora.ui.common.AccountPickerContent
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.data.CsvExportContent
import com.yehor.finora.ui.data.CsvExportUiState
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.payments.PaymentSuggestionsContent
import com.yehor.finora.ui.payments.sampleStack
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Room of a list on a 360dp wide phone. */
private val SCREEN = 328.dp
private const val SCREEN_TAG = "screen"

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

    private fun show(style: StyleId = StyleId.FINORA, content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = false, style = style) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Column(Modifier.requiredWidth(SCREEN).testTag(SCREEN_TAG)) { content() }
            }
        }
    }

    private fun layoutOf(text: String, whole: Boolean = false): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val node = rule.onNodeWithText(text, substring = !whole, useUnmergedTree = true).fetchSemanticsNode()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.single()
    }

    /** The whole amount, its currency symbol included, is inside the screen. */
    private fun assertWholeAmount(text: String) {
        assertFalse(layoutOf(text).hasVisualOverflow)
        // As drawn: the plain semantics bounds ignore the scale of a shrunk amount.
        val node = rule.onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode().layoutInfo.coordinates
        // Not the root: the device may be narrower than SCREEN (320dp on CI).
        val screen = rule.onNodeWithTag(SCREEN_TAG).fetchSemanticsNode().layoutInfo.coordinates
        val drawn = screen.localBoundingBoxOf(node, clipBounds = false)
        assertTrue("$drawn", drawn.left >= -1f && drawn.right <= with(rule.density) { SCREEN.toPx() } + 1f)
    }

    @Test
    fun accountsTotalKeepsItsCurrency() {
        val total = Estimate(18_528_086, uah, EstimateBasis.NATIVE)
        val card = ValuationCardState(total, emptyList(), null, countedAccounts = 3, allAccounts = 8)
        show { AccountsTotalHeader(AccountsUiState(active = List(8) { account }), card, onOpenTypes = {}, onRestore = {}) }
        assertWholeAmount("185\u00A0280.86")
    }

    @Test
    fun theOpeningBalanceIsNotBrokenIntoLetters() {
        val opened = OpeningBalance(1, Money(11_145_625, uah), 1_780_000_000_000)
        show { AccountHeaderCard(AccountDetail(account.account, account.balance, opened, null), archived = false, AccountTrend(emptyList(), 324_000)) }
        val lines = layoutOf("111\u00A0456.25").lineCount
        assertTrue("$lines lines", lines <= 3)
    }

    @Test
    fun threeFiguresInARowAreWhole() {
        val amounts = listOf("+1\u00A0234.50 ₴", "−123\u00A0456.78 ₴", "−122\u00A0222.28 ₴")
        show {
            Row {
                amounts.forEach { amount ->
                    LabeledFigure(
                        "Переводы",
                        { AmountText(amount, AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false) },
                        Modifier.weight(1f).testTag(amount),
                    )
                }
            }
        }
        amounts.forEach { amount ->
            val column = rule.onNodeWithTag(amount, useUnmergedTree = true).fetchSemanticsNode()
            column.children.forEach { text ->
                val node = text.layoutInfo.coordinates
                val drawn = column.layoutInfo.coordinates.localBoundingBoxOf(node, clipBounds = false)
                val whole = mutableListOf<TextLayoutResult>().also { text.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
                assertTrue("$amount is cut", !whole.isLineEllipsized(0) && whole.size.width >= whole.multiParagraph.maxIntrinsicWidth - 1)
                assertTrue("$amount $drawn", drawn.left >= -1f && drawn.right <= column.size.width + 1f)
            }
        }
    }

    @Test
    fun accountPillShowsTheWholeBalanceAndARecognizableName() {
        show {
            // The calculator toggle takes 56dp of the row.
            Box(Modifier.width(272.dp)) {
                AccountSelectorPill(account.account, Money(11_469_625, uah), DecimalFormatSymbols(Locale.US), onClick = {})
            }
        }
        val balance = layoutOf("696.25")
        assertTrue("${balance.size.width}", balance.size.width >= balance.multiParagraph.maxIntrinsicWidth - 1)
        assertTrue("the name is not recognizable", layoutOf("Main").getLineEnd(0, visibleEnd = true) >= "Main".length)
    }

    @Test
    fun aLongHomeFigureIsScaledDownNotCut() {
        val today = LocalDate.of(2026, 11, 20)
        fun cell(minor: Long) = Cell(Estimate(minor, uah, EstimateBasis.NATIVE), 3, emptySet(), overflowed = false, oldestFetchedAt = null)
        val chart = HomeChart(BucketUnit.DAY, emptyList(), emptyList(), cell(1_234_567_890), cell(1_333_333_333), cell(98_765_443), currencyApprox = false)
        show { HomeHero(HomePeriod.current(HomeMode.DAYS, today), today, chart) {} }
        assertWholeAmount("12\u00A0345\u00A0678")
        assertFalse(layoutOf("987\u00A0654").isLineEllipsized(0))
        assertWholeAmount("987\u00A0654")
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

    /** One line, whole: neither broken inside a word nor cut. */
    private fun assertOneLine(text: String) = layoutOf(text).let {
        assertEquals("$text is broken", 1, it.lineCount)
        assertFalse("$text is cut", it.isLineEllipsized(0))
    }

    @Test
    fun namesInTheTotalsSheetAreWhole() {
        val investments = TypeTotal(AccountType.INVESTMENT, Estimate(1_200_000, uah, EstimateBasis.NATIVE), emptyList(), hasBalance = true, counted = false)
        show { TotalTypesContent(listOf(investments), onShowNow = {}, onByDefault = {}) }
        assertOneLine("Investments")
        assertOneLine("12\u00A0000.00 ₴")
    }

    @Test
    fun theNameToAddIsReadable() {
        show {
            AccountPickerContent(
                accounts = emptyList(),
                data = AccountPickerData(),
                selectedAccountId = null,
                onSelect = {},
                newDebt = NewDebtOption(uah) { _, _ -> },
            )
        }
        rule.onNode(hasSetTextAction()).performTextInput("Aleksander")
        val text = "Add “Aleksander”"
        val layout = layoutOf(text)
        (0 until layout.lineCount).forEach { line ->
            assertFalse("the name is cut", layout.isLineEllipsized(line))
            val end = layout.getLineEnd(line)
            assertTrue("broken inside a word at $end", end == text.length || text[end - 1] == ' ')
        }
        rule.onNodeWithText("UAH").assertIsDisplayed()
    }

    /** Each word of a button is whole, and both can be pressed. */
    @Test
    fun theButtonsOfAPaymentAreWhole() {
        show(StyleId.NOTHING) { PaymentSuggestionsContent(sampleStack(), emptyMap(), remember { SnackbarHostState() }, {}, {}, {}) }
        rule.onNodeWithContentDescription("Skip: Biedronka").assertIsDisplayed()
        rule.onNodeWithContentDescription("Add: Biedronka").assertIsDisplayed()
        assertOneLine("Skip")
    }

    @Test
    fun theExportShowsItsWordsWhole() {
        val file = "Finora-transactions-2026-12-31.csv"
        val line = ExportLine(OperationType.EXPENSE, 0, "Groceries", Money(-31_840, uah))
        val state = CsvExportUiState(summary = ExportSummary(1, 0, 0, listOf("UAH"), listOf(line)), isCounted = true, listsLoaded = true)
        rule.setContent {
            PreviewTheme(dark = false, style = StyleId.NOTHING) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    CsvExportContent(state, ZoneOffset.UTC, file, onBack = {}, onFilterChange = {}, onExport = {})
                }
            }
        }
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val words = listOf(
            R.string.filter_type_expenses, R.string.filter_type_income, R.string.filter_type_transfers,
            R.string.filter_period, R.string.csv_export_all_time, R.string.filter_categories, R.string.csv_export_any_tags, R.string.csv_export_action,
        ).map(resources::getString) + listOf(file, "Groceries", "318.40")
        words.forEach { word ->
            val shown = layoutOf(word, whole = word == resources.getString(R.string.csv_export_action))
            // Not hasVisualOverflow: a word that does not wrap is laid out in all the room there is, which is wider than the word.
            val lines = 0 until shown.lineCount
            assertFalse("$word is shortened", lines.any(shown::isLineEllipsized))
            assertTrue("$word is wider than its place", lines.all { shown.getLineRight(it) - shown.getLineLeft(it) <= shown.size.width + 1 })
            assertTrue("$word is higher than its place", shown.multiParagraph.height <= shown.size.height + 1)
        }
        rule.onNodeWithText(resources.getString(R.string.csv_export_action)).assertIsDisplayed()
    }
}
