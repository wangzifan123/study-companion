package com.yanwenzi.peixue.ai

import com.yanwenzi.peixue.domain.model.Attachment
import com.yanwenzi.peixue.domain.model.DeliveryStatus
import com.yanwenzi.peixue.domain.model.ExpressionDimension
import com.yanwenzi.peixue.domain.model.ExpressionKind
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.Persona
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PromptAssemblerTest {
    private val now: Instant = Instant.parse("2026-07-01T10:00:00Z")

    private fun persona(prompt: String = "STATIC-PERSONA-PROMPT 你是小满。") = Persona(
        id = "persona-friend",
        name = "小满",
        isPreset = true,
        systemPrompt = prompt,
        createdAt = now,
    )

    private fun memory(id: String, content: String) = MemoryItem(
        id = id,
        content = content,
        keywords = listOf("关键词"),
        importance = 0.8f,
        confidence = 0.9f,
        createdAt = now,
        updatedAt = now,
    )

    private fun rule(id: String, pattern: String = "收到") = ExpressionRule(
        id = id,
        runId = "run-1",
        personaId = "persona-friend",
        dimension = ExpressionDimension.DICTION,
        observation = "喜欢短句",
        proposal = "用短句回应",
        kind = ExpressionKind.STYLE,
        situation = "聊天",
        pattern = pattern,
        confidence = 0.8f,
        state = ExpressionRuleState.ADOPTED,
        createdAt = now,
        updatedAt = now,
    )

    private fun message(id: String, role: MessageRole, content: String, secondsAgo: Long, status: DeliveryStatus = DeliveryStatus.SENT) = Message(
        id = id,
        personaId = "persona-friend",
        role = role,
        content = content,
        createdAt = now.minusSeconds(secondsAgo),
        deliveryStatus = status,
    )

    @Test
    fun systemPromptIsVerbatimPrefixAndSectionsFollowOrder() {
        val assembler = PromptAssembler()
        val input = PromptInput(
            persona = persona(),
            memories = listOf(memory("m1", "用户每天背30个英语单词")),
            expressionRules = listOf(rule("r1", "绝绝子")),
            state = PromptState(dateLine = "2026-07-01", emotionLine = "情绪：心情不错"),
            recentMessages = listOf(
                message("u0", MessageRole.USER, "昨天的问题", 120),
                message("a0", MessageRole.ASSISTANT, "昨天的回答", 110),
                message("a1", MessageRole.ASSISTANT, "失败的回答不应出现", 100, DeliveryStatus.FAILED),
            ),
            currentUserText = "今天学什么？",
        )
        val assembled = assembler.assemble(input)
        val system = assembled.systemPrompt
        assertTrue(system.startsWith(input.persona.systemPrompt))
        val memoryPos = system.indexOf("【记忆区】")
        val rulePos = system.indexOf("【表达规则区】")
        val statePos = system.indexOf("【当轮状态】")
        assertTrue(memoryPos > 0 && rulePos > memoryPos && statePos > rulePos)
        assertTrue(system.contains("用户每天背30个英语单词"))
        assertTrue(system.contains("绝绝子"))
        assertTrue(system.contains("2026-07-01"))

        assertEquals(listOf("m1"), assembled.injectedMemoryIds)
        assertEquals(listOf("r1"), assembled.injectedExpressionRuleIds)

        val roles = assembled.messages.map { it.role }
        assertEquals(listOf("system", "user", "assistant", "user"), roles)
        assertEquals("今天学什么？", assembled.messages.last().textOnly())
        assertFalse(assembled.messages.any { it.textOnly().contains("失败的回答") })
        assertEquals(assembled.totalChars, assembled.messages.sumOf { msg -> msg.content.sumOf { (it as? AiContentPart.Text)?.text?.length ?: 0 } })
    }

    @Test
    fun memorySectionSaysNotFoundWhenNothingRecalled() {
        val assembled = PromptAssembler().assemble(
            PromptInput(persona = persona(), currentUserText = "还记得我喜欢什么吗"),
        )
        assertTrue(assembled.systemPrompt.contains("不要编造"))
        assertTrue(assembled.systemPrompt.contains("没有召回到相关记忆"))
        assertTrue(assembled.injectedMemoryIds.isEmpty())
        assertTrue(assembled.injectedExpressionRuleIds.isEmpty())
    }

    @Test
    fun totalBudgetShrinksRecentMessagesBeforePersonaPrefix() {
        val budget = PromptBudget(
            maxTotalChars = 420,
            maxMemoryChars = 300,
            maxExpressionChars = 300,
            maxStateChars = 200,
            maxRecentChars = 2000,
            maxRecentMessages = 20,
        )
        val assembler = PromptAssembler(budget)
        val recent = (0 until 15).map { index ->
            message("u$index", if (index % 2 == 0) MessageRole.USER else MessageRole.ASSISTANT, "很长的历史消息".repeat(10) + index, (15 - index) * 60L)
        }
        val assembled = assembler.assemble(
            PromptInput(
                persona = persona(prompt = "P"),
                memories = listOf(memory("m1", "记忆内容".repeat(5))),
                expressionRules = listOf(rule("r1", "说法".repeat(5))),
                state = PromptState(dateLine = "2026-07-01", studyLine = "今天已学30分钟", emotionLine = "情绪平稳", relationshipLine = "朋友"),
                recentMessages = recent,
                currentUserText = "现在继续学吗？",
            ),
        )
        assertTrue("total=${assembled.totalChars}", assembled.totalChars <= budget.maxTotalChars)
        assertTrue(assembled.systemPrompt.startsWith("P"))
        assertEquals("user", assembled.messages.last().role)
        assertTrue(assembled.messages.last().textOnly().contains("现在继续学吗"))
    }

    @Test
    fun attachmentsAppearAfterCurrentTextInUserMessage() {
        val assembled = PromptAssembler().assemble(
            PromptInput(
                persona = persona(),
                currentUserText = "看看这张图",
                currentAttachments = listOf(
                    AiContentPart.ImageUrl("data:image/png;base64,aGk="),
                    AiContentPart.Text("【文件：note.md】\n内容"),
                ),
            ),
        )
        val last = assembled.messages.last()
        assertEquals("user", last.role)
        assertEquals(3, last.content.size)
        assertTrue(last.content[0] is AiContentPart.Text)
        assertTrue(last.content[1] is AiContentPart.ImageUrl)
        assertTrue((last.content[2] as AiContentPart.Text).text.contains("note.md"))
    }
}

