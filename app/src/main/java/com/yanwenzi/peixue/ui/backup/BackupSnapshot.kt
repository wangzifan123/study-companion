package com.yanwenzi.peixue.ui.backup

import com.yanwenzi.peixue.domain.model.*
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * 备份快照（schema = [BackupSnapshot.SCHEMA]）。
 *
 * 范围说明：
 * - 聊天记录不在内：`ChatRepository` 只能追加/删除，没有导入写入入口，导入时跳过。
 * - 番茄ToDo 记录与实时会话不在内：它们是只读外部数据，重新同步即可。
 * - 导入是「按 id 合并」，不会先清空本机数据。
 */
@Serializable
data class BackupSnapshot(
    val schema: String = SCHEMA,
    val version: Int = VERSION,
    val exportedAt: String,
    val settings: SettingsDto,
    val personas: List<PersonaDto> = emptyList(),
    val personaStates: List<PersonaStateDto> = emptyList(),
    val plans: List<PlanDto> = emptyList(),
    val tasks: List<TaskDto> = emptyList(),
    val reviews: List<ReviewDto> = emptyList(),
    val memories: List<MemoryDto> = emptyList(),
    val diaryEntries: List<DiaryDto> = emptyList(),
    val dreams: List<DreamDto> = emptyList(),
    val emotionLogs: List<EmotionDto> = emptyList(),
    val expressionRules: List<ExpressionRuleDto> = emptyList(),
) {
    companion object {
        const val SCHEMA = "peixue-backup"
        const val VERSION = 1
    }
}

@Serializable
data class SettingsDto(
    val api: ApiDto,
    val activePersonaId: String? = null,
    val onboarding: OnboardingDto = OnboardingDto(),
    val studyProfile: StudyProfileDto = StudyProfileDto(),
    val studySchedules: List<ScheduleDto> = emptyList(),
    val checkIn: CheckInDto = CheckInDto(),
    val expression: ExpressionSettingsDto = ExpressionSettingsDto(),
    val appearance: AppearanceSettingsDto = AppearanceSettingsDto(),
    val recentContextCount: Int = 20,
    val lastSyncAt: Long? = null,
    val lastSyncImportedCount: Int? = null,
    val lastSyncSkippedCount: Int? = null,
    val lastSyncError: String? = null,
)

@Serializable
data class ApiDto(
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val visionModel: String? = null,
    val embeddingModel: String? = null,
)

@Serializable
data class OnboardingDto(val currentStep: Int = 0, val completed: Boolean = false)

@Serializable
data class StudyProfileDto(
    val educationLevel: String = "",
    val subjects: List<String> = emptyList(),
    val dailyAvailableMinutes: Int = 120,
    val goal: String = "",
)

@Serializable
data class ScheduleDto(
    val id: String,
    val start: String,
    val end: String,
    val enabled: Boolean = true,
    val reminderEnabled: Boolean = true,
)

@Serializable
data class CheckInDto(
    val mode: String = "FOLLOW_TOMATO",
    val intervalMinutes: Int = 45,
    val quietHoursStart: String = "23:00",
    val quietHoursEnd: String = "07:00",
    val dailyBudget: Int = 6,
)

@Serializable
data class ExpressionSettingsDto(
    val learningEnabled: Boolean = true,
    val autoAdoptEnabled: Boolean = false,
    val minimumConfidence: Float = 0.65f,
    val rulesPerTurn: Int = 2,
    val payloadChars: Int = 4000,
    val styleReviewEnabled: Boolean = false,
)

@Serializable
data class AppearanceSettingsDto(
    val themeMode: String = "SYSTEM",
    val themeId: String = "blue",
    val dynamicColor: Boolean = true,
)

@Serializable
data class PersonaDto(
    val id: String,
    val name: String,
    val tagline: String = "",
    val isPreset: Boolean = false,
    val systemPrompt: String,
    val style: PersonaStyleDto = PersonaStyleDto(),
    val avatarUri: String? = null,
    val relationshipEnabled: Boolean = false,
    val createdAt: String,
    val sortOrder: Int = 3,
)

@Serializable
data class PersonaStyleDto(
    val tone: String = "",
    val addressForUser: String = "你",
    val responseLength: String = "ADAPTIVE",
    val catchphrases: List<String> = emptyList(),
    val traits: Map<String, String> = emptyMap(),
)

