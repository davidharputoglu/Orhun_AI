package com.harputoglu.orhun.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.DatabaseCipher
import com.harputoglu.orhun.data.local.DatabaseLocation
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.ceil

/**
 * Déplacement réel de la base SQLCipher active entre le stockage interne et la carte SD.
 *
 * Séquence sûre : fermeture de Room → copie avec vérification SHA-256 → changement de
 * pointeur ([DatabaseLocation]) → réouverture forcée de la base → suppression de l'ancienne
 * copie. En cas d'échec, le pointeur et les fichiers d'origine sont restaurés.
 */
object DatabaseMover {

    const val DEFAULT_SPEED_MBPS = 10.0
    const val MIN_FREE_MARGIN_BYTES = 1_000_000L
    private const val CHUNK = 64 * 1024

    const val ERR_INCOGNITO = "incognito"
    const val ERR_SD_UNAVAILABLE = "sd_unavailable"
    const val ERR_MISSING = "missing"
    const val ERR_NO_SPACE = "no_space"
    const val ERR_COPY = "copy_failed"
    const val ERR_VERIFY = "verify_failed"
    const val ERR_REOPEN = "reopen_failed"
    const val ERR_BUSY = "busy"

    data class Progress(
        val percent: Int,
        val copiedBytes: Long,
        val totalBytes: Long,
        val currentFile: String = ""
    )

    data class MoveResult(
        val ok: Boolean,
        val toSd: Boolean,
        val movedFiles: Int = 0,
        val bytes: Long = 0L,
        val estimatedSeconds: Long = 0L,
        val error: String = ""
    )

    // ----- Fonctions pures (testables en JVM) -----

    /** Durée estimée en secondes (au moins 1 s dès qu'il y a des octets), 0 si rien à copier. */
    fun estimateSeconds(bytes: Long, megaBytesPerSecond: Double = DEFAULT_SPEED_MBPS): Long {
        if (bytes <= 0L) return 0L
        val speed = if (megaBytesPerSecond > 0.0) megaBytesPerSecond else DEFAULT_SPEED_MBPS
        val seconds = ceil(bytes / (speed * 1_000_000.0)).toLong()
        return seconds.coerceAtLeast(1L)
    }

    /** Temps restant estimé à partir de l'estimation initiale et du pourcentage copié. */
    fun remainingSeconds(estimateSeconds: Long, percent: Int): Long {
        if (estimateSeconds <= 0L || percent >= 100) return 0L
        val remaining = ceil(estimateSeconds.toDouble() * (100 - percent.coerceIn(0, 100)) / 100.0).toLong()
        return remaining.coerceAtLeast(1L)
    }

    // ----- Android -----

    private fun isBusy(): Boolean = synchronized(this) { busy }

    @Volatile
    private var busy = false

    /** Taille totale des fichiers de base dans le dossier actif. */
    fun totalDatabaseBytes(context: Context): Long =
        listDatabaseFiles(DatabaseLocation.dataDir(context.applicationContext)).sumOf { it.length() }

    fun currentLocationLabel(context: Context): Boolean =
        DatabaseLocation.location(context.applicationContext) == DatabaseLocation.SD

    fun isSdMissing(context: Context): Boolean =
        DatabaseLocation.sdDatabaseMissing(context.applicationContext)

    private fun isActiveDatabaseFile(name: String): Boolean {
        if (name.endsWith(".bak") || name.endsWith(".move_part")) return false
        if (name.contains("_unreadable_") || name.contains("_plaintext_")) return false
        return name.startsWith(DatabaseCipher.DB_NAME) || name.endsWith(".db")
    }

