package com.harputoglu.orhun.ui.tv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OverlayService
import com.harputoglu.orhun.service.SyncManager
import com.harputoglu.orhun.service.TvMessageCenter
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.ui.HomeActivity
import com.harputoglu.orhun.ui.LocalizedApp
import com.harputoglu.orhun.ui.OnboardingActivity
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.ProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Accueil Android TV dédié (interface 10-foot) : grand texte, navigation complète
 * à la télécommande (D-pad, OK, Retour, Accueil), assistant vocal via la
 * télécommande, raccourcis vers les écrans Orhun, dernières notes, recommandations
 * Watch Next et veille automatique après inactivité.
 *
 * Sur téléphone, l'activité reste utilisable mais n'est pas le point d'entrée ;
 * les appels au fournisseur TV sont ignorés sans erreur.
 */
class TvHomeActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FOCUS_ASSISTANT = "TV_FOCUS_ASSISTANT"
        const val EXTRA_OPEN_TAB = "TV_OPEN_TAB"

        /** Vrai quand l'accueil TV est visible : le message est alors affiché dans l'application. */
        @Volatile
        var isForeground: Boolean = false
            private set
    }

    private val prefs by lazy { UserPreferences(this) }
    private val sleepingState = mutableStateOf(false)
    private val pendingQuery = mutableStateOf<String?>(null)
    private val pendingQueryFromVoice = mutableStateOf(false)
    private val voiceRequest = mutableStateOf(0)
    private val resumeTick = mutableStateOf(0)
    private val incognitoState = mutableStateOf(false)

    private lateinit var sleepManager: TvSleepManager
    private var overlayWasRunning = false
    private var wakeWasEnabled = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.harputoglu.orhun.util.AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!prefs.onboardingDone) {
            runCatching { startActivity(Intent(this, OnboardingActivity::class.java)) }
            finish()
            return
        }
        incognitoState.value = prefs.incognito

        // Plein écran TV : masque les barres système, garde le contenu en 10-foot.
        runCatching {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }

        sleepManager = TvSleepManager(
            context = this,
            onSleep = {
                sleepingState.value = true
                overlayWasRunning = OverlayService.isRunning
                wakeWasEnabled = prefs.wakeWordEnabled
                // La veille coupe l'écoute micro et l'overlay pour économiser la batterie.
                runCatching { WakeWordService.stop(this) }
                runCatching { stopService(Intent(this, OverlayService::class.java)) }
            },
            onWake = {
                sleepingState.value = false
                if (wakeWasEnabled && prefs.wakeWordEnabled && prefs.wakeWord.isNotBlank()) {
                    runCatching { WakeWordService.start(this) }
                }
                if (overlayWasRunning) {
                    runCatching { startForegroundService(Intent(this, OverlayService::class.java)) }
                }
            }
        )

        handleIncomingIntent(intent)

        setContent {
            val tick = resumeTick.value
            val incognito = incognitoState.value
            val sleeping = sleepingState.value
            val tvMessage by TvMessageCenter.message.collectAsState()
            val uiLanguage = if (tick >= 0) prefs.uiLanguage else prefs.uiLanguage
            LocalizedApp(uiLanguage = uiLanguage) {
                val darkTheme = when (prefs.appTheme) {
                    UserPreferences.THEME_LIGHT -> false
                    UserPreferences.THEME_DARK -> true
                    else -> isSystemInDarkTheme()
                }
                OrhunTheme(darkTheme = darkTheme, dynamicColor = false, scaleForTv = false) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (sleeping) {
                            TvSleepScreen(
                                onWake = { sleepManager.wake() }
                            )
                        } else {
                            TvHomeScreen(
                                prefs = prefs,
                                incognito = incognito,
                                refreshTick = tick,
                                pendingQuery = pendingQuery,
                                pendingQueryFromVoice = pendingQueryFromVoice,
                                voiceRequest = voiceRequest,
                                onOpenTab = { tab -> openTab(tab) },
                                onOpenNewNote = { openTab(HomeActivity.TAB_NOTES, newNote = true) },
                                onToggleIncognito = { toggleIncognito() },
                                onSleepNow = { sleepManager.sleepNow() }
                            )
                        }
                        tvMessage?.let { current ->
                            TvMessageOverlay(
                                text = current.text,
                                onDismiss = { TvMessageCenter.dismiss() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        if (::sleepManager.isInitialized && !sleepingState.value) sleepManager.start()
        incognitoState.value = prefs.incognito
        // Reçoit les commandes/messages Orhun TV dès que la synchronisation est activée.
        if (prefs.syncEnabled && !prefs.incognito && !SyncManager.isRunning()) {
            runCatching { SyncManager.start(this) }
        }
        resumeTick.value = resumeTick.value + 1
    }

    override fun onPause() {
        isForeground = false
        if (::sleepManager.isInitialized) sleepManager.stop()
        super.onPause()
    }

    override fun onDestroy() {
        isForeground = false
        if (::sleepManager.isInitialized) sleepManager.release()
        super.onDestroy()
    }

    override fun onUserInteraction() {
        if (::sleepManager.isInitialized) sleepManager.resetTimer()
        super.onUserInteraction()
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && TvMessageCenter.message.value != null &&
            (event.keyCode == KeyEvent.KEYCODE_BACK ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                event.keyCode == KeyEvent.KEYCODE_ENTER)
        ) {
            TvMessageCenter.dismiss()
            return true
        }
        if (::sleepManager.isInitialized) {
            if (sleepingState.value) {
                if (event.action == KeyEvent.ACTION_DOWN) sleepManager.wake()
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN) sleepManager.resetTimer()
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::sleepManager.isInitialized) {
            if (sleepingState.value) {
                if (ev.action == MotionEvent.ACTION_DOWN) sleepManager.wake()
                return true
            }
            if (ev.action == MotionEvent.ACTION_DOWN) sleepManager.resetTimer()
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val tabExtra = intent.getStringExtra(EXTRA_OPEN_TAB)
        if (!tabExtra.isNullOrBlank()) {
            intent.removeExtra(EXTRA_OPEN_TAB)
            openTab(tabExtra)
            return
        }
        val query = TvVoiceRemote.extractQuery(intent)
        if (!query.isNullOrBlank()) {
            pendingQueryFromVoice.value = true
            pendingQuery.value = query
            return
        }
        if (TvVoiceRemote.handlesIntent(intent)) {
            voiceRequest.value = voiceRequest.value + 1
        }
    }

    private fun openTab(tab: String, newNote: Boolean = false) {
        runCatching {
            startActivity(
                Intent(this, HomeActivity::class.java)
                    .putExtra(HomeActivity.EXTRA_TAB, tab)
                    .apply { if (newNote) putExtra(HomeActivity.EXTRA_NEW_NOTE, true) }
            )
        }
    }

    private fun toggleIncognito() {
        if (prefs.incognito) {
            IncognitoManager.stop(prefs)
        } else {
            IncognitoManager.startAndMask(this, prefs)
        }
        incognitoState.value = prefs.incognito
    }
}

@Composable
private fun TvMessageOverlay(text: String, onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 64.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = protectCardWords(stringResource(R.string.tv_message_received)),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = protectCardWords(text),
                color = Color.White,
                fontSize = 44.sp,
                lineHeight = 54.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = protectCardWords(stringResource(R.string.tv_message_dismiss)),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 22.sp
            )
        }
    }
}

