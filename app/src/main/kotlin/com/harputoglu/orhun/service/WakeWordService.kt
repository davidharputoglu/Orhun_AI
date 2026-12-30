package com.harputoglu.orhun.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.MainActivity
import com.harputoglu.orhun.ui.VoiceInputActivity
import com.harputoglu.orhun.util.AppLog
import com.harputoglu.orhun.util.ScenarioEngine
import com.harputoglu.orhun.util.ScenarioExecutor
import com.harputoglu.orhun.util.VoiceAccumulator
import com.harputoglu.orhun.util.VoiceAnalyzer
import com.harputoglu.orhun.util.VoiceDiagnostics
import com.harputoglu.orhun.util.VoiceProfileStore
import com.harputoglu.orhun.util.VoiceSignature
import com.harputoglu.orhun.util.WakeWordMatcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mot d'activation personnalisé, 100 % hors ligne.
 * Écoute le micro avec le modèle Vosk installé, reconnaît le mot choisi dans les réglages,
 * vibre et ouvre la saisie vocale. Ne fonctionne que si l'utilisateur l'active et si un
 * modèle Vosk est installé. La consommation de batterie n'a pas été mesurée.
 */
class WakeWordService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.wake_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            UserPreferences(applicationContext).wakeWordEnabled = false
            stopSelf()
            return START_NOT_STICKY
        }
        // Toujours passer en premier au premier plan : si le service s'arrête avant
        // startForeground, Android tue le processus (ForegroundServiceDidNotStartInTimeException).
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
            )
        }.isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        val prefs = UserPreferences(applicationContext)
        if (prefs.incognito) {
            AppLog.log("wake", "écoute arrêtée en incognito")
            stopSelf()
            return START_NOT_STICKY
        }
        val wake = prefs.wakeWord
        if (!prefs.wakeWordEnabled || wake.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            AppLog.log("wake", "permission micro absente")
            stopSelf()
            return START_NOT_STICKY
        }
        val model = VoskEngine.installedForLanguage(this, prefs.uiLanguage)
        if (model == null) {
            AppLog.log("wake", "aucun modèle Vosk pour la langue choisie")
            stopSelf()
            return START_NOT_STICKY
        }
        if (job?.isActive != true) {
            AppLog.log("wake", "écoute démarrée (${model.displayName})")
            job = scope.launch { listenLoop() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { activeCancel?.invoke() }
        job?.cancel()
        job = null
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_orhun)
        .setContentTitle(getString(R.string.wake_notification_title))
        .setContentText(getString(R.string.wake_notification_text))
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            0,
            getString(R.string.wake_stop),
            PendingIntent.getService(
                this,
                1,
                Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    private suspend fun listenLoop() {
        val prefs = UserPreferences(applicationContext)
        while (currentCoroutineContext().isActive) {
            if (capturePaused) {
                delay(250)
                continue
            }
            if (!prefs.wakeWordEnabled || prefs.incognito) break
            val wake = prefs.wakeWord
            if (wake.isBlank()) break
            // Toujours le modèle installé de la langue choisie, jamais celui d'une autre langue.
            val model = VoskEngine.installedForLanguage(applicationContext, prefs.uiLanguage) ?: break
            val modelPath = VoskEngine.modelDir(applicationContext, model).absolutePath
            val modelLang = model.lang
            val modelName = model.folderName
            val sensitivity = prefs.wakeSensitivity
            val gain = if (prefs.wakeWhisperMode) 2.5f else 1f
            // Reconnaissance du locuteur principal : active seulement si l'utilisateur l'a demandée
            // et qu'une signature a été enrôlée pour le profil courant.
            val speakerRef = if (runCatching {
                    VoiceProfileStore.isSpeakerVerificationEnabled(applicationContext)
                }.getOrDefault(false)
            ) {
                runCatching { VoiceProfileStore.speakerSignature(applicationContext) }.getOrNull()
            } else null
            val speakerThreshold = runCatching {
                VoiceProfileStore.speakerThreshold(applicationContext)
            }.getOrDefault(VoiceProfileStore.DEFAULT_SPEAKER_THRESHOLD)
            val listenStartedAt = SystemClock.elapsedRealtime()
            val command = listenOnce(modelPath, wake, sensitivity, gain, speakerRef, speakerThreshold, modelLang, modelName)
            val listenDurationMs = (SystemClock.elapsedRealtime() - listenStartedAt).coerceAtLeast(0L)
            runCatching {
                VoiceDiagnostics.recordWakeListen(
                    context = applicationContext,
                    durationMs = listenDurationMs,
                    matched = command != null
                )
            }
            if (command != null) {
                AppLog.log("wake", "mot d'activation détecté")
                if (prefs.wakeHaptic) vibrate()
                appendWakeHistory(prefs, if (command.isBlank()) wake else "$wake $command")
                runCatching {
                    val intent = Intent(this, VoiceInputActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    if (command.isNotBlank()) {
                        intent.putExtra(VoiceInputActivity.EXTRA_INITIAL_TEXT, command)
                    }
                    startActivity(intent)
                }
                runCatching {
                    ScenarioExecutor.runForCondition(
                        applicationContext, prefs, ScenarioEngine.COND_WAKE_WORD
                    ) { cond -> cond.isBlank() || WakeWordMatcher.matches(wake, cond) }
                }
                delay(5000)
            } else {
                delay(300)
            }
        }
        stopSelf()
    }

    private suspend fun listenOnce(
        modelPath: String,
        wake: String,
        sensitivity: Float,
        gain: Float,
        speakerRef: VoiceSignature? = null,
        speakerThreshold: Float = VoiceProfileStore.DEFAULT_SPEAKER_THRESHOLD,
        modelLang: String = "",
        modelName: String = ""
    ): String? {
        fun recordHeard(text: String) {
            VoiceDiagnostics.record(
                applicationContext,
                rawText = text,
                engine = VoiceDiagnostics.ENGINE_VOSK,
                modelLanguage = modelLang,
                modelName = modelName,
                source = VoiceDiagnostics.SOURCE_WAKE
            )
        }
        var matched = false
        var detectedCommand = ""
        val finished = CompletableDeferred<Boolean>()
        var lastRecorded = ""
        var lastWakePartial = ""
        var lastGateSavedAt = 0L
        val accumulator = if (speakerRef != null) VoiceAccumulator(16000) else null
        fun saveWakePartial(text: String) {
            val clean = text.trim()
            if (clean == lastWakePartial) return
            lastWakePartial = clean
            if (clean.isNotEmpty()) {
                VoiceDiagnostics.recordWakePartial(
                    context = applicationContext,
                    text = clean,
                    matched = matched
                )
            }
        }
        fun handle(text: String) {
            if (!matched) {
                if (!WakeWordMatcher.matches(text, wake, sensitivity)) return
                val acc = accumulator
                if (speakerRef != null && acc != null) {
                    val candidate = acc.finish()
                    if (!VoiceAnalyzer.isSameSpeaker(speakerRef, candidate, speakerThreshold)) {
                        val score = VoiceAnalyzer.similarity(speakerRef, candidate)
                        AppLog.log("wake", "mot détecté mais locuteur différent (score=%.2f)".format(Locale.US, score))
                        acc.reset()
                        return
                    }
                }
                matched = true
                if (text != lastRecorded) {
                    recordHeard(text)
                    lastRecorded = text
                }
                detectedCommand = WakeWordMatcher.commandAfterWake(text, wake, sensitivity)
                return
            }
            // Le mot d'activation est déjà détecté : continuer jusqu'à la vraie fin de
            // la phrase et garder la commande la plus complète, sans couper après le
            // premier mot qui suit le mot d'activation.
            val rest = WakeWordMatcher.commandAfterWake(text, wake, sensitivity)
            val merged = WakeWordMatcher.preferCommand(detectedCommand, rest)
            if (merged != detectedCommand) detectedCommand = merged
            if (rest.isNotBlank() && text != lastRecorded) {
                recordHeard(text)
                lastRecorded = text
            }
        }
        val onPcm: ((ShortArray, Int) -> Unit)? = accumulator?.let { acc ->
            { data: ShortArray, length: Int -> acc.add(data, 0, length) }
        }
        val recognizer = OfflineSpeechRecognizer(
            modelPath = modelPath,
            onPartial = { partial ->
                handle(partial)
                saveWakePartial(partial)
            },
            onResult = { result ->
                handle(result)
                saveWakePartial(result)
                if (!finished.isCompleted) finished.complete(matched)
            },
            onError = { error ->
                AppLog.log("wake", "erreur reconnaissance: $error")
                if (!finished.isCompleted) finished.complete(matched)
            },
            onEmpty = {
                if (!finished.isCompleted) finished.complete(matched)
            },
            gain = gain,
            onPcm = onPcm,
            silenceTimeoutMs = WAKE_SILENCE_TIMEOUT_MS,
            maxDurationMs = LISTEN_TIMEOUT_MS,
            onVoiceGate = { reading ->
                val nowMs = SystemClock.elapsedRealtime()
                if (nowMs - lastGateSavedAt >= 1_000L) {
                    lastGateSavedAt = nowMs
                    VoiceDiagnostics.recordGateReading(
                        context = applicationContext,
                        reading = reading,
                        source = VoiceDiagnostics.SOURCE_WAKE
                    )
                }
            }
        )
        val cancelRecognizer: () -> Unit = { runCatching { recognizer.cancel() } }
        activeCancel = cancelRecognizer
        runCatching { recognizer.start() }
        try {
            val deadline = SystemClock.elapsedRealtime() + LISTEN_TIMEOUT_MS
            while (!finished.isCompleted) {
                val now = SystemClock.elapsedRealtime()
                if (capturePaused || now >= deadline) {
                    cancelRecognizer()
                    if (matched) finished.complete(true)
                    break
                }
                delay(40)
            }
        } finally {
            if (activeCancel === cancelRecognizer) activeCancel = null
            cancelRecognizer()
        }
        return if (matched && !capturePaused) detectedCommand.trim() else null
    }

    /** Ajoute une ligne à l'historique des activations (20 dernières), sans échouer en incognito. */
    private fun appendWakeHistory(prefs: UserPreferences, heard: String) {
        runCatching {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            val line = "$stamp · ${heard.trim().take(80)}"
            val existing = prefs.wakeHistory.lines().map { it.trim() }.filter { it.isNotEmpty() }
            prefs.wakeHistory = (existing + line).takeLast(20).joinToString("\n")
        }
    }

    private fun vibrate() {
        runCatching {
            val pattern = VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE)
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(pattern)
        }
    }

    companion object {
        const val CHANNEL_ID = "orhun_wake"
        const val NOTIFICATION_ID = 4421
        const val ACTION_STOP = "com.harputoglu.orhun.action.STOP_WAKE"
        private const val LISTEN_TIMEOUT_MS = 15_000L
        /** Silence complet après la parole avant de rendre la phrase (mot + commande). */
        private const val WAKE_SILENCE_TIMEOUT_MS = 2_500L

        /** Vrai pendant la saisie vocale : le micro est libéré pour elle. */
        @Volatile
        private var capturePaused = false
        @Volatile
        private var activeCancel: (() -> Unit)? = null

        /** Met l'écoute en pause et libère le micro (saisie vocale ouverte). */
        fun pauseListening() {
            capturePaused = true
            runCatching { activeCancel?.invoke() }
        }

        /** Relance l'écoute du mot d'activation après la saisie vocale. */
        fun resumeListening() {
            capturePaused = false
        }

        fun start(context: Context): Boolean {
            val app = context.applicationContext
            return runCatching {
                ContextCompat.startForegroundService(app, Intent(app, WakeWordService::class.java))
            }.isSuccess
        }

        /** Vrai si l'écoute est activée, hors incognito, avec la permission micro et le modèle Vosk. */
        fun isEnabledAndReady(context: Context): Boolean {
            val app = context.applicationContext
            val prefs = UserPreferences(app)
            if (prefs.incognito || !prefs.wakeWordEnabled || prefs.wakeWord.isBlank()) return false
            if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) return false
            if (VoskEngine.installedForLanguage(app, prefs.uiLanguage) == null) return false
            return true
        }

        /** Démarre l'écoute si elle est activée et prête (sinon le service s'arrêterait aussitôt). */
        fun startIfEnabled(context: Context): Boolean {
            val app = context.applicationContext
            if (!isEnabledAndReady(app)) return false
            return start(app)
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            capturePaused = false
            runCatching { activeCancel?.invoke() }
            runCatching { app.stopService(Intent(app, WakeWordService::class.java)) }
        }
    }
}
