package com.yanwenzi.peixue.service

import android.app.Application
import com.yanwenzi.peixue.service.work.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PeixueApplication : Application() {
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensure(this)
        applicationScope.launch {
            runCatching {
                PeixueGraph.get(this@PeixueApplication).ensureSeeded()
                WorkScheduler.scheduleAll(this@PeixueApplication)
            }
        }
    }
}
