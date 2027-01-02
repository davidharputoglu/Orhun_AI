package com.harputoglu.orhun.ui.tv

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.AiErrors
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.DeviceProfiles
import com.harputoglu.orhun.ai.GenerateResult
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.ModelAdvisor
import com.harputoglu.orhun.ai.OnlineConsentGate
import com.harputoglu.orhun.ai.OnlineConsentPrompt
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.PromptBuilder
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SpeechService
import com.harputoglu.orhun.util.AiActionRouter
import com.harputoglu.orhun.util.AppLocale
import com.harputoglu.orhun.util.ChildFilter
import com.harputoglu.orhun.util.CommandRouter
import com.harputoglu.orhun.util.HabitStore
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.util.ScenarioExecutor
import com.harputoglu.orhun.util.StyleStore
import com.harputoglu.orhun.util.VoiceLanguage
import com.harputoglu.orhun.util.VoiceReplyPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Permet au bouton Arrêter de l'assistant TV d'annuler la génération locale en cours. */
class TvAskSession {
    @Volatile
    var stopped: Boolean = false
        private set

    @Volatile
    private var localGenerationId: Long? = null

    @Synchronized
    fun attachGeneration(id: Long) {
        if (stopped) {
            LlmEngine.cancelGeneration(id)
        } else {
            localGenerationId = id
        }
    }

    @Synchronized
    fun detachGeneration(id: Long) {
        if (localGenerationId == id) localGenerationId = null
    }

    @Synchronized
    fun stop() {
        stopped = true
        localGenerationId?.let { LlmEngine.cancelGeneration(it) }
    }
}

/**
 * Choisit entre modèle local et IA en ligne pour une demande TV.
 * L'accord en ligne n'est demandé qu'au moment où l'IA en ligne est nécessaire.
 */
internal suspend fun generateTvAnswer(
    hasLocalModel: Boolean,
    onlineConsent: OnlineConsentGate,
    preferOnline: Boolean,
    slowLocal: Boolean,
    isStopped: () -> Boolean,
    promptOnlineConsent: OnlineConsentPrompt,
    generateLocal: suspend () -> GenerateResult,
    generateOnline: suspend () -> GenerateResult
): GenerateResult {
    suspend fun tryOnline(): GenerateResult? {
        if (!onlineConsent.requestConsent(prompt = promptOnlineConsent)) return null
        return generateOnline()
    }
    val onlineFirst = OnlineLlm.shouldTryOnlineFirst(onlineConsent.canTry, preferOnline, slowLocal)
    return if (onlineFirst) {
        val online = tryOnline()
        when {
            isStopped() -> GenerateResult("", cancelled = true)
            online != null && online.text.isNotBlank() -> online
            hasLocalModel -> {
                val local = generateLocal()
                when {
                    isStopped() -> GenerateResult("", cancelled = true)
                    local.text.isNotBlank() -> local
                    online == null || onlineConsent.refused -> local
                    else -> AiErrors.preferredFailure(online, local)
                }
            }
            else -> online ?: GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_DISABLED)
        }
    } else if (hasLocalModel) {
        val local = generateLocal()
        if (isStopped()) {
            GenerateResult("", cancelled = true)
        } else if (!local.cancelled && local.text.isBlank() && onlineConsent.canTry) {
            val online = tryOnline()
            when {
                isStopped() -> GenerateResult("", cancelled = true)
                online == null || onlineConsent.refused -> local
                online.text.isNotBlank() -> online
                else -> AiErrors.preferredFailure(online, local)
            }
        } else {
            local
        }
    } else {
        val online = tryOnline()
        if (isStopped()) GenerateResult("", cancelled = true)
        else online ?: GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_DISABLED)
    }
}

/** Message quand aucun modèle local utilisable n'est installé sur la TV. */
internal fun tvNoModelMessageRes(installed: Boolean, refused: Boolean): Int = when {
    refused -> R.string.online_ai_no_model_consent
    installed -> R.string.tvx_error_no_model
    else -> R.string.tvx_no_model
}

