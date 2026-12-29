package com.harputoglu.orhun.ai

import android.content.Context
import android.content.SharedPreferences
import com.harputoglu.orhun.data.local.prefs.SecretPrefs
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.net.Http
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.AppLog
import com.harputoglu.orhun.util.InternetDecision
import com.harputoglu.orhun.util.InternetGate
import com.harputoglu.orhun.util.ProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Repli IA en ligne optionnel (API compatible OpenAI chat/completions).
 * Plusieurs services peuvent être enregistrés (Qwen, DeepSeek, Gemini, Claude, Pollinations…).
 * Désactivé par défaut. Les clés API restent dans un fichier de préférences exclu de la
 * sauvegarde Android, ne sont jamais journalisées et ne sont envoyées qu'au serveur du service choisi.
 * Jamais utilisé en mode incognito, en profil Enfant, hors ligne ou sans consentement.
 */
data class OnlineLlmConfig(
    val endpoint: String = "",
    val model: String = "",
    val apiKey: String = "",
    val fallbackEnabled: Boolean = false,
    val serviceId: String = ""
)

data class OnlinePreset(
    val id: String,
    val label: String,
    val endpoint: String,
    val model: String,
    val requiresKey: Boolean = true,
    /** Vrai si le fournisseur accepte « Se connecter avec Google ou GitHub » (OAuth). */
    val oauth: Boolean = false
)

data class OnlineService(
    val id: String,
    val label: String,
    val endpoint: String = "",
    val model: String = "",
    val apiKey: String = "",
    /** Fournisseur (identifiant de preset). Vide pour les anciens services : l'id sert alors de fournisseur. */
    val provider: String = "",
    /** Nom du compte choisi par l'utilisateur (ex. « Perso », « Travail »). */
    val name: String = ""
)

data class OnlineSettings(
    val enabled: Boolean,
    val endpoint: String,
    val model: String,
    val apiKey: String,
    val fallbackEnabled: Boolean
)

enum class OnlineTask { CODE, DOCUMENT, GENERAL }

/** Échec d'une requête de compte en ligne, avec la cause précise ([GenerateResult] ERROR_*). */
class OnlineRequestException(val errorCode: Int) : Exception()

object OnlineLlm {
    /** Choix spécial : Orhun choisit le service selon la demande. */
    const val AUTO_ID = "auto"
    private const val PREFS = "orhun_online_llm"
    private const val KEY_ENDPOINT = "endpoint"
    private const val KEY_MODEL = "model"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_FALLBACK = "fallback_enabled"
    private const val KEY_SERVICES = "services_json"
    private const val KEY_SELECTED = "selected_service"
    private const val KEY_ALLOW_LOCAL_HTTP = "allow_local_http"
    private const val KEY_ONLINE_FIRST = "online_first"
    private const val TAG = "OnlineLlm"

    /** Services proposés simplement. Tous utilisent le format chat/completions compatible OpenAI. */
    val PRESETS: List<OnlinePreset> = listOf(
        OnlinePreset(
            id = "qwen",
            label = "Qwen",
            endpoint = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
            model = "qwen-plus"
        ),
        OnlinePreset(
            id = "qwen_coder",
            label = "Qwen Coder",
            endpoint = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
            model = "qwen3-coder-plus"
        ),
        OnlinePreset(
            id = "deepseek",
            label = "DeepSeek",
            endpoint = "https://api.deepseek.com",
            model = "deepseek-flash"
        ),
        OnlinePreset(
            id = "gemini",
            label = "Gemini",
            endpoint = "https://generativelanguage.googleapis.com/v1beta/openai/",
            model = "gemini-3.5-flash-lite"
        ),
        OnlinePreset(
            id = "anthropic",
            label = "Claude (Anthropic)",
            endpoint = "https://api.anthropic.com/v1",
            model = "claude-sonnet-5-6"
        ),
        OnlinePreset(
            id = "openai",
            label = "OpenAI",
            endpoint = "https://api.openai.com/v1",
            model = "gpt-5.4-mini"
        ),
        OnlinePreset(
            id = "xai",
            label = "Grok (xAI)",
            endpoint = "https://api.x.ai/v1",
            model = "grok-4.7"
        ),
        OnlinePreset(
            id = "openrouter",
            label = "OpenRouter",
            endpoint = "https://openrouter.ai/api/v1",
            model = "openai/gpt-4o-mini",
            oauth = true
        ),
        OnlinePreset(
            id = "groq",
            label = "Groq",
            endpoint = "https://api.groq.com/openai/v1",
            model = "openai/gpt-oss-20b"
        ),
        OnlinePreset(
            id = "mistral",
            label = "Mistral",
            endpoint = "https://api.mistral.ai/v1",
            model = "mistral-small-latest"
        ),
        OnlinePreset(
            id = "together",
            label = "Together AI",
            endpoint = "https://api.together.ai/v1",
            model = "MiniMaxAI/MiniMax-M3.1-Flash"
        ),
        OnlinePreset(
            id = "fireworks",
            label = "Fireworks AI",
            endpoint = "https://api.fireworks.ai/inference/v1",
            model = "accounts/fireworks/models/glm-5p3-flash"
        ),
        OnlinePreset(
            id = "perplexity",
            label = "Perplexity",
            endpoint = "https://api.perplexity.ai/orchestrator/v1",
            model = "perplexity/auto"
        ),
        OnlinePreset(
            id = "cerebras",
            label = "Cerebras",
            endpoint = "https://api.cerebras.ai/v1",
            model = "qwen-3.8-27b"
        ),
        OnlinePreset(
            id = "sambanova",
            label = "SambaNova",
            endpoint = "https://api.sambanova.ai/v1",
            model = "MiniMax-M3.1-Flash"
        ),
        OnlinePreset(
            id = "nvidia",
            label = "NVIDIA NIM",
            endpoint = "https://integrate.api.nvidia.com/v1",
            model = "nvidia/nemotron-3.5-lightning-30b-a3b"
        ),
        OnlinePreset(
            id = "huggingface",
            label = "Hugging Face",
            endpoint = "https://router.huggingface.co/v1",
            model = "deepseek-ai/DeepSeek-V4.1-Flash"
        ),
        OnlinePreset(
            id = "cohere",
            label = "Cohere",
            endpoint = "https://api.cohere.ai/compatibility/v1",
            model = "command-a-plus-05-2026"
        ),
        OnlinePreset(
            id = "moonshot",
            label = "Kimi (Moonshot)",
            endpoint = "https://api.moonshot.ai/v1",
            model = "kimi-k3.1-pro"
        ),
        OnlinePreset(
            id = "zhipu",
            label = "GLM (Zhipu)",
            endpoint = "https://open.bigmodel.cn/api/paas/v4",
            model = "glm-5.4"
        ),
        OnlinePreset(
            id = "siliconflow",
            label = "SiliconFlow",
            endpoint = "https://api.siliconflow.com/v1",
            model = "deepseek-ai/DeepSeek-V4-Flash"
        ),
        OnlinePreset(
            id = "pollinations",
            label = "Pollinations",
            endpoint = "https://text.pollinations.ai/openai",
            model = "openai-fast",
            requiresKey = false
        ),
        OnlinePreset(
            id = "custom",
            label = "Autre",
            endpoint = "",
            model = "",
            requiresKey = false
        )
    )

