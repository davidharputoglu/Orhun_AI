package com.harputoglu.orhun.util

import java.util.Locale

/** Conversion commune des codes de langue de l'application vers le format BCP-47. */
object VoiceLanguage {
    private val regions = mapOf(
        "fr" to "FR", "en" to "US", "tr" to "TR", "de" to "DE", "es" to "ES",
        "it" to "IT", "pt" to "PT", "ru" to "RU", "ar" to "SA", "ja" to "JP",
        "ko" to "KR", "hi" to "IN", "nl" to "NL", "pl" to "PL", "uk" to "UA",
        "cs" to "CZ", "sv" to "SE", "fa" to "IR", "ca" to "ES", "zh" to "CN",
        "kk" to "KZ", "ky" to "KG", "uz" to "UZ"
    )

    fun bcp47(language: String): String {
        val code = language.lowercase(Locale.ROOT).trim()
        if (code.isEmpty()) return "fr-FR"
        if (code == "vn") return "vi-VN"
        if (code.contains('-') || code.contains('_')) {
            return Locale.forLanguageTag(code.replace('_', '-')).toLanguageTag()
        }
        val region = regions[code]
        if (region != null) return "$code-$region"
        return Locale.forLanguageTag(code).toLanguageTag().ifBlank { "fr-FR" }
    }
}
