package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.DiaryEntry
import com.yanwenzi.peixue.domain.model.DiarySource
import com.yanwenzi.peixue.domain.model.EmotionLog
import com.yanwenzi.peixue.domain.model.EmotionSource
import com.yanwenzi.peixue.domain.model.ExpressionReviewAction
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.domain.model.MemoryQuery
import com.yanwenzi.peixue.domain.model.PomodoroRecord
import com.yanwenzi.peixue.domain.model.Review
import com.yanwenzi.peixue.domain.model.StudyStats
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.PersonaDetailUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class PersonaDetailViewModel(
    private val repositories: AppRepositories,
    private val personaId: String,
) : ViewModel() {

    private data class Transient(val errorMessage: String? = null)

    private data class Content(
        val memories: List<MemoryItem>,
        val diaries: List<DiaryEntry>,
        val dreams: List<com.yanwenzi.peixue.domain.model.Dream>,
        val emotions: List<EmotionLog>,
    )

    private data class Meta(
        val stats: StudyStats?,
        val reviews: List<Review>,
        val rules: List<ExpressionRule>,
        val runs: List<com.yanwenzi.peixue.domain.model.ExpressionRun>,
        val records: List<PomodoroRecord>,
    )

    private val zone = ZoneId.systemDefault()
    private val today: LocalDate = LocalDate.now()
    private val from: Instant = today.minusDays(30).atStartOfDay(zone).toInstant()
    private val to: Instant = today.plusDays(1).atStartOfDay(zone).toInstant()

    private val transient = MutableStateFlow(Transient())
    private val memoryQuery = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content = combine(
        memoryQuery.flatMapLatest { query ->
            repositories.memory.observeMemories(MemoryQuery(text = query, limit = 200))
        },
        repositories.diary.observeDiaryEntries(personaId),
        repositories.diary.observeDreams(personaId),
        repositories.diary.observeEmotionLogs(from, to),
    ) { memories, diaries, dreams, emotions ->
        Content(memories, diaries, dreams, emotions)
    }

    private val meta = combine(
        repositories.stats.observeStats(today),
        repositories.review.observeReviews(null),
        repositories.expression.observeRules(personaId, null),
        repositories.expression.observeRuns(personaId),
        repositories.pomodoro.observeRecords(from, to),
    ) { stats, reviews, rules, runs, records ->
        Meta(stats, reviews, rules, runs, records)
    }

    val state: StateFlow<PersonaDetailUiState> = combine(
        repositories.persona.observePersonas(),
        repositories.persona.observePersonaState(personaId),
        content,
        meta,
        transient,
    ) { personas, personaState, c, m, t ->
        PersonaDetailUiState(
            persona = personas.firstOrNull { it.id == personaId },
            personaState = personaState,
            memories = c.memories,
            memoryQuery = memoryQuery.value,
            diaryEntries = c.diaries,
            dreams = c.dreams,
            emotionLogs = c.emotions,
            stats = m.stats,
            reviews = m.reviews,
            pendingExpressionRules = m.rules.filter { it.state == com.yanwenzi.peixue.domain.model.ExpressionRuleState.PENDING },
            expressionRules = m.rules,
            expressionRuns = m.runs,
            pomodoroRecords = m.records,
            errorMessage = t.errorMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonaDetailUiState(isLoading = true))

    fun setMemoryQuery(query: String) {
        memoryQuery.value = query
    }

    fun toggleRelationship(enabled: Boolean) = launchGuarded {
        repositories.persona.setRelationshipEnabled(personaId, enabled)
    }

    /**
     * 换头像：[avatarUri] 传 null 表示恢复默认（名字首字）。
     * 与其他页面共用 persona 仓库，写回后列表 / 聊天顶栏 / 消息页会一起更新。
     */
    fun updateAvatar(avatarUri: String?) = launchGuarded {
        val current = repositories.persona.getPersona(personaId) ?: return@launchGuarded
        repositories.persona.upsertPersona(current.copy(avatarUri = avatarUri))
    }

    fun addMemory(content: String, keywords: List<String>, level: MemoryLevel, importance: Float) {
        if (content.isBlank()) return
        launchGuarded {
            repositories.memory.upsertMemory(
                MemoryItem(
                    id = UUID.randomUUID().toString(),
                    content = content.trim(),
                    keywords = keywords,
                    level = level,
                    importance = importance.coerceIn(0f, 1f),
                    createdAt = Instant.now(),
                ),
            )
        }
    }

    fun updateMemory(memory: MemoryItem) = launchGuarded {
        repositories.memory.upsertMemory(memory.copy(updatedAt = Instant.now()))
    }

    fun deleteMemory(memoryId: String) = launchGuarded { repositories.memory.deleteMemory(memoryId) }

    fun addDiary(text: String) {
        if (text.isBlank()) return
        launchGuarded {
            val now = Instant.now()
            repositories.diary.upsertDiaryEntry(
                DiaryEntry(
                    id = UUID.randomUUID().toString(),
                    personaId = personaId,
                    date = today,
                    text = text.trim(),
                    edited = false,
                    source = DiarySource.USER,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    fun updateDiary(entry: DiaryEntry, text: String) {
        if (text.isBlank()) return
        launchGuarded {
            repositories.diary.upsertDiaryEntry(
                entry.copy(text = text.trim(), edited = true, updatedAt = Instant.now()),
            )
        }
    }

    fun deleteDiary(entryId: String) = launchGuarded { repositories.diary.deleteDiaryEntry(entryId) }

    fun addEmotionLog(valence: Float, labels: List<String>, note: String) = launchGuarded {
        repositories.diary.addEmotionLog(
            EmotionLog(
                id = UUID.randomUUID().toString(),
                at = Instant.now(),
                valence = valence.coerceIn(-1f, 1f),
                labels = labels,
                note = note,
                source = EmotionSource.USER,
            ),
        )
    }

    fun reviewRule(ruleId: String, action: ExpressionReviewAction, editedRule: ExpressionRule? = null) =
        launchGuarded { repositories.expression.reviewRule(ruleId, action, editedRule) }

    fun clearError() {
        transient.update { it.copy(errorMessage = null) }
    }

    private fun launchGuarded(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }
}
