package com.harputoglu.orhun.util

import android.content.Context
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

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

/** Partiel entendu pendant l'écoute du mot d'activation, même sans reconnaissance du mot. */
data class WakePartial(
    val text: String,
    val matched: Boolean,
    val timestamp: Long
)

/** Dernière mesure du seuil adaptatif (niveau mesuré, bruit de fond, seuil, voix détectée). */
data class VoiceGateSnapshot(
    val reading: VoiceGateReading,
    val source: String,
    val timestamp: Long
)

/** Statistiques des écoutes du mot d'activation : nombre de tentatives et dernière durée. */
data class WakeListenStats(
    val attempts: Int,
    val lastDurationMs: Long,
    val lastMatched: Boolean,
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
    private const val KEY_WAKE_PARTIALS = "wake_partials"
    private const val KEY_GATE = "gate_reading"
    private const val KEY_WAKE_STATS = "wake_listen_stats"
    internal const val MAX_WAKE_PARTIALS = 12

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
        return saveRecordIfAllowed(
            incognito = IncognitoWriteGate.isIncognito(context),
            record = record
        ) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST, encode(record))
                    .apply()
            }
        }
    }

    /**
     * Retourne toujours le diagnostic pour l'affichage, mais n'écrit dans les
     * préférences que hors incognito.
     */
    internal fun saveRecordIfAllowed(
        incognito: Boolean,
        record: VoiceDiagnosticRecord,
        save: () -> Unit
    ): VoiceDiagnosticRecord {
        if (!incognito) save()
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
        if (IncognitoWriteGate.isIncognito(context)) return
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                                    .remove(KEY_LAST)
                    .remove(KEY_WAKE_PARTIALS)
                    .remove(KEY_GATE)
                    .remove(KEY_WAKE_STATS)
                .apply()
        }
    }

    /** Ajoute un partiel du mot d'activation (dédupliqué, limité aux derniers). */
    fun recordWakePartial(
        context: Context,
        text: String,
        matched: Boolean = false,
        timestamp: Long = System.currentTimeMillis()
    ): List<WakePartial> {
        val clean = text.trim()
        if (clean.isEmpty()) return wakePartials(context)
        return saveWakePartialsIfAllowed(
            incognito = IncognitoWriteGate.isIncognito(context),
            current = wakePartials(context),
            text = clean,
            matched = matched,
            timestamp = timestamp
        ) { updated ->
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_WAKE_PARTIALS, encodeWakePartials(updated))
                    .apply()
            }
        }
    }

    /**
     * Met à jour les partiels en mémoire sans écrire dans les préférences
     * pendant le mode incognito.
     */
    internal fun saveWakePartialsIfAllowed(
        incognito: Boolean,
        current: List<WakePartial>,
        text: String,
        matched: Boolean,
        timestamp: Long,
        save: (List<WakePartial>) -> Unit
    ): List<WakePartial> {
        val updated = appendWakePartial(current, text, matched, timestamp)
        if (!incognito) save(updated)
        return updated
    }

    /** Enregistre la dernière mesure du seuil adaptatif (sauf en mode incognito). */
    fun recordGateReading(
        context: Context,
        reading: VoiceGateReading,
        source: String,
        timestamp: Long = System.currentTimeMillis()
    ): VoiceGateSnapshot {
        val snapshot = VoiceGateSnapshot(
            reading = reading,
            source = source,
            timestamp = timestamp
        )
        return saveGateReadingIfAllowed(
            incognito = IncognitoWriteGate.isIncognito(context),
            snapshot = snapshot
        ) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_GATE, encodeGateSnapshot(snapshot))
                    .apply()
            }
        }
    }

    internal fun saveGateReadingIfAllowed(
        incognito: Boolean,
        snapshot: VoiceGateSnapshot,
        save: () -> Unit
    ): VoiceGateSnapshot {
        if (!incognito) save()
        return snapshot
    }

    fun gateReading(context: Context): VoiceGateSnapshot? {
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_GATE, null)
        }.getOrNull() ?: return null
        return decodeGateSnapshot(raw)
    }

    internal fun encodeGateSnapshot(snapshot: VoiceGateSnapshot): String = JSONObject().apply {
        put("level", snapshot.reading.level)
        put("noiseFloor", snapshot.reading.noiseFloor)
        put("threshold", snapshot.reading.threshold)
        put("voice", snapshot.reading.voice)
        put("source", snapshot.source)
        put("timestamp", snapshot.timestamp)
    }.toString()

    internal fun decodeGateSnapshot(json: String): VoiceGateSnapshot? = runCatching {
        val obj = JSONObject(json)
        VoiceGateSnapshot(
            reading = VoiceGateReading(
                level = obj.optDouble("level", 0.0),
                noiseFloor = obj.optDouble("noiseFloor", 0.0),
                threshold = obj.optDouble("threshold", 0.0),
                voice = obj.optBoolean("voice", false)
            ),
            source = obj.optString("source", ""),
            timestamp = obj.optLong("timestamp", 0L)
        )
    }.getOrNull()

    internal fun nextWakeListenStats(
        previous: WakeListenStats?,
        durationMs: Long,
        matched: Boolean,
        timestamp: Long
    ): WakeListenStats = WakeListenStats(
        attempts = (previous?.attempts ?: 0) + 1,
        lastDurationMs = durationMs.coerceAtLeast(0L),
        lastMatched = matched,
        timestamp = timestamp
    )

    /** Enregistre une tentative d'écoute du mot d'activation (sauf en mode incognito). */
    fun recordWakeListen(
        context: Context,
        durationMs: Long,
        matched: Boolean,
        timestamp: Long = System.currentTimeMillis()
    ): WakeListenStats {
        val stats = nextWakeListenStats(
            previous = wakeListenStats(context),
            durationMs = durationMs,
            matched = matched,
            timestamp = timestamp
        )
        return saveWakeListenIfAllowed(
            incognito = IncognitoWriteGate.isIncognito(context),
            stats = stats
        ) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_WAKE_STATS, encodeWakeListenStats(stats))
                    .apply()
            }
        }
    }

    internal fun saveWakeListenIfAllowed(
        incognito: Boolean,
        stats: WakeListenStats,
        save: () -> Unit
    ): WakeListenStats {
        if (!incognito) save()
        return stats
    }

    fun wakeListenStats(context: Context): WakeListenStats? {
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_WAKE_STATS, null)
        }.getOrNull() ?: return null
        return decodeWakeListenStats(raw)
    }

    internal fun encodeWakeListenStats(stats: WakeListenStats): String = JSONObject().apply {
        put("attempts", stats.attempts)
        put("lastDurationMs", stats.lastDurationMs)
        put("lastMatched", stats.lastMatched)
        put("timestamp", stats.timestamp)
    }.toString()

    internal fun decodeWakeListenStats(json: String): WakeListenStats? = runCatching {
        val obj = JSONObject(json)
        WakeListenStats(
            attempts = obj.optInt("attempts", 0).coerceAtLeast(0),
            lastDurationMs = obj.optLong("lastDurationMs", 0L).coerceAtLeast(0L),
            lastMatched = obj.optBoolean("lastMatched", false),
            timestamp = obj.optLong("timestamp", 0L)
        )
    }.getOrNull()

    fun formatDurationMs(durationMs: Long): String {
        val safe = durationMs.coerceAtLeast(0L)
        return if (safe < 1_000L) "$safe ms" else String.format(Locale.US, "%.1f s", safe / 1000.0)
    }

    fun wakePartials(context: Context): List<WakePartial> {
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_WAKE_PARTIALS, null)
        }.getOrNull() ?: return emptyList()
        return decodeWakePartials(raw)
    }

    internal fun appendWakePartial(
        current: List<WakePartial>,
        text: String,
        matched: Boolean,
        timestamp: Long,
        max: Int = MAX_WAKE_PARTIALS
    ): List<WakePartial> {
        val clean = text.trim()
        if (clean.isEmpty()) return current
        val last = current.lastOrNull()
        if (last != null && last.text == clean) {
            if (last.matched == matched) return current
            return current.dropLast(1) + last.copy(matched = matched, timestamp = timestamp)
        }
        return (current + WakePartial(clean, matched, timestamp)).takeLast(max.coerceAtLeast(1))
    }

    internal fun encodeWakePartials(entries: List<WakePartial>): String = JSONArray().apply {
        entries.forEach { entry ->
            put(JSONObject().apply {
                put("text", entry.text)
                put("matched", entry.matched)
                put("timestamp", entry.timestamp)
            })
        }
    }.toString()

    internal fun decodeWakePartials(json: String): List<WakePartial> = runCatching {
        val array = JSONArray(json)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val text = obj.optString("text", "").trim()
                if (text.isEmpty()) continue
                add(
                    WakePartial(
                        text = text,
                        matched = obj.optBoolean("matched", false),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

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
        record: VoiceDiagnosticRecord?,
        engineLabel: String = "",
        languageLabel: String = "",
        sourceLabel: String = "",
        dateLabel: String = "",
        wakePartials: List<WakePartial> = emptyList(),
        gateSnapshot: VoiceGateSnapshot? = null,
        gateSourceLabel: String = "",
        wakeListen: WakeListenStats? = null
    ): String = buildString {
        appendLine("Diagnostic vocal Orhun")
        if (record == null) {
            appendLine("Aucun diagnostic vocal complet enregistré pour le moment.")
        } else {
            val engine = engineLabel.trim().ifBlank {
                listOf(record.engine, record.modelName)
                    .filter { it.isNotBlank() }
                    .joinToString(" (")
                    .let { if (record.modelName.isNotBlank() && record.engine.isNotBlank()) "$it)" else it }
            }.ifBlank { "—" }
            val language = languageLabel.trim().ifBlank {
                record.modelLanguage.ifBlank { "—" }
            }
            val source = sourceLabel.trim().ifBlank {
                record.source.ifBlank { "—" }
            }
            val date = dateLabel.trim().ifBlank { record.timestamp.toString() }
            val error = record.error.trim().ifBlank { "aucune" }
            appendLine("Texte brut reconnu : ${record.rawText.ifBlank { "(vide)" }}")
            appendLine("Moteur utilisé : $engine")
            appendLine("Langue du modèle : $language")
            appendLine("Origine : $source")
            appendLine("Date : $date")
            appendLine("Erreur : $error")
        }
        val showWakeText = record != null || wakePartials.isNotEmpty()
        if (showWakeText) {
            if (record == null) appendLine()
            val latestPartial = wakePartials.lastOrNull()
            val latestText = latestPartial?.text?.trim().orEmpty().ifBlank { "aucun" }
            val latestState = when {
                latestPartial == null -> ""
                latestPartial.matched -> " (mot reconnu)"
                else -> " (mot non reconnu)"
            }
            appendLine("Dernier texte entendu par le mot d'activation : $latestText$latestState")
        }
        if (gateSnapshot != null) {
            val reading = gateSnapshot.reading
            val gateSource = gateSourceLabel.trim().ifBlank {
                gateSnapshot.source.ifBlank { "—" }
            }
            appendLine()
            appendLine("Niveau sonore et seuil adaptatif :")
            appendLine("- Niveau mesuré : ${Math.round(reading.level)}")
            appendLine("- Bruit de fond estimé : ${Math.round(reading.noiseFloor)}")
            appendLine("- Seuil adaptatif : ${Math.round(reading.threshold)}")
            appendLine("- Voix détectée : ${if (reading.voice) "oui" else "non"}")
            appendLine("- Source : $gateSource")
            if (!reading.voice) {
                appendLine("- Sous le seuil : une voix faible n'est pas détectée.")
            }
        }
        if (wakeListen != null) {
            appendLine()
            appendLine("Écoute du mot d'activation :")
            appendLine("- Tentatives d'écoute : ${wakeListen.attempts}")
            appendLine("- Dernière durée d'écoute : ${formatDurationMs(wakeListen.lastDurationMs)}")
        }
        if (record != null || wakePartials.isNotEmpty()) {
            appendLine()
            appendLine("Partiels du mot d'activation :")
            if (wakePartials.isEmpty()) {
                appendLine("- aucun")
            } else {
                wakePartials.forEach { entry ->
                    val suffix = if (entry.matched) " (mot reconnu)" else ""
                    appendLine("- ${entry.text}$suffix")
                }
            }
        }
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
