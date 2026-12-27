package com.harputoglu.orhun.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.TvNotificationOverlay
import com.harputoglu.orhun.util.HabitStore

/** Réglages IA en ligne, habitudes et notifications TV, séparés et expliqués simplement. */
@Composable
fun SimpleAiExtrasPanel(context: Context, prefs: UserPreferences, onChanged: () -> Unit = {}) {
    OnlineAiCard(context, prefs, onChanged)
    Spacer(modifier = Modifier.height(8.dp))
    HabitsCard(context, prefs)
    Spacer(modifier = Modifier.height(8.dp))
    TvNotificationsCard(context, prefs)
}

@Composable
private fun OnlineAiCard(context: Context, prefs: UserPreferences, onChanged: () -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    var fallback by remember { mutableStateOf(OnlineLlm.isEnabled(context)) }
    var onlineFirst by remember { mutableStateOf(OnlineLlm.isOnlineFirst(context)) }
    var allowLocalHttp by remember { mutableStateOf(OnlineLlm.isLocalHttpAllowed(context)) }
    var showAccounts by remember { mutableStateOf(false) }
    val configured = remember(version) { OnlineLlm.configuredServices(context) }
    val selectedId = remember(version) { OnlineLlm.selectedServiceId(context) }
    val currentLabel = if (
        selectedId == OnlineLlm.AUTO_ID || selectedId.isBlank() ||
        configured.none { it.id == selectedId }
    ) {
        stringResource(R.string.online_auto)
    } else {
        configured.firstOrNull { it.id == selectedId }?.label ?: stringResource(R.string.online_auto)
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.online_simple_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.online_simple_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.online_simple_enable),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = fallback,
                    onCheckedChange = { checked ->
                        if (!prefs.incognito) {
                            fallback = checked
                            OnlineLlm.setFallbackEnabled(context, checked)
                            onChanged()
                        }
                    },
                    enabled = !prefs.incognito
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.online_simple_first),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = onlineFirst,
                    onCheckedChange = { checked ->
                        if (!prefs.incognito) {
                            onlineFirst = checked
                            OnlineLlm.setOnlineFirst(context, checked)
                            onChanged()
                        }
                    },
                    enabled = !prefs.incognito && fallback
                )
            }
            Text(
                text = stringResource(R.string.online_simple_first_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.online_allow_http),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = allowLocalHttp,
                    onCheckedChange = { checked ->
                        if (!prefs.incognito) {
                            allowLocalHttp = checked
                            OnlineLlm.setAllowLocalHttp(context, checked)
                            onChanged()
                        }
                    },
                    enabled = !prefs.incognito
                )
            }
            Text(
                text = stringResource(R.string.online_allow_http_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.online_accounts_current, currentLabel),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = { showAccounts = true }, enabled = !prefs.incognito) {
                Text(stringResource(R.string.online_accounts_title))
            }
        }
    }

    if (showAccounts) {
        Dialog(
            onDismissRequest = {
                showAccounts = false
                version++
                onChanged()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            OnlineAccountsScreen(
                prefs = prefs,
                onClose = {
                    showAccounts = false
                    version++
                    onChanged()
                },
                onChanged = {
                    version++
                    onChanged()
                }
            )
        }
    }
}

@Composable
private fun HabitsCard(context: Context, prefs: UserPreferences) {
    var habits by remember { mutableStateOf(HabitStore.isEnabled(context)) }
    var message by remember { mutableStateOf("") }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.habits_simple_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.habits_simple_enable),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = habits,
                    onCheckedChange = { checked ->
                        if (prefs.incognito) {
                            message = context.getString(R.string.finsearch_blocked)
                        } else {
                            habits = checked
                            HabitStore.setEnabled(context, checked)
                            message = context.getString(R.string.finsearch_saved)
                        }
                    },
                    enabled = !prefs.incognito
                )
            }
            Text(
                text = stringResource(R.string.habits_simple_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = {
                    if (prefs.incognito) {
                        message = context.getString(R.string.finsearch_blocked)
                    } else {
                        HabitStore.clear(context)
                        message = context.getString(R.string.habits_simple_cleared)
                    }
                },
                enabled = !prefs.incognito
            ) {
                Text(stringResource(R.string.habits_simple_clear))
            }
            if (message.isNotBlank()) {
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
private fun TvNotificationsCard(context: Context, prefs: UserPreferences) {
    val isTv = remember { TvNotificationOverlay.isTelevision(context) }
    var enabled by remember { mutableStateOf(TvNotificationOverlay.isEnabled(context)) }
    var message by remember { mutableStateOf("") }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.tv_simple_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (!isTv) {
                Text(
                    text = stringResource(R.string.tv_simple_not_tv),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.tv_simple_enable),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { checked ->
                            if (prefs.incognito) {
                                message = context.getString(R.string.finsearch_blocked)
                            } else {
                                enabled = checked
                                TvNotificationOverlay.setEnabled(context, checked)
                                message = context.getString(R.string.finsearch_saved)
                            }
                        },
                        enabled = !prefs.incognito
                    )
                }
                Text(
                    text = stringResource(R.string.tv_simple_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (message.isNotBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
