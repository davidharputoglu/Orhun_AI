package com.harputoglu.orhun.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.AiErrors
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.DeviceProfiles
import com.harputoglu.orhun.ai.GenerateResult
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.ModelAdvisor
import com.harputoglu.orhun.ai.OnlineConsentGate
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.PromptBuilder
import com.harputoglu.orhun.data.local.entity.ChatEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.HomeActivity
import com.harputoglu.orhun.ui.LocalizedApp
import com.harputoglu.orhun.ui.VoiceInputActivity
import com.harputoglu.orhun.ui.overlay.RobotOverlay
import com.harputoglu.orhun.ui.overlay.RobotState
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.util.AiActionRouter
import com.harputoglu.orhun.util.AppLocale
import com.harputoglu.orhun.util.CommandRouter
import com.harputoglu.orhun.util.HabitStore
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.IncognitoMemory
import com.harputoglu.orhun.util.LanguagePacks
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.util.StyleStore
import com.harputoglu.orhun.util.VoiceReplyPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    companion object {
        const val ACTION_QUICK_INPUT = "com.harputoglu.orhun.QUICK_INPUT"
        const val EXTRA_TEXT = "TEXT"
        const val EXTRA_FROM_VOICE = "FROM_VOICE"
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "orhun_overlay_channel"
        /** Délai maximal de la réponse locale du robot avant de passer à l'IA en ligne. */
        private const val ROBOT_LOCAL_TIMEOUT_MS = 45_000L
        /** Délai local réduit quand l'IA en ligne est disponible. */
        private const val ROBOT_ONLINE_FALLBACK_MS = 20_000L

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: UserPreferences
    private var composeView: ComposeView? = null
    private val overlayLanguage = mutableStateOf("fr")
    private lateinit var params: WindowManager.LayoutParams
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var revealJob: Job? = null
    private var answerJob: Job? = null
    private var answerSeq = 0L
    private var pendingConsent: CompletableDeferred<Boolean>? = null
    private var activeLocalGenerationId: Long? = null
    @Volatile
    private var lastRangeAt: Long = 0L

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        val languageChanged = prefs.uiLanguage != overlayLanguage.value
        overlayLanguage.value = prefs.uiLanguage
        if (languageChanged) updateNotification()
        RobotState.loadFrom(prefs)
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private fun handleQuickInput(intent: Intent?) {
        if (intent?.action != ACTION_QUICK_INPUT) return
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty().trim()
        if (text.isNotEmpty()) {
            // Discussion vocale : pas de champ de saisie, la question et la réponse s'écrivent en bulles.
            submitText(text, fromVoice = intent.getBooleanExtra(EXTRA_FROM_VOICE, false))
        }
    }

    private val quickInputReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            handleQuickInput(intent)
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        // L'état doit être restauré avant ON_CREATE : sinon la bibliothèque refuse
        // ("Restarter must be created only during owner's initialization stage").
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        prefs = UserPreferences(this)
        overlayLanguage.value = prefs.uiLanguage
        RobotState.loadFrom(prefs)
        RobotState.reset()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForeground(NOTIFICATION_ID, createNotification())
        // Sans la permission d'affichage par-dessus les autres applis, addView lèverait une
        // exception et ferait planter l'application : on s'arrête proprement.
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        showOverlay()

        prefs.prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        ContextCompat.registerReceiver(
            this,
            quickInputReceiver,
            IntentFilter(ACTION_QUICK_INPUT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isRunning && intent?.action == ACTION_QUICK_INPUT) handleQuickInput(intent)
        return START_STICKY
    }

    private fun buildParams(): WindowManager.LayoutParams {
        val bounds = windowManager.currentWindowMetrics.bounds
        val robotPx = (RobotState.sizeDp * resources.displayMetrics.density).toInt()
        val defaultX = (bounds.width() - robotPx - (12 * resources.displayMetrics.density).toInt()).coerceAtLeast(0)
        val defaultY = bounds.height() / 3
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.robotX.takeIf { it >= 0 }?.coerceIn(0, bounds.width()) ?: defaultX
            y = prefs.robotY.takeIf { it >= 0 }?.coerceIn(0, bounds.height()) ?: defaultY
        }
    }

    private fun showOverlay() {
        params = buildParams()

        val view = ComposeView(this).apply {
            setContent {
                LocalizedApp(uiLanguage = overlayLanguage.value) {
                    OrhunTheme(dynamicColor = false) {
                        RobotOverlay(
                            onDrag = { dx, dy -> moveBy(dx, dy) },
                            onDragEnd = { onDragEnd() },
                            onTapRobot = { openInput() },
                            onDoubleTapRobot = {
                                closePanels()
                                openSettings()
                            },
                            onLongPressRobot = {
                                if (!OrhunVolumePanel.show(applicationContext)) {
                                    openMenu()
                                }
                            },
                            onSend = { text -> submitText(text) },
                            onStop = { stopGeneration() },
                            onAllowOnline = { resolveConsent(true) },
                            onRefuseOnline = { resolveConsent(false) },
                            onMic = { launchVoiceInput() },
                            onClosePanels = { closePanels() },
                            onCycleSize = { cycleSize() },
                            onOpenSettings = {
                                closePanels()
                                openSettings()
                            },
                            onChooseImage = {
                                closePanels()
                                openSettings(openImagePicker = true)
                            },
                            onHideRobot = {
                                closePanels()
                                stopSelf()
                            }
                        )
                    }
                }
            }
        }

        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                if (RobotState.consentOpen) resolveConsent(false) else closePanels()
            }
            false
        }

        view.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                when {
                    RobotState.consentOpen -> {
                        resolveConsent(false)
                        true
                    }
                    RobotState.inputOpen || RobotState.menuOpen -> {
                        closePanels()
                        true
                    }
                    else -> false
                }
            } else {
                false
            }
        }

        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            clampPanel()
        }

        composeView = view
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        windowManager.addView(view, params)
    }

    private fun screenBounds() = windowManager.currentWindowMetrics.bounds

    private fun moveBy(dx: Float, dy: Float) {
        val view = composeView ?: return
        val bounds = screenBounds()
        val width = view.width
        val height = view.height
        val maxX = (bounds.width() - width).coerceAtLeast(0)
        val maxY = (bounds.height() - height).coerceAtLeast(0)
        params.x = (params.x + dx.toInt()).coerceIn(0, maxX)
        params.y = (params.y + dy.toInt()).coerceIn(0, maxY)
        windowManager.updateViewLayout(view, params)
    }

    private fun onDragEnd() {
        if (prefs.robotSnapToEdge) {
            snapToEdge()
        }
        savePosition()
    }

    private fun snapToEdge() {
        val view = composeView ?: return
        val width = view.width
        if (width == 0) return
        val bounds = screenBounds()
        val zone = (48 * resources.displayMetrics.density).toInt()
        val target = when {
            params.x <= zone -> 0
            params.x + width >= bounds.width() - zone ->
                (bounds.width() - width).coerceAtLeast(0)
            else -> params.x
        }
        if (target != params.x) {
            params.x = target
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun clampPanel() {
        val view = composeView ?: return
        val bounds = screenBounds()
        val width = view.width
        val height = view.height
        if (width == 0 || height == 0) return
        val newX = params.x.coerceIn(0, (bounds.width() - width).coerceAtLeast(0))
        val newY = params.y.coerceIn(0, (bounds.height() - height).coerceAtLeast(0))
        if (newX != params.x || newY != params.y) {
            params.x = newX
            params.y = newY
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun savePosition() {
        prefs.robotX = params.x
        prefs.robotY = params.y
    }

    private fun setFocusable(focusable: Boolean) {
        val view = composeView ?: return
        params.flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        params.softInputMode = if (focusable) {
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        } else {
            WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        }
        windowManager.updateViewLayout(view, params)
    }

    private fun openInput(prefilled: String? = null) {
        resolveConsent(false)
        revealJob?.cancel()
        RobotState.menuOpen = false
        RobotState.inputOpen = true
        RobotState.dismissDialogue()
        if (prefilled != null) {
            RobotState.inputText = prefilled
        }
        setFocusable(true)
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private fun openMenu() {
        resolveConsent(false)
        revealJob?.cancel()
        RobotState.inputOpen = false
        RobotState.menuOpen = true
        RobotState.dismissDialogue()
        setFocusable(false)
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private fun closePanels() {
        if (!RobotState.inputOpen && !RobotState.menuOpen) return
        if (RobotState.inputOpen && !RobotState.menuOpen) {
            savePosition()
        }
        RobotState.closePanels()
        setFocusable(false)
    }

    /** Répond à la demande d'accord de l'IA en ligne, ou l'annule si [allow] est faux. */
    private fun resolveConsent(allow: Boolean) {
        val decision = pendingConsent ?: return
        pendingConsent = null
        RobotState.hideConsent()
        composeView?.postDelayed({ clampPanel() }, 120)
        decision.complete(allow)
    }

    /** Affiche le panneau d'accord du robot et attend la réponse. */
    private suspend fun askOnlineConsent(askMode: Boolean): Boolean = withContext(Dispatchers.Main.immediate) {
        val decision = CompletableDeferred<Boolean>()
        pendingConsent = decision
        RobotState.showConsent(askMode)
        setFocusable(false)
        composeView?.postDelayed({ clampPanel() }, 120)
        try {
            decision.await()
        } finally {
            if (pendingConsent === decision) pendingConsent = null
            RobotState.hideConsent()
            composeView?.postDelayed({ clampPanel() }, 120)
        }
    }

    /** Arrête la génération en cours depuis le bouton Arrêter du robot. */
    private fun stopGeneration() {
        if (!RobotState.thinking && !RobotState.consentOpen && answerJob?.isActive != true) return
        resolveConsent(false)
        answerSeq++
        val job = answerJob
        answerJob = null
        job?.cancel()
        activeLocalGenerationId?.let { LlmEngine.cancelGeneration(it) }
        activeLocalGenerationId = null
        revealJob?.cancel()
        RobotState.updateThinking(false)
        val current = RobotState.statusMessage
        val thinkingText = localizedString(R.string.ai_thinking)
        RobotState.statusMessage =
            if (!current.isNullOrBlank() && current != thinkingText) current
            else localizedString(R.string.ai_cancelled)
        RobotState.writtenChars = RobotState.statusMessage?.length ?: Int.MAX_VALUE
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private fun submitText(raw: String, fromVoice: Boolean = false) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val speakReply = VoiceReplyPolicy.shouldSpeak(fromVoice, prefs.speakReplies)
        revealJob?.cancel()
        resolveConsent(false)
        // Arrête une génération précédente encore en cours avant d'en lancer une nouvelle.
        answerJob?.let { job ->
            if (job.isActive) {
                activeLocalGenerationId?.let { LlmEngine.cancelGeneration(it) }
                activeLocalGenerationId = null
                job.cancel()
            }
        }
        val seq = ++answerSeq
        RobotState.inputText = ""
        RobotState.userMessage = text
        RobotState.statusMessage = null
        RobotState.writtenChars = Int.MAX_VALUE
        // La discussion se poursuit en bulles sous le robot.
        RobotState.closePanels()
        setFocusable(false)
        val handler = Handler(Looper.getMainLooper())
        answerJob = scope.launch {
            RobotState.updateThinking(true)
            try {
            IncognitoManager.touch(prefs)
            val chatDao = OrhunApp.database.chatDao()
            val incognito = prefs.incognito
            val memoryBefore = if (incognito) {
                IncognitoMemory.snapshot()
                    .filter { it.sender == "user" || it.sender == "orhun" }
                    .takeLast(8)
                    .map { ChatTurn(if (it.sender == "user") "user" else "assistant", it.message) }
            } else {
                emptyList()
            }
            suspend fun keep(sender: String, message: String) {
                if (incognito) {
                    IncognitoMemory.add(sender, message)
                } else {
                    runCatching { chatDao.insertChat(ChatEntity(sender = sender, message = message)) }
                }
            }
            var routed = withContext(Dispatchers.IO) {
                try {
                    CommandRouter.handle(this@OverlayService, prefs, text) { askMode ->
                        askOnlineConsent(askMode)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            if (routed == null) {
                routed = withContext(Dispatchers.IO) {
                    try {
                        AiActionRouter.handle(this@OverlayService, prefs, text) { askMode ->
                            askOnlineConsent(askMode)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            if (routed != null) {
                withContext(Dispatchers.IO) {
                    keep("user", text)
                    keep("orhun", routed)
                }
                revealAnswer(routed, speak = speakReply)
                composeView?.postDelayed({ clampPanel() }, 120)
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
                RobotState.dismissDialogue()
                composeView?.postDelayed({ clampPanel() }, 120)
                return@launch
            }
            RobotState.userMessage = question
            val model = withContext(Dispatchers.IO) {
                runCatching { LlmEngine.installedModel(this@OverlayService) }.getOrNull()
            }
            val onlineEnabled = withContext(Dispatchers.IO) {
                runCatching { OnlineLlm.isEnabled(this@OverlayService) }.getOrDefault(false)
            }
            val hasOnlineAccount = withContext(Dispatchers.IO) {
                runCatching { OnlineLlm.configuredServices(this@OverlayService).isNotEmpty() }.getOrDefault(false)
            }
            val onlineConsent = OnlineConsentGate(
                onlineEnabled = onlineEnabled,
                hasAccount = hasOnlineAccount,
                incognito = prefs.incognito,
                mode = prefs.internetMode,
                consent = prefs.internetConsent,
                childRestricted = runCatching { ProfileStore.isChildRestricted(prefs) }.getOrDefault(false)
            )
            suspend fun ensureOnlineConsent(): Boolean {
                if (onlineConsent.canUse) return true
                if (!onlineConsent.shouldAsk()) return false
                val accepted = askOnlineConsent(prefs.internetMode == UserPreferences.INTERNET_ASK)
                if (!isActive || answerSeq != seq || !accepted) {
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
                val answer = localizedString(
                    if (onlineConsent.refused) R.string.online_ai_no_model_consent
                    else R.string.ai_not_installed
                )
                withContext(Dispatchers.IO) {
                    keep("user", question)
                    keep("orhun", answer)
                }
                revealAnswer(answer, speak = speakReply)
                composeView?.postDelayed({ clampPanel() }, 120)
                return@launch
            }
            withContext(Dispatchers.IO) { runCatching { StyleStore.record(this@OverlayService, prefs, question, "chat") } }
            RobotState.statusMessage = localizedString(R.string.ai_thinking)
            RobotState.writtenChars = Int.MAX_VALUE
            composeView?.postDelayed({ clampPanel() }, 120)
            var generatedText = false
            val answer = try {
                val history = withContext(Dispatchers.IO) {
                    PromptBuilder.questionHistoryAfterRecord(
                        incognito = incognito,
                        memoryBefore = memoryBefore,
                        loadStoredTurns = {
                            chatDao.getAllChats().first()
                                .sortedWith(compareBy({ it.timestamp }, { it.id }))
                                .filter { it.sender == "user" || it.sender == "orhun" }
                                .map { ChatTurn(if (it.sender == "user") "user" else "assistant", it.message) }
                        },
                        recordUserQuestion = { keep("user", question) },
                        text = text,
                        aiName = prefs.aiName,
                        wakeWord = prefs.wakeWord,
                        appellations = prefs.aiAppellations,
                        sensitivity = prefs.wakeSensitivity
                    )
                }
                val profile = withContext(Dispatchers.IO) {
                    runCatching { DeviceProfiles.collect(this@OverlayService) }.getOrNull()
                }
                val preferOnline = onlineConsent.canTry && runCatching {
                    OnlineLlm.isOnlineFirst(this@OverlayService)
                }.getOrDefault(false)
                val slowLocal = model != null && profile != null &&
                    ModelAdvisor.isSlowOnDevice(profile, model)
                val onlineFirst = OnlineLlm.shouldTryOnlineFirst(onlineConsent.canTry, preferOnline, slowLocal)
                var localTimedOut = false

                suspend fun runOnline(): GenerateResult {
                    if (!ensureOnlineConsent()) {
                        return GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_DISABLED)
                    }
                    if (onlineFirst || localTimedOut) {
                        RobotState.statusMessage = localizedString(R.string.ai_thinking)
                        RobotState.writtenChars = Int.MAX_VALUE
                        composeView?.postDelayed({ clampPanel() }, 120)
                    }
                    return withContext(Dispatchers.IO) {
                        runCatching {
                            val system = buildOnlineSystemPrompt(incognito)
                            val service = OnlineLlm.chooseServiceId(this@OverlayService, OnlineLlm.AUTO_ID, question)
                            OnlineLlm.generate(
                                context = this@OverlayService,
                                prefs = prefs,
                                systemPrompt = system,
                                history = history,
                                serviceId = service,
                                askApproved = onlineConsent.askApproved
                            ) { piece ->
                                handler.post {
                                    if (answerSeq == seq && RobotState.thinking) {
                                        streamAnswer(piece)
                                        composeView?.postDelayed({ clampPanel() }, 120)
                                    }
                                }
                            }
                        }.getOrNull()
                    } ?: GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE)
                }

                suspend fun runLocal(): GenerateResult {
                    val sb = StringBuilder()
                    val localLimit = if (onlineConsent.canTry && !onlineFirst) ROBOT_ONLINE_FALLBACK_MS else ROBOT_LOCAL_TIMEOUT_MS
                    val generationId = LlmEngine.newGenerationId()
                    activeLocalGenerationId = generationId
                    val timeoutJob = launch {
                        delay(localLimit)
                        if (isActive && answerSeq == seq) {
                            localTimedOut = true
                            LlmEngine.cancelGeneration(generationId)
                        }
                    }
                    val local = try {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                LlmEngine.generate(this@OverlayService, history, generationId = generationId) { piece ->
                                    sb.append(piece)
                                    handler.post {
                                        if (answerSeq == seq && RobotState.thinking) {
                                            streamAnswer(sb.toString())
                                            composeView?.postDelayed({ clampPanel() }, 120)
                                        }
                                    }
                                }
                            }.getOrNull() ?: GenerateResult("", errorCode = GenerateResult.ERROR_LOCAL)
                        }
                    } finally {
                        timeoutJob.cancel()
                        if (activeLocalGenerationId == generationId) activeLocalGenerationId = null
                    }
                    return if (localTimedOut && local.cancelled) {
                        GenerateResult("", errorCode = GenerateResult.ERROR_TIMEOUT)
                    } else local
                }

                if (!isActive || answerSeq != seq) return@launch
                // IA en ligne d'abord si l'utilisateur l'a demandé (ou si le modèle local est
                // lent sur cet appareil, ex. Qwen 1.5B sur 4 Go), puis modèle local en secours.
                // Sinon : modèle local d'abord, puis IA en ligne si le local échoue ou est trop lent.
                val result: GenerateResult = if (onlineFirst) {
                    val online = runOnline()
                    if (!isActive || answerSeq != seq) return@launch
                    if (online.text.isNotBlank() || model == null) {
                        online
                    } else {
                        val local = runLocal()
                        when {
                            local.text.isNotBlank() -> local
                            onlineConsent.refused -> local
                            else -> AiErrors.preferredFailure(online, local)
                        }
                    }
                } else if (model != null) {
                    val local = runLocal()
                    if (!isActive || answerSeq != seq) return@launch
                    if (!local.cancelled && local.text.isBlank() && onlineConsent.canTry) {
                        val online = runOnline()
                        if (!isActive || answerSeq != seq) return@launch
                        when {
                            online.text.isNotBlank() -> online
                            onlineConsent.refused -> local
                            else -> AiErrors.preferredFailure(online, local)
                        }
                    } else {
                        local
                    }
                } else {
                    val online = runOnline()
                    if (!isActive || answerSeq != seq) return@launch
                    online
                }
                if (!isActive || answerSeq != seq) return@launch
                generatedText = result.text.isNotBlank()
                if (result.text.isNotBlank()) result.text else localizedString(AiErrors.messageRes(result))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                localizedString(R.string.ai_error_memory)
            } catch (e: Exception) {
                localizedString(R.string.ai_error_generic)
            }
            if (!isActive || answerSeq != seq) return@launch
            withContext(Dispatchers.IO) {
                keep("orhun", answer)
            }
            revealAnswer(answer, speak = speakReply && (generatedText || fromVoice))
            composeView?.postDelayed({ clampPanel() }, 120)
            } finally {
                RobotState.updateThinking(false)
                if (answerSeq == seq) answerJob = null
            }
        }
    }

    private suspend fun buildOnlineSystemPrompt(incognito: Boolean): String {
        var system = PromptBuilder.systemPrompt(
            prefs.aiName, prefs.aiPersonality, prefs.uiLanguage, prefs.aiAppellations
        )
        if (prefs.styleLearningEnabled && !incognito) {
            val hint = runCatching { StyleStore.hint(this@OverlayService, prefs) }.getOrDefault("")
            if (hint.isNotBlank()) system += "\n" + hint
        }
        if (!incognito) {
            val habitHint = runCatching {
                HabitStore.promptHint(this@OverlayService, prefs.activeProfileId, prefs.uiLanguage)
            }.getOrDefault("")
            if (habitHint.isNotBlank()) system += "\n" + habitHint
        }
        return system
    }

    /** Pendant la génération, le texte s'écrit au fur et à mesure dans la bulle. */
    private fun streamAnswer(text: String) {
        if (RobotState.statusMessage != text) {
            RobotState.statusMessage = text
        }
        RobotState.writtenChars = text.length
    }

    /**
     * Affiche la réponse d'Orhun dans sa bulle et l'écrit progressivement.
     * Si [speak] est vrai, le texte s'écrit au rythme de la voix grâce aux positions
     * de mots du moteur vocal ; sinon (ou si le moteur ne les fournit pas), il s'écrit
     * à vitesse de lecture.
     */
    private fun revealAnswer(text: String, speak: Boolean) {
        revealJob?.cancel()
        RobotState.updateThinking(false)
        val full = text.ifBlank { localizedString(R.string.ai_error_generic) }
        RobotState.statusMessage = full
        RobotState.writtenChars = 0
        if (!speak) {
            revealJob = scope.launch {
                var i = 0
                while (i < full.length && RobotState.statusMessage == full) {
                    i++
                    RobotState.writtenChars = i
                    delay(28)
                }
            }
            return
        }
        val speech = runCatching {
            SpeechService(
                this,
                prefs.uiLanguage,
                prefs.voiceRate,
                prefs.voicePitch,
                voiceKey = prefs.ttsVoiceKey,
                onUnavailable = { appendSpeechUnavailable(full) }
            )
        }.getOrNull()
        if (speech == null) {
            revealAnswer(full, speak = false)
            appendSpeechUnavailable(full)
            return
        }
        lastRangeAt = 0L
        speech.speak(
            full,
            onRange = { end ->
                if (RobotState.statusMessage == full) {
                    RobotState.writtenChars = maxOf(RobotState.writtenChars, end.coerceIn(0, full.length))
                    lastRangeAt = SystemClock.uptimeMillis()
                }
            },
            onDone = {
                if (RobotState.statusMessage == full) RobotState.writtenChars = full.length
            }
        )
        Handler(Looper.getMainLooper()).postDelayed(
            { runCatching { speech.shutdown() } },
            (15_000 + full.length * 80L).coerceAtMost(180_000L)
        )
        revealJob = scope.launch {
            // Repli : si le moteur vocal ne donne pas la position des mots, écrire à vitesse de lecture.
            delay(600)
            var i = RobotState.writtenChars
            while (isActive && RobotState.statusMessage == full && i < full.length) {
                if (SystemClock.uptimeMillis() - lastRangeAt < 400L) {
                    i = RobotState.writtenChars
                    delay(40)
                } else {
                    i++
                    RobotState.writtenChars = i
                    delay(65)
                }
            }
        }
    }

    /** Ajoute le message d'indisponibilité de la voix Android sous la réponse. */
    private fun appendSpeechUnavailable(base: String) {
        if (RobotState.statusMessage != base) return
        val warning = localizedString(R.string.se_voice_tts_unavailable)
        val combined = "$base\n\n$warning"
        RobotState.statusMessage = combined
        RobotState.writtenChars = combined.length
    }

    private fun launchVoiceInput() {
        resolveConsent(false)
        val intent = Intent(this, VoiceInputActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }.onFailure {
            RobotState.closePanels()
            RobotState.statusMessage = localizedString(R.string.voice_input_unavailable)
            RobotState.writtenChars = RobotState.statusMessage?.length ?: 0
            setFocusable(false)
        }
    }

    private fun openSettings(openImagePicker: Boolean = false) {
        resolveConsent(false)
        val intent = Intent(this, HomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_SETTINGS)
            if (openImagePicker) {
                putExtra(HomeActivity.EXTRA_OPEN_IMAGE_PICKER, true)
            }
        }
        startActivity(intent)
    }

    private fun cycleSize() {
        val next = when (prefs.robotSize) {
            UserPreferences.ROBOT_TINY -> UserPreferences.ROBOT_SMALL
            UserPreferences.ROBOT_SMALL -> UserPreferences.ROBOT_MEDIUM
            UserPreferences.ROBOT_MEDIUM -> UserPreferences.ROBOT_LARGE
            else -> UserPreferences.ROBOT_TINY
        }
        prefs.robotSize = next
        prefs.robotSizeDp = 0
        RobotState.loadFrom(prefs)
        RobotState.closePanels()
        setFocusable(false)
        savePosition()
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private fun localizedString(id: Int): String {
        val key = runCatching { resources.getResourceEntryName(id) }.getOrNull()
        return key?.let { LanguagePacks.strings(this, prefs.uiLanguage)?.get(it) }
            ?: AppLocale.wrap(this).getString(id)
    }

    /** Met à jour titre et texte de la notification sans relancer le service. */
    private fun updateNotification() {
        runCatching {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(NOTIFICATION_ID, createNotification())
        }
    }

    private fun createNotification(): Notification {
        val channel = NotificationChannel(
            CHANNEL_ID,
            localizedString(R.string.overlay_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)

        val settingsIntent = Intent(this, HomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_SETTINGS)
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(localizedString(R.string.overlay_notification_title))
            .setContentText(localizedString(R.string.overlay_notification_text))
            .setSmallIcon(R.drawable.ic_stat_orhun)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .build()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        resolveConsent(false)
        isRunning = false
        runCatching { savePosition() }
        runCatching { prefs.prefs.unregisterOnSharedPreferenceChangeListener(prefsListener) }
        runCatching { unregisterReceiver(quickInputReceiver) }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        composeView?.let { runCatching { windowManager.removeView(it) } }
        composeView = null
        scope.cancel()
        store.clear()
    }
}
