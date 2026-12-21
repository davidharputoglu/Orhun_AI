package com.harputoglu.orhun.util

import org.json.JSONObject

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
