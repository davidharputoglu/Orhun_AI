package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.ai.SttModel
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Langue proposée dans l'application (nom natif pour l'affichage). */
data class PackLanguage(
    val code: String,
    val nativeName: String,
    val file: String = "$code.json",
    val version: Int = 0,
    val sizeBytes: Long = 0L
) {
    fun url(baseUrl: String = LanguagePacks.BASE_URL): String =
        baseUrl.trimEnd('/') + "/" + file
}

/**
 * Packs de langue : le français, l'anglais et le turc sont dans l'application.
 * Les autres langues sont téléchargées à la demande (premier choix de la langue ou
 * paramètres), puis stockées dans l'espace privé et utilisées hors ligne.
 */
object LanguagePacks {
    /** Dépôt public du projet ; les fichiers sont sur la branche main. */
    const val BASE_URL = "https://raw.githubusercontent.com/davidharputoglu/Orhun_AI/main/language-packs/"

    val BUILT_IN: List<PackLanguage> = listOf(
        PackLanguage("fr", "Français"),
        PackLanguage("en", "English"),
        PackLanguage("tr", "Türkçe")
    )

    val DOWNLOADABLE: List<PackLanguage> = listOf(
        PackLanguage("es", "Español"),
        PackLanguage("de", "Deutsch"),
        PackLanguage("it", "Italiano"),
        PackLanguage("pt", "Português"),
        PackLanguage("ru", "Русский"),
        PackLanguage("ar", "العربية"),
        PackLanguage("zh", "中文"),
        PackLanguage("ja", "日本語"),
        PackLanguage("ko", "한국어"),
        PackLanguage("hi", "हिन्दी"),
        PackLanguage("az", "Azərbaycanca"),
        PackLanguage("tk", "Türkmençe"),
        PackLanguage("uz", "Oʻzbekcha"),
        PackLanguage("kk", "Қазақша"),
        PackLanguage("ky", "Кыргызча"),
        PackLanguage("ug", "ئۇيغۇرچە"),
        PackLanguage("tt", "Татарча"),
        PackLanguage("ba", "Башҡортса"),
        PackLanguage("cv", "Чӑвашла"),
        PackLanguage("sah", "Саха тыла"),
        PackLanguage("crh", "Qırımtatarca"),
        PackLanguage("tyv", "Тыва дыл"),
        PackLanguage("la", "Latina"),
        // Dialectes turciques complémentaires (packs minimaux livrés dans l'APK).
        PackLanguage("gag", "Gagauzça"),
        PackLanguage("kaa", "Qaraqalpaqsha"),
        PackLanguage("kum", "Къумукъ тил"),
        PackLanguage("nog", "Ногай тили"),
        PackLanguage("krc", "Къарачай-малкъар тил"),
        PackLanguage("alt", "Алтай тил"),
        PackLanguage("kjh", "Хакас тілі"),
        PackLanguage("cjs", "Шор тили"),
        PackLanguage("dlg", "Дулган тыла"),
        PackLanguage("kmz", "Xorasan Türkçesi"),
        PackLanguage("afsh", "Afşar Türkçesi"),
        PackLanguage("qxq", "Qaşqay Türkçesi"),
        PackLanguage("slr", "Salarca"),
        PackLanguage("ybe", "Batı Yugurca"),
        PackLanguage("klj", "Xələc dili"),
        PackLanguage("argh", "Arghu Türkçesi")
    )

    private val builtInCodes = BUILT_IN.map { it.code }.toSet()
    private val cache = ConcurrentHashMap<String, LanguagePack>()
    private val catalogLock = Any()
    @Volatile private var remoteCatalog: List<PackLanguage>? = null

    fun isBuiltIn(code: String): Boolean = code.trim().lowercase(Locale.ROOT) in builtInCodes

    fun nativeName(code: String): String {
        val normalized = code.trim().lowercase(Locale.ROOT)
        return (BUILT_IN + DOWNLOADABLE + remoteCatalog.orEmpty())
            .firstOrNull { it.code == normalized }?.nativeName ?: code
    }

