package com.harputoglu.orhun.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.data.repository.Contact
import com.harputoglu.orhun.data.repository.ContactRepository
import com.harputoglu.orhun.util.BrailleCodec
import com.harputoglu.orhun.util.EncodingLanguages
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.MessageSender
import com.harputoglu.orhun.util.MorseCodec
import com.harputoglu.orhun.util.PermissionUtil
import com.harputoglu.orhun.util.PreferredApps
import com.harputoglu.orhun.util.SignLanguageCodec
import com.harputoglu.orhun.util.SignLetter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.ceil

enum class AccessibilityMode { BRAILLE, MORSE, SIGN }

private fun titleRes(mode: AccessibilityMode): Int = when (mode) {
    AccessibilityMode.BRAILLE -> R.string.tools_braille_title
    AccessibilityMode.MORSE -> R.string.tools_morse_title
    AccessibilityMode.SIGN -> R.string.tools_sign_title
}

private fun hintRes(mode: AccessibilityMode): Int = when (mode) {
    AccessibilityMode.BRAILLE -> R.string.tools_braille_hint
    AccessibilityMode.MORSE -> R.string.tools_morse_hint
    AccessibilityMode.SIGN -> R.string.tools_sign_hint
}

private fun modeLabelRes(mode: AccessibilityMode, decode: Boolean): Int = when (mode) {
    AccessibilityMode.BRAILLE ->
        if (decode) R.string.tools_braille_mode_decode else R.string.tools_braille_mode_encode
    AccessibilityMode.MORSE ->
        if (decode) R.string.tools_morse_mode_decode else R.string.tools_morse_mode_encode
    AccessibilityMode.SIGN -> R.string.tools_sign_hint
}

private fun noteRes(mode: AccessibilityMode, decode: Boolean): Int = when (mode) {
    AccessibilityMode.BRAILLE ->
        if (decode) R.string.tools_braille_note_decode else R.string.tools_braille_note
    AccessibilityMode.MORSE ->
        if (decode) R.string.tools_morse_note_decode else R.string.tools_morse_note
    AccessibilityMode.SIGN -> R.string.tools_sign_note
}

private data class AccessibilityResult(
    val text: String,
    val isDecode: Boolean,
    val signTokens: List<SignLetter>
)

private fun convert(mode: AccessibilityMode, text: String, languageCode: String): AccessibilityResult =
    when (mode) {
        AccessibilityMode.BRAILLE -> AccessibilityResult(
            text = BrailleCodec.transcribe(text, languageCode),
            isDecode = BrailleCodec.isBraille(text),
            signTokens = emptyList()
        )
        AccessibilityMode.MORSE -> AccessibilityResult(
            text = MorseCodec.transcribe(text, languageCode),
            isDecode = MorseCodec.isMorse(text),
            signTokens = emptyList()
        )
        AccessibilityMode.SIGN -> AccessibilityResult(
            text = SignLanguageCodec.toText(text, languageCode),
            isDecode = false,
            signTokens = SignLanguageCodec.dactylology(text, languageCode)
        )
    }

private fun copyToClipboard(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Orhun", text))
    }
    Toast.makeText(context, R.string.tools_copied, Toast.LENGTH_SHORT).show()
}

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

