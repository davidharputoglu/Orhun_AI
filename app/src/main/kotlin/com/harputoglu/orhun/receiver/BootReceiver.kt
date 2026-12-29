package com.harputoglu.orhun.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.harputoglu.orhun.util.BackupManager
import com.harputoglu.orhun.util.ScenarioScheduler
import com.harputoglu.orhun.util.ScheduledMessageStore
import com.harputoglu.orhun.util.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Après un redémarrage ou une mise à jour : replanifie les scénarios horaires. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val app = context.applicationContext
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
                    pending.finish()
                }
            }
        }
    }
}
