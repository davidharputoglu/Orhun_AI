package com.harputoglu.orhun.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.SttState
import com.harputoglu.orhun.ai.VoskCatalog
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OfflineSpeechRecognizer
import com.harputoglu.orhun.service.OverlayService
import com.harputoglu.orhun.service.TranscriptionService
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.util.PermissionUtil
import com.harputoglu.orhun.util.VoiceDiagnostics
import com.harputoglu.orhun.util.VoiceLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Petite fenêtre transparente de saisie vocale rapide, lancée depuis l'overlay,
 * le raccourci ou le widget.
 * Utilise la reconnaissance hors ligne (Vosk) si le modèle de la langue est installé,
 * sinon la reconnaissance du système Android. Le texte reconnu est renvoyé au service d'overlay.
 * Les erreurs sont affichées avec un bouton pour réessayer (jamais de fermeture silencieuse).
 */
class VoiceInputActivity : ComponentActivity() {

    companion object {
        /** Texte déjà reconnu après le mot d'activation, à exécuter directement. */
        const val EXTRA_INITIAL_TEXT = "INITIAL_TEXT"
    }

    private var transcription: TranscriptionService? = null
    private var offlineRecognizer: OfflineSpeechRecognizer? = null
    private var finished = false
    private var triedSystemFallback = false
    private var diagnosticEngine = VoiceDiagnostics.ENGINE_ANDROID
    private var diagnosticLanguage = ""
    private var diagnosticModel = ""
    private val offline = mutableStateOf(false)
    private val partialText = mutableStateOf("")
    private val listening = mutableStateOf(false)
    private val errorText = mutableStateOf<String?>(null)
    private val needsModel = mutableStateOf(false)

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening() else showError(getString(R.string.voice_input_no_mic))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Le micro reste libre pour la saisie vocale : l'écoute du mot d'activation est en pause.
        WakeWordService.pauseListening()
        setContent {
            OrhunTheme(dynamicColor = false) {
                val partial by partialText
                val isOffline by offline
                val isListening by listening
                val error by errorText
                val modelHelp by needsModel
                val sttState by VoskEngine.state.collectAsState()
                val downloading = sttState as? SttState.Downloading
                val percent = downloading?.let { d ->
                    if (d.total > 0) ((d.downloaded * 100) / d.total).toInt().coerceIn(0, 100) else 0
                } ?: -1
                VoiceListeningCard(
                    partial = partial,
                    offline = isOffline,
                    listening = isListening,
                    error = error,
                    needsModel = modelHelp,
                    downloadPercent = if (downloading != null) percent else -1,
                    onDownloadModel = { downloadVoiceModel() },
                    onRetry = { retryListening() },
                    onClose = { finish() }
                )
            }
        }
        val initialText = intent?.getStringExtra(EXTRA_INITIAL_TEXT)?.trim().orEmpty()
        if (initialText.isNotEmpty()) {
            // Le mot d'activation a déjà été enregistré avec sa phrase brute complète.
            deliver(initialText, record = false)
        } else if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startListening()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun retryListening() {
        errorText.value = null
        needsModel.value = false
        partialText.value = ""
        triedSystemFallback = false
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            startListening()
        }
    }

    private fun startListening() {
        if (finished) return
        errorText.value = null
        partialText.value = ""
        triedSystemFallback = false
        stopCurrent()
        val prefs = UserPreferences(this)
        val model = VoskEngine.installedForLanguage(this, prefs.uiLanguage)
        if (model != null) {
            diagnosticEngine = VoiceDiagnostics.ENGINE_VOSK
            diagnosticLanguage = model.lang
            diagnosticModel = model.folderName
            offline.value = true
            listening.value = true
            offlineRecognizer = OfflineSpeechRecognizer(
                modelPath = VoskEngine.modelDir(this, model).absolutePath,
                onPartial = { text -> runOnUiThread { if (!finished) partialText.value = text } },
                onResult = { text -> runOnUiThread { deliver(text) } },
                    onError = {
                        runOnUiThread {
                            if (finished) return@runOnUiThread
                            offlineRecognizer = null
                            if (SpeechRecognizer.isRecognitionAvailable(this)) {
                                triedSystemFallback = true
                                Handler(Looper.getMainLooper()).postDelayed(
                                    { if (!finished) startSystemRecognizer() },
                                    150
                                )
                            } else {
                                recordDiagnosticError(partialText.value, getString(R.string.voice_input_unavailable))
                                showError(getString(R.string.voice_input_unavailable), modelHelp = true)
                            }
                        }
                    },
                    silenceTimeoutMs = 3_000L,
                    maxDurationMs = 25_000L,
                    onEmpty = {
                        runOnUiThread {
                            if (!finished && listening.value) {
                                // Vosk n'a rien rendu : essayer une fois le moteur Android.
                                if (!triedSystemFallback && SpeechRecognizer.isRecognitionAvailable(this)) {
                                    triedSystemFallback = true
                                    offlineRecognizer = null
                                    stopCurrent()
                                    Handler(Looper.getMainLooper()).postDelayed(
                                        { if (!finished) startSystemRecognizer() },
                                        150
                                    )
                                } else {
                                    recordDiagnosticError(partialText.value, getString(R.string.voice_input_error_no_match))
                                    showError(getString(R.string.voice_input_error_no_match))
                                }
                            }
                        }
                    }
                ).also { it.start() }
        } else {
            startSystemRecognizer()
        }
    }

    private fun startSystemRecognizer() {
        if (finished) return
        val prefs = UserPreferences(this)
        diagnosticEngine = VoiceDiagnostics.ENGINE_ANDROID
        diagnosticLanguage = VoiceLanguage.bcp47(prefs.uiLanguage)
        diagnosticModel = VoiceDiagnostics.systemEngineLabel(this)
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showError(getString(R.string.voice_input_unavailable), modelHelp = true)
            return
        }
        offline.value = false
        listening.value = true
        partialText.value = ""
        transcription?.let { runCatching { it.destroy() } }
        transcription = TranscriptionService(
            context = this,
            language = prefs.uiLanguage,
            onPartial = { text -> runOnUiThread { if (!finished) partialText.value = text } },
            onResult = { text -> runOnUiThread { deliver(text) } },
            onError = { code ->
                runOnUiThread {
                    if (!finished) {
                        transcription?.let { runCatching { it.destroy() } }
                        transcription = null
                        // Pour une panne du service de reconnaissance, proposer le modèle hors ligne.
                        val offerModel = code != SpeechRecognizer.ERROR_NO_MATCH &&
                            code != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        val error = getString(R.string.voice_input_error, errorLabel(code))
                        recordDiagnosticError(partialText.value, error)
                        showError(error, modelHelp = offerModel)
                    }
                }
            }
        )
        transcription?.startListening()
    }

    private fun errorLabel(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH -> getString(R.string.voice_input_error_no_match)
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> getString(R.string.voice_input_error_timeout)
        SpeechRecognizer.ERROR_AUDIO -> getString(R.string.voice_input_error_audio)
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> getString(R.string.voice_input_no_mic)
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER -> getString(R.string.voice_input_error_network)
        else -> code.toString()
    }

    private fun showError(text: String, modelHelp: Boolean = false) {
        listening.value = false
        offline.value = false
        partialText.value = ""
        needsModel.value = modelHelp
        errorText.value = text
    }

    /** Télécharge le modèle vocal hors ligne de la langue choisie, puis relance l'écoute. */
    private fun downloadVoiceModel() {
        val prefs = UserPreferences(this)
        if (VoskEngine.installedForLanguage(this, prefs.uiLanguage) != null) {
            retryListening()
            return
        }
        val model = VoskCatalog.forLanguage(prefs.uiLanguage)
        if (model == null) {
            showError(getString(R.string.voice_input_unavailable))
            return
        }
        needsModel.value = false
        errorText.value = getString(R.string.voice_input_downloading)
        if (!VoskEngine.download(this, model)) {
            showError(getString(R.string.voice_input_download_failed), modelHelp = true)
            return
        }
        lifecycleScope.launch {
            val deadline = System.currentTimeMillis() + 10 * 60 * 1000L
            var ok = false
            while (System.currentTimeMillis() < deadline) {
                if (VoskEngine.isInstalled(this@VoiceInputActivity, model)) {
                    ok = true
                    break
                }
                if (VoskEngine.state.value is SttState.Error || !VoskEngine.isDownloading()) break
                delay(500)
            }
            if (finished) return@launch
            if (ok) retryListening()
            else showError(getString(R.string.voice_input_download_failed), modelHelp = true)
        }
    }

    private fun stopCurrent() {
        offlineRecognizer?.let { runCatching { it.cancel() } }
        offlineRecognizer = null
        transcription?.let {
            runCatching { it.stopListening() }
            runCatching { it.destroy() }
        }
        transcription = null
    }

    private fun deliver(text: String, record: Boolean = true) {
        if (finished) return
        if (text.isBlank()) {
            val error = getString(R.string.voice_input_error_no_match)
            if (record) recordDiagnosticError("", error)
            showError(error)
            return
        }
        if (!OverlayService.isRunning && !PermissionUtil.hasOverlay(this)) {
            val error = getString(R.string.voice_input_overlay_needed)
            if (record) recordDiagnosticError(text, error)
            showError(error)
            return
        }
        if (!sendToOverlay(text)) {
            val error = getString(R.string.voice_input_unavailable)
            if (record) recordDiagnosticError(text, error)
            showError(error)
            return
        }
        if (record) {
            VoiceDiagnostics.record(
                this,
                rawText = text,
                engine = diagnosticEngine,
                modelLanguage = diagnosticLanguage,
                modelName = diagnosticModel,
                source = VoiceDiagnostics.SOURCE_QUICK
            )
        }
        finished = true
        listening.value = false
        finish()
    }

    private fun recordDiagnosticError(rawText: String, error: String) {
        VoiceDiagnostics.record(
            this,
            rawText = rawText,
            engine = diagnosticEngine,
            modelLanguage = diagnosticLanguage,
            modelName = diagnosticModel,
            source = VoiceDiagnostics.SOURCE_QUICK,
            error = error
        )
    }

    private fun sendToOverlay(text: String): Boolean {
        // Intent explicite vers le service : Android le livre après onCreate, sans délai fixe.
        val intent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_QUICK_INPUT
            putExtra(OverlayService.EXTRA_TEXT, text)
            putExtra(OverlayService.EXTRA_FROM_VOICE, true)
        }
        return runCatching {
            if (OverlayService.isRunning) startService(intent)
            else ContextCompat.startForegroundService(this, intent)
            true
        }.getOrDefault(false)
    }

    override fun onDestroy() {
        stopCurrent()
        WakeWordService.resumeListening()
        super.onDestroy()
    }
}

@Composable
private fun VoiceListeningCard(
    partial: String,
    offline: Boolean,
    listening: Boolean,
    error: String?,
    needsModel: Boolean,
    downloadPercent: Int,
    onDownloadModel: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Default.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (error != null) {
                    if (downloadPercent < 0) {
                        Text(
                            text = stringResource(R.string.voice_input_error_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    if (downloadPercent >= 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { downloadPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.voice_input_downloading_percent, downloadPercent),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    if (needsModel && downloadPercent < 0) {
                        Button(onClick = onDownloadModel) {
                            Text(stringResource(R.string.voice_input_download_model))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (downloadPercent < 0) {
                            Button(onClick = onRetry) {
                                Text(stringResource(R.string.voice_retry))
                            }
                        }
                        OutlinedButton(onClick = onClose) {
                            Text(stringResource(R.string.voice_close))
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.voice_listening),
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (partial.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = partial,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (offline) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.voice_offline),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (listening) {
                        CircularProgressIndicator()
                    } else {
                        OutlinedButton(onClick = onClose) {
                            Text(stringResource(R.string.voice_close))
                        }
                    }
                }
            }
        }
    }
}
