package com.yehor.finora.ui.events

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.yehor.finora.R
import com.yehor.finora.SplitFixture
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.cancelAndJoinBlocking
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.TheirPurchaseDraft
import com.yehor.finora.domain.event.parties
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.ui.navigation.EventDetail
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** An event's page over the real database: 300 I paid and 120 Vadym paid, for me, him and Anna. */
class EventDetailScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fixture = SplitFixture()
    private val events get() = fixture.events
    private lateinit var viewModel: EventDetailViewModel
    private var event = 0L
    private var vadym = 0L
    private var settled: Triple<Owed, Money, Account?>? = null
    private var toSplit: Long? = null

    @Before
    fun setUp() = runBlocking {
        with(fixture) {
            december()
            vadym = account("Vadym")
            event = events.create("New Year", listOf(person("Vadym", vadym), person("Anna", anna)))
            events.setEvent(transactions.create(draft(30_000, day(10), text = "Auchan")), event)
            events.savePurchase(event, null, TheirPurchaseDraft(person("Vadym", vadym), pln(12_000), day(11), "Pizza", restaurants))
            Unit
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

    private fun now() = runBlocking { events.get(event) }!!

    private fun splitAll() = runBlocking {
        val plan = EventSplitPlanner(now().people, fixture.rates.observeTable().first()).plan(now().unsplit)
        events.split(event, plan.writes(), plan.newDebts)
    }

    private fun show(frame: @Composable (@Composable () -> Unit) -> Unit = { it() }) {
        rule.runOnUiThread { viewModel = EventDetailViewModel(EventDetail(event), events, fixture.accounts, fixture.transactions) }
        val actions = EventDetailActions(onSettle = { line, left, account -> settled = Triple(line, left, account) }, onSplit = { toSplit = it })
        rule.setContent { PreviewTheme(dark = true) { frame { EventDetailScreen(actions, viewModel) } } }
        rule.waitUntil(5_000) { viewModel.state.value.event != null }
    }

    private fun waitForText(text: String) = rule.waitUntil(5_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    /** Scrolls the page to [text]: its rows exist only while they are near. */
    private fun scrollTo(text: String) = rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    private fun balance(id: Long) = runBlocking { fixture.balance(id) }

    @Test
    fun whoHadAPurchaseIsChosenOnItsSheet() {
        show()
        scrollTo("Pizza")
        rule.onNodeWithText("Pizza").performClick()
        waitForText(text(R.string.event_each, pln(4_000).format()))
        rule.onNode(hasText("Anna") and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        waitForText(text(R.string.event_each, pln(6_000).format()))
        val pizza = now().purchases.first { it.note == "Pizza" }
        assertEquals(listOf("me", "Vadym"), pizza.parties(now().people).filter { it.takesPart }.map { it.person?.name ?: "me" })
        rule.onNodeWithText(text(R.string.event_split_this)).performClick()
        assertEquals(pizza.id, toSplit)
        // The row says that it is not for everybody.
        waitForText(text(R.string.event_planned_count, 2, 3))
    }

    @Test
    fun aLineIsExplainedAndSettled() {
        splitAll()
        show()
        scrollTo("Vadym → me")
        rule.onNodeWithText("Vadym → me").performClick()
        waitForText(text(R.string.event_line_left))
        rule.onNode(hasText(pln(-4_000).format()) and hasAnyAncestor(isDialog())).assertExists()
        rule.onNodeWithText(text(R.string.event_paid_back)).performClick()
        val (line, left, account) = settled!!
        assertEquals(Triple("Vadym", pln(6_000), fixture.main), Triple(line.from?.name, left, account?.id))
    }

    @Test
    fun fewerTransfersAreSwitchedOnAndOff() {
        splitAll()
        val before = listOf(vadym, fixture.anna).map(::balance)
        show()
        val title = text(R.string.event_fewest)
        scrollTo(title)
        rule.onNodeWithText(text(R.string.event_fewest_offer, 2, 3)).assertExists()
        rule.onNode(isToggleable() and hasText(title)).assertIsOff().performClick()
        // Anna pays me what she owes Vadym, who owes me less by it.
        rule.waitUntil(5_000) { listOf(vadym, fixture.anna).map(::balance) == listOf(before[0] - 4_000, before[1] + 4_000) }
        waitForText(text(R.string.event_fewest_on))
        scrollTo(title)
        rule.onNode(isToggleable() and hasText(title)).assertIsOn().performClick()
        rule.waitUntil(5_000) { listOf(vadym, fixture.anna).map(::balance) == before }
    }

    /** Opens "Debt transfer" and lets Anna settle up through [choice], a pill of hers. */
    private fun annaThrough(choice: String) {
        val title = text(R.string.debt_transfer)
        scrollTo(title)
        rule.onNodeWithText(title).performClick()
        waitForText(text(R.string.event_routes_note))
        rule.onNode(hasText("Anna") and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        rule.onNode(hasText(choice) and isSelectable() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
    }

    private fun done() = rule.onNode(hasText(text(R.string.transaction_form_tags_done)) and hasAnyAncestor(isDialog())).performClick()

    @Test
    fun somebodySettlesThroughMeAndDirectlyAgain() {
        splitAll()
        val before = listOf(vadym, fixture.anna).map(::balance)
        show()
        annaThrough(text(R.string.split_me))
        // Before anything is moved the sheet says what will come of it.
        rule.onNodeWithText(text(R.string.event_routes_payments, 2, 3)).assertExists()
        assertEquals(before, listOf(vadym, fixture.anna).map(::balance))
        done()
        // What Anna owes Vadym goes through me: she owes me more, and he owes me less.
        rule.waitUntil(5_000) { listOf(vadym, fixture.anna).map(::balance) == listOf(before[0] - 4_000, before[1] + 4_000) }
        waitForText(text(R.string.event_owes, "Anna", text(R.string.event_owes_me)))
        annaThrough(text(R.string.event_route_direct))
        done()
        rule.waitUntil(5_000) { listOf(vadym, fixture.anna).map(::balance) == before }
    }

    @Test
    fun aDebtBetweenOthersOffersTheTransfer() {
        splitAll()
        show()
        scrollTo("Anna → Vadym")
        rule.onNodeWithText("Anna → Vadym").performClick()
        waitForText(text(R.string.event_transfer_this))
        rule.onNodeWithText(text(R.string.event_transfer_this)).performClick()
        waitForText(text(R.string.event_routes_note))
        // Nobody can settle through whoever settles through them.
        rule.onNode(hasText("Anna") and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        rule.onNode(hasText("Vadym") and isSelectable() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        rule.onNode(hasText("Vadym") and !isSelectable() and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNode(hasText("Anna") and isSelectable() and hasAnyAncestor(isDialog())).assertDoesNotExist()
    }

    @Test
    fun theEventIsSettledOnceEverybodyHasPaid() {
        splitAll()
        show()
        waitForText(text(R.string.event_state_to_get, pln(16_000).format()))
        runBlocking {
            with(fixture) {
                listOf(vadym to 6_000L, anna to 10_000L).forEach { (debt, minor) ->
                    events.addTransfer(event, operations.insertTransfer(TransferDraft(debt, main, minor, minor, null, day(20), null)))
                }
            }
        }
        waitForText(text(R.string.event_all_settled))
        scrollTo(text(R.string.event_paid_title).uppercase())
        rule.onNodeWithText(text(R.string.event_paid_title).uppercase()).assertIsDisplayed()
    }

    /** CI's screen with the largest text: everything can be reached, and so can every part of the sheets. */
    @Test
    fun smallScreenAndLargeText() {
        splitAll()
        show { content ->
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) { Box(Modifier.requiredSize(320.dp, 640.dp)) { content() } }
        }
        listOf("Vadym → me", "Anna → Vadym", text(R.string.event_fewest), text(R.string.event_share_result), "Pizza").forEach {
            scrollTo(it)
            rule.onNodeWithText(it).assertIsDisplayed()
        }
        scrollTo("Vadym → me")
        rule.onNodeWithText("Vadym → me").performClick()
        waitForText(text(R.string.event_line_left))
        listOf(R.string.event_paid_back, R.string.event_remind, R.string.event_open_debt).forEach { rule.onNodeWithText(text(it)).assertExists() }
        rule.runOnIdle { viewModel.open(EventDialog.Routes) }
        waitForText(text(R.string.event_routes_note))
        rule.onNode(hasText("Anna") and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        rule.onNode(hasText("Vadym") and isSelectable() and hasAnyAncestor(isDialog())).performScrollTo().assertIsDisplayed()
        rule.onNode(hasText(text(R.string.transaction_form_tags_done)) and hasAnyAncestor(isDialog())).assertIsDisplayed()
    }
}
