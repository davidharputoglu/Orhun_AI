package com.harputoglu.orhun.ui

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OrhunNotificationListener
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.Diagnostics
import com.harputoglu.orhun.util.SmartReply
import com.harputoglu.orhun.util.StyleStore
import com.harputoglu.orhun.util.Translator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Notifications reçues : catégories, résumé, suggestions de réponses locales, traduction
 * hors ligne, réponse écrite ou vocale et historique des réponses.
 * Contient aussi le diagnostic (rapport de bug partageable, journal des actions).
 */
@Composable
fun NotificationsScreen() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    val notifications by OrhunNotificationListener.notifications.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(OrhunNotificationListener.isEnabled(context)) }
    var replies by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // Filtre par catégorie, résumé, traductions et réponses vocales.
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var translations by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var translating by remember { mutableStateOf<String?>(null) }
    var autoTried by remember { mutableStateOf(setOf<String>()) }
    var voiceTarget by remember { mutableStateOf<String?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    val history by remember { OrhunApp.database.notificationReplyDao().observeRecent(100) }
        .collectAsState(initial = emptyList())

    val targetLang = prefs.translateLang
    // Score de style du profil actif (lecture fichier locale, sans bloquer l'interface).
    var profileFormality by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(prefs.activeProfileId, prefs.styleLearningEnabled) {
        profileFormality = withContext(Dispatchers.IO) {
            runCatching {
                if (prefs.styleLearningEnabled) StyleStore.load(context)?.takeIf { it.sampleCount > 0 }?.formalityScore else null
            }.getOrNull()
        }
    }
    val visible = notifications.filter { SmartReply.matchesCategory(it.category, categoryFilter) }
    val summary = remember(visible, prefs.uiLanguage) {
        SmartReply.summarize(
            visible.map {
                SmartReply.SummaryItem(
                    appLabel = it.appLabel,
                    title = it.title.ifBlank { it.text },
                    category = it.category
                )
            },
            prefs.uiLanguage
        )
    }

    fun launchTranslation(item: com.harputoglu.orhun.service.NotifInfo) {
        if (translating != null) return
        val source = item.text.ifBlank { item.title }
        if (source.isBlank()) return
        translating = item.key
        scope.launch {
            val translated = runCatching { Translator.translate(context, source, targetLang) }
                .getOrDefault("")
            translating = null
            if (translated.isBlank()) {
                Toast.makeText(context, R.string.notif2_translate_need_model, Toast.LENGTH_SHORT).show()
            } else {
                translations = translations + (item.key to translated)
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
            val target = voiceTarget
            if (spoken.isNotBlank() && target != null) {
                replies = replies + (target to spoken)
            }
        }
        voiceTarget = null
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                enabled = OrhunNotificationListener.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.notif_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.notif_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (prefs.styleLearningEnabled) {
            Text(
                text = stringResource(R.string.notif_style_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (!enabled) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.notif_access_needed),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Text(stringResource(R.string.notif_open_settings))
                    }
                }
            }
        }

        // Filtres par catégorie
        val categories = listOf(
            null to R.string.notif2_filter_all,
            SmartReply.CAT_MESSAGE to R.string.notif2_cat_message,
            SmartReply.CAT_EMAIL to R.string.notif2_cat_email,
            SmartReply.CAT_SOCIAL to R.string.notif2_cat_social,
            SmartReply.CAT_CALL to R.string.notif2_cat_call,
            SmartReply.CAT_SYSTEM to R.string.notif2_cat_system,
            SmartReply.CAT_OTHER to R.string.notif2_cat_other
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { (value, label) ->
                FilterChip(
                    selected = categoryFilter == value || (value == null && categoryFilter == "all"),
                    onClick = { categoryFilter = value },
                    label = { Text(stringResource(label)) }
                )
            }
            FilterChip(
                selected = false,
                onClick = { showHistory = true },
                label = { Text(stringResource(R.string.notif2_history)) }
            )
        }

        if (summary.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (visible.isEmpty()) {
            Text(
                text = stringResource(R.string.notif_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        visible.forEach { item ->
            key(item.key) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LaunchedEffect(item.key, prefs.notifTranslateEnabled) {
                            if (prefs.notifTranslateEnabled && translations[item.key] == null &&
                                item.key !in autoTried && item.text.isNotBlank()
                            ) {
                                autoTried = autoTried + item.key
                                launchTranslation(item)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.appLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = timeFmt.format(Date(item.postedAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.title.isNotBlank()) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (item.text.isNotBlank()) {
                            val translated = translations[item.key]
                            if (translated != null) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(
                                        R.string.notif2_translated_label,
                                        targetLang.uppercase(Locale.ROOT)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = translated,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            } else {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        // Traduction hors ligne de la notification (modèle local requis).
                        if (item.text.isNotBlank() || item.title.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    if (translations.containsKey(item.key)) {
                                        translations = translations - item.key
                                    } else {
                                        launchTranslation(item)
                                    }
                                },
                                enabled = translating != item.key
                            ) {
                                Text(
                                    stringResource(
                                        if (translations.containsKey(item.key)) R.string.notif2_show_original
                                        else R.string.notif2_translate
                                    )
                                )
                            }
                        }
                        if (item.canReply) {
                            val source = item.text.ifBlank { item.title }
                            val formality = item.replyFormality ?: profileFormality
                            val suggestions = remember(item.key, source, prefs.uiLanguage, item.category, formality) {
                                if (formality != null) {
                                    SmartReply.suggestionsStylized(
                                        source, prefs.uiLanguage, item.category, formality = formality
                                    )
                                } else {
                                    SmartReply.suggestions(source, prefs.uiLanguage, item.category)
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                suggestions.forEach { suggestion ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val ok = OrhunNotificationListener.sendReply(item.key, suggestion)
                                            Toast.makeText(
                                                context,
                                                if (ok) R.string.notif_sent else R.string.notif_send_failed,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        label = { Text(suggestion) }
                                    )
                                }
                            }
                            val draft = replies[item.key].orEmpty()
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { value -> replies = replies + (item.key to value) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.notif_reply_hint)) },
                                singleLine = true
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val ok = OrhunNotificationListener.sendReply(item.key, draft)
                                        Toast.makeText(
                                            context,
                                            if (ok) R.string.notif_sent else R.string.notif_send_failed,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        if (ok) replies = replies - item.key
                                    },
                                    enabled = draft.isNotBlank()
                                ) {
                                    Text(stringResource(R.string.notif_send))
                                }
                                OutlinedButton(onClick = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(
                                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                        )
                                        putExtra(
                                            RecognizerIntent.EXTRA_LANGUAGE,
                                            when (prefs.uiLanguage) {
                                                "en" -> "en-US"
                                                "tr" -> "tr-TR"
                                                else -> "fr-FR"
                                            }
                                        )
                                    }
                                    if (intent.resolveActivity(context.packageManager) != null) {
                                        voiceTarget = item.key
                                        runCatching { voiceLauncher.launch(intent) }
                                            .onFailure {
                                                voiceTarget = null
                                                Toast.makeText(
                                                    context,
                                                    R.string.notif2_voice_unavailable,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                    } else {
                                        Toast.makeText(
                                            context,
                                            R.string.notif2_voice_unavailable,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }) {
                                    Text(stringResource(R.string.notif2_voice_reply))
                                }
                            }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.diag_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.diag_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        runCatching {
                            val send = Diagnostics.shareReport(context)
                            context.startActivity(
                                Intent.createChooser(send, context.getString(R.string.diag_chooser))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Text(stringResource(R.string.diag_share))
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@launch
                            withContext(Dispatchers.IO) { ActionLogger.clear() }
                            Toast.makeText(context, R.string.diag_cleared, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text(stringResource(R.string.diag_clear_log))
                    }
                }
            }
        }
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text(stringResource(R.string.notif2_history)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (history.isEmpty()) {
                        Text(
                            stringResource(R.string.notif2_history_empty),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        history.forEach { entry ->
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    text = entry.appLabel.ifBlank { entry.packageName }
                                        .ifBlank { "Orhun" } + " · " + timeFmt.format(Date(entry.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = entry.reply,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) {
                    Text(stringResource(R.string.notif2_history_close))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@launch
                            withContext(Dispatchers.IO) {
                                runCatching { OrhunApp.database.notificationReplyDao().clear() }
                            }
                            Toast.makeText(context, R.string.notif2_history_cleared, Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = history.isNotEmpty()
                ) {
                    Text(stringResource(R.string.notif2_history_clear))
                }
            }
        )
    }
}
