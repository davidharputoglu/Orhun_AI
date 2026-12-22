package com.harputoglu.orhun.ai

/**
 * Modèles de reconnaissance vocale hors ligne Vosk (licence Apache-2.0, sauf mention).
 * Petits modèles officiels publiés sur https://alphacephei.com/vosk/models
 * (liste vérifiée dans model-list.json : type « small », obsolete « false »).
 *
 * Langues turciques disponibles officiellement en petit modèle : turc (tr), kazakh (kk),
 * kirghize (ky), ouzbek (uz). Il n'existe pas de petit modèle Vosk officiel pour les
 * autres langues turciques (tatar, azéri, turkmène, bachkir, etc.) : elles ne sont pas
 * ajoutées ici pour ne pas inventer de liens.
 */
data class SttModel(
    val lang: String,
    val displayName: String,
    val url: String,
    val sizeBytes: Long,
    val folderName: String
) {
    val sizeLabel: String
        get() = "${sizeBytes / 1_000_000} Mo"
}

object VoskCatalog {
    val models: List<SttModel> = listOf(
        SttModel(
            lang = "fr",
            displayName = "Français",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip",
            sizeBytes = 42_233_323L,
            folderName = "vosk-model-small-fr-0.22"
        ),
        SttModel(
            lang = "en",
            displayName = "English",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            sizeBytes = 41_205_931L,
            folderName = "vosk-model-small-en-us-0.15"
        ),
        SttModel(
            lang = "tr",
            displayName = "Türkçe",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-tr-0.3.zip",
            sizeBytes = 36_855_784L,
            folderName = "vosk-model-small-tr-0.3"
        ),
        SttModel(
            lang = "es",
            displayName = "Español",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip",
            sizeBytes = 39_817_833L,
            folderName = "vosk-model-small-es-0.42"
        ),
        SttModel(
            lang = "de",
            displayName = "Deutsch",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip",
            sizeBytes = 46_499_967L,
            folderName = "vosk-model-small-de-0.15"
        ),
        SttModel(
            lang = "it",
            displayName = "Italiano",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-it-0.22.zip",
            sizeBytes = 49_665_141L,
            folderName = "vosk-model-small-it-0.22"
        ),
        SttModel(
            lang = "pt",
            displayName = "Português",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-pt-0.3.zip",
            sizeBytes = 32_453_112L,
            folderName = "vosk-model-small-pt-0.3"
        ),
        SttModel(
            lang = "ru",
            displayName = "Русский",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
            sizeBytes = 46_236_750L,
            folderName = "vosk-model-small-ru-0.22"
        ),
        SttModel(
            lang = "zh",
            displayName = "中文",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip",
            sizeBytes = 43_898_754L,
            folderName = "vosk-model-small-cn-0.22"
        ),
        SttModel(
            lang = "ja",
            displayName = "日本語",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ja-0.22.zip",
            sizeBytes = 49_704_573L,
            folderName = "vosk-model-small-ja-0.22"
        ),
        SttModel(
            lang = "ko",
            displayName = "한국어",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ko-0.22.zip",
            sizeBytes = 86_914_329L,
            folderName = "vosk-model-small-ko-0.22"
        ),
        SttModel(
            lang = "hi",
            displayName = "हिन्दी",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip",
            sizeBytes = 44_458_845L,
            folderName = "vosk-model-small-hi-0.22"
        ),
        SttModel(
            lang = "kk",
            displayName = "Қазақша",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-kz-0.42.zip",
            sizeBytes = 59_697_294L,
            folderName = "vosk-model-small-kz-0.42"
        ),
        SttModel(
            lang = "ky",
            displayName = "Кыргызча",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ky-0.42.zip",
            sizeBytes = 51_041_096L,
            folderName = "vosk-model-small-ky-0.42"
        ),
        SttModel(
            lang = "uz",
            displayName = "Oʻzbekcha",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-uz-0.22.zip",
            sizeBytes = 51_061_189L,
            folderName = "vosk-model-small-uz-0.22"
        ),
        // Modèles officiels supplémentaires (mêmes conditions Apache-2.0 ; tchèque et
        // suédois : modèles Rhasspy libres).
        SttModel(
            lang = "ar",
            displayName = "العربية",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ar-0.3.zip",
            sizeBytes = 104_351_896L,
            folderName = "vosk-model-small-ar-0.3"
        ),
        SttModel(
            lang = "ca",
            displayName = "Català",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ca-0.4.zip",
            sizeBytes = 43_405_881L,
            folderName = "vosk-model-small-ca-0.4"
        ),
        SttModel(
            lang = "cs",
            displayName = "Čeština",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-cs-0.4-rhasspy.zip",
            sizeBytes = 46_088_666L,
            folderName = "vosk-model-small-cs-0.4-rhasspy"
        ),
        SttModel(
            lang = "eo",
            displayName = "Esperanto",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-eo-0.42.zip",
            sizeBytes = 43_839_401L,
            folderName = "vosk-model-small-eo-0.42"
        ),
        SttModel(
            lang = "fa",
            displayName = "فارسی",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip",
            sizeBytes = 53_431_220L,
            folderName = "vosk-model-small-fa-0.42"
        ),
        SttModel(
            lang = "gu",
            displayName = "ગુજરાતી",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-gu-0.42.zip",
            sizeBytes = 108_054_987L,
            folderName = "vosk-model-small-gu-0.42"
        ),
        SttModel(
            lang = "ka",
            displayName = "ქართული",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ka-0.42.zip",
            sizeBytes = 45_682_310L,
            folderName = "vosk-model-small-ka-0.42"
        ),
        SttModel(
            lang = "nl",
            displayName = "Nederlands",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-nl-0.22.zip",
            sizeBytes = 40_441_176L,
            folderName = "vosk-model-small-nl-0.22"
        ),
        SttModel(
            lang = "pl",
            displayName = "Polski",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-pl-0.22.zip",
            sizeBytes = 52_979_372L,
            folderName = "vosk-model-small-pl-0.22"
        ),
        SttModel(
            lang = "sv",
            displayName = "Svenska",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-sv-rhasspy-0.15.zip",
            sizeBytes = 303_504_931L,
            folderName = "vosk-model-small-sv-rhasspy-0.15"
        ),
        SttModel(
            lang = "te",
            displayName = "తెలుగు",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-te-0.42.zip",
            sizeBytes = 60_544_249L,
            folderName = "vosk-model-small-te-0.42"
        ),
        SttModel(
            lang = "tg",
            displayName = "Тоҷикӣ",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-tg-0.22.zip",
            sizeBytes = 51_879_043L,
            folderName = "vosk-model-small-tg-0.22"
        ),
        SttModel(
            lang = "uk",
            displayName = "Українська",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-uk-v3-small.zip",
            sizeBytes = 143_914_407L,
            folderName = "vosk-model-small-uk-v3-small"
        ),
        SttModel(
            lang = "vn",
            displayName = "Tiếng Việt",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-vn-0.4.zip",
            sizeBytes = 33_656_337L,
            folderName = "vosk-model-small-vn-0.4"
        )
    )

    fun forLanguage(lang: String): SttModel? = models.firstOrNull { it.lang == lang }
}
