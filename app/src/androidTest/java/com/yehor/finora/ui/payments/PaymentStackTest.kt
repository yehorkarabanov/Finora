package com.yehor.finora.ui.payments

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The waiting payments as a stack of receipts: Biedronka in front, then Żabka and Zara. */
@RunWith(AndroidJUnit4::class)
class PaymentStackTest {
    @get:Rule(order = 0)
    val page = PaymentPage(sampleStack())

    @get:Rule(order = 1)
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun receipt(shop: String) = hasContentDescription("$shop, ", substring = true)
    private fun slip(shop: String) = hasText(shop) and hasClickAction()
    private fun skip(shop: String) = rule.onNode(hasContentDescription(text(R.string.payments_pass_named, shop)))
    private fun add(shop: String) = rule.onNode(hasContentDescription(text(R.string.payments_add_named, shop)))
    private val undo get() = rule.onNodeWithText(text(R.string.action_undo))

    private fun waitFor(matcher: SemanticsMatcher) = rule.waitUntil(5_000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    /** [shop] is the only receipt in front, and the buttons are about it. */
    private fun assertInFront(shop: String, count: String?) {
        waitFor(receipt(shop))
        rule.waitForIdle()
        rule.onNode(receipt(shop)).assertIsDisplayed()
        add(shop).assertIsDisplayed()
        skip(shop).assertIsDisplayed()
        if (count != null) rule.onNodeWithText(count).assertIsDisplayed()
    }

    private fun count(number: Int, total: Int) = text(R.string.payments_count, number, total)

    private fun show() {
        page.show(rule)
        assertInFront("Biedronka", count(1, 3))
    }

    @Test
    fun theReceiptIsSaidInOneSentence() {
        show()
        val said = rule.onNode(receipt("Biedronka")).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        listOf("Biedronka", "−45.20 zł", "Visa ••1234").forEach { assertTrue(said, it in said) }
    }

    @Test
    fun addingOpensTheFormAndDecidesNothing() {
        show()
        add("Biedronka").performClick()
        rule.waitForIdle()
        assertEquals(listOf("1"), page.added)
        assertEquals(listOf("1", "3", "2"), page.waiting())
        assertInFront("Biedronka", count(1, 3))
    }

    @Test
    fun skippingBringsTheNextOneWithTheFocus() {
        show()
        skip("Biedronka").performClick()
        assertInFront("Żabka", count(2, 3))
        rule.onNode(receipt("Żabka")).assertIsFocused()
        assertEquals(listOf("3", "2"), page.waiting())
    }

    @Test
    fun undoingBringsItBackOverTheOthers() {
        show()
        skip("Biedronka").performClick()
        assertInFront("Żabka", count(2, 3))
        undo.performClick()
        assertInFront("Biedronka", count(1, 3))
        assertEquals(listOf("1", "3", "2"), page.waiting())
    }

    @Test
    fun aSlipComesForwardAndCanBeUndoneThere() {
        show()
        rule.onNode(slip("Zara")).performClick()
        assertInFront("Zara", count(1, 3))
        listOf("Biedronka", "Żabka").forEach { rule.onNode(slip(it)).assertIsDisplayed() }
        skip("Zara").performClick()
        assertInFront("Biedronka", count(2, 3))
        undo.performClick()
        assertInFront("Zara", count(1, 3))
    }

    @Test
    fun aDoubleTapDecidesOnePayment() {
        show()
        skip("Biedronka").performTouchInput { doubleClick() }
        assertInFront("Żabka", count(2, 3))
        assertEquals(listOf("3", "2"), page.waiting())
    }

    @Test
    fun aNewPaymentWaitsBehindTheOneInFront() {
        show()
        page.add(sampleStack().first().let { it.copy(id = "5", shop = "Costa", paidAt = it.paidAt + 3_600_000) })
        waitFor(slip("Costa"))
        assertInFront("Biedronka", count(1, 4))
    }

    @Test
    fun theMessageLeavesTheButtonsFree() {
        show()
        skip("Biedronka").performClick()
        assertInFront("Żabka", count(2, 3))
        val message = rule.onNodeWithText(text(R.string.payments_skipped)).getUnclippedBoundsInRoot()
        assertTrue("$message", message.bottom <= skip("Żabka").getUnclippedBoundsInRoot().top)
    }

    @Test
    fun afterTheLastOneAllIsSorted() {
        show()
        listOf("Biedronka", "Żabka", "Zara").forEachIndexed { index, shop ->
            assertInFront(shop, count(index + 1, 3))
            skip(shop).performClick()
        }
        waitFor(hasText(text(R.string.payments_all_sorted)) and isHeading())
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and hasContentDescription("Zara", substring = true)).fetchSemanticsNodes().size)
        undo.performClick()
        assertInFront("Zara", count(3, 3))
    }
}
