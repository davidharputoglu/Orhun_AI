package com.harputoglu.orhun.util

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.DatabaseLocation
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Sauvegarde complète, restauration, migration et compression des données Orhun sur carte SD.
 *
 * Format d'une sauvegarde complète : ZIP (DEFLATE) contenant `manifest.json` + `data/...`.
 * Le manifeste liste chaque fichier avec sa taille et son SHA-256 ; la restauration refuse
 * une archive abîmée ou modifiée. Si un mot de passe est fourni, le ZIP est chiffré en
 * AES-256-GCM (PBKDF2-HMAC-SHA256) dans un fichier `.orhun`.
 *
 * Les fonctions sans paramètre Android sont purement JVM et testées par [StorageManagerTest].
 * Les fonctions Android passent par [withContext] et ne doivent jamais être appelées en incognito.
 */
object StorageMigration {

    const val BACKUP_FORMAT = 1
    const val PREFIX_FULL = "orhun_full"
    const val PREFIX_AUTO = "orhun_auto"
    const val SD_BACKUP_DIR = "backup"
    const val SD_APP_DATA_DIR = "app_data"
    const val MAX_BACKUP_AGE_DAYS = 30

    private const val CRYPTO_VERSION: Byte = 1
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val BUFFER_SIZE = 64 * 1024
    private const val PENDING_DIR = "pending_restore"
    private const val ROLLBACK_DIR = "restore_rollback"
    private const val PENDING_READY = ".ready"

    data class FullBackupResult(
        val ok: Boolean,
        val file: File? = null,
        val bytes: Long = 0L,
        val fileCount: Int = 0,
        val error: String = ""
    )

    data class FullBackupInfo(
        val file: File,
        val name: String,
        val sizeBytes: Long,
        val modifiedAt: Long,
        val encrypted: Boolean
    )

    data class RestoreResult(
        val ok: Boolean,
        val applied: Boolean = false,
        val pendingRestart: Boolean = false,
        val fileCount: Int = 0,
        val error: String = ""
    )

    data class MigrationResult(
        val ok: Boolean,
        val backupFile: File? = null,
        val bytesCopied: Long = 0L,
        val error: String = ""
    )

    data class CompressSummary(
        val ok: Boolean = true,
        val filesCompressed: Int = 0,
        val bytesBefore: Long = 0L,
        val bytesAfter: Long = 0L,
        val error: String = ""
    ) {
        val savedBytes: Long get() = (bytesBefore - bytesAfter).coerceAtLeast(0L)
    }

    data class ZipVerification(
        val ok: Boolean,
        val fileCount: Int = 0,
        val totalBytes: Long = 0L,
        val error: String = ""
    )

    data class ZipWriteResult(
        val ok: Boolean,
        val files: Int = 0,
        val bytes: Long = 0L,
        val error: String = ""
    )

    // ---------------------------------------------------------------------
    // Fonctions pures (testables sur JVM, sans Android)
    // ---------------------------------------------------------------------

