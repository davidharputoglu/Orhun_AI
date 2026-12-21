package com.harputoglu.orhun.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.ActionLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Service d'accessibilité Orhun : navigation (retour, accueil, applications récentes),
 * réglage du volume, clic par texte ou identifiant de vue, et capture d'écran (Android 11+).
 * L'utilisateur doit l'activer dans les paramètres Android.
 */
class OrhunAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: OrhunAccessibilityService? = null
            private set

        /** Dossier des images de notes (captures d'écran comprises). */
        const val SCREENSHOT_DIR = "note_images"

        /** Identifiants de WhatsApp (version normale et WhatsApp Business). */
        val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

        /** Vrai si le service Orhun est activé dans les paramètres d'accessibilité Android. */
        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, OrhunAccessibilityService::class.java)
            val enabled = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            }.getOrNull() ?: return instance != null
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            while (splitter.hasNext()) {
                val component = ComponentName.unflattenFromString(splitter.next())
                if (component == expected) return true
            }
            return instance != null
        }

        /** Ouvre l'écran des paramètres d'accessibilité Android. */
        fun openSettings(context: Context) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun showRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    /**
     * Clique sur le premier élément dont le texte ou la description contient [text]
     * (ou y est égal si [exact] est vrai). Retourne true si un clic a été effectué.
     */
    fun clickByText(text: String, exact: Boolean = false): Boolean {
        val needle = text.trim()
        if (needle.isEmpty()) return false
        val node = findNode { n ->
            val label = n.text?.toString().orEmpty() + " " + n.contentDescription?.toString().orEmpty()
            if (exact) label.trim().equals(needle, ignoreCase = true)
            else label.contains(needle, ignoreCase = true)
        } ?: return false
        return clickNodeOrParent(node)
    }

    /** Clique sur l'élément dont l'identifiant de vue correspond à [viewId] (nom court ou complet). */
    fun clickById(viewId: String): Boolean {
        val id = viewId.trim()
        if (id.isEmpty()) return false
        val node = findNode { n ->
            val res = n.viewIdResourceName ?: return@findNode false
            res == id || res.endsWith(":id/$id")
        } ?: return false
        return clickNodeOrParent(node)
    }

    private fun activeRootPackage(): String? =
        runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()

    /** Vrai si WhatsApp est l'application affichée au premier plan. */
    fun isWhatsAppForeground(): Boolean = activeRootPackage() in WHATSAPP_PACKAGES

    /**
     * Remplit le champ de saisie de WhatsApp avec [text].
     * Sert quand le lien wa.me n'a pas pré-rempli le message (selon la version de WhatsApp).
     */
    fun setWhatsAppInputText(text: String): Boolean {
        if (!isWhatsAppForeground()) return false
        val node = findNode { n ->
            n.packageName?.toString() in WHATSAPP_PACKAGES && n.isEditable &&
                (n.viewIdResourceName ?: "").let {
                    it.endsWith(":id/entry") || it.endsWith(":id/message_entry") || it.endsWith(":id/input")
                }
        } ?: findNode { n ->
            // Repli : autre champ de saisie WhatsApp dont l'identifiant ressemble au champ de message.
            n.packageName?.toString() in WHATSAPP_PACKAGES && n.isEditable &&
                (n.viewIdResourceName ?: "").let { it.contains("entry") || it.contains("input") }
        } ?: return false
        runCatching { node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return runCatching { node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
    }

    /**
     * Clique sur le bouton Envoyer de WhatsApp (identifiant de vue « send », ou libellé
     * Envoyer / Send / Gönder… selon la langue du téléphone).
     */
    fun clickWhatsAppSend(): Boolean {
        if (!isWhatsAppForeground()) return false
        val byId = findNode { n ->
            n.packageName?.toString() in WHATSAPP_PACKAGES &&
                (n.viewIdResourceName ?: "").let { it == "send" || it.endsWith(":id/send") }
        }
        if (byId != null) return clickNodeOrParent(byId)
        val labels = setOf("send", "envoyer", "gönder", "enviar", "senden", "invia")
        val node = findNode { n ->
            if (n.packageName?.toString() !in WHATSAPP_PACKAGES) return@findNode false
            val desc = n.contentDescription?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val txt = n.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            desc in labels || txt in labels
        } ?: return false
        return clickNodeOrParent(node)
    }

    /**
     * Envoie réellement un message WhatsApp : ouvre la conversation avec le texte pré-rempli
     * (lien wa.me), attend l'affichage de WhatsApp, remplit le champ si besoin, puis appuie
     * sur Envoyer. [onResult] reçoit true si le bouton Envoyer a été actionné.
     * Nécessite que l'écran soit déverrouillé et WhatsApp installé.
     */
    fun sendWhatsAppAuto(number: String, message: String, onResult: (Boolean) -> Unit) {
        val digits = number.filter { it.isDigit() }
        if (digits.isEmpty() || message.isBlank()) {
            onResult(false)
            return
        }
        val app = applicationContext
        val pkg = when {
            runCatching { app.packageManager.getPackageInfo("com.whatsapp", 0) }.isSuccess -> "com.whatsapp"
            runCatching { app.packageManager.getPackageInfo("com.whatsapp.w4b", 0) }.isSuccess -> "com.whatsapp.w4b"
            else -> {
                onResult(false)
                return
            }
        }
        Handler(Looper.getMainLooper()).post {
            val uri = Uri.parse("https://wa.me/$digits?text=" + Uri.encode(message))
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            val launched = runCatching { startActivity(intent) }.isSuccess
            if (!launched) {
                onResult(false)
                return@post
            }
            serviceScope.launch {
                runCatching {
                    ActionLogger.log(
                        applicationContext,
                        UserPreferences(applicationContext),
                        ActionLogger.TYPE_APP_CONTROL,
                        "WhatsApp : envoi automatique"
                    )
                }
                var sent = false
                var lastFillAt = 0L
                // Jusqu'à ~30 s : attendre WhatsApp, écrire le texte si besoin, puis appuyer sur Envoyer.
                for (step in 0 until 60) {
                    delay(500)
                    if (!isWhatsAppForeground()) continue
                    val now = SystemClock.uptimeMillis()
                    if (now - lastFillAt > 2500L) {
                        setWhatsAppInputText(message)
                        lastFillAt = now
                    }
                    if (step >= 2 && clickWhatsAppSend()) {
                        sent = true
                        break
                    }
                }
                onResult(sent)
            }
        }
    }

    /**
     * Capture l'écran courant (API 30+) et enregistre un PNG dans le dossier privé des notes.
     * [onDone] reçoit le fichier créé, ou null en cas d'échec.
     */
    fun takeScreenshot(onDone: (File?) -> Unit) {
        if (com.harputoglu.orhun.util.IncognitoWriteGate.isIncognito(this)) {
            onDone(null)
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onDone(null)
            return
        }
        runCatching { takeScreenshotModern(onDone) }.onFailure { onDone(null) }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun takeScreenshotModern(onDone: (File?) -> Unit) {
        super.takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val file = runCatching {
                        val buffer = screenshot.hardwareBuffer
                        try {
                            val wrapped = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                ?: error("bitmap indisponible")
                            val copy = wrapped.copy(Bitmap.Config.ARGB_8888, false)
                                ?: error("copie impossible")
                            saveScreenshot(copy)
                        } finally {
                            runCatching { buffer.close() }
                        }
                    }.getOrNull()
                    onDone(file)
                }

                override fun onFailure(errorCode: Int) {
                    onDone(null)
                }
            }
        )
    }

    private fun saveScreenshot(bitmap: Bitmap): File {
        val dir = File(filesDir, SCREENSHOT_DIR).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "screenshot_$stamp.png")
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        return file
    }

    /** Parcourt tous les nœuds accessibles (fenêtre active puis autres fenêtres). */
    private fun findNode(predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val roots = ArrayList<AccessibilityNodeInfo>()
        runCatching { rootInActiveWindow }.getOrNull()?.let { roots.add(it) }
        runCatching { windows }.getOrNull()?.forEach { w ->
            runCatching { w.root }.getOrNull()?.let { roots.add(it) }
        }
        for (root in roots) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0
            while (queue.isNotEmpty() && visited < 3000) {
                val node = queue.removeFirst()
                visited++
                val matched = runCatching { predicate(node) }.getOrDefault(false)
                if (matched) return node
                val count = runCatching { node.childCount }.getOrDefault(0)
                for (i in 0 until count) {
                    val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                    queue.add(child)
                }
            }
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 8) {
            val clickable = runCatching { current!!.isClickable }.getOrDefault(false)
            if (clickable) {
                val done = runCatching { current!!.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
                if (done) return true
            }
            current = runCatching { current!!.parent }.getOrNull()
            depth++
        }
        return runCatching { node.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
    }

    /**
     * Exécute une action système associée à une touche.
     * Retourne false si l'action n'est pas possible (touche non prise en charge).
     */
    fun sendKey(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
            KeyEvent.KEYCODE_VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
            KeyEvent.KEYCODE_VOLUME_MUTE -> adjustVolume(AudioManager.ADJUST_MUTE)
            KeyEvent.KEYCODE_BACK -> goBack()
            KeyEvent.KEYCODE_HOME -> goHome()
            KeyEvent.KEYCODE_APP_SWITCH -> showRecents()
            else -> false
        }
    }

    private fun adjustVolume(direction: Int): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        if (instance === this) instance = null
    }
}
