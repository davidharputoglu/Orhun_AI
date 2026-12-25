package com.harputoglu.orhun.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.TranslationHistoryEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SpeechService
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.LanguageDetector
import com.harputoglu.orhun.util.TranslationQuality
import com.harputoglu.orhun.util.Translator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class ConvTurn(val from: String, val to: String, val sourceLang: String, val targetLang: String)

@Composable
private fun TrsuSection(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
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

private fun trsuCopy(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Orhun", text))
    }
    Toast.makeText(context, R.string.tools_copied, Toast.LENGTH_SHORT).show()
}

private fun bcp47(code: String): String = when (code.lowercase(Locale.ROOT)) {
    "fr" -> "fr-FR"
    "en" -> "en-US"
    "tr" -> "tr-TR"
    "az" -> "az-AZ"
    "kk" -> "kk-KZ"
    "ky" -> "ky-KG"
    "uz" -> "uz-UZ"
    "tk" -> "tk-TM"
    "tt" -> "tt-RU"
    "ba" -> "ba-RU"
    "cv" -> "cv-RU"
    "sah" -> "sah-RU"
    "ug" -> "ug-CN"
    "ru" -> "ru-RU"
    "ar" -> "ar-SA"
    "zh" -> "zh-CN"
    "ja" -> "ja-JP"
    "ko" -> "ko-KR"
    "hi" -> "hi-IN"
    "es" -> "es-ES"
    "de" -> "de-DE"
    "it" -> "it-IT"
    "pt" -> "pt-PT"
    "la" -> "la"
    else -> code
}

/**
 * Section traduction complète : texte, voix, historique/favoris, détection automatique
 * de la langue, lecture audio, repli en ligne optionnel et mode conversation.
 * Remplace l'ancienne TranslateSection (ToolsScreen reste inchangé).
 */
