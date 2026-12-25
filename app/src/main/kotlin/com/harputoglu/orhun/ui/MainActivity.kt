package com.harputoglu.orhun.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OverlayService
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.ui.tv.TvHomeActivity
import com.harputoglu.orhun.util.DeviceUtil

/**
 * Point d'entrée sans interface plein écran.
 * - Premier lancement : onboarding.
 * - Permission overlay manquante : écran des permissions.
 * - Sinon : démarre le robot flottant et se ferme.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = UserPreferences(this)
        // Sur Android TV, le robot flottant n'est pas utilisé : on ouvre l'accueil TV.
        if (DeviceUtil.isAndroidTV(this)) {
            startActivity(Intent(this, TvHomeActivity::class.java))
            finish()
            return
        }
        when {
            !prefs.onboardingDone -> {
                startActivity(Intent(this, OnboardingActivity::class.java))
                finish()
            }

            !Settings.canDrawOverlays(this) -> {
                startActivity(
                    Intent(this, HomeActivity::class.java)
                        .putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_SETTINGS)
                        .putExtra(HomeActivity.EXTRA_FOCUS_PERMISSIONS, true)
                )
                finish()
            }

            else -> {
                startOverlayService()
                finish()
            }
        }
    }

    private fun startOverlayService() {
        val intent = Intent(this, OverlayService::class.java)
        startForegroundService(intent)
        val prefs = UserPreferences(this)
        if (prefs.wakeWordEnabled && prefs.wakeWord.isNotBlank()) {
            runCatching { WakeWordService.start(this) }
        }
    }
}
