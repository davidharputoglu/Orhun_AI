package com.harputoglu.orhun.util

import android.media.AudioManager
import kotlin.math.roundToInt

/** Sons réglables par le panneau Volume Orhun. */
enum class VolumePanelStream {
    MEDIA,
    RING_NOTIFICATIONS,
    CALL,
    ALARM
}

/** Boutons physiques de volume suivis par le service d'accessibilité. */
enum class VolumePanelButton { UP, DOWN, MUTE }

/** Action d'Orhun pour un événement de bouton physique de volume. */
enum class VolumeKeyAction { IGNORE, CONSUME, VOLUME_UP, VOLUME_DOWN, SHOW_PANEL }

/** Calculs et correspondances de sons du panneau de volume Orhun, testables sur JVM. */
object VolumePanelMath {

    /** Types AudioManager réglés par chaque catégorie du panneau. */
    fun audioTypes(stream: VolumePanelStream): List<Int> = when (stream) {
        VolumePanelStream.MEDIA -> listOf(AudioManager.STREAM_MUSIC)
        VolumePanelStream.RING_NOTIFICATIONS ->
            listOf(AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION)
        VolumePanelStream.CALL -> listOf(AudioManager.STREAM_VOICE_CALL)
        VolumePanelStream.ALARM -> listOf(AudioManager.STREAM_ALARM)
    }

    /** Volume applicable à un son, en respectant son minimum matériel (parfois > 0). */
    fun clampStreamVolume(requested: Int, min: Int, max: Int): Int {
        if (max < min) return min.coerceAtLeast(0)
        return requested.coerceIn(min, max)
    }

    const val POSITION_BOTTOM = "bottom"
    const val POSITION_TOP = "top"

    const val TIMEOUT_DEFAULT_SEC = 4
    const val TIMEOUT_MIN_SEC = 2
    const val TIMEOUT_MAX_SEC = 15

    const val SCALE_DEFAULT = 100
    const val SCALE_MIN = 80
    const val SCALE_MAX = 130

    const val STEP_DEFAULT = 1
    const val STEP_MIN = 1
    const val STEP_MAX = 3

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

    /** Vrai si Orhun doit prendre les boutons physiques de volume. */
    fun shouldCaptureVolumeKey(
        panelEnabled: Boolean,
        captureKeys: Boolean,
        hasOverlayPermission: Boolean
    ): Boolean = panelEnabled && captureKeys && hasOverlayPermission

    /**
     * Décide quoi faire pour un événement de bouton physique de volume.
     * [VolumeKeyAction.IGNORE] laisse le panneau du téléphone ; [VolumeKeyAction.CONSUME]
     * absorbe le relâchement d'un appui déjà traité.
     */
    fun volumeKeyAction(
        button: VolumePanelButton?,
        actionDown: Boolean,
        panelEnabled: Boolean,
        captureKeys: Boolean,
        hasOverlayPermission: Boolean
    ): VolumeKeyAction {
        if (button == null) return VolumeKeyAction.IGNORE
        if (!shouldCaptureVolumeKey(panelEnabled, captureKeys, hasOverlayPermission)) {
            return VolumeKeyAction.IGNORE
        }
        if (!actionDown) return VolumeKeyAction.CONSUME
        return when (button) {
            VolumePanelButton.UP -> VolumeKeyAction.VOLUME_UP
            VolumePanelButton.DOWN -> VolumeKeyAction.VOLUME_DOWN
            VolumePanelButton.MUTE -> VolumeKeyAction.SHOW_PANEL
        }
    }

    /** Durée avant fermeture automatique, bornée entre 2 et 15 secondes. */
    fun clampTimeout(seconds: Int): Int = seconds.coerceIn(TIMEOUT_MIN_SEC, TIMEOUT_MAX_SEC)

    /** Taille du panneau en pourcentage, bornée entre 80 et 130 %. */
    fun clampScale(percent: Int): Int = percent.coerceIn(SCALE_MIN, SCALE_MAX)

    /** Pas des boutons + et −, borné entre 1 et 3 crans. */
    fun clampStep(step: Int): Int = step.coerceIn(STEP_MIN, STEP_MAX)

    /** Position du panneau : « top » ou « bottom » (bas par défaut). */
    fun normalizePosition(raw: String?): String =
        if (raw == POSITION_TOP) POSITION_TOP else POSITION_BOTTOM

    /** Largeur du panneau après application de l'échelle, bornée entre [minWidth] et [maxWidth]. */
    fun panelWidth(baseWidth: Int, scalePercent: Int, minWidth: Int, maxWidth: Int): Int {
        val low = minOf(minWidth, maxWidth)
        val high = maxOf(minWidth, maxWidth)
        if (baseWidth <= 0) return low.coerceAtLeast(0)
        val scaled = (baseWidth * clampScale(scalePercent) / 100f).roundToInt()
        return scaled.coerceIn(low, high)
    }
}
