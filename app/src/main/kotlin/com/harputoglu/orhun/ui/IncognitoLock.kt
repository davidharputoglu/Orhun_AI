package com.harputoglu.orhun.ui

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.tv.LocalTvMode
import com.harputoglu.orhun.ui.tv.tvDpadKeys
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.PatternLockPure
import com.harputoglu.orhun.util.PinLock

/** Clé de préférence (non scopée) du motif de sortie incognito. */
const val KEY_INCOGNITO_PATTERN_HASH = "incognito_pattern_hash"

/** Motif de sortie incognito enregistré (vide = aucun). */
fun incognitoPatternHash(prefs: UserPreferences): String =
    prefs.prefs.getString(KEY_INCOGNITO_PATTERN_HASH, "") ?: ""

/** Vrai si un motif de sortie incognito est défini. */
fun hasIncognitoPattern(prefs: UserPreferences): Boolean = incognitoPatternHash(prefs).isNotBlank()

/** Vrai si l'incognito possède un verrou de sortie (PIN ou motif). */
fun hasIncognitoLockCredential(prefs: UserPreferences): Boolean =
    prefs.incognitoPinHash.isNotEmpty() || hasIncognitoPattern(prefs)

/** Accès à la biométrie du système (API 30+, sans dépendre d'une FragmentActivity). */
private object BiometricGate {
    fun canAuthenticate(context: Context): Boolean = runCatching {
        val bm = context.getSystemService(BiometricManager::class.java) ?: return false
        bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    fun authenticate(context: Context, onSuccess: () -> Unit) {
        runCatching {
            if (context !is Activity) return
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(context.getString(R.string.incog2_bio_title))
                .setNegativeButton(context.getString(R.string.incog2_cancel), ContextCompat.getMainExecutor(context)) { _, _ -> }
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()
            prompt.authenticate(
                CancellationSignal(),
                ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }
                }
            )
        }
    }
}

/**
 * Dialogue de sortie du mode incognito : code PIN (haché par [PinLock]) ou biométrie.
 * Si aucun code n'est défini, le bouton Déverrouiller autorise la sortie directement.
 */
@Composable
fun IncognitoExitGate(
    prefs: UserPreferences,
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var pattern by remember { mutableStateOf<List<Int>>(emptyList()) }
    var error by remember { mutableStateOf(false) }
    val hasPin = remember { prefs.incognitoPinHash.isNotEmpty() }
    val hasPattern = remember { hasIncognitoPattern(prefs) }
    val isTv = LocalTvMode.current
    val biometricAvailable = remember { BiometricGate.canAuthenticate(context) }
    val storedPattern = remember { incognitoPatternHash(prefs) }
    val patternEncoded = PatternLockPure.encodeNormalized(pattern)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.incog2_exit_title)) },
        text = {
            Column(modifier = Modifier.tvDpadKeys()) {
                if (hasPin) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { value ->
                            pin = value.filter { it.isDigit() }.take(8)
                            error = false
                        },
                        label = { Text(stringResource(R.string.incog2_pin_label)) },
                        singleLine = true,
                        isError = error,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (hasPattern) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            if (isTv) R.string.pattern_tv_unlock_hint else R.string.pattern_unlock_hint
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PatternLock(
                        selected = pattern,
                        tvConfirm = true,
                        onSelected = { pts ->
                            pattern = pts
                            error = false
                        },
                        onCompleted = { pts ->
                            val encoded = PatternLockPure.encodeNormalized(pts)
                            val ok = hasPattern && runCatching {
                                PatternLockPure.verifyPattern(encoded, storedPattern)
                            }.getOrDefault(false)
                            pattern = emptyList()
                            if (ok) onUnlocked() else error = true
                        }
                    )
                }
                if (!hasPin && !hasPattern) {
                    Text(stringResource(R.string.incog2_no_pin))
                }
                if (error) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            if (hasPattern && !hasPin) R.string.pattern_wrong else R.string.incog2_pin_wrong
                        ),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            if (hasPin || hasPattern) {
                TextButton(
                    onClick = {
                        val pinOk = hasPin && runCatching { PinLock.verifyPin(pin, prefs.incognitoPinHash) }.getOrDefault(false)
                        val patternOk = hasPattern && runCatching { PatternLockPure.verifyPattern(patternEncoded, storedPattern) }.getOrDefault(false)
                        if (pinOk || patternOk) {
                            onUnlocked()
                        } else {
                            error = true
                            if (hasPattern) pattern = emptyList()
                        }
                    },
                    enabled = (hasPin && PinLock.isValidPin(pin)) || (hasPattern && PatternLockPure.isValidPattern(patternEncoded))
                ) {
                    Text(stringResource(R.string.incog2_unlock))
                }
            } else {
                TextButton(onClick = onUnlocked) {
                    Text(stringResource(R.string.incog2_unlock))
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (biometricAvailable) {
                    TextButton(onClick = {
                        BiometricGate.authenticate(context) { onUnlocked() }
                    }) {
                        Text(stringResource(R.string.incog2_biometric))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.incog2_cancel))
                }
            }
        }
    )
}

