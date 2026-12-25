package com.harputoglu.orhun.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.AppLog
import com.harputoglu.orhun.util.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Reçoit le résultat de l'installation Android (PackageInstaller) d'une mise à jour. */
class UpdateInstallReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_INSTALL_RESULT = "com.harputoglu.orhun.action.INSTALL_RESULT"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val app = context.applicationContext
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android 33+ exige la variante typée ; on garde l'ancienne pour minSdk 30.
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { app.startActivity(confirm) }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                AppLog.log("Update", "mise à jour installée")
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        runCatching {
                            val prefs = UserPreferences(app)
                            if (!prefs.incognito) {
                                prefs.updateLastStatus = UpdateManager.STATUS_INSTALLED
                                ActionLogger.log(app, prefs, ActionLogger.TYPE_SYSTEM, "Mise à jour installée")
                            }
                        }
                        UpdateManager.cleanupDownloaded(app)
                    } finally {
                        pending.finish()
                    }
                }
            }

            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "statut $status"
                AppLog.log("Update", "installation échouée : $message")
                runCatching {
                    val prefs = UserPreferences(app)
                    if (!prefs.incognito) prefs.updateLastStatus = UpdateManager.STATUS_ERROR
                }
            }
        }
    }
}
