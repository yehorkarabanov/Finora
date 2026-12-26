package com.yehor.finora.domain.capture

import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordedAmountTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun payment(id: String, at: Long, minor: Long = 1_500, kind: TransactionKind = TransactionKind.EXPENSE) =
        PaymentSuggestion(id, "google_wallet", Money(minor, pln), "Cafe", null, kind, at)

    private fun entry(id: Long, at: Long, vararg amounts: Money = arrayOf(Money(1_500, pln)), kind: TransactionKind = TransactionKind.EXPENSE) =
        RecordedAmount(id, kind, amounts.toSet(), at, null)

    private fun found(payments: List<PaymentSuggestion>, vararg recorded: RecordedAmount) =
        alreadyRecorded(payments, recorded.toList(), ZoneOffset.UTC).mapValues { it.value.operationId }

    @Test
    fun `the same amount on the same day is the same payment`() {
        val lunch = listOf(payment("a", at(20, 12, 3)))
        assertEquals(mapOf("a" to 1L), found(lunch, entry(1, at(20, 23))))
        assertEquals("what a schedule records has no time of day", mapOf("a" to 1L), found(lunch, entry(1, at(20, 0))))
        assertEquals(emptyMap<String, Long>(), found(lunch, entry(1, at(21, 12))))
    }

    @Test
    fun `an evening is still near after midnight`() {
        assertEquals(mapOf("a" to 1L), found(listOf(payment("a", at(20, 23, 30))), entry(1, at(21, 1))))
        assertEquals(emptyMap<String, Long>(), found(listOf(payment("a", at(20, 23, 30))), entry(1, at(21, 9))))
    }

    @Test
    fun `another amount, currency or kind is something else`() {
        val lunch = listOf(payment("a", at(20, 12)))
        assertEquals(emptyMap<String, Long>(), found(lunch, entry(1, at(20, 12), Money(1_501, pln)), entry(2, at(20, 12), Money(1_500, eur)), entry(3, at(20, 12), kind = TransactionKind.INCOME)))
    }

    @Test
    fun `a card can pay a part of a bill or all of it`() {
        assertEquals(mapOf("a" to 1L), found(listOf(payment("a", at(20, 12))), entry(1, at(20, 12), Money(900, pln), Money(1_500, pln))))
    }

    @Test
    fun `one entry stands for one payment`() {
        val coffees = listOf(payment("late", at(20, 16)), payment("early", at(20, 9)))
        assertEquals(mapOf("early" to 1L), found(coffees, entry(1, at(20, 9, 5))))
        assertEquals(mapOf("early" to 1L, "late" to 2L), found(coffees, entry(2, at(20, 16, 5)), entry(1, at(20, 9, 5))))
    }
}
