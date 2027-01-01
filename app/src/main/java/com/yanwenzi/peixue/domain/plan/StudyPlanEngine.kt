package com.yanwenzi.peixue.domain.plan

import com.yanwenzi.peixue.ai.JsonOutput
import com.yanwenzi.peixue.ai.intOrNull
import com.yanwenzi.peixue.ai.string
import com.yanwenzi.peixue.domain.model.PlanSource
import com.yanwenzi.peixue.domain.model.PlanStatus
import com.yanwenzi.peixue.domain.model.StudyPlan
import com.yanwenzi.peixue.domain.model.StudyProfile
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class GeneratedTask(val title: String, val estimatedMinutes: Int?, val note: String = "")
data class GeneratedPlan(val summary: String, val tasks: List<GeneratedTask>)

class PlanParseException(message: String) : IllegalArgumentException(message)

/**
 * B4 plan/task engine: LLM plan generation (JSON + tolerant parsing), volume adjustment based on
 * historical completion rate, per-round task picking and micro adjustments.
 */
object StudyPlanEngine {
    const val MAX_TASKS = 12
    const val MIN_TASK_MINUTES = 5

    fun historicalCompletionRate(completed: Int, total: Int): Float? =
        if (total <= 0) null else (completed.toFloat() / total).coerceIn(0f, 1f)

    /**
     * Adjusts the study volume for today: the lower the recent completion rate, the smaller the
     * target workload. Never exceeds the user's declared available minutes.
     */
    fun adjustedTargetMinutes(dailyAvailableMinutes: Int, historicalRate: Float?): Int {
        val available = dailyAvailableMinutes.coerceAtLeast(10)
        val factor = when {
            historicalRate == null -> 1.0
            historicalRate < 0.4f -> 0.55
            historicalRate < 0.6f -> 0.7
            historicalRate < 0.8f -> 0.85
            else -> 1.0
        }
        return (available * factor).toInt().coerceAtLeast(MIN_TASK_MINUTES * 2)
    }

    fun volumeNote(historicalRate: Float?): String = when {
        historicalRate == null -> "暂无历史完成率，按你自己填的每天可学时长安排。"
        historicalRate < 0.4f -> "最近完成率偏低，今天已主动减量到约 55%，先把节奏找回来。"
        historicalRate < 0.6f -> "最近完成率一般，今天按约 70% 的量安排。"
        historicalRate < 0.8f -> "最近完成率不错，今天按约 85% 的量安排。"
        else -> "最近完成率很好，今天按完整计划量安排。"
    }

    fun buildPrompt(
        profile: StudyProfile,
        date: LocalDate,
        historicalRate: Float?,
        recentPlanText: String?,
        userRequest: String?,
    ): String = buildString {
        appendLine("你是学习计划助手。请根据用户情况和历史完成率，生成今天/本时段的学习计划。只输出 JSON，不要解释。")
        appendLine("""JSON 格式：{"summary":"一句话总览今天/本时段的总计划","tasks":[{"title":"具体可执行的任务","estimatedMinutes":25,"note":"可选备注"}]}""")
        appendLine("规则：")
        appendLine("1. 学段：${profile.educationLevel.ifBlank { "未填写" }}；科目：${profile.subjects.joinToString("、").ifBlank { "未填写" }}。")
        appendLine("2. 每天可学：${profile.dailyAvailableMinutes} 分钟；目标：${profile.goal.ifBlank { "未填写" }}。")
        appendLine("3. 目标量约 ${adjustedTargetMinutes(profile.dailyAvailableMinutes, historicalRate)} 分钟（${volumeNote(historicalRate)}）")
        appendLine("4. 每个任务 10–50 分钟、动词开头、具体到可立刻开始；任务数不超过 8 个；总时长不要超过目标量太多。")
        appendLine("5. 日期：$date。")
        if (!recentPlanText.isNullOrBlank()) appendLine("6. 最近的计划参考（可延续，但不要照抄）：${recentPlanText.take(500)}")
        if (!userRequest.isNullOrBlank()) appendLine("7. 用户这次的额外要求：${userRequest.take(500)}")
    }

