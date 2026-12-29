package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.OnlineConsentGate
import com.harputoglu.orhun.ai.OnlineConsentPrompt
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.PromptBuilder
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Demande d'écriture dans le bloc-notes.
 * [directContent] est renseigné pour une note dictée (« note : acheter du pain ») ;
 * sinon [instruction] décrit le texte à rédiger (« fais-moi un résumé de… »).
 */
data class AiNoteRequest(val instruction: String, val directContent: String? = null)

/** Résultat d’une tentative de rédaction de note (modèle local ou IA en ligne). */
internal data class NoteAiContent(val content: String, val aiReady: Boolean, val refused: Boolean)

/**
 * Essaie le modèle local et l'IA en ligne dans l'ordre demandé.
 * L'accord en ligne n'est demandé que lorsque l'IA en ligne est réellement nécessaire.
 */
internal suspend fun generateNoteContent(
    hasLocalModel: Boolean,
    onlineConsent: OnlineConsentGate,
    preferOnline: Boolean,
    promptOnlineConsent: OnlineConsentPrompt,
    generateLocal: suspend () -> String,
    generateOnline: suspend () -> String
): NoteAiContent {
    var content = ""
    var aiReady = false
    suspend fun tryOnline() {
        if (!onlineConsent.requestConsent(prompt = promptOnlineConsent)) return
        aiReady = true
        content = generateOnline().trim()
    }
    val onlineFirst = preferOnline && onlineConsent.canTry
    if (onlineFirst) tryOnline()
    if (content.isEmpty() && hasLocalModel) {
        aiReady = true
        content = generateLocal().trim()
    }
    if (content.isEmpty() && !onlineFirst && onlineConsent.canTry && !onlineConsent.refused) {
        tryOnline()
    }
    return NoteAiContent(content, aiReady, onlineConsent.refused)
}

/** Message à afficher quand aucune note n’a pu être rédigée. */
internal fun noteFailureMessageRes(aiReady: Boolean, refused: Boolean): Int = when {
    aiReady -> R.string.ai_note_failed
    refused -> R.string.online_ai_no_model_consent
    else -> R.string.ai_note_no_model
}

/**
 * Orhun AI écrit dans le bloc-notes : « écris un rapport ... dans mon bloc-notes »,
 * « prends une note : ... ». Le texte rédigé est enregistré dans une note du profil actif.
 */
object AiNoteWriter {

    private const val NOTE_WORD = "(?:bloc[- ]?notes?|notes?|carnet)"
    private val NOTE_WORD_REGEX = Regex(NOTE_WORD, RegexOption.IGNORE_CASE)

    private val DESTINATION = Regex(
        "(?:dans|sur|in|into|to)\\s+(?:mon|ma|mes|le|la|les|my|the)\\s+$NOTE_WORD\\b" +
            "|\\b(?:notlar[ıi]ma|not\\s+defterime)\\b",
        RegexOption.IGNORE_CASE
    )

    /** Verbe d'action qui montre que l'utilisateur demande d'écrire le contenu. */
    private val ACTION = Regex(
        "\\b(?:fais|fais-moi|écris|ecris|écrire|ecrire|rédige|redige|rédiger|rediger|prépare|prepare|préparer|preparer|" +
            "génère|genere|générer|generer|ajoute|ajouter|mets|mettre|enregistre|enregistrer|résume|resume|résumer|resumer|" +
            "crée|cree|créer|creer|prends|prendre|write|make|create|add|save|generate|prepare|summarize|summarise|take|" +
            "yaz|hazırla|hazirla|ekle|özetle|ozetle|kaydet|oluştur|olustur)\\b",
        RegexOption.IGNORE_CASE
    )

    private val DIRECT_START = Regex(
        "^(?:prends|écris|ecris|crée|cree|ajoute|fais|mets|enregistre|note|write|create|add|make|take|save|" +
            "not\\s+al|not\\s+yaz|not\\s+ekle)\\b",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_CONNECTOR = Regex(
        "(?:\\s+(?:et|puis|and|ve)\\s+)?(?:mets[- ]le|met[- ]le|ajoute[- ]le|enregistre[- ]le|écris[- ]le|ecris[- ]le|" +
            "mets[- ]la|ajoute[- ]la|save it|add it|write it|put it|ekle|kaydet)\\b",
        RegexOption.IGNORE_CASE
    )

    /** Repère une demande d'écriture dans le bloc-notes ; null sinon. */
    fun parse(raw: String): AiNoteRequest? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (!NOTE_WORD_REGEX.containsMatchIn(text)) return null

        // Note dictée : « note : … », « prends une note : … », « ajoute dans mon bloc-notes : … ».
        val colon = text.indexOf(':').takeIf { it >= 0 } ?: text.indexOf('：')
        if (colon > 0) {
            val prefix = text.substring(0, colon).trim()
            if (DIRECT_START.containsMatchIn(prefix) && NOTE_WORD_REGEX.containsMatchIn(prefix)) {
                val direct = text.substring(colon + 1).trim()
                if (direct.isNotEmpty()) return AiNoteRequest(instruction = "", directContent = direct)
            }
        }

        val dest = DESTINATION.find(text) ?: return null
        if (!ACTION.containsMatchIn(text)) return null
        val instruction = text.removeRange(dest.range)
            .let { TRAILING_CONNECTOR.replace(it, "") }
            .replace(Regex("\\s+"), " ")
            .trim().trim(',', '.', ';', '-', ' ')
        if (instruction.isBlank()) return null
        return AiNoteRequest(instruction = instruction)
    }

