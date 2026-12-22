package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.ActionLogEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Journal des actions : internet, contrôle d'applications, documents, contacts, permissions.
 * Rien n'est écrit en mode incognito ou si le journal est désactivé.
 * Les entrées de plus de 30 jours sont supprimées automatiquement.
 */
object ActionLogger {

    const val TYPE_INTERNET = "internet"
    const val TYPE_APP_CONTROL = "app_control"
    const val TYPE_DOCUMENT = "document"
    const val TYPE_CONTACT = "contact"
    const val TYPE_PERMISSION = "permission"
    const val TYPE_SYSTEM = "system"

    private const val MAX_AGE_MS = 30L * 24 * 3600 * 1000
    private const val MAX_DETAIL = 500

    suspend fun log(context: Context, prefs: UserPreferences, type: String, detail: String) {
        if (prefs.incognito || !prefs.actionLogEnabled) return
        val clean = detail.trim().take(MAX_DETAIL)
        runCatching {
            val dao = OrhunApp.database.actionLogDao()
            dao.insert(ActionLogEntity(type = type, detail = clean))
            dao.deleteOlderThan(System.currentTimeMillis() - MAX_AGE_MS)
        }
        // Notification visible pour l'usage d'internet et le contrôle d'applications.
        ActivityNotifier.notifyActivity(context, prefs, type, clean)
    }

    suspend fun recent(limit: Int = 300): List<ActionLogEntity> =
        runCatching { OrhunApp.database.actionLogDao().getRecent(limit) }.getOrDefault(emptyList())

    suspend fun clear() {
        if (IncognitoWriteGate.isIncognito(OrhunApp.appContext)) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return
        }
        runCatching { OrhunApp.database.actionLogDao().clearAll() }
    }

    fun format(entry: ActionLogEntity): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return "${fmt.format(Date(entry.timestamp))} · ${entry.type} · ${entry.detail}"
    }
}
