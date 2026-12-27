package com.harputoglu.orhun.util

import android.content.Context
import android.content.Intent
import java.text.Collator
import java.util.Locale

/** Liste des applications installées qui ont une icône de lancement. */
object InstalledApps {

    data class App(val label: String, val packageName: String)

    fun launchable(context: Context): List<App> {
        val app = context.applicationContext
        val pm = app.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        // Pas de MATCH_DEFAULT_ONLY : certaines applications déclarent CATEGORY_LAUNCHER
        // sans CATEGORY_DEFAULT, et disparaîtraient de la liste déroulante.
        val resolved = runCatching {
            pm.queryIntentActivities(intent, 0)
        }.getOrDefault(emptyList())
        val collator = Collator.getInstance(Locale.getDefault())
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == app.packageName) return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrNull()
                if (label.isNullOrEmpty()) return@mapNotNull null
                App(label, pkg)
            }
            .distinctBy { it.packageName }
            .sortedWith(compareBy(collator) { it.label.lowercase(Locale.getDefault()) })
    }
}