/** Choisit un contact puis ouvre SMS ou WhatsApp avec le texte converti pré-rempli. */
@Composable
fun SendToContactDialog(text: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val repo = remember { ContactRepository(context) }
    val canWhatsApp = remember { MessageSender.isInstalled(context, PreferredApps.WHATSAPP) }
    var app by remember {
        mutableStateOf(
            if (PreferredApps.messageApp(prefs) == PreferredApps.WHATSAPP && canWhatsApp) {
                PreferredApps.WHATSAPP
            } else {
                PreferredApps.SMS
            }
        )
    }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<Contact>()) }
    var loading by remember { mutableStateOf(false) }
    var hasPermission by remember {
        mutableStateOf(PermissionUtil.hasPermission(context, Manifest.permission.READ_CONTACTS))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(hasPermission, query) {
        if (!hasPermission) {
            results = emptyList()
            loading = false
            return@LaunchedEffect
        }
        loading = true
        results = withContext(Dispatchers.IO) {
            runCatching { repo.searchContacts(query) }.getOrDefault(emptyList())
        }.filter { !it.phoneNumber.isNullOrBlank() }.take(12)
        loading = false
    }

    val typedQuery = query.trim()
    val queryDigits = typedQuery.filter { it.isDigit() }
    val canSendTyped = typedQuery.isNotEmpty() && queryDigits.length >= 3 &&
        typedQuery.all { it.isDigit() || it in " +-()." }

    fun sendTo(target: String) {
        val number = target.trim()
        if (number.isBlank()) {
            Toast.makeText(context, R.string.tools_send_empty, Toast.LENGTH_SHORT).show()
            return
        }
        if (!IncognitoManager.allowsAppControl(prefs)) {
            Toast.makeText(context, R.string.contacts_incognito_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        val opened = MessageSender.open(context, app, number, text)
        if (!opened) {
            val fallback = if (app != PreferredApps.SMS) {
                MessageSender.open(context, PreferredApps.SMS, number, text)
            } else {
                false
            }
            if (!fallback) {
                Toast.makeText(context, R.string.contacts_open_failed, Toast.LENGTH_SHORT).show()
                return
            }
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tools_send_contact)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PreferredApps.SMS, PreferredApps.WHATSAPP).forEach { item ->
                        FilterChip(
                            selected = app == item,
                            onClick = { app = item },
                            enabled = item == PreferredApps.SMS || canWhatsApp,
                            label = {
                                Text(
                                    if (item == PreferredApps.WHATSAPP) {
                                        stringResource(R.string.apps_extra_label_whatsapp)
                                    } else {
                                        stringResource(R.string.apps_extra_label_sms)
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.tools_send_hint)) }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.tools_send_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (!hasPermission) {
                    Text(
                        text = stringResource(R.string.contacts_permission_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = {
                        permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }) {
                        Text(stringResource(R.string.action_authorize))
                    }
                } else {
                    if (loading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    if (!loading && results.isEmpty() && !canSendTyped) {
                        Text(
                            text = stringResource(R.string.contacts_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    results.forEach { contact ->
                        val number = contact.phoneNumber
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (number.isNullOrBlank()) {
                                        Toast.makeText(context, R.string.contacts_no_number, Toast.LENGTH_SHORT).show()
                                    } else {
                                        sendTo(number)
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = number.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = stringResource(R.string.overlay_send),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (canSendTyped) {
                    sendTo(typedQuery)
                } else {
                    Toast.makeText(context, R.string.tools_send_empty, Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(stringResource(R.string.overlay_send))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.runes_dialog_close))
            }
        }
    )
}

@Composable
private fun AccessibilityLanguagePicker(selected: String, onSelect: (String) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { showPicker = true },
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = stringResource(R.string.accessibility_language) + " : " +
                EncodingLanguages.name(selected) + " (" + selected.uppercase(Locale.ROOT) + ")",
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Start,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
    if (showPicker) {
        val selectedIndex = EncodingLanguages.ALL.indexOfFirst { it.code == selected }
            .coerceAtLeast(0)
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = (selectedIndex - 2).coerceAtLeast(0)
        )
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = {
                Text(
                    stringResource(R.string.accessibility_language) +
                        " (" + EncodingLanguages.ALL.size + ")"
                )
            },
            text = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    itemsIndexed(EncodingLanguages.ALL, key = { _, lang -> lang.code }) { _, lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(lang.code)
                                    showPicker = false
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = lang.code == selected,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = lang.nativeName,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = lang.code.uppercase(Locale.ROOT),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(stringResource(R.string.runes_dialog_close))
                }
            }
        )
    }
}

@Composable
private fun AccessibilityPreview(mode: AccessibilityMode, result: AccessibilityResult) {
    val fontScale = LocalDensity.current.fontScale
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        when (mode) {
            AccessibilityMode.BRAILLE -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((96.dp * fontScale) + 24.dp)
                    .padding(12.dp)
            ) {
                Text(
                    text = result.text.ifEmpty { " " },
                    fontSize = 24.sp,
                    lineHeight = 32.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                )
            }
            AccessibilityMode.MORSE -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((96.dp * fontScale) + 24.dp)
                    .padding(12.dp)
            ) {
                Text(
                    text = result.text.ifEmpty { " " },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                )
            }
            AccessibilityMode.SIGN -> SignPreview(
                tokens = result.signTokens,
                modifier = Modifier.padding(10.dp)
            )
        }
    }
}

@Composable
fun AccessibilityToolSection(mode: AccessibilityMode) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    var lang by remember {
        mutableStateOf(EncodingLanguages.find(prefs.uiLanguage)?.code ?: "fr")
    }
    var text by remember { mutableStateOf("") }
    var showSend by remember { mutableStateOf(false) }
    val result = remember(mode, text, lang) { convert(mode, text, lang) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(titleRes(mode)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            AccessibilityLanguagePicker(lang) { lang = it }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(modeLabelRes(mode, result.isDecode))) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(hintRes(mode))) }
            )
            Spacer(modifier = Modifier.height(6.dp))
            AccessibilityPreview(mode = mode, result = result)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(noteRes(mode, result.isDecode)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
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
                    onClick = { copyToClipboard(context, result.text) },
                    enabled = result.text.isNotBlank()
                ) {
                    Text(stringResource(R.string.tools_copy))
                }
                TextButton(
                    onClick = { shareConverted(context, result.text) },
                    enabled = result.text.isNotBlank()
                ) {
                    Text(stringResource(R.string.runes_share))
                }
                TextButton(
                    onClick = { showSend = true },
                    enabled = result.text.isNotBlank()
                ) {
                    Text(stringResource(R.string.tools_send_contact))
                }
            }
        }
    }
    if (showSend) {
        SendToContactDialog(text = result.text, onDismiss = { showSend = false })
    }
}

