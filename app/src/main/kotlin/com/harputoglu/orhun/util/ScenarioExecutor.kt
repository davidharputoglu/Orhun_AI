package com.harputoglu.orhun.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.data.local.entity.DocumentEntity
import com.harputoglu.orhun.data.repository.ContactRepository
import com.harputoglu.orhun.receiver.ScheduledMessageReceiver
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OrhunAccessibilityService
import com.harputoglu.orhun.service.SpeechService
import com.harputoglu.orhun.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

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
            ScenarioEngine.ACT_MESSAGE -> sendPlannedMessage(app, prefs, actionValue)
            ScenarioEngine.ACT_CALL -> openDial(app, actionValue)
            ScenarioEngine.ACT_CLIPBOARD -> copyToClipboard(app, actionValue)
            ScenarioEngine.ACT_TRANSLATE -> translateAndNotify(app, actionValue, prefs)
            ScenarioEngine.ACT_WIFI_PANEL,
            ScenarioEngine.ACT_BLUETOOTH_PANEL,
            ScenarioEngine.ACT_AIRPLANE_PANEL,
            ScenarioEngine.ACT_INTERNET_ON,
            ScenarioEngine.ACT_INTERNET_OFF -> openSettingsPanel(app, actionType)

            ScenarioEngine.ACT_FILE -> sendFile(app, actionValue)
            ScenarioEngine.ACT_CONTROL_APP -> controlApp(app, prefs, actionValue)
            ScenarioEngine.ACT_AI -> runAi(app, prefs, actionValue)
            ScenarioEngine.ACT_WRITE_DOC -> writeDocument(app, prefs, actionValue)
            ScenarioEngine.ACT_FILL_FORM -> fillForm(app, prefs, actionValue)
            ScenarioEngine.ACT_SCREENSHOT -> screenshotToNote(app, prefs)
            ScenarioEngine.ACT_MUSIC -> playMusic(app, actionValue)
            ScenarioEngine.ACT_PODCAST -> playPodcast(app, actionValue)
            ScenarioEngine.ACT_EMAIL -> sendEmail(app, actionValue)
            ScenarioEngine.ACT_EXPORT -> exportData(app, prefs)
            ScenarioEngine.ACT_LANGUAGE -> changeLanguage(app, prefs, actionValue)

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

    // ---------- Actions ajoutées (fichier, IA, documents, formulaires, capture, médias, email…) ----------

    private fun resolveFile(app: Context, rawPath: String): File? {
        val clean = rawPath.trim().removePrefix("file://")
        if (clean.isEmpty()) return null
        val direct = File(clean)
        if (direct.isFile && direct.canRead()) return direct
        val downloads = runCatching {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), clean)
        }.getOrNull()
        if (downloads != null && downloads.isFile && downloads.canRead()) return downloads
        val external = runCatching { File(app.getExternalFilesDir(null), clean) }.getOrNull()
        return external?.takeIf { it.isFile && it.canRead() }
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "rtf" -> "application/rtf"
        "txt" -> "text/plain"
        "html", "htm" -> "text/html"
        "md", "markdown" -> "text/markdown"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "mp4" -> "video/mp4"
        else -> "application/octet-stream"
    }

    private fun shareableFile(app: Context, file: File): File? {
        val authority = app.packageName + ".files"
        if (runCatching { FileProvider.getUriForFile(app, authority, file) }.isSuccess) return file
        return runCatching {
            val dir = File(app.cacheDir, "share").apply { mkdirs() }
            val copy = File(dir, file.name)
            file.copyTo(copy, overwrite = true)
            copy
        }.getOrNull()
    }

    /** Envoie un fichier via la feuille de partage Android (WhatsApp, email, cloud, etc.). */
    private fun sendFile(app: Context, value: String): Boolean {
        val spec = ScenarioEngine.parseFileAction(value) ?: return false
        val source = resolveFile(app, spec.path) ?: return false
        val file = shareableFile(app, source) ?: return false
        val uri = runCatching {
            FileProvider.getUriForFile(app, app.packageName + ".files", file)
        }.getOrNull() ?: return false
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeFor(file.name)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(send, app.getString(R.string.auto_extra_share_title, spec.target)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching { app.startActivity(chooser) }.isSuccess
    }

    /** Ouvre une application puis tente de cliquer sur l'action demandée si l'accessibilité est active. */
    private suspend fun controlApp(app: Context, prefs: UserPreferences, value: String): Boolean {
        if (prefs.incognito || !IncognitoManager.allowsAppControl(prefs)) return false
        val spec = ScenarioEngine.parseControlAppAction(value) ?: return false
        if (!SystemController.openApp(app, spec.app)) return false
        val action = spec.action.removePrefix("click:").removePrefix("clic:").trim()
        if (action.isNotEmpty()) {
            val service = OrhunAccessibilityService.instance
            if (service != null && OrhunAccessibilityService.isEnabled(app)) {
                delay(1500)
                withContext(Dispatchers.Main) {
                    runCatching { service.clickByText(action, exact = false) }
                }
            }
        }
        return true
    }

    /** Lance une consigne à l'assistant local et affiche la réponse en notification. */
    private suspend fun runAi(app: Context, prefs: UserPreferences, value: String): Boolean {
        if (prefs.incognito || value.isBlank()) return false
        val result = runCatching {
            LlmEngine.generate(app, listOf(ChatTurn("user", value.trim())))
        }.getOrNull()
        val answer = result?.takeIf { it.isSuccess }?.text?.trim().orEmpty()
        if (answer.isEmpty()) return false
        notify(app, answer)
        return true
    }

    /** Rédige (modèle local si disponible, sinon texte fourni) et enregistre un document du profil. */
    private suspend fun writeDocument(app: Context, prefs: UserPreferences, value: String): Boolean {
        if (prefs.incognito || value.isBlank()) return false
        val generated = if (LlmEngine.installedModel(app) != null) {
            runCatching {
                LlmEngine.generate(
                    app,
                    listOf(ChatTurn("user", "Rédige un document en ${prefs.uiLanguage} : ${value.trim()}"))
                )
            }.getOrNull()?.takeIf { it.isSuccess }?.text?.trim().orEmpty()
        } else ""
        val content = generated.ifBlank { value.trim() }
        val fallback = app.getString(R.string.auto_extra_doc_default_title)
        val title = content.lineSequence().firstOrNull()?.trim()?.take(40)?.ifBlank { fallback } ?: fallback
        val id = runCatching {
            OrhunApp.database.documentDao().insertDocument(
                DocumentEntity(
                    title = title,
                    content = content,
                    templateId = "scenario",
                    profileId = prefs.activeProfileId
                )
            )
        }.getOrNull() ?: return false
        notify(app, app.getString(R.string.auto_extra_doc_created, title))
        return id > 0L
    }

    private fun writeDownload(app: Context, name: String, mime: String, bytes: ByteArray): Uri? {
        return runCatching {
            val resolver = app.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/Orhun")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }

    /** Remplit un formulaire local avec les réponses fournies et l'enregistre dans Téléchargements/Orhun. */
    private fun fillForm(app: Context, prefs: UserPreferences, value: String): Boolean {
        if (prefs.incognito) return false
        val spec = ScenarioEngine.parseFormAction(value) ?: return false
        val file = resolveFile(app, spec.path) ?: return false
        val bytes = runCatching {
            if (OfficeFormFiller.isSupported(file.name)) {
                OfficeFormFiller.fillDocument(app, Uri.fromFile(file), file.name, spec.answers)
            } else {
                FormFiller.fill(file.readText(Charsets.UTF_8), spec.answers).toByteArray(Charsets.UTF_8)
            }
        }.getOrNull() ?: return false
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "rempli_${stamp}_${file.name}"
        val uri = writeDownload(app, name, mimeFor(file.name), bytes) ?: return false
        notify(app, app.getString(R.string.auto_extra_form_saved, file.name))
        return uri.toString().isNotEmpty()
    }

    /** Capture l'écran via le service d'accessibilité et l'ajoute aux notes du profil actif. */
    private suspend fun screenshotToNote(app: Context, prefs: UserPreferences): Boolean {
        if (prefs.incognito) return false
        val service = OrhunAccessibilityService.instance ?: return false
        if (!OrhunAccessibilityService.isEnabled(app)) return false
        val file: File? = suspendCancellableCoroutine { cont ->
            runCatching { service.takeScreenshot { created -> if (cont.isActive) cont.resume(created) } }
                .onFailure { if (cont.isActive) cont.resume(null) }
        }
        if (file == null) return false
        val id = runCatching {
            OrhunApp.database.noteDao().insertNote(
                NoteEntity(
                    title = app.getString(R.string.auto_extra_screenshot_title),
                    content = "",
                    imagePaths = file.name,
                    profileId = prefs.activeProfileId
                )
            )
        }.getOrNull() ?: return false
        notify(app, app.getString(R.string.auto_extra_screenshot_saved))
        return id > 0L
    }

    /** Lance une musique : URL, recherche Spotify si installé, sinon YouTube. */
    private fun playMusic(app: Context, value: String): Boolean {
        val query = value.trim()
        if (query.isEmpty()) return false
        if (query.startsWith("http://") || query.startsWith("https://")) return openUrl(app, query)
        if (query.startsWith("spotify:")) {
            return runCatching {
                app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(query)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        }
        return if (SystemController.isPackageInstalled(app, "com.spotify.music")) {
            SystemController.searchSpotify(app, query)
        } else {
            SystemController.searchYouTube(app, query)
        }
    }

    /** Lance une recherche de podcast sur YouTube (ou le navigateur si YouTube absent). */
    private fun playPodcast(app: Context, value: String): Boolean {
        val query = value.trim()
        if (query.isEmpty()) return false
        if (query.startsWith("http://") || query.startsWith("https://")) return openUrl(app, query)
        return SystemController.searchYouTube(app, "$query podcast")
    }

    /** Ouvre l'application email avec destinataire, objet et corps pré-remplis. */
    private fun sendEmail(app: Context, value: String): Boolean {
        val spec = ScenarioEngine.parseEmailAction(value) ?: return false
        val uri = Uri.parse(AppIntents.mailtoUri(spec.to, spec.subject, spec.body))
        val sendTo = Intent(Intent.ACTION_SENDTO, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { app.startActivity(sendTo) }.isSuccess) return true
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(spec.to))
            if (spec.subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, spec.subject)
            if (spec.body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, spec.body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { app.startActivity(Intent.createChooser(fallback, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** Export ZIP local (bloqué en incognito). */
    private suspend fun exportData(app: Context, prefs: UserPreferences): Boolean {
        if (prefs.incognito) return false
        val uri = runCatching { BackupManager.exportZip(app) }.getOrNull() ?: return false
        notify(app, app.getString(R.string.auto_extra_export_done))
        return uri.toString().isNotEmpty()
    }

    /** Change la langue de l'interface si le code est supporté. */
    private fun changeLanguage(app: Context, prefs: UserPreferences, value: String): Boolean {
        if (prefs.incognito) return false
        val code = ScenarioEngine.parseLanguageAction(value) ?: return false
        prefs.uiLanguage = code
        return prefs.uiLanguage == code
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
                    val tts = SpeechService(
                        app,
                        prefs.uiLanguage,
                        prefs.voiceRate,
                        prefs.voicePitch,
                        voiceKey = prefs.ttsVoiceKey
                    )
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

    /**
     * Prépare ou envoie un message (WhatsApp, SMS, Telegram…). WhatsApp est envoyé
     * automatiquement si le service d'accessibilité et la permission sont actifs ;
     * sinon une notification propose le message prêt à envoyer.
     */
    private suspend fun sendPlannedMessage(app: Context, prefs: UserPreferences, value: String): Boolean {
        if (prefs.incognito) return false
        val spec = ScenarioEngine.parseMessageAction(value) ?: return false
        val trimmed = spec.target.trim()
        val digits = trimmed.filter { it.isDigit() }
        val phoneLike = digits.length >= 6 &&
            trimmed.all { it.isDigit() || it == '+' || it == ' ' || it == '.' || it == '-' || it == '(' || it == ')' }
        val recipient = resolveMessageRecipient(app, trimmed)
        if (recipient == null) {
            ScheduledMessageReceiver.notifyProblem(
                app,
                app.getString(R.string.sched_msg_contact_missing, trimmed)
            )
            return false
        }
        if (IncognitoManager.isChildRestricted(prefs) && phoneLike) return false
        val (name, number) = recipient
        val notifId = (spec.target.hashCode() xor System.currentTimeMillis().toInt()) and 0x7FF
        withContext(Dispatchers.Main) {
            ScheduledMessageReceiver.deliver(app, notifId, spec.app, number, name, spec.message)
        }
        return true
    }

    /** Retrouve le nom et le numéro d'un contact (ou accepte directement un numéro). */
    suspend fun resolveMessageRecipient(app: Context, target: String): Pair<String, String>? {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return null
        val digits = trimmed.filter { it.isDigit() }
        val looksLikeNumber = digits.length >= 6 &&
            trimmed.all { it.isDigit() || it == '+' || it == ' ' || it == '.' || it == '-' || it == '(' || it == ')' }
        if (looksLikeNumber) return trimmed to trimmed
        val contacts = runCatching {
            ContactRepository(app).searchContacts(trimmed)
        }.getOrDefault(emptyList())
        val found = contacts.firstOrNull { !it.phoneNumber.isNullOrBlank() } ?: return null
        return found.name to found.phoneNumber.orEmpty()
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
            ScenarioEngine.ACT_MESSAGE,
            ScenarioEngine.ACT_OPEN_APP,
            ScenarioEngine.ACT_SMS,
            ScenarioEngine.ACT_CALL,
            ScenarioEngine.ACT_FILE,
            ScenarioEngine.ACT_CONTROL_APP,
            ScenarioEngine.ACT_EMAIL -> ActionLogger.TYPE_APP_CONTROL
            ScenarioEngine.ACT_WRITE_DOC,
            ScenarioEngine.ACT_FILL_FORM,
            ScenarioEngine.ACT_EXPORT -> ActionLogger.TYPE_DOCUMENT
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
