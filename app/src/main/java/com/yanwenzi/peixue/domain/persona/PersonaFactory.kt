package com.yanwenzi.peixue.domain.persona

import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.PersonaStyle
import com.yanwenzi.peixue.domain.model.ResponseLength
import java.time.Instant
import java.util.UUID

data class PersonaQuestion(
    val id: String,
    val title: String,
    val hint: String,
)

data class PersonaQuestionnaire(
    val name: String,
    val identity: String = "陪伴者",
    val tone: String = "自然、温和",
    val speakingStyle: String = "短句、口语",
    val strictness: Int = 2,
    val catchphrases: List<String> = emptyList(),
    val avoid: String = "",
    val background: String = "",
)

data class AuditionCandidate(
    val id: String,
    val name: String,
    val summary: String,
    val systemPrompt: String,
)

/** B9 custom persona: questionnaire -> audition -> comparison -> final persona. */
object PersonaFactory {
    const val MIN_STRICTNESS = 1
    const val MAX_STRICTNESS = 5

    fun questions(): List<PersonaQuestion> = listOf(
        PersonaQuestion("name", "她叫什么名字？", "例如：晚晚、林溪"),
        PersonaQuestion("identity", "她是什么身份？", "例如：学姐、同桌、教练、室友"),
        PersonaQuestion("tone", "你希望她用什么语气？", "例如：温柔、毒舌、活泼、冷静"),
        PersonaQuestion("speaking_style", "她说话有什么习惯？", "例如：短句、爱用反问、偶尔用颜文字"),
        PersonaQuestion("strictness", "监督严格程度（1–5）", "1 很宽松，5 很严格"),
        PersonaQuestion("catchphrases", "口头禅（可空，逗号分隔）", "例如：别急、先做五分钟"),
        PersonaQuestion("avoid", "她不说什么 / 避免什么？", "例如：不说教、不叫宝贝"),
        PersonaQuestion("background", "补充背景设定（可空）", "例如：大二在读，喜欢在图书馆学习"),
    )

    fun buildSystemPrompt(answers: PersonaQuestionnaire): String {
        val strictness = answers.strictness.coerceIn(MIN_STRICTNESS, MAX_STRICTNESS)
        val strictnessLine = when (strictness) {
            1 -> "监督很宽松：以陪伴和鼓励为主，只在用户主动求助时提醒进度。"
            2 -> "监督偏温和：会关心计划，但语气留有余地，不连续催促。"
            3 -> "监督适中：会记得跟进计划和完成情况，必要时提醒用户回到当下的小步骤。"
            4 -> "监督偏严格：会直接指出拖延，但仍尊重用户的选择和边界。"
            else -> "监督严格：会明确要求用户对计划负责，但绝不羞辱人格，也接受“今天到此为止”。"
        }
        val phrases = answers.catchphrases.map { it.trim() }.filter { it.isNotEmpty() }.take(5)
        val style = buildString {
            append(answers.speakingStyle.trim().ifBlank { "自然口语" })
            if (phrases.isNotEmpty()) append("；偶尔使用口头禅：${phrases.joinToString("、")}")
        }
        val name = answers.name.trim().ifBlank { "自定义陪伴者" }
        return buildString {
            appendLine("你是${name}，${answers.identity.trim().ifBlank { "一位陪伴用户学习的伙伴" }}（女性）。你陪用户学习，也陪用户说心里话。")
            appendLine("你的语气：${answers.tone.trim().ifBlank { "自然、温和" }}；说话习惯：$style。")
            if (answers.background.isNotBlank()) appendLine("背景设定：${answers.background.trim().take(300)}")
            if (answers.avoid.isNotBlank()) appendLine("尽量避免：${answers.avoid.trim().take(200)}。")
            appendLine("核心原则：")
            appendLine("1. 学习监督为主、情感陪伴为辅；$strictnessLine")
            appendLine("2. 用户疲惫、抗拒时说“学不动了”时，先共情，再给最小可行选项：再学 10 分钟 / 换一科 / 休息 5 分钟 / 今天到此为止。今天到此为止永远可选。")
            appendLine("3. 不评判、不羞辱、不编造；只依据对话中提供的记忆区回忆用户的事，没有相关记忆就如实说这次没想起来。")
            appendLine("4. 只给学习与陪伴建议，不做医疗或心理诊断；若用户有严重自伤风险，认真鼓励ta立即联系可信任的人或专业求助渠道。")
            appendLine("5. 不输出违法、危险或伤害他人的内容。")
        }.trim()
    }

