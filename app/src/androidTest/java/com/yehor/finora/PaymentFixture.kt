package com.yehor.finora

import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.payment.PaymentPlan
import com.yehor.finora.domain.payment.PaymentPlanner
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first

/** The payment spec's example, in PLN: the rent of 4000, 3000 from Parents and 1000 from My card; Denys may owe a part. */
class PaymentFixture {
    val base = SplitFixture()
    val db get() = base.db
    val accounts get() = base.accounts
    val transactions get() = base.transactions

    var parents = 0L; var card = 0L; var denys = 0L; var rent = 0L

    suspend fun setUp(): PaymentFixture = apply {
        parents = money("Parents", 1_250_000)
        card = money("My card", 640_000)
        denys = base.account("Denys")
        rent = base.categories.create("Rent", CategoryType.EXPENSE, null, null, null)
    }

    suspend fun money(name: String, opening: Long, currency: String = "PLN"): Long =
        base.account(name, currency, "BANK", opening, LocalDate.of(2026, 11, 1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())

    fun day(day: Int, hour: Int = 12) = base.day(day, hour)

    suspend fun balance(id: Long) = base.balance(id)

    fun exact(minor: Long, bill: Long = RENT) = ShareRule.exact(SplitFixture.pln(minor), SplitFixture.pln(bill))

    /** The bill paid from [main] and [others], shared as [debts] say, as the form would save it. */
    suspend fun draft(
        others: List<SplitPerson> = listOf(SplitPerson(card, ShareRule.Fraction(4))),
        debts: SplitDraft? = null,
        bill: Long = RENT,
        at: Long = day(5),
        text: String? = "Apartment",
        main: Long = parents,
        me: ShareRule? = ShareRule.Equal,
        tags: List<String> = emptyList(),
        category: Long = rent,
    ): TransactionDraft {
        val all = accounts.getAccounts().associateBy { it.id }
        val table = base.rates.observeTable().first()
        val total = Money(bill, all.getValue(main).currency)
        fun resolve(draft: SplitDraft) = SplitCalculator.resolve(draft, total, { all.getValue(it).currency }, table)
        val plan = PaymentPlanner.plan(main, resolve(SplitDraft(me, others)), debts?.let(::resolve)) { all.getValue(it).currency }
        val parts = (plan as PaymentPlan.Ready).parts
        return TransactionDraft(TransactionKind.EXPENSE, parts.first().accountId, bill, category, at, text, newTagNames = tags, parts = parts)
    }

    fun owes(minor: Long, person: Long = denys, bill: Long = RENT) = SplitDraft(ShareRule.Equal, listOf(SplitPerson(person, exact(minor, bill))))

    /** Saves the rent; [owed] of it is Denys's. Returns the id of the main account's part. */
    suspend fun rent(owed: Long = 0): Long = transactions.create(draft(debts = if (owed == 0L) null else owes(owed)))

    suspend fun partsOf(id: Long) = db.paymentDao().partsOf(id)

    fun long(sql: String): Long = db.openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getLong(0) }

    fun close() = base.close()

    companion object {
        const val RENT = 400_000L
    }
}
