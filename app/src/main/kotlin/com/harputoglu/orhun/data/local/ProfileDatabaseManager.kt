package com.harputoglu.orhun.data.local

import android.content.Context
import android.database.Cursor
import android.util.Log
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Bases SQLCipher séparées par profil utilisateur.
 *
 * Chaque profil possède son propre fichier chiffré (orhun_db_p<id>) et sa propre clé
 * AES-256 aléatoire, emballée séparément par Android Keystore (voir
 * [DatabaseKeyManager.getOrCreateProfileKey]). Les données d'un profil ne sont donc pas
 * déchiffrables avec la clé d'un autre profil.
 *
 * La table `profiles` (registre des profils) est recopiée dans chaque base afin que
 * ProfileStore puisse lister, créer et modifier les profils quel que soit le profil actif.
 * Le registre est synchronisé à chaque fermeture/réouverture (voir [dumpProfiles] et
 * [applyRegistryToDatabase]) : la base du profil actif fait foi.
 *
 * Migration : l'ancienne base unique `orhun_db` est répartie sans perte entre les bases de
 * chaque profil (lignes filtrées par profileId, versions rattachées aux notes/documents,
 * tables globales conservées pour le profil principal) puis conservée en `orhun_db_legacy.bak`.
 * En cas d'échec, aucune donnée n'est supprimée : l'application continue sur l'ancienne base.
 */
object ProfileDatabaseManager {

    private const val TAG = "OrhunProfileDb"
    private const val PREFS = "orhun_profile_db"
    private const val KEY_MIGRATED = "per_profile_migrated"
    private const val KEY_FALLBACK = "per_profile_fallback"
    private const val KEY_REGISTRY = "profiles_registry_json"
    private const val LEGACY_BACKUP_SUFFIX = "_legacy.bak"

    data class ProfileRow(
        val id: Long,
        val name: String,
        val kind: String,
        val aiName: String,
        val personality: String,
        val language: String,
        val theme: String,
        val wakeWord: String,
        val createdAt: Long,
        val pinHash: String,
        val patternHash: String,
        val dailyLimitMinutes: Int,
        val avatarId: String
    )

    enum class CopyRule { ALL, PROFILE, PROFILE_OR_ORPHAN_MAIN, NONE, NOTE_VERSIONS, DOC_VERSIONS }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun profileDbName(profileId: Long): String = DatabaseCipher.profileDbName(profileId)

    // ---------- Fonctions pures (testables en JVM) ----------

    /** Règle de copie d'une table lors de la répartition de l'ancienne base unique. */
    fun copyRuleFor(table: String, hasProfileId: Boolean, profileId: Long, mainId: Long): CopyRule = when (table) {
        "profiles", "room_master_table" -> CopyRule.ALL
        "note_versions" -> CopyRule.NOTE_VERSIONS
        "document_versions" -> CopyRule.DOC_VERSIONS
        else -> when {
            hasProfileId && profileId == mainId -> CopyRule.PROFILE_OR_ORPHAN_MAIN
            hasProfileId -> CopyRule.PROFILE
            profileId == mainId -> CopyRule.ALL
            else -> CopyRule.NONE
        }
    }

    fun registryToJson(rows: List<ProfileRow>): String {
        val array = JSONArray()
        rows.forEach { r ->
            array.put(
                JSONObject()
                    .put("id", r.id).put("name", r.name).put("kind", r.kind)
                    .put("aiName", r.aiName).put("personality", r.personality)
                    .put("language", r.language).put("theme", r.theme)
                    .put("wakeWord", r.wakeWord).put("createdAt", r.createdAt)
                    .put("pinHash", r.pinHash).put("patternHash", r.patternHash)
                    .put("dailyLimitMinutes", r.dailyLimitMinutes).put("avatarId", r.avatarId)
            )
        }
        return array.toString()
    }

