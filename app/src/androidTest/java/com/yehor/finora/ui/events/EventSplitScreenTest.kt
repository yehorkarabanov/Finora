package com.yehor.finora.ui.events

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.yehor.finora.R
import com.yehor.finora.SplitFixture
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.cancelAndJoinBlocking
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventState
import com.yehor.finora.domain.event.TheirPurchaseDraft
import com.yehor.finora.domain.event.parties
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EventSplit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The split page over the real database: by hand, and with an AI's answer taken from the clipboard. */
class EventSplitScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fixture = SplitFixture()
    private val events get() = fixture.events
    private lateinit var viewModel: EventSplitViewModel
    private var event = 0L
    private var auchan = 0L
    private var pizza = 0L
    private var vadym = 0L
    private var closed = false

    @Before
    fun setUp() = runBlocking {
        with(fixture) {
            december()
            vadym = account("Vadym")
            event = events.create("New Year", listOf(person("Vadym", vadym), person("Anna", anna)))
            val expense = transactions.create(draft(30_000, day(10), text = "Auchan"))
            events.setEvent(expense, event)
            pizza = events.savePurchase(event, null, TheirPurchaseDraft(person("Vadym", vadym), pln(12_000), day(11), "Pizza", null))
            auchan = events.get(event)!!.purchases.first { it.id != pizza }.id
        }
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancelAndJoinBlocking()
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private fun person(name: String, account: Long?) = EventPersonDraft(null, name, 0xFF16A34A, account)

    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun count(id: Int, n: Int) = rule.activity.resources.getQuantityString(id, n, n)

    private fun show(ai: Boolean = false, frame: @Composable (@Composable () -> Unit) -> Unit = { it() }) {
        rule.runOnUiThread {
            viewModel = with(fixture) {
                EventSplitViewModel(
                    EventSplit(event, ai = ai), events, accounts, categories, rates,
                    AccountPickerSource(accounts, settings, IcuNameMatcher(Dispatchers.Default), Dispatchers.Default),
                    SavedStateHandle(),
                )
            }
        }
        rule.setContent { PreviewTheme(dark = true) { frame { EventSplitScreen(openAi = ai, onBack = { closed = true }, viewModel = viewModel) } } }
        rule.waitUntil(5_000) { !viewModel.state.value.loading }
    }

    /** The page's button: [label] is all it says, while a row that asks for the same has a label of its own too. */
    private fun button(vararg label: String) = SemanticsMatcher("button '${label.joinToString()}'") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.map { it.text } == label.toList()
    } and hasClickAction()

    /** The card of a purchase: the lines of the result name it too. */
    private fun purchase(title: String) = rule.onNode(hasText(title) and isSelectable())

    private fun balance(id: Long) = runBlocking { fixture.balance(id) }

    private fun waitForText(text: String) = rule.waitUntil(5_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun byHand() {
        val (oldVadym, oldAnna) = balance(vadym) to balance(fixture.anna)
        show()
        // All that is missing is a category, so the button itself opens the choice.
        rule.onNode(button(text(R.string.transaction_form_error_category_missing))).assertIsEnabled().performClick()
        waitForText("Restaurants")
        rule.onNodeWithText("Restaurants").performClick()
        val split = count(R.plurals.event_split_cta, 2)
        waitForText(split)
        assertEquals(oldVadym, balance(vadym))
        rule.onNodeWithText(split).assertIsEnabled().performClick()
        rule.waitUntil(5_000) { closed }
        assertEquals(oldVadym + 10_000 - 4_000, balance(vadym))
        assertEquals(oldAnna + 10_000, balance(fixture.anna))
        assertEquals(EventState.SPLIT, runBlocking { events.get(event) }?.state)
    }

    @Test
    fun aPurchaseLeftForLaterIsNotWritten() {
        val old = balance(vadym)
        show()
        purchase("Pizza").performScrollTo().performClick()
        waitForText(count(R.plurals.event_split_cta, 1))
        rule.onNodeWithText(text(R.string.event_split_later)).assertExists()
        purchase("Auchan").performScrollTo().performClick()
        waitForText(text(R.string.event_split_choose))
        rule.onNodeWithText(text(R.string.event_split_choose)).assertIsNotEnabled()
        purchase("Auchan").performScrollTo().performClick()
        val one = count(R.plurals.event_split_cta, 1)
        waitForText(one)
        rule.onNodeWithText(one).performClick()
        rule.waitUntil(5_000) { closed }
        assertEquals(old + 10_000, balance(vadym))
        assertEquals(EventState.PARTLY_SPLIT, runBlocking { events.get(event) }?.state)
    }

    private fun paste(text: String) {
        rule.runOnUiThread {
            rule.activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("answer", text))
        }
        rule.onNodeWithText(text(R.string.event_ai_paste)).performScrollTo().performClick()
    }

    @Test
    fun withAnAnswer() {
        show(ai = true)
        waitForText(text(R.string.event_ai_paste))
        val code = runBlocking { events.get(event) }!!.code
        // Not an answer: it says so and nothing changes.
        paste("Who had the pizza?")
        waitForText(text(R.string.event_ai_error_missing))

        // Drinks for 100 were mine and Vadym's, Denys is not in the event, and the pizza doesn't add up.
        paste(
            """Here you are! {"event": "$code", "purchases": [
              {"id": $auchan, "parts": [{"amount": "100.00", "for": {"Me": 1, "Vadym": 1}}, {"amount": "rest", "for": {"Me": 1, "Денис": 1}}]},
              {"id": $pizza, "parts": [{"amount": "50", "for": {"Me": 1}}]}]} Anything else?""",
        )
        waitForText(text(R.string.event_names_title))
        rule.onNodeWithText("Денис").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.event_names_use)).performScrollTo().assertIsNotEnabled()
        // His debt exists, though he isn't in the event: it is offered by the sound of the name.
        waitForText("Denys")
        rule.onNodeWithText("Denys").performScrollTo().performClick()
        rule.onNodeWithText(text(R.string.event_names_use)).performScrollTo().performClick()

        waitForText(text(R.string.event_answer_partly))
        rule.onNodeWithText(text(R.string.event_answer_too_little, pln(7_000).format()), substring = true).assertExists()
        // Everybody has another share now, so the pills say them.
        listOf("Vadym" to "50", "Denys" to "100", text(R.string.split_me) to "150").forEach { (name, share) -> rule.onNode(button(name, share)).assertExists() }
        // The sheet can be opened again for a corrected answer.
        rule.onNodeWithText(text(R.string.event_split_ai)).performScrollTo().performClick()
        waitForText(text(R.string.event_ai_paste))
        rule.onNodeWithText(text(R.string.event_ai_paste)).performScrollTo().assertIsDisplayed()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitUntil(5_000) { rule.onAllNodesWithText(text(R.string.event_ai_paste)).fetchSemanticsNodes().isEmpty() }
        val old = listOf(vadym, fixture.anna, fixture.denys).map(::balance)
        rule.onNodeWithText(count(R.plurals.event_split_cta, 1)).assertIsEnabled().performClick()
        rule.waitUntil(5_000) { closed }
        assertEquals(old.zip(listOf(5_000L, 0L, 10_000L), Long::plus), listOf(vadym, fixture.anna, fixture.denys).map(::balance))
        assertEquals(listOf("Vadym", "Anna", "Denys"), runBlocking { events.get(event) }!!.people.map { it.name })
    }

    @Test
    fun theSheetOfSomeoneElsesPurchase() {
        show()
        rule.onAllNodesWithText(text(R.string.event_exact_shares))[1].performScrollTo().performClick()
        waitForText(text(R.string.transaction_form_tags_done))
        // I leave it: what is left of the bill is the payer's and Anna's, and I have no expense to put into a category.
        rule.onAllNodes(hasText(text(R.string.split_me)) and hasAnyAncestor(isDialog()))[0].performScrollTo().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("Денис")
        waitForText("Denys")
        rule.onNodeWithText("Denys").performScrollTo().performClick()
        rule.onNodeWithText(text(R.string.transaction_form_tags_done)).performClick()
        waitForText(text(R.string.event_each, pln(4_000).format()))
        rule.onNodeWithText(count(R.plurals.event_split_cta, 2)).assertIsEnabled()
        // Denys has joined the event, but not the purchase that was equal among the others.
        rule.onNodeWithText(text(R.string.event_each, pln(10_000).format())).assertExists()
        assertEquals(listOf("me", "Vadym", "Anna"), sharing(auchan))
        assertEquals(listOf("Vadym", "Anna", "Denys"), sharing(pizza))
    }

    /** Who has a part in a purchase as the event has it, whatever the page shows. */
    private fun sharing(purchase: Long): List<String> = runBlocking { events.get(event) }!!.let { now ->
        now.purchases.first { it.id == purchase }.parties(now.people).filter { it.takesPart }.map { it.person?.name ?: "me" }
    }

    @Test
    fun aTapOnAPillTakesSomebodyOut() {
        val (oldVadym, oldAnna) = balance(vadym) to balance(fixture.anna)
        show()
        rule.onNodeWithText(text(R.string.event_each, pln(10_000).format())).assertExists()
        // The first Anna is in the groceries, the second in the pizza.
        rule.onAllNodes(button("Anna"))[0].performScrollTo().performClick()
        waitForText(text(R.string.event_each, pln(15_000).format()))
        rule.onAllNodes(button(text(R.string.split_me)))[1].performScrollTo().performClick()
        waitForText(text(R.string.event_each, pln(6_000).format()))
        // Without a part of mine there is no expense, and so no category to choose.
        val split = count(R.plurals.event_split_cta, 2)
        waitForText(split)
        rule.waitUntil(5_000) { sharing(auchan) == listOf("me", "Vadym") && sharing(pizza) == listOf("Vadym", "Anna") }
        assertEquals(oldVadym, balance(vadym))
        rule.onNodeWithText(split).performClick()
        rule.waitUntil(5_000) { closed }
        assertEquals(oldVadym + 15_000, balance(vadym))
        assertEquals(oldAnna, balance(fixture.anna))
    }

    /** Before anything is written, a tap on a line of the result says which purchases it comes from and how it was worked out. */
    @Test
    fun aLineOfTheResultIsExplainedBeforeTheSplit() {
        // Olga's debt is in euros, the purchases are not: 75 zł is 18.75 €.
        runBlocking { fixture.rate("PLN", "EUR", "0.25") }
        val olga = runBlocking { fixture.account("Olga", "EUR").also { events.addPeople(event, listOf(person("Olga", it))) } }
        val before = listOf(vadym, fixture.anna, olga).map(::balance)
        show()
        rule.onNodeWithText("Vadym → me").performScrollTo().performClick()
        waitForText(text(R.string.event_line_total))
        fun inSheet(text: String, substring: Boolean = false) = rule.onNode(hasText(text, substring = substring) and hasAnyAncestor(isDialog()))
        inSheet("Auchan").assertIsDisplayed()
        inSheet(text(R.string.event_part_equal, pln(30_000).format(), 4)).assertIsDisplayed()
        // His pizza makes it less by what I had of it.
        inSheet(pln(-3_000).format()).assertIsDisplayed()
        inSheet("${text(R.string.split_my_share)}: ${text(R.string.event_part_equal, pln(12_000).format(), 4)}").assertIsDisplayed()
        inSheet(pln(4_500).format()).assertIsDisplayed()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitUntil(5_000) { rule.onAllNodesWithText(text(R.string.event_line_total)).fetchSemanticsNodes().isEmpty() }

        rule.onNodeWithText(text(R.string.event_line_converted, pln(7_500).format())).assertExists()
        rule.onNodeWithText("Olga → me").performScrollTo().performClick()
        waitForText(text(R.string.event_line_total))
        inSheet("= ${pln(7_500).format()}", substring = true).assertIsDisplayed()
        inSheet(text(R.string.event_part_debt, "EUR"), substring = true).assertIsDisplayed()
        // The share and what it comes to.
        assertEquals(2, rule.onAllNodes(hasText("18.75", substring = true) and hasAnyAncestor(isDialog())).fetchSemanticsNodes().size)
        assertEquals(before, listOf(vadym, fixture.anna, olga).map(::balance))
    }

    /** CI's screen with the largest text: the button stays, and everything can be scrolled to. */
    @Test
    fun smallScreenAndLargeText() {
        show(frame = { content ->
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) { Box(Modifier.requiredSize(320.dp, 640.dp)) { content() } }
        })
        rule.onNode(button(text(R.string.transaction_form_error_category_missing))).assertIsDisplayed()
        purchase("Pizza").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Anna → Vadym")[0].performScrollTo().assertIsDisplayed()
        assertTrue(rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty())
    }
}
