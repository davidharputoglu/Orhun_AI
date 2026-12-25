package com.harputoglu.orhun.data.local.prefs

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Fichiers de préférences réservés aux secrets (clés API et jeton Hugging Face).
 * Les valeurs sont chiffrées en AES-256-GCM avec une clé non exportable conservée dans
 * Android Keystore. Les fichiers restent exclus de la sauvegarde Android (backup_rules.xml
 * et data_extraction_rules.xml) : ils ne partent ni dans le cloud ni vers un autre appareil.
 *
 * Les anciennes valeurs en clair sont chiffrées en place à la lecture ou par
 * [migrateEncryption], sans perte de données.
 */
object SecretPrefs {
    const val ONLINE_NAME = "orhun_online_llm_secrets"
    const val HF_NAME = "orhun_hf_auth_secrets"

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "orhun_secret_prefs_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val ENCRYPTED_PREFIX = "enc:v1:"
    private const val TAG = "SecretPrefs"

    fun online(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(ONLINE_NAME, Context.MODE_PRIVATE)

    fun huggingFace(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(HF_NAME, Context.MODE_PRIVATE)

    // ---------- Fonctions pures de chiffrement (testables en JVM) ----------

    /** Vrai si [raw] est une enveloppe chiffrée par [SecretPrefs]. */
    internal fun isEncrypted(raw: String?): Boolean =
        raw != null && raw.startsWith(ENCRYPTED_PREFIX)

    /** Chiffre [plain] en AES-GCM avec [key] et retourne une enveloppe Base64 versionnée. */
    internal fun encrypt(plain: String, key: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val base64 = Base64.getEncoder()
        return ENCRYPTED_PREFIX + base64.encodeToString(iv) + ":" + base64.encodeToString(encrypted)
    }

    /** Déchiffre une enveloppe produite par [encrypt]. Retourne null si le format ou la clé est incorrect. */
    internal fun decrypt(encoded: String, key: SecretKey): String? {
        if (!isEncrypted(encoded)) return null
        val parts = encoded.removePrefix(ENCRYPTED_PREFIX).split(':')
        if (parts.size != 2) return null
        val iv = runCatching { Base64.getDecoder().decode(parts[0]) }.getOrNull() ?: return null
        val encrypted = runCatching { Base64.getDecoder().decode(parts[1]) }.getOrNull() ?: return null
        if (iv.size != GCM_IV_BYTES || encrypted.isEmpty()) return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrNull()
    }

    // ---------- Android Keystore ----------

    private fun existingKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }.getOrNull()

    @Synchronized
    private fun getOrCreateKey(): SecretKey? {
        existingKey()?.let { return it }
        return runCatching {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            generator.init(spec)
            generator.generateKey()
        }.getOrElse {
            Log.e(TAG, "Clé Android Keystore indisponible pour les secrets")
            null
        }
    }

    @Synchronized
    private fun deleteKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun seal(plain: String): String? {
        val key = getOrCreateKey() ?: return null
        return runCatching { encrypt(plain, key) }.getOrElse {
            Log.e(TAG, "Chiffrement d'un secret impossible")
            null
        }
    }

    private fun open(encoded: String): String? {
        val key = existingKey() ?: return null
        return decrypt(encoded, key)
    }

    // ---------- Lecture et écriture chiffrées ----------

    /** Lit un secret. Une ancienne valeur en clair est chiffrée en place avant d'être retournée. */
    fun read(prefs: SharedPreferences, key: String): String {
        val raw = prefs.getString(key, null) ?: return ""
        if (raw.isEmpty()) return ""
        if (!isEncrypted(raw)) {
            val sealed = seal(raw)
            if (sealed != null) {
                prefs.edit().putString(key, sealed).apply()
            } else {
                Log.w(TAG, "Secret en clair non migré pour la clé $key")
            }
            return raw
        }
        val plain = open(raw)
        if (plain == null) {
            Log.w(TAG, "Secret chiffré illisible pour la clé $key")
            return ""
        }
        return plain
    }

    /** Chiffre puis enregistre [value]. Une valeur vide supprime la clé. Retourne false si le chiffrement échoue. */
    fun write(prefs: SharedPreferences, key: String, value: String): Boolean {
        if (value.isEmpty()) {
            prefs.edit().remove(key).apply()
            return true
        }
        val sealed = seal(value) ?: return false
        prefs.edit().putString(key, sealed).apply()
        return true
    }

    fun remove(prefs: SharedPreferences, key: String) {
        prefs.edit().remove(key).apply()
    }

    /** Chiffre toutes les anciennes valeurs en clair du fichier, sans toucher aux valeurs déjà chiffrées. */
    fun migrateEncryption(prefs: SharedPreferences) {
        val snapshot = prefs.all
        if (snapshot.isEmpty()) return
        val editor = prefs.edit()
        var changed = false
        for ((key, value) in snapshot) {
            if (value !is String || value.isEmpty() || isEncrypted(value)) continue
            val sealed = seal(value) ?: continue
            editor.putString(key, sealed)
            changed = true
        }
        if (changed) editor.commit()
    }

    /** Efface tous les secrets enregistrés (effacement complet des données). */
    fun clearAll(context: Context) {
        online(context).edit().clear().commit()
        huggingFace(context).edit().clear().commit()
        deleteKey()
    }
}
