package com.example.webviewnoti.history

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(msg: MessageEntity)

    @Query("DELETE FROM messages")
    suspend fun clear()

    // Paged list (for UI)
    @Query("SELECT * FROM messages ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    fun page(limit: Int, offset: Int): Flow<List<MessageEntity>>

    // For export
    @Query("SELECT * FROM messages ORDER BY createdAt DESC")
    suspend fun all(): List<MessageEntity>

    // Auto-prune old data
    @Query("DELETE FROM messages WHERE createdAt < :cutoff")
    suspend fun pruneBefore(cutoff: Long)
}
