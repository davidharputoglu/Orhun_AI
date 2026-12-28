package com.harputoglu.orhun.ai

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.harputoglu.orhun.data.local.prefs.SecretPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Un fichier GGUF installable d'un dépôt Hugging Face, avec son code couleur pour l'appareil. */
data class HfModelVariant(
    val file: GgufFile,
    val model: ModelInfo,
    val fit: Fit,
    val level: FitLevel
)

data class HfModelResult(
    val repoId: String,
    val license: String,
    val variants: List<HfModelVariant>,
    val best: HfModelVariant
)

/**
 * Recherche optionnelle de modèles GGUF sur Hugging Face.
 * Seuls les dépôts avec une licence libre connue et un fichier compatible avec
 * l'appareil sont proposés. Internet sert uniquement à la recherche et au téléchargement.
 */
object HfSearch {
    private const val TAG = "HfSearch"
    private const val API = "https://huggingface.co/api/models"
    private const val WHOAMI = "https://huggingface.co/api/whoami-v2"
    private const val AUTH_PREFS = "orhun_hf_auth"
    private const val KEY_TOKEN = "token"
    private const val KEY_USER = "user"

    private fun authPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)

    /**
     * Déplace l'ancien jeton des préférences normales vers le fichier exclu de la sauvegarde
     * et chiffre les valeurs en clair déjà présentes dans ce fichier.
     */
    internal fun migrateSecrets(context: Context) {
        val normal = authPrefs(context)
        val secret = SecretPrefs.huggingFace(context)
        SecretPrefs.migrateEncryption(secret)
        if (!normal.contains(KEY_TOKEN)) return
        val old = normal.getString(KEY_TOKEN, "") ?: ""
        val existing = SecretPrefs.read(secret, KEY_TOKEN)
        if (old.isNotBlank() && existing.isBlank()) {
            if (SecretPrefs.write(secret, KEY_TOKEN, old)) {
                normal.edit().remove(KEY_TOKEN).apply()
            }
        } else {
            normal.edit().remove(KEY_TOKEN).apply()
        }
    }

    /** Jeton Hugging Face enregistré (chiffré, fichier exclu de la sauvegarde, jamais journalisé). Vide si non connecté. */
    fun token(context: Context): String {
        migrateSecrets(context)
        return SecretPrefs.read(SecretPrefs.huggingFace(context), KEY_TOKEN)
    }

    fun username(context: Context): String = authPrefs(context).getString(KEY_USER, "") ?: ""

    /** Enregistre le jeton chiffré. Retourne false si le chiffrement échoue. */
    fun saveAuth(context: Context, token: String, username: String): Boolean {
        migrateSecrets(context)
        if (!SecretPrefs.write(SecretPrefs.huggingFace(context), KEY_TOKEN, token.trim())) return false
        authPrefs(context).edit()
            .remove(KEY_TOKEN)
            .putString(KEY_USER, username.trim())
            .apply()
        return true
    }

    fun clearAuth(context: Context) {
        migrateSecrets(context)
        SecretPrefs.remove(SecretPrefs.huggingFace(context), KEY_TOKEN)
        authPrefs(context).edit().remove(KEY_TOKEN).remove(KEY_USER).apply()
    }

    /** Vérifie le jeton auprès de Hugging Face et retourne le nom du compte. */
    suspend fun whoAmI(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = token.trim()
            if (clean.isEmpty()) error("token")
            val conn = (URL(WHOAMI).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Orhun/1.0 (Android)")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $clean")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code")
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val obj = JSONObject(body)
                obj.optString("name").ifBlank { obj.optString("fullname") }.ifBlank { obj.optString("email") }
                    .ifBlank { error("user") }
            } finally {
                conn.disconnect()
            }
        }
    }

    val ALLOWED_LICENSES = setOf(
        "apache-2.0", "mit", "bsd-3-clause", "bsd-2-clause",
        "gpl-3.0", "lgpl-3.0", "cc-by-4.0", "cc-by-sa-4.0"
    )

    /**
     * Cherche les dépôts GGUF (ou les plus populaires si [query] est vide).
     * Chaque dépôt contient tous ses fichiers GGUF avec le code couleur de l'appareil :
     * vert (compatible), orange (proche de la limite), rouge (trop gros).
     */
    suspend fun search(
        query: String,
        profile: DeviceProfile,
        maxResults: Int = 12,
        token: String = ""
    ): Result<List<HfModelResult>> = withContext(Dispatchers.IO) {
        val q = query.trim()
        // Processeur non compatible : aucun modèle local n'est installable.
        if (!profile.supportsNativeLlm) return@withContext Result.success(emptyList())
        try {
            val search = if (q.isEmpty()) "" else "search=${URLEncoder.encode(q, "UTF-8")}&"
            val listUrl = "$API?${search}filter=gguf&sort=downloads&direction=-1&limit=40"
            val listJson = JSONArray(httpGet(listUrl, token))
            val out = ArrayList<HfModelResult>()
            for (i in 0 until listJson.length()) {
                if (out.size >= maxResults) break
                val repoId = listJson.optJSONObject(i)?.optString("id").orEmpty()
                if (repoId.isEmpty() || !repoId.contains("/") || repoId.contains("..")) continue
                val info = runCatching { httpGet("$API/$repoId?blobs=true", token) }.getOrNull() ?: continue
                val parsed = parseRepo(info, repoId, profile) ?: continue
                if (parsed.license !in ALLOWED_LICENSES) continue
                out.add(parsed)
            }
            Result.success(out)
        } catch (e: Exception) {
            Log.w(TAG, "search failed", e)
            Result.failure(e)
        }
    }

    /**
     * Analyse la réponse JSON d'un dépôt et retourne toutes ses variantes GGUF,
     * triées par code couleur puis par taille. Retourne null si licence libre absente
     * ou aucun fichier GGUF utilisable (hors mmproj et fichiers découpés).
     */
    fun parseRepo(json: String, repoId: String, profile: DeviceProfile): HfModelResult? {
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
            val lower = name.lowercase()
            if (!lower.endsWith(".gguf") || size <= 0L) continue
            if (lower.contains("mmproj") || lower.contains("-of-")) continue
            files.add(GgufFile(name, size))
        }
        if (files.isEmpty()) return null
        val safeRepo = repoId.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        val variants = files.map { file ->
            val fileUrlName = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20").replace("%2F", "/")
            val safeFile = file.name.replace(Regex("[^A-Za-z0-9_.-]"), "_")
            val model = ModelInfo(
                id = "hf:$repoId#${file.name}",
                displayName = repoId.substringAfterLast("/") + " · " + file.name.substringAfterLast("/"),
                fileName = "hf_${safeRepo}__${safeFile}",
                url = "https://huggingface.co/$repoId/resolve/main/$fileUrlName",
                sizeBytes = file.sizeBytes,
                nCtx = 4096,
                recommended = false,
                license = license,
                parameterCount = com.harputoglu.orhun.util.WriterPlan.parameterCountFromText(
                    "$repoId ${file.name}"
                )
            )
            HfModelVariant(
                file = file,
                model = model,
                fit = ModelAdvisor.fit(profile, file.sizeBytes),
                level = ModelAdvisor.level(profile, model)
            )
        }.sortedWith(compareBy({ it.level.ordinal }, { it.file.sizeBytes }, { it.file.name }))
        return HfModelResult(repoId, license, variants, variants.first())
    }

    private fun incognito(): Boolean = runCatching {
        com.harputoglu.orhun.data.local.prefs.UserPreferences(com.harputoglu.orhun.OrhunApp.appContext).incognito
    }.getOrDefault(false)

    private fun httpGet(url: String, token: String = ""): String {
        if (incognito()) error("incognito")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Orhun/1.0 (Android)")
            setRequestProperty("Accept", "application/json")
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer ${token.trim()}")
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
