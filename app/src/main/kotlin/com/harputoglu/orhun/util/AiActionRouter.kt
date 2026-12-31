package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.OnlineConsentGate
import com.harputoglu.orhun.ai.OnlineConsentPrompt
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/** Action comprise par l'assistant dans une demande libre. */
data class AiActionPlan(
    val action: String,
    val app: String = "",
    val target: String = "",
    val message: String = "",
    val text: String = "",
    val query: String = "",
    val url: String = "",
    val time: String = "",
    val value: String = ""
)

/**
 * Analyse pure des demandes d'action : repère les phrases qui peuvent viser une
 * action Android et lit la réponse JSON (ou simple texte) du modèle.
 */
object AiActionPlanner {

    const val ACTION_OPEN_APP = "open_app"
    const val ACTION_MESSAGE = "message"
    const val ACTION_CALL = "call"
    const val ACTION_SEARCH = "search"
    const val ACTION_OPEN_URL = "open_url"
    const val ACTION_NOTE = "note"
    const val ACTION_REMINDER = "reminder"
    const val ACTION_ALARM = "alarm"
    const val ACTION_MEDIA = "media"
    const val ACTION_THEME = "theme"
    const val ACTION_SETTINGS = "settings"

    const val SYSTEM_PROMPT =
        "Tu es le planificateur d'actions d'Orhun sur Android. Analyse la demande de l'utilisateur " +
            "et réponds uniquement par UN objet JSON, sans phrase autour. " +
            "Actions possibles :\n" +
            "{\"action\":\"open_app\",\"app\":\"whatsapp\"}\n" +
            "{\"action\":\"message\",\"app\":\"whatsapp\",\"target\":\"Maman\",\"message\":\"Salut\"}\n" +
            "{\"action\":\"call\",\"app\":\"whatsapp\",\"target\":\"Maman\"}\n" +
            "{\"action\":\"search\",\"query\":\"recette de couscous\"}\n" +
            "{\"action\":\"open_url\",\"url\":\"https://example.com\"}\n" +
            "{\"action\":\"note\",\"text\":\"acheter du pain\"}\n" +
            "{\"action\":\"reminder\",\"text\":\"appeler le médecin\",\"time\":\"08:30\"}\n" +
            "{\"action\":\"alarm\",\"time\":\"07:00\"}\n" +
            "{\"action\":\"media\",\"value\":\"pause\"}\n" +
            "{\"action\":\"theme\",\"value\":\"dark\"}\n" +
            "{\"action\":\"settings\",\"value\":\"wifi\"}\n" +
            "{\"action\":\"none\"} pour une question, une explication ou une conversation normale.\n" +
            "N'invente jamais de destinataire, de numéro, de message ni d'heure absents de la demande. " +
            "Si la personne demande seulement comment faire ou pose une question, réponds {\"action\":\"none\"}. " +
            "Pour un message sans texte, laisse \"message\" vide. " +
            "Les valeurs de media sont play, pause, next, previous, volume_up, volume_down. " +
            "Réponds dans la langue de l'utilisateur pour les valeurs, mais garde les clés JSON en anglais."

    private val actionVerbs = listOf(
        // Français
        "ouvre", "ouvrir", "lance", "lancer", "demarre", "demarrer", "active", "activer",
        "desactive", "desactiver", "envoie", "envoyer", "ecris", "ecrire", "appelle", "appeler",
        "telephone", "telephoner", "montre", "montrer", "joue", "jouer", "mets", "mettre",
        "prends", "prendre", "rappelle", "rappeler", "programme", "programmer", "recherche",
        "rechercher", "traduis", "traduire", "passe", "passer", "eteins", "eteindre", "allume",
        "allumer", "coupe", "couper", "augmente", "augmenter", "baisse", "baisser", "cree",
        "creer", "ajoute", "ajouter", "note", "noter", "va", "aller",
        // Anglais
        "open", "launch", "start", "enable", "disable", "turn", "send", "text", "write", "call",
        "play", "pause", "set", "show", "search", "find", "translate", "remind", "create", "add",
        "take", "put", "increase", "decrease", "lower", "raise", "go",
        // Turc
        "ac", "acar", "baslat", "gonder", "yaz", "ara", "cal", "oynat", "goster", "hatirlat",
        "cevir", "kapat", "koy", "ayarla", "ekle", "olustur"
    )

