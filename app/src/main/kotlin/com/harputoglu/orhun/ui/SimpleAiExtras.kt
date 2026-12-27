package com.harputoglu.orhun.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.OnlineService
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.TvNotificationOverlay
import com.harputoglu.orhun.util.HabitStore
import kotlinx.coroutines.launch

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
    val initialSelected = remember {
        val selected = OnlineLlm.selectedServiceId(context)
        when {
            selected.isNotBlank() && selected != OnlineLlm.AUTO_ID && OnlineLlm.preset(selected) != null -> selected
            else -> OnlineLlm.configuredServices(context).firstOrNull()?.id ?: "qwen"
        }
    }
    var services by remember {
        mutableStateOf(OnlineLlm.loadServices(context).associateBy { it.id })
    }
    var providerId by remember { mutableStateOf(initialSelected) }
    var fallback by remember { mutableStateOf(OnlineLlm.isEnabled(context)) }
    var onlineFirst by remember { mutableStateOf(OnlineLlm.isOnlineFirst(context)) }
    var allowLocalHttp by remember { mutableStateOf(OnlineLlm.isLocalHttpAllowed(context)) }
    var advanced by remember { mutableStateOf(false) }
    var providerMenu by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelsMenu by remember { mutableStateOf(false) }
    var modelsBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun baseFor(id: String): OnlineService {
        val def = OnlineLlm.defaultService(id)
        val saved = services[id] ?: return def
        return OnlineLlm.normalizeService(saved)
    }
    val current = baseFor(providerId)
    val preset = OnlineLlm.preset(providerId)
    fun update(transform: (OnlineService) -> OnlineService) {
        services = services + (providerId to transform(baseFor(providerId)))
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
                Switch(checked = fallback, onCheckedChange = { fallback = it }, enabled = !prefs.incognito)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.online_simple_first),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = onlineFirst,
                    onCheckedChange = { onlineFirst = it },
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
                Switch(checked = allowLocalHttp, onCheckedChange = { allowLocalHttp = it }, enabled = !prefs.incognito)
            }
            Text(
                text = stringResource(R.string.online_allow_http_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.online_simple_provider),
                    style = MaterialTheme.typography.labelMedium
                )
                Box {
                    TextButton(
                        onClick = { providerMenu = true },
                        enabled = !prefs.incognito
                    ) {
                        Text(current.label.ifBlank { stringResource(R.string.online_simple_custom) })
                    }
                    DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                        OnlineLlm.PRESETS.forEach { provider ->
                            DropdownMenuItem(
                                text = { Text(provider.label) },
                                onClick = {
                                    providerMenu = false
                                    val def = OnlineLlm.defaultService(provider.id)
                                    if (provider.id != "custom") {
                                        val saved = services[provider.id]
                                        if (saved != null) {
                                            services = services + (provider.id to saved.copy(
                                                label = def.label,
                                                endpoint = def.endpoint,
                                                model = def.model
                                            ))
                                        }
                                    }
                                    providerId = provider.id
                                    advanced = false
                                    message = ""
                                    models = emptyList()
                                    modelsMenu = false
                                    modelsBusy = false
                                }
                            )
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.online_simple_key_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = current.apiKey,
                onValueChange = { value -> update { it.copy(apiKey = value.trim().take(300)) } },
                label = { Text(stringResource(R.string.online_simple_key)) },
                singleLine = true,
                enabled = !prefs.incognito,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = current.endpoint,
                onValueChange = { value -> update { it.copy(endpoint = value.take(200)) } },
                label = { Text(stringResource(R.string.finsearch_online_url)) },
                singleLine = true,
                enabled = !prefs.incognito && (advanced || providerId == "custom"),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = current.model,
                    onValueChange = { value -> update { it.copy(model = value.take(120)) } },
                    label = { Text(stringResource(R.string.finsearch_online_model)) },
                    singleLine = true,
                    enabled = !prefs.incognito,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Box {
                    TextButton(
                        onClick = {
                            when {
                                prefs.incognito -> message = context.getString(R.string.finsearch_blocked)
                                preset?.requiresKey == true && current.apiKey.isBlank() ->
                                    message = context.getString(R.string.online_service_key_needed)
                                !OnlineLlm.isUrlAllowed(current.endpoint, allowLocalHttp) ->
                                    message = context.getString(R.string.online_http_blocked)
                                !OnlineLlm.canUseInternet(context, prefs) ->
                                    message = context.getString(R.string.finsearch_online_failed)
                                else -> {
                                    modelsBusy = true
                                    message = ""
                                    scope.launch {
                                        val res = OnlineLlm.listModels(context, current)
                                        modelsBusy = false
                                        res.onSuccess { list ->
                                            models = list
                                            modelsMenu = true
                                        }.onFailure {
                                            models = emptyList()
                                            message = context.getString(R.string.finsearch_online_failed)
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !prefs.incognito && !modelsBusy
                    ) {
                        if (modelsBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(stringResource(R.string.online_choose_model))
                        }
                    }
                    DropdownMenu(expanded = modelsMenu, onDismissRequest = { modelsMenu = false }) {
                        models.forEach { modelId ->
                            DropdownMenuItem(
                                text = { Text(modelId) },
                                onClick = {
                                    update { it.copy(model = modelId) }
                                    modelsMenu = false
                                    message = ""
                                }
                            )
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (providerId != "custom") {
                    TextButton(onClick = { advanced = !advanced }, enabled = !prefs.incognito) {
                        Text(
                            if (advanced) stringResource(R.string.online_simple_advanced_hide)
                            else stringResource(R.string.online_simple_advanced)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(onClick = {
                    if (prefs.incognito) {
                        message = context.getString(R.string.finsearch_blocked)
                        return@Button
                    }
                    val merged = services.toMutableMap()
                    merged[providerId] = current
                    val saved = OnlineLlm.PRESETS.mapNotNull { p ->
                        val s = merged[p.id] ?: return@mapNotNull null
                        val fixed = OnlineLlm.normalizeService(s).copy(apiKey = s.apiKey.trim())
                        if (OnlineLlm.endpointUrl(fixed.endpoint).isEmpty() || fixed.model.isBlank()) {
                            return@mapNotNull null
                        }
                        if (p.requiresKey && fixed.apiKey.isBlank()) return@mapNotNull null
                        fixed
                    }
                    val chosen = saved.firstOrNull { it.id == providerId }
                    if (chosen == null) {
                        message = if (preset?.requiresKey == true && current.apiKey.isBlank()) {
                            context.getString(R.string.online_service_key_needed)
                        } else {
                            context.getString(R.string.finsearch_online_unconfigured)
                        }
                        return@Button
                    }
                    if (!OnlineLlm.isUrlAllowed(chosen.endpoint, allowLocalHttp)) {
                        message = context.getString(R.string.online_http_blocked)
                        return@Button
                    }
                    OnlineLlm.setAllowLocalHttp(context, allowLocalHttp)
                    val previous = OnlineLlm.selectedServiceId(context)
                    val nextSelection = when {
                        previous == OnlineLlm.AUTO_ID || previous.isBlank() -> OnlineLlm.AUTO_ID
                        saved.any { it.id == previous } -> previous
                        else -> OnlineLlm.AUTO_ID
                    }
                    if (!OnlineLlm.saveServices(context, saved, nextSelection)) {
                        message = context.getString(R.string.finsearch_save_failed)
                        return@Button
                    }
                    OnlineLlm.setFallbackEnabled(context, fallback)
                    OnlineLlm.setOnlineFirst(context, onlineFirst)
                    services = saved.associateBy { it.id }
                    message = context.getString(R.string.finsearch_saved)
                    onChanged()
                }) {
                    Text(stringResource(R.string.finsearch_save))
                }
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