@Serializable
data class PersonaStateDto(
    val personaId: String,
    val familiarity: Double = 0.0,
    val trust: Double = 0.0,
    val resonance: Double = 0.0,
    val milestone: String = "NEW_ACQUAINTANCE",
    val dailyFamiliarityGain: Double = 0.0,
    val dailyTrustGain: Double = 0.0,
    val dailyResonanceGain: Double = 0.0,
    val emotion: EmotionStateDto = EmotionStateDto(),
    val activeExpectation: ExpectationDto? = null,
    val lastActiveAt: String? = null,
)

@Serializable
data class EmotionStateDto(
    val valence: Int = 0,
    val negativeMode: String? = null,
    val joy: Float = 0f,
    val warmth: Float = 0f,
    val sadness: Float = 0f,
    val anxiety: Float = 0f,
    val irritation: Float = 0f,
    val updatedAt: String? = null,
)

@Serializable
data class ExpectationDto(val text: String, val createdAt: String, val expiresAt: String)

@Serializable
data class PlanDto(
    val id: String,
    val date: String,
    val text: String,
    val createdAt: String,
    val updatedAt: String,
    val source: String = "MANUAL",
    val historicalCompletionRate: Float? = null,
    val status: String = "ACTIVE",
)

@Serializable
data class TaskDto(
    val id: String,
    val planId: String,
    val title: String,
    val status: String = "TODO",
    val order: Int = 0,
    val estimatedMinutes: Int? = null,
    val note: String = "",
    val source: String = "MANUAL",
    val selectedForRound: Boolean = false,
    val createdAt: String,
    val completedAt: String? = null,
)

@Serializable
data class ReviewDto(
    val id: String,
    val sessionId: String? = null,
    val kind: String,
    val text: String,
    val answers: Map<String, String> = emptyMap(),
    val createdAt: String,
)

@Serializable
data class MemoryDto(
    val id: String,
    val content: String,
    val keywords: List<String> = emptyList(),
    val level: String = "STABLE",
    val importance: Float = 0.5f,
    val confidence: Float = 1f,
    val status: String = "ACTIVE",
    val createdAt: String,
    val updatedAt: String,
    val lastAccessedAt: String? = null,
    val sourceMessageIds: List<String> = emptyList(),
    val evidenceHandles: List<String> = emptyList(),
)

