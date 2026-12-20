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
    )

    fun forLanguage(lang: String): SttModel? = models.firstOrNull { it.lang == lang }
}