    fun parseGeneratedPlan(
        raw: String,
        targetMinutes: Int,
        now: Instant,
        date: LocalDate = LocalDate.now(),
        planId: String = UUID.randomUUID().toString(),
        historicalRate: Float? = null,
        idFactory: () -> String = { UUID.randomUUID().toString() },
    ): Pair<StudyPlan, List<TaskItem>> {
        val root = JsonOutput.parseObject(raw) ?: throw PlanParseException("计划不是合法的 JSON 对象")
        val summary = root.string("summary").trim()
        val array: JsonArray = root["tasks"] as? JsonArray ?: JsonArray(emptyList())
        val parsed = ArrayList<GeneratedTask>()
        for (element in array) {
            val obj = element as? JsonObject ?: continue
            val title = obj.string("title").trim()
            if (title.isEmpty()) continue
            val minutes = obj.intOrNull("estimatedMinutes")?.coerceIn(5, 180)
            val note = obj.string("note").trim()
            parsed += GeneratedTask(title.take(80), minutes, note.take(120))
        }
        if (summary.isEmpty() && parsed.isEmpty()) throw PlanParseException("计划内容为空")

        // Volume control: keep tasks within the adjusted target budget.
        val budget = targetMinutes.coerceAtLeast(MIN_TASK_MINUTES)
        var used = 0
        val tasks = ArrayList<TaskItem>()
        for (task in parsed.take(MAX_TASKS)) {
            if (used >= budget) break
            val remaining = budget - used
            val minutes = (task.estimatedMinutes ?: (remaining.coerceAtMost(30)))
            val fitted = when {
                minutes <= remaining -> minutes
                remaining >= MIN_TASK_MINUTES -> remaining
                else -> continue
            }.coerceAtLeast(MIN_TASK_MINUTES)
            if (used + fitted > budget && remaining < MIN_TASK_MINUTES) continue
            val finalMinutes = if (used + fitted > budget) remaining.coerceAtLeast(MIN_TASK_MINUTES) else fitted
            used += finalMinutes
            tasks += TaskItem(
                id = idFactory(),
                planId = planId,
                title = task.title,
                status = TaskStatus.TODO,
                order = tasks.size,
                estimatedMinutes = finalMinutes,
                note = task.note,
                source = PlanSource.AI,
                selectedForRound = false,
                createdAt = now,
            )
        }
        val planText = summary.ifBlank {
            tasks.joinToString("；") { it.title }
        }
        val plan = StudyPlan(
            id = planId,
            date = date,
            text = planText,
            createdAt = now,
            updatedAt = now,
            source = PlanSource.AI,
            historicalCompletionRate = historicalRate,
            status = PlanStatus.ACTIVE,
        )
        return plan to tasks
    }

    /** Picks the next task for a study round: selected-for-round first, then in-progress, then first todo. */
    fun pickNextTask(tasks: List<TaskItem>): TaskItem? {
        val active = tasks.filter { it.status == TaskStatus.TODO || it.status == TaskStatus.IN_PROGRESS }
        if (active.isEmpty()) return null
        return active.firstOrNull { it.selectedForRound }
            ?: active.firstOrNull { it.status == TaskStatus.IN_PROGRESS }
            ?: active.firstOrNull()
    }

    /** Per-round micro adjustment: change estimate and/or skip the task. */
    fun adjustTask(task: TaskItem, newEstimatedMinutes: Int? = null, skip: Boolean = false): TaskItem = task.copy(
        estimatedMinutes = newEstimatedMinutes?.coerceIn(MIN_TASK_MINUTES, 240) ?: task.estimatedMinutes,
        status = if (skip) TaskStatus.SKIPPED else task.status,
    )

    fun tasksToPromptSummary(tasks: List<TaskItem>): String = tasks.joinToString("\n") { task ->
        "- [${task.status.name}] ${task.title}${task.estimatedMinutes?.let { "（约${it}分钟）" } ?: ""}${if (task.selectedForRound) " ← 本轮选中" else ""}"
    }
}

/** Error type thrown when the model output cannot be understood. */
class AiOutputFormatException(message: String) : IllegalStateException(message)
