package com.harputoglu.orhun.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.DeviceProfile
import com.harputoglu.orhun.ai.DeviceProfiles
import com.harputoglu.orhun.ai.EngineState
import com.harputoglu.orhun.ai.Fit
import com.harputoglu.orhun.ai.GenerateResult
import com.harputoglu.orhun.ai.HfModelResult
import com.harputoglu.orhun.ai.HfSearch
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.ModelAdvisor
import com.harputoglu.orhun.ai.ModelCatalog
import com.harputoglu.orhun.ai.ModelInfo
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.OnlineLlmConfig
import com.harputoglu.orhun.ai.PromptBuilder
import com.harputoglu.orhun.ai.SttModel
import com.harputoglu.orhun.ai.SttState
import com.harputoglu.orhun.ai.VoskCatalog
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.entity.ChatEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SpeechService
import com.harputoglu.orhun.service.TvNotificationOverlay
import com.harputoglu.orhun.util.AvatarCatalog
import com.harputoglu.orhun.util.ChildFilter
import com.harputoglu.orhun.util.CommandRouter
import com.harputoglu.orhun.util.HabitStore
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.util.IncognitoMemory
import com.harputoglu.orhun.util.StyleStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun formatMo(bytes: Long): String = "${bytes / 1_000_000} Mo"

private data class ChatLine(val key: String, val sender: String, val message: String)

