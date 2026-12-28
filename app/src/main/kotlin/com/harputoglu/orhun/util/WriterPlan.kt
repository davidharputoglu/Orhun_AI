package com.harputoglu.orhun.util

/**
 * Plan de rédaction IA : estime la longueur demandée (pages ou mots) et découpe
 * les longs documents en plusieurs passes pour le modèle local. Fonctions pures.
 */
object WriterPlan {
    /** État final d'une rédaction : arrêt en ligne avant la fin et longueur obtenue. */
    data class DraftCompleteness(
        val stoppedEarly: Boolean,
        val words: Int,
        val requestedWords: Int?
    ) {
        val shorterThanRequested: Boolean
            get() = requestedWords != null && words < requestedWords
        val incomplete: Boolean
            get() = stoppedEarly || shorterThanRequested
    }
    /** Limite de tokens de sortie pour une rédaction longue (5 à 9 pages et plus). */
    const val MAX_TOKENS = 8192

    /** Limite par défaut quand la demande ne précise pas de longueur. */
    const val DEFAULT_TOKENS = 4096

    /** Tokens estimés pour une page A4 de texte français. */
    const val TOKENS_PER_PAGE = 800

    /** Mots estimés pour une page A4 de texte français. */
    const val WORDS_PER_PAGE = 450

    /** Tokens estimés par mot (français, avec marge). */
    const val TOKENS_PER_WORD = 1.7f

    /** Place laissée au contexte et à la consigne dans le modèle local. */
    const val CONTEXT_RESERVE_TOKENS = 1280

    /** Caractères estimés par token, pour suivre la progression. */
    const val CHARS_PER_TOKEN = 3.5f

    /** Nombre maximal de passes locales pour un document long. */
    const val MAX_PASSES = 8

    /** Nombre maximal de parties en ligne pour un document long. */
    const val MAX_ONLINE_PASSES = 12

    /** Limite minimale réessayée quand le fournisseur refuse une limite de tokens. */
    const val MIN_RETRY_TOKENS = 1024

    /** Taille maximale d'un petit modèle local (Qwen2.5 0.5B : environ 398 Mo). */
    const val SMALL_MODEL_MAX_BYTES = 700_000_000L

    /** Nombre de pages au-delà duquel un petit modèle local n'est plus fiable. */
    const val SMALL_MODEL_WARN_PAGES = 5

    /** Longueur maximale demandée à un petit modèle local (environ 2 pages). */
    const val SMALL_MODEL_MAX_PAGES = 2
    const val SMALL_MODEL_MAX_TOKENS = SMALL_MODEL_MAX_PAGES * TOKENS_PER_PAGE

