package com.yanwenzi.peixue.data.repo

import androidx.room.withTransaction
import com.yanwenzi.peixue.data.db.PeixueDatabase
import com.yanwenzi.peixue.data.db.PlanDao
import com.yanwenzi.peixue.data.db.TaskDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.domain.model.StudyPlan
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import com.yanwenzi.peixue.domain.repository.PlanRepository
import com.yanwenzi.peixue.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

class RoomPlanRepository(
    private val db: PeixueDatabase,
    private val planDao: PlanDao,
    private val taskDao: TaskDao,
) : PlanRepository {
    override fun observePlans(date: LocalDate?): Flow<List<StudyPlan>> =
        planDao.observeAll(date?.toEpochDay()).map { list -> list.map { it.toDomain() } }

    override fun observePlan(planId: String): Flow<StudyPlan?> =
        planDao.observeById(planId).map { it?.toDomain() }

    override suspend fun getPlanForDate(date: LocalDate): StudyPlan? =
        planDao.getForDate(date.toEpochDay())?.toDomain()

    override suspend fun upsertPlan(plan: StudyPlan) {
        planDao.upsert(plan.toEntity())
    }

    override suspend fun deletePlan(planId: String) {
        db.withTransaction {
            taskDao.deleteByPlan(planId)
            planDao.deleteById(planId)
        }
    }
}

class RoomTaskRepository(
    private val taskDao: TaskDao,
    private val now: () -> Instant = { Instant.now() },
) : TaskRepository {
    override fun observeTasks(planId: String): Flow<List<TaskItem>> =
        taskDao.observeByPlan(planId).map { list -> list.map { it.toDomain() } }

    override fun observeTasksForDate(date: LocalDate): Flow<List<TaskItem>> =
        taskDao.observeByDate(date.toEpochDay()).map { list -> list.map { it.toDomain() } }

    override suspend fun upsertTask(task: TaskItem) {
        taskDao.upsert(task.toEntity())
    }

    override suspend fun deleteTask(taskId: String) {
        taskDao.deleteById(taskId)
    }

    override suspend fun updateStatus(taskId: String, status: TaskStatus) {
        val completedAt = if (status == TaskStatus.DONE) now().toEpochMilli() else null
        taskDao.updateStatus(taskId, status.name, completedAt)
    }

    override suspend fun selectForRound(planId: String, taskId: String) {
        taskDao.selectForRound(planId, taskId)
    }
}