    fun registryFromJson(raw: String?): List<ProfileRow> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val out = ArrayList<ProfileRow>(array.length())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                if (id <= 0L) continue
                out.add(
                    ProfileRow(
                        id = id,
                        name = o.optString("name", "Moi"),
                        kind = o.optString("kind", "custom"),
                        aiName = o.optString("aiName", "Orhun"),
                        personality = o.optString("personality", "friend"),
                        language = o.optString("language", "fr"),
                        theme = o.optString("theme", "system"),
                        wakeWord = o.optString("wakeWord", ""),
                        createdAt = o.optLong("createdAt", 0L),
                        pinHash = o.optString("pinHash", ""),
                        patternHash = o.optString("patternHash", ""),
                        dailyLimitMinutes = o.optInt("dailyLimitMinutes", 0),
                        avatarId = o.optString("avatarId", "robot_default")
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    // ---------- Registre des profils ----------

    fun readRegistry(context: Context): List<ProfileRow> =
        registryFromJson(prefs(context).getString(KEY_REGISTRY, null))

    fun writeRegistry(context: Context, rows: List<ProfileRow>) {
        prefs(context).edit().putString(KEY_REGISTRY, registryToJson(rows)).apply()
    }

    fun readProfilesFromDatabase(db: AppDatabase): List<ProfileRow> = runCatching {
        val cursor = db.openHelper.readableDatabase.query("SELECT * FROM profiles ORDER BY id")
        cursor.use { readProfiles(it) }
    }.getOrDefault(emptyList())

    /** Lit les profils depuis une base Room encore ouverte et met le registre à jour. */
    fun dumpProfiles(context: Context, db: AppDatabase) {
        val rows = readProfilesFromDatabase(db)
        if (rows.isNotEmpty()) writeRegistry(context, rows)
    }

    /** Remplace la table profiles de [db] par le registre [rows] (conserve tous les profils). */
    fun applyRegistryToDatabase(db: AppDatabase, rows: List<ProfileRow>) {
        if (rows.isEmpty()) return
        val sqlDb = db.openHelper.writableDatabase
        sqlDb.beginTransaction()
        try {
            sqlDb.execSQL("DELETE FROM profiles")
            rows.forEach { r ->
                val stmt = sqlDb.compileStatement(
                    "INSERT INTO `profiles` (`id`,`name`,`kind`,`aiName`,`personality`,`language`,`theme`," +
                        "`wakeWord`,`createdAt`,`pinHash`,`patternHash`,`dailyLimitMinutes`,`avatarId`) " +
                        "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                try {
                    stmt.bindLong(1, r.id)
                    stmt.bindString(2, r.name)
                    stmt.bindString(3, r.kind)
                    stmt.bindString(4, r.aiName)
                    stmt.bindString(5, r.personality)
                    stmt.bindString(6, r.language)
                    stmt.bindString(7, r.theme)
                    stmt.bindString(8, r.wakeWord)
                    stmt.bindLong(9, r.createdAt)
                    stmt.bindString(10, r.pinHash)
                    stmt.bindString(11, r.patternHash)
                    stmt.bindLong(12, r.dailyLimitMinutes.toLong())
                    stmt.bindString(13, r.avatarId)
                    stmt.executeInsert()
                } finally {
                    stmt.close()
                }
            }
            sqlDb.setTransactionSuccessful()
        } finally {
            sqlDb.endTransaction()
        }
    }

    // ---------- État de migration / repli ----------

    fun isMigrated(context: Context): Boolean = prefs(context).getBoolean(KEY_MIGRATED, false)

    fun shouldUseLegacyFallback(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FALLBACK, false)

    private fun markMigrated(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_MIGRATED, true)
            .putBoolean(KEY_FALLBACK, false)
            .apply()
    }

    private fun markFallback(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_MIGRATED, false)
            .putBoolean(KEY_FALLBACK, true)
            .apply()
    }

    /**
     * Prépare le mode multi-base au démarrage : nettoie si les préférences ont été effacées
     * (bouton « Effacer toutes mes données »), migre l'ancienne base unique si elle existe,
     * ou marque une installation neuve comme migrée. En cas d'échec de migration, l'ancienne
     * base reste intacte et l'application bascule en mode de repli (base unique).
     */
    fun prepareMigration(context: Context): String {
        val app = context.applicationContext
        handleFreshPreferences(app)
        if (shouldUseLegacyFallback(app)) return MODE_LEGACY
        if (isMigrated(app)) return MODE_PROFILE

        val legacy = findLegacyDatabase(app)
        if (legacy == null) {
            markMigrated(app)
            return MODE_PROFILE
        }
        val ok = runCatching { migrateLegacy(app, legacy) }.getOrElse { e ->
            Log.e(TAG, "Migration par profil impossible", e)
            false
        }
        if (ok) {
            markMigrated(app)
            // Sauvegarde de l'ancienne base après réussite (jamais avant).
            runCatching {
                val backup = File(legacy.parentFile, "${DatabaseCipher.DB_NAME}$LEGACY_BACKUP_SUFFIX")
                if (backup.exists()) backup.delete()
                legacy.renameTo(backup)
                deleteSidecars(legacy)
            }
            Log.i(TAG, "Base migrée vers des fichiers chiffrés séparés par profil")
            return MODE_PROFILE
        }
        markFallback(app)
        DatabaseKeyManager.setWarning(app, WARNING_PROFILE_MIGRATION_FAILED)
        Log.e(TAG, "Migration par profil échouée : repli sur la base unique")
        return MODE_LEGACY
    }

