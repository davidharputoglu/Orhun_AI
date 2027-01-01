package com.harputoglu.orhun.util

import org.json.JSONObject
import java.util.Locale

/** Mots-clés d'une langue téléchargée pour lire les commandes d'envoi de message. */
data class PackCommands(
    val sendVerbs: List<String> = emptyList(),
    val messageWords: List<String> = emptyList(),
    val whatsappWords: List<String> = emptyList(),
    val smsWords: List<String> = emptyList(),
    val toWords: List<String> = emptyList(),
    val sayingWords: List<String> = emptyList(),
    val todayWords: List<String> = emptyList(),
    val tomorrowWords: List<String> = emptyList(),
    val dativeSuffixes: List<String> = emptyList()
)

/** Contenu d'un pack de langue téléchargé (textes, commandes, modèle vocal). */
data class LanguagePack(
    val code: String,
    val name: String,
    val version: Int,
    val strings: Map<String, String>,
    val commands: PackCommands,
    val voiceUrl: String? = null,
    val voiceFolder: String? = null,
    val voiceSizeBytes: Long = 0L
)

/** Lecture pure du catalogue distant des packs de langue. */
object LanguagePackCatalog {
    const val INDEX_FILE = "index.json"
    private val CODE_RE = Regex("^[a-z0-9][a-z0-9_-]{0,23}$")
    private val FILE_RE = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}\\.json$")

    /** Code de langue sûr pour un nom de fichier (minuscules, sans chemin). */
    fun normalizeCode(raw: String): String? {
        val code = raw.trim().lowercase(Locale.ROOT)
        if (code == "index" || !CODE_RE.matches(code)) return null
        return code
    }

    fun isValidCode(code: String): Boolean = normalizeCode(code) != null

    fun fileName(code: String): String = "$code.json"

    fun isSafeFile(name: String): Boolean =
        FILE_RE.matches(name) && !name.contains("..")

    /**
     * Lit `index.json`. Accepte l'ancien format (`"languages": ["es", ...]`) et le
     * nouveau (`"languages": [{"code":"es","name":"Español","file":"es.json"}, ...]`).
     */
    fun parse(json: String): List<PackLanguage> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("languages") ?: return emptyList()
        val result = LinkedHashMap<String, PackLanguage>()
        for (i in 0 until array.length()) {
            val entry = when (val item = array.opt(i)) {
                is String -> parseCode(item)
                is JSONObject -> parseEntry(item)
                else -> null
            } ?: continue
            if (!result.containsKey(entry.code)) result[entry.code] = entry
        }
        return result.values.toList()
    }

    private fun parseCode(raw: String): PackLanguage? {
        val code = normalizeCode(raw) ?: return null
        return PackLanguage(code, code, fileName(code))
    }

    private fun parseEntry(obj: JSONObject): PackLanguage? {
        val code = normalizeCode(obj.optString("code", "")) ?: return null
        val name = obj.optString("name", "").trim().take(80).ifEmpty { code }
        val declaredFile = obj.optString("file", "").trim()
        val file = if (declaredFile.isEmpty()) fileName(code) else {
            declaredFile.takeIf { isSafeFile(it) } ?: return null
        }
        return PackLanguage(
            code = code,
            nativeName = name,
            file = file,
            version = obj.optInt("version", 0).coerceAtLeast(0),
            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
        )
    }

    /** Fusionne le catalogue de base et le catalogue distant ; le distant complète et ajoute. */
    fun merge(base: List<PackLanguage>, remote: List<PackLanguage>): List<PackLanguage> {
        val byCode = LinkedHashMap<String, PackLanguage>()
        for (entry in base) {
            val code = normalizeCode(entry.code) ?: continue
            byCode[code] = entry.copy(code = code)
        }
        for (entry in remote) {
            val code = normalizeCode(entry.code) ?: continue
            val old = byCode[code]
            val name = when {
                entry.nativeName.isBlank() -> old?.nativeName ?: code
                old != null && entry.nativeName == code && old.nativeName != code -> old.nativeName
                else -> entry.nativeName
            }
            val file = entry.file.takeIf { isSafeFile(it) } ?: fileName(code)
            byCode[code] = entry.copy(code = code, nativeName = name, file = file)
        }
        return byCode.values.toList()
    }
}

