package com.yehor.finora.domain.category

import com.yehor.finora.domain.model.CategoryType

/**
 * One seeded category and its children. Plain data, at most two levels deep.
 * [key] is the stable snake_case seed key, unique across the whole seed; it maps to the
 * `default_category_<key>` string resource.
 */
data class DefaultCategory(
    val key: String,
    val name: String,
    val icon: String,
    val color: Long,
    val children: List<DefaultCategory> = emptyList(),
)

/**
 * The category set created inside database creation (design 5.4). Names are English user data,
 * editable and deletable like any other category. Icon keys must exist in `IconCatalog`
 * and may change during development; unknown keys render as the default icon.
 */
object DefaultCategories {

    // Must be entries of the UI color palette (ui/common/ColorPalette.kt); domain cannot depend on ui.
    private const val RED = 0xFFDC2626L
    private const val ORANGE = 0xFFEA6A0CL
    private const val AMBER = 0xFFD97706L
    private const val GREEN = 0xFF16A34AL
    private const val TEAL = 0xFF0D9488L
    private const val BLUE = 0xFF2563EBL
    private const val INDIGO = 0xFF4F46E5L
    private const val PURPLE = 0xFF9C3FE0L
    private const val PINK = 0xFFDB2777L
    private const val BROWN = 0xFF8D5B3AL
    private const val GREY = 0xFF71717AL

    val expense: List<DefaultCategory> = listOf(
        DefaultCategory(
            "food", "Food", "restaurant", ORANGE,
            listOf(
                DefaultCategory("groceries", "Groceries", "groceries", ORANGE),
                DefaultCategory("restaurants_cafes", "Restaurants & Cafes", "coffee", ORANGE),
                DefaultCategory("fast_food", "Fast Food", "fast_food", ORANGE),
                DefaultCategory("delivery", "Delivery", "delivery", ORANGE),
            ),
        ),
        DefaultCategory(
            "housing", "Housing", "home", BROWN,
            listOf(
                DefaultCategory("rent", "Rent", "rent", BROWN),
                DefaultCategory("utilities", "Utilities", "utilities", BROWN),
                DefaultCategory("maintenance", "Maintenance", "repairs", BROWN),
            ),
        ),
        DefaultCategory(
            "transport", "Transport", "car", BLUE,
            listOf(
                DefaultCategory("public_transport", "Public Transport", "bus", BLUE),
                DefaultCategory("taxi", "Taxi", "taxi", BLUE),
                DefaultCategory("fuel", "Fuel", "fuel", BLUE),
                DefaultCategory("parking", "Parking", "parking", BLUE),
            ),
        ),
        DefaultCategory(
            "phone_internet", "Phone & Internet", "phone", INDIGO,
            listOf(
                DefaultCategory("mobile", "Mobile", "phone", INDIGO),
                DefaultCategory("internet", "Internet", "internet", INDIGO),
            ),
        ),
        DefaultCategory(
            "shopping", "Shopping", "shopping", PINK,
            listOf(
                DefaultCategory("clothing", "Clothing", "clothing", PINK),
                DefaultCategory("electronics", "Electronics", "electronics", PINK),
                DefaultCategory("household", "Household", "furniture", PINK),
            ),
        ),
        DefaultCategory(
            "health", "Health", "health", RED,
            listOf(
                DefaultCategory("pharmacy", "Pharmacy", "pharmacy", RED),
                DefaultCategory("doctor", "Doctor", "doctor", RED),
                DefaultCategory("insurance", "Insurance", "insurance", RED),
            ),
        ),
        DefaultCategory(
            "personal_care", "Personal Care", "beauty", PINK,
            listOf(
                DefaultCategory("haircut", "Haircut", "haircut", PINK),
                DefaultCategory("hygiene", "Hygiene", "hygiene", PINK),
            ),
        ),
        DefaultCategory(
            "entertainment", "Entertainment", "entertainment", PURPLE,
            listOf(
                DefaultCategory("games", "Games", "games", PURPLE),
                DefaultCategory("events", "Events", "tickets", PURPLE),
                DefaultCategory("sports_fitness", "Sports & Fitness", "fitness", PURPLE),
            ),
        ),
        DefaultCategory(
            "education", "Education", "school", BLUE,
            listOf(
                DefaultCategory("courses", "Courses", "courses", BLUE),
                DefaultCategory("books", "Books", "books", BLUE),
            ),
        ),
        DefaultCategory(
            "travel", "Travel", "travel", TEAL,
            listOf(
                DefaultCategory("flights", "Flights", "flight", TEAL),
                DefaultCategory("accommodation", "Accommodation", "hotel", TEAL),
            ),
        ),
        DefaultCategory(
            "gifts_donations", "Gifts & Donations", "gift", PINK,
            listOf(
                DefaultCategory("gifts", "Gifts", "gift", PINK),
                DefaultCategory("charity", "Charity", "charity", PINK),
            ),
        ),
        DefaultCategory("subscriptions", "Subscriptions", "subscriptions", INDIGO),
        DefaultCategory(
            "fees_charges", "Fees & Charges", "fees", GREY,
            listOf(
                DefaultCategory("bank_fees", "Bank Fees", "fees", GREY),
                DefaultCategory("taxes", "Taxes", "taxes", GREY),
            ),
        ),
        DefaultCategory("other", "Other", "other", GREY),
    )

    val income: List<DefaultCategory> = listOf(
        DefaultCategory("salary", "Salary", "salary", GREEN),
        DefaultCategory("bonus", "Bonus", "bonus", GREEN),
        DefaultCategory("freelance", "Freelance", "freelance", TEAL),
        DefaultCategory("investment_income", "Investment Income", "dividends", GREEN),
        DefaultCategory("income_gifts", "Gifts", "gift", PINK),
        DefaultCategory("refunds", "Refunds", "refund", AMBER),
        DefaultCategory("income_other", "Other", "other", GREY),
    )

    val transfer: List<DefaultCategory> = listOf(
        DefaultCategory("own_account_transfer", "Own Account Transfer", "transfer", BLUE),
        DefaultCategory("currency_exchange", "Currency Exchange", "exchange", TEAL),
        DefaultCategory("savings_transfer", "Savings Transfer", "savings", GREEN),
        DefaultCategory("investment_deposit", "Investment Deposit", "investments", INDIGO),
        DefaultCategory("transfer_other", "Other", "other", GREY),
    )

    /** Seed order: every parent appears before its children, grouped by type. */
    val all: List<Pair<CategoryType, DefaultCategory>> =
        expense.map { CategoryType.EXPENSE to it } +
            income.map { CategoryType.INCOME to it } +
            transfer.map { CategoryType.TRANSFER to it }

    /** Every icon key used by the defaults. */
    val iconKeys: Set<String> = all.flatMap { (_, c) -> listOf(c.icon) + c.children.map { it.icon } }.toSet()

    /** Every seed key, in seed order (parent, then its children). */
    val allKeys: List<String> = all.flatMap { (_, c) -> listOf(c.key) + c.children.map { it.key } }

    /** Number of rows the seed inserts. */
    val totalCount: Int = all.sumOf { (_, c) -> 1 + c.children.size }
}
