package com.harputoglu.orhun.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.harputoglu.orhun.util.BackupManager
import com.harputoglu.orhun.util.ScenarioScheduler
import com.harputoglu.orhun.util.ScheduledMessageStore
import com.harputoglu.orhun.util.UpdateManager

/** Après un redémarrage ou une mise à jour : replanifie les scénarios horaires. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching { ScenarioScheduler.reschedule(context.applicationContext) }
            runCatching { ScheduledMessageStore.rescheduleAll(context.applicationContext) }
            runCatching { BackupManager.ensureScheduled(context.applicationContext) }
            runCatching { UpdateManager.ensureScheduled(context.applicationContext) }
        }
    }
}
