package com.harputoglu.orhun.data.local.entity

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
    val createdAt: Long = System.currentTimeMillis()
)

/** Commande vocale personnalisée : « quand je dis [phrase] alors faire [action] ». */
@Entity(tableName = "custom_commands")
data class CustomCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phrase: String,
    val action: String,
    val category: String = "general",
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

/** Automatisation : « si [condition] alors [action] ». */
@Entity(tableName = "scenarios")
data class ScenarioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val conditionType: String, // time, day, battery, wifi, internet, notification, app_open, wake_word
    val conditionValue: String,
    val actionType: String, // notify, open_app, speak, theme, incognito_on, incognito_off, url, note
    val actionValue: String,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

/** Journal des actions : internet, contrôle d'applications, documents, contacts, permissions. */
@Entity(tableName = "action_log")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val type: String,
    val detail: String
)

/** Permission par application tierce : allow, deny, once ou ask. */
@Entity(tableName = "app_permissions")
data class AppPermissionEntity(
    @PrimaryKey val packageName: String,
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
    val createdAt: Long = System.currentTimeMillis()
)
