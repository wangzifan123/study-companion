package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class FakeRepositoriesTest {
    private val container = FakeAppContainer(
        today = LocalDate.of(2027, 1, 1),
        now = Instant.parse("2027-01-01T03:00:00Z"),
    )
    private val repositories = container.repositories

    @Test
    fun `chat streams a reply and keeps global history when persona changes`() = runTest {
        val initialCount = repositories.chat.observeMessages().first().size
        val events = repositories.chat.sendMessage(SendMessageRequest("我有点学不动了")).toList()

        assertTrue(events.first() is ChatEvent.Started)
        assertTrue(events.last() is ChatEvent.Completed)
        assertTrue(events.filterIsInstance<ChatEvent.Delta>().isNotEmpty())
        assertEquals(initialCount + 2, repositories.chat.observeMessages().first().size)

        val history = repositories.chat.observeMessages().first()
        repositories.persona.activatePersona("persona-mentor")
        assertEquals("persona-mentor", repositories.persona.observeActivePersona().first()?.id)
        assertEquals(history, repositories.chat.observeMessages().first())
    }

    @Test
    fun `task changes update stats and shared memories survive persona switch`() = runTest {
        val before = repositories.stats.observeStats(container.store.today).first()
        repositories.task.updateStatus("task-2", TaskStatus.DONE)
        val after = repositories.stats.observeStats(container.store.today).first()
        val memories = repositories.memory.observeMemories().first()

        assertEquals(before.completedTaskCount + 1, after.completedTaskCount)
        assertEquals(0.5f, after.planCompletionRate)
        repositories.persona.activatePersona("persona-coach")
        assertEquals(memories, repositories.memory.observeMemories().first())
        assertNotSame(
            repositories.persona.observePersonaState("persona-friend").first(),
            repositories.persona.observePersonaState("persona-coach").first(),
        )
    }

    @Test
    fun `expression review and injection budget are enforced`() = runTest {
        repositories.expression.reviewRule("rule-1", ExpressionReviewAction.ADOPT)
        val selected = repositories.expression.selectForInjection("persona-friend", limit = 1, payloadChars = 4000)

        assertEquals(1, selected.size)
        assertEquals("rule-1", selected.single().id)
        repositories.expression.markInjected(selected.map(ExpressionRule::id))
        assertEquals(1, repositories.expression.getRule("rule-1")?.injectionCount)
        assertTrue(repositories.expression.selectForInjection("persona-friend", 2, 1).isEmpty())
    }

    @Test
    fun `onboarding settings can resume and finish`() = runTest {
        repositories.settings.updateOnboarding(OnboardingProgress(currentStep = 2, completed = false))
        assertEquals(2, repositories.settings.getSettings().onboarding.currentStep)

        val current = repositories.settings.getSettings()
        repositories.settings.updateSettings(current.copy(onboarding = OnboardingProgress(3, completed = true)))
        assertTrue(repositories.settings.observeSettings().first().onboarding.completed)
        assertEquals(3, repositories.persona.observePersonas().first().size)
        assertEquals(2, repositories.review.observeReviews().first().size)
        assertTrue(repositories.pomodoro.syncFromTomatoToDo().skippedCount > 0)
        assertTrue(repositories.diary.observeDiaryEntries("persona-friend").first().isNotEmpty())
        assertTrue(repositories.plan.observePlans(container.store.today).first().isNotEmpty())
    }
}
