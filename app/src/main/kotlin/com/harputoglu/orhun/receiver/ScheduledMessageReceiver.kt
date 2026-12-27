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
import com.harputoglu.orhun.util.PreferredApps
import com.harputoglu.orhun.util.ScheduledMessageScheduler
import com.harputoglu.orhun.util.ScheduledMessageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * À l'heure dite :
 * - si le service d'accessibilité Orhun est actif et l'application autorisée,
 *   ouvre la conversation et appuie réellement sur Envoyer (envoi automatique) ;
 * - sinon (SMS, accessibilité coupée, permission absente, écran verrouillé…),
 *   affiche une notification avec le texte prêt : un appui ouvre l'application pré-remplie.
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
                deliver(app, id, msgApp, number, name, message)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val CHANNEL = "orhun_scheduled_messages"
        private const val NOTIF_BASE = 8600
        private const val PKG_WHATSAPP = "com.whatsapp"

        /**
         * Envoie ou prépare un message. Réutilisé par les messages programmés
         * et par les automatisations simples (envoi à jours et heures choisis).
         */
        suspend fun deliver(
            context: Context,
            id: Int,
            msgApp: String,
            number: String,
            name: String,
            message: String
        ) {
            val app = context.applicationContext
            val prefs = UserPreferences(app)
            if (prefs.incognito) return
            val childRestricted = IncognitoManager.isChildRestricted(prefs)
            val svc = OrhunAccessibilityService.instance
            val serviceActive = svc != null && OrhunAccessibilityService.isEnabled(app)
            val targetReachable = PreferredApps.conversationUri(msgApp, number, message) != null
            var autoStarted = false

            if (serviceActive && svc != null) {
                val permissionPkg = when {
                    msgApp == UserPreferences.APP_WHATSAPP -> PKG_WHATSAPP
                    PreferredApps.supportsAutoSend(msgApp) -> PreferredApps.packageFor(msgApp)
                    else -> null
                }
                if (permissionPkg != null) {
                    val installed = MessageSender.isInstalled(app, msgApp)
                    val decision = if (installed) {
                        runCatching { AppPermissionGate.getDecision(permissionPkg) }
                            .getOrDefault(UserPreferences.PERMISSION_ASK)
                    } else {
                        UserPreferences.PERMISSION_ASK
                    }
                    val canAuto = MessageSender.shouldAttemptAutoSend(
                        app = msgApp,
                        installed = installed,
                        accessibilityActive = true,
                        permission = decision,
                        incognito = prefs.incognito,
                        childRestricted = childRestricted,
                        targetReachable = targetReachable
                    )
                    if (canAuto) {
                        if (decision == UserPreferences.PERMISSION_ONCE) {
                            runCatching { AppPermissionGate.consumeOnce(permissionPkg) }
                        }
                        autoStarted = true
                        val onResult: (Boolean) -> Unit = { sent ->
                            handleSendResult(app, prefs, id, msgApp, number, name, message, sent)
                        }
                        if (msgApp == UserPreferences.APP_WHATSAPP) {
                            svc.sendWhatsAppAuto(number, message, onResult)
                        } else {
                            val pkg = PreferredApps.packageFor(msgApp)
                            if (pkg != null) {
                                svc.sendMessageAuto(pkg, number, message, onResult = onResult)
                            } else {
                                autoStarted = false
                            }
                        }
                    }
                }
            }
            if (!autoStarted) notifyResult(app, id, false, msgApp, number, name, message)
        }

        private fun handleSendResult(
            app: Context,
            prefs: UserPreferences,
            id: Int,
            msgApp: String,
            number: String,
            name: String,
            message: String,
            sent: Boolean
        ) {
            if (sent) {
                CoroutineScope(Dispatchers.Main).launch {
                    if (!prefs.incognito) runCatching {
                        ActionLogger.log(
                            app, prefs, ActionLogger.TYPE_CONTACT,
                            "Message ${MessageSender.appLabel(msgApp)} envoyé à ${name.ifBlank { number }}"
                        )
                    }
                    notifyResult(app, id, true, msgApp, number, name, message)
                }
            } else {
                notifyResult(app, id, false, msgApp, number, name, message)
            }
        }

        /** Signale un problème d'exécution (contact introuvable, par exemple). */
        fun notifyProblem(context: Context, text: String) {
            val app = context.applicationContext
            runCatching {
                ensureChannel(app)
                val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val notification = NotificationCompat.Builder(app, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_orhun)
                    .setContentTitle(app.getString(R.string.sched_msg_channel))
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build()
                nm.notify(
                    NOTIF_BASE + 0x1000 + (System.currentTimeMillis().toInt() and 0xFFF),
                    notification
                )
            }
        }

        private fun ensureChannel(app: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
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
                ensureChannel(app)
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
                    NOTIF_BASE + (id and 0xFFF),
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
    }
}
