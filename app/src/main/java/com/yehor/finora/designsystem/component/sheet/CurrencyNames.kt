package com.yehor.finora.designsystem.component.sheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.yehor.finora.domain.money.Currency
import java.util.Locale

/**
 * The currency's name in [locale] from the platform's ICU data, capitalized, or the registry's English
 * name when ICU has none (it then returns the bare code). Names only: codes, scales and symbols still
 * come from the registry.
 */
fun Currency.localizedName(locale: Locale): String {
    val icu = runCatching { android.icu.util.Currency.getInstance(code).getDisplayName(locale) }.getOrNull()
    if (icu.isNullOrBlank() || icu.equals(code, ignoreCase = true)) return name
    return icu.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

/** [localizedName] in the app's current language. */
@Composable
fun rememberCurrencyName(): (Currency) -> String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) {
        val cache = HashMap<String, String>()
        val lookup: (Currency) -> String = { c -> cache.getOrPut(c.code) { c.localizedName(locale) } }
        lookup
    }
}

/** "UAH · Hryvnia", with the name in the app's language. */
@Composable
fun rememberCurrencyLabel(): (Currency) -> String {
    val nameOf = rememberCurrencyName()
    return remember(nameOf) { { c: Currency -> "${c.code} · ${nameOf(c)}" } }
}
