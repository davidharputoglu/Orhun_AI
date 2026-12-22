package com.harputoglu.orhun.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Gère la clé maîtresse AES-256 de la base SQLCipher.
 *
 * La clé aléatoire (32 octets) n'est jamais écrite en clair : elle est chiffrée avec une clé
 * AES-256 non exportable conservée dans Android Keystore, puis seul le chiffré (avec son IV)
 * est stocké dans les préférences privées de l'application.
 *
 * Si Keystore est corrompu ou indisponible, une nouvelle clé est créée et un avertissement
 * est enregistré. [DatabaseCipher] met alors l'ancienne base de côté au lieu de l'écraser.
 */
object DatabaseKeyManager {

    const val KEY_SIZE_BYTES = 32
    private const val KEY_SIZE_BITS = 256
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "orhun_db_master_key_v1"
    private const val PREFS_NAME = "orhun_db_security"
    private const val PREF_IV = "wrapped_key_iv"
    private const val PREF_CT = "wrapped_key_ct"
    private const val PREF_FALLBACK = "fallback_key"
    private const val PREF_REGENERATED = "key_regenerated"
    private const val PREF_WARNING = "security_warning"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val TAG = "OrhunDbKey"

    const val WARNING_KEYSTORE_UNAVAILABLE = "keystore_unavailable_software_fallback"
    const val WARNING_KEY_LOST = "keystore_key_lost_new_key_generated"
    const val WARNING_DB_UNREADABLE = "database_unreadable_quarantined"
    const val WARNING_PLAINTEXT_MIGRATION_FAILED = "plaintext_migration_failed_db_quarantined"

    /** Préfixes des clés propres à chaque profil (une clé AES-256 distincte par profil). */
    const val PROFILE_KEY_PREFIX = "profile_key_"

    fun profileKeyPref(suffix: String, profileId: Long): String =
        "${PROFILE_KEY_PREFIX}${profileId}_$suffix"

    fun profileIvKey(profileId: Long): String = profileKeyPref("iv", profileId)
    fun profileCtKey(profileId: Long): String = profileKeyPref("ct", profileId)
    fun profileFallbackKey(profileId: Long): String = profileKeyPref("fallback", profileId)
    fun profileRegeneratedKey(profileId: Long): String = profileKeyPref("regenerated", profileId)

    // ---------- Fonctions pures (testables en JVM) ----------

    fun randomKey(random: SecureRandom = SecureRandom()): ByteArray {
        val key = ByteArray(KEY_SIZE_BYTES)
        random.nextBytes(key)
        return key
    }

    fun isValidKey(key: ByteArray?): Boolean = key != null && key.size == KEY_SIZE_BYTES

    fun encodeKey(key: ByteArray): String =
        Base64.getEncoder().encodeToString(key)

    fun decodeKey(encoded: String?): ByteArray? {
        if (encoded.isNullOrBlank()) return null
        return runCatching { Base64.getDecoder().decode(encoded.trim()) }
            .getOrNull()
            ?.takeIf { it.size == KEY_SIZE_BYTES }
    }

    /** Vrai si les premiers octets sont l'en-tête d'une base SQLite en clair. */
    fun isPlaintextSqliteHeader(header: ByteArray): Boolean {
        val magic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        if (header.size < magic.size) return false
        for (i in magic.indices) {
            if (header[i] != magic[i]) return false
        }
        return true
    }

