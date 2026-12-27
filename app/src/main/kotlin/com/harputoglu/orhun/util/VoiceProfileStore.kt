package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import org.json.JSONObject
import java.io.File

/** Réglage dérivé d'un profil vocal pour la synthèse Android (multiplicateurs). */
data class VoiceTuning(val pitch: Float = 1f, val rate: Float = 1f)

/** Profil vocal local : nom, signature analysée et métadonnées (aucun audio conservé). */
data class VoiceProfile(
    val name: String,
    val signature: VoiceSignature,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val source: String = "record"
)

/**
 * Stocke les profils vocaux et la signature du locuteur principal, séparément pour
 * chaque profil utilisateur, dans l'espace privé de l'application.
 *
 * Le clonage neuronal n'est pas intégré : un profil adapte la synthèse vocale Android
 * (hauteur et vitesse) à la voix analysée. Aucun échantillon audio n'est conservé.
 */
object VoiceProfileStore {

    const val DIR_NAME = "voice_profiles"
    const val MAX_PROFILES = 20
    const val MAX_NAME_LENGTH = 40
    const val DEFAULT_SPEAKER_THRESHOLD = 0.60f

    private const val KEY_ACTIVE_PREFIX = "voice_profile_active_p"
    private const val KEY_SPEAKER_ENABLED_PREFIX = "wake_speaker_enabled_p"
    private const val KEY_SPEAKER_THRESHOLD_PREFIX = "wake_speaker_threshold_p"
    private const val SPEAKER_PREFIX = "speaker_p"

    private fun app(context: Context): Context = context.applicationContext

    private fun userProfileId(context: Context): Long =
        runCatching { UserPreferences(app(context)).activeProfileId }.getOrDefault(1L)

    private fun dir(context: Context): File = File(app(context).filesDir, DIR_NAME)

