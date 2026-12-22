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
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.MainActivity
import java.util.concurrent.atomic.AtomicInteger

/**
 * Notifications visibles quand Orhun utilise internet ou contrôle une autre application.
 * Respecte les interrupteurs des réglages et le mode incognito (aucune notification).
 */
object ActivityNotifier {

    const val CHANNEL_ID = "orhun_activity"
    private const val BASE_ID = 9200
    private val counter = AtomicInteger(0)

    /** Affiche une notification pour une action de type internet ou contrôle d'application. */
    fun notifyActivity(context: Context, prefs: UserPreferences, type: String, detail: String) {
        if (prefs.incognito) return
        val app = context.applicationContext
        val (titleRes, textRes) = when (type) {
            ActionLogger.TYPE_INTERNET -> {
                if (!prefs.notifyInternet) return
                R.string.sec2_apps_notif_internet_title to R.string.sec2_apps_notif_internet_text
            }
            ActionLogger.TYPE_APP_CONTROL -> {
                if (!prefs.notifyAppControl) return
                R.string.sec2_apps_notif_app_title to R.string.sec2_apps_notif_app_text
            }
            else -> return
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        app.getString(R.string.sec2_apps_notif_channel),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            val pi = PendingIntent.getActivity(
                app,
                0,
                Intent(app, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val shortDetail = detail.trim().take(120).ifBlank { app.getString(R.string.app_name) }
            val notification = NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_orhun)
                .setContentTitle(app.getString(titleRes))
                .setContentText(app.getString(textRes, shortDetail))
                .setStyle(NotificationCompat.BigTextStyle().bigText(app.getString(textRes, shortDetail)))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setSilent(true)
                .build()
            val id = BASE_ID + (counter.incrementAndGet() % 1000)
            nm.notify(id, notification)
        }
    }
}
