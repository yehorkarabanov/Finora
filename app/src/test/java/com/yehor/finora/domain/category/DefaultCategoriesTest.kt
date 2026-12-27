package com.yehor.finora.domain.category

import com.yehor.finora.designsystem.icon.IconKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultCategoriesTest {

    private fun DefaultCategory.walk(): List<DefaultCategory> = listOf(this) + children.flatMap { it.walk() }

    private fun depth(c: DefaultCategory): Int = 1 + (c.children.maxOfOrNull { depth(it) } ?: 0)

    @Test
    fun allThreeTypesArePresent() {
        assertTrue(DefaultCategories.expense.isNotEmpty())
        assertTrue(DefaultCategories.income.isNotEmpty())
        assertTrue(DefaultCategories.transfer.isNotEmpty())
        assertEquals(setOf("EXPENSE", "INCOME", "TRANSFER"), DefaultCategories.all.map { it.first.name }.toSet())
    }

    @Test
    fun matchesTheSpecTable() {
        assertEquals(
            listOf(
                "Food", "Housing", "Transport", "Phone & Internet", "Shopping", "Health", "Personal Care",
                "Entertainment", "Education", "Travel", "Gifts & Donations", "Subscriptions", "Fees & Charges", "Other",
            ),
            DefaultCategories.expense.map { it.name },
        )
        val kids = DefaultCategories.expense.associate { it.name to it.children.map { c -> c.name } }
        assertEquals(listOf("Groceries", "Restaurants & Cafes", "Fast Food", "Delivery"), kids["Food"])
        assertEquals(listOf("Rent", "Utilities", "Maintenance"), kids["Housing"])
        assertEquals(listOf("Public Transport", "Taxi", "Fuel", "Parking"), kids["Transport"])
        assertEquals(listOf("Mobile", "Internet"), kids["Phone & Internet"])
        assertEquals(listOf("Clothing", "Electronics", "Household"), kids["Shopping"])
        assertEquals(listOf("Pharmacy", "Doctor", "Insurance"), kids["Health"])
        assertEquals(listOf("Haircut", "Hygiene"), kids["Personal Care"])
        assertEquals(listOf("Games", "Events", "Sports & Fitness"), kids["Entertainment"])
        assertEquals(listOf("Courses", "Books"), kids["Education"])
        assertEquals(listOf("Flights", "Accommodation"), kids["Travel"])
        assertEquals(listOf("Gifts", "Charity"), kids["Gifts & Donations"])
        assertEquals(listOf("Bank Fees", "Taxes"), kids["Fees & Charges"])
        assertEquals(
            listOf("Salary", "Bonus", "Freelance", "Investment Income", "Gifts", "Refunds", "Other"),
            DefaultCategories.income.map { it.name },
        )
        assertEquals(
            listOf("Own Account Transfer", "Currency Exchange", "Savings Transfer", "Investment Deposit", "Other"),
            DefaultCategories.transfer.map { it.name },
        )
    }

    @Test
    fun childrenUseParentColor() {
        DefaultCategories.all.forEach { (_, p) -> p.children.forEach { assertEquals(it.name, p.color, it.color) } }
    }

    @Test
    fun depthIsAtMostTwo() {
        DefaultCategories.all.forEach { (_, c) -> assertTrue(c.name, depth(c) <= 2) }
        assertTrue(2 <= CategoryRules.MAX_DEPTH)
    }

    @Test
    fun noBlankOrOverlongNames() {
        DefaultCategories.all.flatMap { it.second.walk() }.forEach {
            assertTrue(it.name, it.name.isNotBlank())
            assertEquals(it.name, it.name.trim())
            assertTrue(it.name, it.name.length <= 50)
            assertTrue(it.icon, it.icon.isNotBlank())
        }
    }

    @Test
    fun siblingNamesAreUniqueWithinAType() {
        listOf(DefaultCategories.expense, DefaultCategories.income, DefaultCategories.transfer).forEach { roots ->
            assertEquals(roots.map { it.name }.toSet().size, roots.size)
            roots.forEach { r -> assertEquals(r.children.map { it.name }.toSet().size, r.children.size) }
        }
    }

    @Test
    fun totalCountMatchesTheTree() {
        assertEquals(
            DefaultCategories.all.sumOf { it.second.walk().size },
            DefaultCategories.totalCount,
        )
    }

    @Test
    fun everyDefaultIconKeyExistsInTheCatalog() {
        DefaultCategories.all.flatMap { it.second.walk() }.forEach {
            assertTrue("${it.name}: ${it.icon}", it.icon in IconKeys.category)
        }
    }

    @Test
    fun feesAndChargesExistForTransferFees() {
        assertTrue(DefaultCategories.expense.any { it.name == "Fees & Charges" })
    }

    @Test fun keysAreUniqueSnakeCaseAndCoverEveryRow() {
        val keys = DefaultCategories.allKeys
        assertEquals(DefaultCategories.totalCount, keys.size)
        assertEquals(keys.size, keys.toSet().size)
        keys.forEach { assertTrue(it, Regex("^[a-z][a-z0-9_]*$").matches(it)) }
    }

    @Test fun duplicateNamesGetTypeSpecificKeys() {
        assertEquals("gifts", DefaultCategories.expense.single { it.key == "gifts_donations" }.children.first { it.name == "Gifts" }.key)
        assertEquals("income_gifts", DefaultCategories.income.single { it.name == "Gifts" }.key)
        assertEquals("other", DefaultCategories.expense.single { it.name == "Other" }.key)
        assertEquals("income_other", DefaultCategories.income.single { it.name == "Other" }.key)
        assertEquals("transfer_other", DefaultCategories.transfer.single { it.name == "Other" }.key)
    }

    @Test fun everyKeyHasAStringInEveryLanguage() {
        // Gradle runs unit tests with the module dir as working dir.
        listOf("values", "values-ru", "values-uk").map { "src/main/res/$it/strings.xml" }.forEach { path ->
            val xml = java.io.File(path).readText()
            DefaultCategories.allKeys.forEach { key ->
                assertTrue("$path missing default_category_$key", xml.contains("<string name=\"default_category_$key\">"))
            }
        }
    }
}
