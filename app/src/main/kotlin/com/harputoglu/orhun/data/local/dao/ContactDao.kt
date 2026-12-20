package com.harputoglu.orhun.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.harputoglu.orhun.data.local.entity.ContactCorrectionEntity
import com.harputoglu.orhun.data.local.entity.ContactLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactCorrectionDao {
    @Query("SELECT * FROM contact_corrections ORDER BY timestamp DESC")
    fun getAllCorrections(): Flow<List<ContactCorrectionEntity>>

    @Query("SELECT * FROM contact_corrections WHERE queryKey = :queryKey LIMIT 1")
    suspend fun findByQuery(queryKey: String): ContactCorrectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(correction: ContactCorrectionEntity)

    @Delete
    suspend fun delete(correction: ContactCorrectionEntity)

    @Query("DELETE FROM contact_corrections")
    suspend fun clearCorrections()
}

@Dao
interface ContactLogDao {
    @Query("SELECT * FROM contact_log ORDER BY timestamp DESC LIMIT 100")
    fun getAllLogs(): Flow<List<ContactLogEntity>>

    @Insert
    suspend fun insertLog(log: ContactLogEntity)

    @Query("DELETE FROM contact_log")
    suspend fun clearLogs()
}
