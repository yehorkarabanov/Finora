package com.yehor.finora.domain.split

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseSplitTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val bill = Money(18_000, pln)
    private val euros = Money(6_000, eur)
    private val rate = Recorded.AtRate(eur, BigDecimal("4.27"), LocalDate.of(2026, 12, 23))

    private fun debt(id: Long, status: AccountStatus = AccountStatus.ACTIVE, type: AccountType = AccountType.DEBT) =
        Account(id, "Person $id", pln, type, null, null, null, status, 0)

    private fun share(account: Account, minor: Long, rule: ShareRule) = ExpenseShare(account, Money(minor, pln), Money(minor, pln), rule, null)

    private fun converted(account: Account, minor: Long, recorded: Long, rate: Recorded.AtRate?) =
        ExpenseShare(account, Money(minor, eur), Money(recorded, pln), ShareRule.Equal, rate)

    private fun ExpenseSplit.again() = SplitCalculator.resolve(toDraft(), total, { pln }, RateTable.EMPTY)

    @Test
    fun savedAmountsComeBack() {
        val rows = listOf(
            Triple(ShareRule.Equal, ShareRule.Equal, listOf(6_000L, 6_000L, 6_000L)),
            Triple(ShareRule.Fraction(2), ShareRule.Equal, listOf(4_500L, 9_000L, 4_500L)),
            Triple(ShareRule.exact("80", bill), ShareRule.percent("25"), listOf(5_500L, 8_000L, 4_500L)),
        )
        rows.forEach { (denys, anna, amounts) ->
            val split = ExpenseSplit(bill, Money(amounts[0], pln), ShareRule.Equal, listOf(share(debt(1), amounts[1], denys), share(debt(2), amounts[2], anna)))
            assertEquals(SplitDraft(ShareRule.Equal, listOf(SplitPerson(1, denys), SplitPerson(2, anna))), split.toDraft())
            assertEquals(amounts, listOf(split.again().mine.amountMinor) + split.again().people.map { it.share.amountMinor })
        }
    }

    @Test
    fun rulesThatNoLongerFitCountAsTyped() {
        // Denys was deleted and his 60 became mine; dividing 180 by two again would take 30 from me.
        val split = ExpenseSplit(bill, Money(12_000, pln), ShareRule.Equal, listOf(share(debt(2), 6_000, ShareRule.Equal)))
        assertEquals(ShareRule.exact("60", bill), split.toDraft().people.single().rule)
        assertEquals(Money(12_000, pln), split.again().mine)
        assertTrue(split.again().people.none { it.shareStale })
        // I wasn't in the split; now I am.
        val without = split.copy(myRule = null)
        assertEquals(ShareRule.Equal, without.toDraft().me)
    }

    @Test
    fun anAmountThatIsNotShareTimesRateWasTyped() {
        val split = ExpenseSplit(euros, Money(2_000, eur), ShareRule.Equal, listOf(converted(debt(1), 2_000, 8_540, rate), converted(debt(2), 2_000, 8_600, rate)))
        assertEquals(
            listOf(rate, Recorded.Typed(Money(8_600, pln), Money(2_000, eur))),
            split.toDraft().people.map { it.recorded },
        )
        assertEquals(listOf(8_540L, 8_600L), split.again().people.map { it.recorded?.amountMinor })
    }

    @Test
    fun aCopyTakesActiveDebtsAndTheLatestRate() {
        val split = ExpenseSplit(
            euros, Money(1_200, eur), ShareRule.Equal,
            listOf(
                converted(debt(1), 1_200, 5_124, rate),
                converted(debt(2), 1_200, 5_200, null),
                converted(debt(3, AccountStatus.ARCHIVED), 1_200, 5_124, rate),
                converted(debt(4, type = AccountType.BANK), 1_200, 5_124, rate),
            ),
        )
        assertEquals(
            listOf(SplitPerson(1), SplitPerson(2, recorded = Recorded.Typed(Money(5_200, pln), Money(1_200, eur)))),
            split.toNewDraft()?.people,
        )
        assertNull(split.copy(shares = split.shares.drop(2)).toNewDraft())
    }
}
