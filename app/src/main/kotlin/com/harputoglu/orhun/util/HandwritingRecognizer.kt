package com.harputoglu.orhun.util

/**
 * Reconnaissance d'écriture manuscrite hors ligne (chiffres 0-9, lettres A-Z, minuscules
 * a-z et lettres turques accentuées ç, ğ, ı, ö, ş, ü).
 * Un caractère à la fois ([recognize], [recognizeBest]) ou toute une ligne de caractères
 * tracés côte à côte ([recognizeLine]) : les tracés sont alors découpés en caractères
 * selon les espaces horizontaux, puis chaque caractère est reconnu séparément.
 * Les accents sont détectés par des marques courtes au-dessus ou en dessous de la lettre.
 *
 * Méthode inspirée du classifieur multi-tracés « $P » :
 * 1. chaque tracé est rééchantillonné en un nombre fixe de points ;
 * 2. l'ensemble est normalisé (taille et position) ;
 * 3. on le compare à des modèles de tracés intégrés (distance entre nuages de points).
 * Aucun réseau, aucune donnée envoyée : tout est local.
 */
private typealias Pt = Pair<Float, Float>
private typealias Stroke = List<Pt>
private typealias Gesture = List<Stroke>

object HandwritingRecognizer {

    const val POINTS_PER_STROKE = 16
    private const val MIN_SCORE = 0.78f

    data class Recognition(val text: String, val score: Float)

    // --- Modèles de tracés (coordonnées 0..1, y vers le bas) ---

    private fun line(a: Pt, b: Pt, steps: Int = 12): Stroke {
        return (0..steps).map { i ->
            val t = i.toFloat() / steps
            (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)
        }
    }

