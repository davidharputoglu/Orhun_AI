package com.harputoglu.orhun.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.OrkhonRunes

/**
 * Aperçu des runes Orkhon (police Noto Sans Old Turkic) pour le texte en cours.
 * « Insérer » ajoute les runes dans le texte ; « Copier » les met dans le presse-papiers.
 */
@Composable
fun RunesDialog(
    text: String,
    onDismiss: () -> Unit,
    onInsert: (String) -> Unit,
    onReplace: (String) -> Unit = onInsert
) {
    val context = LocalContext.current
    val converted = remember(text) { OrkhonRunes.toOrkhon(text) }
    val runeFont = FontFamily(Font(R.font.noto_sans_old_turkic))
    var showSend by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tools_runes_title)) },
        text = {
            Column {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = converted.ifBlank { " " },
                        fontFamily = runeFont,
                        fontSize = 26.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.tools_runes_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = {
                        onReplace(converted)
                        onDismiss()
                    },
                    enabled = converted.isNotBlank()
                ) {
                    Text(stringResource(R.string.runes_dialog_replace))
                }
                TextButton(
                    onClick = {
                        onInsert(converted)
                        onDismiss()
                    },
                    enabled = converted.isNotBlank()
                ) {
                    Text(stringResource(R.string.runes_dialog_insert))
                }
            }
        },
        dismissButton = {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Orkhon", converted))
                        Toast.makeText(context, R.string.se_style_copied, Toast.LENGTH_SHORT).show()
                    },
                    enabled = converted.isNotBlank()
                ) {
                    Text(stringResource(R.string.tools_runes_copy))
                }
                TextButton(
                    onClick = { showSend = true },
                    enabled = converted.isNotBlank()
                ) {
                    Text(stringResource(R.string.tools_send_contact))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.runes_dialog_close))
                }
            }
        }
    )
    if (showSend) {
        SendToContactDialog(text = converted, onDismiss = { showSend = false })
    }
}
