package com.harputoglu.orhun.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.harputoglu.orhun.ui.tv.tvSliderKeys
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SpeechService
import com.harputoglu.orhun.util.AudioPcmDecoder
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.LivePcmRecorder
import com.harputoglu.orhun.util.OfflineTtsVoice
import com.harputoglu.orhun.util.TtsVoices
import com.harputoglu.orhun.util.VoiceAnalyzer
import com.harputoglu.orhun.util.VoiceProfile
import com.harputoglu.orhun.util.VoiceProfileStore
import com.harputoglu.orhun.util.VoiceSignature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun VoiceCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

private fun audioDisplayName(context: Context, uri: Uri): String {
    var found: String? = null
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) found = cursor.getString(0) }
    }
    return found.orEmpty().substringBeforeLast('.').trim().ifBlank { context.getString(R.string.se_voice_imported_name) }
}

/**
 * Section « Voix et clonage vocal » des paramètres du profil actif :
 * profils vocaux locaux (enregistrement ou import audio), test avec la voix Android
 * adaptée, export/import chiffré, et enrôlement du locuteur pour le wake word.
 *
 * Limite honnête : le clonage neuronal n'est pas intégré. Le profil vocal analyse la
 * hauteur et la couleur de la voix puis ajuste la synthèse système ; aucun audio n'est conservé.
 */
