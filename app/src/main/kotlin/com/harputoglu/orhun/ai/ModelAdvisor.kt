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

    /** Modèle conseillé sur les téléphones à RAM faible (4 Go ou moins). */
    const val LOW_RAM_MODEL_ID = "qwen2.5-0.5b"

    /** Modèle trop lent sur un téléphone à RAM faible. */
    const val HEAVY_LOW_RAM_MODEL_ID = "qwen2.5-1.5b"

    private val quantPreference = listOf(
        "q4_k_m", "q4_0", "q5_k_m", "q5_0", "q8_0", "q6_k", "q3_k_m", "q4_k_s", "q2_k"
    )

    /** Vrai si l'appareil a une RAM faible (palier LOW : moins de 5,5 Go). */
    fun isLowRam(profile: DeviceProfile): Boolean = profile.tier == DeviceTier.LOW

    /** Vrai s'il faut avertir l'utilisateur : RAM faible et modèle actif Qwen2.5 1.5B. */
    fun shouldSuggestLightModel(profile: DeviceProfile, active: ModelInfo?): Boolean =
        active != null && isLowRam(profile) && active.id == HEAVY_LOW_RAM_MODEL_ID

    /** Vrai si le modèle local risque d'être très lent sur cet appareil. */
    fun isSlowOnDevice(profile: DeviceProfile, model: ModelInfo?): Boolean =
        model != null && isLowRam(profile) && model.sizeBytes >= 700_000_000L

    private fun runsOn(profile: DeviceProfile, model: ModelInfo): Boolean =
        profile.supportsNativeLlm && model.sizeBytes <= profile.ramModelLimitBytes

    /**
     * Modèle à choisir automatiquement sur un appareil à RAM faible : Qwen2.5 0.5B
     * s'il est installé et tient en RAM, sinon le plus petit modèle installé qui tient.
     * Retourne null sur un appareil avec assez de RAM (le choix de l'utilisateur s'applique).
     */
    fun preferredInstalled(profile: DeviceProfile, installed: List<ModelInfo>): ModelInfo? {
        if (!isLowRam(profile)) return null
        val usable = installed.filter { runsOn(profile, it) }
        if (usable.isEmpty()) return null
        return usable.firstOrNull { it.id == LOW_RAM_MODEL_ID } ?: usable.minByOrNull { it.sizeBytes }
    }

    fun fit(profile: DeviceProfile, sizeBytes: Long): Fit = when {
        !profile.supportsNativeLlm -> Fit.UNSUPPORTED_CPU
        sizeBytes > profile.ramModelLimitBytes -> Fit.RAM_INSUFFICIENT
        sizeBytes > profile.storageModelLimitBytes -> Fit.STORAGE_INSUFFICIENT
        else -> Fit.COMPATIBLE
    }

    /**
     * Évalue chaque modèle. Sur un appareil à RAM faible, le plus petit modèle compatible
     * (Qwen2.5 0.5B) devient RECOMMENDED. Sur un appareil avec assez de RAM, le plus grand
     * modèle compatible devient RECOMMENDED. Les autres modèles compatibles restent COMPATIBLE.
     */
    fun rank(profile: DeviceProfile, models: List<ModelInfo>): List<Pair<ModelInfo, Fit>> {
        val evaluated = models.map { it to fit(profile, it.sizeBytes) }
        val compatible = evaluated.filter { it.second == Fit.COMPATIBLE }
        val best = if (isLowRam(profile)) {
            compatible.minByOrNull { it.first.sizeBytes }?.first
        } else {
            compatible.maxByOrNull { it.first.sizeBytes }?.first
        }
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
