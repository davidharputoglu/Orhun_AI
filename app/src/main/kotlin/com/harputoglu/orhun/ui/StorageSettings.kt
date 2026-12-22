package com.harputoglu.orhun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.DatabaseLocation
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.util.DatabaseMover
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.StorageManager
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.util.StorageMigration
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
    var latestBackup by remember { mutableStateOf(StorageMigration.latestFullBackup(context)) }
    var autoBackupDaysText by remember { mutableStateOf(StorageMigration.autoBackupDays(context).toString()) }
    var backupPassword by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf("") }
    var confirmRestore by remember { mutableStateOf<StorageMigration.FullBackupInfo?>(null) }
    var confirmMigrate by remember { mutableStateOf(false) }
    var lastAutoAt by remember { mutableStateOf(StorageManager.lastAutoBackupAt(context)) }
    var lastAutoErrorAt by remember { mutableStateOf(StorageManager.lastAutoBackupErrorAt(context)) }
    var fullMigrationAt by remember { mutableStateOf(StorageManager.fullMigrationAt(context)) }
    var dbLocationChoice by remember { mutableStateOf(DatabaseLocation.location(context)) }
    var dbLastMove by remember { mutableStateOf(DatabaseLocation.lastMoveAt(context)) }
    var dbMissing by remember { mutableStateOf(DatabaseMover.sdDatabaseMissing(context)) }
    var dbMoving by remember { mutableStateOf(false) }
    var dbProgress by remember { mutableStateOf(0) }
    var dbEstimate by remember { mutableStateOf(0L) }

    fun refresh() {
        info = StorageManager.info(context)
        usage = StorageManager.folderUsage(context)
        location = StorageManager.exportsLocation(context)
        bigChosen = StorageManager.bigStorageChosen(context)
        bigLocation = StorageManager.bigStorageLocation(context)
        removedAt = StorageManager.sdRemovedAt(context)
        latestBackup = StorageMigration.latestFullBackup(context)
        lastAutoAt = StorageManager.lastAutoBackupAt(context)
        lastAutoErrorAt = StorageManager.lastAutoBackupErrorAt(context)
        fullMigrationAt = StorageManager.fullMigrationAt(context)
        dbLocationChoice = DatabaseLocation.location(context)
        dbLastMove = DatabaseLocation.lastMoveAt(context)
        dbMissing = DatabaseMover.sdDatabaseMissing(context)
    }

    fun launchDbMove(toSd: Boolean) {
        if (busy || dbMoving || blocked()) return
        busy = true
        dbMoving = true
        dbProgress = 0
        message = ""
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { DatabaseMover.totalDatabaseBytes(context) }
            dbEstimate = DatabaseMover.estimateSeconds(bytes)
            val result = withContext(Dispatchers.IO) {
                val onProgress: (DatabaseMover.Progress) -> Unit = { p ->
                    scope.launch { dbProgress = p.percent }
                }
                if (toSd) DatabaseMover.moveDatabaseToSd(context, onProgress)
                else DatabaseMover.moveDatabaseToInternal(context, onProgress)
            }
            message = if (result.ok) {
                context.getString(
                    if (toSd) R.string.finstore_db_move_done_sd else R.string.finstore_db_move_done_internal,
                    StorageManager.formatBytes(result.bytes),
                    result.movedFiles
                )
            } else {
                context.getString(R.string.finstore_db_move_failed, dbErrorLabel(context, result.error))
            }
            dbMoving = false
            dbProgress = 0
            dbEstimate = 0L
            busy = false
            refresh()
        }
    }

    fun launchBackup() {
        if (busy || blocked()) return
        busy = true
        message = ""
        progress = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                StorageMigration.backupAllToSd(
                    context,
                    password = backupPassword.takeIf { it.isNotBlank() },
                    onBeforeClose = { runCatching { OrhunApp.database.close() } },
                    onAfterOpen = { OrhunApp.initDatabase(context) },
                    onProgress = { p -> scope.launch { progress = p } }
                )
            }
            message = if (result.ok) {
                context.getString(R.string.storage3_backup_done, result.file?.name.orEmpty(), StorageManager.formatBytes(result.bytes))
            } else {
                context.getString(R.string.storage3_backup_failed, result.error.ifBlank { "?" })
            }
            progress = ""
            busy = false
            refresh()
        }
    }

    fun launchRestore(infoBackup: StorageMigration.FullBackupInfo) {
        if (busy || blocked()) return
        busy = true
        message = ""
        progress = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                StorageMigration.restoreAllFromSd(
                    context,
                    infoBackup.file,
                    password = backupPassword.takeIf { it.isNotBlank() },
                    onProgress = { p -> scope.launch { progress = p } }
                )
            }
            message = when {
                !result.ok -> context.getString(R.string.storage3_restore_failed, result.error.ifBlank { "?" })
                result.pendingRestart -> context.getString(R.string.storage3_restore_pending)
                else -> context.getString(R.string.storage3_restore_done, result.fileCount)
            }
            progress = ""
            busy = false
            refresh()
        }
    }

    fun launchMigrate() {
        if (busy || blocked()) return
        busy = true
        message = ""
        progress = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                StorageMigration.migrateAllToSd(
                    context,
                    onBeforeClose = { runCatching { OrhunApp.database.close() } },
                    onAfterOpen = { OrhunApp.initDatabase(context) },
                    onProgress = { p -> scope.launch { progress = p } }
                )
            }
            message = if (result.ok) {
                context.getString(
                    R.string.storage3_migrate_done,
                    StorageManager.formatBytes(result.bytesCopied),
                    result.backupFile?.name.orEmpty()
                )
            } else {
                context.getString(R.string.storage3_migrate_failed, result.error.ifBlank { "?" })
            }
            progress = ""
            busy = false
            refresh()
        }
    }

    fun launchCompress() {
        if (busy || blocked()) return
        busy = true
        message = ""
        progress = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) { StorageMigration.compressSdBackups(context) }
            message = when {
                !result.ok && result.filesCompressed == 0 ->
                    context.getString(R.string.storage3_compress_failed, result.error.ifBlank { "?" })
                result.filesCompressed == 0 -> context.getString(R.string.storage3_compress_none)
                else -> context.getString(
                    R.string.storage3_compress_done,
                    result.filesCompressed,
                    StorageManager.formatBytes(result.savedBytes)
                )
            }
            busy = false
            refresh()
        }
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

            // ----- Base de données active (interne ou carte SD) -----
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.finstore_db_section_title),
                style = MaterialTheme.typography.labelLarge
            )
            if (dbMissing) {
                Spacer(modifier = Modifier.height(4.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Text(
                        text = stringResource(R.string.finstore_db_location_sd_missing),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    if (dbLocationChoice == DatabaseLocation.SD) R.string.finstore_db_location_sd
                    else R.string.finstore_db_location_internal
                ),
                style = MaterialTheme.typography.bodySmall
            )
            if (dbLastMove > 0L) {
                Text(
                    text = stringResource(R.string.finstore_db_last_move, formatRemovedDate(dbLastMove)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { launchDbMove(toSd = true) },
                    enabled = !busy && !dbMoving && info.hasSd && dbLocationChoice != DatabaseLocation.SD
                ) {
                    Text(stringResource(R.string.finstore_db_move_to_sd))
                }
                OutlinedButton(
                    onClick = { launchDbMove(toSd = false) },
                    enabled = !busy && !dbMoving && dbLocationChoice == DatabaseLocation.SD
                ) {
                    Text(stringResource(R.string.finstore_db_move_to_internal))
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

            // ----- Sauvegarde complète, restauration, migration, compression -----
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.storage3_section_title),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = latestBackup?.let { b ->
                    stringResource(
                        R.string.storage3_latest,
                        b.name,
                        formatRemovedDate(b.modifiedAt),
                        StorageManager.formatBytes(b.sizeBytes)
                    )
                } ?: stringResource(R.string.storage3_latest_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (fullMigrationAt > 0L) {
                    stringResource(R.string.storage3_full_status_sd, formatRemovedDate(fullMigrationAt))
                } else {
                    stringResource(R.string.storage3_full_status_internal)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = backupPassword,
                onValueChange = { backupPassword = it },
                label = { Text(stringResource(R.string.storage3_backup_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = { launchBackup() },
                enabled = !busy && info.hasSd,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.storage3_backup_button))
            }
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = { latestBackup?.let { confirmRestore = it } },
                enabled = !busy && info.hasSd && latestBackup != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.storage3_restore_button))
            }
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = { confirmMigrate = true },
                enabled = !busy && info.hasSd,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.storage3_migrate_button))
            }
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = { launchCompress() },
                enabled = !busy && info.hasSd,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.storage3_compress_button))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.storage3_auto_title),
                style = MaterialTheme.typography.labelMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = autoBackupDaysText,
                    onValueChange = { value ->
                        autoBackupDaysText = value.filter { it.isDigit() }.take(2)
                    },
                    label = { Text(stringResource(R.string.storage3_auto_days_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        if (blocked()) return@OutlinedButton
                        val days = (autoBackupDaysText.toIntOrNull() ?: 0).coerceIn(0, StorageMigration.MAX_BACKUP_AGE_DAYS)
                        if (StorageMigration.setAutoBackupDays(context, days)) {
                            autoBackupDaysText = days.toString()
                            message = if (days == 0) {
                                context.getString(R.string.storage3_auto_disabled)
                            } else {
                                context.getString(R.string.storage3_auto_done, days)
                            }
                        }
                        refresh()
                    },
                    enabled = !busy
                ) {
                    Text(stringResource(R.string.storage3_auto_apply))
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.storage3_auto_last,
                    if (lastAutoAt > 0L) formatRemovedDate(lastAutoAt) else stringResource(R.string.storage3_auto_never)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (lastAutoErrorAt > 0L) {
                Text(
                    text = stringResource(R.string.storage3_auto_error, formatRemovedDate(lastAutoErrorAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (progress.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = progress,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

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

    confirmRestore?.let { backup ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text(stringResource(R.string.storage3_restore_confirm_title)) },
            text = {
                Column {
                    Text(
                        stringResource(
                            R.string.storage3_restore_confirm_text,
                            backup.name,
                            formatRemovedDate(backup.modifiedAt),
                            StorageManager.formatBytes(backup.sizeBytes)
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (backup.encrypted) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = backupPassword,
                            onValueChange = { backupPassword = it },
                            label = { Text(stringResource(R.string.storage3_backup_password)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = null
                    launchRestore(backup)
                }) {
                    Text(stringResource(R.string.storage3_restore_confirm_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = null }) {
                    Text(stringResource(R.string.storage3_confirm_cancel))
                }
            }
        )
    }

    if (dbMoving) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.finstore_db_move_running_title)) },
            text = {
                Column {
                    Text(
                        stringResource(
                            R.string.finstore_db_move_progress,
                            dbProgress,
                            DatabaseMover.remainingSeconds(dbEstimate, dbProgress).coerceAtLeast(1L)
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (dbProgress.coerceIn(0, 100)) / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.finstore_db_move_running_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {}
        )
    }

    if (confirmMigrate) {
        AlertDialog(
            onDismissRequest = { confirmMigrate = false },
            title = { Text(stringResource(R.string.storage3_migrate_confirm_title)) },
            text = { Text(stringResource(R.string.storage3_migrate_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmMigrate = false
                    launchMigrate()
                }) {
                    Text(stringResource(R.string.storage3_migrate_confirm_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmMigrate = false }) {
                    Text(stringResource(R.string.storage3_confirm_cancel))
                }
            }
        )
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

private fun dbErrorLabel(context: android.content.Context, code: String): String {
    val res = when (code) {
        DatabaseMover.ERR_MISSING -> R.string.finstore_db_move_missing
        DatabaseMover.ERR_NO_SPACE -> R.string.finstore_db_move_nospace
        DatabaseMover.ERR_INCOGNITO -> R.string.finstore_db_move_incognito
        DatabaseMover.ERR_SD_UNAVAILABLE -> R.string.finstore_db_move_nosd
        DatabaseMover.ERR_REOPEN -> R.string.finstore_db_move_reopen
        DatabaseMover.ERR_VERIFY -> R.string.finstore_db_move_verify
        DatabaseMover.ERR_BUSY -> R.string.finstore_db_move_busy
        else -> R.string.finstore_db_move_copy
    }
    return context.getString(res)
}
