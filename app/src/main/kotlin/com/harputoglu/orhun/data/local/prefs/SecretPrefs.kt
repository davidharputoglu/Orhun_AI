package com.harputoglu.orhun.data.local.prefs

import android.content.Context
import android.content.SharedPreferences

/**
 * Fichiers de préférences réservés aux secrets (clés API et jeton Hugging Face).
 * Ces fichiers sont exclus de la sauvegarde Android (backup_rules.xml et
 * data_extraction_rules.xml) : ils ne partent ni dans le cloud ni vers un autre appareil.
 */
object SecretPrefs {
    const val ONLINE_NAME = "orhun_online_llm_secrets"
    const val HF_NAME = "orhun_hf_auth_secrets"

    fun online(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(ONLINE_NAME, Context.MODE_PRIVATE)

    fun huggingFace(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(HF_NAME, Context.MODE_PRIVATE)

    /** Efface tous les secrets enregistrés (effacement complet des données). */
    fun clearAll(context: Context) {
        online(context).edit().clear().apply()
        huggingFace(context).edit().clear().apply()
    }
}
