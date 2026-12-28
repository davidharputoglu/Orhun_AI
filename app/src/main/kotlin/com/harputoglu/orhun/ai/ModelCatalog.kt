package com.harputoglu.orhun.ai

/**
 * Modèles de langage libres proposés au téléchargement (format GGUF, llama.cpp).
 * Qwen2.5 est publié sous licence Apache-2.0.
 */
data class ModelInfo(
    val id: String,
    val displayName: String,
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val nCtx: Int,
    val recommended: Boolean,
    val license: String,
    /** Nombre de paramètres (0 si inconnu). */
    val parameterCount: Long = 0L
) {
    val sizeLabel: String
        get() = if (sizeBytes >= 1_000_000_000L) {
            String.format(java.util.Locale.US, "%.1f GB", sizeBytes / 1_000_000_000.0)
        } else {
            "${sizeBytes / 1_000_000} MB"
        }
}

object ModelCatalog {
    val models: List<ModelInfo> = listOf(
        ModelInfo(
            id = "qwen2.5-0.5b",
            displayName = "Qwen2.5 0.5B Instruct",
            fileName = "Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
            url = "https://huggingface.co/bartowski/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
            sizeBytes = 397_808_192L,
            nCtx = 4096,
            recommended = true,
            license = "Apache-2.0",
            parameterCount = 494_000_000L
        ),
        ModelInfo(
            id = "qwen2.5-1.5b",
            displayName = "Qwen2.5 1.5B Instruct",
            fileName = "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf",
            url = "https://huggingface.co/bartowski/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/Qwen2.5-1.5B-Instruct-Q4_K_M.gguf",
            sizeBytes = 986_048_768L,
            nCtx = 4096,
            recommended = false,
            license = "Apache-2.0",
            parameterCount = 1_540_000_000L
        ),
        ModelInfo(
            id = "mistral-7b",
            displayName = "Mistral 7B Instruct v0.3",
            fileName = "Mistral-7B-Instruct-v0.3-Q4_K_M.gguf",
            url = "https://huggingface.co/bartowski/Mistral-7B-Instruct-v0.3-GGUF/resolve/main/Mistral-7B-Instruct-v0.3-Q4_K_M.gguf",
            sizeBytes = 4_372_812_000L,
            nCtx = 4096,
            recommended = false,
            license = "Apache-2.0",
            parameterCount = 7_240_000_000L
        )
    )

    fun byId(id: String?): ModelInfo? = models.firstOrNull { it.id == id }
}
