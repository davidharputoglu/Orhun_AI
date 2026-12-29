package com.harputoglu.orhun.util

import kotlin.math.roundToInt

/** Calculs purs du panneau de volume Orhun, sans dépendance Android. */
object VolumePanelMath {

    /** Pourcentage de 0 à 100 pour un volume compris entre 0 et [max]. */
    fun percent(volume: Int, max: Int): Int {
        if (max <= 0) return 0
        return ((volume.coerceIn(0, max) * 100f) / max).roundToInt()
    }

    /** Volume suivant après un pas de [delta], borné entre 0 et [max]. */
    fun step(volume: Int, max: Int, delta: Int): Int {
        if (max <= 0) return 0
        return (volume + delta).coerceIn(0, max)
    }

    /**
     * Bascule muet / rétabli. Retourne le nouveau volume et le dernier volume audible.
     * Si [volume] vaut 0, remet [lastAudible] (ou 1 s'il est inconnu), sans dépasser [max].
     */
    fun toggleMute(volume: Int, max: Int, lastAudible: Int): Pair<Int, Int> {
        if (max <= 0) return 0 to 0
        if (volume > 0) return 0 to volume.coerceIn(1, max)
        val restored = lastAudible.coerceIn(1, max)
        return restored to restored
    }

    /** Vrai si le son est muet (volume à zéro). */
    fun isMuted(volume: Int): Boolean = volume <= 0

    /**
     * Vrai si Orhun remplace le panneau du téléphone : option activée dans les
     * paramètres et permission d'affichage par-dessus les autres applications.
     */
    fun useOrhunPanel(enabled: Boolean, hasOverlayPermission: Boolean): Boolean =
        enabled && hasOverlayPermission
}
