package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoHistoryDao {
    @Query("SELECT * FROM video_history ORDER BY createdAtMillis DESC LIMIT 20")
    fun observeHistory(): Flow<List<VideoHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: VideoHistoryEntity): Long

    @Query("DELETE FROM video_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM video_history")
    suspend fun clearAll()
}
