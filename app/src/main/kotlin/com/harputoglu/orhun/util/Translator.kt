package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine

/**
 * Traduction hors ligne avec le modèle local installé.
 * Langues : français, anglais, latin classique, principales langues internationales
 * et TOUTES les langues turciques de la liste (turc, azéri, turkmène, ouzbek, kazakh,
 * kirghize, ouïghour, tatar, bachkir, tchouvache, yakoute, gagaouze, karakalpak,
 * koumyk, nogaï, tatar de Crimée, karatchaï-balkar, altaï, khakas, touva, chor,
 * dolgan, turc khorassani, afshar, qashqai, salar, yugur occidental, khalaj, arghu).
 * La consigne est pure et testée.
 */
object Translator {
    val LANGUAGES: Map<String, String> = linkedMapOf(
        "fr" to "Français",
        "en" to "Anglais",
        "la" to "Latin",
        // Langues turciques
        "tr" to "Turc",
        "az" to "Azéri",
        "tk" to "Turkmène",
        "uz" to "Ouzbek",
        "kk" to "Kazakh",
        "ky" to "Kirghize",
        "ug" to "Ouïghour",
        "tt" to "Tatar",
        "ba" to "Bachkir",
        "cv" to "Tchouvache",
        "sah" to "Yakoute (sakha)",
        "gag" to "Gagaouze",
        "kaa" to "Karakalpak",
        "kum" to "Koumyk",
        "nog" to "Nogaï",
        "crh" to "Tatar de Crimée",
        "krc" to "Karatchaï-Balkar",
        "alt" to "Altaï",
        "kjh" to "Khakas",
        "tyv" to "Touva",
        "cjs" to "Chor",
        "dlg" to "Dolgan",
        "kmz" to "Turc khorassani",
        "afsh" to "Afshar",
        "qxq" to "Qashqai",
        "slr" to "Salar",
        "ybe" to "Yugur occidental",
        "klj" to "Khalaj",
        "argh" to "Arghu",
        // Langues internationales
        "es" to "Espagnol",
        "de" to "Allemand",
        "it" to "Italien",
        "pt" to "Portugais",
        "ru" to "Russe",
        "ar" to "Arabe",
        "zh" to "Chinois",
        "ja" to "Japonais",
        "ko" to "Coréen",
        "hi" to "Hindi"
    )

    /** Nombre de langues turciques proposées (hors latin et langues internationales). */
    val TURKIC_CODES: List<String> = listOf(
        "tr", "az", "tk", "uz", "kk", "ky", "ug", "tt", "ba", "cv", "sah", "gag", "kaa",
        "kum", "nog", "crh", "krc", "alt", "kjh", "tyv", "cjs", "dlg", "kmz", "afsh",
        "qxq", "slr", "ybe", "klj", "argh"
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