    private fun listDatabaseFiles(dir: File?): List<File> {
        if (dir == null || !dir.isDirectory) return emptyList()
        return runCatching {
            dir.listFiles()
                ?.filter { it.isFile && isActiveDatabaseFile(it.name) }
                ?.sortedBy { it.name }
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun sidecars(file: File): List<File> =
        listOf("-wal", "-shm", "-journal").map { File(file.absolutePath + it) }

    private fun deleteWithSidecars(file: File) {
        runCatching { if (file.exists()) file.delete() }
        sidecars(file).forEach { runCatching { it.delete() } }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(CHUNK)
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun closeDatabaseQuietly() {
        runCatching { if (OrhunApp.database.isOpen) OrhunApp.database.close() }
        runCatching { OrhunApp.database.close() }
    }

    private fun verifyRoomOpens(context: Context): Boolean {
        return runCatching {
            OrhunApp.initDatabase(context)
            OrhunApp.database.openHelper.readableDatabase.query("SELECT count(*) FROM sqlite_master").use { cursor ->
                cursor.moveToFirst()
                cursor.getLong(0) >= 0L
            }
        }.getOrDefault(false)
    }

    private fun copyFileWithProgress(
        source: File,
        dest: File,
        totalBytes: Long,
        copiedBefore: Long,
        onProgress: (Progress) -> Unit
    ): Boolean {
        return runCatching {
            dest.parentFile?.mkdirs()
            val part = File(dest.absolutePath + ".move_part")
            part.delete()
            var copied = copiedBefore
            FileInputStream(source).use { input ->
                FileOutputStream(part).use { output ->
                    val buffer = ByteArray(CHUNK)
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        output.write(buffer, 0, n)
                        copied += n
                        val percent = if (totalBytes <= 0L) 100 else ((copied * 100) / totalBytes).toInt().coerceIn(0, 100)
                        onProgress(Progress(percent, copied, totalBytes, source.name))
                    }
                    output.flush()
                    runCatching { output.fd.sync() }
                }
            }
            if (part.length() != source.length()) {
                part.delete()
                error("taille")
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
            }
            dest.length() == source.length()
        }.getOrDefault(false)
    }

    private suspend fun moveInternal(
        context: Context,
        toSd: Boolean,
        onProgress: (Progress) -> Unit
    ): MoveResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        synchronized(this@DatabaseMover) {
            if (busy) return@withContext MoveResult(false, toSd, error = ERR_BUSY)
            busy = true
        }
        val originalLocation = DatabaseLocation.location(app)
        var switched = false
        try {
            if (IncognitoWriteGate.blocks(app, UserPreferences(app))) {
                return@withContext MoveResult(false, toSd, error = ERR_INCOGNITO)
            }
            val targetLocation = if (toSd) DatabaseLocation.SD else DatabaseLocation.INTERNAL
            val sdDir = DatabaseLocation.sdDatabaseDir(app)
            val internalDir = DatabaseLocation.internalDatabaseDir(app)
            val sourceDir = if (toSd) internalDir else (sdDir ?: return@withContext MoveResult(false, toSd, error = ERR_SD_UNAVAILABLE))
            val destDir = if (toSd) (sdDir ?: return@withContext MoveResult(false, toSd, error = ERR_SD_UNAVAILABLE)) else internalDir

            val sourceFiles = listDatabaseFiles(sourceDir)
            if (sourceFiles.isEmpty()) {
                // Déjà à l'emplacement demandé et base lisible : rien à faire.
                if (originalLocation == targetLocation && DatabaseLocation.hasDatabaseFiles(destDir)) {
                    return@withContext MoveResult(true, toSd, 0, 0L, 0L)
                }
                return@withContext MoveResult(false, toSd, error = ERR_MISSING)
            }
            val totalBytes = sourceFiles.sumOf { it.length() }
            val estimate = estimateSeconds(totalBytes)
            val free = runCatching { destDir.usableSpace }.getOrDefault(0L)
            if (free in 1 until (totalBytes + MIN_FREE_MARGIN_BYTES)) {
                return@withContext MoveResult(false, toSd, error = ERR_NO_SPACE)
            }

            onProgress(Progress(0, 0L, totalBytes, ""))
            closeDatabaseQuietly()

            var copiedFiles = 0
            var copiedBytes = 0L
            var failed: String? = null

            // 1) Copier tous les fichiers du dossier de base vers la destination.
            for (src in sourceFiles) {
                onProgress(
                    Progress(
                        percent = if (totalBytes <= 0L) 100 else ((copiedBytes * 100) / totalBytes).toInt(),
                        copiedBytes = copiedBytes,
                        totalBytes = totalBytes,
                        currentFile = src.name
                    )
                )
                val dest = File(destDir, src.name)
                val ok = copyFileWithProgress(src, dest, totalBytes, copiedBytes, onProgress)
                if (!ok) {
                    failed = ERR_COPY
                    break
                }
                val sameHash = runCatching { sha256(src) == sha256(dest) }.getOrDefault(false)
                if (!sameHash) {
                    failed = ERR_VERIFY
                    break
                }
                copiedFiles++
                copiedBytes += src.length()
            }

            // 2) Si la copie a réussi, basculer le pointeur et rouvrir la base.
            if (failed == null) {
                DatabaseLocation.setLocation(app, targetLocation)
                switched = true
                val reopened = verifyRoomOpens(app)
                if (!reopened) {
                    failed = ERR_REOPEN
                }
            }

            if (failed != null) {
                // Retour arrière : remettre le pointeur d'origine, effacer les copies partielles,
                // puis rouvrir la base d'origine (les fichiers source n'ont pas été supprimés).
                DatabaseLocation.setLocation(app, originalLocation)
                if (switched && destinationCopyWasMade(sourceFiles, destDir, sourceDir)) {
                    sourceFiles.forEach { src ->
                        deleteWithSidecars(File(destDir, src.name))
                        runCatching { File(destDir, src.name + ".move_part").delete() }
                    }
                }
                closeDatabaseQuietly()
                verifyRoomOpens(app)
                return@withContext MoveResult(false, toSd, copiedFiles, copiedBytes, estimate, failed!!)
            }

            // 3) Succès : supprimer l'ancienne copie (la base active est sur la cible).
            for (src in sourceFiles) {
                runCatching { src.delete() }
                sidecars(src).forEach { runCatching { it.delete() } }
            }
            DatabaseLocation.markMoved(app)
            onProgress(Progress(100, totalBytes, totalBytes, ""))
            MoveResult(true, toSd, copiedFiles, copiedBytes, estimate)
        } catch (e: Exception) {
            // Erreur inattendue : remettre le pointeur d'origine et rouvrir la base d'origine.
            runCatching {
                DatabaseLocation.setLocation(app, originalLocation)
                if (switched) {
                    val sourceDir = if (toSd) DatabaseLocation.internalDatabaseDir(app) else DatabaseLocation.sdDatabaseDir(app)
                    val destDir = if (toSd) DatabaseLocation.sdDatabaseDir(app) else DatabaseLocation.internalDatabaseDir(app)
                    if (destDir != null) {
                        listDatabaseFiles(sourceDir).forEach { src ->
                            deleteWithSidecars(File(destDir, src.name))
                        }
                    }
                }
                closeDatabaseQuietly()
                verifyRoomOpens(app)
            }
            MoveResult(false, toSd, error = e.message ?: ERR_COPY)
        } finally {
            synchronized(this@DatabaseMover) { busy = false }
        }
    }

    /** Vrai si des fichiers de destination ont été créés (pour ne pas effacer une ancienne copie inutile). */
    private fun destinationCopyWasMade(sourceFiles: List<File>, destDir: File, sourceDir: File): Boolean {
        val same = runCatching { sourceDir.canonicalPath == destDir.canonicalPath }.getOrDefault(false)
        return !same && sourceFiles.any { File(destDir, it.name).isFile }
    }

    suspend fun moveDatabaseToSd(context: Context, onProgress: (Progress) -> Unit = {}): MoveResult =
        moveInternal(context, toSd = true, onProgress = onProgress)

    suspend fun moveDatabaseToInternal(context: Context, onProgress: (Progress) -> Unit = {}): MoveResult =
        moveInternal(context, toSd = false, onProgress = onProgress)

    /** Vrai si la base active est sur la carte SD et que la carte est absente. */
    fun sdDatabaseMissing(context: Context): Boolean = DatabaseLocation.sdDatabaseMissing(context.applicationContext)

    /**
     * Affiche (ou efface) une notification claire quand la base est sur carte SD et que
     * la carte a été retirée. Appelée par MediaReceiver et AutoBackupReceiver.
     */
    fun notifyIfSdMissing(context: Context) {
        val app = context.applicationContext
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (DatabaseLocation.location(app) != DatabaseLocation.SD || !DatabaseLocation.sdDatabaseMissing(app)) {
            runCatching { nm.cancel(NOTIF_DB_SD_MISSING_ID) }
            return
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_DB_STORAGE,
                        app.getString(R.string.finstore_db_notif_channel),
                        NotificationManager.IMPORTANCE_HIGH
                    )
                )
            }
            val pi = PendingIntent.getActivity(
                app,
                NOTIF_DB_SD_MISSING_ID,
                Intent(app, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val text = app.getString(R.string.finstore_db_sd_missing_notif_text)
            val notification = NotificationCompat.Builder(app, CHANNEL_DB_STORAGE)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(app.getString(R.string.finstore_db_sd_missing_notif_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIF_DB_SD_MISSING_ID, notification)
        }
    }

    const val CHANNEL_DB_STORAGE = "orhun_db_storage"
    const val NOTIF_DB_SD_MISSING_ID = 8412
}
