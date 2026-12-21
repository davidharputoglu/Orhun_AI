package com.harputoglu.orhun.util

import android.app.NotificationManager
import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OrhunNotificationListener
import com.harputoglu.orhun.ui.overlay.RobotState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Mode incognito avancé et mode Panic.
 *
 * En incognito : rien n'est écrit sur le disque pour la session en cours. La conversation
 * et les données temporaires vivent uniquement en mémoire RAM ([IncognitoMemory]), puis
 * sont effacées à la sortie, à la fermeture automatique ou avec Panic. Pas de journal,
 * pas d'internet, pas de contrôle d'applications tierces, pas de rédaction de documents,
 * pas d'apprentissage des contacts, pas de synchronisation, permissions non mémorisées,
 * notifications capturées masquées, overlay discret avec bordure rouge.
 *
 * La sortie du mode incognito peut être protégée par un code PIN ou la biométrie
 * (voir prefs.incognitoLock et ui/IncognitoExitGate). La fermeture automatique et Panic
 * restent immédiates, sans vérification.
 */
object IncognitoManager {

    private val _active = MutableStateFlow(false)
    /** État observable du mode incognito pour l'interface. */
    val active: StateFlow<Boolean> = _active

    /** Recale l'état observable sur la préférence enregistrée (au démarrage de l'application). */
    fun sync(prefs: UserPreferences) {
        _active.value = prefs.incognito
    }

    fun isActive(prefs: UserPreferences): Boolean = prefs.incognito

    fun start(prefs: UserPreferences) {
        IncognitoMemory.clear()
        prefs.incognito = true
        prefs.incognitoLastActivity = System.currentTimeMillis()
        _active.value = true
        runCatching { RobotState.reset() }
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
        eraseTransient()
        prefs.incognito = false
        prefs.incognitoLastActivity = 0L
        _active.value = false
    }

    /** Met à jour l'heure de dernière activité (appelé quand l'utilisateur agit en incognito). */
    fun touch(prefs: UserPreferences) {
        if (prefs.incognito) prefs.incognitoLastActivity = System.currentTimeMillis()
    }

    /** Efface ce qui vit en mémoire pendant la session (conversation, bulles, notifications capturées). */
    private fun eraseTransient() {
        IncognitoMemory.clear()
        runCatching { OrhunNotificationListener.clearCaptured() }
        runCatching { RobotState.reset() }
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
        eraseTransient()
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
