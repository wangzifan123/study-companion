package com.yanwenzi.peixue.data.db

import com.yanwenzi.peixue.domain.model.ActiveExpectation
import com.yanwenzi.peixue.domain.model.Attachment
import com.yanwenzi.peixue.domain.model.DeliveryStatus
import com.yanwenzi.peixue.domain.model.DiaryEntry
import com.yanwenzi.peixue.domain.model.DiarySource
import com.yanwenzi.peixue.domain.model.Dream
import com.yanwenzi.peixue.domain.model.EmotionLog
import com.yanwenzi.peixue.domain.model.EmotionSource
import com.yanwenzi.peixue.domain.model.EmotionState
import com.yanwenzi.peixue.domain.model.ExpressionApplicability
import com.yanwenzi.peixue.domain.model.ExpressionDimension
import com.yanwenzi.peixue.domain.model.ExpressionKind
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.ExpressionRun
import com.yanwenzi.peixue.domain.model.ExpressionRunState
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.domain.model.MemoryStatus
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageKind
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.NegativeEmotionMode
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.PersonaState
import com.yanwenzi.peixue.domain.model.PersonaStyle
import com.yanwenzi.peixue.domain.model.PlanSource
import com.yanwenzi.peixue.domain.model.PlanStatus
import com.yanwenzi.peixue.domain.model.PomodoroRecord
import com.yanwenzi.peixue.domain.model.PomodoroSource
import com.yanwenzi.peixue.domain.model.RelationshipMilestone
import com.yanwenzi.peixue.domain.model.RelationshipState
import com.yanwenzi.peixue.domain.model.ResponseLength
import com.yanwenzi.peixue.domain.model.Review
import com.yanwenzi.peixue.domain.model.ReviewKind
import com.yanwenzi.peixue.domain.model.StudyPlan
import com.yanwenzi.peixue.domain.model.StudySession
import com.yanwenzi.peixue.domain.model.StudySessionSource
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.LocalDate

val AppJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
internal data class AttachmentDto(
    val type: String,
    val id: String,
    val displayName: String,
    val mimeType: String,
    val contentUri: String,
    val text: String? = null,
)

@Serializable
internal data class PersonaStyleDto(
    val tone: String = "",
    val addressForUser: String = "你",
    val responseLength: String = ResponseLength.ADAPTIVE.name,
    val catchphrases: List<String> = emptyList(),
    val traits: Map<String, String> = emptyMap(),
)

@Serializable
internal data class ExpressionApplicabilityDto(
    val channels: List<String> = emptyList(),
    val relationshipStages: List<String> = emptyList(),
    val emotionGates: List<String> = emptyList(),
    val intents: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
)

