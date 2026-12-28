package com.harputoglu.orhun.ui

import android.app.Activity
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.collectAsState
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.TranslationHistoryEntity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.VoiceLanguage
import com.harputoglu.orhun.net.NewsClient
import com.harputoglu.orhun.net.WeatherClient
import com.harputoglu.orhun.net.WeatherInfo
import com.harputoglu.orhun.net.WebSearchClient
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.Calculator
import com.harputoglu.orhun.util.FileHit
import com.harputoglu.orhun.util.FileSearch
import com.harputoglu.orhun.util.FormFiller
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.InternetDecision
import com.harputoglu.orhun.util.InternetGate
import com.harputoglu.orhun.util.NewsItem
import com.harputoglu.orhun.util.OfficeFormFiller
import com.harputoglu.orhun.util.OrkhonRunes
import com.harputoglu.orhun.util.PdfFormInfo
import com.harputoglu.orhun.util.Translator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private fun copyText(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Orhun", text))
    }
    Toast.makeText(context, R.string.tools_copied, Toast.LENGTH_SHORT).show()
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private suspend fun logInternetUse(context: Context, prefs: UserPreferences, detail: String) {
    // Le journal des actions affiche aussi la notification d'usage internet (voir ActionLogger).
    runCatching { ActionLogger.log(context, prefs, ActionLogger.TYPE_INTERNET, detail) }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
private fun ToolsSection(title: String, content: @Composable () -> Unit) {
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

@Composable
private fun gateText(decision: InternetDecision): String? = when (decision) {
    InternetDecision.ALLOWED -> null
    InternetDecision.BLOCKED_OFFLINE -> stringResource(R.string.tools_blocked_offline)
    InternetDecision.BLOCKED_INCOGNITO -> stringResource(R.string.tools_blocked_incognito)
    InternetDecision.NEED_CONSENT -> stringResource(R.string.tools_need_consent)
}

/**
 * Outils : calculatrice et conversions, runes Orkhon, météo, actualités,
 * recherche internet, traduction hors ligne, recherche de fichiers et formulaires.
 */
@Composable
fun ToolsScreen() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()

    var consent by remember { mutableStateOf(prefs.internetConsent) }
    val childRestricted = IncognitoManager.isChildRestricted(prefs)
    val decision = InternetGate.check(prefs.incognito, prefs.internetMode, consent, childRestricted)
    val gate = gateText(decision)
    val internetBlocked = gate ?: ""

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.tools_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.tools_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Bandeau internet
        if (decision != InternetDecision.ALLOWED) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = internetBlocked,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (decision == InternetDecision.NEED_CONSENT) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FilledTonalButton(onClick = {
                            prefs.internetConsent = true
                            consent = true
                        }) {
                            Text(stringResource(R.string.tools_allow_internet))
                        }
                    }
                }
            }
        } else {
            Text(
                text = stringResource(R.string.tools_internet_ok),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        GlobalSearchSection()
        CalculatorSection()
        RunesSection()
        AccessibilityToolSection(AccessibilityMode.BRAILLE)
        AccessibilityToolSection(AccessibilityMode.MORSE)
        AccessibilityToolSection(AccessibilityMode.SIGN)
        WeatherSection(internetBlocked)
        NewsSection(internetBlocked)
        SearchSection(internetBlocked)
        AdvancedTranslateSection()
        FilesSection()
        FormSection()
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CalculatorSection() {
    var input by remember { mutableStateOf("") }
    var resultText by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(false) }

    ToolsSection(title = stringResource(R.string.tools_calc_title)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            placeholder = { Text(stringResource(R.string.tools_calc_hint)) }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(onClick = {
            val parsed = Calculator.handle(input)
            when {
                parsed == null -> {
                    resultText = ""
                    isError = false
                    showHint = true
                }
                parsed.ok -> {
                    resultText = parsed.text
                    isError = false
                    showHint = false
                }
                else -> {
                    resultText = ""
                    isError = true
                    showHint = false
                }
            }
        }) {
            Text(stringResource(R.string.tools_calc_button))
        }
        if (showHint) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_calc_examples),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (resultText.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = resultText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (isError) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_calc_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun RunesSection() {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var showSend by remember { mutableStateOf(false) }
    val isRunes = remember(text) { OrkhonRunes.containsOrkhon(text) }
    val converted = remember(text) {
        if (isRunes) OrkhonRunes.fromOrkhon(text) else OrkhonRunes.toOrkhon(text)
    }

    ToolsSection(title = stringResource(R.string.tools_runes_title)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = {
                Text(
                    stringResource(
                        if (isRunes) R.string.runes_mode_decode else R.string.runes_mode_encode
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.tools_runes_hint)) }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = converted.ifEmpty { " " },
            style = MaterialTheme.typography.titleLarge,
            fontFamily = if (isRunes) FontFamily.Default else FontFamily(Font(R.font.noto_sans_old_turkic)),
            fontSize = if (isRunes) 18.sp else 26.sp,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(
                if (isRunes) R.string.runes_note_decode else R.string.tools_runes_note
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = clipboard.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                    .orEmpty()
                if (pasted.isNotBlank()) {
                    text = if (text.isBlank()) pasted else text.trimEnd() + "\n" + pasted
                }
            }) {
                Text(stringResource(R.string.runes_paste))
            }
            TextButton(
                onClick = { copyText(context, converted) },
                enabled = converted.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_runes_copy))
            }
            TextButton(
                onClick = { shareRunes(context, converted) },
                enabled = converted.isNotBlank()
            ) {
                Text(stringResource(R.string.runes_share))
            }
            TextButton(
                onClick = { showSend = true },
                enabled = converted.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_send_contact))
            }
        }
    }
    if (showSend) {
        SendToContactDialog(text = converted, onDismiss = { showSend = false })
    }
}

