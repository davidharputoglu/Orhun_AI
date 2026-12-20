package com.harputoglu.orhun.ai

enum class Fit {
    RECOMMENDED,
    COMPATIBLE,
    RAM_INSUFFICIENT,
    STORAGE_INSUFFICIENT,
    UNSUPPORTED_CPU
}

/** Fichier GGUF trouvé dans un dépôt (nom + taille en octets). */
data class GgufFile(val name: String, val sizeBytes: Long)

/**
 * Choisit les modèles adaptés à l'appareil.
 * Fonctions pures, testées par ModelAdvisorTest.
 */
object ModelAdvisor {

    private val quantPreference = listOf(
        "q4_k_m", "q4_0", "q5_k_m", "q5_0", "q8_0", "q6_k", "q3_k_m", "q4_k_s", "q2_k"
    )

    fun fit(profile: DeviceProfile, sizeBytes: Long): Fit = when {
        !profile.supportsNativeLlm -> Fit.UNSUPPORTED_CPU
        sizeBytes > profile.ramModelLimitBytes -> Fit.RAM_INSUFFICIENT
        sizeBytes > profile.storageModelLimitBytes -> Fit.STORAGE_INSUFFICIENT
        else -> Fit.COMPATIBLE
    }

    /**
     * Évalue chaque modèle. Le plus grand modèle compatible devient RECOMMENDED,
     * les autres modèles compatibles restent COMPATIBLE.
     */
    fun rank(profile: DeviceProfile, models: List<ModelInfo>): List<Pair<ModelInfo, Fit>> {
        val evaluated = models.map { it to fit(profile, it.sizeBytes) }
        val best = evaluated
            .filter { it.second == Fit.COMPATIBLE }
            .maxByOrNull { it.first.sizeBytes }
            ?.first
        return evaluated.map { (model, fit) ->
            model to if (fit == Fit.COMPATIBLE && model.id == best?.id) Fit.RECOMMENDED else fit
        }
    }

    /**
     * Choisit un fichier GGUF utilisable dans un dépôt : non découpé, sans projecteur
     * multimodal, de préférence en quantification Q4_K_M, et qui tient sur l'appareil.
     */
    fun pickGgufFile(files: List<GgufFile>, maxBytes: Long): GgufFile? {
        if (maxBytes <= 0L) return null
        val usable = files.filter { f ->
            val n = f.name.lowercase()
            n.endsWith(".gguf") && !n.contains("mmproj") && !n.contains("-of-") &&
                f.sizeBytes > 0L && f.sizeBytes <= maxBytes
        }
        if (usable.isEmpty()) return null
        for (q in quantPreference) {
            usable.firstOrNull { it.name.lowercase().contains(q) }?.let { return it }
        }
        return usable.minByOrNull { it.sizeBytes }
    }
}
