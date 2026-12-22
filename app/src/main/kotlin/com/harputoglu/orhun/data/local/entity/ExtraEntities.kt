package com.harputoglu.orhun.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Profils utilisateur : principal, personnalisé, invité (temporaire) ou enfant (restreint). */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String = "custom", // main, custom, guest, child
    val aiName: String = "Orhun",
    val personality: String = "friend",
    val language: String = "fr",
    val theme: String = "system",
    val wakeWord: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** Empreinte PBKDF2 du code PIN du profil (vide = pas de verrou). */
    @ColumnInfo(defaultValue = "''") val pinHash: String = "",
    /** Empreinte PBKDF2 du motif de verrouillage 3x3 du profil (vide = pas de motif). */
    @ColumnInfo(defaultValue = "''") val patternHash: String = "",
    /** Limite quotidienne d'utilisation pour un profil Enfant, en minutes (0 = illimitée). */
    @ColumnInfo(defaultValue = "0") val dailyLimitMinutes: Int = 0,
    /** Avatar intégré choisi pour ce profil (voir AvatarCatalog). */
    @ColumnInfo(defaultValue = "'robot_default'") val avatarId: String = "robot_default"
)

/** Commande vocale personnalisée : « quand je dis [phrase] alors faire [action] ». */
@Entity(tableName = "custom_commands")
data class CustomCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phrase: String,
    val action: String,
    val category: String = "general",
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val profileId: Long = 0
)

/** Automatisation : « si [condition] alors [action] ». */
@Entity(tableName = "scenarios")
data class ScenarioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val conditionType: String, // time, day, battery, wifi, internet, notification, app_open, wake_word, location, calendar, ai_name
    val conditionValue: String,
    val actionType: String, // notify, open_app, speak, theme, incognito_on, incognito_off, url, note, sms, call, clipboard, translate, ...
    val actionValue: String,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val profileId: Long = 0
)

/** Journal des actions : internet, contrôle d'applications, documents, contacts, permissions. */
@Entity(tableName = "action_log")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val type: String,
    val detail: String
)

/** Permission par application tierce : allow, deny, once ou ask (propre à chaque profil). */
@Entity(tableName = "app_permissions", primaryKeys = ["profileId", "packageName"])
data class AppPermissionEntity(
    @ColumnInfo(defaultValue = "0") val profileId: Long = 0,
    val packageName: String,
    val label: String = "",
    val decision: String = "ask",
    val decidedAt: Long = System.currentTimeMillis()
)

/** Textes de l'utilisateur utilisés pour le profil stylistique (consentement requis). */
@Entity(tableName = "style_samples")
data class StyleSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val source: String = "manual",
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "1") val profileId: Long = 1
)

/** Version enregistrée d'une note (historique, comparaison, restauration). */
@Entity(tableName = "note_versions")
data class NoteVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val title: String,
    val content: String,
    @ColumnInfo(defaultValue = "''") val imagePaths: String = "",
    val savedAt: Long = System.currentTimeMillis()
)

/** Version enregistrée d'un document rédigé (historique, comparaison, restauration). */
@Entity(tableName = "document_versions")
data class DocumentVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val title: String,
    val content: String,
    val savedAt: Long = System.currentTimeMillis()
)

/** Historique des traductions, avec favoris. */
@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val sourceLang: String = "auto",
    val targetLang: String = "tr",
    val favorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/** Historique des réponses envoyées depuis les notifications. */
@Entity(tableName = "notification_replies")
data class NotificationReplyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String = "",
    val appLabel: String = "",
    val reply: String,
    val createdAt: Long = System.currentTimeMillis()
)
