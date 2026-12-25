package com.harputoglu.orhun.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.DocumentExporter
import com.harputoglu.orhun.util.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dialogue de choix du format d'export. Le fichier est écrit dans
 * Téléchargements/Orhun, puis [onFinished] indique si l'export a réussi.
 */
@Composable
fun ExportDialog(
    title: String,
    content: String,
    onDismiss: () -> Unit,
    onFinished: (Boolean) -> Unit,
    pdfPages: List<String> = emptyList(),
    inkPages: List<List<NoteInkStroke>> = emptyList(),
    inkAspects: Map<Int, Float> = emptyMap(),
    imagePaths: List<String> = emptyList(),
    youTubeUrls: List<String> = emptyList(),
    audioNames: List<String> = emptyList(),
    styledPages: List<String>? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportName by remember(title) { mutableStateOf(title.trim()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_choose_format)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = exportName,
                    onValueChange = { exportName = it },
                    label = { Text(stringResource(R.string.export_file_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                ExportFormat.entries.forEach { format ->
                    TextButton(
                        onClick = {
                            if (UserPreferences(context.applicationContext).incognito) {
                                Toast.makeText(context, R.string.incognito_export_blocked, Toast.LENGTH_SHORT).show()
                                onDismiss()
                                return@TextButton
                            }
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    DocumentExporter.exportToDownloads(
                                        context,
                                        format,
                                        title,
                                        content,
                                        pdfPages = pdfPages.takeIf { it.isNotEmpty() },
                                        styledPages = styledPages?.takeIf { it.isNotEmpty() },
                                        inkPages = inkPages,
                                        inkAspects = inkAspects,
                                        imagePaths = imagePaths,
                                        youTubeUrls = youTubeUrls,
                                        audioNames = audioNames,
                                        fileName = exportName
                                    ) != null
                                }
                                onDismiss()
                                Toast.makeText(
                                    context,
                                    if (ok) R.string.export_done else R.string.export_failed,
                                    Toast.LENGTH_SHORT
                                ).show()
                                onFinished(ok)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${format.name} (.${format.extension})")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
