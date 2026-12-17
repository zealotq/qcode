package com.qcode.zcode.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.qcode.zcode.R
import com.qcode.zcode.ui.MainActivity

/**
 * 开机重开无线调试（R4-R6 ③，照 Shizuku BootCompleteReceiver / adb-auto-enable BootReceiver）。
 *
 * Android 14+ 冷重启会把无线调试关掉 + 端口随机化（官方安全行为，不是 ColorOS 独有——adb_mdns README
 * 原话 "Stock Android disables the Wireless Debugging toggle on cold reboot"），同机自调试的闭环就断了：
 * App 重启后无线调试归零、5038 关、mDNS 扫不到端口。开机时如果用户开过 ADB 自调试，就把无线调试重新
 * 打开 + 授权设成永不过期，并通知用户一声。
 *
 * 只「重开无线调试 + 通知」，**不起 adb server**——server 等 App 打开再拉（AppModel.init 自拉起），
 * 合 QCode「编程智能体客户端、不是常驻 keeper」的产品形态 + 隔离六条的「OFF 净身」内存纪律。
 *
 * 单次写 1 就够（开机场景端口本来就是新的，不像 LADB 那样要 cycle 两次强制广播新端口）。
 * 写设置需要 WRITE_SECURE_SETTINGS（首次配对 grantSelf 拿到的）；A14+ 还要用户一次性点过
 * 「Always allow on this network」，否则 boot 写入会被系统回滚（配对向导文案里提示用户）。
 */
class AdbBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // 只有用户开过 ADB 自调试才在开机重开（Shizuku BootReceiver 同款前置判断：上次是 ADB 启动才自启）。
        if (!EnginePrefs.adbDebugEnabled(context)) return
        val wrote = runCatching {
            Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 1)
            Settings.Global.putLong(context.contentResolver, "adb_allowed_connection_time", 0L)
        }.isSuccess
        Log.i(TAG, "BOOT_COMPLETED: adbDebugEnabled=true, wireless debugging re-enabled=$wrote")
        if (wrote) notifyReenabled(context)
    }

    private fun notifyReenabled(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "ADB 自调试", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) }
            )
        }
        if (!manager.areNotificationsEnabled()) return
        val contentIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_qcode)
            .setContentTitle("无线调试已重新打开")
            .setContentText("开机重开了 ADB 自调试的无线调试；打开 QCode 即自动重连。")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFY_ID, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "no notification permission", error)
        }
    }

    companion object {
        private const val TAG = "AdbBootReceiver"
        private const val CHANNEL_ID = "adb_self_debug"
        private const val NOTIFY_ID = 0x41444201
    }
}