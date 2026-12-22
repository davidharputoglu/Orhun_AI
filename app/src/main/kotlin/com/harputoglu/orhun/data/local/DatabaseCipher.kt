package com.harputoglu.orhun.data.local

import android.content.Context
import android.util.Log
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Chiffrement complet de la base Room avec SQLCipher (AES-256).
 *
 * Séquence au démarrage :
 * 1. charge la bibliothèque native SQLCipher et récupère la clé maîtresse protégée par Keystore ;
 * 2. si une base SQLite en clair existe (ancienne version), la migre sans perte vers SQLCipher
 *    via ATTACH + sqlcipher_export, en conservant une sauvegarde .bak ;
 * 3. si la base chiffrée ne s'ouvre plus (clé perdue ou fichier corrompu), elle est déplacée
 *    sous un nom de quarantaine au lieu d'être supprimée, puis une base chiffrée neuve est créée ;
 * 4. fournit la fabrique SQLCipher à Room.
 *
 * Aucune clé n'est journalisée.
 */
object DatabaseCipher {

    const val DB_NAME = "orhun_db"
    /** Préfixe des bases SQLCipher séparées par profil : orhun_db_p<profileId>. */
    const val PROFILE_DB_PREFIX = "${DB_NAME}_p"
    private const val NATIVE_LIBRARY = "sqlcipher"
    private const val TAG = "OrhunDbCipher"
    private val nativeLoaded = AtomicBoolean(false)

    data class PreparedDatabase(
        val key: ByteArray,
        val encrypted: Boolean,
        val migratedFromPlaintext: Boolean,
        val recoveredFromUnreadable: Boolean,
        val nativeAvailable: Boolean
    )

    fun ensureNativeLibrary(): Boolean {
        if (nativeLoaded.get()) return true
        return runCatching {
            System.loadLibrary(NATIVE_LIBRARY)
            nativeLoaded.set(true)
            true
        }.getOrElse { e ->
            Log.e(TAG, "Bibliothèque SQLCipher indisponible", e)
            false
        }
    }

    /** Fabrique Room SQLCipher, ou null si la bibliothèque native n'a pas pu être chargée. */
    fun createFactory(key: ByteArray): SupportOpenHelperFactory? {
        if (!ensureNativeLibrary()) return null
        if (!DatabaseKeyManager.isValidKey(key)) return null
        return SupportOpenHelperFactory(key)
    }

    /** Fichier de l'ancienne base unique (interne), conservé pour la migration et le repli. */
    fun databaseFile(context: Context): File =
        context.applicationContext.getDatabasePath(DB_NAME)

    /** Nom de la base chiffrée propre au profil [profileId]. */
    fun profileDbName(profileId: Long): String = "$PROFILE_DB_PREFIX$profileId"

    /** Extrait l'identifiant de profil d'un nom de base, ou null si ce n'est pas une base de profil. */
    fun profileIdFromDbName(name: String): Long? =
        name.removePrefix(PROFILE_DB_PREFIX).takeIf { name.startsWith(PROFILE_DB_PREFIX) }
            ?.toLongOrNull()?.takeIf { it > 0L }

    /** Fichier de base [name] dans l'emplacement actif (interne ou carte SD). */
    fun fileFor(context: Context, name: String): File =
        DatabaseLocation.databaseFile(context, name)

    /** Lit les 16 premiers octets et dit si c'est une base SQLite non chiffrée. */
    fun isPlaintextDatabase(file: File): Boolean {
        if (!file.isFile || file.length() < 16L) return false
        val header = ByteArray(16)
        return runCatching {
            file.inputStream().use { input ->
                var read = 0
                while (read < header.size) {
                    val n = input.read(header, read, header.size - read)
                    if (n <= 0) break
                    read += n
                }
                read == header.size && DatabaseKeyManager.isPlaintextSqliteHeader(header)
            }
        }.getOrDefault(false)
    }

