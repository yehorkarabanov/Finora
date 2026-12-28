package com.yehor.finora.ui.guide.scenes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.DefaultCategories
import com.yehor.finora.domain.category.DefaultCategory
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.amountSymbols
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.tag.Tag
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/*
 * The people, accounts and entries of the guide's drawn phone. One small world for all chapters: a card with 1240 €,
 * cash, savings, and three friends. Names come from strings, categories from the app's own defaults.
 */

internal val Eur: Currency = CurrencyRegistry.get("EUR")
internal val Usd: Currency = CurrencyRegistry.get("USD")

/** `money("12.50")` in the guide's main currency. */
internal fun money(text: String, currency: Currency = Eur): Money = Money.parse(text, currency)

/** What is on my accounts before a chapter does anything to them. */
internal const val CARD_BALANCE = "1240"
internal const val CASH_BALANCE = "60"
internal const val SAVINGS_BALANCE = "3200"

internal class SampleAccounts(
    val card: Account,
    val cash: Account,
    val savings: Account,
    val dollars: Account,
    val vadym: Account,
    val anna: Account,
    val denys: Account,
)

@Composable
internal fun sampleAccounts(): SampleAccounts = SampleAccounts(
    card = sampleAccount(1, stringResource(R.string.guide_sample_card), AccountType.BANK, "bank", 0xFF2563EB),
    cash = sampleAccount(2, stringResource(R.string.guide_sample_cash), AccountType.CASH, "cash", 0xFF16A34A),
    savings = sampleAccount(3, stringResource(R.string.guide_sample_savings), AccountType.SAVINGS, "savings", 0xFF0D9488),
    dollars = sampleAccount(4, stringResource(R.string.guide_sample_travel_card), AccountType.BANK, "bank", 0xFF7C3AED, Usd),
    vadym = sampleDebt(5, stringResource(R.string.guide_sample_vadym), 0xFFEA6A0C),
    anna = sampleDebt(6, stringResource(R.string.guide_sample_anna), 0xFFDB2777),
    denys = sampleDebt(7, stringResource(R.string.guide_sample_denys), 0xFF4F46E5),
)

internal fun sampleAccount(id: Long, name: String, type: AccountType, icon: String, color: Long, currency: Currency = Eur) =
    Account(id, name, currency, type, icon, color, description = null, AccountStatus.ACTIVE, createdAt = 0)

private fun sampleDebt(id: Long, name: String, color: Long) = sampleAccount(id, name, AccountType.DEBT, DEBT_ICON, color)

internal fun Account.with(balance: String) = AccountWithBalance(this, Balance.Value(money(balance, currency)), hasEntries = true)

/** A default category by its seed key (`groceries`, `taxi`, ...), with its name in the app's language. */
@Composable
internal fun sampleCategory(key: String): Category {
    val (type, seed) = remember(key) { findSeed(key) }
    return Category(key.hashCode().toLong(), categoryName(key), seed.icon, seed.color, type, parentId = null, createdAt = 0)
}

private fun findSeed(key: String): Pair<CategoryType, DefaultCategory> =
    DefaultCategories.all.firstNotNullOf { (type, root) ->
        (listOf(root) + root.children).firstOrNull { it.key == key }?.let { type to it }
    }

/** The seeded names are the resources `default_category_<key>`; the list here is only what the guide shows. */
@Composable
private fun categoryName(key: String): String = stringResource(
    when (key) {
        "food" -> R.string.default_category_food
        "groceries" -> R.string.default_category_groceries
        "restaurants_cafes" -> R.string.default_category_restaurants_cafes
        "housing" -> R.string.default_category_housing
        "rent" -> R.string.default_category_rent
        "transport" -> R.string.default_category_transport
        "taxi" -> R.string.default_category_taxi
        "public_transport" -> R.string.default_category_public_transport
        "shopping" -> R.string.default_category_shopping
        "clothing" -> R.string.default_category_clothing
        "health" -> R.string.default_category_health
        "pharmacy" -> R.string.default_category_pharmacy
        "entertainment" -> R.string.default_category_entertainment
        "events" -> R.string.default_category_events
        "travel" -> R.string.default_category_travel
        "flights" -> R.string.default_category_flights
        "accommodation" -> R.string.default_category_accommodation
        "subscriptions" -> R.string.default_category_subscriptions
        "other" -> R.string.default_category_other
        "salary" -> R.string.default_category_salary
        "own_account_transfer" -> R.string.default_category_own_account_transfer
        "currency_exchange" -> R.string.default_category_currency_exchange
        "savings_transfer" -> R.string.default_category_savings_transfer
        else -> error("Add $key to categoryName")
    },
)

