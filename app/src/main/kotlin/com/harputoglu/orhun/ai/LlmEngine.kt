package com.harputoglu.orhun.ai

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.ChildFilter
import com.harputoglu.orhun.util.HabitStore
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.util.StorageManager
import com.harputoglu.orhun.util.StyleStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

sealed interface EngineState {
    data object NoModel : EngineState
    data class Downloading(val modelId: String, val downloaded: Long, val total: Long) : EngineState
    data class Loading(val modelId: String) : EngineState
    data class Ready(val modelId: String, val desc: String) : EngineState
    data class Error(val message: String) : EngineState
}

data class GenerateResult(
    val text: String,
    val errorCode: Int = 0,
    val cancelled: Boolean = false,
    /** Code HTTP de la réponse en ligne, ou 0 si la requête n’a pas abouti à une réponse HTTP. */
    val httpStatus: Int = 0,
    /** Délai conseillé par le service avant de réessayer (0 si inconnu). */
    val retryAfterMs: Long = 0L
) {
    val isSuccess: Boolean get() = errorCode == 0 && !cancelled && text.isNotBlank()

    companion object {
        /** Échec local sans détail. */
        const val ERROR_LOCAL = -1
        /** Demande trop longue pour le contexte du modèle. */
        const val ERROR_CONTEXT = -2
        /** Aucun modèle local installé. */
        const val ERROR_LOCAL_MISSING = -20
        /** Chargement du modèle local impossible. */
        const val ERROR_LOCAL_LOAD = -21
        /** Invite système vide pour le modèle local. */
        const val ERROR_LOCAL_PROMPT = -22
        /** Mémoire insuffisante pour charger ou exécuter le modèle local. */
        const val ERROR_MEMORY = -23
        /** Bibliothèque native absente ou incompatible avec le processeur de l'appareil. */
        const val ERROR_LOCAL_NATIVE = -24
        /** IA en ligne désactivée ou non autorisée. */
        const val ERROR_ONLINE_DISABLED = -30
        /** Échec en ligne sans détail. */
        const val ERROR_ONLINE = -31
        /** Délai dépassé (modèle local ou service en ligne). */
        const val ERROR_TIMEOUT = -32
        /** Clé API refusée par le service en ligne. */
        const val ERROR_ONLINE_KEY = -33
        /** Quota atteint (données internet ou service en ligne). */
        const val ERROR_ONLINE_QUOTA = -34
        /** Réseau indisponible ou service en ligne injoignable. */
        const val ERROR_ONLINE_NETWORK = -35
        /** Modèle ou adresse refusé par le service en ligne. */
        const val ERROR_ONLINE_CONFIG = -36
        /** Erreur temporaire du service en ligne. */
        const val ERROR_ONLINE_SERVER = -37
        /** Réponse vide du service en ligne. */
        const val ERROR_ONLINE_EMPTY = -38
    }
}

/** Messages lisibles et choix de la cause à afficher pour les erreurs d'IA. */
object AiErrors {
    /** Vrai si le résultat porte une cause en ligne précise (clé, quota, réseau, etc.). */
    fun hasOnlineCause(result: GenerateResult): Boolean = when (result.errorCode) {
        GenerateResult.ERROR_ONLINE_DISABLED,
        GenerateResult.ERROR_ONLINE_KEY,
        GenerateResult.ERROR_ONLINE_QUOTA,
        GenerateResult.ERROR_ONLINE_NETWORK,
        GenerateResult.ERROR_ONLINE_CONFIG,
        GenerateResult.ERROR_ONLINE_SERVER,
        GenerateResult.ERROR_ONLINE_EMPTY -> true
        else -> false
    }

    /** Choisit la cause la plus utile entre un échec en ligne et un échec local. */
    fun preferredFailure(online: GenerateResult?, local: GenerateResult?): GenerateResult {
        val o = online?.takeIf { it.text.isBlank() && it.errorCode != 0 }
        val l = local?.takeIf { it.text.isBlank() && it.errorCode != 0 }
        if (o == null) return l ?: GenerateResult("", GenerateResult.ERROR_LOCAL)
        if (l == null) return o
        val localWeak = l.errorCode == GenerateResult.ERROR_LOCAL || l.errorCode == GenerateResult.ERROR_TIMEOUT
        return when {
            hasOnlineCause(o) && (localWeak || l.cancelled) -> o
            // Échec local sans détail + échec en ligne : préférer la cause en ligne.
            o.errorCode == GenerateResult.ERROR_ONLINE && (l.errorCode == GenerateResult.ERROR_LOCAL || l.cancelled) -> o
            localWeak && o.errorCode != GenerateResult.ERROR_ONLINE -> o
            else -> l
        }
    }

