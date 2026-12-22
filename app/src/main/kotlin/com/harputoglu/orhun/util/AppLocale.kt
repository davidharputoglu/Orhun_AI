package com.harputoglu.orhun.util

import android.content.Context
import android.content.res.Configuration
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import java.util.Locale

/**
 * Applique la langue choisie aux ressources Android pour les langues intégrées
 * (français, anglais, turc). Les langues téléchargées utilisent en plus le pack
 * de textes affiché par [com.harputoglu.orhun.ui.LocalizedApp].
 */
object AppLocale {
    fun wrap(base: Context): Context {
        val code = UserPreferences(base).uiLanguage
        if (!LanguagePacks.isBuiltIn(code)) return base
        val current = base.resources.configuration.locales[0]?.language ?: ""
        if (current == code) return base
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(code))
        return base.createConfigurationContext(config)
    }
}
