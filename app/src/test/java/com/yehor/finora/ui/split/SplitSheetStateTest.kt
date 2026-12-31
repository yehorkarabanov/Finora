package com.yehor.finora.ui.split

import androidx.compose.runtime.saveable.SaverScope
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.DebtTransfer
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitSheetStateTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val bill = Money(18_000, pln)
    private val euros = Money(6_000, eur)
    private val rates = RateTable(mapOf(CurrencyPair(eur, pln) to RateQuote(BigDecimal("4.27"), LocalDate.of(2026, 12, 23), 0)))

    private fun debt(id: Long, name: String, currency: Currency = pln) =
        Account(id, name, currency, AccountType.DEBT, null, null, null, AccountStatus.ACTIVE, 0)

    private val people = listOf(debt(1, "Denys"), debt(2, "Anna"), debt(3, "Vadym"))

    private fun sheet(total: Money = bill, initial: SplitDraft? = null) = SplitSheetState(total, initial, people)

    private fun withBoth(total: Money = bill) = sheet(total).apply { toggle(1); toggle(2) }

    private fun SplitSheetState.amounts() = resolve(rates).let { s -> listOf(s.mine.amountMinor) + s.people.map { it.share.amountMinor } }

    private fun SplitSheetState.type(text: String) = onText(text, rates)

    @Test
    fun opensWithMeTicked() {
        val state = sheet()
        assertTrue(state.isTicked(null))
        assertTrue(people.none { state.isTicked(it.id) })
        assertNull(state.result(rates))
        state.toggle(1)
        state.toggle(2)
        assertEquals(listOf(6_000L, 6_000L, 6_000L), state.amounts())
        state.toggle(1)
        state.toggle(2)
        assertNull(state.result(rates))
        assertEquals(18_000L, state.resolve(rates).mine.amountMinor)
    }

    @Test
    fun theRestComesBackToMe() {
        val state = withBoth().apply { toggle(null) }
        assertEquals(listOf(0L, 9_000L, 9_000L), state.amounts())
        state.open(1); state.type("80")
        state.open(2); state.type("40")
        assertEquals(listOf(6_000L, 8_000L, 4_000L), state.amounts())
        assertEquals(ShareRule.Equal, state.result(rates)?.me)
        assertTrue("and can be seen and changed", state.isTicked(null))
        state.open(null)
        assertEquals("60.00", state.editText(rates))
        state.setRule(ShareRule.Fraction(4))
        // Nobody else takes the rest, so it is still mine.
        assertEquals(6_000L, state.resolve(rates).mine.amountMinor)
    }

    @Test
    fun aPersonWithoutARowDoesNotCountButIsKept() {
        // Denys pays now, so the form leaves him out of the rows.
        val initial = SplitDraft(ShareRule.Equal, listOf(SplitPerson(9, ShareRule.exact("80", bill)), SplitPerson(2)))
        val state = sheet(initial = initial)
        assertEquals(listOf(9_000L, 9_000L), state.amounts())
        assertEquals(initial, state.result(rates))
    }

    @Test
    fun shownAmountIsReplacedByTheFirstDigit() {
        val state = withBoth()
        state.open(1)
        assertEquals("60.00", state.editText(rates))
        assertNull(state.edit?.typed)
        state.type("8")
        assertEquals("8", state.editText(rates))
        assertNotNull(state.edit?.typed)
        state.type("86.5")
        state.type("85.5")
        assertEquals(ShareRule.exact("85.5", bill), state.ruleOf(1))
        assertEquals(listOf(4_725L, 8_550L, 4_725L), state.amounts())
        state.open(1)
        assertEquals("85.5", state.editText(rates))
    }

    @Test
    fun emptiedShareIsEqualAgain() {
        val state = withBoth().apply { open(1); type("80") }
        state.type("")
        assertEquals(ShareRule.Equal, state.ruleOf(1))
        assertEquals("", state.editText(rates))
        assertEquals(listOf(6_000L, 6_000L, 6_000L), state.amounts())
        state.type("80.")
        assertEquals(ShareRule.exact("80", bill), state.ruleOf(1))
    }

    @Test
    fun percent() {
        val state = withBoth().apply { open(1); setUnit(ShareUnit.PERCENT) }
        assertEquals(ShareRule.Equal, state.ruleOf(1))
        assertEquals("33.33", state.editText(rates))
        state.type("25")
        assertEquals(listOf(6_750L, 4_500L, 6_750L), state.amounts())
        state.open(1)
        assertEquals(ShareUnit.PERCENT, state.edit?.unit)
        assertEquals("25", state.editText(rates))
        state.setUnit(ShareUnit.MONEY)
        assertEquals("45.00", state.editText(rates))
        assertEquals(ShareRule.percent("25"), state.ruleOf(1))
    }

    @Test
    fun fractionsKeepTheKeypadOpen() {
        val state = withBoth().apply { open(1); type("8") }
        state.setRule(ShareRule.Fraction(2))
        assertEquals("90.00", state.editText(rates))
        assertEquals(1L, state.edit?.accountId)
        assertEquals(listOf(4_500L, 9_000L, 4_500L), state.amounts())
    }

    @Test
    fun mineCanBeSetToo() {
        val state = withBoth().apply { open(null); setRule(ShareRule.Fraction(2)) }
        assertEquals(listOf(9_000L, 4_500L, 4_500L), state.amounts())
        assertEquals(ShareRule.Fraction(2), state.result(rates)?.me)
    }

    @Test
    fun untickingTheEditedPersonClosesTheKeypad() {
        val state = withBoth().apply { open(1) }
        state.toggle(2)
        assertEquals(1L, state.edit?.accountId)
        state.toggle(1)
        assertNull(state.edit)
        state.open(1)
        assertNull("not ticked", state.edit)
        state.open(null)
        state.toggle(null)
        assertNull(state.edit)
    }

    @Test
    fun anotherCurrency() {
        val state = withBoth(euros).apply { open(1); setTarget(ShareTarget.RECORDED) }
        assertEquals("85.40", state.editText(rates))
        state.type("86")
        val typed = Recorded.Typed(Money(8_600, pln), Money(2_000, eur))
        assertEquals(typed, state.result(rates)?.people?.first()?.recorded)
        assertEquals(Money(8_540, pln), state.amountAtRate(1, rates))
        state.setTarget(ShareTarget.SHARE)
        state.type("25")
        assertTrue(state.resolve(rates).people.first().recordedStale)
        state.setTarget(ShareTarget.RECORDED)
        state.useRate(rates)
        assertEquals("106.75", state.editText(rates))
        assertNull(state.result(rates)?.people?.first()?.recorded)
        // Emptied: it has to be typed again.
        state.type("")
        assertEquals(1L, state.resolve(rates).missingAmount?.accountId)
    }

    @Test
    fun theSavedRateIsTheOneToGoBackTo() {
        val saved = Recorded.AtRate(eur, BigDecimal("4.1"), LocalDate.of(2026, 11, 1))
        val state = sheet(euros, SplitDraft(ShareRule.Equal, listOf(SplitPerson(1, ShareRule.exact("20", euros), saved))))
        state.open(1)
        state.setTarget(ShareTarget.RECORDED)
        assertEquals("82.00", state.editText(rates))
        state.type("90")
        state.useRate(rates)
        assertEquals("82.00", state.editText(rates))
        assertEquals(saved, state.result(rates)?.people?.single()?.recorded)
    }

    @Test
    fun withoutARateTheAmountIsEmptyAndRequired() {
        val state = withBoth(euros).apply { open(1); setTarget(ShareTarget.RECORDED) }
        assertEquals("", state.editText(RateTable.EMPTY))
        assertNull(state.amountAtRate(1, RateTable.EMPTY))
        assertNotNull(state.resolve(RateTable.EMPTY).missingAmount)
    }

    @Test
    fun anUntouchedSplitComesBackAsItWas() {
        val initial = SplitDraft(null, listOf(SplitPerson(3, ShareRule.Fraction(2)), SplitPerson(1)))
        val state = sheet(initial = initial)
        state.open(3)
        state.close()
        assertEquals(initial, state.result(rates))
        assertEquals(listOf("Vadym", "Denys", "Anna"), state.rows.map { it.name })
    }

    @Test
    fun rowsStayWhereTheyAreWhileTicking() {
        val state = sheet()
        state.toggle(3)
        state.toggle(1)
        assertEquals(listOf("Denys", "Anna", "Vadym"), state.rows.map { it.name })
        assertEquals(listOf(1L, 3L), state.result(rates)?.people?.map { it.accountId })
    }

    @Test
    fun foundAndNewPeopleGoAfterTheTicked() {
        val state = sheet().apply { toggle(1) }
        state.tickFound(3)
        assertEquals(listOf("Denys", "Vadym", "Anna"), state.rows.map { it.name })
        state.add(NewDebt(-5, "Igor", eur, 0xFF123456))
        assertEquals(listOf("Denys", "Vadym", "Igor", "Anna"), state.rows.map { it.name })
        assertTrue(state.isTicked(-5))
        assertEquals(1, state.newDebts.size)
        val first = sheet().apply { tickFound(2) }
        assertEquals(listOf("Anna", "Denys", "Vadym"), first.rows.map { it.name })
    }

    @Test
    fun aCalculationCanBeUndone() {
        val state = withBoth().apply { open(1); setRule(ShareRule.Fraction(2)) }
        state.beginCalculation("90.00")
        state.type("8")
        state.toggle(3)
        // A restart in the middle must not take the half-typed amount for the start.
        state.beginCalculation("8")
        assertEquals("90.00", state.calculationStart)
        state.undoCalculation()
        assertEquals(ShareRule.Fraction(2), state.ruleOf(1))
        assertTrue(state.isTicked(3))
        assertFalse(state.editText(rates) == "8")
    }

    @Test
    fun undoingACalculationDoesNotTickMeAgain() {
        val state = withBoth().apply { open(null) }
        state.beginCalculation("60.00")
        state.type("8")
        state.toggle(null)
        state.undoCalculation()
        assertFalse(state.isTicked(null))
        assertEquals(listOf(0L, 9_000L, 9_000L), state.amounts())
    }

    // ---- Debts that are added to mine ----

    private fun added(mine: Long = 10_000, currency: Currency = pln, initial: SplitDraft? = null) =
        SplitSheetState(Money(mine, currency), initial, people, BillMode.ADDED)

    @Test
    fun anAddedDebtIsAsMuchAsMineAtFirst() {
        val state = added()
        assertNull(state.result(rates))
        assertEquals(10_000L, state.total.amountMinor)
        state.toggle(1)
        assertNull("the amount is there already", state.edit)
        assertEquals(listOf(10_000L, 10_000L), state.amounts())
        assertEquals(20_000L, state.total.amountMinor)
        state.toggle(2)
        assertEquals("nobody's debt changes another", listOf(10_000L, 10_000L, 10_000L), state.amounts())
        state.open(1)
        state.type("45.5")
        assertEquals(listOf(10_000L, 4_550L, 10_000L), state.amounts())
        assertEquals(24_550L, state.total.amountMinor)
        state.toggle(2)
        assertEquals(listOf(10_000L, 4_550L), state.amounts())
    }

    @Test
    fun withNothingOfMineTheKeypadOpens() {
        val state = added(mine = 0)
        state.toggle(1)
        assertEquals(1L, state.edit?.accountId)
        assertNull("nothing is added yet", state.result(rates))
        state.type("70")
        assertEquals(listOf(0L, 7_000L), state.amounts())
        assertEquals(DebtTransfer.part(Money(7_000, pln)), state.result(rates)?.people?.single()?.rule)
    }

    @Test
    fun anEmptiedAddedDebtIsNothing() {
        val state = added().apply { toggle(1); toggle(2); open(1) }
        state.type("")
        assertTrue("still being typed", state.isTicked(1))
        assertEquals(listOf(10_000L, 0L, 10_000L), state.amounts())
        assertEquals(listOf(2L), state.result(rates)?.people?.map { it.accountId })
    }

    @Test
    fun anAddedDebtInAnotherCurrency() {
        val state = added(2_000, eur).apply { toggle(1) }
        assertEquals(Money(8_540, pln), state.resolve(rates).people.single().recorded)
        state.open(1)
        state.setTarget(ShareTarget.RECORDED)
        state.type("86")
        assertEquals(Money(8_600, pln), state.resolve(rates).people.single().recorded)
        assertNotNull(added(2_000, eur).apply { toggle(1) }.resolve(RateTable.EMPTY).missingAmount)
    }

    @Test
    fun addedDebtsSurviveSaving() {
        val state = added().apply { toggle(1); open(1); type("45.") }
        val saver = SplitSheetState.saver(Money(10_000, pln), people, BillMode.ADDED)
        val restored = saver.restore(with(saver) { SaverScope { true }.save(state) }!!)!!
        assertEquals(state.result(rates), restored.result(rates))
        assertEquals("45.", restored.editText(rates))
        assertEquals(14_500L, restored.total.amountMinor)
        val again = added(initial = restored.result(rates))
        assertEquals(restored.result(rates), again.result(rates))
    }

    @Test
    fun survivesSaving() {
        val state = withBoth(euros)
        state.toggle(null)
        state.add(NewDebt(-5, "Igor the 2nd", eur, 0xFF123456))
        state.open(1)
        state.setTarget(ShareTarget.RECORDED)
        state.type("86")
        state.open(2)
        state.setUnit(ShareUnit.PERCENT)
        state.beginCalculation("33.33")
        state.type("12.")
        val saver = SplitSheetState.saver(euros, people)
        val saved = with(saver) { SaverScope { true }.save(state) }!!
        val restored = saver.restore(saved)!!
        assertEquals(state.result(rates), restored.result(rates))
        assertEquals(state.rows, restored.rows)
        assertEquals(state.newDebts, restored.newDebts)
        assertEquals(state.edit, restored.edit)
        assertEquals("12.", restored.editText(rates))
        assertEquals("33.33", restored.calculationStart)
        restored.undoCalculation()
        assertEquals(ShareRule.Equal, restored.ruleOf(2))

        val kept = SplitDraft(ShareRule.Fraction(4), listOf(SplitPerson(1, recorded = Recorded.Typed(Money(1, pln), Money(2, eur), Recorded.AtRate(eur, BigDecimal("4.1"), LocalDate.of(2026, 1, 2))))))
        val again = saver.restore(with(saver) { SaverScope { true }.save(sheet(euros, kept)) }!!)!!
        assertEquals(kept, again.result(rates)?.copy(me = ShareRule.Fraction(4)))
        assertNull(again.edit)
    }
}
