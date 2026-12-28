package com.harputoglu.orhun.ai

import android.content.Context
import android.util.Log
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.StorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

sealed interface SttState {
    data object Idle : SttState
    data class Downloading(val lang: String, val downloaded: Long, val total: Long) : SttState
    data class Error(val message: String) : SttState
}

/**
 * Télécharge et installe les modèles de reconnaissance vocale hors ligne Vosk.
 * Les fichiers restent dans l'espace privé de l'application.
 */
object VoskEngine {
    private const val TAG = "VoskEngine"
    private const val MIN_VALID_SIZE_MARGIN = 4096L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<SttState>(SttState.Idle)
    val state: StateFlow<SttState> = _state

    @Volatile
    private var job: Job? = null

    /** Dossier des modèles vocaux : stockage interne ou carte SD selon le réglage de stockage. */
    fun rootDir(context: Context): File = StorageManager.bigDir(context, "vosk")

    fun modelDir(context: Context, model: SttModel): File = File(rootDir(context), model.folderName)

    fun isInstalled(context: Context, model: SttModel): Boolean = isValidModelDir(modelDir(context, model))

    /**
     * Deux structures existent dans les archives Vosk :
     * - récente : am/final.mdl, conf/, graph/ ;
     * - ancienne (ex. turc 0.3) : final.mdl, mfcc.conf, Gr.fst à la racine.
     */
    internal fun isValidModelDir(d: File): Boolean {
        if (!d.isDirectory) return false
        val hasAcoustic = File(d, "am").isDirectory || File(d, "final.mdl").isFile
        val hasConfig = File(d, "conf").isDirectory || File(d, "mfcc.conf").isFile
        val hasGraph = File(d, "graph").isDirectory || File(d, "Gr.fst").isFile || File(d, "HCLr.fst").isFile
        return hasAcoustic && hasConfig && hasGraph
    }

    /** Modèle installé pour la langue demandée uniquement (jamais un modèle d'une autre langue). */
    fun installedForLanguage(context: Context, lang: String): SttModel? {
        val model = VoskCatalog.forLanguage(lang) ?: return null
        return model.takeIf { isInstalled(context, it) }
    }

    fun isDownloading(): Boolean = job?.isActive == true

    /** Lance le téléchargement. Retourne faux si l'incognito le bloque. */
    fun download(context: Context, model: SttModel): Boolean {
        // Incognito : aucun téléchargement (pas d'internet).
        if (UserPreferences(context.applicationContext).incognito) return false
        if (job?.isActive == true) return true
        val app = context.applicationContext
        if (isInstalled(app, model)) {
            _state.value = SttState.Idle
            return true
        }
        // Efface une ancienne erreur pour que l'appelant distingue un nouvel échec.
        _state.value = SttState.Idle
        job = scope.launch {
            val dir = rootDir(app)
            val zipFile = File(dir, model.folderName + ".zip.part")
            val targetDir = modelDir(app, model)
            var conn: HttpURLConnection? = null
            try {
                if (isInstalled(app, model)) {
                    _state.value = SttState.Idle
                    return@launch
                }
                var existing = if (zipFile.exists()) zipFile.length() else 0L
                if (existing >= model.sizeBytes - MIN_VALID_SIZE_MARGIN) existing = 0L
                conn = (URL(model.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Orhun/1.0 (Android)")
                    if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
                }
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) error("HTTP $code")
                if (code == HttpURLConnection.HTTP_OK) existing = 0L
                val total = if (conn.contentLengthLong > 0) conn.contentLengthLong + existing else model.sizeBytes
                _state.value = SttState.Downloading(model.lang, existing, total)
                conn.inputStream.use { input ->
                    RandomAccessFile(zipFile, "rw").use { raf ->
                        raf.seek(existing)
                        val buffer = ByteArray(64 * 1024)
                        var done = existing
                        var lastUpdate = 0L
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            raf.write(buffer, 0, read)
                            done += read
                            if (done - lastUpdate >= 256 * 1024 || done >= total) {
                                lastUpdate = done
                                _state.value = SttState.Downloading(model.lang, done, total)
                            }
                        }
                    }
                }
                if (zipFile.length() < model.sizeBytes - MIN_VALID_SIZE_MARGIN) error("Téléchargement incomplet")

                // Décompression sécurisée (pas de sortie du dossier prévu).
                com.harputoglu.orhun.service.OfflineSpeechRecognizer.clearModelCache(targetDir.absolutePath)
                if (targetDir.exists()) targetDir.deleteRecursively()
                targetDir.mkdirs()
                val rootPath = dir.canonicalPath + File.separator
                ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val entry = zis.nextEntry ?: break
                        val out = File(dir, entry.name)
                        if (!out.canonicalPath.startsWith(rootPath)) continue
                        if (entry.isDirectory) {
                            out.mkdirs()
                        } else {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { os ->
                                while (true) {
                                    val r = zis.read(buf)
                                    if (r <= 0) break
                                    os.write(buf, 0, r)
                                }
                            }
                        }
                    }
                }
                zipFile.delete()
                if (!isInstalled(app, model)) error("Modèle invalide")
                _state.value = SttState.Idle
                // Si l'écoute du mot d'activation attend ce modèle, on la démarre maintenant.
                val prefs = UserPreferences(app)
                if (prefs.wakeWordEnabled && prefs.wakeWord.isNotBlank()) {
                    runCatching { com.harputoglu.orhun.service.WakeWordService.start(app) }
                }
            } catch (e: CancellationException) {
                _state.value = SttState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "download failed", e)
                _state.value = SttState.Error(e.message ?: "download")
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        return true
    }

    fun cancelDownload() {
        job?.cancel()
        job = null
        _state.value = SttState.Idle
    }

    fun delete(context: Context, model: SttModel) {
        if (com.harputoglu.orhun.util.IncognitoWriteGate.isIncognito(context)) {
            com.harputoglu.orhun.util.IncognitoWriteGate.notifyBlocked(context)
            return
        }
        job?.cancel()
        val targetDir = modelDir(context, model)
        com.harputoglu.orhun.service.OfflineSpeechRecognizer.clearModelCache(targetDir.absolutePath)
        targetDir.deleteRecursively()
        File(rootDir(context), model.folderName + ".zip.part").delete()
        _state.value = SttState.Idle
    }
}