/** Lecture pure du JSON d'un pack de langue. */
object LanguagePackFormat {
    fun parse(json: String, expectedCode: String = ""): LanguagePack? {
        return runCatching {
            val root = JSONObject(json)
            val code = root.optString("code").trim().lowercase()
            if (code.isEmpty()) return null
            if (expectedCode.isNotEmpty() && code != expectedCode.lowercase()) return null
            val stringsJson = root.optJSONObject("strings") ?: return null
            val strings = HashMap<String, String>()
            for (key in stringsJson.keys()) {
                val value = stringsJson.optString(key, "")
                if (value.isNotEmpty()) strings[key] = value
            }
            if (strings.isEmpty()) return null
            val cmd = root.optJSONObject("commands")
            val voice = root.optJSONObject("voice")
            val voiceUrl = voice?.optString("voskUrl")
                ?.takeIf { it.startsWith("https://") }
            val voiceFolder = voice?.optString("voskFolder")
                ?.takeIf { it.isNotBlank() && !it.contains("..") && !it.contains("/") && !it.contains("\\") }
            val voiceSize = voice?.optLong("voskSizeBytes", 0L) ?: 0L
            LanguagePack(
                code = code,
                name = root.optString("name", code).ifBlank { code },
                version = root.optInt("version", 1),
                strings = strings,
                commands = PackCommands(
                    sendVerbs = list(cmd, "sendVerbs"),
                    messageWords = list(cmd, "messageWords"),
                    whatsappWords = list(cmd, "whatsappWords"),
                    smsWords = list(cmd, "smsWords"),
                    toWords = list(cmd, "toWords"),
                    sayingWords = list(cmd, "sayingWords"),
                    todayWords = list(cmd, "todayWords"),
                    tomorrowWords = list(cmd, "tomorrowWords"),
                    dativeSuffixes = list(cmd, "dativeSuffixes")
                ),
                voiceUrl = voiceUrl,
                voiceFolder = voiceFolder,
                voiceSizeBytes = if (voiceSize > 0) voiceSize else 0L
            )
        }.getOrNull()
    }

    /**
     * Fusionne le pack livré dans l'APK et le pack téléchargé.
     *
     * Le pack livré dans l'APK fait foi dès que sa version est au moins égale à
     * celle du pack téléchargé : un ancien pack téléchargé, même de même version,
     * ne masque plus les corrections livrées dans l'APK. Un pack téléchargé
     * strictement plus récent reste prioritaire. Les textes absents de l'un sont
     * complétés par l'autre, et les commandes ou le modèle vocal du pack téléchargé
     * sont gardés si le pack livré ne les fournit pas.
     */
    fun mergePack(bundled: LanguagePack?, downloaded: LanguagePack?): LanguagePack? = when {
        bundled == null -> downloaded
        downloaded == null -> bundled
        bundled.version >= downloaded.version -> {
            val keepBundledVoice = bundled.voiceUrl != null &&
                bundled.voiceFolder != null &&
                bundled.voiceSizeBytes > 0L
            bundled.copy(
                strings = downloaded.strings + bundled.strings,
                commands = bundled.commands.takeUnless { it == PackCommands() }
                    ?: downloaded.commands,
                voiceUrl = if (keepBundledVoice) bundled.voiceUrl else downloaded.voiceUrl,
                voiceFolder = if (keepBundledVoice) bundled.voiceFolder else downloaded.voiceFolder,
                voiceSizeBytes = if (keepBundledVoice) bundled.voiceSizeBytes else downloaded.voiceSizeBytes
            )
        }
        else -> downloaded.copy(strings = bundled.strings + downloaded.strings)
    }

    private fun list(obj: JSONObject?, key: String): List<String> {
        val arr = obj?.optJSONArray(key) ?: return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val word = arr.optString(i, "").trim().lowercase()
            if (word.isNotEmpty()) out.add(word)
        }
        return out
    }
}
