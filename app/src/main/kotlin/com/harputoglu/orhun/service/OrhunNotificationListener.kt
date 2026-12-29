package com.harputoglu.orhun.service

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.NotificationReplyEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.AppLog
import com.harputoglu.orhun.util.ScenarioExecutor
import com.harputoglu.orhun.util.SmartReply
import com.harputoglu.orhun.util.StyleStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Morceau ou vidéo en cours, lu par le panneau Volume Orhun. */
data class MediaSnapshot(
    val title: String,
    val artist: String,
    val isPlaying: Boolean
)

/** Notification reçue, gardée en mémoire pour proposer une réponse rapide. */
data class NotifInfo(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val canReply: Boolean,
    /** Catégorie devinée localement : message, email, social, call, system ou other. */
    val category: String = SmartReply.CAT_OTHER,
    /** Score de formalité du profil stylistique actif (0 = familier, 1 = formel, null = neutre). */
    val replyFormality: Double? = null
)

/**
 * Accès aux notifications :
 * - pilote la musique et la vidéo en cours (lecture, pause, piste suivante/précédente) ;
 * - garde les dernières notifications pour les suggestions de réponses ;
 * - lance les scénarios « notification reçue ».
 */
class OrhunNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val posted = sbn ?: return
        runCatching {
            if (posted.packageName == packageName) return
            // En mode incognito : aucune notification n'est gardée en mémoire ni traitée.
            val prefs = UserPreferences(applicationContext)
            if (prefs.incognito) {
                clearCaptured()
                return
            }
            val n = posted.notification ?: return
            val extras = n.extras ?: Bundle()
            val title = (
                extras.getCharSequence(Notification.EXTRA_TITLE)
                    ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)
                    ?: ""
                ).toString().trim()
            val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            val text = (
                big?.takeIf { it.isNotEmpty() }
                    ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
                    ?: ""
                )
            if (title.isEmpty() && text.isEmpty()) return
            val app = applicationContext
            val label = runCatching {
                val pm = app.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(posted.packageName, 0)).toString()
            }.getOrDefault(posted.packageName)
            val info = NotifInfo(
                key = posted.key,
                packageName = posted.packageName,
                appLabel = label,
                title = title,
                text = text,
                postedAt = posted.postTime,
                canReply = hasRemoteInput(n),
                category = SmartReply.category(posted.packageName, title, text),
                replyFormality = runCatching {
                    if (prefs.styleLearningEnabled) StyleStore.load(app)?.takeIf { it.sampleCount > 0 }?.formalityScore else null
                }.getOrNull()
            )
            synchronized(sbnMap) {
                if (sbnMap.size >= 40) sbnMap.clear()
                sbnMap[posted.key] = posted
            }
            _notifications.value = (_notifications.value.filterNot { it.key == info.key } + info)
                .sortedByDescending { it.postedAt }
                .take(MAX_CAPTURED)
            runCatching { TvNotificationOverlay.maybeShow(app, info) }
            scope.launch {
                runCatching {
                    ScenarioExecutor.runForNotification(app, prefs, posted.packageName, title, text)
                }
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        val removed = sbn ?: return
        synchronized(sbnMap) { sbnMap.remove(removed.key) }
        _notifications.value = _notifications.value.filterNot { it.key == removed.key }
    }

    private fun hasRemoteInput(n: Notification): Boolean =
        n.actions?.any { action -> action.remoteInputs?.isNotEmpty() == true } == true

    /** Garde la réponse envoyée dans l'historique local (consultable et effaçable). */
    private fun recordReply(info: NotifInfo?, reply: String) {
        // Incognito : aucune réponse n'est enregistrée.
        if (UserPreferences(applicationContext).incognito) return
        scope.launch {
            runCatching {
                OrhunApp.database.notificationReplyDao().insert(
                    NotificationReplyEntity(
                        packageName = info?.packageName.orEmpty(),
                        appLabel = info?.appLabel.orEmpty(),
                        reply = reply
                    )
                )
            }
        }
    }

    /** Envoie une réponse à la notification [key] via son action RemoteInput. */
    private fun doReply(key: String, reply: String): Boolean {
        val text = reply.trim()
        if (text.isEmpty()) return false
        val sbn = synchronized(sbnMap) { sbnMap[key] } ?: return false
        val n = sbn.notification ?: return false
        val actions = n.actions ?: emptyArray()
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            if (inputs.isEmpty()) continue
            val ok = runCatching {
                val results = Bundle()
                for (input in inputs) results.putCharSequence(input.resultKey, text)
                val fillIn = Intent()
                RemoteInput.addResultsToIntent(inputs, fillIn, results)
                action.actionIntent.send(this, 0, fillIn)
                true
            }.getOrDefault(false)
            if (ok) {
                val info = _notifications.value.firstOrNull { it.key == key }
                runCatching { cancelNotification(key) }
                synchronized(sbnMap) { sbnMap.remove(key) }
                _notifications.value = _notifications.value.filterNot { it.key == key }
                recordReply(info, text)
                return true
            }
        }
        return false
    }

    companion object {
        private const val MAX_CAPTURED = 20

        @Volatile
        var instance: OrhunNotificationListener? = null

        private val sbnMap = ConcurrentHashMap<String, StatusBarNotification>()
        private val _notifications = MutableStateFlow<List<NotifInfo>>(emptyList())
        val notifications: StateFlow<List<NotifInfo>> = _notifications
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, OrhunNotificationListener::class.java)
            val enabled = android.provider.Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            while (splitter.hasNext()) {
                val component = ComponentName.unflattenFromString(splitter.next())
                if (component == expected) return true
            }
            return false
        }

        /** Répond à une notification depuis l'écran des réponses rapides. */
        fun sendReply(key: String, reply: String): Boolean {
            val listener = instance ?: return false
            return runCatching { listener.doReply(key, reply) }.getOrElse {
                AppLog.log("notif", "réponse impossible: ${it.message}")
                false
            }
        }

        fun canReply(key: String): Boolean =
            _notifications.value.firstOrNull { it.key == key }?.canReply == true

        /** Vide la liste locale des notifications capturées (sans toucher aux notifications système). */
        fun clearCaptured() {
            _notifications.value = emptyList()
            synchronized(sbnMap) { sbnMap.clear() }
        }

        private fun currentController(): MediaController? {
            val listener = instance ?: return null
            val sessions: List<MediaController> = try {
                val app = listener.applicationContext
                val msm = app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                msm.getActiveSessions(ComponentName(app, OrhunNotificationListener::class.java))
            } catch (e: Exception) {
                emptyList()
            }
            if (sessions.isEmpty()) return null
            return sessions.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PLAYING
            } ?: sessions.first()
        }

        /** Titre, artiste et état lecture/pause de la session média active, ou null. */
        fun currentMedia(): MediaSnapshot? {
            val controller = currentController() ?: return null
            return runCatching {
                val metadata = controller.metadata
                val title = sequenceOf(
                    metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
                    metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ).mapNotNull { it?.trim()?.takeIf { text -> text.isNotEmpty() } }.firstOrNull().orEmpty()
                val artist = sequenceOf(
                    metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
                    metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ).mapNotNull { it?.trim()?.takeIf { text -> text.isNotEmpty() } }.firstOrNull().orEmpty()
                val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
                MediaSnapshot(title, artist, playing)
            }.getOrNull()
        }

        /** action : PLAY, PAUSE, NEXT, PREVIOUS. */
        fun sendMediaAction(action: String): Boolean {
            val controller = currentController() ?: return false
            return try {
                when (action) {
                    "PLAY" -> controller.transportControls.play()
                    "PAUSE" -> controller.transportControls.pause()
                    "NEXT" -> controller.transportControls.skipToNext()
                    "PREVIOUS" -> controller.transportControls.skipToPrevious()
                    "STOP" -> controller.transportControls.stop()
                    else -> return false
                }
                true
            } catch (e: Exception) {
                false
            }
        }

        fun seekTo(positionMs: Long): Boolean {
            val controller = currentController() ?: return false
            return try {
                controller.transportControls.seekTo(positionMs)
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}
