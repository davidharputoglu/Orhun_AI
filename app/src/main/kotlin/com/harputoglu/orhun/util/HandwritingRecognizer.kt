package com.harputoglu.orhun.util

/**
 * Reconnaissance d'écriture manuscrite hors ligne (chiffres 0-9 et lettres A-Z).
 * Un caractère à la fois ([recognize], [recognizeBest]) ou toute une ligne de caractères
 * tracés côte à côte ([recognizeLine]) : les tracés sont alors découpés en caractères
 * selon les espaces horizontaux, puis chaque caractère est reconnu séparément.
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

    /**
     * Reconnaît un caractère à partir des tracés du doigt.
     * Retourne les meilleures correspondances triées (score entre 0 et 1).
     */
    fun recognize(strokes: List<List<Pair<Float, Float>>>, maxResults: Int = 3): List<Recognition> {
        val gesture = normalize(strokes)
        if (gesture.isEmpty()) return emptyList()
        val results = ArrayList<Recognition>()
        for ((ch, variants) in templates) {
            var bestDist = Float.MAX_VALUE
            for (variant in variants) {
                val tmpl = normalize(variant)
                val d = gestureDistance(gesture, tmpl)
                if (d < bestDist) bestDist = d
            }
            val score = (1f - bestDist * 2f).coerceIn(0f, 1f)
            if (score >= MIN_SCORE) results.add(Recognition(ch, score))
        }
        // Préférer les lettres aux chiffres en cas d'égalité (formes identiques 0/O, 1/I, 5/S, 2/Z).
        return results
            .sortedWith(compareByDescending<Recognition> { it.score }.thenByDescending { it.text[0].isLetter() })
            .take(maxResults)
    }

    /** Meilleur résultat, ou null si le tracé ne ressemble à aucun modèle. */
    fun recognizeBest(strokes: List<List<Pair<Float, Float>>>): String? =
        recognize(strokes, 1).firstOrNull()?.text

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
            val best = recognizeBest(group) ?: continue
            sb.append(if (lowercase) best.lowercase() else best)
        }
        return sb.toString()
    }

    /**
     * Variante avec indices des groupes : chaque élément associe le texte reconnu
     * (ou null) au groupe de tracés, pour l'affichage ou la correction manuelle.
     */
    fun recognizeLineDetailed(strokes: List<List<Pair<Float, Float>>>): List<String?> =
        segmentStrokes(strokes).map { group -> recognizeBest(group) }
}