@Composable
fun AssistantScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { OrhunApp.database.chatDao() }
    val prefs = remember { UserPreferences(context) }
    // Chat isolé par profil : on n'observe que l'historique du profil actif.
    val profileId = prefs.activeProfileId
    val chatsFlow = remember(profileId) { dao.getAllChatsForProfile(profileId) }
    val chats by chatsFlow.collectAsState(initial = emptyList())
    val incognito by IncognitoManager.active.collectAsState()
    val memoryTurns by IncognitoMemory.turns.collectAsState()
    val engineState by LlmEngine.state.collectAsState()
    val sttState by VoskEngine.state.collectAsState()
    var sttKey by remember { mutableIntStateOf(0) }
    var installed by remember { mutableStateOf<ModelInfo?>(null) }
    var input by remember { mutableStateOf("") }
    var streaming by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val profile = remember { DeviceProfiles.collect(context) }
    val speech = remember { SpeechService(context, prefs.uiLanguage, prefs.voiceRate, prefs.voicePitch) }
    var showHand by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { speech.shutdown() } }

    LaunchedEffect(Unit) {
        IncognitoManager.sync(prefs)
        LlmEngine.refresh(context)
    }
    LaunchedEffect(chats, engineState) { installed = LlmEngine.installedModel(context) }

    // En incognito, la conversation vit uniquement en mémoire (jamais en base).
    val messages = remember(chats, incognito, memoryTurns) {
        if (incognito) {
            memoryTurns.mapIndexed { index, turn -> ChatLine("mem_$index", turn.sender, turn.message) }
        } else {
            chats.sortedWith(compareBy({ it.timestamp }, { it.id }))
                .map { ChatLine("db_${it.id}", it.sender, it.message) }
        }
    }

    LaunchedEffect(messages.size, streaming) {
        val count = messages.size + if (streaming != null) 1 else 0
        if (count > 0) runCatching { listState.scrollToItem(count - 1) }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || busy) return
        // Profil propriétaire de la conversation au moment de l'envoi.
        val ownerProfile = prefs.activeProfileId
        input = ""
        busy = true
        streaming = ""
        scope.launch {
            IncognitoManager.touch(prefs)
            val incognitoNow = prefs.incognito
            val childNow = ProfileStore.isChildRestricted(prefs)
            HabitStore.recordRequest(context, ownerProfile, text)
            val memoryBefore = if (incognitoNow) {
                IncognitoMemory.snapshot()
                    .filter { it.sender == "user" || it.sender == "orhun" }
                    .takeLast(8)
                    .map { ChatTurn(if (it.sender == "user") "user" else "assistant", it.message) }
            } else {
                emptyList()
            }
            suspend fun keep(sender: String, message: String) {
                if (incognitoNow) {
                    IncognitoMemory.add(sender, message)
                } else {
                    runCatching {
                        dao.insertChat(ChatEntity(sender = sender, message = message, profileId = ownerProfile))
                    }
                }
            }
            fun childSafe(answer: String): String =
                if (childNow) runCatching { ChildFilter.filterResponse(answer) }.getOrDefault(answer) else answer
            if (childNow && runCatching { ChildFilter.isBlockedRequest(text) }.getOrDefault(false)) {
                keep("user", text)
                keep("orhun", context.getString(R.string.finsearch_child_answer))
                streaming = null
                busy = false
                return@launch
            }
            val routed = withContext(Dispatchers.IO) {
                runCatching { com.harputoglu.orhun.util.ScenarioExecutor.runForAiNameMentioned(context.applicationContext, prefs, text) }
                runCatching { CommandRouter.handle(context, prefs, text) }.getOrNull()
            }
            if (routed != null) {
                val safe = childSafe(routed)
                keep("user", text)
                keep("orhun", safe)
                streaming = null
                if (prefs.speakReplies) speech.speak(safe)
                busy = false
                return@launch
            }
            val model = withContext(Dispatchers.IO) { runCatching { LlmEngine.installedModel(context) }.getOrNull() }
            val onlineAllowed = OnlineLlm.isFallbackAllowed(context, prefs)
            if (model == null && !onlineAllowed) {
                val answer = context.getString(R.string.ai_not_installed)
                keep("user", text)
                keep("orhun", answer)
                streaming = null
                busy = false
                return@launch
            }
            keep("user", text)
            withContext(Dispatchers.IO) { runCatching { StyleStore.record(context, prefs, text, "chat") } }
            val history = (if (incognitoNow) memoryBefore else messages
                .filter { it.sender == "user" || it.sender == "orhun" }
                .takeLast(8)
                .map { ChatTurn(if (it.sender == "user") "user" else "assistant", it.message) }) +
                ChatTurn("user", text)
            val sb = StringBuilder()
            var result: GenerateResult = if (model != null) {
                withContext(Dispatchers.IO) {
                    LlmEngine.generate(context, history) { piece ->
                        sb.append(piece)
                        mainHandler.post { streaming = sb.toString() }
                    }
                }
            } else {
                GenerateResult("", errorCode = -20)
            }
            if (!result.isSuccess && !result.cancelled && onlineAllowed) {
                streaming = ""
                val system = withContext(Dispatchers.IO) { buildOnlineSystemPrompt(context, prefs, incognitoNow) }
                val online = withContext(Dispatchers.IO) {
                    OnlineLlm.generate(context, prefs, system, history) { piece ->
                        mainHandler.post { streaming = piece }
                    }
                }
                result = if (online.text.isNotBlank() || !result.isSuccess) online else result
            }
            val rawAnswer = result.text.ifBlank {
                when {
                    result.cancelled -> context.getString(R.string.ai_cancelled)
                    result.errorCode == -20 -> context.getString(R.string.ai_not_installed)
                    result.errorCode == -2 -> context.getString(R.string.ai_error_context)
                    result.errorCode == -30 || result.errorCode == -31 -> context.getString(R.string.finsearch_online_failed)
                    else -> context.getString(R.string.ai_error_generic)
                }
            }
            val answer = childSafe(rawAnswer)
            streaming = null
            keep("orhun", answer)
            if (!result.cancelled && result.text.isNotBlank() && prefs.speakReplies) {
                speech.speak(answer)
            }
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.ai_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (messages.isNotEmpty() && !busy) {
                IconButton(onClick = {
                    if (incognito) {
                        IncognitoMemory.clear()
                    } else {
                        scope.launch { dao.clearHistoryForProfile(profileId) }
                    }
                }) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = stringResource(R.string.ai_clear))
                }
            }
        }
        Text(
            text = stringResource(R.string.device_profile, profile.ramGbLabel, profile.freeStorageGbLabel, profile.cores),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!profile.supportsNativeLlm) {
            Text(
                text = stringResource(R.string.device_cpu_unsupported),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        ModelPanel(
            context = context,
            profile = profile,
            state = engineState,
            installed = installed,
            onChanged = { installed = LlmEngine.installedModel(context) }
        )
        Spacer(modifier = Modifier.height(6.dp))
        HfSearchPanel(context = context, profile = profile)
        Spacer(modifier = Modifier.height(6.dp))
        VoicePanel(context = context, state = sttState, refreshKey = sttKey) { sttKey++ }
        Spacer(modifier = Modifier.height(6.dp))
        AiExtrasPanel(context, prefs)
        Spacer(modifier = Modifier.height(8.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty() && streaming == null) {
                Text(
                    text = stringResource(if (installed != null) R.string.ai_empty else R.string.ai_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.key }) { msg ->
                        ChatBubble(text = msg.message, fromUser = msg.sender == "user")
                    }
                    streaming?.let { partial ->
                        item(key = "streaming") {
                            ChatBubble(
                                text = partial.ifEmpty { stringResource(R.string.ai_thinking) },
                                fromUser = false
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier
                    .weight(1f)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            event.key == Key.Enter && (!event.isShiftPressed || event.isCtrlPressed) -> {
                                if (input.isNotBlank() && !busy) send()
                                true
                            }
                            event.key == Key.Escape && busy -> {
                                LlmEngine.cancelGeneration()
                                true
                            }
                            else -> false
                        }
                    },
                placeholder = { Text(stringResource(R.string.ai_input_hint)) },
                maxLines = 4,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (input.isNotBlank() && !busy) send()
                })
            )
            Spacer(modifier = Modifier.width(6.dp))
            if (busy) {
                IconButton(onClick = { LlmEngine.cancelGeneration() }) {
                    Icon(Icons.Default.Stop, contentDescription = stringResource(R.string.ai_stop))
                }
            } else {
                IconButton(onClick = { showHand = true }, enabled = installed != null) {
                    Icon(Icons.Default.Gesture, contentDescription = stringResource(R.string.hand_title))
                }
                IconButton(onClick = { send() }, enabled = input.isNotBlank() && !busy) {
                    Icon(Icons.Default.Send, contentDescription = stringResource(R.string.overlay_send))
                }
            }
        }
    }

    if (showHand) {
        HandwritingDialog(
            onCharacter = { ch -> input = (input + ch).take(2000) },
            onDismiss = { showHand = false }
        )
    }
}

