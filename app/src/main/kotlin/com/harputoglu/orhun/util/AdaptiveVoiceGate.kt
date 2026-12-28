package com.harputoglu.orhun.util

/**
 * Seuil de voix adapté au bruit ambiant du micro.
 *
 * Le bruit de fond est suivi lorsque le signal est sous le seuil : il baisse vite
 * dans le silence et monte doucement avec le bruit ambiant. Un bruit constant
 * assez fort pour dépasser le seuil pendant toute la fenêtre est aussi intégré au
 * bruit de fond, pour ne pas déclencher en continu. Une voix normale module son
 * niveau et ne fait pas monter le seuil.
 */
/** Mesure du seuil adaptatif pour une trame audio. */
data class VoiceGateReading(
    val level: Double,
    val noiseFloor: Double,
    val threshold: Double,
    val voice: Boolean
)

class AdaptiveVoiceGate(
    private val minThreshold: Double = 60.0,
    private val noiseMultiplier: Double = 2.5,
    private val sustainedWindow: Int = 12,
    private val downAlpha: Double = 0.35,
    private val upAlpha: Double = 0.05,
    initialNoiseFloor: Double = 40.0
) {
    private val recent = ArrayDeque<Double>()
    private var noiseFloor = initialNoiseFloor.coerceAtLeast(0.0)

    /** Seuil courant au-dessus duquel un signal est considéré comme une voix. */
    val threshold: Double
        get() = maxOf(minThreshold, noiseFloor * noiseMultiplier)

    /** Estimation courante du bruit de fond (RMS). */
    val noiseFloorValue: Double
        get() = noiseFloor

    init {
        require(sustainedWindow > 0) { "sustainedWindow doit être positif" }
        recent.addLast(noiseFloor)
    }

    /** Analyse un niveau RMS et dit s'il ressemble à une voix plutôt qu'au bruit ambiant. */
    fun isVoice(rms: Double): Boolean = evaluate(rms).voice

    /** Analyse un niveau RMS et retourne les valeurs utilisées pour la décision. */
    fun evaluate(rms: Double): VoiceGateReading {
        val level = if (rms.isFinite()) rms.coerceAtLeast(0.0) else 0.0
        val gate = threshold
        val voice = level >= gate

        recent.addLast(level)
        while (recent.size > sustainedWindow) recent.removeFirst()

        if (voice) {
            // Un bruit constant (ventilateur, moteur) dépasse le seuil sans variations.
            // Une voix module son niveau : on ne relève le bruit de fond que si toute
            // la fenêtre reste au-dessus du seuil avec un niveau presque stable.
            if (recent.size >= sustainedWindow) {
                val low = recent.minOrNull() ?: level
                val high = recent.maxOrNull() ?: level
                val steady = high <= 0.0 || (high - low) / high <= 0.30
                if (low >= gate && steady) noiseFloor = low
            }
        } else {
            val alpha = if (level < noiseFloor) downAlpha else upAlpha
            noiseFloor += (level - noiseFloor) * alpha
        }
        return VoiceGateReading(level, noiseFloor, gate, voice)
    }
}
