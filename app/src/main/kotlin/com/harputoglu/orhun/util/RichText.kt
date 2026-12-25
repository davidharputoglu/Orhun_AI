package com.harputoglu.orhun.util

/**
 * Mini-formatage du texte des notes, sans dépendance Android (testable en JVM).
 *
 * Marqueurs reconnus :
 * - `**texte**` : gras
 * - `*texte*` : italique
 * - `__texte__` : souligné
 * - `{{r:texte}}`, `{{b:texte}}`, `{{g:texte}}`, `{{t:texte}}`, `{{a:texte}}`,
 *   `{{or:texte}}`, `{{vi:texte}}`, `{{ro:texte}}`, `{{ma:texte}}`, `{{gr:texte}}` :
 *   couleur rouge, bleue, verte, turquoise, aigue-marine, orange, violette, rose, marron, grise
 *
 * Les marqueurs sont retirés du texte affiché ; les styles sont représentés par des plages
 * ([RichSpan]) exprimées en indices du texte rendu. Un marqueur sans fermeture s'applique
 * jusqu'à la fin du texte. Les styles peuvent s'imbriquer.
 */
enum class RichStyle(val rgb: Int? = null) {
    BOLD,
    ITALIC,
    UNDERLINE,
    RED(0xD32F2F),
    BLUE(0x1976D2),
    GREEN(0x2E7D32),
    TURQUOISE(0x00A6A6),
    AQUAMARINE(0x3FB8A0),
    ORANGE(0xEF6C00),
    VIOLET(0x7B1FA2),
    ROSE(0xC2185B),
    BROWN(0x6D4C41),
    GRAY(0x616161);

    val argb: Int get() = 0xFF000000.toInt() or (rgb ?: 0)
}

data class RichSpan(val start: Int, val end: Int, val style: RichStyle)

data class RichDocument(val text: String, val spans: List<RichSpan>)

data class RichEdit(val text: String, val selectionStart: Int, val selectionEnd: Int)

enum class RichMarker(val open: String, val close: String, val style: RichStyle) {
    BOLD("**", "**", RichStyle.BOLD),
    ITALIC("*", "*", RichStyle.ITALIC),
    UNDERLINE("__", "__", RichStyle.UNDERLINE),
    RED("{{r:", "}}", RichStyle.RED),
    BLUE("{{b:", "}}", RichStyle.BLUE),
    GREEN("{{g:", "}}", RichStyle.GREEN),
    TURQUOISE("{{t:", "}}", RichStyle.TURQUOISE),
    AQUAMARINE("{{a:", "}}", RichStyle.AQUAMARINE),
    ORANGE("{{or:", "}}", RichStyle.ORANGE),
    VIOLET("{{vi:", "}}", RichStyle.VIOLET),
    ROSE("{{ro:", "}}", RichStyle.ROSE),
    BROWN("{{ma:", "}}", RichStyle.BROWN),
    GRAY("{{gr:", "}}", RichStyle.GRAY)
}

object RichText {

    private val COLOR_STYLES = RichStyle.entries.filter { it.rgb != null }.toSet()

    /** Analyse le texte source et retourne le texte rendu avec ses plages de style. */
    fun parse(source: String): RichDocument {
        val out = StringBuilder()
        val spans = mutableListOf<RichSpan>()
        // Pile des styles ouverts : (style, position de début dans le texte rendu).
        val stack = mutableListOf<Pair<RichStyle, Int>>()

        fun openOrClose(style: RichStyle) {
            val idx = stack.indexOfLast { it.first == style }
            if (idx >= 0) {
                val (_, start) = stack.removeAt(idx)
                if (out.length > start) spans.add(RichSpan(start, out.length, style))
            } else {
                stack.add(style to out.length)
            }
        }

        var i = 0
        while (i < source.length) {
            val c = source[i]
            val marker = RichMarker.entries.firstOrNull { source.startsWith(it.open, i) }
            when {
                marker != null -> {
                    openOrClose(marker.style)
                    i += marker.open.length
                }
                source.startsWith("}}", i) -> {
                    val idx = stack.indexOfLast { it.first in COLOR_STYLES }
                    if (idx >= 0) {
                        val (style, start) = stack.removeAt(idx)
                        if (out.length > start) spans.add(RichSpan(start, out.length, style))
                        i += 2
                    } else {
                        out.append("}}")
                        i += 2
                    }
                }
                else -> {
                    out.append(c)
                    i += 1
                }
            }
        }
        // Styles jamais refermés : jusqu'à la fin du texte.
        stack.forEach { (style, start) ->
            if (out.length > start) spans.add(RichSpan(start, out.length, style))
        }
        spans.sortWith(compareBy({ it.start }, { it.end }))
        return RichDocument(out.toString(), spans)
    }

    /** Texte rendu sans les marqueurs (pour les aperçus, exports et partages). */
    fun plainText(source: String): String = parse(source).text

    /**
     * Entoure la sélection [selectionStart]..[selectionEnd] avec les marqueurs du style.
     * Sans sélection, insère une paire de marqueurs vide et place le curseur au milieu.
     */
    fun wrapSelection(
        source: String,
        selectionStart: Int,
        selectionEnd: Int,
        marker: RichMarker
    ): RichEdit {
        val length = source.length
        val start = selectionStart.coerceIn(0, length)
        val end = selectionEnd.coerceIn(start, length)
        val before = source.substring(0, start)
        val selected = source.substring(start, end)
        val after = source.substring(end)
        val text = before + marker.open + selected + marker.close + after
        val newStart = start + marker.open.length
        val newEnd = newStart + selected.length
        return RichEdit(text, newStart, newEnd)
    }
}
