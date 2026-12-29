package com.harputoglu.orhun.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.net.Http
import com.harputoglu.orhun.receiver.UpdateInstallReceiver
import com.harputoglu.orhun.receiver.UpdateReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Résultat d'une vérification ou d'une installation de mise à jour. */
enum class UpdateOutcome {
    DISABLED,
    UP_TO_DATE,
    NEEDS_PERMISSION,
    INSTALLED,
    INSTALL_STARTED,
    BLOCKED,
    NO_NETWORK,
    ERROR
}

data class UpdateResult(
    val outcome: UpdateOutcome,
    val version: String = "",
    val message: String = ""
)

/** Version publiée sur GitHub avec l'APK à télécharger. */
data class UpdateInfo(
    val version: String,
    val tag: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val notes: String
)

/**
 * Mise à jour automatique depuis les GitHub Releases du dépôt.
 *
 * - Vérifie la dernière version publiée (pas plus d'une fois toutes les 6 h par défaut,
 *   ou immédiatement sur demande dans les paramètres).
 * - Télécharge l'APK officiel et vérifie que le paquet et la signature correspondent
 *   à l'application installée avant toute installation.
 * - Installation silencieuse si l'appareil est rooté (`su` + `pm install -r`).
 *   Sinon Android demande la confirmation habituelle (ou l'autorisation « installer des
 *   applications inconnues » une première fois).
 * - Jamais en mode incognito ; le réglage est désactivé par défaut et sert de consentement.
 */
object UpdateManager {

    const val REPO = "davidharputoglu/Orhun_AI"
    const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    const val ACTION_CHECK_UPDATE = "com.harputoglu.orhun.action.CHECK_UPDATE"
    const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    private const val ALARM_REQUEST_CODE = 9301
    private const val DOWNLOAD_DIR = "updates"
    private const val DOWNLOAD_NAME = "update.apk"
    private const val DOWNLOAD_TEMP = "update.apk.part"
    private const val MIN_APK_BYTES = 1_000_000L

    const val STATUS_NEVER = ""
    const val STATUS_CHECKING = "checking"
    const val STATUS_DOWNLOADING = "downloading"
    const val STATUS_UP_TO_DATE = "up_to_date"
    const val STATUS_INSTALLED = "installed"
    const val STATUS_CONFIRM_INSTALL = "confirm_install"
    const val STATUS_NEEDS_PERMISSION = "needs_permission"
    const val STATUS_NO_NETWORK = "no_network"
    const val STATUS_ERROR = "error"
    const val STATUS_BLOCKED = "blocked"
    const val STATUS_DISABLED = "disabled"

    // ---------- Fonctions pures (testables en JVM) ----------