    const val MODE_PROFILE = "profile"
    const val MODE_LEGACY = "legacy"
    const val WARNING_PROFILE_MIGRATION_FAILED = "profile_migration_failed_legacy_fallback"

    /**
     * Efface toutes les bases de profil, leurs clés et le registre. À appeler par
     * DataWipeManager (bouton « Effacer toutes mes données ») pour ne laisser aucune donnée
     * d'un autre profil sur le disque.
     */
    fun wipeAllProfileStorage(context: Context) {
        val app = context.applicationContext
        runCatching {
            listProfileDbFiles(app).forEach { deleteWithSidecars(it) }
            DatabaseKeyManager.clearAllProfileKeys(app)
            runCatching {
                val backup = File(DatabaseLocation.internalDatabaseDir(app), "${DatabaseCipher.DB_NAME}$LEGACY_BACKUP_SUFFIX")
                deleteWithSidecars(backup)
            }
            prefs(app).edit().clear().apply()
        }
    }

    /** Après effacement des préférences (effacement total), supprime toutes les bases de profil. */
    private fun handleFreshPreferences(app: Context) {
        val userPrefs = UserPreferences(app).prefs
        if (userPrefs.all.isNotEmpty()) return
        wipeAllProfileStorage(app)
    }

    private fun findLegacyDatabase(app: Context): File? {
        val internal = app.getDatabasePath(DatabaseCipher.DB_NAME)
        if (internal.isFile && internal.length() > 0L) return internal
        val active = DatabaseLocation.databaseFile(app, DatabaseCipher.DB_NAME)
        if (active.isFile && active.length() > 0L) return active
        return null
    }

    // ---------- Migration de l'ancienne base unique ----------

    private fun migrateLegacy(app: Context, legacy: File): Boolean {
        val plaintext = DatabaseCipher.isPlaintextDatabase(legacy)
        // OPEN_READWRITE permet à SQLite de récupérer un éventuel WAL laissé par l'ancienne version.
        val src = if (plaintext) {
            SQLiteDatabase.openDatabase(legacy.absolutePath, "", null, SQLiteDatabase.OPEN_READWRITE, null)
        } else {
            val legacyKey = DatabaseKeyManager.getOrCreateKey(app)
            SQLiteDatabase.openDatabase(legacy.absolutePath, legacyKey, null, SQLiteDatabase.OPEN_READWRITE, null)
        }
        val created = ArrayList<File>()
        val createdIds = ArrayList<Long>()
        try {
            val profiles = readProfiles(src)
            val userPrefs = UserPreferences(app)
            val activeId = userPrefs.activeProfileId.takeIf { it > 0L } ?: 1L
            val mainId = profiles.firstOrNull { it.kind == "main" }?.id
                ?: profiles.firstOrNull()?.id
                ?: activeId
            val ids = LinkedHashSet<Long>()
            profiles.forEach { ids.add(it.id) }
            if (ids.isEmpty()) ids.add(mainId)

            val tables = readTableSql(src)
            val indexes = readIndexSql(src)
            val dir = DatabaseLocation.dataDir(app)
            dir.mkdirs()

            for (pid in ids) {
                val dbName = profileDbName(pid)
                val finalFile = File(dir, dbName)
                val tmp = File(dir, "${dbName}_migrating")
                deleteWithSidecars(tmp)
                deleteWithSidecars(finalFile)
                val key = DatabaseKeyManager.getOrCreateProfileKey(app, pid)
                created.add(tmp)
                createdIds.add(pid)
                val dst = SQLiteDatabase.openOrCreateDatabase(tmp, key, null, null)
                try {
                    dst.beginTransaction()
                    try {
                        tables.forEach { dst.execSQL(it) }
                        indexes.forEach { dst.execSQL(it) }
                        copyTables(src, dst, tables, pid, mainId)
                        dst.version = src.version
                        dst.setTransactionSuccessful()
                    } finally {
                        dst.endTransaction()
                    }
                } finally {
                    dst.close()
                }
                deleteSidecars(tmp)
                if (!DatabaseCipher.verifyEncrypted(tmp, key)) {
                    error("Base migrée illisible pour le profil $pid")
                }
                deleteWithSidecars(finalFile)
                if (!tmp.renameTo(finalFile)) error("Renommage impossible pour le profil $pid")
                created.remove(tmp)
            }

            // Le registre initial vient des profils de l'ancienne base.
            if (profiles.isNotEmpty()) writeRegistry(app, profiles)
            // Les marqueurs de clé régénérée éventuels ne doivent pas mettre en quarantaine
            // les bases qui viennent d'être créées.
            ids.forEach { DatabaseKeyManager.consumeProfileRegeneratedFlag(app, it) }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Échec migration, nettoyage des bases partielles", e)
            created.forEach { deleteWithSidecars(it) }
            createdIds.forEach { pid ->
                val dir = DatabaseLocation.dataDir(app)
                deleteWithSidecars(File(dir, profileDbName(pid)))
            }
            DatabaseKeyManager.clearProfileKeys(app, createdIds)
            return false
        } finally {
            runCatching { src.close() }
        }
    }

