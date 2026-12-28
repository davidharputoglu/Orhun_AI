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

    /**
     * Retrouve l'application la plus proche du nom demandé (nom exact, début, partie du nom,
     * mots dans un autre ordre ou petite faute). Fonction pure, sans accès Android.
     */
    fun match(query: String, apps: List<App>): App? {
        val qNorm = PhoneticMatcher.normalize(query)
        if (qNorm.isEmpty()) return null
        val qFlat = qNorm.replace(" ", "")
        if (qFlat.length < 2) return null
        val qTokens = qNorm.split(' ').filter { it.length >= 2 }
        return apps.mapNotNull { app ->
            val norm = PhoneticMatcher.normalize(app.label)
            if (norm.isEmpty()) return@mapNotNull null
            val flat = norm.replace(" ", "")
            val score: Int? = when {
                norm == qNorm || flat == qFlat -> 0
                qFlat.length >= 2 && flat.startsWith(qFlat) -> 1
                qFlat.length >= 2 && flat.contains(qFlat) ->
                    2 + (flat.length - qFlat.length).coerceAtMost(8)
                else -> {
                    val labelTokens = norm.split(' ').filter { it.isNotBlank() }
                    val allTokens = qTokens.isNotEmpty() && qTokens.all { qt ->
                        labelTokens.any { lt -> lt == qt || lt.startsWith(qt) }
                    }
                    if (allTokens) 12
                    else {
                        val fuzzy = PhoneticMatcher.matchScore(qNorm, app.label)
                            ?: PhoneticMatcher.matchScore(qFlat, flat)
                        if (fuzzy != null && fuzzy <= 15) fuzzy else null
                    }
                }
            }
            score?.let { app to it }
        }.minWithOrNull(
            compareBy<Pair<App, Int>> { it.second }
                .thenBy { it.first.label.length }
                .thenBy { it.first.label.lowercase(Locale.ROOT) }
        )?.first
    }
}
