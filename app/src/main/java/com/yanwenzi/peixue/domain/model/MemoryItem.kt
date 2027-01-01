package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class MemoryItem(
    val id: String,
    val content: String,
    val keywords: List<String> = emptyList(),
    val level: MemoryLevel = MemoryLevel.STABLE,
    val importance: Float = 0.5f,
    val confidence: Float = 1f,
    val status: MemoryStatus = MemoryStatus.ACTIVE,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt,
    val lastAccessedAt: Instant? = null,
    val sourceMessageIds: List<String> = emptyList(),
    val evidenceHandles: List<String> = emptyList(),
)

enum class MemoryLevel { RAW_EVENT, STABLE, CORE }
enum class MemoryStatus { ACTIVE, ARCHIVED, DELETED }

data class MemoryQuery(
    val text: String = "",
    val limit: Int = 8,
    val includeArchived: Boolean = false,
)