    /** Vérifie qu'une base SQLCipher s'ouvre avec [key] et contient un schéma lisible. */
    fun verifyEncrypted(file: File, key: ByteArray): Boolean {
        if (!file.isFile || !ensureNativeLibrary() || !DatabaseKeyManager.isValidKey(key)) return false
        return runCatching {
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                key,
                null,
                SQLiteDatabase.OPEN_READONLY,
                null
            )
            try {
                db.rawQuery("SELECT count(*) FROM sqlite_master", null)?.use { cursor ->
                    cursor.moveToFirst()
                    cursor.getLong(0) >= 0L
                } ?: false
            } finally {
                db.close()
            }
        }.getOrDefault(false)
    }

    /**
     * Prépare la base chiffrée distincte du profil [profileId] (fichier orhun_db_p<id>,
     * clé AES-256 propre au profil). Migre une base en clair, met en quarantaine un fichier
     * illisible sans le supprimer. Ne lève jamais d'exception vers l'application.
     */
    fun prepareProfile(context: Context, profileId: Long): PreparedDatabase {
        val app = context.applicationContext
        val dbName = profileDbName(profileId)
        val dbFile = fileFor(app, dbName)

        if (!ensureNativeLibrary()) {
            DatabaseKeyManager.setWarning(app, DatabaseKeyManager.WARNING_KEYSTORE_UNAVAILABLE)
            return PreparedDatabase(
                key = DatabaseKeyManager.randomKey(),
                encrypted = false,
                migratedFromPlaintext = false,
                recoveredFromUnreadable = false,
                nativeAvailable = false
            )
        }

        val key = DatabaseKeyManager.getOrCreateProfileKey(app, profileId)
        val regenerated = DatabaseKeyManager.consumeProfileRegeneratedFlag(app, profileId)
        var migrated = false
        var recovered = false

        if (regenerated && dbFile.exists() && !isPlaintextDatabase(dbFile) && !verifyEncrypted(dbFile, key)) {
            val moved = quarantineFile(app, dbName, "unreadable_${System.currentTimeMillis()}")
            recovered = moved != null
            DatabaseKeyManager.setWarning(app, DatabaseKeyManager.WARNING_DB_UNREADABLE)
            Log.w(TAG, "Base du profil $profileId illisible, mise en quarantaine : ${moved?.name}")
        }

        if (dbFile.exists() && isPlaintextDatabase(dbFile)) {
            val ok = runCatching { migratePlaintextToEncryptedFile(app, dbFile, dbName, key) }.getOrDefault(false)
            if (ok) {
                migrated = true
                Log.i(TAG, "Base du profil $profileId migrée vers SQLCipher (AES-256)")
            } else {
                val moved = quarantineFile(app, dbName, "plaintext_${System.currentTimeMillis()}")
                recovered = moved != null || recovered
                DatabaseKeyManager.setWarning(app, DatabaseKeyManager.WARNING_PLAINTEXT_MIGRATION_FAILED)
                Log.e(TAG, "Migration de la base en clair du profil $profileId échouée")
            }
        } else if (dbFile.exists() && !verifyEncrypted(dbFile, key)) {
            val moved = quarantineFile(app, dbName, "unreadable_${System.currentTimeMillis()}")
            recovered = moved != null || recovered
            DatabaseKeyManager.setWarning(app, DatabaseKeyManager.WARNING_DB_UNREADABLE)
            Log.w(TAG, "Base chiffrée du profil $profileId illisible, mise en quarantaine : ${moved?.name}")
        }

        return PreparedDatabase(
            key = key,
            encrypted = true,
            migratedFromPlaintext = migrated,
            recoveredFromUnreadable = recovered,
            nativeAvailable = true
        )
    }

    /**
     * Prépare l'ancienne base unique (repli ou migration) : clé maîtresse, migration éventuelle
     * depuis une base en clair, mise en quarantaine si nécessaire. Ne lève jamais d'exception.
     */
    fun prepare(context: Context): PreparedDatabase {
        val app = context.applicationContext
        val dbFile = databaseFile(app)

        if (!ensureNativeLibrary()) {
            DatabaseKeyManager.setWarning(app, DatabaseKeyManager.WARNING_KEYSTORE_UNAVAILABLE)
            return PreparedDatabase(
                key = DatabaseKeyManager.randomKey(),
                encrypted = false,
                migratedFromPlaintext = false,
                recoveredFromUnreadable = false,
                nativeAvailable = false
            )
        }

        val key = DatabaseKeyManager.getOrCreateKey(app)
        val regenerated = DatabaseKeyManager.consumeRegeneratedFlag(app)
        var migrated = false
        var recovered = false

        if (regenerated && dbFile.exists() && !isPlaintextDatabase(dbFile) && !verifyEncrypted(dbFile, key)) {
            // L'ancienne clé est perdue : on garde les fichiers de côté pour ne rien écraser.
            val moved = quarantine(app, "unreadable_${System.currentTimeMillis()}")
            recovered = moved != null
            DatabaseKeyManager.setWarning(app, DatabaseKeyManager.WARNING_DB_UNREADABLE)
            Log.w(TAG, "Ancienne base chiffrée illisible, mise en quarantaine : ${moved?.name}")
        }

        if (dbFile.exists() && isPlaintextDatabase(dbFile)) {
            val ok = runCatching { migratePlaintextToEncrypted(app, key) }.getOrDefault(false)
            if (ok) {
                migrated = true
                Log.i(TAG, "Base SQLite en clair migrée vers SQLCipher (AES-256)")
            } else {
                // La migration a échoué : on garde la base en clair de côté (aucune perte),
                // puis l'application repart sur une base chiffrée neuve.
                val moved = quarantine(app, "plaintext_${System.currentTimeMillis()}")
                recovered = moved != null || recovered
                DatabaseKeyManager.setWarning(app, DatabaseKeyManager.WARNING_PLAINTEXT_MIGRATION_FAILED)
                Log.e(TAG, "Migration de la base en clair échouée ; sauvegarde conservée : ${moved?.name}")
            }
        } else if (dbFile.exists() && !verifyEncrypted(dbFile, key)) {
            // Base illisible (corruption, clé changée hors application…) : on sauvegarde.
            val moved = quarantine(app, "unreadable_${System.currentTimeMillis()}")
            recovered = moved != null || recovered
            DatabaseKeyManager.setWarning(app, DatabaseKeyManager.WARNING_DB_UNREADABLE)
            Log.w(TAG, "Base chiffrée illisible, mise en quarantaine : ${moved?.name}")
        }

        return PreparedDatabase(
            key = key,
            encrypted = true,
            migratedFromPlaintext = migrated,
            recoveredFromUnreadable = recovered,
            nativeAvailable = true
        )
    }

    /**
     * Convertit une base SQLite en clair en base SQLCipher chiffrée avec la même clé que
     * [createFactory] (même API de mot de passe). Conserve l'ancienne base en `.bak`.
     * Retourne false sans modifier la base d'origine en cas d'échec.
     */
    fun migratePlaintextToEncrypted(context: Context, key: ByteArray): Boolean {
        val app = context.applicationContext
        return migratePlaintextToEncryptedFile(app, databaseFile(app), DB_NAME, key)
    }

    /** Convertit en base chiffrée [key] le fichier SQLite en clair [dbFile] portant [dbName]. */
    fun migratePlaintextToEncryptedFile(context: Context, dbFile: File, dbName: String, key: ByteArray): Boolean {
        if (!ensureNativeLibrary() || !DatabaseKeyManager.isValidKey(key)) return false
        val app = context.applicationContext
        if (!dbFile.isFile) return true
        if (!isPlaintextDatabase(dbFile)) return verifyEncrypted(dbFile, key)

        val parent = dbFile.parentFile ?: return false
        val tmp = File(parent, "${dbName}_enc_migrating")
        deleteWithSidecars(tmp)

        var schemaVersion = 0
        try {
            // 1) Lit la version de schéma et force l'écriture du WAL dans le fichier principal.
            val plain = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                "",
                null,
                SQLiteDatabase.OPEN_READWRITE,
                null
            )
            try {
                schemaVersion = plain.version
                runCatching {
                    plain.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)?.use { it.moveToFirst() }
                }
            } finally {
                plain.close()
            }

            // 2) Crée la nouvelle base chiffrée avec le même type de clé que SupportOpenHelperFactory.
            val encrypted = SQLiteDatabase.openOrCreateDatabase(tmp, key, null, null)
            try {
                val attach = encrypted.compileStatement("ATTACH DATABASE ? AS plaintext KEY ''")
                try {
                    attach.bindString(1, dbFile.absolutePath)
                    attach.execute()
                } finally {
                    attach.close()
                }
                encrypted.rawQuery("SELECT sqlcipher_export('main', 'plaintext')", null)?.use { cursor ->
                    cursor.moveToFirst()
                }
                encrypted.execSQL("DETACH DATABASE plaintext")
                if (schemaVersion > 0) encrypted.version = schemaVersion
            } finally {
                encrypted.close()
            }
            deleteSidecars(tmp)
        } catch (e: Exception) {
            Log.e(TAG, "Export SQLCipher impossible", e)
            deleteWithSidecars(tmp)
            return false
        }

        // 3) Vérifie que la nouvelle base est lisible avec la clé avant de toucher à l'originale.
        if (!verifyEncrypted(tmp, key)) {
            Log.e(TAG, "Vérification de la base migrée échouée")
            deleteWithSidecars(tmp)
            return false
        }

        // 4) Conserve l'ancienne base en .bak, puis remplace atomiquement le fichier principal.
        val backup = File(parent, "$dbName.bak")
        deleteWithSidecars(backup)
        if (!dbFile.renameTo(backup)) {
            deleteWithSidecars(tmp)
            return false
        }
        deleteSidecars(dbFile)
        if (!tmp.renameTo(dbFile)) {
            // Retour arrière : remet la base d'origine en place.
            backup.renameTo(dbFile)
            deleteWithSidecars(tmp)
            return false
        }
        Log.i(TAG, "Ancienne base SQLite conservée dans ${backup.name}")
        return true
    }

    /**
     * Déplace la base (et ses fichiers -wal/-shm/-journal) sous un nom de quarantaine.
     * Retourne le fichier de destination si la base principale a été déplacée.
     */
    fun quarantine(context: Context, suffix: String): File? =
        quarantineFile(context.applicationContext, databaseFile(context), DB_NAME, suffix)

    /** Met en quarantaine le fichier de base [dbName] (sans le supprimer). */
    fun quarantineFile(context: Context, dbName: String, suffix: String): File? {
        val app = context.applicationContext
        return quarantineFile(app, fileFor(app, dbName), dbName, suffix)
    }

    private fun quarantineFile(context: Context, dbFile: File, dbName: String, suffix: String): File? {
        if (!dbFile.exists()) return null
        val parent = dbFile.parentFile ?: return null
        val safeSuffix = suffix.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        val dest = File(parent, "${dbName}_$safeSuffix")
        deleteWithSidecars(dest)
        val moved = dbFile.renameTo(dest)
        if (moved) {
            copySidecars(dbFile, dest)
            deleteSidecars(dbFile)
            return dest
        }
        return null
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

    private fun copySidecars(from: File, to: File) {
        sidecars(from).forEach { src ->
            if (src.isFile) {
                runCatching { src.copyTo(File(to.absolutePath + src.name.removePrefix(from.name)), overwrite = true) }
            }
        }
    }
}
