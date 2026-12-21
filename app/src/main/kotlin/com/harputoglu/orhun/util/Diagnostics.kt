package com.harputoglu.orhun.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.StatFs
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/** Journal local en mémoire (500 dernières lignes) pour les rapports de bug. */
object AppLog {
    private const val MAX_LINES = 500
    private val lines = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun log(tag: String, message: String) {
        if (lines.size >= MAX_LINES) lines.removeFirst()
        lines.addLast("${fmt.format(Date())} [$tag] $message")
    }

    @Synchronized
    fun dump(): String = if (lines.isEmpty()) "(vide)" else lines.joinToString("\n")
}

/**
 * Rapport de bug local : appareil, version, réglages utiles, journal et traces de crash.
 * Rien n'est envoyé automatiquement ; l'utilisateur choisit de partager le texte.
 */
object Diagnostics {

    fun logsDir(context: Context): File = File(context.filesDir, "logs").apply {
        if (!IncognitoWriteGate.isIncognito(context)) runCatching { mkdirs() }
    }

    fun installCrashHandler(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is CrashHandler) return
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(app, previous))
    }

    private class CrashHandler(
        private val app: Context,
        private val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                AppLog.log("crash", throwable.toString())
                if (!IncognitoWriteGate.isIncognito(app)) {
                    val file = File(logsDir(app), "crash_${System.currentTimeMillis()}.txt")
                    file.writeText("Thread: ${thread.name}\n$sw\n\n--- Journal ---\n${AppLog.dump()}")
                }
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun buildBugReport(context: Context): String {
        val app = context.applicationContext
        val sb = StringBuilder()
        sb.appendLine("=== Orhun bug report ===")
        sb.appendLine("Date: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        runCatching {
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            sb.appendLine("App version: ${info.versionName} (${info.longVersionCode})")
        }
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        sb.appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
        runCatching {
            val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            sb.appendLine("RAM: ${mi.totalMem / 1_000_000} Mo total, ${mi.availMem / 1_000_000} Mo libres")
        }
        runCatching {
            val free = StatFs(app.filesDir.path).availableBytes / 1_000_000
            sb.appendLine("Stockage libre: $free Mo")
        }
        runCatching {
            val model = LlmEngine.installedModel(app)
            sb.appendLine("Modele IA installe: ${model?.displayName ?: "aucun"}")
        }
        runCatching {
            val prefs = UserPreferences(app)
            sb.appendLine("Langue: ${prefs.uiLanguage}, internet: ${prefs.internetMode}, incognito: ${prefs.incognito}")
            sb.appendLine("Mot d'activation actif: ${prefs.wakeWordEnabled}, style: ${prefs.styleLearningEnabled}")
            sb.appendLine("Nom IA: ${prefs.aiName}, personnalite: ${prefs.aiPersonality}")
        }
        val crashes = runCatching {
            logsDir(app).listFiles { f -> f.name.startsWith("crash_") }
                ?.sortedByDescending { it.lastModified() }
                ?.take(3)
                ?.map { it.name } ?: emptyList()
        }.getOrDefault(emptyList())
        sb.appendLine("Crash files: ${if (crashes.isEmpty()) "aucun" else crashes.joinToString(", ")}")
        sb.appendLine()
        sb.appendLine("--- Journal ---")
        sb.appendLine(AppLog.dump())
        return sb.toString()
    }

    /** Écrit le rapport dans le cache de l'application. */
    fun exportReport(context: Context): File? {
        val app = context.applicationContext
        if (IncognitoWriteGate.isIncognito(app)) {
            IncognitoWriteGate.notifyBlocked(app)
            return null
        }
        val dir = File(app.cacheDir, "logs").apply { mkdirs() }
        val file = File(dir, "orhun_bugreport_${System.currentTimeMillis()}.txt")
        file.writeText(buildBugReport(app))
        return file
    }

    /** Intent de partage du rapport (texte brut). */
    fun shareReport(context: Context): Intent {
        val report = runCatching { buildBugReport(context) }.getOrElse { "Orhun report error: ${it.message}" }
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Orhun bug report")
            putExtra(Intent.EXTRA_TEXT, report)
        }
    }
}
