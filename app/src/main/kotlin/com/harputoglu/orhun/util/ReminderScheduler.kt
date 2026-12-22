package com.harputoglu.orhun.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.harputoglu.orhun.receiver.ReminderReceiver

/** Rappels : une alarme AlarmManager déclenche [ReminderReceiver] qui affiche la notification. */
object ReminderScheduler {

    const val EXTRA_TEXT = "reminder_text"
    const val EXTRA_ID = "reminder_id"
    private const val REQ_BASE = 9100
    private const val PREFS = "orhun_reminders"
    private const val KEY_IDS = "scheduled_ids"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Identifiants des rappels encore programmés (pour pouvoir les annuler à l'effacement total). */
    private fun trackedIds(context: Context): Set<Int> =
        prefs(context).getStringSet(KEY_IDS, emptySet())?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

    private fun remember(context: Context, id: Int) {
        val ids = trackedIds(context).toMutableSet()
        ids.add(id)
        prefs(context).edit().putStringSet(KEY_IDS, ids.map { it.toString() }.toSet()).apply()
    }

    private fun forget(context: Context, id: Int) {
        val ids = trackedIds(context).toMutableSet()
        if (!ids.remove(id)) return
        prefs(context).edit().putStringSet(KEY_IDS, ids.map { it.toString() }.toSet()).apply()
    }

    fun schedule(
        context: Context,
        text: String,
        triggerAtMillis: Long,
        id: Int = (System.currentTimeMillis() and 0x7FFF).toInt()
    ) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(app, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TEXT, text)
            putExtra(EXTRA_ID, id)
        }
        val pi = PendingIntent.getBroadcast(
            app,
            REQ_BASE + id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val scheduled = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }.isSuccess
        if (scheduled) remember(app, id)
    }

    fun cancel(context: Context, id: Int) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(app, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TEXT, "")
            putExtra(EXTRA_ID, id)
        }
        val pi = PendingIntent.getBroadcast(
            app,
            REQ_BASE + id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { am.cancel(pi) }
        forget(app, id)
    }

    /** Annule toutes les alarmes de rappel connues et efface leurs identifiants. */
    fun cancelAll(context: Context) {
        val app = context.applicationContext
        trackedIds(app).forEach { id -> runCatching { cancel(app, id) } }
        prefs(app).edit().clear().commit()
    }
}
