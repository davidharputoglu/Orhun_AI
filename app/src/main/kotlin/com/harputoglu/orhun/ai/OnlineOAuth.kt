package com.harputoglu.orhun.ai

import android.content.Context
import com.harputoglu.orhun.net.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.coroutines.coroutineContext

/** Réponse reçue sur l'adresse locale après la connexion OpenRouter. */
data class OAuthCallback(
    val code: String = "",
    val state: String = "",
    val error: String = ""
)

/**
 * Connexion « Se connecter avec Google ou GitHub » pour les fournisseurs qui l'acceptent
 * (OpenRouter, via OAuth PKCE sans secret d'application).
 *
 * Le navigateur du téléphone ouvre la page OpenRouter, l'utilisateur se connecte,
 * puis OpenRouter renvoie un code à l'adresse locale de l'application. Le code et le
 * vérificateur PKCE sont échangés contre une vraie clé API, enregistrée comme les autres.
 * Le vérificateur, le code et la clé ne sont jamais journalisés.
 */
object OnlineOAuth {
    const val AUTH_URL = "https://openrouter.ai/auth"
    const val KEYS_URL = "https://openrouter.ai/api/v1/auth/keys"
    const val CALLBACK_PATH = "/callback"
    private const val TIMEOUT_MS = 180_000L
    private const val USER_AGENT = "Orhun/0.2.7 (Android)"

    // ---------- Fonctions pures (PKCE, URL, réponse du navigateur) ----------

