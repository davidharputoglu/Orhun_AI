package com.harputoglu.orhun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Section « Stockage et carte SD » des paramètres :
 * espace interne et carte SD, dossiers de l'application, estimations, test de vitesse,
 * déplacement réversible des exports/sauvegardes vers la carte SD, nettoyage du cache,
 * alerte de retrait de carte SD.
 */
@Composable
fun StorageSettingsSection(prefs: UserPreferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)

    var info by remember { mutableStateOf(StorageManager.info(context)) }
    var usage by remember { mutableStateOf(StorageManager.folderUsage(context)) }
    var location by remember { mutableStateOf(StorageManager.exportsLocation(context)) }
    var bigChosen by remember { mutableStateOf(StorageManager.bigStorageChosen(context)) }
    var bigLocation by remember { mutableStateOf(StorageManager.bigStorageLocation(context)) }
    var removedAt by remember { mutableStateOf(StorageManager.sdRemovedAt(context)) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var speed by remember { mutableStateOf<Double?>(null) }
    var speedTested by remember { mutableStateOf(false) }

    fun refresh() {
        info = StorageManager.info(context)
        usage = StorageManager.folderUsage(context)
        location = StorageManager.exportsLocation(context)
        bigChosen = StorageManager.bigStorageChosen(context)
        bigLocation = StorageManager.bigStorageLocation(context)
        removedAt = StorageManager.sdRemovedAt(context)
    }

    // Textes pré-résolus (stringResource n'est pas appelable dans les lambdas de clic).
    val msgNoSd = stringResource(R.string.storage2_move_no_sd)
    val msgNone = stringResource(R.string.storage2_move_none)
    val msgFailed = stringResource(R.string.storage2_move_failed)
    val msgSpeedFailed = stringResource(R.string.storage2_speed_failed)
    val removeAlert = stringResource(R.string.storage2_sd_removed_alert, formatRemovedDate(removedAt))
    val sdFreeValue = info.sdFree
    val lowSpaceStorage = if (StorageManager.isLowSpace(info.internalFree)) "__internal"
        else if (bigChosen == StorageManager.LOCATION_SD && sdFreeValue != null && StorageManager.isLowSpace(sdFreeValue)) "__sd"
        else ""
    val lowSpaceLabel = when (lowSpaceStorage) {
        "__internal" -> StorageManager.formatBytes(info.internalFree)
        "__sd" -> StorageManager.formatBytes(info.sdFree ?: 0L)
        else -> ""
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.storage2_title),
                style = MaterialTheme.typography.titleMedium
            )
            if (lowSpaceStorage.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Text(
                        text = stringResource(R.string.sec2_onboard_low_space, lowSpaceLabel),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            if (busy) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.sec2_onboard_migrating),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            // ----- Stockage interne -----
            Text(
                text = stringResource(R.string.storage2_internal),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = {
                    StorageManager.percent(info.internalUsed, info.internalTotal).toFloat() / 100f
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.storage2_usage,
                    StorageManager.formatBytes(info.internalUsed),
                    StorageManager.formatBytes(info.internalFree),
                    StorageManager.formatBytes(info.internalTotal)
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(
                    if (StorageManager.isLowStorage(info.internalFree)) R.string.storage2_low
                    else R.string.storage2_ok
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (StorageManager.isLowStorage(info.internalFree)) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(modifier = Modifier.height(8.dp))

            // ----- Carte SD -----
            Text(
                text = stringResource(R.string.storage2_sd),
                style = MaterialTheme.typography.labelLarge
            )
            val sdTotal = info.sdTotal
            val sdFree = info.sdFree
            val sdUsed = info.sdUsed
            if (info.hasSd && sdTotal != null && sdFree != null && sdUsed != null) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = {
                        StorageManager.percent(sdUsed, sdTotal).toFloat() / 100f
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.storage2_usage,
                        StorageManager.formatBytes(sdUsed),
                        StorageManager.formatBytes(sdFree),
                        StorageManager.formatBytes(sdTotal)
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(
                        if (info.sdRemovable) R.string.storage2_sd_removable
                        else R.string.storage2_sd_secondary
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.storage2_no_sd),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ----- Alerte carte SD retirée -----
            if (removedAt > 0L) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = removeAlert,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = {
                    if (!blocked()) {
                        StorageManager.clearSdRemoved(context)
                        refresh()
                    }
                }) {
                    Text(stringResource(R.string.storage2_clear_alert))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            // ----- Dossiers de l'application -----
            Text(
                text = stringResource(R.string.storage2_folders_title),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            FolderRow(R.string.storage2_folder_models, usage.models)
            FolderRow(R.string.storage2_folder_voice, usage.voice)
            FolderRow(R.string.storage2_folder_notes, usage.noteImages)
            FolderRow(R.string.storage2_folder_fonts, usage.fonts)
            FolderRow(R.string.storage2_folder_exports, usage.exports)
            FolderRow(R.string.storage2_folder_backups, usage.backups)
            FolderRow(R.string.storage2_folder_logs, usage.logs)
            FolderRow(R.string.storage2_folder_cache, usage.cache)
            Spacer(modifier = Modifier.height(8.dp))

            // ----- Estimations -----
            Text(
                text = stringResource(R.string.storage2_estimate_title),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.storage2_estimate_model),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(R.string.storage2_estimate_voice),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(R.string.storage2_estimate_exports),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(
                    R.string.storage2_estimate_total,
                    StorageManager.formatBytes(StorageManager.estimateTotalBytes())
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(
                    R.string.sec2_onboard_free_estimate,
                    StorageManager.formatBytes(StorageManager.freeSpaceBytes(context, bigLocation))
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            // ----- Emplacement des exports -----
            Text(
                text = stringResource(
                    R.string.storage2_exports_location,
                    stringResource(
                        if (location == StorageManager.LOCATION_SD) R.string.storage2_loc_sd
                        else R.string.storage2_loc_internal
                    )
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (busy) return@OutlinedButton
                        if (blocked()) return@OutlinedButton
                        busy = true
                        message = ""
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                StorageManager.migrateExportsToSd(context)
                            }
                            message = when {
                                !result.ok && result.moved == 0 -> msgNoSd
                                !result.ok -> msgFailed
                                result.moved == 0 -> msgNone
                                else -> context.getString(R.string.storage2_move_done, result.moved)
                            }
                            busy = false
                            refresh()
                        }
                    },
                    enabled = !busy && info.hasSd
                ) {
                    Text(stringResource(R.string.storage2_move_to_sd))
                }
                OutlinedButton(
                    onClick = {
                        if (busy) return@OutlinedButton
                        if (blocked()) return@OutlinedButton
                        busy = true
                        message = ""
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                StorageManager.migrateExportsToInternal(context)
                            }
                            message = when {
                                !result.ok -> msgFailed
                                result.moved == 0 -> msgNone
                                else -> context.getString(R.string.storage2_move_done, result.moved)
                            }
                            busy = false
                            refresh()
                        }
                    },
                    enabled = !busy
                ) {
                    Text(stringResource(R.string.storage2_move_to_internal))
                }
            }
            Text(
                text = stringResource(R.string.storage2_auto_backup_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // ----- Modèles d'IA, voix et polices -----
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.storage2_big_location,
                    stringResource(
                        if (bigLocation == StorageManager.LOCATION_SD) R.string.storage2_loc_sd
                        else R.string.storage2_loc_internal
                    )
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (busy) return@OutlinedButton
                        if (blocked()) return@OutlinedButton
                        busy = true
                        message = ""
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                val wakeEnabled = prefs.wakeWordEnabled
                                if (wakeEnabled) runCatching { WakeWordService.stop(context) }
                                val moved = StorageManager.migrateBigToSd(context)
                                if (wakeEnabled && moved.ok) runCatching { WakeWordService.start(context) }
                                moved
                            }
                            message = when {
                                !result.ok -> msgFailed
                                result.moved == 0 -> msgNone
                                else -> context.getString(R.string.storage2_move_done, result.moved)
                            }
                            busy = false
                            refresh()
                        }
                    },
                    enabled = !busy && info.hasSd
                ) {
                    Text(stringResource(R.string.storage2_move_big_to_sd))
                }
                OutlinedButton(
                    onClick = {
                        if (busy) return@OutlinedButton
                        if (blocked()) return@OutlinedButton
                        busy = true
                        message = ""
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                val wakeEnabled = prefs.wakeWordEnabled
                                if (wakeEnabled) runCatching { WakeWordService.stop(context) }
                                val moved = StorageManager.migrateBigToInternal(context)
                                if (wakeEnabled && moved.ok) runCatching { WakeWordService.start(context) }
                                moved
                            }
                            message = when {
                                !result.ok -> msgFailed
                                result.moved == 0 -> msgNone
                                else -> context.getString(R.string.storage2_move_done, result.moved)
                            }
                            busy = false
                            refresh()
                        }
                    },
                    enabled = !busy && (bigChosen == StorageManager.LOCATION_SD || bigLocation == StorageManager.LOCATION_SD)
                ) {
                    Text(stringResource(R.string.storage2_move_big_to_internal))
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.sec2_onboard_move_scope_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.sec2_onboard_rollback_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.storage2_big_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            // ----- Test de vitesse -----
            OutlinedButton(
                onClick = {
                    if (busy) return@OutlinedButton
                    if (blocked()) return@OutlinedButton
                    busy = true
                    message = ""
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            StorageManager.testSdSpeed(context)
                        }
                        speed = result
                        speedTested = true
                        if (result == null || result <= 0.0) message = msgSpeedFailed
                        busy = false
                        refresh()
                    }
                },
                enabled = !busy && info.hasSd
            ) {
                Text(stringResource(R.string.storage2_speed_button))
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (speedTested && speed != null && speed!! > 0.0) {
                Text(
                    text = stringResource(R.string.storage2_speed_result, StorageManager.formatSpeed(speed!!)),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(
                        if (StorageManager.isSlowSd(speed!!)) R.string.storage2_speed_slow
                        else R.string.storage2_speed_ok
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (StorageManager.isSlowSd(speed!!)) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Text(
                text = stringResource(R.string.storage2_speed_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            // ----- Nettoyage -----
            OutlinedButton(
                onClick = {
                    if (busy) return@OutlinedButton
                    busy = true
                    message = ""
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) {
                            StorageManager.cleanTempFiles(context)
                        }
                        message = context.getString(
                            R.string.storage2_clean_result,
                            StorageManager.formatBytes(freed)
                        )
                        busy = false
                        refresh()
                    }
                },
                enabled = !busy
            ) {
                Text(stringResource(R.string.storage2_clean_button))
            }

            if (message.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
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
private fun FolderRow(labelRes: Int, bytes: Long) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = StorageManager.formatBytes(bytes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatRemovedDate(millis: Long): String =
    runCatching {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(millis))
    }.getOrDefault("")
