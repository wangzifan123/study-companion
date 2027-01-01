package com.yanwenzi.peixue.data.tomatodo

/** Parsed signal from a TomatoToDo notification. Pure so it can be unit tested. */
data class TomatoNotificationSignal(
    val kind: TomatoSignalKind,
    val remainingSeconds: Int? = null,
    val completedMinutes: Int? = null,
    val rawText: String = "",
)

enum class TomatoSignalKind { RUNNING, PAUSED, FINISHED }

object TomatoNotificationParser {
    const val PACKAGE = TomatoToDoReader.PACKAGE

    private val clockRegex = Regex("""(\d{1,3})\s*[:：]\s*(\d{2})""")
    private val minuteRegex = Regex("""(\d{1,3})\s*分钟""")
    private val finishedKeywords = listOf("完成", "结束", "时间到", "休息一下", "已专注", "达成")
    private val pausedKeywords = listOf("暂停", "已暂停")
    private val runningKeywords = listOf("专注中", "进行中", "正在", "剩余", "倒计时", "开始")

    /**
     * Classifies a notification by its rendered text. Returns null when the notification does not
     * look like a TomatoToDo timer notification at all.
     */
    fun parse(
        title: String,
        text: String,
        subText: String = "",
        progressMax: Int = 0,
        progress: Int = 0,
    ): TomatoNotificationSignal? {
        val combined = listOf(title, text, subText).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (combined.isEmpty() && progressMax <= 0) return null
        val remaining = extractRemainingSeconds(combined) ?: progressToRemaining(progressMax, progress)
        val minutes = extractMinutes(combined)
        return when {
            finishedKeywords.any { combined.contains(it) } ->
                TomatoNotificationSignal(TomatoSignalKind.FINISHED, remainingSeconds = 0, completedMinutes = minutes, rawText = combined)
            pausedKeywords.any { combined.contains(it) } ->
                TomatoNotificationSignal(TomatoSignalKind.PAUSED, remainingSeconds = remaining, rawText = combined)
            runningKeywords.any { combined.contains(it) } || remaining != null || progressMax > 0 ->
                TomatoNotificationSignal(TomatoSignalKind.RUNNING, remainingSeconds = remaining, rawText = combined)
            else -> null
        }
    }

    fun extractRemainingSeconds(text: String): Int? {
        val match = clockRegex.find(text) ?: return null
        val minutes = match.groupValues[1].toIntOrNull() ?: return null
        val seconds = match.groupValues[2].toIntOrNull() ?: return null
        return (minutes * 60 + seconds).coerceAtLeast(0)
    }

    fun extractMinutes(text: String): Int? = minuteRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()

    private fun progressToRemaining(max: Int, progress: Int): Int? {
        if (max <= 0) return null
        val remaining = (max - progress).coerceIn(0, max)
        return remaining
    }
}
