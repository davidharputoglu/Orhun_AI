package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/**
 * Détection locale et heuristique de la langue source d'un texte.
 * Aucun réseau, aucune dépendance : scripts, lettres propres aux langues
 * turciques et mots fréquents FR/EN/TR/ES/DE/IT/PT/LA/AZ.
 * Retourne un code de [Translator.LANGUAGES] (ou "en" si le texte est vide/inconnu).
 */
object LanguageDetector {

    private fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")

    private fun words(text: String): List<String> =
        fold(text).split(Regex("[^a-z0-9çğıöşüäӑӗҫӳәғқңөұүһі]+"))
            .filter { it.isNotEmpty() }

    private val stopWords: Map<String, Set<String>> = mapOf(
        "fr" to setOf(
            "le", "la", "les", "des", "une", "un", "est", "sont", "dans", "pour", "avec",
            "pas", "que", "qui", "vous", "nous", "je", "tu", "il", "elle", "ce", "cette",
            "mais", "bonjour", "merci", "salut", "comment", "pourquoi", "aujourd", "hui",
            "mon", "ma", "mes", "ton", "votre", "sur", "au", "aux", "du", "de", "et", "en",
            "être", "avoir", "faire", "très", "bien", "oui", "non", "traduire"
        ),
        "en" to setOf(
            "the", "a", "an", "and", "is", "are", "in", "on", "for", "with", "not", "that",
            "this", "you", "we", "they", "i", "he", "she", "it", "hello", "thanks", "please",
            "how", "why", "what", "where", "today", "tomorrow", "my", "your", "of", "to",
            "from", "be", "have", "do", "good", "yes", "no", "translate", "message"
        ),
        "tr" to setOf(
            "ve", "bir", "bu", "şu", "için", "ile", "değil", "ne", "nasıl", "neden", "merhaba",
            "teşekkür", "teşekkürler", "selam", "bugün", "yarın", "ben", "sen", "biz", "siz",
            "benim", "senin", "var", "yok", "çok", "iyi", "evet", "hayır", "çevir", "mesaj",
            "gönder", "nerede", "kim", "hangi", "ama", "gibi", "kadar", "sonra", "önce"
        ),
        "az" to setOf(
            "və", "bir", "bu", "üçün", "ilə", "deyil", "nə", "necə", "niyə", "salam", "təşəkkür",
            "sagol", "sağol", "bu gün", "sabah", "mən", "sən", "biz", "siz", "mənim", "sənin",
            "var", "yox", "çox", "yaxşı", "bəli", "xeyr", "tərcümə", "mesaj", "göndər"
        ),
        "es" to setOf(
            "el", "la", "los", "las", "un", "una", "es", "son", "en", "para", "con", "no",
            "que", "quien", "hola", "gracias", "como", "porque", "hoy", "mañana", "mi", "tu",
            "su", "de", "y", "por", "muy", "bien", "sí", "traducir", "mensaje"
        ),
        "de" to setOf(
            "der", "die", "das", "ein", "eine", "ist", "sind", "in", "für", "mit", "nicht",
            "dass", "ich", "du", "er", "sie", "wir", "ihr", "hallo", "danke", "bitte", "wie",
            "warum", "heute", "morgen", "mein", "dein", "und", "zu", "von", "gut", "ja",
            "nein", "übersetzen", "nachricht"
        ),
        "it" to setOf(
            "il", "lo", "la", "gli", "le", "un", "una", "è", "sono", "in", "per", "con", "non",
            "che", "chi", "ciao", "grazie", "come", "perché", "oggi", "domani", "mio", "tuo",
            "di", "e", "molto", "bene", "sì", "tradurre", "messaggio"
        ),
        "pt" to setOf(
            "o", "a", "os", "as", "um", "uma", "é", "são", "em", "para", "com", "não", "que",
            "quem", "olá", "obrigado", "obrigada", "como", "porque", "hoje", "amanhã", "meu",
            "teu", "de", "e", "muito", "bem", "sim", "traduzir", "mensagem"
        ),
        "la" to setOf(
            "est", "sunt", "et", "in", "non", "cum", "ad", "quod", "sed", "puer", "aqua",
            "puella", "dominus", "servus", "bellum", "gallia", "roma", "imperium", "via",
            "amor", "vita", "mors", "rex", "regina", "salve", "gratias", "quomodo", "cur",
            "hodie", "cras", "meus", "tuus", "de", "ex", "per", "pro", "sub", "super"
        ),
        "ru" to setOf(
            "и", "в", "не", "на", "что", "с", "как", "это", "я", "он", "она", "мы", "вы",
            "привет", "спасибо", "сегодня", "завтра", "перевести", "сообщение", "для", "без"
        )
    )

