package com.harputoglu.orhun.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.harputoglu.orhun.util.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Alarme périodique de mise à jour : vérifie GitHub et installe la nouvelle version. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateManager.ACTION_CHECK_UPDATE) return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                UpdateManager.ensureScheduled(app)
                UpdateManager.reconcileInstalledUpdate(app)
                UpdateManager.autoUpdate(app)
            } catch (_: Exception) {
                // Une erreur de mise à jour ne doit jamais planter l'application.
            } finally {
                pending.finish()
            }
        }
    }
}
