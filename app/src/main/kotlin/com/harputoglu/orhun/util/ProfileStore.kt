package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.entity.ProfileEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.first

/**
 * Gestion des profils utilisateur.
 *
 * Chaque profil garde ses propres réglages (nom de l'IA, personnalité, langue, thème, mot
 * d'activation) et ses propres données : notes, documents, chat, commandes personnalisées et
 * scénarios portent un `profileId` et ne sont visibles que dans leur profil.
 * Un profil peut être protégé par un code PIN (PBKDF2-HMAC-SHA256) et, pour un profil Enfant,
 * limité à une durée d'utilisation quotidienne.
 * Le chiffrement des exports (AES-256) est géré par l'export chiffré ; [deriveProfileKey] et
 * [encryptProfileData] / [decryptProfileData] fournissent un chiffrement propre au profil.
 */
object ProfileStore {

    const val KIND_MAIN = "main"
    const val KIND_CUSTOM = "custom"
    const val KIND_GUEST = "guest"
    const val KIND_CHILD = "child"

    /** Clé interne des préférences : type du profil actif (lecture synchrone). */
    const val KEY_ACTIVE_KIND = "active_profile_kind"
    private const val DEFAULT_MAIN_NAME = "Moi"
    private const val DEFAULT_AI_NAME = "Orhun"
    private const val PIN_ITERATIONS = 100_000
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    private fun dao() = OrhunApp.database.profileDao()

    /** Crée le profil principal s'il n'existe pas et vérifie que le profil actif existe. */
    suspend fun ensureDefault(prefs: UserPreferences): ProfileEntity {
        if (prefs.incognito) {
            val all = dao().getAll()
            return all.firstOrNull { it.kind == KIND_MAIN } ?: all.firstOrNull()
                ?: ProfileEntity(name = DEFAULT_MAIN_NAME, kind = KIND_MAIN)
        }
        val all = dao().getAll()
        val main: ProfileEntity
        if (all.none { it.kind == KIND_MAIN }) {
            val seed = ProfileEntity(
                name = DEFAULT_MAIN_NAME,
                kind = KIND_MAIN,
                aiName = prefs.aiName,
                personality = prefs.aiPersonality,
                language = prefs.uiLanguage,
                theme = prefs.appTheme,
                wakeWord = prefs.wakeWord,
                avatarId = AvatarCatalog.normalize(prefs.aiAvatar)
            )
            val id = dao().insert(seed)
            main = seed.copy(id = id)
        } else {
            main = all.first { it.kind == KIND_MAIN }
        }
        val active = dao().getById(prefs.activeProfileId)
        if (active == null) {
            prefs.activeProfileId = main.id
            prefs.prefs.edit().putString(KEY_ACTIVE_KIND, main.kind).apply()
        } else if (!prefs.prefs.contains(KEY_ACTIVE_KIND)) {
            prefs.prefs.edit().putString(KEY_ACTIVE_KIND, active.kind).apply()
        }
        return main
    }

    suspend fun list(): List<ProfileEntity> = runCatching { dao().getAll() }.getOrDefault(emptyList())

    /** Profil actif (ou le profil principal si l'identifiant actif n'existe plus). */
    suspend fun active(prefs: UserPreferences): ProfileEntity {
        val main = ensureDefault(prefs)
        return dao().getById(prefs.activeProfileId) ?: main
    }

