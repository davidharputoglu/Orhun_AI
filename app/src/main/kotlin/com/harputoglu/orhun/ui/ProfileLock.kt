package com.harputoglu.orhun.ui

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import androidx.biometric.BiometricManager as AndroidXBiometricManager
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R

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