internal fun encodeStrings(values: List<String>): String = AppJson.encodeToString(values)
internal fun decodeStrings(raw: String): List<String> =
    runCatching { AppJson.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

internal fun encodeMap(values: Map<String, String>): String = AppJson.encodeToString(values)
internal fun decodeMap(raw: String): Map<String, String> =
    runCatching { AppJson.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())

private fun encodeAttachments(attachments: List<Attachment>): String {
    val dtos = attachments.map { attachment ->
        when (attachment) {
            is Attachment.Image -> AttachmentDto(
                type = "image",
                id = attachment.id,
                displayName = attachment.displayName,
                mimeType = attachment.mimeType,
                contentUri = attachment.contentUri,
            )
            is Attachment.TextFile -> AttachmentDto(
                type = "text",
                id = attachment.id,
                displayName = attachment.displayName,
                mimeType = attachment.mimeType,
                contentUri = attachment.contentUri,
                text = attachment.text,
            )
        }
    }
    return AppJson.encodeToString(dtos)
}

private fun decodeAttachments(raw: String): List<Attachment> =
    runCatching {
        AppJson.decodeFromString<List<AttachmentDto>>(raw).map { dto ->
            when (dto.type) {
                "image" -> Attachment.Image(dto.id, dto.displayName, dto.mimeType, dto.contentUri)
                else -> Attachment.TextFile(dto.id, dto.displayName, dto.mimeType, dto.contentUri, dto.text.orEmpty())
            }
        }
    }.getOrDefault(emptyList())

private fun <T : Enum<T>> parseEnum(name: String?, default: T, values: Array<T>): T =
    values.firstOrNull { it.name == name } ?: default

// ---- Persona ----

internal fun Persona.toEntity(): PersonaEntity {
    val styleDto = PersonaStyleDto(
        tone = style.tone,
        addressForUser = style.addressForUser,
        responseLength = style.responseLength.name,
        catchphrases = style.catchphrases,
        traits = style.traits,
    )
    return PersonaEntity(
        id = id,
        name = name,
        tagline = tagline,
        isPreset = isPreset,
        systemPrompt = systemPrompt,
        styleJson = AppJson.encodeToString(styleDto),
        avatarUri = avatarUri,
        relationshipEnabled = relationshipEnabled,
        createdAt = createdAt.toEpochMilli(),
        sortOrder = sortOrder,
    )
}

internal fun PersonaEntity.toDomain(): Persona {
    val dto = runCatching { AppJson.decodeFromString<PersonaStyleDto>(styleJson) }.getOrNull()
    val style = PersonaStyle(
        tone = dto?.tone ?: "",
        addressForUser = dto?.addressForUser ?: "你",
        responseLength = parseEnum(dto?.responseLength, ResponseLength.ADAPTIVE, ResponseLength.entries.toTypedArray()),
        catchphrases = dto?.catchphrases ?: emptyList(),
        traits = dto?.traits ?: emptyMap(),
    )
    return Persona(
        id = id,
        name = name,
        tagline = tagline,
        isPreset = isPreset,
        systemPrompt = systemPrompt,
        style = style,
        avatarUri = avatarUri,
        relationshipEnabled = relationshipEnabled,
        createdAt = Instant.ofEpochMilli(createdAt),
        sortOrder = sortOrder,
    )
}

internal fun PersonaState.toEntity(dailyResetEpochDay: Long): PersonaStateEntity = PersonaStateEntity(
    personaId = personaId,
    familiarity = relationship.familiarity,
    trust = relationship.trust,
    resonance = relationship.resonance,
    milestone = relationship.milestone.name,
    dailyFamiliarityGain = relationship.dailyFamiliarityGain,
    dailyTrustGain = relationship.dailyTrustGain,
    dailyResonanceGain = relationship.dailyResonanceGain,
    dailyResetEpochDay = dailyResetEpochDay,
    valence = emotion.valence,
    negativeMode = emotion.negativeMode?.name,
    joy = emotion.joy,
    warmth = emotion.warmth,
    sadness = emotion.sadness,
    anxiety = emotion.anxiety,
    irritation = emotion.irritation,
    emotionUpdatedAt = emotion.updatedAt?.toEpochMilli(),
    expectationText = activeExpectation?.text,
    expectationCreatedAt = activeExpectation?.createdAt?.toEpochMilli(),
    expectationExpiresAt = activeExpectation?.expiresAt?.toEpochMilli(),
    lastActiveAt = lastActiveAt?.toEpochMilli(),
)

internal fun PersonaStateEntity.toDomain(): PersonaState = PersonaState(
    personaId = personaId,
    relationship = RelationshipState(
        familiarity = familiarity,
        trust = trust,
        resonance = resonance,
        milestone = parseEnum(milestone, RelationshipMilestone.NEW_ACQUAINTANCE, RelationshipMilestone.entries.toTypedArray()),
        dailyFamiliarityGain = dailyFamiliarityGain,
        dailyTrustGain = dailyTrustGain,
        dailyResonanceGain = dailyResonanceGain,
    ),
    emotion = EmotionState(
        valence = valence,
        negativeMode = negativeMode?.let { runCatching { NegativeEmotionMode.valueOf(it) }.getOrNull() },
        joy = joy,
        warmth = warmth,
        sadness = sadness,
        anxiety = anxiety,
        irritation = irritation,
        updatedAt = emotionUpdatedAt?.let(Instant::ofEpochMilli),
    ),
    activeExpectation = if (expectationText != null && expectationExpiresAt != null) {
        ActiveExpectation(
            text = expectationText,
            createdAt = Instant.ofEpochMilli(expectationCreatedAt ?: 0L),
            expiresAt = Instant.ofEpochMilli(expectationExpiresAt),
        )
    } else {
        null
    },
    lastActiveAt = lastActiveAt?.let(Instant::ofEpochMilli),
)

// ---- Message ----

internal fun Message.toEntity(): MessageEntity = MessageEntity(
    id = id,
    personaId = personaId,
    role = role.name,
    content = content,
    createdAt = createdAt.toEpochMilli(),
    kind = kind.name,
    attachmentsJson = encodeAttachments(attachments),
    injectedMemoryIdsJson = encodeStrings(injectedMemoryIds),
    injectedExpressionRuleIdsJson = encodeStrings(injectedExpressionRuleIds),
    deliveryStatus = deliveryStatus.name,
    errorMessage = errorMessage,
)

internal fun MessageEntity.toDomain(): Message = Message(
    id = id,
    personaId = personaId,
    role = parseEnum(role, MessageRole.USER, MessageRole.entries.toTypedArray()),
    content = content,
    createdAt = Instant.ofEpochMilli(createdAt),
    kind = parseEnum(kind, MessageKind.CHAT, MessageKind.entries.toTypedArray()),
    attachments = decodeAttachments(attachmentsJson),
    injectedMemoryIds = decodeStrings(injectedMemoryIdsJson),
    injectedExpressionRuleIds = decodeStrings(injectedExpressionRuleIdsJson),
    deliveryStatus = parseEnum(deliveryStatus, DeliveryStatus.SENT, DeliveryStatus.entries.toTypedArray()),
    errorMessage = errorMessage,
)

// ---- Plan / Task ----

internal fun StudyPlan.toEntity(): StudyPlanEntity = StudyPlanEntity(
    id = id,
    date = date.toEpochDay(),
    text = text,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    source = source.name,
    historicalCompletionRate = historicalCompletionRate,
    status = status.name,
)

internal fun StudyPlanEntity.toDomain(): StudyPlan = StudyPlan(
    id = id,
    date = LocalDate.ofEpochDay(date),
    text = text,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    source = parseEnum(source, PlanSource.MANUAL, PlanSource.entries.toTypedArray()),
    historicalCompletionRate = historicalCompletionRate,
    status = parseEnum(status, PlanStatus.ACTIVE, PlanStatus.entries.toTypedArray()),
)

internal fun TaskItem.toEntity(): TaskItemEntity = TaskItemEntity(
    id = id,
    planId = planId,
    title = title,
    status = status.name,
    order = order,
    estimatedMinutes = estimatedMinutes,
    note = note,
    source = source.name,
    selectedForRound = selectedForRound,
    createdAt = createdAt.toEpochMilli(),
    completedAt = completedAt?.toEpochMilli(),
)

internal fun TaskItemEntity.toDomain(): TaskItem = TaskItem(
    id = id,
    planId = planId,
    title = title,
    status = parseEnum(status, TaskStatus.TODO, TaskStatus.entries.toTypedArray()),
    order = order,
    estimatedMinutes = estimatedMinutes,
    note = note,
    source = parseEnum(source, PlanSource.MANUAL, PlanSource.entries.toTypedArray()),
    selectedForRound = selectedForRound,
    createdAt = Instant.ofEpochMilli(createdAt),
    completedAt = completedAt?.let(Instant::ofEpochMilli),
)

// ---- Study session / pomodoro / review ----

internal fun StudySession.toEntity(): StudySessionEntity = StudySessionEntity(
    id = id,
    startAt = startAt.toEpochMilli(),
    endAt = endAt?.toEpochMilli(),
    source = source.name,
    note = note,
    taskId = taskId,
    remainingSeconds = remainingSeconds,
)

internal fun StudySessionEntity.toDomain(): StudySession = StudySession(
    id = id,
    startAt = Instant.ofEpochMilli(startAt),
    endAt = endAt?.let(Instant::ofEpochMilli),
    source = parseEnum(source, StudySessionSource.TOMATO_NOTIFICATION, StudySessionSource.entries.toTypedArray()),
    note = note,
    taskId = taskId,
    remainingSeconds = remainingSeconds,
)

internal fun PomodoroRecord.toEntity(): PomodoroRecordEntity = PomodoroRecordEntity(
    id = id,
    externalId = externalId,
    name = name,
    minutes = minutes,
    completionPct = completionPct,
    startDate = startDate.toEpochMilli(),
    createDate = createDate.toEpochMilli(),
    source = source.name,
)

internal fun PomodoroRecordEntity.toDomain(): PomodoroRecord = PomodoroRecord(
    id = id,
    externalId = externalId,
    name = name,
    minutes = minutes,
    completionPct = completionPct,
    startDate = Instant.ofEpochMilli(startDate),
    createDate = Instant.ofEpochMilli(createDate),
    source = parseEnum(source, PomodoroSource.TOMATO_TODO, PomodoroSource.entries.toTypedArray()),
)

internal fun Review.toEntity(): ReviewEntity = ReviewEntity(
    id = id,
    sessionId = sessionId,
    kind = kind.name,
    text = text,
    answersJson = encodeMap(answers),
    createdAt = createdAt.toEpochMilli(),
)

internal fun ReviewEntity.toDomain(): Review = Review(
    id = id,
    sessionId = sessionId,
    kind = parseEnum(kind, ReviewKind.SHORT, ReviewKind.entries.toTypedArray()),
    text = text,
    answers = decodeMap(answersJson),
    createdAt = Instant.ofEpochMilli(createdAt),
)

// ---- Memory ----

internal fun MemoryItem.toEntity(): MemoryItemEntity = MemoryItemEntity(
    id = id,
    content = content,
    keywordsJson = encodeStrings(keywords),
    level = level.name,
    importance = importance,
    confidence = confidence,
    status = status.name,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    lastAccessedAt = lastAccessedAt?.toEpochMilli(),
    sourceMessageIdsJson = encodeStrings(sourceMessageIds),
    evidenceHandlesJson = encodeStrings(evidenceHandles),
)

internal fun MemoryItemEntity.toDomain(): MemoryItem = MemoryItem(
    id = id,
    content = content,
    keywords = decodeStrings(keywordsJson),
    level = parseEnum(level, MemoryLevel.STABLE, MemoryLevel.entries.toTypedArray()),
    importance = importance,
    confidence = confidence,
    status = parseEnum(status, MemoryStatus.ACTIVE, MemoryStatus.entries.toTypedArray()),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    lastAccessedAt = lastAccessedAt?.let { Instant.ofEpochMilli(it) },
    sourceMessageIds = decodeStrings(sourceMessageIdsJson),
    evidenceHandles = decodeStrings(evidenceHandlesJson),
)

// ---- Diary ----

internal fun DiaryEntry.toEntity(): DiaryEntryEntity = DiaryEntryEntity(
    id = id,
    personaId = personaId,
    date = date.toEpochDay(),
    text = text,
    edited = edited,
    source = source.name,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

internal fun DiaryEntryEntity.toDomain(): DiaryEntry = DiaryEntry(
    id = id,
    personaId = personaId,
    date = LocalDate.ofEpochDay(date),
    text = text,
    edited = edited,
    source = parseEnum(source, DiarySource.AI, DiarySource.entries.toTypedArray()),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun Dream.toEntity(): DreamEntity = DreamEntity(
    id = id,
    personaId = personaId,
    date = date.toEpochDay(),
    text = text,
    createdAt = createdAt.toEpochMilli(),
)

internal fun DreamEntity.toDomain(): Dream = Dream(
    id = id,
    personaId = personaId,
    date = LocalDate.ofEpochDay(date),
    text = text,
    createdAt = Instant.ofEpochMilli(createdAt),
)

internal fun EmotionLog.toEntity(): EmotionLogEntity = EmotionLogEntity(
    id = id,
    at = at.toEpochMilli(),
    valence = valence,
    labelsJson = encodeStrings(labels),
    note = note,
    source = source.name,
)

internal fun EmotionLogEntity.toDomain(): EmotionLog = EmotionLog(
    id = id,
    at = Instant.ofEpochMilli(at),
    valence = valence,
    labels = decodeStrings(labelsJson),
    note = note,
    source = parseEnum(source, EmotionSource.USER, EmotionSource.entries.toTypedArray()),
)

// ---- Expression ----

internal fun ExpressionRun.toEntity(): ExpressionRunEntity = ExpressionRunEntity(
    id = id,
    ownerKey = ownerKey,
    scopeKey = scopeKey,
    sampleMessageIdsJson = encodeStrings(sampleMessageIds),
    state = state.name,
    createdAt = createdAt.toEpochMilli(),
    decidedAt = decidedAt?.toEpochMilli(),
    errorMessage = errorMessage,
)

internal fun ExpressionRunEntity.toDomain(): ExpressionRun = ExpressionRun(
    id = id,
    ownerKey = ownerKey,
    scopeKey = scopeKey,
    sampleMessageIds = decodeStrings(sampleMessageIdsJson),
    state = parseEnum(state, ExpressionRunState.PENDING, ExpressionRunState.entries.toTypedArray()),
    createdAt = Instant.ofEpochMilli(createdAt),
    decidedAt = decidedAt?.let(Instant::ofEpochMilli),
    errorMessage = errorMessage,
)

internal fun ExpressionRule.toEntity(): ExpressionRuleEntity {
    val applicabilityDto = ExpressionApplicabilityDto(
        channels = applicability.channels,
        relationshipStages = applicability.relationshipStages.map { it.name },
        emotionGates = applicability.emotionGates,
        intents = applicability.intents,
        keywords = applicability.keywords,
    )
    return ExpressionRuleEntity(
        id = id,
        runId = runId,
        personaId = personaId,
        dimension = dimension.name,
        observation = observation,
        proposal = proposal,
        kind = kind.name,
        situation = situation,
        pattern = pattern,
        avoid = avoid,
        applicabilityJson = AppJson.encodeToString(applicabilityDto),
        confidence = confidence,
        evidenceHandlesJson = encodeStrings(evidenceHandles),
        state = state.name,
        ordinal = ordinal,
        createdAt = createdAt.toEpochMilli(),
        updatedAt = updatedAt.toEpochMilli(),
        lastInjectedAt = lastInjectedAt?.toEpochMilli(),
        injectionCount = injectionCount,
    )
}

internal fun ExpressionRuleEntity.toDomain(): ExpressionRule {
    val dto = runCatching { AppJson.decodeFromString<ExpressionApplicabilityDto>(applicabilityJson) }.getOrNull()
    return ExpressionRule(
        id = id,
        runId = runId,
        personaId = personaId,
        dimension = parseEnum(dimension, ExpressionDimension.OTHER, ExpressionDimension.entries.toTypedArray()),
        observation = observation,
        proposal = proposal,
        kind = parseEnum(kind, ExpressionKind.STYLE, ExpressionKind.entries.toTypedArray()),
        situation = situation,
        pattern = pattern,
        avoid = avoid,
        applicability = ExpressionApplicability(
            channels = dto?.channels ?: emptyList(),
            relationshipStages = (dto?.relationshipStages ?: emptyList()).mapNotNull { name ->
                RelationshipMilestone.entries.firstOrNull { it.name == name }
            },
            emotionGates = dto?.emotionGates ?: emptyList(),
            intents = dto?.intents ?: emptyList(),
            keywords = dto?.keywords ?: emptyList(),
        ),
        confidence = confidence,
        evidenceHandles = decodeStrings(evidenceHandlesJson),
        state = parseEnum(state, ExpressionRuleState.PENDING, ExpressionRuleState.entries.toTypedArray()),
        ordinal = ordinal,
        createdAt = Instant.ofEpochMilli(createdAt),
        updatedAt = Instant.ofEpochMilli(updatedAt),
        lastInjectedAt = lastInjectedAt?.let(Instant::ofEpochMilli),
        injectionCount = injectionCount,
    )
}

// ---- Proactive ----

internal fun ProactiveEventEntity.toDomain(): com.yanwenzi.peixue.domain.proactive.ProactiveEvent = com.yanwenzi.peixue.domain.proactive.ProactiveEvent(
    id = id,
    personaId = personaId,
    trigger = parseEnum(trigger, com.yanwenzi.peixue.domain.proactive.ProactiveTrigger.PRE_STUDY, com.yanwenzi.peixue.domain.proactive.ProactiveTrigger.entries.toTypedArray()),
    at = Instant.ofEpochMilli(at),
    delivered = delivered,
    reason = reason,
    messageId = messageId,
    replied = replied,
    epochDay = epochDay,
)

internal fun com.yanwenzi.peixue.domain.proactive.ProactiveEvent.toEntity(): ProactiveEventEntity = ProactiveEventEntity(
    id = id,
    personaId = personaId,
    trigger = trigger.name,
    at = at.toEpochMilli(),
    delivered = delivered,
    reason = reason,
    messageId = messageId,
    replied = replied,
    epochDay = epochDay,
)