/** Réglage dans Paramètres : verrou de sortie incognito (PIN / biométrie). */
@Composable
fun IncognitoLockSettings(prefs: UserPreferences) {
    val context = LocalContext.current
    var lock by remember { mutableStateOf(prefs.incognitoLock) }
    var hasPin by remember { mutableStateOf(prefs.incognitoPinHash.isNotEmpty()) }
    var hasPattern by remember { mutableStateOf(hasIncognitoPattern(prefs)) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showPatternDialog by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }
    var showRemovePatternDialog by remember { mutableStateOf(false) }
    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.incog2_lock_title),
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = lock,
                onCheckedChange = { checked ->
                    if (!blocked()) {
                        lock = checked
                        prefs.incognitoLock = checked
                    }
                }
            )
        }
        Text(
            text = stringResource(R.string.incog2_lock_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (!blocked()) showPinDialog = true }) {
                Text(
                    stringResource(
                        if (hasPin) R.string.incog2_pin_change else R.string.incog2_pin_set
                    )
                )
            }
            if (hasPin) {
                TextButton(onClick = { if (!blocked()) showRemoveDialog = true }) {
                    Text(stringResource(R.string.incog2_pin_remove))
                }
            }
            OutlinedButton(onClick = { if (!blocked()) showPatternDialog = true }) {
                Text(stringResource(if (hasPattern) R.string.pattern_change else R.string.pattern_set))
            }
            if (hasPattern) {
                TextButton(onClick = { if (!blocked()) showRemovePatternDialog = true }) {
                    Text(stringResource(R.string.pattern_remove))
                }
            }
        }
    }

    if (showPatternDialog) {
        PatternSetupDialog(
            onDismiss = { showPatternDialog = false },
            onSaved = { encoded ->
                if (blocked()) {
                    showPatternDialog = false
                } else {
                    prefs.prefs.edit().putString(KEY_INCOGNITO_PATTERN_HASH, PatternLockPure.hashPattern(encoded)).apply()
                    prefs.incognitoLock = true
                    lock = true
                    hasPattern = true
                    showPatternDialog = false
                    Toast.makeText(context, R.string.pattern_saved, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showRemovePatternDialog) {
        AlertDialog(
            onDismissRequest = { showRemovePatternDialog = false },
            title = { Text(stringResource(R.string.pattern_remove_title)) },
            text = { Text(stringResource(R.string.pattern_remove_text)) },
            confirmButton = {
                TextButton(onClick = {
                    if (blocked()) {
                        showRemovePatternDialog = false
                    } else {
                        prefs.prefs.edit().remove(KEY_INCOGNITO_PATTERN_HASH).apply()
                        hasPattern = false
                        val stillHasPin = prefs.incognitoPinHash.isNotEmpty()
                        if (!stillHasPin) {
                            prefs.incognitoLock = false
                            lock = false
                        }
                        showRemovePatternDialog = false
                        Toast.makeText(context, R.string.pattern_removed, Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text(stringResource(R.string.incog2_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemovePatternDialog = false }) {
                    Text(stringResource(R.string.incog2_cancel))
                }
            }
        )
    }

    if (showPinDialog) {
        PinSetupDialog(
            onDismiss = { showPinDialog = false },
            onSaved = { pin ->
                if (blocked()) {
                    showPinDialog = false
                } else {
                    prefs.incognitoPinHash = PinLock.hashPin(pin)
                    prefs.incognitoLock = true
                    lock = true
                    hasPin = true
                    showPinDialog = false
                    Toast.makeText(context, R.string.incog2_pin_saved, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showRemoveDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            title = { Text(stringResource(R.string.incog2_remove_title)) },
            text = { Text(stringResource(R.string.incog2_remove_text)) },
            confirmButton = {
                TextButton(onClick = {
                    if (blocked()) {
                        showRemoveDialog = false
                    } else {
                        prefs.incognitoPinHash = ""
                        if (!hasPattern) {
                            prefs.incognitoLock = false
                            lock = false
                        }
                        hasPin = false
                        showRemoveDialog = false
                        Toast.makeText(context, R.string.incog2_pin_removed, Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text(stringResource(R.string.incog2_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDialog = false }) {
                    Text(stringResource(R.string.incog2_cancel))
                }
            }
        )
    }
}

@Composable
private fun PinSetupDialog(onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val pinValid = PinLock.isValidPin(pin)
    val mismatch = confirm.isNotEmpty() && confirm != pin
    val canSave = pinValid && confirm == pin

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.incog2_pin_set)) },
        text = {
            Column(modifier = Modifier.tvDpadKeys()) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value -> pin = value.filter { it.isDigit() }.take(8) },
                    label = { Text(stringResource(R.string.incog2_pin_new)) },
                    singleLine = true,
                    isError = pin.isNotEmpty() && !pinValid,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (pin.isNotEmpty() && !pinValid) {
                    Text(
                        text = stringResource(R.string.incog2_pin_invalid),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { value -> confirm = value.filter { it.isDigit() }.take(8) },
                    label = { Text(stringResource(R.string.incog2_pin_confirm)) },
                    singleLine = true,
                    isError = mismatch,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (mismatch) {
                    Text(
                        text = stringResource(R.string.incog2_pin_mismatch),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSaved(pin) }, enabled = canSave) {
                Text(stringResource(R.string.incog2_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.incog2_cancel))
            }
        }
    )
}
