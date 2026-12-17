package com.qcode.zcode.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.qcode.zcode.R
import com.qcode.zcode.ui.MainActivity
import io.github.jackwener.dsh.engine.NodeRuntime
import java.io.File

/**
 * 在独立的 `:engine` 进程里运行 Node + ZCode 服务端。Node 每个进程只能初始化一次，所以 Node 退出时
 * 整个进程随之结束，由界面进程（EngineController）按需重新拉起。做法沿用 DSH-Android 的 EngineService。
 */
class EngineService : Service() {
    private val binder = Binder()

    /** 有任务在跑时持有的唤醒锁；空闲时为 null。 */
    private var wakeLock: PowerManager.WakeLock? = null

    /** 心跳保活子进程（OPlus Hans 冻结器对策，2026-12-15）；null = 没在跑。全限定名：文件里 import 的是 android.os.Process。 */
    private var heartbeat: java.lang.Process? = null

    @Volatile
    private var started = false

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.engine_notification_channel), NotificationManager.IMPORTANCE_LOW)
            .apply { setShowBadge(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        // 从后台启动前台服务可能被系统拒绝；这里不让进程崩溃，交给界面进程显示错误。
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) }
            .onFailure { Log.w(TAG, "startForeground refused", it) }
        // App 历次退出记录（2026-12-08 W10d，学 pi-phone 的 ExitReasons）：Android 11+ 的
        // getHistoricalProcessExitReasons 给出上次及之前几次退出的时间/原因/RSS/PSS，写进 files/logs/exit-reasons.log。
        // 排障时直接看——「App 为什么被杀」不用再猜。
        recordExitReasons()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Log.i(TAG, "stop requested")
            shutdown()
            return START_NOT_STICKY
        }
        // 界面进程发来的「现在有没有任务在跑」：只管唤醒锁，不碰 Node。
        if (intent?.action == ACTION_KEEP_AWAKE) {
            synchronized(this) { if (started) setKeepAwake(intent.getBooleanExtra(EXTRA_RUNNING, false)) }
            return START_NOT_STICKY
        }
        // 心跳保活即时开关（AppModel.setHeartbeatKeepalive 在 Ready 时发来）：拉/停子进程。
        if (intent?.action == ACTION_HEARTBEAT) {
            synchronized(this) {
                if (intent.getBooleanExtra(EXTRA_HEARTBEAT, false)) startHeartbeat() else destroyHeartbeat()
            }
            return START_NOT_STICKY
        }
        // null intent：系统重建了服务，但这个进程里还没有 Node，而 Node 必须由一次明确的启动请求来拉起。
        if (intent == null) {
            shutdown()
            return START_NOT_STICKY
        }
        synchronized(this) {
            if (!started) {
                started = true
                startNode()
                startHeartbeat()
            }
        }
        return START_NOT_STICKY
    }

    /**
     * 心跳保活子进程（OPlus Hans 冻结器对策，2026-12-15）：每 20s curl generate_204。
     * Hans 用 cgroup.freeze 冻掉 QCode 三进程（切后台/灭屏触发，44s~2.5min），只看 uid importance：
     * 近期有网络流量 → traffic → 挡冻。子进程独立 pid、不在冻结名单，流量常新 → 从不进候选——没有它，
     * 内嵌 sshd :8022 陪葬 :engine，唤醒只能点屏。run-as 版 12-15 在 N5 验证过，这是入源码版
     * （12-14 夜定的终态）。generate_204 过 GFW 超时也算流量（SYN tx 被 netd 记账）。
     */
    private fun startHeartbeat() {
        if (heartbeat != null) return
        if (!EnginePrefs.heartbeatKeepalive(this)) {
            Log.i(TAG, "heartbeat: off (EnginePrefs)")
            return
        }
        val curl = File(EnginePaths.binDir(this), "curl")
        if (!curl.exists()) {
            Log.w(TAG, "heartbeat: ${curl.path} not found, skipping")
            return
        }
        runCatching {
            heartbeat = ProcessBuilder(
                "/system/bin/sh", "-c",
                "while true; do '${curl.path}' -s -o /dev/null -m 5 " +
                    "http://connectivitycheck.gstatic.com/generate_204 >/dev/null 2>&1; sleep 20; done",
            ).start()
            Log.i(TAG, "heartbeat: subprocess started (curl generate_204 every 20s)")
        }.onFailure {
            heartbeat = null
            Log.w(TAG, "heartbeat: cannot start", it)
        }
    }

    /** 停心跳子进程（shutdown/onDestroy 都调——否则 killProcess 后孤儿进程一直跑）。 */
    private fun destroyHeartbeat() {
        val hb = heartbeat ?: return
        heartbeat = null
        runCatching { hb.destroy() }
        Log.i(TAG, "heartbeat: stopped")
    }

    /**
     * 有任务在跑的时候不让设备睡着（安卓一休眠，服务端和智能体就停住了，直到用户再点亮屏幕）。
     * 只占 CPU、不亮屏；任务都结束了就放开，空闲时不耗电。上游的「保持电脑运行」是个默认关的开关，
     * 这里不做开关——手机上不休眠才是任务能跑完的前提。
     */
    private fun setKeepAwake(running: Boolean) {
        if (running) {
            if (wakeLock?.isHeld == true) return
            val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qcode:tasks")
            lock.setReferenceCounted(false)
            lock.acquire()
            wakeLock = lock
            Log.i(TAG, "tasks running: holding a wake lock")
        } else {
            val lock = wakeLock ?: return
            wakeLock = null
            if (lock.isHeld) lock.release()
            Log.i(TAG, "no task running: wake lock released")
        }
    }

    private fun startNode() {
        val began = SystemClock.elapsedRealtime()
        runCatching {
            val engineDir = EngineInstaller.install(this)
            EnginePaths.statusFile(this).delete()
            val jitless = EnginePrefs.jitless(this)
            // 堆上限按设备总内存动态定（15%，地板 512MB）——之前写死 1536 是按 12GB 的方屏机定的。
            val memInfo = android.app.ActivityManager.MemoryInfo()
            getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(memInfo)
            val heapMb = EngineEnv.heapMbFor(memInfo.totalMem)
            val proxyApplied = EngineEnv.apply(this, engineDir, heapMb, jitless)
            val log = rotateLogs()
            val logFd = ParcelFileDescriptor.open(
                log,
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_APPEND,
            ).detachFd()
            val args = EngineEnv.nodeArgv(engineDir, heapMb, jitless, proxyApplied).toTypedArray()
            Log.i(TAG, "starting node (jitless=$jitless, heap=${heapMb}MB of ${memInfo.totalMem / (1024 * 1024)}MB, engine=${engineDir.name})")
            // V8 需要较大的原生栈。
            Thread(null, {
                val code = runCatching { NodeRuntime.nativeStart(args, -1, logFd, logFd) }
                    .onFailure { Log.e(TAG, "node crashed", it) }
                    .getOrDefault(-1)
                val ranMs = SystemClock.elapsedRealtime() - began
                Log.i(TAG, "node exited with $code after $ranMs ms")
                writeExitRecord(code, ranMs)
                if (code != 0 && ranMs < STABLE_RUN_MS) {
                    if (EnginePrefs.recordAbnormalExit(this)) {
                        Log.w(TAG, "repeated abnormal engine exits: turning on jitless mode")
                        // 配置自愈（2026-12-08 W3，第二层）：连挂 2 次且健康快照存在 → 把快照复制回
                        // provider_config.json 再拉起。防「配置被写坏 → 引擎起不来 → 越重启越坏」。
                        // 快照由引擎启动时拍（main.mjs ensureConfigSnapshot），稳定运行后这里删掉。
                        restoreConfigSnapshot()
                    }
                } else if (ranMs > STABLE_RUN_MS) {
                    EnginePrefs.clearAbnormalExits(this)
                    // 稳定运行了：删掉快照，下次启动重新拍（这份配置是健康的）。
                    runCatching { File(EnginePaths.statusFile(this).parentFile, "config-snapshot.json").delete() }
                }
                shutdown()
            }, "node-main", 16L * 1024 * 1024).start()
        }.onFailure {
            Log.e(TAG, "engine failed to start", it)
            writeExitRecord(-1, SystemClock.elapsedRealtime() - began)
            shutdown()
        }
    }

    /** 界面进程靠这个文件区分「引擎正常停止」和「异常退出」。 */
    private fun writeExitRecord(code: Int, ranMs: Long) {
        runCatching {
            File(EnginePaths.logsDir(this), "last-exit.txt")
                .writeText("time=${System.currentTimeMillis()}\ncode=$code\nranMs=$ranMs\njitless=${EnginePrefs.jitless(this)}\n")
        }
    }

    /**
     * App 历次退出记录（2026-12-08 W10d，学 pi-phone 的 ExitReasons）。Android 11+ 的
     * getHistoricalProcessExitReasons 给出上次及之前几次退出的时间/原因/RSS/PSS，追加写进
     * files/logs/exit-reasons.log。排障时直接看——「App 为什么被杀」不用再猜。
     * 只在有「上次没记过的新退出」时写（靠最后一条记录的时间去重）。
     */
    private fun recordExitReasons() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return
        runCatching {
            val am = getSystemService(android.app.ActivityManager::class.java) ?: return
            val reasons = am.getHistoricalProcessExitReasons(packageName, android.os.Process.myUid() / 100000, 5)
            if (reasons.isEmpty()) return
            val logFile = File(EnginePaths.logsDir(this), "exit-reasons.log")
            val lastTime = logFile.takeIf { it.isFile }?.readLines()?.lastOrNull()
                ?.substringBefore(' ')?.substringAfter("time=")?.toLongOrNull() ?: 0L
            val fresh = reasons.filter { it.timestamp > lastTime }
            if (fresh.isEmpty()) return
            logFile.appendText(fresh.joinToString("") { r ->
                "time=${r.timestamp} reason=${r.reason} importance=${r.importance} rss=${r.rss}B pss=${r.pss}B desc=${r.description ?: ""}\n"
            })
            Log.i(TAG, "recorded ${fresh.size} app exit reason(s)")
        }.onFailure { Log.w(TAG, "cannot record app exit reasons", it) }
    }

    /**
     * 配置自愈（2026-12-08 W3）：引擎连续异常退出时，把健康快照（files/run/config-snapshot.json，
     * 引擎启动时拍的 provider_config.json 副本）复制回去。快照不存在就什么都不做。
     * 调用方只在 recordAbnormalExit 返回 true（连挂 2 次）时调。
     */
    private fun restoreConfigSnapshot() {
        val snapshot = File(EnginePaths.statusFile(this).parentFile, "config-snapshot.json")
        if (!snapshot.isFile) return
        val target = File(EnginePaths.homeDir(this), ".zcode/v2/provider_config.json")
        runCatching {
            target.parentFile?.mkdirs()
            snapshot.copyTo(target, overwrite = true)
            Log.w(TAG, "restored provider_config.json from the health snapshot")
        }.onFailure { Log.w(TAG, "cannot restore the config snapshot", it) }
    }

    /** engine.log → .1 → .2 → .3，保留崩溃那一次的日志。 */
    private fun rotateLogs(): File {
        val dir = EnginePaths.logsDir(this)
        val current = EnginePaths.currentLog(this)
        File(dir, "engine.log.$KEEP_LOGS").delete()
        for (i in KEEP_LOGS - 1 downTo 1) {
            File(dir, "engine.log.$i").takeIf { it.exists() }?.renameTo(File(dir, "engine.log.${i + 1}"))
        }
        current.takeIf { it.exists() }?.renameTo(File(dir, "engine.log.1"))
        return current
    }

    /** Node 跑在独立线程里，没法优雅中断，停止引擎就是结束本进程。 */
    private fun shutdown() {
        destroyHeartbeat()
        stopSelf()
        Process.killProcess(Process.myPid())
    }

    private fun notification(): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            flags,
        )
        val stop = PendingIntent.getService(this, 1, Intent(this, EngineService::class.java).setAction(ACTION_STOP), flags)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_qcode)
            .setContentTitle(getString(R.string.engine_notification_title))
            .setContentText(getString(R.string.engine_notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .addAction(0, getString(R.string.engine_notification_stop), stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    /**
     * 用户从最近任务里划掉 App 时触发（系统因内存回收主进程时不触发）。视为「我关掉了」：
     * 停止引擎；系统回收主进程则不影响引擎，任务不中断。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.i(TAG, "task removed by user; stopping the engine")
        shutdown()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        destroyHeartbeat()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        if (started) Process.killProcess(Process.myPid())
        super.onDestroy()
    }

    companion object {
        private const val TAG = "EngineService"
        const val CHANNEL_ID = "engine"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.qcode.zcode.engine.STOP"
        /** 界面进程用它告诉引擎「现在有没有任务在跑」（见 [EXTRA_RUNNING]），引擎据此拿放唤醒锁。 */
        const val ACTION_KEEP_AWAKE = "com.qcode.zcode.engine.KEEP_AWAKE"
        const val EXTRA_RUNNING = "running"
        /** 心跳保活即时开关（AppModel.setHeartbeatKeepalive 在 Ready 时发来；没跑时下次启动读 prefs 生效）。 */
        const val ACTION_HEARTBEAT = "com.qcode.zcode.engine.HEARTBEAT"
        const val EXTRA_HEARTBEAT = "heartbeat"
        private const val KEEP_LOGS = 3
        /** 稳定运行超过这个时长就清零「连续异常退出」计数。 */
        private const val STABLE_RUN_MS = 60_000L
    }
}
