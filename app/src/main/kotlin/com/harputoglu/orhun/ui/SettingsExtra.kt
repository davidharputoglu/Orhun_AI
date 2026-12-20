package com.harputoglu.orhun.ui

import android.Manifest
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.StatFs
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.BackupManager
import com.harputoglu.orhun.util.Diagnostics
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.StyleAnalyzer
import com.harputoglu.orhun.util.StyleStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
private fun ExtraCard(title: String, content: @Composable () -> Unit) {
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

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private fun gb(mb: Long): String = String.format(Locale.US, "%.1f Go", mb / 1000.0)

/**
 * Sections ajoutées aux paramètres : profils/incognito, mot d'activation, polices,
 * style d'écriture, sauvegarde, journal, légal, stockage, clavier, mode une main.
 */
@Composable
fun SettingsExtraSections(onOpenProfiles: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()

    // ---------- Profils & incognito ----------
    var incognito by remember { mutableStateOf(prefs.incognito) }
    var autoClose by remember { mutableStateOf(prefs.incognitoAutoCloseMinutes.toString()) }
    ExtraCard(stringResource(R.string.se_section_profiles)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.se_incognito_switch), modifier = Modifier.weight(1f))
            Switch(checked = incognito, onCheckedChange = {
                incognito = it
                if (it) IncognitoManager.start(prefs) else IncognitoManager.stop(prefs)
            })
        }
        Text(
            stringResource(R.string.se_incognito_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = autoClose,
            onValueChange = { v ->
                val digits = v.filter { it.isDigit() }.take(3)
                autoClose = digits
                prefs.incognitoAutoCloseMinutes = digits.toIntOrNull() ?: 0
            },
            label = { Text(stringResource(R.string.se_incognito_auto)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { IncognitoManager.panic(context, prefs) }
                    incognito = false
                }
            }) { Text(stringResource(R.string.se_incognito_panic)) }
            TextButton(onClick = onOpenProfiles) { Text(stringResource(R.string.se_profiles_open)) }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Mot d'activation ----------
    var wake by remember { mutableStateOf(prefs.wakeWord) }
    var wakeEnabled by remember { mutableStateOf(prefs.wakeWordEnabled) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            prefs.wakeWord = wake.trim()
            WakeWordService.start(context)
            prefs.wakeWordEnabled = true
            wakeEnabled = true
        } else {
            toast(context, context.getString(R.string.se_wake_no_mic))
        }
    }
    fun enableWake() {
        if (wake.isBlank()) {
            toast(context, context.getString(R.string.se_wake_no_word))
            return
        }
        val hasModel = UserPreferences.LANGUAGES.any { VoskEngine.installedForLanguage(context, it) != null }
        if (!hasModel) {
            toast(context, context.getString(R.string.se_wake_no_model))
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        prefs.wakeWord = wake.trim()
        WakeWordService.start(context)
        prefs.wakeWordEnabled = true
        wakeEnabled = true
    }
    ExtraCard(stringResource(R.string.se_wake_title)) {
        OutlinedTextField(
            value = wake,
            onValueChange = {
                wake = it
                prefs.wakeWord = it.trim()
            },
            label = { Text(stringResource(R.string.se_wake_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.se_wake_enable), modifier = Modifier.weight(1f))
            Switch(checked = wakeEnabled, onCheckedChange = { checked ->
                if (checked) enableWake() else {
                    prefs.wakeWordEnabled = false
                    wakeEnabled = false
                    WakeWordService.stop(context)
                }
            })
        }
        Text(
            stringResource(R.string.se_wake_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Polices ----------
    var fontChoice by remember { mutableStateOf(prefs.fontChoice) }
    ExtraCard(stringResource(R.string.se_font_title)) {
        val options = listOf(
            UserPreferences.FONT_SYSTEM to R.string.se_font_system,
            UserPreferences.FONT_ORKHON to R.string.se_font_orkhon,
            UserPreferences.FONT_SERIF to R.string.se_font_serif,
            UserPreferences.FONT_MONOSPACE to R.string.se_font_mono
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, label) ->
                FilterChip(
                    selected = fontChoice == value,
                    onClick = {
                        fontChoice = value
                        prefs.fontChoice = value
                    },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Text(
            stringResource(R.string.se_font_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Style d'écriture ----------
    var styleConsent by remember { mutableStateOf(prefs.styleLearningEnabled) }
    var styleSummary by remember {
        mutableStateOf(StyleStore.load(context)?.let { StyleAnalyzer.summary(it) })
    }
    var stylePassword by remember { mutableStateOf("") }
    var styleImportText by remember { mutableStateOf("") }
    ExtraCard(stringResource(R.string.se_style_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.se_style_consent), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Switch(checked = styleConsent, onCheckedChange = {
                styleConsent = it
                prefs.styleLearningEnabled = it
            })
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = stylePassword,
            onValueChange = { stylePassword = it },
            label = { Text(stringResource(R.string.se_style_password)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (!prefs.styleLearningEnabled) {
                    toast(context, context.getString(R.string.se_style_need_consent))
                    return@Button
                }
                scope.launch {
                    val profile = withContext(Dispatchers.IO) {
                        runCatching { StyleStore.analyzeAll(context) }.getOrNull()
                    }
                    styleSummary = profile?.let { StyleAnalyzer.summary(it) }
                }
            }) { Text(stringResource(R.string.se_style_analyze)) }
            OutlinedButton(onClick = {
                if (stylePassword.length < 4) {
                    toast(context, context.getString(R.string.se_style_export_fail))
                    return@OutlinedButton
                }
                val encrypted = StyleStore.exportEncrypted(context, stylePassword)
                if (encrypted == null) {
                    toast(context, context.getString(R.string.se_style_export_empty))
                } else {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("orhun-style", encrypted))
                    toast(context, context.getString(R.string.se_style_exported))
                }
            }) { Text(stringResource(R.string.se_style_export)) }
        }
        styleSummary?.let { summary ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(stringResource(R.string.se_style_result), style = MaterialTheme.typography.labelLarge)
            Text(summary, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = styleImportText,
            onValueChange = { styleImportText = it },
            label = { Text(stringResource(R.string.se_style_paste_hint)) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val ok = StyleStore.importEncrypted(context, styleImportText, stylePassword)
                toast(context, context.getString(if (ok) R.string.se_style_import_ok else R.string.se_style_import_fail))
                if (ok) styleSummary = StyleStore.load(context)?.let { StyleAnalyzer.summary(it) }
            }) { Text(stringResource(R.string.se_style_import)) }
            TextButton(onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { StyleStore.clear(context) }
                    styleSummary = null
                    styleImportText = ""
                    toast(context, context.getString(R.string.se_style_cleared))
                }
            }) { Text(stringResource(R.string.se_style_clear)) }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Sauvegarde ----------
    var backupPassword by remember { mutableStateOf("") }
    var exportDays by remember { mutableIntStateOf(prefs.scheduledExportDays) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            if (bytes == null) {
                toast(context, context.getString(R.string.se_backup_pick_fail))
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                runCatching { BackupManager.importBytes(context, bytes, backupPassword.ifBlank { null }) }.getOrNull()
            }
            val message = if (result?.ok == true) {
                context.getString(R.string.se_backup_import_ok, result.notes, result.documents, result.commands, result.scenarios, result.styleSamples)
            } else {
                context.getString(R.string.se_backup_import_fail)
            }
            toast(context, message)
        }
    }
    ExtraCard(stringResource(R.string.se_backup_title)) {
        OutlinedTextField(
            value = backupPassword,
            onValueChange = { backupPassword = it },
            label = { Text(stringResource(R.string.se_backup_password)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = {
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { BackupManager.exportZip(context) }
                    toast(context, context.getString(if (uri != null) R.string.se_backup_done else R.string.se_backup_fail))
                }
            }) { Text(stringResource(R.string.se_backup_zip)) }
            Button(onClick = {
                if (backupPassword.length < 4) {
                    toast(context, context.getString(R.string.se_backup_fail))
                    return@Button
                }
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { BackupManager.exportEncrypted(context, backupPassword) }
                    toast(context, context.getString(if (uri != null) R.string.se_backup_done else R.string.se_backup_fail))
                }
            }) { Text(stringResource(R.string.se_backup_enc)) }
            OutlinedButton(onClick = { runCatching { importLauncher.launch(arrayOf("*/*")) } }) {
                Text(stringResource(R.string.se_backup_import))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(stringResource(R.string.se_backup_schedule), style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0 to R.string.se_backup_days_0, 1 to R.string.se_backup_days_1, 7 to R.string.se_backup_days_7, 30 to R.string.se_backup_days_30).forEach { (days, label) ->
                FilterChip(
                    selected = exportDays == days,
                    onClick = {
                        exportDays = days
                        prefs.scheduledExportDays = days
                        BackupManager.schedule(context, prefs)
                    },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Text(
            stringResource(R.string.se_backup_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Journal & diagnostic ----------
    var logEnabled by remember { mutableStateOf(prefs.actionLogEnabled) }
    ExtraCard(stringResource(R.string.se_log_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.se_log_enable), modifier = Modifier.weight(1f))
            Switch(checked = logEnabled, onCheckedChange = {
                logEnabled = it
                prefs.actionLogEnabled = it
            })
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                runCatching {
                    val chooser = Intent.createChooser(Diagnostics.shareReport(context), context.getString(R.string.se_log_share))
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(chooser)
                }
            }) { Text(stringResource(R.string.se_log_share)) }
            TextButton(onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { ActionLogger.clear() }
                    toast(context, context.getString(R.string.se_log_cleared))
                }
            }) { Text(stringResource(R.string.se_log_clear)) }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Légal ----------
    var legalText by remember { mutableStateOf<Int?>(null) }
    ExtraCard(stringResource(R.string.se_legal_title)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { legalText = R.string.se_privacy_text }) { Text(stringResource(R.string.se_privacy_btn)) }
            OutlinedButton(onClick = { legalText = R.string.se_terms_text }) { Text(stringResource(R.string.se_terms_btn)) }
        }
    }
    legalText?.let { res ->
        AlertDialog(
            onDismissRequest = { legalText = null },
            title = { Text(stringResource(if (res == R.string.se_privacy_text) R.string.se_privacy_btn else R.string.se_terms_btn)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(res), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { legalText = null }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Stockage ----------
    ExtraCard(stringResource(R.string.se_storage_title)) {
        val storage = remember {
            runCatching {
                val stat = StatFs(context.filesDir.path)
                val freeMb = stat.availableBytes / 1_000_000L
                var totalMb = freeMb
                runCatching {
                    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    val mi = ActivityManager.MemoryInfo()
                    if (am != null) totalMb = freeMb + stat.totalBytes / 1_000_000L
                }
                freeMb
            }.getOrDefault(0L)
        }
        val total = remember {
            runCatching { StatFs(context.filesDir.path).totalBytes / 1_000_000L }.getOrDefault(0L)
        }
        Text(stringResource(R.string.se_storage_info, gb(storage), gb(maxOf(total, storage))))
        Text(
            stringResource(if (storage < 3000L) R.string.se_storage_low else R.string.se_storage_ok),
            style = MaterialTheme.typography.bodySmall,
            color = if (storage < 3000L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            stringResource(R.string.se_storage_sd_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Clavier AI ----------
    ExtraCard(stringResource(R.string.se_keyboard_title)) {
        Text(stringResource(R.string.se_keyboard_note), style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
            }) { Text(stringResource(R.string.se_keyboard_open)) }
            OutlinedButton(onClick = {
                runCatching {
                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showInputMethodPicker()
                }
            }) { Text(stringResource(R.string.se_keyboard_pick)) }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Mode une main ----------
    var oneHand by remember { mutableStateOf(prefs.oneHandMode) }
    ExtraCard(stringResource(R.string.se_one_hand_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.se_one_hand_title), modifier = Modifier.weight(1f))
            Switch(checked = oneHand, onCheckedChange = {
                oneHand = it
                prefs.oneHandMode = it
            })
        }
        Text(
            stringResource(R.string.se_one_hand_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
}
