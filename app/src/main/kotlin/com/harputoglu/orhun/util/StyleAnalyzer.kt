package com.harputoglu.orhun.util

import java.util.Locale
import kotlin.math.max

/**
 * Analyse du style d'écriture de l'utilisateur (à partir de ses textes, avec consentement).
 * Code pur : aucune donnée ne quitte l'appareil.
 */
data class StyleProfile(
    val sampleCount: Int = 0,
    val totalWords: Int = 0,
    val avgWordsPerSentence: Double = 0.0,
    val avgWordLength: Double = 0.0,
    val exclamations: Int = 0,
    val questions: Int = 0,
    val commas: Int = 0,
    val emojis: Int = 0,
    /** 0 = très familier, 1 = très formel, 0.5 = neutre. */
    val formalityScore: Double = 0.5,
    val connectors: List<String> = emptyList(),
    val updatedAt: Long = 0L
) {
    val isEmpty: Boolean get() = sampleCount == 0
}

object StyleAnalyzer {

    private val formalMarkers = listOf(
        "vous", "nous", "afin", "toutefois", "néanmoins", "cependant", "cordiales", "madame", "monsieur",
        "respectueusement", "however", "regards", "sincerely", "sayın", "efendim", "rica ederim", "arz ederim"
    )
    private val informalMarkers = listOf(
        "salut", "coucou", "ouais", "truc", "mec", "chouette", "hello", "hey", "hi", "cool", "ok",
        "merhaba", "selam", "abicim", "kanka", "ya"
    )
    private val connectorList = listOf(
        "mais", "donc", "car", "parce que", "cependant", "toutefois", "néanmoins", "en effet", "de plus",
        "par ailleurs", "pourtant", "ainsi", "enfin", "but", "because", "so", "however", "therefore",
        "moreover", "ama", "çünkü", "ancak", "ayrıca", "fakat", "bu yüzden"
    )

    private val wordRegex = Regex("[\\p{L}\\p{N}]+")
    private val sentenceSplit = Regex("[.!?…]+")

    fun analyze(texts: List<String>): StyleProfile {
        val samples = texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (samples.isEmpty()) return StyleProfile(updatedAt = System.currentTimeMillis())

        var words = 0
        var letters = 0
        var sentences = 0
        var exclamations = 0
        var questions = 0
        var commas = 0
        var emojis = 0
        var formal = 0
        var informal = 0
        val found = LinkedHashSet<String>()
        val joined = samples.joinToString("\n")

        for (text in samples) {
            val tokens = wordRegex.findAll(text).map { it.value }.toList()
            words += tokens.size
            letters += tokens.sumOf { it.length }
            sentences += max(1, sentenceSplit.split(text).count { it.isNotBlank() })
            exclamations += text.count { it == '!' }
            questions += text.count { it == '?' }
            commas += text.count { it == ',' }
            emojis += countEmojis(text)
            val lower = text.lowercase(Locale.ROOT)
            val tokensLower = tokens.map { it.lowercase(Locale.ROOT) }
            for (marker in formalMarkers) {
                formal += countMarker(lower, tokensLower, marker)
            }
            for (marker in informalMarkers) {
                informal += countMarker(lower, tokensLower, marker)
            }
            for (connector in connectorList) {
                if (countMarker(lower, tokensLower, connector) > 0) found.add(connector)
            }
        }

        val markerTotal = formal + informal
        val formality = if (markerTotal == 0) 0.5 else formal.toDouble() / markerTotal.toDouble()
        return StyleProfile(
            sampleCount = samples.size,
            totalWords = words,
            avgWordsPerSentence = round2(words.toDouble() / max(1, sentences).toDouble()),
            avgWordLength = round2(if (words == 0) 0.0 else letters.toDouble() / words.toDouble()),
            exclamations = exclamations,
            questions = questions,
            commas = commas,
            emojis = emojis,
            formalityScore = round2(formality),
            connectors = found.take(10).toList(),
            updatedAt = System.currentTimeMillis()
        )
    }

