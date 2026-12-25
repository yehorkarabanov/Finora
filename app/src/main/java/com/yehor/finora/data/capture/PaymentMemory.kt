package com.yehor.finora.data.capture

import com.yehor.finora.data.db.AppSettingDao
import com.yehor.finora.data.db.AppSettingEntity
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.capture.cardKey
import com.yehor.finora.domain.capture.shopKey
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * What the user chose last time: the account for a card and the category for a shop. In the database, so it goes with
 * the accounts and categories it points to: through a backup, a restore and "Delete all data".
 */
class PaymentMemory @Inject constructor(private val settings: AppSettingDao) {

    suspend fun accountFor(payment: PaymentSuggestion): Long? = cardKey(payment.card)?.let { read(KEY_ACCOUNTS)[it] }

    suspend fun categoryFor(payment: PaymentSuggestion): Long? = read(KEY_CATEGORIES)[categoryKey(payment)]

    suspend fun learn(payment: PaymentSuggestion, accountId: Long, categoryId: Long?) {
        cardKey(payment.card)?.let { remember(KEY_ACCOUNTS, it, accountId) }
        if (categoryId != null) remember(KEY_CATEGORIES, categoryKey(payment), categoryId)
    }

    // Categories of incomes and expenses are different ones.
    private fun categoryKey(payment: PaymentSuggestion) = "${payment.kind.name}|${shopKey(payment.shop)}"

    private suspend fun read(setting: String): Map<String, Long> =
        settings.get(setting)?.let { runCatching { Json.decodeFromString<Map<String, Long>>(it) }.getOrNull() }.orEmpty()

    private suspend fun remember(setting: String, key: String, value: Long) {
        val map = read(setting)
        if (map[key] == value) return
        // Put last, so the entries dropped at the limit are the ones not chosen for the longest time.
        val next = (map - key).entries.toList().takeLast(MAX_ENTRIES - 1).associate { it.toPair() } + (key to value)
        settings.upsert(AppSettingEntity(setting, Json.encodeToString(next), System.currentTimeMillis()))
    }

    internal companion object {
        const val KEY_ACCOUNTS = "capture_card_accounts"
        const val KEY_CATEGORIES = "capture_shop_categories"
        const val MAX_ENTRIES = 500
    }
}
