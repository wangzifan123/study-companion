package com.yanwenzi.peixue.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yanwenzi.peixue.service.work.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** B12: restores notifications listener channels and scheduled work after reboot / app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        NotificationChannels.ensure(context.applicationContext)
        WorkScheduler.scheduleAll(context.applicationContext)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { PeixueGraph.get(context.applicationContext).ensureSeeded() }
            pendingResult.finish()
        }
    }
}
