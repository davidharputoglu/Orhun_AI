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
import com.harputoglu.orhun.data.local.entity.ProfileEntity
import com.harputoglu.orhun.data.local.entity.ScenarioEntity
import com.harputoglu.orhun.data.local.entity.StyleSampleEntity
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
    @Query("SELECT * FROM app_permissions ORDER BY label")
    fun observeAll(): Flow<List<AppPermissionEntity>>

    @Query("SELECT * FROM app_permissions ORDER BY label")
    suspend fun getAll(): List<AppPermissionEntity>

    @Query("SELECT * FROM app_permissions WHERE packageName = :packageName LIMIT 1")
    suspend fun get(packageName: String): AppPermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(permission: AppPermissionEntity)

    @Query("DELETE FROM app_permissions WHERE packageName = :packageName")
    suspend fun delete(packageName: String)

    @Query("DELETE FROM app_permissions")
    suspend fun clear()
}

@Dao
interface StyleSampleDao {
    @Query("SELECT * FROM style_samples ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<StyleSampleEntity>>

    @Query("SELECT * FROM style_samples ORDER BY createdAt DESC")
    suspend fun getAll(): List<StyleSampleEntity>

    @Insert
    suspend fun insert(sample: StyleSampleEntity): Long

    @Query("DELETE FROM style_samples WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM style_samples")
    suspend fun clear()
}
