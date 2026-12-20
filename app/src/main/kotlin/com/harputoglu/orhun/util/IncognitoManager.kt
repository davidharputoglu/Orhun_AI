package com.harputoglu.orhun.util

import android.app.NotificationManager
import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OrhunNotificationListener

/**
 * Mode incognito avancé et mode Panic.
 *
 * En incognito : pas d'historique, pas de journal, pas d'internet, pas de contrôle
 * d'applications tierces, pas de rédaction de documents, pas d'apprentissage des contacts,
 * notifications capturées masquées. Le mode Panic efface immédiatement l'historique,
 * le journal et l'historique média.
 *
 * La sortie du mode incognito peut être protégée par un code PIN ou la biométrie
 * (voir prefs.incognitoLock et ui/IncognitoExitGate). La fermeture automatique et Panic
 * restent immédiates, sans vérification.
 */
object IncognitoManager {

    fun isActive(prefs: UserPreferences): Boolean = prefs.incognito

    fun start(prefs: UserPreferences) {
        prefs.incognito = true
        prefs.incognitoLastActivity = System.currentTimeMillis()
    }

    /** Active l'incognito et masque les notifications déjà affichées par Orhun. */
    fun startAndMask(context: Context, prefs: UserPreferences) {
        start(prefs)
        maskOwnNotifications(context)
        runCatching { OrhunNotificationListener.clearCaptured() }
    }

    /** Annule les notifications Orhun visibles (les suivantes seront ignorées tant que l'incognito est actif). */
    fun maskOwnNotifications(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancelAll()
        }
    }

    /** Vrai si Orhun peut afficher / garder ses notifications (faux en incognito). */
    fun notificationsAllowed(prefs: UserPreferences): Boolean = !prefs.incognito

    fun stop(prefs: UserPreferences) {
        prefs.incognito = false
        prefs.incognitoLastActivity = 0L
    }

    /** Met à jour l'heure de dernière activité (appelé quand l'utilisateur agit en incognito). */
    fun touch(prefs: UserPreferences) {
        if (prefs.incognito) prefs.incognitoLastActivity = System.currentTimeMillis()
    }

    /**
     * Ferme automatiquement l'incognito après inactivité (incognitoAutoCloseMinutes, 0 = jamais).
     * Retourne true si l'incognito vient d'être fermé et les données temporaires effacées.
     */
    suspend fun autoCloseIfIdle(prefs: UserPreferences): Boolean {
        if (!prefs.incognito) return false
        val minutes = prefs.incognitoAutoCloseMinutes
        if (minutes <= 0) return false
        val last = prefs.incognitoLastActivity
        if (last <= 0L) {
            touch(prefs)
            return false
        }
        val elapsed = System.currentTimeMillis() - last
        if (elapsed < minutes * 60_000L) return false
        wipeTransientData()
        stop(prefs)
        return true
    }

    /** Mode Panic : efface immédiatement les données temporaires puis quitte l'incognito. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun panic(context: Context, prefs: UserPreferences) {
        wipeTransientData()
        stop(prefs)
    }

    private suspend fun wipeTransientData() {
        val db = OrhunApp.database
        runCatching { db.chatDao().clearHistory() }
        runCatching { db.actionLogDao().clearAll() }
        runCatching { db.mediaDao().clearHistory() }
        runCatching { db.contactLogDao().clearLogs() }
    }

    fun allowsOnline(prefs: UserPreferences): Boolean =
        !prefs.incognito && !isChildRestricted(prefs)

    fun allowsAppControl(prefs: UserPreferences): Boolean =
        !prefs.incognito && !isChildRestricted(prefs)

    fun allowsDocumentWriting(prefs: UserPreferences): Boolean =
        !prefs.incognito && !isChildRestricted(prefs)

    fun allowsContactLearning(prefs: UserPreferences): Boolean =
        !prefs.incognito && !isChildRestricted(prefs) && prefs.contactLearningEnabled

    fun isChildRestricted(prefs: UserPreferences): Boolean =
        ProfileStore.isChildRestricted(prefs)
}
