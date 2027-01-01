package com.yanwenzi.peixue.domain.companion

import com.yanwenzi.peixue.domain.model.EmotionState
import com.yanwenzi.peixue.domain.model.PersonaState
import com.yanwenzi.peixue.domain.model.RelationshipMilestone
import com.yanwenzi.peixue.domain.model.RelationshipState
import java.time.Instant

data class RelationshipApplyResult(
    val state: PersonaState,
    val dailyResetEpochDay: Long,
)

/**
 * 三轴关系（familiarity / trust / resonance）：每日封顶 8 / 3.5 / 2；
 * 9 阶段里程碑只用于语气提示，不锁任何功能。
 */
object RelationshipEngine {
    const val DAILY_FAMILIARITY_CAP = 8.0
    const val DAILY_TRUST_CAP = 3.5
    const val DAILY_RESONANCE_CAP = 2.0

    private val thresholds = listOf(0.0, 10.0, 30.0, 120.0, 240.0, 400.0, 600.0, 850.0, 1120.0)

    fun milestoneFor(familiarity: Double): RelationshipMilestone {
        var result = RelationshipMilestone.NEW_ACQUAINTANCE
        for (i in thresholds.indices) {
            if (familiarity >= thresholds[i]) {
                result = RelationshipMilestone.entries[i]
            }
        }
        return result
    }

    fun milestoneHint(milestone: RelationshipMilestone): String = when (milestone) {
        RelationshipMilestone.NEW_ACQUAINTANCE -> "刚刚认识：礼貌、友善，不过度熟稔。"
        RelationshipMilestone.WARMING_UP -> "慢慢熟悉：可以主动关心一点日常。"
        RelationshipMilestone.FAMILIAR -> "已经熟悉：语气自然放松，可以开点小玩笑。"
        RelationshipMilestone.TRUSTED -> "彼此信任：可以更直接地聊感受与困难。"
        RelationshipMilestone.CLOSE -> "关系亲近：像老朋友一样默契，但仍尊重边界。"
        RelationshipMilestone.RESONANT -> "很有共鸣：能接住对方没说出口的情绪。"
        RelationshipMilestone.COMPANION -> "长期陪伴：稳定、可靠，记得共同的经历。"
        RelationshipMilestone.LONG_TERM -> "走过很久：珍惜这份长期的关系。"
        RelationshipMilestone.IRREPLACEABLE -> "重要的陪伴：自然的亲近与珍视，不油腻、不越界。"
    }

    /**
     * Applies one conversational turn. When [relationshipEnabled] is false (the default per
     * persona) the relationship axes do not grow at all; only affect dynamics still apply.
     */
    fun applyTurn(
        state: PersonaState,
        signal: AffectSignal,
        relationshipEnabled: Boolean,
        now: Instant,
        todayEpochDay: Long,
        dailyResetEpochDay: Long,
    ): RelationshipApplyResult {
        val emotion = AffectDynamics.applyTurn(state.emotion, signal, now)
        if (!relationshipEnabled) {
            return RelationshipApplyResult(
                state = state.copy(emotion = emotion, lastActiveAt = now),
                dailyResetEpochDay = if (dailyResetEpochDay == todayEpochDay) dailyResetEpochDay else todayEpochDay,
            )
        }
        val resetDay = if (dailyResetEpochDay == todayEpochDay) dailyResetEpochDay else todayEpochDay
        val current = if (dailyResetEpochDay == todayEpochDay) {
            state.relationship
        } else {
            state.relationship.copy(
                dailyFamiliarityGain = 0.0,
                dailyTrustGain = 0.0,
                dailyResonanceGain = 0.0,
            )
        }
        val negativePenalty = if (signal.valenceDelta < -0.3) 0.5 else 1.0
        val familiarityGain = minOf(
            (0.6 * negativePenalty).coerceAtLeast(0.2),
            (DAILY_FAMILIARITY_CAP - current.dailyFamiliarityGain).coerceAtLeast(0.0),
        )
        val trustGain = minOf(
            (if (signal.selfDisclosure) 0.5 else 0.15) * negativePenalty,
            (DAILY_TRUST_CAP - current.dailyTrustGain).coerceAtLeast(0.0),
        )
        val resonanceGain = minOf(
            if (signal.sharedFeeling) 0.4 else 0.1,
            (DAILY_RESONANCE_CAP - current.dailyResonanceGain).coerceAtLeast(0.0),
        )
        val updatedRelationship = current.copy(
            familiarity = current.familiarity + familiarityGain,
            trust = current.trust + trustGain,
            resonance = current.resonance + resonanceGain,
            dailyFamiliarityGain = current.dailyFamiliarityGain + familiarityGain,
            dailyTrustGain = current.dailyTrustGain + trustGain,
            dailyResonanceGain = current.dailyResonanceGain + resonanceGain,
            milestone = milestoneFor(current.familiarity + familiarityGain),
        )
        return RelationshipApplyResult(
            state = state.copy(relationship = updatedRelationship, emotion = emotion, lastActiveAt = now),
            dailyResetEpochDay = resetDay,
        )
    }

    /** Relationship block for the dynamic prompt section. */
    fun describe(state: RelationshipState, enabled: Boolean): String {
        if (!enabled) return "感情发展：未开启（保持自然有边界的朋友式陪伴）。"
        return "关系阶段：${state.milestone.name}（熟悉 ${"%.1f".format(state.familiarity)} / 信任 ${"%.1f".format(state.trust)} / 共鸣 ${"%.1f".format(state.resonance)}）。${milestoneHint(state.milestone)}"
    }

    fun defaultState(personaId: String): PersonaState = PersonaState(personaId = personaId, emotion = EmotionState())
}
