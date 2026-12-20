package com.harputoglu.orhun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.ActionLogEntity
import com.harputoglu.orhun.data.local.entity.AppPermissionEntity
import com.harputoglu.orhun.data.local.entity.ProfileEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.AppPermissionGate
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ProfileScreenData(
    val profiles: List<ProfileEntity>,
    val activeId: Long,
    val incognito: Boolean,
    val permissions: List<AppPermissionEntity>,
    val logs: List<ActionLogEntity>
)

@Composable
private fun kindLabel(kind: String): String = when (kind) {
    ProfileStore.KIND_MAIN -> stringResource(R.string.profiles_kind_main)
    ProfileStore.KIND_GUEST -> stringResource(R.string.profiles_kind_guest)
    ProfileStore.KIND_CHILD -> stringResource(R.string.profiles_kind_child)
    else -> stringResource(R.string.profiles_kind_custom)
}

@Composable
private fun decisionLabel(decision: String): String = when (decision) {
    UserPreferences.PERMISSION_ALLOW -> stringResource(R.string.appperm_decision_allow)
    UserPreferences.PERMISSION_DENY -> stringResource(R.string.appperm_decision_deny)
    UserPreferences.PERMISSION_ONCE -> stringResource(R.string.appperm_decision_once)
    else -> stringResource(R.string.appperm_decision_ask)
}

/**
 * Écran Profils : profils utilisateur, mode incognito, permissions par application
 * et journal des actions.
 */
