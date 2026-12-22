package com.harputoglu.orhun.util

/**
 * Mini-formatage du texte des notes, sans dépendance Android (testable en JVM).
 *
 * Marqueurs reconnus :
 * - `**texte**` : gras
 * - `*texte*` : italique
 * - `__texte__` : souligné
 * - `{{r:texte}}`, `{{b:texte}}`, `{{g:texte}}` : couleur rouge, bleue, verte
 *
 * Les marqueurs sont retirés du texte affiché ; les styles sont représentés par des plages
 * ([RichSpan]) exprimées en indices du texte rendu. Un marqueur sans fermeture s'applique
 * jusqu'à la fin du texte. Les styles peuvent s'imbriquer.
 */
enum class RichStyle { BOLD, ITALIC, UNDERLINE, RED, BLUE, GREEN }

data class RichSpan(val start: Int, val end: Int, val style: RichStyle)

data class RichDocument(val text: String, val spans: List<RichSpan>)

data class RichEdit(val text: String, val selectionStart: Int, val selectionEnd: Int)

enum class RichMarker(val open: String, val close: String) {
    BOLD("**", "**"),
    ITALIC("*", "*"),
    UNDERLINE("__", "__"),
    RED("{{r:", "}}"),
    BLUE("{{b:", "}}"),
    GREEN("{{g:", "}}")
}

object RichText {

    private val COLOR_STYLES = setOf(RichStyle.RED, RichStyle.BLUE, RichStyle.GREEN)

    /** Analyse le texte source et retourne le texte rendu avec ses plages de style. */
    fun parse(source: String): RichDocument {
        val out = StringBuilder()
        val spans = mutableListOf<RichSpan>()
        // Pile des styles ouverts : (style, position de début dans le texte rendu).
        val stack = mutableListOf<Pair<RichStyle, Int>>()

        fun isOpen(style: RichStyle) = stack.any { it.first == style }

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
            when {
                source.startsWith("**", i) -> {
                    openOrClose(RichStyle.BOLD)
                    i += 2
                }
                source.startsWith("__", i) -> {
                    openOrClose(RichStyle.UNDERLINE)
                    i += 2
                }
                source.startsWith("{{r:", i) -> {
                    openOrClose(RichStyle.RED)
                    i += 4
                }
                source.startsWith("{{b:", i) -> {
                    openOrClose(RichStyle.BLUE)
                    i += 4
                }
                source.startsWith("{{g:", i) -> {
                    openOrClose(RichStyle.GREEN)
                    i += 4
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
                c == '*' -> {
                    openOrClose(RichStyle.ITALIC)
                    i += 1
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
