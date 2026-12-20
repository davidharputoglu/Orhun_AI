package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.ProfileEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Gestion des profils utilisateur.
 *
 * Chaque profil garde ses propres réglages : nom de l'IA, personnalité, langue, thème et
 * mot d'activation. L'isolation est logique : les réglages sont stockés par profil dans la
 * base locale, et le type de profil actif est mémorisé dans une clé interne des préférences.
 * Le chiffrement des exports et sauvegardes (AES-256) est géré par l'export chiffré ;
 * [deriveProfileKey] fournit la clé AES-256 dérivée du code secret du profil.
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

    private fun dao() = OrhunApp.database.profileDao()

    /** Crée le profil principal s'il n'existe pas et vérifie que le profil actif existe. */
    suspend fun ensureDefault(prefs: UserPreferences): ProfileEntity {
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
                wakeWord = prefs.wakeWord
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
        wakeWord: String = ""
    ): Long {
        val safeKind = if (kind == KIND_MAIN) KIND_CUSTOM else kind
        return dao().insert(
            ProfileEntity(
                name = name.trim().take(40),
                kind = safeKind,
                aiName = aiName.trim().take(24).ifEmpty { DEFAULT_AI_NAME },
                personality = personality.ifBlank { UserPreferences.PERSONALITY_FRIEND },
                language = language.ifBlank { "fr" },
                theme = theme.ifBlank { UserPreferences.THEME_SYSTEM },
                wakeWord = wakeWord.trim().take(60)
            )
        )
    }

    suspend fun update(profile: ProfileEntity) = dao().update(profile)

    /** Enregistre les réglages actuels dans le profil. */
    suspend fun saveCurrentSettings(prefs: UserPreferences, profile: ProfileEntity) {
        dao().update(
            profile.copy(
                aiName = prefs.aiName,
                personality = prefs.aiPersonality,
                language = prefs.uiLanguage,
                theme = prefs.appTheme,
                wakeWord = prefs.wakeWord
            )
        )
    }

    private fun applyProfile(prefs: UserPreferences, profile: ProfileEntity) {
        prefs.aiName = profile.aiName.ifBlank { DEFAULT_AI_NAME }
        prefs.aiPersonality = profile.personality.ifBlank { UserPreferences.PERSONALITY_FRIEND }
        prefs.uiLanguage = profile.language.ifBlank { "fr" }
        prefs.appTheme = profile.theme.ifBlank { UserPreferences.THEME_SYSTEM }
        prefs.wakeWord = profile.wakeWord
        prefs.activeProfileId = profile.id
        prefs.prefs.edit().putString(KEY_ACTIVE_KIND, profile.kind).apply()
    }

    /** Bascule vers [profile] après avoir enregistré les réglages du profil courant. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun switchTo(context: Context, prefs: UserPreferences, profile: ProfileEntity) {
        val all = dao().getAll()
        val target = all.firstOrNull { it.id == profile.id } ?: return
        val current = all.firstOrNull { it.id == prefs.activeProfileId }
        // Les réglages de l'invité ne sont pas conservés : son profil est temporaire.
        if (current != null && current.id != target.id && current.kind != KIND_GUEST) {
            saveCurrentSettings(prefs, current)
        }
        if (prefs.incognito) prefs.incognito = false
        applyProfile(prefs, target)
    }

    /** Supprime un profil (jamais le profil principal). Retourne false si le profil est principal. */
    suspend fun delete(profile: ProfileEntity, prefs: UserPreferences): Boolean {
        if (profile.kind == KIND_MAIN) return false
        dao().delete(profile)
        if (prefs.activeProfileId == profile.id) {
            val main = ensureDefault(prefs)
            applyProfile(prefs, main)
        }
        return true
    }

    /** Crée (ou réutilise) un profil Invité temporaire et bascule dessus. */
    suspend fun enterGuest(context: Context, prefs: UserPreferences): ProfileEntity {
        ensureDefault(prefs)
        val all = dao().getAll()
        var guest = all.firstOrNull { it.kind == KIND_GUEST }
        if (guest == null) {
            val id = dao().insert(
                ProfileEntity(
                    name = "Invité",
                    kind = KIND_GUEST,
                    aiName = prefs.aiName,
                    personality = prefs.aiPersonality,
                    language = prefs.uiLanguage,
                    theme = prefs.appTheme,
                    wakeWord = ""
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
                wakeWord = ""
            )
        }
        if (prefs.activeProfileId != guest.id) switchTo(context, prefs, guest)
        return guest
    }

    /** Quitte le mode Invité : supprime les profils invités et efface l'historique temporaire. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun exitGuest(context: Context, prefs: UserPreferences): ProfileEntity {
        val main = ensureDefault(prefs)
        val guests = dao().getAll().filter { it.kind == KIND_GUEST }
        guests.forEach { runCatching { dao().delete(it) } }
        runCatching { OrhunApp.database.chatDao().clearHistory() }
        runCatching { OrhunApp.database.mediaDao().clearHistory() }
        runCatching { OrhunApp.database.actionLogDao().clearAll() }
        applyProfile(prefs, main)
        return main
    }

    /** Vrai si le profil actif est un profil Enfant (internet et contrôle d'applications bloqués). */
    fun isChildRestricted(prefs: UserPreferences): Boolean =
        prefs.prefs.getString(KEY_ACTIVE_KIND, KIND_MAIN) == KIND_CHILD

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
}
