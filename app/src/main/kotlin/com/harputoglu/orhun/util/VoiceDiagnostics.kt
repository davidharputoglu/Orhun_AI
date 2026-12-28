package com.harputoglu.orhun.util

import android.content.Context
import android.provider.Settings
import org.json.JSONObject

/** Dernière reconnaissance vocale observée, conservée localement pour le diagnostic. */
data class VoiceDiagnosticRecord(
    val rawText: String,
    val engine: String,
    val modelLanguage: String,
    val modelName: String,
    val source: String,
    val error: String,
    val timestamp: Long
)

/**
 * Stocke uniquement le dernier diagnostic vocal dans les préférences locales.
 * Aucun texte n'est envoyé ni journalisé ailleurs.
 */
object VoiceDiagnostics {
    const val ENGINE_VOSK = "vosk"
    const val ENGINE_ANDROID = "android"
    const val SOURCE_QUICK = "quick_input"
    const val SOURCE_WAKE = "wake_word"
    const val SOURCE_TEST = "diagnostic_test"

    private const val PREFS = "orhun_voice_diagnostic"
    private const val KEY_LAST = "last"

    fun record(
        context: Context,
        rawText: String,
        engine: String,
        modelLanguage: String,
        modelName: String,
        source: String,
        error: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): VoiceDiagnosticRecord {
        val record = VoiceDiagnosticRecord(
            rawText = rawText.trim(),
            engine = engine,
            modelLanguage = modelLanguage.trim(),
            modelName = modelName.trim(),
            source = source,
            error = error.trim(),
            timestamp = timestamp
        )
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST, encode(record))
                .apply()
        }
        return record
    }

    fun last(context: Context): VoiceDiagnosticRecord? {
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LAST, null)
        }.getOrNull() ?: return null
        return decode(raw)
    }

    fun clear(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST)
                .apply()
        }
    }

    /** Service de reconnaissance Android sélectionné par le système, s'il est connu. */
    fun systemServiceComponent(context: Context): String = runCatching {
        Settings.Secure.getString(
            context.applicationContext.contentResolver,
            "voice_recognition_service"
        )
    }.getOrNull().orEmpty().trim()

    fun systemEngineLabel(context: Context): String =
        systemServiceComponent(context).ifBlank { "Android" }

    /**
     * Prépare un rapport texte complet à copier ou partager depuis le téléphone.
     * Les libellés sont déjà traduits par l'écran ; le rapport reste lisible en français.
     */
    fun formatReport(
        record: VoiceDiagnosticRecord,
        engineLabel: String = "",
        languageLabel: String = "",
        sourceLabel: String = "",
        dateLabel: String = ""
    ): String = buildString {
        val engine = engineLabel.trim().ifBlank {
            listOf(record.engine, record.modelName)
                .filter { it.isNotBlank() }
                .joinToString(" (")
                .let { if (record.modelName.isNotBlank() && record.engine.isNotBlank()) "$it)" else it }
        }.ifBlank { "—" }
        val language = languageLabel.trim().ifBlank { record.modelLanguage.ifBlank { "—" } }
        val source = sourceLabel.trim().ifBlank { record.source.ifBlank { "—" } }
        val date = dateLabel.trim().ifBlank { record.timestamp.toString() }
        val error = record.error.trim().ifBlank { "aucune" }
        appendLine("Diagnostic vocal Orhun")
        appendLine("Texte brut reconnu : ${record.rawText.ifBlank { "(vide)" }}")
        appendLine("Moteur utilisé : $engine")
        appendLine("Langue du modèle : $language")
        appendLine("Origine : $source")
        appendLine("Date : $date")
        appendLine("Erreur : $error")
    }.trimEnd()

    internal fun encode(record: VoiceDiagnosticRecord): String = JSONObject().apply {
        put("rawText", record.rawText)
        put("engine", record.engine)
        put("modelLanguage", record.modelLanguage)
        put("modelName", record.modelName)
        put("source", record.source)
        put("error", record.error)
        put("timestamp", record.timestamp)
    }.toString()

    internal fun decode(json: String): VoiceDiagnosticRecord? = runCatching {
        val obj = JSONObject(json)
        VoiceDiagnosticRecord(
            rawText = obj.optString("rawText", ""),
            engine = obj.optString("engine", ""),
            modelLanguage = obj.optString("modelLanguage", ""),
            modelName = obj.optString("modelName", ""),
            source = obj.optString("source", ""),
            error = obj.optString("error", ""),
            timestamp = obj.optLong("timestamp", 0L)
        )
    }.getOrNull()
}