    /** Ressource texte du message à afficher pour ce résultat. */
    fun messageRes(result: GenerateResult): Int = when {
        result.cancelled -> R.string.ai_cancelled
        result.errorCode == GenerateResult.ERROR_LOCAL_MISSING -> R.string.ai_not_installed
        result.errorCode == GenerateResult.ERROR_LOCAL_LOAD -> R.string.ai_error_load
        result.errorCode == GenerateResult.ERROR_LOCAL_NATIVE -> R.string.ai_error_native
        result.errorCode == GenerateResult.ERROR_MEMORY -> R.string.ai_error_memory
        result.errorCode == GenerateResult.ERROR_CONTEXT -> R.string.ai_error_context
        result.errorCode == GenerateResult.ERROR_TIMEOUT -> R.string.ai_error_timeout
        result.errorCode == GenerateResult.ERROR_ONLINE_DISABLED -> R.string.ai_error_online_disabled
        result.errorCode == GenerateResult.ERROR_ONLINE_KEY -> R.string.ai_error_online_key
        result.errorCode == GenerateResult.ERROR_ONLINE_QUOTA -> R.string.ai_error_online_quota
        result.errorCode == GenerateResult.ERROR_ONLINE_NETWORK -> R.string.ai_error_online_network
        result.errorCode == GenerateResult.ERROR_ONLINE_CONFIG -> R.string.ai_error_online_config
        result.errorCode == GenerateResult.ERROR_ONLINE_SERVER -> R.string.ai_error_online_server
        result.errorCode == GenerateResult.ERROR_ONLINE_EMPTY -> R.string.ai_error_online_empty
        result.errorCode == GenerateResult.ERROR_ONLINE -> R.string.finsearch_online_failed
        else -> R.string.ai_error_generic
    }

    fun message(context: Context, result: GenerateResult): String = context.getString(messageRes(result))
}

/** Cause d'un échec local : bibliothèque native incompatible, mémoire ou erreur générique. */
internal fun classifyLocalFailure(error: Throwable): Int = when (error) {
    is LinkageError -> GenerateResult.ERROR_LOCAL_NATIVE
    is OutOfMemoryError -> GenerateResult.ERROR_MEMORY
    else -> GenerateResult.ERROR_LOCAL
}

/**
 * Moteur d'IA hors ligne : télécharge un modèle GGUF libre, le charge dans llama.cpp
 * et génère les réponses. Tout reste sur l'appareil.
 */
object LlmEngine {
    private const val TAG = "LlmEngine"
    private const val MIN_VALID_SIZE_MARGIN = 4096L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadMutex = Mutex()
    private val genMutex = Mutex()
    private val generationIds = AtomicLong(0L)

    private val _state = MutableStateFlow<EngineState>(EngineState.NoModel)
    val state: StateFlow<EngineState> = _state

    @Volatile
    private var handle: Long = 0L

    @Volatile
    private var loadedModelId: String? = null
    @Volatile
    private var lastLoadErrorCode: Int = GenerateResult.ERROR_LOCAL_LOAD

    @Volatile
    private var downloadJob: Job? = null

    /** Dossier des modèles : stockage interne ou carte SD selon le réglage de stockage. */
    fun modelsDir(context: Context): File = StorageManager.bigDir(context, "models")

    fun modelFile(context: Context, model: ModelInfo): File = File(modelsDir(context), model.fileName)

    fun isInstalled(context: Context, model: ModelInfo): Boolean {
        val f = modelFile(context, model)
        return f.exists() && f.length() >= model.sizeBytes - MIN_VALID_SIZE_MARGIN
    }

    fun installedModel(context: Context): ModelInfo? {
        val app = context.applicationContext
        val installed = installedModels(app)
        if (installed.isEmpty()) return null
        val prefs = runCatching { UserPreferences(app) }.getOrNull()
        val wanted = runCatching { prefs?.activeModelId ?: "" }.getOrDefault("")
        // Sur un téléphone à RAM faible, choisir Qwen2.5 0.5B automatiquement
        // tant que l'utilisateur n'a pas choisi lui-même un autre modèle.
        if (prefs != null && !prefs.activeModelManual) {
            val profile = runCatching { DeviceProfiles.collect(app) }.getOrNull()
            val auto = profile?.let { ModelAdvisor.preferredInstalled(it, installed) }
            if (auto != null) {
                if (wanted != auto.id && wanted != auto.fileName) {
                    runCatching { prefs.activeModelId = auto.id }
                }
                return auto
            }
        }
        return installed.firstOrNull { it.id == wanted || it.fileName == wanted } ?: installed.first()
    }