@Serializable
data class DiaryDto(
    val id: String,
    val personaId: String,
    val date: String,
    val text: String,
    val edited: Boolean = false,
    val source: String = "AI",
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class DreamDto(
    val id: String,
    val personaId: String,
    val date: String,
    val text: String,
    val createdAt: String,
)

@Serializable
data class EmotionDto(
    val id: String,
    val at: String,
    val valence: Float,
    val labels: List<String> = emptyList(),
    val note: String = "",
    val source: String = "USER",
)

@Serializable
data class ExpressionRuleDto(
    val id: String,
    val runId: String,
    val personaId: String,
    val dimension: String,
    val observation: String,
    val proposal: String,
    val kind: String = "STYLE",
    val situation: String = "",
    val pattern: String = "",
    val avoid: String = "",
    val applicability: ApplicabilityDto = ApplicabilityDto(),
    val confidence: Float = 0f,
    val evidenceHandles: List<String> = emptyList(),
    val state: String = "PENDING",
    val ordinal: Int = 0,
    val createdAt: String,
    val updatedAt: String,
    val lastInjectedAt: String? = null,
    val injectionCount: Int = 0,
)

@Serializable
data class ApplicabilityDto(
    val channels: List<String> = emptyList(),
    val relationshipStages: List<String> = emptyList(),
    val emotionGates: List<String> = emptyList(),
    val intents: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
)

// ---------- domain -> dto ----------

fun AppSettings.toDto() = SettingsDto(
    api = ApiDto(api.baseUrl, api.apiKey, api.model, api.visionModel, api.embeddingModel),
    activePersonaId = activePersonaId,
    onboarding = OnboardingDto(onboarding.currentStep, onboarding.completed),
    studyProfile = StudyProfileDto(
        studyProfile.educationLevel,
        studyProfile.subjects,
        studyProfile.dailyAvailableMinutes,
        studyProfile.goal,
    ),
    studySchedules = studySchedules.map {
        ScheduleDto(it.id, it.start.toString(), it.end.toString(), it.enabled, it.reminderEnabled)
    },
    checkIn = CheckInDto(
        checkIn.mode.name,
        checkIn.intervalMinutes,
        checkIn.quietHoursStart.toString(),
        checkIn.quietHoursEnd.toString(),
        checkIn.dailyBudget,
    ),
    expression = ExpressionSettingsDto(
        expression.learningEnabled,
        expression.autoAdoptEnabled,
        expression.minimumConfidence,
        expression.rulesPerTurn,
        expression.payloadChars,
        expression.styleReviewEnabled,
    ),
    appearance = AppearanceSettingsDto(
        themeMode = appearance.themeMode.name,
        themeId = AppearanceThemeIds.normalize(appearance.themeId),
        dynamicColor = appearance.dynamicColor,
    ),
    recentContextCount = recentContextCount,
    lastSyncAt = lastSyncAt,
    lastSyncImportedCount = lastSyncImportedCount,
    lastSyncSkippedCount = lastSyncSkippedCount,
    lastSyncError = lastSyncError,
)

fun Persona.toDto() = PersonaDto(
    id = id,
    name = name,
    tagline = tagline,
    isPreset = isPreset,
    systemPrompt = systemPrompt,
    style = PersonaStyleDto(
        style.tone,
        style.addressForUser,
        style.responseLength.name,
        style.catchphrases,
        style.traits,
    ),
    avatarUri = avatarUri,
    relationshipEnabled = relationshipEnabled,
    createdAt = createdAt.toString(),
    sortOrder = sortOrder,
)

fun PersonaState.toDto() = PersonaStateDto(
    personaId = personaId,
    familiarity = relationship.familiarity,
    trust = relationship.trust,
    resonance = relationship.resonance,
    milestone = relationship.milestone.name,
    dailyFamiliarityGain = relationship.dailyFamiliarityGain,
    dailyTrustGain = relationship.dailyTrustGain,
    dailyResonanceGain = relationship.dailyResonanceGain,
    emotion = EmotionStateDto(
        emotion.valence,
        emotion.negativeMode?.name,
        emotion.joy,
        emotion.warmth,
        emotion.sadness,
        emotion.anxiety,
        emotion.irritation,
        emotion.updatedAt?.toString(),
    ),
    activeExpectation = activeExpectation?.let {
        ExpectationDto(it.text, it.createdAt.toString(), it.expiresAt.toString())
    },
    lastActiveAt = lastActiveAt?.toString(),
)

fun StudyPlan.toDto() = PlanDto(
    id = id,
    date = date.toString(),
    text = text,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    source = source.name,
    historicalCompletionRate = historicalCompletionRate,
    status = status.name,
)

fun TaskItem.toDto() = TaskDto(
    id = id,
    planId = planId,
    title = title,
    status = status.name,
    order = order,
    estimatedMinutes = estimatedMinutes,
    note = note,
    source = source.name,
    selectedForRound = selectedForRound,
    createdAt = createdAt.toString(),
    completedAt = completedAt?.toString(),
)

fun Review.toDto() = ReviewDto(id, sessionId, kind.name, text, answers, createdAt.toString())

fun MemoryItem.toDto() = MemoryDto(
    id = id,
    content = content,
    keywords = keywords,
    level = level.name,
    importance = importance,
    confidence = confidence,
    status = status.name,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    lastAccessedAt = lastAccessedAt?.toString(),
    sourceMessageIds = sourceMessageIds,
    evidenceHandles = evidenceHandles,
)

fun DiaryEntry.toDto() = DiaryDto(
    id = id,
    personaId = personaId,
    date = date.toString(),
    text = text,
    edited = edited,
    source = source.name,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
)

fun Dream.toDto() = DreamDto(id, personaId, date.toString(), text, createdAt.toString())

fun EmotionLog.toDto() = EmotionDto(id, at.toString(), valence, labels, note, source.name)

fun ExpressionRule.toDto() = ExpressionRuleDto(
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
    applicability = ApplicabilityDto(
        applicability.channels,
        applicability.relationshipStages.map { it.name },
        applicability.emotionGates,
        applicability.intents,
        applicability.keywords,
    ),
    confidence = confidence,
    evidenceHandles = evidenceHandles,
    state = state.name,
    ordinal = ordinal,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    lastInjectedAt = lastInjectedAt?.toString(),
    injectionCount = injectionCount,
)

// ---------- dto -> domain ----------

private inline fun <reified T : Enum<T>> String.enumOrNull(): T? =
    runCatching { enumValueOf<T>(this) }.getOrNull()

private fun String.instantOrNull(): Instant? = runCatching { Instant.parse(this) }.getOrNull()
private fun String.localDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()
private fun String.localTimeOrNull(): LocalTime? = runCatching { LocalTime.parse(this) }.getOrNull()

/** 解析失败时返回 null，调用方跳过该条并记一条 warning。 */
fun SettingsDto.toDomain(): AppSettings = AppSettings(
    api = ApiSettings(api.baseUrl, api.apiKey, api.model, api.visionModel, api.embeddingModel),
    activePersonaId = activePersonaId,
    onboarding = OnboardingProgress(onboarding.currentStep.coerceIn(0, 3), onboarding.completed),
    studyProfile = StudyProfile(
        studyProfile.educationLevel,
        studyProfile.subjects,
        studyProfile.dailyAvailableMinutes.coerceAtLeast(0),
        studyProfile.goal,
    ),
    studySchedules = studySchedules.mapNotNull { dto ->
        val start = dto.start.localTimeOrNull() ?: return@mapNotNull null
        val end = dto.end.localTimeOrNull() ?: return@mapNotNull null
        StudySchedule(dto.id, start, end, dto.enabled, dto.reminderEnabled)
    },
    checkIn = CheckInSettings(
        mode = checkIn.mode.enumOrNull<CheckInMode>() ?: CheckInMode.FOLLOW_TOMATO,
        intervalMinutes = checkIn.intervalMinutes.coerceIn(5, 240),
        quietHoursStart = checkIn.quietHoursStart.localTimeOrNull() ?: LocalTime.of(23, 0),
        quietHoursEnd = checkIn.quietHoursEnd.localTimeOrNull() ?: LocalTime.of(7, 0),
        dailyBudget = checkIn.dailyBudget.coerceIn(0, 50),
    ),
    expression = ExpressionSettings(
        learningEnabled = expression.learningEnabled,
        autoAdoptEnabled = expression.autoAdoptEnabled,
        minimumConfidence = expression.minimumConfidence.coerceIn(0f, 1f),
        rulesPerTurn = expression.rulesPerTurn.coerceIn(0, 10),
        payloadChars = expression.payloadChars.coerceIn(0, 20_000),
        styleReviewEnabled = expression.styleReviewEnabled,
    ),
    appearance = AppearanceSettings(
        themeMode = runCatching { ThemeMode.valueOf(appearance.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
        themeId = AppearanceThemeIds.normalize(appearance.themeId),
        dynamicColor = appearance.dynamicColor,
    ),
    recentContextCount = recentContextCount.coerceIn(1, 100),
    lastSyncAt = lastSyncAt?.takeIf { it > 0L },
    lastSyncImportedCount = lastSyncImportedCount?.coerceAtLeast(0),
    lastSyncSkippedCount = lastSyncSkippedCount?.coerceAtLeast(0),
    lastSyncError = lastSyncError?.trim()?.takeIf { it.isNotEmpty() },
)

fun PersonaDto.toDomain(): Persona? {
    val createdAt = createdAt.instantOrNull() ?: return null
    return Persona(
        id = id,
        name = name,
        tagline = tagline,
        isPreset = isPreset,
        systemPrompt = systemPrompt,
        style = PersonaStyle(
            tone = style.tone,
            addressForUser = style.addressForUser,
            responseLength = style.responseLength.enumOrNull<ResponseLength>() ?: ResponseLength.ADAPTIVE,
            catchphrases = style.catchphrases,
            traits = style.traits,
        ),
        avatarUri = avatarUri,
        relationshipEnabled = relationshipEnabled,
        createdAt = createdAt,
        sortOrder = sortOrder,
    )
}

fun PersonaStateDto.toDomain(): PersonaState? {
    val milestone = milestone.enumOrNull<RelationshipMilestone>() ?: return null
    return PersonaState(
        personaId = personaId,
        relationship = RelationshipState(
            familiarity = familiarity,
            trust = trust,
            resonance = resonance,
            milestone = milestone,
            dailyFamiliarityGain = dailyFamiliarityGain,
            dailyTrustGain = dailyTrustGain,
            dailyResonanceGain = dailyResonanceGain,
        ),
        emotion = EmotionState(
            valence = emotion.valence,
            negativeMode = emotion.negativeMode?.enumOrNull<NegativeEmotionMode>(),
            joy = emotion.joy,
            warmth = emotion.warmth,
            sadness = emotion.sadness,
            anxiety = emotion.anxiety,
            irritation = emotion.irritation,
            updatedAt = emotion.updatedAt?.instantOrNull(),
        ),
        activeExpectation = activeExpectation?.let { dto ->
            val created = dto.createdAt.instantOrNull() ?: return@let null
            val expires = dto.expiresAt.instantOrNull() ?: return@let null
            ActiveExpectation(dto.text, created, expires)
        },
        lastActiveAt = lastActiveAt?.instantOrNull(),
    )
}

fun PlanDto.toDomain(): StudyPlan? {
    val date = date.localDateOrNull() ?: return null
    val createdAt = createdAt.instantOrNull() ?: return null
    return StudyPlan(
        id = id,
        date = date,
        text = text,
        createdAt = createdAt,
        updatedAt = updatedAt.instantOrNull() ?: createdAt,
        source = source.enumOrNull<PlanSource>() ?: PlanSource.MANUAL,
        historicalCompletionRate = historicalCompletionRate,
        status = status.enumOrNull<PlanStatus>() ?: PlanStatus.ACTIVE,
    )
}

fun TaskDto.toDomain(): TaskItem? {
    val createdAt = createdAt.instantOrNull() ?: return null
    return TaskItem(
        id = id,
        planId = planId,
        title = title,
        status = status.enumOrNull<TaskStatus>() ?: TaskStatus.TODO,
        order = order,
        estimatedMinutes = estimatedMinutes,
        note = note,
        source = source.enumOrNull<PlanSource>() ?: PlanSource.MANUAL,
        selectedForRound = selectedForRound,
        createdAt = createdAt,
        completedAt = completedAt?.instantOrNull(),
    )
}

fun ReviewDto.toDomain(): Review? {
    val createdAt = createdAt.instantOrNull() ?: return null
    val kind = kind.enumOrNull<ReviewKind>() ?: return null
    return Review(id, sessionId, kind, text, answers, createdAt)
}

fun MemoryDto.toDomain(): MemoryItem? {
    val createdAt = createdAt.instantOrNull() ?: return null
    return MemoryItem(
        id = id,
        content = content,
        keywords = keywords,
        level = level.enumOrNull<MemoryLevel>() ?: MemoryLevel.STABLE,
        importance = importance.coerceIn(0f, 1f),
        confidence = confidence.coerceIn(0f, 1f),
        status = status.enumOrNull<MemoryStatus>() ?: MemoryStatus.ACTIVE,
        createdAt = createdAt,
        updatedAt = updatedAt.instantOrNull() ?: createdAt,
        lastAccessedAt = lastAccessedAt?.instantOrNull(),
        sourceMessageIds = sourceMessageIds,
        evidenceHandles = evidenceHandles,
    )
}

fun DiaryDto.toDomain(): DiaryEntry? {
    val date = date.localDateOrNull() ?: return null
    val createdAt = createdAt.instantOrNull() ?: return null
    return DiaryEntry(
        id = id,
        personaId = personaId,
        date = date,
        text = text,
        edited = edited,
        source = source.enumOrNull<DiarySource>() ?: DiarySource.AI,
        createdAt = createdAt,
        updatedAt = updatedAt.instantOrNull() ?: createdAt,
    )
}

fun DreamDto.toDomain(): Dream? {
    val date = date.localDateOrNull() ?: return null
    val createdAt = createdAt.instantOrNull() ?: return null
    return Dream(id, personaId, date, text, createdAt)
}

fun EmotionDto.toDomain(): EmotionLog? {
    val at = at.instantOrNull() ?: return null
    return EmotionLog(
        id = id,
        at = at,
        valence = valence.coerceIn(-1f, 1f),
        labels = labels,
        note = note,
        source = source.enumOrNull<EmotionSource>() ?: EmotionSource.USER,
    )
}

fun ExpressionRuleDto.toDomain(runId: String): ExpressionRule? {
    val createdAt = createdAt.instantOrNull() ?: return null
    val dimension = dimension.enumOrNull<ExpressionDimension>() ?: return null
    return ExpressionRule(
        id = id,
        runId = runId,
        personaId = personaId,
        dimension = dimension,
        observation = observation,
        proposal = proposal,
        kind = kind.enumOrNull<ExpressionKind>() ?: ExpressionKind.STYLE,
        situation = situation,
        pattern = pattern,
        avoid = avoid,
        applicability = ExpressionApplicability(
            channels = applicability.channels,
            relationshipStages = applicability.relationshipStages.mapNotNull { it.enumOrNull<RelationshipMilestone>() },
            emotionGates = applicability.emotionGates,
            intents = applicability.intents,
            keywords = applicability.keywords,
        ),
        confidence = confidence.coerceIn(0f, 1f),
        evidenceHandles = evidenceHandles,
        state = state.enumOrNull<ExpressionRuleState>() ?: ExpressionRuleState.PENDING,
        ordinal = ordinal,
        createdAt = createdAt,
        updatedAt = updatedAt.instantOrNull() ?: createdAt,
        lastInjectedAt = lastInjectedAt?.instantOrNull(),
        injectionCount = injectionCount,
    )
}
