package com.harputoglu.orhun.ui.tv

import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * Veille intelligente de l'interface TV : après une période sans interaction,
 * l'activité passe en écran de veille sombre et arrête les services d'écoute
 * (mot d'activation, overlay). Le premier appui sur une touche ou un clic réveille.
 *
 * Le délai est stocké dans les préférences Orhun (`orhun_prefs`, clé
 * `tv_sleep_minutes`, 15 minutes par défaut, 0 = jamais). Les chaînes de la
 * veille sont gérées par l'activité ; ce gestionnaire ne fait que le minuteur
 * et les rappels [onSleep] / [onWake], toujours sur le thread principal.
 */
class TvSleepManager(
    context: Context,
    private val onSleep: () -> Unit,
    private val onWake: () -> Unit
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())

    /** Vrai quand la veille est active (écran de veille affiché). */
    var isSleeping: Boolean = false
        private set

    private val sleepRunnable = Runnable {
        if (!isSleeping) {
            isSleeping = true
            runCatching { onSleep() }
        }
    }

    /** Délai de veille en minutes (0 = jamais, borné à 240 minutes). */
    fun timeoutMinutes(): Int =
        prefs.getInt(KEY_SLEEP_MINUTES, DEFAULT_MINUTES).coerceIn(0, MAX_MINUTES)

    /** Modifie le délai de veille et reprogramme le minuteur. */
    fun setSleepTimeoutMinutes(minutes: Int) {
        prefs.edit()
            .putInt(KEY_SLEEP_MINUTES, minutes.coerceIn(0, MAX_MINUTES))
            .apply()
        if (!isSleeping) schedule()
    }

    /** Démarre (ou reprogramme) le minuteur d'inactivité. */
    fun start() {
        if (!isSleeping) schedule()
    }

    /** Arrête le minuteur, par exemple quand l'activité passe en arrière-plan. */
    fun stop() {
        handler.removeCallbacks(sleepRunnable)
    }

    /** Réinitialise le compte à rebours après une interaction de l'utilisateur. */
    fun resetTimer() {
        if (!isSleeping) schedule()
    }

    /** Force la veille immédiatement (bouton « Mettre en veille »). */
    fun sleepNow() {
        handler.removeCallbacks(sleepRunnable)
        if (!isSleeping) {
            isSleeping = true
            runCatching { onSleep() }
        }
    }

    /** Sort de veille au premier appui et relance le compte à rebours. */
    fun wake() {
        if (!isSleeping) return
        handler.removeCallbacks(sleepRunnable)
        isSleeping = false
        runCatching { onWake() }
        schedule()
    }

    /** Libère le handler quand l'activité est détruite. */
    fun release() {
        handler.removeCallbacksAndMessages(null)
    }

    private fun schedule() {
        handler.removeCallbacks(sleepRunnable)
        val minutes = timeoutMinutes()
        if (minutes <= 0) return
        handler.postDelayed(sleepRunnable, minutes * 60_000L)
    }

    companion object {
        const val PREFS_NAME = "orhun_prefs"
        const val KEY_SLEEP_MINUTES = "tv_sleep_minutes"
        const val DEFAULT_MINUTES = 15
        const val MAX_MINUTES = 240
    }
}
