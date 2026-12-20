package com.harputoglu.orhun.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.ActionLogEntity
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SpeechService
import com.harputoglu.orhun.ui.MainActivity

/**
 * Exécute l'action d'un scénario ou d'une commande personnalisée, puis l'inscrit
 * dans le journal des actions (sauf en mode incognito ou si le journal est coupé).
 */
object ScenarioExecutor {

    private const val CHANNEL_SCENARIOS = "orhun_scenarios"
    private var nextNotificationId = 7300

    suspend fun execute(
        context: Context,
        actionType: String,
        actionValue: String,
        prefs: UserPreferences
    ): Boolean {
        val app = context.applicationContext
        val done = when (actionType) {
            ScenarioEngine.ACT_NOTIFY -> {
                val text = actionValue.ifBlank { app.getString(R.string.auto_notif_title) }
                notify(app, text)
                true
            }

            ScenarioEngine.ACT_OPEN_APP -> SystemController.openApp(app, actionValue)
            ScenarioEngine.ACT_SPEAK -> speak(app, actionValue, prefs)
            ScenarioEngine.ACT_THEME -> {
                val theme = actionValue.trim().lowercase()
                if (theme == UserPreferences.THEME_SYSTEM ||
                    theme == UserPreferences.THEME_LIGHT ||
                    theme == UserPreferences.THEME_DARK
                ) {
                    prefs.appTheme = theme
                    true
                } else {
                    false
                }
            }

            ScenarioEngine.ACT_INCOGNITO_ON -> {
                prefs.incognito = true
                prefs.incognitoLastActivity = System.currentTimeMillis()
                true
            }

            ScenarioEngine.ACT_INCOGNITO_OFF -> {
                prefs.incognito = false
                true
            }

            ScenarioEngine.ACT_URL -> openUrl(app, actionValue)
            ScenarioEngine.ACT_NOTE -> addNote(app, actionValue)
            else -> false
        }
        if (actionType != ScenarioEngine.ACT_URL) log(prefs, actionType, actionValue)
        return done
    }

    /** Lance les scénarios « notification » quand une notification arrive. */
    suspend fun runForNotification(
        context: Context,
        prefs: UserPreferences,
        packageName: String,
        title: String,
        text: String
    ) {
        val scenarios = runCatching { OrhunApp.database.scenarioDao().getAllEnabled() }.getOrDefault(emptyList())
        val haystack = "$packageName $title $text".lowercase()
        for (s in scenarios) {
            if (s.conditionType != ScenarioEngine.COND_NOTIFICATION) continue
            val wanted = s.conditionValue.trim().lowercase()
            if (wanted.isEmpty() || haystack.contains(wanted)) {
                execute(context, s.actionType, s.actionValue, prefs)
            }
        }
    }

    /** Évalue les scénarios d'un type de condition (wifi, internet, batterie…) avec [check]. */
    suspend fun runForCondition(
        context: Context,
        prefs: UserPreferences,
        conditionType: String,
        check: (String) -> Boolean
    ) {
        val scenarios = runCatching { OrhunApp.database.scenarioDao().getAllEnabled() }.getOrDefault(emptyList())
        for (s in scenarios) {
            if (s.conditionType != conditionType) continue
            if (runCatching { check(s.conditionValue) }.getOrDefault(false)) {
                execute(context, s.actionType, s.actionValue, prefs)
            }
        }
    }

    private fun notify(app: Context, text: String) {
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_SCENARIOS,
                        app.getString(R.string.auto_channel_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
            val pi = PendingIntent.getActivity(
                app,
                0,
                Intent(app, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_SCENARIOS)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(app.getString(R.string.auto_notif_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(nextNotificationId++, notification)
        }
    }

    private fun speak(app: Context, text: String, prefs: UserPreferences): Boolean {
        if (text.isBlank()) return false
        return runCatching {
            val main = Handler(Looper.getMainLooper())
            main.post {
                runCatching {
                    val tts = SpeechService(app, prefs.uiLanguage, prefs.voiceRate, prefs.voicePitch)
                    tts.speak(text)
                    main.postDelayed({ runCatching { tts.shutdown() } }, 8000)
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun openUrl(app: Context, value: String): Boolean {
        var url = value.trim()
        if (url.isEmpty()) return false
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { app.startActivity(intent) }.isSuccess
    }

    private suspend fun addNote(app: Context, text: String): Boolean {
        if (text.isBlank()) return false
        val fallback = app.getString(R.string.auto_note_default_title)
        val title = text.lineSequence().firstOrNull()?.trim()?.take(40)?.ifBlank { fallback } ?: fallback
        return runCatching {
            OrhunApp.database.noteDao().insertNote(NoteEntity(title = title, content = text))
            true
        }.getOrDefault(false)
    }

    private suspend fun log(prefs: UserPreferences, actionType: String, actionValue: String) {
        if (prefs.incognito || !prefs.actionLogEnabled) return
        runCatching {
            OrhunApp.database.actionLogDao().insert(
                ActionLogEntity(type = "system", detail = "scenario:$actionType $actionValue".trim())
            )
        }
    }
}
