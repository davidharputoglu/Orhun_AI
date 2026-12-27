package com.harputoglu.orhun.util

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.harputoglu.orhun.R

/**
 * Catalogue des avatars intégrés de l'IA : têtes de robot et mini-personnages.
 * Le robot par défaut reste [DEFAULT_ID] ; chaque profil enregistre son propre avatar.
 */
object AvatarCatalog {
    const val DEFAULT_ID = "robot_default"
    /** Avatar spécial : anneau de runes Orkhon qui tourne. */
    const val RUNES_ID = "runes"

    /** Identifiants dans l'ordre d'affichage de la galerie. */
    val ids: List<String> = listOf(
        DEFAULT_ID,
        "robot_1", "robot_2", "robot_3", "robot_4",
        "mini_1", "mini_2", "mini_3", "mini_4",
        RUNES_ID
    )

    /** Identifiant valide, ou robot par défaut si l'identifiant est inconnu ou vide. */
    fun normalize(id: String?): String = if (id != null && id in ids) id else DEFAULT_ID

    /** Premier avatar intégré non utilisé par les profils existants (ou robot par défaut). */
    fun suggestFor(usedIds: Collection<String>): String {
        val used = usedIds.map { normalize(it) }.toSet()
        return ids.firstOrNull { it !in used } ?: DEFAULT_ID
    }

    @DrawableRes
    fun drawableFor(id: String?): Int = when (normalize(id)) {
        "robot_1" -> R.drawable.avatar_robot_1
        "robot_2" -> R.drawable.avatar_robot_2
        "robot_3" -> R.drawable.avatar_robot_3
        "robot_4" -> R.drawable.avatar_robot_4
        "mini_1" -> R.drawable.avatar_mini_1
        "mini_2" -> R.drawable.avatar_mini_2
        "mini_3" -> R.drawable.avatar_mini_3
        "mini_4" -> R.drawable.avatar_mini_4
        // L'avatar « runes » est dessiné par Compose (RuneRing).
        "runes" -> R.drawable.robot_default
        else -> R.drawable.robot_default
    }

    @StringRes
    fun labelFor(id: String?): Int = when (normalize(id)) {
        "robot_1" -> R.string.avatar_robot_1
        "robot_2" -> R.string.avatar_robot_2
        "robot_3" -> R.string.avatar_robot_3
        "robot_4" -> R.string.avatar_robot_4
        "mini_1" -> R.string.avatar_mini_1
        "mini_2" -> R.string.avatar_mini_2
        "mini_3" -> R.string.avatar_mini_3
        "mini_4" -> R.string.avatar_mini_4
        "runes" -> R.string.avatar_runes
        else -> R.string.avatar_default
    }
}
