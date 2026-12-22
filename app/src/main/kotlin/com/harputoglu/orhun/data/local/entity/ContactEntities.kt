package com.harputoglu.orhun.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Correction apprise par l'utilisateur : une recherche (prononciation, surnom)
 * associée à un contact précis. Stockée uniquement sur l'appareil.
 */
@Entity(
    tableName = "contact_corrections",
    indices = [Index(value = ["queryKey"], unique = true)]
)
data class ContactCorrectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val queryKey: String,
    val contactId: String,
    val contactName: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Journal local des contacts contactés (appel, message, fichier).
 */
@Entity(tableName = "contact_log")
data class ContactLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactName: String,
    val action: String,
    val timestamp: Long = System.currentTimeMillis()
)