    private val PAGES_RANGE = Regex(
        """(\d{1,2})\s*(?:à|a|-|–|—|to|et|and|ila|ve)\s*(\d{1,2})\s*(?:pages?|sayfa(?:lar)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val PAGES_SINGLE = Regex(
        """(\d{1,2})\s*(?:pages?|sayfa(?:lar)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val WORDS_RANGE = Regex(
        """(\d{2,5})\s*(?:à|a|-|–|—|to|et|and|ila|ve)\s*(\d{2,5})\s*(?:mots?|words?|kelime(?:ler)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val WORDS_SINGLE = Regex(
        """(\d{2,5})\s*(?:mots?|words?|kelime(?:ler)?)\b""",
        RegexOption.IGNORE_CASE
    )

    /** Nombre de pages demandé (« 9 pages », « 5 à 9 pages »), ou null. */
    fun requestedPages(prompt: String): Int? {
        val range = PAGES_RANGE.find(prompt)?.let { match ->
            maxOf(
                match.groupValues[1].toIntOrNull() ?: 0,
                match.groupValues[2].toIntOrNull() ?: 0
            )
        }
        val single = PAGES_SINGLE.findAll(prompt)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .maxOrNull()
        return listOfNotNull(range, single).filter { it > 0 }.maxOrNull()
    }

    /** Nombre de mots demandé (« 1500 mots », « 1000 à 1500 mots »), ou null. */
    fun requestedWords(prompt: String): Int? {
        val range = WORDS_RANGE.find(prompt)?.let { match ->
            maxOf(
                match.groupValues[1].toIntOrNull() ?: 0,
                match.groupValues[2].toIntOrNull() ?: 0
            )
        }
        val single = WORDS_SINGLE.findAll(prompt)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .maxOrNull()
        return listOfNotNull(range, single).filter { it > 0 }.maxOrNull()
    }

    /** Nombre de mots visé (demande explicite ou pages × mots par page). */
    fun targetWords(prompt: String): Int? {
        val pages = requestedPages(prompt)?.let { it * WORDS_PER_PAGE }
        val words = requestedWords(prompt)
        return listOfNotNull(pages, words).maxOrNull()
    }

    /** Vrai si la demande porte sur un document long (plusieurs pages ou beaucoup de mots). */
    fun wantsLongText(prompt: String): Boolean =
        (requestedPages(prompt) ?: 0) >= 2 || (requestedWords(prompt) ?: 0) >= 500

    /** Limite de tokens de sortie adaptée à la longueur demandée. */
    fun targetTokens(prompt: String): Int {
        val byPages = requestedPages(prompt)?.let { it * TOKENS_PER_PAGE }
        val byWords = requestedWords(prompt)?.let { (it * TOKENS_PER_WORD).toInt() + 200 }
        val explicit = listOfNotNull(byPages, byWords).maxOrNull()
        return (explicit ?: DEFAULT_TOKENS).coerceIn(512, MAX_TOKENS)
    }

    /** Nombre de caractères attendu pour suivre la progression. */
    fun targetChars(tokens: Int): Int = (tokens * CHARS_PER_TOKEN).toInt().coerceAtLeast(1)

    /** Tokens de sortie par passe pour un modèle local de contexte [nCtx]. */
    fun localMaxTokens(nCtx: Int): Int =
        (nCtx - CONTEXT_RESERVE_TOKENS).coerceIn(512, MAX_TOKENS)

    /** Délai maximal d'une passe locale, adapté au nombre de tokens demandés. */
    fun localPassTimeoutMs(passTokens: Int): Long =
        (180_000L + passTokens * 180L).coerceIn(180_000L, 900_000L)

    /** Délai de lecture réseau pour une rédaction en ligne (réponse non diffusée en direct). */
    fun onlineReadTimeoutMs(targetTokens: Int): Int =
        (120_000L + targetTokens * 90L).coerceIn(120_000L, 900_000L).toInt()

    /** Nombre de passes locales, avec une marge si le modèle s'arrête tôt. */
    fun maxPasses(targetTokens: Int, passTokens: Int): Int {
        val needed = (targetTokens + passTokens - 1) / passTokens
        return (needed + 2).coerceIn(1, MAX_PASSES)
    }

    /** Limite plus basse à réessayer après un refus HTTP 400 (null si déjà au minimum). */
    fun retryTokens(current: Int): Int? {
        if (current <= MIN_RETRY_TOKENS) return null
        return when {
            current > DEFAULT_TOKENS -> DEFAULT_TOKENS
            current > 2048 -> 2048
            else -> MIN_RETRY_TOKENS
        }
    }

    /** Nombre de parties en ligne pour atteindre la longueur demandée. */
    fun onlineMaxPasses(targetTokens: Int, passTokens: Int): Int {
        val perPass = passTokens.coerceAtLeast(256)
        val needed = (targetTokens + perPass - 1) / perPass
        return (needed + 3).coerceIn(1, MAX_ONLINE_PASSES)
    }

    /** Vrai si le modèle local est considéré trop petit pour de longs rapports. */
    fun isSmallLocalModel(modelId: String?, modelName: String?, sizeBytes: Long): Boolean {
        val text = listOfNotNull(modelId, modelName).joinToString(" ").lowercase(java.util.Locale.ROOT)
        if (Regex("(^|[^0-9])0[.,]?5\\s*b([^a-z]|$)").containsMatchIn(text)) return true
        return sizeBytes in 1..SMALL_MODEL_MAX_BYTES
    }

    /** Vrai pour un rapport très long (5 pages ou plus, ou environ 2250 mots et plus). */
    fun exceedsSmallModelLimit(prompt: String): Boolean {
        val pages = requestedPages(prompt) ?: 0
        val words = requestedWords(prompt) ?: 0
        return pages >= SMALL_MODEL_WARN_PAGES || words >= 2250
    }

    /** Nombre de pages demandé, ou estimation d'après le nombre de mots. */
    fun requestedPageCount(prompt: String): Int {
        requestedPages(prompt)?.let { return it }
        val words = targetWords(prompt) ?: return 0
        return (words + WORDS_PER_PAGE - 1) / WORDS_PER_PAGE
    }

    /** Valeur de tokens locale limitée pour un petit modèle. */
    fun smallModelTargetTokens(prompt: String): Int =
        minOf(targetTokens(prompt), SMALL_MODEL_MAX_TOKENS)

    /**
     * Nettoie un morceau produit par le modèle local : retire les consignes recopiées,
     * les étiquettes « Suite : » et les formules parasites, et enlève un début déjà écrit.
     */
    fun cleanLocalPiece(
        piece: String,
        written: String = "",
        styleInstruction: String = "",
        userPrompt: String = ""
    ): String {
        if (piece.isBlank()) return ""
        var text = piece.replace("\r\n", "\n").trim()
        val suiteMarker = Regex(
            "(?im)^\\s*(?:suite|continuation|réponse|reponse|voici\\s+la\\s+suite)\\s*:\\s*$"
        )
        suiteMarker.findAll(text).lastOrNull()?.let { match ->
            text = text.substring(match.range.last + 1).trim()
        }
        val hints = listOf(
            "continue exactement le document demandé",
            "ne répète pas le début",
            "ne repete pas le debut",
            "écris uniquement la suite",
            "ecris uniquement la suite",
            "fin du texte déjà écrit",
            "fin du texte deja ecrit",
            "objectif total :",
            "réponds uniquement par le document",
            "ne recopie jamais ces consignes",
            "n'invente aucun chiffre"
        )
        val styleTrim = styleInstruction.trim().lowercase(java.util.Locale.ROOT)
        val promptTrim = userPrompt.trim().lowercase(java.util.Locale.ROOT)
        text = text.lines().filterNot { raw ->
            val clean = raw.trim()
            if (clean.isEmpty()) return@filterNot false
            val low = clean.lowercase(java.util.Locale.ROOT)
            hints.any { low.contains(it) } ||
                (styleTrim.isNotEmpty() && low == styleTrim) ||
                (promptTrim.isNotEmpty() && low == promptTrim)
        }.joinToString("\n").trim()
        val prefixMeta = Regex(
            "(?i)^(bien\\s+sûr|bien\\s+sur|avec\\s+plaisir|voici\\s+(?:la\\s+)?suite(?:\\s+du\\s+(?:document|texte))?|voici\\s+le\\s+(?:texte|document)\\s+demandé|suite|continuation|réponse|reponse)\\b\\s*[!:.\\-—]*\\s*"
        )
        val trailingMeta = Regex(
            "(?is)\\b(j['’]espère que cela (?:vous )?aidera|n['’]hésitez pas à (?:me demander|demander)).*$"
        )
        repeat(3) {
            val next = prefixMeta.replace(text, "").trim()
            if (next == text) return@repeat
            text = next
        }
        text = trailingMeta.replace(text, "").trim()
        val previous = written.trimEnd().takeLast(1200)
        if (previous.isNotEmpty() && text.isNotEmpty()) {
            val max = minOf(previous.length, text.length, 1200)
            var overlap = 0
            for (len in max downTo 30) {
                if (previous.endsWith(text.take(len))) {
                    overlap = len
                    break
                }
            }
            if (overlap > 0) {
                text = text.drop(overlap).trimStart(' ', '\n', ':', '-', '—')
            }
        }
        return text.replace(Regex("\\n{3,}"), "\n\n").trim()
    }

    /** Nombre de mots simples d'un texte (séparés par des espaces). */
    fun wordCount(text: String): Int {
        val clean = text.trim()
        if (clean.isEmpty()) return 0
        return clean.split(Regex("\\s+")).count { it.isNotEmpty() }
    }

    /**
     * Compare le document obtenu à la longueur demandée et signale un arrêt
     * de la rédaction en ligne avant la fin.
     */
    fun completeness(
        content: String,
        prompt: String,
        onlineStoppedEarly: Boolean
    ): DraftCompleteness = DraftCompleteness(
        stoppedEarly = onlineStoppedEarly,
        words = wordCount(content),
        requestedWords = targetWords(prompt)
    )

    /** Demande de continuation pour la passe suivante du modèle local. */
    fun continuationPrompt(
        styleInstruction: String,
        userPrompt: String,
        written: String,
        targetWords: Int?
    ): String {
        val tail = written.takeLast(1200)
        val goal = targetWords?.takeIf { it > 0 }
            ?.let { " Objectif total : environ $it mots." }
            .orEmpty()
        return "$styleInstruction\n\n" +
            "Continue exactement le document demandé : ${userPrompt.take(600)}.$goal\n" +
            "Ne recopie jamais ces consignes. Ne répète pas le début, ne mets pas de titre, " +
            "de numérotation ni de commentaire. N'invente aucun chiffre, date, nom ni statistique précise. " +
            "Écris uniquement la suite du texte, sans phrase d'introduction ni de conclusion.\n\n" +
            "Fin du texte déjà écrit :\n$tail\n\nSuite :"
    }
}
