package com.yehor.finora.data.repo

import android.content.Context
import com.yehor.finora.data.db.AccountDao
import com.yehor.finora.data.db.AppSettingDao
import com.yehor.finora.data.db.AppSettingEntity
import com.yehor.finora.data.settings.LocaleResolution
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.di.SHARED_FLOW_STOP_MS
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.TotalTypes
import com.yehor.finora.domain.model.AnimationSettings
import com.yehor.finora.domain.model.Animations
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Rounding
import com.yehor.finora.domain.settings.AccountCurrencyInfo
import com.yehor.finora.domain.settings.DisplayCurrencyResolver
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

/** Typed access to the `app_setting` table. DataStore is not used. */
@Singleton
class SettingsRepository @Inject constructor(
    private val settings: AppSettingDao,
    accounts: AccountDao,
    @ApplicationScope appScope: CoroutineScope,
    @ApplicationContext private val context: Context,
) {
    val themeMode: Flow<ThemeMode> =
        settings.observe(KEY_THEME_MODE).map { ThemeMode.fromStorage(it) }.distinctUntilChanged()

    val style: Flow<StyleId> =
        settings.observe(KEY_STYLE).map { StyleId.fromStorage(it) }.distinctUntilChanged()

    /** The explicit user choice only. The resolved fallback is never stored. */
    val explicitDisplayCurrencyCode: Flow<String?> =
        settings.observe(KEY_DISPLAY_CURRENCY).distinctUntilChanged()

    /** The effective Display Currency, following the user's accounts until they pick one. */
    val displayCurrency: Flow<ResolvedDisplayCurrency> = combine(
        explicitDisplayCurrencyCode,
        accounts.observeAll(),
    ) { explicit, list ->
        DisplayCurrencyResolver.resolve(
            explicitCode = explicit,
            accounts = list.map { AccountCurrencyInfo(it.id, it.currencyCode, it.status, isDebt = it.type == AccountType.DEBT.name) },
            localeCurrencyCode = regionCurrencyCode(),
        )
    }.distinctUntilChanged()
        .shareIn(appScope, SharingStarted.WhileSubscribed(SHARED_FLOW_STOP_MS), replay = 1)

    /** The account types that count in the total on the Accounts tab. */
    val totalTypes: Flow<Set<AccountType>> =
        settings.observe(KEY_TOTAL_TYPES).map { TotalTypes.fromStorage(it) }.distinctUntilChanged()

    /** How converted amounts are shown. */
    val rounding: Flow<Rounding> =
        settings.observe(KEY_ROUNDING).map { Rounding.fromStorage(it) }.distinctUntilChanged()

    suspend fun setRounding(rounding: Rounding) {
        put(KEY_ROUNDING, rounding.storageValue)
    }

    suspend fun setTotalTypes(types: Set<AccountType>) {
        put(KEY_TOTAL_TYPES, TotalTypes.store(types))
    }

    val animations: Flow<AnimationSettings> = combine(
        settings.observe(KEY_ANIMATIONS),
        settings.observe(KEY_ANIMATIONS_BATTERY),
    ) { choice, level -> AnimationSettings(Animations.fromStorage(choice), AnimationSettings.levelFromStorage(level)) }.distinctUntilChanged()

    suspend fun setAnimations(choice: Animations) {
        put(KEY_ANIMATIONS, choice.storageValue)
    }

    /** See [AnimationSettings.fewerBelow]. */
    suspend fun setFewerAnimationsBelow(level: Int) {
        put(KEY_ANIMATIONS_BATTERY, level.toString())
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        put(KEY_THEME_MODE, mode.storageValue)
    }

    suspend fun setStyle(style: StyleId) {
        put(KEY_STYLE, style.storageValue)
    }

    suspend fun setDisplayCurrency(code: String) {
        CurrencyRegistry.get(code)
        put(KEY_DISPLAY_CURRENCY, code)
    }

    private suspend fun put(key: String, value: String) {
        settings.upsert(AppSettingEntity(key, value, System.currentTimeMillis()))
    }

    // The device region, not Locale.getDefault(): that follows the app language and is not an input
    // of this flow, so subscribers started before and after a language change disagreed.
    fun regionCurrencyCode(): String? = LocaleResolution.systemCurrencyCode(context)

    companion object {
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_ANIMATIONS = "animations"
        const val KEY_ANIMATIONS_BATTERY = "animations_fewer_below"
        const val KEY_STYLE = "app_style"
        const val KEY_DISPLAY_CURRENCY = "display_currency"
        const val KEY_TOTAL_TYPES = "total_account_types"
        const val KEY_ROUNDING = "converted_rounding"
    }
}