/** Message d'échec TV : garde la cause précise, dont la bibliothèque native incompatible. */
internal fun tvErrorMessageRes(result: GenerateResult): Int = when {
    result.cancelled -> R.string.ai_cancelled
    result.errorCode == GenerateResult.ERROR_CONTEXT -> R.string.tvx_error_context
    result.errorCode == GenerateResult.ERROR_LOCAL_MISSING ||
        result.errorCode == GenerateResult.ERROR_LOCAL_LOAD ||
        result.errorCode == GenerateResult.ERROR_LOCAL_PROMPT -> R.string.tvx_error_no_model
    else -> AiErrors.messageRes(result)
}

/** Résultat du traitement TV avant l'appel à l'IA. */
internal sealed class TvRequestPreparation {
    data class Answer(val text: String) : TvRequestPreparation()
    data class Question(val text: String) : TvRequestPreparation()
    object Ignored : TvRequestPreparation()
}

/** Filtre une réponse TV comme sur téléphone quand le profil Enfant est actif. */
internal fun filterTvChildAnswer(childRestricted: Boolean, answer: String): String {
    if (!childRestricted || answer.isEmpty()) return answer
    return runCatching { ChildFilter.filterResponse(answer) }.getOrDefault(answer)
}

/**
 * Applique avant l'IA les mêmes règles que l'écran Assistant du téléphone :
 * demande enfant bloquée d'abord, scénarios « nom de l'IA » ensuite, puis routage
 * des commandes et retrait du nom d'appel. Une réponse routée est filtrée pour
 * le profil Enfant.
 */