@Composable
fun ProfileScreen() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()

    var refreshKey by remember { mutableIntStateOf(0) }
    var profiles by remember { mutableStateOf<List<ProfileEntity>>(emptyList()) }
    var activeId by remember { mutableLongStateOf(prefs.activeProfileId) }
    var incognito by remember { mutableStateOf(prefs.incognito) }
    var autoCloseText by remember { mutableStateOf(prefs.incognitoAutoCloseMinutes.toString()) }
    var permissions by remember { mutableStateOf<List<AppPermissionEntity>>(emptyList()) }
    var logs by remember { mutableStateOf<List<ActionLogEntity>>(emptyList()) }
    var newName by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf(ProfileStore.KIND_CUSTOM) }
    var newAiName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    fun reload() {
        refreshKey++
    }

    LaunchedEffect(refreshKey) {
        val data = withContext(Dispatchers.IO) {
            ProfileStore.ensureDefault(prefs)
            ProfileScreenData(
                profiles = ProfileStore.list(),
                activeId = prefs.activeProfileId,
                incognito = prefs.incognito,
                permissions = AppPermissionGate.list(),
                logs = ActionLogger.recent(100)
            )
        }
        profiles = data.profiles
        activeId = data.activeId
        incognito = data.incognito
        permissions = data.permissions
        logs = data.logs
        autoCloseText = prefs.incognitoAutoCloseMinutes.toString()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.profiles_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        message?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        // ----- Profils utilisateur -----
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.profiles_section),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.profiles_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (profiles.isEmpty()) {
                    Text(stringResource(R.string.profiles_empty), style = MaterialTheme.typography.bodySmall)
                }
                profiles.forEach { profile ->
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = kindLabel(profile.kind) +
                                        if (profile.id == activeId) " · " + stringResource(R.string.profiles_active) else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (profile.id == activeId) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (profile.id != activeId) {
                                TextButton(onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            ProfileStore.switchTo(context, prefs, profile)
                                        }
                                        message = context.getString(R.string.profiles_switched)
                                        reload()
                                    }
                                }) {
                                    Text(stringResource(R.string.profiles_select))
                                }
                            }
                            if (profile.kind != ProfileStore.KIND_MAIN) {
                                TextButton(onClick = {
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            ProfileStore.delete(profile, prefs)
                                        }
                                        message = context.getString(
                                            if (ok) R.string.profiles_deleted else R.string.profiles_main_protected
                                        )
                                        reload()
                                    }
                                }) {
                                    Text(stringResource(R.string.profiles_delete))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(40) },
                    label = { Text(stringResource(R.string.profiles_new_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = newKind == ProfileStore.KIND_CUSTOM,
                        onClick = { newKind = ProfileStore.KIND_CUSTOM },
                        label = { Text(stringResource(R.string.profiles_kind_custom)) }
                    )
                    FilterChip(
                        selected = newKind == ProfileStore.KIND_CHILD,
                        onClick = { newKind = ProfileStore.KIND_CHILD },
                        label = { Text(stringResource(R.string.profiles_kind_child)) }
                    )
                }
                if (newKind == ProfileStore.KIND_CHILD) {
                    Text(
                        text = stringResource(R.string.profiles_child_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedTextField(
                    value = newAiName,
                    onValueChange = { newAiName = it.take(24) },
                    label = { Text(stringResource(R.string.profiles_new_ai_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val name = newName.trim()
                        if (name.isEmpty()) {
                            message = context.getString(R.string.profiles_name_required)
                        } else {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    ProfileStore.create(
                                        name = name,
                                        kind = newKind,
                                        aiName = newAiName.trim().ifEmpty { "Orhun" },
                                        personality = prefs.aiPersonality,
                                        language = prefs.uiLanguage,
                                        theme = prefs.appTheme
                                    )
                                }
                                newName = ""
                                newAiName = ""
                                newKind = ProfileStore.KIND_CUSTOM
                                message = context.getString(R.string.profiles_created)
                                reload()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.profiles_create))
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.profiles_guest_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val inGuest = profiles.any { it.id == activeId && it.kind == ProfileStore.KIND_GUEST }
                if (inGuest) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    ProfileStore.exitGuest(context, prefs)
                                }
                                message = context.getString(R.string.profiles_guest_exited)
                                reload()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.profiles_exit_guest))
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    ProfileStore.enterGuest(context, prefs)
                                }
                                message = context.getString(R.string.profiles_guest_entered)
                                reload()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.profiles_enter_guest))
                    }
                }
            }
        }

        // ----- Mode incognito -----
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.incognito_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.incognito_toggle),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = incognito,
                        onCheckedChange = { checked ->
                            if (checked) IncognitoManager.start(prefs) else IncognitoManager.stop(prefs)
                            incognito = prefs.incognito
                        }
                    )
                }
                Text(
                    text = stringResource(
                        if (incognito) R.string.incognito_on_note else R.string.incognito_off_note
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (incognito) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.incognito_restriction_history) + "\n" +
                        stringResource(R.string.incognito_restriction_no_net) + "\n" +
                        stringResource(R.string.incognito_restriction_no_apps) + "\n" +
                        stringResource(R.string.incognito_restriction_no_docs) + "\n" +
                        stringResource(R.string.incognito_restriction_no_learn),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = autoCloseText,
                        onValueChange = { value ->
                            autoCloseText = value.filter { it.isDigit() }.take(3)
                        },
                        label = { Text(stringResource(R.string.incognito_auto_close)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val minutes = (autoCloseText.toIntOrNull() ?: 5).coerceIn(0, 120)
                        prefs.incognitoAutoCloseMinutes = minutes
                        autoCloseText = minutes.toString()
                        message = context.getString(R.string.incognito_auto_saved)
                    }) {
                        Text(stringResource(R.string.incognito_save))
                    }
                }
                Button(
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                IncognitoManager.panic(context, prefs)
                            }
                            incognito = prefs.incognito
                            message = context.getString(R.string.incognito_panic_done)
                            reload()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.incognito_panic))
                }
            }
        }

        // ----- Permissions par application -----
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.appperm_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.appperm_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (permissions.isEmpty()) {
                    Text(stringResource(R.string.appperm_empty), style = MaterialTheme.typography.bodySmall)
                }
                permissions.forEach { perm ->
                    Column {
                        Text(
                            text = perm.label.ifBlank { perm.packageName },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = perm.packageName + " · " + decisionLabel(perm.decision),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        AppPermissionGate.setDecision(
                                            perm.packageName, perm.label, UserPreferences.PERMISSION_ALLOW
                                        )
                                    }
                                    reload()
                                }
                            }) { Text(stringResource(R.string.appperm_allow)) }
                            TextButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        AppPermissionGate.setDecision(
                                            perm.packageName, perm.label, UserPreferences.PERMISSION_DENY
                                        )
                                    }
                                    reload()
                                }
                            }) { Text(stringResource(R.string.appperm_deny)) }
                            TextButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        AppPermissionGate.setDecision(
                                            perm.packageName, perm.label, UserPreferences.PERMISSION_ONCE
                                        )
                                    }
                                    reload()
                                }
                            }) { Text(stringResource(R.string.appperm_once)) }
                            TextButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        AppPermissionGate.revoke(perm.packageName)
                                    }
                                    reload()
                                }
                            }) { Text(stringResource(R.string.appperm_revoke)) }
                        }
                    }
                }
                if (permissions.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    AppPermissionGate.revokeAll()
                                }
                                message = context.getString(R.string.appperm_revoked_all)
                                reload()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.appperm_revoke_all))
                    }
                }
            }
        }

        // ----- Journal des actions -----
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.actlog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (logs.isEmpty()) {
                    Text(stringResource(R.string.actlog_empty), style = MaterialTheme.typography.bodySmall)
                }
                logs.forEach { entry ->
                    Text(
                        text = ActionLogger.format(entry),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (logs.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    ActionLogger.clear()
                                }
                                message = context.getString(R.string.actlog_cleared)
                                reload()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.actlog_clear))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
