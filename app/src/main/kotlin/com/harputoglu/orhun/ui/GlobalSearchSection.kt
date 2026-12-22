package com.harputoglu.orhun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.data.repository.ContactRepository
import com.harputoglu.orhun.util.FileSearch
import com.harputoglu.orhun.util.GlobalSearch
import com.harputoglu.orhun.util.SearchHit
import com.harputoglu.orhun.util.SearchItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun typeLabel(type: String): Int = when (type) {
    GlobalSearch.TYPE_NOTES -> R.string.finsearch_notes
    GlobalSearch.TYPE_DOCUMENTS -> R.string.finsearch_documents
    GlobalSearch.TYPE_CHATS -> R.string.finsearch_chats
    GlobalSearch.TYPE_COMMANDS -> R.string.finsearch_commands
    GlobalSearch.TYPE_SCENARIOS -> R.string.finsearch_scenarios
    GlobalSearch.TYPE_TRANSLATIONS -> R.string.finsearch_translations
    GlobalSearch.TYPE_CONTACTS -> R.string.finsearch_contacts
    GlobalSearch.TYPE_FILES -> R.string.finsearch_files
    else -> R.string.finsearch_other
}

/**
 * Section « Recherche globale » des outils : cherche en une fois dans les notes,
 * documents, historique, commandes, scénarios, traductions, contacts et fichiers locaux.
 * Lecture seule, aucune écriture ni journal (compatible incognito).
 */
@Composable
fun GlobalSearchSection() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf<List<Pair<String, List<SearchHit>>>>(emptyList()) }

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty() || searching) return
        searching = true
        searched = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { collectSearch(prefs, q) }.getOrDefault(emptyList())
            }
            groups = GlobalSearch.group(result)
            searching = false
            searched = true
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.finsearch_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(80) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.finsearch_hint)) },
                    singleLine = true,
                    enabled = !searching
                )
                Spacer(modifier = Modifier.width(6.dp))
                Button(onClick = { runSearch() }, enabled = !searching && query.isNotBlank()) {
                    Text(stringResource(R.string.finsearch_search))
                }
            }
            if (searching) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.finsearch_search), style = MaterialTheme.typography.bodySmall)
                }
            } else if (!searched) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.finsearch_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (groups.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.finsearch_no_result),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                groups.forEach { (type, hits) ->
                    Text(
                        text = stringResource(typeLabel(type)),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    hits.forEach { hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = hit.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (hit.snippet.isNotBlank() && hit.snippet != hit.title) {
                                Text(
                                    text = hit.snippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (hit.meta.isNotBlank()) {
                                Text(
                                    text = hit.meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

/** Rassemble les éléments locaux du profil actif et filtre avec [GlobalSearch]. */
private suspend fun collectSearch(prefs: UserPreferences, query: String): List<SearchHit> {
    val profileId = prefs.activeProfileId
    val db = OrhunApp.database
    val items = ArrayList<SearchItem>()

    val notes = runCatching {
        db.noteDao().getActiveNotesForProfile(profileId).first() +
            db.noteDao().getArchivedNotesForProfile(profileId).first()
    }.getOrDefault(emptyList())
    notes.forEach { n ->
        items.add(
            SearchItem(
                type = GlobalSearch.TYPE_NOTES,
                title = n.title,
                body = n.content,
                meta = listOf(n.category, n.tags).filter { it.isNotBlank() }.joinToString(" · ")
            )
        )
    }

    val docs = runCatching { db.documentDao().getAllDocumentsForProfile(profileId).first() }
        .getOrDefault(emptyList())
    docs.forEach { d ->
        items.add(SearchItem(GlobalSearch.TYPE_DOCUMENTS, d.title, d.content, d.templateId))
    }

    val chats = runCatching { db.chatDao().getAllChatsForProfile(profileId).first() }
        .getOrDefault(emptyList())
    chats.takeLast(500).forEach { c ->
        items.add(
            SearchItem(
                type = GlobalSearch.TYPE_CHATS,
                title = if (c.sender == "user") "Moi" else "Orhun",
                body = c.message
            )
        )
    }

    val commands = runCatching { db.customCommandDao().observeAllForProfile(profileId).first() }
        .getOrDefault(emptyList())
    commands.forEach { c ->
        items.add(SearchItem(GlobalSearch.TYPE_COMMANDS, c.phrase, c.action, c.category))
    }

    val scenarios = runCatching { db.scenarioDao().observeAllForProfile(profileId).first() }
        .getOrDefault(emptyList())
    scenarios.forEach { s ->
        items.add(SearchItem(GlobalSearch.TYPE_SCENARIOS, s.name, "${s.conditionValue} → ${s.actionValue}"))
    }

    val translations = runCatching { db.translationHistoryDao().getRecent(500) }.getOrDefault(emptyList())
    translations.forEach { t ->
        items.add(
            SearchItem(
                type = GlobalSearch.TYPE_TRANSLATIONS,
                title = t.sourceText.take(80),
                body = t.translatedText,
                meta = "${t.sourceLang} → ${t.targetLang}"
            )
        )
    }

    val contacts = runCatching {
        ContactRepository(OrhunApp.appContext).searchContacts(query).take(30)
    }.getOrDefault(emptyList())
    contacts.forEach { c ->
        items.add(
            SearchItem(
                type = GlobalSearch.TYPE_CONTACTS,
                title = c.name,
                body = listOfNotNull(c.phoneNumber, c.email).joinToString(" · "),
                meta = c.phoneNumber.orEmpty()
            )
        )
    }

    val files = runCatching { FileSearch.search(OrhunApp.appContext, query, 30) }.getOrDefault(emptyList())
    files.forEach { f ->
        items.add(
            SearchItem(
                type = GlobalSearch.TYPE_FILES,
                title = f.name,
                body = f.mime,
                meta = f.path
            )
        )
    }

    return GlobalSearch.search(items, query, perType = 5)
}
