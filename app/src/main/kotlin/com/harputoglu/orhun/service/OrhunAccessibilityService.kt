package com.harputoglu.orhun.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Service d'accessibilité Orhun : navigation (retour, accueil, applications récentes)
 * et réglage du volume. L'utilisateur doit l'activer dans les paramètres Android.
 */
class OrhunAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: OrhunAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun showRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    /**
     * Exécute une action système associée à une touche.
     * Retourne false si l'action n'est pas possible (touche non prise en charge).
     */
    fun sendKey(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
            KeyEvent.KEYCODE_VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
            KeyEvent.KEYCODE_VOLUME_MUTE -> adjustVolume(AudioManager.ADJUST_MUTE)
            KeyEvent.KEYCODE_BACK -> goBack()
            KeyEvent.KEYCODE_HOME -> goHome()
            KeyEvent.KEYCODE_APP_SWITCH -> showRecents()
            else -> false
        }
    }

    private fun adjustVolume(direction: Int): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
    }
}
