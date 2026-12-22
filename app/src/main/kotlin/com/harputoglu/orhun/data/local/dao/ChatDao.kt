package com.harputoglu.orhun.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.harputoglu.orhun.data.local.entity.ChatEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_history ORDER BY timestamp DESC")
    fun getAllChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chat_history WHERE profileId = :profileId ORDER BY timestamp DESC")
    fun getAllChatsForProfile(profileId: Long): Flow<List<ChatEntity>>

    @Insert
    suspend fun insertChat(chat: ChatEntity)

    @Query("DELETE FROM chat_history")
    suspend fun clearHistory()

    @Query("DELETE FROM chat_history WHERE profileId = :profileId")
    suspend fun clearHistoryForProfile(profileId: Long)

    @Query("UPDATE chat_history SET profileId = :profileId WHERE profileId = 0")
    suspend fun assignOrphans(profileId: Long)
}
