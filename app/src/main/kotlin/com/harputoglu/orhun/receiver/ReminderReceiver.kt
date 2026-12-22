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
import com.harputoglu.orhun.ui.MainActivity
import com.harputoglu.orhun.util.ReminderScheduler

/** Affiche la notification d'un rappel programmé. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val text = intent.getStringExtra(ReminderScheduler.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return
        val id = intent.getIntExtra(ReminderScheduler.EXTRA_ID, 1)
        runCatching { ReminderScheduler.cancel(app, id) }
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_REMINDERS,
                        app.getString(R.string.auto_reminder_channel_name),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = app.getString(R.string.auto_reminder_channel_desc)
                    }
                )
            }
            val pi = PendingIntent.getActivity(
                app,
                id,
                Intent(app, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_REMINDERS)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(app.getString(R.string.auto_reminder_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(REMINDER_NOTIF_BASE + (id and 0xFFF), notification)
        }
    }

    companion object {
        const val CHANNEL_REMINDERS = "orhun_reminders"
        private const val REMINDER_NOTIF_BASE = 8200
    }
}
