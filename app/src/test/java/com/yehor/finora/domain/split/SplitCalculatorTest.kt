package com.yehor.finora.domain.split

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule.Equal
import com.yehor.finora.domain.split.ShareRule.Fraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.random.Random

class SplitCalculatorTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val usd = CurrencyRegistry.get("USD")
    private val jpy = CurrencyRegistry.get("JPY")
    private val bill = Money(18_000, pln)
    private val day = LocalDate.of(2026, 12, 23)

    private fun exact(text: String, total: Money = bill) = ShareRule.exact(text, total)
    private fun percent(text: String) = ShareRule.percent(text)

    private fun resolve(
        total: Money,
        me: ShareRule?,
        vararg people: ShareRule,
        rates: RateTable = RateTable.EMPTY,
        currency: Currency = total.currency,
    ) = SplitCalculator.resolve(
        SplitDraft(me, people.mapIndexed { i, rule -> SplitPerson(i + 1L, rule) }), total, { currency }, rates,
    )

    private fun ResolvedSplit.amounts(): List<Long> = listOf(mine.amountMinor) + people.map { it.share.amountMinor }

    @Test
    fun specTable() {
        assertEquals(listOf(6_000L, 6_000L, 6_000L), resolve(bill, Equal, Equal, Equal).amounts())
        assertEquals(listOf(4_500L, 9_000L, 4_500L), resolve(bill, Equal, Fraction(2), Equal).amounts())
        assertEquals(listOf(5_000L, 8_000L, 5_000L), resolve(bill, Equal, exact("80"), Equal).amounts())
        assertEquals(listOf(5_500L, 8_000L, 4_500L), resolve(bill, Equal, exact("80"), percent("25")).amounts())
        assertEquals(listOf(6_000L, 8_000L, 4_000L), resolve(bill, Equal, exact("80"), exact("40")).amounts())
        assertEquals(listOf(4_725L, 8_550L, 4_725L), resolve(bill, Equal, exact("85.5"), Equal).amounts())
    }

    @Test
    fun leftoverIsMine() {
        val hundred = Money(10_000, pln)
        assertEquals(listOf(3_334L, 3_333L, 3_333L), resolve(hundred, Equal, Equal, Equal).amounts())
        assertEquals(listOf(5_002L, 1_666L, 1_666L, 1_666L), resolve(hundred, Fraction(2), Equal, Equal, Equal).amounts())
        val thirds = resolve(hundred, Fraction(3), Fraction(3), Fraction(3))
        assertEquals(listOf(3_334L, 3_333L, 3_333L), thirds.amounts())
        assertEquals(Fraction(3), thirds.myRule)
    }

    @Test
    fun leftoverWithoutMe() {
        val hundred = Money(10_000, pln)
        listOf(Equal, Fraction(3)).forEach { rule ->
            val split = resolve(hundred, null, rule, rule, rule)
            assertEquals(listOf(0L, 3_334L, 3_333L, 3_333L), split.amounts())
            assertNull(split.myRule)
        }
    }

    @Test
    fun leftoverSkipsTypedAmounts() {
        val total = Money(10_001, pln)
        assertEquals(listOf(4_000L, 3_001L, 3_000L), resolve(total, exact("40", total), Equal, Equal).amounts())
        // 50.01 typed and two quarters of 100.02: the rounding goes past the typed one.
        val other = Money(10_002, pln)
        assertEquals(
            listOf(0L, 5_001L, 2_501L, 2_500L),
            resolve(other, null, exact("50.01", other), Fraction(4), Fraction(4)).amounts(),
        )
    }

    @Test
    fun restNobodyTookIsMine() {
        val split = resolve(bill, null, exact("80"), exact("40"))
        assertEquals(6_000L, split.mine.amountMinor)
        assertEquals(Equal, split.myRule)
        val quarter = resolve(bill, Fraction(4), exact("80"))
        assertEquals(listOf(10_000L, 8_000L), quarter.amounts())
        assertEquals(Equal, quarter.myRule)
        assertEquals(listOf(18_000L), resolve(bill, null).amounts())
    }

    @Test
    fun excess() {
        val split = resolve(bill, Equal, exact("80"), exact("120"), Equal)
        assertEquals(Money(2_000, pln), split.excess)
        assertEquals(listOf(0L, 8_000L, 12_000L, 0L), split.amounts())

        val all = resolve(bill, Equal, exact("180"), Equal)
        assertNull(all.excess)
        assertEquals(listOf(0L, 18_000L, 0L), all.amounts())
        assertEquals(listOf(1L), all.sharing.map { it.accountId })
    }

    @Test
    fun paidEntirelyForSomeoneElse() {
        val split = resolve(bill, null, Equal)
        assertEquals(listOf(0L, 18_000L), split.amounts())
        assertNull(split.myRule)
    }

    @Test
    fun newTotal() {
        val split = resolve(Money(21_000, pln), Equal, exact("80"), Equal)
        assertEquals(listOf(6_500L, 8_000L, 6_500L), split.amounts())
        assertEquals(listOf(true, false), split.people.map { it.shareStale })
        assertFalse(resolve(bill, Equal, exact("80"), Equal).people[0].shareStale)

        val rules = resolve(Money(21_000, pln), Equal, Fraction(2), percent("25"))
        assertEquals(listOf(5_250L, 10_500L, 5_250L), rules.amounts())
        assertTrue(rules.people.none { it.shareStale })

        assertTrue(resolve(Money(21_000, pln), exact("50"), Equal).mineStale)
    }

    @Test
    fun tinyTotals() {
        val cent = resolve(Money(1, pln), Equal, Equal, Equal)
        assertEquals(1L, cent.mine.amountMinor)
        assertTrue(cent.sharing.isEmpty())
        assertEquals(listOf(34L, 33L, 33L), resolve(Money(100, jpy), Equal, Equal, Equal).amounts())
        val typedInZloty = resolve(Money(100, jpy), Equal, exact("80.5"))
        assertEquals(listOf(20L, 80L), typedInZloty.amounts())
        assertTrue(typedInZloty.people[0].shareStale)
    }

    @Test
    fun typedSharesThatLoseTheirDecimalsLeaveTheRestToMe() {
        // 85.50 + 85.50 typed for 171 zł, then the bill is paid in yen: 85 + 85, and the last yen is mine.
        val yen = Money(171, jpy)
        val typed = exact("85.5", Money(17_100, pln))
        val split = resolve(yen, null, typed, typed)
        assertEquals(listOf(1L, 85L, 85L), split.amounts())
        assertEquals(Equal, split.myRule)
        assertEquals(171L, resolve(yen, typed, typed).amounts().sum())
    }

    @Test
    fun hugeTotal() {
        val total = Money(99_999_999_999_999, pln)
        val split = resolve(total, Equal, percent("33.33"))
        assertEquals(33_329_999_999_999, split.people[0].share.amountMinor)
        assertEquals(total.amountMinor, split.amounts().sum())
    }

    @Test
    fun sumsAlwaysMatch() {
        val random = Random(113)
        repeat(2_000) {
            val total = Money(random.nextLong(1, 1_000_000_000), pln)
            fun rule(): ShareRule = when (random.nextInt(5)) {
                0, 1 -> Equal
                2 -> Fraction(random.nextInt(2, 5))
                3 -> percent(BigDecimal.valueOf(random.nextLong(0, 5_000), 2).toPlainString())
                else -> exact(BigDecimal.valueOf(random.nextLong(0, total.amountMinor / 2 + 1), 2).toPlainString(), total)
            }
            val people = List(random.nextInt(0, 6)) { rule() }
            val me = if (random.nextInt(3) == 0) null else rule()
            val split = resolve(total, me, *people.toTypedArray())
            val label = "$total $me $people"
            assertTrue(label, split.amounts().all { it >= 0 })
            if (split.excess == null) {
                assertEquals(label, total.amountMinor, split.amounts().sum())
                people.forEachIndexed { i, r ->
                    if (r is ShareRule.Exact) assertEquals(label, Money.parse(r.amount.toPlainString(), pln), split.people[i].share)
                }
            } else {
                assertEquals(label, total.amountMinor + split.excess!!.amountMinor, split.amounts().sum())
            }
        }
    }

    // ---- Another currency ----

    private fun rates(rate: String, from: Currency = eur) = RateTable(
        mapOf(CurrencyPair(from, pln) to RateQuote(BigDecimal(rate), day, 0)),
    )

    private fun inZloty(total: Money, recorded: Recorded?, rates: RateTable, rule: ShareRule = exact("20", total)) =
        SplitCalculator.resolve(SplitDraft(Equal, listOf(SplitPerson(1, rule, recorded))), total, { pln }, rates).people.single()

    @Test
    fun newShareUsesTheLatestRate() {
        val share = inZloty(Money(6_000, eur), null, rates("4.27"), Fraction(3))
        assertEquals(Money(2_000, eur), share.share)
        assertEquals(Money(8_540, pln), share.recorded)
        assertEquals(Recorded.AtRate(eur, BigDecimal("4.27"), day), share.rate)
    }

    @Test
    fun savedRateIsKept() {
        val total = Money(6_000, eur)
        val saved = Recorded.AtRate(eur, BigDecimal("4.27"), day.minusDays(9))
        val share = inZloty(total, saved, rates("4.5"), exact("25", total))
        assertEquals(Money(10_675, pln), share.recorded)
        assertEquals(saved, share.rate)
        assertFalse(share.recordedStale)
        // The bill moved to dollars: the euro rate says nothing about it.
        val dollars = inZloty(Money(6_000, usd), saved, rates("3.9", usd))
        assertEquals(Money(7_800, pln), dollars.recorded)
    }

    @Test
    fun typedAmountStays() {
        val total = Money(6_000, eur)
        val typed = Recorded.Typed(Money(8_600, pln), Money(2_000, eur))
        val same = inZloty(total, typed, rates("4.27"))
        assertEquals(Money(8_600, pln), same.recorded)
        assertNull(same.rate)
        assertFalse(same.recordedStale)
        val more = inZloty(total, typed, rates("4.27"), exact("25", total))
        assertEquals(Money(8_600, pln), more.recorded)
        assertTrue(more.recordedStale)
    }

    @Test
    fun sameCurrencyNeedsNoConversion() {
        val typed = Recorded.Typed(Money(8_600, pln), Money(2_000, eur))
        val share = inZloty(bill, typed, rates("4.27"))
        assertEquals(Money(2_000, pln), share.recorded)
        assertNull(share.rate)
        assertFalse(share.recordedStale)
    }

    @Test
    fun withoutAnAmountItHasToBeTyped() {
        val total = Money(6_000, eur)
        val none = SplitCalculator.resolve(SplitDraft(Equal, listOf(SplitPerson(1))), total, { pln }, RateTable.EMPTY)
        assertNull(none.people.single().recorded)
        assertEquals(1L, none.missingAmount?.accountId)
        // 0.01 at 0.002 is nothing; a quadrillion does not fit.
        assertNull(inZloty(Money(100, eur), null, rates("0.002"), exact("0.01")).recorded)
        assertNull(inZloty(Money(99_999_999_999_999, eur), null, rates("99999999"), Fraction(2)).recorded)
        // Nobody pays for a share of nothing.
        val nothing = SplitCalculator.resolve(SplitDraft(Equal, listOf(SplitPerson(1, exact("0", total)))), total, { pln }, RateTable.EMPTY)
        assertNull(nothing.missingAmount)
    }
}
