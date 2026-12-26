package com.yehor.finora.ui.payments

import com.yehor.finora.data.capture.AppScreen
import com.yehor.finora.data.capture.PaymentCapture
import com.yehor.finora.data.capture.PaymentInbox
import com.yehor.finora.data.capture.PaymentNotifier
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.security.AppLockRepository
import com.yehor.finora.domain.capture.GoogleWalletSource
import com.yehor.finora.ui.navigation.AccountDetail
import com.yehor.finora.ui.navigation.AccountNew
import com.yehor.finora.ui.navigation.DashboardRoute
import com.yehor.finora.ui.navigation.PaymentSuggestions
import com.yehor.finora.ui.navigation.TransactionEdit
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.navigation.TransactionsRoute
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentPopupRulesTest {

    @Test
    fun `it stays away from forms and from the list itself`() {
        listOf(DashboardRoute, TransactionsRoute, AccountDetail(1)).forEach { assertTrue("$it", it.allowsPaymentPopup()) }
        listOf(TransactionNew(), TransactionEdit(1), AccountNew, PaymentSuggestions).forEach { assertFalse("$it", it.allowsPaymentPopup()) }
    }

    private val locked = MutableStateFlow(false)
    private val screen = AppScreen(mockk<AppLockRepository> { every { locked } returns this@PaymentPopupRulesTest.locked })
    private val notifier = mockk<PaymentNotifier>(relaxed = true)
    private val capture = PaymentCapture(
        mockk<PaymentInbox> { coEvery { add(any()) } returns true },
        mockk<AccountRepository> { coEvery { getAccounts() } returns emptyList() },
        notifier, screen,
    )

    private suspend fun pay() = capture.onNotification(GoogleWalletSource, "Lidl", "Kwota 5,00 zł", 0)

    @Test
    fun `the notification asks unless the open app does`() = runTest {
        pay()
        verify(exactly = 1) { notifier.show(any()) }
        screen.started = true
        pay()
        verify(exactly = 1) { notifier.show(any()) }
        // Behind its lock the app can't show anything.
        locked.value = true
        pay()
        verify(exactly = 2) { notifier.show(any()) }
    }
}
