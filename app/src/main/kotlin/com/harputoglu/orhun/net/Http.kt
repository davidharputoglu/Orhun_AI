package com.harputoglu.orhun.net

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Petites requêtes HTTP GET pour les services en ligne optionnels (météo, actualités, recherche). */
object Http {
    private const val USER_AGENT = "Orhun/0.6 (Android)"

    /** Incognito : aucune requête internet n'est envoyée. */
    private fun incognito(): Boolean = runCatching {
        com.harputoglu.orhun.data.local.prefs.UserPreferences(com.harputoglu.orhun.OrhunApp.appContext).incognito
    }.getOrDefault(false)

    private fun today(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        .format(java.util.Date())

    /** Vrai si la limite mensuelle/journalière de données internet est atteinte (0 = illimitée). */
    fun quotaExceeded(): Boolean = runCatching {
        val prefs = com.harputoglu.orhun.data.local.prefs.UserPreferences(com.harputoglu.orhun.OrhunApp.appContext)
        val limitMb = prefs.internetDataLimitMb
        if (limitMb <= 0) return@runCatching false
        if (prefs.internetDataDate != today()) return@runCatching false
        prefs.internetDataUsedBytes >= limitMb.toLong() * 1024L * 1024L
    }.getOrDefault(false)

    private fun recordUsage(bytes: Long) {
        if (bytes <= 0L) return
        runCatching {
            val prefs = com.harputoglu.orhun.data.local.prefs.UserPreferences(com.harputoglu.orhun.OrhunApp.appContext)
            if (prefs.incognito) return@runCatching
            val day = today()
            val used = if (prefs.internetDataDate == day) prefs.internetDataUsedBytes else 0L
            prefs.internetDataDate = day
            prefs.internetDataUsedBytes = used + bytes
        }
    }

    fun get(url: String, timeoutMs: Int = 10_000, headers: Map<String, String> = emptyMap()): String? {
        if (incognito() || quotaExceeded()) return null
        var conn: HttpURLConnection? = null
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "GET"
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", USER_AGENT)
            for ((key, value) in headers) {
                c.setRequestProperty(key, value)
            }
            val code = c.responseCode
            if (code !in 200..299) {
                null
            } else {
                val charset = runCatching {
                    c.contentType?.substringAfter("charset=", "")?.substringBefore(';')?.trim()?.trim('"')
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "UTF-8"
                val body = c.inputStream.use { input ->
                    BufferedReader(InputStreamReader(input, charset)).use { it.readText() }
                }
                recordUsage(body.toByteArray(Charsets.UTF_8).size.toLong())
                body
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /**
     * Télécharge une URL vers [dest] (fichier temporaire à renommer par l'appelant).
     * Même règles que [get] : bloqué en incognito et si le quota de données est atteint.
     */
    fun download(
        url: String,
        dest: File,
        timeoutMs: Int = 30_000,
        headers: Map<String, String> = emptyMap(),
        onProgress: (writtenBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Boolean {
        if (incognito() || quotaExceeded()) return false
        var conn: HttpURLConnection? = null
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "GET"
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", USER_AGENT)
            for ((key, value) in headers) c.setRequestProperty(key, value)
            val code = c.responseCode
            if (code !in 200..299) {
                false
            } else {
                dest.parentFile?.mkdirs()
                val responseTotal = c.contentLengthLong
                var written = 0L
                runCatching { onProgress(0L, responseTotal) }
                c.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            written += n
                            runCatching { onProgress(written, responseTotal) }
                        }
                        output.flush()
                    }
                }
                if (written <= 0L) {
                    runCatching { dest.delete() }
                    false
                } else {
                    recordUsage(written)
                    true
                }
            }
        } catch (e: Exception) {
            runCatching { dest.delete() }
            false
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
