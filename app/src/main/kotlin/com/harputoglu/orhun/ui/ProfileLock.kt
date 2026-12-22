package com.harputoglu.orhun.ui

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import androidx.biometric.BiometricManager as AndroidXBiometricManager
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.PatternLockPure

private const val ERROR_CANCELED = 5
private const val ERROR_USER_CANCELED = 10
private const val ERROR_NEGATIVE_BUTTON = 13

/** Vrai si l'appareil propose une biométrie utilisable (empreinte, visage). */
fun isBiometricAvailable(context: Context): Boolean = runCatching {
    AndroidXBiometricManager.from(context)
        .canAuthenticate(AndroidXBiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        AndroidXBiometricManager.BIOMETRIC_SUCCESS
}.getOrDefault(false)

/**
 * Demande une authentification biométrique (API Android 30+, BiometricPrompt système).
 * [onError] est appelé si la biométrie échoue ou n'est pas disponible ; une annulation
 * volontaire (bouton Annuler) n'appelle rien.
 */
fun authenticateWithBiometric(
    activity: Activity?,
    title: String,
    subtitle: String,
    negativeLabel: String,
    onSuccess: () -> Unit,
    onError: () -> Unit
) {
    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        onError()
        return
    }
    runCatching {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setNegativeButton(negativeLabel, executor) { _, _ -> }
            .build()
        prompt.authenticate(
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    if (errorCode != ERROR_CANCELED && errorCode != ERROR_USER_CANCELED && errorCode != ERROR_NEGATIVE_BUTTON) {
                        onError()
                    }
                }
            }
        )
    }.onFailure { onError() }
}

/**
 * Boîte de dialogue de demande du code PIN d'un profil, avec bouton biométrie facultatif.
 * [onPinEntered] reçoit le code saisi ; l'appelant vérifie le code et met à jour [error].
 */
@Composable
fun ProfilePinDialog(
    title: String,
    message: String,
    error: String?,
    biometricAvailable: Boolean,
    onDismiss: () -> Unit,
    onPinEntered: (String) -> Unit,
    onBiometric: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value -> pin = value.filter { it.isDigit() }.take(8) },
                    label = { Text(stringResource(R.string.profiles_pin_field)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (biometricAvailable) {
                    TextButton(onClick = onBiometric) {
                        Text(stringResource(R.string.profiles_biometric))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPinEntered(pin) },
                enabled = pin.length >= 4
            ) {
                Text(stringResource(R.string.profiles_pin_validate))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.profiles_pin_cancel))
            }
        }
    )
}

