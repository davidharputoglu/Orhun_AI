package com.harputoglu.orhun.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.MessageSender
import com.harputoglu.orhun.util.PreferredApps

@StringRes
internal fun appLabelRes(app: String): Int = when (app) {
    PreferredApps.SMS -> R.string.apps_extra_label_sms
    PreferredApps.WHATSAPP -> R.string.apps_extra_label_whatsapp
    PreferredApps.TELEGRAM -> R.string.apps_extra_label_telegram
    PreferredApps.MESSENGER -> R.string.apps_extra_label_messenger
    PreferredApps.SIGNAL -> R.string.apps_extra_label_signal
    PreferredApps.INSTAGRAM -> R.string.apps_extra_label_instagram
    PreferredApps.PHONE -> R.string.apps_extra_label_phone
    PreferredApps.SYSTEM -> R.string.apps_extra_label_system
    PreferredApps.EMAIL -> R.string.apps_extra_label_email
    else -> R.string.apps_extra_label_system
}

@Composable
private fun PreferredAppChip(
    context: Context,
    app: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val installed = remember(app) { MessageSender.isInstalled(context, app) }
    val label = stringResource(appLabelRes(app))
    FilterChip(
        selected = selected,
        enabled = installed,
        onClick = { if (installed) onClick() },
        label = {
            Text(
                if (installed) label
                else stringResource(R.string.apps_extra_label_not_installed, label)
            )
        }
    )
}

/**
 * Section « Applications préférées par action » : messages, appels et fichiers.
 * À placer dans les paramètres (le parent l'intègre dans sa carte Contacts/Applications).
 */
@Composable
fun PreferredAppsSection() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    var refresh by remember { mutableIntStateOf(0) }
    val messageApp = remember(refresh) { PreferredApps.messageApp(prefs) }
    val callApp = remember(refresh) { PreferredApps.callApp(prefs) }
    val fileApp = remember(refresh) { PreferredApps.fileApp(prefs) }

    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.apps_extra_pref_title),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.apps_extra_pref_messages),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreferredApps.MESSAGE_APPS.forEach { app ->
                PreferredAppChip(context, app, selected = messageApp == app) {
                    if (!blocked()) {
                        PreferredApps.setMessageApp(prefs, app)
                        refresh++
                    }
                }
            }
        }
        val messageAppInstalled = remember(refresh) { MessageSender.isInstalled(context, messageApp) }
        if (!messageAppInstalled) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.apps_extra_message_uninstalled_warning,
                    stringResource(appLabelRes(messageApp))
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            TextButton(
                onClick = {
                    if (!blocked()) {
                        PreferredApps.setMessageApp(prefs, PreferredApps.SMS)
                        refresh++
                    }
                },
                enabled = !blocked()
            ) {
                Text(stringResource(R.string.apps_extra_message_reset_sms))
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.apps_extra_pref_calls),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreferredApps.CALL_APPS.forEach { app ->
                PreferredAppChip(context, app, selected = callApp == app) {
                    if (!blocked()) {
                        PreferredApps.setCallApp(prefs, app)
                        refresh++
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.apps_extra_pref_files),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreferredApps.FILE_APPS.forEach { app ->
                PreferredAppChip(context, app, selected = fileApp == app) {
                    if (!blocked()) {
                        PreferredApps.setFileApp(prefs, app)
                        refresh++
                    }
                }
            }
        }

        val hasMissingApp = remember(refresh) {
            (PreferredApps.MESSAGE_APPS + PreferredApps.CALL_APPS + PreferredApps.FILE_APPS)
                .distinct()
                .any { !MessageSender.isInstalled(context, it) }
        }
        if (hasMissingApp) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.apps_extra_not_installed_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.apps_extra_pref_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        Text(
            text = stringResource(R.string.apps_extra_pref_auto_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