    /** Rédige (si besoin) puis enregistre la note ; retourne le message de confirmation. */
    suspend fun write(
        context: Context,
        prefs: UserPreferences,
        request: AiNoteRequest,
        onOnlineConsent: OnlineConsentPrompt = { false }
    ): String =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            if (prefs.incognito) return@withContext context.getString(R.string.incognito_save_blocked)
            var content = request.directContent?.trim().orEmpty()
            var aiReady = false
            var onlineRefused = false
            if (content.isEmpty()) {
                val model = runCatching { LlmEngine.installedModel(app) }.getOrNull()
                val onlineEnabled = runCatching { OnlineLlm.isEnabled(app) }.getOrDefault(false)
                val hasAccount = runCatching { OnlineLlm.configuredServices(app).isNotEmpty() }.getOrDefault(false)
                val childRestricted = runCatching { ProfileStore.isChildRestricted(prefs) }.getOrDefault(false)
                val onlineConsent = OnlineConsentGate(
                    onlineEnabled = onlineEnabled,
                    hasAccount = hasAccount,
                    incognito = prefs.incognito,
                    mode = prefs.internetMode,
                    consent = prefs.internetConsent,
                    childRestricted = childRestricted
                )
                val preferOnline = runCatching { OnlineLlm.isOnlineFirst(app) }.getOrDefault(false)
                val consentPrompt: OnlineConsentPrompt = { askMode ->
                    val accepted = onOnlineConsent(askMode)
                    if (accepted && !prefs.internetConsent) prefs.internetConsent = true
                    accepted
                }
                val outcome = generateNoteContent(
                    hasLocalModel = model != null,
                    onlineConsent = onlineConsent,
                    preferOnline = preferOnline,
                    promptOnlineConsent = consentPrompt,
                    generateLocal = {
                        val result = runCatching {
                            LlmEngine.generate(
                                context = app,
                                history = listOf(ChatTurn("user", notePrompt(prefs.uiLanguage, request.instruction))),
                                maxTokens = prefs.aiMaxTokens,
                                temperature = prefs.aiTemperature
                            )
                        }.getOrNull()
                        result?.text.orEmpty()
                    },
                    generateOnline = {
                        val service = runCatching {
                            OnlineLlm.chooseServiceId(app, OnlineLlm.AUTO_ID, request.instruction)
                        }.getOrNull()
                        if (service == null) {
                            ""
                        } else {
                            val system = PromptBuilder.systemPrompt(
                                prefs.aiName, prefs.aiPersonality, prefs.uiLanguage, prefs.aiAppellations
                            ) + " " + noteSystemHint(prefs.uiLanguage)
                            val online = runCatching {
                                OnlineLlm.generate(
                                    context = app,
                                    prefs = prefs,
                                    systemPrompt = system,
                                    history = listOf(ChatTurn("user", request.instruction)),
                                    serviceId = service,
                                    askApproved = onlineConsent.askApproved
                                )
                            }.getOrNull()
                            online?.text.orEmpty()
                        }
                    }
                )
                content = outcome.content
                aiReady = outcome.aiReady
                onlineRefused = outcome.refused
            }
            if (content.isBlank()) {
                return@withContext context.getString(
                    noteFailureMessageRes(aiReady = aiReady, refused = onlineRefused)
                )
            }
            val title = makeTitle(request.instruction, content, context.getString(R.string.auto_note_default_title))
            val id = runCatching {
                OrhunApp.database.noteDao().insertNote(
                    NoteEntity(
                        title = title,
                        content = content,
                        profileId = prefs.activeProfileId
                    )
                )
            }.getOrNull()
            if (id == null || id <= 0L) return@withContext context.getString(R.string.ai_note_failed)
            context.getString(R.string.ai_note_saved, title)
        }

    private fun notePrompt(language: String, instruction: String): String = when (language) {
        "en" -> "Write the content of a personal note. Reply only with the note text, without introduction or comment: $instruction"
        "tr" -> "Kişisel bir notun içeriğini yaz. Yalnızca not metnini ver, giriş veya yorum ekleme: $instruction"
        else -> "Rédige le contenu d’une note personnelle. Réponds seulement par le texte de la note, sans introduction ni commentaire : $instruction"
    }

    private fun noteSystemHint(language: String): String = when (language) {
        "en" -> "You write note content. Reply only with the note text, without introduction or comment."
        "tr" -> "Not içeriği yazarsın. Yalnızca not metnini ver, giriş veya yorum ekleme."
        else -> "Tu rédiges le contenu d’une note. Réponds seulement par le texte de la note, sans introduction ni commentaire."
    }

    private fun makeTitle(instruction: String, content: String, fallback: String): String {
        val cleaned = instruction
            .replace(
                Regex(
                    "^(?:fais[- ]moi|fais|écris|ecris|rédige|redige|prépare|prepare|génère|genere|donne[- ]moi|" +
                        "write|make|create|prepare|generate|give me|yaz|hazırla|hazirla|oluştur|olustur)\\s+",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(
                Regex("^(?:un|une|le|la|les|des|du|de|a|an|the|bir)\\s+", RegexOption.IGNORE_CASE),
                ""
            )
            .trim().trim(':', '.', ',', ' ')
        val base = cleaned.ifBlank { content.lineSequence().firstOrNull().orEmpty() }.trim()
        return base.take(40).ifBlank { fallback }.replaceFirstChar { it.uppercase() }
    }
}
