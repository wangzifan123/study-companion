package com.yanwenzi.peixue.ui.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 权限状态的只读探测，供首次启动第 ③ 步与设置页「权限状态」共用。
 * 只做状态判断与跳转，不写任何数据；root 探测只执行 `id -u`。
 */
class PermissionInspector(private val context: Context) {

    fun notificationListenerEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun postNotificationsGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** 触发 root 授权弹窗并返回是否拿到 root；无 su 的设备返回 false。 */
    suspend fun probeRoot(): Boolean = withContext(Dispatchers.IO) {
        withTimeoutOrNull(20_000) {
            runCatching {
                val result = Shell.cmd("id -u").exec()
                result.isSuccess && result.out.firstOrNull()?.trim() == "0"
            }.getOrDefault(false)
        } ?: false
    }

    fun snapshot(rootGranted: Boolean): PermissionSnapshot = PermissionSnapshot(
        rootGranted = rootGranted,
        notificationAccessGranted = notificationListenerEnabled(),
        postNotificationsGranted = postNotificationsGranted(),
    )

    fun notificationListenerSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appNotificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

data class PermissionSnapshot(
    val rootGranted: Boolean,
    val notificationAccessGranted: Boolean,
    val postNotificationsGranted: Boolean,
)
