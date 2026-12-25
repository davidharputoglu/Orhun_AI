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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.SttState
import com.harputoglu.orhun.ai.VoskCatalog
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.BackupManager
import com.harputoglu.orhun.util.DataWipeManager
import com.harputoglu.orhun.util.Diagnostics
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.StyleAnalyzer
import com.harputoglu.orhun.util.StyleStore
import com.harputoglu.orhun.util.UpdateManager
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
    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)

    // ---------- Profils & incognito ----------
    var incognito by remember { mutableStateOf(prefs.incognito) }
    var autoClose by remember { mutableStateOf(prefs.incognitoAutoCloseMinutes.toString()) }
    ExtraCard(stringResource(R.string.se_section_profiles)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.se_incognito_switch), modifier = Modifier.weight(1f))
            Switch(checked = incognito, onCheckedChange = {
                incognito = it
                if (it) IncognitoManager.startAndMask(context, prefs) else IncognitoManager.stop(prefs)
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
                if (!blocked()) {
                    val digits = v.filter { it.isDigit() }.take(3)
                    autoClose = digits
                    prefs.incognitoAutoCloseMinutes = digits.toIntOrNull() ?: 0
                }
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
        Spacer(modifier = Modifier.height(8.dp))
        IncognitoLockSettings(prefs)
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Mot d'activation ----------
    var wake by remember { mutableStateOf(prefs.wakeWord) }
    var wakeEnabled by remember { mutableStateOf(prefs.wakeWordEnabled) }
    val wakeState by VoskEngine.state.collectAsState()
    fun startWakeWithModelDownload() {
        prefs.wakeWord = wake.trim()
        prefs.wakeWordEnabled = true
        wakeEnabled = true
        if (VoskEngine.installedForLanguage(context, prefs.uiLanguage) != null) {
            WakeWordService.start(context)
            return
        }
        // Pas encore de modèle vocal : on télécharge celui de la langue choisie.
        val model = VoskCatalog.forLanguage(prefs.uiLanguage)
            ?: VoskCatalog.forLanguage("en")
            ?: VoskCatalog.models.firstOrNull()
        if (model != null) {
            VoskEngine.download(context, model)
            toast(context, context.getString(R.string.se_wake_downloading_model))
        } else {
            toast(context, context.getString(R.string.se_wake_no_model))
        }
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (blocked()) {
            // Message affiché par le garde d'écriture incognito.
        } else if (granted) {
            startWakeWithModelDownload()
        } else {
            toast(context, context.getString(R.string.se_wake_no_mic))
        }
    }
    fun enableWake() {
        if (blocked()) return
        if (wake.isBlank()) {
            toast(context, context.getString(R.string.se_wake_no_word))
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        startWakeWithModelDownload()
    }
    var wakeSensitivity by remember { mutableStateOf(prefs.wakeSensitivity) }
    var wakeWhisper by remember { mutableStateOf(prefs.wakeWhisperMode) }
    var wakeHaptic by remember { mutableStateOf(prefs.wakeHaptic) }
    var wakeHistory by remember { mutableStateOf(prefs.wakeHistory) }
    ExtraCard(stringResource(R.string.se_wake_title)) {
        OutlinedTextField(
            value = wake,
            onValueChange = {
                if (!blocked()) {
                    wake = it
                    prefs.wakeWord = it.trim()
                }
            },
            label = { Text(stringResource(R.string.se_wake_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.se_wake_enable), modifier = Modifier.weight(1f))
            Switch(checked = wakeEnabled, onCheckedChange = { checked ->
                if (!blocked()) {
                    if (checked) enableWake() else {
                        prefs.wakeWordEnabled = false
                        wakeEnabled = false
                        WakeWordService.stop(context)
                    }
                }
            })
        }
        Text(
            stringResource(R.string.se_wake_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        when (val state = wakeState) {
            is SttState.Downloading -> {
                val percent = if (state.total > 0) {
                    ((state.downloaded * 100) / state.total).toInt().coerceIn(0, 100)
                } else 0
                Text(
                    stringResource(R.string.se_wake_downloading_progress, percent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            is SttState.Error -> Text(
                stringResource(R.string.se_wake_download_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            else -> if (wake.isNotBlank() &&
                VoskEngine.installedForLanguage(context, prefs.uiLanguage) == null
            ) {
                Text(
                    stringResource(R.string.se_wake_model_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            stringResource(R.string.sec2_core_wake_sensitivity, (wakeSensitivity * 100).toInt()),
            style = MaterialTheme.typography.titleSmall
        )
        Slider(
            value = wakeSensitivity,
            onValueChange = {
                if (blocked()) return@Slider
                val value = (it * 10).toInt() / 10f
                wakeSensitivity = value
                prefs.wakeSensitivity = value
            },
            valueRange = 0f..1f,
            steps = 9,
            modifier = Modifier
                .tvSliderKeys(wakeSensitivity, 0f..1f, 9) { raw ->
                    if (!blocked()) {
                        val value = (raw * 10).toInt() / 10f
                        wakeSensitivity = value
                        prefs.wakeSensitivity = value
                    }
                }
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sec2_core_wake_whisper), modifier = Modifier.weight(1f))
            Switch(checked = wakeWhisper, onCheckedChange = {
                if (!blocked()) {
                    wakeWhisper = it
                    prefs.wakeWhisperMode = it
                }
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sec2_core_wake_haptic), modifier = Modifier.weight(1f))
            Switch(checked = wakeHaptic, onCheckedChange = {
                if (!blocked()) {
                    wakeHaptic = it
                    prefs.wakeHaptic = it
                }
            })
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(stringResource(R.string.sec2_core_wake_history_title), style = MaterialTheme.typography.titleSmall)
        if (wakeHistory.isBlank()) {
            Text(
                stringResource(R.string.sec2_core_wake_history_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(wakeHistory, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                if (blocked()) return@TextButton
                prefs.wakeHistory = ""
                wakeHistory = ""
            }) { Text(stringResource(R.string.sec2_core_wake_history_clear)) }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Voix, clonage vocal et locuteur du wake word ----------
    VoiceSettingsSection()
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- IA locale en HTTP (Raspberry Pi, Tailscale) ----------
    var allowLocalHttp by remember { mutableStateOf(OnlineLlm.isLocalHttpAllowed(context)) }
    var showHttpConfirm by remember { mutableStateOf(false) }
    ExtraCard(stringResource(R.string.se_local_http_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.online_allow_http),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium
            )
            Switch(
                checked = allowLocalHttp,
                onCheckedChange = { checked ->
                    if (blocked()) return@Switch
                    if (checked) {
                        showHttpConfirm = true
                    } else {
                        allowLocalHttp = false
                        OnlineLlm.setAllowLocalHttp(context, false)
                        toast(context, context.getString(R.string.se_local_http_disabled))
                    }
                },
                enabled = !prefs.incognito
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            stringResource(R.string.online_allow_http_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (showHttpConfirm) {
        AlertDialog(
            onDismissRequest = { showHttpConfirm = false },
            title = { Text(stringResource(R.string.se_local_http_confirm_title)) },
            text = { Text(stringResource(R.string.se_local_http_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showHttpConfirm = false
                    if (blocked()) return@TextButton
                    allowLocalHttp = true
                    OnlineLlm.setAllowLocalHttp(context, true)
                    toast(context, context.getString(R.string.se_local_http_enabled))
                }) { Text(stringResource(R.string.se_local_http_confirm_button)) }
            },
            dismissButton = {
                TextButton(onClick = { showHttpConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Polices ----------
    FontSettingsSection(prefs)
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Style d'écriture ----------
    var styleConsent by remember { mutableStateOf(prefs.styleLearningEnabled) }
    var styleSummary by remember {
        mutableStateOf(StyleStore.load(context)?.let { StyleAnalyzer.summary(it) })
    }
    var stylePassword by remember { mutableStateOf("") }
    var styleImportText by remember { mutableStateOf("") }
    var styleProfiles by remember { mutableStateOf(StyleStore.listProfiles(context)) }
    var activeStyleProfile by remember { mutableStateOf(StyleStore.activeProfile(context)) }
    var newStyleName by remember { mutableStateOf("") }
    fun refreshStyleProfiles() {
        styleProfiles = StyleStore.listProfiles(context)
        activeStyleProfile = StyleStore.activeProfile(context)
        styleSummary = StyleStore.load(context)?.let { StyleAnalyzer.summary(it) }
    }
    ExtraCard(stringResource(R.string.se_style_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.se_style_consent), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Switch(checked = styleConsent, onCheckedChange = {
                if (!blocked()) {
                    styleConsent = it
                    prefs.styleLearningEnabled = it
                }
            })
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(stringResource(R.string.sec2_core_style_profiles_title), style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            styleProfiles.forEach { name ->
                FilterChip(
                    selected = activeStyleProfile == name,
                    onClick = {
                        if (blocked()) return@FilterChip
                        if (StyleStore.selectProfile(context, name)) {
                            refreshStyleProfiles()
                        } else {
                            toast(context, context.getString(R.string.sec2_core_style_profile_fail))
                        }
                    },
                    label = { Text(name) }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = newStyleName,
                onValueChange = { newStyleName = it.take(20) },
                label = { Text(stringResource(R.string.sec2_core_style_profile_new_hint)) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = {
                if (blocked()) return@OutlinedButton
                if (newStyleName.isBlank()) return@OutlinedButton
                val ok = StyleStore.createProfile(context, newStyleName)
                if (ok) {
                    StyleStore.selectProfile(context, newStyleName)
                    newStyleName = ""
                    refreshStyleProfiles()
                } else {
                    toast(context, context.getString(R.string.sec2_core_style_profile_fail))
                }
            }) { Text(stringResource(R.string.sec2_core_style_profile_create)) }
        }
        if (styleProfiles.size > 1) {
            TextButton(onClick = {
                if (blocked()) return@TextButton
                if (StyleStore.deleteProfile(context, activeStyleProfile)) {
                    refreshStyleProfiles()
                } else {
                    toast(context, context.getString(R.string.sec2_core_style_profile_fail))
                }
            }) { Text(stringResource(R.string.sec2_core_style_profile_delete)) }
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
                // Incognito : aucun apprentissage ni écriture du profil stylistique.
                if (blocked()) return@Button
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
                if (blocked()) return@OutlinedButton
                val ok = StyleStore.importEncrypted(context, styleImportText, stylePassword)
                toast(context, context.getString(if (ok) R.string.se_style_import_ok else R.string.se_style_import_fail))
                if (ok) styleSummary = StyleStore.load(context)?.let { StyleAnalyzer.summary(it) }
            }) { Text(stringResource(R.string.se_style_import)) }
            TextButton(onClick = {
                if (blocked()) return@TextButton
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
    var safPendingPassword by remember { mutableStateOf("") }
    val saveCloudLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (prefs.incognito) {
            toast(context, context.getString(R.string.incognito_backup_blocked))
            return@rememberLauncherForActivityResult
        }
        val pwd = safPendingPassword
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { BackupManager.exportToUri(context, uri, pwd.ifBlank { null }) }.getOrDefault(false)
            }
            toast(context, context.getString(if (ok) R.string.finexport_saved else R.string.finexport_failed))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (prefs.incognito) {
            toast(context, context.getString(R.string.incognito_restore_blocked))
            return@rememberLauncherForActivityResult
        }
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
                if (prefs.incognito) {
                    toast(context, context.getString(R.string.incognito_backup_blocked))
                    return@Button
                }
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { BackupManager.exportZip(context) }
                    toast(context, context.getString(if (uri != null) R.string.se_backup_done else R.string.se_backup_fail))
                }
            }) { Text(stringResource(R.string.se_backup_zip)) }
            Button(onClick = {
                if (prefs.incognito) {
                    toast(context, context.getString(R.string.incognito_backup_blocked))
                    return@Button
                }
                if (backupPassword.length < 4) {
                    toast(context, context.getString(R.string.se_backup_fail))
                    return@Button
                }
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { BackupManager.exportEncrypted(context, backupPassword) }
                    toast(context, context.getString(if (uri != null) R.string.se_backup_done else R.string.se_backup_fail))
                }
            }) { Text(stringResource(R.string.se_backup_enc)) }
            OutlinedButton(onClick = {
                if (prefs.incognito) {
                    toast(context, context.getString(R.string.incognito_restore_blocked))
                } else {
                    runCatching { importLauncher.launch(arrayOf("*/*")) }
                }
            }) {
                Text(stringResource(R.string.se_backup_import))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = {
                if (prefs.incognito) {
                    toast(context, context.getString(R.string.incognito_backup_blocked))
                    return@OutlinedButton
                }
                val pwd = backupPassword
                if (pwd.isNotBlank() && pwd.length < 4) {
                    toast(context, context.getString(R.string.finexport_failed))
                    return@OutlinedButton
                }
                safPendingPassword = pwd
                runCatching {
                    saveCloudLauncher.launch(BackupManager.suggestedBackupName(pwd.ifBlank { null }))
                }.onFailure {
                    toast(context, context.getString(R.string.finexport_failed))
                }
            }) { Text(stringResource(R.string.finexport_export_elsewhere)) }
            OutlinedButton(onClick = {
                if (prefs.incognito) {
                    toast(context, context.getString(R.string.incognito_backup_blocked))
                    return@OutlinedButton
                }
                val pwd = backupPassword
                if (pwd.isNotBlank() && pwd.length < 4) {
                    toast(context, context.getString(R.string.finexport_failed))
                    return@OutlinedButton
                }
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        runCatching { BackupManager.buildBackupFile(context, pwd.ifBlank { null }) }.getOrNull()
                    }
                    val ok = file != null && withContext(Dispatchers.Main) {
                        runCatching { BackupManager.shareBackupFile(context, file) }.getOrDefault(false)
                    }
                    if (!ok) toast(context, context.getString(R.string.finexport_shared_failed))
                }
            }) { Text(stringResource(R.string.finexport_share)) }
        }
        Text(
            stringResource(R.string.finexport_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
                        if (prefs.incognito) {
                            toast(context, context.getString(R.string.incognito_backup_blocked))
                        } else {
                            exportDays = days
                            prefs.scheduledExportDays = days
                            BackupManager.schedule(context, prefs)
                        }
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
                if (!blocked()) {
                    logEnabled = it
                    prefs.actionLogEnabled = it
                }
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
                if (blocked()) return@TextButton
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
    AboutCreditsSection(context)
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Applications préférées (messages, appels, fichiers) ----------
    PreferredAppsSection()
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Synchronisation multi-appareils ----------
    SyncSettingsSection()
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Diffusion Chromecast / Android TV ----------
    CastSettingsSection()
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Stockage et carte SD ----------
    StorageSettingsSection(prefs)
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Mise à jour automatique depuis GitHub ----------
    UpdateSettingsSection()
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
                if (!blocked()) {
                    oneHand = it
                    prefs.oneHandMode = it
                }
            })
        }
        Text(
            stringResource(R.string.se_one_hand_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(12.dp))

    // ---------- Avancé : effacer toutes les données ----------
    var showWipeConfirm by remember { mutableStateOf(false) }
    var wipeBusy by remember { mutableStateOf(false) }
    ExtraCard(stringResource(R.string.sec2_core_wipe_title)) {
        Text(
            stringResource(R.string.sec2_core_wipe_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = { if (!blocked()) showWipeConfirm = true },
            enabled = !wipeBusy
        ) { Text(stringResource(R.string.sec2_core_wipe_button)) }
    }
    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { if (!wipeBusy) showWipeConfirm = false },
            title = { Text(stringResource(R.string.sec2_core_wipe_confirm_title)) },
            text = { Text(stringResource(R.string.sec2_core_wipe_confirm_text)) },
            confirmButton = {
                TextButton(enabled = !wipeBusy, onClick = {
                    if (blocked()) {
                        showWipeConfirm = false
                        return@TextButton
                    }
                    wipeBusy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { DataWipeManager.wipeAll(context) }
                        wipeBusy = false
                        showWipeConfirm = false
                        toast(context, context.getString(if (ok) R.string.sec2_core_wipe_done else R.string.sec2_core_wipe_failed))
                        if (ok) {
                            runCatching {
                                context.startActivity(
                                    Intent(context, MainActivity::class.java).addFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                    )
                                )
                            }
                        }
                    }
                }) { Text(stringResource(R.string.sec2_core_wipe_confirm_button)) }
            },
            dismissButton = {
                TextButton(enabled = !wipeBusy, onClick = { showWipeConfirm = false }) {
                    Text(stringResource(R.string.sec2_core_wipe_cancel))
                }
            }
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
}

/** Section Paramètres : mise à jour automatique et silencieuse depuis GitHub Releases. */
@Composable
private fun UpdateSettingsSection() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(prefs.autoUpdateEnabled) }
    var status by remember { mutableStateOf(prefs.updateLastStatus) }
    var version by remember { mutableStateOf(prefs.updateLastVersion) }
    var stage by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var permissionAllowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val currentVersion = remember { UpdateManager.appVersionName(context) }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permissionAllowed = context.packageManager.canRequestPackageInstalls()
    }
    fun launchUpdate(manual: Boolean) {
        if (busy) return
        busy = true
        stage = UpdateManager.STATUS_CHECKING
        scope.launch {
            val result = UpdateManager.performUpdate(context, manual = manual) { code -> stage = code }
            stage = ""
            status = UpdateManager.statusCode(result)
            version = result.version.ifBlank { prefs.updateLastVersion }
            permissionAllowed = context.packageManager.canRequestPackageInstalls()
            busy = false
        }
    }
    ExtraCard(stringResource(R.string.update_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.update_auto_switch), modifier = Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = { checked ->
                if (IncognitoWriteGate.blocks(context, prefs)) return@Switch
                enabled = checked
                prefs.autoUpdateEnabled = checked
                UpdateManager.ensureScheduled(context)
                if (checked) launchUpdate(manual = false)
            })
        }
        Text(
            stringResource(R.string.update_auto_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!permissionAllowed) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.update_permission_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(onClick = {
                runCatching {
                    settingsLauncher.launch(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            }) { Text(stringResource(R.string.update_allow_install)) }
        }
        Spacer(modifier = Modifier.height(6.dp))
        val displayVersion = version.ifBlank { prefs.updateLastVersion.ifBlank { currentVersion } }
        val statusText = when {
            busy && stage == UpdateManager.STATUS_DOWNLOADING -> stringResource(R.string.update_status_downloading)
            busy -> stringResource(R.string.update_status_checking)
            status == UpdateManager.STATUS_UP_TO_DATE -> stringResource(R.string.update_status_up_to_date, displayVersion)
            status == UpdateManager.STATUS_INSTALLED -> stringResource(R.string.update_status_installed, displayVersion)
            status == UpdateManager.STATUS_CONFIRM_INSTALL -> stringResource(R.string.update_status_confirm_install, displayVersion)
            status == UpdateManager.STATUS_NEEDS_PERMISSION -> stringResource(R.string.update_status_needs_permission, displayVersion)
            status == UpdateManager.STATUS_NO_NETWORK -> stringResource(R.string.update_status_no_network)
            status == UpdateManager.STATUS_ERROR -> stringResource(R.string.update_status_error)
            status == UpdateManager.STATUS_BLOCKED -> stringResource(R.string.update_status_blocked)
            status == UpdateManager.STATUS_DISABLED -> stringResource(R.string.update_status_disabled)
            else -> stringResource(R.string.update_status_never)
        }
        Text(statusText, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(6.dp))
        Button(onClick = { launchUpdate(manual = true) }, enabled = !busy) {
            Text(stringResource(R.string.update_check_now))
        }
    }
}