internal fun sampleTag(id: Long, name: String, color: Long? = null) = Tag(id, name, color, createdAt = 0)

/** A finished expense ([amount] without a sign), or an income when [category] is an income one. */
internal fun sampleEntry(
    id: Long,
    title: String?,
    category: Category,
    account: Account,
    amount: String,
    hour: Int = 12,
    minute: Int = 0,
    tags: List<Tag> = emptyList(),
    split: ExpenseSplit? = null,
): TransactionItem {
    val income = category.type == CategoryType.INCOME
    val value = money(amount, account.currency)
    return TransactionItem(
        id = id,
        type = if (income) OperationType.INCOME else OperationType.EXPENSE,
        occurredAt = todayAt(hour, minute),
        description = title,
        category = category,
        categoryPath = listOf(category),
        tags = tags,
        entries = listOf(TransactionEntryView(account, if (income) value else -value)),
        createdAt = id,
        updatedAt = id,
        split = split,
    )
}

/** A transfer of [sent] that arrives as [received]. */
internal fun sampleTransfer(
    id: Long,
    from: Account,
    to: Account,
    sent: String,
    received: String = sent,
    hour: Int = 12,
    minute: Int = 0,
) = TransactionItem(
    id = id,
    type = OperationType.TRANSFER,
    occurredAt = todayAt(hour, minute),
    description = null,
    category = null,
    categoryPath = emptyList(),
    tags = emptyList(),
    entries = listOf(TransactionEntryView(from, -money(sent, from.currency)), TransactionEntryView(to, money(received, to.currency))),
    createdAt = id,
    updatedAt = id,
)

/** An expense of [total] shared equally between me and [people], [share] each. */
internal fun sampleSplit(total: String, mine: String, people: List<Pair<Account, String>>) = ExpenseSplit(
    total = money(total),
    mine = money(mine),
    myRule = ShareRule.Equal,
    shares = people.map { (person, share) -> ExpenseShare(person, money(share), money(share), ShareRule.Equal, rate = null) },
)

/** The moment of [time] on this day, as the app keeps it. */
internal fun LocalDate.millis(time: LocalTime = LocalTime.MIDNIGHT): Long = atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** The groceries a chapter enters while the reader watches: a moment ago by the drawn phone's clock. */
@Composable
internal fun sampleGroceries(accounts: SampleAccounts, amount: String): TransactionItem =
    sampleEntry(9, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, amount, PhoneTime.hour, PhoneTime.minute)

private fun todayAt(hour: Int, minute: Int): Long = LocalDate.now().millis(LocalTime.of(hour, minute))

/** Digit grouping and the decimal separator of the app's language. */
@Composable
internal fun sampleSymbols(): DecimalFormatSymbols {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { amountSymbols(locale) }
}

/** How many categories Finora has before anybody adds one. */
internal val DefaultCategoryCount: Int = DefaultCategories.all.sumOf { (_, root) -> 1 + root.children.size }

/** What the Data screen counts after two years: my own records on every phone of the guide. */
internal fun sampleRecords(today: LocalDate) = DataSummary(
    accounts = 5,
    activeAccounts = 5,
    categories = DefaultCategoryCount + 3,
    tags = 6,
    transactions = 1_284,
    transfers = 96,
    schedules = 3,
    firstOperationAt = today.minusYears(2).millis(),
    lastOperationAt = today.millis(),
    databaseBytes = 612_000,
    schemaVersion = FinoraDatabase.VERSION,
)
