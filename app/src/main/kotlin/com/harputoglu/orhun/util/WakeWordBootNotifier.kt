package com.harputoglu.orhun.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ui.WakeWordBootActivity

/**
 * Notification affichée au démarrage quand l'écoute ne peut pas reprendre seule
 * (Android 13+ ou permission d'affichage par-dessus absente) : Android n'accorde pas le
 * micro à un service lancé en arrière-plan. Un toucher ouvre l'activité transparente,
 * qui relance l'écoute au premier plan.
 */
object WakeWordBootNotifier {
    const val CHANNEL_ID = "orhun_wake_boot"
    const val NOTIFICATION_ID = 4422
    private const val REQUEST_CODE = 4422

    /** Affiche la notification de relance. Renvoie faux si elle ne peut pas être affichée. */
    fun show(context: Context): Boolean {
        val app = context.applicationContext
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                AppLog.log("wake", "relance après redémarrage : permission notifications absente")
                return@runCatching false
            }
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return@runCatching false
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    app.getString(R.string.wake_boot_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
            val open = PendingIntent.getActivity(
                app,
                REQUEST_CODE,
                Intent(app, WakeWordBootActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_orhun)
                .setContentTitle(app.getString(R.string.wake_boot_notification_title))
                .setContentText(app.getString(R.string.wake_boot_notification_text))
                .setContentIntent(open)
                .addAction(0, app.getString(R.string.wake_boot_restart), open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
            AppLog.log("wake", "relance après redémarrage : notification affichée")
            true
        }.getOrDefault(false)
    }

    /** Retire la notification de relance (après un toucher ou un démarrage réussi). */
    fun cancel(context: Context) {
        val app = context.applicationContext
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
    }
}
