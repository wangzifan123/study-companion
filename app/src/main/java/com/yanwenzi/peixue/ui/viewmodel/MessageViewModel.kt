package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.MessageKind
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.PlanSource
import com.yanwenzi.peixue.domain.model.PomodoroRecord
import com.yanwenzi.peixue.domain.model.SendMessageRequest
import com.yanwenzi.peixue.domain.model.StudyPlan
import com.yanwenzi.peixue.domain.model.StudySession
import com.yanwenzi.peixue.domain.model.StudyStats
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.MessageUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class MessageViewModel(private val repositories: AppRepositories) : ViewModel() {

    private data class Transient(
        val errorMessage: String? = null,
        val deletedTask: TaskItem? = null,
        val isBusy: Boolean = false,
    )

    private data class Base(
        val plan: StudyPlan?,
        val tasks: List<TaskItem>,
        val aiMessages: List<com.yanwenzi.peixue.domain.model.Message>,
        val stats: StudyStats?,
        val activeSession: StudySession?,
        val todayRecords: List<PomodoroRecord>,
    )

    private val zone = ZoneId.systemDefault()
    private val today: LocalDate = LocalDate.now()
    private val from: Instant = today.atStartOfDay(zone).toInstant()
    private val to: Instant = today.plusDays(1).atStartOfDay(zone).toInstant()

    private val transient = MutableStateFlow(Transient())

    private val base = combine(
        repositories.plan.observePlans(today),
        repositories.task.observeTasksForDate(today),
        repositories.chat.observeMessages(),
        repositories.stats.observeStats(today),
        combine(
            repositories.pomodoro.observeSessions(from, to),
            repositories.pomodoro.observeRecords(from, to),
        ) { sessions, records -> sessions to records },
    ) { plans, tasks, messages, stats, pomodoro ->
        Base(
            plan = plans.firstOrNull(),
            tasks = tasks,
            aiMessages = messages.filter { it.role == MessageRole.ASSISTANT }.sortedByDescending { it.createdAt },
            stats = stats,
            activeSession = pomodoro.first.firstOrNull { it.endAt == null },
            todayRecords = pomodoro.second,
        )
    }

    val state: StateFlow<MessageUiState> = base.combine(transient) { data, t ->
        MessageUiState(
            plan = data.plan,
            tasks = data.tasks,
            aiMessages = data.aiMessages,
            stats = data.stats,
            activeSession = data.activeSession,
            todayRecords = data.todayRecords,
            errorMessage = t.errorMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MessageUiState(isLoading = true))

    /** 最近删除的待办，供页面弹「撤销」用。 */
    val recentlyDeleted: StateFlow<TaskItem?> = transient
        .map { it.deletedTask }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun toggleTask(task: TaskItem) {
        viewModelScope.launch {
            val next = if (task.status == TaskStatus.DONE) TaskStatus.TODO else TaskStatus.DONE
            runCatching { repositories.task.updateStatus(task.id, next) }
                .onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun selectForRound(task: TaskItem) {
        viewModelScope.launch {
            runCatching { repositories.task.selectForRound(task.planId, task.id) }
                .onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun addTask(title: String, estimatedMinutes: Int? = null) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val plan = repositories.plan.getPlanForDate(today) ?: createManualPlan()
                val existing = repositories.task.observeTasks(plan.id).first()
                val order = (existing.maxOfOrNull { it.order } ?: -1) + 1
                repositories.task.upsertTask(
                    TaskItem(
                        id = UUID.randomUUID().toString(),
                        planId = plan.id,
                        title = trimmed,
                        order = order,
                        estimatedMinutes = estimatedMinutes,
                        source = PlanSource.MANUAL,
                        createdAt = Instant.now(),
                    ),
                )
            }.onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun updateTask(task: TaskItem) {
        viewModelScope.launch {
            runCatching { repositories.task.upsertTask(task) }
                .onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun deleteTask(task: TaskItem) {
        viewModelScope.launch {
            runCatching {
                repositories.task.deleteTask(task.id)
                transient.update { it.copy(deletedTask = task) }
            }.onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun undoDelete() {
        val task = transient.value.deletedTask ?: return
        transient.update { it.copy(deletedTask = null) }
        viewModelScope.launch {
            runCatching { repositories.task.upsertTask(task) }
                .onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun clearError() {
        transient.update { it.copy(errorMessage = null) }
    }

    /** 「学不动了」：把呼叫交给聊天页的 AI，由 AI 先共情再给最小可行选项。 */
    fun sendOverwhelmed() = sendToChat("我有点学不动了", MessageKind.CHAT)

    /** 「今天到此为止」：触发 3–5 分钟长复盘。 */
    fun sendStopToday() = sendToChat("今天到此为止，陪我做个长复盘吧", MessageKind.LONG_REVIEW)

    private fun sendToChat(text: String, kind: MessageKind) {
        viewModelScope.launch {
            runCatching {
                repositories.chat.sendMessage(SendMessageRequest(text = text, kind = kind)).collect { }
            }.onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    private suspend fun createManualPlan(): StudyPlan {
        val plan = StudyPlan(
            id = UUID.randomUUID().toString(),
            date = today,
            text = "今天没有生成总计划，先手动列几件小事。",
            source = PlanSource.MANUAL,
            createdAt = Instant.now(),
        )
        repositories.plan.upsertPlan(plan)
        return plan
    }
}
