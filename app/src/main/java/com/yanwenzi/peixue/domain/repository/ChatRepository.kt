package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.ChatEvent
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.SendMessageRequest
import kotlinx.coroutines.flow.Flow

interface ChatRepository {
    fun observeMessages(): Flow<List<Message>>
    fun observeMessage(messageId: String): Flow<Message?>
    fun sendMessage(request: SendMessageRequest): Flow<ChatEvent>
    suspend fun deleteMessage(messageId: String)
    suspend fun clearMessages()
}
