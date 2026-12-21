package com.harputoglu.orhun.ai

/**
 * Modèles de reconnaissance vocale hors ligne Vosk (licence Apache-2.0).
 * Petits modèles : environ 40 Mo chacun.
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
        )
,
        SttModel(
            lang = "es",
            displayName = "Español",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip",
            sizeBytes = 39817833L,
            folderName = "vosk-model-small-es-0.42"
        ),
        SttModel(
            lang = "de",
            displayName = "Deutsch",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip",
            sizeBytes = 46499967L,
            folderName = "vosk-model-small-de-0.15"
        ),
        SttModel(
            lang = "it",
            displayName = "Italiano",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-it-0.22.zip",
            sizeBytes = 49665141L,
            folderName = "vosk-model-small-it-0.22"
        ),
        SttModel(
            lang = "pt",
            displayName = "Português",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-pt-0.3.zip",
            sizeBytes = 32453112L,
            folderName = "vosk-model-small-pt-0.3"
        ),
        SttModel(
            lang = "ru",
            displayName = "Русский",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
            sizeBytes = 46236750L,
            folderName = "vosk-model-small-ru-0.22"
        ),
        SttModel(
            lang = "zh",
            displayName = "中文",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip",
            sizeBytes = 43898754L,
            folderName = "vosk-model-small-cn-0.22"
        ),
        SttModel(
            lang = "ja",
            displayName = "日本語",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ja-0.22.zip",
            sizeBytes = 49704573L,
            folderName = "vosk-model-small-ja-0.22"
        ),
        SttModel(
            lang = "ko",
            displayName = "한국어",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ko-0.22.zip",
            sizeBytes = 86914329L,
            folderName = "vosk-model-small-ko-0.22"
        ),
        SttModel(
            lang = "hi",
            displayName = "हिन्दी",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip",
            sizeBytes = 44458845L,
            folderName = "vosk-model-small-hi-0.22"
        ),
        SttModel(
            lang = "kk",
            displayName = "Қазақша",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-kz-0.42.zip",
            sizeBytes = 59697294L,
            folderName = "vosk-model-small-kz-0.42"
        ),
        SttModel(
            lang = "ky",
            displayName = "Кыргызча",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ky-0.42.zip",
            sizeBytes = 51041096L,
            folderName = "vosk-model-small-ky-0.42"
        ),
        SttModel(
            lang = "uz",
            displayName = "Oʻzbekcha",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-uz-0.22.zip",
            sizeBytes = 51061189L,
            folderName = "vosk-model-small-uz-0.22"
        )
    )

    fun forLanguage(lang: String): SttModel? = models.firstOrNull { it.lang == lang }
}