    /** Tous les modèles installés : catalogue vérifié puis modèles Hugging Face téléchargés. */
    fun installedModels(context: Context): List<ModelInfo> {
        val all = ModelCatalog.models + loadRegistry(context)
        val seen = HashSet<String>()
        return all.filter { model -> isInstalled(context, model) && seen.add(model.fileName) }
    }

    /** Choisit le modèle actif parmi les modèles installés (sans rien télécharger). */
    fun selectModel(context: Context, model: ModelInfo) {
        val app = context.applicationContext
        if (!isInstalled(app, model)) return
        UserPreferences(app).activeModelId = model.id
        UserPreferences(app).activeModelManual = true
        scope.launch {
            loadMutex.withLock {
                if (loadedModelId != model.id) unloadLocked()
            }
            refresh(app)
        }
    }

    // Registre des modèles téléchargés depuis Hugging Face (hors liste vérifiée).
    private fun registryFile(context: Context): File = File(modelsDir(context), "installed.json")

    private fun loadRegistry(context: Context): List<ModelInfo> {
        val f = registryFile(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val fileName = o.optString("fileName")
                if (fileName.isBlank() || fileName.contains("/") || fileName.contains("..")) return@mapNotNull null
                ModelInfo(
                    id = o.optString("id", fileName),
                    displayName = o.optString("displayName", fileName),
                    fileName = fileName,
                    url = o.optString("url", ""),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    nCtx = o.optInt("nCtx", 4096).coerceIn(1024, 16384),
                    recommended = false,
                    license = o.optString("license", ""),
                    parameterCount = o.optLong("parameterCount", 0L).coerceAtLeast(0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun readRegistryRaw(context: Context): List<Pair<String, JSONObject>> {
        val f = registryFile(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                o.optString("fileName") to o
            }
        }.getOrDefault(emptyList())
    }

    private fun saveToRegistry(context: Context, model: ModelInfo) {
        val entries = readRegistryRaw(context).filter { it.first != model.fileName } + (model.fileName to JSONObject().apply {
            put("id", model.id)
            put("displayName", model.displayName)
            put("fileName", model.fileName)
            put("url", model.url)
            put("sizeBytes", model.sizeBytes)
            put("nCtx", model.nCtx)
            put("license", model.license)
            put("parameterCount", model.parameterCount)
        })
        runCatching {
            val arr = JSONArray()
            entries.forEach { arr.put(it.second) }
            registryFile(context).writeText(arr.toString())
        }
    }

    private fun removeFromRegistry(context: Context, fileName: String) {
        val entries = readRegistryRaw(context).filter { it.first != fileName }
        runCatching {
            val arr = JSONArray()
            entries.forEach { arr.put(it.second) }
            registryFile(context).writeText(arr.toString())
        }
    }

    /** Synchronise l'état affiché avec les modèles réellement présents. */
    fun refresh(context: Context) {
        val current = _state.value
        if (current is EngineState.Downloading || current is EngineState.Loading) return
        val installed = installedModel(context)
        _state.value = if (installed != null && loadedModelId == installed.id && handle != 0L) {
            EngineState.Ready(installed.id, "")
        } else {
            EngineState.NoModel
        }
    }

    fun download(context: Context, model: ModelInfo) {
        // Incognito : aucun téléchargement (pas d'internet).
        if (UserPreferences(context.applicationContext).incognito) return
        if (downloadJob?.isActive == true) return
        val app = context.applicationContext
        downloadJob = scope.launch {
            val dir = modelsDir(app)
            val target = File(dir, model.fileName + ".part")
            val finalFile = File(dir, model.fileName)
            var conn: HttpURLConnection? = null
            try {
                var existing = if (target.exists()) target.length() else 0L
                if (existing >= model.sizeBytes - MIN_VALID_SIZE_MARGIN) existing = 0L

                conn = (URL(model.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Orhun/1.0 (Android)")
                    // Jeton Hugging Face seulement pour les fichiers hébergés par Hugging Face.
                    runCatching {
                        if (URL(model.url).host.equals("huggingface.co", ignoreCase = true)) {
                            val hfToken = HfSearch.token(app)
                            if (hfToken.isNotBlank()) {
                                setRequestProperty("Authorization", "Bearer $hfToken")
                            }
                        }
                    }
                    if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
                }
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    error("HTTP $code")
                }
                if (code == HttpURLConnection.HTTP_OK) existing = 0L
                val total = if (conn.contentLengthLong > 0) conn.contentLengthLong + existing else model.sizeBytes
                _state.value = EngineState.Downloading(model.id, existing, total)

                conn.inputStream.use { input ->
                    RandomAccessFile(target, "rw").use { raf ->
                        raf.seek(existing)
                        val buffer = ByteArray(128 * 1024)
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
                                _state.value = EngineState.Downloading(model.id, done, total)
                            }
                        }
                    }
                }
                val len = target.length()
                if (len < model.sizeBytes - MIN_VALID_SIZE_MARGIN) error("Téléchargement incomplet ($len octets)")
                if (finalFile.exists()) finalFile.delete()
                if (!target.renameTo(finalFile)) error("Renommage impossible")
                saveToRegistry(app, model.copy(fileName = finalFile.name, sizeBytes = finalFile.length()))
                // Le modèle qui vient d'être téléchargé devient le modèle actif.
                UserPreferences(app).activeModelId = model.id
                UserPreferences(app).activeModelManual = false
                _state.value = EngineState.NoModel
                refresh(app)
            } catch (e: CancellationException) {
                _state.value = EngineState.NoModel
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "download failed", e)
                _state.value = EngineState.Error(e.message ?: "download")
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.value = EngineState.NoModel
    }

    fun deleteModel(context: Context, model: ModelInfo) {
        if (com.harputoglu.orhun.util.IncognitoWriteGate.isIncognito(context)) {
            com.harputoglu.orhun.util.IncognitoWriteGate.notifyBlocked(context)
            return
        }
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        scope.launch {
            loadMutex.withLock {
                unloadLocked()
                File(modelsDir(app), model.fileName).delete()
                File(modelsDir(app), model.fileName + ".part").delete()
                removeFromRegistry(app, model.fileName)
                if (prefs.activeModelId == model.id || prefs.activeModelId == model.fileName) {
                    prefs.activeModelId = ""
                    prefs.activeModelManual = false
                }
                _state.value = EngineState.NoModel
            }
            refresh(app)
        }
    }

    fun unload() {
        scope.launch { loadMutex.withLock { unloadLocked() } }
    }

    /** Décharge le modèle immédiatement (avant un déplacement vers la carte SD). */
    suspend fun unloadNow() {
        loadMutex.withLock { unloadLocked() }
    }

    private fun unloadLocked() {
        if (handle != 0L) {
            runCatching { LlmNative.nativeFree(handle) }
            handle = 0L
        }
        loadedModelId = null
    }

    private suspend fun ensureLoaded(context: Context, model: ModelInfo): Long {
        if (handle != 0L && loadedModelId == model.id) return handle
        return loadMutex.withLock {
            if (handle != 0L && loadedModelId == model.id) return@withLock handle
            lastLoadErrorCode = GenerateResult.ERROR_LOCAL_LOAD
            unloadLocked()
            val file = modelFile(context, model)
            if (!file.exists()) return@withLock 0L
            val available = availableMemoryBytes(context)
            if (available > 0 && model.sizeBytes > 0 && model.sizeBytes > available) {
                lastLoadErrorCode = GenerateResult.ERROR_MEMORY
                _state.value = EngineState.Error("memory")
                return@withLock 0L
            }
            val profile = runCatching { DeviceProfiles.collect(context) }.getOrNull()
            if (profile != null && !profile.supportsNativeLlm) {
                lastLoadErrorCode = GenerateResult.ERROR_LOCAL_NATIVE
                _state.value = EngineState.Error("native")
                return@withLock 0L
            }
            _state.value = EngineState.Loading(model.id)
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            val h = try {
                LlmNative.nativeInit(file.absolutePath, model.nCtx, threads)
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "nativeInit out of memory", e)
                lastLoadErrorCode = GenerateResult.ERROR_MEMORY
                _state.value = EngineState.Error("memory")
                return@withLock 0L
            } catch (e: LinkageError) {
                Log.e(TAG, "native library incompatible", e)
                lastLoadErrorCode = classifyLocalFailure(e)
                _state.value = EngineState.Error("native")
                return@withLock 0L
            }
            if (h == 0L) {
                _state.value = EngineState.Error("load")
                return@withLock 0L
            }
            handle = h
            loadedModelId = model.id
            val desc = runCatching { LlmNative.nativeModelDesc(h) }.getOrDefault("")
            _state.value = EngineState.Ready(model.id, desc)
            h
        }
    }

    /** Nouvel identifiant unique pour une génération (utilisé par [cancelGeneration]). */
    fun newGenerationId(): Long = generationIds.incrementAndGet()

    /**
     * Génère une réponse à partir de l'historique (dernier message = demande de l'utilisateur).
     * [onToken] est appelé depuis un thread de fond avec chaque morceau de texte.
     * [generationId] permet d'annuler cette génération sans toucher aux autres.
     */
    suspend fun generate(
        context: Context,
        history: List<ChatTurn>,
        maxTokens: Int = -1,
        temperature: Float = -1f,
        generationId: Long = newGenerationId(),
        systemOverride: String? = null,
        onToken: (String) -> Unit = {}
    ): GenerateResult = try {
        generateInternal(context, history, maxTokens, temperature, generationId, onToken, systemOverride)
    } catch (e: CancellationException) {
        throw e
    } catch (e: OutOfMemoryError) {
        Log.e(TAG, "generate out of memory", e)
        GenerateResult("", errorCode = classifyLocalFailure(e))
    } catch (e: LinkageError) {
        Log.e(TAG, "native library incompatible", e)
        GenerateResult("", errorCode = classifyLocalFailure(e))
    } catch (e: Exception) {
        Log.e(TAG, "generate failed", e)
        GenerateResult("", errorCode = classifyLocalFailure(e))
    }

    private suspend fun generateInternal(
        context: Context,
        history: List<ChatTurn>,
        maxTokens: Int,
        temperature: Float,
        generationId: Long,
        onToken: (String) -> Unit,
        systemOverride: String?
    ): GenerateResult {
        val model = installedModel(context) ?: return GenerateResult("", errorCode = -20)
        val h = ensureLoaded(context, model)
        if (h == 0L) return GenerateResult("", errorCode = lastLoadErrorCode)

        val prefs = UserPreferences(context)
        val effectiveMaxTokens = if (maxTokens > 0) maxTokens else prefs.aiMaxTokens
        val effectiveTemperature = if (temperature >= 0f) temperature else prefs.aiTemperature
        var system = systemOverride ?: PromptBuilder.systemPrompt(
            prefs.aiName, prefs.aiPersonality, prefs.uiLanguage, prefs.aiAppellations
        )
        if (systemOverride == null) {
            if (prefs.styleLearningEnabled && !prefs.incognito) {
                val hint = runCatching { StyleStore.hint(context, prefs) }.getOrDefault("")
                if (hint.isNotBlank()) system = system + "\n" + hint
            }
            if (!prefs.incognito) {
                val habitHint = runCatching { HabitStore.promptHint(context, prefs.activeProfileId, prefs.uiLanguage) }.getOrDefault("")
                if (habitHint.isNotBlank()) system = system + "\n" + habitHint
            }
        }
        val turns = PromptBuilder.buildTurns(system, history)
        val roles = turns.map { it.role }.toTypedArray()
        val contents = turns.map { it.content }.toTypedArray()
        val prompt = String(LlmNative.nativeChatPrompt(h, roles, contents, true), Charsets.UTF_8)
        if (prompt.isEmpty()) return GenerateResult("", errorCode = -22)

        return genMutex.withLock {
            if (handle != h) return@withLock GenerateResult("", errorCode = -21)
            val buffer = StringBuilder()
            val rc = LlmNative.nativeGenerate(
                h, prompt, effectiveMaxTokens, effectiveTemperature, 0.9f, 40, generationId,
                object : LlmNative.TokenCallback {
                    override fun onToken(bytes: ByteArray) {
                        val piece = String(bytes, Charsets.UTF_8)
                        if (piece.isNotEmpty()) {
                            buffer.append(piece)
                            runCatching { onToken(piece) }
                        }
                    }
                }
            )
            val raw = buffer.toString()
            val safe = if (raw.isNotBlank() && ProfileStore.isChildRestricted(prefs)) {
                runCatching { ChildFilter.filterResponse(raw) }.getOrDefault(raw)
            } else {
                raw
            }
            when {
                rc == -4 -> GenerateResult(raw, cancelled = true)
                rc < 0 -> GenerateResult(raw, errorCode = rc)
                else -> GenerateResult(safe)
            }
        }
    }

    /** Mémoire libre approximative de l'appareil, en octets (0 si inconnue). */
    private fun availableMemoryBytes(context: Context): Long = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return@runCatching 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.availMem
    }.getOrDefault(0L)

    /** Annule uniquement la génération [generationId], pas les autres en cours ou à venir. */
    fun cancelGeneration(generationId: Long) {
        runCatching { LlmNative.nativeCancel(generationId) }
    }
}
