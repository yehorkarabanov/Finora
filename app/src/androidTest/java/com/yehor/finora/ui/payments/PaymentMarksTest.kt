package com.yehor.finora.ui.payments

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.domain.model.StyleId
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What was on the page of payments is not new any more, and the page itself marks nothing as new. */
@RunWith(AndroidJUnit4::class)
class PaymentMarksTest {
    @get:Rule(order = 0)
    val page = PaymentPage(samplePayments(), seen = listOf("2"))

    @get:Rule(order = 1)
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val costa = samplePayments().first().let { it.copy(id = "4", shop = "Costa", paidAt = it.paidAt - 3_600_000) }

    private fun show(style: StyleId = StyleId.NOTHING) {
        page.show(rule, style)
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Zara")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitUntilSeen() = rule.waitUntil(5_000) { page.fresh().isEmpty() }
    private fun leaveTheApp() = rule.runOnIdle { page.phone.lifecycle.currentState = Lifecycle.State.CREATED }
    private fun comeBack() = rule.runOnIdle { page.phone.lifecycle.currentState = Lifecycle.State.RESUMED }

    private fun assertNoMarks(style: StyleId) {
        show(style)
        listOf("Biedronka", "Zara").forEach { shop ->
            assertEquals(shop, 0, rule.onAllNodes(hasContentDescription(context.getString(R.string.mark_new, shop))).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun nothingIsMarkedInTheStack() = assertNoMarks(StyleId.NOTHING)

    @Test
    fun nothingIsMarkedInTheList() = assertNoMarks(StyleId.FINORA)

    /** So that Home counts it right when one returns. */
    @Test
    fun whatIsOnTheScreenIsSeenAtOnce() {
        assertEquals(setOf("1"), page.fresh())
        show()
        waitUntilSeen()
    }

    @Test
    fun whatComesMeanwhileIsSeenToo() {
        show()
        waitUntilSeen()
        page.add(costa)
        waitUntilSeen()
        assertEquals(listOf("1", "4", "2"), page.waiting())
    }

    @Test
    fun whatComesWhileTheAppIsAwayIsSeenOnReturn() {
        show()
        waitUntilSeen()
        leaveTheApp()
        page.add(costa)
        rule.waitForIdle()
        assertEquals(setOf("4"), page.fresh())
        comeBack()
        waitUntilSeen()
    }

    /** The screen can be gone before the inbox has written anything. */
    @Test
    fun itIsSeenEvenIfTheScreenIsGoneAtOnce() {
        show()
        rule.runOnIdle {
            page.opened!!.viewModelScope.cancel()
            page.opened = null
        }
        waitUntilSeen()
    }

    /** The app can be closed from here and never come back to this list. */
    @Test
    fun leavingTheAppCountsToo() {
        show()
        leaveTheApp()
        waitUntilSeen()
    }
}
