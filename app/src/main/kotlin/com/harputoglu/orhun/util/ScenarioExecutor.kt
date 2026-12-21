package com.harputoglu.orhun.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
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
 * Les scénarios sont filtrés par profil actif.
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
            ScenarioEngine.ACT_SPEAK, ScenarioEngine.ACT_READ_ALOUD -> speak(app, actionValue, prefs)
            ScenarioEngine.ACT_THEME -> {
                if (IncognitoWriteGate.blocks(app, prefs)) {
                    false
                } else {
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
            }

            ScenarioEngine.ACT_INCOGNITO_ON -> {
                IncognitoManager.start(prefs)
                true
            }

            ScenarioEngine.ACT_INCOGNITO_OFF -> {
                IncognitoManager.stop(prefs)
                true
            }

            ScenarioEngine.ACT_URL -> openUrl(app, actionValue)
            ScenarioEngine.ACT_NOTE -> if (prefs.incognito) {
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(app, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
                }
                false
            } else addNote(app, prefs, actionValue)
            ScenarioEngine.ACT_SMS -> openSms(app, actionValue)
            ScenarioEngine.ACT_CALL -> openDial(app, actionValue)
            ScenarioEngine.ACT_CLIPBOARD -> copyToClipboard(app, actionValue)
            ScenarioEngine.ACT_TRANSLATE -> translateAndNotify(app, actionValue, prefs)
            ScenarioEngine.ACT_WIFI_PANEL,
            ScenarioEngine.ACT_BLUETOOTH_PANEL,
            ScenarioEngine.ACT_AIRPLANE_PANEL,
            ScenarioEngine.ACT_INTERNET_ON,
            ScenarioEngine.ACT_INTERNET_OFF -> openSettingsPanel(app, actionType)

            else -> false
        }
        if (actionType != ScenarioEngine.ACT_URL) log(prefs, actionType, actionValue)
        return done
    }

    /** Scénarios actifs du profil courant. */
    private suspend fun scenariosForProfile(prefs: UserPreferences) = runCatching {
        val dao = OrhunApp.database.scenarioDao()
        val pid = prefs.activeProfileId
        if (pid > 0) dao.getAllEnabledForProfile(pid) else dao.getAllEnabled()
    }.getOrDefault(emptyList())

    /** Lance les scénarios « notification » quand une notification arrive. */
    suspend fun runForNotification(
        context: Context,
        prefs: UserPreferences,
        packageName: String,
        title: String,
        text: String
    ) {
        val scenarios = scenariosForProfile(prefs)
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
        val scenarios = scenariosForProfile(prefs)
        for (s in scenarios) {
            if (s.conditionType != conditionType) continue
            if (runCatching { check(s.conditionValue) }.getOrDefault(false)) {
                execute(context, s.actionType, s.actionValue, prefs)
            }
        }
    }

    /**
     * Déclenche les scénarios « nom de l'IA » quand [text] contient le nom de l'IA
     * (ou la valeur personnalisée du scénario). À appeler depuis l'écran Assistant
     * quand l'utilisateur envoie un message ou une commande vocale.
     */
    suspend fun runForAiNameMentioned(context: Context, prefs: UserPreferences, text: String) {
        val aiName = prefs.aiName
        val names = (listOf(aiName) + prefs.aiAppellations.split(',', ';', '\n'))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        runForCondition(context.applicationContext, prefs, ScenarioEngine.COND_AI_NAME) { cond ->
            val wanted = cond.ifBlank { aiName }
            ScenarioEngine.matchesName(wanted, text) || names.any { ScenarioEngine.matchesName(it, text) }
        }
    }

    /**
     * Évalue les scénarios « lieu » (dernier point connu, si consentement + permission)
     * et « événement du calendrier » (titres des événements du jour).
     * À appeler périodiquement ou sur changement de réseau / réveil.
     */
    suspend fun runLocationAndCalendarChecks(context: Context, prefs: UserPreferences) {
        val app = context.applicationContext
        val titles = runCatching { CalendarHelper.todayEvents(app).map { it.first } }.getOrDefault(emptyList())
        runForCondition(app, prefs, ScenarioEngine.COND_CALENDAR) { value ->
            ScenarioEngine.matchesCalendarEvent(value, titles)
        }
        val loc = lastKnownLocation(app, prefs)
        runForCondition(app, prefs, ScenarioEngine.COND_LOCATION) { value ->
            ScenarioEngine.matchesLocation(value, loc?.first, loc?.second)
        }
    }

    /** Dernier point connu (GPS, réseau ou passif), uniquement avec consentement et permission. */
    @SuppressLint("MissingPermission")
    private fun lastKnownLocation(app: Context, prefs: UserPreferences): Pair<Double, Double>? {
        if (!prefs.locationConsent) return null
        val fine = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        return runCatching {
            val lm = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (lm == null) return@runCatching null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            val best = providers
                .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
                .filter { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
                .maxByOrNull { it.time }
            best?.let { it.latitude to it.longitude }
        }.getOrNull()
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

    /** Ouvre l'application SMS avec le numéro et le message pré-remplis (aucune permission SMS requise). */
    private fun openSms(app: Context, value: String): Boolean {
        val parsed = ScenarioEngine.parseSmsAction(value) ?: return false
        val (number, message) = parsed
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (message.isNotEmpty()) putExtra("sms_body", message)
        }
        return runCatching { app.startActivity(intent) }.isSuccess
    }

    /** Ouvre le composeur téléphone avec le numéro pré-rempli (pas d'appel direct). */
    private fun openDial(app: Context, value: String): Boolean {
        val number = ScenarioEngine.parseCallAction(value) ?: return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { app.startActivity(intent) }.isSuccess
    }

    private fun copyToClipboard(app: Context, value: String): Boolean {
        if (value.isEmpty()) return false
        return runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            cm.setPrimaryClip(ClipData.newPlainText("Orhun", value))
            true
        }.getOrDefault(false)
    }

    /** Traduit avec le modèle local puis affiche la traduction en notification. */
    private suspend fun translateAndNotify(app: Context, value: String, prefs: UserPreferences): Boolean {
        if (value.isBlank()) return false
        val translated = runCatching { Translator.translate(app, value, prefs.translateLang) }.getOrDefault("")
        if (translated.isBlank()) return false
        notify(app, translated)
        return true
    }

    /**
     * Android 11+ interdit de basculer Wi-Fi, Bluetooth, mode avion ou internet
     * directement depuis une application : on ouvre le panneau ou l'écran de réglages adapté.
     */
    private fun openSettingsPanel(app: Context, actionType: String): Boolean {
        val action = when (actionType) {
            ScenarioEngine.ACT_WIFI_PANEL -> Settings.Panel.ACTION_WIFI
            ScenarioEngine.ACT_INTERNET_ON, ScenarioEngine.ACT_INTERNET_OFF -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
            ScenarioEngine.ACT_BLUETOOTH_PANEL -> Settings.ACTION_BLUETOOTH_SETTINGS
            ScenarioEngine.ACT_AIRPLANE_PANEL -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            else -> return false
        }
        return runCatching {
            app.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    private suspend fun addNote(app: Context, prefs: UserPreferences, text: String): Boolean {
        if (prefs.incognito) return false
        if (text.isBlank()) return false
        val fallback = app.getString(R.string.auto_note_default_title)
        val title = text.lineSequence().firstOrNull()?.trim()?.take(40)?.ifBlank { fallback } ?: fallback
        return runCatching {
            OrhunApp.database.noteDao().insertNote(
                NoteEntity(title = title, content = text, profileId = prefs.activeProfileId)
            )
            true
        }.getOrDefault(false)
    }

    private suspend fun log(prefs: UserPreferences, actionType: String, actionValue: String) {
        val type = when (actionType) {
            ScenarioEngine.ACT_OPEN_APP,
            ScenarioEngine.ACT_SMS,
            ScenarioEngine.ACT_CALL -> ActionLogger.TYPE_APP_CONTROL
            else -> ActionLogger.TYPE_SYSTEM
        }
        // ActionLogger applique le mode incognito, le journal et les notifications visibles.
        ActionLogger.log(
            OrhunApp.appContext,
            prefs,
            type,
            "scenario:$actionType $actionValue".trim()
        )
    }
}
