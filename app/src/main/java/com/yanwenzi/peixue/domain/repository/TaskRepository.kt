package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface TaskRepository {
    fun observeTasks(planId: String): Flow<List<TaskItem>>
    fun observeTasksForDate(date: LocalDate): Flow<List<TaskItem>>
    suspend fun upsertTask(task: TaskItem)
    suspend fun deleteTask(taskId: String)
    suspend fun updateStatus(taskId: String, status: TaskStatus)
    suspend fun selectForRound(planId: String, taskId: String)
}