    /** Code intégré, pack livré ou entrée du dernier catalogue distant chargé. */
    fun isKnownCode(code: String): Boolean {
        val normalized = LanguagePackCatalog.normalizeCode(code) ?: return false
        return normalized in builtInCodes ||
            DOWNLOADABLE.any { it.code == normalized } ||
            remoteCatalog.orEmpty().any { it.code == normalized }
    }

    fun file(context: Context, code: String): File =
        File(File(context.filesDir, "language-packs"), "${code.trim().lowercase(Locale.ROOT)}.json")

    private fun catalogCacheFile(context: Context): File =
        File(File(context.filesDir, "language-packs"), "catalog.json")

    private fun cachedRemoteCatalog(context: Context): List<PackLanguage> {
        remoteCatalog?.let { return it }
        synchronized(catalogLock) {
            remoteCatalog?.let { return it }
            val cacheFile = catalogCacheFile(context)
            val loaded = if (cacheFile.isFile) {
                runCatching { cacheFile.readText() }.getOrNull()
                    ?.let { LanguagePackCatalog.parse(it) }
                    .orEmpty()
            } else emptyList()
            remoteCatalog = loaded
            return loaded
        }
    }

    /**
     * Catalogue affiché : langues connues dans l'APK, puis langues du dernier
     * catalogue distant, puis packs téléchargés présents sur l'appareil.
     */
    fun catalog(context: Context): List<PackLanguage> {
        val app = context.applicationContext
        val merged = LanguagePackCatalog.merge(DOWNLOADABLE, cachedRemoteCatalog(app))
        val result = LinkedHashMap<String, PackLanguage>()
        for (entry in merged) {
            if (isBuiltIn(entry.code)) continue
            val named = if (entry.nativeName == entry.code) {
                pack(app, entry.code)?.let { entry.copy(nativeName = it.name) } ?: entry
            } else entry
            result[entry.code] = named
        }
        // Un pack téléchargé reste reconnu même si le catalogue distant ne le liste plus.
        val files = File(app.filesDir, "language-packs").listFiles()
        files?.forEach { file ->
            if (!file.isFile || !file.name.endsWith(".json") || file.name == "catalog.json") return@forEach
            val code = LanguagePackCatalog.normalizeCode(file.name.removeSuffix(".json")) ?: return@forEach
            if (isBuiltIn(code) || result.containsKey(code)) return@forEach
            val parsed = pack(app, code) ?: return@forEach
            result[code] = PackLanguage(code, parsed.name.ifBlank { code })
        }
        return result.values.toList()
    }