@Composable
private fun TvSleepScreen(onWake: () -> Unit) {
    val time by produceState(initialValue = clockNow()) {
        while (true) {
            value = clockNow()
            delay(30_000)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onWake
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = time,
                color = Color.White.copy(alpha = 0.25f),
                fontSize = 96.sp,
                fontWeight = FontWeight.Light
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = protectCardWords(stringResource(R.string.tvx_sleep_title)),
                color = Color.White.copy(alpha = 0.35f),
                fontSize = 30.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = protectCardWords(stringResource(R.string.tvx_sleeping)),
                color = Color.White.copy(alpha = 0.25f),
                fontSize = 20.sp
            )
        }
    }
}

private data class PendingTvOnlineConsent(
    val decision: CompletableDeferred<Boolean>,
    val askMode: Boolean
)

@Composable
private fun TvHomeScreen(
    prefs: UserPreferences,
    incognito: Boolean,
    refreshTick: Int,
    pendingQuery: androidx.compose.runtime.MutableState<String?>,
    pendingQueryFromVoice: androidx.compose.runtime.MutableState<Boolean>,
    voiceRequest: androidx.compose.runtime.MutableState<Int>,
    onOpenTab: (String) -> Unit,
    onOpenNewNote: () -> Unit,
    onToggleIncognito: () -> Unit,
    onSleepNow: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val assistantFocus = remember { FocusRequester() }
    // Sans micro ou sans service de reconnaissance vocale (TV sans micro), le bouton
    // « Parler » et la carte vocale sont masqués. Le champ texte garde le focus initial.
    val voiceAvailable = remember(context) { TvVoiceRemote.isSpeechRecognitionAvailable(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var conversation by rememberSaveable(stateSaver = ChatHistorySaver) {
        mutableStateOf(emptyList<ChatTurn>())
    }
    var notice by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var askJob by remember { mutableStateOf<Job?>(null) }
    var askSession by remember { mutableStateOf<TvAskSession?>(null) }
    var activeAskText by remember { mutableStateOf<String?>(null) }
    var pendingConsent by remember { mutableStateOf<PendingTvOnlineConsent?>(null) }

    // Incognito ou changement de profil : on repart d'une conversation vide,
    // comme le fil séparé de l'assistant du téléphone.
    var previousIncognito by remember { mutableStateOf(incognito) }
    LaunchedEffect(incognito) {
        if (incognito != previousIncognito) {
            conversation = TvConversation.afterIncognitoChange(
                turns = conversation,
                previousIncognito = previousIncognito,
                incognito = incognito
            )
            previousIncognito = incognito
            notice = ""
        }
    }
    var previousProfileId by remember { mutableStateOf(prefs.activeProfileId) }
    LaunchedEffect(prefs.activeProfileId) {
        if (prefs.activeProfileId != previousProfileId) {
            previousProfileId = prefs.activeProfileId
            conversation = emptyList()
            notice = ""
        }
    }

    suspend fun askOnlineConsent(askMode: Boolean): Boolean = withContext(Dispatchers.Main.immediate) {
        val decision = CompletableDeferred<Boolean>()
        pendingConsent = PendingTvOnlineConsent(decision = decision, askMode = askMode)
        try {
            decision.await()
        } finally {
            pendingConsent = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            askSession?.stop()
            askJob?.cancel()
        }
    }

    val time by produceState(initialValue = clockNow()) {
        while (true) {
            value = clockNow()
            delay(15_000)
        }
    }
    val profileName by produceState(
        initialValue = "",
        key1 = prefs.activeProfileId,
        key2 = refreshTick
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching { ProfileStore.active(prefs).name }.getOrDefault("")
        }
    }
    val notesFlow = remember(prefs.activeProfileId) {
        OrhunApp.database.noteDao().getActiveNotesForProfile(prefs.activeProfileId)
    }
    val notes by notesFlow.collectAsState(initial = emptyList())

    val askTitle = stringResource(R.string.tvx_assistant_title)
    val askHint = stringResource(R.string.tvx_assistant_hint)
    val askLabel = stringResource(R.string.tvx_ask)
    val voicePrompt = stringResource(R.string.tvx_voice_prompt)
    val voiceUnavailable = stringResource(R.string.tvx_voice_unavailable)
    val ttsUnavailable = stringResource(R.string.se_voice_tts_unavailable)
    val genericError = stringResource(R.string.tvx_error_generic)
    val conversationTitle = stringResource(R.string.tvx_conversation)
    val clearLabel = stringResource(R.string.tvx_clear)
    val thinking = stringResource(R.string.tvx_thinking)
    val stopLabel = stringResource(R.string.ai_stop)
    val cancelledAnswer = stringResource(R.string.ai_cancelled)
    val sectionNotes = stringResource(R.string.tvx_section_notes)
    val noNotes = stringResource(R.string.tvx_no_notes)
    val quickTitle = stringResource(R.string.tvx_section_quick)
    val dpadHint = stringResource(R.string.tvx_dpad_hint)

    fun stopAsk() {
        val session = askSession
        val job = askJob
        val text = activeAskText
        askSession = null
        askJob = null
        activeAskText = null
        pendingConsent?.decision?.complete(false)
        session?.stop()
        job?.cancel()
        busy = false
        if (text != null) {
            conversation = TvConversation.withExchange(conversation, text, cancelledAnswer)
        }
    }

    fun submit(text: String, fromVoice: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty() || busy) return
        val previous = conversation
        query = clean
        notice = ""
        busy = true
        val session = TvAskSession()
        askSession = session
        activeAskText = clean
        askJob = scope.launch {
            val reply: String? = try {
                withContext(Dispatchers.IO) {
                    TvVoiceRemote.ask(
                        context, prefs, clean, session, previousTurns = previous
                    ) { askMode ->
                        askOnlineConsent(askMode)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                genericError
            }
            if (askSession !== session || session.stopped) return@launch
            if (reply == null) {
                // « Orhun, » seul : rien n'est envoyé à l'IA ni ajouté à la conversation.
                askSession = null
                askJob = null
                activeAskText = null
                busy = false
                return@launch
            }
            val finalAnswer = reply.ifBlank { genericError }
            askSession = null
            askJob = null
            activeAskText = null
            conversation = TvConversation.withExchange(conversation, clean, finalAnswer)
            busy = false
            TvVoiceRemote.speak(
                context = context,
                prefs = prefs,
                text = finalAnswer,
                force = fromVoice,
                onUnavailable = {
                    if (askSession == null && !session.stopped) {
                        conversation = TvConversation.withTtsUnavailable(conversation, ttsUnavailable)
                    }
                }
            )
        }
    }

    val voiceLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val recognized = TvVoiceRemote.parseResult(result.resultCode, result.data)
        if (!recognized.isNullOrBlank()) submit(recognized, fromVoice = true)
    }

    fun launchVoice() {
        runCatching {
            voiceLauncher.launch(
                TvVoiceRemote.recognitionIntent(context, voicePrompt, prefs.uiLanguage)
            )
        }.onFailure { notice = voiceUnavailable }
    }

    LaunchedEffect(refreshTick, notes, incognito) {
        withContext(Dispatchers.IO) {
            runCatching {
                if (incognito) {
                    TvRecommendations.clear(context)
                } else if (notes.isNotEmpty()) {
                    TvRecommendations.publishForProfile(context, notes)
                }
            }
        }
    }

    LaunchedEffect(refreshTick) {
        delay(200)
        runCatching { assistantFocus.requestFocus() }
    }

    LaunchedEffect(pendingQuery.value) {
        val incoming = pendingQuery.value
        if (incoming != null) {
            pendingQuery.value = null
            val fromVoice = pendingQueryFromVoice.value
            pendingQueryFromVoice.value = false
            if (incoming.isNotBlank()) submit(incoming, fromVoice = fromVoice)
        }
    }

    LaunchedEffect(voiceRequest.value) {
        if (voiceRequest.value > 0) launchVoice()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 56.dp, vertical = 32.dp)
    ) {
        // ----- En-tête : nom de l'IA, profil, heure, incognito -----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = protectCardWords(prefs.aiName),
                    style = MaterialTheme.typography.headlineLarge,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (profileName.isNotBlank()) {
                    Text(
                        text = protectCardWords(stringResource(R.string.tvx_profile, profileName)),
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (incognito) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = protectCardWords(stringResource(R.string.tv2_dashboard_incognito)),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            // Note rapide : ouvre directement une nouvelle note dans l'éditeur.
            Button(
                onClick = onOpenNewNote,
                modifier = Modifier.height(60.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(protectCardWords(stringResource(R.string.tvx_action_quick_note)), fontSize = 20.sp)
            }
            Text(
                text = time,
                style = MaterialTheme.typography.displayMedium,
                fontSize = 54.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = protectCardWords(dpadHint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(22.dp))

        // ----- Bloc assistant : saisie + micro + réponse -----
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = protectCardWords(askTitle),
                        style = MaterialTheme.typography.headlineSmall,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(assistantFocus),
                        placeholder = { Text(protectCardWords(askHint), fontSize = 22.sp) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 24.sp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submit(query) })
                    )
                    TvTalkButton(
                        voiceAvailable = voiceAvailable,
                        onClick = { launchVoice() }
                    )
                    Button(
                        onClick = { submit(query) },
                        enabled = !busy && query.isNotBlank(),
                        modifier = Modifier.height(64.dp)
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(protectCardWords(askLabel), fontSize = 22.sp)
                    }
                }
                if (busy) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = protectCardWords(thinking),
                            fontSize = 22.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { stopAsk() },
                            modifier = Modifier.height(60.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(protectCardWords(stopLabel), fontSize = 22.sp)
                        }
                    }
                }
                if (!busy && notice.isNotBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = protectCardWords(notice),
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (conversation.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = protectCardWords(conversationTitle),
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                if (!busy) {
                                    conversation = emptyList()
                                    notice = ""
                                    runCatching { assistantFocus.requestFocus() }
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(protectCardWords(clearLabel), fontSize = 18.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val threadScroll = rememberScrollState()
                    var threadFocused by remember { mutableStateOf(false) }
                    val scrollStep = with(LocalDensity.current) { 110.dp.roundToPx() }
                    LaunchedEffect(conversation.size) {
                        if (conversation.isNotEmpty()) {
                            delay(80)
                            runCatching { threadScroll.scrollTo(threadScroll.maxValue) }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 132.dp)
                            .onFocusChanged { threadFocused = it.isFocused }
                            .tvDpadScroll(threadScroll, scrollStep)
                            .focusable()
                            .border(
                                width = if (threadFocused) 2.dp else 0.dp,
                                color = if (threadFocused) MaterialTheme.colorScheme.primary
                                else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .verticalScroll(threadScroll),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        conversation.forEach { turn ->
                            TvConversationMessage(turn)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // ----- Cartes principales -----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            TvActionCard(
                title = stringResource(R.string.tvx_card_notes),
                description = stringResource(R.string.tvx_card_notes_desc),
                icon = Icons.Default.Edit,
                modifier = Modifier.weight(1f),
                stackHeader = true,
                onClick = { onOpenTab(HomeActivity.TAB_NOTES) }
            )
            TvActionCard(
                title = stringResource(R.string.tvx_card_writer),
                description = stringResource(R.string.tvx_card_writer_desc),
                icon = Icons.Default.Description,
                modifier = Modifier.weight(1f),
                stackHeader = true,
                onClick = { onOpenTab(HomeActivity.TAB_WRITER) }
            )
            TvActionCard(
                title = stringResource(R.string.tvx_card_ai),
                description = stringResource(R.string.tvx_card_ai_desc),
                icon = Icons.Default.AutoAwesome,
                modifier = Modifier.weight(1f),
                stackHeader = true,
                onClick = { onOpenTab(HomeActivity.TAB_AI) }
            )
            TvActionCard(
                title = stringResource(R.string.tvx_card_tools),
                description = stringResource(R.string.tvx_card_tools_desc),
                icon = Icons.Default.Build,
                modifier = Modifier.weight(1f),
                stackHeader = true,
                onClick = { onOpenTab(HomeActivity.TAB_TOOLS) }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TvActionCard(
                title = stringResource(R.string.tvx_card_automation),
                description = stringResource(R.string.tvx_card_automation_desc),
                icon = Icons.Default.Schedule,
                modifier = Modifier.width(TvCardWidth),
                onClick = { onOpenTab(HomeActivity.TAB_AUTOMATION) }
            )
            TvActionCard(
                title = stringResource(R.string.tvx_card_profiles),
                description = stringResource(R.string.tvx_card_profiles_desc),
                icon = Icons.Default.Person,
                modifier = Modifier.width(TvCardWidth),
                onClick = { onOpenTab(HomeActivity.TAB_PROFILES) }
            )
            TvActionCard(
                title = stringResource(R.string.tvx_card_settings),
                description = stringResource(R.string.tvx_card_settings_desc),
                icon = Icons.Default.Settings,
                modifier = Modifier.width(TvCardWidth),
                onClick = { onOpenTab(HomeActivity.TAB_SETTINGS) }
            )
            TvActionCard(
                title = stringResource(
                    if (incognito) R.string.tvx_action_incognito_off else R.string.tvx_action_incognito_on
                ),
                description = stringResource(R.string.tvx_card_profiles_desc),
                icon = Icons.Default.Person,
                modifier = Modifier.width(TvCardWidth),
                onClick = onToggleIncognito
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        // ----- Actions rapides -----
        Text(
            text = protectCardWords(quickTitle),
            style = MaterialTheme.typography.titleLarge,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TvVoiceCard(
                voiceAvailable = voiceAvailable,
                onClick = { launchVoice() }
            )
            TvActionCard(
                title = stringResource(R.string.tvx_action_sleep),
                description = stringResource(R.string.tvx_card_settings_desc),
                icon = Icons.Default.Settings,
                modifier = Modifier.width(TvCardWidth),
                onClick = onSleepNow
            )
            TvActionCard(
                title = stringResource(
                    if (incognito) R.string.tvx_action_incognito_off else R.string.tvx_action_incognito_on
                ),
                description = stringResource(R.string.tvx_recommendation_assistant_desc),
                icon = Icons.Default.Person,
                modifier = Modifier.width(TvCardWidth),
                onClick = onToggleIncognito
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        // ----- Dernières notes -----
        Text(
            text = protectCardWords(sectionNotes),
            style = MaterialTheme.typography.titleLarge,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (notes.isEmpty()) {
            Text(
                text = protectCardWords(noNotes),
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                notes.take(6).forEach { note ->
                    TvActionCard(
                        title = note.title.ifBlank { stringResource(R.string.tvx_card_notes) },
                        description = note.content
                            .trim()
                            .replace(Regex("\\s+"), " ")
                            .take(110),
                        icon = Icons.Default.Edit,
                        modifier = Modifier.width(340.dp),
                        titleMaxLines = Int.MAX_VALUE,
                        onClick = { onOpenTab(HomeActivity.TAB_NOTES) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    pendingConsent?.let { consent ->
        val refuseFocus = remember { FocusRequester() }
        LaunchedEffect(consent) { runCatching { refuseFocus.requestFocus() } }
        AlertDialog(
            onDismissRequest = { consent.decision.complete(false) },
            title = {
                Text(
                    text = protectCardWords(stringResource(R.string.online_ai_consent_title)),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = protectCardWords(
                        stringResource(
                            if (consent.askMode) R.string.online_ai_consent_ask
                            else R.string.online_ai_consent_general
                        )
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 24.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { consent.decision.complete(true) },
                    modifier = Modifier.height(60.dp)
                ) {
                    Text(protectCardWords(stringResource(R.string.online_ai_consent_allow)), fontSize = 22.sp)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { consent.decision.complete(false) },
                    modifier = Modifier
                        .height(60.dp)
                        .focusRequester(refuseFocus)
                ) {
                    Text(protectCardWords(stringResource(R.string.online_ai_consent_refuse)), fontSize = 22.sp)
                }
            }
        )
    }
}

@Composable
private fun TvConversationMessage(turn: ChatTurn) {
    val isUser = turn.role == "user"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isUser) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (isUser) Icons.Default.Person else Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = remember(turn.content) { protectCardWords(turn.content) },
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 22.sp,
                color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Bouton « Parler » de l'assistant TV. Masqué quand l'interface vocale n'est pas
 * disponible (appareil sans micro physique ou sans reconnaissance vocale).
 * Exposé pour les tests d'interface.
 */
@Composable
fun TvTalkButton(
    voiceAvailable: Boolean,
    onClick: () -> Unit
) {
    if (!voiceAvailable) return
    Button(
        onClick = onClick,
        modifier = Modifier.height(64.dp)
    ) {
        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(28.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(protectCardWords(stringResource(R.string.tvx_voice)), fontSize = 22.sp)
    }
}

/**
 * Carte vocale « Parler à Orhun » des actions rapides. Masquée quand l'interface
 * vocale n'est pas disponible (appareil sans micro physique ou sans reconnaissance vocale).
 * Exposée pour les tests d'interface.
 */
@Composable
fun TvVoiceCard(
    voiceAvailable: Boolean,
    onClick: () -> Unit
) {
    if (!voiceAvailable) return
    TvActionCard(
        title = stringResource(R.string.tvx_action_voice),
        description = stringResource(R.string.tvx_recommendation_assistant_desc),
        icon = Icons.Default.Mic,
        modifier = Modifier.width(TvCardWidth),
        onClick = onClick
    )
}

@Composable
private fun TvActionCard(
    title: String,
    description: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    titleMaxLines: Int = 3,
    stackHeader: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick)
            .border(
                width = if (focused) 4.dp else 1.dp,
                color = if (focused) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            ),
        shape = shape,
        color = if (focused) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = if (focused) 8.dp else 2.dp
    ) {
        Column(
            modifier = if (stackHeader) {
                Modifier.padding(horizontal = 16.dp, vertical = 18.dp)
            } else {
                Modifier.padding(20.dp)
            }
        ) {
            val tint = if (focused) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.primary
            val titleColor = if (focused) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface
            if (stackHeader) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                TvCardTitle(
                    text = title,
                    color = titleColor,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = titleMaxLines
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    TvCardTitle(
                        text = title,
                        color = titleColor,
                        modifier = Modifier.weight(1f),
                        maxLines = titleMaxLines
                    )
                }
            }
            if (description.isNotBlank()) {
                val displayDescription = remember(description) { protectCardWords(description) }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = displayDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 17.sp,
                    color = if (focused) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Titre de carte TV : pour les cartes standard, le titre reste sur une ligne à
 * 24-22 sp s'il y tient. Un titre long de plusieurs mots passe sur une ligne de
 * plus à 24-22 sp, puis sur les lignes prévues à 24-18 sp sans césure, pour
 * rester lisible au lieu de rétrécir (ex. « Abilita la navigazione in
 * incognito », « Перевести в режим ожидания » ou « シークレットモードを有効に
 * する »). Un mot seul non CJK trop large (ex. « Редактирование ») utilise la
 * césure à la plus grande taille lisible plutôt que de tomber à 18 sp. Les
 * cartes qui passent [maxLines] à [Int.MAX_VALUE] (ex. titres de notes) gardent
 * le titre entier sans ellipse : une ligne confortable, sinon trois lignes sans
 * césure, sinon autant de lignes que nécessaire à 18 sp minimum (14 sp
 * seulement pour un mot insécable trop large).
 */
@Composable
private fun TvCardTitle(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 2
) {
    val measurer = rememberTextMeasurer()
    val language = UserPreferences(LocalContext.current).uiLanguage
    val titleStyle = MaterialTheme.typography.titleLarge
    val baseStyle = remember(language, titleStyle) {
        titleStyle.copy(
            fontWeight = FontWeight.Bold,
            lineBreak = LineBreak.Paragraph,
            hyphens = Hyphens.Auto,
            localeList = LocaleList(language)
        )
    }
    val lineLimit = maxLines.coerceAtLeast(1)
    val displayText = remember(text) { protectCardWords(text) }
    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val fit = remember(displayText, maxWidthPx, baseStyle, lineLimit) {
            measureTvTitle(measurer, displayText, baseStyle, maxWidthPx, lineLimit)
        }
        Text(
            text = displayText,
            style = baseStyle.copy(
                fontSize = fit.fontSize,
                lineHeight = fit.lineHeight,
                hyphens = if (fit.hyphenate) Hyphens.Auto else Hyphens.None
            ),
            color = color,
            maxLines = fit.maxLines,
            softWrap = fit.softWrap,
            overflow = fit.overflow
        )
    }
}

internal data class TvTitleFit(
    val fontSize: TextUnit,
    val lineHeight: TextUnit,
    val maxLines: Int,
    val softWrap: Boolean,
    val hyphenate: Boolean = false,
    val overflow: TextOverflow = TextOverflow.Clip
)

internal const val TV_TITLE_MAX_SP = 24f
internal const val TV_TITLE_ONE_LINE_COMFORT_SP = 22f
internal const val TV_TITLE_COMFORT_SP = 18f
internal const val TV_TITLE_NOTE_MIN_SP = 14f
private val TvCardWidth = 350.dp

internal fun measureTvTitle(
    measurer: TextMeasurer,
    text: String,
    baseStyle: TextStyle,
    maxWidthPx: Int,
    lineLimit: Int
): TvTitleFit {
    if (lineLimit == Int.MAX_VALUE) {
        // Titres de notes : une seule ligne tant que la taille reste confortable
        // (24 à 18 sp).
        var size = TV_TITLE_MAX_SP
        while (size >= TV_TITLE_COMFORT_SP) {
            val layout = measurer.measure(
                text = AnnotatedString(text),
                style = baseStyle.copy(fontSize = size.sp),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                constraints = Constraints(maxWidth = maxWidthPx)
            )
            if (!layout.hasVisualOverflow) {
                return TvTitleFit(size.sp, baseStyle.lineHeight, 1, false)
            }
            size -= 1f
        }
        // Titre de note long : d'abord la plus grande taille confortable qui
        // tient sur trois lignes sans césure, puis le texte entier sur autant
        // de lignes que nécessaire à 18 sp minimum (jamais d'ellipse).
        size = TV_TITLE_MAX_SP
        while (size >= TV_TITLE_COMFORT_SP) {
            val lineHeight = (size * 1.2f).sp
            val layout = measurer.measure(
                text = AnnotatedString(text),
                style = baseStyle.copy(
                    fontSize = size.sp,
                    lineHeight = lineHeight,
                    hyphens = Hyphens.None
                ),
                maxLines = 3,
                softWrap = true,
                overflow = TextOverflow.Clip,
                constraints = Constraints(maxWidth = maxWidthPx)
            )
            val linesFit = layout.lineCount <= 3 &&
                (0 until layout.lineCount).all { layout.getLineRight(it) <= maxWidthPx + 0.5f }
            if (!layout.hasVisualOverflow && linesFit) {
                return TvTitleFit(size.sp, lineHeight, layout.lineCount.coerceAtLeast(1), true)
            }
            size -= 1f
        }
        size = TV_TITLE_COMFORT_SP
        while (size >= TV_TITLE_NOTE_MIN_SP) {
            val lineHeight = (size * 1.2f).sp
            val layout = measurer.measure(
                text = AnnotatedString(text),
                style = baseStyle.copy(
                    fontSize = size.sp,
                    lineHeight = lineHeight,
                    hyphens = Hyphens.None
                ),
                maxLines = Int.MAX_VALUE,
                softWrap = true,
                overflow = TextOverflow.Clip,
                constraints = Constraints(maxWidth = maxWidthPx)
            )
            val linesFit = (0 until layout.lineCount).all {
                layout.getLineRight(it) <= maxWidthPx + 0.5f
            }
            if (!layout.hasVisualOverflow && linesFit) {
                return TvTitleFit(size.sp, lineHeight, layout.lineCount.coerceAtLeast(1), true)
            }
            size -= 1f
        }
        val lineHeight = (TV_TITLE_NOTE_MIN_SP * 1.2f).sp
        val layout = measurer.measure(
            text = AnnotatedString(text),
            style = baseStyle.copy(fontSize = TV_TITLE_NOTE_MIN_SP.sp, lineHeight = lineHeight),
            maxLines = Int.MAX_VALUE,
            softWrap = true,
            overflow = TextOverflow.Clip,
            constraints = Constraints(maxWidth = maxWidthPx)
        )
        return TvTitleFit(
            TV_TITLE_NOTE_MIN_SP.sp,
            lineHeight,
            layout.lineCount.coerceAtLeast(1),
            true
        )
    }

    // Cartes standard : une ligne à 24-22 sp si le titre y tient. Un titre
    // long de plusieurs mots garde 24-22 sp en passant sur une ligne de plus
    // si besoin, puis 24-18 sp sur les lignes prévues sans césure, pour rester
    // lisible sans rétrécir (ex. « Abilita la navigazione in incognito »,
    // « シークレットモードを有効にする »). Un mot seul trop large passe à la
    // plus grande taille lisible avec césure plutôt que de tomber à 18 sp
    // (ex. « Редактирование »).
    var size = TV_TITLE_MAX_SP
    while (size >= TV_TITLE_ONE_LINE_COMFORT_SP) {
        val layout = measurer.measure(
            text = AnnotatedString(text),
            style = baseStyle.copy(fontSize = size.sp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            constraints = Constraints(maxWidth = maxWidthPx)
        )
        if (!layout.hasVisualOverflow) {
            return TvTitleFit(size.sp, baseStyle.lineHeight, 1, false)
        }
        size -= 1f
    }

    // Une ligne de plus à 24-22 sp avant de rétrécir sous 22 sp.
    val extraLineLimit = lineLimit + 1
    size = TV_TITLE_MAX_SP
    while (size >= TV_TITLE_ONE_LINE_COMFORT_SP) {
        val lineHeight = (size * 1.2f).sp
        val layout = measurer.measure(
            text = AnnotatedString(text),
            style = baseStyle.copy(
                fontSize = size.sp,
                lineHeight = lineHeight,
                hyphens = Hyphens.None
            ),
            maxLines = extraLineLimit,
            softWrap = true,
            overflow = TextOverflow.Clip,
            constraints = Constraints(maxWidth = maxWidthPx)
        )
        val linesFit = layout.lineCount <= extraLineLimit &&
            (0 until layout.lineCount).all { layout.getLineRight(it) <= maxWidthPx + 0.5f }
        if (!layout.hasVisualOverflow && linesFit &&
            breaksOnlyAtWordBoundaries(text, layout)
        ) {
            return TvTitleFit(size.sp, lineHeight, layout.lineCount.coerceAtLeast(1), true)
        }
        size -= 1f
    }

    // Titre long : la plus grande taille confortable qui tient sur les lignes
    // prévues sans césure, pour garder les mots entiers. Un mot seul non CJK
    // (ex. « Редактирование ») ne peut pas être coupé aux espaces : il passe
    // directement à la césure pour rester à une taille lisible.
    if (text.any { it.isWhitespace() || isCjk(it) }) {
        size = TV_TITLE_MAX_SP
        while (size >= TV_TITLE_COMFORT_SP) {
            val lineHeight = (size * 1.2f).sp
            val layout = measurer.measure(
                text = AnnotatedString(text),
                style = baseStyle.copy(
                    fontSize = size.sp,
                    lineHeight = lineHeight,
                    hyphens = Hyphens.None
                ),
                maxLines = lineLimit,
                softWrap = true,
                overflow = TextOverflow.Clip,
                constraints = Constraints(maxWidth = maxWidthPx)
            )
            val linesFit = layout.lineCount <= lineLimit &&
                (0 until layout.lineCount).all { layout.getLineRight(it) <= maxWidthPx + 0.5f }
            if (!layout.hasVisualOverflow && linesFit &&
                breaksOnlyAtWordBoundaries(text, layout)
            ) {
                return TvTitleFit(size.sp, lineHeight, layout.lineCount.coerceAtLeast(1), true)
            }
            size -= 1f
        }
    }

    // Dernier recours sans descendre sous 18 sp : un mot dépasse encore la
    // largeur de la carte ou les lignes prévues. Autoriser la césure à la plus
    // grande taille confortable qui tient sur les lignes.
    size = TV_TITLE_MAX_SP
    while (size >= TV_TITLE_COMFORT_SP) {
        val lineHeight = (size * 1.2f).sp
        val layout = measurer.measure(
            text = AnnotatedString(text),
            style = baseStyle.copy(fontSize = size.sp, lineHeight = lineHeight),
            maxLines = lineLimit,
            softWrap = true,
            overflow = TextOverflow.Clip,
            constraints = Constraints(maxWidth = maxWidthPx)
        )
        if (!layout.hasVisualOverflow) {
            return TvTitleFit(size.sp, lineHeight, layout.lineCount.coerceAtLeast(1), true, true)
        }
        size -= 1f
    }

    // Filet de sécurité : si le titre dépasse encore à 18 sp, il reste entier
    // sur autant de lignes que nécessaire plutôt que d'être coupé ou réduit.
    val lineHeight = (TV_TITLE_COMFORT_SP * 1.2f).sp
    val layout = measurer.measure(
        text = AnnotatedString(text),
        style = baseStyle.copy(fontSize = TV_TITLE_COMFORT_SP.sp, lineHeight = lineHeight),
        maxLines = Int.MAX_VALUE,
        softWrap = true,
        overflow = TextOverflow.Clip,
        constraints = Constraints(maxWidth = maxWidthPx)
    )
    return TvTitleFit(
        TV_TITLE_COMFORT_SP.sp,
        lineHeight,
        maxOf(lineLimit, layout.lineCount),
        true
    )
}

private fun breaksOnlyAtWordBoundaries(text: String, layout: TextLayoutResult): Boolean {
    for (line in 0 until layout.lineCount - 1) {
        val end = layout.getLineEnd(line, visibleEnd = true)
        if (end <= 0 || end >= text.length) continue
        val before = text[end - 1]
        val after = text[end]
        if (isCjk(before) || isCjk(after)) continue
        if (before.isLetterOrDigit() && after.isLetterOrDigit()) return false
    }
    return true
}

private fun isCjk(c: Char): Boolean =
    c.code in 0x3040..0x30FF || c.code in 0x3400..0x9FFF || c.code in 0xAC00..0xD7A3

private val ChatHistorySaver: Saver<List<ChatTurn>, Any> = listSaver(
    save = { turns -> turns.flatMap { listOf(it.role, it.content) } },
    restore = { flat ->
        flat.chunked(2).mapNotNull { pair ->
            if (pair.size == 2) ChatTurn(pair[0], pair[1]) else null
        }
    }
)

private fun clockNow(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
