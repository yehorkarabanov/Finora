package com.yehor.finora.data.capture

import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class PaymentInboxTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_800_000_000_000L
    private val file by lazy { File(folder.root, "inbox.json") }

    private fun inbox() = PaymentInbox(file, { now }, Dispatchers.Unconfined)

    private fun payment(id: String, minor: Long = 4_520, paidAt: Long = now, source: String = "google_wallet", kind: TransactionKind = TransactionKind.EXPENSE) =
        PaymentSuggestion(id, source, Money(minor, CurrencyRegistry.get("PLN")), "Biedronka", "Visa ••1234", kind, paidAt)

    @Test
    fun `payments survive a restart, newest first`() = runTest {
        val older = payment("a", paidAt = now - 3_600_000)
        val newer = payment("b", minor = 100, kind = TransactionKind.INCOME)
        inbox().run { add(older); add(newer) }
        assertEquals(listOf(newer, older), inbox().pending.first())
    }

    @Test
    fun `the same payment is added once, also after it was decided`() = runTest {
        val inbox = inbox()
        assertTrue(inbox.add(payment("a")))
        assertFalse("the bank says it too", inbox.add(payment("b", source = "bank", paidAt = now + 60_000)))
        inbox.setDecided("a")
        assertFalse("still in the shade when the listener reconnects", inbox().add(payment("c")))
        assertEquals(emptyList<PaymentSuggestion>(), inbox().pending.first())
    }

    @Test
    fun `what a payment was saved as is remembered`() = runTest {
        inbox().run { add(payment("a")); add(payment("b", minor = 100)); setSaved("a", 77); setDecided("b") }
        assertEquals(setOf(77L), inbox().savedOperations.first())
        assertEquals(emptyList<PaymentSuggestion>(), inbox().pending.first())
    }

    @Test
    fun `a decision can be taken back`() = runTest {
        val inbox = inbox()
        inbox.add(payment("a"))
        inbox.setDecided("a")
        assertNull(inbox.find("a"))
        inbox.setDecided("a", decided = false)
        assertEquals("a", inbox.find("a")?.id)
    }

    @Test
    fun `the app shows a payment once, and it still waits`() = runTest {
        val inbox = inbox()
        inbox.add(payment("a"))
        inbox.add(payment("b", minor = 100))
        inbox.setSeen(listOf("a"))
        assertEquals(listOf("b"), inbox().fresh.first().map { it.id })
        assertEquals(setOf("a", "b"), inbox().pending.first().map { it.id }.toSet())
    }

    @Test
    fun `an old one goes away`() = runTest {
        val inbox = inbox()
        inbox.add(payment("a"))
        now += TimeUnit.DAYS.toMillis(30)
        assertNull(inbox.find("a"))
        inbox.add(payment("b", minor = 1))
        assertFalse("and leaves the file", file.readText().contains("\"a\""))
    }

    @Test
    fun `a damaged file is an empty inbox`() = runTest {
        file.writeText("{ not json")
        val inbox = inbox()
        assertEquals(emptyList<PaymentSuggestion>(), inbox.pending.first())
        assertTrue(inbox.add(payment("a")))
        assertEquals(1, inbox().pending.first().size)
    }

    @Test
    fun `a payment is new until it was shown or decided`() = runTest {
        val inbox = inbox()
        inbox.add(payment("a"))
        inbox.add(payment("b", minor = 100))
        inbox.add(payment("c", minor = 200))
        assertEquals(setOf("a", "b", "c"), inbox.freshIds.first())
        inbox.setSeen(listOf("a"))
        inbox.setDecided("b")
        assertEquals(setOf("c"), inbox.freshIds.first())
    }
}
