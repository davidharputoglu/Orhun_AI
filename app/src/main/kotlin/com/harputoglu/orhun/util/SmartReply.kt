package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/**
 * Suggestions de réponses rapides pour les notifications (heuristiques locales, FR/EN/TR),
 * catégorisation et résumé des notifications. Aucun envoi réseau : le texte reste sur l'appareil.
 */
object SmartReply {

    const val CAT_MESSAGE = "message"
    const val CAT_EMAIL = "email"
    const val CAT_SOCIAL = "social"
    const val CAT_CALL = "call"
    const val CAT_SYSTEM = "system"
    const val CAT_OTHER = "other"

    val CATEGORIES: List<String> = listOf(
        CAT_MESSAGE, CAT_EMAIL, CAT_SOCIAL, CAT_CALL, CAT_SYSTEM, CAT_OTHER
    )

    /** Élément léger d'une notification, pour le résumé (fonction pure, testable sans Android). */
    data class SummaryItem(val appLabel: String, val title: String, val category: String)

    private fun normalize(text: String): String {
        val lower = text.lowercase(Locale.ROOT).replace('ı', 'i')
        val plain = Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ß', 's')
        return plain.replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    private fun normalizeLang(language: String): String = when (language) {
        "en", "tr" -> language
        else -> "fr"
    }

    // ---------- Catégorisation ----------

    private val callKeywords = listOf(
        "appel manque", "appel en absence", "appel entrant", "missed call", "incoming call",
        "cevapsiz arama", "arama", "appel"
    )
    private val emailKeywords = listOf(
        "nouveau courriel", "nouvel e mail", "new email", "new mail", "courriel", "email"
    )
    private val messageKeywords = listOf(
        "nouveau message", "new message", "yeni mesaj", "message", "sms"
    )
    private val socialKeywords = listOf(
        "a commente", "vous suit", "liked your", "new follower", "nouvel abonne",
        "a publie", "vous a identifie", "mentioned you"
    )
    private val systemKeywords = listOf(
        "mise a jour", "update available", "batterie", "battery", "storage", "stockage",
        "wifi", "wi fi", "charge", "installation", "telechargement"
    )

    private val callPackages = listOf("dialer", "telecom", "incallui", "callapp", "truecaller")
    private val emailPackages = listOf("gmail", "outlook", "proton", "thunderbird", "yahoomail", "mailbox", "k 9 mail")
    private val messagePackages = listOf(
        "messaging", "mms", "sms", "whatsapp", "telegram", "signal", "messenger", "viber",
        "textra", "chomp", "handcent", "yaata", "qksms", "plus messenger"
    )
    private val socialPackages = listOf(
        "instagram", "facebook", "katana", "twitter", "tiktok", "snapchat", "linkedin",
        "threads", "youtube", "discord", "reddit", "pinterest", "tumblr", "bereal"
    )
    private val systemPackages = listOf(
        "systemui", "settings", "vending", "packageinstaller", "bluetooth", "wifi", "battery", "gms"
    )

    /**
     * Devine la catégorie d'une notification : d'abord le paquet de l'application,
     * puis des mots-clés dans le titre et le texte. Retourne [CAT_OTHER] par défaut.
     */
    fun category(packageName: String, title: String = "", text: String = ""): String {
        val p = packageName.lowercase(Locale.ROOT)
        val pkgWords = p.replace('.', ' ')
        if (callPackages.any { p.contains(it) }) return CAT_CALL
        if (p == "com.google.android.gm" || emailPackages.any { pkgWords.contains(it) }) return CAT_EMAIL
        if (messagePackages.any { pkgWords.contains(it) }) return CAT_MESSAGE
        if (socialPackages.any { pkgWords.contains(it) }) return CAT_SOCIAL
        if (p == "android" || p.startsWith("com.android.") && p.split('.').any { it in systemPackages } ||
            systemPackages.any { pkgWords.contains(it) }
        ) {
            // Les paquets système connus sont classés système, sauf s'ils ont déjà été reconnus avant.
            return CAT_SYSTEM
        }
        val norm = normalize("$title $text")
        if (norm.isEmpty()) return CAT_OTHER
        if (containsAny(norm, callKeywords)) return CAT_CALL
        if (containsAny(norm, emailKeywords)) return CAT_EMAIL
        if (containsAny(norm, messageKeywords)) return CAT_MESSAGE
        if (containsAny(norm, socialKeywords)) return CAT_SOCIAL
        if (containsAny(norm, systemKeywords)) return CAT_SYSTEM
        return CAT_OTHER
    }

    /** Vrai si [itemCategory] passe le filtre [filter] (null, vide ou "all" = tout). */
    fun matchesCategory(itemCategory: String, filter: String?): Boolean {
        if (filter.isNullOrBlank() || filter == "all") return true
        return itemCategory == filter
    }

    private fun categoryLabel(category: String, count: Int, lang: String): String = when (lang) {
        "en" -> when (category) {
            CAT_MESSAGE -> if (count == 1) "message" else "messages"
            CAT_EMAIL -> if (count == 1) "email" else "emails"
            CAT_SOCIAL -> "social"
            CAT_CALL -> if (count == 1) "call" else "calls"
            CAT_SYSTEM -> "system"
            else -> "other"
        }
        "tr" -> when (category) {
            CAT_MESSAGE -> "mesaj"
            CAT_EMAIL -> "e-posta"
            CAT_SOCIAL -> "sosyal"
            CAT_CALL -> "arama"
            CAT_SYSTEM -> "sistem"
            else -> "diğer"
        }
        else -> when (category) {
            CAT_MESSAGE -> if (count == 1) "message" else "messages"
            CAT_EMAIL -> if (count == 1) "e-mail" else "e-mails"
            CAT_SOCIAL -> if (count == 1) "réseau social" else "réseaux sociaux"
            CAT_CALL -> if (count == 1) "appel" else "appels"
            CAT_SYSTEM -> if (count == 1) "système" else "systèmes"
            else -> if (count == 1) "autre" else "autres"
        }
    }

    /**
     * Résumé court de plusieurs notifications : « 3 notifications : 2 messages, 1 e-mail — Ali, Ayşe ».
     * Retourne "" s'il y a moins de deux notifications.
     */
    fun summarize(items: List<SummaryItem>, language: String = "fr", maxNames: Int = 3): String {
        if (items.size < 2) return ""
        val lang = normalizeLang(language)
        val counts = LinkedHashMap<String, Int>()
        for (item in items) {
            val cat = item.category.takeIf { it.isNotBlank() } ?: CAT_OTHER
            counts[cat] = (counts[cat] ?: 0) + 1
        }
        val ordered = CATEGORIES.filter { counts.containsKey(it) } + counts.keys.filter { it !in CATEGORIES }
        val parts = ordered.map { cat -> "${counts.getValue(cat)} ${categoryLabel(cat, counts.getValue(cat), lang)}" }
        val names = items.asSequence()
            .map { it.title.trim().ifBlank { it.appLabel.trim() } }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(maxNames.coerceAtLeast(0))
            .toList()
        val head = when (lang) {
            "en" -> "${items.size} notifications"
            "tr" -> "${items.size} bildirim"
            else -> "${items.size} notifications"
        }
        val body = parts.joinToString(", ")
        return if (names.isEmpty()) "$head : $body" else "$head : $body — ${names.joinToString(", ")}"
    }

    // ---------- Suggestions ----------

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

    /**
     * Suggestions adaptées au profil d'écriture de l'utilisateur.
     * [formality] vient de [StyleAnalyzer] : 0 = familier, 1 = formel, null = neutre.
     */
    fun suggestionsStylized(
        text: String,
        language: String = "fr",
        category: String = CAT_OTHER,
        max: Int = 3,
        formality: Double? = null
    ): List<String> = suggestions(text, language, category, max, formality)

    fun suggestions(
        text: String,
        language: String = "fr",
        category: String = CAT_OTHER,
        max: Int = 3,
        formality: Double? = null
    ): List<String> {
        val lang = normalizeLang(language)
        val raw = text.trim()
        if (raw.isEmpty() || max <= 0) return emptyList()
        val norm = normalize(raw)

        val style = when {
            formality == null -> null
            formality >= 0.65 -> "formal"
            formality <= 0.35 -> "informal"
            else -> null
        }
        if (style != null) {
            val styled = styledCandidates(raw, norm, lang, category, style)
            if (styled != null) return styled.distinct().take(max)
        }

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

            category == CAT_CALL -> when (lang) {
                "en" -> listOf("I’ll call you back", "I can’t answer right now", "On my way")
                "tr" -> listOf("Seni sonra arayacağım", "Şu an cevap veremiyorum", "Yoldayım")
                else -> listOf("Je te rappelle", "Je ne peux pas répondre", "J’arrive")
            }

            category == CAT_EMAIL -> when (lang) {
                "en" -> listOf("Received, thank you", "I will reply shortly", "Best regards")
                "tr" -> listOf("Aldım, teşekkürler", "Kısa süre içinde yanıtlayacağım", "Saygılarımla")
                else -> listOf("Bien reçu, merci", "Je vous réponds rapidement", "Cordialement")
            }

            category == CAT_SOCIAL -> when (lang) {
                "en" -> listOf("Nice!", "Love it!", "Thanks!")
                "tr" -> listOf("Harika!", "Çok güzel!", "Teşekkürler!")
                else -> listOf("J’aime !", "Super !", "Merci !")
            }

            category == CAT_SYSTEM -> when (lang) {
                "en" -> listOf("OK", "Later")
                "tr" -> listOf("Tamam", "Sonra")
                else -> listOf("OK", "Plus tard")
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

    /**
     * Variantes formelles et familières des réponses rapides, par langue et par contexte.
     * Retourne null pour laisser les suggestions neutres par défaut.
     */
    private fun styledCandidates(
        raw: String,
        norm: String,
        lang: String,
        category: String,
        style: String
    ): List<String>? {
        val family = when {
            isQuestion(raw, norm) -> "question"
            containsAny(norm, thanks) -> "thanks"
            category == CAT_CALL -> "call"
            category == CAT_EMAIL -> "email"
            category == CAT_SOCIAL -> "social"
            category == CAT_SYSTEM -> "system"
            containsAny(norm, appointment) -> "appointment"
            containsAny(norm, greetings) -> "greeting"
            else -> "default"
        }
        val formal = style == "formal"
        return when (lang) {
            "en" -> when (family) {
                "question" -> if (formal) listOf("Yes, of course", "No, I am afraid not", "I will reply to you shortly")
                    else listOf("Yeah", "Nah", "I’ll hit you back later")
                "thanks" -> if (formal) listOf("You are most welcome", "It is my pleasure", "Have a pleasant day")
                    else listOf("No worries", "Anytime", "Have a good one")
                "call" -> if (formal) listOf("I will call you back shortly", "I cannot answer at the moment", "I am on my way")
                    else listOf("I’ll ring you back", "Can’t talk right now", "On my way")
                "email" -> if (formal) listOf("I acknowledge receipt, thank you", "I will respond promptly", "Kind regards")
                    else listOf("Got it, thanks", "I’ll reply soon", "Cheers")
                "social" -> if (formal) listOf("Very nice!", "That is excellent!", "Thank you!") else listOf("Nice one!", "Love it!", "Cheers!")
                "system" -> if (formal) listOf("Understood", "Later") else listOf("OK", "Later")
                "appointment" -> if (formal) listOf("That suits me", "I confirm", "Noted") else listOf("Sure", "Works for me", "Count me in")
                "greeting" -> if (formal) listOf("Good day", "How do you do?", "Kind regards") else listOf("Hey", "What’s up?", "See ya")
                else -> if (formal) listOf("Understood", "I thank you", "Best regards") else listOf("OK", "Thanks", "Catch you later")
            }
            "tr" -> when (family) {
                "question" -> if (formal) listOf("Evet, elbette", "Hayır, kusura bakmayın", "Size kısa süre içinde yanıt vereceğim")
                    else listOf("Yok", "Evet", "Sonra yazarım")
                "thanks" -> if (formal) listOf("Rica ederim", "Ne demek efendim", "İyi günler dilerim")
                    else listOf("Sorun değil", "Ne demek", "İyi günler")
                "call" -> if (formal) listOf("Sizi kısa süre içinde arayacağım", "Şu anda yanıt veremiyorum", "Yoldayım")
                    else listOf("Seni sonra ararım", "Şu an konuşamam", "Yoldayım")
                "email" -> if (formal) listOf("Mesajınızı aldım, teşekkür ederim", "En kısa sürede yanıtlayacağım", "Saygılarımla")
                    else listOf("Tamam, sağ ol", "Hemen yazarım", "Görüşürüz")
                "social" -> if (formal) listOf("Çok güzel!", "Harika!", "Teşekkür ederim!") else listOf("Süper!", "Bayıldım!", "Sağ ol!")
                "system" -> if (formal) listOf("Anlaşıldı", "Daha sonra") else listOf("Tamam", "Sonra")
                "appointment" -> if (formal) listOf("Uygun", "Onaylıyorum", "Not aldım") else listOf("Olur", "Bana uyar", "Tamam")
                "greeting" -> if (formal) listOf("İyi günler", "Nasılsınız?", "Saygılarımla") else listOf("Selam", "Naber?", "Görüşürüz")
                else -> if (formal) listOf("Anlaşıldı", "Teşekkür ederim", "Saygılarımla") else listOf("Tamam", "Sağ ol", "Sonra görüşürüz")
            }
            else -> when (family) {
                "question" -> if (formal) listOf("Oui, bien sûr", "Non, je vous prie de m’excuser", "Je vous réponds ultérieurement")
                    else listOf("Ouais", "Nan", "Je te dis plus tard")
                "thanks" -> if (formal) listOf("Je vous en prie", "Avec plaisir", "Bonne journée")
                    else listOf("De rien", "Pas de souci", "Bonne journée")
                "call" -> if (formal) listOf("Je vous rappelle dès que possible", "Je ne peux pas répondre pour le moment", "J’arrive")
                    else listOf("Je te rappelle", "Là je peux pas", "J’arrive")
                "email" -> if (formal) listOf("Bien reçu, je vous remercie", "Je vous réponds rapidement", "Cordialement")
                    else listOf("Ok, merci", "Je te réponds vite", "À plus")
                "social" -> if (formal) listOf("Très bien !", "C’est excellent !", "Merci !") else listOf("Trop bien !", "J’adore !", "Merci !")
                "system" -> if (formal) listOf("Bien reçu", "Plus tard") else listOf("OK", "Plus tard")
                "appointment" -> if (formal) listOf("Cela me convient", "Je confirme", "C’est noté") else listOf("Ça marche", "Ok", "Je confirme")
                "greeting" -> if (formal) listOf("Bonjour", "Comment allez-vous ?", "À bientôt") else listOf("Salut", "Ça va ?", "À plus")
                else -> if (formal) listOf("Entendu", "Je vous remercie", "À bientôt") else listOf("Ok", "Merci", "À plus")
            }
        }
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
            n.isNotEmpty() && ((" $norm ").contains(" $n ") || (n.contains(' ') && norm.contains(n)))
        }
    }
}