    // ---------- Android Keystore ----------

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun keyStore(): KeyStore =
        KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }

    private fun deleteAlias() {
        runCatching {
            val ks = keyStore()
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        }
    }

    private fun createKeystoreKey(): SecretKey {
        deleteAlias()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun getKeystoreKey(): SecretKey? {
        val entry = keyStore().getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    private fun wrap(context: Context, key: ByteArray): Boolean = runCatching {
        val secret = getKeystoreKey() ?: createKeystoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        val iv = cipher.iv
        if (iv == null || iv.size != GCM_IV_BYTES) return false
        val encrypted = cipher.doFinal(key)
        prefs(context).edit()
            .putString(PREF_IV, Base64.getEncoder().encodeToString(iv))
            .putString(PREF_CT, Base64.getEncoder().encodeToString(encrypted))
            .putString(PREF_FALLBACK, null)
            .putString(PREF_WARNING, null)
            .apply()
        true
    }.getOrElse { e ->
        Log.e(TAG, "Keystore indisponible pour emballer la clé", e)
        false
    }

    private fun unwrap(context: Context, ivEncoded: String, ctEncoded: String): ByteArray? = runCatching {
        val iv = Base64.getDecoder().decode(ivEncoded)
        val ct = Base64.getDecoder().decode(ctEncoded)
        if (iv.size != GCM_IV_BYTES || ct.isEmpty()) return null
        val secret = getKeystoreKey() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.doFinal(ct).takeIf { it.size == KEY_SIZE_BYTES }
    }.getOrNull()

    /**
     * Retourne la clé maîtresse de la base, en la créant si elle n'existe pas encore.
     * Si une clé était stockée mais ne peut plus être déchiffrée, elle est remplacée et
     * l'avertissement [WARNING_KEY_LOST] est enregistré (à traiter par [DatabaseCipher]).
     */
    fun getOrCreateKey(context: Context): ByteArray {
        val app = context.applicationContext
        val p = prefs(app)

        // Repli logiciel déjà utilisé (Keystore indisponible sur cet appareil) : on garde la même clé.
        decodeKey(p.getString(PREF_FALLBACK, null))?.let { return it }

        val iv = p.getString(PREF_IV, null)
        val ct = p.getString(PREF_CT, null)
        if (!iv.isNullOrBlank() && !ct.isNullOrBlank()) {
            val existing = unwrap(app, iv, ct)
            if (isValidKey(existing)) return existing!!
            Log.w(TAG, "Clé emballée illisible : nouvelle clé générée, ancienne base à mettre de côté")
            p.edit()
                .putBoolean(PREF_REGENERATED, true)
                .putString(PREF_WARNING, WARNING_KEY_LOST)
                .apply()
        }

        val key = randomKey()
        if (wrap(app, key)) return key

        // Dernier recours pour ne pas bloquer l'application : clé dans les préférences privées.
        // L'avertissement reste visible pour l'utilisateur/les diagnostics.
        p.edit()
            .putString(PREF_FALLBACK, encodeKey(key))
            .putBoolean(PREF_REGENERATED, p.getBoolean(PREF_REGENERATED, false) || !iv.isNullOrBlank())
            .putString(PREF_WARNING, WARNING_KEYSTORE_UNAVAILABLE)
            .apply()
        Log.w(TAG, "Keystore indisponible : repli sur une clé stockée dans les préférences privées")
        return key
    }

    /** Vrai si la dernière récupération de clé a dû en générer une nouvelle (ancienne perdue). */
    fun consumeRegeneratedFlag(context: Context): Boolean {
        val p = prefs(context)
        val regenerated = p.getBoolean(PREF_REGENERATED, false)
        if (regenerated) p.edit().putBoolean(PREF_REGENERATED, false).apply()
        return regenerated
    }

    // ---------- Clés distinctes par profil ----------

    /** Emballe [key] avec la clé Keystore (réutilisée si elle existe) dans les clés de préférences données. */
    private fun wrapProfileKey(context: Context, profileId: Long, key: ByteArray): Boolean = runCatching {
        val secret = getKeystoreKey() ?: createKeystoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        val iv = cipher.iv
        if (iv == null || iv.size != GCM_IV_BYTES) return false
        val encrypted = cipher.doFinal(key)
        prefs(context).edit()
            .putString(profileIvKey(profileId), Base64.getEncoder().encodeToString(iv))
            .putString(profileCtKey(profileId), Base64.getEncoder().encodeToString(encrypted))
            .putString(profileFallbackKey(profileId), null)
            .apply()
        true
    }.getOrElse { e ->
        Log.e(TAG, "Keystore indisponible pour emballer la clé du profil $profileId", e)
        false
    }

    private fun unwrapProfileKey(context: Context, profileId: Long, ivEncoded: String, ctEncoded: String): ByteArray? = runCatching {
        val iv = Base64.getDecoder().decode(ivEncoded)
        val ct = Base64.getDecoder().decode(ctEncoded)
        if (iv.size != GCM_IV_BYTES || ct.isEmpty()) return null
        val secret = getKeystoreKey() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.doFinal(ct).takeIf { it.size == KEY_SIZE_BYTES }
    }.getOrNull()

    /**
     * Retourne la clé SQLCipher AES-256 distincte du profil [profileId], en la créant si besoin.
     * Chaque profil possède sa propre clé aléatoire de 32 octets, emballée séparément par Android
     * Keystore. Aucune clé n'est écrite en clair (sauf repli privé si Keystore est indisponible).
     * Si une clé existante ne peut plus être déchiffrée, elle est remplacée et le drapeau
     * [profileRegeneratedKey] est posé pour que [DatabaseCipher] mette l'ancienne base en quarantaine.
     */
    fun getOrCreateProfileKey(context: Context, profileId: Long): ByteArray {
        val app = context.applicationContext
        val p = prefs(app)

        decodeKey(p.getString(profileFallbackKey(profileId), null))?.let { return it }

        val iv = p.getString(profileIvKey(profileId), null)
        val ct = p.getString(profileCtKey(profileId), null)
        if (!iv.isNullOrBlank() && !ct.isNullOrBlank()) {
            val existing = unwrapProfileKey(app, profileId, iv, ct)
            if (isValidKey(existing)) return existing!!
            Log.w(TAG, "Clé du profil $profileId illisible : nouvelle clé générée")
            p.edit()
                .putBoolean(profileRegeneratedKey(profileId), true)
                .putString(PREF_WARNING, WARNING_KEY_LOST)
                .apply()
        }

        val key = randomKey()
        if (wrapProfileKey(app, profileId, key)) return key

        p.edit()
            .putString(profileFallbackKey(profileId), encodeKey(key))
            .putBoolean(profileRegeneratedKey(profileId), p.getBoolean(profileRegeneratedKey(profileId), false) || !iv.isNullOrBlank())
            .putString(PREF_WARNING, WARNING_KEYSTORE_UNAVAILABLE)
            .apply()
        Log.w(TAG, "Keystore indisponible : repli clé privée pour le profil $profileId")
        return key
    }

    fun consumeProfileRegeneratedFlag(context: Context, profileId: Long): Boolean {
        val p = prefs(context)
        val key = profileRegeneratedKey(profileId)
        val regenerated = p.getBoolean(key, false)
        if (regenerated) p.edit().remove(key).apply()
        return regenerated
    }

    /** Supprime les clés de tous les profils (effacement complet des données). */
    fun clearAllProfileKeys(context: Context) {
        val p = prefs(context).edit()
        prefs(context).all.keys.filter { it.startsWith(PROFILE_KEY_PREFIX) }.forEach { p.remove(it) }
        p.apply()
    }

    /** Supprime les clés des profils listés. */
    fun clearProfileKeys(context: Context, profileIds: Collection<Long>) {
        val p = prefs(context).edit()
        profileIds.forEach { id ->
            p.remove(profileIvKey(id))
            p.remove(profileCtKey(id))
            p.remove(profileFallbackKey(id))
            p.remove(profileRegeneratedKey(id))
        }
        p.apply()
    }

    fun setWarning(context: Context, warning: String) {
        prefs(context).edit().putString(PREF_WARNING, warning).apply()
    }

    fun warning(context: Context): String? = prefs(context).getString(PREF_WARNING, null)
}
