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
 * Roboto, Serif et Monospace sont fournies par Android.
 * L'utilisateur peut aussi importer sa propre police .ttf/.otf (dossier privé de l'app).
 */
object Fonts {

    const val SYSTEM = UserPreferences.FONT_SYSTEM
    const val LATO = "lato"
    const val OPEN_SANS = "open_sans"
    const val MONTSERRAT = "montserrat"
    const val CAVEAT = "caveat"
    const val NOTO_SANS = "noto_sans"
    const val EB_GARAMOND = "latin_classical"
    const val NOTO_SERIF = "noto_serif"
    const val NOTO_ARABIC = "noto_sans_arabic"
    const val YENISEI = "yenisei"
    const val NOTO_TR = "noto_tr"
    const val NOTO_AZ = "noto_az"
    const val NOTO_KK = "noto_kk"
    const val NOTO_UZ = "noto_uz"
    const val NOTO_TK = "noto_tk"
    const val NOTO_KY = "noto_ky"
    const val NOTO_TT = "noto_tt"
    const val ORKHON = UserPreferences.FONT_ORKHON
    const val SERIF = UserPreferences.FONT_SERIF
    const val MONOSPACE = UserPreferences.FONT_MONOSPACE
    const val CUSTOM = "custom"

    data class Option(val id: String, val label: String, val labelRes: Int = 0)

    /** Liste ordonnée des polices disponibles (libellés localisables via labelRes). */
    val OPTIONS: List<Option> = listOf(
        Option(SYSTEM, "Roboto", R.string.font_opt_system),
        Option(LATO, "Lato"),
        Option(OPEN_SANS, "Open Sans"),
        Option(MONTSERRAT, "Montserrat"),
        Option(CAVEAT, "Caveat", R.string.font_opt_caveat),
        Option(NOTO_SANS, "Noto Sans"),
        Option(NOTO_TR, "Noto Sans", R.string.font_opt_noto_tr),
        Option(NOTO_AZ, "Noto Sans", R.string.font_opt_noto_az),
        Option(NOTO_KK, "Noto Sans", R.string.font_opt_noto_kk),
        Option(NOTO_UZ, "Noto Sans", R.string.font_opt_noto_uz),
        Option(NOTO_TK, "Noto Sans", R.string.font_opt_noto_tk),
        Option(NOTO_KY, "Noto Sans", R.string.font_opt_noto_ky),
        Option(NOTO_TT, "Noto Sans", R.string.font_opt_noto_tt),
        Option(NOTO_ARABIC, "Noto Sans", R.string.font_opt_arabic),
        Option(EB_GARAMOND, "EB Garamond", R.string.font_opt_eb_garamond),
        Option(NOTO_SERIF, "Noto Serif"),
        Option(ORKHON, "Orkhon", R.string.font_opt_orkhon),
        Option(YENISEI, "Yenisei", R.string.font_opt_yenisei),
        Option(SERIF, "Serif"),
        Option(MONOSPACE, "Monospace"),
        Option(CUSTOM, "Custom", R.string.font_opt_custom)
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
            CAVEAT -> FontFamily(Font(R.font.caveat))
            NOTO_SANS -> FontFamily(Font(R.font.noto_sans))
            NOTO_TR, NOTO_AZ, NOTO_KK, NOTO_UZ, NOTO_TK, NOTO_KY, NOTO_TT ->
                FontFamily(Font(R.font.noto_sans))
            NOTO_ARABIC -> FontFamily(Font(R.font.noto_sans_arabic))
            EB_GARAMOND -> FontFamily(Font(R.font.eb_garamond))
            NOTO_SERIF -> FontFamily(Font(R.font.noto_serif))
            ORKHON, YENISEI -> FontFamily(Font(R.font.noto_sans_old_turkic))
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
            CAVEAT -> runCatching { ResourcesCompat.getFont(context, R.font.caveat) }.getOrNull()
            NOTO_SANS -> runCatching { ResourcesCompat.getFont(context, R.font.noto_sans) }.getOrNull()
            NOTO_TR, NOTO_AZ, NOTO_KK, NOTO_UZ, NOTO_TK, NOTO_KY, NOTO_TT ->
                runCatching { ResourcesCompat.getFont(context, R.font.noto_sans) }.getOrNull()
            NOTO_ARABIC -> runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_arabic) }.getOrNull()
            EB_GARAMOND -> runCatching { ResourcesCompat.getFont(context, R.font.eb_garamond) }.getOrNull()
            NOTO_SERIF -> runCatching { ResourcesCompat.getFont(context, R.font.noto_serif) }.getOrNull()
            ORKHON, YENISEI -> runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_old_turkic) }.getOrNull()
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
