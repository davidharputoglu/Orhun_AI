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
import com.harputoglu.orhun.service.OrhunAccessibilityService
import com.harputoglu.orhun.ui.SendMessageActivity
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.AppPermissionGate
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.MessageSender
import com.harputoglu.orhun.util.ScheduledMessageScheduler
import com.harputoglu.orhun.util.ScheduledMessageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * À l'heure dite :
 * - pour WhatsApp, si le service d'accessibilité Orhun est actif et WhatsApp autorisé,
 *   ouvre la conversation et appuie réellement sur Envoyer (envoi automatique) ;
 * - sinon (SMS, accessibilité coupée, permission absente, écran verrouillé…),
 *   affiche une notification avec le texte prêt : un appui ouvre WhatsApp ou SMS pré-rempli.
 */
class ScheduledMessageReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (UserPreferences(app).incognito) return
        val id = intent.getIntExtra(ScheduledMessageScheduler.EXTRA_ID, 0)
        val stored = ScheduledMessageStore.byId(app, id)
        val msgApp = stored?.app ?: intent.getStringExtra(ScheduledMessageScheduler.EXTRA_APP) ?: return
        val number = stored?.number ?: intent.getStringExtra(ScheduledMessageScheduler.EXTRA_NUMBER) ?: return
        val name = stored?.contactName ?: intent.getStringExtra(ScheduledMessageScheduler.EXTRA_NAME).orEmpty()
        val message = stored?.message ?: intent.getStringExtra(ScheduledMessageScheduler.EXTRA_MESSAGE) ?: return
        if (id != 0) ScheduledMessageStore.remove(app, id)

        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val prefs = UserPreferences(app)
                var autoStarted = false
                if (msgApp == UserPreferences.APP_WHATSAPP &&
                    !prefs.incognito && !IncognitoManager.isChildRestricted(prefs)
                ) {
                    val service = OrhunAccessibilityService.instance
                    if (service != null && OrhunAccessibilityService.isEnabled(app)) {
                        val decision = runCatching { AppPermissionGate.getDecision(PKG_WHATSAPP) }
                            .getOrDefault(UserPreferences.PERMISSION_ASK)
                        if (decision == UserPreferences.PERMISSION_ONCE) {
                            runCatching { AppPermissionGate.consumeOnce(PKG_WHATSAPP) }
                        }
                        if (decision == UserPreferences.PERMISSION_ALLOW ||
                            decision == UserPreferences.PERMISSION_ONCE
                        ) {
                            autoStarted = true
                            service.sendWhatsAppAuto(number, message) { sent ->
                                if (sent) {
                                    CoroutineScope(Dispatchers.Main).launch {
                                        if (!prefs.incognito) runCatching {
                                            ActionLogger.log(
                                                app, prefs, ActionLogger.TYPE_CONTACT,
                                                "Message WhatsApp envoyé à ${name.ifBlank { number }}"
                                            )
                                        }
                                        notifyResult(app, id, true, msgApp, number, name, message)
                                    }
                                } else {
                                    notifyResult(app, id, false, msgApp, number, name, message)
                                }
                            }
                        }
                    }
                }
                if (!autoStarted) notifyResult(app, id, false, msgApp, number, name, message)
            } finally {
                pending.finish()
            }
        }
    }

    private fun notifyResult(
        app: Context,
        id: Int,
        sent: Boolean,
        msgApp: String,
        number: String,
        name: String,
        message: String
    ) {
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
            val appLabel = MessageSender.appLabel(msgApp)
            val who = name.ifBlank { number }
            if (sent) {
                val body = app.getString(R.string.sched_msg_notif_text, appLabel, message)
                val notification = NotificationCompat.Builder(app, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_orhun)
                    .setContentTitle(app.getString(R.string.sched_msg_auto_sent_title, who))
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
                nm.notify(NOTIF_BASE + (id and 0xFFF), notification)
                return
            }
            // Envoi automatique impossible (SMS, service coupé, permission absente, écran verrouillé…) :
            // notification avec le message prêt à envoyer.
            val title = app.getString(R.string.sched_msg_notif_title, who)
            val bodyText = app.getString(R.string.sched_msg_notif_text, appLabel, message)
            val body = if (msgApp == UserPreferences.APP_WHATSAPP) {
                app.getString(R.string.sched_msg_auto_failed_text, appLabel) + "\n" + bodyText
            } else {
                bodyText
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
        private const val PKG_WHATSAPP = "com.whatsapp"
    }
}
