package com.harputoglu.orhun.net

import java.io.BufferedReader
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

    fun get(url: String, timeoutMs: Int = 10_000, headers: Map<String, String> = emptyMap()): String? {
        if (incognito()) return null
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
                c.inputStream.use { input ->
                    BufferedReader(InputStreamReader(input, charset)).use { it.readText() }
                }
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
