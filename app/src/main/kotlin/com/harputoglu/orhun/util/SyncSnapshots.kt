package com.harputoglu.orhun.util

import android.content.Context
import android.os.Build
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.ChatEntity
import com.harputoglu.orhun.data.local.entity.CustomCommandEntity
import com.harputoglu.orhun.data.local.entity.DocumentEntity
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.entity.ScenarioEntity
import com.harputoglu.orhun.data.local.entity.StyleSampleEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Données d'une note dans un instantané de synchronisation (sans identifiant local). */
data class SyncNote(
    val title: String,
    val content: String,
    val timestamp: Long,
    val updatedAt: Long,
    val category: String,
    val tags: String,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val deletedAt: Long?,
    val hasInk: Boolean
)

data class SyncDocument(
    val title: String,
    val content: String,
    val templateId: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class SyncChat(
    val sender: String,
    val message: String,
    val timestamp: Long,
    val isOffline: Boolean
)

data class SyncCommand(
    val phrase: String,
    val action: String,
    val category: String,
    val enabled: Boolean,
    val createdAt: Long
)

data class SyncScenario(
    val name: String,
    val conditionType: String,
    val conditionValue: String,
    val actionType: String,
    val actionValue: String,
    val enabled: Boolean,
    val createdAt: Long
)

data class SyncStyleSample(val text: String, val source: String, val createdAt: Long)

/**
 * Instantané JSON d'un appareil : profil actif (nom/type), réglages exportables et
 * historique local (notes, documents, chats, commandes, scénarios, échantillons de style).
 * Aucun secret n'est inclus (jeton, PIN/motif, mode incognito, profil actif).
 */
data class SyncSnapshot(
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val device: String = "",
    val profileName: String = "",
    val profileKind: String = "main",
    val settings: Map<String, String> = emptyMap(),
    val notes: List<SyncNote> = emptyList(),
    val documents: List<SyncDocument> = emptyList(),
    val chats: List<SyncChat> = emptyList(),
    val commands: List<SyncCommand> = emptyList(),
    val scenarios: List<SyncScenario> = emptyList(),
    val styleSamples: List<SyncStyleSample> = emptyList()
) {
    val totalItems: Int
        get() = notes.size + documents.size + chats.size + commands.size + scenarios.size +
            styleSamples.size + if (settings.isNotEmpty()) 1 else 0
}

data class MergeResult(
    val ok: Boolean = true,
    val notes: Int = 0,
    val documents: Int = 0,
    val chats: Int = 0,
    val commands: Int = 0,
    val scenarios: Int = 0,
    val styleSamples: Int = 0,
    val settingsApplied: Int = 0,
    val message: String = ""
) {
    val total: Int
        get() = notes + documents + chats + commands + scenarios + styleSamples
}

/**
 * Construction, encodage, fusion et échange des instantanés de synchronisation.
 * 100 % local : le transport reste sur le réseau Wi-Fi de l'utilisateur.
 */
object SyncSnapshots {

    const val MAX_ITEMS = 5000
    const val MAX_PAYLOAD_BYTES = 6 * 1024 * 1024
    const val MAX_DECOMPRESSED_BYTES = 12 * 1024 * 1024
    const val ENCRYPTED_PREFIX = "ORHUN_ENC1:"
    private const val SETTINGS_KEY = "sync_accept_settings"
    private const val SYNC_KEY_DOMAIN = "orhun-sync-v1:"

    // ----- Encodage GZIP + Base64, puis chiffrement AES-256-GCM -----

    /** Ancien format en clair (GZIP+Base64), conservé pour la compatibilité. */
    fun encodePayload(snapshot: SyncSnapshot): String {
        val json = toJson(snapshot).toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(json) }
        return Base64.getEncoder().encodeToString(out.toByteArray())
    }

    /** Instantané chiffré avec une clé dérivée du jeton partagé (AES-256-GCM). */
    fun encodeEncryptedPayload(snapshot: SyncSnapshot, token: String): String {
        require(SyncProtocol.isValidToken(token)) { "jeton de synchronisation invalide" }
        val encrypted = CryptoBox.encryptText(encodePayload(snapshot), SYNC_KEY_DOMAIN + token)
        return ENCRYPTED_PREFIX + encrypted
    }

    /**
     * Décode un instantané chiffré (si le préfixe est présent et le jeton fourni)
     * ou un ancien instantané en clair. Retourne null si le jeton est faux, si les
     * données sont abîmées ou si la taille dépasse les limites.
     */
    fun decodePayload(payload: String, token: String? = null): SyncSnapshot? = runCatching {
        val trimmed = payload.trim()
        if (trimmed.isEmpty() || trimmed.length > SyncProtocol.MAX_DATA_CHARS) return@runCatching null
        val clear = if (trimmed.startsWith(ENCRYPTED_PREFIX)) {
            if (token.isNullOrEmpty()) return@runCatching null
            CryptoBox.decryptText(trimmed.removePrefix(ENCRYPTED_PREFIX), SYNC_KEY_DOMAIN + token)
                ?: return@runCatching null
        } else {
            trimmed
        }
        val raw = Base64.getDecoder().decode(clear)
        if (raw.isEmpty() || raw.size > MAX_PAYLOAD_BYTES) return@runCatching null
        val text = readLimited(GZIPInputStream(ByteArrayInputStream(raw)), MAX_DECOMPRESSED_BYTES)
            ?: return@runCatching null
        fromJson(text)
    }.getOrNull()

    private fun readLimited(input: InputStream, maxBytes: Int): String? {
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                total += n
                if (total > maxBytes) return null
                out.write(buffer, 0, n)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    // ----- JSON pur -----

    fun toJson(s: SyncSnapshot): String {
        val root = JSONObject()
            .put("version", s.version)
            .put("createdAt", s.createdAt)
            .put("device", s.device)
            .put("profileName", s.profileName)
            .put("profileKind", s.profileKind)
        val settingsObj = JSONObject()
        s.settings.forEach { (k, v) -> settingsObj.put(k, v) }
        root.put("settings", settingsObj)

        val notes = JSONArray()
        s.notes.forEach { n ->
            notes.put(
                JSONObject()
                    .put("title", n.title).put("content", n.content)
                    .put("timestamp", n.timestamp).put("updatedAt", n.updatedAt)
                    .put("category", n.category).put("tags", n.tags)
                    .put("isPinned", n.isPinned).put("isArchived", n.isArchived)
                    .put("deletedAt", n.deletedAt ?: JSONObject.NULL)
                    .put("hasInk", n.hasInk)
            )
        }
        root.put("notes", notes)

        val docs = JSONArray()
        s.documents.forEach { d ->
            docs.put(
                JSONObject().put("title", d.title).put("content", d.content)
                    .put("templateId", d.templateId).put("createdAt", d.createdAt)
                    .put("updatedAt", d.updatedAt)
            )
        }
        root.put("documents", docs)

        val chats = JSONArray()
        s.chats.forEach { c ->
            chats.put(
                JSONObject().put("sender", c.sender).put("message", c.message)
                    .put("timestamp", c.timestamp).put("isOffline", c.isOffline)
            )
        }
        root.put("chats", chats)

        val commands = JSONArray()
        s.commands.forEach { c ->
            commands.put(
                JSONObject().put("phrase", c.phrase).put("action", c.action)
                    .put("category", c.category).put("enabled", c.enabled)
                    .put("createdAt", c.createdAt)
            )
        }
        root.put("commands", commands)

        val scenarios = JSONArray()
        s.scenarios.forEach { sc ->
            scenarios.put(
                JSONObject().put("name", sc.name).put("conditionType", sc.conditionType)
                    .put("conditionValue", sc.conditionValue).put("actionType", sc.actionType)
                    .put("actionValue", sc.actionValue).put("enabled", sc.enabled)
                    .put("createdAt", sc.createdAt)
            )
        }
        root.put("scenarios", scenarios)

        val samples = JSONArray()
        s.styleSamples.forEach { sample ->
            samples.put(
                JSONObject().put("text", sample.text).put("source", sample.source)
                    .put("createdAt", sample.createdAt)
            )
        }
        root.put("styleSamples", samples)
        return root.toString()
    }

    fun fromJson(json: String): SyncSnapshot? = runCatching {
        val root = JSONObject(json)
        if (root.optInt("version", 0) != 1) return@runCatching null
        val settings = LinkedHashMap<String, String>()
        root.optJSONObject("settings")?.let { obj ->
            obj.keys().forEach { key ->
                if (!obj.isNull(key)) settings[key] = obj.optString(key, "")
            }
        }
        val notes = ArrayList<SyncNote>()
        root.optJSONArray("notes")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_ITEMS)) {
                val o = arr.getJSONObject(i)
                notes.add(
                    SyncNote(
                        title = o.optString("title"),
                        content = o.optString("content"),
                        timestamp = o.optLong("timestamp"),
                        updatedAt = o.optLong("updatedAt", o.optLong("timestamp")),
                        category = o.optString("category", "Général"),
                        tags = o.optString("tags", ""),
                        isPinned = o.optBoolean("isPinned", false),
                        isArchived = o.optBoolean("isArchived", false),
                        deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"),
                        hasInk = o.optBoolean("hasInk", false)
                    )
                )
            }
        }
        val docs = ArrayList<SyncDocument>()
        root.optJSONArray("documents")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_ITEMS)) {
                val o = arr.getJSONObject(i)
                docs.add(
                    SyncDocument(
                        title = o.optString("title"),
                        content = o.optString("content"),
                        templateId = o.optString("templateId", "blank"),
                        createdAt = o.optLong("createdAt"),
                        updatedAt = o.optLong("updatedAt", o.optLong("createdAt"))
                    )
                )
            }
        }
        val chats = ArrayList<SyncChat>()
        root.optJSONArray("chats")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_ITEMS)) {
                val o = arr.getJSONObject(i)
                chats.add(
                    SyncChat(
                        sender = o.optString("sender"),
                        message = o.optString("message"),
                        timestamp = o.optLong("timestamp"),
                        isOffline = o.optBoolean("isOffline", true)
                    )
                )
            }
        }
        val commands = ArrayList<SyncCommand>()
        root.optJSONArray("commands")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_ITEMS)) {
                val o = arr.getJSONObject(i)
                commands.add(
                    SyncCommand(
                        phrase = o.optString("phrase"),
                        action = o.optString("action"),
                        category = o.optString("category", "general"),
                        enabled = o.optBoolean("enabled", true),
                        createdAt = o.optLong("createdAt")
                    )
                )
            }
        }
        val scenarios = ArrayList<SyncScenario>()
        root.optJSONArray("scenarios")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_ITEMS)) {
                val o = arr.getJSONObject(i)
                scenarios.add(
                    SyncScenario(
                        name = o.optString("name"),
                        conditionType = o.optString("conditionType"),
                        conditionValue = o.optString("conditionValue"),
                        actionType = o.optString("actionType"),
                        actionValue = o.optString("actionValue"),
                        enabled = o.optBoolean("enabled", true),
                        createdAt = o.optLong("createdAt")
                    )
                )
            }
        }
        val samples = ArrayList<SyncStyleSample>()
        root.optJSONArray("styleSamples")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_ITEMS)) {
                val o = arr.getJSONObject(i)
                samples.add(
                    SyncStyleSample(
                        text = o.optString("text"),
                        source = o.optString("source", "sync"),
                        createdAt = o.optLong("createdAt")
                    )
                )
            }
        }
        SyncSnapshot(
            version = 1,
            createdAt = root.optLong("createdAt"),
            device = root.optString("device", ""),
            profileName = root.optString("profileName", ""),
            profileKind = root.optString("profileKind", "main"),
            settings = settings,
            notes = notes,
            documents = docs,
            chats = chats,
            commands = commands,
            scenarios = scenarios,
            styleSamples = samples
        )
    }.getOrNull()

    // ----- Réglages exportables (sans secret) -----

    fun collectSettings(prefs: UserPreferences): Map<String, String> = runCatching {
        linkedMapOf(
            "ai_name" to prefs.aiName,
            "ai_personality" to prefs.aiPersonality,
            "ui_language" to prefs.uiLanguage,
            "app_theme" to prefs.appTheme,
            "ai_appellations" to prefs.aiAppellations,
            "ai_temperature" to prefs.aiTemperature.toString(),
            "ai_max_tokens" to prefs.aiMaxTokens.toString(),
            "ai_avatar" to prefs.aiAvatar,
            "preferred_message_app" to prefs.preferredMessageApp,
            "preferred_call_app" to PreferredApps.callApp(prefs),
            "preferred_file_app" to PreferredApps.fileApp(prefs),
            "internet_mode" to prefs.internetMode,
            "internet_data_limit_mb" to prefs.internetDataLimitMb.toString(),
            "confirm_before_action" to prefs.confirmBeforeAction.toString(),
            "contact_learning" to prefs.contactLearningEnabled.toString(),
            "speak_replies" to prefs.speakReplies.toString(),
            "action_log_enabled" to prefs.actionLogEnabled.toString(),
            "active_style_profile" to prefs.activeStyleProfile,
            "writer_custom_style" to prefs.writerCustomStyle,
            "translate_lang" to prefs.translateLang,
            "font_choice" to prefs.fontChoice,
            "keyboard_theme" to prefs.keyboardTheme,
            "voice_rate" to prefs.voiceRate.toString(),
            "voice_pitch" to prefs.voicePitch.toString(),
            "screen_brightness" to prefs.screenBrightness.toString(),
            "one_hand" to prefs.oneHandMode.toString(),
            "wake_word" to prefs.wakeWord,
            "wake_sensitivity" to prefs.wakeSensitivity.toString(),
            "wake_whisper_mode" to prefs.wakeWhisperMode.toString(),
            "wake_haptic" to prefs.wakeHaptic.toString(),
            "notif_translate" to prefs.notifTranslateEnabled.toString(),
            "notify_internet" to prefs.notifyInternet.toString(),
            "notify_app_control" to prefs.notifyAppControl.toString(),
            "robot_size" to prefs.robotSize,
            "robot_size_dp" to prefs.robotSizeDp.toString(),
            "robot_opacity" to prefs.robotOpacity.toString(),
            "robot_snap_edge" to prefs.robotSnapToEdge.toString()
        )
    }.getOrDefault(emptyMap())

    /** Applique uniquement des clés connues, avec validation des valeurs. Retourne le nombre appliqué. */
    fun applySettings(prefs: UserPreferences, settings: Map<String, String>): Int {
        var count = 0
        fun boolean(key: String, setter: (Boolean) -> Unit) {
            val v = settings[key]?.lowercase() ?: return
            if (v == "true" || v == "false") {
                runCatching { setter(v.toBoolean()) }.onSuccess { count++ }
            }
        }
        fun float(key: String, min: Float, max: Float, setter: (Float) -> Unit) {
            val v = settings[key]?.toFloatOrNull() ?: return
            if (v.isFinite() && v in min..max) runCatching { setter(v) }.onSuccess { count++ }
        }
        fun int(key: String, min: Int, max: Int, setter: (Int) -> Unit) {
            val v = settings[key]?.toIntOrNull() ?: return
            if (v in min..max) runCatching { setter(v) }.onSuccess { count++ }
        }
        fun text(key: String, maxLen: Int, setter: (String) -> Unit) {
            val v = settings[key] ?: return
            if (v.length <= maxLen) runCatching { setter(v) }.onSuccess { count++ }
        }
        fun choice(key: String, valid: List<String>, setter: (String) -> Unit) {
            val v = settings[key]?.trim()?.lowercase() ?: return
            if (v in valid) runCatching { setter(v) }.onSuccess { count++ }
        }

        text("ai_name", 24) { prefs.aiName = it }
        text("ai_personality", 32) { prefs.aiPersonality = it }
        text("ui_language", 16) { prefs.uiLanguage = it }
        text("app_theme", 16) { prefs.appTheme = it }
        text("ai_appellations", 200) { prefs.aiAppellations = it }
        float("ai_temperature", 0f, 2f) { prefs.aiTemperature = it }
        int("ai_max_tokens", 64, 2048) { prefs.aiMaxTokens = it }
        text("ai_avatar", 60) { prefs.aiAvatar = it }
        choice("preferred_message_app", PreferredApps.MESSAGE_APPS) { prefs.preferredMessageApp = it }
        choice("preferred_call_app", PreferredApps.CALL_APPS) { PreferredApps.setCallApp(prefs, it) }
        choice("preferred_file_app", PreferredApps.FILE_APPS) { PreferredApps.setFileApp(prefs, it) }
        text("internet_mode", 20) { prefs.internetMode = it }
        int("internet_data_limit_mb", 0, 100000) { prefs.internetDataLimitMb = it }
        boolean("confirm_before_action") { prefs.confirmBeforeAction = it }
        boolean("contact_learning") { prefs.contactLearningEnabled = it }
        boolean("speak_replies") { prefs.speakReplies = it }
        boolean("action_log_enabled") { prefs.actionLogEnabled = it }
        text("active_style_profile", 20) { prefs.activeStyleProfile = it }
        text("writer_custom_style", 500) { prefs.writerCustomStyle = it }
        text("translate_lang", 16) { prefs.translateLang = it }
        text("font_choice", 40) { prefs.fontChoice = it }
        text("keyboard_theme", 24) { prefs.keyboardTheme = it }
        float("voice_rate", 0.5f, 2f) { prefs.voiceRate = it }
        float("voice_pitch", 0.5f, 2f) { prefs.voicePitch = it }
        float("screen_brightness", 0.3f, 1f) { prefs.screenBrightness = it }
        boolean("one_hand") { prefs.oneHandMode = it }
        text("wake_word", 60) { prefs.wakeWord = it }
        float("wake_sensitivity", 0f, 1f) { prefs.wakeSensitivity = it }
        boolean("wake_whisper_mode") { prefs.wakeWhisperMode = it }
        boolean("wake_haptic") { prefs.wakeHaptic = it }
        boolean("notif_translate") { prefs.notifTranslateEnabled = it }
        boolean("notify_internet") { prefs.notifyInternet = it }
        boolean("notify_app_control") { prefs.notifyAppControl = it }
        text("robot_size", 12) { prefs.robotSize = it }
        int("robot_size_dp", 0, 160) { prefs.robotSizeDp = it }
        float("robot_opacity", 0.5f, 1f) { prefs.robotOpacity = it }
        boolean("robot_snap_edge") { prefs.robotSnapToEdge = it }
        return count
    }

    // ----- Instantané local / fusion -----

    suspend fun collect(context: Context): SyncSnapshot = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        val db = OrhunApp.database
        val pid = prefs.activeProfileId
        val profile = runCatching { db.profileDao().getById(pid) }.getOrNull()
            ?: runCatching { db.profileDao().getAll().firstOrNull { it.kind == "main" } }.getOrNull()
        val resolvedPid = profile?.id ?: pid
        val notes = runCatching {
            (db.noteDao().getActiveNotesForProfile(resolvedPid).first() +
                db.noteDao().getArchivedNotesForProfile(resolvedPid).first() +
                db.noteDao().getTrashNotesForProfile(resolvedPid).first())
                .take(MAX_ITEMS).map { n ->
                    SyncNote(
                        title = n.title, content = n.content, timestamp = n.timestamp,
                        updatedAt = n.updatedAt, category = n.category, tags = n.tags,
                        isPinned = n.isPinned, isArchived = n.isArchived,
                        deletedAt = n.deletedAt, hasInk = n.hasInk
                    )
                }
        }.getOrDefault(emptyList())
        val docs = runCatching {
            db.documentDao().getAllDocumentsForProfile(resolvedPid).first().take(MAX_ITEMS).map { d ->
                SyncDocument(d.title, d.content, d.templateId, d.createdAt, d.updatedAt)
            }
        }.getOrDefault(emptyList())
        val chats = runCatching {
            db.chatDao().getAllChatsForProfile(resolvedPid).first().take(MAX_ITEMS).map { c ->
                SyncChat(c.sender, c.message, c.timestamp, c.isOffline)
            }
        }.getOrDefault(emptyList())
        val commands = runCatching {
            db.customCommandDao().observeAllForProfile(resolvedPid).first().take(MAX_ITEMS).map { c ->
                SyncCommand(c.phrase, c.action, c.category, c.enabled, c.createdAt)
            }
        }.getOrDefault(emptyList())
        val scenarios = runCatching {
            db.scenarioDao().observeAllForProfile(resolvedPid).first().take(MAX_ITEMS).map { sc ->
                SyncScenario(sc.name, sc.conditionType, sc.conditionValue, sc.actionType, sc.actionValue, sc.enabled, sc.createdAt)
            }
        }.getOrDefault(emptyList())
        val samples = runCatching {
            db.styleSampleDao().getAll(resolvedPid).take(MAX_ITEMS).map { s ->
                SyncStyleSample(s.text, s.source, s.createdAt)
            }
        }.getOrDefault(emptyList())
        SyncSnapshot(
            device = runCatching { Build.MODEL ?: "Android" }.getOrDefault("Android"),
            profileName = profile?.name.orEmpty(),
            profileKind = profile?.kind ?: "main",
            settings = collectSettings(prefs),
            notes = notes, documents = docs, chats = chats,
            commands = commands, scenarios = scenarios, styleSamples = samples
        )
    }

    /** Fusionne [incoming] dans la base locale. Refusée en mode incognito. */
    suspend fun merge(
        context: Context,
        incoming: SyncSnapshot,
        acceptSettings: Boolean = true
    ): MergeResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (prefs.incognito) return@withContext MergeResult(ok = false, message = "incognito")
        val db = OrhunApp.database
        val profiles = runCatching { db.profileDao().getAll() }.getOrDefault(emptyList())
        val target = if (incoming.profileKind == "main") {
            profiles.firstOrNull { it.kind == "main" }
        } else {
            profiles.firstOrNull { it.name == incoming.profileName && it.kind == incoming.profileKind }
                ?: profiles.firstOrNull { it.name == incoming.profileName }
        } ?: profiles.firstOrNull { it.id == prefs.activeProfileId }
            ?: profiles.firstOrNull { it.kind == "main" }
        val pid = target?.id ?: prefs.activeProfileId
        if (pid <= 0L) return@withContext MergeResult(ok = false, message = "profil")

        var notesChanged = 0
        var docsChanged = 0
        var chatsAdded = 0
        var commandsAdded = 0
        var scenariosAdded = 0
        var samplesAdded = 0
        var settingsApplied = 0

        if (acceptSettings && incoming.settings.isNotEmpty()) {
            settingsApplied = runCatching { applySettings(prefs, incoming.settings) }.getOrDefault(0)
        }

        runCatching {
            val local = (db.noteDao().getActiveNotesForProfile(pid).first() +
                db.noteDao().getArchivedNotesForProfile(pid).first() +
                db.noteDao().getTrashNotesForProfile(pid).first())
            val byKey = local.associateBy { it.title.trim().take(200) to it.timestamp }.toMutableMap()
            incoming.notes.take(MAX_ITEMS).forEach { n ->
                if (n.title.isBlank() && n.content.isBlank()) return@forEach
                val title = n.title.take(200)
                val key = title.trim() to n.timestamp
                val existing = byKey[key]
                if (existing == null) {
                    val id = db.noteDao().insertNote(
                        NoteEntity(
                            title = title, content = n.content,
                            timestamp = n.timestamp, updatedAt = n.updatedAt,
                            category = n.category, tags = n.tags,
                            isPinned = n.isPinned, isArchived = n.isArchived,
                            deletedAt = n.deletedAt, hasInk = n.hasInk, profileId = pid
                        )
                    )
                    byKey[key] = NoteEntity(
                        id = id, title = title, content = n.content, timestamp = n.timestamp,
                        updatedAt = n.updatedAt, category = n.category, tags = n.tags,
                        isPinned = n.isPinned, isArchived = n.isArchived,
                        deletedAt = n.deletedAt, hasInk = n.hasInk, profileId = pid
                    )
                    notesChanged++
                } else {
                    val localFp = SyncMergePolicy.fingerprint(
                        existing.title.trim().take(200), existing.content, existing.category,
                        existing.tags, existing.isPinned, existing.isArchived,
                        existing.deletedAt, existing.hasInk
                    )
                    val incomingFp = SyncMergePolicy.fingerprint(
                        title.trim(), n.content, n.category, n.tags,
                        n.isPinned, n.isArchived, n.deletedAt, n.hasInk
                    )
                    if (SyncMergePolicy.resolve(
                            existing.updatedAt, existing.deletedAt != null, localFp,
                            n.updatedAt, n.deletedAt != null, incomingFp
                        )
                    ) {
                        val updated = existing.copy(
                            title = title, content = n.content, updatedAt = n.updatedAt,
                            category = n.category, tags = n.tags, isPinned = n.isPinned,
                            isArchived = n.isArchived, deletedAt = n.deletedAt, hasInk = n.hasInk
                        )
                        db.noteDao().updateNote(updated)
                        byKey[key] = updated
                        notesChanged++
                    }
                }
            }
        }

        runCatching {
            val local = db.documentDao().getAllDocumentsForProfile(pid).first()
            val byKey = local.associateBy { it.title.trim().take(200) to it.createdAt }.toMutableMap()
            incoming.documents.take(MAX_ITEMS).forEach { d ->
                val title = d.title.take(200)
                val key = title.trim() to d.createdAt
                val existing = byKey[key]
                if (existing == null) {
                    val id = db.documentDao().insertDocument(
                        DocumentEntity(
                            title = title, content = d.content,
                            templateId = d.templateId, createdAt = d.createdAt,
                            updatedAt = d.updatedAt, profileId = pid
                        )
                    )
                    byKey[key] = DocumentEntity(
                        id = id, title = title, content = d.content, templateId = d.templateId,
                        createdAt = d.createdAt, updatedAt = d.updatedAt, profileId = pid
                    )
                    docsChanged++
                } else {
                    val localFp = SyncMergePolicy.fingerprint(
                        existing.title.trim().take(200), existing.content, existing.templateId
                    )
                    val incomingFp = SyncMergePolicy.fingerprint(
                        title.trim(), d.content, d.templateId
                    )
                    if (SyncMergePolicy.resolve(
                            existing.updatedAt, false, localFp,
                            d.updatedAt, false, incomingFp
                        )
                    ) {
                        val updated = existing.copy(
                            title = title, content = d.content,
                            templateId = d.templateId, updatedAt = d.updatedAt
                        )
                        db.documentDao().updateDocument(updated)
                        byKey[key] = updated
                        docsChanged++
                    }
                }
            }
        }

        runCatching {
            val local = db.chatDao().getAllChatsForProfile(pid).first()
            val keys = local.map { Triple(it.sender, it.message, it.timestamp) }.toMutableSet()
            incoming.chats.take(MAX_ITEMS).forEach { c ->
                val key = Triple(c.sender, c.message, c.timestamp)
                if (c.message.isNotBlank() && keys.add(key)) {
                    db.chatDao().insertChat(
                        ChatEntity(
                            sender = c.sender, message = c.message, timestamp = c.timestamp,
                            isOffline = c.isOffline, profileId = pid
                        )
                    )
                    chatsAdded++
                }
            }
        }

        runCatching {
            val local = db.customCommandDao().observeAllForProfile(pid).first()
            val byKey = local.associateBy { it.phrase.trim().lowercase() }.toMutableMap()
            incoming.commands.take(MAX_ITEMS).forEach { c ->
                val key = c.phrase.trim().lowercase()
                if (key.isEmpty() || c.action.isBlank()) return@forEach
                val existing = byKey[key]
                if (existing == null) {
                    val id = db.customCommandDao().insert(
                        CustomCommandEntity(
                            phrase = c.phrase, action = c.action, category = c.category,
                            enabled = c.enabled, createdAt = c.createdAt, profileId = pid
                        )
                    )
                    byKey[key] = CustomCommandEntity(
                        id = id, phrase = c.phrase, action = c.action, category = c.category,
                        enabled = c.enabled, createdAt = c.createdAt, profileId = pid
                    )
                    commandsAdded++
                } else {
                    val localFp = SyncMergePolicy.fingerprint(
                        existing.phrase.trim().lowercase(), existing.action, existing.category, existing.enabled
                    )
                    val incomingFp = SyncMergePolicy.fingerprint(
                        key, c.action, c.category, c.enabled
                    )
                    if (SyncMergePolicy.resolve(
                            existing.createdAt, false, localFp,
                            c.createdAt, false, incomingFp
                        )
                    ) {
                        val updated = existing.copy(
                            action = c.action, category = c.category,
                            enabled = c.enabled, createdAt = c.createdAt
                        )
                        db.customCommandDao().update(updated)
                        byKey[key] = updated
                        commandsAdded++
                    }
                }
            }
        }

        runCatching {
            val local = db.scenarioDao().observeAllForProfile(pid).first()
            val byKey = local.associateBy {
                listOf(it.name, it.conditionType, it.conditionValue, it.actionType, it.actionValue)
            }.toMutableMap()
            incoming.scenarios.take(MAX_ITEMS).forEach { sc ->
                if (sc.name.isBlank()) return@forEach
                val key = listOf(sc.name, sc.conditionType, sc.conditionValue, sc.actionType, sc.actionValue)
                val existing = byKey[key]
                if (existing == null) {
                    val id = db.scenarioDao().insert(
                        ScenarioEntity(
                            name = sc.name, conditionType = sc.conditionType,
                            conditionValue = sc.conditionValue, actionType = sc.actionType,
                            actionValue = sc.actionValue, enabled = sc.enabled,
                            createdAt = sc.createdAt, profileId = pid
                        )
                    )
                    byKey[key] = ScenarioEntity(
                        id = id, name = sc.name, conditionType = sc.conditionType,
                        conditionValue = sc.conditionValue, actionType = sc.actionType,
                        actionValue = sc.actionValue, enabled = sc.enabled,
                        createdAt = sc.createdAt, profileId = pid
                    )
                    scenariosAdded++
                } else {
                    val localFp = SyncMergePolicy.fingerprint(
                        existing.name, existing.conditionType, existing.conditionValue,
                        existing.actionType, existing.actionValue, existing.enabled
                    )
                    val incomingFp = SyncMergePolicy.fingerprint(
                        sc.name, sc.conditionType, sc.conditionValue,
                        sc.actionType, sc.actionValue, sc.enabled
                    )
                    if (SyncMergePolicy.resolve(
                            existing.createdAt, false, localFp,
                            sc.createdAt, false, incomingFp
                        )
                    ) {
                        val updated = existing.copy(enabled = sc.enabled, createdAt = sc.createdAt)
                        db.scenarioDao().update(updated)
                        byKey[key] = updated
                        scenariosAdded++
                    }
                }
            }
        }

        runCatching {
            val local = db.styleSampleDao().getAll(pid)
            val keys = local.map { it.text to it.createdAt }.toMutableSet()
            incoming.styleSamples.take(MAX_ITEMS).forEach { s ->
                val key = s.text to s.createdAt
                if (s.text.isNotBlank() && keys.add(key)) {
                    db.styleSampleDao().insert(
                        StyleSampleEntity(
                            text = s.text, source = s.source,
                            createdAt = s.createdAt, profileId = pid
                        )
                    )
                    samplesAdded++
                }
            }
        }

        MergeResult(
            ok = true,
            notes = notesChanged,
            documents = docsChanged,
            chats = chatsAdded,
            commands = commandsAdded,
            scenarios = scenariosAdded,
            styleSamples = samplesAdded,
            settingsApplied = settingsApplied
        )
    }

    /** True si l'utilisateur accepte les réglages reçus (réglage local UI). */
    fun acceptSettings(context: Context): Boolean =
        context.applicationContext.getSharedPreferences("orhun_prefs", Context.MODE_PRIVATE)
            .getBoolean(SETTINGS_KEY, true)

    fun setAcceptSettings(context: Context, accept: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences("orhun_prefs", Context.MODE_PRIVATE)
        if (UserPreferences(context.applicationContext).incognito) return
        prefs.edit().putBoolean(SETTINGS_KEY, accept).apply()
    }
}

