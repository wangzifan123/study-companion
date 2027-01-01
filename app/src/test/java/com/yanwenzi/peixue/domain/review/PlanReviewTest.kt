package com.yanwenzi.peixue.domain.review

import com.yanwenzi.peixue.domain.persona.PresetPersonas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class PlanReviewTest {
    private val now: Instant = Instant.parse("2026-05-01T10:00:00Z")

    @Test
    fun adjustedTargetMinutesScalesWithCompletionRate() {
        assertEquals(120, StudyPlanEngineTestHelper.adjusted(120, null))
        assertEquals(66, StudyPlanEngineTestHelper.adjusted(120, 0.2f))
        assertEquals(84, StudyPlanEngineTestHelper.adjusted(120, 0.5f))
        assertEquals(102, StudyPlanEngineTestHelper.adjusted(120, 0.7f))
        assertEquals(120, StudyPlanEngineTestHelper.adjusted(120, 0.9f))
    }

    @Test
    fun parseGeneratedPlanFillsDefaultsAndFitsBudget() {
        val raw = """
            好的，这是今天的计划：
            ```json
            {"summary":"今天先把数学拿下","tasks":[
              {"title":"背 30 个英语单词","estimatedMinutes":25},
              {"title":"做两页数学函数题","estimatedMinutes":40,"note":"先看例题"},
              {"title":"整理错题","estimatedMinutes":20},
              {"title":"不填时长的任务"}
            ]}
            ```
        """.trimIndent()
        val (plan, tasks) = StudyPlanEngineTestHelper.parse(raw, targetMinutes = 60, now = now)
        assertEquals("今天先把数学拿下", plan.text)
        assertTrue(tasks.isNotEmpty())
        val total = tasks.sumOf { it.estimatedMinutes ?: 0 }
        assertTrue("total=$total should fit budget", total <= 60)
        assertEquals(tasks.indices.toList(), tasks.map { it.order })
        assertTrue(tasks.all { (it.estimatedMinutes ?: 0) >= 5 })

        // Missing title tasks are skipped; an empty plan throws a friendly parse exception.
        val error = runCatching { StudyPlanEngineTestHelper.parse("""{"summary":"","tasks":[{"title":"  "}]}""", 60, now) }.exceptionOrNull()
        assertTrue(error is com.yanwenzi.peixue.domain.plan.PlanParseException)
        val error2 = runCatching { StudyPlanEngineTestHelper.parse("{\"summary\":\"\",\"tasks\":[]}", 60, now) }.exceptionOrNull()
        assertTrue(error2 is com.yanwenzi.peixue.domain.plan.PlanParseException)
    }

    @Test
    fun pickNextTaskPrefersSelectedThenInProgressThenTodo() {
        val tasks = listOf(
            StudyPlanEngineTestHelper.task("a", order = 2, selected = false),
            StudyPlanEngineTestHelper.task("b", order = 1, selected = true),
        )
        assertEquals("b", StudyPlanEngineTestHelper.pick(tasks)?.id)
        assertEquals("a", StudyPlanEngineTestHelper.pick(tasks.filter { !it.selectedForRound })?.id)
    }

    @Test
    fun parseLongReviewProducesTextSummaryAndMemory() {
        val raw = """
            {"review":"今天先完成了数学函数，但英语单词没背完，主要卡在拖延。","summary":"数学完成，英语拖延",
             "memories":[{"content":"用户学习英语时容易拖延","keywords":["英语","拖延"],"importance":0.7,"confidence":0.8}]}
        """.trimIndent()
        val parsed = ReviewEngine.parseLongReview(raw, now, "rev-1")
        assertEquals("数学完成，英语拖延", parsed.summary)
        assertEquals(1, parsed.memoryItems.size)
        val memory = parsed.memoryItems[0]
        assertEquals("用户学习英语时容易拖延", memory.content)
        assertEquals(listOf("review:rev-1"), memory.evidenceHandles)

        // Plain text fallback still produces a memory when allowed.
        val plain = ReviewEngine.parseLongReview("今天状态一般，只学了一会儿。", now, "rev-2")
        assertEquals(1, plain.memoryItems.size)
        assertTrue(plain.text.contains("今天状态一般"))

        val noMemory = ReviewEngine.parseLongReview(raw, now, "rev-3", includeMemories = false)
        assertTrue(noMemory.memoryItems.isEmpty())

        val error = runCatching { ReviewEngine.parseLongReview("   ", now, "rev-4") }.exceptionOrNull()
        assertNotNull(error)
    }

    @Test
    fun presetPersonasAreFrozenAndDistinct() {
        val presets = PresetPersonas.all
        assertEquals(3, presets.size)
        assertEquals(3, presets.map { it.systemPrompt }.distinct().size)
        assertTrue(presets.all { it.id.isNotBlank() && it.systemPrompt.isNotBlank() })
        assertTrue(presets.all { !it.relationshipEnabled })
        assertTrue(presets.any { it.id == PresetPersonas.FRIEND_ID })
    }
}

/** Small indirection so tests read clearly without long qualified calls. */
object StudyPlanEngineTestHelper {
    fun adjusted(available: Int, rate: Float?): Int =
        com.yanwenzi.peixue.domain.plan.StudyPlanEngine.adjustedTargetMinutes(available, rate)

    fun parse(raw: String, targetMinutes: Int, now: Instant) =
        com.yanwenzi.peixue.domain.plan.StudyPlanEngine.parseGeneratedPlan(
            raw = raw,
            targetMinutes = targetMinutes,
            now = now,
            date = java.time.LocalDate.of(2026, 5, 1),
            planId = "plan-1",
            idFactory = { "task-${counter++}" },
        )

    private var counter = 0

    fun task(id: String, order: Int, selected: Boolean) = com.yanwenzi.peixue.domain.model.TaskItem(
        id = id,
        planId = "plan-1",
        title = "任务$id",
        order = order,
        selectedForRound = selected,
        createdAt = Instant.parse("2026-05-01T09:00:00Z"),
    )

    fun pick(tasks: List<com.yanwenzi.peixue.domain.model.TaskItem>) =
        com.yanwenzi.peixue.domain.plan.StudyPlanEngine.pickNextTask(tasks)
}
