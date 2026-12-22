package com.harputoglu.orhun.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.MainActivity
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.DatabaseMover
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.StorageManager
import com.harputoglu.orhun.util.StorageMigration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Carte SD retirée, démontée ou éjectée : mémorise l'alerte et prévient l'utilisateur
 * (sauf en mode incognito) que les exports sur la carte ne sont plus disponibles.
 * Carte remontée : efface l'alerte et la notification.
 */
class MediaReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Intent.ACTION_MEDIA_REMOVED,
            Intent.ACTION_MEDIA_UNMOUNTED,
            Intent.ACTION_MEDIA_EJECT -> {
                StorageManager.markSdRemoved(app)
                val prefs = UserPreferences(app)
                if (IncognitoManager.notificationsAllowed(prefs)) notifyRemoved(app)
                runCatching { DatabaseMover.notifyIfSdMissing(app) }
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val emergency = runCatching { StorageMigration.emergencyBackupToInternal(app) }.getOrNull()
                        runCatching {
                            val detail = if (emergency?.ok == true) {
                                "Carte SD retirée · sauvegarde d'urgence ${emergency.file?.name.orEmpty()}"
                            } else {
                                "Carte SD retirée · sauvegarde d'urgence impossible"
                            }
                            ActionLogger.log(app, prefs, ActionLogger.TYPE_SYSTEM, detail)
                        }
                        if (emergency?.ok == true && IncognitoManager.notificationsAllowed(prefs)) {
                            notifyEmergencyBackup(app, emergency.file?.name.orEmpty())
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
            Intent.ACTION_MEDIA_MOUNTED -> {
                StorageManager.clearSdRemoved(app)
                runCatching { DatabaseMover.notifyIfSdMissing(app) }
                runCatching {
                    val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.cancel(NOTIF_ID)
                    nm?.cancel(NOTIF_EMERGENCY_ID)
                }
                StorageMigration.ensureAutoBackupScheduled(app)
            }
        }
    }

    private fun notifyRemoved(app: Context) {
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_STORAGE,
                        app.getString(R.string.storage2_notif_channel),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = app.getString(R.string.storage2_notif_removed_text)
                    }
                )
            }
            val pi = PendingIntent.getActivity(
                app,
                NOTIF_ID,
                Intent(app, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_STORAGE)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(app.getString(R.string.storage2_notif_removed_title))
                .setContentText(app.getString(R.string.storage2_notif_removed_text))
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(app.getString(R.string.storage2_notif_removed_text))
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIF_ID, notification)
        }
    }

    private fun notifyEmergencyBackup(app: Context, name: String) {
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_STORAGE,
                        app.getString(R.string.storage2_notif_channel),
                        NotificationManager.IMPORTANCE_HIGH
                    )
                )
            }
            val pi = PendingIntent.getActivity(
                app,
                NOTIF_EMERGENCY_ID,
                Intent(app, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val text = app.getString(R.string.storage3_notif_emergency_text, name)
            val notification = NotificationCompat.Builder(app, CHANNEL_STORAGE)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(app.getString(R.string.storage3_notif_emergency_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIF_EMERGENCY_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_STORAGE = "orhun_storage"
        const val NOTIF_ID = 8410
        const val NOTIF_EMERGENCY_ID = 8411
    }
}