class MultimodalInputTest {
    private class FakeLoader(
        private val bytes: Map<String, ByteArray> = emptyMap(),
        private val texts: Map<String, String> = emptyMap(),
    ) : AttachmentLoader {
        override suspend fun readBytes(uri: String, maxBytes: Long): ByteArray? = bytes[uri]
        override suspend fun readText(uri: String, maxChars: Int): String? = texts[uri]
    }

    @Test
    fun imageBecomesBase64DataUrlContentPart() = runTest {
        val loader = FakeLoader(bytes = mapOf("content://img" to byteArrayOf(1, 2, 3)))
        val parts = MultimodalInput.buildUserParts(
            text = "帮我看看",
            attachments = listOf(Attachment.Image(id = "i1", displayName = "pic.png", contentUri = "content://img")),
            loader = loader,
        )
        assertEquals(2, parts.size)
        assertEquals("帮我看看", (parts[0] as AiContentPart.Text).text)
        val image = parts[1] as AiContentPart.ImageUrl
        assertTrue(image.url.startsWith("data:image/png;base64,"))
        assertEquals("data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3)), image.url)
        assertEquals("data:image/png;base64,AQID", MultimodalInput.dataUrl("image/png", byteArrayOf(1, 2, 3)))
    }

    @Test
    fun textFileIsReadIntoPromptAndTruncatedWhenTooLong() = runTest {
        val loader = FakeLoader(texts = mapOf("content://note" to "第一章 笔记内容"))
        val parts = MultimodalInput.buildContentParts(
            listOf(Attachment.TextFile(id = "t1", displayName = "notes.md", mimeType = "text/markdown", contentUri = "content://note", text = "")),
            loader,
        )
        assertEquals(1, parts.size)
        val text = (parts[0] as AiContentPart.Text).text
        assertTrue(text.contains("【文件：notes.md】"))
        assertTrue(text.contains("第一章 笔记内容"))

        val longFile = Attachment.TextFile(
            id = "t2",
            displayName = "big.txt",
            mimeType = "text/plain",
            contentUri = "content://big",
            text = "字".repeat(MultimodalInput.MAX_TEXT_CHARS + 100),
        )
        val clipped = (MultimodalInput.buildContentParts(listOf(longFile), loader)[0] as AiContentPart.Text).text
        assertTrue(clipped.contains("已截断"))
    }

    @Test
    fun unsupportedFilesAndMissingImagesProduceClearErrors() = runTest {
        val loader = FakeLoader()
        val pdfError = runCatching {
            MultimodalInput.buildContentParts(
                listOf(Attachment.TextFile(id = "f1", displayName = "paper.pdf", mimeType = "application/pdf", contentUri = "content://pdf", text = "x")),
                loader,
            )
        }.exceptionOrNull()
        assertTrue(pdfError is AiException)
        assertEquals(AiErrorKind.BAD_REQUEST, (pdfError as AiException).kind)
        assertTrue(pdfError.message!!.contains("只支持 txt / md"))

        val missingImage = runCatching {
            MultimodalInput.buildContentParts(
                listOf(Attachment.Image(id = "i2", displayName = "photo.jpg", contentUri = "content://missing")),
                loader,
            )
        }.exceptionOrNull()
        assertTrue(missingImage is AiException)
        assertTrue(missingImage!!.message!!.contains("无法读取图片"))

        assertEquals("image/jpeg", MultimodalInput.resolveImageMime("photo.JPG", null))
        assertTrue(MultimodalInput.isSupportedTextFile("readme.MD", null))
        assertFalse(MultimodalInput.isSupportedTextFile("archive.zip", "application/zip"))
    }
}