/** Partage le texte converti vers SMS, WhatsApp ou une autre application. */
private fun shareRunes(context: Context, text: String) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(
            Intent.createChooser(send, context.getString(R.string.runes_share_chooser))
        )
    }
}

@Composable
private fun WeatherSection(internetBlocked: String) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var city by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<WeatherInfo?>(null) }

    ToolsSection(title = stringResource(R.string.tools_weather_title)) {
        OutlinedTextField(
            value = city,
            onValueChange = { city = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.tools_weather_city)) }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = {
                if (internetBlocked.isNotEmpty()) {
                    error = internetBlocked
                    info = null
                    return@Button
                }
                val query = city.trim()
                if (query.isEmpty()) return@Button
                error = ""
                info = null
                loading = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { WeatherClient.forCity(query, prefs.uiLanguage) }.getOrNull()
                    }
                    loading = false
                    if (result != null && result.ok) {
                        info = result
                        logInternetUse(context, prefs, "Météo : ${result.city}")
                    } else {
                        error = context.getString(R.string.tools_weather_error)
                    }
                }
            },
            enabled = !loading
        ) {
            Text(stringResource(R.string.tools_weather_button))
        }
        if (loading) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_weather_loading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (error.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        info?.let { w ->
            Spacer(modifier = Modifier.height(6.dp))
            val temp = String.format(Locale.US, "%.1f", w.temperatureC)
            val wind = String.format(Locale.US, "%.0f", w.windKmh)
            Text(
                text = stringResource(R.string.tools_weather_result, w.city, temp, w.description, wind),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun NewsSection(internetBlocked: String) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<NewsItem>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }

    ToolsSection(title = stringResource(R.string.tools_news_title)) {
        Button(
            onClick = {
                if (internetBlocked.isNotEmpty()) {
                    error = internetBlocked
                    items = emptyList()
                    searched = false
                    return@Button
                }
                error = ""
                loading = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { NewsClient.top(prefs.uiLanguage, 5) }.getOrDefault(emptyList())
                    }
                    loading = false
                    searched = true
                    items = result
                    if (result.isNotEmpty()) {
                        logInternetUse(context, prefs, "Actualités (${prefs.uiLanguage})")
                    }
                }
            },
            enabled = !loading
        ) {
            Text(stringResource(R.string.tools_news_button))
        }
        if (loading) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_weather_loading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (error.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (searched && error.isEmpty() && items.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_news_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items.forEach { item ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { openUrl(context, item.link) }
            )
        }
    }
}

