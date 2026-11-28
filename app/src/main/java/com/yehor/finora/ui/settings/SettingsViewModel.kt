package com.yehor.finora.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.RecentCurrencies
import com.yehor.finora.domain.settings.AppLanguage
import com.yehor.finora.data.settings.AppLocaleController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val displayCurrency: Currency = CurrencyRegistry.get("USD"),
    val displayCurrencyIsAutomatic: Boolean = true,
    val availableCurrencies: List<Currency> = CurrencyRegistry.all,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val recentCurrencies: List<Currency> = emptyList(),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val accounts: AccountRepository,
    private val localeController: AppLocaleController,
) : ViewModel() {

    val state: StateFlow<SettingsUiState> = combine(
        repository.themeMode,
        repository.displayCurrency,
        localeController.language,
        accounts.observeCurrencyUsage(),
    ) { theme, display, language, usage ->
        SettingsUiState(
            themeMode = theme,
            displayCurrency = display.currency,
            displayCurrencyIsAutomatic = display.isAutomatic,
            language = language,
            recentCurrencies = RecentCurrencies.ordered(
                usage,
                repository.regionCurrencyCode(),
                nowUsedCode = display.currency.code,
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun onThemeSelected(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun onLanguageSelected(lang: AppLanguage) {
        localeController.setLanguage(lang)
    }

    fun onDisplayCurrencySelected(currency: Currency) {
        viewModelScope.launch { repository.setDisplayCurrency(currency.code) }
    }
}