    fun randomToken(bytes: Int, random: SecureRandom = SecureRandom()): String {
        val buffer = ByteArray(bytes)
        random.nextBytes(buffer)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer)
    }

    /** Vérificateur PKCE aléatoire (43 caractères base64url, sans remplissage). */
    fun newCodeVerifier(): String = randomToken(32)

    /** Jeton anti-CSRF renvoyé tel quel par OpenRouter sur l'adresse de retour. */
    fun newState(): String = randomToken(16)

    /** Défi PKCE S256 : base64url sans remplissage du SHA-256 du vérificateur. */
    fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    /** Adresse locale écoutée par l'application pour recevoir le code. */
    fun callbackUrl(port: Int): String = "http://127.0.0.1:$port$CALLBACK_PATH"

    /** URL de la page de connexion OpenRouter (Google, GitHub, etc.). */
    fun authUrl(
        callbackUrl: String,
        challenge: String,
        state: String,
        keyLabel: String = "Orhun"
    ): String =
        "$AUTH_URL?callback_url=${encode(callbackUrl)}" +
            "&code_challenge=${encode(challenge)}" +
            "&code_challenge_method=S256" +
            "&state=${encode(state)}" +
            "&key_label=${encode(keyLabel)}"

    /**
     * Lit la première ligne HTTP envoyée au serveur local.
     * Renvoie null si ce n'est pas l'adresse de retour (ex. /favicon.ico).
     */
    fun parseCallbackRequestLine(requestLine: String): OAuthCallback? {
        val parts = requestLine.trim().split(" ")
        if (parts.size < 2) return null
        val target = parts[1]
        if (target.substringBefore('?') != CALLBACK_PATH) return null
        val params = HashMap<String, String>()
        val query = target.substringAfter('?', "")
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val rawName = pair.substringBefore('=')
            val rawValue = pair.substringAfter('=', "")
            val name = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
            val value = runCatching { URLDecoder.decode(rawValue, "UTF-8") }.getOrDefault(rawValue)
            params[name] = value
        }
        return OAuthCallback(
            code = params["code"].orEmpty().trim(),
            state = params["state"].orEmpty(),
            error = params["error"].orEmpty().trim()
        )
    }

    /** Corps JSON envoyé pour échanger le code contre une clé API. */
    fun exchangeRequestBody(code: String, verifier: String): String = JSONObject()
        .put("code", code)
        .put("code_verifier", verifier)
        .put("code_challenge_method", "S256")
        .toString()

    /** Extrait la clé API de la réponse de OpenRouter. */
    fun parseExchangeKey(body: String): String? = runCatching {
        val key = JSONObject(body).optString("key").trim()
        key.takeIf { it.isNotBlank() }
    }.getOrNull()

    /** Petite page affichée dans le navigateur à la fin de la connexion. */
    fun callbackHtml(success: Boolean): String {
        val title = if (success) "Connexion réussie" else "Connexion impossible"
        val text = if (success) "Tu peux revenir à Orhun." else "Reviens à Orhun et réessaie."
        return "<!doctype html><html lang=\"fr\"><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<title>$title</title></head>" +
            "<body style=\"font-family:sans-serif;text-align:center;padding:40px 20px\">" +
            "<h2>$title</h2><p>$text</p></body></html>"
    }

    // ---------- Connexion complète ----------

    /**
     * Lance la connexion OpenRouter par OAuth PKCE.
     * [openBrowser] ouvre l'URL dans le navigateur et renvoie true si le navigateur s'est ouvert.
     * Retourne la clé API créée pour ce compte.
     */
    suspend fun signInWithOpenRouter(
        context: Context,
        openBrowser: (String) -> Boolean
    ): Result<String> {
        if (Http.quotaExceeded()) return Result.failure(IllegalStateException("quota"))
        val verifier = newCodeVerifier()
        val challenge = codeChallenge(verifier)
        val state = newState()
        val server = try {
            withContext(Dispatchers.IO) {
                ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val url = authUrl(callbackUrl(server.localPort), challenge, state)
            val opened = runCatching { openBrowser(url) }.getOrDefault(false)
            if (!opened) return Result.failure(IllegalStateException("browser"))
            val callback = awaitCallback(server, state)
                ?: return Result.failure(IllegalStateException("timeout"))
            if (callback.error.isNotBlank() || callback.code.isBlank() || callback.state != state) {
                return Result.failure(IllegalStateException(callback.error.ifBlank { "oauth" }))
            }
            val key = withContext(Dispatchers.IO) { exchangeCode(callback.code, verifier) }
            if (key.isNullOrBlank()) Result.failure(IllegalStateException("exchange"))
            else Result.success(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { server.close() }
        }
    }

    /** Attend la requête du navigateur sur 127.0.0.1, avec délai maximum. */
    private suspend fun awaitCallback(server: ServerSocket, expectedState: String): OAuthCallback? =
        withContext(Dispatchers.IO) {
            server.soTimeout = 1500
            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                coroutineContext.ensureActive()
                val socket = try {
                    server.accept()
                } catch (e: SocketTimeoutException) {
                    continue
                }
                socket.use { client ->
                    val callback = runCatching {
                        client.soTimeout = 5000
                        val reader = BufferedReader(
                            InputStreamReader(client.getInputStream(), Charsets.UTF_8)
                        )
                        val line = reader.readLine().orEmpty()
                        val parsed = parseCallbackRequestLine(line)
                        if (parsed == null) {
                            respond(client, 404, "text/plain; charset=utf-8", "Not found")
                            null
                        } else {
                            val ok = parsed.error.isBlank() && parsed.code.isNotBlank() &&
                                parsed.state == expectedState
                            respond(client, 200, "text/html; charset=utf-8", callbackHtml(ok))
                            parsed
                        }
                    }.getOrNull()
                    if (callback != null) return@withContext callback
                }
            }
            null
        }

    private fun respond(socket: Socket, status: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val reason = if (status == 200) "OK" else "Not Found"
        val head = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n" +
            "Cache-Control: no-store\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(head.toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    /** Échange le code contre une clé API OpenRouter (sans journaliser le code ni la clé). */
    private fun exchangeCode(code: String, verifier: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val c = URL(KEYS_URL).openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 25_000
            c.doOutput = true
            c.instanceFollowRedirects = false
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", USER_AGENT)
            val body = exchangeRequestBody(code, verifier).toByteArray(Charsets.UTF_8)
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
            val status = c.responseCode
            if (status !in 200..299) {
                runCatching { c.errorStream?.close() }
                null
            } else {
                val text = c.inputStream.use { input ->
                    BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
                }
                parseExchangeKey(text)
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
