package com.yanwenzi.peixue.ai

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiLayerTest {
    @Test
    fun jsonOutputExtractsFencedAndNoisyPayloads() {
        val fenced = """
            好的，下面是结果：
            ```json
            {"summary":"加油","tasks":[{"title":"背单词","estimatedMinutes":20}],}
            ```
            希望有帮助
        """.trimIndent()
        val obj = JsonOutput.parseObject(fenced)
        assertNotNull(obj)
        assertEquals("加油", obj!!.string("summary"))
        assertEquals(20, (obj["tasks"] as kotlinx.serialization.json.JsonArray)[0].let { (it as kotlinx.serialization.json.JsonObject).intOrNull("estimatedMinutes") })
        assertNull(JsonOutput.parseObject("完全不是 JSON"))
    }

    @Test
    fun sseParserHandlesDeltaDoneAndErrors() {
        val delta = SseParser.parseLine("""data: {"choices":[{"delta":{"content":"你好"}}]}""")
        assertEquals(SseParser.Event.Delta("你好"), delta)
        assertEquals(SseParser.Event.Done, SseParser.parseLine("data: [DONE]"))
        assertNull(SseParser.parseLine(": keep-alive"))
        assertNull(SseParser.parseLine("event: message"))
        val err = SseParser.parseLine("""data: {"error":{"message":"bad key"}}""")
        assertEquals(SseParser.Event.Error("bad key"), err)
    }

    @Test
    fun responseParserReadsNonStreamingCompletionAndError() {
        val body = """{"model":"gpt-x","choices":[{"message":{"content":"完成啦"},"finish_reason":"stop"}]}"""
        val result = OpenAiResponseParser.parseCompletion(body)
        assertEquals("完成啦", result.content)
        assertEquals("stop", result.finishReason)

        val errorBody = """{"error":{"message":"invalid api key","type":"invalid_request_error"}}"""
        val error = runCatching { OpenAiResponseParser.parseCompletion(errorBody) }.exceptionOrNull()
        assertTrue(error is AiException)
        assertFalse((error as AiException).isRetryable())
    }

    @Test
    fun urlsNormalizeBareDomainsAndEndpoints() {
        assertEquals("https://api.example.com/v1/chat/completions", OpenAiUrls.chatCompletions("https://api.example.com"))
        assertEquals("https://api.example.com/v1/chat/completions", OpenAiUrls.chatCompletions("https://api.example.com/"))
        assertEquals("https://api.example.com/v2/chat/completions", OpenAiUrls.chatCompletions("https://api.example.com/v2"))
        assertEquals("https://api.example.com/v2/chat/completions", OpenAiUrls.chatCompletions("https://api.example.com/v2/chat/completions"))
        assertEquals("https://api.example.com/v1/models", OpenAiUrls.models("https://api.example.com"))
        assertEquals("https://api.example.com/v1/embeddings", OpenAiUrls.embeddings("https://api.example.com"))
    }

    @Test
    fun visionUnsupportedDetectionAndMessage() {
        assertTrue(AiCapabilities.looksLikeVisionUnsupported(400, """{"error":"image_url is not supported by this model"}"""))
        assertTrue(AiCapabilities.looksLikeVisionUnsupported(422, "当前模型不支持图片输入"))
        assertFalse(AiCapabilities.looksLikeVisionUnsupported(401, "image not supported"))
        assertFalse(AiCapabilities.looksLikeVisionUnsupported(400, "invalid temperature"))
        val message = AiException(AiErrorKind.VISION_UNSUPPORTED, "x").userMessage
        assertTrue(message.contains("不支持图片"))
    }
}
