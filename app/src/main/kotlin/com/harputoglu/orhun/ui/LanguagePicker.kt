package com.harputoglu.orhun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.LanguagePacks
import com.harputoglu.orhun.util.PackLanguage
import com.harputoglu.orhun.util.StorageManager
import kotlinx.coroutines.launch

/**
 * Choix de la langue : français, anglais et turc tout de suite ; les autres langues
 * sont téléchargées au premier choix (textes, commandes, voix si un modèle existe).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguagePicker(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf<PackLanguage?>(null) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var failedName by remember { mutableStateOf<String?>(null) }
    var voiceName by remember { mutableStateOf<String?>(null) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogFailed by remember { mutableStateOf(false) }
    tick

    val catalog = LanguagePacks.catalog(context)
    val installed = catalog.filter { LanguagePacks.isInstalled(context, it.code) }
    val available = catalog.filter { !LanguagePacks.isInstalled(context, it.code) }

    fun loadRemoteCatalog() {
        if (catalogLoading) return
        if (prefs.incognito) return
        // Geste explicite : l'utilisateur accepte l'accès internet pour le catalogue.
        prefs.internetConsent = true
        catalogLoading = true
        catalogFailed = false
        scope.launch {
            val ok = LanguagePacks.refreshCatalog(context)
            catalogLoading = false
            catalogFailed = !ok
            if (ok) tick++
        }
    }

    LaunchedEffect(Unit) {
        if (prefs.internetConsent && !prefs.incognito) loadRemoteCatalog()
    }

    fun startDownload(lang: PackLanguage) {
        if (downloading != null) return
        // Incognito : pas d'internet, donc pas de téléchargement de pack.
        if (prefs.incognito) {
            com.harputoglu.orhun.util.IncognitoWriteGate.notifyBlocked(context)
            failedName = lang.nativeName
            return
        }
        downloading = lang
        downloadedBytes = 0L
        failedName = null
        voiceName = null
        // Geste explicite : l'utilisateur accepte l'accès internet pour ce téléchargement.
        prefs.internetConsent = true
        scope.launch {
            val ok = LanguagePacks.download(context, lang) { written, _ ->
                scope.launch { downloadedBytes = written }
            }
            downloading = null
            downloadedBytes = 0L
            if (ok) {
                tick++
                onSelect(lang.code)
                val voice = LanguagePacks.pack(context, lang.code)?.let { LanguagePacks.voiceModel(it) }
                if (voice != null) {
                    voiceName = lang.nativeName
                    VoskEngine.download(context, voice)
                }
            } else {
                failedName = lang.nativeName
            }
        }
    }

    androidx.compose.foundation.layout.Column(modifier = modifier) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LanguagePacks.BUILT_IN.forEach { lang ->
                FilterChip(
                    selected = selected == lang.code,
                    onClick = { onSelect(lang.code) },
                    label = { Text(lang.nativeName) }
                )
            }
            installed.forEach { lang ->
                FilterChip(
                    selected = selected == lang.code,
                    onClick = { onSelect(lang.code) },
                    label = { Text(lang.nativeName) }
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        TextButton(onClick = {
            expanded = !expanded
            if (expanded) loadRemoteCatalog()
        }) {
            Text(
                when {
                    expanded -> stringResource(R.string.langpack_hide_more)
                    available.isNotEmpty() -> stringResource(R.string.langpack_show_more, available.size)
                    else -> stringResource(R.string.langpack_check_remote)
                }
            )
        }
        if (expanded) {
            Text(
                text = stringResource(R.string.langpack_more_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (catalogLoading) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.langpack_catalog_loading),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else if (catalogFailed) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.langpack_catalog_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (available.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.langpack_none_remote),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    available.forEach { lang ->
                        AssistChip(
                            onClick = { startDownload(lang) },
                            enabled = downloading == null,
                            label = { Text(lang.nativeName) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(AssistChipDefaults.IconSize)
                                )
                            }
                        )
                    }
                }
            }
        }

        downloading?.let { lang ->
            Spacer(modifier = Modifier.height(6.dp))
            androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.langpack_downloading, lang.nativeName),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                val total = lang.sizeBytes.coerceAtLeast(0L)
                if (total > 0L) {
                    val shownBytes = downloadedBytes.coerceIn(0L, total)
                    val fraction = (shownBytes.toDouble() / total.toDouble()).toFloat()
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${(fraction * 100).toInt()} % — " +
                            "${StorageManager.formatBytes(shownBytes)} / ${StorageManager.formatBytes(total)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = StorageManager.formatBytes(downloadedBytes.coerceAtLeast(0L)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        failedName?.let { name ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.langpack_failed, name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        voiceName?.let { name ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.langpack_voice_note, name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
