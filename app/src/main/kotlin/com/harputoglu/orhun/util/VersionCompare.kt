package com.harputoglu.orhun.util

/** Type d'une ligne dans une comparaison de versions. */
enum class DiffKind { SAME, ADDED, REMOVED }

/** Ligne du diff : [kind] indique si elle est commune, ajoutée ou supprimée. */
data class DiffLine(val kind: DiffKind, val text: String)

/**
 * Comparaison simple ligne par ligne entre une ancienne version et la version actuelle.
 * Utilise la plus longue sous-séquence commune (LCS) pour aligner les lignes.
 * Fonctions pures, testées en JVM.
 */
object VersionCompare {
    private const val MAX_LINES = 800

    fun diff(oldText: String, newText: String): List<DiffLine> {
        val oldLines = splitLines(oldText)
        val newLines = splitLines(newText)
        if (oldLines.isEmpty() && newLines.isEmpty()) return emptyList()
        if (oldLines.size > MAX_LINES || newLines.size > MAX_LINES) {
            // Texte très long : comparaison rapide sans matrice LCS.
            return oldLines.map { DiffLine(DiffKind.REMOVED, it) } +
                newLines.map { DiffLine(DiffKind.ADDED, it) }
        }
        val n = oldLines.size
        val m = newLines.size
        val lcs = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                lcs[i][j] = if (oldLines[i] == newLines[j]) {
                    lcs[i + 1][j + 1] + 1
                } else {
                    maxOf(lcs[i + 1][j], lcs[i][j + 1])
                }
            }
        }
        val out = ArrayList<DiffLine>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                oldLines[i] == newLines[j] -> {
                    out.add(DiffLine(DiffKind.SAME, oldLines[i]))
                    i++
                    j++
                }
                lcs[i + 1][j] >= lcs[i][j + 1] -> {
                    out.add(DiffLine(DiffKind.REMOVED, oldLines[i]))
                    i++
                }
                else -> {
                    out.add(DiffLine(DiffKind.ADDED, newLines[j]))
                    j++
                }
            }
        }
        while (i < n) {
            out.add(DiffLine(DiffKind.REMOVED, oldLines[i]))
            i++
        }
        while (j < m) {
            out.add(DiffLine(DiffKind.ADDED, newLines[j]))
            j++
        }
        return out
    }

    /** Découpe en lignes en ignorant un éventuel dernier saut de ligne. */
    fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        return normalized.split('\n').let { lines ->
            if (lines.isNotEmpty() && lines.last().isEmpty()) lines.dropLast(1) else lines
        }
    }

    data class Stats(val same: Int, val added: Int, val removed: Int)

    fun stats(diff: List<DiffLine>): Stats {
        var same = 0
        var added = 0
        var removed = 0
        for (line in diff) {
            when (line.kind) {
                DiffKind.SAME -> same++
                DiffKind.ADDED -> added++
                DiffKind.REMOVED -> removed++
            }
        }
        return Stats(same, added, removed)
    }

    /** Vrai si les deux textes ont exactement le même contenu. */
    fun isIdentical(oldText: String, newText: String): Boolean = oldText == newText
}
