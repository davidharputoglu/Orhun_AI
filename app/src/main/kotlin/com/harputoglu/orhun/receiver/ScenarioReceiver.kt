package com.harputoglu.orhun.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.ScenarioEngine
import com.harputoglu.orhun.util.ScenarioExecutor
import com.harputoglu.orhun.util.ScenarioScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Reçoit les alarmes horaires des scénarios et les changements d'état
 * (démarrage, connexion, alimentation) pour évaluer les conditions.
 */
class ScenarioReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SCENARIO_TIME = "com.harputoglu.orhun.action.SCENARIO_TIME"
        const val EXTRA_SCENARIO_ID = "scenario_id"

        fun isWifiConnected(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }

        fun isInternetAvailable(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        fun batteryLevel(context: Context): Int {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return -1
            return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }

        fun isCharging(context: Context): Boolean {
            return runCatching {
                val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            }.getOrDefault(false)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferences(app)
                when (intent.action) {
                    ACTION_SCENARIO_TIME -> {
                        val id = intent.getLongExtra(EXTRA_SCENARIO_ID, -1L)
                        val cal = Calendar.getInstance()
                        val hour = cal.get(Calendar.HOUR_OF_DAY)
                        val minute = cal.get(Calendar.MINUTE)
                        val pid = prefs.activeProfileId
                        val scenario = runCatching {
                            val dao = OrhunApp.database.scenarioDao()
                            if (pid > 0) dao.getAllEnabledForProfile(pid) else dao.getAllEnabled()
                        }.getOrDefault(emptyList()).firstOrNull { it.id == id }
                        if (scenario != null) {
                            val dow = cal.get(Calendar.DAY_OF_WEEK)
                            val isoDay = if (dow == Calendar.SUNDAY) 7 else dow - 1
                            val due = when (scenario.conditionType) {
                                ScenarioEngine.COND_TIME -> ScenarioEngine.matchesTimeNear(
                                    scenario.conditionValue, hour, minute
                                )
                                ScenarioEngine.COND_WEEKLY -> ScenarioEngine.matchesWeeklyNear(
                                    scenario.conditionValue, isoDay, hour, minute
                                )
                                else -> false
                            }
                            if (due) ScenarioExecutor.execute(app, scenario.actionType, scenario.actionValue, prefs)
                        }
                        runCatching { ScenarioScheduler.rescheduleNow(app) }
                    }

                    Intent.ACTION_BOOT_COMPLETED -> runCatching { ScenarioScheduler.rescheduleNow(app) }

                    else -> {
                        val wifi = isWifiConnected(app)
                        val internet = isInternetAvailable(app)
                        val level = batteryLevel(app)
                        val charging = isCharging(app)
                        ScenarioExecutor.runForCondition(app, prefs, ScenarioEngine.COND_WIFI) {
                            ScenarioEngine.matchesWifi(it, wifi)
                        }
                        ScenarioExecutor.runForCondition(app, prefs, ScenarioEngine.COND_INTERNET) {
                            ScenarioEngine.matchesWifi(it, internet)
                        }
                        if (level >= 0) {
                            ScenarioExecutor.runForCondition(app, prefs, ScenarioEngine.COND_BATTERY) {
                                ScenarioEngine.matchesBattery(it, level, charging)
                            }
                        }
                        runCatching { ScenarioExecutor.runLocationAndCalendarChecks(app, prefs) }
                    }
                }
            } catch (e: Exception) {
                // Rien à faire : un scénario en erreur ne doit pas arrêter l'application.
            } finally {
                pending.finish()
            }
        }
    }
}