/** Grille 3x3 de motif (points 0..8). [selected] est le tracé encodé sous forme de points. */
@Composable
fun PatternLock(
    selected: List<Int>,
    enabled: Boolean = true,
    onSelected: (List<Int>) -> Unit,
    onCompleted: (List<Int>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val surface = MaterialTheme.colorScheme.surfaceVariant

    fun pointAt(offset: Offset, width: Float, height: Float): Int? {
        val cellW = width / 3f
        val cellH = height / 3f
        if (cellW <= 0f || cellH <= 0f) return null
        var best: Int? = null
        var bestDist = Float.MAX_VALUE
        for (row in 0..2) for (col in 0..2) {
            val cx = cellW * (col + 0.5f)
            val cy = cellH * (row + 0.5f)
            val dx = offset.x - cx
            val dy = offset.y - cy
            val dist = kotlin.math.sqrt(dx * dx + dy * dy)
            if (dist < minOf(cellW, cellH) * 0.48f && dist < bestDist) {
                bestDist = dist
                best = row * 3 + col
            }
        }
        return best
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var working = emptyList<Int>()
                detectDragGestures(
                    onDragStart = { offset ->
                        val p = pointAt(offset, size.width.toFloat(), size.height.toFloat())
                        working = if (p != null) listOf(p) else emptyList()
                        onSelected(working)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val p = pointAt(change.position, size.width.toFloat(), size.height.toFloat())
                        if (p != null && p !in working && working.size < 9) {
                            working = PatternLockPure.normalize(working + p)
                            onSelected(working)
                        }
                    },
                    onDragEnd = { onCompleted(working) },
                    onDragCancel = { onCompleted(working) }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        if (w > 0f && h > 0f) {
            val cellW = w / 3f
            val cellH = h / 3f
            val center = { index: Int ->
                val row = index / 3
                val col = index % 3
                Offset(cellW * (col + 0.5f), cellH * (row + 0.5f))
            }
            for (i in 0 until selected.size - 1) {
                drawLine(
                    color = primary,
                    start = center(selected[i]),
                    end = center(selected[i + 1]),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            for (i in 0..8) {
                val c = center(i)
                val isSelected = i in selected
                if (isSelected) {
                    drawCircle(color = primary.copy(alpha = 0.25f), radius = 22.dp.toPx(), center = c)
                    drawCircle(color = primary, radius = 9.dp.toPx(), center = c)
                } else {
                    drawCircle(color = surface, radius = 18.dp.toPx(), center = c)
                    drawCircle(color = idle, radius = 6.dp.toPx(), center = c)
                }
            }
        }
    }
}

/** Définition d'un nouveau motif : saisie puis confirmation. */
@Composable
fun PatternSetupDialog(
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    var first by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<List<Int>>(emptyList()) }
    var confirming by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val tooShortMsg = stringResource(R.string.pattern_too_short)
    val mismatchMsg = stringResource(R.string.pattern_mismatch)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pattern_set_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(if (confirming) R.string.pattern_confirm_hint else R.string.pattern_draw_hint),
                    style = MaterialTheme.typography.bodyMedium
                )
                PatternLock(
                    selected = selected,
                    onSelected = { selected = it },
                    onCompleted = { points ->
                        val encoded = PatternLockPure.encodeNormalized(points)
                        if (encoded.isEmpty()) {
                            error = tooShortMsg
                            selected = emptyList()
                        } else if (!confirming) {
                            first = encoded
                            selected = emptyList()
                            confirming = true
                            error = null
                        } else if (encoded == first) {
                            onSaved(encoded)
                        } else {
                            error = mismatchMsg
                            first = ""
                            selected = emptyList()
                            confirming = false
                        }
                    }
                )
                error?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                first = ""
                selected = emptyList()
                confirming = false
                error = null
            }) {
                Text(stringResource(R.string.pattern_restart))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pattern_cancel))
            }
        }
    )
}

/**
 * Déverrouillage d'un profil : PIN si défini, motif si défini, biométrie si disponible.
 * Le motif est validé dès qu'au moins 4 points sont tracés.
 */
@Composable
fun ProfileUnlockDialog(
    title: String,
    message: String,
    error: String?,
    hasPin: Boolean,
    hasPattern: Boolean,
    biometricAvailable: Boolean,
    onDismiss: () -> Unit,
    onPinEntered: (String) -> Unit,
    onPatternEntered: (String) -> Unit,
    onBiometric: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var pattern by remember { mutableStateOf<List<Int>>(emptyList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                if (hasPin) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { value -> pin = value.filter { it.isDigit() }.take(8) },
                        label = { Text(stringResource(R.string.profiles_pin_field)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (hasPattern) {
                    Text(
                        text = stringResource(R.string.pattern_unlock_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PatternLock(
                        selected = pattern,
                        onSelected = { pattern = it },
                        onCompleted = { points ->
                            val encoded = PatternLockPure.encodeNormalized(points)
                            pattern = emptyList()
                            if (encoded.isNotEmpty()) {
                                onPatternEntered(encoded)
                            }
                        }
                    )
                }
                error?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasPattern && !hasPin) {
                    TextButton(onClick = { pattern = emptyList() }) {
                        Text(stringResource(R.string.pattern_restart))
                    }
                }
                if (biometricAvailable) {
                    TextButton(onClick = onBiometric) {
                        Text(stringResource(R.string.profiles_biometric))
                    }
                }
                if (hasPin) {
                    TextButton(
                        onClick = { onPinEntered(pin) },
                        enabled = pin.length >= 4
                    ) {
                        Text(stringResource(R.string.profiles_pin_validate))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.profiles_pin_cancel))
            }
        }
    )
}

