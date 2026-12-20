package com.harputoglu.orhun.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.harputoglu.orhun.data.local.entity.NoteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MODE_ACTIVE = 0
private const val MODE_ARCHIVED = 1
private const val MODE_TRASH = 2
private const val TRASH_RETENTION_MS = 30L * 24 * 3600 * 1000

private fun shareText(context: Context, title: String, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, if (title.isBlank()) content else "$title\n\n$content")
    }
    runCatching { context.startActivity(Intent.createChooser(intent, null)) }
}

@Composable
fun NotesScreen() {
    val context = LocalContext.current
    val dao = remember { OrhunApp.database.noteDao() }
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable { mutableIntStateOf(MODE_ACTIVE) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var noteToDelete by remember { mutableStateOf<NoteEntity?>(null) }

    val active by dao.getActiveNotes().collectAsState(initial = emptyList())
    val archived by dao.getArchivedNotes().collectAsState(initial = emptyList())
    val trash by dao.getTrashNotes().collectAsState(initial = emptyList())
    val searchResults by dao.searchNotes(query).collectAsState(initial = emptyList())

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            dao.purgeTrashBefore(System.currentTimeMillis() - TRASH_RETENTION_MS)
        }
    }

    if (editorOpen) {
        NoteEditor(
            note = editing,
            onClose = {
                editorOpen = false
                editing = null
            }
        )
    } else {
        val notes = when {
            mode == MODE_ACTIVE && query.isNotBlank() -> searchResults
            mode == MODE_ARCHIVED -> archived
            mode == MODE_TRASH -> trash
            else -> active
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.notes_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    editing = null
                    editorOpen = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.notes_new))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (mode == MODE_ACTIVE) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.notes_search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == MODE_ACTIVE,
                    onClick = { mode = MODE_ACTIVE },
                    label = { Text(stringResource(R.string.notes_filter_active)) }
                )
                FilterChip(
                    selected = mode == MODE_ARCHIVED,
                    onClick = { mode = MODE_ARCHIVED },
                    label = { Text(stringResource(R.string.notes_filter_archived)) }
                )
                FilterChip(
                    selected = mode == MODE_TRASH,
                    onClick = { mode = MODE_TRASH },
                    label = { Text(stringResource(R.string.notes_filter_trash)) }
                )
            }
            if (mode == MODE_TRASH) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.notes_trash_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (trash.isNotEmpty()) {
                        TextButton(onClick = {
                            scope.launch(Dispatchers.IO) { dao.emptyTrash() }
                        }) {
                            Text(stringResource(R.string.notes_empty_trash))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (notes.isEmpty()) {
                Text(
                    text = stringResource(
                        if (mode == MODE_TRASH) R.string.notes_trash_empty else R.string.notes_empty
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            inTrash = mode == MODE_TRASH,
                            onClick = {
                                editing = note
                                editorOpen = true
                            },
                            onTogglePin = {
                                scope.launch(Dispatchers.IO) {
                                    dao.updateNote(
                                        note.copy(
                                            isPinned = !note.isPinned,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            },
                            onToggleArchive = {
                                scope.launch(Dispatchers.IO) {
                                    dao.updateNote(
                                        note.copy(
                                            isArchived = !note.isArchived,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            },
                            onDelete = {
                                if (mode == MODE_TRASH) {
                                    noteToDelete = note
                                } else {
                                    scope.launch(Dispatchers.IO) {
                                        dao.updateNote(note.copy(deletedAt = System.currentTimeMillis()))
                                    }
                                }
                            },
                            onRestore = {
                                scope.launch(Dispatchers.IO) {
                                    dao.updateNote(note.copy(deletedAt = null))
                                }
                            },
                            onShare = { shareText(context, note.title, note.content) }
                        )
                    }
                }
            }
        }
    }

    noteToDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            title = { Text(stringResource(R.string.notes_delete_forever)) },
            text = { Text(stringResource(R.string.notes_confirm_delete)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch(Dispatchers.IO) { dao.deleteNote(note) }
                    noteToDelete = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { noteToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun NoteCard(
    note: NoteEntity,
    inTrash: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onShare: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !inTrash) { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = note.title.ifBlank { stringResource(R.string.notes_untitled) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (note.isPinned) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = stringResource(R.string.notes_pinned),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (note.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = note.content,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            val meta = buildString {
                append(note.category)
                if (note.tags.isNotBlank()) append(" • ").append(note.tags)
                append(" • ").append(formatDateTime(note.updatedAt))
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (inTrash) {
                    IconButton(onClick = onRestore) {
                        Icon(
                            Icons.Default.RestoreFromTrash,
                            contentDescription = stringResource(R.string.notes_restore)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.notes_delete_forever)
                        )
                    }
                } else {
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = stringResource(R.string.notes_pin)
                        )
                    }
                    IconButton(onClick = onToggleArchive) {
                        Icon(
                            if (note.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                            contentDescription = stringResource(
                                if (note.isArchived) R.string.notes_unarchive else R.string.notes_archive
                            )
                        )
                    }
                    IconButton(onClick = onShare) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = stringResource(R.string.notes_share)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.notes_delete)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteEditor(note: NoteEntity?, onClose: () -> Unit) {
    val context = LocalContext.current
    val dao = remember { OrhunApp.database.noteDao() }
    val scope = rememberCoroutineScope()
    val isNew = note == null || note.id == 0L

    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }
    var content by remember(note?.id) { mutableStateOf(note?.content ?: "") }
    var category by remember(note?.id) { mutableStateOf(note?.category ?: "Général") }
    var tags by remember(note?.id) { mutableStateOf(note?.tags ?: "") }
    var pinned by remember(note?.id) { mutableStateOf(note?.isPinned ?: false) }
    var showExport by remember { mutableStateOf(false) }
    var showRunes by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back)
                )
            }
            Text(
                text = stringResource(if (isNew) R.string.notes_new else R.string.notes_edit),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                if (title.isBlank() && content.isBlank()) {
                    onClose()
                } else {
                    val now = System.currentTimeMillis()
                    val entity = (note ?: NoteEntity(title = "", content = "")).copy(
                        title = title.trim(),
                        content = content,
                        category = category.trim().ifEmpty { "Général" },
                        tags = tags.trim(),
                        isPinned = pinned,
                        updatedAt = now
                    )
                    scope.launch(Dispatchers.IO) {
                        if (isNew) dao.insertNote(entity) else dao.updateNote(entity)
                    }
                    Toast.makeText(context, R.string.notes_saved, Toast.LENGTH_SHORT).show()
                    onClose()
                }
            }) {
                Text(stringResource(R.string.notes_save))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(stringResource(R.string.notes_title_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text(stringResource(R.string.notes_content_label)) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp),
            minLines = 8
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = category,
            onValueChange = { category = it },
            label = { Text(stringResource(R.string.notes_category_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = tags,
            onValueChange = { tags = it },
            label = { Text(stringResource(R.string.notes_tags_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.notes_pin),
                modifier = Modifier.weight(1f)
            )
            Switch(checked = pinned, onCheckedChange = { pinned = it })
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = clipboard.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                    .orEmpty()
                if (pasted.isNotEmpty()) {
                    content = if (content.isEmpty()) pasted else content + "\n" + pasted
                }
            }) {
                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.notes_paste))
            }
            OutlinedButton(onClick = { showExport = true }) {
                Text(stringResource(R.string.notes_export))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = { showRunes = true },
            enabled = content.isNotBlank()
        ) {
            Text(stringResource(R.string.tools_runes_title))
        }
    }

    if (showExport) {
        ExportDialog(
            title = title,
            content = content,
            onDismiss = { showExport = false },
            onFinished = {}
        )
    }

    if (showRunes) {
        RunesDialog(
            text = content,
            onDismiss = { showRunes = false },
            onInsert = { runes ->
                content = if (content.isBlank()) runes else content.trimEnd() + "\n" + runes
            }
        )
    }
}
