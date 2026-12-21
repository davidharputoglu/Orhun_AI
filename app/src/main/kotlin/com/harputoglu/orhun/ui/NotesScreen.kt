package com.harputoglu.orhun.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.entity.NoteVersionEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.RichMarker
import com.harputoglu.orhun.util.RichStyle
import com.harputoglu.orhun.util.RichText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val MODE_ACTIVE = 0
private const val MODE_ARCHIVED = 1
private const val MODE_TRASH = 2
private const val TRASH_RETENTION_MS = 30L * 24 * 3600 * 1000
internal const val NOTE_IMAGES_DIR = "note_images"

private fun shareText(context: Context, title: String, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, if (title.isBlank()) content else "$title\n\n$content")
    }
    runCatching { context.startActivity(Intent.createChooser(intent, null)) }
}

/** Copie une image choisie ou partagée dans le dossier privé des notes ; retourne son nom de fichier. */
internal fun copyImageToNoteDir(context: Context, uri: Uri): String? = runCatching {
    if (com.harputoglu.orhun.util.IncognitoWriteGate.isIncognito(context)) return null
    val dir = com.harputoglu.orhun.util.StorageManager.noteImagesDir(context).apply { mkdirs() }
    val mime = context.contentResolver.getType(uri).orEmpty()
    val ext = when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("gif") -> "gif"
        else -> "jpg"
    }
    val name = "img_${UUID.randomUUID()}.$ext"
    val out = File(dir, name)
    context.contentResolver.openInputStream(uri)?.use { input ->
        out.outputStream().use { output -> input.copyTo(output) }
    } ?: return@runCatching null
    name
}.getOrNull()

/** Enregistre l'ancienne version d'une note (historique illimité). */
private suspend fun recordNoteVersion(old: NoteEntity) {
    runCatching {
        val vDao = OrhunApp.database.noteVersionDao()
        vDao.insert(
            NoteVersionEntity(
                noteId = old.id,
                title = old.title,
                content = old.content,
                imagePaths = old.imagePaths,
                savedAt = System.currentTimeMillis()
            )
        )
    }
}

