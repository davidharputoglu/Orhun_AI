package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/**
 * Suggestions de réponses rapides pour les notifications (heuristiques locales, FR/EN/TR).
 * Aucun envoi réseau : le texte de la notification reste sur l'appareil.
 */
object SmartReply {

    private fun normalize(text: String): String {
        val lower = text.lowercase(Locale.ROOT).replace('ı', 'i')
        val plain = Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ß', 's')
        return plain.replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    private val questionStarts = listOf(
        "qui ", "quoi ", "comment ", "quand ", "ou ", "pourquoi ", "est ce ", "est-ce ",
        "peux tu ", "peux-tu ", "pourrais tu ", "pourrais-tu ", "combien ", "quel ", "quelle ",
        "what ", "how ", "when ", "where ", "who ", "why ", "can you ", "could you ",
        "do you ", "are you ", "will you ",
        "ne ", "nasil ", "nerede ", "ne zaman ", "neden ", "niye ", "kac "
    )

    private val questionTokens = setOf(
        "qui", "quoi", "comment", "quand", "pourquoi", "combien", "quel", "quelle",
        "what", "how", "when", "where", "who", "why",
        "nasil", "nerede", "neden", "niye", "hangi", "kac", "nasilsin", "nasilsiniz", "naber"
    )

    private val questionSuffixes = listOf("misin", "musun", "misiniz", "musunuz", "mi", "mu")

    private val thanks = listOf(
        "merci", "remercie", "thanks", "thank you", "thx", "tesekkur", "sagol", "eyvallah"
    )

    private val appointment = listOf(
        "demain", "aujourd hui", "rendez vous", "rendez-vous", "heure", "reunion",
        "tomorrow", "today", "meeting", "appointment", "schedule",
        "yarin", "bugun", "randevu", "toplanti", "saat"
    )

    private val greetings = listOf(
        "salut", "bonjour", "bonsoir", "coucou", "hello", "hi", "hey", "merhaba", "selam", "gunaydin"
    )

    fun suggestions(text: String, language: String = "fr", max: Int = 3): List<String> {
        val lang = when (language) {
            "en", "tr" -> language
            else -> "fr"
        }
        val raw = text.trim()
        if (raw.isEmpty() || max <= 0) return emptyList()
        val norm = normalize(raw)

        val candidates: List<String> = when {
            isQuestion(raw, norm) -> when (lang) {
                "en" -> listOf("Yes", "No", "I will reply later")
                "tr" -> listOf("Evet", "Hayır", "Sonra cevap vereceğim")
                else -> listOf("Oui", "Non", "Je te réponds plus tard")
            }

            containsAny(norm, thanks) -> when (lang) {
                "en" -> listOf("You’re welcome", "My pleasure", "Have a nice day")
                "tr" -> listOf("Rica ederim", "Ne demek", "İyi günler")
                else -> listOf("De rien", "Avec plaisir", "Bonne journée")
            }

            containsAny(norm, appointment) -> when (lang) {
                "en" -> listOf("OK", "Works for me", "I confirm")
                "tr" -> listOf("Tamam", "Olur", "Onaylıyorum")
                else -> listOf("D’accord", "Ça marche", "Je confirme")
            }

            containsAny(norm, greetings) -> when (lang) {
                "en" -> listOf("Hello", "How are you?", "See you soon")
                "tr" -> listOf("Merhaba", "Nasılsın?", "Görüşürüz")
                else -> listOf("Bonjour", "Ça va ?", "À bientôt")
            }

            else -> when (lang) {
                "en" -> listOf("OK", "Thanks", "Talk to you later")
                "tr" -> listOf("Tamam", "Teşekkürler", "Sonra görüşürüz")
                else -> listOf("D’accord", "Merci", "À plus tard")
            }
        }
        return candidates.distinct().take(max)
    }

    private fun isQuestion(raw: String, norm: String): Boolean {
        if (raw.contains('?') || raw.contains('¿')) return true
        val padded = " $norm "
        if (questionStarts.any { padded.contains(" $it") }) {
            // « ne » seul est trop large : on l'accepte seulement en début de phrase.
            val starts = questionStarts.any { it != "ne " && norm.startsWith(it.trim()) }
            if (starts || norm.startsWith("ne ")) return true
        }
        val tokens = norm.split(' ').filter { it.isNotEmpty() }
        if (tokens.any { it in questionTokens }) return true
        return tokens.any { t -> questionSuffixes.any { s -> t == s || (t.length > s.length + 2 && t.endsWith(s)) } }
    }

    private fun containsAny(norm: String, needles: List<String>): Boolean {
        if (norm.isEmpty()) return false
        return needles.any { needle ->
            val n = normalize(needle)
            n.isNotEmpty() && (" $norm ").contains(" $n ") || (n.contains(' ') && norm.contains(n))
        }
    }
}