    private val appWords = listOf(
        "whatsapp", "whats app", "telegram", "signal", "messenger", "instagram", "sms",
        "youtube", "spotify", "gmail", "chrome", "maps", "calculatrice", "galerie", "camera",
        "appareil photo", "horloge", "alarme", "parametres", "reglages", "bluetooth", "wifi"
    )

    /** Demandes de conversation à ne pas envoyer au planificateur d'actions. */
    private val conversationalRequests = Regex(
        "^(?:(?:s il te plait|s il vous plait|stp|svp|please)\\s+)?" +
            "(?:" +
            "(?:dis|dites|donne|donnez)\\s+moi\\b|" +
            "fais(?:\\s+moi)?\\b|" +
            "faites(?:\\s+moi)?\\b|" +
            "(?:explique|expliquez|apprends|apprenez)(?:\\s+(?:moi|nous))?\\b|" +
            "(?:montre|montrez)(?:\\s+(?:moi|nous))?\\s+(?:comment|pourquoi|ce que|ou|quand)\\b|" +
            "(?:peux tu|pourrais tu|est ce que tu peux|tu peux)\\s+(?:me\\s+|m\\s+)?(?:dire|donner|faire)\\b|" +
            "(?:peux tu|pourrais tu|est ce que tu peux|tu peux)\\s+(?:me|m)\\s+(?:raconter|expliquer|apprendre|montrer)\\b|" +
            "(?:je veux|je voudrais|j aimerais)(?:\\s+bien)?\\s+savoir\\b|" +
            "tell me\\b|give me\\b|make me\\b|explain\\b|teach me\\b|" +
            "show me\\s+(?:how|why|what|an example|a joke|a summary)\\b|" +
            "bana\\s+(?:.*\\s+)?(?:goster|anlat|acikla|ogret)\\b|" +
            "(?:goster|anlat|acikla|ogret)\\s+bana\\b|" +
            "comment\\b|pourquoi\\b|how\\b|why\\b|nasil\\b|neden\\b|" +
            "nicin\\b|nedir\\b|ne demek\\b|ne ise yarar\\b|ne zaman\\b|nerede\\b|hangisi\\b|" +
            "c est quoi\\b|c est ce que\\b|c est ce qui\\b|c est ce qu\\b|c est qui\\b|" +
            "c est quand\\b|c est ou\\b|qu est ce que\\b|qu est ce qui\\b|qu est ce qu\\b|" +
            "a quoi sert\\b|a quoi ca sert\\b|ca sert a quoi\\b|ca veut dire quoi\\b|" +
            "quel est\\b|quelle est\\b|quels sont\\b|quelles sont\\b|combien\\b|" +
            "qui a\\b|qui est\\b|qui sont\\b|ou est\\b|ou sont\\b|" +
            "what is\\b|what s\\b|what does\\b|what are\\b" +
            ")"
    )

    /** Questions turques, même quand le mot interrogatif n'est pas au début. */
    private val turkishQuestions = Regex(
        "(^|\\s)(?:nasil|neden|nicin|nedir|ne demek|ne ise yarar|ne zaman|nerede|hangisi|kimdir)\\b"
    )

    /** Exceptions utiles : « fais-moi un message », « donne-moi un rappel » restent des actions. */
    private val actionableObjectRequests = Regex(
        "^(?:(?:s il te plait|s il vous plait|stp|svp|please)\\s+)?" +
            "(?:(?:peux tu|pourrais tu|est ce que tu peux|tu peux)\\s+me\\s+)?" +
            "(?:fais|faites|donne|donnez)(?:\\s+moi)?\\s+(?:un\\s+|une\\s+)?" +
            "(?:message|rappel|alarme|note|appel|recherche|traduction)\\b"
    )

    private fun withBoundary(text: String, word: String): Boolean =
        Regex("(^|\\s)" + Regex.escape(word) + "(\\s|$|[,.!?])").containsMatchIn(text)

    private fun isActionableObjectRequest(text: String): Boolean =
        actionableObjectRequests.containsMatchIn(text)

