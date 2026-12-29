package com.harputoglu.orhun.ui

import android.widget.Toast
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.AiErrors
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.GenerateResult
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.PromptBuilder
import com.harputoglu.orhun.ai.WriterAiStatus
import com.harputoglu.orhun.ai.WriterOnlineBlocker
import com.harputoglu.orhun.data.local.entity.DocumentEntity
import com.harputoglu.orhun.data.local.entity.DocumentVersionEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.DiffKind
import com.harputoglu.orhun.util.DiffLine
import com.harputoglu.orhun.util.InternetGate
import com.harputoglu.orhun.util.OrkhonRunes
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.util.StyleStore
import com.harputoglu.orhun.util.VersionCompare
import com.harputoglu.orhun.util.WriterPlan
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class TemplateOption(val id: String, val name: String, val content: String)

private data class PendingDraft(val entity: DocumentEntity, val notice: String?)

private enum class RetryChoice { RETRY, SAVE, DISCARD }

private data class PendingRetry(val notice: String?, val decision: CompletableDeferred<RetryChoice>)

private data class PendingConsent(val decision: CompletableDeferred<Boolean>)

@Composable
fun WriterScreen() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val profileId = prefs.activeProfileId
    val dao = remember { OrhunApp.database.documentDao() }
    val scope = rememberCoroutineScope()
    val documents by remember(profileId) { dao.getAllDocumentsForProfile(profileId) }
        .collectAsState(initial = emptyList())

    var editing by remember { mutableStateOf<DocumentEntity?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var editorNotice by remember { mutableStateOf<String?>(null) }
    var showTemplates by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<DocumentEntity?>(null) }

    fun blockedEdit(): Boolean {
        if (!prefs.incognito) return false
        Toast.makeText(context, R.string.incognito_edit_blocked, Toast.LENGTH_SHORT).show()
        return true
    }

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
            profileId = profileId,
            notice = editorNotice,
            onClose = {
                editorOpen = false
                editing = null
                editorNotice = null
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
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { showAi = true }) {
                Text(stringResource(R.string.writer_ai_title))
            }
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
                                    editorNotice = null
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
                                IconButton(onClick = {
                                    if (!blockedEdit()) deleteTarget = document
                                }) {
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
                                    editorNotice = null
                                    editorOpen = true
                                } else if (prefs.incognito) {
                                    Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
                                } else {
                                    scope.launch {
                                        val now = System.currentTimeMillis()
                                        val entity = DocumentEntity(
                                            title = template.name,
                                            content = template.content,
                                            templateId = template.id,
                                            createdAt = now,
                                            updatedAt = now,
                                            profileId = profileId
                                        )
                                        val id = withContext(Dispatchers.IO) {
                                            dao.insertDocument(entity)
                                        }
                                        editing = entity.copy(id = id)
                                        editorNotice = null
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
                    if (!blockedEdit()) {
                        scope.launch(Dispatchers.IO) { dao.deleteDocument(document) }
                        deleteTarget = null
                    }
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

    if (showAi) {
        WriterAiDialog(
            onDismiss = { showAi = false },
            onCreated = { doc, notice ->
                showAi = false
                editing = doc
                editorNotice = notice
                editorOpen = true
            }
        )
    }
}

@Composable
private fun WriterAiDialog(onDismiss: () -> Unit, onCreated: (DocumentEntity, String?) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    val dao = remember { OrhunApp.database.documentDao() }
    var prompt by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("normal") }
    var customStyle by remember { mutableStateOf(prefs.writerCustomStyle) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var warning by remember { mutableStateOf<String?>(null) }
    var partial by remember { mutableStateOf("") }
    var stopRequested by remember { mutableStateOf(false) }
    var localGenerationId by remember { mutableStateOf<Long?>(null) }
    var onlineJob by remember { mutableStateOf<Job?>(null) }
    var targetChars by remember { mutableStateOf(0) }
    var pendingDraft by remember { mutableStateOf<PendingDraft?>(null) }
    var pendingRetry by remember { mutableStateOf<PendingRetry?>(null) }
    var pendingConsent by remember { mutableStateOf<PendingConsent?>(null) }

    // Si la fenêtre se ferme (changement d'écran, retour, destruction) pendant une
    // génération, annuler la génération locale et la requête en ligne.
    DisposableEffect(Unit) {
        onDispose {
            pendingConsent?.decision?.complete(false)
            localGenerationId?.let { LlmEngine.cancelGeneration(it) }
            onlineJob?.cancel()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy && pendingDraft == null && pendingRetry == null && pendingConsent == null) onDismiss() },
        title = { Text(stringResource(R.string.writer_ai_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(stringResource(R.string.writer_ai_prompt)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    enabled = !busy
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.writer_pages_limit, WriterPlan.MAX_REQUEST_PAGES),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.writer_ai_style), style = MaterialTheme.typography.labelLarge)
                val styles = listOf(
                    "normal" to R.string.writer_ai_normal,
                    "mine" to R.string.writer_ai_mine,
                    "formal" to R.string.writer_ai_formal,
                    "casual" to R.string.writer_ai_casual,
                    "pro" to R.string.writer_ai_pro,
                    "legal" to R.string.sec2_write_style_legal,
                    "creative" to R.string.sec2_write_style_creative,
                    "academic" to R.string.sec2_write_style_academic,
                    "custom" to R.string.sec2_write_style_custom
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    styles.forEach { (key, label) ->
                        FilterChip(
                            selected = style == key,
                            onClick = { style = key },
                            label = { Text(stringResource(label)) }
                        )
                    }
                }
                if (style == "custom") {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customStyle,
                        onValueChange = {
                            customStyle = it.take(500)
                            if (!prefs.incognito) prefs.writerCustomStyle = customStyle
                        },
                        label = { Text(stringResource(R.string.sec2_write_custom_label)) },
                        placeholder = { Text(stringResource(R.string.sec2_write_custom_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        enabled = !busy
                    )
                }
                if (busy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val target = targetChars
                    if (target > 0 && partial.isNotEmpty()) {
                        val progress = (partial.length.toFloat() / target).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${(progress * 100).toInt()} %",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = partial.takeLast(600).ifBlank { stringResource(R.string.ai_thinking) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                warning?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                error?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(enabled = prompt.isNotBlank() && !busy && pendingRetry == null && pendingConsent == null, onClick = {
                if (prompt.isBlank()) {
                    error = context.getString(R.string.writer_ai_need_prompt)
                    return@Button
                }
                if (prefs.incognito) {
                    error = context.getString(R.string.writer_ai_incognito)
                    return@Button
                }
                val userPrompt = prompt.trim()
                val chosenStyle = style
                val chosenCustomStyle = customStyle
                busy = true
                error = null
                warning = null
                pendingDraft = null
                pendingRetry = null
                partial = ""
                stopRequested = false
                localGenerationId = null
                onlineJob?.cancel()
                onlineJob = null
                targetChars = 0
                scope.launch {
                    val onlineEnabled = withContext(Dispatchers.IO) {
                        runCatching { OnlineLlm.isEnabled(context) }.getOrDefault(false)
                    }
                    val hasOnlineAccount = withContext(Dispatchers.IO) {
                        runCatching { OnlineLlm.configuredServices(context).isNotEmpty() }.getOrDefault(false)
                    }
                    val childRestricted = runCatching { ProfileStore.isChildRestricted(prefs) }.getOrDefault(false)
                    val internetDecision = InternetGate.check(
                        incognito = prefs.incognito,
                        mode = prefs.internetMode,
                        consent = prefs.internetConsent,
                        childRestricted = childRestricted
                    )
                    var onlineBlocker = WriterAiStatus.onlineBlocker(
                        onlineEnabled = onlineEnabled,
                        hasAccount = hasOnlineAccount,
                        decision = internetDecision
                    )
                    var onlineAllowed = onlineBlocker == WriterOnlineBlocker.NONE
                    var consentAsked = false
                    var askApproved = false

                    // En mode « Demander à chaque fois » (ou avant le premier accord),
                    // demander l’accord de l’utilisateur juste avant la rédaction en ligne.
                    suspend fun ensureOnlineConsent(): Boolean {
                        if (onlineAllowed) return true
                        if (consentAsked || onlineBlocker != WriterOnlineBlocker.CONSENT_REQUIRED) return false
                        consentAsked = true
                        val decision = CompletableDeferred<Boolean>()
                        busy = false
                        pendingConsent = PendingConsent(decision)
                        val accepted = try {
                            decision.await()
                        } finally {
                            pendingConsent = null
                        }
                        busy = true
                        if (stopRequested || !accepted) return false
                        withContext(Dispatchers.IO) {
                            if (!prefs.internetConsent) prefs.internetConsent = true
                        }
                        askApproved = prefs.internetMode == UserPreferences.INTERNET_ASK
                        onlineAllowed = withContext(Dispatchers.IO) {
                            runCatching {
                                OnlineLlm.isFallbackAllowed(context, prefs, askApproved = askApproved)
                            }.getOrDefault(false)
                        }
                        if (onlineAllowed) onlineBlocker = WriterOnlineBlocker.NONE
                        return onlineAllowed
                    }

                    val model = withContext(Dispatchers.IO) {
                        runCatching { LlmEngine.installedModel(context) }.getOrNull()
                    }
                    if (model == null && !ensureOnlineConsent()) {
                        error = WriterAiStatus.failureMessages(
                            blocker = onlineBlocker,
                            hasLocalModel = false,
                            failure = null
                        ).joinToString("\n") { context.getString(it) }
                        busy = false
                        return@launch
                    }
                    val styleInstruction = when (chosenStyle) {
                        "formal" -> "Écris dans un style soutenu et formel."
                        "casual" -> "Écris dans un style familier et décontracté."
                        "pro" -> "Écris dans un style professionnel, clair et précis."
                        "legal" -> "Écris dans un style juridique, précis et formel, adapté à un document officiel."
                        "creative" -> "Écris dans un style créatif et original."
                        "academic" -> "Écris dans un style académique, structuré et rigoureux."
                        "custom" -> chosenCustomStyle.trim().ifBlank { "Écris dans un style clair et naturel." }
                            .let { "Respecte cette consigne de style : $it" }
                        "mine" -> withContext(Dispatchers.IO) { runCatching { StyleStore.hint(context, prefs) }.getOrDefault("") }
                            .ifBlank { "Écris comme l’utilisateur." }
                        else -> "Écris dans un style clair et naturel."
                    }
                    val ask = "$styleInstruction\n\nRédige : $userPrompt\nRéponds uniquement par le document, sans commentaire ni phrase d'introduction. N'invente aucun chiffre, date, nom ni statistique précise. Ne recopie jamais ces consignes."
                    val wantOnlineFirst = runCatching {
                        OnlineLlm.isOnlineFirst(context)
                    }.getOrDefault(false)
                    val longRequest = WriterPlan.wantsLongText(userPrompt)
                    val targetTokens = WriterPlan.targetTokens(userPrompt)
                    val desiredChars = WriterPlan.targetChars(targetTokens)
                    if (longRequest) targetChars = desiredChars
                    val localMaxTokens = model?.let { WriterPlan.localMaxTokens(it.nCtx) } ?: WriterPlan.MAX_TOKENS
                    var content = ""
                    var onlineFailure: GenerateResult? = null
                    var localFailure: GenerateResult? = null
                    var onlineTried = false
                    var onlineUsed = false
                    var onlineStoppedEarly = false
                    var onlineFailedAtPart: Int? = null
                    var localUsed = false
                    var localWarning: String? = null
                    suspend fun runOnlineWriter(resumeFrom: String = "", resumePass: Int = 0): String {
                        onlineTried = true
                        if (stopRequested) return ""
                        onlineFailedAtPart = null
                        partial = resumeFrom
                        val system = PromptBuilder.systemPrompt(
                            prefs.aiName, prefs.aiPersonality, prefs.uiLanguage, prefs.aiAppellations
                        ) + " Réponds uniquement par le document demandé, sans commentaire."
                        val service = withContext(Dispatchers.IO) {
                            runCatching { OnlineLlm.chooseServiceId(context, OnlineLlm.AUTO_ID, userPrompt) }.getOrNull()
                        }
                        suspend fun callOnline(passAsk: String, tokens: Int): GenerateResult? {
                            var online = GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE)
                            val job = scope.launch(Dispatchers.IO) {
                                online = runCatching {
                                    OnlineLlm.generate(
                                        context = context,
                                        prefs = prefs,
                                        systemPrompt = system,
                                        history = listOf(ChatTurn("user", passAsk)),
                                        serviceId = service,
                                        maxTokens = tokens,
                                        temperature = 0.7f,
                                        readTimeoutMs = WriterPlan.onlineReadTimeoutMs(tokens),
                                        askApproved = askApproved
                                    )
                                }.getOrNull() ?: GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE)
                            }
                            onlineJob = job
                            try {
                                job.join()
                            } finally {
                                if (onlineJob === job) onlineJob = null
                            }
                            if (stopRequested || job.isCancelled) return null
                            return online
                        }
                        var written = resumeFrom
                        var onlineTokens = WriterPlan.onlinePassTokens(targetTokens)
                        var pass = resumePass
                        val totalOnlineParts = if (longRequest) {
                            WriterPlan.onlineMaxPasses(targetTokens, onlineTokens)
                        } else 1
                        while (!stopRequested &&
                            written.length < (if (longRequest) desiredChars else Int.MAX_VALUE) &&
                            pass < totalOnlineParts
                        ) {
                            val usedTokens = if (written.isBlank()) {
                                0
                            } else {
                                (written.length / WriterPlan.CHARS_PER_TOKEN).toInt()
                            }
                            val remainingTokens = (targetTokens - usedTokens).coerceAtLeast(256)
                            val passAsk = if (pass == 0) {
                                ask
                            } else {
                                WriterPlan.continuationPrompt(
                                    styleInstruction = styleInstruction,
                                    userPrompt = userPrompt,
                                    written = written,
                                    targetWords = WriterPlan.targetWords(userPrompt),
                                    part = pass + 1,
                                    totalParts = totalOnlineParts
                                )
                            }
                            var requestTokens = minOf(onlineTokens, remainingTokens).coerceAtLeast(256)
                            var piece = ""
                            var failure: GenerateResult? = null
                            var rateLimitRetries = 0
                            while (!stopRequested) {
                                partial = written
                                val result = callOnline(passAsk, requestTokens) ?: return ""
                                val text = result.text.trim()
                                if (text.isNotEmpty()) {
                                    val cleaned = WriterPlan.cleanOnlinePiece(
                                        piece = text,
                                        written = written,
                                        styleInstruction = styleInstruction,
                                        userPrompt = userPrompt
                                    )
                                    if (cleaned.isNotEmpty()) {
                                        piece = cleaned
                                        onlineTokens = requestTokens
                                        onlineFailure = null
                                        break
                                    }
                                    failure = GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_EMPTY)
                                } else {
                                    failure = result
                                }
                                val rejectedLimit = result.errorCode == GenerateResult.ERROR_ONLINE_CONFIG &&
                                    (result.httpStatus == 0 || result.httpStatus == 400 || result.httpStatus == 422)
                                val lower = if (rejectedLimit) WriterPlan.retryTokens(requestTokens) else null
                                if (lower != null && lower < requestTokens) {
                                    requestTokens = lower
                                    onlineTokens = minOf(onlineTokens, lower)
                                    continue
                                }
                                val waitMs = result.retryAfterMs
                                if (result.errorCode == GenerateResult.ERROR_ONLINE_QUOTA &&
                                    waitMs > 0 && rateLimitRetries < 3
                                ) {
                                    rateLimitRetries++
                                    val until = waitMs + 1500L
                                    var waited = 0L
                                    while (waited < until && !stopRequested) {
                                        val step = minOf(250L, until - waited)
                                        delay(step)
                                        waited += step
                                    }
                                    if (stopRequested) return ""
                                    continue
                                }
                                break
                            }
                            if (stopRequested) return ""
                            if (piece.isEmpty()) {
                                onlineFailure = failure ?: GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE)
                                onlineFailedAtPart = pass
                                break
                            }
                            written = if (written.isBlank()) {
                                piece
                            } else {
                                written.trimEnd() + "\n\n" + piece.trimStart()
                            }
                            partial = written
                            pass++
                            if (!longRequest) break
                            if (written.length >= desiredChars) break
                        }
                        return written
                    }
                    // IA en ligne d'abord si l'utilisateur l'a demandé ou pour un document long
                    // (plusieurs pages) ; sinon modèle local d'abord, puis IA en ligne en secours.
                    if ((wantOnlineFirst || longRequest) && !stopRequested) {
                        if (ensureOnlineConsent()) {
                            content = runOnlineWriter()
                            if (content.isNotBlank()) {
                                onlineUsed = true
                                if (onlineFailure != null) onlineStoppedEarly = true
                            }
                        }
                    }
                    if (content.isEmpty() && !stopRequested && model != null) {
                        val smallModel = WriterPlan.isSmallLocalModel(
                            model.id, model.displayName, model.sizeBytes, model.parameterCount
                        )
                        val smallTooLong = smallModel && WriterPlan.exceedsSmallModelLimit(userPrompt)
                        val localTargetTokens = if (smallTooLong) {
                            WriterPlan.smallModelTargetTokens(userPrompt)
                        } else {
                            targetTokens
                        }
                        val localDesiredChars = if (smallTooLong) {
                            WriterPlan.targetChars(localTargetTokens)
                        } else {
                            desiredChars
                        }
                        val localLong = longRequest || smallTooLong
                        val smallWarning = when {
                            smallTooLong -> context.getString(
                                R.string.writer_small_model_warning,
                                model.displayName,
                                WriterPlan.requestedPageCount(userPrompt),
                                WriterPlan.SMALL_MODEL_MAX_PAGES
                            ) + "\n" + context.getString(R.string.writer_small_model_facts)
                            smallModel -> context.getString(R.string.writer_small_model_facts)
                            else -> null
                        }
                        localWarning = smallWarning
                        localWarning?.let { warning = it }
                        // Le texte s'affiche au fur et à mesure. Un délai par partie et le bouton
                        // Arrêter évitent une attente sans fin sur un modèle local trop lent.
                        val maxPasses = if (localLong) {
                            WriterPlan.maxPasses(localTargetTokens, localMaxTokens)
                        } else {
                            1
                        }
                        var pass = 0
                        while (pass < maxPasses && !stopRequested &&
                            content.length < (if (localLong) localDesiredChars else Int.MAX_VALUE)
                        ) {
                            val usedTokens = if (content.isBlank()) {
                                0
                            } else {
                                (content.length / WriterPlan.CHARS_PER_TOKEN).toInt()
                            }
                            val remainingTokens = (localTargetTokens - usedTokens).coerceAtLeast(256)
                            val passTokens = minOf(localMaxTokens, remainingTokens)
                            val passAsk = if (pass == 0) {
                                ask
                            } else {
                                WriterPlan.continuationPrompt(
                                    styleInstruction = styleInstruction,
                                    userPrompt = userPrompt,
                                    written = content,
                                    targetWords = WriterPlan.targetWords(userPrompt)
                                )
                            }
                            partial = content
                            val prefix = content
                            val sb = StringBuilder()
                            var lastPost = 0L
                            var timedOut = false
                            val generationId = LlmEngine.newGenerationId()
                            localGenerationId = generationId
                            val timeoutJob = launch {
                                delay(WriterPlan.localPassTimeoutMs(passTokens))
                                if (!stopRequested) {
                                    timedOut = true
                                    LlmEngine.cancelGeneration(generationId)
                                }
                            }
                            val result = try {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        LlmEngine.generate(
                                            context = context,
                                            history = listOf(ChatTurn("user", passAsk)),
                                            maxTokens = passTokens,
                                            temperature = 0.7f,
                                            generationId = generationId
                                        ) { piece ->
                                            sb.append(piece)
                                            val now = android.os.SystemClock.uptimeMillis()
                                            if (now - lastPost >= 100) {
                                                lastPost = now
                                                val snapshot = prefix + sb.toString()
                                                scope.launch {
                                                    if (busy) partial = snapshot
                                                }
                                            }
                                        }
                                    }.getOrNull()
                                }
                            } finally {
                                timeoutJob.cancel()
                                if (localGenerationId == generationId) localGenerationId = null
                            }
                            if (stopRequested) break
                            if (timedOut) {
                                localFailure = GenerateResult("", errorCode = GenerateResult.ERROR_TIMEOUT)
                                break
                            }
                            val piece = WriterPlan.cleanLocalPiece(
                                piece = result?.text.orEmpty(),
                                written = content,
                                styleInstruction = styleInstruction,
                                userPrompt = userPrompt
                            )
                            if (piece.isEmpty()) {
                                localFailure = result?.takeIf { it.errorCode != 0 }
                                    ?: GenerateResult("", errorCode = GenerateResult.ERROR_LOCAL)
                                break
                            }
                            content = if (content.isBlank()) {
                                piece
                            } else {
                                content.trimEnd() + "\n\n" + piece.trimStart()
                            }
                            localUsed = true
                            localFailure = null
                            partial = content
                            pass++
                            if (!localLong) break
                            if (result != null && result.errorCode != 0) break
                            if (content.length >= localDesiredChars) break
                        }
                    }
                    if (content.isEmpty() && !stopRequested && !onlineTried) {
                        if (ensureOnlineConsent()) {
                            content = runOnlineWriter()
                            if (content.isNotBlank()) {
                                onlineUsed = true
                                if (onlineFailure != null) onlineStoppedEarly = true
                            }
                        }
                    }
                    if (stopRequested || content.isEmpty()) {
                        busy = false
                        partial = ""
                        targetChars = 0
                        error = if (stopRequested) {
                            context.getString(R.string.ai_cancelled)
                        } else {
                            val failure = AiErrors.preferredFailure(onlineFailure, localFailure)
                            WriterAiStatus.failureMessages(
                                blocker = onlineBlocker,
                                hasLocalModel = model != null,
                                failure = if (onlineTried) failure else localFailure
                            ).joinToString("\n") { context.getString(it) }
                        }
                        return@launch
                    }
                    while (true) {
                        val now = System.currentTimeMillis()
                        val completeness = WriterPlan.completeness(
                            content = content,
                            prompt = userPrompt,
                            onlineStoppedEarly = onlineStoppedEarly && onlineUsed
                        )
                        val notice = buildList {
                            if (onlineUsed && completeness.stoppedEarly) {
                                add(context.getString(R.string.writer_incomplete_failed))
                            }
                            if (WriterPlan.exceedsPageLimit(userPrompt)) {
                                add(context.getString(R.string.writer_pages_limit_reached, WriterPlan.MAX_REQUEST_PAGES))
                            } else if (WriterPlan.atMaxPageLimit(userPrompt)) {
                                add(context.getString(R.string.writer_max_length_reached, WriterPlan.MAX_REQUEST_PAGES))
                            }
                            if ((onlineUsed || localUsed) && completeness.shorterThanRequested) {
                                add(
                                    context.getString(
                                        R.string.writer_incomplete_short,
                                        completeness.words,
                                        completeness.requestedWords ?: 0
                                    )
                                )
                            }
                            if (localUsed) localWarning?.let { add(it) }
                        }.joinToString("\n").takeIf { it.isNotEmpty() }
                        val entity = DocumentEntity(
                            title = userPrompt.take(60),
                            content = content,
                            templateId = "ai",
                            createdAt = now,
                            updatedAt = now,
                            profileId = prefs.activeProfileId,
                            writerNotice = notice.orEmpty()
                        )
                        if (WriterPlan.canRetryOnlinePart(
                                onlineUsed = onlineUsed,
                                stoppedEarly = onlineStoppedEarly && onlineUsed,
                                content = content,
                                failedAtPart = onlineFailedAtPart
                            )
                        ) {
                            val decision = CompletableDeferred<RetryChoice>()
                            busy = false
                            partial = content
                            pendingRetry = PendingRetry(notice, decision)
                            val choice = decision.await()
                            pendingRetry = null
                            when (choice) {
                                RetryChoice.RETRY -> {
                                    val resumePass = onlineFailedAtPart ?: continue
                                    busy = true
                                    error = null
                                    warning = null
                                    onlineFailure = null
                                    onlineStoppedEarly = false
                                    partial = content
                                    content = runOnlineWriter(
                                        resumeFrom = content,
                                        resumePass = resumePass
                                    )
                                    if (content.isNotBlank()) {
                                        onlineUsed = true
                                        onlineStoppedEarly = onlineFailure != null
                                    }
                                    partial = content
                                    continue
                                }
                                RetryChoice.SAVE -> {
                                    busy = true
                                    val id = withContext(Dispatchers.IO) { dao.insertDocument(entity) }
                                    busy = false
                                    partial = ""
                                    targetChars = 0
                                    onCreated(entity.copy(id = id), notice)
                                    return@launch
                                }
                                RetryChoice.DISCARD -> {
                                    busy = false
                                    partial = ""
                                    targetChars = 0
                                    warning = notice
                                    error = context.getString(R.string.writer_incomplete_not_saved)
                                    return@launch
                                }
                            }
                        }
                        if (WriterPlan.requiresSaveConfirmation(onlineUsed, completeness)) {
                            busy = false
                            pendingDraft = PendingDraft(entity, notice)
                            return@launch
                        }
                        val id = withContext(Dispatchers.IO) { dao.insertDocument(entity) }
                        busy = false
                        partial = ""
                        targetChars = 0
                        onCreated(entity.copy(id = id), notice)
                        return@launch
                    }
                }
            }) {
                Text(stringResource(if (busy) R.string.ai_thinking else R.string.writer_ai_generate))
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (pendingConsent != null) {
                    pendingConsent?.decision?.complete(false)
                } else if (pendingRetry != null) {
                    pendingRetry?.decision?.complete(RetryChoice.DISCARD)
                } else if (busy) {
                    stopRequested = true
                    onlineJob?.cancel()
                    localGenerationId?.let { LlmEngine.cancelGeneration(it) }
                } else {
                    onDismiss()
                }
            }) {
                Text(stringResource(if (busy) R.string.ai_stop else R.string.action_cancel))
            }
        }
    )

    pendingConsent?.let { consent ->
        AlertDialog(
            onDismissRequest = { consent.decision.complete(false) },
            title = { Text(stringResource(R.string.writer_online_consent_title)) },
            text = {
                Text(
                    stringResource(
                        if (prefs.internetMode == UserPreferences.INTERNET_ASK) {
                            R.string.writer_online_consent_ask
                        } else {
                            R.string.writer_online_consent_general
                        }
                    )
                )
            },
            confirmButton = {
                Button(onClick = { consent.decision.complete(true) }) {
                    Text(stringResource(R.string.writer_online_consent_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { consent.decision.complete(false) }) {
                    Text(stringResource(R.string.writer_online_consent_refuse))
                }
            }
        )
    }

    pendingRetry?.let { retry ->
        AlertDialog(
            onDismissRequest = { retry.decision.complete(RetryChoice.DISCARD) },
            title = { Text(stringResource(R.string.writer_retry_title)) },
            text = {
                Column {
                    retry.notice?.takeIf { it.isNotBlank() }?.let { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = stringResource(R.string.writer_retry_note),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { retry.decision.complete(RetryChoice.SAVE) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.writer_incomplete_save_anyway))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { retry.decision.complete(RetryChoice.DISCARD) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.writer_incomplete_do_not_save))
                    }
                }
            },
            confirmButton = {
                Button(onClick = { retry.decision.complete(RetryChoice.RETRY) }) {
                    Text(stringResource(R.string.writer_retry_part))
                }
            }
        )
    }

    pendingDraft?.let { draft ->
        fun discardDraft() {
            pendingDraft = null
            busy = false
            partial = ""
            targetChars = 0
            warning = draft.notice ?: context.getString(R.string.writer_incomplete_title)
            error = context.getString(R.string.writer_incomplete_not_saved)
        }
        AlertDialog(
            onDismissRequest = { discardDraft() },
            title = { Text(stringResource(R.string.writer_incomplete_title)) },
            text = {
                Text(
                    draft.notice ?: stringResource(R.string.writer_incomplete_failed)
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingDraft = null
                    busy = true
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) { dao.insertDocument(draft.entity) }
                        busy = false
                        partial = ""
                        targetChars = 0
                        onCreated(draft.entity.copy(id = saved), draft.notice)
                    }
                }) {
                    Text(stringResource(R.string.writer_incomplete_save_anyway))
                }
            },
            dismissButton = {
                TextButton(onClick = { discardDraft() }) {
                    Text(stringResource(R.string.writer_incomplete_do_not_save))
                }
            }
        )
    }
}

