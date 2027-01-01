package com.yanwenzi.peixue.domain.repository

data class AppRepositories(
    val chat: ChatRepository,
    val persona: PersonaRepository,
    val plan: PlanRepository,
    val task: TaskRepository,
    val pomodoro: PomodoroRepository,
    val review: ReviewRepository,
    val memory: MemoryRepository,
    val diary: DiaryRepository,
    val stats: StatsRepository,
    val settings: SettingsRepository,
    val expression: ExpressionRepository,
)