/** Échange avec un pair découvert : envoi de l'instantané local, fusion de la réponse. */
object SyncClient {

    data class ExchangeResult(
        val ok: Boolean,
        val merge: MergeResult = MergeResult(),
        val remoteDevice: String = "",
        val message: String = ""
    )

    suspend fun exchange(
        context: Context,
        host: String,
        port: Int,
        acceptSettings: Boolean = true,
        timeoutMs: Int = 15_000
    ): ExchangeResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (prefs.incognito) return@withContext ExchangeResult(false, message = "incognito")
        val syncToken = prefs.syncToken
        if (!SyncProtocol.isValidToken(syncToken)) {
            return@withContext ExchangeResult(false, message = "jeton invalide")
        }
        val local = runCatching { SyncSnapshots.collect(app) }.getOrNull()
            ?: return@withContext ExchangeResult(false, message = "snapshot")
        val request = runCatching {
            val payload = SyncSnapshots.encodeEncryptedPayload(local, syncToken)
            SyncProtocol.encodeAuthenticated(syncToken, SyncProtocol.CMD_SYNC_EXCHANGE, payload)
        }.getOrNull() ?: return@withContext ExchangeResult(false, message = "instantané")
        var socket: Socket? = null
        try {
            socket = Socket()
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs
            val writer = java.io.BufferedWriter(
                java.io.OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
            )
            writer.write(request.raw)
            writer.write("\n")
            writer.flush()
            val reader = java.io.BufferedReader(
                java.io.InputStreamReader(socket.getInputStream(), Charsets.UTF_8)
            )
            val line = SyncProtocol.readLine(reader)
            if (line.isNullOrBlank()) {
                return@withContext ExchangeResult(
                    false,
                    message = "aucune réponse : mettez à jour l'autre appareil ou vérifiez le jeton"
                )
            }
            val verified = SyncProtocol.verifyFrame(
                line,
                syncToken,
                role = "response",
                expectedCommand = SyncProtocol.CMD_SYNC_SNAPSHOT,
                requestNonce = request.nonce
            )
            if (verified == null) {
                return@withContext ExchangeResult(false, message = "réponse invalide ou jeton différent")
            }
            val remote = SyncSnapshots.decodePayload(verified.message.data, syncToken)
                ?: return@withContext ExchangeResult(false, message = "instantané invalide")
            val merge = SyncSnapshots.merge(app, remote, acceptSettings)
            ExchangeResult(ok = merge.ok, merge = merge, remoteDevice = remote.device, message = merge.message)
        } catch (e: Exception) {
            ExchangeResult(false, message = e.message ?: "erreur réseau")
        } finally {
            runCatching { socket?.close() }
        }
    }
}
