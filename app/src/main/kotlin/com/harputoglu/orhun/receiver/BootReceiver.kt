package com.harputoglu.orhun.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.ui.WakeWordBootActivity
import com.harputoglu.orhun.util.BackupManager
import com.harputoglu.orhun.util.ScenarioScheduler
import com.harputoglu.orhun.util.ScheduledMessageStore
import com.harputoglu.orhun.util.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Après un redémarrage ou une mise à jour : relance l'écoute du mot d'activation et replanifie les scénarios horaires. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val app = context.applicationContext
            // Relance le mot d'activation s'il était activé avant le redémarrage ou la mise à jour.
            runCatching { restartWakeWord(app) }
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    // Après un remplacement de paquet (installation silencieuse root), termine
                    // la mise à jour tuée avant l'écriture du statut.
                    runCatching { UpdateManager.reconcileInstalledUpdate(app) }
                    runCatching { ScenarioScheduler.rescheduleNow(app) }
                    runCatching { ScheduledMessageStore.rescheduleAll(app) }
                    runCatching { BackupManager.ensureScheduled(app) }
                    runCatching { UpdateManager.ensureScheduled(app) }
                } finally {
                    pending?.finish()
                }
            }
        }
    }

    /**
     * Android refuse le micro à un service lancé en arrière-plan (Android 11+). Avec la
     * permission d'affichage par-dessus les autres applications (robot Orhun), une activité
     * transparente passe l'application au premier plan le temps de lancer l'écoute.
     */
    private fun restartWakeWord(app: Context) {
        if (!WakeWordService.isEnabledAndReady(app)) return
        if (Settings.canDrawOverlays(app)) {
            val intent = Intent(app, WakeWordBootActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { app.startActivity(intent) }.isSuccess) return
        }
        WakeWordService.startIfEnabled(app)
    }
}
