package com.harputoglu.orhun.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.AiErrors
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.DeviceProfile
import com.harputoglu.orhun.ai.DeviceProfiles
import com.harputoglu.orhun.ai.EngineState
import com.harputoglu.orhun.ai.Fit
import com.harputoglu.orhun.ai.FitLevel
import com.harputoglu.orhun.ai.GenerateResult
import com.harputoglu.orhun.ui.tv.LocalTvMode
import com.harputoglu.orhun.ai.HfModelResult
import com.harputoglu.orhun.ai.HfSearch
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.ModelAdvisor
import com.harputoglu.orhun.ai.ModelCatalog
import com.harputoglu.orhun.ai.ModelInfo
import com.harputoglu.orhun.ai.OnlineConsentGate
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.PromptBuilder
import com.harputoglu.orhun.ai.SttModel
import com.harputoglu.orhun.ai.SttState
import com.harputoglu.orhun.ai.VoskCatalog
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.entity.ChatEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SpeechService
import com.harputoglu.orhun.util.AiActionRouter
import com.harputoglu.orhun.util.AvatarCatalog
import com.harputoglu.orhun.util.ChildFilter
import com.harputoglu.orhun.util.CommandRouter
import com.harputoglu.orhun.util.HabitStore
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.util.IncognitoMemory
import com.harputoglu.orhun.util.StyleStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Délai maximal de la génération locale de l'Assistant avant de passer à l'IA en ligne. */
private const val ASSISTANT_LOCAL_TIMEOUT_MS = 45_000L

/** Délai local réduit quand l'IA en ligne est disponible. */
private const val ASSISTANT_ONLINE_FALLBACK_MS = 20_000L

private fun formatMo(bytes: Long): String = "${bytes / 1_000_000} MB"

private data class ChatLine(val key: String, val sender: String, val message: String)

private data class PendingOnlineConsent(
    val decision: CompletableDeferred<Boolean>,
    val askMode: Boolean
)

/**
 * Bulle de réponse en cours de l'assistant téléphone.
 *
 * Chaque génération reçoit un jeton. Un morceau publié sur le thread principal
 * après la fin de la génération (réponse déjà enregistrée dans le chat) est
 * ignoré, pour ne pas laisser une seconde bulle identique à côté de la réponse.
 */
internal class AssistantReplyStream {
    private var activeToken = 0L
    var text by mutableStateOf<String?>(null)
        private set

    fun start(): Long {
        activeToken += 1
        text = ""
        return activeToken
    }

    fun append(token: Long, piece: String): Boolean {
        if (token != activeToken) return false
        text = piece
        return true
    }

