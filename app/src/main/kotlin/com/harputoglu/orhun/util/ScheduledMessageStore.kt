package com.harputoglu.orhun.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.harputoglu.orhun.receiver.ScheduledMessageReceiver
import org.json.JSONArray
import org.json.JSONObject

/** Message programmé : application, destinataire, texte et heure d'envoi. */
data class ScheduledMessage(
    val id: Int,
    val app: String,
    val number: String,
    val contactName: String,
    val message: String,
    val triggerAt: Long
)

/**
 * Stocke les messages programmés (préférences locales, JSON) et pose leur alarme.
 * Au réveil, [ScheduledMessageReceiver] affiche une notification prête à envoyer.
 */
object ScheduledMessageStore {
    private const val PREFS = "orhun_scheduled_messages"
    private const val KEY_ITEMS = "items"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(context: Context): List<ScheduledMessage> {
        val raw = prefs(context).getString(KEY_ITEMS, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = ArrayList<ScheduledMessage>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                ScheduledMessage(
                    id = o.optInt("id"),
                    app = o.optString("app"),
                    number = o.optString("number"),
                    contactName = o.optString("name"),
                    message = o.optString("message"),
                    triggerAt = o.optLong("triggerAt")
                )
            )
        }
        return out
    }

    private fun save(context: Context, list: List<ScheduledMessage>) {
        if (IncognitoWriteGate.isIncognito(context)) {
            IncognitoWriteGate.notifyBlocked(context)
            return
        }
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("app", item.app)
                    put("number", item.number)
                    put("name", item.contactName)
                    put("message", item.message)
                    put("triggerAt", item.triggerAt)
                }
            )
        }
        prefs(context).edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    fun add(
        context: Context,
        app: String,
        number: String,
        contactName: String,
        message: String,
        triggerAt: Long
    ): ScheduledMessage {
        if (IncognitoWriteGate.isIncognito(context)) {
            IncognitoWriteGate.notifyBlocked(context)
            return ScheduledMessage(0, app, number, contactName, message, triggerAt)
        }
        val existing = all(context)
        var id = (System.currentTimeMillis() and 0x7FFF).toInt().let { if (it == 0) 1 else it }
        while (existing.any { it.id == id }) id = ((id + 1) and 0x7FFF).let { if (it == 0) 1 else it }
        val item = ScheduledMessage(id, app, number, contactName, message, triggerAt)
        save(context, existing + item)
        ScheduledMessageScheduler.schedule(context, item)
        return item
    }

    fun byId(context: Context, id: Int): ScheduledMessage? = all(context).firstOrNull { it.id == id }

    fun remove(context: Context, id: Int) {
        if (IncognitoWriteGate.isIncognito(context)) return
        save(context, all(context).filter { it.id != id })
    }

    /** Après un redémarrage : repose les alarmes des messages encore à venir. */
    fun rescheduleAll(context: Context) {
        if (IncognitoWriteGate.isIncognito(context)) return
        val now = System.currentTimeMillis()
        val future = all(context).filter { it.triggerAt > now }
        save(context, future)
        future.forEach { ScheduledMessageScheduler.schedule(context, it) }
    }

    /** Annule les alarmes et efface tous les messages programmés (effacement total). */
    fun clearAll(context: Context) {
        if (IncognitoWriteGate.isIncognito(context)) return
        val items = all(context)
        items.forEach { item -> runCatching { ScheduledMessageScheduler.cancel(context, item.id) } }
        prefs(context).edit().clear().commit()
    }
}

/** Pose l'alarme exacte (si autorisée) du message programmé. */
object ScheduledMessageScheduler {
    const val EXTRA_ID = "sched_id"
    const val EXTRA_APP = "sched_app"
    const val EXTRA_NUMBER = "sched_number"
    const val EXTRA_NAME = "sched_name"
    const val EXTRA_MESSAGE = "sched_message"
    private const val REQ_BASE = 9700

    fun cancel(context: Context, id: Int) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(app, ScheduledMessageReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            app,
            REQ_BASE + id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { am.cancel(pi) }
    }

    fun schedule(context: Context, item: ScheduledMessage) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(app, ScheduledMessageReceiver::class.java).apply {
            putExtra(EXTRA_ID, item.id)
            putExtra(EXTRA_APP, item.app)
            putExtra(EXTRA_NUMBER, item.number)
            putExtra(EXTRA_NAME, item.contactName)
            putExtra(EXTRA_MESSAGE, item.message)
        }
        val pi = PendingIntent.getBroadcast(
            app,
            REQ_BASE + item.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAt, pi)
            }
        }
    }
}
