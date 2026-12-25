package com.yehor.finora.data.capture

import com.yehor.finora.data.db.AppSettingDao
import com.yehor.finora.data.db.AppSettingEntity
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentMemoryTest {

    private class FakeSettings : AppSettingDao {
        val values = mutableMapOf<String, String>()
        override suspend fun upsert(setting: AppSettingEntity) { values[setting.key] = setting.value }
        override suspend fun delete(key: String) { values.remove(key) }
        override fun observe(key: String): Flow<String?> = flowOf(values[key])
        override suspend fun get(key: String): String? = values[key]
    }

    private val settings = FakeSettings()
    private val memory = PaymentMemory(settings)

    private fun payment(shop: String = "LIDL 2306", card: String? = "Visa ••1234", kind: TransactionKind = TransactionKind.EXPENSE) =
        PaymentSuggestion("x", "google_wallet", Money(100, CurrencyRegistry.get("PLN")), shop, card, kind, 0)

    @Test
    fun `the account follows the card and the category follows the shop`() = runTest {
        memory.learn(payment(), accountId = 3, categoryId = 8)
        assertEquals(3L, memory.accountFor(payment(shop = "Zara", card = "Visa Debit •• 1234")))
        assertNull(memory.accountFor(payment(card = "Visa ••9999")))
        assertEquals(8L, memory.categoryFor(payment(shop = "Lidl 1190", card = null)))
        assertNull(memory.categoryFor(payment(shop = "Zara")))
    }

    @Test
    fun `the last choice wins`() = runTest {
        memory.learn(payment(), accountId = 3, categoryId = 8)
        memory.learn(payment(), accountId = 4, categoryId = 9)
        assertEquals(4L, memory.accountFor(payment()))
        assertEquals(9L, memory.categoryFor(payment()))
    }

    @Test
    fun `a refund has its own category`() = runTest {
        memory.learn(payment(), accountId = 3, categoryId = 8)
        assertNull(memory.categoryFor(payment(kind = TransactionKind.INCOME)))
    }

    @Test
    fun `a payment without a card or a category teaches only the other`() = runTest {
        memory.learn(payment(card = null), accountId = 3, categoryId = null)
        assertEquals(emptyMap<String, String>(), settings.values)
    }

    @Test
    fun `the oldest shops are dropped at the limit`() = runTest {
        repeat(PaymentMemory.MAX_ENTRIES + 1) { memory.learn(payment(shop = "shop$it"), accountId = 1, categoryId = 2) }
        assertNull(memory.categoryFor(payment(shop = "shop0")))
        assertEquals(2L, memory.categoryFor(payment(shop = "shop1")))
        assertEquals(2L, memory.categoryFor(payment(shop = "shop${PaymentMemory.MAX_ENTRIES}")))
    }
}
