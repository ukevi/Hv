package com.example.data.local

import com.example.domain.GeneratedVideoResult
import com.example.domain.VideoAspectRatio
import com.example.domain.VideoDuration
import com.example.domain.VideoStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class HistoryRepository(private val dao: VideoHistoryDao) {
    val historyItems: Flow<List<GeneratedVideoResult>> = dao.observeHistory().map { list ->
        list.map { entity ->
            GeneratedVideoResult(
                id = entity.id,
                prompt = entity.prompt,
                style = VideoStyle.fromId(entity.styleId),
                aspectRatio = VideoAspectRatio.fromId(entity.aspectRatioId),
                duration = VideoDuration.fromSeconds(entity.durationSeconds),
                videoFilePath = entity.videoFilePath,
                modelUsed = entity.modelUsed,
                createdAtMillis = entity.createdAtMillis
            )
        }
    }

    suspend fun saveResult(result: GeneratedVideoResult): Long {
        return dao.insert(
            VideoHistoryEntity(
                prompt = result.prompt,
                styleId = result.style.id,
                aspectRatioId = result.aspectRatio.id,
                durationSeconds = result.duration.seconds,
                videoFilePath = result.videoFilePath,
                modelUsed = result.modelUsed,
                createdAtMillis = result.createdAtMillis
            )
        )
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }
}
