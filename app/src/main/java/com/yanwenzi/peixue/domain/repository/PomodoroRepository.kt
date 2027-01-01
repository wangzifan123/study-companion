package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.PomodoroRecord
import com.yanwenzi.peixue.domain.model.StudySession
import com.yanwenzi.peixue.domain.model.SyncResult
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface PomodoroRepository {
    fun observeRecords(from: Instant, to: Instant): Flow<List<PomodoroRecord>>
    fun observeSessions(from: Instant, to: Instant): Flow<List<StudySession>>
    suspend fun syncFromTomatoToDo(): SyncResult
    suspend fun upsertSession(session: StudySession)
}