    private val presetMap: Map<String, OnlinePreset> = PRESETS.associateBy { it.id }
    private val retiredIds = setOf("github")

    fun preset(id: String): OnlinePreset? = presetMap[id]

    fun defaultService(id: String): OnlineService {
        val p = preset(id) ?: presetMap.getValue("custom")
        return OnlineService(p.id, p.label, p.endpoint, p.model, "")
    }

    /** Fournisseur (preset) d'un service. Les anciens services utilisent leur id comme fournisseur. */
    fun providerOf(service: OnlineService): String =
        service.provider.ifBlank { service.id }

    /** Libellé lisible d'un compte : « Qwen » ou « Qwen — Travail ». */
    fun accountLabel(providerId: String, name: String): String {
        val providerLabel = preset(providerId)?.label
            ?: providerId.ifBlank { presetMap.getValue("custom").label }
        val nickname = name.trim()
        return if (nickname.isBlank() || nickname.equals(providerLabel, ignoreCase = true)) providerLabel
        else "$providerLabel — $nickname"
    }

    /** Nouvel identifiant de compte pour [providerId], sans collision avec [existingIds]. */
    fun newAccountId(providerId: String, existingIds: Collection<String>): String {
        val base = providerId.trim().ifBlank { "custom" }
        if (base !in existingIds) return base
        var n = 2
        while ("$base-$n" in existingIds) n++
        return "$base-$n"
    }