/** Rendu formaté du mini-formatage des notes (**gras**, *italique*, __souligné__, couleurs). */
@Composable
fun RichTextView(
    source: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium
) {
    val doc = remember(source) { RichText.parse(source) }
    val annotated = remember(doc) {
        buildAnnotatedString {
            append(doc.text)
            doc.spans.forEach { span ->
                val start = span.start.coerceIn(0, doc.text.length)
                val end = span.end.coerceIn(start, doc.text.length)
                if (end <= start) return@forEach
                val spanStyle = when (span.style) {
                    RichStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                    RichStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                    RichStyle.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
                    RichStyle.RED -> SpanStyle(color = Color(0xFFD32F2F))
                    RichStyle.BLUE -> SpanStyle(color = Color(0xFF1976D2))
                    RichStyle.GREEN -> SpanStyle(color = Color(0xFF2E7D32))
                }
                addStyle(spanStyle, start, end)
            }
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
fun NotesScreen() {
    val context = LocalContext.current
    val dao = remember { OrhunApp.database.noteDao() }
    val scope = rememberCoroutineScope()
    val prefs = remember { UserPreferences(context) }
    val profileId = prefs.activeProfileId

    var mode by rememberSaveable { mutableIntStateOf(MODE_ACTIVE) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var noteToDelete by remember { mutableStateOf<NoteEntity?>(null) }

    val active by remember(profileId) { dao.getActiveNotesForProfile(profileId) }
        .collectAsState(initial = emptyList())
    val archived by remember(profileId) { dao.getArchivedNotesForProfile(profileId) }
        .collectAsState(initial = emptyList())
    val trash by remember(profileId) { dao.getTrashNotesForProfile(profileId) }
        .collectAsState(initial = emptyList())
    val searchResults by remember(profileId, query) { dao.searchNotesForProfile(profileId, query) }
        .collectAsState(initial = emptyList())

    fun blockedEdit(): Boolean {
        if (!prefs.incognito) return false
        Toast.makeText(context, R.string.incognito_edit_blocked, Toast.LENGTH_SHORT).show()
        return true
    }

    LaunchedEffect(Unit) {
        if (!prefs.incognito) {
            withContext(Dispatchers.IO) {
                dao.purgeTrashBefore(System.currentTimeMillis() - TRASH_RETENTION_MS)
            }
        }
    }

    if (editorOpen) {
        NoteEditor(
            note = editing,
            profileId = profileId,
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
                            if (!blockedEdit()) {
                                scope.launch(Dispatchers.IO) { dao.emptyTrash() }
                            }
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
                                if (!blockedEdit()) {
                                    scope.launch(Dispatchers.IO) {
                                        dao.updateNote(
                                            note.copy(
                                                isPinned = !note.isPinned,
                                                updatedAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                }
                            },
                            onToggleArchive = {
                                if (!blockedEdit()) {
                                    scope.launch(Dispatchers.IO) {
                                        dao.updateNote(
                                            note.copy(
                                                isArchived = !note.isArchived,
                                                updatedAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                }
                            },
                            onDelete = {
                                if (!blockedEdit()) {
                                    if (mode == MODE_TRASH) {
                                        noteToDelete = note
                                    } else {
                                        scope.launch(Dispatchers.IO) {
                                            dao.updateNote(note.copy(deletedAt = System.currentTimeMillis()))
                                        }
                                    }
                                }
                            },
                            onRestore = {
                                if (!blockedEdit()) {
                                    scope.launch(Dispatchers.IO) {
                                        dao.updateNote(note.copy(deletedAt = null))
                                    }
                                }
                            },
                            onShare = {
                                shareText(context, note.title, RichText.plainText(note.content))
                            }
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
                    if (!blockedEdit()) {
                        scope.launch(Dispatchers.IO) { dao.deleteNote(note) }
                        noteToDelete = null
                    }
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
    val preview = remember(note.content) { RichText.plainText(note.content) }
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
            if (preview.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = preview,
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
                val imageCount = note.imagePaths.split('\n').count { it.isNotBlank() }
                if (imageCount > 0) append(" • ").append(imageCount).append(" 🖼")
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
private fun NoteEditor(note: NoteEntity?, profileId: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val dao = remember { OrhunApp.database.noteDao() }
    val scope = rememberCoroutineScope()
    val prefs = remember { UserPreferences(context) }
    val isNew = note == null || note.id == 0L

    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }
    var contentField by remember(note?.id) { mutableStateOf(TextFieldValue(note?.content ?: "")) }
    var category by remember(note?.id) { mutableStateOf(note?.category ?: "Général") }
    var tags by remember(note?.id) { mutableStateOf(note?.tags ?: "") }
    var pinned by remember(note?.id) { mutableStateOf(note?.isPinned ?: false) }
    var images by remember(note?.id) {
        mutableStateOf(note?.imagePaths?.split('\n')?.filter { it.isNotBlank() } ?: emptyList())
    }
    val undoStack = remember(note?.id) { mutableStateListOf<String>() }
    val redoStack = remember(note?.id) { mutableStateListOf<String>() }
    var showExport by remember { mutableStateOf(false) }
    var showRunes by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    val content = contentField.text

    fun replaceContent(newText: String, selection: TextRange? = null) {
        if (newText != contentField.text) {
            undoStack.add(contentField.text)
            redoStack.clear()
        }
        contentField = TextFieldValue(newText, selection ?: TextRange(newText.length))
    }

    fun applyMarker(marker: RichMarker) {
        val result = RichText.wrapSelection(
            contentField.text,
            contentField.selection.min,
            contentField.selection.max,
            marker
        )
        undoStack.add(contentField.text)
        redoStack.clear()
        contentField = TextFieldValue(
            result.text,
            TextRange(result.selectionStart, result.selectionEnd)
        )
    }

    fun undo() {
        if (undoStack.isNotEmpty()) {
            redoStack.add(contentField.text)
            val previous = undoStack.removeAt(undoStack.lastIndex)
            contentField = TextFieldValue(previous, TextRange(previous.length))
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            undoStack.add(contentField.text)
            val next = redoStack.removeAt(redoStack.lastIndex)
            contentField = TextFieldValue(next, TextRange(next.length))
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (prefs.incognito) {
                Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            } else {
                scope.launch {
                    val name = withContext(Dispatchers.IO) { copyImageToNoteDir(context, uri) }
                    if (name != null) {
                        images = images + name
                    } else {
                        Toast.makeText(context, R.string.notes2_image_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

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
                if (title.isBlank() && content.isBlank() && images.isEmpty()) {
                    onClose()
                } else if (prefs.incognito) {
                    Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
                } else {
                    val now = System.currentTimeMillis()
                    val old = note
                    val entity = (old ?: NoteEntity(title = "", content = "")).copy(
                        title = title.trim(),
                        content = content,
                        category = category.trim().ifEmpty { "Général" },
                        tags = tags.trim(),
                        isPinned = pinned,
                        updatedAt = now,
                        imagePaths = images.joinToString("\n"),
                        profileId = old?.profileId?.takeIf { it != 0L } ?: profileId
                    )
                    scope.launch(Dispatchers.IO) {
                        if (isNew || old == null) {
                            dao.insertNote(entity)
                        } else {
                            recordNoteVersion(old)
                            dao.updateNote(entity)
                        }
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
            value = contentField,
            onValueChange = { newValue ->
                if (newValue.text != contentField.text) {
                    undoStack.add(contentField.text)
                    redoStack.clear()
                }
                contentField = newValue
            },
            label = { Text(stringResource(R.string.notes_content_label)) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp),
            minLines = 8
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.notes2_formats_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                RichMarker.BOLD to R.string.notes2_fmt_bold,
                RichMarker.ITALIC to R.string.notes2_fmt_italic,
                RichMarker.UNDERLINE to R.string.notes2_fmt_underline,
                RichMarker.RED to R.string.notes2_fmt_red,
                RichMarker.BLUE to R.string.notes2_fmt_blue,
                RichMarker.GREEN to R.string.notes2_fmt_green
            ).forEach { (marker, label) ->
                OutlinedButton(onClick = { applyMarker(marker) }) {
                    Text(stringResource(label))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { undo() }, enabled = undoStack.isNotEmpty()) {
                Text(stringResource(R.string.notes2_undo))
            }
            TextButton(onClick = { redo() }, enabled = redoStack.isNotEmpty()) {
                Text(stringResource(R.string.notes2_redo))
            }
        }
        if (content.isNotBlank()) {
            Text(
                text = stringResource(R.string.notes2_preview),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                RichTextView(source = content, modifier = Modifier.padding(12.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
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
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.notes_pin),
                modifier = Modifier.weight(1f)
            )
            Switch(checked = pinned, onCheckedChange = { pinned = it })
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(onClick = {
            if (prefs.incognito) {
                Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            } else {
                runCatching {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            }
        }) {
            Text(stringResource(R.string.notes2_add_image))
        }
        if (images.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.notes2_images_label),
                style = MaterialTheme.typography.labelLarge
            )
            images.forEach { name ->
                Spacer(modifier = Modifier.height(4.dp))
                AsyncImage(
                    model = File(com.harputoglu.orhun.util.StorageManager.noteImagesDir(context), name),
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                )
                TextButton(onClick = { images = images - name }) {
                    Text(stringResource(R.string.notes2_remove_image))
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = clipboard.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                    .orEmpty()
                if (pasted.isNotEmpty()) {
                    val newText = if (contentField.text.isEmpty()) pasted else contentField.text + "\n" + pasted
                    replaceContent(newText)
                }
            }) {
                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.notes_paste))
            }
            OutlinedButton(onClick = {
                if (prefs.incognito) {
                    Toast.makeText(context, R.string.sec2_write_incognito_note, Toast.LENGTH_SHORT).show()
                    return@OutlinedButton
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = clipboard.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (pasted.isEmpty()) {
                    Toast.makeText(context, R.string.sec2_write_clipboard_empty, Toast.LENGTH_SHORT).show()
                } else {
                    val start = contentField.selection.min.coerceIn(0, contentField.text.length)
                    val before = contentField.text.substring(0, start)
                    val after = contentField.text.substring(start)
                    val prefix = if (before.isNotEmpty() && !before.endsWith("\n") && !before.endsWith(" ")) "\n" else ""
                    val suffix = if (after.isNotEmpty() && !after.startsWith("\n")) "\n" else ""
                    val insertion = prefix + pasted + suffix
                    val newText = before + insertion + after
                    replaceContent(newText, TextRange((before + insertion).length))
                    Toast.makeText(context, R.string.sec2_write_link_pasted, Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(stringResource(R.string.sec2_write_paste_link))
            }
            OutlinedButton(onClick = {
                if (prefs.incognito) {
                    Toast.makeText(context, R.string.incognito_export_blocked, Toast.LENGTH_SHORT).show()
                } else {
                    showExport = true
                }
            }) {
                Text(stringResource(R.string.notes_export))
            }
            OutlinedButton(
                onClick = { showRunes = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_runes_title))
            }
            OutlinedButton(
                onClick = { showHistory = true },
                enabled = !isNew && note != null
            ) {
                Text(stringResource(R.string.notes2_history))
            }
        }
    }

    if (showExport) {
        ExportDialog(
            title = title,
            content = RichText.plainText(contentField.text),
            onDismiss = { showExport = false },
            onFinished = {}
        )
    }

    if (showRunes) {
        RunesDialog(
            text = RichText.plainText(contentField.text),
            onDismiss = { showRunes = false },
            onInsert = { runes ->
                val newText =
                    if (contentField.text.isBlank()) runes
                    else contentField.text.trimEnd() + "\n" + runes
                replaceContent(newText)
            }
        )
    }

    if (showHistory && note != null) {
        NoteHistoryDialog(
            noteId = note.id,
            currentContent = contentField.text,
            onRestore = { version ->
                title = version.title
                contentField = TextFieldValue(version.content, TextRange(version.content.length))
                images = version.imagePaths.split('\n').filter { it.isNotBlank() }
                if (version.content != content) {
                    undoStack.add(content)
                    redoStack.clear()
                }
                showHistory = false
            },
            onDismiss = { showHistory = false }
        )
    }
}

@Composable
private fun NoteHistoryDialog(
    noteId: Long,
    currentContent: String,
    onRestore: (NoteVersionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val dao = remember { OrhunApp.database.noteVersionDao() }
    val versions by dao.observeForNote(noteId).collectAsState(initial = emptyList())
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.notes2_history_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (versions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.notes2_history_empty),
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    versions.forEach { version ->
                        TextButton(
                            onClick = {
                                selectedId = if (selectedId == version.id) null else version.id
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = formatDateTime(version.savedAt),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = version.title.ifBlank {
                                        stringResource(R.string.notes_untitled)
                                    } + " — " + RichText.plainText(version.content).take(60),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (selectedId == version.id) {
                            Text(
                                text = stringResource(R.string.notes2_history_current),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RichTextView(
                                    source = currentContent,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.notes2_history_version),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RichTextView(
                                    source = version.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Row {
                                TextButton(onClick = {
                                    if (prefs.incognito) {
                                        Toast.makeText(context, R.string.incognito_edit_blocked, Toast.LENGTH_SHORT).show()
                                    } else {
                                        onRestore(version)
                                    }
                                }) {
                                    Text(stringResource(R.string.notes2_history_restore))
                                }
                                TextButton(onClick = {
                                    if (prefs.incognito) {
                                        Toast.makeText(context, R.string.incognito_edit_blocked, Toast.LENGTH_SHORT).show()
                                    } else {
                                        scope.launch(Dispatchers.IO) { dao.deleteForNote(noteId) }
                                        selectedId = null
                                    }
                                }) {
                                    Text(stringResource(R.string.notes2_history_clear))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.runes_dialog_close))
            }
        }
    )
}
