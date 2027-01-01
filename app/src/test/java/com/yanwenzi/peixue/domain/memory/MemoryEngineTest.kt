package com.yanwenzi.peixue.domain.memory

import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.domain.model.MemoryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class MemoryEngineTest {
    private val now: Instant = Instant.parse("2026-03-01T12:00:00Z")

    @Test
    fun tokenizerSegmentsCjkBigramsAndLatinWords() {
        val tokens = TextTokenizer.tokenize("我每天背30个English单词")
        assertTrue(tokens.contains("我每"))
        assertTrue(tokens.contains("english"))
        assertTrue(tokens.contains("30"))
        assertTrue(tokens.contains("单词"))
        val query = TextTokenizer.ftsQuery("数学 数学!")
        assertNotNull(query)
        assertEquals("\"数学\"", query)
        assertEquals(null, TextTokenizer.ftsQuery("   "))
    }

    @Test
    fun bm25RanksRelevantDocumentFirst() {
        val index = Bm25Index(
            listOf(
                Bm25Document("a", "今天背了英语单词和语法"),
                Bm25Document("b", "数学函数复习"),
                Bm25Document("c", "跑步和早睡"),
            ),
        )
        val hits = index.score("数学函数")
        assertTrue(hits.isNotEmpty())
        assertEquals("b", hits.first().id)
        assertFalse(hits.any { it.id == "c" })
    }

    @Test
    fun rrfFusesRanksAndMmrPrefersDiversity() {
        val fused = RankFusion.rrf(listOf(listOf("a", "b", "c"), listOf("c", "a", "d")), limit = 3)
        assertEquals("a", fused.first().id)
        assertEquals(3, fused.size)

        val vectors = mapOf(
            "a" to floatArrayOf(1f, 0f),
            "b" to floatArrayOf(0.99f, 0.01f),
            "c" to floatArrayOf(0f, 1f),
        )
        val picked = RankFusion.mmr(
            listOf(RankedId("a", 1.0), RankedId("b", 0.99), RankedId("c", 0.8)),
            vectors,
            limit = 2,
            lambda = 0.5,
        )
        assertEquals(listOf("a", "c"), picked)
        assertTrue(RankFusion.cosine(floatArrayOf(1f, 0f), floatArrayOf(1f, 0f)) > 0.999)
    }

    @Test
    fun parseExtractedRequiresEvidenceAndConfidence() {
        val raw = """
            {"memories":[
              {"content":"用户每天背30个英语单词","keywords":["英语","单词"],"importance":0.8,"confidence":0.9,"evidenceHandles":["message:m1"]},
              {"content":"没有证据的记忆","confidence":0.95,"evidenceHandles":[]},
              {"content":"引用不存在的消息","confidence":0.9,"evidenceHandles":["message:ghost"]},
              {"content":"置信度太低","confidence":0.3,"evidenceHandles":["message:m1"]},
              {"content":"用斜杠写法的引用","confidence":0.7,"evidenceHandles":["message/m2"]}
            ]}
        """.trimIndent()
        var counter = 0
        val items = MemoryEngine.parseExtracted(raw, setOf("m1", "m2"), now) { "mem-${counter++}" }
        assertEquals(2, items.size)
        assertEquals(listOf("m1"), items[0].sourceMessageIds)
        assertEquals(listOf("message:m1"), items[0].evidenceHandles)
        assertEquals(listOf("m2"), items[1].sourceMessageIds)
        assertEquals(MemoryLevel.STABLE, items[0].level)
    }

    @Test
    fun mergeWithExistingDeduplicatesAndReinforces() {
        val existing = MemoryItem(
            id = "old",
            content = "用户每天背30个英语单词",
            keywords = listOf("英语"),
            importance = 0.5f,
            confidence = 0.7f,
            createdAt = now.minusSeconds(3600),
            updatedAt = now.minusSeconds(3600),
            sourceMessageIds = listOf("m1"),
            evidenceHandles = listOf("message:m1"),
        )
        val candidate = existing.copy(
            id = "new",
            content = "用户每天背30个英语单词",
            keywords = listOf("单词"),
            importance = 0.7f,
            confidence = 0.9f,
            createdAt = now,
            updatedAt = now,
            sourceMessageIds = listOf("m2"),
            evidenceHandles = listOf("message:m2"),
        )
        val merged = MemoryEngine.mergeWithExisting(listOf(candidate), listOf(existing), now)
        assertEquals(1, merged.size)
        assertEquals("old", merged[0].id)
        assertTrue(merged[0].importance > 0.7f)
        assertEquals(listOf("m1", "m2"), merged[0].sourceMessageIds)
    }

    @Test
    fun maintainArchivesRawEventsAndDecaysStable() {
        val oldRaw = MemoryItem(
            id = "raw",
            content = "三个月前的一件小事",
            level = MemoryLevel.RAW_EVENT,
            createdAt = now.minus(Duration.ofDays(46)),
            updatedAt = now.minus(Duration.ofDays(46)),
        )
        val freshRaw = oldRaw.copy(id = "raw2", content = "昨天的一件小事", createdAt = now.minus(Duration.ofDays(1)), updatedAt = now.minus(Duration.ofDays(1)))
        val staleStable = MemoryItem(
            id = "stable",
            content = "很久没用的稳定记忆",
            level = MemoryLevel.STABLE,
            importance = 0.3f,
            createdAt = now.minus(Duration.ofDays(300)),
            updatedAt = now.minus(Duration.ofDays(300)),
            lastAccessedAt = now.minus(Duration.ofDays(270)),
        )
        val core = MemoryItem(
            id = "core",
            content = "核心记忆永不归档",
            level = MemoryLevel.CORE,
            importance = 0.1f,
            createdAt = now.minus(Duration.ofDays(400)),
            updatedAt = now.minus(Duration.ofDays(400)),
        )
        val result = MemoryEngine.maintain(listOf(oldRaw, freshRaw, staleStable, core), now).associateBy { it.id }
        assertEquals(MemoryStatus.ARCHIVED, result.getValue("raw").status)
        assertEquals(MemoryStatus.ACTIVE, result.getValue("raw2").status)
        val st = result.getValue("stable")
        assertTrue(st.importance < 0.3f)
        assertEquals(MemoryStatus.ARCHIVED, st.status)
        assertEquals(MemoryStatus.ACTIVE, result.getValue("core").status)
    }
}