    private fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ı', 'i')
            .replace('ş', 's')
            .replace('ğ', 'g')
            .replace('ç', 'c')
            .replace('ö', 'o')
            .replace('ü', 'u')
            .replace('-', ' ')
            .replace('\'', ' ')
            .replace('’', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Vrai si la phrase peut être une demande d'action (verbe d'action ou nom d'application). */
    fun looksLikeActionRequest(raw: String): Boolean {
        val text = fold(raw)
        if (text.isEmpty() || text.length > 500) return false
        // Une demande de conversation n'est jamais planifiée, sauf un vrai objet d'action
        // comme « fais-moi un message » ou « donne-moi un rappel ».
        if (!isActionableObjectRequest(text) &&
            (conversationalRequests.containsMatchIn(text) || turkishQuestions.containsMatchIn(text))
        ) {
            return false
        }
        if (appWords.any { withBoundary(text, it) }) return true
        if (actionVerbs.any { withBoundary(text, it) }) return true
        return isActionableObjectRequest(text)
    }

    /** Lit « 8h30 », « 08:30 », « 8 heures 30 », « 7h » … */
    fun parseTime(raw: String): Pair<Int, Int>? {
        val t = fold(raw)
            .replace("heures", "h")
            .replace("heure", "h")
        Regex("^(\\d{1,2})\\s*(?:h|:|\\.)\\s*(\\d{0,2})$").find(t)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return null
            val mi = m.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            return if (h in 0..23 && mi in 0..59) h to mi else null
        }
        Regex("^(\\d{1,2})$").find(t)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return null
            return if (h in 0..23) h to 0 else null
        }
        return null
    }

    private fun normalizeAction(raw: String): String {
        val a = raw.trim().lowercase(Locale.ROOT)
            .replace('-', '_').replace(' ', '_').replace("é", "e").replace("è", "e")
        return when (a) {
            "open_app", "open", "app", "ouvre", "ouvrir", "lance", "lancer",
            "launch", "start", "open_application", "ouvre_application", "ac" -> ACTION_OPEN_APP
            "message", "send_message", "envoyer_message", "envoie_message", "text", "sms",
            "whatsapp", "send_whatsapp", "envoyer_whatsapp", "whats_app" -> ACTION_MESSAGE
            "call", "appel", "appeler", "phone_call", "telephone", "ara" -> ACTION_CALL
            "search", "web_search", "recherche", "chercher", "ara_web", "google" -> ACTION_SEARCH
            "open_url", "url", "website", "site", "link", "lien", "ouvre_site", "browser" -> ACTION_OPEN_URL
            "note", "take_note", "prendre_note", "add_note", "ajoute_note" -> ACTION_NOTE
            "reminder", "rappel", "rappelle", "remind", "rappel_moi" -> ACTION_REMINDER
            "alarm", "alarme", "set_alarm", "regler_alarme" -> ACTION_ALARM
            "media", "music", "music_control", "volume", "play", "pause", "next", "previous",
            "volume_up", "volume_down" -> ACTION_MEDIA
            "theme", "theme_change", "dark_mode", "light_mode", "mode_sombre", "mode_clair" -> ACTION_THEME
            "settings", "settings_panel", "panel", "reglages", "parametres", "panneau" -> ACTION_SETTINGS
            "none", "answer", "chat", "text_reply", "question", "conversation", "" -> ""
            else -> ""
        }
    }

    private fun cleanValue(value: String?): String {
        val v = value?.trim().orEmpty()
        return if (v == "null" || v == "undefined") "" else v
    }

    private fun looseField(raw: String, vararg names: String): String {
        for (name in names) {
            val pattern = Regex(
                "(?i)\"?${Regex.escape(name)}\"?\\s*[:=]\\s*(?:\"([^\"]*)\"|'([^']*)'|([^,}\\n]+))"
            )
            val m = pattern.find(raw) ?: continue
            val value = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty().trim()
            if (value.isNotEmpty()) return value
        }
        return ""
    }

    /** Extrait et valide l'action dans la réponse du modèle ; null si aucune action sûre. */
    fun parse(raw: String): AiActionPlan? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val jsonStart = text.indexOf('{')
        val jsonEnd = text.lastIndexOf('}')
        var fields: Map<String, String> = emptyMap()
        if (jsonStart >= 0 && jsonEnd > jsonStart) {
            runCatching { JSONObject(text.substring(jsonStart, jsonEnd + 1)) }.getOrNull()?.let { obj ->
                val map = HashMap<String, String>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k.lowercase(Locale.ROOT)] = cleanValue(obj.optString(k, ""))
                }
                fields = map
            }
        }
        fun field(vararg names: String): String {
            for (name in names) {
                fields[name]?.takeIf { it.isNotBlank() }?.let { return it }
            }
            return looseField(text, *names)
        }
        val actionRaw = field("action", "intent", "type", "commande")
        val action = normalizeAction(actionRaw)
        if (action.isEmpty()) return null
        val plan = AiActionPlan(
            action = action,
            app = field("app", "application", "app_name", "package"),
            target = field("target", "recipient", "contact", "to", "destinataire", "dest"),
            message = field("message", "body", "content", "texte", "msg"),
            text = field("text", "content", "note", "message", "body"),
            query = field("query", "q", "search", "requete", "recherche"),
            url = field("url", "link", "site", "website", "lien"),
            time = field("time", "heure", "at", "when", "hour", "saat"),
            value = field("value", "command", "cmd", "theme", "mode", "panel", "setting")
        )
        return when (action) {
            ACTION_OPEN_APP -> plan.takeIf { it.app.isNotBlank() || it.target.isNotBlank() }
                ?.let { if (it.app.isBlank()) it.copy(app = it.target) else it }
            ACTION_MESSAGE -> plan.takeIf { it.target.isNotBlank() || it.app.isNotBlank() }
                ?.let { if (it.target.isBlank()) null else it }
            ACTION_CALL -> plan.takeIf { it.target.isNotBlank() }
            ACTION_SEARCH -> plan.takeIf { it.query.isNotBlank() }
            ACTION_OPEN_URL -> plan.takeIf { it.url.isNotBlank() }
            ACTION_NOTE -> plan.takeIf { it.text.isNotBlank() }
            ACTION_REMINDER -> plan.takeIf { it.text.isNotBlank() && parseTime(it.time) != null }
            ACTION_ALARM -> plan.takeIf { parseTime(it.time) != null }
            ACTION_MEDIA -> plan.takeIf { it.value.isNotBlank() }
            ACTION_THEME -> plan.takeIf { it.value.isNotBlank() }
            ACTION_SETTINGS -> plan.takeIf { it.value.isNotBlank() }
            else -> null
        }
    }
}

