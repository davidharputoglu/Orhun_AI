package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.StyleSampleEntity
import com.harputoglu.orhun.data.local.prefs.StyleStoreNames
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Stocke les textes de l'utilisateur (avec consentement), calcule le profil stylistique
 * et le réutilise pour la consigne « écris comme moi ».
 *
 * Les profils stylistiques sont propres à chaque profil utilisateur. Pour chaque profil
 * utilisateur, plusieurs profils stylistiques nommés sont possibles (par exemple « pro »,
 * « perso », « famille ») ; le profil actif est stocké dans [UserPreferences.activeStyleProfile].
 */
object StyleStore {

    private const val LEGACY_FILE = "style_profile.json"
    private const val MAX_SAMPLES = 300
    private const val DIR_NAME = "style_profiles"

    private fun profileId(context: Context): Long =
        runCatching { UserPreferences(context.applicationContext).activeProfileId }.getOrDefault(1L)

    private fun safeName(name: String): String = StyleStoreNames.sanitize(name)

    private fun profileDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME)

    private fun fileFor(context: Context, profileId: Long, name: String): File {
        val safe = safeName(name)
        return if (profileId <= 1L && safe == StyleStoreNames.DEFAULT) {
            File(context.applicationContext.filesDir, LEGACY_FILE)
        } else {
            File(profileDir(context), "p${profileId}_${safe}.json")
        }
    }

    /** Fichier du profil stylistique actif du profil utilisateur actif. */
    private fun activeFile(context: Context): File {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        return fileFor(app, profileId(app), prefs.activeStyleProfile)
    }

    /** Enregistre un texte de l'utilisateur si l'apprentissage est activé (jamais en incognito). */
    suspend fun record(context: Context, prefs: UserPreferences, text: String, source: String) {
        if (!prefs.styleLearningEnabled || prefs.incognito) return
        val clean = text.trim()
        if (clean.length < 15) return
        val pid = prefs.activeProfileId
        runCatching {
            val dao = OrhunApp.database.styleSampleDao()
            dao.insert(StyleSampleEntity(text = clean.take(4000), source = source, profileId = pid))
            val all = dao.getAll(pid)
            if (all.size > MAX_SAMPLES) {
                all.sortedBy { it.createdAt }.take(all.size - MAX_SAMPLES).forEach { dao.deleteById(it.id, pid) }
            }
        }
    }

    /** Analyse les notes, documents et textes enregistrés, puis sauvegarde le profil actif. */
    suspend fun analyzeAll(context: Context): StyleProfile {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) {
            return load(context) ?: StyleProfile()
        }
        val db = OrhunApp.database
        val pid = profileId(context)
        val notes = runCatching { db.noteDao().getActiveNotesForProfile(pid).first().map { it.content } }.getOrDefault(emptyList())
        val docs = runCatching { db.documentDao().getAllDocumentsForProfile(pid).first().map { it.content } }.getOrDefault(emptyList())
        val samples = runCatching { db.styleSampleDao().getAll(pid).map { it.text } }.getOrDefault(emptyList())
        val profile = StyleAnalyzer.analyze((samples + notes + docs).filter { it.isNotBlank() })
        runCatching { activeFile(context).writeText(StyleAnalyzer.toJson(profile)) }
        return profile
    }

    fun load(context: Context): StyleProfile? = runCatching {
        val f = activeFile(context)
        if (!f.exists()) {
            // Ancien emplacement pour le profil principal et le profil « default ».
            val pid = profileId(context)
            val activeName = safeName(UserPreferences(context.applicationContext).activeStyleProfile)
            val legacy = File(context.applicationContext.filesDir, LEGACY_FILE)
            val fallback = if (pid <= 1L && activeName == StyleStoreNames.DEFAULT && legacy.isFile) legacy
                else return@runCatching null
            StyleAnalyzer.fromJson(fallback.readText())
        } else {
            StyleAnalyzer.fromJson(f.readText())
        }
    }.getOrNull()

    fun save(context: Context, profile: StyleProfile) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        runCatching {
            val f = activeFile(context)
            f.parentFile?.let { if (!it.exists()) it.mkdirs() }
            f.writeText(StyleAnalyzer.toJson(profile))
        }
    }

    /** Texte JSON brut du profil actif (pour la sauvegarde ZIP). */
    fun currentJson(context: Context): String? = runCatching {
        val f = activeFile(context)
        if (f.isFile) f.readText() else null
    }.getOrNull()

    /** Exporte le profil chiffré (AES-256-GCM) avec un mot de passe. */
    fun exportEncrypted(context: Context, password: String): String? {
        val profile = load(context) ?: return null
        return runCatching { CryptoBox.encryptText(StyleAnalyzer.toJson(profile), password) }.getOrNull()
    }

    fun importEncrypted(context: Context, encrypted: String, password: String): Boolean {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return false
        val json = CryptoBox.decryptText(encrypted.trim(), password) ?: return false
        val profile = StyleAnalyzer.fromJson(json) ?: return false
        save(context, profile)
        return true
    }

    /** Consigne de style pour l'IA, ou chaîne vide si rien n'est disponible. */
    suspend fun hint(context: Context, prefs: UserPreferences): String {
        if (!prefs.styleLearningEnabled || prefs.incognito) return ""
        val profile = load(context)?.takeIf { it.sampleCount > 0 }
            ?: runCatching { analyzeAll(context) }.getOrNull()
            ?: return ""
        if (profile.sampleCount == 0) return ""
        return StyleAnalyzer.promptHint(profile)
    }

    /** Efface les textes et le profil stylistique actif du profil utilisateur actif. */
    suspend fun clear(context: Context) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        val pid = profileId(context)
        runCatching { OrhunApp.database.styleSampleDao().clear(pid) }
        runCatching { activeFile(context).delete() }
    }

    // ----- Profils stylistiques nommés -----

    /** Liste les profils stylistiques du profil utilisateur actif (au moins un). */
    fun listProfiles(context: Context): List<String> {
        val app = context.applicationContext
        val pid = profileId(app)
        val names = LinkedHashSet<String>()
        val prefix = "p${pid}_"
        profileDir(app).listFiles()?.forEach { f ->
            if (f.isFile && f.name.startsWith(prefix) && f.name.endsWith(".json")) {
                names.add(f.name.removePrefix(prefix).removeSuffix(".json"))
            }
        }
        if (pid <= 1L && File(app.filesDir, LEGACY_FILE).isFile) names.add(StyleStoreNames.DEFAULT)
        val active = safeName(UserPreferences(app).activeStyleProfile)
        if (names.isEmpty()) names.add(active)
        names.add(active)
        return names.sortedWith(compareBy<String> { it != StyleStoreNames.DEFAULT }.thenBy { it })
    }

    /** Nom du profil stylistique actif. */
    fun activeProfile(context: Context): String =
        safeName(UserPreferences(context.applicationContext).activeStyleProfile)

    /** Crée un profil stylistique nommé vide pour le profil utilisateur actif. */
    fun createProfile(context: Context, name: String): Boolean {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        if (name.isBlank()) return false
        val safe = safeName(name)
        val f = fileFor(app, profileId(app), safe)
        if (f.exists()) return false
        return runCatching {
            f.parentFile?.let { if (!it.exists()) it.mkdirs() }
            f.writeText(StyleAnalyzer.toJson(StyleProfile(updatedAt = System.currentTimeMillis())))
            true
        }.getOrDefault(false)
    }

    /** Sélectionne un profil stylistique existant (ou « default »). */
    fun selectProfile(context: Context, name: String): Boolean {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        val safe = safeName(name)
        val available = listProfiles(app)
        if (safe !in available && safe != StyleStoreNames.DEFAULT) return false
        prefs.activeStyleProfile = safe
        return true
    }

    /** Supprime un profil stylistique nommé ; garde toujours au moins un profil. */
    fun deleteProfile(context: Context, name: String): Boolean {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        val safe = safeName(name)
        val before = listProfiles(app).toMutableList()
        if (before.size <= 1) return false
        if (safe !in before) return false
        val f = fileFor(app, profileId(app), safe)
        runCatching { if (f.isFile) f.delete() }
        before.remove(safe)
        if (prefs.activeStyleProfile == safe) {
            prefs.activeStyleProfile = before.firstOrNull() ?: StyleStoreNames.DEFAULT
        }
        return true
    }

    /** Efface tous les profils stylistiques d'un profil utilisateur (suppression de profil). */
    fun deleteAllForUser(context: Context, profileId: Long) {
        val app = context.applicationContext
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) return
        val prefix = "p${profileId}_"
        runCatching {
            profileDir(app).listFiles()?.forEach { f ->
                if (f.isFile && f.name.startsWith(prefix) && f.name.endsWith(".json")) f.delete()
            }
        }
    }
}