@Composable
fun VoiceSettingsSection() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)

    var profiles by remember { mutableStateOf(VoiceProfileStore.list(context)) }
    var activeName by remember { mutableStateOf(VoiceProfileStore.activeName(context)) }
    val defaultVoiceName = stringResource(R.string.se_voice_default_name)
    var name by remember { mutableStateOf(defaultVoiceName) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableIntStateOf(0) }
    var recorder by remember { mutableStateOf<LivePcmRecorder?>(null) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var recordingName by remember { mutableStateOf(defaultVoiceName) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var importText by remember { mutableStateOf("") }

    var speakerSamples by remember { mutableStateOf<List<VoiceSignature>>(emptyList()) }
    var speakerRecording by remember { mutableStateOf(false) }
    var hasSpeaker by remember { mutableStateOf(VoiceProfileStore.speakerSignature(context) != null) }
    var speakerEnabled by remember { mutableStateOf(VoiceProfileStore.isSpeakerVerificationEnabled(context)) }
    var speakerThreshold by remember { mutableStateOf(VoiceProfileStore.speakerThreshold(context)) }
    var wakeWord by remember { mutableStateOf(prefs.wakeWord) }
    var ttsVoices by remember { mutableStateOf<List<OfflineTtsVoice>>(emptyList()) }
    var ttsVoicesLoading by remember { mutableStateOf(true) }
    var ttsVoiceKey by remember { mutableStateOf(prefs.ttsVoiceKey) }

    fun loadTtsVoices() {
        ttsVoicesLoading = true
        scope.launch {
            ttsVoices = runCatching { TtsVoices.listOffline(context) }.getOrDefault(emptyList())
            ttsVoicesLoading = false
        }
    }

    LaunchedEffect(Unit) { loadTtsVoices() }

    fun testActiveVoice() {
        SpeechService.speakWithActiveVoice(
            context,
            context.getString(R.string.se_voice_test_text),
            prefs,
            onUnavailable = { message = context.getString(R.string.se_voice_tts_unavailable) }
        )
    }

    fun chooseVoice(key: String) {
        if (blocked()) return
        prefs.ttsVoiceKey = key
        ttsVoiceKey = key
        testActiveVoice()
    }

    fun openTtsSettings() {
        val opened = runCatching {
            context.startActivity(
                Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun refresh() {
        profiles = VoiceProfileStore.list(context)
        activeName = VoiceProfileStore.activeName(context)
        hasSpeaker = VoiceProfileStore.speakerSignature(context) != null
        speakerEnabled = VoiceProfileStore.isSpeakerVerificationEnabled(context)
        speakerThreshold = VoiceProfileStore.speakerThreshold(context)
        wakeWord = prefs.wakeWord
    }

    var pendingMicAction by remember { mutableIntStateOf(-1) }
    val micActions = remember { arrayOfNulls<() -> Unit>(2) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingMicAction
        pendingMicAction = -1
        if (granted) {
            micActions.getOrNull(action)?.invoke()
        } else {
            message = context.getString(R.string.se_voice_no_mic)
        }
    }
    fun withMic(action: Int, block: () -> Unit) {
        micActions[action] = block
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            block()
        } else {
            pendingMicAction = action
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (blocked()) return@rememberLauncherForActivityResult
        busy = true
        message = context.getString(R.string.se_voice_busy)
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val pcm = AudioPcmDecoder.decode(context, uri) ?: return@runCatching null
                    val display = audioDisplayName(context, uri).take(VoiceProfileStore.MAX_NAME_LENGTH)
                    VoiceProfileStore.saveFromSamples(context, display, pcm.samples, pcm.sampleRate, "import")
                }.getOrNull()
            }
            busy = false
            message = if (saved != null) {
                context.getString(R.string.se_voice_saved, saved.name)
            } else {
                context.getString(R.string.se_voice_save_fail)
            }
            refresh()
        }
    }

    fun startProfileRecording() {
        if (blocked()) return
        val wanted = name.trim().take(VoiceProfileStore.MAX_NAME_LENGTH).ifBlank { context.getString(R.string.se_voice_default_name) }
        recordingName = wanted
        val rec = LivePcmRecorder(16000, maxDurationMs = 10 * 60 * 1000L)
        recorder = rec
        elapsed = 0
        if (rec.start()) {
            recording = true
            timerJob?.cancel()
            timerJob = scope.launch {
                while (recording && rec.isRecording) {
                    delay(1000)
                    elapsed += 1
                }
            }
        } else {
            recorder = null
            message = context.getString(R.string.se_voice_save_fail)
        }
    }

    fun stopProfileRecording() {
        if (!recording) return
        recording = false
        timerJob?.cancel()
        val rec = recorder ?: return
        val wanted = recordingName
        busy = true
        message = context.getString(R.string.se_voice_busy)
        scope.launch {
            val samples = withContext(Dispatchers.IO) { rec.stop() }
            val saved = withContext(Dispatchers.Default) {
                if (IncognitoWriteGate.isIncognito(context)) null
                else VoiceProfileStore.saveFromSamples(context, wanted, samples, 16000, "record")
            }
            recorder = null
            busy = false
            message = if (saved != null) {
                context.getString(R.string.se_voice_saved, saved.name)
            } else {
                context.getString(R.string.se_voice_save_fail)
            }
            refresh()
        }
    }

    fun testProfile(profile: VoiceProfile) {
        SpeechService.speakWithTuning(
            context,
            context.getString(R.string.se_voice_test_text),
            prefs,
            VoiceProfileStore.tuningFor(profile.signature),
            onUnavailable = { message = context.getString(R.string.se_voice_tts_unavailable) }
        )
    }

    val addSpeakerSample: () -> Unit = {
        if (speakerSamples.size >= 10) {
            message = context.getString(R.string.se_voice_speaker_max)
        } else if (!blocked() && !speakerRecording) {
            speakerRecording = true
            message = context.getString(R.string.se_voice_speaker_recording)
            scope.launch {
                val rec = LivePcmRecorder(16000, maxDurationMs = 4000L)
                val started = withContext(Dispatchers.IO) { rec.start() }
                if (!started) {
                    speakerRecording = false
                    message = context.getString(R.string.se_voice_speaker_sample_fail)
                    return@launch
                }
                delay(3500)
                val samples = withContext(Dispatchers.IO) { rec.stop() }
                val signature = withContext(Dispatchers.Default) { VoiceAnalyzer.analyze(samples, 16000) }
                speakerRecording = false
                if (signature.isUsable) {
                    speakerSamples = speakerSamples + signature
                    message = context.getString(R.string.se_voice_speaker_sample_ok, speakerSamples.size)
                } else {
                    message = context.getString(R.string.se_voice_speaker_sample_fail)
                }
            }
        }
    }
    micActions[1] = addSpeakerSample

    fun saveSpeakerEnrollment() {
        if (speakerSamples.size < 5) {
            message = context.getString(R.string.se_voice_speaker_need)
            return
        }
        if (blocked()) return
        busy = true
        scope.launch {
            val merged = withContext(Dispatchers.Default) { VoiceAnalyzer.merge(speakerSamples) }
            val ok = withContext(Dispatchers.IO) {
                VoiceProfileStore.saveSpeakerSignature(context, merged) &&
                    VoiceProfileStore.setSpeakerVerificationEnabled(context, true)
            }
            busy = false
            message = if (ok) {
                speakerSamples = emptyList()
                context.getString(R.string.se_voice_speaker_saved)
            } else {
                context.getString(R.string.se_voice_speaker_save_fail)
            }
            refresh()
        }
    }

    VoiceCard(title = stringResource(R.string.se_voice_title)) {
        Text(stringResource(R.string.se_voice_tts_title), style = MaterialTheme.typography.titleSmall)
        Text(
            text = stringResource(R.string.se_voice_tts_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (ttsVoicesLoading) {
            Text(
                text = stringResource(R.string.se_voice_tts_loading),
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = ttsVoiceKey.isBlank(),
                    onClick = { chooseVoice("") },
                    label = { Text(stringResource(R.string.se_voice_tts_auto)) }
                )
                ttsVoices.forEach { voice ->
                    FilterChip(
                        selected = ttsVoiceKey == voice.key,
                        onClick = { chooseVoice(voice.key) },
                        label = { Text(voice.label) }
                    )
                }
            }
            if (ttsVoices.isEmpty()) {
                Text(
                    text = stringResource(R.string.se_voice_tts_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = { testActiveVoice() }, enabled = !busy) {
                Text(stringResource(R.string.se_voice_test_system))
            }
            OutlinedButton(onClick = { openTtsSettings() }, enabled = !busy) {
                Text(stringResource(R.string.se_voice_open_tts_settings))
            }
            TextButton(onClick = { loadTtsVoices() }, enabled = !ttsVoicesLoading) {
                Text(stringResource(R.string.se_voice_tts_refresh))
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.se_voice_limit_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(stringResource(R.string.se_voice_profiles_title), style = MaterialTheme.typography.titleSmall)

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = activeName.isBlank(),
                onClick = {
                    if (!blocked()) {
                        VoiceProfileStore.setActive(context, null)
                        refresh()
                    }
                },
                label = { Text(stringResource(R.string.se_voice_system)) }
            )
            profiles.forEach { profile ->
                FilterChip(
                    selected = activeName.equals(profile.name, ignoreCase = true),
                    onClick = {
                        if (!blocked() && VoiceProfileStore.setActive(context, profile.name)) {
                            refresh()
                        }
                    },
                    label = { Text(profile.name) }
                )
            }
        }
        if (profiles.isEmpty()) {
            Text(
                text = stringResource(R.string.se_voice_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            profiles.forEach { profile ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (activeName.equals(profile.name, ignoreCase = true)) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.se_voice_pitch_hz, profile.signature.pitchMeanHz),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(onClick = { testProfile(profile) }) {
                            Text(stringResource(R.string.se_voice_test))
                        }
                        OutlinedButton(onClick = {
                            if (!blocked()) {
                                renaming = if (renaming == profile.name) null else profile.name
                                renameText = profile.name
                            }
                        }) {
                            Text(stringResource(R.string.se_voice_rename))
                        }
                        TextButton(onClick = {
                            if (!blocked()) {
                                val ok = VoiceProfileStore.delete(context, profile.name)
                                message = context.getString(
                                    if (ok) R.string.se_voice_delete_ok else R.string.se_voice_delete_fail
                                )
                                refresh()
                            }
                        }) {
                            Text(stringResource(R.string.se_voice_delete))
                        }
                    }
                    if (renaming == profile.name) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = renameText,
                                onValueChange = { renameText = it.take(VoiceProfileStore.MAX_NAME_LENGTH) },
                                label = { Text(stringResource(R.string.se_voice_rename_hint)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                if (!blocked()) {
                                    val ok = VoiceProfileStore.rename(context, profile.name, renameText)
                                    message = context.getString(
                                        if (ok) R.string.se_voice_rename_ok else R.string.se_voice_rename_fail
                                    )
                                    if (ok) renaming = null
                                    refresh()
                                }
                            }) {
                                Text(stringResource(R.string.se_voice_rename_ok_short))
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(VoiceProfileStore.MAX_NAME_LENGTH) },
            label = { Text(stringResource(R.string.se_voice_name_hint)) },
            singleLine = true,
            enabled = !recording && !busy,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        if (recording) {
            Text(
                text = stringResource(R.string.se_voice_recording, elapsed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.se_voice_phrases),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = { stopProfileRecording() }) {
                Text(stringResource(R.string.se_voice_record_stop))
            }
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { withMic(0) { startProfileRecording() } },
                    enabled = !busy
                ) {
                    Text(stringResource(R.string.se_voice_record_start))
                }
                OutlinedButton(
                    onClick = {
                        if (!blocked()) runCatching { audioPicker.launch(arrayOf("audio/*")) }
                    },
                    enabled = !busy
                ) {
                    Text(stringResource(R.string.se_voice_import))
                }
                OutlinedButton(
                    onClick = { testActiveVoice() },
                    enabled = !busy
                ) {
                    Text(stringResource(R.string.se_voice_test_system))
                }
            }
        }
        if (busy) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.se_voice_busy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(stringResource(R.string.se_voice_export_title), style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(R.string.se_voice_password_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = {
                if (blocked()) return@Button
                if (activeName.isBlank()) {
                    message = context.getString(R.string.se_voice_export_fail)
                    return@Button
                }
                val encrypted = VoiceProfileStore.exportEncrypted(context, activeName, password)
                if (encrypted == null) {
                    message = context.getString(R.string.se_voice_export_fail)
                } else {
                    runCatching {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("orhun-voice-profile", encrypted))
                    }
                    message = context.getString(R.string.se_voice_export_ok)
                }
            }) {
                Text(stringResource(R.string.se_voice_export))
            }
            OutlinedButton(onClick = {
                if (blocked()) return@OutlinedButton
                val imported = VoiceProfileStore.importEncrypted(context, importText, password)
                message = if (imported != null) {
                    context.getString(R.string.se_voice_import_ok, imported.name)
                } else {
                    context.getString(R.string.se_voice_import_fail)
                }
                if (imported != null) refresh()
            }) {
                Text(stringResource(R.string.se_voice_import_encrypted))
            }
        }
        OutlinedTextField(
            value = importText,
            onValueChange = { importText = it },
            label = { Text(stringResource(R.string.se_voice_import_hint)) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4
        )
        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    VoiceCard(title = stringResource(R.string.se_voice_speaker_title)) {
        Text(
            text = if (wakeWord.isBlank()) {
                stringResource(R.string.se_voice_wake_word_none)
            } else {
                stringResource(R.string.se_voice_wake_word, wakeWord)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.se_voice_speaker_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasSpeaker) {
                stringResource(R.string.se_voice_speaker_enrolled, (speakerThreshold * 100).toInt())
            } else {
                stringResource(R.string.se_voice_speaker_none)
            },
            style = MaterialTheme.typography.bodyMedium
        )
        if (speakerSamples.isNotEmpty()) {
            Text(
                text = stringResource(R.string.se_voice_speaker_progress, speakerSamples.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { withMic(1) { addSpeakerSample() } },
                enabled = !speakerRecording && !busy && speakerSamples.size < 10
            ) {
                Text(stringResource(R.string.se_voice_speaker_add, speakerSamples.size))
            }
            Button(
                onClick = { saveSpeakerEnrollment() },
                enabled = speakerSamples.size >= 5 && !busy && !speakerRecording
            ) {
                Text(stringResource(R.string.se_voice_speaker_save))
            }
            if (hasSpeaker || speakerSamples.isNotEmpty()) {
                TextButton(onClick = {
                    if (blocked()) return@TextButton
                    VoiceProfileStore.clearSpeakerSignature(context)
                    speakerSamples = emptyList()
                    message = context.getString(R.string.se_voice_speaker_cleared)
                    refresh()
                }) {
                    Text(stringResource(R.string.se_voice_speaker_clear))
                }
            }
        }
        if (speakerRecording) {
            Text(
                text = stringResource(R.string.se_voice_speaker_recording),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.se_voice_speaker_enabled),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = speakerEnabled,
                onCheckedChange = { checked ->
                    if (blocked()) return@Switch
                    if (checked && !hasSpeaker) {
                        message = context.getString(R.string.se_voice_speaker_enable_fail)
                    } else if (VoiceProfileStore.setSpeakerVerificationEnabled(context, checked)) {
                        speakerEnabled = checked
                    } else {
                        message = context.getString(R.string.se_voice_speaker_enable_fail)
                    }
                }
            )
        }
        Text(
            text = stringResource(R.string.se_voice_speaker_threshold, (speakerThreshold * 100).toInt()),
            style = MaterialTheme.typography.bodySmall
        )
        Slider(
            value = speakerThreshold,
            onValueChange = { value ->
                if (blocked()) return@Slider
                val rounded = (value * 20).toInt() / 20f
                speakerThreshold = rounded
                VoiceProfileStore.setSpeakerThreshold(context, rounded)
            },
            valueRange = 0.35f..0.90f,
            steps = 10,
            modifier = Modifier
                .tvSliderKeys(speakerThreshold, 0.35f..0.90f, 10) { raw ->
                    if (!blocked()) {
                        val rounded = (raw * 20).toInt() / 20f
                        speakerThreshold = rounded
                        VoiceProfileStore.setSpeakerThreshold(context, rounded)
                    }
                }
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.finvoice_wake_screen_off_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