    fun finish() {
        activeToken += 1
        text = null
    }
}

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
    var modelKey by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    val replyStream = remember { AssistantReplyStream() }
    val streaming = replyStream.text
    var busy by remember { mutableStateOf(false) }
    var localGenerationId by remember { mutableStateOf<Long?>(null) }
    var onlineJob by remember { mutableStateOf<Job?>(null) }
    var stopRequested by remember { mutableStateOf(false) }
    fun stopGeneration() {
        stopRequested = true
        localGenerationId?.let { LlmEngine.cancelGeneration(it) }
        onlineJob?.cancel()
    }
    val listState = rememberLazyListState()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val profile = remember { DeviceProfiles.collect(context) }
    val isTv = LocalTvMode.current
    var ttsUnavailable by remember { mutableStateOf(false) }
    val speech = remember {
        SpeechService(
            context,
            prefs.uiLanguage,
            prefs.voiceRate,
            prefs.voicePitch,
            voiceKey = prefs.ttsVoiceKey,
            onUnavailable = { mainHandler.post { ttsUnavailable = true } }
        )
    }
    var showHand by remember { mutableStateOf(false) }
    var pendingOnlineConsent by remember { mutableStateOf<PendingOnlineConsent?>(null) }
    suspend fun askOnlineConsent(askMode: Boolean): Boolean = withContext(Dispatchers.Main.immediate) {
        val decision = CompletableDeferred<Boolean>()
        pendingOnlineConsent = PendingOnlineConsent(decision = decision, askMode = askMode)
        try {
            decision.await()
        } finally {
            pendingOnlineConsent = null
        }
    }
    DisposableEffect(Unit) { onDispose { speech.shutdown() } }

    var onlineServices by remember { mutableStateOf(emptyList<com.harputoglu.orhun.ai.OnlineService>()) }
    var onlineChoice by remember { mutableStateOf("") }
    var onlineMenu by remember { mutableStateOf(false) }
    var lastOnlineAutoService by remember { mutableStateOf<String?>(null) }
    fun refreshOnline() {
        val list = runCatching { OnlineLlm.configuredServices(context) }.getOrDefault(emptyList())
        onlineServices = list
        val wanted = OnlineLlm.selectedServiceId(context)
        onlineChoice = when {
            list.isEmpty() -> ""
            wanted == OnlineLlm.AUTO_ID -> OnlineLlm.AUTO_ID
            list.any { it.id == wanted } -> wanted
            else -> OnlineLlm.AUTO_ID
        }
    }

    LaunchedEffect(Unit) {
        IncognitoManager.sync(prefs)
        LlmEngine.refresh(context)
        refreshOnline()
    }
    fun refreshInstalled() {
        modelKey++
        installed = runCatching { LlmEngine.installedModel(context) }.getOrNull()
    }
    LaunchedEffect(chats, engineState, modelKey) {
        installed = runCatching { LlmEngine.installedModel(context) }.getOrNull()
    }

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
        if (count > 0) {
            // Sur téléphone, la liste unique commence par un élément « panneaux ».
            val target = if (isTv) count - 1 else count
            runCatching { listState.scrollToItem(target) }
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || busy) return
        // Un message réduit au nom d'appel (« Orhun, » seul) est ignoré tout de
        // suite : ni habitude enregistrée, ni scénario « nom de l'IA », ni envoi.
        if (PromptBuilder.questionToSend(
                text, prefs.aiName, prefs.wakeWord, prefs.aiAppellations,
                sensitivity = prefs.wakeSensitivity
            ) == null
        ) {
            input = ""
            return
        }
        // Profil propriétaire de la conversation au moment de l'envoi.
        val ownerProfile = prefs.activeProfileId
        input = ""
        busy = true
        replyStream.start()
        lastOnlineAutoService = null
        localGenerationId = null
        onlineJob = null
        stopRequested = false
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
                replyStream.finish()
                keep("user", text)
                keep("orhun", context.getString(R.string.finsearch_child_answer))
                busy = false
                return@launch
            }
            var routed = withContext(Dispatchers.IO) {
                runCatching { com.harputoglu.orhun.util.ScenarioExecutor.runForAiNameMentioned(context.applicationContext, prefs, text) }
                try {
                    CommandRouter.handle(context, prefs, text) { askMode -> askOnlineConsent(askMode) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            if (routed == null) {
                routed = withContext(Dispatchers.IO) {
                    try {
                        AiActionRouter.handle(context, prefs, text) { askMode -> askOnlineConsent(askMode) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            if (routed != null) {
                val safe = childSafe(routed)
                replyStream.finish()
                keep("user", text)
                keep("orhun", safe)
                if (prefs.speakReplies) speech.speak(safe)
                busy = false
                return@launch
            }
            // Question libre : retire le nom d'appel au début avant l'envoi à l'IA,
            // comme le fait le mot d'activation oral. Un message réduit au nom d'appel
            // seul est ignoré au lieu d'être envoyé.
            val question = PromptBuilder.questionToSend(
                text, prefs.aiName, prefs.wakeWord, prefs.aiAppellations,
                sensitivity = prefs.wakeSensitivity
            )
            if (question == null) {
                replyStream.finish()
                busy = false
                return@launch
            }
            val model = withContext(Dispatchers.IO) { runCatching { LlmEngine.installedModel(context) }.getOrNull() }
            val onlineEnabled = withContext(Dispatchers.IO) {
                runCatching { OnlineLlm.isEnabled(context) }.getOrDefault(false)
            }
            val hasOnlineAccount = withContext(Dispatchers.IO) {
                runCatching { OnlineLlm.configuredServices(context).isNotEmpty() }.getOrDefault(false)
            }
            val onlineConsent = OnlineConsentGate(
                onlineEnabled = onlineEnabled,
                hasAccount = hasOnlineAccount,
                incognito = incognitoNow,
                mode = prefs.internetMode,
                consent = prefs.internetConsent,
                childRestricted = childNow
            )
            suspend fun ensureOnlineConsent(): Boolean {
                if (onlineConsent.canUse) return true
                if (!onlineConsent.shouldAsk()) return false
                val decision = CompletableDeferred<Boolean>()
                pendingOnlineConsent = PendingOnlineConsent(
                    decision = decision,
                    askMode = prefs.internetMode == UserPreferences.INTERNET_ASK
                )
                val accepted = try {
                    decision.await()
                } finally {
                    pendingOnlineConsent = null
                }
                if (stopRequested || !accepted) {
                    if (!accepted) onlineConsent.refuse()
                    return false
                }
                withContext(Dispatchers.IO) {
                    if (!prefs.internetConsent) prefs.internetConsent = true
                }
                onlineConsent.approve()
                return onlineConsent.canUse
            }
            if (model == null && !ensureOnlineConsent()) {
                val answer = context.getString(
                    if (onlineConsent.refused) R.string.online_ai_no_model_consent
                    else R.string.ai_not_installed
                )
                replyStream.finish()
                keep("user", question)
                keep("orhun", answer)
                busy = false
                return@launch
            }
            keep("user", question)
            withContext(Dispatchers.IO) { runCatching { StyleStore.record(context, prefs, question, "chat") } }
            val previousTurns = if (incognitoNow) memoryBefore else messages
                .filter { it.sender == "user" || it.sender == "orhun" }
                .takeLast(8)
                .map { ChatTurn(if (it.sender == "user") "user" else "assistant", it.message) }
            val history = PromptBuilder.questionHistory(
                previousTurns, text, prefs.aiName, prefs.wakeWord, prefs.aiAppellations,
                sensitivity = prefs.wakeSensitivity
            )
            suspend fun generateOnline(): GenerateResult {
                if (!onlineConsent.canUse) {
                    return GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_DISABLED)
                }
                val token = replyStream.start()
                val autoOnline = onlineChoice == OnlineLlm.AUTO_ID || onlineServices.none { it.id == onlineChoice }
                val system = withContext(Dispatchers.IO) { buildOnlineSystemPrompt(context, prefs, incognitoNow) }
                val onlineService = withContext(Dispatchers.IO) {
                    OnlineLlm.chooseServiceId(context, onlineChoice, question)
                }
                var onlineResult = GenerateResult("", errorCode = -31)
                val job = scope.launch(Dispatchers.IO) {
                    onlineResult = OnlineLlm.generate(
                        context = context,
                        prefs = prefs,
                        systemPrompt = system,
                        history = history,
                        serviceId = onlineService,
                        askApproved = onlineConsent.askApproved
                    ) { piece ->
                        mainHandler.post {
                            if (!stopRequested) replyStream.append(token, piece)
                        }
                    }
                }
                onlineJob = job
                job.join()
                if (onlineJob === job) onlineJob = null
                if (stopRequested || job.isCancelled) return GenerateResult("", cancelled = true)
                if (onlineResult.text.isNotBlank() && autoOnline && onlineService != null) {
                    lastOnlineAutoService = onlineServices.firstOrNull { it.id == onlineService }?.label
                        ?: OnlineLlm.preset(onlineService)?.label
                        ?: withContext(Dispatchers.IO) {
                            runCatching { OnlineLlm.findService(context, onlineService)?.label }.getOrNull()
                        }
                        ?: onlineService
                }
                return onlineResult
            }
            val preferOnline = onlineConsent.canTry && OnlineLlm.isOnlineFirst(context)
            val slowLocal = model != null && ModelAdvisor.isSlowOnDevice(profile, model)
            val onlineFirst = OnlineLlm.shouldTryOnlineFirst(onlineConsent.canTry, preferOnline, slowLocal)
            var localTimedOut = false
            suspend fun runLocal(): GenerateResult {
                val token = replyStream.start()
                val sb = StringBuilder()
                val generationId = LlmEngine.newGenerationId()
                localGenerationId = generationId
                // Même délai que le robot : 45 s, ou 20 s si l'IA en ligne peut prendre le relais.
                val localLimit = if (onlineConsent.canTry && !onlineFirst) ASSISTANT_ONLINE_FALLBACK_MS else ASSISTANT_LOCAL_TIMEOUT_MS
                val timeoutJob = launch {
                    delay(localLimit)
                    if (!stopRequested) {
                        localTimedOut = true
                        LlmEngine.cancelGeneration(generationId)
                    }
                }
                return try {
                    withContext(Dispatchers.IO) {
                        LlmEngine.generate(context, history, generationId = generationId) { piece ->
                            sb.append(piece)
                            mainHandler.post {
                                if (!stopRequested) replyStream.append(token, sb.toString())
                            }
                        }
                    }
                } finally {
                    timeoutJob.cancel()
                    if (localGenerationId == generationId) localGenerationId = null
                }
            }
            // IA en ligne d'abord si l'utilisateur l'a demandé ou si le modèle local est lent
            // sur cet appareil ; sinon modèle local d'abord, puis IA en ligne en secours.
            val result: GenerateResult = if (onlineFirst) {
                val online = if (ensureOnlineConsent()) generateOnline() else null
                when {
                    stopRequested -> GenerateResult("", cancelled = true)
                    online != null && online.text.isNotBlank() -> online
                    model != null -> {
                        val local = runLocal()
                        val localNorm = if (localTimedOut && local.cancelled) {
                            GenerateResult("", errorCode = GenerateResult.ERROR_TIMEOUT)
                        } else local
                        if (localNorm.text.isNotBlank()) {
                            localNorm
                        } else if (online != null && !onlineConsent.refused) {
                            AiErrors.preferredFailure(online, localNorm)
                        } else {
                            localNorm
                        }
                    }
                    else -> online ?: GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_DISABLED)
                }
            } else if (model != null) {
                val local = runLocal()
                val localNorm = if (localTimedOut && local.cancelled) {
                    GenerateResult("", errorCode = GenerateResult.ERROR_TIMEOUT)
                } else local
                if (!stopRequested && !localNorm.cancelled && onlineConsent.canTry && localNorm.text.isBlank()) {
                    if (ensureOnlineConsent()) {
                        val online = generateOnline()
                        when {
                            stopRequested -> GenerateResult("", cancelled = true)
                            online.text.isNotBlank() -> online
                            else -> AiErrors.preferredFailure(online, localNorm)
                        }
                    } else {
                        localNorm
                    }
                } else {
                    localNorm
                }
            } else {
                val online = if (ensureOnlineConsent()) generateOnline()
                    else GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_DISABLED)
                if (stopRequested) GenerateResult("", cancelled = true) else online
            }
            val rawAnswer = result.text.ifBlank { AiErrors.message(context, result) }
            val answer = childSafe(rawAnswer)
            replyStream.finish()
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
        val activeModel = installed
        if (activeModel != null && ModelAdvisor.shouldSuggestLightModel(profile, activeModel)) {
            val small = remember { ModelCatalog.byId(ModelAdvisor.LOW_RAM_MODEL_ID) }
            if (small != null) {
                val smallReady = remember(engineState, activeModel, modelKey) {
                    runCatching { LlmEngine.isInstalled(context, small) }.getOrDefault(false)
                }
                val downloadingSmall = (engineState as? EngineState.Downloading)?.modelId == small.id
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.ai_model_ram_insufficient),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.ai_active, activeModel.displayName),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${small.displayName} · ${stringResource(R.string.ai_model_recommended_device)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = {
                                if (smallReady) {
                                    LlmEngine.selectModel(context, small)
                                    refreshInstalled()
                                } else {
                                    LlmEngine.download(context, small)
                                }
                            },
                            enabled = !downloadingSmall
                        ) {
                            Text(
                                stringResource(
                                    if (smallReady) R.string.ai_use_model else R.string.ai_download
                                )
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        val panels: @Composable () -> Unit = {
            ModelPanel(
                context = context,
                profile = profile,
                state = engineState,
                installed = installed,
                refreshKey = modelKey,
                onChanged = { refreshInstalled() }
            )
            Spacer(modifier = Modifier.height(6.dp))
            HfSearchPanel(context = context, profile = profile, onChanged = { refreshInstalled() })
            Spacer(modifier = Modifier.height(6.dp))
            VoicePanel(context = context, state = sttState, refreshKey = sttKey) { sttKey++ }
            Spacer(modifier = Modifier.height(6.dp))
            SimpleAiExtrasPanel(context, prefs, onChanged = { refreshOnline() })
        }
        val chatArea: @Composable (Modifier) -> Unit = { areaModifier ->
            Box(modifier = areaModifier.fillMaxWidth()) {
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
        }
        if (isTv) {
            // Android TV : les panneaux de réglages défilent dans une zone dédiée pour
            // garder la conversation et la barre de saisie visibles à l'écran.
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                panels()
            }
            Spacer(modifier = Modifier.height(8.dp))
            chatArea(Modifier.weight(0.55f))
        } else {
            // Téléphone : une seule liste défilante (panneaux puis conversation),
            // avec la barre de saisie fixe en bas.
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "panels") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        panels()
                    }
                }
                if (messages.isEmpty() && streaming == null) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(if (installed != null) R.string.ai_empty else R.string.ai_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(24.dp)
                        )
                    }
                } else {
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

        if (OnlineLlm.isEnabled(context) && onlineServices.isNotEmpty()) {
            val isAuto = onlineChoice == OnlineLlm.AUTO_ID || onlineServices.none { it.id == onlineChoice }
            val currentLabel = if (isAuto) {
                stringResource(R.string.online_auto)
            } else {
                onlineServices.firstOrNull { it.id == onlineChoice }?.label ?: stringResource(R.string.online_auto)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.online_choice_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box {
                    TextButton(onClick = { onlineMenu = true }) {
                        Text(currentLabel)
                    }
                    DropdownMenu(expanded = onlineMenu, onDismissRequest = { onlineMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.online_auto)) },
                            onClick = {
                                onlineMenu = false
                                onlineChoice = OnlineLlm.AUTO_ID
                                OnlineLlm.setSelectedServiceId(context, OnlineLlm.AUTO_ID)
                            }
                        )
                        onlineServices.forEach { service ->
                            DropdownMenuItem(
                                text = { Text(service.label) },
                                onClick = {
                                    onlineMenu = false
                                    onlineChoice = service.id
                                    OnlineLlm.setSelectedServiceId(context, service.id)
                                }
                            )
                        }
                    }
                }
            }
            lastOnlineAutoService?.let { serviceLabel ->
                Text(
                    text = stringResource(R.string.online_auto_service_used, serviceLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (ttsUnavailable) {
            Text(
                text = stringResource(R.string.se_voice_tts_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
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
                                stopGeneration()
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
                OutlinedButton(onClick = { stopGeneration() }) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.ai_stop))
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

    pendingOnlineConsent?.let { consent ->
        AlertDialog(
            onDismissRequest = { consent.decision.complete(false) },
            title = { Text(stringResource(R.string.online_ai_consent_title)) },
            text = {
                Text(
                    stringResource(
                        if (consent.askMode) R.string.online_ai_consent_ask
                        else R.string.online_ai_consent_general
                    )
                )
            },
            confirmButton = {
                Button(onClick = { consent.decision.complete(true) }) {
                    Text(stringResource(R.string.online_ai_consent_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { consent.decision.complete(false) }) {
                    Text(stringResource(R.string.online_ai_consent_refuse))
                }
            }
        )
    }
}

@Composable
private fun ModelPanel(
    context: Context,
    profile: DeviceProfile,
    state: EngineState,
    installed: ModelInfo?,
    refreshKey: Int,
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
            val installedList = remember(state, installed, refreshKey) {
                runCatching { LlmEngine.installedModels(context) }.getOrDefault(emptyList())
            }
            if (installed != null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_active, installed.displayName),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.ai_license, installed.license),
                                style = MaterialTheme.typography.bodySmall
                            )
                            val engineError = state as? EngineState.Error
                            if (engineError != null) {
                                Text(
                                    text = stringResource(
                                        when (engineError.message) {
                                            "memory" -> R.string.ai_error_memory
                                            "native" -> R.string.ai_error_native
                                            else -> R.string.ai_error_load
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        IconButton(onClick = {
                            if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, UserPreferences(context))) {
                                LlmEngine.deleteModel(context, installed)
                                onChanged()
                            }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.ai_delete_model))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            } else {
                Text(
                    text = stringResource(R.string.ai_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            if (installedList.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.ai_installed_list_title, installedList.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.ai_model_list_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                installedList.forEach { model ->
                    val isActive = installed != null &&
                        (installed.id == model.id || installed.fileName == model.fileName)
                    InstalledModelRow(
                        model = model,
                        active = isActive,
                        context = context,
                        onChanged = onChanged
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
            Text(
                text = stringResource(R.string.ai_model_list_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.ai_model_list_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            ranked.forEach { (model, fit) ->
                val isInstalled = installedList.any { it.id == model.id || it.fileName == model.fileName }
                val isActive = installed != null &&
                    (installed.id == model.id || installed.fileName == model.fileName)
                ModelRow(
                    model = model,
                    fit = fit,
                    level = ModelAdvisor.level(profile, model),
                    installed = isInstalled,
                    active = isActive,
                    onChanged = onChanged,
                    context = context
                )
                Spacer(modifier = Modifier.height(4.dp))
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
private fun HfSearchPanel(context: Context, profile: DeviceProfile, onChanged: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<HfModelResult>>(emptyList()) }
    var expandedRepo by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val engineState by LlmEngine.state.collectAsState()
    val incognito = remember { UserPreferences(context).incognito }
    var tokenInput by remember { mutableStateOf(HfSearch.token(context)) }
    var hfUser by remember { mutableStateOf(HfSearch.username(context)) }
    var authBusy by remember { mutableStateOf(false) }
    var authMessage by remember { mutableStateOf("") }
    var authFailed by remember { mutableStateOf(false) }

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
                Text(
                    text = stringResource(R.string.hf_device_limit, profile.ramGbLabel, profile.freeStorageGbLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.hf_login_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hfUser.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.hf_connected, hfUser),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                HfSearch.clearAuth(context)
                                hfUser = ""
                                tokenInput = ""
                                authMessage = ""
                                authFailed = false
                            },
                            enabled = !incognito
                        ) {
                            Text(stringResource(R.string.hf_logout))
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it.trim().take(120) },
                            modifier = Modifier.weight(1f),
                            label = { Text(stringResource(R.string.hf_token_label)) },
                            singleLine = true,
                            enabled = !authBusy && !searching && !incognito,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    authBusy = true
                                    authMessage = ""
                                    authFailed = false
                                    val res = HfSearch.whoAmI(tokenInput)
                                    authBusy = false
                                    res.onSuccess { user ->
                                        if (HfSearch.saveAuth(context, tokenInput, user)) {
                                            hfUser = user
                                            tokenInput = ""
                                            authMessage = context.getString(R.string.hf_connected, user)
                                        } else {
                                            authFailed = true
                                            authMessage = context.getString(R.string.hf_login_failed)
                                        }
                                    }
                                    res.onFailure {
                                        authFailed = true
                                        authMessage = context.getString(R.string.hf_login_failed)
                                    }
                                }
                            },
                            enabled = !authBusy && tokenInput.isNotBlank() && !incognito
                        ) {
                            Text(stringResource(R.string.hf_login))
                        }
                    }
                }
                when {
                    authBusy -> Text(
                        text = stringResource(R.string.hf_login_wait),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    authMessage.isNotBlank() -> Text(
                        text = authMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (authFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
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
                                expandedRepo = null
                                val res = HfSearch.search(query, profile, token = HfSearch.token(context))
                                searching = false
                                searched = true
                                failed = res.isFailure
                                results = res.getOrNull().orEmpty()
                            }
                        },
                        enabled = !searching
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
                        val open = expandedRepo == r.repoId
                        val borderColor = fitLevelColor(r.best.level)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            border = BorderStroke(1.5.dp, borderColor.copy(alpha = 0.7f))
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedRepo = if (open) null else r.repoId },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = r.repoId,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${r.best.model.sizeLabel} · ${stringResource(R.string.ai_license, r.license)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(borderColor)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = fitBadgeText(r.best.fit, r.best.level),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = borderColor
                                            )
                                        }
                                    }
                                    Icon(
                                        if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null
                                    )
                                }
                                if (open) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    r.variants.forEach { v ->
                                        val vColor = fitLevelColor(v.level)
                                        val isInstalled = remember(v.model.id, engineState, refresh) {
                                            LlmEngine.isInstalled(context, v.model)
                                        }
                                        val activeModel = remember(v.model.id, engineState, refresh) {
                                            runCatching { LlmEngine.installedModel(context) }.getOrNull()
                                        }
                                        val isActive = activeModel != null &&
                                            (activeModel.id == v.model.id || activeModel.fileName == v.model.fileName)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(vColor)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = v.file.name,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "${v.model.sizeLabel} · ${fitBadgeText(v.fit, v.level)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = vColor
                                                )
                                                if (isActive) {
                                                    Text(
                                                        text = stringResource(R.string.ai_model_active),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                            when {
                                                isActive -> Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = stringResource(R.string.ai_model_active),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                isInstalled -> TextButton(onClick = {
                                                    LlmEngine.selectModel(context, v.model)
                                                    refresh++
                                                    onChanged()
                                                }) {
                                                    Text(stringResource(R.string.ai_use_model))
                                                }
                                                else -> IconButton(
                                                    onClick = { LlmEngine.download(context, v.model) },
                                                    enabled = v.level != FitLevel.TOO_BIG
                                                ) {
                                                    Icon(
                                                        Icons.Default.Download,
                                                        contentDescription = stringResource(R.string.ai_download)
                                                    )
                                                }
                                            }
                                        }
                                    }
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
private fun fitBadgeText(fit: Fit, level: FitLevel): String = when {
    level == FitLevel.LIMITED -> stringResource(R.string.ai_model_limited)
    fit == Fit.RECOMMENDED -> stringResource(R.string.ai_model_recommended_device)
    fit == Fit.COMPATIBLE -> stringResource(R.string.ai_model_compatible)
    fit == Fit.RAM_INSUFFICIENT -> stringResource(R.string.ai_model_ram_insufficient)
    fit == Fit.STORAGE_INSUFFICIENT -> stringResource(R.string.ai_model_storage_insufficient)
    else -> stringResource(R.string.device_cpu_unsupported)
}

@Composable
private fun fitLevelColor(level: FitLevel): Color {
    val dark = isSystemInDarkTheme()
    return when (level) {
        FitLevel.GOOD -> if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
        FitLevel.LIMITED -> if (dark) Color(0xFFFFB74D) else Color(0xFFE65100)
        FitLevel.TOO_BIG -> MaterialTheme.colorScheme.error
    }
}

@Composable
private fun ModelRow(
    model: ModelInfo,
    fit: Fit,
    level: FitLevel,
    installed: Boolean,
    active: Boolean,
    onChanged: () -> Unit,
    context: Context
) {
    val badge = fitBadgeText(fit, level)
    val badgeColor = fitLevelColor(level)
    val usable = level != FitLevel.TOO_BIG
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.5.dp, badgeColor.copy(alpha = 0.7f))
    ) {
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
                if (active) {
                    Text(
                        text = stringResource(R.string.ai_model_active),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor
                        )
                    }
                }
            }
            when {
                active -> Icon(
                    Icons.Default.Check,
                    contentDescription = stringResource(R.string.ai_model_active),
                    tint = MaterialTheme.colorScheme.primary
                )
                installed -> OutlinedButton(onClick = {
                    LlmEngine.selectModel(context, model)
                    onChanged()
                }) {
                    Text(stringResource(R.string.ai_use_model))
                }
                else -> FilledTonalButton(onClick = { LlmEngine.download(context, model) }, enabled = usable) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.ai_download))
                }
            }
        }
    }
}

@Composable
private fun InstalledModelRow(
    model: ModelInfo,
    active: Boolean,
    context: Context,
    onChanged: () -> Unit
) {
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
                if (active) {
                    Text(
                        text = stringResource(R.string.ai_model_active),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (!active) {
                OutlinedButton(onClick = {
                    LlmEngine.selectModel(context, model)
                    onChanged()
                }) {
                    Text(stringResource(R.string.ai_use_model))
                }
            }
            IconButton(onClick = {
                if (!com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, UserPreferences(context))) {
                    LlmEngine.deleteModel(context, model)
                    onChanged()
                }
            }) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.ai_delete_model))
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
            AvatarImage(
                avatarId = prefs.aiAvatar,
                contentDescription = stringResource(AvatarCatalog.labelFor(prefs.aiAvatar)),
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
