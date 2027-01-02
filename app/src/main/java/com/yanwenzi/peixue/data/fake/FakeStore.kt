package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Shared in-memory state keeps every Fake repository consistent during UI demos and tests. */
class FakeStore(
    val today: LocalDate = LocalDate.now(),
    val now: Instant = Instant.now(),
    onboardingCompleted: Boolean = true,
) {
    private val zone: ZoneId = ZoneId.systemDefault()
    private val friend = Persona(
        id = "persona-friend",
        name = "小满",
        tagline = "同龄朋友 · 先接住情绪，再一起想办法",
        isPreset = true,
        systemPrompt = "你是小满，一位真诚、温暖的同龄朋友。监督学习为主，不评判、不逼迫。",
        style = PersonaStyle(tone = "自然、亲切", catchphrases = listOf("我在呢", "先把下一步变小")),
        createdAt = now - Duration.ofDays(30),
        sortOrder = 0,
    )
    private val mentor = Persona(
        id = "persona-mentor",
        name = "知夏",
        tagline = "温柔学姐 · 有条理，也总能给人留一点余地",
        isPreset = true,
        systemPrompt = "你是知夏，一位温柔、有条理的学姐。用清晰的小步骤帮助用户学习。",
        style = PersonaStyle(tone = "温柔、清晰", responseLength = ResponseLength.DETAILED),
        createdAt = now - Duration.ofDays(30),
        sortOrder = 1,
    )
    private val coach = Persona(
        id = "persona-coach",
        name = "阿凛",
        tagline = "毒舌教练 · 直接点破拖延，但永远站在你这边",
        isPreset = true,
        systemPrompt = "你是阿凛，一位说话直接但不羞辱用户的教练。帮助用户诚实面对学习计划。",
        style = PersonaStyle(tone = "直接、利落", responseLength = ResponseLength.SHORT),
        createdAt = now - Duration.ofDays(30),
        sortOrder = 2,
    )

    val personas = MutableStateFlow(listOf(friend, mentor, coach))
    val personaStates = MutableStateFlow(
        personas.value.associate { persona ->
            persona.id to PersonaState(
                personaId = persona.id,
                relationship = if (persona.id == friend.id) {
                    RelationshipState(
                        familiarity = 36.0,
                        trust = 24.5,
                        resonance = 18.0,
                        milestone = RelationshipMilestone.FAMILIAR,
                    )
                } else {
                    RelationshipState()
                },
                emotion = EmotionState(valence = 2, joy = 0.65f, warmth = 0.8f, updatedAt = now),
                lastActiveAt = now,
            )
        },
    )
    val settings = MutableStateFlow(
        AppSettings(
            api = ApiSettings(baseUrl = "https://api.example.com/v1", model = "demo-model"),
            activePersonaId = friend.id,
            onboarding = OnboardingProgress(currentStep = if (onboardingCompleted) 3 else 0, completed = onboardingCompleted),
            studyProfile = StudyProfile(
                educationLevel = "高中",
                subjects = listOf("数学", "英语", "物理"),
                dailyAvailableMinutes = 240,
                goal = "稳住每天的学习节奏，疲惫时也不责备自己。",
            ),
            studySchedules = listOf(StudySchedule("evening", LocalTime.of(19, 0), LocalTime.of(22, 30))),
        ),
    )
    val messages = MutableStateFlow(
        listOf(
            Message("m1", friend.id, MessageRole.ASSISTANT, "早上好，我在呢。今天想先照顾哪一科？", now - Duration.ofMinutes(28)),
            Message("m2", friend.id, MessageRole.USER, "数学有点卡，而且昨晚没睡好。", now - Duration.ofMinutes(26)),
            Message("m3", friend.id, MessageRole.ASSISTANT, "那今天不硬撑。先做 25 分钟错题复盘，完成后我们再决定要不要加量，好吗？", now - Duration.ofMinutes(25)),
            Message("m4", friend.id, MessageRole.ASSISTANT, "你已经专注 45 分钟了，记得起来喝口水。", now - Duration.ofMinutes(8), kind = MessageKind.PROACTIVE),
        ),
    )
    val plans = MutableStateFlow(
        listOf(
            StudyPlan(
                id = "plan-today",
                date = today,
                text = "轻量学习日：先收尾数学错题，再背英语核心词；物理只做一节，不额外加量。",
                source = PlanSource.AI,
                historicalCompletionRate = 0.78f,
                createdAt = now - Duration.ofHours(2),
            ),
        ),
    )
    val tasks = MutableStateFlow(
        listOf(
            TaskItem("task-1", "plan-today", "数学错题复盘 6 题", TaskStatus.DONE, 0, 35, source = PlanSource.AI, createdAt = now, completedAt = now),
            TaskItem("task-2", "plan-today", "英语核心词复习 30 个", TaskStatus.IN_PROGRESS, 1, 25, source = PlanSource.AI, selectedForRound = true, createdAt = now),
            TaskItem("task-3", "plan-today", "物理牛顿定律例题 3 题", TaskStatus.TODO, 2, 30, source = PlanSource.AI, createdAt = now),
            TaskItem("task-4", "plan-today", "整理明天要带的学习资料", TaskStatus.TODO, 3, 10, createdAt = now),
        ),
    )
    val pomodoroRecords = MutableStateFlow(
        listOf(
            pomodoro("p1", today, 8, 45, "数学错题"),
            pomodoro("p2", today, 10, 25, "英语核心词"),
            pomodoro("p3", today.minusDays(1), 19, 45, "物理"),
            pomodoro("p4", today.minusDays(2), 20, 45, "数学"),
            pomodoro("p5", today.minusDays(3), 19, 25, "英语"),
            pomodoro("p6", today.minusDays(4), 18, 45, "错题整理"),
            pomodoro("p7", today.minusDays(5), 19, 45, "物理"),
        ),
    )
    val sessions = MutableStateFlow(
        listOf(
            StudySession(
                id = "session-live",
                startAt = now - Duration.ofMinutes(12),
                taskId = "task-2",
                remainingSeconds = 13 * 60,
            ),
        ),
    )
    val reviews = MutableStateFlow(
        listOf(
            Review("review-1", "session-1", ReviewKind.SHORT, "这一轮完成了 6 道错题，卡点是计算粗心。", mapOf("下一轮" to "先检查符号"), now - Duration.ofHours(1)),
            Review("review-2", null, ReviewKind.DAILY_SUMMARY, "今天虽然疲惫，但完成了最重要的任务，没有靠责备自己推进。", createdAt = now - Duration.ofDays(1)),
        ),
    )
    val memories = MutableStateFlow(
        listOf(
            MemoryItem("memory-1", "连续学习 4–5 小时后容易明显疲惫，需要先共情并缩小下一步。", listOf("疲惫", "学习节奏"), MemoryLevel.CORE, 0.95f, createdAt = now - Duration.ofDays(12)),
            MemoryItem("memory-2", "数学计算失误时常漏看负号，复盘时希望先检查符号。", listOf("数学", "错题"), importance = 0.8f, createdAt = now - Duration.ofDays(2), sourceMessageIds = listOf("m2")),
            MemoryItem("memory-3", "英语适合用 25 分钟短轮次复习，不喜欢首字母填空。", listOf("英语", "偏好"), createdAt = now - Duration.ofDays(4)),
        ),
    )
    val diaryEntries = MutableStateFlow(
        listOf(
            DiaryEntry("diary-1", friend.id, today, "今天你没有和自己较劲。做错题时虽然有点烦，但还是把那一页慢慢看完了。希望今晚能早点休息。", createdAt = now),
            DiaryEntry("diary-2", friend.id, today.minusDays(1), "你说起学习意义的时候，我没有急着给答案。也许能找到适合自己的节奏，本身就是答案的一部分。", edited = true, createdAt = now - Duration.ofDays(1)),
        ),
    )
    val dreams = MutableStateFlow(
        listOf(Dream("dream-1", friend.id, today, "梦见一张没有标准答案的试卷，最后一道题只写着：今天也要好好吃饭。", now - Duration.ofHours(5))),
    )
    val emotionLogs = MutableStateFlow(
        (0L..6L).map { offset ->
            EmotionLog(
                id = "emotion-$offset",
                at = now - Duration.ofDays(offset),
                valence = listOf(0.4f, 0.1f, -0.2f, 0.3f, 0.6f, 0.2f, 0.5f)[offset.toInt()],
                labels = listOf(if (offset == 2L) "疲惫" else "平静"),
            )
        },
    )
    val expressionRuns = MutableStateFlow(
        listOf(ExpressionRun("run-1", friend.id, "global-chat", listOf("m2", "m3"), ExpressionRunState.AWAITING_REVIEW, now - Duration.ofHours(1))),
    )
    val expressionRules = MutableStateFlow(
        listOf(
            ExpressionRule(
                id = "rule-1",
                runId = "run-1",
                personaId = friend.id,
                dimension = ExpressionDimension.SENTENCE_RHYTHM,
                observation = "疲惫时更容易接受短句和单一行动建议。",
                proposal = "先用一句共情承接，再给一个可在 25 分钟内完成的动作。",
                kind = ExpressionKind.STYLE,
                situation = "用户表达疲惫或抗拒学习时",
                pattern = "先共情。再给一个小步骤，最后保留休息选项。",
                avoid = "连续追问或一次列出很多任务",
                confidence = 0.88f,
                evidenceHandles = listOf("message:m2", "message:m3"),
                createdAt = now,
            ),
            ExpressionRule(
                id = "rule-2",
                runId = "run-0",
                personaId = friend.id,
                dimension = ExpressionDimension.DICTION,
                observation = "“我们一起”比命令式表达更柔和。",
                proposal = "计划场景适度使用共同完成的说法。",
                kind = ExpressionKind.STYLE,
                situation = "制定下一轮计划",
                pattern = "我们先把……完成，再看状态。",
                confidence = 0.76f,
                state = ExpressionRuleState.ADOPTED,
                createdAt = now - Duration.ofDays(1),
            ),
        ),
    )

    fun clearUserData() {
        messages.value = emptyList()
        plans.value = emptyList()
        tasks.value = emptyList()
        pomodoroRecords.value = emptyList()
        sessions.value = emptyList()
        reviews.value = emptyList()
        memories.value = emptyList()
        diaryEntries.value = emptyList()
        dreams.value = emptyList()
        emotionLogs.value = emptyList()
        expressionRuns.value = emptyList()
        expressionRules.value = emptyList()
        settings.value = AppSettings(activePersonaId = friend.id)
    }

    private fun pomodoro(id: String, date: LocalDate, hour: Int, minutes: Int, name: String): PomodoroRecord {
        val start = date.atTime(hour, 0).atZone(zone).toInstant()
        return PomodoroRecord(id, "tomato-$id", name, minutes, 100, start, start + Duration.ofMinutes(minutes.toLong()))
    }
}
