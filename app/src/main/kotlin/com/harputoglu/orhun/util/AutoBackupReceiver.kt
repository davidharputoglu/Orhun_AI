package com.harputoglu.orhun.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Sauvegarde automatique complète sur la carte SD.
 * Déclenché par l'alarme planifiée par [StorageMigration.scheduleAutoBackup] ou par
 * `BOOT_COMPLETED` (pour replanifier après un redémarrage).
 */
class AutoBackupReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                StorageMigration.ensureAutoBackupScheduled(app)
                DatabaseMover.notifyIfSdMissing(app)
            }
            ACTION_AUTO_BACKUP -> {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        StorageMigration.performAutoBackup(app)
                    } catch (_: Exception) {
                        // Le résultat d'erreur est déjà stocké par performAutoBackup ; ne pas planter le receiver.
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_AUTO_BACKUP = "com.harputoglu.orhun.action.AUTO_BACKUP"
    }
}
