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
import com.harputoglu.orhun.ui.SendMessageActivity
import com.harputoglu.orhun.util.MessageSender
import com.harputoglu.orhun.util.ScheduledMessageScheduler
import com.harputoglu.orhun.util.ScheduledMessageStore

/**
 * À l'heure dite : retire le message programmé et affiche une notification avec le texte prêt.
 * Un appui sur la notification (ou sur « Envoyer ») ouvre WhatsApp ou SMS avec le message pré-rempli.
 */
class ScheduledMessageReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getIntExtra(ScheduledMessageScheduler.EXTRA_ID, 0)
        val stored = ScheduledMessageStore.byId(app, id)
        val msgApp = stored?.app ?: intent.getStringExtra(ScheduledMessageScheduler.EXTRA_APP) ?: return
        val number = stored?.number ?: intent.getStringExtra(ScheduledMessageScheduler.EXTRA_NUMBER) ?: return
        val name = stored?.contactName ?: intent.getStringExtra(ScheduledMessageScheduler.EXTRA_NAME).orEmpty()
        val message = stored?.message ?: intent.getStringExtra(ScheduledMessageScheduler.EXTRA_MESSAGE) ?: return
        if (id != 0) ScheduledMessageStore.remove(app, id)

        val appLabel = MessageSender.appLabel(msgApp)
        val title = app.getString(R.string.sched_msg_notif_title, name.ifBlank { number })
        val body = app.getString(R.string.sched_msg_notif_text, appLabel, message)
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL,
                        app.getString(R.string.sched_msg_channel),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = app.getString(R.string.sched_msg_channel_desc)
                    }
                )
            }
            val launch = Intent(app, SendMessageActivity::class.java).apply {
                putExtra(SendMessageActivity.EXTRA_APP, msgApp)
                putExtra(SendMessageActivity.EXTRA_NUMBER, number)
                putExtra(SendMessageActivity.EXTRA_MESSAGE, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pi = PendingIntent.getActivity(
                app,
                NOTIF_BASE + (id and 0xFF),
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_orhun)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi)
                .addAction(0, app.getString(R.string.sched_msg_action_send), pi)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIF_BASE + (id and 0xFFF), notification)
        }
    }

    companion object {
        const val CHANNEL = "orhun_scheduled_messages"
        private const val NOTIF_BASE = 8600
    }
}
