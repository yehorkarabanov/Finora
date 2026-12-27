package com.yehor.finora.data.settings

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.LocaleList
import com.yehor.finora.domain.settings.AppLanguage
import java.util.Locale

/** DI-free locale resolution shared by Application/Activity attachBaseContext and the settings UI. */
object LocaleResolution {

    /**
     * The language the app uses when the choice is "System default": that of the primary system
     * locale if the app has it, otherwise English. Reads [LocaleManager.getSystemLocales], which ignores
     * the app's own locale; `Resources.getSystem()` can carry the per-app override, so it is only the fallback.
     */
    fun resolvedSystemLanguage(context: Context): AppLanguage {
        val locales = context.getSystemService(LocaleManager::class.java)?.systemLocales
            ?: Resources.getSystem().configuration.locales
        val primary = if (locales.isEmpty) null else locales[0]
        return AppLanguage.resolveSystem(primary?.toLanguageTag())
    }

    /**
     * The currency of the device region (first system locale that names a country with a currency),
     * or null. Independent of the app language, so every reader resolves the same automatic
     * Display Currency whatever language the app runs in.
     */
    fun systemCurrencyCode(context: Context): String? {
        val locales = context.getSystemService(LocaleManager::class.java)?.systemLocales
            ?: Resources.getSystem().configuration.locales
        for (i in 0 until locales.size()) {
            val locale = locales[i]
            if (locale.country.isEmpty()) continue
            val code = try {
                java.util.Currency.getInstance(locale)?.currencyCode
            } catch (e: IllegalArgumentException) {
                null
            }
            if (code != null) return code
        }
        return null
    }

    /**
     * Returns [base] wrapped with the deterministic locale when no explicit app locale is set;
     * otherwise returns [base] unchanged (the system already applies the explicit choice).
     */
    fun wrap(base: Context): Context {
        val lm = base.getSystemService(LocaleManager::class.java) ?: return base
        if (!lm.applicationLocales.isEmpty) return base
        val tag = resolvedSystemLanguage(base).tag ?: return base
        val config = android.content.res.Configuration(base.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(tag)))
        return base.createConfigurationContext(config)
    }
}
