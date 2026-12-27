package com.yehor.finora.ui.operations

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransferDraftError
import java.text.DecimalFormatSymbols
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Nothing the user types, opens or gets wrong moves the account pill of an amount block (#96). */
@RunWith(AndroidJUnit4::class)
class AmountBlockTest {

    @get:Rule
    val rule = createComposeRule()

    private data class Frame(val width: Int, val fontScale: Float, val maxFontSize: TextUnit)

    private data class Shown(val amount: String = "12.50", val error: String? = null, val calculator: AmountCalculatorState = closed(), val caption: String? = null)

    private val frames = listOf(360, 412).flatMap { w -> listOf(1f, 2f).flatMap { s -> listOf(56.sp, 48.sp, 44.sp).map { Frame(w, s, it) } } }

    private var frame by mutableStateOf(frames.first())
    private var shown by mutableStateOf(Shown())

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val symbols = DecimalFormatSymbols(Locale.US)

    @Composable
    private fun Framed(content: @Composable () -> Unit) {
        val density = LocalDensity.current.density
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(density, frame.fontScale)) {
                Box(Modifier.requiredWidth(frame.width.dp), contentAlignment = Alignment.TopCenter) { content() }
            }
        }
    }

    @Composable
    private fun Block() = Framed {
        AmountBlock(
            sign = "−",
            amountText = shown.amount,
            currencySymbol = "₴",
            symbols = symbols,
            error = shown.error,
            maxFontSize = frame.maxFontSize,
            caret = key(frame) { rememberAmountCaret(shown.amount) },
            calculator = shown.calculator,
            caption = shown.caption,
        ) { Box(Modifier.testTag("pill").requiredSize(100.dp, 48.dp)) }
    }

    private fun pillTop() = rule.onNodeWithTag("pill").getUnclippedBoundsInRoot().top.value

    /** Every one of [cases] leaves the pill where the first one put it, on every frame. */
    private fun assertPillStays(vararg cases: Shown) {
        rule.setContent { Block() }
        frames.forEach { f ->
            frame = f
            val tops = cases.map { shown = it; rule.waitForIdle(); pillTop() }
            tops.forEachIndexed { i, top -> assertEquals("$f, ${cases[i]}", tops.first(), top, 0.5f) }
        }
    }

    @Test
    fun pillStaysForLongAmounts() =
        assertPillStays(Shown(""), Shown("1"), Shown("12345678.90"), Shown("123456789012.34"))

    @Test
    fun pillStaysForErrors() = assertPillStays(
        Shown(),
        Shown(error = "Enter an amount"),
        Shown(error = context.getString(R.string.transaction_form_error_amount_precise)),
    )

    @Test
    fun pillStaysWithCalculatorOpen() = assertPillStays(Shown(), Shown(calculator = open("12+3")))

    @Test
    fun pillStaysOnTheReceivedSide() = assertPillStays(Shown(), Shown(caption = "They receive"))

    @Test
    fun longestAmountStaysOnOneLine() {
        frame = Frame(360, 2f, 56.sp)
        shown = Shown("123456789012.34")
        rule.setContent { Block() }
        val amount = rule.onNodeWithText("₴", substring = true, useUnmergedTree = true)
        val results = mutableListOf<TextLayoutResult>()
        amount.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(results)) }
        assertEquals(1, results.single().lineCount)
        val bounds = amount.fetchSemanticsNode().layoutInfo.coordinates.boundsInRoot()
        val density = amount.fetchSemanticsNode().layoutInfo.density.density
        assertTrue("$bounds", bounds.width <= 360 * density)
        assertFalse(results.single().hasVisualOverflow)
    }

    /** The caret goes where the finger is, also in a number that had to be made smaller. */
    @Test
    fun aTapPlacesTheCaretInTheFirstLook() = assertTapPlacesCaret(StyleId.FINORA)

    @Test
    fun aTapPlacesTheCaretInDots() = assertTapPlacesCaret(StyleId.NOTHING)

    private fun assertTapPlacesCaret(style: StyleId) {
        var amount by mutableStateOf("1234.50")
        lateinit var caret: AmountCaret
        rule.setContent {
            PreviewTheme(dark = false, style = style) {
                Box(Modifier.requiredWidth(280.dp).height(80.dp)) {
                    caret = rememberAmountCaret(amount)
                    EditorAmount("−", amount, "₴", symbols, isError = false, caret = caret)
                }
            }
        }
        for (typed in listOf("1234.50", "123456789012.34")) {
            amount = typed
            rule.waitForIdle()
            val shown = AmountKeypad.format(typed, symbols.groupingSeparator, symbols.decimalSeparator)
            val display = AmountKeypad.rawToDisplay(typed, 2)
            val node = rule.onNodeWithText("$shown ₴", useUnmergedTree = true)
            // Between the 2 and the 3: one step past each side the caret must go elsewhere.
            val places = (1..199).map { it / 200f }.map { part ->
                node.performTouchInput { click(Offset(width * part, centerY)) }
                rule.runOnIdle { AmountKeypad.rawToDisplay(typed, caret.indexIn(typed)) }
            }
            assertTrue("$typed: $places", display in places)
            assertEquals("$typed: the caret runs along the number", places.sorted(), places)
            val middle = places.indices.filter { places[it] == display }.let { it[it.size / 2] + 1 } / 200f
            node.performTouchInput { click(Offset(width * middle, centerY)) }
            rule.waitForIdle()
            val x = caretX(node.captureToImage().toPixelMap())
            assertEquals("$typed: the caret is drawn there", middle, x, 0.04f)
        }
    }

    /** The caret is the only thing with a colour of its own, as a part of the width; in a small number it is less than a pixel wide. */
    private fun caretX(map: PixelMap): Float {
        fun colour(x: Int) = (0 until map.height).sumOf { y -> map[x, y].let { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) }.toDouble() }
        return (0 until map.width).maxBy(::colour) / map.width.toFloat()
    }

    @Test
    fun longErrorIsReadableInRussian() {
        val ru = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag("ru")) })
        val error = ru.getString(R.string.transaction_form_error_amount_precise)
        frame = Frame(360, 2f, 44.sp)
        shown = Shown(error = error)
        rule.setContent { DeviceConfigurationOverride(DeviceConfigurationOverride.Locales(LocaleList("ru"))) { Block() } }
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(error).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(results)) }
        assertFalse(results.single().hasVisualOverflow)
        assertTrue(rule.onNodeWithText(error).getUnclippedBoundsInRoot().bottom.value <= pillTop() + 0.5f)
    }

    // The real blocks, so their wiring is covered too.

    private fun account(id: Long, name: String, currency: String) =
        Account(id, name, CurrencyRegistry.get(currency), AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0)

    private val card = account(1, "Main card", "UAH")
    private val savings = account(2, "Savings", "USD")

    private fun accountTop(name: String) =
        rule.onNode(hasText(name, substring = true) and hasClickAction()).getUnclippedBoundsInRoot().top.value

    private fun transaction(text: String = "", errors: Set<TransactionDraftError> = emptySet()) =
        TransactionEditUiState(amountText = text, selectedAccountId = card.id, accounts = listOf(PickableAccount(card, false)), errors = errors)

    @Test
    fun expenseIncomeAmountPillStays() {
        var state by mutableStateOf(transaction())
        var calculator by mutableStateOf(closed())
        rule.setContent {
            Framed {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ExpenseIncomeAmount(state, editorLayoutFor(700.dp), rememberAmountCaret(state.amountText), calculator, {}, {})
                }
            }
        }
        val top = accountTop(card.name)
        state = transaction("123456789012.34")
        rule.waitForIdle()
        assertEquals(top, accountTop(card.name), 0.5f)
        state = transaction("1.234", setOf(TransactionDraftError.AMOUNT_TOO_PRECISE)).copy(kind = TransactionKind.INCOME)
        rule.waitForIdle()
        rule.onNodeWithText(context.getString(R.string.transaction_form_error_amount_precise)).assertIsDisplayed()
        assertEquals(top, accountTop(card.name), 0.5f)
        calculator = open("1/0")
        rule.waitForIdle()
        rule.onNodeWithText(context.getString(R.string.calculator_error_divide_by_zero)).assertIsDisplayed()
        assertEquals(top, accountTop(card.name), 0.5f)
    }

    @Test
    fun transferPillStaysWhenSwitchingSides() {
        var target by mutableStateOf(TransferTarget.SENT)
        var state by mutableStateOf(
            TransferEditUiState(
                sourceAccountId = card.id, destAccountId = savings.id, sentText = "1000", receivedText = "24.10",
                receivedLinked = false, allAccounts = listOf(card, savings),
            ),
        )
        rule.setContent {
            Framed {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TransferAmount(
                        state, target, { target = it }, editorLayoutFor(700.dp), rememberAmountCaret(state.textFor(target), target),
                        closed(), TransferFormActions(), {},
                    )
                }
            }
        }
        val top = accountTop(card.name)
        target = TransferTarget.RECEIVED
        rule.waitForIdle()
        assertEquals(top, accountTop(savings.name), 0.5f)
        state = state.copy(errors = setOf(TransferDraftError.RECEIVED_AMOUNT_TOO_PRECISE))
        rule.waitForIdle()
        assertEquals(top, accountTop(savings.name), 0.5f)
    }

    @Test
    fun recurringFormPillStays() {
        var amount by mutableStateOf("")
        var error by mutableStateOf<String?>(null)
        rule.setContent {
            Framed {
                FormAmountSection(amount, "−", card.currency, null, error, symbols, {}, closed()) {
                    AccountSelectorPill(card, null, symbols, {})
                }
            }
        }
        val top = accountTop(card.name)
        amount = "123456789012.34"
        error = context.getString(R.string.transaction_form_error_amount_range)
        rule.waitForIdle()
        assertEquals(top, accountTop(card.name), 0.5f)
    }

    @Test
    fun smallestScreenKeepsPillErrorAndNext() {
        data class Case(val language: String, val fontScale: Float, val calculator: Boolean)
        val cases = listOf("en", "ru", "uk").flatMap { l -> listOf(1f, 2f).flatMap { s -> listOf(false, true).map { Case(l, s, it) } } }
        var case by mutableStateOf(cases.first())
        // Without the calculator the longest error of the form, with it the calculator's own.
        val state = transaction("1.234", setOf(TransactionDraftError.AMOUNT_TOO_PRECISE))
        rule.setContent {
            val calculator = remember(case) { if (case.calculator) open("12/0") else closed() }
            val override = DeviceConfigurationOverride.Locales(LocaleList(case.language)) then DeviceConfigurationOverride.FontScale(case.fontScale)
            DeviceConfigurationOverride(override) {
                PreviewTheme(dark = false) {
                    Box(Modifier.requiredSize(360.dp, 640.dp)) {
                        EditorScaffold(
                            stage = EditorStage.AMOUNT,
                            onStageChange = {},
                            topBar = { Box(Modifier.height(48.dp)) },
                            amount = { layout -> ExpenseIncomeAmount(state, layout, rememberAmountCaret("1.234"), calculator, {}, {}) },
                            keypad = { layout ->
                                Box(Modifier.testTag("keypad")) { ExpenseIncomeKeypad(state, {}, layout, rememberAmountCaret("1.234"), calculator) }
                            },
                            shelfScroll = rememberScrollState(),
                            shelfContent = {},
                            shelfFooter = {},
                        )
                    }
                }
            }
        }
        cases.forEach {
            case = it
            rule.waitForIdle()
            val localized = context.createConfigurationContext(
                Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(it.language)) },
            )
            val pill = rule.onNode(hasText(card.name, substring = true) and hasClickAction()).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$it: pill ${pill.bottom - pill.top}", pill.bottom - pill.top >= 47.5.dp)
            assertTrue("$it: pill over the keypad", pill.bottom <= rule.onNodeWithTag("keypad").getUnclippedBoundsInRoot().top)
            rule.onNodeWithText(localized.getString(R.string.editor_next)).assertIsDisplayed()

            val error = localized.getString(
                if (it.calculator) R.string.calculator_error_divide_by_zero else R.string.transaction_form_error_amount_precise,
            )
            val results = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(error).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(results)) }
            val text = results.single()
            assertTrue("$it: error cut", !text.didOverflowHeight && (0 until text.lineCount).none(text::isLineEllipsized))
            assertTrue("$it: error over the pill", rule.onNodeWithText(error).getUnclippedBoundsInRoot().bottom <= pill.top + 0.5.dp)
        }
    }

    private companion object {
        fun closed() = AmountCalculatorState.initial()

        fun open(keys: String) = closed().apply {
            open("")
            keys.forEach { key(it.toString(), 2) }
        }
    }
}
