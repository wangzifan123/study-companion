package com.yanwenzi.peixue.ui.backup

import com.yanwenzi.peixue.domain.model.MemoryQuery
import com.yanwenzi.peixue.domain.repository.AppRepositories
import kotlinx.coroutines.flow.first
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.temporal.ChronoUnit

data class BackupImportResult(
    val importedCount: Int,
    val warnings: List<String>,
) {
    val summary: String
        get() = buildString {
            append("已导入 $importedCount 条记录")
            if (warnings.isNotEmpty()) append("，跳过 ${warnings.size} 条")
        }
}

/**
 * 备份导出 / 导入（F6）。只通过 Repository 接口读写，不直接碰数据库。
 *
 * 注意：这是前端自带的实现，后端任务 B11 落地后可整体替换为统一的导出格式；
 * 聊天记录与番茄ToDo 记录不在备份范围内（见 [BackupSnapshot] 说明）。
 */
class BackupManager(private val repositories: AppRepositories) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private companion object {
        val FAR_FUTURE: Instant = Instant.parse("3000-01-01T00:00:00Z")
    }

    suspend fun exportJson(now: Instant = Instant.now()): String {
        val settings = repositories.settings.getSettings()
        val personas = repositories.persona.observePersonas().first()
        val states = personas.map { repositories.persona.observePersonaState(it.id).first() }
        val plans = repositories.plan.observePlans(null).first()
        val tasks = plans.flatMap { repositories.task.observeTasks(it.id).first() }
        val reviews = repositories.review.observeReviews(null).first()
        val memories = repositories.memory
            .observeMemories(MemoryQuery(limit = 10_000, includeArchived = true))
            .first()
        val diaries = personas.flatMap { repositories.diary.observeDiaryEntries(it.id).first() }
        val dreams = personas.flatMap { repositories.diary.observeDreams(it.id).first() }
        val emotions = repositories.diary
            .observeEmotionLogs(Instant.EPOCH, now.plus(2, ChronoUnit.DAYS))
            .first()
        val rules = personas.flatMap { repositories.expression.observeRules(it.id, null).first() }

        val snapshot = BackupSnapshot(
            exportedAt = now.toString(),
            settings = settings.toDto(),
            personas = personas.map { it.toDto() },
            personaStates = states.map { it.toDto() },
            plans = plans.map { it.toDto() },
            tasks = tasks.map { it.toDto() },
            reviews = reviews.map { it.toDto() },
            memories = memories.map { it.toDto() },
            diaryEntries = diaries.map { it.toDto() },
            dreams = dreams.map { it.toDto() },
            emotionLogs = emotions.map { it.toDto() },
            expressionRules = rules.map { it.toDto() },
        )
        return json.encodeToString(BackupSnapshot.serializer(), snapshot)
    }

    /** 校验失败抛 [IllegalArgumentException]，由调用方转成用户可读的提示。 */
    suspend fun importJson(text: String): BackupImportResult {
        val snapshot = runCatching { json.decodeFromString<BackupSnapshot>(text) }
            .getOrElse { throw IllegalArgumentException("不是有效的备份文件：${it.message}") }
        require(snapshot.schema == BackupSnapshot.SCHEMA) {
            "不是本 App 的备份文件（schema=${snapshot.schema}）"
        }
        require(snapshot.version <= BackupSnapshot.VERSION) {
            "备份版本 ${snapshot.version} 高于当前 App 支持的 ${BackupSnapshot.VERSION}"
        }

        val warnings = mutableListOf<String>()
        var imported = 0
        val currentSettings = repositories.settings.getSettings()
        val currentPersonas = repositories.persona.observePersonas().first()

        snapshot.personas.forEach { dto ->
            val persona = dto.toDomain()
            if (persona == null) warnings += "人格 ${dto.id} 解析失败" else {
                repositories.persona.upsertPersona(persona)
                imported++
            }
        }
        snapshot.personaStates.forEach { dto ->
            val state = dto.toDomain()
            if (state == null) warnings += "关系状态 ${dto.personaId} 解析失败" else {
                repositories.persona.updatePersonaState(state)
                imported++
            }
        }
        snapshot.plans.forEach { dto ->
            val plan = dto.toDomain()
            if (plan == null) warnings += "计划 ${dto.id} 解析失败" else {
                repositories.plan.upsertPlan(plan)
                imported++
            }
        }
        snapshot.tasks.forEach { dto ->
            val task = dto.toDomain()
            if (task == null) warnings += "待办 ${dto.id} 解析失败" else {
                repositories.task.upsertTask(task)
                imported++
            }
        }
        snapshot.reviews.forEach { dto ->
            val review = dto.toDomain()
            if (review == null) warnings += "复盘 ${dto.id} 解析失败" else {
                repositories.review.upsertReview(review)
                imported++
            }
        }
        snapshot.memories.forEach { dto ->
            val memory = dto.toDomain()
            if (memory == null) warnings += "记忆 ${dto.id} 解析失败" else {
                repositories.memory.upsertMemory(memory)
                imported++
            }
        }
        snapshot.diaryEntries.forEach { dto ->
            val entry = dto.toDomain()
            if (entry == null) warnings += "日记 ${dto.id} 解析失败" else {
                repositories.diary.upsertDiaryEntry(entry)
                imported++
            }
        }
        // 梦境与情绪记录只有「新增」入口，重复导入会变成重复数据，这里按 id 去重。
        val personaIds = (currentPersonas.map { it.id } + snapshot.personas.map { it.id }).distinct()
        val existingDreamIds = personaIds
            .flatMap { personaId -> repositories.diary.observeDreams(personaId).first() }
            .mapTo(mutableSetOf()) { it.id }
        val existingEmotionIds = repositories.diary
            .observeEmotionLogs(Instant.EPOCH, FAR_FUTURE)
            .first()
            .mapTo(mutableSetOf()) { it.id }

        snapshot.dreams.forEach { dto ->
            val dream = dto.toDomain()
            when {
                dream == null -> warnings += "梦境 ${dto.id} 解析失败"
                dream.id in existingDreamIds -> warnings += "梦境 ${dto.id} 已存在，已跳过"
                else -> {
                    repositories.diary.addDream(dream)
                    existingDreamIds += dream.id
                    imported++
                }
            }
        }
        snapshot.emotionLogs.forEach { dto ->
            val log = dto.toDomain()
            when {
                log == null -> warnings += "情绪记录 ${dto.id} 解析失败"
                log.id in existingEmotionIds -> warnings += "情绪记录 ${dto.id} 已存在，已跳过"
                else -> {
                    repositories.diary.addEmotionLog(log)
                    existingEmotionIds += log.id
                    imported++
                }
            }
        }
        snapshot.expressionRules.groupBy { it.personaId }.forEach { (personaId, dtos) ->
            val existingRuleIds = repositories.expression.observeRules(personaId, null)
                .first()
                .mapTo(mutableSetOf()) { it.id }
            val fresh = dtos.filterNot { it.id in existingRuleIds }
            if (fresh.isEmpty()) {
                warnings += "表达规则（$personaId）均已存在，已跳过"
                return@forEach
            }
            val run = repositories.expression.createLearningRun(personaId, emptyList())
            val rules = fresh.mapNotNull { dto ->
                dto.toDomain(run.id) ?: run { warnings += "表达规则 ${dto.id} 解析失败"; null }
            }
            if (rules.isNotEmpty()) {
                repositories.expression.saveCandidates(run.id, rules)
                imported += rules.size
            }
        }

        // 设置最后写入；导入后保持「已完成首次启动」，避免把用户弹回引导页。
        val settings = snapshot.settings.toDomain()
            .copy(onboarding = currentSettings.onboarding.copy(currentStep = 3, completed = true))
        repositories.settings.updateSettings(settings)
        imported++

        return BackupImportResult(imported, warnings)
    }
}
