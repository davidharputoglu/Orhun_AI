package com.harputoglu.orhun.util

import java.util.Locale

/** Une lettre ou une coupure de mot pour l'épellation en langue des signes. */
data class SignLetter(val symbol: Char, val isWordGap: Boolean = false)

/**
 * Épellation lettre par lettre (dactylologie) pour les 42 langues.
 * Les écritures non latines sont d'abord translittérées en lettres latines.
 * Les langues des signes n'ont pas de conversion texte automatique :
 * cet outil montre les lettres à épeler, pas une traduction en langue des signes.
 */
object SignLanguageCodec {

    fun dactylology(text: String, languageCode: String): List<SignLetter> {
        val roman = TextRomanizer.stripDiacritics(
            TextRomanizer.toLatin(text, languageCode)
        ).uppercase(Locale.ROOT)
        val out = mutableListOf<SignLetter>()
        for (ch in roman) {
            when {
                ch in 'A'..'Z' || ch in '0'..'9' -> out += SignLetter(ch)
                ch.isWhitespace() -> {
                    if (out.isNotEmpty() && !out.last().isWordGap) out += SignLetter(' ', true)
                }
                // Les autres signes ne s'épellent pas.
            }
        }
        while (out.isNotEmpty() && out.last().isWordGap) out.removeAt(out.lastIndex)
        return out
    }

    /** Version texte de l'épellation : lettres séparées par une espace. */
    fun toText(text: String, languageCode: String): String =
        dactylology(text, languageCode)
            .filter { !it.isWordGap }
            .joinToString(" ") { it.symbol.toString() }
}