    private fun poly(vararg pts: Pt, stepsPerSegment: Int = 10): Stroke {
        val out = ArrayList<Pt>()
        for (i in 0 until pts.size - 1) {
            val seg = line(pts[i], pts[i + 1], stepsPerSegment)
            if (i == 0) out.addAll(seg) else out.addAll(seg.drop(1))
        }
        return out
    }

    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, steps: Int = 32): Stroke {
        return (0..steps).map { i ->
            val a = (i.toFloat() / steps) * Math.PI.toFloat() * 2f - (Math.PI.toFloat() / 2f)
            (cx + rx * kotlin.math.cos(a)) to (cy + ry * kotlin.math.sin(a))
        }
    }

    private val templates: Map<String, List<Gesture>> by lazy {
        val g = HashMap<String, MutableList<Gesture>>()
        fun add(ch: String, vararg strokes: Stroke) {
            g.getOrPut(ch) { ArrayList() }.add(strokes.toList())
        }

        // Chiffres
        add("0", ellipse(0.5f, 0.5f, 0.26f, 0.46f))
        add("0", poly(0.5f to 0.04f, 0.78f to 0.3f, 0.78f to 0.7f, 0.5f to 0.96f, 0.22f to 0.7f, 0.22f to 0.3f, 0.5f to 0.04f))
        add("1", line(0.5f to 0.05f, 0.5f to 0.95f))
        add("1", poly(0.3f to 0.25f, 0.5f to 0.05f, 0.5f to 0.95f))
        add("2", poly(0.14f to 0.24f, 0.24f to 0.08f, 0.5f to 0.02f, 0.76f to 0.08f, 0.86f to 0.24f, 0.76f to 0.44f, 0.14f to 0.95f, 0.9f to 0.95f))
        add("3", poly(0.15f to 0.12f, 0.5f to 0.03f, 0.82f to 0.13f, 0.84f to 0.32f, 0.58f to 0.47f, 0.85f to 0.62f, 0.84f to 0.82f, 0.5f to 0.97f, 0.15f to 0.88f))
        add("4", poly(0.62f to 0.96f, 0.62f to 0.04f, 0.1f to 0.68f, 0.93f to 0.68f))
        add("4", line(0.62f to 0.96f, 0.62f to 0.04f), line(0.1f to 0.68f, 0.93f to 0.68f))
        add("4", poly(0.62f to 0.04f, 0.1f to 0.68f, 0.93f to 0.68f), line(0.62f to 0.68f, 0.62f to 0.96f))
        add("5", poly(0.82f to 0.05f, 0.24f to 0.05f, 0.2f to 0.45f, 0.5f to 0.38f, 0.8f to 0.5f, 0.86f to 0.72f, 0.6f to 0.94f, 0.2f to 0.92f))
        add("6", poly(0.75f to 0.05f, 0.4f to 0.3f, 0.2f to 0.65f, 0.35f to 0.93f, 0.65f to 0.95f, 0.85f to 0.78f, 0.75f to 0.55f, 0.5f to 0.48f, 0.22f to 0.62f))
        add("7", poly(0.1f to 0.05f, 0.9f to 0.05f, 0.42f to 0.95f))
        add("7", line(0.1f to 0.05f, 0.9f to 0.05f), line(0.9f to 0.05f, 0.42f to 0.95f))
        add("8", poly(0.5f to 0.48f, 0.22f to 0.32f, 0.5f to 0.03f, 0.78f to 0.32f, 0.5f to 0.48f, 0.2f to 0.72f, 0.5f to 0.97f, 0.8f to 0.72f, 0.5f to 0.48f))
        add("8", ellipse(0.5f, 0.27f, 0.24f, 0.23f), ellipse(0.5f, 0.72f, 0.28f, 0.24f))
        add("9", poly(0.78f to 0.35f, 0.6f to 0.5f, 0.35f to 0.45f, 0.25f to 0.25f, 0.45f to 0.05f, 0.7f to 0.08f, 0.8f to 0.3f, 0.75f to 0.95f))
        add("9", ellipse(0.5f, 0.3f, 0.25f, 0.25f), line(0.75f to 0.3f, 0.72f to 0.95f))

        // Lettres
        add("A", line(0.05f to 0.95f, 0.5f to 0.05f), line(0.5f to 0.05f, 0.95f to 0.95f), line(0.22f to 0.62f, 0.78f to 0.62f))
        add("A", poly(0.05f to 0.95f, 0.5f to 0.05f, 0.95f to 0.95f), line(0.22f to 0.62f, 0.78f to 0.62f))
        add("A", line(0.5f to 0.05f, 0.05f to 0.95f), poly(0.5f to 0.05f, 0.95f to 0.95f, 0.22f to 0.62f, 0.78f to 0.62f))
        add("B", line(0.2f to 0.05f, 0.2f to 0.95f),
            poly(0.2f to 0.05f, 0.55f to 0.05f, 0.8f to 0.15f, 0.8f to 0.35f, 0.55f to 0.48f, 0.2f to 0.48f),
            poly(0.2f to 0.48f, 0.6f to 0.48f, 0.88f to 0.62f, 0.85f to 0.82f, 0.55f to 0.95f, 0.2f to 0.95f))
        add("B", poly(0.2f to 0.05f, 0.2f to 0.95f, 0.55f to 0.95f, 0.85f to 0.82f, 0.88f to 0.62f, 0.6f to 0.48f, 0.2f to 0.48f, 0.55f to 0.48f, 0.8f to 0.35f, 0.8f to 0.15f, 0.55f to 0.05f, 0.2f to 0.05f))
        add("C", poly(0.85f to 0.2f, 0.65f to 0.05f, 0.35f to 0.05f, 0.15f to 0.3f, 0.15f to 0.7f, 0.35f to 0.95f, 0.65f to 0.95f, 0.85f to 0.8f))
        add("D", line(0.2f to 0.05f, 0.2f to 0.95f), poly(0.2f to 0.05f, 0.55f to 0.07f, 0.82f to 0.25f, 0.85f to 0.5f, 0.82f to 0.75f, 0.55f to 0.93f, 0.2f to 0.95f))
        add("D", poly(0.2f to 0.05f, 0.2f to 0.95f, 0.55f to 0.93f, 0.82f to 0.75f, 0.85f to 0.5f, 0.82f to 0.25f, 0.55f to 0.07f, 0.2f to 0.05f))
        add("E", line(0.2f to 0.05f, 0.2f to 0.95f), line(0.2f to 0.05f, 0.85f to 0.05f), line(0.2f to 0.5f, 0.72f to 0.5f), line(0.2f to 0.95f, 0.85f to 0.95f))
        add("E", poly(0.85f to 0.05f, 0.2f to 0.05f, 0.2f to 0.95f, 0.85f to 0.95f), line(0.2f to 0.5f, 0.72f to 0.5f))
        add("E", poly(0.85f to 0.05f, 0.2f to 0.05f, 0.2f to 0.5f, 0.72f to 0.5f, 0.2f to 0.5f, 0.2f to 0.95f, 0.85f to 0.95f))
        add("F", line(0.2f to 0.05f, 0.2f to 0.95f), line(0.2f to 0.05f, 0.85f to 0.05f), line(0.2f to 0.5f, 0.72f to 0.5f))
        add("F", poly(0.85f to 0.05f, 0.2f to 0.05f, 0.2f to 0.95f), line(0.2f to 0.5f, 0.72f to 0.5f))
        add("G", poly(0.85f to 0.2f, 0.65f to 0.05f, 0.35f to 0.05f, 0.15f to 0.3f, 0.15f to 0.7f, 0.35f to 0.95f, 0.65f to 0.95f, 0.85f to 0.8f, 0.85f to 0.55f, 0.55f to 0.55f))
        add("G", poly(0.85f to 0.2f, 0.65f to 0.05f, 0.35f to 0.05f, 0.15f to 0.3f, 0.15f to 0.7f, 0.35f to 0.95f, 0.65f to 0.95f, 0.85f to 0.8f, 0.85f to 0.55f), line(0.55f to 0.55f, 0.85f to 0.55f))
        add("H", line(0.18f to 0.05f, 0.18f to 0.95f), line(0.82f to 0.05f, 0.82f to 0.95f), line(0.18f to 0.5f, 0.82f to 0.5f))
        add("H", line(0.18f to 0.05f, 0.18f to 0.95f), poly(0.82f to 0.05f, 0.82f to 0.95f, 0.82f to 0.5f, 0.18f to 0.5f))
        add("I", line(0.5f to 0.05f, 0.5f to 0.95f))
        add("I", line(0.28f to 0.05f, 0.72f to 0.05f), line(0.5f to 0.05f, 0.5f to 0.95f), line(0.28f to 0.95f, 0.72f to 0.95f))
        add("J", poly(0.68f to 0.05f, 0.68f to 0.75f, 0.55f to 0.93f, 0.3f to 0.95f, 0.12f to 0.8f))
        add("J", line(0.3f to 0.05f, 0.85f to 0.05f), poly(0.68f to 0.05f, 0.68f to 0.75f, 0.55f to 0.93f, 0.3f to 0.95f, 0.12f to 0.8f))
        add("K", line(0.2f to 0.05f, 0.2f to 0.95f), line(0.85f to 0.05f, 0.2f to 0.55f), line(0.35f to 0.45f, 0.88f to 0.95f))
        add("K", line(0.2f to 0.05f, 0.2f to 0.95f), poly(0.85f to 0.05f, 0.2f to 0.55f, 0.88f to 0.95f))
        add("L", line(0.2f to 0.05f, 0.2f to 0.95f), line(0.2f to 0.95f, 0.88f to 0.95f))
        add("L", poly(0.2f to 0.05f, 0.2f to 0.95f, 0.88f to 0.95f))
        add("M", poly(0.08f to 0.95f, 0.08f to 0.05f, 0.5f to 0.55f, 0.92f to 0.05f, 0.92f to 0.95f))
        add("N", poly(0.1f to 0.95f, 0.1f to 0.05f, 0.9f to 0.95f, 0.9f to 0.05f))
        add("N", line(0.1f to 0.95f, 0.1f to 0.05f), line(0.1f to 0.05f, 0.9f to 0.95f), line(0.9f to 0.95f, 0.9f to 0.05f))
        add("O", ellipse(0.5f, 0.5f, 0.28f, 0.46f))
        add("P", line(0.2f to 0.05f, 0.2f to 0.95f), poly(0.2f to 0.05f, 0.6f to 0.05f, 0.85f to 0.18f, 0.85f to 0.4f, 0.6f to 0.52f, 0.2f to 0.52f))
        add("P", poly(0.2f to 0.05f, 0.2f to 0.95f), poly(0.2f to 0.05f, 0.6f to 0.05f, 0.85f to 0.18f, 0.85f to 0.4f, 0.6f to 0.52f, 0.2f to 0.52f))
        add("Q", ellipse(0.5f, 0.48f, 0.28f, 0.44f), line(0.6f to 0.68f, 0.9f to 0.98f))
        add("Q", ellipse(0.5f, 0.48f, 0.28f, 0.44f), line(0.6f to 0.68f, 0.9f to 0.98f))
        add("R", line(0.2f to 0.05f, 0.2f to 0.95f), poly(0.2f to 0.05f, 0.6f to 0.05f, 0.85f to 0.18f, 0.85f to 0.4f, 0.6f to 0.52f, 0.2f to 0.52f), line(0.45f to 0.52f, 0.88f to 0.95f))
        add("R", line(0.2f to 0.05f, 0.2f to 0.95f), poly(0.2f to 0.05f, 0.6f to 0.05f, 0.85f to 0.18f, 0.85f to 0.4f, 0.6f to 0.52f, 0.2f to 0.52f, 0.45f to 0.52f, 0.88f to 0.95f))
        add("S", poly(0.82f to 0.18f, 0.6f to 0.04f, 0.3f to 0.06f, 0.18f to 0.25f, 0.35f to 0.45f, 0.65f to 0.55f, 0.82f to 0.72f, 0.7f to 0.92f, 0.4f to 0.96f, 0.16f to 0.84f))
        add("T", line(0.08f to 0.05f, 0.92f to 0.05f), line(0.5f to 0.05f, 0.5f to 0.95f))
        add("T", poly(0.08f to 0.05f, 0.92f to 0.05f), line(0.5f to 0.05f, 0.5f to 0.95f))
        add("T", line(0.5f to 0.05f, 0.5f to 0.95f), line(0.08f to 0.05f, 0.92f to 0.05f))
        add("U", poly(0.15f to 0.05f, 0.15f to 0.7f, 0.3f to 0.93f, 0.5f to 0.97f, 0.7f to 0.93f, 0.85f to 0.7f, 0.85f to 0.05f))
        add("V", poly(0.1f to 0.05f, 0.5f to 0.95f, 0.9f to 0.05f))
        add("W", poly(0.05f to 0.05f, 0.28f to 0.95f, 0.5f to 0.4f, 0.72f to 0.95f, 0.95f to 0.05f))
        add("X", line(0.1f to 0.05f, 0.9f to 0.95f), line(0.9f to 0.05f, 0.1f to 0.95f))
        add("X", line(0.9f to 0.05f, 0.1f to 0.95f), line(0.1f to 0.05f, 0.9f to 0.95f))
        add("Y", line(0.1f to 0.05f, 0.5f to 0.5f), poly(0.9f to 0.05f, 0.5f to 0.5f, 0.5f to 0.95f))
        add("Y", line(0.5f to 0.5f, 0.5f to 0.95f), poly(0.1f to 0.05f, 0.5f to 0.5f, 0.9f to 0.05f))
        add("Z", poly(0.12f to 0.05f, 0.88f to 0.05f, 0.12f to 0.95f, 0.88f to 0.95f))
        add("Z", line(0.12f to 0.05f, 0.88f to 0.05f), line(0.88f to 0.05f, 0.12f to 0.95f), line(0.12f to 0.95f, 0.88f to 0.95f))

        // Opérateurs mathématiques pour les expressions simples (12+3, 4-1, 2x3, 8/2).
        add("+", line(0.5f to 0.08f, 0.5f to 0.92f), line(0.08f to 0.5f, 0.92f to 0.5f))
        add("+", line(0.5f to 0.12f, 0.5f to 0.88f), line(0.12f to 0.5f, 0.88f to 0.5f))
        add("-", line(0.1f to 0.5f, 0.9f to 0.5f))
        add("-", line(0.18f to 0.5f, 0.82f to 0.5f))
        add("=", line(0.1f to 0.35f, 0.9f to 0.35f), line(0.1f to 0.65f, 0.9f to 0.65f))
        add("=", line(0.14f to 0.32f, 0.86f to 0.32f), line(0.14f to 0.68f, 0.86f to 0.68f))
        add("/", line(0.78f to 0.05f, 0.22f to 0.95f))
        add("(", poly(0.7f to 0.05f, 0.45f to 0.2f, 0.3f to 0.5f, 0.45f to 0.8f, 0.7f to 0.95f))
        add(")", poly(0.3f to 0.05f, 0.55f to 0.2f, 0.7f to 0.5f, 0.55f to 0.8f, 0.3f to 0.95f))
        // Point décimal, racine carrée et pourcentage pour les calculs manuscrits.
        add(".", ellipse(0.5f, 0.85f, 0.05f, 0.06f, 12))
        add("√", poly(0.05f to 0.55f, 0.22f to 0.38f, 0.45f to 0.95f, 0.62f to 0.06f, 0.96f to 0.06f))
        add("√", poly(0.08f to 0.58f, 0.25f to 0.42f, 0.45f to 0.92f, 0.65f to 0.08f, 0.94f to 0.08f))
        add("%", ellipse(0.28f, 0.28f, 0.16f, 0.18f), ellipse(0.72f, 0.74f, 0.16f, 0.18f), line(0.78f to 0.06f, 0.22f to 0.94f))
        add("%", line(0.78f to 0.06f, 0.22f to 0.94f), ellipse(0.28f, 0.28f, 0.16f, 0.18f), ellipse(0.72f, 0.74f, 0.16f, 0.18f))
        g
    }

    /**
     * Modèles de minuscules (a-z), séparés des majuscules pour ne pas casser la reconnaissance
     * des majuscules et des chiffres. Chaque lettre utilise un tracé simplifié proche de
     * l'écriture manuscrite courante.
     */
    private val lowercaseTemplates: Map<String, List<Gesture>> by lazy {
        val g = HashMap<String, MutableList<Gesture>>()
        fun add(ch: String, vararg strokes: Stroke) {
            g.getOrPut(ch) { ArrayList() }.add(strokes.toList())
        }

        add("a", ellipse(0.48f, 0.6f, 0.26f, 0.3f), line(0.74f to 0.36f, 0.74f to 0.94f))
        add("a", poly(0.72f to 0.38f, 0.72f to 0.94f), ellipse(0.48f, 0.6f, 0.26f, 0.3f))
        add("b", line(0.24f to 0.05f, 0.24f to 0.95f), ellipse(0.52f, 0.66f, 0.26f, 0.27f))
        add("b", line(0.24f to 0.05f, 0.24f to 0.95f), poly(0.24f to 0.48f, 0.48f to 0.38f, 0.72f to 0.48f, 0.78f to 0.68f, 0.68f to 0.88f, 0.46f to 0.94f, 0.24f to 0.86f))
        add("c", poly(0.78f to 0.42f, 0.58f to 0.32f, 0.34f to 0.4f, 0.22f to 0.62f, 0.34f to 0.86f, 0.58f to 0.94f, 0.78f to 0.84f))
        add("d", ellipse(0.44f, 0.66f, 0.25f, 0.27f), line(0.72f to 0.05f, 0.72f to 0.95f))
        add("d", poly(0.72f to 0.05f, 0.72f to 0.95f), poly(0.72f to 0.46f, 0.5f to 0.38f, 0.28f to 0.46f, 0.2f to 0.66f, 0.3f to 0.88f, 0.52f to 0.94f, 0.72f to 0.84f))
        add("e", line(0.24f to 0.58f, 0.76f to 0.58f), poly(0.76f to 0.58f, 0.7f to 0.34f, 0.48f to 0.3f, 0.28f to 0.46f, 0.24f to 0.7f, 0.4f to 0.9f, 0.68f to 0.92f, 0.8f to 0.82f))
        add("e", poly(0.26f to 0.58f, 0.28f to 0.36f, 0.5f to 0.28f, 0.72f to 0.4f, 0.76f to 0.58f, 0.72f to 0.84f, 0.5f to 0.94f, 0.28f to 0.84f, 0.26f to 0.58f))
        add("f", poly(0.74f to 0.08f, 0.48f to 0.08f, 0.36f to 0.22f, 0.34f to 0.95f), line(0.14f to 0.44f, 0.68f to 0.44f))
        add("g", ellipse(0.44f, 0.4f, 0.25f, 0.25f), poly(0.7f to 0.18f, 0.7f to 0.74f, 0.64f to 0.96f, 0.38f to 0.98f, 0.22f to 0.88f))
        add("g", poly(0.7f to 0.18f, 0.7f to 0.74f, 0.64f to 0.96f, 0.38f to 0.98f, 0.22f to 0.88f), ellipse(0.44f, 0.4f, 0.25f, 0.25f))
        add("h", line(0.24f to 0.05f, 0.24f to 0.95f), poly(0.24f to 0.56f, 0.42f to 0.36f, 0.62f to 0.36f, 0.74f to 0.52f, 0.74f to 0.95f))
        add("i", line(0.5f to 0.34f, 0.5f to 0.95f), ellipse(0.5f, 0.08f, 0.05f, 0.05f, 10))
        add("j", line(0.58f to 0.34f, 0.58f to 0.82f), poly(0.58f to 0.82f, 0.5f to 0.96f, 0.28f to 0.94f), ellipse(0.58f, 0.08f, 0.05f, 0.05f, 10))
        add("k", line(0.24f to 0.05f, 0.24f to 0.95f), line(0.72f to 0.36f, 0.28f to 0.64f), line(0.38f to 0.56f, 0.8f to 0.95f))
        add("l", line(0.5f to 0.05f, 0.5f to 0.95f))
        add("m", poly(0.12f to 0.95f, 0.12f to 0.4f, 0.28f to 0.34f, 0.38f to 0.48f, 0.38f to 0.95f), poly(0.38f to 0.5f, 0.52f to 0.34f, 0.66f to 0.4f, 0.74f to 0.58f, 0.74f to 0.95f))
        add("n", poly(0.24f to 0.95f, 0.24f to 0.38f, 0.44f to 0.34f, 0.66f to 0.42f, 0.74f to 0.6f, 0.74f to 0.95f))
        add("o", ellipse(0.5f, 0.62f, 0.26f, 0.32f))
        add("p", line(0.24f to 0.38f, 0.24f to 0.98f), ellipse(0.52f, 0.62f, 0.27f, 0.26f))
        add("q", ellipse(0.48f, 0.62f, 0.27f, 0.26f), line(0.75f to 0.38f, 0.75f to 0.98f))
        add("r", line(0.28f to 0.38f, 0.28f to 0.95f), poly(0.28f to 0.56f, 0.44f to 0.36f, 0.64f to 0.36f, 0.74f to 0.48f))
        add("s", poly(0.76f to 0.42f, 0.56f to 0.32f, 0.32f to 0.4f, 0.3f to 0.54f, 0.56f to 0.65f, 0.72f to 0.76f, 0.68f to 0.9f, 0.44f to 0.94f, 0.24f to 0.82f))
        add("t", line(0.42f to 0.08f, 0.42f to 0.8f), poly(0.42f to 0.8f, 0.56f to 0.94f, 0.76f to 0.88f), line(0.16f to 0.38f, 0.72f to 0.38f))
        add("t", line(0.42f to 0.08f, 0.42f to 0.94f), line(0.16f to 0.38f, 0.72f to 0.38f))
        add("u", poly(0.24f to 0.38f, 0.24f to 0.72f, 0.36f to 0.9f, 0.56f to 0.94f, 0.72f to 0.8f, 0.72f to 0.38f), line(0.72f to 0.38f, 0.72f to 0.95f))
        add("u", poly(0.24f to 0.38f, 0.24f to 0.72f, 0.36f to 0.9f, 0.56f to 0.94f, 0.74f to 0.78f, 0.74f to 0.38f))
        add("v", poly(0.2f to 0.38f, 0.5f to 0.95f, 0.8f to 0.38f))
        add("w", poly(0.12f to 0.38f, 0.3f to 0.95f, 0.5f to 0.56f, 0.7f to 0.95f, 0.88f to 0.38f))
        add("x", line(0.2f to 0.38f, 0.8f to 0.95f), line(0.8f to 0.38f, 0.2f to 0.95f))
        add("y", poly(0.2f to 0.38f, 0.5f to 0.82f), poly(0.8f to 0.38f, 0.5f to 0.82f, 0.38f to 0.98f, 0.2f to 0.92f))
        add("z", poly(0.2f to 0.38f, 0.8f to 0.38f, 0.2f to 0.92f, 0.8f to 0.92f))

        // Lettres turques minuscules accentuées : ç, ğ, ı, ö, ş, ü.
        add("ç",
            poly(0.78f to 0.32f, 0.58f to 0.22f, 0.34f to 0.3f, 0.22f to 0.52f, 0.34f to 0.74f, 0.58f to 0.82f, 0.78f to 0.72f),
            poly(0.42f to 0.82f, 0.58f to 0.96f, 0.7f to 0.88f))
        add("ğ",
            ellipse(0.44f, 0.48f, 0.25f, 0.22f),
            poly(0.7f to 0.24f, 0.7f to 0.74f, 0.64f to 0.96f, 0.38f to 0.98f, 0.22f to 0.88f),
            poly(0.32f to 0.05f, 0.46f to 0.12f, 0.6f to 0.05f))
        add("ı", line(0.5f to 0.34f, 0.5f to 0.95f))
        add("ö",
            ellipse(0.5f, 0.64f, 0.26f, 0.28f),
            ellipse(0.34f, 0.14f, 0.045f, 0.045f, 8),
            ellipse(0.66f, 0.14f, 0.045f, 0.045f, 8))
        add("ş",
            poly(0.76f to 0.38f, 0.56f to 0.28f, 0.32f to 0.36f, 0.3f to 0.52f, 0.56f to 0.64f, 0.72f to 0.76f, 0.68f to 0.88f, 0.44f to 0.92f, 0.24f to 0.8f),
            poly(0.42f to 0.86f, 0.58f to 0.97f, 0.7f to 0.9f))
        add("ü",
            poly(0.24f to 0.38f, 0.24f to 0.72f, 0.36f to 0.9f, 0.56f to 0.94f, 0.72f to 0.8f, 0.72f to 0.38f),
            line(0.72f to 0.38f, 0.72f to 0.95f),
            ellipse(0.34f, 0.14f, 0.045f, 0.045f, 8),
            ellipse(0.62f, 0.14f, 0.045f, 0.045f, 8))
        g
    }

    // --- Traitement des tracés ---

    private fun resample(points: List<Pt>, n: Int): List<Pt> {
        if (points.isEmpty()) return emptyList()
        if (points.size == 1) return List(n) { points[0] }
        val out = ArrayList<Pt>(n)
        val cumulative = FloatArray(points.size)
        for (i in 1 until points.size) {
            val dx = points[i].first - points[i - 1].first
            val dy = points[i].second - points[i - 1].second
            cumulative[i] = cumulative[i - 1] + kotlin.math.sqrt(dx * dx + dy * dy)
        }
        val total = cumulative.last()
        if (total <= 1e-6f) return List(n) { points[0] }
        val step = total / (n - 1)
        out.add(points[0])
        var segment = 1
        for (i in 1 until n - 1) {
            val target = i * step
            while (segment < points.size - 1 && cumulative[segment] < target) segment++
            val prev = cumulative[segment - 1]
            val segLen = cumulative[segment] - prev
            val t = if (segLen <= 1e-6f) 0f else (target - prev) / segLen
            out.add(
                (points[segment - 1].first + (points[segment].first - points[segment - 1].first) * t) to
                    (points[segment - 1].second + (points[segment].second - points[segment - 1].second) * t)
            )
        }
        out.add(points.last())
        return out
    }

    /** Rééchantillonne et normalise un geste (tous tracés confondus). */
    private fun normalize(strokes: Gesture): Gesture {
        val resampled = strokes.filter { it.isNotEmpty() }.map { resample(it, POINTS_PER_STROKE) }
        if (resampled.isEmpty()) return emptyList()
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (s in resampled) for (p in s) {
            if (p.first < minX) minX = p.first
            if (p.first > maxX) maxX = p.first
            if (p.second < minY) minY = p.second
            if (p.second > maxY) maxY = p.second
        }
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val scale = maxOf(maxX - minX, maxY - minY, 1e-3f)
        return resampled.map { s -> s.map { p -> ((p.first - cx) / scale) to ((p.second - cy) / scale) } }
    }

    /** Normalisation indépendante des deux axes : tolère un tracé plus ou moins étiré. */
    private fun normalizeAxes(strokes: Gesture): Gesture {
        val resampled = strokes.filter { it.isNotEmpty() }.map { resample(it, POINTS_PER_STROKE) }
        if (resampled.isEmpty()) return emptyList()
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (s in resampled) for (p in s) {
            if (p.first < minX) minX = p.first
            if (p.first > maxX) maxX = p.first
            if (p.second < minY) minY = p.second
            if (p.second > maxY) maxY = p.second
        }
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val sx = maxOf(maxX - minX, 1e-3f)
        val sy = maxOf(maxY - minY, 1e-3f)
        return resampled.map { s -> s.map { p -> ((p.first - cx) / sx) to ((p.second - cy) / sy) } }
    }

    private fun cloudDistance(a: List<Pt>, b: List<Pt>): Float {
        if (a.isEmpty() || b.isEmpty()) return 1f
        var total = 0f
        for (p in a) {
            var best = Float.MAX_VALUE
            for (q in b) {
                val dx = p.first - q.first
                val dy = p.second - q.second
                val d = dx * dx + dy * dy
                if (d < best) best = d
            }
            total += kotlin.math.sqrt(best)
        }
        return total / a.size
    }

    private fun gestureDistance(a: Gesture, b: Gesture): Float {
        if (a.size == b.size) {
            val perm = IntArray(b.size) { it }
            var best = Float.MAX_VALUE
            fun search(k: Int, acc: Float) {
                if (acc >= best) return
                if (k == a.size) {
                    best = acc
                    return
                }
                val used = BooleanArray(b.size)
                for (i in 0 until k) used[perm[i]] = true
                for (j in 0 until b.size) {
                    if (used[j]) continue
                    perm[k] = j
                    val d1 = cloudDistance(a[k], b[j])
                    val d2 = cloudDistance(b[j], a[k])
                    search(k + 1, acc + (d1 + d2) / 2f)
                }
            }
            search(0, 0f)
            return best / a.size
        }
        val flatA = a.flatten()
        val flatB = b.flatten()
        return (cloudDistance(flatA, flatB) + cloudDistance(flatB, flatA)) / 2f
    }

    private fun recognizeAgainst(
        gesture: Gesture,
        source: Map<String, List<Gesture>>,
        maxResults: Int
    ): List<Recognition> {
        val results = ArrayList<Recognition>()
        for ((ch, variants) in source) {
            var bestDist = Float.MAX_VALUE
            for (variant in variants) {
                val tmpl = normalize(variant)
                val d = gestureDistance(gesture, tmpl)
                val axes = gestureDistance(normalizeAxes(gesture), normalizeAxes(variant))
                val best = if (axes < d) axes else d
                if (best < bestDist) bestDist = best
            }
            val score = (1f - bestDist * 2f).coerceIn(0f, 1f)
            if (score >= MIN_SCORE) results.add(Recognition(ch, score))
        }
        return results
            .sortedWith(
                compareByDescending<Recognition> { it.score }
                    .thenByDescending { it.text[0].isLetter() }
                    .thenBy { it.text }
            )
            .take(maxResults)
    }

    // --- Accents turciques (diacritiques) ---

    private data class Diacritics(
        val base: Gesture,
        val topDots: Int,
        val topMark: Boolean,
        val cedilla: Boolean
    ) {
        val hasTop: Boolean get() = topDots > 0 || topMark
        val hasAny: Boolean get() = hasTop || cedilla
    }

    private fun bounds(stroke: Stroke): FloatArray? {
        if (stroke.isEmpty()) return null
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in stroke) {
            if (p.first < minX) minX = p.first
            if (p.first > maxX) maxX = p.first
            if (p.second < minY) minY = p.second
            if (p.second > maxY) maxY = p.second
        }
        return floatArrayOf(minX, minY, maxX, maxY)
    }

    /**
     * Sépare les petites marques (points du ö/ü, brève du ğ, cédille du ç/ş) du corps
     * de la lettre. Sans marque, le corps reste le tracé complet.
     */
    private fun analyzeDiacritics(strokes: Gesture): Diacritics {
        val valid = strokes.filter { it.isNotEmpty() }
        if (valid.isEmpty()) return Diacritics(emptyList(), 0, false, false)
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (s in valid) {
            val b = bounds(s) ?: continue
            if (b[0] < minX) minX = b[0]
            if (b[1] < minY) minY = b[1]
            if (b[2] > maxX) maxX = b[2]
            if (b[3] > maxY) maxY = b[3]
        }
        val totalW = (maxX - minX).coerceAtLeast(1e-3f)
        val totalH = (maxY - minY).coerceAtLeast(1e-3f)
        val span = maxOf(totalW, totalH)
        val base = ArrayList<Stroke>()
        var topDots = 0
        var topMark = false
        var cedilla = false
        for (s in valid) {
            val b = bounds(s) ?: continue
            val sw = b[2] - b[0]
            val sh = b[3] - b[1]
            val cy = (b[1] + b[3]) / 2f
            val small = maxOf(sw, sh) <= 0.32f * span
            if (small && cy < minY + 0.34f * totalH) {
                val isDot = sw <= 0.16f * span && sh <= 0.16f * span
                if (isDot) topDots++ else topMark = true
            } else if (small && cy > minY + 0.68f * totalH && sw <= 0.45f * span && sh <= 0.3f * span) {
                cedilla = true
            } else {
                base.add(s)
            }
        }
        if (base.isEmpty()) return Diacritics(valid, 0, false, false)
        return Diacritics(base, topDots, topMark, cedilla)
    }

    /** Transforme une lettre de base en lettre turque accentuée selon les marques trouvées. */
    private fun mapTurkic(base: String, d: Diacritics): String? = when (base) {
        "c" -> if (d.cedilla) "ç" else null
        "s" -> if (d.cedilla) "ş" else null
        "o" -> if (d.topDots >= 2) "ö" else null
        "u" -> if (d.topDots >= 2) "ü" else null
        "g" -> if (d.topMark || d.topDots >= 1) "ğ" else null
        "i" -> if (!d.hasTop) "ı" else null
        else -> null
    }

    private val turkicLowercase = setOf("ç", "ğ", "ı", "ö", "ş", "ü")

    /**
     * Reconnaît un caractère à partir des tracés du doigt.
     * Retourne les meilleures correspondances triées (score entre 0 et 1).
     * [lowercase] = true ajoute les modèles de minuscules (a-z), les lettres turques
     * accentuées (ç, ğ, ı, ö, ş, ü) et renvoie les lettres en minuscules.
     */
    fun recognize(
        strokes: List<List<Pair<Float, Float>>>,
        maxResults: Int = 3,
        lowercase: Boolean = false
    ): List<Recognition> {
        val gesture = normalize(strokes)
        if (gesture.isEmpty()) return emptyList()
        if (!lowercase) return recognizeAgainst(gesture, templates, maxResults)
        val combined = HashMap<String, MutableList<Gesture>>()
        lowercaseTemplates.forEach { (ch, variants) ->
            combined.getOrPut(ch) { ArrayList() }.addAll(variants)
        }
        // Les majuscules restent acceptées en mode minuscules : elles sont rendues en minuscules.
        templates.forEach { (ch, variants) ->
            val key = ch.lowercase()
            if (key.length == 1 && key[0] in 'a'..'z') {
                combined.getOrPut(key) { ArrayList() }.addAll(variants)
            }
        }
        val diacritics = analyzeDiacritics(strokes)
        val original = recognizeAgainst(gesture, combined, maxResults + 2)
        val baseResults = if (diacritics.hasAny && diacritics.base.isNotEmpty()) {
            val baseGesture = normalize(diacritics.base)
            if (baseGesture.isEmpty()) emptyList() else recognizeAgainst(baseGesture, combined, maxResults + 2)
        } else {
            emptyList()
        }
        val merged = ArrayList<Recognition>()
        for (r in original + baseResults) {
            val mapped = mapTurkic(r.text, diacritics) ?: r.text
            // Petit bonus seulement : un accent ne doit pas faire gagner une lettre
            // dont le tracé de base est moins bon (ex. « a » reconnu « ı »).
            val score = if (mapped != r.text) (r.score + 0.05f).coerceAtMost(1f) else r.score
            merged.add(Recognition(mapped, score))
        }
        return merged
            .distinctBy { it.text }
            .sortedWith(
                compareByDescending<Recognition> { it.score }
                    .thenByDescending { it.text in turkicLowercase }
                    .thenByDescending { it.text[0].isLetter() }
                    .thenBy { it.text }
            )
            .take(maxResults)
    }

    /** Meilleur résultat, ou null si le tracé ne ressemble à aucun modèle. */
    fun recognizeBest(strokes: List<List<Pair<Float, Float>>>, lowercase: Boolean = false): String? =
        recognize(strokes, 1, lowercase).firstOrNull()?.text

    // --- Ligne de plusieurs caractères ---

    /** Boîte englobante d'un trait : (minX, maxX, moyenneY). */
    private data class StrokeBox(val minX: Float, val maxX: Float, val avgY: Float)

    private fun box(stroke: Stroke): StrokeBox? {
        if (stroke.isEmpty()) return null
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var sumY = 0f
        for (p in stroke) {
            if (p.first < minX) minX = p.first
            if (p.first > maxX) maxX = p.first
            sumY += p.second
        }
        return StrokeBox(minX, maxX, sumY / stroke.size)
    }

    /**
     * Découpe des tracés en groupes de caractères, de gauche à droite.
     *
     * Les traits sont triés par bord gauche. Un trait rejoint le caractère courant s'il
     * commence avant la fin du caractère courant, ou juste après (espace inférieur au seuil).
     * Le seuil s'adapte à la taille de l'écriture : 45 % de la plus petite dimension moyenne
     * d'un trait, avec un minimum de 10 pixels. Les tirets du i ou les barres du T restent
     * ainsi dans le même caractère.
     *
     * Fonction pure, testable sans Android.
     */
    fun segmentStrokes(strokes: List<List<Pair<Float, Float>>>): List<List<List<Pair<Float, Float>>>> {
        val valid = strokes.filter { it.isNotEmpty() }
        if (valid.isEmpty()) return emptyList()
        val boxes = valid.map { box(it)!! }
        val avgWidth = boxes.map { it.maxX - it.minX }.average().toFloat()
        var globalMinY = Float.MAX_VALUE
        var globalMaxY = -Float.MAX_VALUE
        for (s in valid) for (p in s) {
            if (p.second < globalMinY) globalMinY = p.second
            if (p.second > globalMaxY) globalMaxY = p.second
        }
        val avgHeight = (globalMaxY - globalMinY).coerceAtLeast(1f)
        val threshold = maxOf(10f, 0.45f * minOf(avgWidth, avgHeight))

        val order = valid.indices.sortedWith(compareBy<Int> { boxes[it].minX }.thenBy { boxes[it].avgY })
        val groups = ArrayList<MutableList<List<Pair<Float, Float>>>>()
        var currentMaxX = Float.NEGATIVE_INFINITY
        for (idx in order) {
            val b = boxes[idx]
            if (groups.isEmpty() || b.minX > currentMaxX + threshold) {
                groups.add(ArrayList())
                groups.last().add(valid[idx])
                currentMaxX = b.maxX
            } else {
                groups.last().add(valid[idx])
                if (b.maxX > currentMaxX) currentMaxX = b.maxX
            }
        }
        return groups
    }

    /**
     * Reconnaît une ligne de caractères tracés côte à côte (au doigt ou au stylet).
     * Retourne le texte reconnu (lettres en minuscules, chiffres inchangés) ; les
     * caractères non reconnus sont ignorés.
     */
    fun recognizeLine(strokes: List<List<Pair<Float, Float>>>, lowercase: Boolean = true): String {
        val groups = segmentStrokes(strokes)
        if (groups.isEmpty()) return ""
        val sb = StringBuilder()
        for (group in groups) {
            val upper = recognize(group, 1).firstOrNull()
            val chosen = if (lowercase) {
                val lower = recognize(group, 1, lowercase = true).firstOrNull()
                val turkic = lower?.text in turkicLowercase
                if (lower != null && (turkic || upper == null || lower.score > upper.score + 0.02f)) lower.text
                else upper?.text
            } else {
                upper?.text
            } ?: continue
            sb.append(if (lowercase) chosen.lowercase() else chosen)
        }
        return sb.toString()
    }

    /**
     * Variante avec indices des groupes : chaque élément associe le texte reconnu
     * (ou null) au groupe de tracés, pour l'affichage ou la correction manuelle.
     */
    fun recognizeLineDetailed(
        strokes: List<List<Pair<Float, Float>>>,
        lowercase: Boolean = false
    ): List<String?> =
        segmentStrokes(strokes).map { group ->
            if (lowercase) recognize(group, 1, lowercase = true).firstOrNull()?.text
            else recognize(group, 1).firstOrNull()?.text
        }

    // --- Formes simples (schémas / diagrammes) ---

    private fun distance(a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val dx = a.first - b.first
        val dy = a.second - b.second
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun strokeLength(s: Stroke): Float {
        var total = 0f
        for (i in 1 until s.size) total += distance(s[i - 1], s[i])
        return total
    }

    private fun isClosedShape(strokes: List<Stroke>, diag: Float): Boolean {
        if (strokes.isEmpty()) return false
        if (strokes.size == 1) {
            val s = strokes[0]
            if (s.size < 2) return false
            return distance(s.first(), s.last()) <= 0.2f * diag && strokeLength(s) >= 0.4f * diag
        }
        val ends = strokes.filter { it.size >= 2 }.flatMap { listOf(it.first(), it.last()) }
        if (ends.size < 4) return false
        val tol = 0.2f * diag
        for (i in ends.indices) {
            var hasPartner = false
            for (j in ends.indices) {
                if (i != j && distance(ends[i], ends[j]) <= tol) {
                    hasPartner = true
                    break
                }
            }
            if (!hasPartner) return false
        }
        return true
    }

    private fun convexHull(points: List<Pt>): List<Pt> {
        if (points.size <= 2) return points
        val sorted = points.distinct().sortedWith(compareBy<Pt> { it.first }.thenBy { it.second })
        if (sorted.size <= 2) return sorted
        fun cross(o: Pt, a: Pt, b: Pt): Float =
            (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
        val lower = ArrayList<Pt>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) lower.removeAt(lower.size - 1)
            lower.add(p)
        }
        val upper = ArrayList<Pt>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) upper.removeAt(upper.size - 1)
            upper.add(p)
        }
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }

    /** Simplification Ramer-Douglas-Peucker d'une polyligne (garde les sommets utiles). */
    private fun simplify(points: List<Pt>, epsilon: Float): List<Pt> {
        if (points.size <= 2) return points
        val start = points.first()
        val end = points.last()
        val dx = end.first - start.first
        val dy = end.second - start.second
        val len = kotlin.math.sqrt(dx * dx + dy * dy)
        var maxDist = -1f
        var index = 0
        for (i in 1 until points.size - 1) {
            val p = points[i]
            val d = if (len < 1e-6f) {
                distance(start, p)
            } else {
                kotlin.math.abs(dy * p.first - dx * p.second + end.first * start.second - end.second * start.first) / len
            }
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        if (maxDist <= epsilon) return listOf(start, end)
        val left = simplify(points.subList(0, index + 1), epsilon)
        val right = simplify(points.subList(index, points.size), epsilon)
        return left.dropLast(1) + right
    }

    /**
     * Reconnaît une forme géométrique simple à partir des tracés :
     * "line", "circle" (cercle ou ovale), "rectangle" (quadrilatère fermé) ou "triangle".
     * Retourne null si le tracé ne forme pas une forme fermée reconnaissable.
     */
    fun recognizeShape(strokes: List<List<Pair<Float, Float>>>): String? {
        val valid = strokes.filter { it.size >= 2 }
        if (valid.isEmpty()) return null
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var totalLength = 0f
        for (s in valid) {
            totalLength += strokeLength(s)
            for (p in s) {
                if (p.first < minX) minX = p.first
                if (p.first > maxX) maxX = p.first
                if (p.second < minY) minY = p.second
                if (p.second > maxY) maxY = p.second
            }
        }
        val width = maxX - minX
        val height = maxY - minY
        val diag = kotlin.math.sqrt(width * width + height * height)
        if (diag < 1e-3f || totalLength < 1e-2f) return null

        // Ligne : un seul tracé ouvert presque droit.
        if (valid.size == 1) {
            val s = valid[0]
            val sLen = strokeLength(s)
            val chord = distance(s.first(), s.last())
            if (sLen > 0f && chord > 0.15f * diag && chord / sLen >= 0.88f) return "line"
        }

        if (!isClosedShape(valid, diag)) return null

        // Cercle / ovale : un seul tracé fermé, points à distance régulière du centre.
        if (valid.size == 1) {
            val pts = resample(valid[0], 24)
            val cx = pts.sumOf { it.first.toDouble() }.toFloat() / pts.size
            val cy = pts.sumOf { it.second.toDouble() }.toFloat() / pts.size
            val radii = pts.map { distance(it, cx to cy) }
            val mean = radii.sum() / radii.size
            if (mean > 0f) {
                val variance = radii.sumOf { v -> ((v - mean) * (v - mean)).toDouble() } / radii.size
                val cv = kotlin.math.sqrt(variance).toFloat() / mean
                val aspect = if (height > 1e-3f) width / height else 0f
                if (cv <= 0.22f && aspect in 0.5f..2f) return "circle"
            }
        }

        // Polygone : enveloppe convexe simplifiée, 3 sommets = triangle, 4 = rectangle.
        val hull = convexHull(valid.flatten())
        if (hull.size >= 3) {
            val simplified = simplify(hull + hull.first(), 0.07f * diag).dropLast(1).distinct()
            when (simplified.size) {
                3 -> return "triangle"
                4 -> return "rectangle"
            }
        }
        return null
    }

    // --- Calcul d'expressions simples reconnues ---

    private class ExprParser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val value = expression()
            if (pos != s.length) throw IllegalArgumentException("reste")
            return value
        }

        private fun expression(): Double {
            var value = term()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; value += term() }
                    '-' -> { pos++; value -= term() }
                    else -> break
                }
            }
            return value
        }

        private fun term(): Double {
            var value = factor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; value *= factor() }
                    '/' -> {
                        pos++
                        val d = factor()
                        if (d == 0.0) throw ArithmeticException("division par zéro")
                        value /= d
                    }
                    else -> break
                }
            }
            return value
        }

        private fun factor(): Double {
            if (pos < s.length && s[pos] == '-') { pos++; return -factor() }
            if (pos < s.length && s[pos] == '+') { pos++; return factor() }
            if (pos < s.length && s[pos] == '√') {
                pos++
                val value = factor()
                if (value < 0.0) throw ArithmeticException("racine négative")
                return kotlin.math.sqrt(value) * percentIfNeeded()
            }
            if (pos < s.length && s[pos] == '(') {
                pos++
                val value = expression()
                if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("parenthèse")
                pos++
                return value * percentIfNeeded()
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (pos == start) throw IllegalArgumentException("nombre")
            return s.substring(start, pos).toDouble() * percentIfNeeded()
        }

        /** Un signe « % » après un nombre, une parenthèse ou une racine divise la valeur par 100. */
        private fun percentIfNeeded(): Double {
            var value = 1.0
            while (pos < s.length && s[pos] == '%') {
                pos++
                value /= 100.0
            }
            return value
        }
    }

    /**
     * Évalue une expression arithmétique reconnue : chiffres, + - * / x, parenthèses,
     * décimales, racine carrée (√) et pourcentages (%). Retourne le résultat formaté,
     * ou null si ce n'est pas une expression valide.
     */
    fun evaluateExpression(text: String): String? {
        val clean = text.trim().replace(" ", "").replace("×", "*").replace("÷", "/").lowercase()
        if (clean.isEmpty() || clean.length > 64) return null
        if (clean.any { it !in "0123456789+-*/()x.√%" }) return null
        val expr = clean.replace('x', '*')
        if (expr.none { it.isDigit() }) return null
        val hasBinaryMinus = expr.indexOf('-') > 0
        val hasOtherOp = expr.any { it == '+' || it == '*' || it == '/' || it == '%' || it == '√' }
        if (!hasOtherOp && !hasBinaryMinus) return null
        val value = runCatching { ExprParser(expr).parse() }.getOrNull() ?: return null
        if (!value.isFinite() || kotlin.math.abs(value) > 1e15) return null
        val rounded = Math.round(value * 1_000_000.0) / 1_000_000.0
        return if (rounded == Math.floor(rounded) && kotlin.math.abs(rounded) < 9e15) {
            rounded.toLong().toString()
        } else {
            java.math.BigDecimal.valueOf(rounded).stripTrailingZeros().toPlainString()
        }
    }
}