    /** Nom horodaté d'une sauvegarde complète. */
    fun formatBackupName(timestamp: Long = System.currentTimeMillis(), encrypted: Boolean = false, prefix: String = PREFIX_FULL): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestamp))
        return "${prefix}_${stamp}.${if (encrypted) "orhun" else "zip"}"
    }

    /** Calcule le SHA-256 d'un fichier sans le charger entièrement en mémoire. */
    fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Vrai si le fichier commence par la signature ZIP « PK ». */
    fun isZipFile(file: File): Boolean = runCatching {
        FileInputStream(file).use { input ->
            val first = input.read()
            val second = input.read()
            first == 'P'.code && second == 'K'.code
        }
    }.getOrDefault(false)

    /** Vrai si le fichier porte l'en-tête de chiffrement Orhun (version 1 + sel + IV). */
    fun isEncryptedFile(file: File): Boolean = runCatching {
        FileInputStream(file).use { input ->
            val version = input.read()
            version == CRYPTO_VERSION.toInt() && input.skip(SALT_LEN.toLong() + IV_LEN.toLong()) >= 0
        }
    }.getOrDefault(false)

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun cryptStream(input: InputStream, output: OutputStream, cipher: Cipher) {
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            val data = cipher.update(buffer, 0, read)
            if (data != null && data.isNotEmpty()) output.write(data)
        }
        val tail = cipher.doFinal()
        if (tail.isNotEmpty()) output.write(tail)
    }

    /** Chiffre [input] vers [output] en AES-256-GCM avec un mot de passe. */
    fun encryptFile(input: File, output: File, password: String): Boolean = runCatching {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(deriveKey(password, salt), "AES"),
            GCMParameterSpec(TAG_BITS, iv)
        )
        FileOutputStream(output).use { out ->
            out.write(CRYPTO_VERSION.toInt())
            out.write(salt)
            out.write(iv)
            FileInputStream(input).use { inp -> cryptStream(inp, out, cipher) }
        }
        true
    }.getOrElse {
        runCatching { output.delete() }
        false
    }

    /** Déchiffre [input] vers [output]. Retourne false si le mot de passe est faux ou le fichier abîmé. */
    fun decryptFile(input: File, output: File, password: String): Boolean = runCatching {
        val header = ByteArray(1 + SALT_LEN + IV_LEN)
        FileInputStream(input).use { inp ->
            var offset = 0
            while (offset < header.size) {
                val read = inp.read(header, offset, header.size - offset)
                if (read < 0) error("En-tête incomplet")
                offset += read
            }
            if (header[0] != CRYPTO_VERSION) error("Version inconnue")
            val salt = header.copyOfRange(1, 1 + SALT_LEN)
            val iv = header.copyOfRange(1 + SALT_LEN, header.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(deriveKey(password, salt), "AES"),
                GCMParameterSpec(TAG_BITS, iv)
            )
            FileOutputStream(output).use { out -> cryptStream(inp, out, cipher) }
        }
        true
    }.getOrElse {
        runCatching { output.delete() }
        false
    }

    private fun relativeEntryPath(root: File, file: File): String {
        val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
        return rel.trimStart('/')
    }

    /** Liste récursive des fichiers d'un dossier, triée, en excluant les noms indiqués. */
    fun listFilesRecursive(root: File, skipNames: Set<String> = emptySet()): List<File> {
        if (!root.exists()) return emptyList()
        if (root.isFile) return listOf(root)
        val out = ArrayList<File>()
        root.walkTopDown().forEach { f ->
            if (f == root) return@forEach
            val relParts = f.relativeTo(root).path.split(File.separatorChar)
            if (f.isDirectory) {
                if (f.name in skipNames) return@forEach
            } else if (f.isFile) {
                val skipped = relParts.any { it in skipNames }
                if (!skipped && !f.name.endsWith(".tmp")) out.add(f)
            }
        }
        return out.sortedBy { it.absolutePath }
    }

    /**
     * Crée un ZIP avec `manifest.json` à partir de racines [(préfixe, dossier)].
     * Chaque fichier est enregistré sous `<préfixe>/<chemin relatif>`.
     * Le manifeste contient la taille et le SHA-256 de chaque fichier.
     */
    fun zipDirs(
        roots: List<Pair<String, File>>,
        outFile: File,
        skipNames: Set<String> = emptySet(),
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): ZipWriteResult {
        return runCatching {
            outFile.parentFile?.mkdirs()
            var files = 0
            var bytes = 0L
            val entries = JSONArray()
            // Compter d'abord pour afficher une progression fiable.
            val planned = roots.map { (prefix, root) ->
                prefix to listFilesRecursive(root, skipNames).map { f -> f to "$prefix/${relativeEntryPath(root, f)}" }
            }
            val total = planned.sumOf { it.second.size }
            ZipOutputStream(outFile.outputStream().buffered()).use { zip ->
                for ((_, list) in planned) {
                    for ((file, entryName) in list) {
                        if (entryName == "manifest.json") continue
                        val digest = MessageDigest.getInstance("SHA-256")
                        zip.putNextEntry(ZipEntry(entryName))
                        FileInputStream(file).use { input ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                zip.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                bytes += read
                            }
                        }
                        zip.closeEntry()
                        files++
                        val sha = digest.digest().joinToString("") { "%02x".format(it) }
                        entries.put(
                            JSONObject()
                                .put("path", entryName)
                                .put("size", file.length())
                                .put("sha256", sha)
                        )
                        onProgress(files, total)
                    }
                }
                val manifest = JSONObject()
                    .put("format", BACKUP_FORMAT)
                    .put("createdAt", System.currentTimeMillis())
                    .put("fileCount", files)
                    .put("totalBytes", bytes)
                    .put("entries", entries)
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            ZipWriteResult(true, files, bytes)
        }.getOrElse { error ->
            runCatching { outFile.delete() }
            ZipWriteResult(false, 0, 0, error.message ?: "Erreur ZIP")
        }
    }

    /** Vérifie le manifeste et les SHA-256 de chaque entrée d'un ZIP clair. */
    fun verifyZip(zipFile: File): ZipVerification {
        return runCatching {
            ZipFile(zipFile).use { zip ->
                val manifestEntry = zip.getEntry("manifest.json") ?: return ZipVerification(false, error = "manifest.json absent")
                val manifestText = zip.getInputStream(manifestEntry).use { it.readBytes().toString(Charsets.UTF_8) }
                val manifest = JSONObject(manifestText)
                if (manifest.optInt("format", 0) != BACKUP_FORMAT) {
                    return ZipVerification(false, error = "Format de sauvegarde non pris en charge")
                }
                val entries = manifest.optJSONArray("entries") ?: JSONArray()
                var count = 0
                var bytes = 0L
                for (i in 0 until entries.length()) {
                    val o = entries.getJSONObject(i)
                    val path = o.optString("path")
                    val expectedSize = o.optLong("size", -1L)
                    val expectedSha = o.optString("sha256")
                    if (path.isBlank() || path.contains("..") || path.startsWith("/")) {
                        return ZipVerification(false, error = "Chemin invalide dans le manifeste")
                    }
                    val entry = zip.getEntry(path) ?: return ZipVerification(false, error = "Fichier manquant : $path")
                    val digest = MessageDigest.getInstance("SHA-256")
                    var size = 0L
                    zip.getInputStream(entry).use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            digest.update(buffer, 0, read)
                            size += read
                        }
                    }
                    if (expectedSize >= 0 && size != expectedSize) {
                        return ZipVerification(false, error = "Taille incorrecte : $path")
                    }
                    val sha = digest.digest().joinToString("") { "%02x".format(it) }
                    if (expectedSha.isNotBlank() && sha != expectedSha) {
                        return ZipVerification(false, error = "Somme de contrôle incorrecte : $path")
                    }
                    count++
                    bytes += size
                }
                val declaredCount = manifest.optInt("fileCount", count)
                if (declaredCount != count) {
                    return ZipVerification(false, error = "Nombre de fichiers incohérent")
                }
                ZipVerification(true, count, bytes)
            }
        }.getOrElse { e -> ZipVerification(false, error = e.message ?: "Archive illisible") }
    }

    /** Extrait un ZIP clair dans [destDir] en refusant les chemins hors du dossier cible. */
    fun extractZipSafely(zipFile: File, destDir: File): Boolean = runCatching {
        destDir.mkdirs()
        val destCanonical = destDir.canonicalFile
        ZipFile(zipFile).use { zip ->
            val enumeration = zip.entries()
            while (enumeration.hasMoreElements()) {
                val entry = enumeration.nextElement()
                val name = entry.name.replace('\\', '/')
                if (entry.isDirectory || name == "manifest.json") continue
                val outFile = File(destCanonical, name)
                if (!outFile.canonicalPath.startsWith(destCanonical.path + File.separator)) {
                    error("Chemin d'archive interdit : $name")
                }
                outFile.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output, BUFFER_SIZE) }
                }
            }
        }
        true
    }.getOrElse { false }

    /** Compresse les fichiers non déjà compressés dans [dir] (ZIP vérifié, puis suppression de la source). */
    fun compressOldFilesInDir(dir: File): CompressSummary {
        if (!dir.exists() || !dir.isDirectory) return CompressSummary(ok = true)
        var count = 0
        var before = 0L
        var after = 0L
        var ok = true
        val candidates = dir.listFiles()?.filter { child ->
            child.isFile && child.length() > 0 && !child.name.endsWith(".zip", true) &&
                !child.name.endsWith(".orhun", true) && !child.name.endsWith(".gz", true) &&
                !child.name.endsWith(".tmp", true) && !child.name.endsWith(".part", true)
        }?.sortedBy { it.name } ?: emptyList()
        for (file in candidates) {
            val zipFile = File(dir, file.name + ".zip")
            if (zipFile.exists()) continue
            val tmp = File(dir, file.name + ".zip.part")
            val originalSize = file.length()
            val result = runCatching {
                ZipOutputStream(tmp.outputStream().buffered()).use { zip ->
                    zip.putNextEntry(ZipEntry(file.name))
                    FileInputStream(file).use { input -> input.copyTo(zip, BUFFER_SIZE) }
                    zip.closeEntry()
                }
                ZipFile(tmp).use { zf ->
                    val entry = zf.getEntry(file.name) ?: error("Entrée ZIP absente")
                    if (entry.size >= 0 && entry.size != file.length()) error("Taille ZIP différente")
                }
                if (!tmp.renameTo(zipFile)) {
                    tmp.copyTo(zipFile, overwrite = true)
                    tmp.delete()
                }
                if (!file.delete()) {
                    zipFile.delete()
                    error("Source non supprimée")
                }
            }
            if (result.isSuccess) {
                count++
                before += originalSize
                after += zipFile.length()
            } else {
                runCatching { tmp.delete() }
                runCatching { zipFile.delete() }
                ok = false
            }
        }
        return CompressSummary(ok, count, before, after)
    }

    /** Nombre de jours de rétention / sauvegarde automatique (0 = désactivé), borné à 0..30. */
    fun clampAutoBackupDays(days: Int): Int = days.coerceIn(0, MAX_BACKUP_AGE_DAYS)

    // ---------------------------------------------------------------------
    // Android : chemins, sauvegarde complète, restauration, migration
    // ---------------------------------------------------------------------

    private val SKIP_DIR_NAMES = setOf("emergency_backup", ".restore_staging", ".restore_rollback", PENDING_DIR)

    private fun databaseDir(app: Context): File = DatabaseLocation.dataDir(app)

    private suspend fun reopenQuietly(callback: (suspend () -> Unit)?) {
        if (callback == null) return
        try {
            callback.invoke()
        } catch (_: Exception) {
            // La base sera rouverte au prochain démarrage si le hook échoue.
        }
    }

    private fun prefsDir(app: Context): File = File(app.dataDir, "shared_prefs")

    /** Racines internes (base, préférences, fichiers) à inclure dans une migration complète. */
    private fun internalRoots(app: Context, includeFiles: Boolean = true): List<Pair<String, File>> {
        val roots = ArrayList<Pair<String, File>>()
        val dbDir = databaseDir(app)
        if (dbDir.exists()) roots.add("databases" to dbDir)
        val prefs = prefsDir(app)
        if (prefs.exists()) roots.add("shared_prefs" to prefs)
        if (includeFiles && app.filesDir.exists()) roots.add("files" to app.filesDir)
        return roots
    }

    private fun buildRootsWithOverrides(
        app: Context,
        dbOverride: File?
    ): List<Pair<String, File>> {
        val roots = ArrayList<Pair<String, File>>()
        roots.add("data/databases" to (dbOverride ?: databaseDir(app)))
        val prefs = prefsDir(app)
        if (prefs.exists()) roots.add("data/shared_prefs" to prefs)
        if (app.filesDir.exists()) roots.add("data/files" to app.filesDir)
        val sd = StorageManager.sdDir(app)
        if (sd != null) {
            for (kind in listOf("models", "vosk", "fonts", "note_images", "exports")) {
                val dir = File(sd, kind)
                if (dir.exists()) roots.add("data/sd/$kind" to dir)
            }
        }
        return roots
    }

    private fun estimateRootsBytes(roots: List<Pair<String, File>>): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        for ((_, root) in roots) {
            for (f in listFilesRecursive(root, SKIP_DIR_NAMES)) {
                count++
                bytes += f.length()
            }
        }
        return count to bytes
    }

    /**
     * Crée une copie cohérente de la base sans la fermer via `VACUUM INTO`.
     * Retourne null si l'opération n'est pas possible ; l'appelant copie alors les fichiers bruts.
     */
    private fun snapshotDatabaseTo(app: Context, outDir: File): File? {
        return runCatching {
            outDir.mkdirs()
            val activeName = runCatching { OrhunApp.currentDatabaseName }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: "orhun_db"
            val snapshot = File(outDir, activeName)
            if (snapshot.exists()) snapshot.delete()
            val sql = "VACUUM INTO '" + snapshot.absolutePath.replace("'", "''") + "'"
            OrhunApp.database.openHelper.writableDatabase.execSQL(sql)
            if (snapshot.exists() && snapshot.length() > 0) {
                // La copie de la base snapshot suffit ; Room la rouvrira sans WAL.
                snapshot
            } else null
        }.getOrNull()
    }

    /** Copie les fichiers base + WAL/SHM vers [destDir] (repli si VACUUM INTO échoue). */
    private fun copyRawDatabase(dir: File, destDir: File) {
        destDir.mkdirs()
        // Copie toutes les bases (une par profil) et leurs fichiers WAL/SHM/journal.
        dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".bak") &&
            (it.name.startsWith("orhun_db") || it.name.endsWith(".db")) }
            ?.forEach { src ->
                runCatching { src.copyTo(File(destDir, src.name), overwrite = true) }
            }
    }

    private fun backupToTempZip(
        app: Context,
        roots: List<Pair<String, File>>,
        zipFile: File,
        onProgress: (String) -> Unit
    ): ZipWriteResult {
        val (totalFiles, totalBytes) = estimateRootsBytes(roots)
        onProgress("Préparation : $totalFiles fichier(s), ${StorageManager.formatBytes(totalBytes)}")
        var lastPercent = -1
        val result = zipDirs(roots, zipFile, SKIP_DIR_NAMES) { done, total ->
            val percent = if (total <= 0) 100 else (done * 100 / total)
            if (percent != lastPercent && (percent == 100 || percent >= lastPercent + 5)) {
                lastPercent = percent
                onProgress("Sauvegarde : $percent % ($done/$total)")
            }
        }
        if (result.ok) onProgress("Vérification de l'archive…")
        return result
    }

    /**
     * Sauvegarde complète vers [destDir] (généralement `<carte SD>/backup`).
     * Si [onBeforeClose] est fourni, la base est fermée avant la copie puis [onAfterOpen] est appelé
     * dans tous les cas. Sinon une copie cohérente est prise par `VACUUM INTO`.
     */
    suspend fun backupAllToDirectory(
        context: Context,
        destDir: File,
        password: String? = null,
        prefix: String = PREFIX_FULL,
        onProgress: (String) -> Unit = {},
        onBeforeClose: (suspend () -> Unit)? = null,
        onAfterOpen: (suspend () -> Unit)? = null
    ): FullBackupResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) {
            return@withContext FullBackupResult(false, error = "incognito")
        }
        val work = File(app.cacheDir, "backup_work_${System.currentTimeMillis()}")
        work.mkdirs()
        var dbClosed = false
        try {
            val snapshotDir = File(work, "db_snapshot")
            val dbOverride: File?
            if (onBeforeClose != null) {
                onBeforeClose.invoke()
                dbClosed = true
                dbOverride = null // utilise le dossier de base fermé
            } else {
                val snapshot = snapshotDatabaseTo(app, snapshotDir)
                if (snapshot != null) {
                    dbOverride = snapshotDir
                } else {
                    copyRawDatabase(databaseDir(app), snapshotDir)
                    dbOverride = if (snapshotDir.exists()) snapshotDir else null
                }
            }
            val roots = buildRootsWithOverrides(app, dbOverride)
            val (_, estimatedBytes) = estimateRootsBytes(roots)
            destDir.mkdirs()
            val free = runCatching { destDir.usableSpace }.getOrDefault(0L)
            // Marge pour le ZIP temporaire, le chiffrement éventuel et le manifeste.
            val needed = estimatedBytes + estimatedBytes / 4 + 8L * 1024 * 1024
            if (free in 1 until needed) {
                return@withContext FullBackupResult(false, error = "Espace insuffisant sur la carte SD")
            }
            val timestamp = System.currentTimeMillis()
            val encrypted = !password.isNullOrBlank()
            val finalFile = File(destDir, formatBackupName(timestamp, encrypted, prefix))
            val tempZip = File(destDir, ".orhun_export_${timestamp}.zip.part")
            val tempOut = File(destDir, ".orhun_export_${timestamp}.out.part")
            onProgress("Création de la sauvegarde complète…")
            val zipResult = backupToTempZip(app, roots, tempZip, onProgress)
            if (!zipResult.ok) {
                tempZip.delete()
                return@withContext FullBackupResult(false, error = zipResult.error.ifBlank { "Échec de création du ZIP" })
            }
            val verification = verifyZip(tempZip)
            if (!verification.ok) {
                tempZip.delete()
                return@withContext FullBackupResult(false, error = verification.error.ifBlank { "Archive invalide" })
            }
            if (encrypted) {
                onProgress("Chiffrement AES-256…")
                if (!encryptFile(tempZip, tempOut, password!!)) {
                    tempZip.delete()
                    tempOut.delete()
                    return@withContext FullBackupResult(false, error = "Chiffrement impossible")
                }
                tempZip.delete()
                if (finalFile.exists()) finalFile.delete()
                if (!tempOut.renameTo(finalFile)) {
                    tempOut.copyTo(finalFile, overwrite = true)
                    tempOut.delete()
                }
            } else {
                if (finalFile.exists()) finalFile.delete()
                if (!tempZip.renameTo(finalFile)) {
                    tempZip.copyTo(finalFile, overwrite = true)
                    tempZip.delete()
                }
            }
            if (!finalFile.isFile || finalFile.length() == 0L) {
                finalFile.delete()
                return@withContext FullBackupResult(false, error = "Écriture de la sauvegarde impossible")
            }
            onProgress("Sauvegarde terminée.")
            FullBackupResult(true, finalFile, finalFile.length(), verification.fileCount)
        } catch (e: Exception) {
            FullBackupResult(false, error = e.message ?: "Erreur de sauvegarde")
        } finally {
            if (dbClosed) {
                reopenQuietly(onAfterOpen)
            }
            runCatching { work.deleteRecursively() }
        }
    }

    /** Sauvegarde complète chiffrée ou non dans `<carte SD>/backup`. */
    suspend fun backupAllToSd(
        context: Context,
        password: String? = null,
        prefix: String = PREFIX_FULL,
        onProgress: (String) -> Unit = {},
        onBeforeClose: (suspend () -> Unit)? = null,
        onAfterOpen: (suspend () -> Unit)? = null
    ): FullBackupResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) {
            return@withContext FullBackupResult(false, error = "incognito")
        }
        val sd = StorageManager.sdDir(app)
            ?: return@withContext FullBackupResult(false, error = "Carte SD indisponible")
        val dest = File(sd, SD_BACKUP_DIR)
        backupAllToDirectory(app, dest, password, prefix, onProgress, onBeforeClose, onAfterOpen)
    }

    /** Liste les sauvegardes complètes présentes sur la carte SD (plus récente en premier). */
    fun listFullBackups(context: Context): List<FullBackupInfo> {
        val app = context.applicationContext
        val sd = StorageManager.sdDir(app) ?: return emptyList()
        val dir = File(sd, SD_BACKUP_DIR)
        val files = dir.listFiles()?.filter { f ->
            f.isFile && (f.name.endsWith(".zip", true) || f.name.endsWith(".orhun", true)) &&
                (f.name.startsWith(PREFIX_FULL + "_") || f.name.startsWith(PREFIX_AUTO + "_"))
        } ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }.map { f ->
            FullBackupInfo(
                file = f,
                name = f.name,
                sizeBytes = f.length(),
                modifiedAt = f.lastModified(),
                encrypted = f.name.endsWith(".orhun", true)
            )
        }
    }

    fun latestFullBackup(context: Context): FullBackupInfo? = listFullBackups(context).firstOrNull()

    // ---------- Restauration ----------

    private fun cacheDir(app: Context, name: String): File =
        File(app.cacheDir, name).also { it.mkdirs() }

    private fun pendingDir(app: Context): File = File(app.noBackupFilesDir, PENDING_DIR)

    private fun rollbackDir(app: Context): File = File(app.noBackupFilesDir, ROLLBACK_DIR)

    private fun copyDirectoryContents(src: File, dst: File, deleteDestFirst: Boolean = true) {
        if (!src.exists()) return
        dst.mkdirs()
        if (deleteDestFirst) {
            dst.listFiles()?.forEach { it.deleteRecursively() }
        }
        src.listFiles()?.forEach { child ->
            val target = File(dst, child.name)
            if (child.isDirectory) {
                child.copyRecursively(target, overwrite = true)
            } else {
                target.parentFile?.mkdirs()
                child.copyTo(target, overwrite = true)
            }
        }
    }

    private fun saveCurrentForRollback(app: Context, rollback: File) {
        runCatching {
            rollback.deleteRecursively()
            rollback.mkdirs()
            val dbDir = databaseDir(app)
            if (dbDir.exists()) copyDirectoryContents(dbDir, File(rollback, "databases"), deleteDestFirst = true)
            val prefs = prefsDir(app)
            if (prefs.exists()) copyDirectoryContents(prefs, File(rollback, "shared_prefs"), deleteDestFirst = true)
            val files = app.filesDir
            if (files.exists()) copyDirectoryContents(files, File(rollback, "files"), deleteDestFirst = true)
        }
    }

    private fun restoreRollback(app: Context, rollback: File) {
        runCatching {
            if (File(rollback, "databases").exists()) {
                copyDirectoryContents(File(rollback, "databases"), databaseDir(app), deleteDestFirst = true)
            }
            if (File(rollback, "shared_prefs").exists()) {
                copyDirectoryContents(File(rollback, "shared_prefs"), prefsDir(app), deleteDestFirst = true)
            }
            if (File(rollback, "files").exists()) {
                copyDirectoryContents(File(rollback, "files"), app.filesDir, deleteDestFirst = true)
            }
        }
    }

    /** Applique le dossier `data` extrait vers les emplacements réels de l'application. */
    private fun applyDataDirectory(app: Context, dataDir: File) {
        val db = File(dataDir, "databases")
        if (db.exists()) copyDirectoryContents(db, databaseDir(app), deleteDestFirst = true)
        val prefs = File(dataDir, "shared_prefs")
        if (prefs.exists()) copyDirectoryContents(prefs, prefsDir(app), deleteDestFirst = true)
        val files = File(dataDir, "files")
        if (files.exists()) copyDirectoryContents(files, app.filesDir, deleteDestFirst = true)
        val sdData = File(dataDir, "sd")
        val sd = StorageManager.sdDir(app)
        if (sdData.exists() && sd != null) {
            sdData.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    copyDirectoryContents(child, File(sd, child.name), deleteDestFirst = false)
                } else {
                    child.copyTo(File(sd, child.name), overwrite = true)
                }
            }
        }
    }

    /**
     * Restaure une sauvegarde complète.
     * - Si [onBeforeClose] et [onAfterOpen] sont fournis, la restauration est appliquée tout de suite
     *   (avec sauvegarde de secours et rollback en cas d'échec).
     * - Sinon l'archive est préparée dans un dossier en attente ; [applyPendingRestoreOnStartup]
     *   doit être appelé par OrhunApp avant l'ouverture de la base (voir rapport d'intégration).
     */
    suspend fun restoreAllFromSd(
        context: Context,
        file: File,
        password: String? = null,
        onBeforeClose: (suspend () -> Unit)? = null,
        onAfterOpen: (suspend () -> Unit)? = null,
        onProgress: (String) -> Unit = {}
    ): RestoreResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) {
            return@withContext RestoreResult(false, error = "incognito")
        }
        val work = cacheDir(app, "restore_work_${System.currentTimeMillis()}")
        var rollbackPrepared = false
        var closed = false
        try {
            onProgress("Lecture de la sauvegarde…")
            val plainZip = File(work, "source.zip")
            val sourceIsZip = isZipFile(file)
            if (!sourceIsZip) {
                val pwd = password?.takeIf { it.isNotBlank() }
                    ?: return@withContext RestoreResult(false, error = "Mot de passe requis pour cette sauvegarde chiffrée")
                if (!decryptFile(file, plainZip, pwd)) {
                    return@withContext RestoreResult(false, error = "Mot de passe incorrect ou sauvegarde abîmée")
                }
            } else {
                file.copyTo(plainZip, overwrite = true)
            }
            onProgress("Vérification de l'intégrité…")
            val verification = verifyZip(plainZip)
            if (!verification.ok) {
                return@withContext RestoreResult(false, error = verification.error.ifBlank { "Sauvegarde invalide" })
            }
            val extractDir = File(work, "extract")
            if (!extractZipSafely(plainZip, extractDir)) {
                return@withContext RestoreResult(false, error = "Extraction impossible")
            }
            val dataDir = File(extractDir, "data")
            if (!dataDir.exists()) {
                return@withContext RestoreResult(false, error = "Données absentes de la sauvegarde")
            }
            if (onBeforeClose != null && onAfterOpen != null) {
                onProgress("Application de la restauration…")
                val rollback = rollbackDir(app)
                saveCurrentForRollback(app, rollback)
                onBeforeClose.invoke()
                rollbackPrepared = true
                closed = true
                try {
                    applyDataDirectory(app, dataDir)
                } catch (e: Exception) {
                    restoreRollback(app, rollback)
                    throw e
                }
                runCatching { rollback.deleteRecursively() }
                reopenQuietly(onAfterOpen)
                closed = false
                onProgress("Restauration terminée.")
                RestoreResult(true, applied = true, pendingRestart = false, fileCount = verification.fileCount)
            } else {
                onProgress("Préparation de la restauration…")
                val pending = pendingDir(app)
                runCatching { pending.deleteRecursively() }
                pending.mkdirs()
                val stagedData = File(pending, "data")
                if (!dataDir.copyRecursively(stagedData, overwrite = true)) {
                    pending.deleteRecursively()
                    return@withContext RestoreResult(false, error = "Copie de la restauration impossible")
                }
                File(pending, PENDING_READY).writeText(file.name)
                RestoreResult(true, applied = false, pendingRestart = true, fileCount = verification.fileCount)
            }
        } catch (e: Exception) {
            if (closed) reopenQuietly(onAfterOpen)
            if (rollbackPrepared) restoreRollback(app, rollbackDir(app))
            RestoreResult(false, error = e.message ?: "Erreur de restauration")
        } finally {
            runCatching { work.deleteRecursively() }
        }
    }

    /** Vrai si une restauration attend d'être appliquée au prochain démarrage. */
    fun hasPendingRestore(context: Context): Boolean {
        val pending = pendingDir(context.applicationContext)
        return File(pending, PENDING_READY).isFile && File(pending, "data").isDirectory
    }

    /**
     * À appeler par OrhunApp AU DÉBUT de onCreate, AVANT de construire Room et de lire les préférences.
     * Applique une restauration préparée par [restoreAllFromSd]. Retourne true si des données ont été appliquées.
     */
    fun applyPendingRestoreOnStartup(context: Context): Boolean {
        val app = context.applicationContext
        return runCatching {
            if (!hasPendingRestore(app)) return false
            if (UserPreferences(app).incognito) return false
            val pending = pendingDir(app)
            val dataDir = File(pending, "data")
            applyDataDirectory(app, dataDir)
            pending.deleteRecursively()
            true
        }.getOrDefault(false)
    }

    // ---------- Migration complète vers la carte SD ----------

    /**
     * Sauvegarde vérifiée puis copie toutes les données internes dans `<carte SD>/app_data`.
     * Les données internes ne sont supprimées qu'après validation complète de la copie ; en cas
     * d'échec, la copie SD est retirée et l'application reste sur le stockage interne.
     * Les hooks [onBeforeClose] / [onAfterOpen] permettent de fermer et rouvrir la base pendant
     * la copie. Pour que l'application utilise réellement `<carte SD>/app_data`, OrhunApp doit
     * appeler [fullDataDir] pour choisir le dossier de base (voir rapport).
     */
    suspend fun migrateAllToSd(
        context: Context,
        onBeforeClose: (suspend () -> Unit)? = null,
        onAfterOpen: (suspend () -> Unit)? = null,
        onProgress: (String) -> Unit = {}
    ): MigrationResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) {
            return@withContext MigrationResult(false, error = "incognito")
        }
        val sd = StorageManager.sdDir(app)
            ?: return@withContext MigrationResult(false, error = "Carte SD indisponible")
        onProgress("Sauvegarde complète de sécurité…")
        val backup = backupAllToDirectory(
            app,
            File(sd, SD_BACKUP_DIR),
            password = null,
            prefix = PREFIX_FULL,
            onProgress = onProgress,
            onBeforeClose = onBeforeClose,
            onAfterOpen = onAfterOpen
        )
        if (!backup.ok) return@withContext MigrationResult(false, error = backup.error.ifBlank { "Sauvegarde de sécurité impossible" })
        val destRoot = File(sd, SD_APP_DATA_DIR)
        val workRoot = File(app.noBackupFilesDir, "sd_migration_tmp_${System.currentTimeMillis()}")
        runCatching { destRoot.deleteRecursively() }
        destRoot.mkdirs()
        var closed = false
        try {
            val roots = internalRoots(app)
            val (_, totalBytes) = estimateRootsBytes(roots)
            onProgress("Copie des données vers la carte SD…")
            var copied = 0L
            if (onBeforeClose != null) {
                onBeforeClose.invoke()
                closed = true
            }
            try {
                for ((prefix, root) in roots) {
                    if (!root.exists()) continue
                    val target = File(destRoot, prefix)
                    val files = listFilesRecursive(root, SKIP_DIR_NAMES)
                    for (file in files) {
                        val out = File(target, relativeEntryPath(root, file))
                        out.parentFile?.mkdirs()
                        file.copyTo(out, overwrite = true)
                        if (out.length() != file.length()) error("Taille différente : ${file.name}")
                        copied += out.length()
                        onProgress("Copie : ${StorageManager.formatBytes(copied)} / ${StorageManager.formatBytes(totalBytes)}")
                    }
                }
                if (copied <= 0L) error("Copie incomplète")
            } finally {
                if (closed) {
                    reopenQuietly(onAfterOpen)
                    closed = false
                }
            }
            onProgress("Déplacement de la base active sur la carte SD…")
            val dbMove = DatabaseMover.moveDatabaseToSd(app) { p ->
                onProgress("Base de données : ${p.percent} % (${StorageManager.formatBytes(p.copiedBytes)} / ${StorageManager.formatBytes(p.totalBytes)})")
            }
            if (!dbMove.ok) {
                runCatching { destRoot.deleteRecursively() }
                return@withContext MigrationResult(false, backup.file, copied, "Base de données : ${dbMove.error}")
            }
            val manifest = JSONObject()
                .put("format", BACKUP_FORMAT)
                .put("createdAt", System.currentTimeMillis())
                .put("bytesCopied", copied)
                .put("backup", backup.file?.name ?: "")
                .put("databaseOnSd", true)
            File(destRoot, "migration_manifest.json").writeText(manifest.toString())
            UserPreferences(app).prefs.edit()
                .putString(StorageManager.KEY_STORAGE_FULL_DIR, StorageManager.LOCATION_SD)
                .putLong(StorageManager.KEY_SD_FULL_MIGRATION_AT, System.currentTimeMillis())
                .apply()
            onProgress("Migration terminée.")
            MigrationResult(true, backup.file, copied)
        } catch (e: Exception) {
            runCatching { destRoot.deleteRecursively() }
            runCatching { workRoot.deleteRecursively() }
            if (closed) reopenQuietly(onAfterOpen)
            MigrationResult(false, backup.file, 0L, e.message ?: "Migration impossible")
        } finally {
            runCatching { workRoot.deleteRecursively() }
        }
    }

    /** Dossier de données complet sur la carte SD (ou null si la carte ou la migration manque). */
    fun fullDataDir(context: Context): File? {
        val app = context.applicationContext
        val sd = StorageManager.sdDir(app) ?: return null
        val dir = File(sd, SD_APP_DATA_DIR)
        return if (dir.isDirectory && File(dir, "migration_manifest.json").isFile) dir else null
    }

    /** Annule la migration complète (les données internes restent intactes) et efface la copie SD. */
    fun rollbackFullMigration(context: Context): Boolean {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) return false
        val sd = StorageManager.sdDir(app) ?: return false
        val dir = File(sd, SD_APP_DATA_DIR)
        val deleted = runCatching { !dir.exists() || dir.deleteRecursively() }.getOrDefault(false)
        if (deleted) {
            UserPreferences(app).prefs.edit()
                .putString(StorageManager.KEY_STORAGE_FULL_DIR, StorageManager.LOCATION_INTERNAL)
                .remove(StorageManager.KEY_SD_FULL_MIGRATION_AT)
                .apply()
        }
        return deleted
    }

    // ---------- Compression, sauvegarde automatique, urgence ----------

    /** Compresse les anciens fichiers non compressés des dossiers backups/exports sur la carte SD. */
    suspend fun compressSdBackups(context: Context): CompressSummary = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) {
            return@withContext CompressSummary(false, error = "incognito")
        }
        val sd = StorageManager.sdDir(app) ?: return@withContext CompressSummary(false, error = "Carte SD indisponible")
        var ok = true
        var count = 0
        var before = 0L
        var after = 0L
        var lastError = ""
        for (name in listOf(SD_BACKUP_DIR, "backups", "exports")) {
            val dir = File(sd, name)
            if (!dir.isDirectory) continue
            val res = compressOldFilesInDir(dir)
            if (!res.ok && res.error.isNotBlank()) lastError = res.error
            ok = ok && res.ok
            count += res.filesCompressed
            before += res.bytesBefore
            after += res.bytesAfter
        }
        CompressSummary(ok, count, before, after, lastError)
    }

    fun autoBackupDays(context: Context): Int =
        clampAutoBackupDays(
            UserPreferences(context.applicationContext).prefs
                .getInt(StorageManager.KEY_AUTO_BACKUP_DAYS, 0)
        )

    /** Enregistre la fréquence (0 = arrêt) et replanifie l'alarme de sauvegarde automatique. */
    fun setAutoBackupDays(context: Context, days: Int): Boolean {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        val safe = clampAutoBackupDays(days)
        prefs.prefs.edit().putInt(StorageManager.KEY_AUTO_BACKUP_DAYS, safe).apply()
        scheduleAutoBackup(app, safe)
        return true
    }

    private fun autoBackupPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AutoBackupReceiver::class.java).setAction(AutoBackupReceiver.ACTION_AUTO_BACKUP)
        return PendingIntent.getBroadcast(
            context,
            9160,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Planifie la sauvegarde automatique sur carte SD tous les [days] jours (0 = annule). */
    fun scheduleAutoBackup(context: Context, days: Int = autoBackupDays(context)) {
        val app = context.applicationContext
        val safe = clampAutoBackupDays(days)
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        if (incognito(app)) return
        val pi = autoBackupPendingIntent(app)
        runCatching { am.cancel(pi) }
        if (safe <= 0) return
        val interval = safe * 24L * 60L * 60L * 1000L
        runCatching {
            am.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + interval,
                interval,
                pi
            )
        }
    }

    fun ensureAutoBackupScheduled(context: Context) {
        runCatching {
            val days = autoBackupDays(context)
            if (days > 0) scheduleAutoBackup(context, days) else cancelAutoBackup(context)
        }
    }

    fun cancelAutoBackup(context: Context) {
        val am = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(autoBackupPendingIntent(context.applicationContext)) }
    }

    private fun incognito(context: Context): Boolean =
        runCatching { IncognitoWriteGate.isIncognito(context) }.getOrDefault(false)

    /** Executé par AutoBackupReceiver : sauvegarde complète non chiffrée dans `<carte SD>/backup`. */
    suspend fun performAutoBackup(context: Context): FullBackupResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (incognito(app)) return@withContext FullBackupResult(false, error = "incognito")
        if (autoBackupDays(app) <= 0) return@withContext FullBackupResult(false, error = "désactivé")
        if (StorageManager.sdDir(app) == null) {
            UserPreferences(app).prefs.edit().putLong(StorageManager.KEY_SD_LAST_AUTO_BACKUP_ERROR, System.currentTimeMillis()).apply()
            return@withContext FullBackupResult(false, error = "Carte SD indisponible")
        }
        val result = backupAllToSd(app, password = null, prefix = PREFIX_AUTO)
        val prefs = UserPreferences(app).prefs.edit()
        if (result.ok) {
            prefs.putLong(StorageManager.KEY_SD_LAST_AUTO_BACKUP, System.currentTimeMillis())
                .remove(StorageManager.KEY_SD_LAST_AUTO_BACKUP_ERROR)
        } else {
            prefs.putLong(StorageManager.KEY_SD_LAST_AUTO_BACKUP_ERROR, System.currentTimeMillis())
        }
        prefs.apply()
        notifyBackupResult(app, result.ok, result.file?.name.orEmpty(), result.error)
        result
    }

    private fun notifyBackupResult(app: Context, ok: Boolean, name: String, error: String) {
        runCatching {
            val prefs = UserPreferences(app)
            if (!IncognitoManager.notificationsAllowed(prefs)) return
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_AUTO_BACKUP,
                        app.getString(R.string.storage3_notif_channel),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            val text = if (ok) {
                app.getString(R.string.storage3_notif_auto_ok, name)
            } else {
                app.getString(R.string.storage3_notif_auto_failed, error.ifBlank { "?" })
            }
            val pi = PendingIntent.getActivity(
                app,
                NOTIF_AUTO_BACKUP,
                Intent(app, com.harputoglu.orhun.ui.MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_AUTO_BACKUP)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(app.getString(R.string.storage3_notif_title))
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIF_AUTO_BACKUP, notification)
        }
    }

    /**
     * Sauvegarde d'urgence sur le stockage interne quand la carte SD est retirée/défaillante :
     * archive complète dans `files/emergency_backup/` et copie des données critiques encore
     * lisibles sur la carte SD (exports, images de notes, polices, dernier backup).
     */
    suspend fun emergencyBackupToInternal(context: Context): FullBackupResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) {
            return@withContext FullBackupResult(false, error = "incognito")
        }
        val stamp = System.currentTimeMillis()
        val dir = File(app.filesDir, "emergency_backup")
        val work = File(app.cacheDir, "emergency_work_$stamp")
        work.mkdirs()
        try {
            val snapshotDir = File(work, "db_snapshot")
            val snapshot = snapshotDatabaseTo(app, snapshotDir)
            val dbOverride = if (snapshot != null) snapshotDir else null
            val roots = buildRootsWithOverrides(app, dbOverride)
            val zipFile = File(work, "emergency_${formatBackupName(stamp, false).removePrefix(PREFIX_FULL + "_").removeSuffix(".zip")}.zip")
            val zip = backupToTempZip(app, roots, zipFile) {}
            if (!zip.ok) return@withContext FullBackupResult(false, error = zip.error.ifBlank { "Archive d'urgence impossible" })
            val verification = verifyZip(zipFile)
            if (!verification.ok) return@withContext FullBackupResult(false, error = verification.error)
            dir.mkdirs()
            val finalFile = File(dir, "orhun_emergency_${formatBackupName(stamp, false).removePrefix(PREFIX_FULL + "_")}")
            if (!zipFile.renameTo(finalFile)) {
                zipFile.copyTo(finalFile, overwrite = true)
                zipFile.delete()
            }
            // Copie best-effort des fichiers critiques encore accessibles sur la carte SD.
            val sd = StorageManager.sdDir(app)
            if (sd != null) {
                val critical = listOf("exports" to "sd_exports", "note_images" to "sd_note_images", "fonts" to "sd_fonts")
                for ((srcName, dstName) in critical) {
                    val src = File(sd, srcName)
                    if (src.isDirectory) {
                        runCatching { src.copyRecursively(File(dir, dstName), overwrite = true) }
                    }
                }
                val latest = listFullBackups(app).firstOrNull()
                if (latest != null) {
                    runCatching { latest.file.copyTo(File(dir, "latest_${latest.name}"), overwrite = true) }
                }
            }
            // Ne garde que les 3 dernières sauvegardes d'urgence.
            dir.listFiles()?.filter { it.isFile && it.name.startsWith("orhun_emergency_") }
                ?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
            FullBackupResult(true, finalFile, finalFile.length(), verification.fileCount)
        } catch (e: Exception) {
            FullBackupResult(false, error = e.message ?: "Sauvegarde d'urgence impossible")
        } finally {
            runCatching { work.deleteRecursively() }
        }
    }

    private const val CHANNEL_AUTO_BACKUP = "orhun_auto_backup"
    private const val NOTIF_AUTO_BACKUP = 8420
}
