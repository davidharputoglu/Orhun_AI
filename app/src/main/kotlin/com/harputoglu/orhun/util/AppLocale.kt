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
    fun wrap(base: Context): Context = wrap(base, UserPreferences(base).uiLanguage)

    /** Applique [code] aux ressources des langues intégrées (fr, en, tr). */
    fun wrap(base: Context, code: String): Context {
        if (!LanguagePacks.isBuiltIn(code)) return base
        val current = base.resources.configuration.locales[0]?.language ?: ""
        if (current == code) return base
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(code))
        return base.createConfigurationContext(config)
    }

    /**
     * Lit un texte dans la langue choisie : pack téléchargé s'il existe, sinon
     * ressources Android localisées pour les langues intégrées.
     */
    fun getString(context: Context, code: String, id: Int): String {
        val key = runCatching { context.resources.getResourceEntryName(id) }.getOrNull()
        val packed = key?.let { LanguagePacks.strings(context, code)?.get(it) }
        if (packed != null) return packed
        return wrap(context, code).getString(id)
    }

    /** Comme [getString], avec les paramètres de format du texte (ex. « Note : %1$s »). */
    fun getString(context: Context, code: String, id: Int, vararg formatArgs: Any?): String {
        val key = runCatching { context.resources.getResourceEntryName(id) }.getOrNull()
        val packed = key?.let { LanguagePacks.strings(context, code)?.get(it) }
        if (packed != null) {
            return runCatching { String.format(Locale.getDefault(), packed, *formatArgs) }
                .getOrElse { packed }
        }
        return wrap(context, code).getString(id, *formatArgs)
    }
}
