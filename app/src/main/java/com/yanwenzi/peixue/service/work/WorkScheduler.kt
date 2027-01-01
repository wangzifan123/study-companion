package com.yanwenzi.peixue.service.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** B12 WorkManager schedules (approximate timing; Doze may delay, copy never promises exact time). */
object WorkScheduler {
    const val WORK_PROACTIVE_CHECK = "peixue_proactive_check"
    const val WORK_TOMATO_SYNC = "peixue_tomato_sync"
    const val WORK_MEMORY_MAINTENANCE = "peixue_memory_maintenance"
    const val WORK_DAILY_SETTLEMENT = "peixue_daily_settlement"
    const val WORK_TOMATO_SYNC_NOW = "peixue_tomato_sync_now"

    fun scheduleAll(context: Context) {
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)

        workManager.enqueueUniquePeriodicWork(
            WORK_PROACTIVE_CHECK,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<ProactiveCheckWorker>(15, TimeUnit.MINUTES).build(),
        )
        workManager.enqueueUniquePeriodicWork(
            WORK_TOMATO_SYNC,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<TomatoSyncWorker>(6, TimeUnit.HOURS).build(),
        )
        workManager.enqueueUniquePeriodicWork(
            WORK_MEMORY_MAINTENANCE,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<MemoryMaintenanceWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(millisUntil(LocalTime.of(3, 30)), TimeUnit.MILLISECONDS)
                .build(),
        )
        workManager.enqueueUniquePeriodicWork(
            WORK_DAILY_SETTLEMENT,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<DailySettlementWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(millisUntil(LocalTime.of(22, 30)), TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    /** Called after a study round ends (or from settings) to pull the freshest TomatoToDo history. */
    fun requestTomatoSyncNow(context: Context) {
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            WORK_TOMATO_SYNC_NOW,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TomatoSyncWorker>().build(),
        )
    }

    fun millisUntil(time: LocalTime, now: ZonedDateTime = ZonedDateTime.now()): Long {
        var target = now.toLocalDate().atTime(time).atZone(now.zone)
        if (!target.isAfter(now)) target = target.plusDays(1)
        return Duration.between(now, target).toMillis().coerceAtLeast(0)
    }
}
