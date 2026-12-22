package com.harputoglu.orhun.service

import com.harputoglu.orhun.util.HandwritingRecognizer

/**
 * Reconnaissance d'écriture manuscrite hors ligne (chiffres, lettres majuscules et
 * minuscules, opérateurs et formes simples). Le calcul est fait sur l'appareil par
 * HandwritingRecognizer : aucun réseau.
 */
class HandwritingService {

    fun recognizeHandwriting(
        strokes: List<List<Pair<Float, Float>>>,
        lowercase: Boolean = false,
        onResult: (String?) -> Unit
    ) {
        if (strokes.isEmpty()) {
            onResult(null)
            return
        }
        val best = runCatching {
            HandwritingRecognizer.recognizeBest(strokes, lowercase)
        }.getOrNull()
        onResult(best)
    }

    fun recognizeLine(strokes: List<List<Pair<Float, Float>>>, lowercase: Boolean = true): String =
        runCatching { HandwritingRecognizer.recognizeLine(strokes, lowercase) }.getOrDefault("")

    fun recognizeShape(strokes: List<List<Pair<Float, Float>>>): String? =
        runCatching { HandwritingRecognizer.recognizeShape(strokes) }.getOrNull()

    fun evaluateExpression(text: String): String? =
        runCatching { HandwritingRecognizer.evaluateExpression(text) }.getOrNull()
}
