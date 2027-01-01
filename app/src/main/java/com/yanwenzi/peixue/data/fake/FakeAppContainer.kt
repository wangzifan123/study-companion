package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.repository.AppRepositories
import java.time.Instant
import java.time.LocalDate

class FakeAppContainer(
    today: LocalDate = LocalDate.now(),
    now: Instant = Instant.now(),
    onboardingCompleted: Boolean = true,
) {
    val store = FakeStore(today, now, onboardingCompleted)

    val repositories = AppRepositories(
        chat = FakeChatRepository(store),
        persona = FakePersonaRepository(store),
        plan = FakePlanRepository(store),
        task = FakeTaskRepository(store),
        pomodoro = FakePomodoroRepository(store),
        review = FakeReviewRepository(store),
        memory = FakeMemoryRepository(store),
        diary = FakeDiaryRepository(store),
        stats = FakeStatsRepository(store),
        settings = FakeSettingsRepository(store),
        expression = FakeExpressionRepository(store),
    )
}
