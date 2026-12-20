package com.harputoglu.orhun.util

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import java.io.File

/**
 * Polices d'écriture proposées par Orhun.
 * Libres (OFL) : Lato, Open Sans, Montserrat, Noto Sans, Noto Sans Old Turkic (runes).
 * Roboto (système), Serif et Monospace sont fournies par Android.
 * L'utilisateur peut aussi importer sa propre police .ttf/.otf (dossier privé de l'app).
 */
object Fonts {

    const val SYSTEM = UserPreferences.FONT_SYSTEM
    const val LATO = "lato"
    const val OPEN_SANS = "open_sans"
    const val MONTSERRAT = "montserrat"
    const val NOTO_SANS = "noto_sans"
    const val ORKHON = UserPreferences.FONT_ORKHON
    const val SERIF = UserPreferences.FONT_SERIF
    const val MONOSPACE = UserPreferences.FONT_MONOSPACE
    const val CUSTOM = "custom"

    data class Option(val id: String, val label: String)

    /** Liste ordonnée des polices disponibles (libellés affichés tels quels). */
    val OPTIONS: List<Option> = listOf(
        Option(SYSTEM, "Roboto (système)"),
        Option(LATO, "Lato"),
        Option(OPEN_SANS, "Open Sans"),
        Option(MONTSERRAT, "Montserrat"),
        Option(NOTO_SANS, "Noto Sans"),
        Option(ORKHON, "Orkhon (runes)"),
        Option(SERIF, "Serif"),
        Option(MONOSPACE, "Monospace"),
        Option(CUSTOM, "Personnalisée (.ttf/.otf)")
    )

    private val IDS: Set<String> = OPTIONS.map { it.id }.toSet()

    /** Normalise un identifiant de police (inconnu ou vide -> système). */
    fun normalize(id: String): String {
        val clean = id.trim().lowercase()
        return if (clean in IDS) clean else SYSTEM
    }

    /** Vrai si un fichier de police importée existe et peut être lu. */
    fun customFileExists(path: String): Boolean =
        path.isNotBlank() && runCatching { File(path).let { it.isFile && it.canRead() } }.getOrDefault(false)

    /**
     * Famille de polices Compose pour un choix donné.
     * Pour « custom », charge le fichier [customPath] ; s'il manque, revient à la police système.
     */
    fun resolveFontFamily(fontChoice: String, customPath: String = ""): FontFamily =
        when (normalize(fontChoice)) {
            LATO -> FontFamily(Font(R.font.lato_regular))
            OPEN_SANS -> FontFamily(Font(R.font.open_sans))
            MONTSERRAT -> FontFamily(Font(R.font.montserrat))
            NOTO_SANS -> FontFamily(Font(R.font.noto_sans))
            ORKHON -> FontFamily(Font(R.font.noto_sans_old_turkic))
            SERIF -> FontFamily.Serif
            MONOSPACE -> FontFamily.Monospace
            CUSTOM -> customFamily(customPath)
            else -> FontFamily.Default
        }

    private fun customFamily(path: String): FontFamily {
        if (!customFileExists(path)) return FontFamily.Default
        return runCatching { FontFamily(Typeface.createFromFile(File(path))) }
            .getOrDefault(FontFamily.Default)
    }

    /**
     * Typeface Android (pour les vues classiques et l'export PDF).
     * Retourne null pour la police système (le style par défaut s'applique).
     */
    fun resolveTypeface(context: Context, fontChoice: String, customPath: String = ""): Typeface? =
        when (normalize(fontChoice)) {
            LATO -> runCatching { ResourcesCompat.getFont(context, R.font.lato_regular) }.getOrNull()
            OPEN_SANS -> runCatching { ResourcesCompat.getFont(context, R.font.open_sans) }.getOrNull()
            MONTSERRAT -> runCatching { ResourcesCompat.getFont(context, R.font.montserrat) }.getOrNull()
            NOTO_SANS -> runCatching { ResourcesCompat.getFont(context, R.font.noto_sans) }.getOrNull()
            ORKHON -> runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_old_turkic) }.getOrNull()
            SERIF -> Typeface.SERIF
            MONOSPACE -> Typeface.MONOSPACE
            CUSTOM -> if (customFileExists(customPath)) {
                runCatching { Typeface.createFromFile(File(customPath)) }.getOrNull()
            } else {
                null
            }
            else -> null
        }
}
