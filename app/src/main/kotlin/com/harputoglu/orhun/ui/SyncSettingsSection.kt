package com.harputoglu.orhun.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SyncDiscovery
import com.harputoglu.orhun.service.SyncManager
import com.harputoglu.orhun.util.SyncClient
import com.harputoglu.orhun.util.SyncProtocol
import com.harputoglu.orhun.util.SyncSnapshots
import kotlinx.coroutines.launch

/**
 * Section « Synchronisation » complète : jeton partagé, activation du serveur local,
 * recherche des appareils Orhun du Wi-Fi, échange bidirectionnel de l'historique et
 * des réglages exportables, acceptation des réglages de l'autre appareil.
 * Bloquée en mode incognito.
 */
@Composable
fun SyncSettingsSection() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val devices by SyncDiscovery.devices.collectAsState()
    val searching by SyncDiscovery.searching.collectAsState()
    val status by SyncManager.status.collectAsState()
    var token by remember { mutableStateOf(prefs.syncToken) }
    var syncEnabled by remember { mutableStateOf(prefs.syncEnabled) }
    var acceptSettings by remember { mutableStateOf(SyncSnapshots.acceptSettings(context)) }
    val incognito = prefs.incognito
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose { SyncDiscovery.stop() }
    }

    fun syncOne(device: SyncDiscovery.FoundDevice, onDone: (Int) -> Unit) {
        if (incognito) return
        scope.launch {
            SyncManager.setBusy(true)
            val result = SyncClient.exchange(context, device.host, device.port, acceptSettings)
            if (result.ok) {
                val message = context.getString(
                    R.string.sync2_done_detail,
                    device.name,
                    result.merge.total,
                    result.merge.settingsApplied
                )
                SyncManager.report(message, result.merge.total)
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                onDone(result.merge.total)
            } else {
                val detail = result.message.ifBlank { context.getString(R.string.sync2_unknown_error) }
                val message = context.getString(R.string.sync2_failed_detail, device.name, detail)
                SyncManager.report(message)
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                onDone(0)
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.sync2_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.sync2_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (incognito) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.sync2_incognito_blocked),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            // Jeton partagé
            Text(
                text = stringResource(R.string.sync2_token_label),
                style = MaterialTheme.typography.labelLarge
            )
            OutlinedTextField(
                value = token,
                onValueChange = { value ->
                    if (!incognito) {
                        token = value.trim().take(SyncProtocol.MAX_TOKEN_LENGTH)
                        prefs.syncToken = token
                    }
                },
                label = { Text(stringResource(R.string.sync2_token_field)) },
                singleLine = true,
                enabled = !incognito,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = stringResource(R.string.sync2_token_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        runCatching { cm?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.sync2_title), token)) }
                        Toast.makeText(context, R.string.sync2_copied, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.sync2_copy_token))
                }
                OutlinedButton(
                    onClick = {
                        if (!incognito) {
                            prefs.syncToken = SyncProtocol.generateToken()
                            token = prefs.syncToken
                        }
                    },
                    enabled = !incognito
                ) {
                    Text(stringResource(R.string.sync2_new_token))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            // Activation du serveur
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.sync2_enable),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = syncEnabled,
                    enabled = !incognito,
                    onCheckedChange = { value ->
                        if (!incognito) {
                            syncEnabled = value
                            prefs.syncEnabled = value
                            if (value) SyncManager.start(context) else SyncManager.stop()
                        }
                    }
                )
            }
            Text(
                text = stringResource(
                    if (status.running) R.string.sync2_server_on else R.string.sync2_server_off
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))

            // Recherche des appareils
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (!incognito) {
                            if (searching) SyncDiscovery.stop() else SyncDiscovery.start(context)
                        }
                    },
                    enabled = !incognito
                ) {
                    Text(
                        stringResource(
                            if (searching) R.string.sync2_discovery_stop else R.string.sync2_discovery_start
                        )
                    )
                }
                Button(
                    onClick = {
                        if (!incognito && devices.isNotEmpty() && !status.busy) {
                            scope.launch {
                                var total = 0
                                for (device in devices) {
                                    SyncManager.setBusy(true)
                                    val result = SyncClient.exchange(context, device.host, device.port, acceptSettings)
                                    if (result.ok) total += result.merge.total
                                    else {
                                        val message = context.getString(
                                            R.string.sync2_failed_detail,
                                            device.name,
                                            result.message.ifBlank { context.getString(R.string.sync2_unknown_error) }
                                        )
                                        SyncManager.report(message)
                                        total += 0
                                    }
                                }
                                SyncManager.report(context.getString(R.string.sync2_all_done, total), total)
                            }
                        }
                    },
                    enabled = !incognito && devices.isNotEmpty() && !status.busy
                ) {
                    Text(stringResource(R.string.sync2_sync_all))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.sync2_discovery_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (devices.isEmpty()) {
                Text(
                    text = stringResource(
                        if (searching) R.string.sync2_no_device_searching else R.string.sync2_no_device
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                devices.forEach { device ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(device.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${device.host}:${device.port}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { if (!status.busy) syncOne(device) { } },
                            enabled = !incognito && !status.busy
                        ) {
                            Text(stringResource(R.string.sync2_sync_one))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = acceptSettings,
                    enabled = !incognito,
                    onCheckedChange = { value ->
                        if (!incognito) {
                            acceptSettings = value
                            SyncSnapshots.setAcceptSettings(context, value)
                        }
                    }
                )
                Text(
                    text = stringResource(R.string.sync2_accept_settings),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (status.busy) {
                    stringResource(R.string.sync2_busy)
                } else if (status.lastMessage.isNotBlank()) {
                    status.lastMessage
                } else {
                    stringResource(R.string.sync2_ready)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (status.busy) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
