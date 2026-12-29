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

    /** Nombre minimal de caractères répétés retirés au début d'une partie locale. */
    const val LOCAL_DEDUP_MIN_CHARS = 16

    /** Fenêtre de comparaison avec la fin du texte déjà écrit pour la déduplication locale. */
    const val LOCAL_DEDUP_WINDOW = 4000

    /** Nombre maximal de passes locales pour un document long. */
    const val MAX_PASSES = 24

    /** Nombre maximal de parties en ligne pour un document long. */
    const val MAX_ONLINE_PASSES = 24

    /** Plafond de pages demandées pour un document (affiché dans la rédaction). */
    const val MAX_REQUEST_PAGES = 30

    /** Tokens totaux visés au maximum pour un document long. */
    const val MAX_TARGET_TOKENS = MAX_REQUEST_PAGES * TOKENS_PER_PAGE

    /** Limite minimale réessayée quand le fournisseur refuse une limite de tokens. */
    const val MIN_RETRY_TOKENS = 1024

    /** Taille maximale d'un petit modèle local (Qwen2.5 0.5B : environ 398 Mo). */
    const val SMALL_MODEL_MAX_BYTES = 700_000_000L

    /** Nombre maximal de paramètres d'un petit modèle local. */
    const val SMALL_MODEL_MAX_PARAMS = 1_000_000_000L

    private val PARAM_COUNT = Regex(
        """(?<![0-9.])(\d+(?:[.,]\d+)?)\s*([bm])(?![a-z0-9])"""
    )

    /** Nombre de pages au-delà duquel un petit modèle local n'est plus fiable. */
    const val SMALL_MODEL_WARN_PAGES = 5

    /** Longueur maximale demandée à un petit modèle local (environ 2 pages). */
    const val SMALL_MODEL_MAX_PAGES = 2
    const val SMALL_MODEL_MAX_TOKENS = SMALL_MODEL_MAX_PAGES * TOKENS_PER_PAGE

    private val PAGES_RANGE = Regex(
        """(\d{1,3})\s*(?:à|a|-|–|—|to|et|and|ila|ve)\s*(\d{1,3})\s*(?:pages?|sayfa(?:lar)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val PAGES_SINGLE = Regex(
        """(\d{1,3})\s*(?:pages?|sayfa(?:lar)?)\b""",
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

    /** Nombre de mots visé (demande explicite ou pages × mots par page), plafonné au maximum. */
    fun targetWords(prompt: String): Int? {
        val pages = requestedPages(prompt)
            ?.coerceAtMost(MAX_REQUEST_PAGES)
            ?.let { it * WORDS_PER_PAGE }
        val words = requestedWords(prompt)
        return listOfNotNull(pages, words).maxOrNull()?.coerceAtMost(MAX_REQUEST_PAGES * WORDS_PER_PAGE)
    }

    /** Vrai si la demande dépasse le plafond de pages affiché. */
    fun exceedsPageLimit(prompt: String): Boolean =
        (requestedPages(prompt) ?: 0) > MAX_REQUEST_PAGES

    /** Vrai si la demande atteint la longueur maximale du document (plafond de pages). */
    fun atMaxPageLimit(prompt: String): Boolean =
        (requestedPages(prompt) ?: 0) >= MAX_REQUEST_PAGES ||
            (targetWords(prompt) ?: 0) >= MAX_REQUEST_PAGES * WORDS_PER_PAGE

    /** Vrai si la demande porte sur un document long (plusieurs pages ou beaucoup de mots). */
    fun wantsLongText(prompt: String): Boolean =
        (requestedPages(prompt) ?: 0) >= 2 || (requestedWords(prompt) ?: 0) >= 500

    /** Limite totale de tokens adaptée à la longueur demandée (plafonnée à MAX_REQUEST_PAGES). */
    fun targetTokens(prompt: String): Int {
        val byPages = requestedPages(prompt)
            ?.coerceAtMost(MAX_REQUEST_PAGES)
            ?.let { it * TOKENS_PER_PAGE }
        val byWords = requestedWords(prompt)?.let { (it * TOKENS_PER_WORD).toInt() + 200 }
        val explicit = listOfNotNull(byPages, byWords).maxOrNull()
        return (explicit ?: DEFAULT_TOKENS).coerceIn(512, MAX_TARGET_TOKENS)
    }

    /** Tokens demandés pour une partie en ligne (limite par requête). */
    fun onlinePassTokens(targetTokens: Int): Int = targetTokens.coerceAtMost(MAX_TOKENS)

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
        return (needed + 3).coerceIn(1, MAX_PASSES)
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
        return (needed * 2 + 2).coerceIn(1, MAX_ONLINE_PASSES)
    }

    /**
     * Extrait le nombre de paramètres depuis un texte comme « qwen2.5-0.5b »,
     * « 500M » ou « 1.5B ». Retourne 0 si aucune taille n'est trouvée.
     */
    fun parameterCountFromText(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val match = PARAM_COUNT.find(text.lowercase(java.util.Locale.ROOT)) ?: return 0L
        val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
        val unit = if (match.groupValues[2] == "b") 1_000_000_000.0 else 1_000_000.0
        if (value <= 0.0) return 0L
        return (value * unit).toLong()
    }

    /**
     * Vrai si le modèle local est considéré trop petit pour de longs rapports.
     * Le nombre de paramètres connu est prioritaire, puis l'identifiant et le nom,
     * puis la taille du fichier en dernier recours.
     */
    fun isSmallLocalModel(
        modelId: String?,
        modelName: String?,
        sizeBytes: Long,
        parameterCount: Long = 0L
    ): Boolean {
        if (parameterCount > 0L) return parameterCount <= SMALL_MODEL_MAX_PARAMS
        val fromId = parameterCountFromText(modelId)
        if (fromId > 0L) return fromId <= SMALL_MODEL_MAX_PARAMS
        val fromName = parameterCountFromText(modelName)
        if (fromName > 0L) return fromName <= SMALL_MODEL_MAX_PARAMS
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
        val previous = written.trimEnd().takeLast(LOCAL_DEDUP_WINDOW)
        if (previous.isNotEmpty() && text.isNotEmpty()) {
            val max = minOf(previous.length, text.length, LOCAL_DEDUP_WINDOW)
            var overlap = 0
            for (len in max downTo LOCAL_DEDUP_MIN_CHARS) {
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

    /** Titre de section reconnu dans une ligne (Markdown, gras, numérotation romaine ou chiffrée). */
    private fun titleFromLine(raw: String): String? {
        val line = raw.trim()
        if (line.isEmpty()) return null
        val extracted = when {
            line.startsWith("#") -> line.replaceFirst(Regex("^#+\\s*"), "")
            line.startsWith("**") && line.endsWith("**") && line.length > 4 -> line.trim('*')
            line.startsWith("__") && line.endsWith("__") && line.length > 4 -> line.trim('_')
            Regex("^(?:\\d{1,2}[.)]|[IVXLC]+[.)])\\s+.+").matches(line) ->
                line.replaceFirst(Regex("^(?:\\d{1,2}[.)]|[IVXLC]+[.)])\\s+"), "")
            Regex("^(?i)(?:chapitre|section|partie|chapter|part)\\s+\\d+\\s*[:.\\-–—]\\s+.+").matches(line) -> line
            else -> return null
        }.trim().trim('*', '_', ':', ' ').trim()
            .replaceFirst(
                Regex("^(?i)(?:chapitre|section|partie|chapter|part)\\s+\\d+\\s*[:.\\-–—]\\s*"),
                ""
            ).trim().trim('*', '_', ':', ' ').trim()
        if (extracted.length !in 2..100) return null
        if (extracted.split(Regex("\\s+")).size > 14) return null
        return extracted
    }

    /** Liste des titres de sections déjà écrits, dans l'ordre d'apparition. */
    fun extractSectionTitles(text: String): List<String> {
        val titles = LinkedHashSet<String>()
        for (line in text.lines()) {
            val title = titleFromLine(line) ?: continue
            if (titles.none { normalizeTitle(it) == normalizeTitle(title) }) titles.add(title)
        }
        return titles.toList().takeLast(24)
    }

    private val titleStopWords = setOf(
        "le", "la", "les", "l", "un", "une", "des", "de", "du", "d", "et", "ou",
        "en", "au", "aux", "pour", "dans", "sur", "par", "avec", "sans", "ce", "cette",
        "son", "sa", "ses", "leur", "leurs", "the", "of", "and", "a", "an", "to", "for", "in"
    )

    private fun normalizeTitle(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun titleWords(text: String): Set<String> =
        normalizeTitle(text).split(' ').filter { it.length >= 3 && it !in titleStopWords }.toSet()

    /** Vrai si deux mots de titre sont identiques ou de même racine (éolien/éolienne). */
    private fun titleWordMatches(a: String, b: String): Boolean {
        if (a == b) return true
        val short = if (a.length <= b.length) a else b
        val long = if (a.length <= b.length) b else a
        return short.length >= 5 && long.startsWith(short)
    }

    private fun sameTitle(a: String, b: String): Boolean {
        val na = normalizeTitle(a)
        val nb = normalizeTitle(b)
        if (na == nb) return true
        val wa = titleWords(a)
        val wb = titleWords(b)
        if (wa.isEmpty() || wb.isEmpty()) return false
        val common = wa.count { word -> wb.any { titleWordMatches(word, it) } }
        val minSize = minOf(wa.size, wb.size)
        val maxSize = maxOf(wa.size, wb.size)
        if (common >= minSize) return common * 2 >= maxSize
        return minSize >= 3 && common >= minSize - 1 && common * 2 >= maxSize
    }

    /**
     * Nettoie une partie en ligne : retire les consignes recopiées, les titres
     * déjà écrits au début et les paragraphes déjà présents mot pour mot.
     */
    fun cleanOnlinePiece(
        piece: String,
        written: String,
        styleInstruction: String = "",
        userPrompt: String = ""
    ): String {
        val lines = cleanLocalPiece(piece, written, styleInstruction, userPrompt).lines()
        val existingTitles = extractSectionTitles(written).toMutableList()
        val keptLines = mutableListOf<String>()
        var skippingDuplicateSection = false
        for (line in lines) {
            val title = titleFromLine(line)
            if (title != null) {
                val exactDuplicate = existingTitles.any {
                    normalizeTitle(it) == normalizeTitle(title)
                }
                if (exactDuplicate) {
                    // Section identique déjà écrite : retirer le titre et son contenu jusqu'au titre suivant.
                    skippingDuplicateSection = true
                    continue
                }
                if (existingTitles.any { sameTitle(it, title) }) {
                    // Titre voisin : retirer seulement le titre, garder le nouveau contenu.
                    skippingDuplicateSection = false
                    continue
                }
                existingTitles.add(title)
                skippingDuplicateSection = false
                keptLines.add(line)
                continue
            }
            if (!skippingDuplicateSection) keptLines.add(line)
        }
        var text = keptLines.joinToString("\n").trim()
        val existingParagraphs = written.split(Regex("\\n\\s*\\n"))
            .map { normalSpace(it) }
            .filter { it.length >= 40 }
            .toSet()
        if (existingParagraphs.isNotEmpty()) {
            text = text.split(Regex("\\n\\s*\\n"))
                .filterNot { p -> normalSpace(p).let { it.length >= 40 && it in existingParagraphs } }
                .joinToString("\n\n")
                .trim()
        }
        return text
    }

    private fun normalSpace(text: String): String =
        text.lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ").trim()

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

    /** Vrai s'il faut demander confirmation avant d'enregistrer un document en ligne incomplet. */
    fun requiresSaveConfirmation(onlineUsed: Boolean, completeness: DraftCompleteness): Boolean =
        onlineUsed && completeness.incomplete

    /** Vrai si une partie en ligne a échoué après un début de texte et peut être réessayée. */
    fun canRetryOnlinePart(
        onlineUsed: Boolean,
        stoppedEarly: Boolean,
        content: String,
        failedAtPart: Int?
    ): Boolean = onlineUsed && stoppedEarly && content.isNotBlank() && failedAtPart != null

    /** Demande de continuation pour la passe suivante du modèle local. */
    fun continuationPrompt(
        styleInstruction: String,
        userPrompt: String,
        written: String,
        targetWords: Int?,
        part: Int = 0,
        totalParts: Int = 0
    ): String {
        val tail = written.takeLast(1200)
        val opening = written.trim().take(700)
        val titles = extractSectionTitles(written)
        val goal = targetWords?.takeIf { it > 0 }
            ?.let { " Objectif total : environ $it mots." }
            .orEmpty()
        val partText = if (part > 0 && totalParts > 0) "Partie $part sur $totalParts.\n" else ""
        val titlesBlock = if (titles.isEmpty()) "" else
            "Sections déjà écrites (ne recrée pas ces titres, ne répète pas ces thèmes) : " +
                titles.joinToString(" ; ") + ".\n"
        val openingBlock = if (opening.isNotEmpty()) "Début du document (pour garder le fil) :\n$opening\n\n" else ""
        return "$styleInstruction\n\n" +
            partText +
            "Continue exactement le document demandé : ${userPrompt.take(600)}.$goal\n" +
            titlesBlock +
            "Ne recopie jamais ces consignes. Ne répète pas le début, ne recrée pas un titre déjà écrit, " +
            "ne rouvre pas un thème déjà traité, ne mets pas de titre, de numérotation ni de commentaire. " +
            "N'invente aucun chiffre, date, nom ni statistique précise. " +
            "Enchaîne directement après la dernière phrase du texte déjà écrit avec la partie suivante, " +
            "sans phrase d'introduction ni de conclusion.\n\n" +
            openingBlock +
            "Fin du texte déjà écrit :\n$tail\n\nSuite :"
    }
}
