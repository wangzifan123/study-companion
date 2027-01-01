package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.DiaryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

class FakeDiaryRepository(private val store: FakeStore) : DiaryRepository {
    override fun observeDiaryEntries(personaId: String): Flow<List<DiaryEntry>> =
        store.diaryEntries.map { entries -> entries.filter { it.personaId == personaId }.sortedByDescending(DiaryEntry::date) }

    override fun observeDreams(personaId: String): Flow<List<Dream>> =
        store.dreams.map { dreams -> dreams.filter { it.personaId == personaId }.sortedByDescending(Dream::date) }

    override fun observeEmotionLogs(from: Instant, to: Instant): Flow<List<EmotionLog>> =
        store.emotionLogs.map { logs -> logs.filter { it.at >= from && it.at < to }.sortedBy(EmotionLog::at) }

    override suspend fun upsertDiaryEntry(entry: DiaryEntry) {
        store.diaryEntries.value = store.diaryEntries.value.filterNot { it.id == entry.id } + entry
    }

    override suspend fun deleteDiaryEntry(entryId: String) {
        store.diaryEntries.value = store.diaryEntries.value.filterNot { it.id == entryId }
    }

    override suspend fun addDream(dream: Dream) { store.dreams.value += dream }
    override suspend fun addEmotionLog(log: EmotionLog) { store.emotionLogs.value += log }
}
