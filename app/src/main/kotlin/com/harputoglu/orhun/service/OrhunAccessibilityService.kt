package com.harputoglu.orhun.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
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

    /**
     * Capture l'écran courant (API 30+) et enregistre un PNG dans le dossier privé des notes.
     * [onDone] reçoit le fichier créé, ou null en cas d'échec.
     */
    fun takeScreenshot(onDone: (File?) -> Unit) {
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
        if (instance === this) instance = null
    }
}
