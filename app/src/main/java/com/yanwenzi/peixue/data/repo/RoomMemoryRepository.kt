package com.yanwenzi.peixue.data.repo

import androidx.room.withTransaction
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.data.db.MemoryDao
import com.yanwenzi.peixue.data.db.MemoryEmbeddingDao
import com.yanwenzi.peixue.data.db.MemoryEmbeddingEntity
import com.yanwenzi.peixue.data.db.MemoryFtsDao
import com.yanwenzi.peixue.data.db.MemoryFtsEntity
import com.yanwenzi.peixue.data.db.PeixueDatabase
import com.yanwenzi.peixue.data.db.decodeStrings
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.domain.memory.Bm25Index
import com.yanwenzi.peixue.domain.memory.Bm25Document
import com.yanwenzi.peixue.domain.memory.MemoryEngine
import com.yanwenzi.peixue.domain.memory.RankFusion
import com.yanwenzi.peixue.domain.memory.RankedId
import com.yanwenzi.peixue.domain.memory.TextTokenizer
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryQuery
import com.yanwenzi.peixue.domain.model.MemoryStatus
import com.yanwenzi.peixue.domain.repository.MemoryRepository
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

fun interface EmbeddingProvider {
    /** Returns an embedding vector for [text], or null when embeddings are not configured/available. */
    suspend fun embed(text: String): FloatArray?
}

/** Builds an embedding provider backed by the user's OpenAI-compatible /embeddings endpoint. */
class RemoteEmbeddingProvider(
    private val settingsRepository: SettingsRepository,
    private val client: OpenAiCompatibleClient,
) : EmbeddingProvider {
    override suspend fun embed(text: String): FloatArray? {
        val settings = settingsRepository.getSettings()
        if (settings.api.embeddingModel.isNullOrBlank()) return null
        return runCatching { client.embeddings(settings.api, listOf(text)).firstOrNull() }.getOrNull()
    }
}