    private fun readTableSql(src: SQLiteDatabase): List<String> {
        val out = ArrayList<String>()
        src.rawQuery(
            "SELECT sql FROM sqlite_master WHERE type='table' AND sql IS NOT NULL " +
                "AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'",
            null
        ).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    private fun readIndexSql(src: SQLiteDatabase): List<String> {
        val out = ArrayList<String>()
        src.rawQuery(
            "SELECT sql FROM sqlite_master WHERE type='index' AND sql IS NOT NULL " +
                "AND name NOT LIKE 'sqlite_%'",
            null
        ).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    private fun copyTables(src: SQLiteDatabase, dst: SQLiteDatabase, tables: List<String>, profileId: Long, mainId: Long) {
        val names = ArrayList<String>()
        tables.forEach { sql ->
            val m = Regex("(?i)CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?[`\"\\[]?([A-Za-z0-9_]+)").find(sql)
            m?.groupValues?.getOrNull(1)?.let { names.add(it) }
        }
        // Les notes/documents avant leurs versions ; le reste dans l'ordre du schéma.
        names.sortWith(compareBy<String> {
            when (it) {
                "profiles", "room_master_table" -> 0
                "notes", "documents" -> 1
                "note_versions", "document_versions" -> 3
                else -> 2
            }
        })
        for (table in names) {
            val cols = tableColumns(src, table)
            if (cols.isEmpty()) continue
            val hasProfileId = cols.contains("profileId")
            val rule = copyRuleFor(table, hasProfileId, profileId, mainId)
            val where = when (rule) {
                CopyRule.ALL -> null
                CopyRule.NONE -> continue
                CopyRule.PROFILE -> "`profileId` = $profileId"
                CopyRule.PROFILE_OR_ORPHAN_MAIN -> "(`profileId` = $profileId OR `profileId` = 0)"
                CopyRule.NOTE_VERSIONS -> "`noteId` IN (SELECT `id` FROM `notes`)"
                CopyRule.DOC_VERSIONS -> "`documentId` IN (SELECT `id` FROM `documents`)"
            }
            copyRows(src, dst, table, cols, where)
        }
    }

    private fun tableColumns(db: SQLiteDatabase, table: String): List<String> {
        val cols = ArrayList<String>()
        runCatching {
            db.rawQuery("SELECT * FROM `$table` LIMIT 0", null).use { c ->
                for (i in 0 until c.columnCount) cols.add(c.getColumnName(i))
            }
        }
        return cols
    }

    private fun copyRows(src: SQLiteDatabase, dst: SQLiteDatabase, table: String, cols: List<String>, where: String?) {
        val select = "SELECT * FROM `$table`" + if (where.isNullOrBlank()) "" else " WHERE $where"
        val colList = cols.joinToString(",") { "`$it`" }
        val placeholders = cols.joinToString(",") { "?" }
        val insert = dst.compileStatement("INSERT INTO `$table` ($colList) VALUES ($placeholders)")
        try {
            src.rawQuery(select, null).use { c ->
                while (c.moveToNext()) {
                    insert.clearBindings()
                    for (i in 0 until c.columnCount) {
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> insert.bindNull(i + 1)
                            Cursor.FIELD_TYPE_INTEGER -> insert.bindLong(i + 1, c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> insert.bindDouble(i + 1, c.getDouble(i))
                            Cursor.FIELD_TYPE_BLOB -> insert.bindBlob(i + 1, c.getBlob(i))
                            else -> insert.bindString(i + 1, c.getString(i) ?: "")
                        }
                    }
                    insert.executeInsert()
                }
            }
        } finally {
            runCatching { insert.close() }
        }
    }

    // ---------- Lecture des profils ----------

    private fun readProfiles(src: SQLiteDatabase): List<ProfileRow> = runCatching {
        val exists = src.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type='table' AND name='profiles' LIMIT 1",
            null
        ).use { it.moveToFirst() }
        if (!exists) return@runCatching emptyList()
        src.rawQuery("SELECT * FROM `profiles` ORDER BY id", null).use { readProfiles(it) }
    }.getOrDefault(emptyList())

    private fun readProfiles(cursor: Cursor): List<ProfileRow> {
        val out = ArrayList<ProfileRow>()
        val iId = cursor.getColumnIndex("id")
        if (iId < 0) return out
        val iName = cursor.getColumnIndex("name")
        val iKind = cursor.getColumnIndex("kind")
        val iAiName = cursor.getColumnIndex("aiName")
        val iPers = cursor.getColumnIndex("personality")
        val iLang = cursor.getColumnIndex("language")
        val iTheme = cursor.getColumnIndex("theme")
        val iWake = cursor.getColumnIndex("wakeWord")
        val iCreated = cursor.getColumnIndex("createdAt")
        val iPin = cursor.getColumnIndex("pinHash")
        val iPattern = cursor.getColumnIndex("patternHash")
        val iLimit = cursor.getColumnIndex("dailyLimitMinutes")
        val iAvatar = cursor.getColumnIndex("avatarId")
        while (cursor.moveToNext()) {
            val id = cursor.getLong(iId)
            if (id <= 0L) continue
            out.add(
                ProfileRow(
                    id = id,
                    name = if (iName >= 0) cursor.getString(iName) ?: "Moi" else "Moi",
                    kind = if (iKind >= 0) cursor.getString(iKind) ?: "custom" else "custom",
                    aiName = if (iAiName >= 0) cursor.getString(iAiName) ?: "Orhun" else "Orhun",
                    personality = if (iPers >= 0) cursor.getString(iPers) ?: "friend" else "friend",
                    language = if (iLang >= 0) cursor.getString(iLang) ?: "fr" else "fr",
                    theme = if (iTheme >= 0) cursor.getString(iTheme) ?: "system" else "system",
                    wakeWord = if (iWake >= 0) cursor.getString(iWake) ?: "" else "",
                    createdAt = if (iCreated >= 0) cursor.getLong(iCreated) else System.currentTimeMillis(),
                    pinHash = if (iPin >= 0) cursor.getString(iPin) ?: "" else "",
                    patternHash = if (iPattern >= 0) cursor.getString(iPattern) ?: "" else "",
                    dailyLimitMinutes = if (iLimit >= 0) cursor.getInt(iLimit) else 0,
                    avatarId = if (iAvatar >= 0) cursor.getString(iAvatar) ?: "robot_default" else "robot_default"
                )
            )
        }
        return out
    }

    // ---------- Nettoyage des bases orphelines ----------

    private fun listProfileDbFiles(app: Context): List<File> {
        val dir = DatabaseLocation.dataDir(app)
        if (!dir.isDirectory) return emptyList()
        val regex = Regex("^${Regex.escape(DatabaseCipher.PROFILE_DB_PREFIX)}(\\d+)$")
        return dir.listFiles()?.filter { regex.matches(it.name) } ?: emptyList()
    }

    /**
     * Supprime les fichiers de base des profils qui n'existent plus (profil supprimé, invité
     * quitté). Ne touche jamais au fichier actif [keepDbName] ni aux fichiers de quarantaine.
     */
    fun pruneOrphanProfileDatabases(context: Context, validIds: Set<Long>, keepDbName: String) {
        if (validIds.isEmpty()) return
        val app = context.applicationContext
        listProfileDbFiles(app).forEach { file ->
            val id = DatabaseCipher.profileIdFromDbName(file.name) ?: return@forEach
            if (id !in validIds && file.name != keepDbName) {
                deleteWithSidecars(file)
            }
        }
    }

    private fun sidecars(file: File): List<File> =
        listOf("-wal", "-shm", "-journal").map { File(file.absolutePath + it) }

    private fun deleteSidecars(file: File) {
        sidecars(file).forEach { runCatching { it.delete() } }
    }

    private fun deleteWithSidecars(file: File) {
        runCatching { if (file.exists()) file.delete() }
        deleteSidecars(file)
    }
}
