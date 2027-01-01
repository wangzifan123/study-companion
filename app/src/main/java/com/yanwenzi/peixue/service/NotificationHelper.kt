package com.yanwenzi.peixue.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.topjohnwu.superuser.Shell
import com.yanwenzi.peixue.MainActivity
import com.yanwenzi.peixue.data.tomatodo.TomatoToDoReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object NotificationChannels {
    const val PROACTIVE = "peixue_proactive"
    const val STUDY = "peixue_study"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val proactive = NotificationChannel(PROACTIVE, "陪伴与主动消息", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "学不动了回应、学习前提醒、探班与日常陪伴"
        }
        val study = NotificationChannel(STUDY, "学习提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "学习时段提醒与番茄钟状态"
        }
        manager.createNotificationChannel(proactive)
        manager.createNotificationChannel(study)
    }
}

object NotificationHelper {
    fun showProactive(context: Context, title: String, body: String, messageId: String) {
        show(context, NotificationChannels.PROACTIVE, title, body, messageId.hashCode())
    }

    fun showStudyReminder(context: Context, title: String, body: String, id: Int = 1001) {
        show(context, NotificationChannels.STUDY, title, body, id)
    }

    private fun show(context: Context, channel: String, title: String, body: String, id: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        NotificationChannels.ensure(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }
}

/** State of the two permissions the app depends on: notification listener access and root. */
object PermissionStatus {
    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        if (enabled.isBlank()) return false
        val expected = ComponentName(context, TomatoNotificationListener::class.java)
        return enabled.split(':').any { entry ->
            entry.equals(expected.flattenToString(), ignoreCase = true) ||
                entry.startsWith(context.packageName + "/") ||
                entry.contains(TomatoNotificationListener::class.java.name)
        }
    }

    fun isTomatoToDoInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(TomatoToDoReader.PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun isRootGranted(): Boolean = runCatching { Shell.isAppGrantedRoot() == true }.getOrDefault(false)
}

class AndroidProactiveNotifier(private val context: Context) : ProactiveNotifier {
    override suspend fun notify(title: String, body: String, messageId: String) {
        withContext(Dispatchers.IO) {
            NotificationHelper.showProactive(context.applicationContext, title, body, messageId)
        }
    }
}