class RoomMemoryRepository(
    private val db: PeixueDatabase,
    private val memoryDao: MemoryDao,
    private val ftsDao: MemoryFtsDao,
    private val embeddingDao: MemoryEmbeddingDao,
    private val clock: () -> Instant = { Instant.now() },
    private val embedder: EmbeddingProvider? = null,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) : MemoryRepository {
    private val vectorJson = Json

    override fun observeMemories(query: MemoryQuery): Flow<List<MemoryItem>> =
        memoryDao.observeAll().map { list ->
            list.asSequence()
                .map { it.toDomain() }
                .filter { matchesUiFilter(it, query) }
                .sortedByDescending { it.importance }
                .take(query.limit.coerceIn(1, 200))
                .toList()
        }

    override suspend fun search(query: MemoryQuery): List<MemoryItem> {
        val limit = query.limit.coerceIn(1, 50)
        val statuses = if (query.includeArchived) setOf(MemoryStatus.ACTIVE.name, MemoryStatus.ARCHIVED.name) else setOf(MemoryStatus.ACTIVE.name)
        if (query.text.isBlank()) {
            return memoryDao.getAll()
                .filter { it.status in statuses }
                .sortedByDescending { it.importance }
                .take(limit)
                .map { it.toDomain() }
        }

        // 1) Candidate generation via FTS4 (tokenized for Chinese bigrams).
        val ftsQuery = TextTokenizer.ftsQuery(query.text)
        var candidates: List<MemoryItem> = emptyList()
        if (ftsQuery != null) {
            val hits: List<MemoryFtsEntity> = try {
                ftsDao.search(ftsQuery, 128)
            } catch (e: Exception) {
                emptyList()
            }
            val ids = hits.map { it.memoryId }.distinct()
            if (ids.isNotEmpty()) {
                candidates = memoryDao.getByIds(ids).map { it.toDomain() }.filter { it.status.name in statuses }
            }
        }
        // Fallback: score the active pool directly with BM25 when FTS returns nothing.
        val pool = candidates.ifEmpty {
            memoryDao.getAll().filter { it.status in statuses }.map { it.toDomain() }
        }
        if (pool.isEmpty()) return emptyList()

        // 2) BM25 ranking.
        val bm25Index = Bm25Index(pool.map { Bm25Document(it.id, it.content + " " + it.keywords.joinToString(" ")) })
        val bm25Hits = bm25Index.score(query.text)
        val bm25Ranked = when {
            bm25Hits.isNotEmpty() -> bm25Hits.map { it.id }
            candidates.isEmpty() -> emptyList() // no token overlap at all -> honest "don't remember"
            else -> pool.sortedByDescending { it.importance }.map { it.id }
        }

        // 3) Optional embedding similarity (only when an embedding model is configured).
        val queryVector = embedder?.let { provider -> runCatching { provider.embed(query.text) }.getOrNull() }
        val storedVectors: Map<String, FloatArray> = if (queryVector != null) {
            runCatching { embeddingDao.getAll() }.getOrDefault(emptyList())
                .mapNotNull { entity -> decodeVector(entity.vectorJson)?.let { entity.memoryId to it } }
                .toMap()
        } else {
            emptyMap()
        }
        val vectorRanked: List<String> = if (queryVector != null && storedVectors.isNotEmpty()) {
            pool.mapNotNull { item ->
                storedVectors[item.id]?.let { vec -> item.id to RankFusion.cosine(queryVector, vec) }
            }.sortedByDescending { it.second }.map { it.first }
        } else {
            emptyList()
        }

        // 4) RRF fusion + MMR diversity.
        val orderedIds: List<String> = if (vectorRanked.isNotEmpty()) {
            val fused = RankFusion.rrf(listOf(bm25Ranked, vectorRanked), limit = limit * 4)
            val vectorsForMmr = storedVectors.filterKeys { id -> fused.any { it.id == id } }
            RankFusion.mmr(fused, vectorsForMmr, limit)
        } else {
            bm25Ranked.take(limit)
        }
        val byId = pool.associateBy { it.id }
        return orderedIds.mapNotNull { byId[it] }
    }

    override suspend fun getMemory(memoryId: String): MemoryItem? = memoryDao.getById(memoryId)?.toDomain()

    override suspend fun upsertMemory(memory: MemoryItem) {
        db.withTransaction {
            memoryDao.upsert(memory.toEntity())
            ftsDao.deleteByMemoryId(memory.id)
            if (memory.status == MemoryStatus.ACTIVE) {
                ftsDao.insert(MemoryFtsEntity(memoryId = memory.id, tokens = MemoryEngine.tokenizeForIndex(memory)))
            }
        }
        if (memory.status != MemoryStatus.ACTIVE) {
            embeddingDao.deleteByMemoryId(memory.id)
        } else {
            val provider = embedder
            if (provider != null) {
                val vector = runCatching {
                    provider.embed(memory.content + " " + memory.keywords.joinToString(" "))
                }.getOrNull()
                if (vector != null && vector.isNotEmpty()) {
                    embeddingDao.upsertAll(
                        listOf(
                            MemoryEmbeddingEntity(
                                memoryId = memory.id,
                                model = "configured-embedding",
                                vectorJson = vectorJson.encodeToString(ListSerializer(Float.serializer()), vector.toList()),
                                updatedAt = clock().toEpochMilli(),
                            ),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun deleteMemory(memoryId: String) {
        val existing = memoryDao.getById(memoryId) ?: return
        val deleted = existing.toDomain().copy(status = MemoryStatus.DELETED, updatedAt = clock())
        upsertMemory(deleted)
    }

    override suspend fun runMaintenance() {
        val now = clock()
        val before = memoryDao.getAll().map { it.toDomain() }
        val after = MemoryEngine.maintain(before, now)
        val beforeById = before.associateBy { it.id }
        db.withTransaction {
            for (item in after) {
                if (beforeById[item.id] != item) {
                    memoryDao.upsert(item.toEntity())
                }
            }
            // Rebuild the FTS index for active memories and drop entries for archived/deleted ones.
            ftsDao.clear()
            for (item in after.filter { it.status == MemoryStatus.ACTIVE }) {
                ftsDao.insert(MemoryFtsEntity(memoryId = item.id, tokens = MemoryEngine.tokenizeForIndex(item)))
            }
            for (item in after.filter { it.status != MemoryStatus.ACTIVE }) {
                embeddingDao.deleteByMemoryId(item.id)
            }
        }
    }

    suspend fun markAccessed(ids: List<String>) {
        if (ids.isEmpty()) return
        memoryDao.markAccessed(ids, clock().toEpochMilli())
    }

    /** Rebuilds FTS from all active memories (used after import / repair). */
    suspend fun rebuildIndex() {
        db.withTransaction {
            ftsDao.clear()
            for (entity in memoryDao.getAll()) {
                if (entity.status == MemoryStatus.ACTIVE.name) {
                    val item = entity.toDomain()
                    ftsDao.insert(MemoryFtsEntity(memoryId = item.id, tokens = MemoryEngine.tokenizeForIndex(item)))
                }
            }
        }
    }

    private fun matchesUiFilter(memory: MemoryItem, query: MemoryQuery): Boolean {
        if (memory.status == MemoryStatus.DELETED) return false
        if (!query.includeArchived && memory.status != MemoryStatus.ACTIVE) return false
        if (query.text.isBlank()) return true
        val needle = query.text.trim()
        if (memory.content.contains(needle, ignoreCase = true)) return true
        if (memory.keywords.any { it.contains(needle, ignoreCase = true) }) return true
        val queryTokens = TextTokenizer.tokenize(needle)
        if (queryTokens.isEmpty()) return false
        val haystack = TextTokenizer.tokenize(memory.content + " " + memory.keywords.joinToString(" ")).toSet()
        return queryTokens.any { it in haystack }
    }

    private fun decodeVector(raw: String): FloatArray? = runCatching {
        vectorJson.decodeFromString(ListSerializer(Float.serializer()), raw).toFloatArray()
    }.getOrNull()
}
