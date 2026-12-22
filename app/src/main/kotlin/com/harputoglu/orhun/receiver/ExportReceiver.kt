package com.harputoglu.orhun.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.BackupManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Export automatique planifié : écrit une sauvegarde ZIP dans Téléchargements/Orhun. */
class ExportReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_SCHEDULED_EXPORT = "com.harputoglu.orhun.SCHEDULED_EXPORT"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = UserPreferences(app)
                if (prefs.incognito) return@launch
                val uri = BackupManager.exportZip(app)
                ActionLogger.log(app, prefs, ActionLogger.TYPE_SYSTEM, if (uri != null) "Export automatique effectué" else "Export automatique échoué")
            } finally {
                pending.finish()
            }
        }
    }
}
