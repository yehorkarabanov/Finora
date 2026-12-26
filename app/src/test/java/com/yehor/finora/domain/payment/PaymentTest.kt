package com.yehor.finora.domain.payment

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val rate = Recorded.AtRate(pln, "0.25".toBigDecimal(), LocalDate.of(2026, 12, 23))

    private fun account(id: Long, currency: Currency = pln, status: AccountStatus = AccountStatus.ACTIVE, type: AccountType = AccountType.BANK) =
        Account(id, "Account $id", currency, type, null, null, null, status, 0)

    private fun part(account: Account, share: Long, rule: ShareRule, paid: Long = share, rate: Recorded.AtRate? = null) =
        PaymentPart(account.id * 10, account, Money(share, pln), Money(paid, account.currency), rule, rate, null)

    private fun payment(vararg parts: PaymentPart) = Payment(10, Money(parts.sumOf { it.share.amountMinor }, pln), parts.map { it.account }, parts.toList())

    /** The amounts the draft gives for the saved bill: the main account's, then `share/paid` of the others. */
    private fun Payment.resolved(draft: PaymentDraft): List<String> {
        val currencies = accounts.associate { it.id to it.currency }
        val split = SplitCalculator.resolve(draft.parts, bill, currencies::getValue, RateTable.EMPTY)
        return listOf("${split.mine.amountMinor}") + split.people.map { "${it.share.amountMinor}/${it.recorded?.amountMinor}" }
    }

    @Test
    fun `a draft gives the saved parts`() {
        val payment = payment(
            part(account(1), 200_000, ShareRule.Equal),
            part(account(2), 100_000, ShareRule.Fraction(4)),
            part(account(3, eur), 100_000, ShareRule.exact(Money(100_000, pln), Money(400_000, pln)), paid = 25_000, rate = rate),
        )
        val draft = payment.toDraft()
        assertEquals(1L, draft.mainId)
        assertEquals(listOf(ShareRule.Equal, ShareRule.Fraction(4), ShareRule.exact(Money(100_000, pln), Money(400_000, pln))), listOf(draft.parts.me) + draft.parts.people.map { it.rule })
        assertEquals(listOf("200000", "100000/100000", "100000/25000"), payment.resolved(draft))
    }

    @Test
    fun `parts whose rule no longer gives them are typed`() {
        // A third account was deleted: a quarter of the old bill is not a quarter of what is left.
        val payment = payment(part(account(1), 200_000, ShareRule.Equal), part(account(2), 100_000, ShareRule.Fraction(4)))
        val draft = payment.toDraft()
        assertEquals(ShareRule.exact(Money(100_000, pln), Money(300_000, pln)), draft.parts.people.single().rule)
        assertEquals(listOf("200000", "100000/100000"), payment.resolved(draft))
    }

    @Test
    fun `an amount its rate no longer gives is typed`() {
        val payment = payment(part(account(1), 300_000, ShareRule.Equal), part(account(2, eur), 100_000, ShareRule.Fraction(4), paid = 24_000, rate = rate))
        assertEquals(Recorded.Typed(Money(24_000, eur), Money(100_000, pln)), payment.toDraft().parts.people.single().recorded)
    }

    @Test
    fun `a copy converts anew and leaves out who can't pay`() {
        val euro = part(account(2, eur), 100_000, ShareRule.Fraction(4), paid = 25_000, rate = rate)
        val archived = part(account(3, status = AccountStatus.ARCHIVED), 50_000, ShareRule.Fraction(3))
        val debt = part(account(4, type = AccountType.DEBT), 50_000, ShareRule.Fraction(3))
        val copy = payment(part(account(1), 200_000, ShareRule.Equal), euro, archived, debt).toNewDraft()
        assertEquals(1L, copy?.mainId)
        assertEquals(listOf(2L to null), copy?.parts?.people?.map { it.accountId to it.recorded })
    }

    @Test
    fun `a copy starts with the next account when the main one is archived`() {
        val gone = part(account(1, status = AccountStatus.ARCHIVED), 200_000, ShareRule.Equal)
        val copy = payment(gone, part(account(2), 100_000, ShareRule.Fraction(4)), part(account(3), 100_000, ShareRule.Fraction(4))).toNewDraft()
        assertEquals(PaymentDraft(2, SplitDraft(ShareRule.Fraction(4), listOf(SplitPerson(3, ShareRule.Fraction(4))))), copy)
        assertNull(payment(gone, part(account(2, status = AccountStatus.ARCHIVED), 1, ShareRule.Equal)).toNewDraft())
        // 3000 zł must not become 3000 €: without an account in złoty the copy has none, as any copy from an archived one.
        assertNull(payment(gone, part(account(2, eur), 100_000, ShareRule.Fraction(4), paid = 25_000, rate = rate)).toNewDraft())
    }
}