    private fun safeName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").trim('_').take(MAX_NAME_LENGTH)
        return cleaned.ifBlank { "voix" }
    }

    private fun fileFor(context: Context, profileId: Long, name: String): File =
        File(dir(context), "p${profileId}_${safeName(name)}.json")

    private fun speakerFile(context: Context, profileId: Long): File =
        File(dir(context), "${SPEAKER_PREFIX}${profileId}.json")

    private fun activeKey(profileId: Long): String = "$KEY_ACTIVE_PREFIX$profileId"

    private fun activeName(context: Context, profileId: Long): String =
        UserPreferences(app(context)).prefs.getString(activeKey(profileId), "").orEmpty()

    private fun writeProfile(file: File, profile: VoiceProfile): Boolean = runCatching {
        val json = JSONObject()
            .put("v", 1)
            .put("name", profile.name)
            .put("createdAt", profile.createdAt)
            .put("updatedAt", profile.updatedAt)
            .put("source", profile.source)
            .put("signature", JSONObject(VoiceAnalyzer.toJson(profile.signature)))
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        file.writeText(json.toString())
        true
    }.getOrDefault(false)

    private fun parseProfile(text: String): VoiceProfile? = runCatching {
        val o = JSONObject(text)
        val sig = o.optJSONObject("signature")?.let { VoiceAnalyzer.fromJson(it.toString()) } ?: return null
        if (!sig.isUsable) return null
        val name = o.optString("name").trim().take(MAX_NAME_LENGTH).ifBlank { "voix" }
        VoiceProfile(
            name = name,
            signature = sig,
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", o.optLong("createdAt", System.currentTimeMillis())),
            source = o.optString("source", "record")
        )
    }.getOrNull()

    /** Profils vocaux du profil utilisateur actif, triés par création. */
    fun list(context: Context, profileId: Long = userProfileId(context)): List<VoiceProfile> = runCatching {
        val prefix = "p${profileId}_"
        dir(context).listFiles()
            ?.filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(".json") }
            ?.mapNotNull { f -> runCatching { parseProfile(f.readText()) }.getOrNull() }
            ?.sortedBy { it.createdAt }
            ?: emptyList()
    }.getOrDefault(emptyList())

    fun find(context: Context, name: String, profileId: Long = userProfileId(context)): VoiceProfile? =
        list(context, profileId).firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    fun activeName(context: Context): String = activeName(context, userProfileId(context))

    fun activeProfile(context: Context): VoiceProfile? {
        val name = activeName(context)
        if (name.isBlank()) return null
        return find(context, name)
    }

    /** Définit le profil vocal actif. [name] vide ou null = voix système par défaut. */
    fun setActive(context: Context, name: String?): Boolean {
        val app = app(context)
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        val pid = userProfileId(app)
        val editor = prefs.prefs.edit()
        if (name.isNullOrBlank()) {
            editor.remove(activeKey(pid)).apply()
            return true
        }
        val found = find(app, name) ?: return false
        editor.putString(activeKey(pid), found.name).apply()
        return true
    }

    /**
     * Crée et enregistre un profil à partir d'échantillons PCM.
     * Refuse si le nom existe déjà, si l'audio n'est pas exploitable ou en incognito.
     */
    fun saveFromSamples(
        context: Context,
        name: String,
        samples: ShortArray,
        sampleRate: Int = 16000,
        source: String = "record"
    ): VoiceProfile? {
        val app = app(context)
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) return null
        val signature = VoiceAnalyzer.analyze(samples, sampleRate)
        if (!signature.isUsable) return null
        return saveSignature(app, name, signature, source)
    }

    /** Enregistre une signature déjà analysée. */
    fun saveSignature(
        context: Context,
        name: String,
        signature: VoiceSignature,
        source: String = "record",
        overwrite: Boolean = false
    ): VoiceProfile? {
        val app = app(context)
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) return null
        if (!signature.isUsable) return null
        val profileId = userProfileId(app)
        val display = name.trim().take(MAX_NAME_LENGTH).ifBlank { app.getString(R.string.se_voice_default_name) }
        val all = list(app, profileId)
        val existing = all.firstOrNull { it.name.equals(display, ignoreCase = true) }
        if (existing != null && !overwrite) return null
        if (existing == null && all.size >= MAX_PROFILES) return null
        val targetName = existing?.name ?: display
        val file = fileFor(app, profileId, targetName)
        if (existing == null && file.exists()) return null
        val now = System.currentTimeMillis()
        val profile = VoiceProfile(
            name = targetName,
            signature = signature,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            source = source
        )
        return if (writeProfile(file, profile)) profile else null
    }

    fun rename(context: Context, oldName: String, newName: String): Boolean {
        val app = app(context)
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        val pid = userProfileId(app)
        val targetName = newName.trim().take(MAX_NAME_LENGTH)
        if (targetName.isBlank()) return false
        val current = find(app, oldName, pid) ?: return false
        if (current.name.equals(targetName, ignoreCase = true)) return true
        if (find(app, targetName, pid) != null) return false
        val oldFile = fileFor(app, pid, current.name)
        val newFile = fileFor(app, pid, targetName)
        if (newFile.exists()) return false
        val updated = current.copy(name = targetName, updatedAt = System.currentTimeMillis())
        if (!writeProfile(newFile, updated)) return false
        runCatching { oldFile.delete() }
        if (activeName(app, pid).equals(current.name, ignoreCase = true)) {
            prefs.prefs.edit().putString(activeKey(pid), targetName).apply()
        }
        return true
    }

    fun delete(context: Context, name: String): Boolean {
        val app = app(context)
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        val pid = userProfileId(app)
        val current = find(app, name, pid) ?: return false
        val file = fileFor(app, pid, current.name)
        val deleted = runCatching { !file.exists() || file.delete() }.getOrDefault(false)
        if (deleted && activeName(app, pid).equals(current.name, ignoreCase = true)) {
            prefs.prefs.edit().remove(activeKey(pid)).apply()
        }
        return deleted
    }

    /** Supprime tous les profils vocaux et l'enrôlement du locuteur d'un profil utilisateur. */
    fun deleteAllForUser(context: Context, profileId: Long) {
        val app = app(context)
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return
        runCatching {
            val prefix = "p${profileId}_"
            dir(app).listFiles()?.forEach { f ->
                if (f.isFile && ((f.name.startsWith(prefix) && f.name.endsWith(".json")) ||
                        f.name == "${SPEAKER_PREFIX}${profileId}.json")
                ) f.delete()
            }
        }
        prefs.prefs.edit()
            .remove(activeKey(profileId))
            .remove("$KEY_SPEAKER_ENABLED_PREFIX$profileId")
            .remove("$KEY_SPEAKER_THRESHOLD_PREFIX$profileId")
            .apply()
    }

    /** Multiplicateurs appliqués à la synthèse Android pour se rapprocher de la voix analysée. */
    fun tuningFor(signature: VoiceSignature): VoiceTuning {
        if (!signature.isUsable) return VoiceTuning()
        // Base ~150 Hz (voix moyenne). Limité pour rester naturel et éviter une voix cassée.
        val pitch = (signature.pitchMeanHz / 150f).coerceIn(0.75f, 1.35f)
        return VoiceTuning(pitch = pitch, rate = 1f)
    }

    /** Exporte un profil vocal chiffré AES-256-GCM (texte Base64), bloqué en incognito. */
    fun exportEncrypted(context: Context, name: String, password: String): String? {
        val app = app(context)
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) return null
        if (password.length < 4) return null
        val pid = userProfileId(app)
        val profile = find(app, name, pid) ?: return null
        val file = fileFor(app, pid, profile.name)
        val raw = runCatching { file.readText() }.getOrNull() ?: return null
        return runCatching { CryptoBox.encryptText(raw, password) }.getOrNull()
    }

    /** Importe un profil vocal chiffré ; ajoute un suffixe si le nom existe déjà. */
    fun importEncrypted(context: Context, encoded: String, password: String): VoiceProfile? {
        val app = app(context)
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) return null
        if (password.length < 4) return null
        val raw = CryptoBox.decryptText(encoded.trim(), password) ?: return null
        val parsed = parseProfile(raw) ?: return null
        val pid = userProfileId(app)
        val existingNames = list(app, pid).map { it.name.lowercase() }.toSet()
        var candidate = parsed.name
        var suffix = 2
        while (candidate.lowercase() in existingNames || fileFor(app, pid, candidate).exists()) {
            candidate = "${parsed.name.take(MAX_NAME_LENGTH - 5)} ($suffix)"
            suffix++
            if (suffix > 99) return null
        }
        val now = System.currentTimeMillis()
        val profile = parsed.copy(name = candidate, createdAt = now, updatedAt = now, source = "import")
        return if (writeProfile(fileFor(app, pid, profile.name), profile)) profile else null
    }

    // ----- Reconnaissance du locuteur pour le wake word -----

    fun speakerSignature(context: Context, profileId: Long = userProfileId(context)): VoiceSignature? {
        val sig = runCatching {
            val f = speakerFile(app(context), profileId)
            if (!f.isFile) return@runCatching null
            val o = JSONObject(f.readText())
            val raw = o.optJSONObject("signature")?.toString() ?: return@runCatching null
            VoiceAnalyzer.fromJson(raw)
        }.getOrNull()
        return sig?.takeIf { it.isUsable }
    }

    fun saveSpeakerSignature(context: Context, signature: VoiceSignature, profileId: Long = userProfileId(context)): Boolean {
        val app = app(context)
        if (IncognitoWriteGate.blocks(app, UserPreferences(app))) return false
        if (!signature.isUsable) return false
        return runCatching {
            val f = speakerFile(app, profileId)
            f.parentFile?.let { if (!it.exists()) it.mkdirs() }
            f.writeText(
                JSONObject()
                    .put("v", 1)
                    .put("updatedAt", System.currentTimeMillis())
                    .put("signature", JSONObject(VoiceAnalyzer.toJson(signature)))
                    .toString()
            )
            true
        }.getOrDefault(false)
    }

    fun clearSpeakerSignature(context: Context, profileId: Long = userProfileId(context)): Boolean {
        val app = app(context)
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        runCatching { speakerFile(app, profileId).delete() }
        prefs.prefs.edit().putBoolean("$KEY_SPEAKER_ENABLED_PREFIX$profileId", false).apply()
        return true
    }

    fun isSpeakerVerificationEnabled(context: Context, profileId: Long = userProfileId(context)): Boolean =
        UserPreferences(app(context)).prefs.getBoolean("$KEY_SPEAKER_ENABLED_PREFIX$profileId", false)

    fun setSpeakerVerificationEnabled(context: Context, enabled: Boolean, profileId: Long = userProfileId(context)): Boolean {
        val app = app(context)
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        if (enabled && speakerSignature(app, profileId) == null) return false
        prefs.prefs.edit().putBoolean("$KEY_SPEAKER_ENABLED_PREFIX$profileId", enabled).apply()
        return true
    }

    fun speakerThreshold(context: Context, profileId: Long = userProfileId(context)): Float =
        UserPreferences(app(context)).prefs
            .getFloat("$KEY_SPEAKER_THRESHOLD_PREFIX$profileId", DEFAULT_SPEAKER_THRESHOLD)
            .coerceIn(0.35f, 0.9f)

    fun setSpeakerThreshold(context: Context, value: Float, profileId: Long = userProfileId(context)): Boolean {
        val app = app(context)
        val prefs = UserPreferences(app)
        if (IncognitoWriteGate.blocks(app, prefs)) return false
        prefs.prefs.edit()
            .putFloat("$KEY_SPEAKER_THRESHOLD_PREFIX$profileId", value.coerceIn(0.35f, 0.9f))
            .apply()
        return true
    }
}