/**
 * Choisit entre modèle local et IA en ligne pour le planificateur d'actions.
 * L'accord en ligne n'est demandé qu'au moment où l'IA en ligne est nécessaire.
 */
internal suspend fun generateActionPlan(
    hasLocalModel: Boolean,
    onlineConsent: OnlineConsentGate,
    preferOnline: Boolean,
    promptOnlineConsent: OnlineConsentPrompt,
    generateLocal: suspend () -> String?,
    generateOnline: suspend () -> String?
): String? {
    suspend fun tryOnline(): String? {
        if (!onlineConsent.requestConsent(prompt = promptOnlineConsent)) return null
        return generateOnline()
    }
    val onlineFirst = preferOnline && onlineConsent.canTry
    return if (onlineFirst) {
        tryOnline() ?: if (hasLocalModel) generateLocal() else null
    } else {
        val local = if (hasLocalModel) generateLocal() else null
        local ?: tryOnline()
    }
}

/**
 * Quand les phrases fixes n'ont rien reconnu, demande au modèle une action simple
 * (ouvrir une application, envoyer un message, appeler…), puis l'exécute avec les
 * mêmes contrôles de permission que les commandes fixes.
 */
object AiActionRouter {

    private const val PLAN_TIMEOUT_MS = 12_000L

    private fun pick(lang: String, fr: String, en: String, tr: String): String = when (lang) {
        "en" -> en
        "tr" -> tr
        else -> fr
    }

    /**
     * Retire le nom d'appel avec la sensibilité réglée par l'utilisateur, comme
     * CommandRouter. Retourne null si le texte restant n'est pas une demande d'action.
     */
    internal fun actionRequestText(
        raw: String,
        aiName: String,
        wakeWord: String,
        appellations: String,
        sensitivity: Float
    ): String? {
        val text = WakeWordMatcher.stripLeadingCallName(
            raw.trim(), aiName, wakeWord, appellations, sensitivity = sensitivity
        )
        return text.takeIf { AiActionPlanner.looksLikeActionRequest(it) }
    }

    suspend fun handle(
        context: Context,
        prefs: UserPreferences,
        raw: String,
        onOnlineConsent: OnlineConsentPrompt = { false }
    ): String? {
        // Même retrait du nom d'appel que dans CommandRouter (« Orhun, ouvre Gallery »),
        // avec la sensibilité du mot d'activation réglée par l'utilisateur.
        val text = actionRequestText(
            raw, prefs.aiName, prefs.wakeWord, prefs.aiAppellations,
            sensitivity = prefs.wakeSensitivity
        ) ?: return null
        val response = planWithAi(context.applicationContext, prefs, text, onOnlineConsent) ?: return null
        val plan = AiActionPlanner.parse(response) ?: return null
        return execute(context.applicationContext, prefs, plan, onOnlineConsent)
    }

