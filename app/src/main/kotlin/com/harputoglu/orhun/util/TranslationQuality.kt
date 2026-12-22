package com.harputoglu.orhun.util

import android.content.Context
import android.content.SharedPreferences

/**
 * Réglage de qualité de la traduction : Rapide, Équilibrée ou Précise.
 *
 * Effet réel :
 * - Rapide : réponse plus courte et plus rapide (moins de tokens pour le modèle local,
 *   texte en ligne limité à 500 caractères, température plus basse).
 * - Équilibrée : comportement par défaut (384 tokens, jusqu'à 1000 caractères en ligne).
 * - Précise : le modèle local a plus de tokens et une consigne de relecture ; en ligne,
 *   le texte long est découpé en phrases (requêtes MyMemory de 900 caractères maximum)
 *   puis recollé, au lieu d'être tronqué.
 *
 * Le réglage est local et propre à l'appareil (aucune donnée envoyée).
 */
object TranslationQuality {
    const val FAST = "fast"
    const val BALANCED = "balanced"
    const val PRECISE = "precise"

    val OPTIONS: List<String> = listOf(FAST, BALANCED, PRECISE)

    const val ONLINE_CHUNK_LIMIT = 900
    private const val PREFS_NAME = "orhun_translate_finish"
    private const val KEY_QUALITY = "translate_quality"

    fun normalize(value: String?): String {
        return when (value?.trim()?.lowercase()) {
            FAST -> FAST
            PRECISE -> PRECISE
            else -> BALANCED
        }
    }

    fun maxTokens(quality: String?): Int = when (normalize(quality)) {
        FAST -> 192
        PRECISE -> 640
        else -> 384
    }

    fun temperature(quality: String?): Float = when (normalize(quality)) {
        FAST -> 0.1f
        PRECISE -> 0.15f
        else -> 0.2f
    }

    /** Consigne ajoutée au prompt du modèle local. Vide pour le mode équilibré. */
    fun promptClause(quality: String?): String = when (normalize(quality)) {
        FAST -> " Sois bref et direct, garde le sens essentiel."
        PRECISE -> " Relis ta traduction pour vérifier le sens, la grammaire et les accents avant de répondre."
        else -> ""
    }

    /** Taille maximale d'un texte envoyé sur Internet en un seul appel. */
    fun onlineCharLimit(quality: String?): Int = when (normalize(quality)) {
        FAST -> 500
        PRECISE -> ONLINE_CHUNK_LIMIT
        else -> 1000
    }

    /**
     * Découpe un texte long en morceaux pour le mode Précise : coupe de préférence
     * après une ponctuation de fin de phrase ou un saut de ligne, sans dépasser
     * [maxChars]. Fonction pure, testée par TranslatorTest.
     */
    fun splitForOnline(text: String, quality: String?, maxChars: Int = ONLINE_CHUNK_LIMIT): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val limit = maxChars.coerceAtLeast(1)
        if (normalize(quality) != PRECISE) {
            return listOf(clean.take(onlineCharLimit(quality)))
        }
        if (clean.length <= limit) return listOf(clean)
        val chunks = ArrayList<String>()
        var start = 0
        while (start < clean.length) {
            val end = (start + limit).coerceAtMost(clean.length)
            if (end == clean.length) {
                chunks.add(clean.substring(start).trim())
                break
            }
            var cut = end
            val window = clean.substring(start, end)
            val boundary = maxOf(
                window.lastIndexOf('\n'),
                window.lastIndexOf(". "),
                window.lastIndexOf("! "),
                window.lastIndexOf("? "),
                window.lastIndexOf("; ")
            )
            if (boundary > limit / 3) {
                cut = start + boundary + 1
            } else {
                val space = window.lastIndexOf(' ')
                if (space > limit / 2) cut = start + space + 1
            }
            val piece = clean.substring(start, cut).trim()
            if (piece.isNotEmpty()) chunks.add(piece)
            start = cut
            while (start < clean.length && clean[start].isWhitespace()) start++
        }
        return chunks
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(context: Context): String = normalize(prefs(context).getString(KEY_QUALITY, BALANCED))

    fun set(context: Context, quality: String): Boolean {
        val value = normalize(quality)
        return runCatching {
            prefs(context).edit().putString(KEY_QUALITY, value).apply()
            true
        }.getOrDefault(false)
    }
}