@Composable
private fun DocumentEditor(document: DocumentEntity?, profileId: Long, notice: String?, onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val dao = remember { OrhunApp.database.documentDao() }
    val scope = rememberCoroutineScope()
    val isNew = document == null || document.id == 0L
    val docFont = com.harputoglu.orhun.util.Fonts.resolveFontFamily(prefs.fontChoice, prefs.customFontPath)
    val displayedNotice = notice?.takeIf { it.isNotBlank() }
        ?: document?.writerNotice?.takeIf { it.isNotBlank() }

    var title by remember(document?.id) { mutableStateOf(document?.title ?: "") }
    var content by remember(document?.id) { mutableStateOf(document?.content ?: "") }
    var showExport by remember { mutableStateOf(false) }
    var showRunes by remember { mutableStateOf(false) }
    var showBraille by remember { mutableStateOf(false) }
    var showMorse by remember { mutableStateOf(false) }
    var showSign by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var runesContentBackup by remember(document?.id) { mutableStateOf<String?>(null) }
    var runesTitleBackup by remember(document?.id) { mutableStateOf<String?>(null) }
    val contentUsesRunes = OrkhonRunes.containsOrkhon(content)
    val titleUsesRunes = OrkhonRunes.containsOrkhon(title)
    val allRunes = (title.isNotBlank() || content.isNotBlank()) &&
        (title.isBlank() || titleUsesRunes) &&
        (content.isBlank() || contentUsesRunes)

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
                    if (isNew) R.string.writer_new else R.string.writer_edit
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                if (prefs.incognito) {
                    Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
                    return@Button
                }
                val now = System.currentTimeMillis()
                val old = document
                val entity = (old ?: DocumentEntity(title = "", content = "")).copy(
                    title = title.trim().ifEmpty { "Sans titre" },
                    content = content,
                    updatedAt = now,
                    profileId = old?.profileId?.takeIf { it != 0L } ?: profileId
                )
                scope.launch(Dispatchers.IO) {
                    if (isNew || old == null) {
                        dao.insertDocument(entity)
                    } else {
                        recordDocumentVersion(old.id, old.title, old.content)
                        dao.updateDocument(entity)
                    }
                    runCatching { StyleStore.record(context, prefs, content, "document") }
                    runCatching { com.harputoglu.orhun.util.ActionLogger.log(context, prefs, com.harputoglu.orhun.util.ActionLogger.TYPE_DOCUMENT, title.ifBlank { "Document" }) }
                }
                Toast.makeText(context, R.string.writer_saved, Toast.LENGTH_SHORT).show()
                onClose()
            }) {
                Text(stringResource(R.string.notes_save))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        displayedNotice?.let { warning ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.writer_incomplete_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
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
            minLines = 12,
            textStyle = TextStyle(fontFamily = docFont)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                onClick = {
                    if (allRunes) {
                        title = runesTitleBackup ?: OrkhonRunes.fromOrkhon(title)
                        content = runesContentBackup ?: OrkhonRunes.fromOrkhon(content)
                        runesTitleBackup = null
                        runesContentBackup = null
                    } else {
                        if (runesTitleBackup == null) runesTitleBackup = title
                        if (runesContentBackup == null) runesContentBackup = content
                        title = OrkhonRunes.toOrkhon(title)
                        content = OrkhonRunes.toOrkhon(content)
                    }
                },
                enabled = title.isNotBlank() || content.isNotBlank()
            ) {
                Text(
                    stringResource(
                        if (allRunes) R.string.notes_runes_all_back else R.string.notes_runes_all
                    )
                )
            }
            OutlinedButton(
                onClick = {
                    if (contentUsesRunes) {
                        content = runesContentBackup ?: OrkhonRunes.fromOrkhon(content)
                        runesContentBackup = null
                    } else {
                        if (runesContentBackup == null) runesContentBackup = content
                        content = OrkhonRunes.toOrkhon(content)
                    }
                },
                enabled = content.isNotBlank()
            ) {
                Text(
                    stringResource(
                        if (contentUsesRunes) R.string.notes_runes_content_back else R.string.notes_runes_content_to
                    )
                )
            }
            OutlinedButton(
                onClick = { showRunes = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_runes_title))
            }
            OutlinedButton(
                onClick = { showBraille = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_braille_title))
            }
            OutlinedButton(
                onClick = { showMorse = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_morse_title))
            }
            OutlinedButton(
                onClick = { showSign = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_sign_title))
            }
            OutlinedButton(
                onClick = { showHistory = true },
                enabled = !isNew && document != null
            ) {
                Text(stringResource(R.string.notes2_history))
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

    if (showRunes) {
        RunesDialog(
            text = content,
            onDismiss = { showRunes = false },
            onInsert = { runes ->
                content = if (content.isBlank()) runes else content.trimEnd() + "\n" + runes
            },
            onReplace = { runes ->
                if (!contentUsesRunes) runesContentBackup = content
                content = runes
            }
        )
    }

    if (showBraille) {
        AccessibilityDialog(
            mode = AccessibilityMode.BRAILLE,
            text = content,
            onDismiss = { showBraille = false },
            onInsert = { converted ->
                content = if (content.isBlank()) converted else content.trimEnd() + "\n" + converted
            }
        )
    }

    if (showMorse) {
        AccessibilityDialog(
            mode = AccessibilityMode.MORSE,
            text = content,
            onDismiss = { showMorse = false },
            onInsert = { converted ->
                content = if (content.isBlank()) converted else content.trimEnd() + "\n" + converted
            }
        )
    }

    if (showSign) {
        AccessibilityDialog(
            mode = AccessibilityMode.SIGN,
            text = content,
            onDismiss = { showSign = false },
            onInsert = { converted ->
                content = if (content.isBlank()) converted else content.trimEnd() + "\n" + converted
            }
        )
    }

    if (showHistory && document != null) {
        DocumentHistoryDialog(
            documentId = document.id,
            currentContent = content,
            currentFont = docFont,
            onRestore = { version ->
                title = version.title
                content = version.content
                showHistory = false
            },
            onDismiss = { showHistory = false }
        )
    }
}