    /** Télécharge le catalogue distant (`index.json`) et le garde en cache pour le hors-ligne. */
    suspend fun refreshCatalog(context: Context, baseUrl: String = BASE_URL): Boolean =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            if (UserPreferences(app).incognito) return@withContext false
            val json = Http.get(baseUrl.trimEnd('/') + "/" + LanguagePackCatalog.INDEX_FILE, timeoutMs = 20_000)
                ?: return@withContext false
            val parsed = LanguagePackCatalog.parse(json)
            if (parsed.isEmpty()) return@withContext false
            val saved = runCatching {
                val dest = catalogCacheFile(app)
                dest.parentFile?.mkdirs()
                val tmp = File(dest.parentFile, "catalog.json.part")
                tmp.writeText(json)
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
            }
            if (saved.isFailure) return@withContext false
            synchronized(catalogLock) { remoteCatalog = parsed }
            true
        }

    /** Lit un pack livré dans l'APK (assets/language-packs/<code>.json). */
    private fun bundledJson(context: Context, code: String): String? = runCatching {
        context.applicationContext.assets.open("language-packs/$code.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()

    fun pack(context: Context, code: String): LanguagePack? {
        val normalized = LanguagePackCatalog.normalizeCode(code) ?: return null
        if (isBuiltIn(normalized)) return null
        cache[normalized]?.let { return it }
        val bundled = bundledJson(context, normalized)?.let {
            runCatching { LanguagePackFormat.parse(it, normalized) }.getOrNull()
        }
        val f = file(context, normalized)
        val downloaded = if (f.isFile) {
            runCatching { f.readText() }.getOrNull()?.let {
                runCatching { LanguagePackFormat.parse(it, normalized) }.getOrNull()
            }
        } else null
        // Un pack téléchargé de version plus récente garde ses textes ; sinon le pack
        // livré dans l'APK fait foi, pour qu'une mise à jour corrige un ancien pack.
        val parsed = LanguagePackFormat.mergePack(bundled, downloaded)
        if (parsed != null) cache[normalized] = parsed
        return parsed
    }

    fun isInstalled(context: Context, code: String): Boolean =
        isBuiltIn(code) || pack(context, code) != null

    fun strings(context: Context, code: String): Map<String, String>? = pack(context, code)?.strings

    fun commands(context: Context, code: String): PackCommands? = pack(context, code)?.commands

    fun voiceModel(pack: LanguagePack): SttModel? {
        val url = pack.voiceUrl ?: return null
        val folder = pack.voiceFolder ?: return null
        if (pack.voiceSizeBytes <= 0L) return null
        return SttModel(pack.code, pack.name, url, pack.voiceSizeBytes, folder)
    }

    /**
     * Télécharge et valide un pack du catalogue. Renvoie false si le réseau ou le fichier échoue.
     * [onProgress] reçoit les octets écrits et la taille annoncée par le catalogue (0 si inconnue).
     */
    suspend fun download(
        context: Context,
        code: String,
        baseUrl: String = BASE_URL,
        onProgress: (writtenBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Boolean =
        withContext(Dispatchers.IO) {
            val normalized = LanguagePackCatalog.normalizeCode(code) ?: return@withContext false
            val app = context.applicationContext
            val entry = catalog(app).firstOrNull { it.code == normalized }
                ?: PackLanguage(normalized, normalized, LanguagePackCatalog.fileName(normalized))
            download(app, entry, baseUrl, onProgress)
        }

    suspend fun download(
        context: Context,
        language: PackLanguage,
        baseUrl: String = BASE_URL,
        onProgress: (writtenBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Boolean =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            // Incognito : aucun téléchargement (pas d'internet).
            if (UserPreferences(app).incognito) return@withContext false
            val code = LanguagePackCatalog.normalizeCode(language.code) ?: return@withContext false
            val fileName = language.file.takeIf { LanguagePackCatalog.isSafeFile(it) }
                ?: LanguagePackCatalog.fileName(code)
            val url = language.copy(file = fileName).url(baseUrl)
            val announcedTotal = language.sizeBytes.coerceAtLeast(0L)
            val dest = file(app, code)
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, "$code.json.part")
            runCatching { if (tmp.exists()) tmp.delete() }
            var lastReported = -1L
            val downloaded = Http.download(
                url = url,
                dest = tmp,
                timeoutMs = 30_000,
                onProgress = { written, responseTotal ->
                    val total = announcedTotal.takeIf { it > 0L }
                        ?: responseTotal.coerceAtLeast(0L)
                    if (written != lastReported) {
                        lastReported = written
                        onProgress(written, total)
                    }
                }
            )
            if (!downloaded || !tmp.isFile) {
                runCatching { tmp.delete() }
                return@withContext false
            }
            val json = runCatching { tmp.readText() }.getOrNull()
            val parsed = json?.let { LanguagePackFormat.parse(it, code) }
            if (parsed == null) {
                runCatching { tmp.delete() }
                return@withContext false
            }
            val result = runCatching {
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
            }
            if (result.isFailure) runCatching { tmp.delete() }
            if (result.isSuccess) {
                val bundled = bundledJson(app, code)?.let {
                    runCatching { LanguagePackFormat.parse(it, code) }.getOrNull()
                }
                val effective = LanguagePackFormat.mergePack(bundled, parsed) ?: parsed
                cache[code] = effective
                synchronized(catalogLock) {
                    val current = remoteCatalog.orEmpty()
                    if (current.any { it.code == code }) {
                        remoteCatalog = current.map {
                            if (it.code == code) {
                                it.copy(nativeName = effective.name, version = effective.version)
                            } else it
                        }
                    }
                }
                true
            } else {
                false
            }
        }

    /** Supprime un pack téléchargé (le choix de langue revient à la charge de l'appelant). */
    fun delete(context: Context, code: String) {
        val normalized = LanguagePackCatalog.normalizeCode(code) ?: return
        cache.remove(normalized)
        runCatching { file(context, normalized).delete() }
    }
}