@Composable
fun AccessibilityDialog(
    mode: AccessibilityMode,
    text: String,
    onDismiss: () -> Unit,
    onInsert: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    var lang by remember {
        mutableStateOf(EncodingLanguages.find(prefs.uiLanguage)?.code ?: "fr")
    }
    var showSend by remember { mutableStateOf(false) }
    val result = remember(mode, text, lang) { convert(mode, text, lang) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes(mode))) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                AccessibilityLanguagePicker(lang) { lang = it }
                Spacer(modifier = Modifier.height(8.dp))
                AccessibilityPreview(mode = mode, result = result)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(noteRes(mode, result.isDecode)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onInsert(result.text)
                    onDismiss()
                },
                enabled = result.text.isNotBlank()
            ) {
                Text(stringResource(R.string.runes_dialog_insert))
            }
        },
        dismissButton = {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = { copyToClipboard(context, result.text) },
                    enabled = result.text.isNotBlank()
                ) {
                    Text(stringResource(R.string.tools_copy))
                }
                TextButton(
                    onClick = { shareConverted(context, result.text) },
                    enabled = result.text.isNotBlank()
                ) {
                    Text(stringResource(R.string.runes_share))
                }
                TextButton(
                    onClick = { showSend = true },
                    enabled = result.text.isNotBlank()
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
        SendToContactDialog(text = result.text, onDismiss = { showSend = false })
    }
}

// =====================================================================
// Aperçu langue des signes (main schématique)
// =====================================================================

