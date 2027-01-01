package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.DiaryEntry
import com.yanwenzi.peixue.domain.model.Dream
import com.yanwenzi.peixue.domain.model.EmotionLog
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface DiaryRepository {
    fun observeDiaryEntries(personaId: String): Flow<List<DiaryEntry>>
    fun observeDreams(personaId: String): Flow<List<Dream>>
    fun observeEmotionLogs(from: Instant, to: Instant): Flow<List<EmotionLog>>
    suspend fun upsertDiaryEntry(entry: DiaryEntry)
    suspend fun deleteDiaryEntry(entryId: String)
    suspend fun addDream(dream: Dream)
    suspend fun addEmotionLog(log: EmotionLog)
}
