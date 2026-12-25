package com.harputoglu.orhun.util

import android.content.Context
import android.view.KeyEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import com.harputoglu.orhun.service.OrhunAccessibilityService
import com.harputoglu.orhun.service.OrhunNotificationListener
import com.harputoglu.orhun.service.TvMessageCenter
import com.harputoglu.orhun.ui.HomeActivity
import com.harputoglu.orhun.ui.tv.TvHomeActivity

class CommandProcessor(private val context: Context) {

    fun processPayload(payload: String) {
        val parts = payload.split("|", limit = 2)
        val command = parts[0].uppercase().trim()
        val data = if (parts.size > 1) parts[1] else ""

        when (command) {
            "OPEN_TELEX" -> openTeletext()
            "VOLUME_UP" -> volumeChange(true)
            "VOLUME_DOWN" -> volumeChange(false)
            "SHOW_NOTE" -> broadcastContent("NOTE", data)
            "SHOW_ANNOUNCEMENT" -> showAnnouncement(data)
            "LAUNCH_APP" -> launchApp(data)
            "PLAY_MEDIA" -> playMedia(data)
            "MEDIA_PLAY" -> sendMediaCommand("PLAY")
            "MEDIA_PAUSE" -> sendMediaCommand("PAUSE")
            "MEDIA_SEEK" -> sendMediaCommand("SEEK", data)
            "ANNOUNCE_VOICE" -> playVoiceAnnounce(data)
            "TV_COMMAND" -> handleTvCommand(data)
        }
    }

    private fun playVoiceAnnounce(audioUrl: String) {
        // 1. Baisser le son du média en cours
        sendMediaCommand("DUCK_START")

        // 2. Jouer l'annonce
        val intent = android.content.Intent(context, com.harputoglu.orhun.ui.BroadcastActivity::class.java).apply {
            putExtra("TYPE", "VOICE_ANNOUNCEMENT")
            putExtra("AUDIO_URL", audioUrl)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)

        // 3. Enregistrer dans l'historique
        saveToHistory("Annonce Vocale", "VOICE", audioUrl)
    }

    private fun saveToHistory(title: String, type: String, url: String) {
        if (IncognitoWriteGate.isIncognito(context)) return
        val entity = com.harputoglu.orhun.data.local.entity.MediaEntity(
            title = title,
            type = type,
            url = url
        )
        GlobalScope.launch(Dispatchers.IO) {
            com.harputoglu.orhun.OrhunApp.database.mediaDao().insertMedia(entity)
        }
    }

    private fun sendMediaCommand(action: String, data: String = "") {
        when (action) {
            "PLAY" -> SystemController.mediaPlay()
            "PAUSE" -> SystemController.mediaPause()
            "NEXT" -> SystemController.mediaNext()
            "PREVIOUS" -> SystemController.mediaPrevious()
            "SEEK" -> data.toLongOrNull()?.let { OrhunNotificationListener.seekTo(it) }
            "DUCK_START" -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                runCatching { am?.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, 0) }
            }
        }
    }

    private fun playMedia(data: String) {
        // Format: URL|TITLE|THUMBNAIL_URL
        val parts = data.split("|")
        val url = parts.getOrNull(0) ?: ""
        val title = parts.getOrNull(1) ?: "Média"
        val thumb = parts.getOrNull(2) ?: ""

        val intent = android.content.Intent(context, com.harputoglu.orhun.ui.MediaActivity::class.java).apply {
            putExtra("MEDIA_URL", url)
            putExtra("TITLE", title)
            putExtra("THUMBNAIL_URL", thumb)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        saveToHistory(title, "VIDEO", url)
    }

    private fun launchApp(packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        intent?.let {
            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(it)
        }
    }

    private fun handleTvCommand(data: String) {
        val parts = data.split("|", limit = 2)
        val action = parts[0].trim().uppercase()
        val argument = parts.getOrNull(1).orEmpty()
        when (action) {
            "OPEN_TAB" -> openTvTab(argument)
            "SHOW_MESSAGE" -> showAnnouncement(argument)
            "VOLUME_UP" -> volumeChange(true)
            "VOLUME_DOWN" -> volumeChange(false)
            "MEDIA_PLAY" -> sendMediaCommand("PLAY")
            "MEDIA_PAUSE" -> sendMediaCommand("PAUSE")
        }
    }

    private fun openTvTab(rawKey: String) {
        val key = rawKey.trim().lowercase()
        TvMessageCenter.dismiss()
        if (key == "home") {
            runCatching {
                val intent = android.content.Intent(context, TvHomeActivity::class.java).apply {
                    addFlags(
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    )
                }
                context.startActivity(intent)
            }
            return
        }
        val tab = when (key) {
            "notes" -> HomeActivity.TAB_NOTES
            "contacts" -> HomeActivity.TAB_CONTACTS
            "writer" -> HomeActivity.TAB_WRITER
            "ai" -> HomeActivity.TAB_AI
            "tools" -> HomeActivity.TAB_TOOLS
            "automation" -> HomeActivity.TAB_AUTOMATION
            "profiles" -> HomeActivity.TAB_PROFILES
            "settings" -> HomeActivity.TAB_SETTINGS
            else -> return
        }
        runCatching {
            val intent = android.content.Intent(context, HomeActivity::class.java).apply {
                putExtra(HomeActivity.EXTRA_TAB, tab)
                addFlags(
                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                        android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            context.startActivity(intent)
        }
    }

    private fun showAnnouncement(content: String) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        if (TvHomeActivity.isForeground) {
            // L'accueil TV est visible : affichage immédiat dans l'application, sans lancer
            // une activité depuis l'arrière-plan (restreint sur Android récent).
            TvMessageCenter.show(clean)
            saveToHistory(clean.take(30), "ANNOUNCEMENT", clean)
        } else {
            broadcastContent("ANNOUNCEMENT", clean)
        }
    }

    private fun broadcastContent(type: String, content: String) {
        val intent = android.content.Intent(context, com.harputoglu.orhun.ui.BroadcastActivity::class.java).apply {
            putExtra("TYPE", type)
            putExtra("CONTENT", content)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        saveToHistory(content.take(30), type, content)
    }

    private fun openTeletext() {
        // Use accessibility service to send the TELETEXT key event
        OrhunAccessibilityService.instance?.sendKey(KeyEvent.KEYCODE_TV_TELETEXT)
    }

    private fun volumeChange(increase: Boolean) {
        if (increase) SystemController.volumeUp(context) else SystemController.volumeDown(context)
    }
}