@Composable
private fun SignPreview(tokens: List<SignLetter>, modifier: Modifier = Modifier) {
    if (tokens.isEmpty()) {
        Text(" ", modifier = modifier)
        return
    }
    val shown = tokens.take(80)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Les cartes remplissent la largeur : aucune carte n'est coupée au bord.
        val spacing = 6.dp
        val columns = ceil((maxWidth + spacing).value / 70f).toInt().coerceAtLeast(1)
        val cardWidth = (maxWidth - spacing * (columns - 1)) / columns
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            shown.forEach { token ->
                if (token.isWordGap) {
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    SignCard(token.symbol, cardWidth)
                }
            }
            if (tokens.size > shown.size) {
                Text(text = "…", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun SignCard(symbol: Char, width: Dp) {
    val handWidth = (width - 12.dp).coerceAtLeast(30.dp)
    val handHeight = handWidth * (62f / 46f)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .width(width)
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (symbol in 'A'..'Z') {
                FingerspellingHand(symbol, Modifier.size(handWidth, handHeight))
            } else {
                Box(
                    modifier = Modifier.size(handWidth, handHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = symbol.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = symbol.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private enum class FingerState { UP, CURLED, BENT }
private enum class ThumbState { OUT, IN, UP, DOWN, SIDE }

private data class HandSpec(
    val f1: FingerState,
    val f2: FingerState,
    val f3: FingerState,
    val f4: FingerState,
    val thumb: ThumbState,
    val spread: Boolean = false,
    val cross: Boolean = false,
    val motion: Int = 0
)

private fun handSpec(letter: Char): HandSpec {
    val c = FingerState.CURLED
    val u = FingerState.UP
    val b = FingerState.BENT
    return when (letter) {
        'A' -> HandSpec(c, c, c, c, ThumbState.SIDE)
        'B' -> HandSpec(u, u, u, u, ThumbState.IN)
        'C' -> HandSpec(b, b, b, b, ThumbState.OUT)
        'D' -> HandSpec(u, c, c, c, ThumbState.IN)
        'E' -> HandSpec(c, c, c, c, ThumbState.IN)
        'F' -> HandSpec(c, u, u, u, ThumbState.IN)
        'G' -> HandSpec(u, c, c, c, ThumbState.SIDE)
        'H' -> HandSpec(u, u, c, c, ThumbState.IN)
        'I' -> HandSpec(c, c, c, u, ThumbState.IN)
        'J' -> HandSpec(c, c, c, u, ThumbState.IN, motion = 1)
        'K' -> HandSpec(u, u, c, c, ThumbState.UP)
        'L' -> HandSpec(u, c, c, c, ThumbState.SIDE)
        'M' -> HandSpec(b, b, b, c, ThumbState.IN)
        'N' -> HandSpec(b, b, c, c, ThumbState.IN)
        'O' -> HandSpec(c, c, c, c, ThumbState.OUT)
        'P' -> HandSpec(u, u, c, c, ThumbState.IN)
        'Q' -> HandSpec(u, c, c, c, ThumbState.DOWN)
        'R' -> HandSpec(u, u, c, c, ThumbState.IN, cross = true)
        'S' -> HandSpec(c, c, c, c, ThumbState.IN)
        'T' -> HandSpec(c, c, c, c, ThumbState.UP)
        'U' -> HandSpec(u, u, c, c, ThumbState.IN)
        'V' -> HandSpec(u, u, c, c, ThumbState.IN, spread = true)
        'W' -> HandSpec(u, u, u, c, ThumbState.IN, spread = true)
        'X' -> HandSpec(b, c, c, c, ThumbState.IN)
        'Y' -> HandSpec(c, c, c, u, ThumbState.OUT)
        'Z' -> HandSpec(u, c, c, c, ThumbState.IN, motion = 2)
        else -> HandSpec(u, u, u, u, ThumbState.IN)
    }
}

@Composable
private fun FingerspellingHand(letter: Char, modifier: Modifier = Modifier) {
    val spec = handSpec(letter)
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.085f

        // Paume
        drawRoundRect(
            color = color.copy(alpha = 0.22f),
            topLeft = Offset(w * 0.24f, h * 0.48f),
            size = Size(w * 0.54f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.12f)
        )

        // Quatre doigts : index, majeur, annulaire, auriculaire
        val xs = listOf(0.33f, 0.45f, 0.57f, 0.69f)
        val states = listOf(spec.f1, spec.f2, spec.f3, spec.f4)
        states.forEachIndexed { idx, state ->
            val x = w * xs[idx]
            when (state) {
                FingerState.UP -> {
                    val endX = if (spec.spread) x + (idx - 1.5f) * w * 0.05f else x
                    if (spec.cross && idx == 1) {
                        drawLine(
                            color = color,
                            start = Offset(x, h * 0.53f),
                            end = Offset(w * 0.55f, h * 0.14f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                    } else {
                        drawLine(
                            color = color,
                            start = Offset(x, h * 0.53f),
                            end = Offset(endX, h * 0.14f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                    }
                }
                FingerState.BENT -> drawLine(
                    color = color,
                    start = Offset(x, h * 0.53f),
                    end = Offset(x, h * 0.36f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                FingerState.CURLED -> drawLine(
                    color = color,
                    start = Offset(x, h * 0.53f),
                    end = Offset(x, h * 0.59f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        // Pouce
        val (ex, ey) = when (spec.thumb) {
            ThumbState.OUT -> 0.07f to 0.55f
            ThumbState.IN -> 0.43f to 0.66f
            ThumbState.UP -> 0.20f to 0.35f
            ThumbState.DOWN -> 0.22f to 0.93f
            ThumbState.SIDE -> 0.05f to 0.70f
        }
        drawLine(
            color = color,
            start = Offset(w * 0.28f, h * 0.68f),
            end = Offset(w * ex, h * ey),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )

        // Mouvement pour J (arc) et Z (zigzag)
        if (spec.motion == 1) {
            drawArc(
                color = color,
                startAngle = 210f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(w * 0.50f, h * 0.03f),
                size = Size(w * 0.40f, h * 0.36f),
                style = Stroke(width = stroke * 0.45f, cap = StrokeCap.Round)
            )
        } else if (spec.motion == 2) {
            val path = Path().apply {
                moveTo(w * 0.42f, h * 0.08f)
                lineTo(w * 0.72f, h * 0.08f)
                lineTo(w * 0.42f, h * 0.26f)
                lineTo(w * 0.72f, h * 0.26f)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = stroke * 0.45f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}
