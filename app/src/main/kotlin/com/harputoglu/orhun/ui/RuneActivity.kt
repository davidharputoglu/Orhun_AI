package com.harputoglu.orhun.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.util.OrkhonRunes

/**
 * Reçoit un texte partagé depuis SMS, WhatsApp ou un autre moyen (ou sélectionné via
 * « Traiter le texte ») et le retranscrit : runes Orkhon -> texte normal, ou l'inverse.
 */
class RuneActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = extractShared(intent)
        setContent {
            OrhunTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RuneTranscribeScreen(shared)
                }
            }
        }
    }

    private fun extractShared(intent: Intent?): String {
        if (intent == null) return ""
        val direct = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?: intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        return direct?.trim().orEmpty()
    }
}

@Composable
private fun RuneTranscribeScreen(initial: String) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    val prefs = remember { UserPreferences(context) }
    var text by remember { mutableStateOf(initial) }
    var saving by remember { mutableStateOf(false) }
    val isRunes = remember(text) { OrkhonRunes.containsOrkhon(text) }
    val converted = remember(text) {
        if (isRunes) OrkhonRunes.fromOrkhon(text) else OrkhonRunes.toOrkhon(text)
    }
    val runeFont = FontFamily(Font(R.font.noto_sans_old_turkic))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(
                if (isRunes) R.string.runes_decode_title else R.string.runes_encode_title
            ),
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(
                if (isRunes) R.string.runes_note_decode else R.string.tools_runes_note
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.runes_message_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = clipboard.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                    .orEmpty()
                if (pasted.isNotBlank()) {
                    text = if (text.isBlank()) pasted else text.trimEnd() + "\n" + pasted
                }
            }) {
                Text(stringResource(R.string.runes_paste))
            }
            TextButton(
                onClick = {
                    text = ""
                },
                enabled = text.isNotEmpty()
            ) {
                Text(stringResource(R.string.runes_clear))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.runes_result_label),
            style = MaterialTheme.typography.labelLarge
        )
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = converted.ifBlank { " " },
                fontFamily = if (isRunes) FontFamily.Default else runeFont,
                fontSize = if (isRunes) 18.sp else 26.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(12.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    runCatching {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Orhun", converted))
                    }
                    Toast.makeText(context, R.string.se_style_copied, Toast.LENGTH_SHORT).show()
                },
                enabled = converted.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_copy))
            }
            OutlinedButton(
                onClick = { shareConverted(context, converted) },
                enabled = converted.isNotBlank()
            ) {
                Text(stringResource(R.string.runes_share))
            }
            OutlinedButton(
                onClick = {
                    val original = text.trim()
                    if (original.isEmpty() || saving) {
                        // Rien à enregistrer.
                    } else if (prefs.incognito) {
                        Toast.makeText(context, R.string.sec2_write_incognito_note, Toast.LENGTH_SHORT).show()
                    } else {
                        saving = true
                        val title = original.lineSequence().firstOrNull()?.trim()?.take(60).orEmpty()
                            .ifBlank { context.getString(R.string.sec2_write_shared_link_title) }
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    OrhunApp.database.noteDao().insertNote(
                                        NoteEntity(
                                            title = title,
                                            content = original,
                                            profileId = prefs.activeProfileId
                                        )
                                    )
                                }.isSuccess
                            }
                            saving = false
                            if (ok) {
                                Toast.makeText(context, R.string.sec2_write_note_added, Toast.LENGTH_SHORT).show()
                                runCatching {
                                    context.startActivity(
                                        Intent(context, HomeActivity::class.java).apply {
                                            putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_NOTES)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                        }
                                    )
                                }
                                activity?.finish()
                            } else {
                                Toast.makeText(context, R.string.sec2_write_note_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
                enabled = text.isNotBlank() && !saving
            ) {
                Text(stringResource(R.string.sec2_write_add_note))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = { activity?.finish() }) {
            Text(stringResource(R.string.runes_dialog_close))
        }
    }
}

/** Ouvre le partage Android pour envoyer le texte converti par SMS, WhatsApp, etc. */
private fun shareConverted(context: Context, text: String) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(
            Intent.createChooser(send, context.getString(R.string.runes_share_chooser))
        )
    }
}
