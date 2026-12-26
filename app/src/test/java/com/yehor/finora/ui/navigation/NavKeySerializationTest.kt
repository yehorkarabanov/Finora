package com.yehor.finora.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavKeySerializer
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.operations.EditorMode
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Nav 3 1.2.2 saves a back stack through `NavKeySerializer`, not `PolymorphicSerializer`: it writes
 * `{type: <class name>, value: <key>}` and finds the key's own serializer by reflection. Json stands in
 * for the Bundle encoding, which needs Android: this covers the key shapes and the `type` name clash;
 * the Bundle round trip itself is an instrumented test.
 */
class NavKeySerializationTest {

    private val serializer = NavKeySerializer<NavKey>()

    private fun roundTrip(key: NavKey): NavKey {
        val json = Json.encodeToString(serializer, key)
        return Json.decodeFromString(serializer, json)
    }

    @Test
    fun `key with a field named type survives the round trip`() {
        val key = CategoryNew(CategoryType.INCOME, parentId = 8, returnResult = true)

        assertEquals(key, roundTrip(key))
    }

    @Test
    fun `one key of each stack shape survives the round trip`() {
        val keys: List<NavKey> = listOf(
            DashboardRoute,
            TransactionsPreset("f"),
            StatisticsPreset(StatsTab.TAGS, tagId = 2, period = "MONTH|2026-11"),
            TransactionNew(EditorMode.TRANSFER, duplicateOf = 3, sourceAccountId = 7),
            TransactionNew(EditorMode.EXPENSE, suggestionId = "7f3a"),
            PaymentSuggestions,
            AccountDetail(5),
            AccountEdit(5),
            Categories,
            DataCsv("x"),
        )

        keys.forEach { assertEquals(it, roundTrip(it)) }
    }
}
