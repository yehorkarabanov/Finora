package com.yehor.finora.domain.category

import com.yehor.finora.domain.model.CategoryType

/** One seeded category and its children. Plain data, at most two levels deep. */
data class DefaultCategory(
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
            "Food", "restaurant", ORANGE,
            listOf(
                DefaultCategory("Groceries", "groceries", ORANGE),
                DefaultCategory("Restaurants & Cafes", "coffee", ORANGE),
                DefaultCategory("Fast Food", "fast_food", ORANGE),
                DefaultCategory("Delivery", "delivery", ORANGE),
            ),
        ),
        DefaultCategory(
            "Housing", "home", BROWN,
            listOf(
                DefaultCategory("Rent", "rent", BROWN),
                DefaultCategory("Utilities", "utilities", BROWN),
                DefaultCategory("Maintenance", "repairs", BROWN),
            ),
        ),
        DefaultCategory(
            "Transport", "car", BLUE,
            listOf(
                DefaultCategory("Public Transport", "bus", BLUE),
                DefaultCategory("Taxi", "taxi", BLUE),
                DefaultCategory("Fuel", "fuel", BLUE),
                DefaultCategory("Parking", "parking", BLUE),
            ),
        ),
        DefaultCategory(
            "Phone & Internet", "phone", INDIGO,
            listOf(
                DefaultCategory("Mobile", "phone", INDIGO),
                DefaultCategory("Internet", "internet", INDIGO),
            ),
        ),
        DefaultCategory(
            "Shopping", "shopping", PINK,
            listOf(
                DefaultCategory("Clothing", "clothing", PINK),
                DefaultCategory("Electronics", "electronics", PINK),
                DefaultCategory("Household", "furniture", PINK),
            ),
        ),
        DefaultCategory(
            "Health", "health", RED,
            listOf(
                DefaultCategory("Pharmacy", "pharmacy", RED),
                DefaultCategory("Doctor", "doctor", RED),
                DefaultCategory("Insurance", "insurance", RED),
            ),
        ),
        DefaultCategory(
            "Personal Care", "beauty", PINK,
            listOf(
                DefaultCategory("Haircut", "haircut", PINK),
                DefaultCategory("Hygiene", "hygiene", PINK),
            ),
        ),
        DefaultCategory(
            "Entertainment", "entertainment", PURPLE,
            listOf(
                DefaultCategory("Games", "games", PURPLE),
                DefaultCategory("Events", "tickets", PURPLE),
                DefaultCategory("Sports & Fitness", "fitness", PURPLE),
            ),
        ),
        DefaultCategory(
            "Education", "school", BLUE,
            listOf(
                DefaultCategory("Courses", "courses", BLUE),
                DefaultCategory("Books", "books", BLUE),
            ),
        ),
        DefaultCategory(
            "Travel", "travel", TEAL,
            listOf(
                DefaultCategory("Flights", "flight", TEAL),
                DefaultCategory("Accommodation", "hotel", TEAL),
            ),
        ),
        DefaultCategory(
            "Gifts & Donations", "gift", PINK,
            listOf(
                DefaultCategory("Gifts", "gift", PINK),
                DefaultCategory("Charity", "charity", PINK),
            ),
        ),
        DefaultCategory("Subscriptions", "subscriptions", INDIGO),
        DefaultCategory(
            "Fees & Charges", "fees", GREY,
            listOf(
                DefaultCategory("Bank Fees", "fees", GREY),
                DefaultCategory("Taxes", "taxes", GREY),
            ),
        ),
        DefaultCategory("Other", "other", GREY),
    )

    val income: List<DefaultCategory> = listOf(
        DefaultCategory("Salary", "salary", GREEN),
        DefaultCategory("Bonus", "bonus", GREEN),
        DefaultCategory("Freelance", "freelance", TEAL),
        DefaultCategory("Investment Income", "dividends", GREEN),
        DefaultCategory("Gifts", "gift", PINK),
        DefaultCategory("Refunds", "refund", AMBER),
        DefaultCategory("Other", "other", GREY),
    )

    val transfer: List<DefaultCategory> = listOf(
        DefaultCategory("Own Account Transfer", "transfer", BLUE),
        DefaultCategory("Currency Exchange", "exchange", TEAL),
        DefaultCategory("Savings Transfer", "savings", GREEN),
        DefaultCategory("Investment Deposit", "investments", INDIGO),
        DefaultCategory("Other", "other", GREY),
    )

    /** Seed order: every parent appears before its children, grouped by type. */
    val all: List<Pair<CategoryType, DefaultCategory>> =
        expense.map { CategoryType.EXPENSE to it } +
            income.map { CategoryType.INCOME to it } +
            transfer.map { CategoryType.TRANSFER to it }

    /** Every icon key used by the defaults. */
    val iconKeys: Set<String> = all.flatMap { (_, c) -> listOf(c.icon) + c.children.map { it.icon } }.toSet()

    /** Number of rows the seed inserts. */
    val totalCount: Int = all.sumOf { (_, c) -> 1 + c.children.size }
}
