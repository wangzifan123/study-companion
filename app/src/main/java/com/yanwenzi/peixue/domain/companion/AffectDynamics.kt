package com.yanwenzi.peixue.domain.companion

import com.yanwenzi.peixue.domain.model.EmotionState
import com.yanwenzi.peixue.domain.model.NegativeEmotionMode
import java.time.Duration
import java.time.Instant
import kotlin.math.pow
import kotlin.math.roundToInt

/** Heuristic affect signal extracted from the user's turn. Pure and deterministic. */
data class AffectSignal(
    val valenceDelta: Double = 0.0,
    val joy: Float = 0f,
    val warmth: Float = 0f,
    val sadness: Float = 0f,
    val anxiety: Float = 0f,
    val irritation: Float = 0f,
    val apology: Boolean = false,
    val comfort: Boolean = false,
    val selfDisclosure: Boolean = false,
    val sharedFeeling: Boolean = false,
    val negativeMode: NegativeEmotionMode? = null,
    val labels: List<String> = emptyList(),
)

object AffectAnalyzer {
    private val apologyWords = listOf("对不起", "抱歉", "不好意思", "我错了", "原谅我", "是我不好")
    private val comfortWords = listOf("抱抱", "别难过", "安慰", "辛苦你", "别太累", "我在", "陪你", "没关系")
    private val positiveWords = listOf("开心", "高兴", "完成", "搞定", "谢谢", "喜欢", "不错", "太好了", "轻松", "有进步", "舒服", "期待")
    private val negativeWords = listOf("烦", "累", "不想", "崩溃", "难过", "焦虑", "讨厌", "生气", "学不动", "压力", "失败", "没意思", "哭", "难受", "痛苦", "睡不着")
    private val sadWords = listOf("难过", "哭", "失落", "委屈", "孤单", "伤心", "没意思")
    private val anxiousWords = listOf("焦虑", "压力", "紧张", "担心", "怕", "睡不着", "来不及")
    private val irritatedWords = listOf("烦", "生气", "讨厌", "崩溃", "受够了")
    private val hurtCues = listOf("讨厌你", "别理我", "你懂什么", "不想理你", "烦死你")
    private val avoidantCues = listOf("不想说", "算了", "没事", "别问", "走开", "不想聊", "随便")

    fun analyze(text: String): AffectSignal {
        val t = text.trim()
        if (t.isEmpty()) return AffectSignal()
        fun count(words: List<String>) = words.count { t.contains(it) }
        val apology = count(apologyWords) > 0
        val comfort = count(comfortWords) > 0
        val positive = count(positiveWords)
        val negative = count(negativeWords)
        val delta = (positive * 0.4 - negative * 0.45).coerceIn(-1.0, 1.0)
        val mode = when {
            hurtCues.any { t.contains(it) } || (t.contains("讨厌") && t.contains("你")) -> NegativeEmotionMode.HURT
            avoidantCues.any { t.contains(it) } && negative > 0 -> NegativeEmotionMode.AVOIDANT
            negative > 0 -> NegativeEmotionMode.AVOIDANT
            else -> null
        }
        val labels = buildList {
            if (apology) add("道歉")
            if (comfort) add("安慰")
            if (positive > 0) add("积极")
            if (negative > 0) add("低落")
            if (count(sadWords) > 0) add("难过")
            if (count(anxiousWords) > 0) add("焦虑")
            if (count(irritatedWords) > 0) add("烦躁")
        }
        return AffectSignal(
            valenceDelta = delta,
            joy = (positive * 0.25f).coerceAtMost(0.8f),
            warmth = ((if (comfort) 0.2f else 0f) + positive * 0.08f).coerceAtMost(0.8f),
            sadness = (count(sadWords) * 0.3f).coerceAtMost(0.8f),
            anxiety = (count(anxiousWords) * 0.3f).coerceAtMost(0.8f),
            irritation = (count(irritatedWords) * 0.3f).coerceAtMost(0.8f),
            apology = apology,
            comfort = comfort,
            selfDisclosure = t.length >= 12 || negative > 0 || apology,
            sharedFeeling = positive > 0 && (t.contains("我们") || t.contains("一起")),
            negativeMode = mode,
            labels = labels,
        )
    }
}