internal suspend fun prepareTvRequest(
    text: String,
    childRestricted: Boolean,
    blockedChildAnswer: String,
    triggerAiNameScenarios: suspend () -> Unit,
    route: suspend () -> String?,
    stripCallName: () -> String?
): TvRequestPreparation {
    if (childRestricted && ChildFilter.isBlockedRequest(text)) {
        return TvRequestPreparation.Answer(blockedChildAnswer)
    }
    try {
        triggerAiNameScenarios()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Un scénario en erreur ne doit pas empêcher la réponse à la demande.
    }
    val routed = try {
        route()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
    if (!routed.isNullOrBlank()) {
        return TvRequestPreparation.Answer(filterTvChildAnswer(childRestricted, routed))
    }
    val question = stripCallName() ?: return TvRequestPreparation.Ignored
    return TvRequestPreparation.Question(question)
}

/** Enregistre la question libre pour l'apprentissage du style, jamais en incognito. */
internal suspend fun recordTvStyle(
    styleLearningEnabled: Boolean,
    incognito: Boolean,
    question: String,
    record: suspend (String) -> Unit
) {
    if (!styleLearningEnabled || incognito) return
    val clean = question.trim()
    if (clean.isEmpty()) return
    record(clean)
}

/**
 * Télécommande vocale Android TV : prépare l'intent de reconnaissance vocale
 * système, lit le texte reconnu (ou la requête d'un intent ASSIST / VOICE_COMMAND /
 * SEARCH), puis transmet la demande au routeur de commandes locales ou au modèle
 * local. La synthèse vocale de la réponse utilise [SpeechService] si l'option
 * « lire les réponses » est active.
 */
object TvVoiceRemote {

    /** Délai maximal de la génération locale de l'assistant TV. */
    private const val TV_LOCAL_TIMEOUT_MS = 45_000L

    /** Délai local réduit quand l'IA en ligne est disponible. */
    private const val TV_ONLINE_FALLBACK_MS = 20_000L

    const val ACTION_VOICE_COMMAND = "android.intent.action.VOICE_COMMAND"
    const val EXTRA_ASSIST_QUERY = "android.intent.extra.ASSIST_INPUT"
    const val EXTRA_QUERY = "android.speech.extra.QUERY"
    const val EXTRA_VOICE_QUERY = "query"

    /** Vrai si l'intent vient de la télécommande vocale ou d'une recherche vocale. */
    fun handlesIntent(intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        return action == Intent.ACTION_ASSIST ||
            action == ACTION_VOICE_COMMAND ||
            action == Intent.ACTION_SEARCH ||
            action == RecognizerIntent.ACTION_RECOGNIZE_SPEECH
    }

    /** Extrait le texte déjà reconnu d'un intent entrant, ou null s'il faut écouter. */
    fun extractQuery(intent: Intent?): String? {
        if (intent == null) return null
        val results = intent.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val first = results?.firstOrNull()?.trim()
        if (!first.isNullOrEmpty()) return first
        val extras = listOf(
            Intent.EXTRA_TEXT,
            android.app.SearchManager.QUERY,
            EXTRA_QUERY,
            EXTRA_VOICE_QUERY,
            EXTRA_ASSIST_QUERY
        )
        for (key in extras) {
            val value = intent.getStringExtra(key)?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        val charSequence = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()
        return charSequence?.takeIf { it.isNotEmpty() }
    }

    /** Types de périphériques d'entrée qui correspondent à un vrai micro physique. */
    private val PHYSICAL_MIC_TYPES: Set<Int> = buildSet {
        add(AudioDeviceInfo.TYPE_BUILTIN_MIC)
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        add(AudioDeviceInfo.TYPE_USB_DEVICE)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
    }

    internal fun hasPhysicalMicrophone(hasMicrophoneFeature: Boolean, inputTypes: Collection<Int>): Boolean =
        hasMicrophoneFeature && inputTypes.any { it in PHYSICAL_MIC_TYPES }

    /**
     * Vrai si l'interface vocale TV (bouton « Parler » et carte vocale) doit être
     * affichée : il faut à la fois un micro physique et la reconnaissance vocale.
     */
    internal fun isTvVoiceUiVisible(hasPhysicalMicrophone: Boolean, hasSpeechRecognition: Boolean): Boolean =
        hasPhysicalMicrophone && hasSpeechRecognition

    /**
     * Surcharge réservée aux tests instrumentés pour simuler un micro physique
     * absent (false) ou présent (true). Null en production : le matériel réel décide.
     */
    @Volatile
    internal var physicalMicrophoneOverrideForTest: Boolean? = null

    /**
     * Vrai si l'appareil a un micro physique : la fonction matérielle existe et le
     * service audio voit au moins une entrée de type micro (intégré, casque, USB,
     * Bluetooth). Les entrées fictives (téléphonie, tuner, écho) ne comptent pas.
     * Un service de reconnaissance vocale présent ne suffit pas.
     */
    fun hasPhysicalMicrophone(context: Context): Boolean {
        physicalMicrophoneOverrideForTest?.let { return it }
        val app = context.applicationContext
        val hasFeature = runCatching {
            app.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        }.getOrDefault(false)
        if (!hasFeature) return false
        val audioManager = runCatching {
            app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }.getOrNull() ?: return false
        val inputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        }.getOrNull() ?: return false
        return hasPhysicalMicrophone(hasFeature, inputs.map { it.type })
    }

    /**
     * Vrai si le bouton « Parler » et la carte vocale peuvent ouvrir la reconnaissance
     * vocale : l'appareil a un micro physique, un service Android existe et une activité
     * répond à ACTION_RECOGNIZE_SPEECH. Sans micro (TV sans micro), l'interface vocale
     * est masquée même si un service de reconnaissance vocale est présent.
     */
    fun isSpeechRecognitionAvailable(context: Context): Boolean {
        val app = context.applicationContext
        val hasMicrophone = hasPhysicalMicrophone(app)
        val hasRecognition = hasMicrophone && runCatching {
            SpeechRecognizer.isRecognitionAvailable(app)
        }.getOrDefault(false) && runCatching {
            app.packageManager.resolveActivity(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH),
                PackageManager.MATCH_DEFAULT_ONLY
            ) != null
        }.getOrDefault(false)
        return isTvVoiceUiVisible(hasMicrophone, hasRecognition)
    }

    /** Intent standard de reconnaissance vocale pour la télécommande / le micro. */
    fun recognitionIntent(context: Context, prompt: String, language: String = "fr"): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, VoiceLanguage.bcp47(language))
        }

    /** Texte reconnu retourné par l'activité système de reconnaissance vocale. */
    fun parseResult(resultCode: Int, data: Intent?): String? {
        if (resultCode != Activity.RESULT_OK || data == null) return null
        val results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        return results?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Envoie [text] à l'assistant : commandes locales d'abord, puis modèle IA local.
     * Ne bloque jamais l'appelant : toute exception devient un message lisible.
     * Retourne null si le message est vide ou ne contient que le nom d'appel
     * (« Orhun, » seul) : il doit être ignoré, sans appel à l'IA.
     */
    suspend fun ask(
        context: Context,
        prefs: UserPreferences,
        text: String,
        session: TvAskSession = TvAskSession(),
        previousTurns: List<ChatTurn> = emptyList(),
        onOnlineConsent: OnlineConsentPrompt = { false }
    ): String? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val app = context.applicationContext
        fun tvString(id: Int): String = AppLocale.getString(app, prefs.uiLanguage, id)
        suspend fun route(block: suspend () -> String?): String? = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val childRestricted = runCatching { ProfileStore.isChildRestricted(prefs) }.getOrDefault(false)
        val prepared = prepareTvRequest(
            text = clean,
            childRestricted = childRestricted,
            blockedChildAnswer = CommandRouter.childFilterMessage(prefs.uiLanguage),
            triggerAiNameScenarios = {
                withContext(Dispatchers.IO) {
                    ScenarioExecutor.runForAiNameMentioned(app, prefs, clean)
                }
            },
            route = {
                var routed = route {
                    CommandRouter.handle(context, prefs, clean) { askMode -> onOnlineConsent(askMode) }
                }
                if (routed.isNullOrBlank()) {
                    routed = route {
                        AiActionRouter.handle(context, prefs, clean) { askMode -> onOnlineConsent(askMode) }
                    }
                }
                routed
            },
            // Question libre : retire le nom d'appel au début avant l'envoi à l'IA,
            // comme sur téléphone. Un message réduit au nom d'appel seul est ignoré.
            stripCallName = {
                PromptBuilder.questionToSend(
                    clean, prefs.aiName, prefs.wakeWord, prefs.aiAppellations,
                    sensitivity = prefs.wakeSensitivity
                )
            }
        )
        val question = when (prepared) {
            is TvRequestPreparation.Answer -> return prepared.text
            TvRequestPreparation.Ignored -> return null
            is TvRequestPreparation.Question -> prepared.text
        }
        if (session.stopped) return tvString(R.string.ai_cancelled)

        val installed = runCatching { LlmEngine.installedModel(app) }.getOrNull()
        val model = installed?.takeIf {
            runCatching { LlmEngine.isInstalled(app, it) }.getOrDefault(false)
        }
        val onlineEnabled = runCatching { OnlineLlm.isEnabled(app) }.getOrDefault(false)
        val hasAccount = runCatching { OnlineLlm.configuredServices(app).isNotEmpty() }.getOrDefault(false)
        val onlineConsent = OnlineConsentGate(
            onlineEnabled = onlineEnabled,
            hasAccount = hasAccount,
            incognito = prefs.incognito,
            mode = prefs.internetMode,
            consent = prefs.internetConsent,
            childRestricted = childRestricted
        )
        val consentPrompt: OnlineConsentPrompt = { askMode ->
            val accepted = onOnlineConsent(askMode)
            val ok = accepted && !session.stopped
            if (ok && !prefs.internetConsent) prefs.internetConsent = true
            ok
        }
        if (model == null && !onlineConsent.requestConsent(prompt = consentPrompt)) {
            if (session.stopped) return tvString(R.string.ai_cancelled)
            return tvString(
                tvNoModelMessageRes(installed = installed != null, refused = onlineConsent.refused)
            )
        }
        recordTvStyle(prefs.styleLearningEnabled, prefs.incognito, question) { sample ->
            withContext(Dispatchers.IO) {
                runCatching { StyleStore.record(app, prefs, sample, "chat") }
            }
        }

        val profile = withContext(Dispatchers.IO) {
            runCatching { DeviceProfiles.collect(app) }.getOrNull()
        }
        // Même règle que l'assistant du téléphone et le robot : IA en ligne d'abord si
        // l'utilisateur l'a demandé ou si le modèle local est lent sur cet appareil.
        val preferOnline = onlineConsent.canTry && runCatching { OnlineLlm.isOnlineFirst(app) }.getOrDefault(false)
        val slowLocal = model != null && profile != null && ModelAdvisor.isSlowOnDevice(profile, model)
        val onlineFirst = OnlineLlm.shouldTryOnlineFirst(onlineConsent.canTry, preferOnline, slowLocal)
        // Échanges précédents de l'écran TV + question en cours, comme sur téléphone.
        val history = TvConversation.historyForAi(
            previousTurns, clean, prefs.aiName, prefs.wakeWord, prefs.aiAppellations,
            sensitivity = prefs.wakeSensitivity
        )
        var localTimedOut = false

        suspend fun runLocal(): GenerateResult {
            val generationId = LlmEngine.newGenerationId()
            session.attachGeneration(generationId)
            val localLimit = if (onlineConsent.canTry && !onlineFirst) TV_ONLINE_FALLBACK_MS else TV_LOCAL_TIMEOUT_MS
            return try {
                coroutineScope {
                    val timeoutJob = launch {
                        delay(localLimit)
                        if (!session.stopped) {
                            localTimedOut = true
                            LlmEngine.cancelGeneration(generationId)
                        }
                    }
                    try {
                        val local = withContext(Dispatchers.IO) {
                            runCatching {
                                LlmEngine.generate(
                                    context = app,
                                    history = history,
                                    maxTokens = prefs.aiMaxTokens,
                                    temperature = prefs.aiTemperature,
                                    generationId = generationId
                                )
                            }.getOrNull() ?: GenerateResult("", errorCode = GenerateResult.ERROR_LOCAL)
                        }
                        if (localTimedOut && local.cancelled) {
                            GenerateResult("", errorCode = GenerateResult.ERROR_TIMEOUT)
                        } else local
                    } finally {
                        timeoutJob.cancel()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                session.detachGeneration(generationId)
            }
        }

        suspend fun runOnline(): GenerateResult = try {
            withContext(Dispatchers.IO) {
                runCatching {
                    val system = buildOnlineSystemPrompt(app, prefs)
                    val service = OnlineLlm.chooseServiceId(app, OnlineLlm.AUTO_ID, question)
                    OnlineLlm.generate(
                        context = app,
                        prefs = prefs,
                        systemPrompt = system,
                        history = history,
                        serviceId = service,
                        maxTokens = prefs.aiMaxTokens,
                        temperature = prefs.aiTemperature,
                        askApproved = onlineConsent.askApproved
                    )
                }.getOrNull() ?: GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE)
            }
        } catch (e: CancellationException) {
            throw e
        }

        val result = generateTvAnswer(
            hasLocalModel = model != null,
            onlineConsent = onlineConsent,
            preferOnline = preferOnline,
            slowLocal = slowLocal,
            isStopped = { session.stopped },
            promptOnlineConsent = consentPrompt,
            generateLocal = { runLocal() },
            generateOnline = { runOnline() }
        )
        if (session.stopped) return tvString(R.string.ai_cancelled)
        val reply = filterTvChildAnswer(childRestricted, result.text.trim())
        if (reply.isNotEmpty()) return reply
        val fallback = tvString(tvErrorMessageRes(result))
        return filterTvChildAnswer(childRestricted, fallback)
    }

    private suspend fun buildOnlineSystemPrompt(context: Context, prefs: UserPreferences): String {
        var system = PromptBuilder.systemPrompt(
            prefs.aiName, prefs.aiPersonality, prefs.uiLanguage, prefs.aiAppellations
        )
        if (prefs.styleLearningEnabled && !prefs.incognito) {
            val hint = runCatching { StyleStore.hint(context, prefs) }.getOrDefault("")
            if (hint.isNotBlank()) system += "\n" + hint
        }
        if (!prefs.incognito) {
            val habitHint = runCatching {
                HabitStore.promptHint(context, prefs.activeProfileId, prefs.uiLanguage)
            }.getOrDefault("")
            if (habitHint.isNotBlank()) system += "\n" + habitHint
        }
        return system
    }

    /**
     * Lit la réponse à voix haute si l'option est activée ou si la demande vient de la
     * voix ([force] vrai, sans stockage). [onUnavailable] prévient si la voix Android manque.
     */
    fun speak(
        context: Context,
        prefs: UserPreferences,
        text: String,
        force: Boolean = false,
        onUnavailable: (() -> Unit)? = null
    ) {
        if (!VoiceReplyPolicy.shouldSpeak(force, prefs.speakReplies) || text.isBlank()) return
        runCatching {
            val main = Handler(Looper.getMainLooper())
            main.post {
                runCatching {
                    val tts = SpeechService(
                        context.applicationContext,
                        prefs.uiLanguage,
                        prefs.voiceRate,
                        prefs.voicePitch,
                        voiceKey = prefs.ttsVoiceKey,
                        onUnavailable = onUnavailable
                    )
                    tts.speak(text)
                    main.postDelayed({ runCatching { tts.shutdown() } }, 15_000)
                }
            }
        }
    }

}
