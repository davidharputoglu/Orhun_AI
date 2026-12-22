package com.harputoglu.orhun.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OfflineSpeechRecognizer
import com.harputoglu.orhun.service.OverlayService
import com.harputoglu.orhun.service.TranscriptionService
import com.harputoglu.orhun.ui.theme.OrhunTheme

/**
 * Petite fenêtre transparente de saisie vocale rapide, lancée depuis l'overlay.
 * Utilise la reconnaissance hors ligne (Vosk) si le modèle de la langue est installé,
 * sinon la reconnaissance du système Android.
 * Le texte reconnu est renvoyé au service d'overlay.
 */
class VoiceInputActivity : ComponentActivity() {

    private var transcription: TranscriptionService? = null
    private var offlineRecognizer: OfflineSpeechRecognizer? = null
    private var finished = false
    private val offline = mutableStateOf(false)
    private val partialText = mutableStateOf("")

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening() else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OrhunTheme(dynamicColor = false) {
                val partial by partialText
                val isOffline by offline
                VoiceListeningCard(partial = partial, offline = isOffline)
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startListening()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startListening() {
        val prefs = UserPreferences(this)
        val model = VoskEngine.installedForLanguage(this, prefs.uiLanguage)
        if (model != null) {
            offline.value = true
            offlineRecognizer = OfflineSpeechRecognizer(
                modelPath = VoskEngine.modelDir(this, model).absolutePath,
                onPartial = { text -> runOnUiThread { partialText.value = text } },
                onResult = { text -> runOnUiThread { deliver(text) } },
                onError = { runOnUiThread { if (!finished) startSystemRecognizer() } }
            ).also { it.start() }
        } else {
            startSystemRecognizer()
        }
    }

    private fun startSystemRecognizer() {
        offline.value = false
        transcription = TranscriptionService(
            context = this,
            onResult = { text -> deliver(text) },
            onError = { finish() }
        )
        transcription?.startListening()
    }

    private fun deliver(text: String) {
        if (finished) return
        finished = true
        if (text.isNotBlank()) sendToOverlay(text)
        finish()
    }

    private fun sendToOverlay(text: String) {
        val intent = Intent(OverlayService.ACTION_QUICK_INPUT)
            .setPackage(packageName)
            .putExtra(OverlayService.EXTRA_TEXT, text)
        sendBroadcast(intent)
    }

    override fun onDestroy() {
        offlineRecognizer?.let {
            runCatching { it.cancel() }
        }
        offlineRecognizer = null
        transcription?.let {
            runCatching { it.stopListening() }
            runCatching { it.destroy() }
        }
        transcription = null
        super.onDestroy()
    }
}

@Composable
private fun VoiceListeningCard(partial: String, offline: Boolean) {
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
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Default.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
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
                CircularProgressIndicator()
            }
        }
    }
}
