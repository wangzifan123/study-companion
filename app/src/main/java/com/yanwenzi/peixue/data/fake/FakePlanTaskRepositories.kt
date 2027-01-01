package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.PlanRepository
import com.yanwenzi.peixue.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class FakePlanRepository(private val store: FakeStore) : PlanRepository {
    override fun observePlans(date: LocalDate?): Flow<List<StudyPlan>> =
        store.plans.map { plans -> plans.filter { date == null || it.date == date }.sortedByDescending(StudyPlan::date) }

    override fun observePlan(planId: String): Flow<StudyPlan?> =
        store.plans.map { plans -> plans.firstOrNull { it.id == planId } }

    override suspend fun getPlanForDate(date: LocalDate): StudyPlan? = store.plans.value.firstOrNull { it.date == date }

    override suspend fun upsertPlan(plan: StudyPlan) {
        store.plans.value = store.plans.value.filterNot { it.id == plan.id } + plan
    }

    override suspend fun deletePlan(planId: String) {
        store.plans.value = store.plans.value.filterNot { it.id == planId }
        store.tasks.value = store.tasks.value.filterNot { it.planId == planId }
    }
}

class FakeTaskRepository(private val store: FakeStore) : TaskRepository {
    override fun observeTasks(planId: String): Flow<List<TaskItem>> =
        store.tasks.map { tasks -> tasks.filter { it.planId == planId }.sortedBy(TaskItem::order) }

    override fun observeTasksForDate(date: LocalDate): Flow<List<TaskItem>> =
        combine(store.tasks, store.plans) { tasks, plans ->
            val planIds = plans.filter { it.date == date }.mapTo(mutableSetOf(), StudyPlan::id)
            tasks.filter { it.planId in planIds }.sortedBy(TaskItem::order)
        }

    override suspend fun upsertTask(task: TaskItem) {
        store.tasks.value = store.tasks.value.filterNot { it.id == task.id } + task
    }

    override suspend fun deleteTask(taskId: String) {
        store.tasks.value = store.tasks.value.filterNot { it.id == taskId }
    }

    override suspend fun updateStatus(taskId: String, status: TaskStatus) {
        store.tasks.value = store.tasks.value.map { task ->
            if (task.id == taskId) {
                task.copy(status = status, completedAt = if (status == TaskStatus.DONE) store.now else null)
            } else task
        }
    }

    override suspend fun selectForRound(planId: String, taskId: String) {
        store.tasks.value = store.tasks.value.map { task ->
            if (task.planId == planId) task.copy(selectedForRound = task.id == taskId) else task
        }
    }
}
