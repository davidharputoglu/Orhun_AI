package com.harputoglu.orhun.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class HfModelResult(
    val repoId: String,
    val license: String,
    val model: ModelInfo
)

/**
 * Recherche optionnelle de modèles GGUF sur Hugging Face.
 * Seuls les dépôts avec une licence libre connue et un fichier compatible avec
 * l'appareil sont proposés. Internet sert uniquement à la recherche et au téléchargement.
 */
object HfSearch {
    private const val TAG = "HfSearch"
    private const val API = "https://huggingface.co/api/models"

    val ALLOWED_LICENSES = setOf(
        "apache-2.0", "mit", "bsd-3-clause", "bsd-2-clause",
        "gpl-3.0", "lgpl-3.0", "cc-by-4.0", "cc-by-sa-4.0"
    )

    suspend fun search(
        query: String,
        profile: DeviceProfile,
        maxResults: Int = 6
    ): Result<List<HfModelResult>> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext Result.success(emptyList())
        try {
            val maxBytes = minOf(profile.ramModelLimitBytes, profile.storageModelLimitBytes)
            if (maxBytes <= 0L) return@withContext Result.success(emptyList())
            val listUrl = "$API?search=${URLEncoder.encode(q, "UTF-8")}&filter=gguf&sort=downloads&direction=-1&limit=12"
            val listJson = JSONArray(httpGet(listUrl))
            val out = ArrayList<HfModelResult>()
            for (i in 0 until listJson.length()) {
                if (out.size >= maxResults) break
                val repoId = listJson.optJSONObject(i)?.optString("id").orEmpty()
                if (repoId.isEmpty() || !repoId.contains("/") || repoId.contains("..")) continue
                val info = runCatching { httpGet("$API/$repoId?blobs=true") }.getOrNull() ?: continue
                val parsed = parseModel(info, repoId, maxBytes) ?: continue
                if (parsed.license !in ALLOWED_LICENSES) continue
                out.add(parsed)
            }
            Result.success(out)
        } catch (e: Exception) {
            Log.w(TAG, "search failed", e)
            Result.failure(e)
        }
    }

    /** Analyse la réponse JSON d'un dépôt. Retourne null si licence libre absente ou fichier inutilisable. */
    fun parseModel(json: String, repoId: String, maxBytes: Long): HfModelResult? {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val tags = obj.optJSONArray("tags") ?: return null
        var license: String? = null
        for (i in 0 until tags.length()) {
            val t = tags.optString(i)
            if (t.startsWith("license:")) {
                license = t.removePrefix("license:").lowercase()
                break
            }
        }
        if (license.isNullOrBlank() || license !in ALLOWED_LICENSES) return null
        val siblings = obj.optJSONArray("siblings") ?: return null
        val files = ArrayList<GgufFile>()
        for (i in 0 until siblings.length()) {
            val s = siblings.optJSONObject(i) ?: continue
            val name = s.optString("rfilename")
            val size = s.optLong("size", 0L)
            if (name.endsWith(".gguf", ignoreCase = true) && size > 0L) files.add(GgufFile(name, size))
        }
        val file = ModelAdvisor.pickGgufFile(files, maxBytes) ?: return null
        val safeRepo = repoId.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        val fileUrlName = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20").replace("%2F", "/")
        val model = ModelInfo(
            id = "hf:$repoId",
            displayName = repoId.substringAfterLast("/"),
            fileName = "hf_${safeRepo}__${file.name}",
            url = "https://huggingface.co/$repoId/resolve/main/$fileUrlName",
            sizeBytes = file.sizeBytes,
            nCtx = 4096,
            recommended = false,
            license = license
        )
        return HfModelResult(repoId, license, model)
    }

    private fun incognito(): Boolean = runCatching {
        com.harputoglu.orhun.data.local.prefs.UserPreferences(com.harputoglu.orhun.OrhunApp.appContext).incognito
    }.getOrDefault(false)

    private fun httpGet(url: String): String {
        if (incognito()) error("incognito")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Orhun/1.0 (Android)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
