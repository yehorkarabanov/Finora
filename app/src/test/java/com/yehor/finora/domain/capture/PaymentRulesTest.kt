package com.yehor.finora.domain.capture

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentRulesTest {

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")

    private fun payment(
        source: String = "wallet", minor: Long = 4_520, shop: String = "Biedronka", paidAt: Long = 1_000_000_000, card: String? = "Visa ••1234",
        currency: com.yehor.finora.domain.money.Currency = pln,
    ) = PaymentSuggestion("$source-$paidAt", source, Money(minor, currency), shop, card, TransactionKind.EXPENSE, paidAt)

    private val first = payment()

    @Test
    fun `the bank and the wallet report one payment under different names`() {
        assertTrue(isSamePayment(first, payment(source = "bank", shop = "JMP S.A. BIEDRONKA 591", paidAt = first.paidAt + 14 * 60_000)))
        assertFalse(isSamePayment(first, payment(source = "bank", paidAt = first.paidAt + 16 * 60_000)))
        assertFalse(isSamePayment(first, payment(source = "bank", minor = 4_521)))
        assertFalse(isSamePayment(first, payment(source = "bank", currency = eur)))
    }

    @Test
    fun `one source repeating itself is one payment, a second coffee is not`() {
        assertTrue(isSamePayment(first, payment(paidAt = first.paidAt)))
        assertTrue(isSamePayment(first, payment(paidAt = first.paidAt + 30_000)))
        assertFalse(isSamePayment(first, payment(paidAt = first.paidAt + 3 * 60_000)))
        assertFalse(isSamePayment(first, payment(shop = "Lidl", paidAt = first.paidAt + 30_000)))
    }

    private fun account(id: Long, currency: com.yehor.finora.domain.money.Currency = pln, type: AccountType = AccountType.BANK, status: AccountStatus = AccountStatus.ACTIVE) =
        Account(id = id, name = "a$id", currency = currency, type = type, icon = null, color = null, description = null, status = status, createdAt = 0)

    private fun prefill(
        payment: PaymentSuggestion = first, accounts: List<Account>, remembered: Long? = null, lastUsed: Long? = null,
        convert: (Money, com.yehor.finora.domain.money.Currency) -> Money? = { _, _ -> null },
    ) = prefillFor(payment, accounts, remembered, rememberedCategoryId = 7, lastUsed, convert)

    @Test
    fun `the remembered card wins`() {
        val filled = prefill(accounts = listOf(account(1), account(2)), remembered = 2, lastUsed = 1)
        assertEquals(PaymentPrefill(TransactionKind.EXPENSE, "45.20", 2, 7, "Biedronka", first.paidAt, paid = first.amount, currency = pln), filled)
    }

    @Test
    fun `an archived account is forgotten`() {
        assertEquals(1L, prefill(accounts = listOf(account(1), account(2, status = AccountStatus.ARCHIVED)), remembered = 2).accountId)
    }

    @Test
    fun `an unknown card takes the last account in the payment's currency`() {
        val accounts = listOf(account(1, eur), account(2), account(3), account(4, type = AccountType.DEBT))
        assertEquals(3L, prefill(accounts = accounts, lastUsed = 3).accountId)
        assertEquals("not a debt", 2L, prefill(accounts = accounts, lastUsed = 4).accountId)
        assertEquals("not another currency", 2L, prefill(accounts = accounts, lastUsed = 1).accountId)
    }

    @Test
    fun `another currency is converted and stays in the note`() {
        val abroad = payment(minor = 1_000, currency = eur, shop = "Lidl")
        val filled = prefill(abroad, listOf(account(1)), remembered = 1, convert = { _, to -> Money(4_250, to) })
        assertEquals("42.50", filled.amountText)
        assertEquals("what was paid is known apart from what it was converted to", abroad.amount to pln, filled.paid to filled.currency)
        assertEquals("Lidl (10.00 EUR)", filled.note)
    }

    @Test
    fun `without a rate the amount is not guessed`() {
        val abroad = payment(minor = 1_000, currency = eur, shop = "Lidl")
        val filled = prefill(abroad, listOf(account(1)), remembered = 1)
        assertEquals("", filled.amountText)
        assertEquals("Lidl (10.00 EUR)", filled.note)
    }

    @Test
    fun `without accounts there is nothing to choose`() {
        assertNull(prefill(accounts = emptyList()).accountId)
        assertEquals("45.20", prefill(accounts = emptyList()).amountText)
        assertEquals("the number is still in the payment's currency", eur, prefill(payment(currency = eur), emptyList()).currency)
    }
}
