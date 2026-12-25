package com.yehor.finora.ui.payments

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FinoraPopup
import com.yehor.finora.designsystem.component.display.POPUP_MS
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.capture.PaymentSuggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaymentPopupTest {

    @get:Rule
    val rule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val one = samplePayments().take(1)
    private var visible by mutableStateOf(true)
    private var opened: PaymentSuggestion? = null
    private var openedAll = 0

    private fun show(payments: List<PaymentSuggestion> = one) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PreviewTheme(dark = true) {
                FinoraPopup(visible, contentKey = payments, onDismiss = { visible = false }) {
                    PaymentPopupContent(payments, onOpen = { opened = it }, onOpenAll = { openedAll++ }, onClose = { visible = false })
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
    }

    @Test
    fun onePaymentOpensItsForm() {
        show()
        rule.onNodeWithText(resources.getString(R.string.payments_ask_expense)).assertIsDisplayed()
        rule.onNodeWithText("Biedronka").performClick()
        rule.mainClock.advanceTimeBy(200)
        assertEquals(one.single(), opened)
    }

    @Test
    fun severalPaymentsOpenTheList() {
        show(samplePayments())
        rule.onNodeWithText(resources.getQuantityString(R.plurals.payments_waiting, 2, 2)).performClick()
        rule.mainClock.advanceTimeBy(200)
        assertEquals(1, openedAll)
    }

    @Test
    fun itLeavesByItself() {
        show()
        rule.mainClock.advanceTimeBy(POPUP_MS - 1_000)
        assertTrue(visible)
        // Android may give more time; never more than a minute by default.
        rule.mainClock.advanceTimeBy(60_000)
        assertFalse(visible)
    }

    @Test
    fun aSwipeDownClosesIt() {
        show()
        rule.onNodeWithText("Biedronka").performTouchInput { swipeDown(startY = centerY, endY = centerY + 400f, durationMillis = 150) }
        rule.mainClock.advanceTimeBy(100)
        assertFalse(visible)
        assertEquals("a swipe is not a tap", null, opened)
    }

    @Test
    fun theCrossClosesItWithoutOpening() {
        show()
        rule.onNodeWithContentDescription(resources.getString(R.string.payments_popup_close)).performClick()
        rule.mainClock.advanceTimeBy(100)
        assertFalse(visible)
        assertEquals(null, opened)
    }
}