@Composable
private fun SearchSection(internetBlocked: String) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }

    ToolsSection(title = stringResource(R.string.tools_search_title)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.tools_search_hint)) }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = {
                if (internetBlocked.isNotEmpty()) {
                    error = internetBlocked
                    results = emptyList()
                    searched = false
                    return@Button
                }
                val q = query.trim()
                if (q.isEmpty()) return@Button
                error = ""
                loading = true
                scope.launch {
                    val found = withContext(Dispatchers.IO) {
                        runCatching { WebSearchClient.search(q, 5) }.getOrDefault(emptyList())
                    }
                    loading = false
                    searched = true
                    results = found
                    if (found.isNotEmpty()) {
                        logInternetUse(context, prefs, "Recherche : $q")
                    } else {
                        error = context.getString(R.string.tools_search_error)
                    }
                }
            },
            enabled = !loading
        ) {
            Text(stringResource(R.string.tools_search_button))
        }
        if (loading) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_weather_loading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (searched && error.isEmpty() && results.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_search_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (error.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        results.forEach { (title, url) ->
            Spacer(modifier = Modifier.height(6.dp))
            Column(modifier = Modifier.clickable { openUrl(context, url) }) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = url,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TranslateSection() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var target by remember {
        mutableStateOf(if (Translator.LANGUAGES.containsKey(prefs.translateLang)) prefs.translateLang else "tr")
    }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    val history by remember { OrhunApp.database.translationHistoryDao().observeRecent(100) }
        .collectAsState(initial = emptyList())

    fun translateInput(input: String) {
        val clean = input.trim()
        if (clean.isEmpty() || loading) return
        message = ""
        result = ""
        loading = true
        scope.launch {
            val translated = runCatching { Translator.translate(context, clean, target) }
                .getOrDefault("")
            loading = false
            if (translated.isBlank()) {
                message = context.getString(R.string.tools_translate_need_model)
            } else {
                result = translated
                // Incognito : l'historique des traductions n'est pas enregistré.
                if (!prefs.incognito) runCatching {
                    withContext(Dispatchers.IO) {
                        OrhunApp.database.translationHistoryDao().insert(
                            TranslationHistoryEntity(
                                sourceText = clean,
                                translatedText = translated,
                                sourceLang = "auto",
                                targetLang = target
                            )
                        )
                    }
                }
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

    ToolsSection(title = stringResource(R.string.tools_translate_title)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.tools_translate_hint)) }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.tools_translate_target),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Translator.LANGUAGES.keys.forEach { code ->
                FilterChip(
                    selected = target == code,
                    onClick = {
                        target = code
                        prefs.translateLang = code
                    },
                    label = { Text(code.uppercase(Locale.ROOT)) }
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = { translateInput(text) },
                enabled = !loading
            ) {
                Text(stringResource(R.string.tools_translate_button))
            }
            FilledTonalButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, VoiceLanguage.bcp47(prefs.uiLanguage))
                        putExtra(
                            RecognizerIntent.EXTRA_PROMPT,
                            context.getString(R.string.tools_tr_voice_prompt)
                        )
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        runCatching { voiceLauncher.launch(intent) }.onFailure {
                            Toast.makeText(
                                context,
                                context.getString(R.string.tools_tr_voice_unavailable),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.tools_tr_voice_unavailable),
                            Toast.LENGTH_SHORT
                        ).show()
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
            Text(
                text = result,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(onClick = { copyText(context, result) }) {
                Text(stringResource(R.string.tools_copy))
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
                                        text = entry.targetLang.uppercase(Locale.ROOT),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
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
                                            tint = if (entry.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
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
                        if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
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

@Composable
private fun FilesSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<FileHit>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    ToolsSection(title = stringResource(R.string.tools_files_title)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.tools_files_hint)) }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = {
                val q = query.trim()
                if (q.isEmpty()) return@Button
                loading = true
                searched = false
                scope.launch {
                    val found = withContext(Dispatchers.IO) {
                        runCatching { FileSearch.search(context, q, 10) }.getOrDefault(emptyList())
                    }
                    loading = false
                    searched = true
                    hits = found
                }
            },
            enabled = !loading
        ) {
            Text(stringResource(R.string.tools_files_button))
        }
        if (loading) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_weather_loading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (searched && hits.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_files_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        hits.forEach { hit ->
            Spacer(modifier = Modifier.height(6.dp))
            Column(modifier = Modifier.clickable {
                val opened = runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(hit.path), hit.mime.ifBlank { "*/*" })
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                }.isSuccess
                if (!opened) {
                    Toast.makeText(context, R.string.tools_files_open_error, Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(
                    text = hit.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${formatSize(hit.sizeBytes)} · ${hit.mime.ifBlank { "?" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun saveFilledFile(context: Context, originalName: String, bytes: ByteArray): String? = runCatching {
    val base = originalName.substringBeforeLast('.', originalName).ifBlank { "document" }
    val ext = originalName.substringAfterLast('.', "")
    val name = "rempli_$base" + if (ext.isNotBlank()) ".$ext" else ""
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, name)
        put(MediaStore.Downloads.MIME_TYPE, OfficeFormFiller.mimeType(originalName))
        put(MediaStore.Downloads.RELATIVE_PATH, "Download/Orhun")
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
    resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } ?: return@runCatching null
    values.clear()
    values.put(MediaStore.Downloads.IS_PENDING, 0)
    resolver.update(uri, values, null, null)
    "Téléchargements/Orhun/$name"
}.getOrNull()

@Composable
private fun FormSection() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("hybrid") }
    var template by remember { mutableStateOf("") }
    var sources by remember { mutableStateOf("") }
    var placeholders by remember { mutableStateOf<List<String>>(emptyList()) }
    var answers by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var filled by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var pickedIsPdf by remember { mutableStateOf(false) }
    var pdfInfo by remember { mutableStateOf(PdfFormInfo()) }
    var saving by remember { mutableStateOf(false) }

    fun resetPicked() {
        filled = ""
        placeholders = emptyList()
        answers = emptyMap()
        pdfInfo = PdfFormInfo()
        template = ""
        message = ""
    }

    suspend fun autoAnswersFor(fields: List<String>): Map<String, String> {
        if (mode == "interactive" || fields.isEmpty()) return emptyMap()
        val lines = ArrayList<String>()
        lines.addAll(sources.lines())
        val pid = prefs.activeProfileId
        withContext(Dispatchers.IO) {
            runCatching {
                OrhunApp.database.noteDao().getActiveNotesForProfile(pid).first()
                    .forEach { note -> lines.add(note.title); lines.add(note.content) }
            }
            runCatching {
                OrhunApp.database.documentDao().getAllDocumentsForProfile(pid).first()
                    .forEach { doc -> lines.add(doc.title); lines.add(doc.content) }
            }
        }
        val fakeTemplate = fields.joinToString("\n") { "{{$it}}" }
        val result = FormFiller.autoAnswers(fakeTemplate, lines).toMutableMap()
        val pairs = HashMap<String, String>()
        lines.flatMap { it.lines() }.forEach { line ->
            val trimmed = line.trim()
            val sep = trimmed.indexOfFirst { it == ':' || it == '=' }
            if (sep > 0) {
                val key = trimmed.substring(0, sep).trim()
                val value = trimmed.substring(sep + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty() && !pairs.containsKey(key)) pairs[key] = value
            }
        }
        fields.forEach { field ->
            if (result[field].isNullOrBlank()) {
                OfficeFormFiller.answerForField(listOf(field), pairs)?.let { result[field] = it }
            }
        }
        return result
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = OfficeFormFiller.displayName(context, uri)
        pickedUri = uri
        pickedName = name
        pickedIsPdf = OfficeFormFiller.isPdf(name)
        resetPicked()
        if (!OfficeFormFiller.isSupported(name)) {
            message = context.getString(R.string.sec2_write_form_file_failed)
        } else if (pickedIsPdf) {
            scope.launch {
                val info = withContext(Dispatchers.IO) { OfficeFormFiller.readPdfFormInfo(context, uri) }
                pdfInfo = info
                when {
                    info.protectedPdf -> {
                        message = context.getString(R.string.forms_pdf_protected)
                    }
                    info.readError -> {
                        message = context.getString(R.string.forms_pdf_read_error)
                    }
                    !info.hasAcroForm -> {
                        message = context.getString(R.string.forms_pdf_no_form)
                    }
                    info.fields.isEmpty() -> {
                        message = context.getString(R.string.forms_pdf_no_fields)
                    }
                    else -> {
                        placeholders = info.fields
                        answers = info.fields.associateWith { "" }
                        template = info.fields.joinToString("\n") { "{{$it}}" }
                        message = context.getString(R.string.forms_pdf_loaded, info.fields.size)
                    }
                }
            }
        } else {
            scope.launch {
                val text = withContext(Dispatchers.IO) { OfficeFormFiller.readTemplateText(context, uri) }
                if (text == null) {
                    template = ""
                    message = context.getString(R.string.sec2_write_form_file_failed)
                } else {
                    template = text
                    val fields = FormFiller.extractPlaceholders(text)
                    placeholders = fields
                    answers = fields.associateWith { "" }
                    message = context.getString(R.string.sec2_write_form_file_loaded, name)
                }
            }
        }
    }

    ToolsSection(title = stringResource(R.string.tools_form_title)) {
        Text(
            text = stringResource(R.string.forms_mode_label),
            style = MaterialTheme.typography.labelMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "interactive" to R.string.forms_mode_interactive,
                "auto" to R.string.forms_mode_auto,
                "hybrid" to R.string.forms_mode_hybrid
            ).forEach { (key, label) ->
                FilterChip(
                    selected = mode == key,
                    onClick = {
                        mode = key
                        if (key == "interactive") filled = ""
                    },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Text(
            text = stringResource(
                when (mode) {
                    "interactive" -> R.string.forms_mode_interactive_hint
                    "auto" -> R.string.forms_mode_auto_hint
                    else -> R.string.forms_mode_hybrid_hint
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
            onClick = {
                runCatching { picker.launch(arrayOf("*/*")) }
            },
            enabled = !saving
        ) {
            Text(stringResource(R.string.sec2_write_form_pick_file))
        }
        if (pickedName.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = pickedName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!pickedIsPdf) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = template,
                onValueChange = { value ->
                    template = value
                    val fields = FormFiller.extractPlaceholders(value)
                    placeholders = fields
                    answers = answers.filterKeys { it in fields }
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(if (pickedName.isBlank()) R.string.tools_form_template else R.string.forms_template_optional)) }
            )
        } else if (placeholders.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.forms_pdf_fields, placeholders.size),
                style = MaterialTheme.typography.labelMedium
            )
        }
        if (mode != "interactive") {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = sources,
                onValueChange = { sources = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.forms_sources_optional)) }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Button(onClick = {
            filled = ""
            scope.launch {
                val fields = if (pickedIsPdf) pdfInfo.fields else FormFiller.extractPlaceholders(template)
                placeholders = fields
                if (fields.isEmpty()) {
                    answers = emptyMap()
                    message = context.getString(
                        if (pickedIsPdf) R.string.forms_pdf_no_fields else R.string.tools_form_no_placeholders
                    )
                } else {
                    val auto = autoAnswersFor(fields)
                    answers = fields.associateWith { key -> auto[key] ?: "" }
                    val found = auto.count { (key, value) -> key in fields && value.isNotBlank() }
                    message = when {
                        mode == "interactive" -> context.getString(R.string.forms_fields_found, fields.size)
                        found > 0 -> context.getString(R.string.forms_auto_filled, found)
                        else -> context.getString(R.string.forms_fields_found, fields.size)
                    }
                }
            }
        }) {
            Text(stringResource(R.string.tools_form_analyze))
        }
        if (message.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        placeholders.forEach { field ->
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = answers[field] ?: "",
                onValueChange = { answers = answers + (field to it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.tools_form_answer_hint, field)) }
            )
        }
        if (placeholders.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Button(enabled = !saving, onClick = {
                val uri = pickedUri
                if (uri != null) {
                    if (prefs.incognito) {
                        message = context.getString(R.string.sec2_write_form_incognito)
                        return@Button
                    }
                    val name = pickedName
                    val currentAnswers = answers
                    val isPdf = pickedIsPdf
                    saving = true
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            val bytes = OfficeFormFiller.fillDocument(context, uri, name, currentAnswers)
                            if (bytes == null) null else saveFilledFile(context, name, bytes)
                        }
                        saving = false
                        if (saved != null) {
                            filled = ""
                            message = context.getString(R.string.sec2_write_form_saved, saved)
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        } else {
                            message = context.getString(
                                if (isPdf) R.string.forms_pdf_fill_failed else R.string.sec2_write_form_save_failed
                            )
                        }
                    }
                } else {
                    filled = FormFiller.fill(template, answers)
                }
            }) {
                Text(stringResource(R.string.tools_form_fill))
            }
        }
        if (filled.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_form_result),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = filled,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(onClick = { copyText(context, filled) }) {
                Text(stringResource(R.string.tools_copy))
            }
        }
    }
}
