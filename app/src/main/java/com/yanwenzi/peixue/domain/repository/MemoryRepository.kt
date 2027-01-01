package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryQuery
import kotlinx.coroutines.flow.Flow

interface MemoryRepository {
    fun observeMemories(query: MemoryQuery = MemoryQuery()): Flow<List<MemoryItem>>
    suspend fun search(query: MemoryQuery): List<MemoryItem>
    suspend fun getMemory(memoryId: String): MemoryItem?
    suspend fun upsertMemory(memory: MemoryItem)
    suspend fun deleteMemory(memoryId: String)
    suspend fun runMaintenance()
}
