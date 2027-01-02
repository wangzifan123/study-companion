package com.yanwenzi.peixue.ui.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yanwenzi.peixue.data.tomatodo.LibsuMountMasterShell
import com.yanwenzi.peixue.data.tomatodo.ShellOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * 权限状态的只读探测，供首次启动第 ③ 步与设置页「权限状态」共用。
 * 只做状态判断与跳转，不写任何数据；root 探测只执行 `id -u` / `id`。
 */
class PermissionInspector(private val context: Context) {

    fun notificationListenerEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun postNotificationsGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 触发 root 授权弹窗并返回是否拿到 root；无 su 的设备返回 false。
     * 与番茄 ToDo 读取共用 [LibsuMountMasterShell]（FLAG_MOUNT_MASTER），每次探测都会重新执行，
     * 不缓存失败结果；libsu 不可用时再退回 `su -c id`。
     */
    suspend fun probeRoot(): Boolean = withContext(Dispatchers.IO) {
        withTimeoutOrNull(ROOT_PROBE_TIMEOUT_MS) {
            probeRootViaShell() || probeRootViaSu()
        } ?: false
    }

    private fun probeRootViaShell(): Boolean {
        val shell = LibsuMountMasterShell
        if (isRootIdResult(shell.exec("id -u"))) return true
        return isRootIdResult(shell.exec("id"))
    }

    private fun isRootIdResult(outcome: ShellOutcome): Boolean {
        if (!outcome.success) return false
        val lines = outcome.out.map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return false
        return lines.any { it == "0" } || lines.any { it.contains("uid=0") }
    }

    private fun probeRootViaSu(): Boolean = runCatching {
        val process = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroy()
                return false
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            process.exitValue() == 0 && (output.contains("uid=0") || output == "0")
        } finally {
            runCatching { process.destroy() }
        }
    }.getOrDefault(false)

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

    private companion object {
        const val ROOT_PROBE_TIMEOUT_MS = 20_000L
    }
}

data class PermissionSnapshot(
    val rootGranted: Boolean,
    val notificationAccessGranted: Boolean,
    val postNotificationsGranted: Boolean,
)