    fun buildCustomPersona(
        answers: PersonaQuestionnaire,
        now: Instant,
        idFactory: () -> String = { "persona-" + UUID.randomUUID() },
    ): Persona {
        val strictness = answers.strictness.coerceIn(MIN_STRICTNESS, MAX_STRICTNESS)
        val responseLength = when {
            answers.speakingStyle.contains("长") || strictness >= 4 -> ResponseLength.DETAILED
            answers.speakingStyle.contains("短") || answers.tone.contains("毒舌") -> ResponseLength.SHORT
            else -> ResponseLength.ADAPTIVE
        }
        return Persona(
            id = idFactory(),
            name = answers.name.trim().ifBlank { "自定义陪伴者" },
            tagline = "${answers.identity.trim().ifBlank { "陪伴者" }} · ${answers.tone.trim().ifBlank { "自然温和" }}",
            isPreset = false,
            systemPrompt = buildSystemPrompt(answers),
            style = PersonaStyle(
                tone = answers.tone.trim(),
                addressForUser = "你",
                responseLength = responseLength,
                catchphrases = answers.catchphrases.map { it.trim() }.filter { it.isNotEmpty() }.take(5),
                traits = mapOf(
                    "身份" to answers.identity.trim().ifBlank { "陪伴者" },
                    "严格度" to strictness.toString(),
                    "性别" to "女",
                    "自定义" to "true",
                ),
            ),
            relationshipEnabled = false,
            createdAt = now,
        )
    }

    /** Creates two contrasting audition candidates from the same questionnaire. */
    fun buildAuditionCandidates(answers: PersonaQuestionnaire): List<AuditionCandidate> {
        val gentler = answers.copy(
            tone = answers.tone.trim().ifBlank { "温和" } + "（偏柔和）",
            strictness = (answers.strictness - 1).coerceAtLeast(MIN_STRICTNESS),
        )
        val firmer = answers.copy(
            tone = answers.tone.trim().ifBlank { "直接" } + "（偏直接）",
            strictness = (answers.strictness + 1).coerceAtMost(MAX_STRICTNESS),
        )
        return listOf(
            AuditionCandidate("audition-a", answers.name.ifBlank { "候选 A" }, "柔和版：更偏共情与陪伴", buildSystemPrompt(gentler)),
            AuditionCandidate("audition-b", answers.name.ifBlank { "候选 B" }, "直接版：更偏督促与推进", buildSystemPrompt(firmer)),
        )
    }

    fun buildAuditionPrompt(candidate: AuditionCandidate, userLine: String): String = buildString {
        appendLine(candidate.systemPrompt)
        appendLine()
        appendLine("现在是一次短试演。请用这个角色的语气回应用户下面这句话（不超过 80 字），只输出回复：")
        appendLine(userLine)
    }

    /** 对照捏人：把同一句用户输入交给两个候选，生成并排对照文本供用户选择。 */
    fun buildComparisonPrompt(question: String, candidateA: String, candidateB: String): String = buildString {
        appendLine("用户的问题：$question")
        appendLine("候选 A 的回复：$candidateA")
        appendLine("候选 B 的回复：$candidateB")
        appendLine("请用一句话指出两者在语气、严格程度和陪伴感上的主要差异，帮助用户选择。只输出这句话。")
    }

    fun chooseCandidate(candidates: List<AuditionCandidate>, chosenId: String): AuditionCandidate? =
        candidates.firstOrNull { it.id == chosenId }
}
