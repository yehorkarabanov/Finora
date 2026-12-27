package com.yehor.finora.domain.event

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import java.time.LocalDate

/** The New Year of the spec: I paid 300 at Auchan, Vadym paid 120 for pizza. */
object EventFixture {
    val PLN: Currency = CurrencyRegistry.get("PLN")
    val EUR: Currency = CurrencyRegistry.get("EUR")
    val JPY: Currency = CurrencyRegistry.get("JPY")

    fun pln(minor: Long) = Money(minor, PLN)
    fun eur(minor: Long) = Money(minor, EUR)

    fun account(id: Long, name: String, type: AccountType = AccountType.DEBT, currency: Currency = PLN, status: AccountStatus = AccountStatus.ACTIVE) =
        Account(id, name, currency, type, null, null, null, status, 0)

    val card = account(1, "Main card", AccountType.BANK)
    val food = Category(1, "Food", null, null, CategoryType.EXPENSE, null, 0)

    val vadym = EventPerson(1, "Vadym", null, account(11, "Vadym"))
    val anna = EventPerson(2, "Anna", null, account(12, "Anna"))
    val denys = EventPerson(3, "Denys", null, account(13, "Denys"))
    val max = EventPerson(4, "Max", null, null)
    val people = listOf(vadym, anna, denys, max)

    val rates = RateTable(mapOf(CurrencyPair(EUR, PLN) to RateQuote("4.27".toBigDecimal(), LocalDate.of(2026, 12, 23), 0)))

    fun expense(id: Long, money: Money, note: String? = null, at: Long = id, from: Account = card, split: ExpenseSplit? = null) = TransactionItem(
        id = id, type = OperationType.EXPENSE, occurredAt = at, description = note, category = food, categoryPath = listOf(food),
        tags = emptyList(), entries = listOf(TransactionEntryView(from, -money)), createdAt = 0, updatedAt = 0, split = split,
    )

    fun mine(id: Long, money: Money, note: String? = null, from: Account = card, split: ExpenseSplit? = null, onlyMine: Boolean = false) =
        MyPurchase(id, expense(id, money, note, from = from, split = split), onlyMine)

    fun theirs(id: Long, payer: EventPerson, money: Money, note: String? = null, category: Category? = food, split: PurchaseSplit? = null, expense: TransactionItem? = null) =
        TheirPurchase(id, payer, money, id, note, category, split, expense)

    val auchan = mine(1, pln(30_000), "Auchan: food, drinks")
    val pizza = theirs(2, vadym, pln(12_000), "Pizza")

    fun event(purchases: List<EventPurchase> = listOf(auchan, pizza), people: List<EventPerson> = this.people) =
        Event(1, "New Year", "k7m2", 0, people, purchases.sortedWith(compareByDescending<EventPurchase> { it.occurredAt }.thenByDescending { it.id }))

    /** Max once a split has given him a debt. */
    val maxInDebt = max.copy(account = account(14, "Max"))

    /** The New Year split equally among the five of us: 60 each at Auchan and 24 each for the pizza. */
    fun splitNewYear(people: List<EventPerson> = listOf(vadym, anna, denys, maxInDebt)): Event {
        val groceries = ExpenseSplit(
            pln(30_000), pln(6_000), ShareRule.Equal,
            people.map { ExpenseShare(it.account!!, pln(6_000), Money(6_000, it.account!!.currency), ShareRule.Equal, null) },
        )
        val slices = PurchaseSplit(pln(2_400), ShareRule.Equal, people.map { PersonShare(it, pln(2_400), ShareRule.Equal) })
        return event(
            listOf(
                mine(1, pln(30_000), "Auchan: food, drinks", split = groceries),
                theirs(2, vadym, pln(12_000), "Pizza", split = slices, expense = expense(9, pln(2_400), from = vadym.account!!)),
            ),
            people,
        )
    }

    /** "Anna → me 60.00" */
    fun List<Owed>.lines() = map { "${it.from?.name ?: "me"} → ${it.to?.name ?: "me"} ${it.amount.toPlainString()} ${it.amount.currency.code}" }
}
