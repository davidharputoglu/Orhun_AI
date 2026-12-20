package com.harputoglu.orhun.service

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.text.TextUtils

/**
 * Accès aux notifications : permet de piloter la musique et la vidéo en cours
 * (lecture, pause, piste suivante/précédente) via la session média active.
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

    companion object {
        @Volatile
        var instance: OrhunNotificationListener? = null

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
