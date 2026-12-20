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
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }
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
    }
}
