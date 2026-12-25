package com.harputoglu.orhun.util

import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Gestion du stockage interne et de la carte SD :
 * - affichage de l'espace utilisé / libre (interne et carte SD) ;
 * - estimation de l'espace requis par fonctionnalité ;
 * - test de vitesse d'écriture de la carte SD ;
 * - migration réversible des exports et sauvegardes vers la carte SD ;
 * - nettoyage des fichiers temporaires et alerte de retrait de carte SD.
 *
 * Les exports et sauvegardes sont écrits dans le dossier choisi
 * ([exportDir]) : `filesDir/exports` ou `filesDir/backups` en interne, ou
 * `<carte SD applicative>/exports` et `<carte SD applicative>/backups` sur la carte.
 * Les images des notes suivent le stockage des gros fichiers : `filesDir/note_images` en interne
 * ou `<carte SD applicative>/note_images` quand la carte SD est choisie.
 */
object StorageManager {

    const val KEY_STORAGE_EXPORT_DIR = "storage_export_dir"
    const val KEY_STORAGE_BIG_DIR = "storage_big_dir"
    const val KEY_STORAGE_FULL_DIR = "storage_full_dir"
    const val KEY_SD_FULL_MIGRATION_AT = "sd_full_migration_at"
    const val KEY_AUTO_BACKUP_DAYS = "sd_auto_backup_days"
    const val KEY_SD_LAST_AUTO_BACKUP = "sd_last_auto_backup"
    const val KEY_SD_LAST_AUTO_BACKUP_ERROR = "sd_last_auto_backup_error"
    const val KEY_SD_REMOVED_AT = "sd_removed_at"
    const val LOCATION_INTERNAL = "internal"
    const val LOCATION_SD = "sd"

    const val NOTE_IMAGES_KIND = "note_images"
    const val NOTE_AUDIO_KIND = "note_audio"
    const val NOTE_INK_KIND = "note_ink"
    const val NOTE_SOUND_KIND = "note_sounds"

    /** Dossiers déplaçables vers la carte SD : modèles d'IA, voix hors ligne, polices importées, images, vocaux, dessins et sons de page des notes. */
    val BIG_KINDS = listOf("models", "vosk", "fonts", NOTE_IMAGES_KIND, NOTE_AUDIO_KIND, NOTE_INK_KIND, NOTE_SOUND_KIND)

    /** Seuil d'alerte : 3 Go libres (base décimale, comme les réglages Android). */
    const val LOW_STORAGE_BYTES = 3_000_000_000L

    /** En dessous de 6 Mo/s, la carte SD est signalée comme lente (classe 10 = 10 Mo/s théoriques, U3 recommandée). */
    const val SLOW_SD_MBPS = 6.0

    /** Taille du fichier temporaire du test de vitesse : 8 Mo. */
    const val SPEED_TEST_BYTES = 8 * 1024 * 1024

    const val MODEL_ESTIMATE_BYTES = 1_000_000_000L
    const val VOICE_ESTIMATE_BYTES = 50_000_000L
    const val NOTES_ESTIMATE_BYTES = 20_000_000L
    const val EXPORTS_ESTIMATE_BYTES = 5_000_000L
    const val BACKUPS_ESTIMATE_BYTES = 10_000_000L

    data class StorageInfo(
        val internalTotal: Long,
        val internalFree: Long,
        val internalUsed: Long,
        val sdTotal: Long? = null,
        val sdFree: Long? = null,
        val sdUsed: Long? = null,
        val sdPath: String? = null,
        val sdRemovable: Boolean = false
    ) {
        val hasSd: Boolean get() = sdPath != null
    }

    data class FolderUsage(
        val models: Long = 0,
        val voice: Long = 0,
        val noteImages: Long = 0,
        val fonts: Long = 0,
        val exports: Long = 0,
        val backups: Long = 0,
        val logs: Long = 0,
        val cache: Long = 0
    ) {
        val total: Long get() = models + voice + noteImages + fonts + exports + backups + logs + cache
    }

    data class MoveResult(
        val moved: Int,
        val ok: Boolean,
        val bytes: Long = 0
    )

    // ----- Fonctions pures (testables en JVM) -----

