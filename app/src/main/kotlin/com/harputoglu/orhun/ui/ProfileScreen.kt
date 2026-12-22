package com.harputoglu.orhun.ui

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.ActionLogEntity
import com.harputoglu.orhun.data.local.entity.AppPermissionEntity
import com.harputoglu.orhun.data.local.entity.ProfileEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.AppPermissionGate
import com.harputoglu.orhun.util.AvatarCatalog
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.IncognitoWriteGate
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

/** Action en attente de vérification du code PIN d'un profil. */
private sealed interface PinAction {
    data class Switch(val profile: ProfileEntity) : PinAction
    data object ExitGuest : PinAction
}

private val PERSONALITY_KEYS = listOf(
    UserPreferences.PERSONALITY_FRIEND,
    UserPreferences.PERSONALITY_PRO,
    UserPreferences.PERSONALITY_HUMOR,
    UserPreferences.PERSONALITY_COACH,
    UserPreferences.PERSONALITY_EXPERT,
    UserPreferences.PERSONALITY_MINIMAL,
    UserPreferences.PERSONALITY_TEACHER,
    UserPreferences.PERSONALITY_EMPATHETIC,
    UserPreferences.PERSONALITY_CREATIVE
)

private val LANGUAGES = listOf("fr" to "Français", "en" to "English", "tr" to "Türkçe")
private val THEMES = listOf(
    UserPreferences.THEME_SYSTEM to R.string.profiles_theme_system,
    UserPreferences.THEME_LIGHT to R.string.profiles_theme_light,
    UserPreferences.THEME_DARK to R.string.profiles_theme_dark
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
 * Écran Profils : profils utilisateur (édition, code PIN, limite enfant), mode incognito,
 * permissions par application et journal des actions.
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
    var newAvatar by remember { mutableStateOf(AvatarCatalog.DEFAULT_ID) }
    var newAvatarTouched by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var editingId by remember { mutableLongStateOf(0L) }

    // Propose un avatar libre pour chaque nouveau profil.
    LaunchedEffect(profiles) {
        if (!newAvatarTouched) newAvatar = AvatarCatalog.suggestFor(profiles.map { it.avatarId })
    }
    var pinAction by remember { mutableStateOf<PinAction?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }

    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)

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

    fun doSwitch(profile: ProfileEntity, verified: Boolean) {
        scope.launch {
            if (blocked()) {
                message = context.getString(R.string.incognito_write_blocked)
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                ProfileStore.switchTo(
                    context, prefs, profile,
                    pinVerified = verified, patternVerified = verified
                )
            }
            message = context.getString(if (ok) R.string.profiles_switched else R.string.profiles_need_pin)
            editingId = 0L
            reload()
        }
    }

    fun doExitGuest(verified: Boolean) {
        scope.launch {
            if (blocked()) {
                message = context.getString(R.string.incognito_write_blocked)
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                ProfileStore.exitGuest(
                    context, prefs,
                    pinVerified = verified, patternVerified = verified
                )
            }
            message = context.getString(
                if (ok) R.string.profiles_guest_exited else R.string.profiles_guest_exit_locked
            )
            reload()
        }
    }

    fun completePinAction(action: PinAction) {
        pinAction = null
        pinError = null
        when (action) {
            is PinAction.Switch -> doSwitch(action.profile, verified = true)
            PinAction.ExitGuest -> doExitGuest(verified = true)
        }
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
                Text(
                    text = stringResource(R.string.profiles_data_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.sec2_core_profiles_isolated_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (profiles.isEmpty()) {
                    Text(stringResource(R.string.profiles_empty), style = MaterialTheme.typography.bodySmall)
                }
                profiles.forEach { profile ->
                    val isActive = profile.id == activeId
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(AvatarCatalog.drawableFor(profile.avatarId)),
                                contentDescription = stringResource(AvatarCatalog.labelFor(profile.avatarId)),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(42.dp)
                                    .clip(CircleShape)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name +
                                        if (ProfileStore.hasLock(profile)) " · " + stringResource(R.string.profiles_locked) else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val activeLabel = stringResource(R.string.profiles_active).takeIf { isActive }
                                val limitLabel = if (profile.kind == ProfileStore.KIND_CHILD && profile.dailyLimitMinutes > 0) {
                                    stringResource(R.string.profiles_child_limit_short, profile.dailyLimitMinutes)
                                } else null
                                Text(
                                    text = listOfNotNull(kindLabel(profile.kind), activeLabel, limitLabel).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (!isActive) {
                                TextButton(onClick = {
                                    if (ProfileStore.hasLock(profile)) {
                                        pinError = null
                                        pinAction = PinAction.Switch(profile)
                                    } else {
                                        doSwitch(profile, verified = true)
                                    }
                                }) {
                                    Text(stringResource(R.string.profiles_select))
                                }
                            }
                            TextButton(onClick = {
                                editingId = if (editingId == profile.id) 0L else profile.id
                            }) {
                                Text(stringResource(R.string.profiles_edit))
                            }
                            if (profile.kind != ProfileStore.KIND_MAIN) {
                                TextButton(onClick = {
                                    scope.launch {
                                        if (blocked()) {
                                            message = context.getString(R.string.incognito_write_blocked)
                                            return@launch
                                        }
                                        val ok = withContext(Dispatchers.IO) {
                                            ProfileStore.delete(profile, prefs, context)
                                        }
                                        if (editingId == profile.id) editingId = 0L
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
                        if (editingId == profile.id) {
                            ProfileEditCard(
                                profile = profile,
                                onCancel = { editingId = 0L },
                                onSaved = { msg ->
                                    message = msg
                                    editingId = 0L
                                    reload()
                                }
                            )
                        }
                    }
                }

                val activeProfile = profiles.firstOrNull { it.id == activeId }
                if (activeProfile != null && activeProfile.kind == ProfileStore.KIND_CHILD && activeProfile.dailyLimitMinutes > 0) {
                    val remaining = ProfileStore.remainingChildMinutes(prefs, activeProfile.dailyLimitMinutes)
                    Text(
                        text = if (remaining > 0)
                            stringResource(R.string.profiles_child_remaining, remaining)
                        else stringResource(R.string.profiles_child_limit_reached),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (remaining > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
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
                Text(
                    text = stringResource(R.string.avatar_pick_title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AvatarPicker(
                    selectedId = newAvatar,
                    onSelect = { id ->
                        newAvatar = id
                        newAvatarTouched = true
                    },
                    avatarSize = 52
                )
                Button(
                    onClick = {
                        if (blocked()) {
                            message = context.getString(R.string.incognito_write_blocked)
                            return@Button
                        }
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
                                        theme = prefs.appTheme,
                                        avatarId = newAvatar
                                    )
                                }
                                newName = ""
                                newAiName = ""
                                newKind = ProfileStore.KIND_CUSTOM
                                newAvatarTouched = false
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
                            val main = profiles.firstOrNull { it.kind == ProfileStore.KIND_MAIN }
                            if (main != null && ProfileStore.hasLock(main)) {
                                pinError = null
                                pinAction = PinAction.ExitGuest
                            } else {
                                doExitGuest(verified = true)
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
                                if (blocked()) {
                                    message = context.getString(R.string.incognito_write_blocked)
                                    return@launch
                                }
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
                        stringResource(R.string.incognito_restriction_no_learn) + "\n" +
                        stringResource(R.string.incognito_restriction_ram),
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
                                    if (blocked()) return@launch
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
                                    if (blocked()) return@launch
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
                                    if (blocked()) return@launch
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
                                    if (blocked()) return@launch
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
                                if (blocked()) return@launch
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
                                if (blocked()) return@launch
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

    // ----- Demande du code PIN (changement de profil protégé ou sortie du mode Invité) -----
    val pending = pinAction
    val pendingProfile: ProfileEntity? = when (pending) {
        is PinAction.Switch -> profiles.firstOrNull { it.id == pending.profile.id } ?: pending.profile
        PinAction.ExitGuest -> profiles.firstOrNull { it.kind == ProfileStore.KIND_MAIN }
        null -> null
    }
    if (pending != null && pendingProfile != null) {
        val biometricAvailable = remember { isBiometricAvailable(context) }
        ProfileUnlockDialog(
            title = stringResource(R.string.profiles_pin_title),
            message = if (pending is PinAction.ExitGuest) {
                stringResource(R.string.profiles_guest_exit_locked)
            } else {
                stringResource(R.string.profiles_pin_prompt, pendingProfile.name)
            },
            error = pinError,
            hasPin = ProfileStore.hasPin(pendingProfile),
            hasPattern = ProfileStore.hasPattern(pendingProfile),
            biometricAvailable = biometricAvailable,
            onDismiss = {
                pinAction = null
                pinError = null
            },
            onPinEntered = { pin ->
                if (ProfileStore.verifyProfilePin(pendingProfile, pin)) {
                    completePinAction(pending)
                } else {
                    pinError = context.getString(R.string.profiles_pin_wrong)
                }
            },
            onPatternEntered = { pattern ->
                if (ProfileStore.verifyProfilePattern(pendingProfile, pattern)) {
                    completePinAction(pending)
                } else {
                    pinError = context.getString(R.string.pattern_wrong)
                }
            },
            onBiometric = {
                authenticateWithBiometric(
                    activity = context as? Activity,
                    title = context.getString(R.string.profiles_biometric_title),
                    subtitle = pendingProfile.name,
                    negativeLabel = context.getString(R.string.profiles_cancel),
                    onSuccess = { completePinAction(pending) },
                    onError = {
                        pinError = context.getString(R.string.profiles_biometric_failed)
                    }
                )
            }
        )
    }
}

/**
 * Carte d'édition d'un profil : nom, nom de l'IA, personnalité, langue, thème, mot d'activation,
 * code PIN et limite quotidienne (profil Enfant).
 */
@Composable
private fun ProfileEditCard(
    profile: ProfileEntity,
    onCancel: () -> Unit,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)

    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var aiName by remember(profile.id) { mutableStateOf(profile.aiName) }
    var personality by remember(profile.id) { mutableStateOf(profile.personality) }
    var language by remember(profile.id) { mutableStateOf(profile.language) }
    var theme by remember(profile.id) { mutableStateOf(profile.theme) }
    var wakeWord by remember(profile.id) { mutableStateOf(profile.wakeWord) }
    var avatar by remember(profile.id) { mutableStateOf(AvatarCatalog.normalize(profile.avatarId)) }
    var limitText by remember(profile.id) { mutableStateOf(profile.dailyLimitMinutes.toString()) }
    var pin by remember(profile.id) { mutableStateOf("") }
    var hasPin by remember(profile.id) { mutableStateOf(ProfileStore.hasPin(profile)) }
    var hasPattern by remember(profile.id) { mutableStateOf(ProfileStore.hasPattern(profile)) }
    var showPatternSetup by remember(profile.id) { mutableStateOf(false) }
    var status by remember(profile.id) { mutableStateOf<String?>(null) }
    var statusIsError by remember(profile.id) { mutableStateOf(false) }

    fun showStatus(text: String, error: Boolean = false) {
        status = text
        statusIsError = error
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.profiles_edit_title, profile.name),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        status?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text(stringResource(R.string.profiles_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = aiName,
            onValueChange = { aiName = it.take(24) },
            label = { Text(stringResource(R.string.profiles_ai_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = stringResource(R.string.profiles_personality_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PERSONALITY_KEYS.forEach { key ->
                FilterChip(
                    selected = personality == key,
                    onClick = { personality = key },
                    label = { Text(personalityLabel(key)) }
                )
            }
        }
        Text(
            text = stringResource(R.string.profiles_language_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LANGUAGES.forEach { (code, label) ->
                FilterChip(
                    selected = language == code,
                    onClick = { language = code },
                    label = { Text(label) }
                )
            }
        }
        Text(
            text = stringResource(R.string.profiles_theme_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            THEMES.forEach { (value, label) ->
                FilterChip(
                    selected = theme == value,
                    onClick = { theme = value },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        OutlinedTextField(
            value = wakeWord,
            onValueChange = { wakeWord = it.take(60) },
            label = { Text(stringResource(R.string.profiles_wake_word_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = stringResource(R.string.avatar_pick_title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        AvatarPicker(
            selectedId = avatar,
            onSelect = { avatar = it },
            avatarSize = 52
        )
        if (profile.kind == ProfileStore.KIND_CHILD) {
            Text(
                text = stringResource(R.string.profiles_child_limit_section),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = limitText,
                onValueChange = { value -> limitText = value.filter { it.isDigit() }.take(4) },
                label = { Text(stringResource(R.string.profiles_child_limit_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Button(
            onClick = {
                if (blocked()) {
                    showStatus(context.getString(R.string.incognito_write_blocked), error = true)
                    return@Button
                }
                if (name.trim().isEmpty()) {
                    showStatus(context.getString(R.string.profiles_name_required), error = true)
                } else {
                    scope.launch {
                        val limit = if (profile.kind == ProfileStore.KIND_CHILD) {
                            (limitText.toIntOrNull() ?: 0).coerceIn(0, 1440)
                        } else {
                            profile.dailyLimitMinutes
                        }
                        val updated = withContext(Dispatchers.IO) {
                            val latest = ProfileStore.list().firstOrNull { it.id == profile.id } ?: profile
                            latest.copy(
                                name = name.trim().take(40),
                                aiName = aiName.trim().take(24).ifEmpty { "Orhun" },
                                personality = personality.ifBlank { UserPreferences.PERSONALITY_FRIEND },
                                language = language.ifBlank { "fr" },
                                theme = theme.ifBlank { UserPreferences.THEME_SYSTEM },
                                wakeWord = wakeWord.trim().take(60),
                                dailyLimitMinutes = limit,
                                avatarId = AvatarCatalog.normalize(avatar)
                            ).also { ProfileStore.update(it) }
                        }
                        // Le profil modifié est peut-être le profil actif : appliquer tout de suite.
                        ProfileStore.applyToPrefs(prefs, updated)
                        onSaved(context.getString(R.string.profiles_saved))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.profiles_save))
        }

        // ----- Code PIN -----
        Text(
            text = stringResource(R.string.profiles_pin_section),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.profiles_pin_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = pin,
                onValueChange = { value -> pin = value.filter { it.isDigit() }.take(8) },
                label = { Text(stringResource(R.string.profiles_pin_field)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {
                    if (blocked()) {
                        showStatus(context.getString(R.string.incognito_write_blocked), error = true)
                        return@TextButton
                    }
                    if (pin.length < 4) {
                        showStatus(context.getString(R.string.profiles_pin_too_short), error = true)
                    } else {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                val latest = ProfileStore.list().firstOrNull { it.id == profile.id } ?: profile
                                ProfileStore.setProfilePin(latest, pin)
                            }
                            pin = ""
                            hasPin = true
                            showStatus(context.getString(R.string.profiles_pin_saved))
                        }
                    }
                }
            ) {
                Text(
                    stringResource(
                        if (hasPin) R.string.profiles_pin_change else R.string.profiles_pin_set
                    )
                )
            }
        }
        if (hasPin) {
            TextButton(onClick = {
                scope.launch {
                    if (blocked()) return@launch
                    withContext(Dispatchers.IO) {
                        val latest = ProfileStore.list().firstOrNull { it.id == profile.id } ?: profile
                        ProfileStore.clearProfilePin(latest)
                    }
                    pin = ""
                    hasPin = false
                    showStatus(context.getString(R.string.profiles_pin_removed))
                }
            }) {
                Text(stringResource(R.string.profiles_pin_remove))
            }
        }
        // ----- Motif de verrouillage -----
        Text(
            text = stringResource(R.string.pattern_section),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.pattern_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = {
                if (blocked()) {
                    showStatus(context.getString(R.string.incognito_write_blocked), error = true)
                } else {
                    showPatternSetup = true
                }
            }) {
                Text(
                    stringResource(
                        if (hasPattern) R.string.pattern_change else R.string.pattern_set
                    )
                )
            }
            if (hasPattern) {
                TextButton(onClick = {
                    scope.launch {
                        if (blocked()) return@launch
                        withContext(Dispatchers.IO) {
                            val latest = ProfileStore.list().firstOrNull { it.id == profile.id } ?: profile
                            ProfileStore.clearProfilePattern(latest)
                        }
                        hasPattern = false
                        showStatus(context.getString(R.string.pattern_removed))
                    }
                }) {
                    Text(stringResource(R.string.pattern_remove))
                }
            }
        }
        if (showPatternSetup) {
            PatternSetupDialog(
                onDismiss = { showPatternSetup = false },
                onSaved = { encoded ->
                    scope.launch {
                        if (blocked()) {
                            showPatternSetup = false
                            showStatus(context.getString(R.string.incognito_write_blocked), error = true)
                            return@launch
                        }
                        withContext(Dispatchers.IO) {
                            val latest = ProfileStore.list().firstOrNull { it.id == profile.id } ?: profile
                            ProfileStore.setProfilePattern(latest, encoded)
                        }
                        showPatternSetup = false
                        hasPattern = true
                        showStatus(context.getString(R.string.pattern_saved))
                    }
                }
            )
        }
        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.profiles_cancel))
        }
    }
}
