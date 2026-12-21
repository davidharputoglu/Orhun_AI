package com.harputoglu.orhun.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.data.repository.Contact
import com.harputoglu.orhun.data.repository.ContactRepository
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.AppPermissionGate
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.PermissionUtil
import com.harputoglu.orhun.util.PhoneticMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ContactActionKind { CALL, MESSAGE, FILE }

private data class PendingContactAction(val contact: Contact, val kind: ContactActionKind)

private fun openMessageApp(context: Context, app: String, number: String): Boolean = try {
    if (app == UserPreferences.APP_WHATSAPP) {
        val digits = number.filter { it.isDigit() }
        if (digits.isEmpty()) {
            false
        } else {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")))
            true
        }
    } else {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
        context.startActivity(intent)
        true
    }
} catch (e: Exception) {
    false
}

private fun shareFile(context: Context, uri: Uri, contactName: String?) {
    try {
        val mime = context.contentResolver.getType(uri) ?: "*/*"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, contactName)
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(chooser)
    } catch (e: Exception) {
        Toast.makeText(context, R.string.contacts_open_failed, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun ContactsScreen() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val repo = remember { ContactRepository(context) }
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(PermissionUtil.hasPermission(context, Manifest.permission.READ_CONTACTS))
    }
    var refreshKey by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<Contact>()) }
    var loading by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingContactAction?>(null) }
    var pendingGate by remember { mutableStateOf<PendingContactAction?>(null) }
    var pendingFileFor by remember { mutableStateOf<String?>(null) }

    val corrections by remember { OrhunApp.database.contactCorrectionDao().getAllCorrections() }
        .collectAsState(initial = emptyList())
    val logs by remember { OrhunApp.database.contactLogDao().getAllLogs() }
        .collectAsState(initial = emptyList())

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        refreshKey++
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val target = pendingFileFor
            pendingFileFor = null
            shareFile(context, uri, target)
        } else {
            pendingFileFor = null
        }
    }

    LaunchedEffect(hasPermission, query, refreshKey) {
        if (hasPermission) {
            loading = true
            results = runCatching { repo.searchContacts(query) }.getOrDefault(emptyList())
            loading = false
        }
    }

    fun learnIfNeeded(contact: Contact) {
        if (IncognitoManager.allowsContactLearning(prefs) && query.isNotBlank() &&
            PhoneticMatcher.normalize(query) != PhoneticMatcher.normalize(contact.name)
        ) {
            scope.launch { repo.learnCorrection(query, contact) }
        }
    }

    fun performAction(contact: Contact, kind: ContactActionKind) {
        when (kind) {
            ContactActionKind.CALL -> {
                val number = contact.phoneNumber
                if (number.isNullOrBlank()) {
                    Toast.makeText(context, R.string.contacts_no_number, Toast.LENGTH_SHORT).show()
                    return
                }
                learnIfNeeded(contact)
                scope.launch { repo.logContactAction(contact.name, "CALL") }
                val canCall = PermissionUtil.hasPermission(context, Manifest.permission.CALL_PHONE)
                val intent = Intent(
                    if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL,
                    Uri.parse("tel:${Uri.encode(number)}")
                )
                runCatching { context.startActivity(intent) }
                    .onFailure {
                        Toast.makeText(context, R.string.contacts_open_failed, Toast.LENGTH_SHORT).show()
                    }
            }

            ContactActionKind.MESSAGE -> {
                val number = contact.phoneNumber
                if (number.isNullOrBlank()) {
                    Toast.makeText(context, R.string.contacts_no_number, Toast.LENGTH_SHORT).show()
                    return
                }
                learnIfNeeded(contact)
                scope.launch { repo.logContactAction(contact.name, "MESSAGE") }
                val opened = openMessageApp(context, prefs.preferredMessageApp, number)
                if (!opened) {
                    val fallback = openMessageApp(context, UserPreferences.APP_SMS, number)
                    if (!fallback) {
                        Toast.makeText(context, R.string.contacts_open_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            }

            ContactActionKind.FILE -> {
                learnIfNeeded(contact)
                scope.launch { repo.logContactAction(contact.name, "FILE") }
                pendingFileFor = contact.name
                runCatching { filePicker.launch(arrayOf("*/*")) }
                    .onFailure {
                        Toast.makeText(context, R.string.contacts_open_failed, Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    fun permissionTarget(kind: ContactActionKind): Pair<String, String>? = when (kind) {
        ContactActionKind.CALL -> "call" to "Téléphone"
        ContactActionKind.MESSAGE ->
            if (prefs.preferredMessageApp == UserPreferences.APP_WHATSAPP) "com.whatsapp" to "WhatsApp"
            else "sms" to "SMS"
        ContactActionKind.FILE -> null
    }

    fun execute(contact: Contact, kind: ContactActionKind) {
        if (!IncognitoManager.allowsAppControl(prefs)) {
            Toast.makeText(context, R.string.contacts_incognito_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        val target = permissionTarget(kind)
        if (target == null) {
            performAction(contact, kind)
            return
        }
        val (pkg, label) = target
        if (AppPermissionGate.isBankingApp(pkg, label)) {
            Toast.makeText(context, R.string.contacts_bank_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val decision = withContext(Dispatchers.IO) { runCatching { AppPermissionGate.getDecision(pkg) }.getOrDefault(UserPreferences.PERMISSION_ASK) }
            when (decision) {
                UserPreferences.PERMISSION_ALLOW -> performAction(contact, kind)
                UserPreferences.PERMISSION_DENY ->
                    Toast.makeText(context, context.getString(R.string.contacts_perm_denied, label), Toast.LENGTH_SHORT).show()
                UserPreferences.PERMISSION_ONCE -> {
                    withContext(Dispatchers.IO) { runCatching { AppPermissionGate.consumeOnce(pkg) } }
                    performAction(contact, kind)
                }
                else -> pendingGate = PendingContactAction(contact, kind)
            }
        }
    }

    fun requestAction(contact: Contact, kind: ContactActionKind) {
        if (prefs.confirmBeforeAction) {
            pending = PendingContactAction(contact, kind)
        } else {
            execute(contact, kind)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(R.string.contacts_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (!hasPermission) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.contacts_permission_text),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }) {
                        Text(stringResource(R.string.action_authorize))
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.contacts_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (results.isEmpty() && !loading) {
                    item {
                        Text(
                            text = stringResource(R.string.contacts_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(results, key = { it.id }) { contact ->
                    ContactCard(
                        contact = contact,
                        showLearn = query.isNotBlank() &&
                            PhoneticMatcher.normalize(query) != PhoneticMatcher.normalize(contact.name),
                        onCall = { requestAction(contact, ContactActionKind.CALL) },
                        onMessage = { requestAction(contact, ContactActionKind.MESSAGE) },
                        onFile = { requestAction(contact, ContactActionKind.FILE) },
                        onLearn = {
                            if (IncognitoManager.allowsContactLearning(prefs)) {
                                scope.launch { repo.learnCorrection(query, contact) }
                                Toast.makeText(context, R.string.contacts_learned_done, Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, R.string.contacts_incognito_blocked, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }

                if (corrections.isNotEmpty()) {
                    item(key = "corrections_header") {
                        SectionHeader(
                            title = stringResource(R.string.contacts_learned),
                            onClear = { scope.launch { repo.clearCorrections() } }
                        )
                    }
                    items(corrections, key = { "correction_${it.id}" }) { correction ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${correction.queryKey} → ${correction.contactName}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(onClick = {
                                if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
                                    scope.launch { repo.deleteCorrection(correction) }
                                }
                            }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.action_delete)
                                )
                            }
                        }
                    }
                }

                if (logs.isNotEmpty()) {
                    item(key = "logs_header") {
                        SectionHeader(
                            title = stringResource(R.string.contacts_log),
                            onClear = {
                                if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
                                    scope.launch { repo.clearLogs() }
                                }
                            }
                        )
                    }
                    items(logs, key = { "log_${it.id}" }) { log ->
                        val actionLabel = when (log.action) {
                            "CALL" -> stringResource(R.string.contacts_action_call)
                            "MESSAGE" -> stringResource(R.string.contacts_action_message)
                            else -> stringResource(R.string.contacts_action_file)
                        }
                        Text(
                            text = "${log.contactName} • $actionLabel • ${formatDateTime(log.timestamp)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    pending?.let { action ->
        val question = when (action.kind) {
            ContactActionKind.CALL -> stringResource(R.string.contacts_action_call_title, action.contact.name)
            ContactActionKind.MESSAGE -> stringResource(R.string.contacts_action_message_title, action.contact.name)
            ContactActionKind.FILE -> stringResource(R.string.contacts_action_file_title, action.contact.name)
        }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(question) },
            confirmButton = {
                TextButton(onClick = {
                    val current = action
                    pending = null
                    execute(current.contact, current.kind)
                }) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    pendingGate?.let { action ->
        val target = permissionTarget(action.kind)
        if (target != null) {
            val (pkg, label) = target
            AlertDialog(
                onDismissRequest = { pendingGate = null },
                title = { Text(stringResource(R.string.contacts_perm_title, label)) },
                text = { Text(stringResource(R.string.contacts_perm_text, label)) },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@TextButton
                            pendingGate = null
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        AppPermissionGate.setDecision(pkg, label, UserPreferences.PERMISSION_ALLOW)
                                        ActionLogger.log(context, prefs, ActionLogger.TYPE_PERMISSION, "Autorisé : $label")
                                    }
                                }
                            }
                            performAction(action.contact, action.kind)
                        }) { Text(stringResource(R.string.contacts_perm_allow)) }
                        TextButton(onClick = {
                            if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@TextButton
                            pendingGate = null
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        AppPermissionGate.setDecision(pkg, label, UserPreferences.PERMISSION_ONCE)
                                        ActionLogger.log(context, prefs, ActionLogger.TYPE_PERMISSION, "Une fois : $label")
                                    }
                                }
                            }
                            performAction(action.contact, action.kind)
                        }) { Text(stringResource(R.string.contacts_perm_once)) }
                        TextButton(onClick = {
                            if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@TextButton
                            pendingGate = null
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        AppPermissionGate.setDecision(pkg, label, UserPreferences.PERMISSION_DENY)
                                        ActionLogger.log(context, prefs, ActionLogger.TYPE_PERMISSION, "Refusé : $label")
                                    }
                                }
                                Toast.makeText(context, context.getString(R.string.contacts_perm_denied, label), Toast.LENGTH_SHORT).show()
                            }
                        }) { Text(stringResource(R.string.contacts_perm_deny)) }
                    }
                }
            )
        }
    }
}

@Composable
private fun ContactCard(
    contact: Contact,
    showLearn: Boolean,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onFile: () -> Unit,
    onLearn: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contact.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = contact.phoneNumber ?: stringResource(R.string.contacts_no_number),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showLearn) {
                    TextButton(onClick = onLearn) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.contacts_learn))
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onCall) {
                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.contacts_call))
                }
                OutlinedButton(onClick = onMessage) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.contacts_message))
                }
                OutlinedButton(onClick = onFile) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.contacts_file))
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, onClear: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onClear) {
            Text(stringResource(R.string.contacts_clear))
        }
    }
}