    /** Formate une taille en octets : « 512 o », « 1.5 Ko », « 12.3 Mo », « 1.25 Go ». */
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 o"
        if (bytes < 1000L) return "$bytes o"
        val kb = bytes / 1000.0
        if (kb < 1000.0) return String.format(Locale.ROOT, "%.1f Ko", kb)
        val mb = kb / 1000.0
        if (mb < 1000.0) return String.format(Locale.ROOT, "%.1f Mo", mb)
        return String.format(Locale.ROOT, "%.2f Go", mb / 1000.0)
    }

    /** Pourcentage utilisé (0 à 100), 0 si la capacité est inconnue. */
    fun percent(used: Long, total: Long): Int {
        if (total <= 0L) return 0
        return ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    fun isLowStorage(freeBytes: Long, thresholdBytes: Long = LOW_STORAGE_BYTES): Boolean =
        freeBytes in 0 until thresholdBytes

    /** Alias public utilisé par les écrans : vrai si l'espace libre est sous le seuil (3 Go par défaut). */
    fun isLowSpace(freeBytes: Long, thresholdBytes: Long = LOW_STORAGE_BYTES): Boolean =
        isLowStorage(freeBytes, thresholdBytes)

    fun isSlowSd(megaBytesPerSecond: Double, threshold: Double = SLOW_SD_MBPS): Boolean =
        megaBytesPerSecond < threshold

    /** Débit en Mo/s (base décimale) à partir d'un nombre d'octets et d'une durée en millisecondes. */
    fun speedFromBytesAndMillis(bytes: Long, millis: Long): Double {
        if (bytes <= 0L || millis <= 0L) return 0.0
        return (bytes / 1_000_000.0) / (millis / 1000.0)
    }

    fun estimateTotalBytes(): Long =
        MODEL_ESTIMATE_BYTES + VOICE_ESTIMATE_BYTES + NOTES_ESTIMATE_BYTES +
            EXPORTS_ESTIMATE_BYTES + BACKUPS_ESTIMATE_BYTES

    fun formatSpeed(megaBytesPerSecond: Double): String =
        String.format(Locale.ROOT, "%.1f", megaBytesPerSecond)

    /** Taille récursive d'un fichier ou dossier (0 s'il n'existe pas). */
    fun dirSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return runCatching {
            if (dir.isFile) dir.length()
            else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    fun freeSpaceFor(path: String): Long =
        runCatching { StatFs(path).availableBytes }.getOrDefault(0L)

    /**
     * Copie récursive de [src] vers [dst] avec vérification de la taille de chaque fichier.
     * La source n'est jamais modifiée.
     */
    fun copyTree(src: File, dst: File): MoveResult {
        if (!src.exists()) return MoveResult(0, true, 0)
        var moved = 0
        var bytes = 0L
        val ok = runCatching {
            if (src.isFile) {
                dst.parentFile?.mkdirs()
                src.copyTo(dst, overwrite = true)
                if (dst.length() != src.length()) error("Taille différente : ${src.name}")
                moved = 1
                bytes = src.length()
            } else {
                dst.mkdirs()
                src.walkTopDown().forEach { item ->
                    val target = File(dst, item.relativeTo(src).path)
                    if (item.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        item.copyTo(target, overwrite = true)
                        if (target.length() != item.length()) error("Taille différente : ${item.name}")
                        moved++
                        bytes += item.length()
                    }
                }
            }
        }.isSuccess
        if (!ok) return MoveResult(0, false, 0)
        return MoveResult(moved, true, bytes)
    }

    /**
     * Déplace un dossier ou un fichier : copie vérifiée, puis suppression de la source.
     * En cas d'échec, la source reste intacte et la copie partielle est retirée.
     */
    fun moveTree(src: File, dst: File): MoveResult {
        if (!src.exists()) return MoveResult(0, true, 0)
        val copy = copyTree(src, dst)
        if (!copy.ok) {
            runCatching { if (dst.exists()) dst.deleteRecursively() }
            return MoveResult(0, false, 0)
        }
        val deleted = runCatching {
            if (src.isDirectory) src.deleteRecursively() else src.delete()
        }.getOrDefault(false)
        if (!deleted) {
            runCatching { if (dst.exists()) dst.deleteRecursively() }
            return MoveResult(0, false, 0)
        }
        return MoveResult(copy.moved, true, copy.bytes)
    }

    /**
     * Réécrit un chemin situé sous [fromBase] pour qu'il pointe sous [toBase].
     * Retourne [path] inchangé s'il n'est pas dans [fromBase].
     */
    fun rebasePath(path: String, fromBase: File, toBase: File): String {
        if (path.isBlank()) return path
        val from = runCatching { fromBase.canonicalPath }.getOrElse { fromBase.absolutePath }
        val to = runCatching { toBase.canonicalPath }.getOrElse { toBase.absolutePath }
        val target = runCatching { File(path).canonicalPath }.getOrElse { path }
        val prefix = from.trimEnd(File.separatorChar) + File.separator
        return if (target.startsWith(prefix)) File(to, target.removePrefix(prefix)).path else path
    }

    // ----- Android -----

    private fun stat(path: String): Pair<Long, Long>? = runCatching {
        val s = StatFs(path)
        s.totalBytes to s.availableBytes
    }.getOrNull()

    fun internalInfo(context: Context): StorageInfo {
        val (total, free) = stat(context.filesDir.path) ?: (0L to 0L)
        return StorageInfo(total, free, (total - free).coerceAtLeast(0L))
    }

    /**
     * Dossier applicatif du second volume (carte SD amovible si présente).
     * `getExternalFilesDirs(null)[0]` est le stockage émulé principal ; l'entrée [1]
     * est la carte SD (ou un second volume émulé). Retourne null si absent.
     */
    fun sdDir(context: Context): File? {
        val dirs = runCatching { context.getExternalFilesDirs(null).filterNotNull() }.getOrDefault(emptyList())
        if (dirs.size < 2) return null
        val candidate = dirs[1]
        val ready = if (candidate.exists()) true else if (IncognitoWriteGate.isIncognito(context)) false else runCatching { candidate.mkdirs() }.getOrDefault(false)
        return if (ready && candidate.canWrite()) candidate else null
    }

    fun isRemovable(context: Context): Boolean {
        val dir = sdDir(context) ?: return false
        return runCatching { Environment.isExternalStorageRemovable(dir) }.getOrDefault(false)
    }

    fun info(context: Context): StorageInfo {
        val base = internalInfo(context)
        val sd = sdDir(context) ?: return base
        val stats = stat(sd.path) ?: return base
        val (total, free) = stats
        return base.copy(
            sdTotal = total,
            sdFree = free,
            sdUsed = (total - free).coerceAtLeast(0L),
            sdPath = sd.absolutePath,
            sdRemovable = isRemovable(context)
        )
    }

    fun folderUsage(context: Context): FolderUsage {
        val root = context.filesDir
        return FolderUsage(
            models = dirSizeBytes(bigDir(context, "models")),
            voice = dirSizeBytes(bigDir(context, "vosk")),
            noteImages = dirSizeBytes(noteImagesDir(context)),
            fonts = dirSizeBytes(bigDir(context, "fonts")),
            exports = dirSizeBytes(File(root, "exports")),
            backups = dirSizeBytes(File(root, "backups")),
            logs = dirSizeBytes(File(root, "logs")),
            cache = dirSizeBytes(context.cacheDir)
        )
    }

    /** Dossier des images des notes selon l'emplacement choisi (interne ou carte SD). */
    fun noteImagesDir(context: Context): File = bigDir(context, NOTE_IMAGES_KIND)

    /** Dossier des enregistrements vocaux des notes. */
    fun noteAudioDir(context: Context): File = bigDir(context, NOTE_AUDIO_KIND)

    /** Dossier des dessins et de l'écriture au doigt des notes. */
    fun noteInkDir(context: Context): File = bigDir(context, NOTE_INK_KIND)

    /** Dossier des sons personnalisés des notes (son de tourne-page). */
    fun noteSoundDir(context: Context): File = bigDir(context, NOTE_SOUND_KIND)

    /** Espace libre (octets) du stockage interne ou de la carte SD selon [location]. */
    fun freeSpaceBytes(context: Context, location: String = LOCATION_INTERNAL): Long {
        if (location == LOCATION_SD) {
            val sd = sdDir(context)
            if (sd != null) return freeSpaceFor(sd.path)
        }
        return internalInfo(context).internalFree
    }

    /**
     * Choix enregistré pour les modèles, la voix et les polices : « internal » ou « sd ».
     * Avant le choix par défaut (ensureDefaultBigStorage), on reste en interne pour éviter
     * de lire ou d'écrire sur la carte SD avant la migration.
     */
    fun bigStorageChosen(context: Context): String {
        val chosen = UserPreferences(context).prefs.getString(KEY_STORAGE_BIG_DIR, null)
        return if (chosen == LOCATION_SD) LOCATION_SD else LOCATION_INTERNAL
    }

    /** Emplacement effectif des modèles, voix et polices (repli interne si la carte SD est absente). */
    fun bigStorageLocation(context: Context): String =
        if (bigStorageChosen(context) == LOCATION_SD && sdDir(context) != null) LOCATION_SD else LOCATION_INTERNAL

    /** Dossier choisi pour les modèles d'IA, la voix hors ligne ou les polices importées. */
    fun bigDir(context: Context, kind: String): File {
        val base = if (bigStorageLocation(context) == LOCATION_SD) {
            sdDir(context) ?: context.filesDir
        } else {
            context.filesDir
        }
        val dir = File(base, kind)
        if (!IncognitoWriteGate.isIncognito(context)) runCatching { dir.mkdirs() }
        return dir
    }

    /** Emplacement effectif des exports/sauvegardes : « internal » ou « sd ». */
    fun exportsLocation(context: Context): String {
        val chosen = UserPreferences(context).prefs
            .getString(KEY_STORAGE_EXPORT_DIR, LOCATION_INTERNAL) ?: LOCATION_INTERNAL
        return if (chosen == LOCATION_SD && sdDir(context) != null) LOCATION_SD else LOCATION_INTERNAL
    }

    /** Dossier des exports/sauvegardes selon le choix courant (interne ou carte SD), créé si besoin. */
    fun exportDir(context: Context, kind: String): File {
        val base = if (exportsLocation(context) == LOCATION_SD) {
            sdDir(context) ?: context.filesDir
        } else {
            context.filesDir
        }
        val dir = File(base, kind)
        if (!IncognitoWriteGate.isIncognito(context)) runCatching { dir.mkdirs() }
        return dir
    }

    /** Écrit un fichier d'export ou de sauvegarde dans le stockage choisi (copie sur la carte SD si sélectionnée). */
    fun writeExport(context: Context, kind: String, name: String, bytes: ByteArray): Boolean {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return false
        return runCatching {
            val dir = exportDir(context, kind)
            val out = File(dir, name)
            out.outputStream().use { it.write(bytes) }
            out.length() == bytes.size.toLong()
        }.getOrDefault(false)
    }

    /**
     * Test de vitesse d'écriture : écrit un fichier de [bytes] octets dans [dir],
     * mesure le débit en Mo/s puis supprime le fichier. Retourne 0.0 en cas d'échec.
     */
    suspend fun measureSpeed(dir: File, bytes: Int = SPEED_TEST_BYTES): Double = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(dir, ".orhun_speed_test_${System.currentTimeMillis()}.tmp")
            val buffer = ByteArray(64 * 1024) { i -> (i and 0xFF).toByte() }
            var remaining = bytes
            val start = System.nanoTime()
            file.outputStream().use { out ->
                while (remaining > 0) {
                    val chunk = minOf(buffer.size, remaining)
                    out.write(buffer, 0, chunk)
                    remaining -= chunk
                }
                out.flush()
            }
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            val written = file.length()
            file.delete()
            speedFromBytesAndMillis(written, elapsedMs)
        }.getOrDefault(0.0)
    }

    /** Test de vitesse sur la carte SD ; null si aucune carte SD n'est disponible. */
    suspend fun testSdSpeed(context: Context): Double? {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return null
        val dir = sdDir(context) ?: return null
        return measureSpeed(dir)
    }

    /** Déplace exports et sauvegardes du stockage interne vers la carte SD (réversible). */
    suspend fun migrateExportsToSd(context: Context): MoveResult = withContext(Dispatchers.IO) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return@withContext MoveResult(0, false)
        val sd = sdDir(context) ?: return@withContext MoveResult(0, false)
        val result = moveDirs(context.filesDir, sd, listOf("exports", "backups"))
        if (result.ok) {
            UserPreferences(context).prefs.edit().putString(KEY_STORAGE_EXPORT_DIR, LOCATION_SD).apply()
        }
        result
    }

    /** Ramène exports et sauvegardes de la carte SD vers le stockage interne (retour en arrière). */
    suspend fun migrateExportsToInternal(context: Context): MoveResult = withContext(Dispatchers.IO) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return@withContext MoveResult(0, false)
        val prefs = UserPreferences(context)
        val sd = sdDir(context)
        val result = if (sd == null) {
            MoveResult(0, true)
        } else {
            moveDirs(sd, context.filesDir, listOf("exports", "backups"))
        }
        if (result.ok) {
            prefs.prefs.edit().putString(KEY_STORAGE_EXPORT_DIR, LOCATION_INTERNAL).apply()
        }
        result
    }

    private fun moveKinds(fromBase: File, toBase: File, kinds: List<String>): MoveResult {
        var moved = 0
        var bytes = 0L
        val done = mutableListOf<String>()
        for (kind in kinds) {
            val src = File(fromBase, kind)
            if (!src.exists()) continue
            val res = moveTree(src, File(toBase, kind))
            if (!res.ok) {
                // Retour en arrière pour les dossiers déjà déplacés.
                for (k in done) {
                    runCatching { moveTree(File(toBase, k), File(fromBase, k)) }
                }
                return MoveResult(0, false, 0)
            }
            moved += res.moved
            bytes += res.bytes
            done.add(kind)
        }
        return MoveResult(moved, true, bytes)
    }

    /**
     * Déplace modèles d'IA, voix hors ligne, polices importées et images des notes du stockage
     * interne vers la carte SD. Vérifie l'espace libre, décharge le modèle d'IA en mémoire et
     * annule les téléchargements en cours avant la copie. En cas d'échec, les dossiers déjà
     * déplacés sont ramenés en interne (retour en arrière).
     */
    suspend fun migrateBigToSd(context: Context): MoveResult = withContext(Dispatchers.IO) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return@withContext MoveResult(0, false)
        val sd = sdDir(context) ?: return@withContext MoveResult(0, false)
        val needed = BIG_KINDS.sumOf { dirSizeBytes(File(context.filesDir, it)) }
        if (needed > 0L && freeSpaceFor(sd.path) < needed + 1_000_000L) {
            return@withContext MoveResult(0, false)
        }
        runCatching { LlmEngine.cancelDownload() }
        runCatching { VoskEngine.cancelDownload() }
        runCatching { LlmEngine.unloadNow() }
        val result = moveKinds(context.filesDir, sd, BIG_KINDS)
        if (result.ok) {
            val prefs = UserPreferences(context)
            val custom = prefs.customFontPath
            if (custom.isNotBlank()) {
                val rebased = rebasePath(custom, File(context.filesDir, "fonts"), File(sd, "fonts"))
                if (rebased != custom) prefs.customFontPath = rebased
            }
            prefs.prefs.edit().putString(KEY_STORAGE_BIG_DIR, LOCATION_SD).apply()
            runCatching { LlmEngine.refresh(context) }
        }
        result
    }

    /**
     * Premier démarrage avec une carte SD : choisit la carte SD par défaut et y déplace
     * les modèles déjà présents en interne. Sans effet si un choix est déjà enregistré
     * ou si aucune carte SD n'est disponible.
     */
    suspend fun ensureDefaultBigStorage(context: Context): MoveResult? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) return@withContext null
        val prefs = UserPreferences(app).prefs
        if (prefs.contains(KEY_STORAGE_BIG_DIR)) return@withContext null
        sdDir(app) ?: return@withContext null
        val hasInternal = BIG_KINDS.any { dirSizeBytes(File(app.filesDir, it)) > 0L }
        if (!hasInternal) {
            prefs.edit().putString(KEY_STORAGE_BIG_DIR, LOCATION_SD).apply()
            return@withContext MoveResult(0, true)
        }
        val result = migrateBigToSd(app)
        if (!result.ok) {
            // Échec (espace insuffisant par exemple) : on garde les fichiers internes visibles.
            prefs.edit().putString(KEY_STORAGE_BIG_DIR, LOCATION_INTERNAL).apply()
        }
        result
    }

    /** Ramène modèles, voix, polices et images des notes de la carte SD vers le stockage interne. */
    suspend fun migrateBigToInternal(context: Context): MoveResult = withContext(Dispatchers.IO) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return@withContext MoveResult(0, false)
        runCatching { LlmEngine.cancelDownload() }
        runCatching { VoskEngine.cancelDownload() }
        runCatching { LlmEngine.unloadNow() }
        val sd = sdDir(context)
        val result = if (sd == null) MoveResult(0, true) else moveKinds(sd, context.filesDir, BIG_KINDS)
        if (result.ok) {
            val prefs = UserPreferences(context)
            if (sd != null) {
                val custom = prefs.customFontPath
                if (custom.isNotBlank()) {
                    val rebased = rebasePath(custom, File(sd, "fonts"), File(context.filesDir, "fonts"))
                    if (rebased != custom) prefs.customFontPath = rebased
                }
            }
            prefs.prefs.edit().putString(KEY_STORAGE_BIG_DIR, LOCATION_INTERNAL).apply()
            runCatching { LlmEngine.refresh(context) }
        }
        result
    }

    private fun moveDirs(fromBase: File, toBase: File, kinds: List<String>): MoveResult {
        var moved = 0
        var bytes = 0L
        var ok = true
        for (kind in kinds) {
            val srcDir = File(fromBase, kind)
            val dstDir = File(toBase, kind)
            val files = srcDir.listFiles()?.filter { it.isFile } ?: continue
            if (files.isEmpty()) continue
            runCatching { dstDir.mkdirs() }
            for (src in files) {
                val dst = File(dstDir, src.name)
                val res = runCatching {
                    val before = src.length()
                    src.copyTo(dst, overwrite = true)
                    // Validation d'intégrité basique : la taille copiée doit être identique.
                    if (dst.length() != before) {
                        dst.delete()
                        error("Taille différente après copie : ${src.name}")
                    }
                    if (!src.delete()) {
                        // La source n'a pas pu être supprimée : on annule la copie pour rester cohérent.
                        dst.delete()
                        error("Source non supprimée : ${src.name}")
                    }
                    before
                }
                res.onSuccess {
                    moved++
                    bytes += it
                }
                res.onFailure { ok = false }
            }
        }
        return MoveResult(moved, ok, bytes)
    }

    /** Supprime le cache et les fichiers *.tmp : retourne le nombre d'octets libérés. */
    suspend fun cleanTempFiles(context: Context): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        runCatching {
            context.cacheDir.listFiles()?.forEach { child ->
                freed += dirSizeBytes(child)
                child.deleteRecursively()
            }
            context.filesDir.listFiles()?.filter { it.isFile && it.name.endsWith(".tmp") }?.forEach { f ->
                freed += f.length()
                f.delete()
            }
        }
        freed
    }

    fun markSdRemoved(context: Context, at: Long = System.currentTimeMillis()) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        UserPreferences(context).prefs.edit().putLong(KEY_SD_REMOVED_AT, at).apply()
    }

    fun clearSdRemoved(context: Context) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        UserPreferences(context).prefs.edit().remove(KEY_SD_REMOVED_AT).apply()
    }

    fun sdRemovedAt(context: Context): Long =
        UserPreferences(context).prefs.getLong(KEY_SD_REMOVED_AT, 0L)

    /** Emplacement complet choisi (base, préférences, fichiers) : « internal » ou « sd ». */
    fun fullDataStorageChosen(context: Context): String {
        val chosen = UserPreferences(context).prefs
            .getString(KEY_STORAGE_FULL_DIR, LOCATION_INTERNAL) ?: LOCATION_INTERNAL
        return if (chosen == LOCATION_SD && sdDir(context) != null) LOCATION_SD else LOCATION_INTERNAL
    }

    /** Date de la dernière migration complète vers la carte SD (0 si aucune). */
    fun fullMigrationAt(context: Context): Long =
        UserPreferences(context).prefs.getLong(KEY_SD_FULL_MIGRATION_AT, 0L)

    /** Date de la dernière sauvegarde automatique réussie (0 si aucune). */
    fun lastAutoBackupAt(context: Context): Long =
        UserPreferences(context).prefs.getLong(KEY_SD_LAST_AUTO_BACKUP, 0L)

    /** Date de la dernière sauvegarde automatique en échec (0 si aucune). */
    fun lastAutoBackupErrorAt(context: Context): Long =
        UserPreferences(context).prefs.getLong(KEY_SD_LAST_AUTO_BACKUP_ERROR, 0L)
}
