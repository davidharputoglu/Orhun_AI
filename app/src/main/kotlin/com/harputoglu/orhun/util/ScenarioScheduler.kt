package com.harputoglu.orhun.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.receiver.ScenarioReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Planifie les scénarios horaires avec AlarmManager.
 * Chaque scénario actif de type « heure » reçoit une alarme au prochain créneau ;
 * [ScenarioReceiver] la relance après exécution via [reschedule].
 */
object ScenarioScheduler {

    private const val REQ_BASE = 4200

    fun reschedule(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch { rescheduleNow(app) }
    }

    /** Replanifie en attendant la fin : à utiliser dans un récepteur avant de rendre la main. */
    suspend fun rescheduleNow(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val scenarios = runCatching { OrhunApp.database.scenarioDao().getAllEnabled() }
            .getOrDefault(emptyList())
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        for (s in scenarios) {
            val trigger = when (s.conditionType) {
                ScenarioEngine.COND_TIME -> nextTrigger(s.conditionValue)
                ScenarioEngine.COND_WEEKLY -> nextWeeklyTrigger(s.conditionValue)
                else -> null
            } ?: continue
            if (am != null) schedule(am, trigger, pendingIntent(app, s.id))
        }
    }

    fun cancel(context: Context, scenarioId: Long) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(pendingIntent(app, scenarioId)) }
    }

    /** Prochaine occurrence (heure, minute) parmi les créneaux de [value], strictement après [now]. */
    fun nextTrigger(value: String, now: Calendar = Calendar.getInstance()): Long? {
        val tokens = value.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        var best: Long? = null
        for (token in tokens) {
            val parsed = ScenarioEngine.parseTime(token) ?: continue
            val candidate = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, parsed.first)
                set(Calendar.MINUTE, parsed.second)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            if (best == null || candidate < best!!) best = candidate
        }
        return best
    }

    /** Prochaine occurrence d'un planning « jours|heures », strictement après [now]. */
    fun nextWeeklyTrigger(value: String, now: Calendar = Calendar.getInstance()): Long? {
        val (daySet, timeList) = ScenarioEngine.parseWeekly(value)
        if (daySet.isEmpty() || timeList.isEmpty()) return null
        var best: Long? = null
        for (offset in 0..7) {
            val dayCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val dow = dayCal.get(Calendar.DAY_OF_WEEK)
            val iso = if (dow == Calendar.SUNDAY) 7 else dow - 1
            if (iso !in daySet) continue
            for ((hour, minute) in timeList) {
                val candidate = (now.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, offset)
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                if (candidate > now.timeInMillis && (best == null || candidate < best!!)) best = candidate
            }
        }
        return best
    }

    private fun pendingIntent(app: Context, scenarioId: Long): PendingIntent {
        val intent = Intent(app, ScenarioReceiver::class.java).apply {
            action = ScenarioReceiver.ACTION_SCENARIO_TIME
            putExtra(ScenarioReceiver.EXTRA_SCENARIO_ID, scenarioId)
        }
        return PendingIntent.getBroadcast(
            app,
            REQ_BASE + scenarioId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun schedule(am: AlarmManager, triggerAt: Long, pi: PendingIntent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }
}
