package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "video_history")
data class VideoHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val prompt: String,
    val styleId: String,
    val aspectRatioId: String,
    val durationSeconds: Int,
    val videoFilePath: String,
    val modelUsed: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)
