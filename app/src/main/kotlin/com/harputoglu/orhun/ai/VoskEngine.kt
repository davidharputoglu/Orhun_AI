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

    fun isInstalled(context: Context, model: SttModel): Boolean {
        val d = modelDir(context, model)
        return File(d, "conf").isDirectory && (File(d, "am").exists() || File(d, "graph").exists())
    }

    /** Modèle dans la langue demandée, sinon le premier modèle installé. */
    fun installedForLanguage(context: Context, lang: String): SttModel? {
        VoskCatalog.forLanguage(lang)?.let { if (isInstalled(context, it)) return it }
        return VoskCatalog.models.firstOrNull { isInstalled(context, it) }
    }

    fun download(context: Context, model: SttModel) {
        // Incognito : aucun téléchargement (pas d'internet).
        if (UserPreferences(context.applicationContext).incognito) return
        if (job?.isActive == true) return
        val app = context.applicationContext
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
        modelDir(context, model).deleteRecursively()
        File(rootDir(context), model.folderName + ".zip.part").delete()
        _state.value = SttState.Idle
    }
}
