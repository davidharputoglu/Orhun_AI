package com.harputoglu.orhun.ai

import android.content.Context
import android.content.SharedPreferences
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.net.Http
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.AppLog
import com.harputoglu.orhun.util.InternetDecision
import com.harputoglu.orhun.util.InternetGate
import com.harputoglu.orhun.util.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Repli IA en ligne optionnel (API compatible OpenAI chat/completions).
 * Désactivé par défaut. La clé API reste dans les préférences privées de l'appareil,
 * n'est jamais journalisée et n'est envoyée qu'au serveur configuré par l'utilisateur.
 * Jamais utilisé en mode incognito, en profil Enfant, hors ligne ou sans consentement.
 */
data class OnlineLlmConfig(
    val endpoint: String = "",
    val model: String = "",
    val apiKey: String = "",
    val fallbackEnabled: Boolean = false
)

data class OnlineSettings(
    val enabled: Boolean,
    val endpoint: String,
    val model: String,
    val apiKey: String,
    val fallbackEnabled: Boolean
)

object OnlineLlm {
    private const val PREFS = "orhun_online_llm"
    private const val KEY_ENDPOINT = "endpoint"
    private const val KEY_MODEL = "model"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_FALLBACK = "fallback_enabled"
    private const val TAG = "OnlineLlm"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): OnlineLlmConfig {
        val p = prefs(context)
        return OnlineLlmConfig(
            endpoint = p.getString(KEY_ENDPOINT, "") ?: "",
            model = p.getString(KEY_MODEL, "") ?: "",
            apiKey = p.getString(KEY_API_KEY, "") ?: "",
            fallbackEnabled = p.getBoolean(KEY_FALLBACK, false)
        )
    }

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_FALLBACK, false)

    fun save(context: Context, config: OnlineLlmConfig) {
        prefs(context).edit()
            .putString(KEY_ENDPOINT, config.endpoint.trim())
            .putString(KEY_MODEL, config.model.trim())
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putBoolean(KEY_FALLBACK, config.fallbackEnabled)
            .apply()
    }

    fun clearKey(context: Context) {
        prefs(context).edit().remove(KEY_API_KEY).apply()
    }

    /** URL complète chat/completions à partir de l'URL de base saisie. */
    fun endpointUrl(base: String): String {
        val clean = base.trim().trimEnd('/')
        if (clean.isEmpty()) return ""
        return if (clean.endsWith("/chat/completions", ignoreCase = true)) clean else "$clean/chat/completions"
    }

    fun isConfigured(config: OnlineLlmConfig): Boolean =
        endpointUrl(config.endpoint).isNotEmpty() && config.model.isNotBlank()

    /** Vrai si le repli en ligne est activé, configuré et autorisé pour ce profil. */
    fun isFallbackAllowed(context: Context, prefs: UserPreferences): Boolean {
        val config = load(context)
        if (!config.fallbackEnabled || !isConfigured(config)) return false
        return canUseInternet(context, prefs)
    }

    fun canUseInternet(context: Context, prefs: UserPreferences): Boolean {
        val child = ProfileStore.isChildRestricted(prefs)
        if (child) return false
        return InternetGate.check(prefs.incognito, prefs.internetMode, prefs.internetConsent, false) == InternetDecision.ALLOWED
    }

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
            .put("max_tokens", maxTokens.coerceIn(32, 4096))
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
     * Envoie la conversation au serveur configuré. Retourne un GenerateResult avec
     * errorCode -30 (non autorisé), -31 (réponse vide/erreur réseau).
     */
    suspend fun generate(
        context: Context,
        prefs: UserPreferences,
        systemPrompt: String,
        history: List<ChatTurn>,
        maxTokens: Int = prefs.aiMaxTokens,
        temperature: Float = prefs.aiTemperature,
        onToken: (String) -> Unit = {}
    ): GenerateResult = withContext(Dispatchers.IO) {
        val config = load(context)
        if (!config.fallbackEnabled || !isConfigured(config) || !canUseInternet(context, prefs)) {
            return@withContext GenerateResult("", errorCode = -30)
        }
        if (Http.quotaExceeded()) return@withContext GenerateResult("", errorCode = -31)
        var conn: HttpURLConnection? = null
        try {
            val url = endpointUrl(config.endpoint)
            val body = buildRequestBody(config.model, systemPrompt, history, maxTokens, temperature)
            val bytes = body.toByteArray(Charsets.UTF_8)
            val c = URL(url).openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "POST"
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            c.doOutput = true
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Orhun/0.1 (Android)")
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (config.apiKey.isNotBlank()) c.setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
            c.outputStream.use { it.write(bytes) }
            val code = c.responseCode
            if (code !in 200..299) {
                runCatching { c.errorStream?.close() }
                AppLog.log(TAG, "réponse HTTP $code")
                return@withContext GenerateResult("", errorCode = -31)
            }
            val charset = runCatching {
                c.contentType?.substringAfter("charset=", "")?.substringBefore(';')?.trim()?.trim('"')
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "UTF-8"
            val text = c.inputStream.use { input ->
                BufferedReader(InputStreamReader(input, charset)).use { it.readText() }
            }
            val answer = parseResponse(text)
            if (answer.isNullOrBlank()) return@withContext GenerateResult("", errorCode = -31)
            // Compteur de données internet et journal (notification internet incluse).
            runCatching {
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val used = if (prefs.internetDataDate == today) prefs.internetDataUsedBytes else 0L
                prefs.internetDataDate = today
                prefs.internetDataUsedBytes = used + bytes.size + text.toByteArray(Charsets.UTF_8).size
            }
            runCatching { ActionLogger.log(context, prefs, ActionLogger.TYPE_INTERNET, "IA en ligne (${config.model})") }
            runCatching { onToken(answer) }
            GenerateResult(answer)
        } catch (e: Exception) {
            AppLog.log(TAG, "échec: ${e.javaClass.simpleName}")
            GenerateResult("", errorCode = -31)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
