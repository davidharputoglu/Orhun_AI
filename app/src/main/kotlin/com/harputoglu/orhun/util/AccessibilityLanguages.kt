package com.harputoglu.orhun.util

/** Écriture principale d'une langue de l'application (pour braille, morse et signes). */
enum class EncodingScript { LATIN, CYRILLIC, ARABIC, DEVANAGARI, HANGUL, JAPANESE, HAN }

data class EncodingLanguage(
    val code: String,
    val nativeName: String,
    val script: EncodingScript
)

/**
 * Les 42 langues proposées dans l'application, avec leur écriture.
 * Sert de base commune aux outils braille, morse et langue des signes.
 */
object EncodingLanguages {
    private val CYRILLIC = setOf(
        "ru", "kk", "ky", "tt", "ba", "cv", "sah", "tyv",
        "kum", "nog", "krc", "alt", "kjh", "cjs", "dlg"
    )
    private val ARABIC = setOf("ar", "ug")
    private val DEVANAGARI = setOf("hi")
    private val HANGUL = setOf("ko")
    private val JAPANESE = setOf("ja")
    private val HAN = setOf("zh")

    private fun scriptOf(code: String): EncodingScript = when (code) {
        in CYRILLIC -> EncodingScript.CYRILLIC
        in ARABIC -> EncodingScript.ARABIC
        in DEVANAGARI -> EncodingScript.DEVANAGARI
        in HANGUL -> EncodingScript.HANGUL
        in JAPANESE -> EncodingScript.JAPANESE
        in HAN -> EncodingScript.HAN
        else -> EncodingScript.LATIN
    }

    val ALL: List<EncodingLanguage> =
        (LanguagePacks.BUILT_IN + LanguagePacks.DOWNLOADABLE).map {
            EncodingLanguage(it.code, it.nativeName, scriptOf(it.code))
        }

    private val byCode: Map<String, EncodingLanguage> = ALL.associateBy { it.code }

    fun find(code: String): EncodingLanguage? = byCode[code.lowercase()]

    fun of(code: String): EncodingLanguage = find(code) ?: ALL.first()

    fun script(code: String): EncodingScript = of(code).script

    fun name(code: String): String = of(code).nativeName
}
