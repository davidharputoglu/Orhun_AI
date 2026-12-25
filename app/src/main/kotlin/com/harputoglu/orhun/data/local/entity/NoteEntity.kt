package com.harputoglu.orhun.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val category: String = "Général",
    val tags: String = "",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val deletedAt: Long? = null,
    val hasInk: Boolean = false,
    /** Chemins des images jointes, séparés par des retours à la ligne (dossier privé de l'app). */
    @ColumnInfo(defaultValue = "''") val imagePaths: String = "",
    /** Noms des enregistrements vocaux joints, séparés par des retours à la ligne. */
    @ColumnInfo(defaultValue = "''") val audioPaths: String = "",
    /** Dessins au doigt par page : lignes « numéro de page|nom du fichier ». */
    @ColumnInfo(defaultValue = "''") val inkPaths: String = "",
    /** Liens des vidéos YouTube jointes, séparés par des retours à la ligne. */
    @ColumnInfo(defaultValue = "''") val youtubeUrls: String = "",
    /** Profil propriétaire de la note (0 = ancien profil principal avant la v4). */
    @ColumnInfo(defaultValue = "0") val profileId: Long = 0
)