    private suspend fun planWithAi(
        context: Context,
        prefs: UserPreferences,
        text: String,
        onOnlineConsent: OnlineConsentPrompt
    ): String? {
        val history = listOf(ChatTurn("user", text))
        val hasLocal = runCatching { LlmEngine.installedModel(context) }.getOrNull() != null
        val onlineEnabled = runCatching { OnlineLlm.isEnabled(context) }.getOrDefault(false)
        val hasAccount = runCatching { OnlineLlm.configuredServices(context).isNotEmpty() }.getOrDefault(false)
        val childRestricted = runCatching { ProfileStore.isChildRestricted(prefs) }.getOrDefault(false)
        val onlineConsent = OnlineConsentGate(
            onlineEnabled = onlineEnabled,
            hasAccount = hasAccount,
            incognito = prefs.incognito,
            mode = prefs.internetMode,
            consent = prefs.internetConsent,
            childRestricted = childRestricted
        )
        val preferOnline = onlineConsent.canTry && runCatching { OnlineLlm.isOnlineFirst(context) }.getOrDefault(false)
        val consentPrompt: OnlineConsentPrompt = { askMode ->
            val accepted = onOnlineConsent(askMode)
            if (accepted && !prefs.internetConsent) prefs.internetConsent = true
            accepted
        }

        suspend fun fromOnline(): String? {
            if (!onlineConsent.canUse) return null
            return runCatching {
                withTimeoutOrNull(PLAN_TIMEOUT_MS + 3_000L) {
                    val service = OnlineLlm.chooseServiceId(context, OnlineLlm.AUTO_ID, text)
                        ?: return@withTimeoutOrNull null
                    OnlineLlm.generate(
                        context = context,
                        prefs = prefs,
                        systemPrompt = AiActionPlanner.SYSTEM_PROMPT,
                        history = history,
                        serviceId = service,
                        maxTokens = 180,
                        temperature = 0f,
                        readTimeoutMs = PLAN_TIMEOUT_MS.toInt(),
                        askApproved = onlineConsent.askApproved
                    ).text.takeIf { it.isNotBlank() }
                }
            }.getOrNull()
        }

        suspend fun fromLocal(): String? {
            if (!hasLocal) return null
            val generationId = LlmEngine.newGenerationId()
            var finished = false
            return try {
                val result = withTimeoutOrNull(PLAN_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) {
                        LlmEngine.generate(
                            context = context,
                            history = history,
                            maxTokens = 180,
                            temperature = 0f,
                            generationId = generationId,
                            systemOverride = AiActionPlanner.SYSTEM_PROMPT
                        )
                    }
                }
                finished = true
                result?.text?.takeIf { it.isNotBlank() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } finally {
                if (!finished) LlmEngine.cancelGeneration(generationId)
            }
        }

        return generateActionPlan(
            hasLocalModel = hasLocal,
            onlineConsent = onlineConsent,
            preferOnline = preferOnline,
            promptOnlineConsent = consentPrompt,
            generateLocal = { fromLocal() },
            generateOnline = { fromOnline() }
        )
    }

    private fun messageApp(planApp: String, fallback: String): String {
        val raw = planApp.trim().lowercase(Locale.ROOT)
        PreferredApps.appFromWord(raw)?.let { return it }
        return PreferredApps.normalizeMessageApp(raw, fallback)
    }

    private fun callAppWord(planApp: String): String? =
        when (planApp.trim().lowercase(Locale.ROOT)) {
            "whatsapp", "whats", "wp" -> "whatsapp"
            "telegram", "telegramme", "tg" -> "telegram"
            "signal" -> "signal"
            else -> null
        }

    private fun timePhrase(raw: String): String? {
        val t = AiActionPlanner.parseTime(raw) ?: return null
        return "${t.first}h${String.format(Locale.US, "%02d", t.second)}"
    }

