package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine

/**
 * Traduction hors ligne avec le modèle local installé.
 * Langues : français, anglais, toutes les langues turciques courantes et principales
 * langues internationales, plus le latin classique. La consigne est pure et testée.
 */
object Translator {
    val LANGUAGES: Map<String, String> = linkedMapOf(
        "fr" to "Français",
        "en" to "Anglais",
        "tr" to "Turc",
        "az" to "Azéri",
        "kk" to "Kazakh",
        "uz" to "Ouzbek",
        "tk" to "Turkmène",
        "ky" to "Kirghize",
        "tt" to "Tatar",
        "ba" to "Bachkir",
        "ug" to "Ouïghour",
        "sah" to "Yakoute",
        "crh" to "Tatar de Crimée",
        "gag" to "Gagaouze",
        "krc" to "Karatchaï-Balkar",
        "kum" to "Koumyk",
        "nog" to "Nogaï",
        "tyv" to "Tuvan",
        "alt" to "Altaï",
        "kaa" to "Karakalpak",
        "es" to "Espagnol",
        "de" to "Allemand",
        "it" to "Italien",
        "pt" to "Portugais",
        "ru" to "Russe",
        "ar" to "Arabe",
        "zh" to "Chinois",
        "ja" to "Japonais",
        "ko" to "Coréen",
        "hi" to "Hindi",
        "la" to "Latin"
    )

    /** Consigne envoyée au modèle. Fonction pure, testée par TranslatorTest. */
    fun buildPrompt(text: String, targetCode: String): String {
        val code = targetCode.trim().lowercase()
        val lang = LANGUAGES[code] ?: targetCode.trim().ifEmpty { "Anglais" }
        val latin = if (code == "la") " (latin classique)" else ""
        return "Traduis le texte suivant en $lang$latin. " +
            "Réponds uniquement avec la traduction, sans commentaire, sans guillemets " +
            "et sans répéter la consigne.\n\nTexte :\n${text.trim()}"
    }

    /** Traduit avec le modèle local. Renvoie "" si aucun modèle n'est installé ou en cas d'échec. */
    suspend fun translate(context: Context, text: String, targetCode: String = "en"): String {
        if (text.isBlank()) return ""
        val model = runCatching { LlmEngine.installedModel(context) }.getOrNull() ?: return ""
        if (!LlmEngine.isInstalled(context, model)) return ""
        return runCatching {
            val result = LlmEngine.generate(
                context = context,
                history = listOf(ChatTurn("user", buildPrompt(text, targetCode))),
                maxTokens = 384,
                temperature = 0.2f
            )
            if (result.isSuccess) result.text.trim() else ""
        }.getOrDefault("")
    }
}