    private val uyghurLetters = setOf('ې', 'ۈ', 'ۆ', 'ۇ', 'ە', 'گ', 'ڭ', 'چ', 'پ', 'ژ', 'ۋ', 'ھ')
    private val persianLetters = setOf('پ', 'چ', 'ژ', 'گ', 'ک', 'ی')

    /**
     * Détecte la langue du texte. [allowedCodes] limite le résultat aux langues
     * réellement disponibles (par défaut [Translator.LANGUAGES]).
     */
    fun detect(text: String, allowedCodes: Set<String> = Translator.LANGUAGES.keys): String {
        val raw = text.trim()
        if (raw.isEmpty()) return "en"
        val allowed = allowedCodes.ifEmpty { setOf("en") }

        // Chinois, japonais, coréen, hindi (scripts sans ambiguïté).
        if (raw.any { it in '\u3040'..'\u30FF' || it in '\u31F0'..'\u31FF' }) return pick("ja", allowed)
        if (raw.any { it in '\uAC00'..'\uD7AF' || it in '\u1100'..'\u11FF' }) return pick("ko", allowed)
        if (raw.any { it in '\u0900'..'\u097F' }) return pick("hi", allowed)
        val han = raw.count { it in '\u4E00'..'\u9FFF' }
        if (han > 0 && han >= raw.length / 3) return pick("zh", allowed)

        // Arabe / ouïghour / turc khorassani, afshar, qashqai (écriture arabe).
        if (raw.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\uFB50'..'\uFDFF' }) {
            if (raw.count { it in uyghurLetters } >= 2) return pick("ug", allowed)
            val folded = raw.lowercase(Locale.ROOT)
            if (containsAnyWord(folded, listOf("تۈرك", "خۇرسان", "قشقای", "افشار", "سالار"))) {
                return when {
                    folded.contains("خۇرسان") -> pick("kmz", allowed)
                    folded.contains("قشقای") -> pick("qxq", allowed)
                    folded.contains("افشار") -> pick("afsh", allowed)
                    folded.contains("سالار") -> pick("slr", allowed)
                    else -> pick("ug", allowed)
                }
            }
            return pick("ar", allowed)
        }

        // Cyrillique : langues slaves et turciques.
        val cyrillic = raw.count { it in '\u0400'..'\u04FF' }
        if (cyrillic > 0 && cyrillic >= raw.length / 3) {
            val lower = raw.lowercase(Locale.ROOT)
            return when {
                // Tchouvache : ӑ, ӗ, ҫ, ӳ
                raw.any { it in "ӑӗҫӳ" } || raw.any { it in "ӐӖҪӲ" } -> pick("cv", allowed)
                // Sakha / Dolgan : ҕ, ҥ, дь, нь
                raw.any { it in "ҕҥ" } || raw.any { it in "ҔҤ" } -> pick("sah", allowed)
                raw.any { it in "ҙҫ" } || raw.any { it in "ҘҪ" } -> pick("ba", allowed)
                raw.any { it == 'җ' || it == 'Җ' } -> pick("tt", allowed)
                // Kazakh : қ/ұ ou mots caractéristiques.
                raw.any { it in "қҚұҰ" } || lower.contains("қазақ") ||
                    lower.contains("рахмет") || lower.contains("сәлеметсіз") -> pick("kk", allowed)
                // Karakalpak / karatchaï-balkar / koumyk / altaï / khakas / chor / nogaï
                raw.any { it == 'ә' || it == 'Ә' || it == 'ө' || it == 'Ө' || it == 'ү' || it == 'Ү' } -> {
                    if (raw.any { it == 'ҡ' || it == 'Ҡ' } && raw.any { it == 'һ' || it == 'Һ' } && raw.any { it == 'ө' || it == 'Ө' }) {
                        pick("kaa", allowed)
                    } else if (raw.any { it == 'ғ' || it == 'Ғ' } && raw.any { it == 'қ' || it == 'Қ' } && raw.any { it == 'ң' || it == 'Ң' }) {
                        pick("kk", allowed)
                    } else if (raw.any { it == 'қ' || it == 'Қ' } && raw.any { it == 'ғ' || it == 'Ғ' } && raw.any { it == 'ң' || it == 'Ң' } && raw.any { it == 'ү' || it == 'Ү' }) {
                        pick("krc", allowed)
                    } else if (raw.any { it == 'җ' || it == 'җ' } || lower.contains("хак") || lower.contains("хакас")) {
                        pick("kjh", allowed)
                    } else if (raw.any { it == 'у' || it == 'ү' } && raw.contains("шор")) {
                        pick("cjs", allowed)
                    } else {
                        pick("kum", allowed)
                    }
                }
                // Nogaï : э, оь, уь, нъ
                raw.contains("оь") || raw.contains("уь") || raw.contains("нъ") -> pick("nog", allowed)
                // Altaï : j, ö, ü, ҥ
                raw.contains('j') || raw.contains('J') -> pick("alt", allowed)
                // Dolgan / yakoute restants : voyelles longues et ө
                raw.any { it == 'ө' || it == 'Ө' || it == 'ү' || it == 'Ү' } -> pick("sak", allowed)
                raw.contains("шор") || raw.contains("Шор") -> pick("cjs", allowed)
                else -> pick("ru", allowed)
            }
        }

        // Latin : lettres propres et mots fréquents.
        val lower = raw.lowercase(Locale.ROOT)
        val folded = fold(raw)
        val tokens = words(raw).toSet()

        // Turc / azéri : lettres spécifiques.
        val turkishLetters = raw.count { it in "ğışİçöüĞŞ" || it == 'ı' }
        val azeriLetters = raw.count { it in "əƏ" || (it == 'x' && lower.contains("x")) }
        if (raw.any { it == 'ə' || it == 'Ə' }) return pick("az", allowed)
        if (raw.any { it == 'ı' || it == 'İ' || it == 'ğ' || it == 'Ğ' || it == 'ş' || it == 'Ş' }) {
            // « ə » absent : turc (le turc et l'azéri partagent ç, ö, ü).
            val trScore = score(tokens, stopWords.getValue("tr"))
            val azScore = score(tokens, stopWords.getValue("az"))
            return if (azScore > trScore && allowed.contains("az")) "az" else pick("tr", allowed)
        }
        val azScoreEarly = score(tokens, stopWords.getValue("az"))
        val trScoreEarly = score(tokens, stopWords.getValue("tr"))
        if (azScoreEarly > trScoreEarly && azScoreEarly >= 2) return pick("az", allowed)
        if (trScoreEarly > azScoreEarly && trScoreEarly >= 1) return pick("tr", allowed)

        // Langues à alphabet latin : score par mots fréquents.
        val candidates = listOf("fr", "en", "es", "de", "it", "pt", "la", "tr", "az")
            .filter { it in allowed }
        val best = candidates
            .map { code -> code to score(tokens, stopWords[code].orEmpty()) }
            .maxByOrNull { it.second }
        if (best != null && best.second > 0) {
            // Départage : accents français/espagnol/allemand/italien/portugais.
            val tie = candidates.filter { score(tokens, stopWords[it].orEmpty()) == best.second }
            if (tie.size > 1) {
                val byDiacritics = when {
                    raw.any { it in "ñ¿¡" } -> "es"
                    raw.any { it in "äöüß" } -> "de"
                    raw.any { it in "ãõ" } -> "pt"
                    raw.any { it in "âêîôûœ" } -> "fr"
                    raw.any { it in "ìò" } -> "it"
                    else -> best.first
                }
                if (byDiacritics in tie) return byDiacritics
            }
            return best.first
        }

        // Accents sans mots fréquents.
        return when {
            raw.any { it in "ñ¿¡" } && "es" in allowed -> "es"
            raw.any { it in "äöüß" } && "de" in allowed -> "de"
            raw.any { it in "ãõ" } && "pt" in allowed -> "pt"
            raw.any { it in "âêîôûœ" } && "fr" in allowed -> "fr"
            raw.any { it in "ìò" } && "it" in allowed -> "it"
            "en" in allowed -> "en"
            else -> allowed.first()
        }
    }

    private fun score(tokens: Set<String>, words: Set<String>): Int =
        tokens.count { token -> token in words }

    private fun containsAnyWord(text: String, values: List<String>): Boolean =
        values.any { text.contains(it) }

    private fun pick(code: String, allowed: Set<String>): String =
        if (code in allowed) code else allowed.firstOrNull() ?: code

    /** Nom lisible de la langue détectée. */
    fun displayName(code: String): String =
        if (code.equals("auto", ignoreCase = true)) "Auto"
        else Translator.LANGUAGES[code] ?: code
}
