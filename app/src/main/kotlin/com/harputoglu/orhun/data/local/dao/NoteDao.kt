package com.harputoglu.orhun.data.local.dao

import androidx.room.*
import com.harputoglu.orhun.data.local.entity.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND isArchived = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun getActiveNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND isArchived = 0 AND profileId = :profileId ORDER BY isPinned DESC, updatedAt DESC")
    fun getActiveNotesForProfile(profileId: Long): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND isArchived = 1 ORDER BY updatedAt DESC")
    fun getArchivedNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND isArchived = 1 AND profileId = :profileId ORDER BY updatedAt DESC")
    fun getArchivedNotesForProfile(profileId: Long): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun getTrashNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL AND profileId = :profileId ORDER BY deletedAt DESC")
    fun getTrashNotesForProfile(profileId: Long): Flow<List<NoteEntity>>

    @Query(
        "SELECT * FROM notes WHERE deletedAt IS NULL AND isArchived = 0 " +
            "AND (title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%') " +
            "ORDER BY isPinned DESC, updatedAt DESC"
    )
    fun searchNotes(query: String): Flow<List<NoteEntity>>

    @Query(
        "SELECT * FROM notes WHERE deletedAt IS NULL AND isArchived = 0 AND profileId = :profileId " +
            "AND (title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%') " +
            "ORDER BY isPinned DESC, updatedAt DESC"
    )
    fun searchNotesForProfile(profileId: Long, query: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun getTrashNotesBefore(cutoff: Long): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL")
    suspend fun getAllTrashNotes(): List<NoteEntity>

    @Query("DELETE FROM notes WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun purgeTrashBefore(cutoff: Long)

    @Query("DELETE FROM notes WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrash()

    @Query("DELETE FROM notes WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    /** Rattache les notes sans profil (créées avant la v4) au profil principal. */
    @Query("UPDATE notes SET profileId = :profileId WHERE profileId = 0")
    suspend fun assignOrphans(profileId: Long)
}
