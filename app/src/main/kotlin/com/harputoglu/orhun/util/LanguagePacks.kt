package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.ai.SttModel
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Langue proposée dans l'application (nom natif pour l'affichage). */
data class PackLanguage(val code: String, val nativeName: String)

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

    fun isBuiltIn(code: String): Boolean = code in builtInCodes

    fun nativeName(code: String): String =
        (BUILT_IN + DOWNLOADABLE).firstOrNull { it.code == code }?.nativeName ?: code

    fun file(context: Context, code: String): File =
        File(File(context.filesDir, "language-packs"), "$code.json")

    /** Lit un pack livré dans l'APK (assets/language-packs/<code>.json). */
    private fun bundledJson(context: Context, code: String): String? = runCatching {
        context.applicationContext.assets.open("language-packs/$code.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()

    fun pack(context: Context, code: String): LanguagePack? {
        if (isBuiltIn(code)) return null
        cache[code]?.let { return it }
        val f = file(context, code)
        val json = if (f.isFile) runCatching { f.readText() }.getOrNull() else bundledJson(context, code)
        val parsed = json?.let { runCatching { LanguagePackFormat.parse(it, code) }.getOrNull() }
        if (parsed != null) cache[code] = parsed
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

    /** Télécharge et valide un pack. Renvoie false si le réseau ou le fichier échoue. */
    suspend fun download(context: Context, code: String): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        // Incognito : aucun téléchargement (pas d'internet).
        if (UserPreferences(app).incognito) return@withContext false
        val json = Http.get(BASE_URL + code + ".json", timeoutMs = 20_000)
            ?: return@withContext false
        val parsed = LanguagePackFormat.parse(json, code) ?: return@withContext false
        val result = runCatching {
            val dest = file(app, code)
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, "$code.json.part")
            tmp.writeText(json)
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        }
        if (result.isSuccess) {
            cache[code] = parsed
            true
        } else {
            false
        }
    }

    /** Supprime un pack téléchargé (le choix de langue revient à la charge de l'appelant). */
    fun delete(context: Context, code: String) {
        cache.remove(code)
        runCatching { file(context, code).delete() }
    }
}
