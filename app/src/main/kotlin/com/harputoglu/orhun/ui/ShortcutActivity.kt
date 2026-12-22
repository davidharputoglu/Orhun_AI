package com.harputoglu.orhun.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Point d'entrée des raccourcis statiques (appui long sur l'icône).
 * Les raccourcis statiques ne peuvent pas porter d'extras : chaque raccourci
 * utilise donc une action dédiée, redirigée ici vers l'écran voulu.
 * Cette activité doit être déclarée exported="true" dans le manifeste.
 */
class ShortcutActivity : ComponentActivity() {

    companion object {
        const val ACTION_NOTES = "com.harputoglu.orhun.action.SHORTCUT_NOTES"
        const val ACTION_ASSISTANT = "com.harputoglu.orhun.action.SHORTCUT_ASSISTANT"
        const val ACTION_VOICE = "com.harputoglu.orhun.action.SHORTCUT_VOICE"
        const val ACTION_SETTINGS = "com.harputoglu.orhun.action.SHORTCUT_SETTINGS"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target: Intent = when (intent?.action) {
            ACTION_VOICE -> Intent(this, VoiceInputActivity::class.java)
            ACTION_ASSISTANT -> homeIntent(HomeActivity.TAB_AI)
            ACTION_SETTINGS -> homeIntent(HomeActivity.TAB_SETTINGS)
            else -> homeIntent(HomeActivity.TAB_NOTES)
        }
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(target) }
        finish()
    }

    private fun homeIntent(tab: String): Intent =
        Intent(this, HomeActivity::class.java).putExtra(HomeActivity.EXTRA_TAB, tab)
}
