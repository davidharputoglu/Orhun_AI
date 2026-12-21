package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.StyleSampleEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Stocke les textes de l'utilisateur (avec consentement), calcule le profil stylistique
 * et le réutilise pour la consigne « écris comme moi ».
 */
object StyleStore {

    private const val FILE_NAME = "style_profile.json"
    private const val MAX_SAMPLES = 300

    private fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    /** Enregistre un texte de l'utilisateur si l'apprentissage est activé (jamais en incognito). */
    suspend fun record(context: Context, prefs: UserPreferences, text: String, source: String) {
        if (!prefs.styleLearningEnabled || prefs.incognito) return
        val clean = text.trim()
        if (clean.length < 15) return
        runCatching {
            val dao = OrhunApp.database.styleSampleDao()
            dao.insert(StyleSampleEntity(text = clean.take(4000), source = source))
            val all = dao.getAll()
            if (all.size > MAX_SAMPLES) {
                all.sortedBy { it.createdAt }.take(all.size - MAX_SAMPLES).forEach { dao.deleteById(it.id) }
            }
        }
    }

    /** Analyse les notes, documents et textes enregistrés, puis sauvegarde le profil. */
    suspend fun analyzeAll(context: Context): StyleProfile {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) {
            return load(context) ?: StyleProfile()
        }
        val db = OrhunApp.database
        val notes = runCatching { db.noteDao().getActiveNotes().first().map { it.content } }.getOrDefault(emptyList())
        val docs = runCatching { db.documentDao().getAllDocuments().first().map { it.content } }.getOrDefault(emptyList())
        val samples = runCatching { db.styleSampleDao().getAll().map { it.text } }.getOrDefault(emptyList())
        val profile = StyleAnalyzer.analyze((samples + notes + docs).filter { it.isNotBlank() })
        runCatching { file(context).writeText(StyleAnalyzer.toJson(profile)) }
        return profile
    }

    fun load(context: Context): StyleProfile? = runCatching {
        val f = file(context)
        if (!f.exists()) null else StyleAnalyzer.fromJson(f.readText())
    }.getOrNull()

    fun save(context: Context, profile: StyleProfile) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        runCatching { file(context).writeText(StyleAnalyzer.toJson(profile)) }
    }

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

    suspend fun clear(context: Context) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        runCatching { OrhunApp.database.styleSampleDao().clear() }
        runCatching { file(context).delete() }
    }
}
