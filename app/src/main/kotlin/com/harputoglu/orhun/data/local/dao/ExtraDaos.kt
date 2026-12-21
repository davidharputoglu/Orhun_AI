package com.harputoglu.orhun.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.harputoglu.orhun.data.local.entity.ActionLogEntity
import com.harputoglu.orhun.data.local.entity.AppPermissionEntity
import com.harputoglu.orhun.data.local.entity.CustomCommandEntity
import com.harputoglu.orhun.data.local.entity.DocumentVersionEntity
import com.harputoglu.orhun.data.local.entity.NotificationReplyEntity
import com.harputoglu.orhun.data.local.entity.NoteVersionEntity
import com.harputoglu.orhun.data.local.entity.ProfileEntity
import com.harputoglu.orhun.data.local.entity.ScenarioEntity
import com.harputoglu.orhun.data.local.entity.StyleSampleEntity
import com.harputoglu.orhun.data.local.entity.TranslationHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY id")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY id")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProfileEntity?

    @Insert
    suspend fun insert(profile: ProfileEntity): Long

    @Update
    suspend fun update(profile: ProfileEntity)

    @Delete
    suspend fun delete(profile: ProfileEntity)

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int
}

@Dao
interface CustomCommandDao {
    @Query("SELECT * FROM custom_commands ORDER BY id DESC")
    fun observeAll(): Flow<List<CustomCommandEntity>>

    @Query("SELECT * FROM custom_commands WHERE enabled = 1")
    suspend fun getAllEnabled(): List<CustomCommandEntity>

    @Query("SELECT * FROM custom_commands WHERE enabled = 1 AND profileId = :profileId")
    suspend fun getAllEnabledForProfile(profileId: Long): List<CustomCommandEntity>

    @Query("SELECT * FROM custom_commands WHERE profileId = :profileId ORDER BY id DESC")
    fun observeAllForProfile(profileId: Long): Flow<List<CustomCommandEntity>>

    @Query("DELETE FROM custom_commands WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("UPDATE custom_commands SET profileId = :profileId WHERE profileId = 0")
    suspend fun assignOrphans(profileId: Long)

    @Query("SELECT * FROM custom_commands ORDER BY id DESC")
    suspend fun getAll(): List<CustomCommandEntity>

    @Insert
    suspend fun insert(command: CustomCommandEntity): Long

    @Update
    suspend fun update(command: CustomCommandEntity)

    @Delete
    suspend fun delete(command: CustomCommandEntity)

    @Query("DELETE FROM custom_commands")
    suspend fun clear()
}

@Dao
interface ScenarioDao {
    @Query("SELECT * FROM scenarios ORDER BY id DESC")
    fun observeAll(): Flow<List<ScenarioEntity>>

    @Query("SELECT * FROM scenarios WHERE enabled = 1")
    suspend fun getAllEnabled(): List<ScenarioEntity>

    @Query("SELECT * FROM scenarios WHERE enabled = 1 AND profileId = :profileId")
    suspend fun getAllEnabledForProfile(profileId: Long): List<ScenarioEntity>

    @Query("SELECT * FROM scenarios WHERE profileId = :profileId ORDER BY id DESC")
    fun observeAllForProfile(profileId: Long): Flow<List<ScenarioEntity>>

