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
 * Display-time translation of the seeded default categories (issues #32/#38). The seed stores
 * English names (user data); a category whose stored name still equals a seeded English name is shown
 * in the app language, while any renamed category keeps the user's own text. Works for existing
 * installs without a schema change. Stored names, backups and the database are never touched.
 */
@Singleton
class DefaultCategoryNames @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localeController: AppLocaleController,
) {
    private val systemLanguage = MutableStateFlow(LocaleResolution.resolvedSystemLanguage())

    init {
        // "System default" resolves from the device locale, so a device language change must re-emit.
        context.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                systemLanguage.value = LocaleResolution.resolvedSystemLanguage()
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
        localeController.language.value.let { if (it == AppLanguage.SYSTEM) LocaleResolution.resolvedSystemLanguage() else it }

    /** Localized name for a seeded English [stored] name in the current language, or [stored] itself. */
    fun display(stored: String): String = display(stored, currentLanguage())

    /** Localized name for a seeded English [stored] name in [lang] (a resolved, non-SYSTEM language), or [stored] itself. */
    fun display(stored: String, lang: AppLanguage): String {
        val res = BY_ENGLISH_NAME[stored] ?: return stored
        val tag = lang.tag ?: return stored
        val localized = localizedContexts.getOrPut(tag) {
            val config = Configuration(context.resources.configuration)
            config.setLocales(android.os.LocaleList(Locale.forLanguageTag(tag)))
            context.createConfigurationContext(config)
        }
        return localized.getString(res)
    }

    private companion object {
        val BY_ENGLISH_NAME: Map<String, Int> = mapOf(
            "Food" to R.string.default_category_food,
            "Groceries" to R.string.default_category_groceries,
            "Restaurants & Cafes" to R.string.default_category_restaurants_cafes,
            "Fast Food" to R.string.default_category_fast_food,
            "Delivery" to R.string.default_category_delivery,
            "Housing" to R.string.default_category_housing,
            "Rent" to R.string.default_category_rent,
            "Utilities" to R.string.default_category_utilities,
            "Maintenance" to R.string.default_category_maintenance,
            "Transport" to R.string.default_category_transport,
            "Public Transport" to R.string.default_category_public_transport,
            "Taxi" to R.string.default_category_taxi,
            "Fuel" to R.string.default_category_fuel,
            "Parking" to R.string.default_category_parking,
            "Phone & Internet" to R.string.default_category_phone_internet,
            "Mobile" to R.string.default_category_mobile,
            "Internet" to R.string.default_category_internet,
            "Shopping" to R.string.default_category_shopping,
            "Clothing" to R.string.default_category_clothing,
            "Electronics" to R.string.default_category_electronics,
            "Household" to R.string.default_category_household,
            "Health" to R.string.default_category_health,
            "Pharmacy" to R.string.default_category_pharmacy,
            "Doctor" to R.string.default_category_doctor,
            "Insurance" to R.string.default_category_insurance,
            "Personal Care" to R.string.default_category_personal_care,
            "Haircut" to R.string.default_category_haircut,
            "Hygiene" to R.string.default_category_hygiene,
            "Entertainment" to R.string.default_category_entertainment,
            "Games" to R.string.default_category_games,
            "Events" to R.string.default_category_events,
            "Sports & Fitness" to R.string.default_category_sports_fitness,
            "Education" to R.string.default_category_education,
            "Courses" to R.string.default_category_courses,
            "Books" to R.string.default_category_books,
            "Travel" to R.string.default_category_travel,
            "Flights" to R.string.default_category_flights,
            "Accommodation" to R.string.default_category_accommodation,
            "Gifts & Donations" to R.string.default_category_gifts_donations,
            "Gifts" to R.string.default_category_gifts,
            "Charity" to R.string.default_category_charity,
            "Subscriptions" to R.string.default_category_subscriptions,
            "Fees & Charges" to R.string.default_category_fees_charges,
            "Bank Fees" to R.string.default_category_bank_fees,
            "Taxes" to R.string.default_category_taxes,
            "Other" to R.string.default_category_other,
            "Salary" to R.string.default_category_salary,
            "Bonus" to R.string.default_category_bonus,
            "Freelance" to R.string.default_category_freelance,
            "Investment Income" to R.string.default_category_investment_income,
            "Refunds" to R.string.default_category_refunds,
            "Own Account Transfer" to R.string.default_category_own_account_transfer,
            "Currency Exchange" to R.string.default_category_currency_exchange,
            "Savings Transfer" to R.string.default_category_savings_transfer,
            "Investment Deposit" to R.string.default_category_investment_deposit,
        )
    }
}
