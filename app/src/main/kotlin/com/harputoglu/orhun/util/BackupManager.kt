package com.harputoglu.orhun.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.AppPermissionEntity
import com.harputoglu.orhun.data.local.entity.ContactCorrectionEntity
import com.harputoglu.orhun.data.local.entity.CustomCommandEntity
import com.harputoglu.orhun.data.local.entity.DocumentEntity
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.entity.ScenarioEntity
import com.harputoglu.orhun.data.local.entity.StyleSampleEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.receiver.ExportReceiver
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Sauvegarde et restauration locales (ZIP ou fichier chiffré AES-256-GCM).
 * Les données restent sur l'appareil : Download/Orhun.
 */
object BackupManager {

    data class ImportResult(
        val ok: Boolean,
        val notes: Int = 0,
        val documents: Int = 0,
        val commands: Int = 0,
        val scenarios: Int = 0,
        val styleSamples: Int = 0,
        val message: String = "",
        val settingsApplied: Int = 0,
        val corrections: Int = 0,
        val preferredApps: Int = 0
    )

    /** Sauvegarde prête à être écrite ou partagée (ZIP clair ou fichier .orhun chiffré). */
    data class BackupFile(
        val name: String,
        val mimeType: String,
        val bytes: ByteArray
    )

    suspend fun buildZip(context: Context): ByteArray {
        val db = OrhunApp.database
        val notes = runCatching { db.noteDao().getActiveNotes().first() }.getOrDefault(emptyList()) +
            runCatching { db.noteDao().getArchivedNotes().first() }.getOrDefault(emptyList())
        val documents = runCatching { db.documentDao().getAllDocuments().first() }.getOrDefault(emptyList())
        val commands = runCatching { db.customCommandDao().getAll() }.getOrDefault(emptyList())
        val scenarios = runCatching { db.scenarioDao().getAll() }.getOrDefault(emptyList())
        val samples = runCatching { db.styleSampleDao().getAllRows() }.getOrDefault(emptyList())
        val chats = runCatching { db.chatDao().getAllChats().first() }.getOrDefault(emptyList())
        val logs = runCatching { db.actionLogDao().getRecent(5000) }.getOrDefault(emptyList())
        val permissions = runCatching { db.appPermissionDao().getAllRows() }.getOrDefault(emptyList())
        val corrections = runCatching { db.contactCorrectionDao().getAllCorrections().first() }.getOrDefault(emptyList())
        val translations = runCatching { db.translationHistoryDao().getRecent(5000) }.getOrDefault(emptyList())
        val prefs = UserPreferences(context.applicationContext)
        val settingsMap = runCatching { ExportSettings.collect(prefs) }.getOrDefault(emptyMap())
        val preferredJson = runCatching { ExportSettings.encodePreferredApps(prefs) }.getOrNull()
        val correctionsJson = ExportSettings.encodeCorrections(
            corrections.map {
                ExportSettings.BackupCorrection(it.queryKey, it.contactId, it.contactName, it.timestamp)
            }
        )
        val voiceJson = runCatching { ExportSettings.encodeVoiceProfiles(context) }.getOrNull()

        val statistics = JSONObject()
            .put("generatedAt", System.currentTimeMillis())
            .put("notes", notes.size)
            .put("documents", documents.size)
            .put("chats", chats.size)
            .put("commands", commands.size)
            .put("scenarios", scenarios.size)
            .put("styleSamples", samples.size)
            .put("actionLogs", logs.size)
            .put("appPermissions", permissions.size)
            .put("contactCorrections", corrections.size)
            .put("translations", translations.size)
            .put("settings", settingsMap.size)
            .put("preferredApps", 3)
            .put("voiceProfiles", runCatching { VoiceProfileStore.list(context).size }.getOrDefault(0))
        val notesCsv = buildString {
            appendLine("title,content,category,tags,isPinned,isArchived,updatedAt")
            notes.forEach { n ->
                appendLine(csvRow(n.title, n.content, n.category, n.tags, n.isPinned.toString(), n.isArchived.toString(), n.updatedAt.toString()))
            }
        }
        val docsCsv = buildString {
            appendLine("title,content,templateId,updatedAt")
            documents.forEach { d ->
                appendLine(csvRow(d.title, d.content, d.templateId, d.updatedAt.toString()))
            }
        }
        val logsCsv = buildString {
            appendLine("timestamp,type,detail")
            logs.forEach { l -> appendLine(csvRow(l.timestamp.toString(), l.type, l.detail)) }
        }
        val translationsCsv = buildString {
            appendLine("sourceLang,targetLang,sourceText,translatedText,favorite,createdAt")
            translations.forEach { t ->
                appendLine(csvRow(t.sourceLang, t.targetLang, t.sourceText, t.translatedText, t.favorite.toString(), t.createdAt.toString()))
            }
        }

        val notesJson = JSONArray()
        notes.forEach { n ->
            notesJson.put(
                JSONObject()
                    .put("title", n.title).put("content", n.content)
                    .put("timestamp", n.timestamp).put("updatedAt", n.updatedAt)
                    .put("category", n.category).put("tags", n.tags)
                    .put("isPinned", n.isPinned).put("isArchived", n.isArchived)
                    .put("deletedAt", n.deletedAt ?: JSONObject.NULL).put("hasInk", n.hasInk)
            )
        }
        val docsJson = JSONArray()
        documents.forEach { d ->
            docsJson.put(
                JSONObject().put("title", d.title).put("content", d.content)
                    .put("templateId", d.templateId).put("createdAt", d.createdAt).put("updatedAt", d.updatedAt)
                    .put("writerNotice", d.writerNotice)
            )
        }
        val commandsJson = JSONArray()
        commands.forEach { c ->
            commandsJson.put(
                JSONObject().put("phrase", c.phrase).put("action", c.action)
                    .put("category", c.category).put("enabled", c.enabled)
            )
        }
        val scenariosJson = JSONArray()
        scenarios.forEach { s ->
            scenariosJson.put(
                JSONObject().put("name", s.name).put("conditionType", s.conditionType)
                    .put("conditionValue", s.conditionValue).put("actionType", s.actionType)
                    .put("actionValue", s.actionValue).put("enabled", s.enabled)
            )
        }
        val samplesJson = JSONArray()
        samples.forEach { s ->
            samplesJson.put(
                JSONObject().put("text", s.text).put("source", s.source)
                    .put("createdAt", s.createdAt).put("profileId", s.profileId)
            )
        }
        val permissionsJson = JSONArray()
        permissions.forEach { p ->
            permissionsJson.put(
                JSONObject().put("profileId", p.profileId).put("packageName", p.packageName)
                    .put("label", p.label).put("decision", p.decision).put("decidedAt", p.decidedAt)
            )
        }
        val chatsJson = JSONArray()
        chats.forEach { c ->
            chatsJson.put(
                JSONObject().put("sender", c.sender).put("message", c.message)
                    .put("timestamp", c.timestamp).put("isOffline", c.isOffline)
            )
        }
        val styleRaw = StyleStore.currentJson(context).orEmpty()

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put(
                "manifest.json",
                JSONObject()
                    .put("format", 1)
                    .put("createdAt", System.currentTimeMillis())
                    .put("features", JSONArray(listOf("settings", "preferred_apps", "contact_corrections", "voice_profiles")))
                    .toString()
            )
            put(ExportSettings.FILE_SETTINGS, ExportSettings.toJson(settingsMap))
            if (preferredJson != null) put(ExportSettings.FILE_PREFERRED_APPS, preferredJson)
            put(ExportSettings.FILE_CORRECTIONS, correctionsJson)
            if (voiceJson != null) put(ExportSettings.FILE_VOICE_PROFILES, voiceJson)
            put("notes.json", notesJson.toString())
            put("documents.json", docsJson.toString())
            put("commands.json", commandsJson.toString())
            put("scenarios.json", scenariosJson.toString())
            put("samples.json", samplesJson.toString())
            put("permissions.json", permissionsJson.toString())
            put("chats.json", chatsJson.toString())
            put("statistics.json", statistics.toString(2))
            put("notes.csv", notesCsv)
            put("documents.csv", docsCsv)
            put("action_log.csv", logsCsv)
            put("translations.csv", translationsCsv)
            if (styleRaw.isNotBlank()) put("style.json", styleRaw)
        }
        return out.toByteArray()
    }

    private fun writeToDownloads(context: Context, name: String, mime: String, bytes: ByteArray): Uri? {
        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/Orhun")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Files.getContentUri("external")
            }
            val uri = resolver.insert(collection, values) ?: return null
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            null
        }
    }

    private fun stamp(timestamp: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestamp))

    /** Nom de fichier proposé pour un export (ZIP clair ou fichier .orhun chiffré). */
    fun backupFileName(encrypted: Boolean, timestamp: Long = System.currentTimeMillis()): String =
        if (encrypted) "orhun_backup_${stamp(timestamp)}.orhun"
        else "orhun_backup_${stamp(timestamp)}.zip"

    /** Nom suggéré selon le mot de passe choisi (vide = ZIP simple). */
    fun suggestedBackupName(password: String?): String = backupFileName(!password.isNullOrBlank())

    /** Construit la sauvegarde en mémoire, prête pour un export SAF, un partage ou un cloud. */
    suspend fun buildBackupFile(context: Context, password: String?): BackupFile? {
        val app = context.applicationContext
        if (UserPreferences(app).incognito) return null
        val bytes = runCatching { buildZip(app) }.getOrNull() ?: return null
        if (password.isNullOrBlank()) {
            return BackupFile(backupFileName(encrypted = false), "application/zip", bytes)
        }
        if (password.length < 4) return null
        val encrypted = runCatching { CryptoBox.encryptBytes(bytes, password) }.getOrNull() ?: return null
        return BackupFile(backupFileName(encrypted = true), "application/octet-stream", encrypted)
    }

    /** Écrit la sauvegarde vers un URI choisi par l'utilisateur (stockage local, Drive, Nextcloud…). */
    suspend fun exportToUri(context: Context, uri: Uri, password: String?): Boolean {
        val app = context.applicationContext
        if (UserPreferences(app).incognito) return false
        val file = buildBackupFile(app, password) ?: return false
        return runCatching {
            app.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(file.bytes)
                out.flush()
            } != null
        }.getOrDefault(false)
    }

    /** Partage une sauvegarde via le sélecteur Android (applications et fournisseurs cloud installés). */
    fun shareBackupFile(context: Context, file: BackupFile): Boolean = runCatching {
        val dir = File(context.applicationContext.cacheDir, "backup_share").apply { mkdirs() }
        val out = File(dir, file.name)
        out.writeBytes(file.bytes)
        val uri = FileProvider.getUriForFile(context.applicationContext, "${context.packageName}.files", out)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = file.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, file.name).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.applicationContext.startActivity(chooser)
        true
    }.getOrDefault(false)

    /** Échappe une cellule CSV (guillemets doublés). */
    private fun csvRow(vararg cells: String): String =
        cells.joinToString(",") { cell -> "\"" + cell.replace("\"", "\"\"") + "\"" }

    /** Résumé lisible des statistiques locales (affichage ou partage). */
    suspend fun exportStatistics(context: Context): String {
        val db = OrhunApp.database
        val notes = runCatching { db.noteDao().getActiveNotes().first() }.getOrDefault(emptyList()).size +
            runCatching { db.noteDao().getArchivedNotes().first() }.getOrDefault(emptyList()).size
        val documents = runCatching { db.documentDao().getAllDocuments().first() }.getOrDefault(emptyList()).size
        val chats = runCatching { db.chatDao().getAllChats().first() }.getOrDefault(emptyList()).size
        val commands = runCatching { db.customCommandDao().getAll() }.getOrDefault(emptyList()).size
        val scenarios = runCatching { db.scenarioDao().getAll() }.getOrDefault(emptyList()).size
        val logs = runCatching { db.actionLogDao().getRecent(5000) }.getOrDefault(emptyList()).size
        val translations = runCatching { db.translationHistoryDao().getRecent(5000) }.getOrDefault(emptyList()).size
        val corrections = runCatching { db.contactCorrectionDao().getAllCorrections().first() }.getOrDefault(emptyList()).size
        val permissions = runCatching { db.appPermissionDao().getAllRows() }.getOrDefault(emptyList()).size
        val samples = runCatching { db.styleSampleDao().getAllRows() }.getOrDefault(emptyList()).size
        return buildString {
            appendLine("Orhun — statistiques locales")
            appendLine("Notes : $notes")
            appendLine("Documents : $documents")
            appendLine("Messages de chat : $chats")
            appendLine("Commandes personnalisées : $commands")
            appendLine("Scénarios : $scenarios")
            appendLine("Journal d’actions : $logs")
            appendLine("Traductions : $translations")
            appendLine("Corrections de contacts : $corrections")
            appendLine("Permissions d’applications : $permissions")
            appendLine("Échantillons de style : $samples")
        }
    }

    /**
     * Export ZIP non chiffré dans Téléchargements/Orhun.
     * Une copie est aussi écrite dans le dossier des sauvegardes choisi
     * (stockage interne ou carte SD, voir [StorageManager]).
     */
    suspend fun exportZip(context: Context): Uri? {
        if (UserPreferences(context.applicationContext).incognito) return null
        val bytes = runCatching { buildZip(context) }.getOrNull() ?: return null
        val name = backupFileName(encrypted = false)
        runCatching { StorageManager.writeExport(context, "backups", name, bytes) }
        return writeToDownloads(context, name, "application/zip", bytes)
    }

    /** Export chiffré (AES-256-GCM, mot de passe requis) dans Téléchargements/Orhun, avec copie dans le dossier des sauvegardes. */
    suspend fun exportEncrypted(context: Context, password: String): Uri? {
        if (UserPreferences(context.applicationContext).incognito) return null
        if (password.length < 4) return null
        val bytes = runCatching { buildZip(context) }.getOrNull() ?: return null
        val encrypted = runCatching { CryptoBox.encryptBytes(bytes, password) }.getOrNull() ?: return null
        val name = backupFileName(encrypted = true)
        runCatching { StorageManager.writeExport(context, "backups", name, encrypted) }
        return writeToDownloads(context, name, "application/octet-stream", encrypted)
    }

    private fun unzip(bytes: ByteArray): Map<String, String>? {
        return try {
            val map = HashMap<String, String>()
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".json")) {
                        map[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                    }
                    entry = zip.nextEntry
                }
            }
            if (map.containsKey("manifest.json")) map else null
        } catch (e: Exception) {
            null
        }
    }

    /** Restaure une sauvegarde (ZIP clair ou fichier .orhun chiffré). */
    suspend fun importBytes(context: Context, bytes: ByteArray, password: String?): ImportResult {
        if (UserPreferences(context.applicationContext).incognito) return ImportResult(false, message = "incognito")
        val files = unzip(bytes) ?: run {
            val decrypted = password?.let { CryptoBox.decryptBytes(bytes, it) } ?: return ImportResult(false, message = "bad")
            unzip(decrypted) ?: return ImportResult(false, message = "bad")
        }
        val db = OrhunApp.database
        var notesAdded = 0
        var docsAdded = 0
        var commandsAdded = 0
        var scenariosAdded = 0
        var samplesAdded = 0
        runCatching {
            val existing = (db.noteDao().getActiveNotes().first() + db.noteDao().getArchivedNotes().first() + db.noteDao().getTrashNotes().first())
                .map { it.title to it.timestamp }.toSet()
            val arr = JSONArray(files["notes.json"] ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val title = o.optString("title")
                val ts = o.optLong("timestamp")
                if ((title to ts) in existing) continue
                val deleted = if (o.isNull("deletedAt")) null else o.optLong("deletedAt")
                db.noteDao().insertNote(
                    NoteEntity(
                        title = title,
                        content = o.optString("content"),
                        timestamp = ts,
                        updatedAt = o.optLong("updatedAt", ts),
                        category = o.optString("category", "Général"),
                        tags = o.optString("tags", ""),
                        isPinned = o.optBoolean("isPinned"),
                        isArchived = o.optBoolean("isArchived"),
                        deletedAt = deleted,
                        hasInk = o.optBoolean("hasInk")
                    )
                )
                notesAdded++
            }
        }
        runCatching {
            val existing = db.documentDao().getAllDocuments().first().map { it.title to it.updatedAt }.toSet()
            val arr = JSONArray(files["documents.json"] ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val title = o.optString("title")
                val updated = o.optLong("updatedAt")
                if ((title to updated) in existing) continue
                db.documentDao().insertDocument(
                    DocumentEntity(
                        title = title,
                        content = o.optString("content"),
                        templateId = o.optString("templateId", "blank"),
                        createdAt = o.optLong("createdAt", updated),
                        updatedAt = updated,
                        writerNotice = o.optString("writerNotice", "")
                    )
                )
                docsAdded++
            }
        }
        runCatching {
            val existing = db.customCommandDao().getAll().map { it.phrase to it.action }.toSet()
            val arr = JSONArray(files["commands.json"] ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val phrase = o.optString("phrase")
                val action = o.optString("action")
                if (phrase.isBlank() || action.isBlank() || (phrase to action) in existing) continue
                db.customCommandDao().insert(
                    CustomCommandEntity(phrase = phrase, action = action, category = o.optString("category", "general"), enabled = o.optBoolean("enabled", true))
                )
                commandsAdded++
            }
        }
        runCatching {
            val existing = db.scenarioDao().getAll().map { it.name to it.actionType to it.actionValue }.toSet()
            val arr = JSONArray(files["scenarios.json"] ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val name = o.optString("name")
                val actionType = o.optString("actionType")
                val actionValue = o.optString("actionValue")
                if (name.isBlank() || (name to actionType to actionValue) in existing) continue
                db.scenarioDao().insert(
                    ScenarioEntity(
                        name = name,
                        conditionType = o.optString("conditionType", ScenarioEngine.COND_TIME),
                        conditionValue = o.optString("conditionValue"),
                        actionType = actionType,
                        actionValue = actionValue,
                        enabled = o.optBoolean("enabled", true)
                    )
                )
                scenariosAdded++
            }
        }
        val activeProfileId = UserPreferences(context.applicationContext).activeProfileId
        runCatching {
            val dao = db.styleSampleDao()
            val existing = dao.getAll(activeProfileId).map { it.text }.toSet()
            val arr = JSONArray(files["samples.json"] ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val text = o.optString("text")
                if (text.isBlank() || text in existing) continue
                dao.insert(
                    StyleSampleEntity(
                        text = text,
                        source = o.optString("source", "import"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        profileId = activeProfileId
                    )
                )
                samplesAdded++
            }
        }
        runCatching {
            val dao = db.appPermissionDao()
            val arr = JSONArray(files["permissions.json"] ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val pkg = o.optString("packageName")
                if (pkg.isBlank()) continue
                dao.upsert(
                    AppPermissionEntity(
                        profileId = activeProfileId,
                        packageName = pkg,
                        label = o.optString("label", ""),
                        decision = o.optString("decision", UserPreferences.PERMISSION_ASK),
                        decidedAt = o.optLong("decidedAt", System.currentTimeMillis())
                    )
                )
            }
        }
        files["style.json"]?.let { raw ->
            StyleAnalyzer.fromJson(raw)?.let { StyleStore.save(context, it) }
        }

        // Réglages, applications préférées, corrections de contacts et profil vocal actif.
        val prefs = UserPreferences(context.applicationContext)
        var settingsApplied = 0
        var preferredApplied = 0
        var correctionsAdded = 0
        files[ExportSettings.FILE_SETTINGS]?.let { raw ->
            ExportSettings.fromJson(raw)?.let { map ->
                settingsApplied = runCatching { ExportSettings.apply(prefs, map) }.getOrDefault(0)
            }
        }
        files[ExportSettings.FILE_PREFERRED_APPS]?.let { raw ->
            ExportSettings.decodePreferredApps(raw)?.let { selection ->
                preferredApplied = runCatching { ExportSettings.applyPreferredApps(prefs, selection) }.getOrDefault(0)
            }
        }
        files[ExportSettings.FILE_CORRECTIONS]?.let { raw ->
            val dao = db.contactCorrectionDao()
            ExportSettings.decodeCorrections(raw).forEach { c ->
                runCatching {
                    dao.upsert(
                        ContactCorrectionEntity(
                            queryKey = c.queryKey,
                            contactId = c.contactId,
                            contactName = c.contactName,
                            timestamp = c.timestamp
                        )
                    )
                    correctionsAdded++
                }
            }
        }
        files[ExportSettings.FILE_VOICE_PROFILES]?.let { raw ->
            ExportSettings.decodeActiveVoiceName(raw)?.let { active ->
                val existing = runCatching { VoiceProfileStore.list(context).any { it.name.equals(active, ignoreCase = true) } }
                    .getOrDefault(false)
                if (existing) runCatching { VoiceProfileStore.setActive(context, active) }
            }
        }
        if (settingsApplied > 0) runCatching { schedule(context, prefs) }

        val ok = notesAdded + docsAdded + commandsAdded + scenariosAdded + samplesAdded +
            settingsApplied + preferredApplied + correctionsAdded > 0 || files.containsKey("notes.json")
        return ImportResult(
            ok = ok,
            notes = notesAdded,
            documents = docsAdded,
            commands = commandsAdded,
            scenarios = scenariosAdded,
            styleSamples = samplesAdded,
            settingsApplied = settingsApplied,
            corrections = correctionsAdded,
            preferredApps = preferredApplied
        )
    }

    // --- Export planifié ---

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ExportReceiver::class.java).setAction(ExportReceiver.ACTION_SCHEDULED_EXPORT)
        return PendingIntent.getBroadcast(context, 9150, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Planifie un export ZIP automatique tous les [UserPreferences.scheduledExportDays] jours (0 = arrêt). */
    fun schedule(context: Context, prefs: UserPreferences = UserPreferences(context)) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pendingIntent(context)
        if (prefs.incognito) return
        am.cancel(pi)
        val days = prefs.scheduledExportDays
        if (days <= 0) return
        val interval = days * 24L * 60L * 60L * 1000L
        runCatching {
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + interval, interval, pi)
        }
    }

    fun ensureScheduled(context: Context) {
        runCatching { schedule(context) }
    }
}
