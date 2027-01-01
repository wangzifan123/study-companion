package com.yanwenzi.peixue.service

import com.yanwenzi.peixue.ai.AiMessage
import com.yanwenzi.peixue.ai.ChatCompletionRequest
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.data.db.DiaryDao
import com.yanwenzi.peixue.data.db.MessageDao
import com.yanwenzi.peixue.data.db.PomodoroDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.domain.companion.DiaryEngine
import com.yanwenzi.peixue.domain.model.DiaryEntry
import com.yanwenzi.peixue.domain.model.DiarySource
import com.yanwenzi.peixue.domain.model.Dream
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.repository.PersonaRepository
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** B8 diary & dream generation (runs in daily settlement / on demand; AI writes in persona voice). */
class DiaryService(
    private val diaryDao: DiaryDao,
    private val messageDao: MessageDao,
    private val pomodoroDao: PomodoroDao,
    private val personaRepository: PersonaRepository,
    private val settingsRepository: SettingsRepository,
    private val client: OpenAiCompatibleClient,
    private val clock: () -> Instant = { Instant.now() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    suspend fun generateDiaryFor(date: LocalDate, personaId: String? = null): DiaryEntry? {
        val persona = personaId?.let { personaRepository.getPersona(it) }
            ?: personaRepository.observeActivePersona().first()
            ?: return null
        diaryDao.getEntryForDay(persona.id, date.toEpochDay())?.let { return it.toDomain() }
        val settings = settingsRepository.getSettings()
        if (settings.api.baseUrl.isBlank() || settings.api.apiKey.isBlank() || settings.api.model.isBlank()) return null

        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val records = pomodoroDao.getAll().filter { it.startDate in dayStart until dayEnd }
        val messages = messageDao.getAll().filter {
            it.createdAt in dayStart until dayEnd && it.role != MessageRole.SYSTEM.name && it.content.isNotBlank()
        }
        val digest = messages.joinToString("\n") { message ->
            val who = if (message.role == MessageRole.USER.name) "用户" else "我"
            "$who：${message.content.take(200)}"
        }
        val emotions = diaryDao.getAllEmotions().filter { it.at in dayStart until dayEnd }
        val emotionSummary = if (emotions.isEmpty()) {
            "今天没有记录明显情绪波动"
        } else {
            val avg = emotions.map { it.valence }.average()
            val labels = emotions.flatMap { com.yanwenzi.peixue.data.db.decodeStrings(it.labelsJson) }.distinct().take(6)
            "平均情绪值 ${"%.1f".format(avg)}${if (labels.isEmpty()) "" else "，标签：${labels.joinToString("、")}"}"
        }
        val prompt = DiaryEngine.buildDiaryPrompt(
            persona = persona,
            date = date.toString(),
            conversationDigest = digest,
            studySummary = "专注 ${records.sumOf { it.minutes }} 分钟（${records.size} 个番茄）",
            emotionSummary = emotionSummary,
        )
        val raw = runCatching {
            client.chat(
                api = settings.api,
                request = ChatCompletionRequest(
                    model = settings.api.model,
                    messages = listOf(AiMessage.system(persona.systemPrompt), AiMessage.user(prompt)),
                    stream = false,
                    temperature = 0.7,
                    maxTokens = 400,
                ),
            ).content
        }.getOrNull() ?: return null
        val text = DiaryEngine.cleanGeneratedText(raw)
        if (text.isBlank()) return null
        val now = clock()
        val entry = DiaryEntry(
            id = idFactory(),
            personaId = persona.id,
            date = date,
            text = text,
            edited = false,
            source = DiarySource.AI,
            createdAt = now,
            updatedAt = now,
        )
        diaryDao.upsertEntry(entry.toEntity())
        return entry
    }

    suspend fun generateDreamFor(date: LocalDate, personaId: String? = null): Dream? {
        val persona = personaId?.let { personaRepository.getPersona(it) }
            ?: personaRepository.observeActivePersona().first()
            ?: return null
        diaryDao.getDreamForDay(persona.id, date.toEpochDay())?.let { return it.toDomain() }
        val settings = settingsRepository.getSettings()
        if (settings.api.baseUrl.isBlank() || settings.api.apiKey.isBlank() || settings.api.model.isBlank()) return null
        val raw = runCatching {
            client.chat(
                api = settings.api,
                request = ChatCompletionRequest(
                    model = settings.api.model,
                    messages = listOf(
                        AiMessage.system(persona.systemPrompt),
                        AiMessage.user(DiaryEngine.buildDreamPrompt(persona, date.toString())),
                    ),
                    stream = false,
                    temperature = 0.9,
                    maxTokens = 220,
                ),
            ).content
        }.getOrNull() ?: return null
        val text = DiaryEngine.cleanGeneratedText(raw, maxChars = 400)
        if (text.isBlank()) return null
        val dream = Dream(
            id = idFactory(),
            personaId = persona.id,
            date = date,
            text = text,
            createdAt = clock(),
        )
        diaryDao.insertDream(dream.toEntity())
        return dream
    }
}
