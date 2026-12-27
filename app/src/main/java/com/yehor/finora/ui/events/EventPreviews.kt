package com.yehor.finora.ui.events

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.PersonShare
import com.yehor.finora.domain.event.PurchaseSplit
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import java.time.LocalDate
import java.time.ZoneOffset

// The New Year of the spec for the previews: Auchan 300 is mine, Vadym paid 120 for pizza.

private val PLN = CurrencyRegistry.get("PLN")

private fun pln(minor: Long) = Money(minor, PLN)

private fun account(id: Long, name: String, type: AccountType, icon: String, color: Long?) =
    Account(id, name, PLN, type, icon, color, null, AccountStatus.ACTIVE, 0)

private val card = account(1, "Main card", AccountType.BANK, "bank", null)

private val food = Category(1, "Food", "groceries", 0xFFEA6A0C, CategoryType.EXPENSE, null, 0)

internal val previewPeople: List<EventPerson> = listOf("Vadym" to 0xFF4F46E5, "Anna" to 0xFFDB2777, "Denys" to 0xFFEA6A0C, "Max" to 0xFF0D9488)
    .mapIndexed { i, (name, color) ->
        EventPerson(i + 1L, name, color, account(i + 11L, name, AccountType.DEBT, DEBT_ICON, color).takeIf { name != "Max" })
    }

private fun at(day: Int) = LocalDate.of(2026, 12, day).atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

private fun expense(id: Long, day: Int, note: String, minor: Long, from: Account = card, split: ExpenseSplit? = null) = TransactionItem(
    id, OperationType.EXPENSE, at(day), note, food, listOf(food), emptyList(),
    listOf(TransactionEntryView(from, pln(-minor))), 0, 0, split = split,
)

/** Not split, or all of it in equal parts. */
internal fun previewEvent(id: Long = 1, split: Boolean = false): Event {
    val (vadym, anna, denys) = previewPeople
    val shares = listOf(vadym, anna, denys)
    val auchan = ExpenseSplit(pln(30_000), pln(7_500), ShareRule.Equal, shares.map { ExpenseShare(it.account!!, pln(7_500), pln(7_500), ShareRule.Equal, null) })
    val pizza = PurchaseSplit(pln(3_000), ShareRule.Equal, shares.map { PersonShare(it, pln(3_000), ShareRule.Equal) })
    return Event(
        id = id,
        name = if (split) "Weekend in the mountains" else "New Year",
        code = "k7m2",
        createdAt = 0,
        people = previewPeople,
        purchases = listOf(
            TheirPurchase(2, vadym, pln(12_000), at(31), "Pizza", food, pizza.takeIf { split }, expense(9, 31, "Pizza", 3_000, vadym.account!!).takeIf { split }),
            MyPurchase(1, expense(1, 30, "Auchan: food, drinks", 30_000, split = auchan.takeIf { split }), onlyMine = false),
        ),
    )
}
