package com.harputoglu.orhun.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R

private const val REPO_URL = "https://github.com/davidharputoglu/Orhun_AI"
private const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.txt"

/**
 * Bloc « À propos » des paramètres : version, crédits développeur, licence GPL-3.0,
 * dépôt GitHub, contributeurs et mention de création via Emergent.sh.
 */
@Composable
fun AboutCreditsSection(context: Context = LocalContext.current) {
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "0.6.0"
    }
    var showLicense by remember { mutableStateOf(false) }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.about2_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(stringResource(R.string.about2_version, versionName), style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(stringResource(R.string.about2_developer), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.about2_contact), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.about2_copyright), style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text(stringResource(R.string.about2_license), style = MaterialTheme.typography.bodySmall)
            Text(
                text = stringResource(R.string.about2_license_short),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.about2_contributors),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(stringResource(R.string.about2_emergent), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.about2_free), style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.about2_repo), style = MaterialTheme.typography.labelLarge)
            Text(REPO_URL, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { openUrl(REPO_URL) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.about2_repo_open))
                }
                OutlinedButton(onClick = { showLicense = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.about2_show_license))
                }
            }
        }
    }

    if (showLicense) {
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text(stringResource(R.string.about2_license_dialog_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.about2_license), style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(stringResource(R.string.about2_license_short), style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(stringResource(R.string.about2_license_link), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicense = false }) {
                    Text(stringResource(R.string.about2_close))
                }
            },
            dismissButton = {
                TextButton(onClick = { openUrl(LICENSE_URL) }) {
                    Text(stringResource(R.string.about2_open_license_online))
                }
            }
        )
    }
}
