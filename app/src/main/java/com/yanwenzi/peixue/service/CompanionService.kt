package com.yanwenzi.peixue.service

import com.yanwenzi.peixue.ai.AiMessage
import com.yanwenzi.peixue.ai.ChatCompletionRequest
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.data.db.DiaryDao
import com.yanwenzi.peixue.data.db.EmotionLogEntity
import com.yanwenzi.peixue.data.db.MessageDao
import com.yanwenzi.peixue.data.db.PersonaDao
import com.yanwenzi.peixue.data.db.ProactiveDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.data.repo.RoomMemoryRepository
import com.yanwenzi.peixue.domain.companion.AffectAnalyzer
import com.yanwenzi.peixue.domain.companion.RelationshipEngine
import com.yanwenzi.peixue.domain.memory.MemoryEngine
import com.yanwenzi.peixue.domain.model.EmotionLog
import com.yanwenzi.peixue.domain.model.EmotionSource
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryQuery
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.PersonaState
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Hooks invoked by the chat pipeline around each user/assistant turn. */
interface ConversationHooks {
    suspend fun onUserMessage(personaId: String, text: String, now: Instant)
    suspend fun onAssistantReply(personaId: String, userText: String, replyText: String, now: Instant)
}

object NoOpConversationHooks : ConversationHooks {
    override suspend fun onUserMessage(personaId: String, text: String, now: Instant) = Unit
    override suspend fun onAssistantReply(personaId: String, userText: String, replyText: String, now: Instant) = Unit
}

/**
 * B8/B9 conversation hook: marks proactive messages as replied, updates per-persona emotion and
 * three-axis relationship state (relationship only when the persona's switch is enabled), writes a
 * lightweight emotion log, and triggers memory extraction (B7).
 */
class CompanionService(
    private val personaDao: PersonaDao,
    private val diaryDao: DiaryDao,
    private val proactiveDao: ProactiveDao,
    private val memoryService: MemoryService? = null,
    private val clock: () -> Instant = { Instant.now() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) : ConversationHooks {

    override suspend fun onUserMessage(personaId: String, text: String, now: Instant) {
        proactiveDao.markAllReplied(personaId)
        val persona = personaDao.getById(personaId) ?: return
        val signal = AffectAnalyzer.analyze(text)
        val existingEntity = personaDao.getState(personaId)
        val state = existingEntity?.toDomain() ?: PersonaState(personaId)
        val todayEpochDay = now.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val result = RelationshipEngine.applyTurn(
            state = state,
            signal = signal,
            relationshipEnabled = persona.relationshipEnabled,
            now = now,
            todayEpochDay = todayEpochDay,
            dailyResetEpochDay = existingEntity?.dailyResetEpochDay ?: todayEpochDay,
        )
        personaDao.upsertState(result.state.toEntity(result.dailyResetEpochDay))
        if (signal.labels.isNotEmpty() || result.state.emotion.valence != state.emotion.valence) {
            diaryDao.insertEmotion(
                EmotionLog(
                    id = idFactory(),
                    at = now,
                    valence = result.state.emotion.valence.toFloat(),
                    labels = signal.labels,
                    note = text.take(80),
                    source = EmotionSource.AI_INFERRED,
                ).toEntity(),
            )
        }
    }

    override suspend fun onAssistantReply(personaId: String, userText: String, replyText: String, now: Instant) {
        val service = memoryService ?: return
        runCatching { service.extractFromRecent(limit = 12) }
    }
}

/** B7 memory extraction service: recent messages -> LLM JSON -> evidence-gated, deduped memories. */
class MemoryService(
    private val client: OpenAiCompatibleClient,
    private val settingsRepository: SettingsRepository,
    private val messageDao: MessageDao,
    private val memoryRepository: RoomMemoryRepository,
    private val clock: () -> Instant = { Instant.now() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun extractFromRecent(limit: Int = 12): List<MemoryItem> {
        val messages = messageDao.getRecent(limit + 4)
            .map { it.toDomain() }
            .filter { it.role != MessageRole.SYSTEM && it.content.isNotBlank() }
            .sortedBy { it.createdAt }
            .takeLast(limit)
        return extractFromMessages(messages)
    }

    suspend fun extractFromMessages(messages: List<Message>): List<MemoryItem> {
        if (messages.size < 2) return emptyList()
        val history = MemoryEngine.formatHistory(messages)
        val validIds = messages.map { it.id }.toSet()
        val prompt = MemoryEngine.buildExtractionPrompt(history)
        val api = settingsRepository.getSettings().api
        if (api.baseUrl.isBlank() || api.apiKey.isBlank() || api.model.isBlank()) return emptyList()
        val raw = client.chat(
            api = api,
            request = ChatCompletionRequest(
                model = api.model,
                messages = listOf(
                    AiMessage.system("你是严谨的记忆整理助手，只输出合法 JSON。"),
                    AiMessage.user(prompt),
                ),
                stream = false,
                temperature = 0.2,
            ),
        ).content
        val now = clock()
        val candidates = MemoryEngine.parseExtracted(raw, validIds, now, idFactory)
        if (candidates.isEmpty()) return emptyList()
        val existing = memoryRepository.search(MemoryQuery(limit = 50, includeArchived = false))
        val merged = MemoryEngine.mergeWithExisting(candidates, existing, now)
        for (item in merged) {
            memoryRepository.upsertMemory(item.copy(updatedAt = now))
        }
        return merged
    }
}

/** Simple helper used by daily settlement to collect today's conversation digest. */
fun Message.toDigestLine(): String = "${role.name.lowercase()}: ${content.take(200)}"

fun isSameDay(instant: Instant, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    instant.atZone(zone).toLocalDate() == date

fun minutesBetween(from: Instant, to: Instant): Long = Duration.between(from, to).toMinutes()