@Composable
private fun ModelPanel(
    context: Context,
    profile: DeviceProfile,
    state: EngineState,
    installed: ModelInfo?,
    onChanged: () -> Unit
) {
    when (state) {
        is EngineState.Downloading -> {
            val model = ModelCatalog.byId(state.modelId)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = model?.displayName ?: state.modelId,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val progress = if (state.total > 0) (state.downloaded.toFloat() / state.total).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.ai_downloading, formatMo(state.downloaded), formatMo(state.total)),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { LlmEngine.cancelDownload() }) {
                            Text(stringResource(R.string.ai_cancel))
                        }
                    }
                }
            }
        }

        is EngineState.Loading -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(stringResource(R.string.ai_loading), style = MaterialTheme.typography.bodySmall)
            }
        }

        else -> {
            val ranked = remember(profile) { ModelAdvisor.rank(profile, ModelCatalog.models) }
            val current = installed
            if (current != null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_installed, current.displayName),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.ai_license, current.license),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (state is EngineState.Error) {
                                Text(
                                    text = stringResource(R.string.ai_error_load),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        IconButton(onClick = {
                            if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, UserPreferences(context))) {
                                LlmEngine.deleteModel(context, current)
                                onChanged()
                            }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.ai_delete_model))
                        }
                    }
                }
                // Proposer un second modèle plus petit/grand si l'autre n'est pas installé.
                val other = ranked.firstOrNull { it.first.id != current.id && !LlmEngine.isInstalled(context, it.first) }
                if (other != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ModelRow(model = other.first, fit = other.second, installed = false, onChanged = onChanged, context = context)
                }
            } else {
                Text(
                    text = stringResource(R.string.ai_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                ranked.forEach { (model, fit) ->
                    ModelRow(model = model, fit = fit, installed = false, onChanged = onChanged, context = context)
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun VoicePanel(context: Context, state: SttState, refreshKey: Int, onChanged: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    refreshKey
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.voice_offline_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }
            if (expanded) {
                Text(
                    text = stringResource(R.string.voice_models_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                VoskCatalog.models.forEach { model ->
                    VoiceModelRow(context, model, state, onChanged)
                }
                if (state is SttState.Error) {
                    Text(
                        text = stringResource(R.string.ai_error_generic),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceModelRow(context: Context, model: SttModel, state: SttState, onChanged: () -> Unit) {
    val downloading = state is SttState.Downloading && state.lang == model.lang
    val installed = remember(state, model) { VoskEngine.isInstalled(context, model) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(model.displayName, style = MaterialTheme.typography.bodyMedium)
            when {
                downloading -> {
                    val d = state as SttState.Downloading
                    val progress = if (d.total > 0) (d.downloaded.toFloat() / d.total).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
                installed -> Text(
                    text = stringResource(R.string.voice_installed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                else -> Text(
                    text = model.sizeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (downloading) {
            TextButton(onClick = { VoskEngine.cancelDownload() }) {
                Text(stringResource(R.string.ai_cancel))
            }
        } else if (installed) {
            IconButton(onClick = {
                if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, UserPreferences(context))) {
                    VoskEngine.delete(context, model)
                    onChanged()
                }
            }) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.ai_delete_model))
            }
        } else {
            IconButton(onClick = { VoskEngine.download(context, model) }) {
                Icon(Icons.Default.Download, contentDescription = stringResource(R.string.ai_download))
            }
        }
    }
}

@Composable
private fun HfSearchPanel(context: Context, profile: DeviceProfile) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<HfModelResult>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val engineState by LlmEngine.state.collectAsState()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.hf_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }
            if (expanded) {
                Text(
                    text = stringResource(R.string.hf_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(60) },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.hf_hint)) },
                        singleLine = true,
                        enabled = !searching
                    )
                    IconButton(
                        onClick = {
                            scope.launch {
                                searching = true
                                failed = false
                                searched = false
                                val res = HfSearch.search(query, profile)
                                searching = false
                                searched = true
                                failed = res.isFailure
                                results = res.getOrNull().orEmpty()
                            }
                        },
                        enabled = !searching && query.isNotBlank()
                    ) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.hf_search))
                    }
                }
                when {
                    searching -> Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.hf_searching), style = MaterialTheme.typography.bodySmall)
                    }
                    failed -> Text(
                        text = stringResource(R.string.hf_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    searched && results.isEmpty() -> Text(
                        text = stringResource(R.string.hf_no_result),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> results.forEach { r ->
                        val isInstalled = remember(r.model.id, engineState) { LlmEngine.isInstalled(context, r.model) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.model.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${r.model.sizeLabel} · ${stringResource(R.string.ai_license, r.license)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isInstalled) {
                                Text(
                                    text = stringResource(R.string.voice_installed),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                IconButton(onClick = { LlmEngine.download(context, r.model) }) {
                                    Icon(Icons.Default.Download, contentDescription = stringResource(R.string.ai_download))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelRow(model: ModelInfo, fit: Fit, installed: Boolean, onChanged: () -> Unit, context: Context) {
    val badge = when (fit) {
        Fit.RECOMMENDED -> stringResource(R.string.ai_model_recommended_device)
        Fit.COMPATIBLE -> stringResource(R.string.ai_model_compatible)
        Fit.RAM_INSUFFICIENT -> stringResource(R.string.ai_model_ram_insufficient)
        Fit.STORAGE_INSUFFICIENT -> stringResource(R.string.ai_model_storage_insufficient)
        Fit.UNSUPPORTED_CPU -> stringResource(R.string.device_cpu_unsupported)
    }
    val badgeColor = when (fit) {
        Fit.RECOMMENDED -> MaterialTheme.colorScheme.primary
        Fit.COMPATIBLE -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.error
    }
    val usable = fit == Fit.RECOMMENDED || fit == Fit.COMPATIBLE
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${model.sizeLabel} · ${stringResource(R.string.ai_license, model.license)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor
                )
            }
            FilledTonalButton(onClick = { LlmEngine.download(context, model) }, enabled = usable) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.ai_download))
            }
        }
    }
}

private suspend fun buildOnlineSystemPrompt(context: Context, prefs: UserPreferences, incognitoNow: Boolean): String {
    var system = PromptBuilder.systemPrompt(prefs.aiName, prefs.aiPersonality, prefs.uiLanguage, prefs.aiAppellations)
    if (prefs.styleLearningEnabled && !incognitoNow) {
        val hint = runCatching { StyleStore.hint(context, prefs) }.getOrDefault("")
        if (hint.isNotBlank()) system += "\n" + hint
    }
    if (!incognitoNow) {
        val habitHint = runCatching { HabitStore.promptHint(context, prefs.activeProfileId, prefs.uiLanguage) }.getOrDefault("")
        if (habitHint.isNotBlank()) system += "\n" + habitHint
    }
    return system
}

@Composable
private fun AiExtrasPanel(context: Context, prefs: UserPreferences) {
    var expanded by remember { mutableStateOf(false) }
    val initial = remember { OnlineLlm.load(context) }
    var endpoint by remember { mutableStateOf(initial.endpoint) }
    var onlineModel by remember { mutableStateOf(initial.model) }
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    var fallback by remember { mutableStateOf(initial.fallbackEnabled) }
    var habits by remember { mutableStateOf(HabitStore.isEnabled(context)) }
    var tvNotif by remember { mutableStateOf(TvNotificationOverlay.isEnabled(context)) }
    var message by remember { mutableStateOf("") }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.finsearch_extras_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }
            if (expanded) {
                Text(
                    text = stringResource(R.string.finsearch_online_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.finsearch_online_enable),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = fallback, onCheckedChange = { fallback = it }, enabled = !prefs.incognito)
                }
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it.take(200) },
                    label = { Text(stringResource(R.string.finsearch_online_url)) },
                    singleLine = true,
                    enabled = !prefs.incognito,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = onlineModel,
                    onValueChange = { onlineModel = it.take(80) },
                    label = { Text(stringResource(R.string.finsearch_online_model)) },
                    singleLine = true,
                    enabled = !prefs.incognito,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it.take(300) },
                    label = { Text(stringResource(R.string.finsearch_online_key)) },
                    singleLine = true,
                    enabled = !prefs.incognito,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.finsearch_habits_enable),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = habits, onCheckedChange = { habits = it }, enabled = !prefs.incognito)
                }
                Text(
                    text = stringResource(R.string.finsearch_habits_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.finsearch_tv_notif_enable),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = tvNotif, onCheckedChange = { tvNotif = it }, enabled = !prefs.incognito)
                }
                Text(
                    text = stringResource(R.string.finsearch_tv_notif_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(onClick = {
                    if (prefs.incognito) {
                        message = context.getString(R.string.finsearch_blocked)
                        return@Button
                    }
                    if (fallback && (OnlineLlm.endpointUrl(endpoint).isEmpty() || onlineModel.isBlank())) {
                        message = context.getString(R.string.finsearch_online_unconfigured)
                        return@Button
                    }
                    OnlineLlm.save(context, OnlineLlmConfig(endpoint, onlineModel, apiKey, fallback))
                    HabitStore.setEnabled(context, habits)
                    TvNotificationOverlay.setEnabled(context, tvNotif)
                    message = context.getString(R.string.finsearch_saved)
                }) {
                    Text(stringResource(R.string.finsearch_save))
                }
                if (message.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(text: String, fromUser: Boolean) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    if (fromUser) {
        // Bulle de l'utilisateur : à droite, pointe vers l'extérieur.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.Top
        ) {
            ComicBubble(
                modifier = Modifier.weight(0.86f, fill = false),
                fill = MaterialTheme.colorScheme.primaryContainer,
                ink = MaterialTheme.colorScheme.onPrimaryContainer,
                tail = BubbleTail.END
            ) {
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    } else {
        // Bulle d'Orhun : avatar à gauche, pointe de la bulle vers l'avatar.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            Image(
                painter = painterResource(AvatarCatalog.drawableFor(prefs.aiAvatar)),
                contentDescription = stringResource(AvatarCatalog.labelFor(prefs.aiAvatar)),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(32.dp)
                    .clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            ComicBubble(
                modifier = Modifier.weight(0.86f, fill = false),
                fill = MaterialTheme.colorScheme.surface,
                ink = MaterialTheme.colorScheme.onSurface,
                tail = BubbleTail.START
            ) {
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
