package com.qcode.zcode.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.SystemClock
import android.system.Os
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.qcode.zcode.R
import com.qcode.zcode.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

sealed interface EngineState {
    /** 已请求启动，等待服务端开始监听。 */
    data object Starting : EngineState

    /** 服务端已就绪：回环地址、端口和访问令牌，界面用它连接。 */
    data class Ready(
        val host: String,
        val port: Int,
        val token: String,
        val version: String,
        /** 内置浏览器的桥（engine/browser-bridge.mjs）的端口和令牌；没有就是 0 和空串。 */
        val browserPort: Int = 0,
        val browserToken: String = "",
        /** 内置 Python 的桥（engine/python-bridge.mjs）的端口和令牌；没有就是 0 和空串。 */
        val pythonPort: Int = 0,
        val pythonToken: String = "",
        /** 模块降级状态（B 档）：安全模式激活时非 null，界面据此出横幅。 */
        val safeMode: SafeModeInfo? = null,
        /** 本次启动 start 失败的模块（status.failed，选了但没起来）：界面横幅提示重启重试。 */
        val failedModules: List<String> = emptyList(),
    ) : EngineState {
        val httpUrl: String get() = "http://$host:$port"
    }

    /** 引擎没在运行。[reason] 给用户看；[autoRestart] 为 true 表示控制器会按退避自动重启。 */
    data class Down(val reason: String?, val autoRestart: Boolean) : EngineState
}

/**
 * 模块降级状态（2026-12-09，statusFile 的 safeMode 字段）：[active] 为 true 时引擎只起了核心
 * 模块，其余的（[skipped]）这次没起；[lastCrashModule] 是上次崩掉被跳过的模块。
 * 非安全模式下 [skipped] 也可能非空（崩溃归因跳过了单个模块），界面据此出轻量提示。
 * 恢复 = 删 safe-mode.json 重启（[EngineController.clearSafeModeAndRestart]）。
 */
data class SafeModeInfo(
    val active: Boolean,
    val trailing: Int,
    val forced: Boolean,
    val skipped: List<String>,
    val lastCrashModule: String?,
)

/**
 * 界面进程里的引擎管理器：拉起 :engine 进程、等待服务端就绪、异常退出后按退避重启。
 *
 * 两个进程只通过文件交接：引擎入口在服务端开始监听后写 `run/engine-status.json`（地址、端口、令牌），
 * 进程结束时写 `logs/last-exit.txt`。对 :engine 只绑定不带 BIND_AUTO_CREATE —— 引擎崩溃后系统
 * 不会自己把服务重建起来（重建出来的进程里没有 Node），重启完全由这里掌握。
 */
