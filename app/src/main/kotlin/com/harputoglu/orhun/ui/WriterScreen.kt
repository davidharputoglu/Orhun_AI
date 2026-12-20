package com.harputoglu.orhun.ui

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.harputoglu.orhun.data.local.entity.DocumentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class TemplateOption(val id: String, val name: String, val content: String)

@Composable
fun WriterScreen() {
    val dao = remember { OrhunApp.database.documentDao() }
    val scope = rememberCoroutineScope()
    val documents by dao.getAllDocuments().collectAsState(initial = emptyList())

    var editing by remember { mutableStateOf<DocumentEntity?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var showTemplates by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<DocumentEntity?>(null) }

    val templates = listOf(
        TemplateOption(
            "blank",
            stringResource(R.string.writer_template_blank),
            ""
        ),
        TemplateOption(
            "letter",
            stringResource(R.string.writer_template_letter),
            stringResource(R.string.writer_tpl_letter_content)
        ),
        TemplateOption(
            "email",
            stringResource(R.string.writer_template_email),
            stringResource(R.string.writer_tpl_email_content)
        ),
        TemplateOption(
            "report",
            stringResource(R.string.writer_template_report),
            stringResource(R.string.writer_tpl_report_content)
        ),
        TemplateOption(
            "motivation",
            stringResource(R.string.writer_template_motivation),
            stringResource(R.string.writer_tpl_motivation_content)
        ),
        TemplateOption(
            "social",
            stringResource(R.string.writer_template_social),
            stringResource(R.string.writer_tpl_social_content)
        )
    )

    if (editorOpen) {
        DocumentEditor(
            document = editing,
            onClose = {
                editorOpen = false
                editing = null
            }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.writer_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { showTemplates = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.writer_new))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.writer_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (documents.isEmpty()) {
                Text(
                    text = stringResource(R.string.writer_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(documents, key = { it.id }) { document ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editing = document
                                    editorOpen = true
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = document.title.ifBlank {
                                            stringResource(R.string.writer_untitled)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (document.content.isNotBlank()) {
                                        Text(
                                            text = document.content,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            R.string.writer_updated,
                                            formatDateTime(document.updatedAt)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { deleteTarget = document }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.action_delete)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTemplates) {
        AlertDialog(
            onDismissRequest = { showTemplates = false },
            title = { Text(stringResource(R.string.writer_templates)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    templates.forEach { template ->
                        TextButton(
                            onClick = {
                                showTemplates = false
                                if (template.id == "blank") {
                                    editing = null
                                    editorOpen = true
                                } else {
                                    scope.launch {
                                        val now = System.currentTimeMillis()
                                        val entity = DocumentEntity(
                                            title = template.name,
                                            content = template.content,
                                            templateId = template.id,
                                            createdAt = now,
                                            updatedAt = now
                                        )
                                        val id = withContext(Dispatchers.IO) {
                                            dao.insertDocument(entity)
                                        }
                                        editing = entity.copy(id = id)
                                        editorOpen = true
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(template.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplates = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    deleteTarget?.let { document ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.writer_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch(Dispatchers.IO) { dao.deleteDocument(document) }
                    deleteTarget = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun DocumentEditor(document: DocumentEntity?, onClose: () -> Unit) {
    val context = LocalContext.current
    val dao = remember { OrhunApp.database.documentDao() }
    val scope = rememberCoroutineScope()

    var title by remember(document?.id) { mutableStateOf(document?.title ?: "") }
    var content by remember(document?.id) { mutableStateOf(document?.content ?: "") }
    var showExport by remember { mutableStateOf(false) }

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
                text = stringResource(
                    if (document == null || document.id == 0L) R.string.writer_new
                    else R.string.writer_edit
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                val now = System.currentTimeMillis()
                val entity = (document ?: DocumentEntity(title = "", content = "")).copy(
                    title = title.trim().ifEmpty { "Sans titre" },
                    content = content,
                    updatedAt = now
                )
                scope.launch(Dispatchers.IO) {
                    if (entity.id == 0L) dao.insertDocument(entity) else dao.updateDocument(entity)
                }
                Toast.makeText(context, R.string.writer_saved, Toast.LENGTH_SHORT).show()
                onClose()
            }) {
                Text(stringResource(R.string.notes_save))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(stringResource(R.string.writer_doc_title)) },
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
                .heightIn(min = 280.dp),
            minLines = 12
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showExport = true }) {
                Text(stringResource(R.string.notes_export))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.writer_warning),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showExport) {
        ExportDialog(
            title = title,
            content = content,
            onDismiss = { showExport = false },
            onFinished = {}
        )
    }
}
