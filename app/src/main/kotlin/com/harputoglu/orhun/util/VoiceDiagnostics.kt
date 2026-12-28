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
