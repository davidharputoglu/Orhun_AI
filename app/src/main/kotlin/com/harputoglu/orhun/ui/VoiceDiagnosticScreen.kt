package com.harputoglu.orhun.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.VoskCatalog
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OfflineSpeechRecognizer
import com.harputoglu.orhun.service.TranscriptionService
import com.harputoglu.orhun.util.AppIntents
import com.harputoglu.orhun.util.VoiceDiagnostics
import com.harputoglu.orhun.util.VoiceLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Diagnostic vocal local : configuration du moteur, dernier texte brut reconnu,
 * moteur réellement utilisé et langue du modèle. Permet aussi un test micro sans
 * exécuter de commande.
 */
@Composable
fun VoiceDiagnosticScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    val session = remember { DiagnosticTestSession() }

    var lastRecord by remember { mutableStateOf(VoiceDiagnostics.last(context)) }
    var wakePartials by remember { mutableStateOf(VoiceDiagnostics.wakePartials(context)) }
    var gateSnapshot by remember { mutableStateOf(VoiceDiagnostics.gateReading(context)) }
    var wakeListen by remember { mutableStateOf(VoiceDiagnostics.wakeListenStats(context)) }
    var message by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var testError by remember { mutableStateOf("") }
    var fallbackUsed by remember { mutableStateOf(false) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    fun shareDiagnostic(text: String) {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.voice_diag_share_title))
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(share, context.getString(R.string.voice_diag_share_title))
        if (context !is Activity) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    fun openDirect(intent: Intent, openedRes: Int, missingRes: Int) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        message = context.getString(if (opened) openedRes else missingRes)
    }

    fun emailDiagnostic(text: String) {
        val subject = context.getString(R.string.voice_diag_share_title)
        val intent = Intent(
            Intent.ACTION_SENDTO,
            Uri.parse(AppIntents.mailtoUri("", subject, text))
        ).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        openDirect(
            intent,
            R.string.voice_diag_email_opened,
            R.string.voice_diag_no_email_app
        )
    }

    fun messageDiagnostic(text: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).apply {
            putExtra("sms_body", text)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        openDirect(
            intent,
            R.string.voice_diag_message_opened,
            R.string.voice_diag_no_message_app
        )
    }

    fun stopTest() {
        session.cancel()
        testing = false
        partial = ""
    }

    fun finishTest(
        gen: Int,
        rawText: String,
        engine: String,
        language: String,
        modelName: String,
        error: String = ""
    ) {
        if (!session.isCurrent(gen)) return
        session.stopEngines()
        lastRecord = VoiceDiagnostics.record(
            context = context,
            rawText = rawText,
            engine = engine,
            modelLanguage = language,
            modelName = modelName,
            source = VoiceDiagnostics.SOURCE_TEST,
            error = error
        )
        testing = false
        partial = ""
        testError = error
    }

    fun startAndroidTest(gen: Int) {
        if (!session.isCurrent(gen)) return
        val language = VoiceLanguage.bcp47(prefs.uiLanguage)
        val modelName = VoiceDiagnostics.systemEngineLabel(context)
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            finishTest(
                gen,
                partial,
                VoiceDiagnostics.ENGINE_ANDROID,
                language,
                modelName,
                context.getString(R.string.voice_diag_no_engine)
            )
            return
        }
        session.transcription?.let { runCatching { it.destroy() } }
        session.transcription = TranscriptionService(
            context = context,
            language = prefs.uiLanguage,
            onPartial = { text ->
                scope.launch {
                    if (session.isCurrent(gen)) partial = text
                }
            },
            onResult = { text ->
                scope.launch {
                    finishTest(gen, text, VoiceDiagnostics.ENGINE_ANDROID, language, modelName)
                }
            },
            onError = { code ->
                scope.launch {
                    if (session.isCurrent(gen)) {
                        val error = context.getString(
                            R.string.voice_input_error,
                            androidErrorLabel(context, code)
                        )
                        finishTest(
                            gen,
                            partial,
                            VoiceDiagnostics.ENGINE_ANDROID,
                            language,
                            modelName,
                            error
                        )
                    }
                }
            }
        )
        session.transcription?.startListening()
    }

    fun startTest() {
        stopTest()
        val gen = session.nextGeneration()
        testing = true
        partial = ""
        testError = ""
        fallbackUsed = false
        val model = VoskEngine.installedForLanguage(context, prefs.uiLanguage)
        if (model != null) {
            var lastGateUpdateAt = 0L
            session.offline = OfflineSpeechRecognizer(
                modelPath = VoskEngine.modelDir(context, model).absolutePath,
                onPartial = { text ->
                    scope.launch {
                        if (session.isCurrent(gen)) partial = text
                    }
                },
                onResult = { text ->
                    scope.launch {
                        finishTest(
                            gen,
                            text,
                            VoiceDiagnostics.ENGINE_VOSK,
                            model.lang,
                            model.folderName
                        )
                    }
                },
                onError = {
                    scope.launch {
                        if (session.isCurrent(gen)) {
                            session.offline = null
                            if (!fallbackUsed && SpeechRecognizer.isRecognitionAvailable(context)) {
                                fallbackUsed = true
                                startAndroidTest(session.nextGeneration())
                            } else {
                                finishTest(
                                    gen,
                                    partial,
                                    VoiceDiagnostics.ENGINE_VOSK,
                                    model.lang,
                                    model.folderName,
                                    context.getString(R.string.voice_input_unavailable)
                                )
                            }
                        }
                    }
                },
                silenceTimeoutMs = 3_000L,
                maxDurationMs = 20_000L,
                onVoiceGate = { reading ->
                    val nowMs = SystemClock.elapsedRealtime()
                    if (nowMs - lastGateUpdateAt >= 300L) {
                        lastGateUpdateAt = nowMs
                        scope.launch {
                            if (session.isCurrent(gen)) {
                                gateSnapshot = VoiceDiagnostics.recordGateReading(
                                    context = context,
                                    reading = reading,
                                    source = VoiceDiagnostics.SOURCE_TEST
                                )
                            }
                        }
                    }
                },
                onEmpty = {
                    scope.launch {
                        if (session.isCurrent(gen)) {
                            session.offline = null
                            if (!fallbackUsed && SpeechRecognizer.isRecognitionAvailable(context)) {
                                fallbackUsed = true
                                startAndroidTest(session.nextGeneration())
                            } else {
                                finishTest(
                                    gen,
                                    partial,
                                    VoiceDiagnostics.ENGINE_VOSK,
                                    model.lang,
                                    model.folderName,
                                    context.getString(R.string.voice_input_error_no_match)
                                )
                            }
                        }
                    }
                }
            ).also { it.start() }
        } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
            startAndroidTest(gen)
        } else {
            testing = false
            testError = context.getString(R.string.voice_diag_no_engine)
        }
    }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        if (granted) startTest()
        else testError = context.getString(R.string.voice_diag_need_mic)
    }

    DisposableEffect(Unit) {
        onDispose { session.cancel() }
    }

    LaunchedEffect(Unit) {
        while (true) {
            wakePartials = VoiceDiagnostics.wakePartials(context)
            gateSnapshot = VoiceDiagnostics.gateReading(context)
            wakeListen = VoiceDiagnostics.wakeListenStats(context)
            delay(1_000L)
        }
    }

    val closeScreen: () -> Unit = {
        stopTest()
        onClose()
    }

    val appLanguage = prefs.uiLanguage
    val voskModel = remember(appLanguage) { VoskCatalog.forLanguage(appLanguage) }
    val voskInstalled = remember(appLanguage) {
        voskModel != null && VoskEngine.isInstalled(context, voskModel)
    }
    val androidAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    val systemService = remember { VoiceDiagnostics.systemServiceComponent(context) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = closeScreen) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
                Text(
                    text = stringResource(R.string.voice_diag_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = stringResource(R.string.voice_diag_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            DiagnosticCard(title = stringResource(R.string.voice_diag_config)) {
                Text(
                    text = stringResource(R.string.voice_diag_app_language, appLanguage),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(
                        R.string.voice_diag_vosk_model,
                        when {
                            voskInstalled && voskModel != null ->
                                stringResource(
                                    R.string.voice_diag_vosk_installed,
                                    "${voskModel.folderName} (${voskModel.lang})"
                                )
                            voskModel != null ->
                                stringResource(
                                    R.string.voice_diag_vosk_missing,
                                    "${voskModel.folderName} (${voskModel.lang})"
                                )
                            else -> stringResource(R.string.voice_diag_vosk_none)
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(
                        R.string.voice_diag_android,
                        stringResource(
                            if (androidAvailable) R.string.voice_diag_android_available
                            else R.string.voice_diag_android_unavailable
                        )
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (systemService.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.voice_diag_android_service, systemService),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = stringResource(
                        R.string.voice_diag_mic,
                        stringResource(
                            if (micGranted) R.string.state_granted else R.string.state_denied
                        )
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            DiagnosticCard(title = stringResource(R.string.voice_diag_gate_title)) {
                val snapshot = gateSnapshot
                if (snapshot == null) {
                    Text(
                        text = stringResource(R.string.voice_diag_gate_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val reading = snapshot.reading
                    Text(
                        text = stringResource(
                            R.string.voice_diag_gate_level,
                            Math.round(reading.level).toInt()
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("voice_diag_gate_level")
                    )
                    Text(
                        text = stringResource(
                            R.string.voice_diag_gate_noise,
                            Math.round(reading.noiseFloor).toInt()
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("voice_diag_gate_noise")
                    )
                    Text(
                        text = stringResource(
                            R.string.voice_diag_gate_threshold,
                            Math.round(reading.threshold).toInt()
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("voice_diag_gate_threshold")
                    )
                    Text(
                        text = stringResource(
                            R.string.voice_diag_gate_voice,
                            stringResource(
                                if (reading.voice) R.string.voice_diag_gate_yes
                                else R.string.voice_diag_gate_no
                            )
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("voice_diag_gate_voice")
                    )
                    Text(
                        text = stringResource(
                            if (reading.voice) R.string.voice_diag_gate_above
                            else R.string.voice_diag_gate_below
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (reading.voice) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                    val gateSourceLabel = when (snapshot.source) {
                        VoiceDiagnostics.SOURCE_QUICK -> stringResource(R.string.voice_diag_source_quick)
                        VoiceDiagnostics.SOURCE_WAKE -> stringResource(R.string.voice_diag_source_wake)
                        VoiceDiagnostics.SOURCE_TEST -> stringResource(R.string.voice_diag_source_test)
                        else -> if (snapshot.source.isBlank()) "—" else snapshot.source
                    }
                    Text(
                        text = stringResource(R.string.voice_diag_gate_source, gateSourceLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val gateStamp = remember(snapshot.timestamp) {
                        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                            .format(Date(snapshot.timestamp))
                    }
                    Text(
                        text = stringResource(R.string.voice_diag_when, gateStamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            DiagnosticCard(title = stringResource(R.string.voice_diag_last)) {
                val rec = lastRecord
                if (rec == null) {
                    Text(
                        text = stringResource(R.string.voice_diag_no_record),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = stringResource(R.string.voice_diag_raw),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_diag_raw_text"),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = if (rec.rawText.isBlank()) stringResource(R.string.voice_diag_empty_text)
                            else rec.rawText,
                            style = MaterialTheme.typography.bodyLarge,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val engineLabel = when (rec.engine) {
                        VoiceDiagnostics.ENGINE_VOSK -> stringResource(R.string.voice_diag_engine_vosk)
                        VoiceDiagnostics.ENGINE_ANDROID -> stringResource(R.string.voice_diag_engine_android)
                        else -> stringResource(R.string.voice_diag_engine_unknown)
                    }
                    val engineText = if (rec.modelName.isNotBlank()) {
                        "$engineLabel (${rec.modelName})"
                    } else engineLabel
                    Text(
                        text = stringResource(R.string.voice_diag_engine, engineText),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("voice_diag_engine")
                    )
                    val languageText = languageLabel(rec.modelLanguage)
                    Text(
                        text = stringResource(
                            R.string.voice_diag_model_language,
                            languageText
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("voice_diag_language")
                    )
                    val sourceLabel = when (rec.source) {
                        VoiceDiagnostics.SOURCE_QUICK -> stringResource(R.string.voice_diag_source_quick)
                        VoiceDiagnostics.SOURCE_WAKE -> stringResource(R.string.voice_diag_source_wake)
                        VoiceDiagnostics.SOURCE_TEST -> stringResource(R.string.voice_diag_source_test)
                        else -> if (rec.source.isBlank()) "—" else rec.source
                    }
                    Text(
                        text = stringResource(R.string.voice_diag_source, sourceLabel),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    val stamp = remember(rec.timestamp) {
                        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                            .format(Date(rec.timestamp))
                    }
                    Text(
                        text = stringResource(R.string.voice_diag_when, stamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (rec.error.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.voice_diag_error, rec.error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText("Orhun diagnostic vocal", rec.rawText)
                                    )
                                }
                                message = context.getString(R.string.voice_diag_copied)
                            }
                        ) {
                            Text(stringResource(R.string.voice_diag_copy))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                VoiceDiagnostics.clear(context)
                                lastRecord = null
                                wakePartials = emptyList()
                                wakeListen = null
                                gateSnapshot = null
                                message = context.getString(R.string.voice_diag_cleared)
                            }
                        ) {
                            Text(stringResource(R.string.voice_diag_clear))
                        }
                    }
                }
                val reportText = VoiceDiagnostics.formatReport(
                    record = rec,
                    engineLabel = when (rec?.engine) {
                        VoiceDiagnostics.ENGINE_VOSK -> stringResource(R.string.voice_diag_engine_vosk)
                        VoiceDiagnostics.ENGINE_ANDROID -> stringResource(R.string.voice_diag_engine_android)
                        null -> ""
                        else -> stringResource(R.string.voice_diag_engine_unknown)
                    },
                    languageLabel = rec?.let { languageLabel(it.modelLanguage) }.orEmpty(),
                    sourceLabel = when (rec?.source) {
                        VoiceDiagnostics.SOURCE_QUICK -> stringResource(R.string.voice_diag_source_quick)
                        VoiceDiagnostics.SOURCE_WAKE -> stringResource(R.string.voice_diag_source_wake)
                        VoiceDiagnostics.SOURCE_TEST -> stringResource(R.string.voice_diag_source_test)
                        else -> rec?.source.orEmpty()
                    },
                    dateLabel = rec?.let {
                        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                            .format(Date(it.timestamp))
                    }.orEmpty(),
                    wakePartials = wakePartials,
                    gateSnapshot = gateSnapshot,
                    wakeListen = wakeListen,
                    gateSourceLabel = gateSnapshot?.let { snap ->
                        when (snap.source) {
                            VoiceDiagnostics.SOURCE_QUICK -> stringResource(R.string.voice_diag_source_quick)
                            VoiceDiagnostics.SOURCE_WAKE -> stringResource(R.string.voice_diag_source_wake)
                            VoiceDiagnostics.SOURCE_TEST -> stringResource(R.string.voice_diag_source_test)
                            else -> snap.source
                        }
                    }.orEmpty()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("Orhun diagnostic vocal", reportText)
                                )
                            }
                            message = context.getString(R.string.voice_diag_all_copied)
                        },
                        modifier = Modifier.testTag("voice_diag_copy_all")
                    ) {
                        Text(stringResource(R.string.voice_diag_copy_all))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { shareDiagnostic(reportText) },
                        modifier = Modifier.testTag("voice_diag_share")
                    ) {
                        Text(stringResource(R.string.voice_diag_share))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    OutlinedButton(
                        onClick = { emailDiagnostic(reportText) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_diag_email")
                    ) {
                        Text(stringResource(R.string.voice_diag_email))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { messageDiagnostic(reportText) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_diag_message")
                    ) {
                        Text(stringResource(R.string.voice_diag_message))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            DiagnosticCard(title = stringResource(R.string.voice_diag_wake_partials)) {
                val stats = wakeListen
                if (stats == null) {
                    Text(
                        text = stringResource(R.string.voice_diag_wake_stats_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = stringResource(R.string.voice_diag_wake_attempts, stats.attempts),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("voice_diag_wake_attempts")
                    )
                    Text(
                        text = stringResource(
                            R.string.voice_diag_wake_last_duration,
                            VoiceDiagnostics.formatDurationMs(stats.lastDurationMs)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("voice_diag_wake_last_duration")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                val latestHeard = wakePartials.lastOrNull()
                Text(
                    text = stringResource(R.string.voice_diag_wake_last_heard),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_diag_wake_last_heard"),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = latestHeard?.text
                            ?: stringResource(R.string.voice_diag_wake_last_heard_none),
                        style = MaterialTheme.typography.bodyLarge,
                        fontFamily = if (latestHeard != null) FontFamily.Monospace else FontFamily.Default,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                if (latestHeard != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            if (latestHeard.matched) R.string.voice_diag_wake_last_heard_matched
                            else R.string.voice_diag_wake_last_heard_not_matched
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (latestHeard.matched) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("voice_diag_wake_last_status")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.voice_diag_wake_partials_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (wakePartials.isEmpty()) {
                    Text(
                        text = stringResource(R.string.voice_diag_wake_partials_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    wakePartials.forEach { entry ->
                        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                            .format(Date(entry.timestamp))
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "$time",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            DiagnosticCard(title = stringResource(R.string.voice_diag_test_title)) {
                Text(
                    text = stringResource(R.string.voice_diag_test_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (testing) {
                            stopTest()
                        } else if (!micGranted) {
                            micPermission.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            startTest()
                        }
                    }
                ) {
                    Text(
                        stringResource(
                            if (testing) R.string.voice_diag_test_stop
                            else R.string.voice_diag_test_start
                        )
                    )
                }
                if (testing) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.voice_diag_listening),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (partial.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.voice_diag_partial),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = partial,
                            style = MaterialTheme.typography.bodyLarge,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                if (testError.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = testError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (message.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun DiagnosticCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            content()
        }
    }
}

private fun languageLabel(code: String): String {
    val clean = code.trim()
    if (clean.isEmpty()) return "—"
    val base = clean.substringBefore('-').substringBefore('_').lowercase(Locale.ROOT)
    val display = VoskCatalog.forLanguage(base)?.displayName
    return if (display != null) "$clean — $display" else clean
}

private fun androidErrorLabel(context: Context, code: Int): String = when (code) {
    SpeechRecognizer.ERROR_NO_MATCH -> context.getString(R.string.voice_input_error_no_match)
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> context.getString(R.string.voice_input_error_timeout)
    SpeechRecognizer.ERROR_AUDIO -> context.getString(R.string.voice_input_error_audio)
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> context.getString(R.string.voice_input_no_mic)
    SpeechRecognizer.ERROR_NETWORK,
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
    SpeechRecognizer.ERROR_SERVER -> context.getString(R.string.voice_input_error_network)
    else -> code.toString()
}

/** Session de test micro : une seule génération active, moteurs libérés à l'arrêt. */
private class DiagnosticTestSession {
    private val generation = AtomicInteger(0)
    var offline: OfflineSpeechRecognizer? = null
    var transcription: TranscriptionService? = null

    fun nextGeneration(): Int = generation.incrementAndGet()

    fun isCurrent(gen: Int): Boolean = generation.get() == gen

    fun cancel() {
        generation.incrementAndGet()
        stopEngines()
    }

    fun stopEngines() {
        offline?.let { runCatching { it.cancel() } }
        offline = null
        transcription?.let {
            runCatching { it.stopListening() }
            runCatching { it.destroy() }
        }
        transcription = null
    }
}