    /** Fusionne deux profils (par exemple ancien profil + nouveaux textes). */
    fun merge(a: StyleProfile, b: StyleProfile): StyleProfile {
        if (a.isEmpty) return b
        if (b.isEmpty) return a
        val words = a.totalWords + b.totalWords
        val sentencesA = if (a.avgWordsPerSentence > 0) a.totalWords / a.avgWordsPerSentence else 0.0
        val sentencesB = if (b.avgWordsPerSentence > 0) b.totalWords / b.avgWordsPerSentence else 0.0
        val sentences = sentencesA + sentencesB
        val totalMarkersA = 1.0
        val fa = a.formalityScore * a.sampleCount * totalMarkersA
        val fb = b.formalityScore * b.sampleCount * totalMarkersA
        return StyleProfile(
            sampleCount = a.sampleCount + b.sampleCount,
            totalWords = words,
            avgWordsPerSentence = round2(if (sentences > 0) words / sentences else 0.0),
            avgWordLength = round2(
                if (words == 0) 0.0 else (a.avgWordLength * a.totalWords + b.avgWordLength * b.totalWords) / words
            ),
            exclamations = a.exclamations + b.exclamations,
            questions = a.questions + b.questions,
            commas = a.commas + b.commas,
            emojis = a.emojis + b.emojis,
            formalityScore = round2((fa + fb) / max(1, a.sampleCount + b.sampleCount)),
            connectors = (a.connectors + b.connectors).distinct().take(10),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun summary(profile: StyleProfile): String {
        if (profile.isEmpty) return "Aucun texte analysé pour le moment."
        val tone = toneLabel(profile.formalityScore)
        val connectors = if (profile.connectors.isEmpty()) "aucun" else profile.connectors.joinToString(", ")
        return "Profil stylistique : ${profile.sampleCount} texte(s), ${profile.totalWords} mot(s). " +
            "Phrases d'environ ${format(profile.avgWordsPerSentence)} mots, mots d'environ ${format(profile.avgWordLength)} lettres. " +
            "Ton : $tone. Ponctuation : ${profile.exclamations} « ! », ${profile.questions} « ? », " +
            "${profile.commas} virgule(s), ${profile.emojis} emoji(s). Connecteurs : $connectors."
    }

    /** Consigne courte à donner à l'IA pour écrire comme l'utilisateur. */
    fun promptHint(profile: StyleProfile): String {
        if (profile.isEmpty) return ""
        val tone = toneLabel(profile.formalityScore)
        val connectors = if (profile.connectors.isEmpty()) "" else ", avec les connecteurs : ${profile.connectors.joinToString(", ")}"
        return "Écris comme l'utilisateur : phrases d'environ ${format(profile.avgWordsPerSentence)} mots, " +
            "mots d'environ ${format(profile.avgWordLength)} lettres, ton $tone$connectors. " +
            "Garde la même ponctuation et évite un style trop différent."
    }

    fun toJson(profile: StyleProfile): String {
        val connectors = profile.connectors.joinToString(", ") { "\"" + escape(it) + "\"" }
        return "{\"v\":1,\"sampleCount\":${profile.sampleCount},\"totalWords\":${profile.totalWords}," +
            "\"avgWordsPerSentence\":${jsonDouble(profile.avgWordsPerSentence)}," +
            "\"avgWordLength\":${jsonDouble(profile.avgWordLength)}," +
            "\"exclamations\":${profile.exclamations},\"questions\":${profile.questions}," +
            "\"commas\":${profile.commas},\"emojis\":${profile.emojis}," +
            "\"formalityScore\":${jsonDouble(profile.formalityScore)}," +
            "\"updatedAt\":${profile.updatedAt},\"connectors\":[$connectors]}"
    }

    fun fromJson(json: String): StyleProfile? {
        if (!json.contains("\"v\"") || !json.contains("connectors")) return null
        fun int(key: String): Int? = Regex("\"" + key + "\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toIntOrNull()
        fun long(key: String): Long? = Regex("\"" + key + "\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull()
        fun dbl(key: String): Double? = Regex("\"" + key + "\"\\s*:\\s*(-?[0-9.eE+]+)").find(json)?.groupValues?.get(1)?.toDoubleOrNull()
        val sampleCount = int("sampleCount") ?: return null
        val connectorsRaw = Regex("\"connectors\"\\s*:\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL).find(json)?.groupValues?.get(1) ?: ""
        val connectors = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(connectorsRaw).map { unescape(it.groupValues[1]) }.toList()
        return StyleProfile(
            sampleCount = sampleCount,
            totalWords = int("totalWords") ?: 0,
            avgWordsPerSentence = dbl("avgWordsPerSentence") ?: 0.0,
            avgWordLength = dbl("avgWordLength") ?: 0.0,
            exclamations = int("exclamations") ?: 0,
            questions = int("questions") ?: 0,
            commas = int("commas") ?: 0,
            emojis = int("emojis") ?: 0,
            formalityScore = dbl("formalityScore") ?: 0.5,
            connectors = connectors,
            updatedAt = long("updatedAt") ?: 0L
        )
    }

    private fun toneLabel(score: Double): String = when {
        score >= 0.65 -> "formel"
        score <= 0.35 -> "familier"
        else -> "neutre"
    }

    private fun countMarker(lowerText: String, tokens: List<String>, marker: String): Int {
        return if (marker.contains(' ')) {
            if (lowerText.contains(marker)) 1 else 0
        } else {
            tokens.count { it == marker }
        }
    }

    private fun countEmojis(text: String): Int {
        var i = 0
        var count = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp == 0x2764) count++
            i += Character.charCount(cp)
        }
        return count
    }

    private fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0

    private fun format(v: Double): String = String.format(Locale.US, "%.1f", v)

    private fun jsonDouble(v: Double): String =
        if (v.isNaN() || v.isInfinite()) "0.0" else v.toString()

    private fun escape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun unescape(s: String): String = s.replace("\\\"", "\"").replace("\\\\", "\\")
}