    suspend fun create(
        name: String,
        kind: String = KIND_CUSTOM,
        aiName: String = DEFAULT_AI_NAME,
        personality: String = UserPreferences.PERSONALITY_FRIEND,
        language: String = "fr",
        theme: String = UserPreferences.THEME_SYSTEM,
        wakeWord: String = "",
        avatarId: String = AvatarCatalog.DEFAULT_ID
    ): Long {
        if (IncognitoWriteGate.isIncognito(OrhunApp.appContext)) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return 0L
        }
        val safeKind = if (kind == KIND_MAIN) KIND_CUSTOM else kind
        return dao().insert(
            ProfileEntity(
                name = name.trim().take(40),
                kind = safeKind,
                aiName = aiName.trim().take(24).ifEmpty { DEFAULT_AI_NAME },
                personality = personality.ifBlank { UserPreferences.PERSONALITY_FRIEND },
                language = language.ifBlank { "fr" },
                theme = theme.ifBlank { UserPreferences.THEME_SYSTEM },
                wakeWord = wakeWord.trim().take(60),
                avatarId = AvatarCatalog.normalize(avatarId)
            )
        )
    }

    suspend fun update(profile: ProfileEntity) {
        if (IncognitoWriteGate.isIncognito(OrhunApp.appContext)) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return
        }
        dao().update(profile)
    }

    /**
     * Change l'avatar d'un profil. Si c'est le profil actif, l'avatar de l'IA est mis à jour
     * tout de suite dans les préférences (l'overlay se rafraîchit via son écouteur).
     */
    suspend fun setAvatar(prefs: UserPreferences, profileId: Long, avatarId: String): ProfileEntity? {
        if (IncognitoWriteGate.blocks(OrhunApp.appContext, prefs)) return null
        val profile = dao().getById(profileId) ?: return null
        val updated = profile.copy(avatarId = AvatarCatalog.normalize(avatarId))
        dao().update(updated)
        applyToPrefs(prefs, updated)
        return updated
    }

    /** Enregistre les réglages actuels dans le profil. */
    suspend fun saveCurrentSettings(prefs: UserPreferences, profile: ProfileEntity) {
        if (IncognitoWriteGate.blocks(OrhunApp.appContext, prefs)) return
        dao().update(
            profile.copy(
                aiName = prefs.aiName,
                personality = prefs.aiPersonality,
                language = prefs.uiLanguage,
                theme = prefs.appTheme,
                wakeWord = prefs.wakeWord,
                avatarId = AvatarCatalog.normalize(prefs.aiAvatar)
            )
        )
    }

    private fun applyProfile(prefs: UserPreferences, profile: ProfileEntity) {
        if (IncognitoWriteGate.blocks(OrhunApp.appContext, prefs)) return
        prefs.aiName = profile.aiName.ifBlank { DEFAULT_AI_NAME }
        prefs.aiPersonality = profile.personality.ifBlank { UserPreferences.PERSONALITY_FRIEND }
        prefs.uiLanguage = profile.language.ifBlank { "fr" }
        prefs.appTheme = profile.theme.ifBlank { UserPreferences.THEME_SYSTEM }
        prefs.wakeWord = profile.wakeWord
        prefs.aiAvatar = AvatarCatalog.normalize(profile.avatarId)
        prefs.activeProfileId = profile.id
        prefs.prefs.edit().putString(KEY_ACTIVE_KIND, profile.kind).apply()
    }

    /** Applique les réglages du profil actif aux préférences (après modification du profil actif). */
    fun applyToPrefs(prefs: UserPreferences, profile: ProfileEntity) {
        if (prefs.activeProfileId == profile.id) applyProfile(prefs, profile)
    }

    // ----- Code PIN de profil -----

    private fun hashPin(profileId: Long, pin: String): String {
        val salt = "orhun-profile-pin-$profileId".toByteArray(Charsets.UTF_8)
        val spec = PBEKeySpec(pin.toCharArray(), salt, PIN_ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
                .joinToString("") { "%02x".format(it) }
        } finally {
            spec.clearPassword()
        }
    }

    /** Vrai si le profil est protégé par un code PIN. */
    fun hasPin(profile: ProfileEntity): Boolean = profile.pinHash.isNotBlank()

    /**
     * Vérifie le code PIN d'un profil. Retourne true si le profil n'a pas de code.
     * Comparaison à temps constant sur les empreintes.
     */
    fun verifyProfilePin(profile: ProfileEntity, pin: String): Boolean {
        if (profile.pinHash.isBlank()) return true
        val candidate = hashPin(profile.id, pin)
        return MessageDigest.isEqual(candidate.toByteArray(Charsets.UTF_8), profile.pinHash.toByteArray(Charsets.UTF_8))
    }

    /** Définit (ou remplace) le code PIN du profil. Chaîne vide = supprime le code. */
    suspend fun setProfilePin(profile: ProfileEntity, pin: String): ProfileEntity {
        if (IncognitoWriteGate.isIncognito(OrhunApp.appContext)) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return profile
        }
        val updated = profile.copy(pinHash = if (pin.isBlank()) "" else hashPin(profile.id, pin))
        dao().update(updated)
        return updated
    }

    suspend fun clearProfilePin(profile: ProfileEntity): ProfileEntity = setProfilePin(profile, "")

    // ----- Motif de verrouillage de profil -----

    /** Vrai si le profil est protégé par un motif 3x3. */
    fun hasPattern(profile: ProfileEntity): Boolean = profile.patternHash.isNotBlank()

    /** Vrai si le profil possède au moins un verrou (PIN ou motif). */
    fun hasLock(profile: ProfileEntity): Boolean = hasPin(profile) || hasPattern(profile)

    /**
     * Vérifie le motif d'un profil. Retourne true si le profil n'a pas de motif.
     * Comparaison à temps constant sur les empreintes.
     */
    fun verifyProfilePattern(profile: ProfileEntity, pattern: String): Boolean {
        if (profile.patternHash.isBlank()) return true
        return PatternLockPure.verifyPattern(pattern, profile.patternHash)
    }

    /** Définit (ou remplace) le motif du profil. Chaîne vide = supprime le motif. */
    suspend fun setProfilePattern(profile: ProfileEntity, pattern: String): ProfileEntity {
        if (IncognitoWriteGate.isIncognito(OrhunApp.appContext)) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return profile
        }
        if (pattern.isBlank()) return clearProfilePattern(profile)
        if (!PatternLockPure.isValidPattern(pattern)) throw IllegalArgumentException("Motif invalide")
        val updated = profile.copy(patternHash = PatternLockPure.hashPattern(pattern))
        dao().update(updated)
        return updated
    }

    suspend fun clearProfilePattern(profile: ProfileEntity): ProfileEntity {
        if (IncognitoWriteGate.isIncognito(OrhunApp.appContext)) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return profile
        }
        val updated = profile.copy(patternHash = "")
        dao().update(updated)
        return updated
    }

    // ----- Changement de profil -----

    /**
     * Bascule vers [profile] après avoir enregistré les réglages du profil courant.
     * Retourne false si le profil cible n'existe pas ou s'il est protégé par un code PIN non vérifié
     * (l'UI appelle [verifyProfilePin] puis rappelle [switchTo] avec pinVerified = true).
     * Si le profil quitté est le profil Invité, ses données temporaires sont effacées.
     */
    suspend fun switchTo(
        context: Context,
        prefs: UserPreferences,
        profile: ProfileEntity,
        pinVerified: Boolean = false,
        patternVerified: Boolean = false
    ): Boolean {
        if (IncognitoWriteGate.blocks(context, prefs)) return false
        val all = dao().getAll()
        val target = all.firstOrNull { it.id == profile.id } ?: return false
        if (target.id == prefs.activeProfileId) return true
        val locked = (target.pinHash.isNotBlank() || target.patternHash.isNotBlank())
        if (locked && !pinVerified && !patternVerified) return false
        val current = all.firstOrNull { it.id == prefs.activeProfileId }
        if (current != null) {
            // Les réglages de l'invité ne sont pas conservés : son profil est temporaire.
            if (current.kind == KIND_GUEST) {
                purgeProfileData(context, current.id)
            } else {
                saveCurrentSettings(prefs, current)
            }
        }
        applyProfile(prefs, target)
        // Chaque profil a sa propre base SQLCipher : on ferme celle du profil quitté
        // et on rouvre celle du profil cible.
        runCatching { OrhunApp.syncDatabaseWithActiveProfile(context) }
        return true
    }

    /**
     * Supprime toutes les données d'un profil : notes (et leurs images), versions de notes,
     * documents et versions, chat, commandes personnalisées, scénarios. Ne touche pas au profil.
     */
    suspend fun purgeProfileData(context: Context?, profileId: Long) {
        if (profileId <= 0L) return
        if (IncognitoWriteGate.isIncognito(OrhunApp.appContext)) {
            IncognitoWriteGate.notifyBlocked(context ?: OrhunApp.appContext)
            return
        }
        val db = OrhunApp.database
        // 1) Notes du profil (nécessaires pour les versions et les images).
        val notes: List<NoteEntity> = runCatching {
            db.noteDao().getActiveNotesForProfile(profileId).first() +
                db.noteDao().getArchivedNotesForProfile(profileId).first() +
                db.noteDao().getTrashNotesForProfile(profileId).first()
        }.getOrDefault(emptyList())
        if (context != null) {
            val paths = mutableSetOf<String>()
            fun collect(raw: String) {
                raw.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { paths.add(it) }
            }
            runCatching {
                notes.forEach { n -> collect(n.imagePaths) }
                notes.forEach { n ->
                    db.noteVersionDao().observeForNote(n.id).first().forEach { v -> collect(v.imagePaths) }
                }
            }
            val baseDir = runCatching { StorageManager.noteImagesDir(context.applicationContext) }
                .getOrElse { File(context.filesDir, "note_images") }
            paths.forEach { path ->
                runCatching {
                    val file = if (path.startsWith("/")) File(path) else {
                        val direct = File(baseDir, path)
                        if (direct.exists()) direct else File(File(context.filesDir, "note_images"), path)
                    }
                    val allowed = file.canonicalPath.startsWith(baseDir.canonicalPath) ||
                        file.canonicalPath.startsWith(context.filesDir.canonicalPath)
                    if (file.exists() && allowed) file.delete()
                }
            }
            // 1b) Enregistrements vocaux des notes du profil.
            val audioNames = mutableSetOf<String>()
            runCatching {
                notes.forEach { n ->
                    n.audioPaths.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                        .forEach { audioNames.add(it) }
                }
            }
            val audioDir = runCatching { StorageManager.noteAudioDir(context.applicationContext) }
                .getOrElse { File(context.filesDir, StorageManager.NOTE_AUDIO_KIND) }
            audioNames.forEach { name ->
                runCatching {
                    val file = if (name.startsWith("/")) File(name) else File(audioDir, name)
                    val allowed = file.canonicalPath.startsWith(audioDir.canonicalPath) ||
                        file.canonicalPath.startsWith(context.filesDir.canonicalPath)
                    if (file.exists() && allowed) file.delete()
                }
            }
            // 1c) Dessins et écriture au doigt des notes du profil.
            val inkNames = mutableSetOf<String>()
            runCatching {
                notes.forEach { n ->
                    n.inkPaths.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                        .forEach { entry -> inkNames.add(entry.substringAfter('|', entry)) }
                }
            }
            val inkDir = runCatching { StorageManager.noteInkDir(context.applicationContext) }
                .getOrElse { File(context.filesDir, StorageManager.NOTE_INK_KIND) }
            inkNames.forEach { name ->
                runCatching {
                    val file = if (name.startsWith("/")) File(name) else File(inkDir, name)
                    val allowed = file.canonicalPath.startsWith(inkDir.canonicalPath) ||
                        file.canonicalPath.startsWith(context.filesDir.canonicalPath)
                    if (file.exists() && allowed) file.delete()
                }
            }
        }
        // 2) Versions des notes et des documents du profil.
        runCatching { notes.forEach { n -> db.noteVersionDao().deleteForNote(n.id) } }
        runCatching {
            val docs = db.documentDao().getAllDocumentsForProfile(profileId).first()
            docs.forEach { d -> db.documentVersionDao().deleteForDocument(d.id) }
        }
        // 3) Données du profil.
        runCatching { db.noteDao().deleteAllForProfile(profileId) }
        runCatching { db.documentDao().deleteAllForProfile(profileId) }
        runCatching { db.chatDao().clearHistoryForProfile(profileId) }
        runCatching { db.customCommandDao().deleteAllForProfile(profileId) }
        runCatching { db.scenarioDao().deleteAllForProfile(profileId) }
        runCatching { db.appPermissionDao().clear(profileId) }
        runCatching { db.styleSampleDao().clear(profileId) }
        runCatching { StyleStore.deleteAllForUser(context ?: OrhunApp.appContext, profileId) }
        runCatching { VoiceProfileStore.deleteAllForUser(context ?: OrhunApp.appContext, profileId) }
        // 4) Réglages propres au profil (clés suffixées _p<id>).
        runCatching {
            val prefs = UserPreferences(OrhunApp.appContext)
            val suffix = "_p$profileId"
            val stale = prefs.prefs.all.keys.filter { it.endsWith(suffix) }
            if (stale.isNotEmpty()) {
                val editor = prefs.prefs.edit()
                stale.forEach { editor.remove(it) }
                editor.apply()
            }
        }
    }

    /** Supprime un profil (jamais le profil principal). Retourne false si le profil est principal. */
    suspend fun delete(profile: ProfileEntity, prefs: UserPreferences, context: Context? = null): Boolean {
        if (IncognitoWriteGate.blocks(context ?: OrhunApp.appContext, prefs)) return false
        if (profile.kind == KIND_MAIN) return false
        if (prefs.activeProfileId == profile.id) {
            val main = ensureDefault(prefs)
            applyProfile(prefs, main)
        }
        purgeProfileData(context, profile.id)
        dao().delete(profile)
        // Met à jour le registre et supprime le fichier de base du profil supprimé.
        runCatching { OrhunApp.reopenDatabaseForActiveProfile(context ?: OrhunApp.appContext) }
        return true
    }

    /** Crée (ou réutilise) un profil Invité temporaire et bascule dessus. */
    suspend fun enterGuest(context: Context, prefs: UserPreferences): ProfileEntity {
        IncognitoWriteGate.blocks(context, prefs)
        ensureDefault(prefs)
        val all = dao().getAll()
        var guest = all.firstOrNull { it.kind == KIND_GUEST }
        if (guest == null) {
            val guestAvatar = AvatarCatalog.suggestFor(all.map { it.avatarId })
            val id = dao().insert(
                ProfileEntity(
                    name = "Invité",
                    kind = KIND_GUEST,
                    aiName = prefs.aiName,
                    personality = prefs.aiPersonality,
                    language = prefs.uiLanguage,
                    theme = prefs.appTheme,
                    wakeWord = "",
                    avatarId = guestAvatar
                )
            )
            guest = ProfileEntity(
                id = id,
                name = "Invité",
                kind = KIND_GUEST,
                aiName = prefs.aiName,
                personality = prefs.aiPersonality,
                language = prefs.uiLanguage,
                theme = prefs.appTheme,
                wakeWord = "",
                avatarId = guestAvatar
            )
        }
        if (prefs.activeProfileId != guest.id) switchTo(context, prefs, guest, pinVerified = true)
        return guest
    }

    /**
     * Quitte le mode Invité : purge toutes les données des profils invités puis les supprime.
     * Retourne false si le profil principal est protégé par un code PIN non vérifié.
     */
    suspend fun exitGuest(
        context: Context,
        prefs: UserPreferences,
        pinVerified: Boolean = false,
        patternVerified: Boolean = false
    ): Boolean {
        if (IncognitoWriteGate.blocks(context, prefs)) return false
        val main = ensureDefault(prefs)
        val locked = main.pinHash.isNotBlank() || main.patternHash.isNotBlank()
        if (locked && !pinVerified && !patternVerified) return false
        val guests = dao().getAll().filter { it.kind == KIND_GUEST }
        guests.forEach { g ->
            purgeProfileData(context, g.id)
            runCatching { dao().delete(g) }
        }
        runCatching { OrhunApp.database.mediaDao().clearHistory() }
        runCatching { OrhunApp.database.actionLogDao().clearAll() }
        applyProfile(prefs, main)
        // Rouvre la base du profil principal et purge les bases invité.
        runCatching { OrhunApp.syncDatabaseWithActiveProfile(context) }
        return true
    }

    /** Vrai si le profil actif est un profil Enfant (internet et contrôle d'applications bloqués). */
    fun isChildRestricted(prefs: UserPreferences): Boolean =
        prefs.prefs.getString(KEY_ACTIVE_KIND, KIND_MAIN) == KIND_CHILD

    // ----- Profil Enfant : temps d'écran quotidien -----

    /** Clé de date locale AAAA-MM-JJ pour le compteur d'utilisation enfant. */
    fun todayKey(now: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

    /** Minutes utilisées aujourd'hui par le profil Enfant (remises à zéro au changement de jour). */
    fun usedChildMinutes(prefs: UserPreferences): Int {
        val today = todayKey()
        if (prefs.childUsageDate != today) {
            prefs.childUsageDate = today
            prefs.childUsageMinutes = 0
        }
        return prefs.childUsageMinutes
    }

    /** Ajoute [minutes] au compteur quotidien du profil Enfant. */
    fun addChildUsage(prefs: UserPreferences, minutes: Int) {
        if (minutes <= 0) return
        usedChildMinutes(prefs)
        prefs.childUsageMinutes = prefs.childUsageMinutes + minutes
    }

    /**
     * Minutes restantes aujourd'hui pour une limite donnée.
     * Retourne -1 si la limite est illimitée (dailyLimitMinutes <= 0).
     */
    fun remainingChildMinutes(prefs: UserPreferences, dailyLimitMinutes: Int): Int {
        if (dailyLimitMinutes <= 0) return -1
        return (dailyLimitMinutes - usedChildMinutes(prefs)).coerceAtLeast(0)
    }

    /** Vrai si la limite quotidienne est atteinte (illimitée = jamais atteinte). */
    fun childLimitReached(prefs: UserPreferences, dailyLimitMinutes: Int): Boolean =
        dailyLimitMinutes > 0 && remainingChildMinutes(prefs, dailyLimitMinutes) <= 0

    /** Limite quotidienne (minutes) du profil actif s'il est de type Enfant, sinon 0. */
    suspend fun activeChildLimitMinutes(prefs: UserPreferences): Int {
        if (!isChildRestricted(prefs)) return 0
        return dao().getById(prefs.activeProfileId)?.dailyLimitMinutes ?: 0
    }

    /** Vrai si le profil actif est un profil Enfant ayant atteint sa limite quotidienne. */
    suspend fun activeChildLimitReached(prefs: UserPreferences): Boolean =
        childLimitReached(prefs, activeChildLimitMinutes(prefs))

    /**
     * Dérive une clé AES-256 (32 octets) à partir du code secret du profil.
     * PBKDF2-HMAC-SHA256, 120 000 itérations, sel propre au profil.
     * La clé n'est jamais stockée : elle est recalculée à la demande pour chiffrer un export.
     */
    fun deriveProfileKey(profile: ProfileEntity, pin: String): ByteArray {
        val salt = "orhun-profile-${profile.id}".toByteArray(Charsets.UTF_8)
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Chiffre des données avec la clé AES-256 du profil (AES-GCM, format [IV 12 octets][chiffré + tag]). */
    fun encryptProfileData(profile: ProfileEntity, pin: String, data: ByteArray): ByteArray {
        val key = deriveProfileKey(profile, pin)
        val iv = ByteArray(GCM_IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return iv + cipher.doFinal(data)
    }

    /** Déchiffre des données du profil. Retourne null si le code est faux ou les données abîmées. */
    fun decryptProfileData(profile: ProfileEntity, pin: String, data: ByteArray): ByteArray? {
        if (data.size < GCM_IV_BYTES + 16) return null
        return try {
            val key = deriveProfileKey(profile, pin)
            val iv = data.copyOfRange(0, GCM_IV_BYTES)
            val encrypted = data.copyOfRange(GCM_IV_BYTES, data.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(encrypted)
        } catch (e: Exception) {
            null
        }
    }

    /** Chiffre un texte avec la clé du profil et l'encode en Base64. */
    fun encryptProfileText(profile: ProfileEntity, pin: String, text: String): String =
        Base64.getEncoder().encodeToString(encryptProfileData(profile, pin, text.toByteArray(Charsets.UTF_8)))

    /** Déchiffre un texte Base64 chiffré avec [encryptProfileText]. */
    fun decryptProfileText(profile: ProfileEntity, pin: String, encoded: String): String? {
        val bytes = try {
            Base64.getDecoder().decode(encoded)
        } catch (e: Exception) {
            return null
        }
        return decryptProfileData(profile, pin, bytes)?.toString(Charsets.UTF_8)
    }
}
