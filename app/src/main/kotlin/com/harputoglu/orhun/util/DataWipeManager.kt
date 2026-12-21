package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Effacement complet des données locales de l'application (bouton « Effacer toutes mes
 * données »). Bloqué en mode incognito : aucune écriture n'est faite sur le téléphone.
 */
object DataWipeManager {

    /**
     * Supprime toutes les données utilisateur : base locale, préférences, fichiers privés
     * (notes et images, polices importées, profils stylistiques, packs de langue, journaux,
     * modèles téléchargés, exports/sauvegardes internes) et caches.
     * Retourne false si l'effacement est refusé (incognito) ou échoue.
     */
    suspend fun wipeAll(context: Context): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return@withContext false
        val result = runCatching {
            runCatching { OrhunApp.database.clearAllTables() }.getOrThrow()
            // Préférences : effacement direct, sans passer par les setters.
            prefs.prefs.edit().clear().commit()
            // Messages programmés, rappels et alarme d'export planifié (hors base et hors orhun_prefs).
            runCatching { ScheduledMessageStore.clearAll(app) }
            runCatching { ReminderScheduler.cancelAll(app) }
            runCatching { BackupManager.schedule(app, prefs) }
            deleteChildren(app.filesDir)
            deleteChildren(app.cacheDir)
            // Stockage externe de l'application, y compris une éventuelle carte SD.
            runCatching {
                app.getExternalFilesDirs(null).filterNotNull().forEach { dir -> deleteChildren(dir) }
            }
            // Ancien emplacement externe éventuel.
            runCatching {
                @Suppress("DEPRECATION")
                app.externalMediaDirs?.forEach { dir ->
                    if (dir != null && dir.absolutePath.contains(app.packageName)) deleteChildren(dir)
                }
            }
            true
        }.getOrDefault(false)
        result
    }

    private fun deleteChildren(dir: File?) {
        if (dir == null || !dir.exists()) return
        runCatching {
            dir.listFiles()?.forEach { child -> runCatching { child.deleteRecursively() } }
        }
    }
}
