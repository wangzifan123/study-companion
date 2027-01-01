package com.yanwenzi.peixue.service

import com.yanwenzi.peixue.ai.AiMessage
import com.yanwenzi.peixue.ai.ChatCompletionRequest
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.data.db.PlanDao
import com.yanwenzi.peixue.data.db.TaskDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.domain.model.PlanSource
import com.yanwenzi.peixue.domain.model.StudyPlan
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import com.yanwenzi.peixue.domain.plan.StudyPlanEngine
import com.yanwenzi.peixue.domain.repository.PlanRepository
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import com.yanwenzi.peixue.domain.repository.TaskRepository
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * B4 plan/task engine orchestration: conversation-generated plans with history-aware volume
 * adjustment, task CRUD helpers, and per-round task selection/micro adjustment.
 */
class StudyPlanService(
    private val planRepository: PlanRepository,
    private val taskRepository: TaskRepository,
    private val planDao: PlanDao,
    private val taskDao: TaskDao,
    private val settingsRepository: SettingsRepository,
    private val client: OpenAiCompatibleClient,
    private val clock: () -> Instant = { Instant.now() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun historicalCompletionRate(date: LocalDate): Float? {
        val from = date.minusDays(7).toEpochDay()
        val to = date.toEpochDay()
        val planIds = planDao.getAll().filter { it.date >= from && it.date < to }.map { it.id }.toSet()
        if (planIds.isEmpty()) return null
        val tasks = taskDao.getAll().filter { it.planId in planIds }
        return StudyPlanEngine.historicalCompletionRate(
            completed = tasks.count { it.status == TaskStatus.DONE.name },
            total = tasks.size,
        )
    }

    suspend fun generatePlanFor(
        date: LocalDate,
        userRequest: String? = null,
        apply: Boolean = true,
    ): Pair<StudyPlan, List<TaskItem>> {
        val settings = settingsRepository.getSettings()
        val now = clock()
        val rate = historicalCompletionRate(date)
        val targetMinutes = StudyPlanEngine.adjustedTargetMinutes(settings.studyProfile.dailyAvailableMinutes, rate)
        val recent = planDao.getAll()
            .filter { it.date < date.toEpochDay() }
            .sortedByDescending { it.date }
            .take(3)
            .joinToString("；") { it.text }
            .takeIf { it.isNotBlank() }
        val prompt = StudyPlanEngine.buildPrompt(settings.studyProfile, date, rate, recent, userRequest)
        val raw = client.chat(
            api = settings.api,
            request = ChatCompletionRequest(
                model = settings.api.model,
                messages = listOf(
                    AiMessage.system("你是学习计划助手，只输出合法 JSON。"),
                    AiMessage.user(prompt),
                ),
                stream = false,
                temperature = 0.4,
            ),
        ).content
        val existing = planDao.getForDate(date.toEpochDay())?.toDomain()
        val planId = existing?.id ?: idFactory()
        val (parsed, tasks) = StudyPlanEngine.parseGeneratedPlan(
            raw = raw,
            targetMinutes = targetMinutes,
            now = now,
            date = date,
            planId = planId,
            historicalRate = rate,
            idFactory = idFactory,
        )
        if (!apply) return parsed to tasks
        planRepository.upsertPlan(parsed)
        taskDao.deleteByPlan(planId)
        tasks.forEach { taskRepository.upsertTask(it) }
        return parsed to tasks
    }

    suspend fun addManualTask(planId: String, title: String, estimatedMinutes: Int? = null, note: String = ""): TaskItem {
        val now = clock()
        val task = TaskItem(
            id = idFactory(),
            planId = planId,
            title = title.trim().take(80),
            status = TaskStatus.TODO,
            order = taskDao.getByPlan(planId).size,
            estimatedMinutes = estimatedMinutes,
            note = note.take(120),
            source = PlanSource.MANUAL,
            createdAt = now,
        )
        taskRepository.upsertTask(task)
        return task
    }

    /** Per-round micro adjustment: shorten/lengthen the estimate or skip the task. */
    suspend fun adjustTask(taskId: String, newEstimatedMinutes: Int? = null, skip: Boolean = false): TaskItem? {
        val entity = taskDao.getById(taskId) ?: return null
        val adjusted = StudyPlanEngine.adjustTask(entity.toDomain(), newEstimatedMinutes, skip)
        taskRepository.upsertTask(adjusted)
        return adjusted
    }

    /** Picks (and marks) the task for the next round: explicit id, else selected, else in-progress, else first todo. */
    suspend fun pickForRound(planId: String, taskId: String? = null): TaskItem? {
        val tasks = taskDao.getByPlan(planId).map { it.toDomain() }
        val chosen = taskId?.let { id -> tasks.firstOrNull { it.id == id } }
            ?: StudyPlanEngine.pickNextTask(tasks)
            ?: return null
        taskRepository.selectForRound(planId, chosen.id)
        return chosen.copy(selectedForRound = true)
    }
}
