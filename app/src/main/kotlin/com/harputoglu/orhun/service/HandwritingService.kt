package com.harputoglu.orhun.service

import com.harputoglu.orhun.util.HandwritingRecognizer

/**
 * Reconnaissance d'écriture manuscrite hors ligne (chiffres et lettres majuscules).
 * Le calcul est fait sur l'appareil par HandwritingRecognizer : aucun réseau.
 */
class HandwritingService {

    fun recognizeHandwriting(
        strokes: List<List<Pair<Float, Float>>>,
        onResult: (String?) -> Unit
    ) {
        if (strokes.isEmpty()) {
            onResult(null)
            return
        }
        val best = runCatching { HandwritingRecognizer.recognizeBest(strokes) }.getOrNull()
        onResult(best)
    }
}