    /**
     * Corrige un service connu enregistré avec l'adresse d'un autre service
     * (ou sans modèle) sans écraser une adresse personnalisée volontaire.
     */
    fun normalizeService(service: OnlineService): OnlineService {
        val provider = providerOf(service)
        val p = preset(provider) ?: return service
        if (p.id == "custom") return service
        val endpoint = service.endpoint.trim()
        val clean = endpoint.trimEnd('/')
        val belongsToOther = PRESETS.any {
            it.id != p.id && it.endpoint.isNotBlank() &&
                it.endpoint.trimEnd('/').equals(clean, ignoreCase = true)
        }
        val fixedEndpoint = if (endpoint.isEmpty() || belongsToOther) p.endpoint else endpoint
        val model = service.model.trim()
        return service.copy(
            label = accountLabel(p.id, service.name),
            endpoint = fixedEndpoint,
            model = if (belongsToOther || model.isEmpty()) p.model else model
        )
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Déplace les anciens secrets des préférences normales vers le fichier exclu de la sauvegarde
     * et chiffre les valeurs en clair déjà présentes dans ce fichier.
     */
    internal fun migrateSecrets(context: Context) {
        val normal = prefs(context)
        val secret = SecretPrefs.online(context)
        SecretPrefs.migrateEncryption(secret)

        val oldServices = normal.getString(KEY_SERVICES, null)
        if (oldServices != null) {
            val existing = secret.getString(KEY_SERVICES, null)
            if (existing.isNullOrEmpty()) {
                if (oldServices.isBlank() || SecretPrefs.write(secret, KEY_SERVICES, oldServices)) {
                    normal.edit().remove(KEY_SERVICES).apply()
                }
            } else {
                normal.edit().remove(KEY_SERVICES).apply()
            }
        }
        if (normal.contains(KEY_API_KEY)) {
            val oldKey = normal.getString(KEY_API_KEY, "") ?: ""
            val existing = SecretPrefs.read(secret, KEY_API_KEY)
            if (oldKey.isNotBlank() && existing.isBlank()) {
                if (SecretPrefs.write(secret, KEY_API_KEY, oldKey)) {
                    normal.edit().remove(KEY_API_KEY).apply()
                }
            } else {
                normal.edit().remove(KEY_API_KEY).apply()
            }
        }
    }

    // ---------- Fonctions pures (JSON et configuration) ----------

    fun encodeServices(services: List<OnlineService>): String {
        val arr = JSONArray()
        services.filter { providerOf(it) !in retiredIds }.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("label", s.label)
                    .put("endpoint", s.endpoint)
                    .put("model", s.model)
                    .put("apiKey", s.apiKey)
                    .put("provider", s.provider)
                    .put("name", s.name)
            )
        }
        return arr.toString()
    }

    fun decodeServices(json: String): List<OnlineService> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val provider = o.optString("provider")
            if (id in retiredIds || provider in retiredIds) return@mapNotNull null
            OnlineService(
                id = id,
                label = o.optString("label").ifBlank { preset(provider.ifBlank { id })?.label ?: id },
                endpoint = o.optString("endpoint"),
                model = o.optString("model"),
                apiKey = o.optString("apiKey"),
                provider = provider,
                name = o.optString("name")
            )
        }
    }.getOrDefault(emptyList())

    /** URL complète chat/completions à partir de l'URL de base saisie. */
    fun endpointUrl(base: String): String {
        val clean = base.trim().trimEnd('/')
        if (clean.isEmpty()) return ""
        return if (clean.endsWith("/chat/completions", ignoreCase = true)) clean else "$clean/chat/completions"
    }

    /** URL de la liste des modèles (GET /models) pour une API compatible OpenAI. */
    fun modelsUrl(base: String): String {
        val chat = endpointUrl(base)
        if (chat.isEmpty()) return ""
        return chat.removeSuffix("/chat/completions").trimEnd('/') + "/models"
    }

    /** Extrait les identifiants de modèles d'une réponse JSON (data[].id, models[].id/name ou tableau). */
    fun parseModelIds(body: String): List<String> {
        val ids = LinkedHashSet<String>()
        fun add(value: String?) {
            val id = value?.trim().orEmpty()
            if (id.isNotEmpty()) ids.add(id)
        }
        fun addArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                when (val item = arr.opt(i)) {
                    is JSONObject -> add(item.optString("id").ifBlank { item.optString("name") })
                    is String -> add(item)
                }
            }
        }
        val root = runCatching { JSONObject(body) }.getOrNull()
        if (root != null) {
            addArray(root.optJSONArray("data"))
            addArray(root.optJSONArray("models"))
        } else {
            runCatching { addArray(JSONArray(body)) }
        }
        return ids.sorted()
    }

    /** Traduit une erreur de requête en cause lisible (fonction pure, testable). */
    fun failureCode(error: Throwable?): Int = when (error) {
        is OnlineRequestException -> error.errorCode
        is MalformedURLException -> GenerateResult.ERROR_ONLINE_CONFIG
        is SocketTimeoutException -> GenerateResult.ERROR_TIMEOUT
        is OutOfMemoryError -> GenerateResult.ERROR_MEMORY
        is IOException -> GenerateResult.ERROR_ONLINE_NETWORK
        else -> GenerateResult.ERROR_ONLINE
    }

    private fun <T> ioRequest(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: OutOfMemoryError) {
        AppLog.log(TAG, "mémoire insuffisante pour une requête de compte en ligne")
        Result.failure(e)
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Requête GET /models : valide le compte et renvoie le corps de la réponse. */
    private fun fetchModelsBody(context: Context, service: OnlineService): String {
        if (service.apiKey.isBlank() && preset(providerOf(service))?.requiresKey == true) {
            throw OnlineRequestException(GenerateResult.ERROR_ONLINE_KEY)
        }
        if (!isUrlAllowed(service.endpoint, isLocalHttpAllowed(context))) {
            throw OnlineRequestException(GenerateResult.ERROR_ONLINE_CONFIG)
        }
        if (Http.quotaExceeded()) throw OnlineRequestException(GenerateResult.ERROR_ONLINE_QUOTA)
        val url = modelsUrl(service.endpoint)
        if (url.isEmpty()) throw OnlineRequestException(GenerateResult.ERROR_ONLINE_CONFIG)
        var conn: HttpURLConnection? = null
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "GET"
            c.connectTimeout = 15_000
            c.readTimeout = 25_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Orhun/0.2.8 (Android)")
            c.setRequestProperty("Accept", "application/json")
            if (service.apiKey.isNotBlank()) c.setRequestProperty("Authorization", "Bearer ${service.apiKey.trim()}")
            val code = c.responseCode
            if (code !in 200..299) {
                val detail = runCatching {
                    c.errorStream?.use { input ->
                        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
                    }
                }.getOrNull().orEmpty().take(4000)
                AppLog.log(TAG, "liste des modèles: réponse HTTP $code")
                throw OnlineRequestException(httpErrorCode(code, detail))
            }
            return c.inputStream.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
            }
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /** Récupère la liste des modèles proposés par le service avec sa clé API (GET /models). */
    suspend fun listModels(context: Context, service: OnlineService): Result<List<String>> = withContext(Dispatchers.IO) {
        ioRequest {
            val text = fetchModelsBody(context, service)
            val models = parseModelIds(text)
            if (models.isEmpty()) throw OnlineRequestException(GenerateResult.ERROR_ONLINE_EMPTY)
            models.take(300)
        }
    }

    /** Teste la clé API et l’adresse du compte (GET /models). Réussit si le service répond 2xx. */
    suspend fun testKey(context: Context, service: OnlineService): Result<Unit> = withContext(Dispatchers.IO) {
        ioRequest {
            fetchModelsBody(context, service)
            Unit
        }
    }

    fun isConfigured(config: OnlineLlmConfig): Boolean =
        endpointUrl(config.endpoint).isNotEmpty() && config.model.isNotBlank()

    fun isLocalHttpAllowed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ALLOW_LOCAL_HTTP, false)

    fun setAllowLocalHttp(context: Context, allowed: Boolean) {
        prefs(context).edit().putBoolean(KEY_ALLOW_LOCAL_HTTP, allowed).apply()
    }

    /**
     * Vrai si l'URL est en http:// vers une adresse locale ou Tailscale :
     * localhost, .local/.lan/.home.arpa, réseau privé IPv4, 100.64/10 (Tailscale),
     * .ts.net, IPv6 local. Refuse les adresses publiques.
     */
    fun isLocalHttpUrl(url: String): Boolean {
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("http", ignoreCase = true)) return false
        val host = (uri.host ?: return false).lowercase(Locale.ROOT).trimEnd('.')
        if (host == "localhost" || host == "host.docker.internal") return true
        if (host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa") || host.endsWith(".ts.net")) return true
        val parts = host.split(".")
        if (parts.size == 4) {
            val nums = parts.map { it.toIntOrNull() }
            if (nums.all { it != null && it in 0..255 }) {
                val a = nums[0]!!
                val b = nums[1]!!
                return when {
                    a == 10 || a == 127 -> true
                    a == 192 && b == 168 -> true
                    a == 172 && b in 16..31 -> true
                    a == 169 && b == 254 -> true
                    a == 100 && b in 64..127 -> true
                    else -> false
                }
            }
            return false
        }
        val v6 = host.removePrefix("[").removeSuffix("]")
        if (v6 == "::1") return true
        return v6.startsWith("fc") || v6.startsWith("fd") || v6.startsWith("fe80")
    }

    /** Vrai si l'URL de base est autorisée : HTTPS toujours, HTTP local seulement si l'option est active. */
    fun isUrlAllowed(baseUrl: String, allowLocalHttp: Boolean): Boolean {
        val clean = baseUrl.trim()
        if (clean.isEmpty()) return true
        val uri = runCatching { java.net.URI(clean) }.getOrNull() ?: return false
        return when (uri.scheme?.lowercase(Locale.ROOT)) {
            "https" -> true
            "http" -> allowLocalHttp && isLocalHttpUrl(clean)
            else -> false
        }
    }

    private fun isServiceUsable(service: OnlineService): Boolean {
        if (endpointUrl(service.endpoint).isEmpty() || service.model.isBlank()) return false
        val p = preset(providerOf(service))
        return if (p?.requiresKey == true) service.apiKey.isNotBlank() else true
    }

    // ---------- Choix automatique selon la demande ----------

    private fun normalizeTask(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ı', 'i')

    private val codeWords = setOf(
        "code", "coder", "coding", "programme", "programmer", "programming", "bug", "erreur",
        "error", "exception", "function", "fonction", "classe", "class", "kotlin", "python",
        "java", "javascript", "typescript", "sql", "html", "css", "bash", "script", "git",
        "github", "gitlab", "commit", "merge", "issue", "api", "compile", "compiler",
        "refactor", "regex", "algorithme", "algorithm", "debug", "debugger", "corrige",
        "corriger", "fix", "patch", "variable", "boucle", "loop", "tableau", "array", "json",
        "xml", "docker", "linux", "terminal", "kod", "programlama", "hata", "fonksiyon",
        "sinif", "betik", "derle", "depo"
    )

    private val documentWords = setOf(
        "document", "documents", "lettre", "letter", "mail", "email", "courriel", "cv",
        "resume", "summary", "synthese", "rapport", "report", "redige", "rediger", "redaction",
        "dissertation", "essai", "essay", "article", "blog", "texte", "text", "write",
        "writing", "ecris", "ecrire", "draft", "brouillon", "traduction", "traduire",
        "translate", "translation", "these", "thesis", "contrat", "contract", "presentation",
        "discours", "speech", "belge", "mektup", "rapor", "makale", "yaz", "ozet", "tez",
        "sozlesme", "ceviri", "cevir"
    )

    private val githubPattern = Regex(
        "\\b(github|gitlab|pull request|merge request|commit|issue|repo|repository|code source|stack trace)\\b"
    )

    /** Classe la demande : code, document ou question générale (fonction pure). */
    fun classifyTask(text: String): OnlineTask {
        val norm = normalizeTask(text)
        if (norm.isBlank()) return OnlineTask.GENERAL
        val tokens = norm.split(Regex("[^a-z0-9_+#.-]+")).filter { it.isNotBlank() }.toSet()
        if (tokens.any { it in codeWords } || githubPattern.containsMatchIn(norm)) return OnlineTask.CODE
        if (tokens.any { it in documentWords }) return OnlineTask.DOCUMENT
        return OnlineTask.GENERAL
    }

    /**
     * Service automatique selon la demande, parmi les services configurés.
     * Ordre indicatif : Gemini pour les documents, Qwen Coder pour le code,
     * Qwen pour le général, puis DeepSeek en secours.
     */
    fun autoServiceId(services: List<OnlineService>, text: String): String? {
        if (services.isEmpty()) return null
        val task = classifyTask(text)
        val order = when (task) {
            OnlineTask.CODE -> listOf(
                "qwen_coder", "deepseek", "qwen", "anthropic", "openai", "gemini",
                "mistral", "openrouter", "groq", "xai", "together", "fireworks", "perplexity",
                "cerebras", "sambanova", "nvidia", "huggingface", "cohere", "moonshot", "zhipu",
                "siliconflow", "pollinations"
            )
            OnlineTask.DOCUMENT -> listOf(
                "gemini", "anthropic", "openai", "qwen", "deepseek", "mistral",
                "qwen_coder", "openrouter", "groq", "xai", "together", "fireworks", "perplexity",
                "cerebras", "sambanova", "nvidia", "huggingface", "cohere", "moonshot", "zhipu",
                "siliconflow", "pollinations"
            )
            OnlineTask.GENERAL -> listOf(
                "qwen", "deepseek", "gemini", "openai", "anthropic", "mistral",
                "qwen_coder", "openrouter", "groq", "xai", "together", "fireworks", "perplexity",
                "cerebras", "sambanova", "nvidia", "huggingface", "cohere", "moonshot", "zhipu",
                "siliconflow", "pollinations"
            )
        }
        return order.firstNotNullOfOrNull { id -> services.firstOrNull { providerOf(it) == id }?.id }
            ?: services.firstOrNull()?.id
    }

    /**
     * Retourne l'identifiant du service à utiliser pour ce message.
     * [requestedId] = [AUTO_ID] ou vide : choix automatique ; sinon choix manuel si configuré.
     */
    fun chooseServiceId(context: Context, requestedId: String?, text: String): String? {
        val services = configuredServices(context)
        if (services.isEmpty()) return null
        if (!requestedId.isNullOrBlank() && requestedId != AUTO_ID) {
            services.firstOrNull { it.id == requestedId }?.let { return it.id }
        }
        // Sans choix manuel dans l'écran courant, le compte choisi dans « Mes comptes »
        // s'applique aussi à la TV, au robot, aux notes et à la rédaction.
        val stored = selectedServiceId(context)
        if (stored != AUTO_ID && stored.isNotBlank()) {
            services.firstOrNull { it.id == stored }?.let { return it.id }
        }
        return autoServiceId(services, text)
    }

    // ---------- Stockage ----------

    /** Tous les services enregistrés (y compris l'ancienne configuration unique). */
    fun loadServices(context: Context): List<OnlineService> {
        migrateSecrets(context)
        val p = prefs(context)
        val secret = SecretPrefs.online(context)
        if (secret.contains(KEY_SERVICES)) {
            return decodeServices(SecretPrefs.read(secret, KEY_SERVICES))
        }
        val endpoint = p.getString(KEY_ENDPOINT, "") ?: ""
        val model = p.getString(KEY_MODEL, "") ?: ""
        val key = SecretPrefs.read(secret, KEY_API_KEY)
        if (endpoint.isBlank() && model.isBlank() && key.isBlank()) return emptyList()
        val clean = endpoint.trim().trimEnd('/')
        val matched = PRESETS.firstOrNull {
            it.endpoint.isNotBlank() && it.endpoint.trimEnd('/').equals(clean, ignoreCase = true)
        }
        val id = matched?.id ?: if (clean.contains("models.github.ai")) "github" else "custom"
        if (id in retiredIds) return emptyList()
        return listOf(OnlineService(id, matched?.label ?: "Autre", endpoint, model, key))
    }

    /** Services prêts à l'emploi : adresse autorisée, modèle et clé si nécessaire. */
    fun configuredServices(context: Context): List<OnlineService> {
        val allowHttp = isLocalHttpAllowed(context)
        return loadServices(context).filter {
            isServiceUsable(it) && isUrlAllowed(it.endpoint, allowHttp)
        }
    }

    /** Enregistre les services (clés comprises, chiffrées). Retourne false si le chiffrement échoue. */
    fun saveServices(context: Context, services: List<OnlineService>, selectedId: String): Boolean {
        val clean = services.filter { providerOf(it) !in retiredIds }.map { s ->
            val provider = providerOf(s)
            val p = preset(provider)
            s.copy(
                id = s.id.ifBlank { provider },
                label = if (p != null) accountLabel(p.id, s.name) else s.label.ifBlank { provider },
                endpoint = s.endpoint.trim(),
                model = s.model.trim(),
                apiKey = s.apiKey.trim(),
                provider = provider,
                name = s.name.trim()
            )
        }
        val saved = SecretPrefs.write(SecretPrefs.online(context), KEY_SERVICES, encodeServices(clean))
        if (!saved) return false
        prefs(context).edit()
            .remove(KEY_SERVICES)
            .remove(KEY_API_KEY)
            .putString(KEY_SELECTED, selectedId)
            .apply()
        return true
    }

    fun selectedServiceId(context: Context): String {
        val p = prefs(context)
        val services = loadServices(context)
        val stored = p.getString(KEY_SELECTED, null)
        if (stored == AUTO_ID) return AUTO_ID
        if (services.isEmpty()) return stored ?: ""
        if (!stored.isNullOrBlank() && services.any { it.id == stored }) return stored
        val legacyEndpoint = (p.getString(KEY_ENDPOINT, "") ?: "").trim().trimEnd('/')
        val matched = services.firstOrNull {
            legacyEndpoint.isNotBlank() && it.endpoint.trim().trimEnd('/').equals(legacyEndpoint, ignoreCase = true)
        }
        return matched?.id ?: AUTO_ID
    }

    fun setSelectedServiceId(context: Context, id: String) {
        prefs(context).edit().putString(KEY_SELECTED, id.trim()).apply()
    }

    fun selectedService(context: Context): OnlineService? {
        val services = loadServices(context)
        if (services.isEmpty()) return null
        val id = selectedServiceId(context)
        if (id == AUTO_ID) {
            val chosen = autoServiceId(services, "")
            return services.firstOrNull { it.id == chosen } ?: services.firstOrNull()
        }
        return services.firstOrNull { it.id == id } ?: services.firstOrNull()
    }

    fun findService(context: Context, serviceId: String?): OnlineService? {
        val services = loadServices(context)
        if (services.isEmpty()) return null
        if (!serviceId.isNullOrBlank() && serviceId != AUTO_ID) {
            services.firstOrNull { it.id == serviceId }?.let { return it }
        }
        val id = selectedServiceId(context)
        if (id == AUTO_ID) return selectedService(context)
        return services.firstOrNull { it.id == id } ?: services.firstOrNull()
    }

    // ---------- Ancienne API (compatibilité) ----------

    fun load(context: Context): OnlineLlmConfig {
        migrateSecrets(context)
        val p = prefs(context)
        val fallback = p.getBoolean(KEY_FALLBACK, false)
        val service = selectedService(context)
        if (service != null) {
            return OnlineLlmConfig(service.endpoint, service.model, service.apiKey, fallback, service.id)
        }
        return OnlineLlmConfig(
            endpoint = p.getString(KEY_ENDPOINT, "") ?: "",
            model = p.getString(KEY_MODEL, "") ?: "",
            apiKey = SecretPrefs.read(SecretPrefs.online(context), KEY_API_KEY),
            fallbackEnabled = fallback
        )
    }

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_FALLBACK, false)

    fun setFallbackEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FALLBACK, enabled).apply()
    }

    /** Vrai si l'utilisateur préfère essayer l'IA en ligne avant le modèle local. */
    fun isOnlineFirst(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONLINE_FIRST, false)

    fun setOnlineFirst(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONLINE_FIRST, enabled).apply()
    }

    /**
     * Vrai si l'IA en ligne doit être essayée avant le modèle local.
     * [onlineFirst] : préférence de l'utilisateur. [slowLocal] : modèle local trop lent
     * sur cet appareil (passage direct en ligne, même sans la préférence).
     */
    fun shouldTryOnlineFirst(onlineAllowed: Boolean, onlineFirst: Boolean, slowLocal: Boolean): Boolean =
        onlineAllowed && (onlineFirst || slowLocal)

    fun save(context: Context, config: OnlineLlmConfig) {
        val loaded = loadServices(context)
        val requested = config.serviceId.trim()
        val existingAccount = loaded.firstOrNull { it.id == requested }
        val provider = existingAccount?.let { providerOf(it) }
            ?: requested.takeIf { preset(it) != null }
            ?: config.endpoint.trim().trimEnd('/').let { clean ->
                PRESETS.firstOrNull {
                    it.id != "custom" && it.endpoint.isNotBlank() &&
                        it.endpoint.trimEnd('/').equals(clean, ignoreCase = true)
                }?.id
            }
            ?: "custom"
        val accountId = existingAccount?.id ?: provider
        val accountName = existingAccount?.name.orEmpty()
        val service = OnlineService(
            id = accountId,
            label = accountLabel(provider, accountName),
            endpoint = config.endpoint,
            model = config.model,
            apiKey = config.apiKey,
            provider = provider,
            name = accountName
        )
        val existing = loaded.filter { it.id != accountId } + service
        saveServices(context, existing, accountId)
        prefs(context).edit()
            .putBoolean(KEY_FALLBACK, config.fallbackEnabled)
            .putString(KEY_ENDPOINT, config.endpoint.trim())
            .putString(KEY_MODEL, config.model.trim())
            .remove(KEY_API_KEY)
            .apply()
    }

    fun clearKey(context: Context) {
        migrateSecrets(context)
        val cleared = loadServices(context).map { it.copy(apiKey = "") }
        val secret = SecretPrefs.online(context)
        val saved = SecretPrefs.write(secret, KEY_SERVICES, encodeServices(cleared))
        if (!saved) SecretPrefs.remove(secret, KEY_SERVICES)
        SecretPrefs.remove(secret, KEY_API_KEY)
        prefs(context).edit().remove(KEY_API_KEY).apply()
    }

    /** Vrai si le repli en ligne est activé, configuré et autorisé pour ce profil. */
    fun isFallbackAllowed(
        context: Context,
        prefs: UserPreferences,
        askApproved: Boolean = false
    ): Boolean {
        if (!isEnabled(context)) return false
        if (configuredServices(context).isEmpty()) return false
        return canUseInternet(context, prefs, askApproved)
    }

    fun canUseInternet(
        context: Context,
        prefs: UserPreferences,
        askApproved: Boolean = false
    ): Boolean {
        val child = ProfileStore.isChildRestricted(prefs)
        if (child) return false
        return InternetGate.check(
            prefs.incognito, prefs.internetMode, prefs.internetConsent, false, askApproved
        ) == InternetDecision.ALLOWED
    }

    /** Limite de tokens de sortie acceptée pour une rédaction longue. */
    const val MAX_OUTPUT_TOKENS = 8192

    /** Construit le corps JSON de la requête chat/completions (fonction pure). */
    fun buildRequestBody(
        model: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        maxTokens: Int,
        temperature: Float
    ): String {
        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt.take(4000)))
        }
        for (turn in PromptBuilder.trimHistory(history)) {
            val role = when (turn.role) {
                "user" -> "user"
                "assistant" -> "assistant"
                "system" -> "system"
                else -> "user"
            }
            messages.put(JSONObject().put("role", role).put("content", turn.content))
        }
        return JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("max_tokens", maxTokens.coerceIn(32, MAX_OUTPUT_TOKENS))
            .put("temperature", temperature.coerceIn(0f, 2f).toDouble())
            .put("stream", false)
            .toString()
    }

    /** Extrait le texte de la réponse JSON (choices[0].message.content). */
    fun parseResponse(body: String): String? = runCatching {
        val root = JSONObject(body)
        val choices = root.optJSONArray("choices") ?: return@runCatching null
        val first = choices.optJSONObject(0) ?: return@runCatching null
        val message = first.optJSONObject("message")
        val content = message?.optString("content", "")?.takeIf { it.isNotBlank() }
            ?: first.optString("text", "").takeIf { it.isNotBlank() }
        content?.trim()
    }.getOrNull()

    /**
     * Délai avant nouvel essai indiqué par un service (en-tête « Retry-After » ou
     * message « Retry after 13s »). Retourne 0 si aucun délai fiable n'est indiqué.
     */
    fun retryAfterMs(body: String, retryAfterHeader: String? = null): Long {
        val headerSec = retryAfterHeader?.trim()?.toLongOrNull()
        val headerMs = headerSec?.takeIf { it > 0 }?.let { it * 1000L }
        val bodySec = Regex("retry after (\\d+)\\s*s", RegexOption.IGNORE_CASE)
            .find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?.let { it * 1000L }
        val jsonSec = runCatching {
            val err = JSONObject(body).optJSONObject("error")
            err?.optLong("retry_after", 0L)?.takeIf { it > 0 }?.let { it * 1000L }
                ?: err?.optLong("retry_after_ms", 0L)?.takeIf { it > 0 }
        }.getOrNull()
        val ms = listOfNotNull(headerMs, bodySec, jsonSec).maxOrNull() ?: return 0L
        return ms.coerceIn(1000L, 120_000L)
    }

    /**
     * Traduit une réponse HTTP en cause d'erreur lisible (fonction pure, testable).
     * 401/403 : clé refusée ; 402/429 ou message de quota : quota ; 400/404/405/409/422 :
     * modèle ou adresse refusé ; 5xx : erreur temporaire du service ; autre : échec générique.
     */
    fun httpErrorCode(code: Int, body: String = ""): Int {
        val detail = body.lowercase(Locale.ROOT)
        val quotaHint = "quota" in detail || "rate limit" in detail || "rate_limit" in detail ||
            "billing" in detail || "insufficient" in detail || "too many requests" in detail
        return when {
            code == 401 -> GenerateResult.ERROR_ONLINE_KEY
            code == 403 -> if (quotaHint) GenerateResult.ERROR_ONLINE_QUOTA else GenerateResult.ERROR_ONLINE_KEY
            code == 402 || code == 429 -> GenerateResult.ERROR_ONLINE_QUOTA
            code == 400 || code == 404 || code == 405 || code == 409 || code == 422 ->
                GenerateResult.ERROR_ONLINE_CONFIG
            code in 500..599 -> GenerateResult.ERROR_ONLINE_SERVER
            else -> GenerateResult.ERROR_ONLINE
        }
    }

    /**
     * Envoie la conversation au service choisi ([serviceId]) ou au service sélectionné.
     * Retourne un GenerateResult avec une cause précise : délai, clé refusée, quota, réseau,
     * configuration, serveur, réponse vide, IA désactivée ou échec générique.
     */
    suspend fun generate(
        context: Context,
        prefs: UserPreferences,
        systemPrompt: String,
        history: List<ChatTurn>,
        serviceId: String? = null,
        maxTokens: Int = prefs.aiMaxTokens,
        temperature: Float = prefs.aiTemperature,
        readTimeoutMs: Int = 60_000,
        askApproved: Boolean = false,
        onToken: (String) -> Unit = {}
    ): GenerateResult = withContext(Dispatchers.IO) {
        if (!isEnabled(context) || !canUseInternet(context, prefs, askApproved)) {
            return@withContext GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_DISABLED)
        }
        val service = findService(context, serviceId)
        if (service == null || !isServiceUsable(service) ||
            !isUrlAllowed(service.endpoint, isLocalHttpAllowed(context))
        ) {
            return@withContext GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_CONFIG)
        }
        if (Http.quotaExceeded()) return@withContext GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_QUOTA)
        var conn: HttpURLConnection? = null
        var cancelHandle: DisposableHandle? = null
        try {
            val url = endpointUrl(service.endpoint)
            val body = buildRequestBody(service.model, systemPrompt, history, maxTokens, temperature)
            val bytes = body.toByteArray(Charsets.UTF_8)
            val c = URL(url).openConnection() as HttpURLConnection
            conn = c
            // Si l'appelant annule la coroutine (bouton Arrêter), couper la connexion
            // pour débloquer la lecture réseau au lieu d'attendre le délai maximal.
            cancelHandle = coroutineContext[Job]?.invokeOnCompletion { runCatching { c.disconnect() } }
            c.requestMethod = "POST"
            c.connectTimeout = 20_000
            c.readTimeout = readTimeoutMs.coerceAtLeast(10_000)
            c.doOutput = true
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Orhun/0.2.8 (Android)")
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (service.apiKey.isNotBlank()) c.setRequestProperty("Authorization", "Bearer ${service.apiKey.trim()}")
            c.outputStream.use { it.write(bytes) }
            val code = c.responseCode
            if (code !in 200..299) {
                val detail = runCatching {
                    c.errorStream?.use { input ->
                        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
                    }
                }.getOrNull().orEmpty()
                AppLog.log(TAG, "réponse HTTP $code")
                return@withContext GenerateResult(
                    "",
                    errorCode = httpErrorCode(code, detail),
                    httpStatus = code,
                    retryAfterMs = retryAfterMs(detail, runCatching { c.getHeaderField("Retry-After") }.getOrNull())
                )
            }
            val charset = runCatching {
                c.contentType?.substringAfter("charset=", "")?.substringBefore(';')?.trim()?.trim('"')
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "UTF-8"
            val text = c.inputStream.use { input ->
                BufferedReader(InputStreamReader(input, charset)).use { it.readText() }
            }
            val answer = parseResponse(text)
            if (answer.isNullOrBlank()) return@withContext GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_EMPTY)
            // Compteur de données internet et journal (notification internet incluse).
            runCatching {
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val used = if (prefs.internetDataDate == today) prefs.internetDataUsedBytes else 0L
                prefs.internetDataDate = today
                prefs.internetDataUsedBytes = used + bytes.size + text.toByteArray(Charsets.UTF_8).size
            }
            runCatching { ActionLogger.log(context, prefs, ActionLogger.TYPE_INTERNET, "IA en ligne (${service.label} · ${service.model})") }
            runCatching { onToken(answer) }
            GenerateResult(answer)
        } catch (e: OutOfMemoryError) {
            AppLog.log(TAG, "mémoire insuffisante pendant la réponse en ligne")
            GenerateResult("", errorCode = GenerateResult.ERROR_MEMORY)
        } catch (e: SocketTimeoutException) {
            AppLog.log(TAG, "délai dépassé")
            GenerateResult("", errorCode = GenerateResult.ERROR_TIMEOUT)
        } catch (e: UnknownHostException) {
            AppLog.log(TAG, "réseau: hôte inconnu")
            GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_NETWORK)
        } catch (e: ConnectException) {
            AppLog.log(TAG, "réseau: connexion refusée")
            GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_NETWORK)
        } catch (e: IOException) {
            AppLog.log(TAG, "réseau: ${e.javaClass.simpleName}")
            GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_NETWORK)
        } catch (e: Exception) {
            AppLog.log(TAG, "échec: ${e.javaClass.simpleName}")
            GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE)
        } finally {
            cancelHandle?.dispose()
            runCatching { conn?.disconnect() }
        }
    }
}