    /** Extrait la version numérique (« v0.2.1 » → « 0.2.1 »). */
    fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("(\\d+(?:\\.\\d+)*)").find(trimmed)?.value ?: trimmed
    }

    /** Compare deux versions numériques : négatif si a < b, 0 si égales, positif si a > b. */
    fun compareVersions(a: String, b: String): Int {
        val pa = normalizeVersion(a).split('.').map { it.toIntOrNull() ?: 0 }
        val pb = normalizeVersion(b).split('.').map { it.toIntOrNull() ?: 0 }
        val size = maxOf(pa.size, pb.size)
        for (i in 0 until size) {
            val diff = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
            if (diff != 0) return diff
        }
        return 0
    }

    fun isNewer(remote: String, current: String): Boolean =
        compareVersions(remote, current) > 0

    /** Version de la dernière release publiée (null si JSON invalide, brouillon ou pré-release). */
    fun latestVersionFromJson(json: String): String? = runCatching {
        val root = JSONObject(json)
        if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) return@runCatching null
        val tag = root.optString("tag_name", "").ifBlank { root.optString("name", "") }
        normalizeVersion(tag).takeIf { v -> v.isNotBlank() && v.any { it.isDigit() } }
    }.getOrNull()

    /**
     * Analyse la réponse de l'API GitHub et retourne la mise à jour disponible,
     * ou null si la version installée est déjà à jour (ou si aucun APK valide n'existe).
     */
    fun parseLatestRelease(json: String, currentVersion: String): UpdateInfo? = runCatching {
        val root = JSONObject(json)
        if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) return@runCatching null
        val tag = root.optString("tag_name", "").ifBlank { root.optString("name", "") }
        val version = normalizeVersion(tag)
        if (version.isBlank() || !isNewer(version, currentVersion)) return@runCatching null

        val assets = root.optJSONArray("assets") ?: return@runCatching null
        var bestUrl: String? = null
        var bestSize = 0L
        var bestScore = 0
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val lower = name.lowercase()
            if (!lower.endsWith(".apk")) continue
            if (lower.contains("unsigned")) continue
            val url = asset.optString("browser_download_url", "")
            // Uniquement les fichiers du dépôt officiel.
            if (!url.startsWith("https://github.com/$REPO/releases/download/")) continue
            val size = asset.optLong("size", 0L)
            if (size in 1 until MIN_APK_BYTES) continue
            // Préfère l'APK release signé à l'APK debug s'il y en a plusieurs.
            val score = if (lower.contains("debug")) 1 else 2
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
                bestSize = size
            }
        }
        val url = bestUrl ?: return@runCatching null
        UpdateInfo(
            version = version,
            tag = tag,
            downloadUrl = url,
            sizeBytes = bestSize,
            notes = root.optString("body", "").take(600)
        )
    }.getOrNull()

    // ---------- Accès réseau et téléchargement ----------

    fun appVersionName(context: Context): String = runCatching {
        context.applicationContext.packageManager
            .getPackageInfo(context.applicationContext.packageName, 0).versionName
    }.getOrNull() ?: "0.0"

    fun appVersionCode(context: Context): Long = runCatching {
        val info = context.applicationContext.packageManager
            .getPackageInfo(context.applicationContext.packageName, 0)
        info.longVersionCode
    }.getOrDefault(0L)

    fun statusCode(result: UpdateResult): String = when (result.outcome) {
        UpdateOutcome.DISABLED -> STATUS_DISABLED
        UpdateOutcome.UP_TO_DATE -> STATUS_UP_TO_DATE
        UpdateOutcome.NEEDS_PERMISSION -> STATUS_NEEDS_PERMISSION
        UpdateOutcome.INSTALLED -> STATUS_INSTALLED
        UpdateOutcome.INSTALL_STARTED -> STATUS_CONFIRM_INSTALL
        UpdateOutcome.BLOCKED -> STATUS_BLOCKED
        UpdateOutcome.NO_NETWORK -> STATUS_NO_NETWORK
        UpdateOutcome.ERROR -> STATUS_ERROR
    }

    private fun networkAvailable(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    private fun downloadDir(context: Context): File =
        File(context.applicationContext.cacheDir, DOWNLOAD_DIR)

    private fun cachedApk(context: Context): File = File(downloadDir(context), DOWNLOAD_NAME)

    /** Télécharge l'APK dans le cache ; renvoie le fichier vérifié ou null. */
    private suspend fun downloadUpdate(
        context: Context,
        info: UpdateInfo,
        onStatus: (String) -> Unit
    ): File? {
        val app = context.applicationContext
        val dir = downloadDir(app).apply { mkdirs() }
        val dest = File(dir, DOWNLOAD_NAME)

        // Réutilise un APK déjà téléchargé pour cette version (après autorisation, par exemple).
        val prefs = UserPreferences(app)
        if (dest.isFile && prefs.updateDownloadedVersion == info.version && verifyApk(app, dest)) {
            return dest
        }

        val usable = runCatching { dir.usableSpace }.getOrDefault(0L)
        if (info.sizeBytes > 0 && usable in 1 until info.sizeBytes + 20L * 1024L * 1024L) return null

        val part = File(dir, DOWNLOAD_TEMP)
        runCatching { if (part.exists()) part.delete() }
        onStatus(STATUS_DOWNLOADING)
        val ok = Http.download(
            url = info.downloadUrl,
            dest = part,
            timeoutMs = 30_000,
            headers = mapOf("Accept" to "application/octet-stream")
        )
        if (!ok || !part.isFile) {
            runCatching { part.delete() }
            return null
        }
        if (info.sizeBytes > 0 && part.length() != info.sizeBytes) {
            runCatching { part.delete() }
            AppLog.log("Update", "taille APK incorrecte : ${part.length()} au lieu de ${info.sizeBytes}")
            return null
        }
        runCatching { if (dest.exists()) dest.delete() }
        val moved = part.renameTo(dest) || runCatching {
            part.copyTo(dest, overwrite = true)
            part.delete()
            true
        }.getOrDefault(false)
        if (!moved) {
            runCatching { part.delete() }
            return null
        }
        return dest
    }

    // ---------- Vérification de signature ----------

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun signerDigests(
        pm: PackageManager,
        info: android.content.pm.PackageInfo
    ): Set<String> = runCatching {
        val signing = info.signingInfo ?: return emptySet()
        val signatures = if (signing.hasMultipleSigners()) {
            signing.apkContentsSigners
        } else {
            signing.signingCertificateHistory
        }
        signatures.map { sha256(it.toByteArray()) }.toSet()
    }.getOrDefault(emptySet())

    /**
     * Vrai si l'APK téléchargé porte le même nom de paquet, une version au moins égale
     * et une signature identique à l'application installée.
     */
    fun verifyApk(context: Context, file: File): Boolean = runCatching {
        if (!file.isFile || file.length() < MIN_APK_BYTES) return false
        val pm = context.applicationContext.packageManager
        val pkg = context.applicationContext.packageName
        val current = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        val archive = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: return false
        if (archive.packageName != pkg) return false
        if (archive.longVersionCode < current.longVersionCode) return false
        val currentDigests = signerDigests(pm, current)
        val archiveDigests = signerDigests(pm, archive)
        archiveDigests.isNotEmpty() && currentDigests.any { it in archiveDigests }
    }.getOrDefault(false)

    // ---------- Installation ----------

    sealed interface InstallOutcome {
        data object SilentSuccess : InstallOutcome
        data object UserActionStarted : InstallOutcome
        data object NeedsPermission : InstallOutcome
        data class Failed(val reason: String) : InstallOutcome
    }

    /** Vrai si `su` accorde un accès root (installation silencieuse possible). */
    fun hasRoot(): Boolean = runCatching {
        val process = ProcessBuilder("su", "-c", "id")
            .redirectErrorStream(true)
            .start()
        val out = process.inputStream.bufferedReader().use { it.readText() }
        val finished = process.waitFor(5, TimeUnit.SECONDS)
        if (!finished) {
            process.destroy()
            false
        } else {
            process.exitValue() == 0 && out.contains("uid=0")
        }
    }.getOrDefault(false)

    private fun rootInstall(context: Context, file: File): Boolean = runCatching {
        val remote = "/data/local/tmp/orhun_update.apk"
        val path = file.absolutePath.replace("\"", "")
        val cmd = "cp \"$path\" $remote && pm install -r $remote; rc=\$?; rm -f $remote; exit \$rc"
        val process = ProcessBuilder("su", "-c", cmd)
            .redirectErrorStream(true)
            .start()
        val out = process.inputStream.bufferedReader().use { it.readText() }
        val finished = process.waitFor(120, TimeUnit.SECONDS)
        if (!finished) process.destroy()
        val ok = finished && process.exitValue() == 0 && out.contains("Success")
        AppLog.log("Update", if (ok) "installation silencieuse réussie" else "installation silencieuse échouée : ${out.take(200)}")
        ok
    }.getOrDefault(false)

    private fun userInstall(context: Context, file: File): Boolean = runCatching {
        val app = context.applicationContext
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setSize(file.length())
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            file.inputStream().use { input ->
                session.openWrite("orhun-update.apk", 0, file.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(app, UpdateInstallReceiver::class.java)
                .setAction(UpdateInstallReceiver.ACTION_INSTALL_RESULT)
            val pending = PendingIntent.getBroadcast(
                app,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            session.commit(pending.intentSender)
        }
        true
    }.getOrDefault(false)

    /** Installe l'APK : silencieux si root, sinon confirmation Android ou permission manquante. */
    fun installApk(context: Context, file: File): InstallOutcome {
        val app = context.applicationContext
        if (hasRoot() && rootInstall(app, file)) return InstallOutcome.SilentSuccess
        if (!app.packageManager.canRequestPackageInstalls()) return InstallOutcome.NeedsPermission
        return if (userInstall(app, file)) {
            InstallOutcome.UserActionStarted
        } else {
            InstallOutcome.Failed("session d'installation impossible")
        }
    }

    /** Ouvre l'écran Android « Installer des applications inconnues » pour Orhun. */
    fun openInstallPermissionSettings(context: Context) {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.applicationContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.applicationContext.startActivity(intent)
        }
    }

    // ---------- Vérification et mise à jour ----------

    /**
     * Vérifie GitHub, télécharge et installe la mise à jour si elle existe.
     * [manual] = true : action de l'utilisateur (fonctionne même si l'automatique est désactivée).
     */
    suspend fun performUpdate(
        context: Context,
        manual: Boolean = false,
        onStatus: (String) -> Unit = {}
    ): UpdateResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (prefs.incognito) return@withContext UpdateResult(UpdateOutcome.BLOCKED)
        if (!manual && !prefs.autoUpdateEnabled) return@withContext UpdateResult(UpdateOutcome.DISABLED)

        val current = appVersionName(app)
        if (!networkAvailable(app)) {
            prefs.updateLastStatus = STATUS_NO_NETWORK
            return@withContext UpdateResult(UpdateOutcome.NO_NETWORK, current)
        }

        onStatus(STATUS_CHECKING)
        val json = Http.get(
            API_URL,
            timeoutMs = 20_000,
            headers = mapOf(
                "Accept" to "application/vnd.github+json",
                "X-GitHub-Api-Version" to "2022-11-28"
            )
        )
        prefs.updateLastCheckAt = System.currentTimeMillis()
        if (json.isNullOrBlank()) {
            prefs.updateLastStatus = STATUS_ERROR
            return@withContext UpdateResult(UpdateOutcome.ERROR, current, "github")
        }
        val latest = latestVersionFromJson(json)
        if (latest == null || !isNewer(latest, current)) {
            prefs.updateLastVersion = current
            prefs.updateLastStatus = STATUS_UP_TO_DATE
            return@withContext UpdateResult(UpdateOutcome.UP_TO_DATE, current)
        }
        val info = parseLatestRelease(json, current)
        if (info == null) {
            prefs.updateLastStatus = STATUS_ERROR
            return@withContext UpdateResult(UpdateOutcome.ERROR, latest, "asset")
        }
        prefs.updateLastVersion = info.version

        // Sans autorisation d'installation et sans root, il faut d'abord l'activer dans Android.
        if (!app.packageManager.canRequestPackageInstalls() && !hasRoot()) {
            prefs.updateLastStatus = STATUS_NEEDS_PERMISSION
            return@withContext UpdateResult(UpdateOutcome.NEEDS_PERMISSION, info.version)
        }

        val apk = downloadUpdate(app, info, onStatus)
        if (apk == null) {
            prefs.updateLastStatus = STATUS_ERROR
            return@withContext UpdateResult(UpdateOutcome.ERROR, info.version, "download")
        }
        if (!verifyApk(app, apk)) {
            runCatching { apk.delete() }
            prefs.updateDownloadedVersion = ""
            prefs.updateLastStatus = STATUS_ERROR
            AppLog.log("Update", "signature ou version de l'APK invalide")
            return@withContext UpdateResult(UpdateOutcome.ERROR, info.version, "signature")
        }
        prefs.updateDownloadedVersion = info.version

        val outcome = installApk(app, apk)
        val result = when (outcome) {
            InstallOutcome.SilentSuccess -> {
                runCatching { apk.delete() }
                prefs.updateDownloadedVersion = ""
                prefs.updateLastStatus = STATUS_INSTALLED
                runCatching { ActionLogger.log(app, prefs, ActionLogger.TYPE_SYSTEM, "Mise à jour ${info.version} installée") }
                UpdateResult(UpdateOutcome.INSTALLED, info.version)
            }
            InstallOutcome.UserActionStarted -> {
                prefs.updateLastStatus = STATUS_CONFIRM_INSTALL
                UpdateResult(UpdateOutcome.INSTALL_STARTED, info.version)
            }
            InstallOutcome.NeedsPermission -> {
                prefs.updateLastStatus = STATUS_NEEDS_PERMISSION
                UpdateResult(UpdateOutcome.NEEDS_PERMISSION, info.version)
            }
            is InstallOutcome.Failed -> {
                prefs.updateLastStatus = STATUS_ERROR
                AppLog.log("Update", "échec installation : ${outcome.reason}")
                UpdateResult(UpdateOutcome.ERROR, info.version, outcome.reason)
            }
        }
        result
    }

    // ---------- Correction au démarrage ----------

    /**
     * Si la version installée a rattrapé la version téléchargée, supprime le dossier de
     * mise à jour et renvoie la version à marquer installée ; sinon renvoie null.
     * Fonction testable en JVM (dossier de cache fourni).
     */
    fun finalizeStaleInstall(
        downloadedVersion: String,
        installedVersion: String,
        incognito: Boolean,
        updateDir: File
    ): String? {
        if (incognito || downloadedVersion.isBlank()) return null
        if (compareVersions(installedVersion, downloadedVersion) < 0) return null
        runCatching { updateDir.deleteRecursively() }
        return normalizeVersion(installedVersion).ifBlank { downloadedVersion }
    }

    /**
     * Corrige l'état si la version installée a rattrapé la version téléchargée :
     * statut « installée », cache supprimé, version téléchargée effacée. Atomique pour
     * éviter un double traitement entre le démarrage et les receivers.
     * Renvoie la version installée, ou null si rien n'était à corriger.
     */
    @Synchronized
    private fun fixStaleInstall(app: Context, prefs: UserPreferences): String? {
        val version = finalizeStaleInstall(
            downloadedVersion = prefs.updateDownloadedVersion,
            installedVersion = appVersionName(app),
            incognito = prefs.incognito,
            updateDir = downloadDir(app)
        ) ?: return null
        prefs.updateLastStatus = STATUS_INSTALLED
        prefs.updateLastVersion = version
        cleanupDownloaded(app)
        return version
    }

    /**
     * Résultat confirmé par Android : marque installée et vide le cache.
     * Renvoie la version à journaliser, ou null si l'état était déjà corrigé (ou incognito).
     */
    @Synchronized
    private fun fixConfirmedInstall(app: Context, prefs: UserPreferences): String? {
        if (prefs.incognito) {
            cleanupDownloaded(app)
            return null
        }
        val alreadyDone = prefs.updateLastStatus == STATUS_INSTALLED &&
            prefs.updateDownloadedVersion.isBlank()
        val version = normalizeVersion(appVersionName(app))
        prefs.updateLastStatus = STATUS_INSTALLED
        if (version.isNotBlank()) prefs.updateLastVersion = version
        cleanupDownloaded(app)
        return if (alreadyDone) null else version
    }

    private suspend fun logInstalled(app: Context, prefs: UserPreferences, version: String) {
        runCatching {
            ActionLogger.log(
                app,
                prefs,
                ActionLogger.TYPE_SYSTEM,
                if (version.isNotBlank()) "Mise à jour $version installée" else "Mise à jour installée"
            )
        }
    }

    /**
     * Au démarrage (lancement, redémarrage ou paquet remplacé) : termine une installation
     * qui n'a pas pu écrire son résultat. Après une installation silencieuse root, Android
     * tue le processus d'Orhun pendant `pm install -r` : le statut reste « needs_permission »
     * et l'APK reste dans le cache. Si la version installée a rattrapé la version
     * téléchargée, marque la mise à jour comme installée et vide le cache.
     *
     * @return vrai si l'état a été corrigé.
     */
    suspend fun reconcileInstalledUpdate(context: Context): Boolean {
        val app = context.applicationContext
        val prefs = runCatching { UserPreferences(app) }.getOrNull() ?: return false
        val version = fixStaleInstall(app, prefs) ?: return false
        AppLog.log("Update", "mise à jour $version détectée installée au démarrage")
        logInstalled(app, prefs, version)
        return true
    }

    /** Résultat d'installation confirmé par Android : statut « installée », journal et cache vidé. */
    suspend fun markUpdateInstalled(context: Context) {
        val app = context.applicationContext
        val prefs = runCatching { UserPreferences(app) }.getOrNull() ?: return
        val version = fixConfirmedInstall(app, prefs) ?: return
        logInstalled(app, prefs, version)
    }

    /** Vérifie au plus une fois toutes les 6 h (démarrage de l'application). */
    suspend fun autoUpdateIfDue(context: Context): UpdateResult {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (!prefs.autoUpdateEnabled || prefs.incognito) return UpdateResult(UpdateOutcome.DISABLED)
        val now = System.currentTimeMillis()
        if (now - prefs.updateLastCheckAt in 0 until CHECK_INTERVAL_MS - 60_000L) {
            return UpdateResult(UpdateOutcome.DISABLED)
        }
        return performUpdate(app, manual = false)
    }

    /** Exécuté par l'alarme périodique ([UpdateReceiver]) : vérifie et installe. */
    suspend fun autoUpdate(context: Context): UpdateResult {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (!prefs.autoUpdateEnabled || prefs.incognito) return UpdateResult(UpdateOutcome.DISABLED)
        return performUpdate(app, manual = false)
    }

    // ---------- Planification ----------

    private fun pendingIntent(context: Context): PendingIntent {
        val app = context.applicationContext
        val intent = Intent(app, UpdateReceiver::class.java).setAction(ACTION_CHECK_UPDATE)
        return PendingIntent.getBroadcast(
            app,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Planifie la vérification périodique si la mise à jour automatique est activée. */
    fun ensureScheduled(context: Context) {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(app)
        am.cancel(pi)
        if (!prefs.autoUpdateEnabled) return
        runCatching {
            am.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 15L * 60L * 1000L,
                CHECK_INTERVAL_MS,
                pi
            )
        }
    }

    /** Arrête les alarmes et supprime les APK téléchargés (désactivation ou effacement total). */
    fun cancel(context: Context) {
        val app = context.applicationContext
        runCatching {
            val am = app.getSystemService(AlarmManager::class.java)
            am?.cancel(pendingIntent(app))
        }
        runCatching { downloadDir(app).deleteRecursively() }
    }

    /** Supprime les fichiers de mise à jour après une installation réussie. */
    fun cleanupDownloaded(context: Context) {
        val app = context.applicationContext
        runCatching { downloadDir(app).deleteRecursively() }
        runCatching {
            val prefs = UserPreferences(app)
            if (!prefs.incognito) prefs.updateDownloadedVersion = ""
        }
    }
}