    private fun mediaPhrase(raw: String): String? =
        when (raw.trim().lowercase(Locale.ROOT).replace('-', '_').replace(' ', '_')) {
            "play", "joue", "jouer", "lecture", "lire", "resume", "reprends" -> "joue"
            "pause", "mets_en_pause", "arreter", "stop" -> "pause"
            "next", "suivant", "next_track", "suivante" -> "suivant"
            "previous", "precedent", "precedente", "prev" -> "précédent"
            "volume_up", "up", "plus_fort", "monte", "augmente" -> "monte le son"
            "volume_down", "down", "moins_fort", "baisse", "diminue" -> "baisse le son"
            else -> null
        }

    private fun themePhrase(raw: String): String? =
        when (raw.trim().lowercase(Locale.ROOT)) {
            "dark", "sombre", "noir", "nuit", "koyu" -> "passe en thème sombre"
            "light", "clair", "jour", "acik" -> "passe en thème clair"
            "system", "systeme", "sistem", "auto" -> "passe en thème système"
            else -> null
        }

    private suspend fun execute(
        context: Context,
        prefs: UserPreferences,
        plan: AiActionPlan,
        onOnlineConsent: OnlineConsentPrompt = { false }
    ): String? {
        val lang = prefs.uiLanguage
        return when (plan.action) {
            AiActionPlanner.ACTION_OPEN_APP -> {
                val query = plan.app.ifBlank { plan.target }
                if (query.isBlank()) null else CommandRouter.openAppByName(context, prefs, query)
            }
            AiActionPlanner.ACTION_MESSAGE -> {
                if (plan.target.isBlank()) return null
                val appId = messageApp(plan.app, PreferredApps.messageApp(prefs))
                CommandRouter.runMessageRequest(
                    context, prefs,
                    MessageRequest(app = appId, target = plan.target, message = plan.message.trim())
                )
            }
            AiActionPlanner.ACTION_CALL -> {
                if (plan.target.isBlank()) return null
                val via = callAppWord(plan.app)
                val phrase = "appelle ${plan.target}" + if (via != null) " via $via" else ""
                CommandRouter.handle(context, prefs, phrase)
            }
            AiActionPlanner.ACTION_SEARCH -> {
                if (plan.query.isBlank()) return null
                CommandRouter.handle(context, prefs, "recherche ${plan.query} sur google")
            }
            AiActionPlanner.ACTION_NOTE -> {
                if (plan.text.isBlank()) return null
                CommandRouter.handle(context, prefs, "note : ${plan.text}", onOnlineConsent)
            }
            AiActionPlanner.ACTION_REMINDER -> {
                val time = timePhrase(plan.time) ?: return null
                if (plan.text.isBlank()) return null
                CommandRouter.handle(context, prefs, "rappelle-moi de ${plan.text} à $time")
            }
            AiActionPlanner.ACTION_ALARM -> {
                val time = timePhrase(plan.time) ?: return null
                CommandRouter.handle(context, prefs, "alarme $time")
            }
            AiActionPlanner.ACTION_MEDIA -> {
                val phrase = mediaPhrase(plan.value) ?: return null
                CommandRouter.handle(context, prefs, phrase)
            }
            AiActionPlanner.ACTION_THEME -> {
                val phrase = themePhrase(plan.value) ?: return null
                CommandRouter.handle(context, prefs, phrase)
            }
            AiActionPlanner.ACTION_OPEN_URL -> {
                if (plan.url.isBlank()) return null
                if (!IncognitoManager.allowsAppControl(prefs)) return null
                val opened = SystemActions.openUrl(context, plan.url)
                if (opened) pick(lang, "Site ouvert.", "Website opened.", "Web sitesi açıldı.")
                else pick(lang, "Impossible d’ouvrir le site.", "Cannot open the website.", "Web sitesi açılamadı.")
            }
            AiActionPlanner.ACTION_SETTINGS -> {
                val actionType = when (plan.value.trim().lowercase(Locale.ROOT)) {
                    "wifi", "wi-fi" -> ScenarioEngine.ACT_WIFI_PANEL
                    "bluetooth" -> ScenarioEngine.ACT_BLUETOOTH_PANEL
                    "airplane", "avion", "mode_avion", "ucak" -> ScenarioEngine.ACT_AIRPLANE_PANEL
                    else -> return null
                }
                val opened = ScenarioExecutor.execute(context, actionType, "", prefs)
                if (opened) pick(lang, "Réglages ouverts.", "Settings opened.", "Ayarlar açıldı.")
                else pick(lang, "Impossible d’ouvrir les réglages.", "Cannot open settings.", "Ayarlar açılamadı.")
            }
            else -> null
        }
    }
}