/** Enregistre l'ancienne version d'un document (historique illimité). */
private suspend fun recordDocumentVersion(documentId: Long, title: String, content: String) {
    runCatching {
        val vDao = OrhunApp.database.documentVersionDao()
        vDao.insert(
            DocumentVersionEntity(
                documentId = documentId,
                title = title,
                content = content,
                savedAt = System.currentTimeMillis()
            )
        )
    }
}

@Composable
private fun DocumentHistoryDialog(
    documentId: Long,
    currentContent: String,
    currentFont: FontFamily,
    onRestore: (DocumentVersionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val dao = remember { OrhunApp.database.documentVersionDao() }
    val versions by dao.observeForDocument(documentId).collectAsState(initial = emptyList())
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var compareMode by remember { mutableStateOf(false) }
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
                                compareMode = false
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
                                        stringResource(R.string.writer_untitled)
                                    } + " — " + version.content.take(60),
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
                            VersionTextBox(currentContent, currentFont)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.notes2_history_version),
                                style = MaterialTheme.typography.labelMedium
                            )
                            VersionTextBox(version.content, currentFont)
                            Row {
                                TextButton(onClick = { compareMode = !compareMode }) {
                                    Text(stringResource(R.string.finsearch_compare))
                                }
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
                                        scope.launch(Dispatchers.IO) { dao.deleteForDocument(documentId) }
                                        selectedId = null
                                    }
                                }) {
                                    Text(stringResource(R.string.notes2_history_clear))
                                }
                            }
                            if (compareMode) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.finsearch_compare_title),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                VersionDiffBox(
                                    diff = VersionCompare.diff(version.content, currentContent),
                                    font = currentFont
                                )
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

@Composable
private fun VersionDiffBox(diff: List<DiffLine>, font: FontFamily) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            if (diff.isEmpty()) {
                Text(
                    text = stringResource(R.string.finsearch_compare_same),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = font
                )
            } else {
                diff.forEach { line ->
                    val (prefix, color) = when (line.kind) {
                        DiffKind.SAME -> "  " to MaterialTheme.colorScheme.onSurfaceVariant
                        DiffKind.ADDED -> "+ " to MaterialTheme.colorScheme.primary
                        DiffKind.REMOVED -> "- " to MaterialTheme.colorScheme.error
                    }
                    Text(
                        text = prefix + line.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                        fontFamily = font
                    )
                }
            }
        }
    }
}

@Composable
private fun VersionTextBox(text: String, font: FontFamily) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = font,
            modifier = Modifier.padding(8.dp)
        )
    }
}