    @Query("DELETE FROM scenarios WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("UPDATE scenarios SET profileId = :profileId WHERE profileId = 0")
    suspend fun assignOrphans(profileId: Long)

    @Query("SELECT * FROM scenarios ORDER BY id DESC")
    suspend fun getAll(): List<ScenarioEntity>

    @Insert
    suspend fun insert(scenario: ScenarioEntity): Long

    @Update
    suspend fun update(scenario: ScenarioEntity)

    @Delete
    suspend fun delete(scenario: ScenarioEntity)

    @Query("DELETE FROM scenarios")
    suspend fun clear()
}

@Dao
interface ActionLogDao {
    @Query("SELECT * FROM action_log ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 300): Flow<List<ActionLogEntity>>

    @Query("SELECT * FROM action_log ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 500): List<ActionLogEntity>

    @Insert
    suspend fun insert(log: ActionLogEntity)

    @Query("DELETE FROM action_log")
    suspend fun clearAll()

    @Query("DELETE FROM action_log WHERE timestamp < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)
}

@Dao
interface AppPermissionDao {
    @Query("SELECT * FROM app_permissions WHERE profileId = :profileId ORDER BY label")
    fun observeAll(profileId: Long): Flow<List<AppPermissionEntity>>

    @Query("SELECT * FROM app_permissions WHERE profileId = :profileId ORDER BY label")
    suspend fun getAll(profileId: Long): List<AppPermissionEntity>

    @Query("SELECT * FROM app_permissions ORDER BY label")
    suspend fun getAllRows(): List<AppPermissionEntity>

    @Query("SELECT * FROM app_permissions WHERE profileId = :profileId AND packageName = :packageName LIMIT 1")
    suspend fun get(profileId: Long, packageName: String): AppPermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(permission: AppPermissionEntity)

    @Query("DELETE FROM app_permissions WHERE profileId = :profileId AND packageName = :packageName")
    suspend fun delete(profileId: Long, packageName: String)

    @Query("DELETE FROM app_permissions WHERE profileId = :profileId")
    suspend fun clear(profileId: Long)
}

@Dao
interface StyleSampleDao {
    @Query("SELECT * FROM style_samples WHERE profileId = :profileId ORDER BY createdAt DESC")
    fun observeAll(profileId: Long): Flow<List<StyleSampleEntity>>

    @Query("SELECT * FROM style_samples WHERE profileId = :profileId ORDER BY createdAt DESC")
    suspend fun getAll(profileId: Long): List<StyleSampleEntity>

    @Query("SELECT * FROM style_samples ORDER BY createdAt DESC")
    suspend fun getAllRows(): List<StyleSampleEntity>

    @Insert
    suspend fun insert(sample: StyleSampleEntity): Long

    @Query("DELETE FROM style_samples WHERE id = :id AND profileId = :profileId")
    suspend fun deleteById(id: Long, profileId: Long)

    @Query("DELETE FROM style_samples WHERE profileId = :profileId")
    suspend fun clear(profileId: Long)
}

@Dao
interface NoteVersionDao {
    @Query("SELECT * FROM note_versions WHERE noteId = :noteId ORDER BY savedAt DESC")
    fun observeForNote(noteId: Long): Flow<List<NoteVersionEntity>>

    @Query("SELECT * FROM note_versions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): NoteVersionEntity?

    @Insert
    suspend fun insert(version: NoteVersionEntity): Long

    @Query("DELETE FROM note_versions WHERE noteId = :noteId")
    suspend fun deleteForNote(noteId: Long)

    @Query("DELETE FROM note_versions")
    suspend fun clear()
}

@Dao
interface DocumentVersionDao {
    @Query("SELECT * FROM document_versions WHERE documentId = :documentId ORDER BY savedAt DESC")
    fun observeForDocument(documentId: Long): Flow<List<DocumentVersionEntity>>

    @Query("SELECT * FROM document_versions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DocumentVersionEntity?

    @Insert
    suspend fun insert(version: DocumentVersionEntity): Long

    @Query("DELETE FROM document_versions WHERE documentId = :documentId")
    suspend fun deleteForDocument(documentId: Long)

    @Query("DELETE FROM document_versions")
    suspend fun clear()
}

@Dao
interface TranslationHistoryDao {
    @Query("SELECT * FROM translation_history ORDER BY favorite DESC, createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<TranslationHistoryEntity>>

    @Query("SELECT * FROM translation_history ORDER BY favorite DESC, createdAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 100): List<TranslationHistoryEntity>

    @Insert
    suspend fun insert(entry: TranslationHistoryEntity): Long

    @Query("UPDATE translation_history SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clear()
}

@Dao
interface NotificationReplyDao {
    @Query("SELECT * FROM notification_replies ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<NotificationReplyEntity>>

    @Insert
    suspend fun insert(entry: NotificationReplyEntity): Long

    @Query("DELETE FROM notification_replies")
    suspend fun clear()
}