@Composable
fun AdvancedTranslateSection() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()

    // Mode texte.
    var text by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("auto") }
    var target by remember {
        mutableStateOf(if (Translator.LANGUAGES.containsKey(prefs.translateLang)) prefs.translateLang else "tr")
    }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var detectedSource by remember { mutableStateOf("") }
    var viaOnline by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var allowOnline by remember { mutableStateOf(true) }
    var quality by remember { mutableStateOf(TranslationQuality.get(context)) }
    var autoSpeak by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var conversationMode by remember { mutableStateOf(false) }
    var tts by remember { mutableStateOf<SpeechService?>(null) }
    DisposableEffect(Unit) {
        onDispose { runCatching { tts?.shutdown() } }
    }

    val history by remember { OrhunApp.database.translationHistoryDao().observeRecent(100) }
        .collectAsState(initial = emptyList())

    fun speakOut(value: String, lang: String) {
        if (value.isBlank()) return
        runCatching { tts?.shutdown() }
        val service = SpeechService(
            context.applicationContext,
            lang,
            prefs.voiceRate,
            prefs.voicePitch,
            voiceKey = prefs.ttsVoiceKey
        )
        tts = service
        service.speak(value, onDone = { runCatching { service.shutdown() } })
    }

    fun translateInput(input: String) {
        val clean = input.trim()
        if (clean.isEmpty() || loading) return
        message = ""
        result = ""
        viaOnline = false
        loading = true
        val requestedSource = source
        scope.launch {
            val outcome = runCatching {
                Translator.translateDetailed(
                    context = context,
                    text = clean,
                    targetCode = target,
                    sourceCode = requestedSource.takeIf { it != "auto" },
                    allowOnline = allowOnline,
                    quality = quality
                )
            }.getOrNull() ?: com.harputoglu.orhun.util.TranslationResult()
            loading = false
            if (outcome.text.isBlank()) {
                message = when {
                    outcome.onlineBlocked -> context.getString(R.string.trsu_online_blocked)
                    else -> context.getString(R.string.tools_translate_need_model)
                }
            } else {
                result = outcome.text
                detectedSource = outcome.sourceCode
                viaOnline = outcome.viaOnline
                if (!prefs.incognito) runCatching {
                    withContext(Dispatchers.IO) {
                        OrhunApp.database.translationHistoryDao().insert(
                            TranslationHistoryEntity(
                                sourceText = clean,
                                translatedText = outcome.text,
                                sourceLang = outcome.sourceCode,
                                targetLang = outcome.targetCode
                            )
                        )
                    }
                }
                if (autoSpeak) speakOut(outcome.text, outcome.targetCode)
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                text = spoken
                translateInput(spoken)
            }
        }
    }

    fun launchVoice(onUnavailable: () -> Unit) {
        val langCode = if (source == "auto") prefs.uiLanguage else source
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47(langCode))
            putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.tools_tr_voice_prompt))
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            runCatching { voiceLauncher.launch(intent) }.onFailure { onUnavailable() }
        } else {
            onUnavailable()
        }
    }

    // Mode conversation.
    var convSourceLang by remember { mutableStateOf("fr") }
    var convA by remember { mutableStateOf("") }
    var convB by remember { mutableStateOf("") }
    var convLoading by remember { mutableStateOf(false) }
    var convMessage by remember { mutableStateOf("") }
    var convLive by remember { mutableStateOf(true) }
    var convVoiceSide by remember { mutableStateOf("a") }
    val turns = remember { mutableStateListOf<ConvTurn>() }

    fun translateConversation(side: String) {
        val input = (if (side == "a") convA else convB).trim()
        if (input.isEmpty() || convLoading) return
        convMessage = ""
        convLoading = true
        val fromCode = if (side == "a") convSourceLang else target
        val toCode = if (side == "a") target else convSourceLang
        scope.launch {
            val outcome = runCatching {
                Translator.translateDetailed(
                    context = context,
                    text = input,
                    targetCode = toCode,
                    sourceCode = fromCode.takeIf { it != "auto" },
                    allowOnline = allowOnline,
                    quality = quality
                )
            }.getOrNull() ?: com.harputoglu.orhun.util.TranslationResult()
            convLoading = false
            if (outcome.text.isBlank()) {
                convMessage = if (outcome.onlineBlocked) {
                    context.getString(R.string.trsu_online_blocked)
                } else {
                    context.getString(R.string.tools_translate_need_model)
                }
            } else {
                if (side == "a") convB = outcome.text else convA = outcome.text
                turns.add(
                    ConvTurn(
                        from = input,
                        to = outcome.text,
                        sourceLang = outcome.sourceCode,
                        targetLang = outputTarget(side, outcome.targetCode, target, convSourceLang)
                    )
                )
                if (autoSpeak) speakOut(outcome.text, if (side == "a") target else convSourceLang)
            }
        }
    }

    val convVoiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                if (convVoiceSide == "a") {
                    convA = spoken
                    if (convLive) translateConversation("a")
                } else {
                    convB = spoken
                    if (convLive) translateConversation("b")
                }
            }
        }
    }

    fun launchConvVoice(side: String) {
        convVoiceSide = side
        val lang = if (side == "a") convSourceLang else target
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47(lang))
            putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.trsu_voice_prompt))
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            runCatching { convVoiceLauncher.launch(intent) }.onFailure {
                Toast.makeText(context, R.string.tools_tr_voice_unavailable, Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, R.string.tools_tr_voice_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    TrsuSection(title = stringResource(R.string.tools_translate_title)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = !conversationMode,
                onClick = { conversationMode = false },
                label = { Text(stringResource(R.string.trsu_mode_text)) }
            )
            FilterChip(
                selected = conversationMode,
                onClick = { conversationMode = true },
                label = { Text(stringResource(R.string.trsu_mode_conversation)) }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.trsu_online_toggle),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = allowOnline, onCheckedChange = { allowOnline = it })
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.finvoice_quality_title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                TranslationQuality.FAST to R.string.finvoice_quality_fast,
                TranslationQuality.BALANCED to R.string.finvoice_quality_balanced,
                TranslationQuality.PRECISE to R.string.finvoice_quality_precise
            ).forEach { (value, label) ->
                FilterChip(
                    selected = quality == value,
                    onClick = {
                        quality = value
                        TranslationQuality.set(context, value)
                    },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Text(
            text = stringResource(R.string.finvoice_quality_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!conversationMode) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.tools_translate_hint)) }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.trsu_source),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LanguageChipRow(
                selected = source,
                codes = listOf("auto") + Translator.LANGUAGES.keys.toList(),
                onSelect = { source = it; detectedSource = "" }
            )
            Text(
                text = stringResource(R.string.tools_translate_target),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LanguageChipRow(
                selected = target,
                codes = Translator.LANGUAGES.keys.toList(),
                onSelect = { target = it; prefs.translateLang = it }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(onClick = { translateInput(text) }, enabled = !loading) {
                    Text(stringResource(R.string.tools_translate_button))
                }
                FilledTonalButton(
                    onClick = {
                        launchVoice {
                            Toast.makeText(context, R.string.tools_tr_voice_unavailable, Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !loading
                ) {
                    Text(stringResource(R.string.tools_tr_voice))
                }
                FilledTonalButton(onClick = { showHistory = true }) {
                    Text(stringResource(R.string.tools_tr_history))
                }
            }
            if (loading) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.tools_weather_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (message.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (detectedSource.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.trsu_detected,
                        LanguageDetector.displayName(detectedSource)
                    ) + if (viaOnline) " · " + stringResource(R.string.trsu_online_used) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (result.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.tools_translate_result,
                        Translator.LANGUAGES[target] ?: target
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(text = result, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { trsuCopy(context, result) }) {
                        Text(stringResource(R.string.tools_copy))
                    }
                    TextButton(onClick = { speakOut(result, target) }) {
                        Text(stringResource(R.string.trsu_listen))
                    }
                }
            }
        } else {
            // Mode conversation : A (source) ↔ B (cible), avec inversion et lecture.
            Text(
                text = stringResource(R.string.trsu_conv_source),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LanguageChipRow(
                selected = convSourceLang,
                codes = Translator.LANGUAGES.keys.toList(),
                onSelect = { convSourceLang = it }
            )
            Text(
                text = stringResource(R.string.tools_translate_target),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LanguageChipRow(
                selected = target,
                codes = Translator.LANGUAGES.keys.toList(),
                onSelect = { target = it; prefs.translateLang = it }
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = convA,
                onValueChange = { convA = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.trsu_conv_hint_a)) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { translateConversation("a") }, enabled = !convLoading) {
                    Text(stringResource(R.string.trsu_conv_translate_a))
                }
                FilledTonalButton(onClick = { launchConvVoice("a") }, enabled = !convLoading) {
                    Text(stringResource(R.string.tools_tr_voice))
                }
                TextButton(onClick = { speakOut(convA, convSourceLang) }) {
                    Text(stringResource(R.string.trsu_listen))
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = convB,
                onValueChange = { convB = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.trsu_conv_hint_b)) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { translateConversation("b") }, enabled = !convLoading) {
                    Text(stringResource(R.string.trsu_conv_translate_b))
                }
                FilledTonalButton(onClick = { launchConvVoice("b") }, enabled = !convLoading) {
                    Text(stringResource(R.string.tools_tr_voice))
                }
                TextButton(onClick = { speakOut(convB, target) }) {
                    Text(stringResource(R.string.trsu_listen))
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.trsu_conv_live),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = convLive, onCheckedChange = { convLive = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.trsu_conv_autospeak),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = autoSpeak, onCheckedChange = { autoSpeak = it })
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = {
                    val oldLang = convSourceLang
                    convSourceLang = target
                    target = oldLang
                    prefs.translateLang = target
                    val oldA = convA
                    convA = convB
                    convB = oldA
                }) {
                    Text(stringResource(R.string.trsu_conv_swap))
                }
                OutlinedButton(onClick = {
                    convA = ""
                    convB = ""
                    convMessage = ""
                    turns.clear()
                }) {
                    Text(stringResource(R.string.trsu_conv_clear))
                }
            }
            if (convLoading) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.tools_weather_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (convMessage.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = convMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (turns.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.trsu_conv_history),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                turns.reversed().forEach { turn ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Column {
                        Text(
                            text = "${turn.sourceLang.uppercase(Locale.ROOT)} · ${turn.from}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${turn.targetLang.uppercase(Locale.ROOT)} · ${turn.to}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { speakOut(turn.to, turn.targetLang) }) {
                                Text(stringResource(R.string.trsu_listen))
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.trsu_conversation_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text(stringResource(R.string.tools_tr_history_title)) },
            text = {
                if (history.isEmpty()) {
                    Text(stringResource(R.string.tools_tr_history_empty))
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        history.forEach { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        text = entry.sourceText
                                        target = entry.targetLang
                                        result = entry.translatedText
                                        detectedSource = entry.sourceLang.takeIf { it != "auto" }.orEmpty()
                                        viaOnline = false
                                        message = ""
                                        prefs.translateLang = entry.targetLang
                                        showHistory = false
                                    }
                                    .padding(vertical = 6.dp)
                            ) {
                                Text(
                                    text = entry.sourceText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = entry.translatedText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = (entry.sourceLang.takeIf { it != "auto" } ?: "?").uppercase(Locale.ROOT) +
                                            " → " + entry.targetLang.uppercase(Locale.ROOT),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        if (!IncognitoWriteGate.blocks(context, prefs)) {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        OrhunApp.database.translationHistoryDao()
                                                            .setFavorite(entry.id, !entry.favorite)
                                                    }
                                                }
                                            }
                                        }
                                    }) {
                                        Icon(
                                            imageVector = if (entry.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                                            contentDescription = stringResource(R.string.tools_tr_favorite),
                                            tint = if (entry.favorite) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        if (!IncognitoWriteGate.blocks(context, prefs)) {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        OrhunApp.database.translationHistoryDao().deleteById(entry.id)
                                                    }
                                                }
                                            }
                                        }
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.tools_tr_delete)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) {
                    Text(stringResource(R.string.tools_tr_close))
                }
            },
            dismissButton = {
                if (history.isNotEmpty()) {
                    TextButton(onClick = {
                        if (!IncognitoWriteGate.blocks(context, prefs)) {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching { OrhunApp.database.translationHistoryDao().clear() }
                                }
                            }
                        }
                    }) {
                        Text(stringResource(R.string.tools_tr_clear_all))
                    }
                }
            }
        )
    }
}

/** Ligne de puces de langues défilante ; "auto" est affiché comme détection automatique. */
@Composable
private fun LanguageChipRow(selected: String, codes: List<String>, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        codes.forEach { code ->
            FilterChip(
                selected = selected == code,
                onClick = { onSelect(code) },
                label = {
                    Text(
                        if (code == "auto") stringResource(R.string.trsu_source_auto)
                        else code.uppercase(Locale.ROOT)
                    )
                }
            )
        }
    }
}

/** Langue réellement produite par la traduction de conversation (auto -> détectée). */
private fun outputTarget(side: String, translatedTo: String, target: String, source: String): String =
    when {
        side == "a" -> if (translatedTo.isNotBlank() && translatedTo != "auto") translatedTo else target
        else -> source
    }
