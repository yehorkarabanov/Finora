package com.yehor.finora.data.settings

import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import com.yehor.finora.R
import com.yehor.finora.domain.settings.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Display-time translation of the seeded default categories (issues #32/#38, design 2026-11-24).
 * A category with a known seedKey is translated to the current app language, while any
 * user category or renamed category (seedKey is null) keeps the user's own stored name.
 * Stored names, backups and the database keep the user's or seed's text.
 */
@Singleton
class DefaultCategoryNames @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localeController: AppLocaleController,
) {
    private val systemLanguage = MutableStateFlow(LocaleResolution.resolvedSystemLanguage(context))

    init {
        // "System default" resolves from the device locale, so a device language change must re-emit.
        context.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                systemLanguage.value = LocaleResolution.resolvedSystemLanguage(context)
            }

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onLowMemory() = Unit
        })
    }

    /** The concrete (never SYSTEM) language names are resolved in; changes re-emit the category flow. */
    val language: Flow<AppLanguage> =
        combine(localeController.language, systemLanguage) { chosen, system ->
            if (chosen == AppLanguage.SYSTEM) system else chosen
        }.distinctUntilChanged()

    private val localizedContexts = ConcurrentHashMap<String, Context>()

    private fun currentLanguage(): AppLanguage =
        localeController.language.value.let { if (it == AppLanguage.SYSTEM) LocaleResolution.resolvedSystemLanguage(context) else it }

    /** Localized name for a seeded category with [seedKey] in the current language, or [name] itself if not seeded. */
    fun display(name: String, seedKey: String?): String = display(name, seedKey, currentLanguage())

    /** Localized name for a seeded category with [seedKey] in [lang] (a resolved, non-SYSTEM language), or [name] itself if not seeded. */
    fun display(name: String, seedKey: String?, lang: AppLanguage): String {
        if (seedKey == null) return name
        val res = BY_KEY[seedKey] ?: return name
        val tag = lang.tag ?: return name
        val localized = localizedContexts.getOrPut(tag) {
            val config = Configuration(context.resources.configuration)
            config.setLocales(android.os.LocaleList(Locale.forLanguageTag(tag)))
            context.createConfigurationContext(config)
        }
        return localized.getString(res)
    }

    internal companion object {
        val BY_KEY: Map<String, Int> = mapOf(
            // Expense
            "food" to R.string.default_category_food,
            "groceries" to R.string.default_category_groceries,
            "restaurants_cafes" to R.string.default_category_restaurants_cafes,
            "fast_food" to R.string.default_category_fast_food,
            "delivery" to R.string.default_category_delivery,
            "housing" to R.string.default_category_housing,
            "rent" to R.string.default_category_rent,
            "utilities" to R.string.default_category_utilities,
            "maintenance" to R.string.default_category_maintenance,
            "transport" to R.string.default_category_transport,
            "public_transport" to R.string.default_category_public_transport,
            "taxi" to R.string.default_category_taxi,
            "fuel" to R.string.default_category_fuel,
            "parking" to R.string.default_category_parking,
            "phone_internet" to R.string.default_category_phone_internet,
            "mobile" to R.string.default_category_mobile,
            "internet" to R.string.default_category_internet,
            "shopping" to R.string.default_category_shopping,
            "clothing" to R.string.default_category_clothing,
            "electronics" to R.string.default_category_electronics,
            "household" to R.string.default_category_household,
            "health" to R.string.default_category_health,
            "pharmacy" to R.string.default_category_pharmacy,
            "doctor" to R.string.default_category_doctor,
            "insurance" to R.string.default_category_insurance,
            "personal_care" to R.string.default_category_personal_care,
            "haircut" to R.string.default_category_haircut,
            "hygiene" to R.string.default_category_hygiene,
            "entertainment" to R.string.default_category_entertainment,
            "games" to R.string.default_category_games,
            "events" to R.string.default_category_events,
            "sports_fitness" to R.string.default_category_sports_fitness,
            "education" to R.string.default_category_education,
            "courses" to R.string.default_category_courses,
            "books" to R.string.default_category_books,
            "travel" to R.string.default_category_travel,
            "flights" to R.string.default_category_flights,
            "accommodation" to R.string.default_category_accommodation,
            "gifts_donations" to R.string.default_category_gifts_donations,
            "gifts" to R.string.default_category_gifts,
            "charity" to R.string.default_category_charity,
            "subscriptions" to R.string.default_category_subscriptions,
            "fees_charges" to R.string.default_category_fees_charges,
            "bank_fees" to R.string.default_category_bank_fees,
            "taxes" to R.string.default_category_taxes,
            "other" to R.string.default_category_other,
            // Income
            "salary" to R.string.default_category_salary,
            "bonus" to R.string.default_category_bonus,
            "freelance" to R.string.default_category_freelance,
            "investment_income" to R.string.default_category_investment_income,
            "income_gifts" to R.string.default_category_income_gifts,
            "refunds" to R.string.default_category_refunds,
            "income_other" to R.string.default_category_income_other,
            // Transfer
            "own_account_transfer" to R.string.default_category_own_account_transfer,
            "currency_exchange" to R.string.default_category_currency_exchange,
            "savings_transfer" to R.string.default_category_savings_transfer,
            "investment_deposit" to R.string.default_category_investment_deposit,
            "transfer_other" to R.string.default_category_transfer_other,
        )
    }
}
