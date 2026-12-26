package com.yehor.finora

import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.CurrencyChangeNotConfirmedException
import com.yehor.finora.data.repo.InvariantViolationException
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.payment.PartWrite
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** A payment from several accounts is written, changed and deleted as one thing. */
class PaymentRepositoryTest {
    private val fixture = PaymentFixture()

    @Before
    fun setUp() = runBlocking { fixture.setUp(); Unit }

    @After
    fun tearDown() {
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private fun test(block: suspend PaymentFixture.() -> Unit) = runBlocking { fixture.block() }

    private suspend fun PaymentFixture.balances() = listOf(balance(parents), balance(card), balance(denys))

    private suspend fun PaymentFixture.update(id: Long, draft: TransactionDraft, confirm: Boolean = false) =
        transactions.update(id, draft, confirmCurrencyChange = confirm)

    private fun PaymentFixture.expenses() = long("SELECT COUNT(*) FROM operation WHERE type = 'EXPENSE'")

    private suspend inline fun <reified E : Throwable> assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            if (e is E) return
            throw e
        }
        fail("Expected ${E::class.simpleName}")
    }

    @Test
    fun rentTakesFromBothAccounts() = test {
        val id = rent()
        assertEquals(listOf(950_000L, 540_000L, 0L), balances())
        assertEquals(listOf(parents to 300_000L, card to 100_000L), partsOf(id).map { long("SELECT account_id FROM ledger_entry WHERE operation_id = ${it.operationId}") to it.shareMinor })
        assertEquals(listOf("EQUAL", "1/4"), partsOf(id).map { it.rule })
    }

    @Test
    fun aDebtIsTakenFromTheWholeBill() = test {
        rent(owed = 100_000)
        assertEquals(listOf(950_000L, 540_000L, 100_000L), balances())
        assertEquals(1, long("SELECT COUNT(*) FROM expense_split"))
    }

    @Test
    fun debtsAboveTheMainAccountGoToTheNext() = test {
        rent(owed = 350_000)
        assertEquals(listOf(950_000L, 540_000L, 350_000L), balances())
        assertEquals(2, long("SELECT COUNT(*) FROM expense_share"))
    }

    @Test
    fun editingOnlyTheNoteKeepsEveryBalance() = test {
        val anna = base.account("Anna", "EUR")
        base.rate("PLN", "EUR", "0.25")
        val people = owes(100_000).let { it.copy(people = it.people + SplitPerson(anna, exact(40_000))) }
        val id = transactions.create(draft(debts = people))
        val before = balances() + balance(anna)
        assertEquals(listOf(950_000L, 540_000L, 100_000L, 10_000L), before)

        base.rate("PLN", "EUR", "0.20")
        accounts.setArchived(card, true)
        val rate = Recorded.AtRate(SplitFixture.PLN, "0.25".toBigDecimal(), LocalDate.of(2026, 12, 23))
        val saved = people.copy(people = people.people.map { if (it.accountId == anna) it.copy(recorded = rate) else it })
        update(id, draft(debts = saved, text = "Flat"))
        assertEquals(before, balances() + balance(anna))
        assertEquals(2, long("SELECT COUNT(*) FROM operation WHERE description = 'Flat'"))
    }

    @Test
    fun oneAccountBecomesSeveralAndBack() = test {
        val id = transactions.create(TransactionDraft(TransactionKind.EXPENSE, parents, 400_000, rent, day(5), "Apartment"))
        assertEquals(listOf(850_000L, 640_000L, 0L), balances())

        update(id, draft(tags = listOf("home"), text = "Flat"))
        assertEquals(id, partsOf(id).first().operationId)
        assertEquals(listOf(950_000L, 540_000L, 0L), balances())
        assertEquals(2, long("SELECT COUNT(*) FROM operation o JOIN operation_tag t ON t.operation_id = o.id WHERE o.description = 'Flat'"))

        update(partsOf(id).last().operationId, draft(others = emptyList()))
        assertEquals(emptyList<Any>(), partsOf(id))
        assertEquals(listOf(850_000L, 640_000L, 0L), balances())
        assertEquals(id, long("SELECT id FROM operation WHERE type = 'EXPENSE'"))
    }

    @Test
    fun anOrdinaryDraftMakesAPaymentOrdinaryAgain() = test {
        val id = rent(owed = 100_000)
        update(id, TransactionDraft(TransactionKind.EXPENSE, card, 50_000, rent, day(5), null))
        assertEquals(listOf(1_250_000L, 590_000L, 0L), balances())
        assertEquals(1, expenses())
        assertEquals(0, long("SELECT COUNT(*) FROM payment_part"))
    }

    @Test
    fun aThirdAccountIsAddedAndTheSecondRemoved() = test {
        val cash = money("Cash", 100_000)
        val id = rent()
        update(id, draft(others = listOf(SplitPerson(card, ShareRule.Fraction(4)), SplitPerson(cash, exact(50_000)))))
        assertEquals(listOf(1_000_000L, 540_000L, 50_000L), listOf(balance(parents), balance(card), balance(cash)))
        assertEquals(3, expenses())

        update(id, draft(others = listOf(SplitPerson(cash, exact(50_000)))))
        assertEquals(listOf(900_000L, 640_000L, 50_000L), listOf(balance(parents), balance(card), balance(cash)))
        assertEquals(2, expenses())
    }

    @Test
    fun theAccountsChangePlacesWhileOneIsArchived() = test {
        val cash = money("Cash", 100_000)
        val id = rent()
        accounts.setArchived(parents, true)
        update(id, draft(main = card, others = listOf(SplitPerson(cash, exact(50_000)), SplitPerson(parents, exact(300_000)))))
        assertEquals(listOf(950_000L, 590_000L, 50_000L), listOf(balance(parents), balance(card), balance(cash)))
        assertEquals(id, partsOf(id).first().operationId)
    }

    @Test
    fun deletingAnyPartDeletesThePayment() = test {
        listOf(0, 1).forEach { index ->
            val id = rent(owed = 350_000)
            transactions.delete(partsOf(id)[index].operationId)
            assertEquals(listOf(1_250_000L, 640_000L, 0L), balances())
            assertEquals(0, expenses())
            assertEquals(0, long("SELECT COUNT(*) FROM payment_part"))
        }
    }

    @Test
    fun nothingIsWrittenWhenOnePartFails() = test {
        val draft = draft()
        accounts.setArchived(card, true)
        assertThrows<InvariantViolationException> { transactions.create(draft) }
        assertEquals(listOf(1_250_000L, 640_000L, 0L), balances())
        assertEquals(0, expenses())
    }

    @Test
    fun aWrongPaymentIsRefused() = test {
        val id = rent()
        fun part(account: Long, share: Long, paid: Long = share) = PartWrite(account, share, paid, ShareRule.Equal, null, null)
        val good = draft()
        listOf(
            listOf(part(parents, 200_000), part(parents, 200_000)),
            listOf(part(parents, 400_000), part(denys, 0)),
            listOf(part(parents, 300_000), part(card, 100_000, paid = 90_000)),
            listOf(part(parents, 300_000), part(denys, 100_000)),
        ).forEach { parts ->
            assertThrows<InvariantViolationException> { transactions.create(good.copy(parts = parts)) }
            assertThrows<InvariantViolationException> { transactions.update(id, good.copy(parts = parts)) }
        }
        assertEquals(listOf(950_000L, 540_000L, 0L), balances())
    }

    @Test
    fun whoOwesAShareCantBecomeAPayer() = test {
        val id = rent(owed = 100_000)
        val parts = listOf(PartWrite(parents, 300_000, 300_000, ShareRule.Equal, null, null), PartWrite(denys, 100_000, 100_000, ShareRule.Equal, null, null))
        assertThrows<InvariantViolationException> { transactions.update(id, draft().copy(parts = parts)) }
        assertEquals(listOf(950_000L, 540_000L, 100_000L), balances())
    }

    @Test
    fun anArchivedDebtorCanOweAPartOfANewAccount() = test {
        val split = base.draft(400_000, day(5), rent, "Apartment", owes(350_000), payer = parents)
        val id = transactions.create(split)
        accounts.setArchived(denys, true)
        update(id, draft(others = listOf(SplitPerson(card)), debts = owes(350_000)))
        assertEquals(listOf(1_050_000L, 440_000L, 350_000L), balances())
    }

    @Test
    fun anArchivedAccountCanJoinWhatItPaidAlone() = test {
        val cash = money("Cash", 500_000)
        val id = transactions.create(TransactionDraft(TransactionKind.EXPENSE, card, 400_000, rent, day(5), null))
        accounts.setArchived(card, true)
        update(id, draft(main = cash, others = listOf(SplitPerson(card, exact(100_000)))))
        assertEquals(listOf(200_000L, 540_000L), listOf(balance(cash), balance(card)))
        // Another archived account still can't.
        accounts.setArchived(parents, true)
        assertThrows<InvariantViolationException> { update(id, draft(main = cash, others = listOf(SplitPerson(parents, exact(100_000))))) }
    }

    @Test
    fun aPartIsNeverEditedAlone() = test {
        val id = rent()
        assertThrows<InvariantViolationException> { base.operations.updateOperation(id, parents, 10_000, rent, day(5), null) }
    }

    @Test
    fun everyPartRespectsItsOpeningBalance() = test {
        val late = base.account("Late", type = "BANK", opening = 500_000, openingDate = day(10))
        val draft = draft(others = listOf(SplitPerson(late, ShareRule.Fraction(4))))
        assertThrows<OpeningBalanceOrderException> { transactions.create(draft) }
        assertEquals(0, expenses())
        transactions.create(draft, moveOpeningBalanceBack = true)
        assertEquals(400_000L, balance(late))
    }

    @Test
    fun onlyTheBillsCurrencyIsAskedAbout() = test {
        val euro = money("Euro", 100_000, "EUR")
        val id = rent()
        val typed = Recorded.Typed(SplitFixture.eur(23_400), SplitFixture.pln(100_000))
        // Another account in another currency is no question: the amount taken from it was seen.
        update(id, draft(others = listOf(SplitPerson(euro, ShareRule.Fraction(4), typed))))
        assertEquals(listOf(950_000L, 640_000L, 76_600L), listOf(balance(parents), balance(card), balance(euro)))

        val other = money("Second euro", 1_000_000, "EUR")
        val inEuro = draft(main = euro, others = listOf(SplitPerson(other, ShareRule.exact(SplitFixture.eur(350_000), SplitFixture.eur(400_000)))))
        assertThrows<CurrencyChangeNotConfirmedException> { update(id, inEuro) }
        update(id, inEuro, confirm = true)
        assertEquals(listOf(1_250_000L, 50_000L, 650_000L), listOf(balance(parents), balance(euro), balance(other)))
    }

    @Test
    fun anyPartOpensTheWholePayment() = test {
        val id = rent(owed = 350_000)
        val item = base.item(id)
        assertEquals(SplitFixture.pln(400_000), item.total)
        assertEquals(listOf(parents to 300_000L, card to 100_000L), item.payment?.parts?.map { it.account.id to it.paid.amountMinor })
        assertEquals(listOf(denys to 350_000L), item.split?.shares?.map { it.account.id to it.share.amountMinor })
        assertEquals(SplitFixture.pln(50_000), item.split?.mine)
        assertEquals(item, base.item(partsOf(id).last().operationId).copy(createdAt = item.createdAt, updatedAt = item.updatedAt))
    }

    @Test
    fun aSavedDraftWritesTheSameAgain() = test {
        val euro = money("Euro", 100_000, "EUR")
        base.rate("PLN", "EUR", "0.25")
        val id = transactions.create(draft(others = listOf(SplitPerson(card, ShareRule.Fraction(3)), SplitPerson(euro, ShareRule.Fraction(4))), debts = owes(150_000), bill = 400_001))
        val before = listOf(parents, card, euro, denys).map { balance(it) }
        base.rate("PLN", "EUR", "0.20")
        val item = base.item(id)
        val payment = item.payment!!.toDraft()
        update(id, draft(main = payment.mainId, me = payment.parts.me, others = payment.parts.people, debts = item.split!!.toDraft(), bill = item.total.amountMinor))
        assertEquals(before, listOf(parents, card, euro, denys).map { balance(it) })
    }

    /** The case that could not be saved: half of a bill from an account in another currency, and more than the other half owed. */
    private suspend fun PaymentFixture.sharedInTwoCurrencies(euro: Long, anna: Long): Long {
        base.rate("PLN", "EUR", "0.23")
        val debts = SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys), SplitPerson(anna)))
        return transactions.create(draft(others = listOf(SplitPerson(euro)), debts = debts, bill = 6_701))
    }

    @Test
    fun debtsReachAnAccountInAnotherCurrency() = test {
        val euro = money("Euro", 100_000, "EUR")
        val anna = base.account("Anna", "EUR")
        val id = sharedInTwoCurrencies(euro, anna)
        // 67.01 zł: 33.51 + 33.50 (7.71 €); 22.35 is mine, 22.33 are Denys's, and Anna's 22.33 are 5.14 €.
        assertEquals(listOf(1_246_649L, 99_229L, 2_233L, 514L), listOf(balance(parents), balance(euro), balance(denys), balance(anna)))
        val item = base.item(id)
        assertEquals(SplitFixture.pln(2_235), item.split?.mine)
        assertEquals(listOf(2_233L, 2_233L), item.split?.shares?.map { it.share.amountMinor })
        assertEquals(listOf(SplitFixture.pln(2_233), SplitFixture.eur(514)), item.split?.shares?.map { it.recorded })
    }

    @Test
    fun savingItAgainKeepsEveryBalance() = test {
        val euro = money("Euro", 100_000, "EUR")
        val anna = base.account("Anna", "EUR")
        val id = sharedInTwoCurrencies(euro, anna)
        val all = listOf(parents, euro, denys, anna)
        val before = all.map { balance(it) }
        base.rate("PLN", "EUR", "0.30")
        repeat(2) {
            val item = base.item(id)
            val payment = item.payment!!.toDraft()
            assertEquals(listOf(ShareRule.Equal, ShareRule.Equal), item.split!!.toDraft().people.map { it.rule })
            update(id, draft(main = payment.mainId, me = payment.parts.me, others = payment.parts.people, debts = item.split.toDraft(), bill = item.total.amountMinor))
            assertEquals(before, all.map { balance(it) })
        }
        transactions.delete(id)
        assertEquals(listOf(1_250_000L, 100_000L, 0L, 0L), all.map { balance(it) })
    }

    @Test
    fun withoutTheMainAccountTheOtherPartStandsAlone() = test {
        val euro = money("Euro", 100_000, "EUR")
        val anna = base.account("Anna", "EUR")
        val id = sharedInTwoCurrencies(euro, anna)
        val alone = partsOf(id).last().operationId
        accounts.delete(parents)
        val item = base.item(alone)
        assertEquals(null, item.payment)
        assertEquals(SplitFixture.eur(771), item.total)
        // Saved again as the ordinary expense it is now, with what each debt got.
        val before = listOf(euro, denys, anna).map { balance(it) }
        update(alone, base.draft(771, day(5), rent, "Alone", item.split!!.toDraft(), payer = euro))
        assertEquals(before, listOf(euro, denys, anna).map { balance(it) })
    }

    @Test
    fun aShareWithoutItsAmountInTheBillIsRefused() = test {
        val euro = money("Euro", 100_000, "EUR")
        val typed = Recorded.Typed(SplitFixture.eur(25_000), SplitFixture.pln(100_000))
        val good = draft(others = listOf(SplitPerson(euro, ShareRule.Fraction(4), typed)), debts = owes(350_000))
        listOf(null, 0L, 100_001L).forEach { wrong ->
            val parts = good.parts.map { part ->
                if (part.accountId != euro) part else part.copy(split = part.split!!.let { split -> split.copy(shares = split.shares.map { it.copy(billShareMinor = wrong) }) })
            }
            assertThrows<InvariantViolationException> { transactions.create(good.copy(parts = parts)) }
        }
        transactions.create(good)
        assertEquals(350_000L, balance(denys))
    }

    @Test
    fun whatIsRecordedCanBeComparedWithAPayment() = test {
        val euro = money("Euro", 100_000, "EUR")
        val typed = Recorded.Typed(SplitFixture.eur(23_400), SplitFixture.pln(100_000))
        val id = transactions.create(draft(others = listOf(SplitPerson(euro, ShareRule.Fraction(4), typed)), debts = owes(100_000)))
        transactions.create(TransactionDraft(TransactionKind.EXPENSE, card, 1_500, rent, day(9), "Late"))
        val found = transactions.observeRecorded(day(5) - 1, day(5) + 1).first()
        // Each account's part, and the bill with the first; never Denys's share.
        assertEquals(
            listOf(setOf(SplitFixture.pln(300_000), SplitFixture.pln(400_000)), setOf(SplitFixture.eur(23_400))),
            found.sortedBy { it.operationId }.map { it.amounts },
        )
        assertEquals(id, found.minOf { it.operationId })
        assertEquals("Apartment", found.first().note)
    }

    @Test
    fun aSchedulesEntryStaysWithTheMainAccount() = test {
        val id = transactions.create(TransactionDraft(TransactionKind.EXPENSE, parents, 400_000, rent, LocalDate.of(2026, 12, 5).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), null))
        db.openHelper.writableDatabase.execSQL("INSERT INTO recurring_schedule (id, name, kind, amount_minor, account_id, category_id, start_date, unit, interval_count, next_date, status, created_at, updated_at) VALUES (1, 'Rent', 'EXPENSE', 400000, $parents, $rent, 0, 'MONTH', 1, 99999, 'ACTIVE', 0, 0)")
        db.openHelper.writableDatabase.execSQL("INSERT INTO recurring_occurrence (schedule_id, occurrence_date, operation_id, status, handled_at) VALUES (1, 1, $id, 'GENERATED', 0)")
        update(id, draft(main = card, others = listOf(SplitPerson(parents, exact(300_000)))))
        assertEquals(id, long("SELECT operation_id FROM recurring_occurrence"))
        assertEquals(card, long("SELECT account_id FROM ledger_entry WHERE operation_id = $id"))
    }
}
