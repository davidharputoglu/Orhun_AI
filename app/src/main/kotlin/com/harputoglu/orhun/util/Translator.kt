package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Résultat détaillé d'une traduction (texte, langue source, voie utilisée). */
data class TranslationResult(
    val text: String = "",
    val sourceCode: String = "auto",
    val targetCode: String = "en",
    val viaOnline: Boolean = false,
    val onlineBlocked: Boolean = false
)

/**
 * Traduction hors ligne avec le modèle local installé, avec repli en ligne
 * optionnel (MyMemory) uniquement si l'utilisateur l'autorise et que le mode
 * internet le permet. Aucune requête en incognito ou hors ligne.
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

    /**
     * Consigne envoyée au modèle. Fonction pure, testée par TranslatorTest.
     * [quality] ajoute une clause courte (Rapide) ou une relecture (Précise) ;
     * le mode équilibré garde exactement la consigne d'origine.
     */
    fun buildPrompt(
        text: String,
        targetCode: String,
        sourceCode: String? = null,
        quality: String? = null
    ): String {
        val code = targetCode.trim().lowercase()
        val lang = LANGUAGES[code] ?: targetCode.trim().ifEmpty { "Anglais" }
        val latin = if (code == "la") " (latin classique)" else ""
        val source = sourceCode?.trim()?.lowercase()
            ?.takeIf { it.isNotEmpty() && it != "auto" && it != code }
        val sourceHint = source?.let { src ->
            val name = LANGUAGES[src] ?: src
            "Le texte source est en $name. "
        }.orEmpty()
        val clause = TranslationQuality.promptClause(quality)
        return "${sourceHint}Traduis le texte suivant en $lang$latin. " +
            "Réponds uniquement avec la traduction, sans commentaire, sans guillemets " +
            "et sans répéter la consigne.$clause\n\nTexte :\n${text.trim()}"
    }

    /** Détecte la langue source ; retourne "auto" si le texte est vide. */
    fun detectSource(text: String): String =
        if (text.isBlank()) "auto" else LanguageDetector.detect(text)

    /** Traduit avec le modèle local. Renvoie "" si aucun modèle n'est installé ou en cas d'échec. */
    suspend fun translate(
        context: Context,
        text: String,
        targetCode: String = "en",
        sourceCode: String? = null,
        allowOnline: Boolean = true,
        quality: String? = null
    ): String = translateDetailed(context, text, targetCode, sourceCode, allowOnline, quality).text

    /**
     * Traduit et renvoie le détail. Ordre : modèle local, puis repli en ligne
     * (si [allowOnline], consentement/mode internet OK et hors incognito).
     */
    suspend fun translateDetailed(
        context: Context,
        text: String,
        targetCode: String = "en",
        sourceCode: String? = null,
        allowOnline: Boolean = true,
        quality: String? = null
    ): TranslationResult {
        if (text.isBlank()) return TranslationResult(targetCode = targetCode)
        val qualityMode = TranslationQuality.normalize(
            quality ?: runCatching { TranslationQuality.get(context) }.getOrDefault(TranslationQuality.BALANCED)
        )
        val target = targetCode.trim().lowercase().ifEmpty { "en" }
        val source = sourceCode?.trim()?.lowercase()
            ?.takeIf { it.isNotEmpty() && it != "auto" && LANGUAGES.containsKey(it) }
            ?: detectSource(text)
        if (source == target) {
            return TranslationResult(text = text.trim(), sourceCode = source, targetCode = target)
        }

        // 1) Modèle local.
        val local = runCatching {
            val model = LlmEngine.installedModel(context) ?: return@runCatching ""
            if (!LlmEngine.isInstalled(context, model)) return@runCatching ""
            val result = LlmEngine.generate(
                context = context,
                history = listOf(ChatTurn("user", buildPrompt(text, target, source, qualityMode))),
                maxTokens = TranslationQuality.maxTokens(qualityMode),
                temperature = TranslationQuality.temperature(qualityMode)
            )
            if (result.isSuccess) result.text.trim() else ""
        }.getOrDefault("")
        if (local.isNotBlank()) {
            return TranslationResult(text = local, sourceCode = source, targetCode = target)
        }

        // 2) Repli en ligne optionnel, seulement avec autorisation explicite.
        if (!allowOnline) {
            return TranslationResult(sourceCode = source, targetCode = target)
        }
        val prefs = runCatching { UserPreferences(context.applicationContext) }.getOrNull()
            ?: return TranslationResult(sourceCode = source, targetCode = target)
        val child = runCatching { IncognitoManager.isChildRestricted(prefs) }.getOrDefault(false)
        val decision = InternetGate.check(prefs.incognito, prefs.internetMode, prefs.internetConsent, child)
        if (decision != InternetDecision.ALLOWED) {
            return TranslationResult(
                sourceCode = source,
                targetCode = target,
                onlineBlocked = true
            )
        }
        val online = runCatching {
            withContext(Dispatchers.IO) { translateOnline(text, source, target, qualityMode) }
        }.getOrDefault("")
        if (online.isNotBlank()) {
            runCatching {
                ActionLogger.log(
                    context.applicationContext,
                    prefs,
                    ActionLogger.TYPE_INTERNET,
                    "Traduction en ligne ${source.uppercase()} → ${target.uppercase()}"
                )
            }
        }
        return TranslationResult(
            text = online,
            sourceCode = source,
            targetCode = target,
            viaOnline = online.isNotBlank()
        )
    }

    /**
     * Repli en ligne via MyMemory (service libre, sans clé). Fonction bloquante :
     * à appeler sur Dispatchers.IO. Renvoie "" si le réseau ou la réponse échoue.
     */
    fun translateOnline(
        text: String,
        sourceCode: String,
        targetCode: String,
        quality: String? = TranslationQuality.BALANCED
    ): String {
        val clean = text.trim()
        if (clean.isEmpty()) return ""
        val src = onlineCode(sourceCode)
        val tgt = onlineCode(targetCode)
        if (src == tgt) return clean
        val chunks = TranslationQuality.splitForOnline(clean, quality)
        if (chunks.isEmpty()) return ""
        val translated = ArrayList<String>(chunks.size)
        for (chunk in chunks) {
            val part = translateChunk(chunk, src, tgt)
            if (part.isBlank()) return ""
            translated.add(part)
        }
        return translated.joinToString(" ")
    }

    /** Un appel MyMemory pour un morceau déjà limité en taille. Bloquant (Dispatchers.IO). */
    private fun translateChunk(chunk: String, src: String, tgt: String): String {
        val url = "https://api.mymemory.translated.net/get?q=" + Http.encode(chunk) +
            "&langpair=" + Http.encode("$src|$tgt")
        val json = Http.get(url, timeoutMs = 15_000) ?: return ""
        return parseMyMemoryResponse(json)
    }

    /** Code de langue simplifié pour MyMemory (certaines variantes ont un code régional). */
    fun onlineCode(code: String): String {
        val c = code.trim().lowercase()
        return when (c) {
            "zh" -> "zh-CN"
            "uk" -> "uk"
            "vn" -> "vi"
            "sah" -> "sah"
            else -> c
        }
    }

    /** Extrait la traduction d'une réponse JSON MyMemory. Fonction pure, testable. */
    fun parseMyMemoryResponse(json: String): String {
        return runCatching {
            val root = JSONObject(json)
            val status = root.optInt("responseStatus", 200)
            if (status != 200) return@runCatching ""
            val data = root.optJSONObject("responseData")
            val raw = data?.optString("translatedText", "").orEmpty()
            decodeEntities(raw).trim()
        }.getOrDefault("")
    }

    /** Décode les entités HTML/numériques courantes renvoyées par MyMemory. */
    fun decodeEntities(raw: String): String {
        var out = raw
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        out = Regex("&#([0-9]+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        return out
    }

    /** Nom lisible d'une langue (ou le code). */
    fun label(code: String): String =
        LANGUAGES[code.trim().lowercase()] ?: code
}