class EngineController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<EngineState>(EngineState.Down(null, autoRestart = false))
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private var bound = false
    private var wantRunning = false
    private var startedAt = 0L
    private var pollJob: Job? = null
    private var restartJob: Job? = null
    private var idleJob: Job? = null
    private var failures = 0
    private var firstFailureAt = 0L

    /** 现在有没有任务在跑（AppModel 经 setTaskRunning 转告）——scheduleIdleShutdown 5 分钟后复核它。 */
    private var taskRunning = false

    // ── 心跳保活（:main 线程版，OPlus Hans 冻结器对策，2026-12-15）──────────────────
    // run-as 版能挡冻是因为子进程出自 adb shell 的 cgroup（不在 Hans 冻结名单）；EngineService 的
    // 子进程环（startHeartbeat）N5 真机实证挡不住——Hans cgroup.freeze 冻整棵 :engine 树（sshd 和
    // 环一起陪葬），环与父同 cgroup，流量断在冻里。:main 线程不同：Hans 冻前查 importance——线程
    // 每 20s 一次流量 → 冻决策时流量 ≤20s 新 → importance=traffic → 挡冻当场生效 → :main 不冻 →
    // 线程活 → 稳态。子进程环保留作双保险（挡 :engine 树自己）。详见 research-n5-heartbeat-assets.md。
    @Volatile
    private var heartbeatRunning = false
    private var heartbeatThread: Thread? = null

    init {
        startHeartbeatThread()
    }

    /** 幂等：:main 进程 init 拉一次 + setHeartbeat 开关。 */
    private fun startHeartbeatThread() {
        if (heartbeatRunning) return
        if (!EnginePrefs.heartbeatKeepalive(context)) {
            Log.i(TAG, "heartbeat thread: off (EnginePrefs)")
            return
        }
        heartbeatRunning = true
        heartbeatThread = Thread({
            while (heartbeatRunning) {
                runCatching {
                    // https 不是 http：cleartext 策略挡明文（base-config false，只放行 127.0.0.1/localhost
                    // 给 WebView）——v27 真机实证 "Cleartext HTTP traffic … not permitted" tick 全灭；
                    // TLS 不过 cleartext 检查，gstatic 可达性 curl 已证（204/113ms）。
                    val c = java.net.URL("https://connectivitycheck.gstatic.com/generate_204")
                        .openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 5_000
                    c.readTimeout = 5_000
                    c.responseCode
                    c.disconnect()
                }.onFailure { Log.d(TAG, "heartbeat tick: ${it.message}") }
                var left = 20_000
                while (heartbeatRunning && left > 0) {
                    runCatching { Thread.sleep(250) }
                    left -= 250
                }
            }
        }, "hb-keepalive").apply { isDaemon = true; start() }
        Log.i(TAG, "heartbeat thread started (:main, generate_204 every 20s)")
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit

        /** 只在 :engine 进程意外消失时被调用（正常 unbind 不会）。 */
        override fun onServiceDisconnected(name: ComponentName?) = onEngineLost()
    }

    /** 确保引擎在运行：已经在跑就直接报告就绪，否则拉起并等待。 */
    fun start() {
        wantRunning = true
        cancelIdleShutdown()
        restartJob?.cancel()
        if (_state.value is EngineState.Ready) return
        liveStatus()?.let { status ->
            Log.i(TAG, "engine already running on port ${status.port}")
            _state.value = status.ready()
            bind()
            return
        }
        // 孤儿引擎守卫（2026-12-08 W10a，学 Keva 的 EngineOrphanGuard）：status 文件里的 pid 还活着、
        // 但 liveStatus 没认它（端口/令牌对不上）——可能是上一次运行留下的孤儿引擎。杀之前四重验证
        // （isAlive + starttime + cmdline + owner uid），fail-closed：「宁可漏杀一个孤儿，不误杀一个陌生人」。
        reclaimOrphanEngine()
        _state.value = EngineState.Starting
        startedAt = SystemClock.elapsedRealtime()
        pollJob?.cancel()
        val intent = Intent(context, EngineService::class.java)
        runCatching { context.startForegroundService(intent) }
            .onFailure {
                Log.e(TAG, "startForegroundService failed", it)
                // AMS 对 force-stop 后立刻启动的 App 拒绝拉起前台服务（SecurityException:
                // "Unable to launch app … process is bad"）——force-stopped 标志在进程完全启动后几秒内清除。
                // 原来这里直接 Down(autoRestart=false)，要用户手动从启动器点一次才恢复（真机实测踩到）。
                // 改成按退避重试（复用 lost() 的退避 + 熔断），扛过 AMS 的几秒窗口。
                lost("引擎服务启动失败（${it.message}）")
            }
        watchStartup()
    }

    /** 用户主动停止：之后不再自动重启。 */
    fun stop() {
        wantRunning = false
        pollJob?.cancel()
        restartJob?.cancel()
        unbind()
        context.stopService(Intent(context, EngineService::class.java))
        _state.value = EngineState.Down(null, autoRestart = false)
    }

    /**
     * 恢复安全模式（B 档 App 侧横幅的「重启恢复」）：删掉 safe-mode.json 再重启引擎。
     * journal 尾部已经有 ready，重启后 trailing = 0，不会再自动进安全模式；
     * 如果导致进入安全模式的模块还在崩，引擎会再次记 crash 并跳过——如实反映，不掩盖。
     */
    fun clearSafeModeAndRestart() {
        runCatching { EnginePaths.safeModeFile(context).delete() }
            .onFailure { Log.w(TAG, "cannot delete safe-mode.json", it) }
        restart()
    }

    /**
     * 重启引擎（登出之后用；上游这时是重启整个 App）。先停掉，等旧进程退干净再拉起：
     * 停服务是异步的，马上启动的话会接上还没退的旧进程。
     */
    fun restart() {
        stop()
        _state.value = EngineState.Starting
        restartJob = scope.launch {
            val deadline = SystemClock.elapsedRealtime() + RESTART_WAIT_MS
            while (liveStatus() != null && SystemClock.elapsedRealtime() < deadline) delay(100)
            restartJob = null
            start()
        }
    }

    /**
     * 等 :engine 进程退干净（liveStatus 消失），最多 RESTART_WAIT_MS。给「引擎停着才安全写盘」的
     * 操作用——配置备份恢复在 stop 与 start 之间写回六存储（ConfigBackup.restore）。
     */
    suspend fun awaitStopped() {
        val deadline = SystemClock.elapsedRealtime() + RESTART_WAIT_MS
        while (liveStatus() != null && SystemClock.elapsedRealtime() < deadline) delay(100)
    }

    fun close() {
        wantRunning = false
        pollJob?.cancel()
        restartJob?.cancel()
        unbind()
        scope.cancel()
    }

    /**
     * 告诉引擎进程现在有没有任务在跑：有的话它拿着唤醒锁，设备不会睡着；都结束了就放开。
     * 引擎进程自己不知道任务状态（状态在界面进程这边），所以由这里转告。
     *
     * 同时充当闲置停止的 restart 钩子（DSH 范式，2026-12-11 r7 缺口 1）：任务进来（running=true）
     * 而引擎正被闲置停着 → start() 把它拉回来；任务都结束（running=false）→ scheduleIdleShutdown
     * （保活关着时 5 分钟后停）。唤醒锁转告只在 Ready 时发——否则 startService 会顺手把服务拉起来；
     * 调用方 AppModel 不再按 ready 门控（门挪进了这里）。
     */
    fun setTaskRunning(running: Boolean) {
        taskRunning = running
        if (running) {
            cancelIdleShutdown()
            if (_state.value !is EngineState.Ready) {
                Log.i(TAG, "a task is coming in while the engine is idle-stopped; bringing it up")
                start()
                return
            }
        }
        if (_state.value is EngineState.Ready) {
            runCatching {
                context.startService(
                    Intent(context, EngineService::class.java)
                        .setAction(EngineService.ACTION_KEEP_AWAKE)
                        .putExtra(EngineService.EXTRA_RUNNING, running),
                )
            }.onFailure { Log.w(TAG, "cannot tell the engine whether tasks are running", it) }
        }
        if (!running) scheduleIdleShutdown()
    }

    /**
     * 心跳保活即时开关（OPlus Hans 冻结器对策，2026-12-15）：:main 线程拉/停（主挡冻）+ Ready 时发
     * ACTION_HEARTBEAT 拉/停 :engine 子进程环（双保险）。引擎没跑时只动线程——AppModel 先写了 prefs。
     */
    fun setHeartbeat(enabled: Boolean) {
        if (enabled) {
            startHeartbeatThread()
        } else {
            heartbeatRunning = false
            heartbeatThread?.interrupt()
            heartbeatThread = null
            Log.i(TAG, "heartbeat thread stopped")
        }
        if (_state.value !is EngineState.Ready) return
        runCatching {
            context.startService(
                Intent(context, EngineService::class.java)
                    .setAction(EngineService.ACTION_HEARTBEAT)
                    .putExtra(EngineService.EXTRA_HEARTBEAT, enabled),
            )
        }.onFailure { Log.w(TAG, "cannot tell the engine to switch heartbeat", it) }
    }

    /** 没任务 5 分钟 → 停引擎（保活关着才排）。DSH 范式：引擎按需运行，下一个任务或 App 拉起时回来。 */
    private fun scheduleIdleShutdown() {
        if (EnginePrefs.keepAlive(context)) return
        cancelIdleShutdown()
        idleJob = scope.launch {
            delay(IDLE_SHUTDOWN_MS)
            idleJob = null
            if (!taskRunning) idleStop()
        }
    }

    private fun cancelIdleShutdown() {
        idleJob?.cancel()
        idleJob = null
    }

    private fun idleStop() {
        Log.i(TAG, "engine idle (no task for ${IDLE_SHUTDOWN_MS / 60_000} min, keep-alive off); stopping")
        stop()
    }

    /**
     * 长任务系统通知（2026-12-08 W5，学 DSH Mobile / pi-phone）：任务从「在跑」变成「都结束了」时发一条
     * 系统通知，锁屏也看得见——直接针对手机端「长任务状态同步不过来、进程断连失联」的痛点。
     * 调用方（AppModel）在 taskRunning 从 true 变 false 时调。
     */
    fun notifyTaskDone() {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (NotificationManagerCompat.from(context).areNotificationsEnabled() == false) return
            val channel = NotificationChannel(
                TASK_DONE_CHANNEL_ID,
                context.getString(R.string.task_done_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { setShowBadge(false) }
            manager.createNotificationChannel(channel)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                flags,
            )
            val notification = NotificationCompat.Builder(context, TASK_DONE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_qcode)
                .setContentTitle(context.getString(R.string.task_done_title))
                .setContentText(context.getString(R.string.task_done_text))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            manager.notify(TASK_DONE_NOTIFICATION_ID, notification)
        }.onFailure { Log.w(TAG, "cannot post the task-done notification", it) }
    }

    private fun watchStartup() {
        pollJob = scope.launch {
            val deadline = SystemClock.elapsedRealtime() + START_TIMEOUT_MS
            while (isActive) {
                liveStatus()?.let { status ->
                    // 双口径：app = startForegroundService 起的 elapsedRealtime；engine = main.mjs 从进程出生算的 readyMs。
                    // 差值是「startForegroundService → node 出生」的 App 侧开销。
                    Log.i(TAG, "engine ready on port ${status.port} after ${SystemClock.elapsedRealtime() - startedAt} ms (app) / ${status.readyMs} ms (engine birth→ready)")
                    _state.value = status.ready()
                    bind()
                    return@launch
                }
                exitRecordSince(startedAt)?.let { exit ->
                    Log.w(TAG, "engine exited during startup: $exit")
                    lost("引擎启动时退出（代码 ${exit.code}）")
                    return@launch
                }
                if (SystemClock.elapsedRealtime() > deadline) {
                    Log.w(TAG, "engine did not become ready in ${START_TIMEOUT_MS} ms")
                    unbind()
                    context.stopService(Intent(context, EngineService::class.java))
                    lost("引擎启动超时")
                    return@launch
                }
                delay(POLL_MS)
            }
        }
    }

    private fun onEngineLost() {
        unbind()
        if (!wantRunning) return
        val exit = exitRecordSince(startedAt)
        lost(if (exit != null) "引擎已退出（代码 ${exit.code}）" else "引擎进程已结束")
    }

    /** 记一次失败并按退避安排重启；短时间内失败太多次就停下，等用户手动操作。 */
    private fun lost(reason: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - firstFailureAt > BREAKER_WINDOW_MS) {
            failures = 0
            firstFailureAt = now
        }
        failures++
        if (failures > BREAKER_COUNT) {
            Log.w(TAG, "engine failed $failures times; not restarting automatically")
            _state.value = EngineState.Down(reason, autoRestart = false)
            return
        }
        _state.value = EngineState.Down(reason, autoRestart = true)
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(1_000L shl (failures - 1))
            if (wantRunning) start()
        }
    }

    private fun bind() {
        if (bound) return
        // BIND_IMPORTANT：引擎崩溃时界面进程立刻得到通知，同时提高引擎进程的优先级。
        bound = context.bindService(Intent(context, EngineService::class.java), connection, Context.BIND_IMPORTANT)
    }

    private fun unbind() {
        if (!bound) return
        runCatching { context.unbindService(connection) }
        bound = false
    }

    private data class Status(
        val host: String,
        val port: Int,
        val token: String,
        val version: String,
        val browserPort: Int = 0,
        val browserToken: String = "",
        val pythonPort: Int = 0,
        val pythonToken: String = "",
        val safeMode: SafeModeInfo? = null,
        val failed: List<String> = emptyList(),
        /** 引擎进程出生 → ready 的真耗时（main.mjs writeStatus 写，/proc 读不到为 0）。 */
        val readyMs: Long = 0,
    ) {
        fun ready() = EngineState.Ready(
            host, port, token, version,
            browserPort, browserToken, pythonPort, pythonToken,
            safeMode = safeMode,
            failedModules = failed,
        )
    }

    /** 读引擎写下的状态文件，并确认那个进程还活着（防止读到上一次运行的残留）。 */
    private fun liveStatus(): Status? {
        val file = EnginePaths.statusFile(context)
        if (!file.isFile) return null
        return runCatching {
            val json = JSONObject(file.readText())
            val pid = json.optInt("pid", -1)
            val port = json.optInt("port", -1)
            if (pid <= 0 || port <= 0) return null
            Os.kill(pid, 0)
            val bridge = json.optJSONObject("browserBridge")
            val python = json.optJSONObject("pythonBridge")
            val safeModeJson = json.optJSONObject("safeMode")
            // 不只在 active 时解析：非安全模式下 skipped/lastCrashModule 也有用（单模块崩溃跳过的提示）。
            val safeMode = safeModeJson?.let {
                SafeModeInfo(
                    active = it.optBoolean("active", false),
                    trailing = it.optInt("trailing", 0),
                    forced = it.optBoolean("forced", false),
                    skipped = it.optJSONArray("skipped")?.let { arr -> List(arr.length()) { i -> arr.optString(i) } } ?: emptyList(),
                    // 先判isNull：JSONObject 的 null 经 optString 会变成字符串 "null"（非空），曾让降级横幅常亮。
                    lastCrashModule = if (it.isNull("lastCrashModule")) null else it.optString("lastCrashModule").takeIf { s -> s.isNotEmpty() },
                )
            }
            val failed = json.optJSONArray("failed")?.let { arr -> List(arr.length()) { i -> arr.optString(i) } } ?: emptyList()
            Status(
                json.optString("host").ifBlank { "127.0.0.1" }, port, json.optString("token"), json.optString("version"),
                bridge?.optInt("port", 0) ?: 0, bridge?.optString("token").orEmpty(),
                python?.optInt("port", 0) ?: 0, python?.optString("token").orEmpty(),
                safeMode,
                failed,
                json.optLong("readyMs", 0),
            )
        }.getOrNull()
    }

    /**
     * 孤儿引擎守卫（2026-12-08 W10a，学 Keva 的 EngineOrphanGuard）。
     *
     * status 文件里的 pid 还活着、但 liveStatus 没认它（端口/令牌对不上）——可能是上一次运行留下的孤儿引擎
     * （App 被系统回收后引擎还活着，或 PID 被复用）。杀之前四重验证，**fail-closed**：任何一项读不到或对不上
     * 就不杀（「宁可漏杀一个孤儿，不误杀一个陌生人」）。
     *
     * 四重验证：① isAlive（kill(pid,0)）② starttime（/proc/<pid>/stat 第 23 字段，进程「出生时刻」，PID 复用必变）
     * ③ cmdline（exec 后不可变，须含 main.mjs）④ owner uid（/proc/<pid> 的 uid 须等于本 App 的 uid）。
     */
    private fun reclaimOrphanEngine() {
        val file = EnginePaths.statusFile(context)
        if (!file.isFile) return
        val pid = runCatching { JSONObject(file.readText()).optInt("pid", -1) }.getOrDefault(-1)
        if (pid <= 0) return
        if (!verifyEnginePid(pid)) return
        runCatching {
            Os.kill(pid, 15) // SIGTERM
            Log.w(TAG, "reclaimed an orphan engine (pid $pid)")
        }.onFailure { Log.w(TAG, "cannot reclaim the orphan engine (pid $pid)", it) }
    }

    /** 四重验证一个 pid 是不是「本 App 的引擎进程」。任何一项读不到或对不上都返回 false（fail-closed）。 */
    private fun verifyEnginePid(pid: Int): Boolean {
        // ① isAlive
        runCatching { Os.kill(pid, 0) }.onFailure { return false }
        // ② starttime（/proc/<pid>/stat 第 23 字段；comm 里可能有空格，从最后一个 ) 之后切，
        // index 20 = 23-3。终审 O2 2026-12-15：原来取 index 19 = 第 22 字段 realtime_priority（恒 0），只影响日志值）
        val stat = runCatching { java.io.File("/proc/$pid/stat").readText() }.getOrNull() ?: return false
        val afterComm = stat.substringAfterLast(')')
        val starttime = afterComm.trim().split(Regex("\\s+")).getOrNull(20)?.toLongOrNull() ?: return false
        // ③ cmdline（exec 后不可变，须含 main.mjs）
        val cmdline = runCatching { java.io.File("/proc/$pid/cmdline").readText() }.getOrNull() ?: return false
        if (!cmdline.contains("main.mjs")) return false
        // ④ owner uid（/proc/<pid>/status 的 Uid 行须等于本 App 的 uid）
        val status = runCatching { java.io.File("/proc/$pid/status").readText() }.getOrNull() ?: return false
        val ownerUid = status.lineSequence().firstOrNull { it.startsWith("Uid:") }
            ?.substringAfter(':')?.trim()?.split(Regex("\\s+"))?.getOrNull(0)?.toIntOrNull() ?: return false
        if (ownerUid != android.os.Process.myUid()) return false
        Log.i(TAG, "orphan engine verified (pid $pid, starttime $starttime)")
        return true
    }

    private data class ExitRecord(val time: Long, val code: Int)

    private fun exitRecordSince(sinceElapsed: Long): ExitRecord? {
        val file = File(EnginePaths.logsDir(context), "last-exit.txt")
        if (!file.isFile) return null
        return runCatching {
            val fields = file.readLines().mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            val time = fields["time"]?.toLongOrNull() ?: return null
            // startedAt 是 elapsedRealtime 时钟，记录里是墙钟；用文件修改时间近似比较。
            if (file.lastModified() < System.currentTimeMillis() - (SystemClock.elapsedRealtime() - sinceElapsed) - 2_000) return null
            ExitRecord(time, fields["code"]?.toIntOrNull() ?: -1)
        }.getOrNull()
    }

    companion object {
        private const val TAG = "EngineController"
        private const val POLL_MS = 200L
        private const val START_TIMEOUT_MS = 90_000L
        private const val RESTART_WAIT_MS = 10_000L
        private const val BREAKER_COUNT = 3
        private const val BREAKER_WINDOW_MS = 10 * 60_000L
        /** 闲置停止阈值：没任务这么久 → 停引擎（保活关着才停）。 */
        private const val IDLE_SHUTDOWN_MS = 5 * 60_000L
        /** 长任务完成通知（W5）。 */
        private const val TASK_DONE_CHANNEL_ID = "task_done"
        private const val TASK_DONE_NOTIFICATION_ID = 1002
    }
}