/**
 * 情绪动力学（A）：valence 正向 6 档（1..6）、负向 2 档（-2..-1，含 avoidant/hurt）。
 * 半衰期：正向 90 分钟 / 负向 120 分钟；每轮最多 ±1 档；道歉修复 0.35、安慰 0.25；5 轴微情绪。
 */
object AffectDynamics {
    const val MAX_POSITIVE_LEVEL = 6
    const val MIN_NEGATIVE_LEVEL = -2
    const val HALF_LIFE_POSITIVE_MINUTES = 90.0
    const val HALF_LIFE_NEGATIVE_MINUTES = 120.0
    const val MAX_TURN_STEP = 1.0
    const val APOLOGY_REPAIR = 0.35
    const val COMFORT_REPAIR = 0.25

    fun decayedValence(state: EmotionState, now: Instant): Double {
        val updatedAt = state.updatedAt ?: return state.valence.toDouble()
        val elapsed = Duration.between(updatedAt, now).toMinutes().coerceAtLeast(0).toDouble()
        if (elapsed <= 0.0) return state.valence.toDouble()
        val halfLife = if (state.valence >= 0) HALF_LIFE_POSITIVE_MINUTES else HALF_LIFE_NEGATIVE_MINUTES
        return state.valence * 0.5.pow(elapsed / halfLife)
    }

    fun decayedMicro(value: Float, now: Instant, updatedAt: Instant?, halfLifeMinutes: Double): Float {
        if (updatedAt == null || value <= 0f) return value
        val elapsed = Duration.between(updatedAt, now).toMinutes().coerceAtLeast(0).toDouble()
        if (elapsed <= 0.0) return value
        return (value * 0.5.pow(elapsed / halfLifeMinutes).toFloat()).coerceIn(0f, 1f)
    }

    fun applyTurn(state: EmotionState, signal: AffectSignal, now: Instant): EmotionState {
        val decayed = decayedValence(state, now)
        val step = signal.valenceDelta.coerceIn(-MAX_TURN_STEP, MAX_TURN_STEP)
        val repair = (if (signal.apology) APOLOGY_REPAIR else 0.0) + (if (signal.comfort) COMFORT_REPAIR else 0.0)
        val nextValence = (decayed + step + repair)
            .coerceIn(MIN_NEGATIVE_LEVEL.toDouble(), MAX_POSITIVE_LEVEL.toDouble())
            .roundToInt()
        val nextMode = if (nextValence < 0) {
            signal.negativeMode ?: state.negativeMode ?: NegativeEmotionMode.AVOIDANT
        } else if (nextValence == 0 && state.negativeMode != null && signal.negativeMode != null) {
            signal.negativeMode
        } else {
            null
        }
        fun micro(current: Float, delta: Float, halfLife: Double): Float {
            val decayedValue = decayedMicro(current, now, state.updatedAt, halfLife)
            return (decayedValue + delta).coerceIn(0f, 1f)
        }
        return state.copy(
            valence = nextValence,
            negativeMode = nextMode,
            joy = micro(state.joy, signal.joy, HALF_LIFE_POSITIVE_MINUTES),
            warmth = micro(state.warmth, signal.warmth, HALF_LIFE_POSITIVE_MINUTES),
            sadness = micro(state.sadness, signal.sadness, HALF_LIFE_NEGATIVE_MINUTES),
            anxiety = micro(state.anxiety, signal.anxiety, HALF_LIFE_NEGATIVE_MINUTES),
            irritation = micro(state.irritation, signal.irritation, HALF_LIFE_NEGATIVE_MINUTES),
            updatedAt = now,
        )
    }

    /** Human-readable emotion hint injected into the dynamic part of the prompt. */
    fun describe(state: EmotionState): String {
        val level = when {
            state.valence >= 4 -> "很开心"
            state.valence >= 2 -> "心情不错"
            state.valence == 1 -> "略微放松"
            state.valence == 0 -> "平静"
            state.valence == -1 -> if (state.negativeMode == NegativeEmotionMode.HURT) "有点受伤" else "有些回避/低落"
            else -> if (state.negativeMode == NegativeEmotionMode.HURT) "明显受伤" else "明显低落、想躲开"
        }
        return "当前情绪：$level（valence=${state.valence}）"
    }
}
