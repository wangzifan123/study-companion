package com.yanwenzi.peixue.service.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.yanwenzi.peixue.domain.proactive.ProactiveTrigger
import com.yanwenzi.peixue.service.PeixueGraph
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Pure helper deciding whether now is inside the "study starts soon" reminder window. */
object StudyWindowRules {
    fun inPreStudyWindow(now: LocalTime, start: LocalTime, end: LocalTime, toleranceMinutes: Int = 20): Boolean {
        if (start == end) return false
        val sm = start.hour * 60 + start.minute
        val em = end.hour * 60 + end.minute
        val nm = now.hour * 60 + now.minute
        val inSchedule = if (sm < em) nm in sm until em else (nm >= sm || nm < em)
        if (!inSchedule) return false
        val minutesSinceStart = ((nm - sm) % 1440 + 1440) % 1440
        return minutesSinceStart < toleranceMinutes
    }
}

/** B2 scheduled TomatoToDo sync (WorkManager). Degrades silently when root is unavailable. */
class TomatoSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val graph = PeixueGraph.get(applicationContext)
        graph.ensureSeeded()
        runCatching { graph.pomodoroRepository.syncFromTomatoToDo() }
        return Result.success()
    }
}

/** B7/B12 daily sleep maintenance: dedupe, decay, archive, rebuild FTS. */
class MemoryMaintenanceWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val graph = PeixueGraph.get(applicationContext)
        graph.ensureSeeded()
        runCatching { graph.memoryRepository.runMaintenance() }
        return Result.success()
    }
}

/** B6/B8/B12 daily settlement: daily summary review, AI diary and dream. */
class DailySettlementWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val graph = PeixueGraph.get(applicationContext)
        graph.ensureSeeded()
        val date = LocalDate.now()
        runCatching {
            if (graph.reviewService.dailyReview(date) == null) {
                graph.reviewService.completeLongReview("daily_settlement", date = date)
            }
        }
        runCatching { graph.diaryService.generateDiaryFor(date) }
        runCatching { graph.diaryService.generateDreamFor(date) }
        return Result.success()
    }
}

/** B5/B12 proactive evaluation: pre-study reminder + check-in (governance may decide silence). */
class ProactiveCheckWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val graph = PeixueGraph.get(applicationContext)
        graph.ensureSeeded()
        val settings = runCatching { graph.settingsRepository.getSettings() }.getOrNull() ?: return Result.success()
        val now = Instant.now()
        val localNow = now.atZone(ZoneId.systemDefault()).toLocalTime()
        val duePreStudy = settings.studySchedules.any { schedule ->
            schedule.enabled && schedule.reminderEnabled &&
                StudyWindowRules.inPreStudyWindow(localNow, schedule.start, schedule.end)
        }
        runCatching {
            if (duePreStudy) {
                graph.proactiveService.evaluate(ProactiveTrigger.PRE_STUDY)
            }
            // Check-in: the governor silences this deterministically when there is no study activity.
            graph.proactiveService.evaluate(ProactiveTrigger.CHECK_IN)
        }
        return Result.success()
    }
}
