package com.yanwenzi.peixue.domain.companion

import com.yanwenzi.peixue.domain.model.Persona

/** Prompt builders for automatic diary and dream generation (B8). */
object DiaryEngine {
    fun buildDiaryPrompt(
        persona: Persona,
        date: String,
        conversationDigest: String,
        studySummary: String,
        emotionSummary: String,
    ): String = buildString {
        appendLine("现在是当天结束的时候。请以「${persona.name}」的第一人称视角，写一篇简短的日记，记录今天陪伴用户学习时的观察与心情。")
        appendLine("要求：120–220 字；真诚、具体，不评判、不说教；不要编造对话里没有发生的事；不要使用 Markdown 标题或列表；只输出日记正文。")
        appendLine("今天的日期：$date")
        appendLine("学习记录：$studySummary")
        appendLine("情绪记录：$emotionSummary")
        appendLine("当天对话摘要：")
        appendLine(conversationDigest.take(3000).ifBlank { "（今天没有聊天记录）" })
    }

    fun buildDreamPrompt(persona: Persona, date: String): String = buildString {
        appendLine("请以「${persona.name}」的第一人称写一个 60–120 字的小梦或短内心独白。")
        appendLine("它只是放在日记页里的一小块安静想象，不主动推送给用户。不要提到“作为 AI”；不要标题；只输出正文。")
        appendLine("日期：$date")
    }

    fun cleanGeneratedText(raw: String, maxChars: Int = 1200): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.lines().drop(1).joinToString("\n").substringBeforeLast("```").trim()
        }
        return text.trim('"', '“', '”', ' ', '\n').take(maxChars)
    }

    fun historyDigest(entries: List<Pair<String, String>>): String = entries.joinToString("\n") { (role, text) ->
        val who = if (role.equals("user", ignoreCase = true)) "用户" else "我"
        "$who：${text.take(200)}"
    }
}
