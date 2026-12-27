package com.harputoglu.orhun.ui

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.Fonts
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun displayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
    }.getOrNull()
}

/**
 * Section « Polices » des paramètres : choisit une police parmi les polices libres
 * intégrées, importe un fichier .ttf/.otf et affiche un aperçu.
 */
@Composable
fun FontSettingsSection(prefs: UserPreferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)
    var choice by remember { mutableStateOf(Fonts.normalize(prefs.fontChoice)) }
    var customPath by remember { mutableStateOf(prefs.customFontPath) }
    var customName by remember { mutableStateOf(prefs.customFontName) }
    val previewFont = Fonts.resolveFontFamily(choice, customPath)

    fun importFont(uri: Uri) {
        if (blocked()) return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = StorageManager.bigDir(context, "fonts")
                    val original = displayName(context, uri)?.takeIf { it.isNotBlank() } ?: "font.ttf"
                    val ext = if (original.lowercase().endsWith(".otf")) "otf" else "ttf"
                    // Un seul fichier importé à la fois : on supprime l'ancien.
                    dir.listFiles()?.forEach { it.delete() }
                    val dest = File(dir, "custom_font.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { out -> input.copyTo(out) }
                    } ?: error("Unreadable stream")
                    if (!dest.isFile || dest.length() == 0L) error("Empty file")
                    original to dest.absolutePath
                }
            }
            result.onSuccess { (name, path) ->
                prefs.customFontPath = path
                prefs.customFontName = name
                prefs.fontChoice = Fonts.CUSTOM
                customPath = path
                customName = name
                choice = Fonts.CUSTOM
                Toast.makeText(
                    context,
                    context.getString(R.string.fontset_imported, name),
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure {
                Toast.makeText(context, R.string.fontset_import_error, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importFont(uri)
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.fontset_title),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                Fonts.OPTIONS.forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!blocked()) {
                                    prefs.fontChoice = option.id
                                    choice = option.id
                                }
                            }
                            .padding(vertical = 2.dp)
                    ) {
                        RadioButton(
                            selected = choice == option.id,
                            onClick = {
                                if (!blocked()) {
                                    prefs.fontChoice = option.id
                                    choice = option.id
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (option.labelRes != 0) stringResource(option.labelRes) else option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = if (option.id == Fonts.CUSTOM) {
                                FontFamily.Default
                            } else {
                                Fonts.resolveFontFamily(option.id)
                            }
                        )
                    }
                }
            }
            if (choice == Fonts.CUSTOM && !Fonts.customFileExists(customPath)) {
                Text(
                    text = stringResource(R.string.fontset_custom_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.fontset_preview),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = previewFont
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.fontset_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    if (!blocked()) picker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream", "*/*"))
                }) {
                    Text(stringResource(R.string.fontset_import))
                }
                if (Fonts.customFileExists(customPath)) {
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = {
                        if (!blocked()) {
                            runCatching { File(customPath).delete() }
                            prefs.customFontPath = ""
                            prefs.customFontName = ""
                            customPath = ""
                            customName = ""
                            if (prefs.fontChoice == Fonts.CUSTOM) {
                                prefs.fontChoice = Fonts.SYSTEM
                                choice = Fonts.SYSTEM
                            }
                        }
                    }) {
                        Text(stringResource(R.string.fontset_remove))
                    }
                }
            }
            if (customName.isNotBlank() && Fonts.customFileExists(customPath)) {
                Text(
                    text = stringResource(R.string.fontset_custom_current, customName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
