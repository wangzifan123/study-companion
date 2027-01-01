package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.MemoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FakeMemoryRepository(private val store: FakeStore) : MemoryRepository {
    override fun observeMemories(query: MemoryQuery): Flow<List<MemoryItem>> =
        store.memories.map { memories -> memories.filter(query).take(query.limit) }

    override suspend fun search(query: MemoryQuery): List<MemoryItem> = store.memories.value.filter(query).take(query.limit)

    override suspend fun getMemory(memoryId: String): MemoryItem? = store.memories.value.firstOrNull { it.id == memoryId }

    override suspend fun upsertMemory(memory: MemoryItem) {
        store.memories.value = store.memories.value.filterNot { it.id == memory.id } + memory
    }

    override suspend fun deleteMemory(memoryId: String) {
        store.memories.value = store.memories.value.map {
            if (it.id == memoryId) it.copy(status = MemoryStatus.DELETED, updatedAt = store.now) else it
        }
    }

    override suspend fun runMaintenance() {
        store.memories.value = store.memories.value.map {
            if (it.status == MemoryStatus.ACTIVE && it.importance < 0.2f) it.copy(status = MemoryStatus.ARCHIVED) else it
        }
    }

    private fun List<MemoryItem>.filter(query: MemoryQuery): List<MemoryItem> = filter { memory ->
        (query.includeArchived || memory.status == MemoryStatus.ACTIVE) &&
            (query.text.isBlank() || memory.content.contains(query.text, ignoreCase = true) ||
                memory.keywords.any { it.contains(query.text, ignoreCase = true) })
    }.sortedByDescending(MemoryItem::importance)
}
