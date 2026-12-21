package com.harputoglu.orhun.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences

/**
 * Point unique pour bloquer les écritures pendant le mode incognito et afficher
 * un message clair à l'utilisateur (au plus un message toutes les 1,5 s).
 */
object IncognitoWriteGate {

    @Volatile
    private var lastToastAt = 0L

    /** Affiche le message de blocage (throttlé pour éviter une file de messages). */
    fun notifyBlocked(context: Context, messageRes: Int = R.string.incognito_write_blocked) {
        val now = System.currentTimeMillis()
        if (now - lastToastAt < 1500L) return
        lastToastAt = now
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(app, messageRes, Toast.LENGTH_SHORT).show() }
        }
    }

    fun isIncognito(context: Context): Boolean = runCatching {
        UserPreferences(context.applicationContext).incognito
    }.getOrDefault(false)

    /** Retourne true (et affiche le message) si l'écriture est interdite en incognito. */
    fun blocks(
        context: Context,
        prefs: UserPreferences,
        messageRes: Int = R.string.incognito_write_blocked
    ): Boolean {
        if (!prefs.incognito) return false
        notifyBlocked(context, messageRes)
        return true
    }
}
