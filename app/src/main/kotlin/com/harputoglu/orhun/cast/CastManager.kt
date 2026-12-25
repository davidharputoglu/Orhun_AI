package com.harputoglu.orhun.cast

import android.content.Context
import android.net.Uri
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Orchestre l'envoi d'un ou de plusieurs médias locaux ou d'URL vers un appareil Cast. */
object CastManager {

    data class Spec(
        val uri: Uri? = null,
        val mime: String = "",
        val url: String = "",
        val title: String = ""
    )

    data class Result(
        val ok: Boolean,
        val message: String = "",
        val queueFallback: Boolean = false
    )

    private data class Target(val host: String, val port: Int)

    @Volatile
    private var activeTarget: Target? = null

    /** Vrai si une diffusion Cast a été lancée et peut encore être arrêtée. */
    val hasActiveCast: Boolean
        get() = activeTarget != null

    suspend fun cast(context: Context, host: String, port: Int, specs: List<Spec>): Result =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            if (UserPreferences(app).incognito) return@withContext Result(false, "mode incognito")
            if (specs.isEmpty()) return@withContext Result(false, "aucun média choisi")
            CastMediaServer.stop()

            val requests = mutableListOf<CastClient.LoadRequest>()
            var usesLocalServer = false
            for (spec in specs) {
                val resolved = resolve(app, spec) ?: run {
                    CastMediaServer.stop()
                    return@withContext Result(false, resolveError(app, spec))
                }
                if (resolved.local) usesLocalServer = true
                requests += resolved.request
            }

            val result = CastClient.castQueue(host = host, port = port, requests = requests)
            if (result.ok) {
                activeTarget = Target(host, port)
                if (usesLocalServer) {
                    val label = if (requests.size == 1 || result.queueFallback) {
                        requests.first().title
                    } else {
                        app.getString(R.string.cast_notification_multi, requests.size)
                    }
                    CastService.start(app, label)
                } else {
                    CastService.stop(app)
                }
            } else {
                CastMediaServer.stop()
            }
            Result(result.ok, result.message, result.queueFallback)
        }

    /** Envoie une commande de lecture Cast à l'appareil actif (pause, reprise, arrêt, avance). */
    suspend fun control(
        context: Context,
        action: CastClient.PlaybackAction,
        seekSeconds: Int = 30
    ): Result = withContext(Dispatchers.IO) {
        val target = activeTarget ?: return@withContext Result(false, "aucune diffusion Cast active")
        val outcome = CastClient.control(target.host, target.port, action, seekSeconds)
        Result(outcome.ok, outcome.message)
    }

    /**
     * Envoie un message Cast STOP à l'appareil qui joue, puis coupe le serveur local.
     * En cas d'échec du STOP distant, le serveur local reste actif pour pouvoir réessayer.
     */
    suspend fun stop(context: Context): Result = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val target = activeTarget
        val outcome = if (target == null) {
            CastClient.Result(true)
        } else {
            CastClient.stop(target.host, target.port)
        }
        if (outcome.ok) {
            activeTarget = null
            CastService.stop(app)
        }
        Result(outcome.ok, outcome.message)
    }

    private data class Resolved(val request: CastClient.LoadRequest, val local: Boolean)

    private fun resolve(app: Context, spec: Spec): Resolved? {
        val rawUrl = spec.url.trim()
        if (rawUrl.isNotBlank()) {
            if (rawUrl.any { it.isWhitespace() } ||
                !(rawUrl.startsWith("http://", true) || rawUrl.startsWith("https://", true))
            ) {
                return null
            }
            val mime = spec.mime.takeIf { it.isNotBlank() } ?: CastMediaTypes.inferMime(rawUrl) ?: return null
            val kind = CastMediaKind.fromMime(mime) ?: return null
            val title = spec.title.ifBlank {
                rawUrl.substringBefore('?').substringBefore('#').substringAfterLast('/')
                    .ifBlank { "Média" }
            }
            return Resolved(CastClient.LoadRequest(rawUrl, mime, title, kind), local = false)
        }
        val uri = spec.uri ?: return null
        val fromSpec = spec.mime.takeIf { isConcreteMime(it) }
        val fromResolver = runCatching { app.contentResolver.getType(uri) }.getOrNull()?.takeIf { isConcreteMime(it) }
        val name = spec.title.ifBlank { uri.lastPathSegment?.substringAfterLast('/').orEmpty() }
        val mime = fromSpec
            ?: fromResolver
            ?: CastMediaTypes.inferMime(name)
            ?: spec.mime.takeIf { it.isNotBlank() }
            ?: runCatching { app.contentResolver.getType(uri) }.getOrNull().orEmpty()
        val kind = CastMediaKind.fromMime(mime) ?: return null
        val title = name.ifBlank { CastMediaTypes.displayName(null, mime) }
        val contentId = CastMediaServer.serve(app, uri, mime) ?: return null
        return Resolved(CastClient.LoadRequest(contentId, mime, title, kind), local = true)
    }

    private fun isConcreteMime(mime: String): Boolean =
        mime.isNotBlank() && mime != "application/octet-stream" && !mime.endsWith("/*")

    private fun resolveError(app: Context, spec: Spec): String {
        val rawUrl = spec.url.trim()
        return if (rawUrl.isNotBlank()) {
            if (rawUrl.any { it.isWhitespace() } ||
                !(rawUrl.startsWith("http://", true) || rawUrl.startsWith("https://", true))
            ) {
                "URL invalide (http:// ou https:// requis)"
            } else {
                "ce fichier n’est pas une vidéo, une image ou une musique"
            }
        } else if (spec.uri == null) {
            "aucun média choisi"
        } else {
            val name = spec.title.ifBlank { spec.uri.lastPathSegment.orEmpty() }
            val mime = spec.mime.takeIf { isConcreteMime(it) }
                ?: runCatching { app.contentResolver.getType(spec.uri) }.getOrNull()?.takeIf { isConcreteMime(it) }
                ?: CastMediaTypes.inferMime(name)
            if (mime != null && CastMediaKind.fromMime(mime) != null) {
                "serveur local indisponible (vérifie le Wi‑Fi)"
            } else {
                "ce fichier n’est pas une vidéo, une image ou une musique"
            }
        }
    }
}
