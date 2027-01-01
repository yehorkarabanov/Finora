package com.yehor.finora.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.BuildConfig
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.BatteryRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.settings.AppLocaleController
import com.yehor.finora.data.update.UpdateRepository
import com.yehor.finora.data.update.UpdateStatus
import com.yehor.finora.domain.model.AnimationSettings
import com.yehor.finora.domain.model.Animations
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.RecentCurrencies
import com.yehor.finora.domain.money.Rounding
import com.yehor.finora.domain.money.convertedRounding
import com.yehor.finora.domain.settings.AppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The look the app is drawn in, how its converted amounts are shown, and how much of it moves: chosen, and with this battery. */
data class StartLook(
    val style: StyleId = StyleId.FINORA,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val rounding: Rounding = Rounding.WHOLE,
    val animations: AnimationSettings = AnimationSettings(),
    val shownAnimations: Animations = animations.choice,
)

data class SettingsUiState(
    val animations: AnimationSettings = AnimationSettings(),
    val style: StyleId = StyleId.FINORA,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val displayCurrency: Currency = CurrencyRegistry.get("USD"),
    val displayCurrencyIsAutomatic: Boolean = true,
    val availableCurrencies: List<Currency> = CurrencyRegistry.all,
    val rounding: Rounding = Rounding.WHOLE,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val recentCurrencies: List<Currency> = emptyList(),
    val update: UpdateStatus = UpdateStatus(current = BuildConfig.VERSION_NAME),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val accounts: AccountRepository,
    private val localeController: AppLocaleController,
    private val updates: UpdateRepository,
    batteryRepository: BatteryRepository,
) : ViewModel() {

    // Before anyone hears of it, so that the first frame has the right amounts.
    private val stored = combine(
        repository.style, repository.themeMode, repository.rounding, repository.animations, batteryRepository.battery,
    ) { style, theme, rounding, animations, battery -> StartLook(style, theme, rounding, animations, animations.shownWith(battery)) }
        // The battery goes down one percent after another: that alone is nothing new.
        .distinctUntilChanged()
        .onEach { convertedRounding = it.rounding }

    /** What the app is drawn in; null until all of it has been read, so that it never starts in another look. */
    val look: StateFlow<StartLook?> = stored.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<SettingsUiState> = combine(
        stored,
        repository.displayCurrency,
        localeController.language,
        accounts.observeCurrencyUsage(),
        updates.status,
    ) { look, display, language, usage, update ->
        SettingsUiState(
            style = look.style,
            themeMode = look.theme,
            rounding = look.rounding,
            animations = look.animations,
            displayCurrency = display.currency,
            displayCurrencyIsAutomatic = display.isAutomatic,
            language = language,
            recentCurrencies = RecentCurrencies.ordered(
                usage,
                repository.regionCurrencyCode(),
                nowUsedCode = display.currency.code,
            ),
            update = update,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun onStyleSelected(style: StyleId) {
        viewModelScope.launch { repository.setStyle(style) }
    }

    fun onThemeSelected(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun onAnimationsSelected(choice: Animations) {
        viewModelScope.launch { repository.setAnimations(choice) }
    }

    fun onFewerAnimationsBelow(level: Int) {
        viewModelScope.launch { repository.setFewerAnimationsBelow(level) }
    }

    fun onRoundingSelected(rounding: Rounding) {
        viewModelScope.launch { repository.setRounding(rounding) }
    }

    fun onLanguageSelected(lang: AppLanguage) {
        localeController.setLanguage(lang)
    }

    fun onCheckForUpdates() {
        viewModelScope.launch { updates.checkNow() }
    }

    fun onAutomaticUpdateChecksChanged(enabled: Boolean) {
        viewModelScope.launch { updates.setAutomaticChecksEnabled(enabled) }
    }

    fun onDisplayCurrencySelected(currency: Currency) {
        viewModelScope.launch { repository.setDisplayCurrency(currency.code) }
    }
}
