package com.harputoglu.orhun.ui

import android.app.Activity
import com.harputoglu.orhun.service.WakeWordService

/**
 * Activité transparente lancée au démarrage du téléphone par BootReceiver.
 * Visible, l'application est au premier plan : Android autorise alors WakeWordService à
 * accéder au micro, ce qu'il refuse à un service lancé directement en arrière-plan.
 * Elle démarre l'écoute puis se ferme aussitôt.
 */
class WakeWordBootActivity : Activity() {
    override fun onResume() {
        super.onResume()
        WakeWordService.startIfEnabled(this)
        finish()
    }
}
