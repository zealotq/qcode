package com.qcode.zcode.engine

import android.content.Context
import android.os.SystemClock
import android.util.Log

/** 引擎的运行统计。两个进程都要读写，所以用最普通的 SharedPreferences。这里没有任何用户可见的设置。 */
object EnginePrefs {
    private const val TAG = "EnginePrefs"
    private const val FILE = "engine"
    private const val KEY_JITLESS = "jitless"
    private const val KEY_ABNORMAL_EXITS = "abnormal_exits"
    private const val KEY_FILE_SCOPE = "file_access_scope"
    private const val KEY_ROOT_ACCESS = "root_access_enabled"
    private const val KEY_ADB_DEBUG = "adb_debug_enabled"
    private const val KEY_ADB_PAIRED = "adb_paired"
    private const val KEY_ADB_DEVICES = "adb_devices"
    private const val KEY_ADB_SELF_DISCONNECTED = "adb_self_disconnected"
    private const val KEY_KEEP_ALIVE = "engine_keep_alive"
    private const val KEY_HEARTBEAT = "engine_heartbeat_keepalive"

    private const val BREAKER_COUNT = 2
    private const val BREAKER_WINDOW_MS = 10 * 60_000L

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * 兼容兜底（不是设置项，没有开关）：Node 没能稳定运行时给 V8 关掉即时编译（`--jitless`），
     * 用来绕开某些安卓版本上 JIT 引起的 SIGSEGV。更慢，WebAssembly 不可用。引擎连续异常退出后自动打开，
     * 之后每次启动都带着，直到用户清除 App 数据。
     */
    fun jitless(context: Context) = prefs(context).getBoolean(KEY_JITLESS, false)

    fun setJitless(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_JITLESS, value).apply()

    /**
     * 记录一次异常退出。短时间内连续 [BREAKER_COUNT] 次就自动打开兼容模式，返回 true。
     * 调用方只在 Node 没能稳定运行（不足稳定时长）时调用。
     */
    fun recordAbnormalExit(context: Context): Boolean {
        val p = prefs(context)
        val now = SystemClock.elapsedRealtime()
        val recent = p.getString(KEY_ABNORMAL_EXITS, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
            .filter { now - it < BREAKER_WINDOW_MS } + now
        p.edit().putString(KEY_ABNORMAL_EXITS, recent.joinToString(",")).apply()
        if (recent.size < BREAKER_COUNT || jitless(context)) return false
        setJitless(context, true)
        Log.w(TAG, "jitless mode enabled automatically after ${recent.size} abnormal exits")
        return true
    }

    fun clearAbnormalExits(context: Context) = prefs(context).edit().remove(KEY_ABNORMAL_EXITS).apply()

    /**
     * 文件访问范围（`docs/01` 第 41 条）：给了「所有文件访问」之后，ZCode 在工作区之外还能碰哪些文件。
     * [Downloads] 由引擎里的护栏（engine/file-guard.cjs）在每个智能体进程里强制执行；[Storage] 不装护栏。
     */
    fun fileAccessScope(context: Context): FileAccessScope = FileAccessScope.fromKey(prefs(context).getString(KEY_FILE_SCOPE, null))

    /**
     * 读引擎模块开关（清单见 [EngineModules]，key 与默认值都在清单里）。引擎启动时读它，
     * 所以换开关要重启引擎。
     */
    fun moduleEnabled(context: Context, switch: EngineModuleSwitch): Boolean =
        prefs(context).getBoolean(switch.prefsKey, switch.default)

    /** 同步写：引擎启动时马上要读到新的值。 */
    fun setModuleEnabled(context: Context, switch: EngineModuleSwitch, value: Boolean) {
        prefs(context).edit().putBoolean(switch.prefsKey, value).commit()
    }

    /**
     * 「设置 → 权限 → Root 权限」（用户 2026-12-07 要求）。开了之后智能体的命令可以经 `su` 提权执行，
     * 文件护栏对 su 包装的命令文本不再按范围拒绝（su 内层命令照常过命令底线）。引擎启动时读它，
     * 所以换开关要重启引擎。默认关：没 root 的设备上 su 不存在，开了也只是白装一道放行。
     */
    fun rootAccessEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ROOT_ACCESS, false)

    /** 同步写：引擎启动时马上要读到新的值。 */
    fun setRootAccessEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ROOT_ACCESS, value).commit()
    }

    /**
     * 「设置 → 权限 → ADB 自调试」（fix11b，用户 2026-12-08 拍板完全对齐 LADB）。开了之后 App 侧
     * 起一个 adb server 常驻（端口 5037，本 App 的子进程），智能体直接 `adb shell` 就能拿到
     * uid 2000 的 shell —— dumpsys、settings 这些测量口都开了。**不随引擎重启**：server 和引擎
     * 进程无关，开关由 AdbController 自己管理，关掉时 kill-server 把内存清出去。
     * 默认关：adb shell 是一条提权通道，不该默认开着。
     */
    fun adbDebugEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ADB_DEBUG, false)

    fun setAdbDebugEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ADB_DEBUG, value).commit()
    }

    /** ADB 自调试配对成功过没有（跨重启，决定开关打开时走人工配对还是全自动直连）。 */
    fun adbPaired(context: Context): Boolean = prefs(context).getBoolean(KEY_ADB_PAIRED, false)

    fun setAdbPaired(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ADB_PAIRED, value).commit()
    }

    /**
     * ADB 多设备（2026-12-12 教授要求）：配对过的外接设备清单，JSON `[{"host":"…","port":"…"}]`。
     * 存的是连接端口（无线调试页那个，开关会漂移——连不上时 [AdbController] 按 host 现查）。
     */
    fun adbDevices(context: Context): String = prefs(context).getString(KEY_ADB_DEVICES, "[]").orEmpty()

    fun setAdbDevices(context: Context, json: String) {
        prefs(context).edit().putString(KEY_ADB_DEVICES, json).commit()
    }

    /** 本机自连被用户手动断开过没有：断开只拆 transport（server 常驻），自连不再自动重连，直到用户点「连接」。 */
    fun adbSelfDisconnected(context: Context): Boolean = prefs(context).getBoolean(KEY_ADB_SELF_DISCONNECTED, false)

    fun setAdbSelfDisconnected(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ADB_SELF_DISCONNECTED, value).commit()
    }

    /**
     * 「设置 → 权限 → 引擎常驻」（DSH 范式，2026-12-11 r7 缺口 1）。默认**关**（按需，
     * 终审 O4 2026-12-15——目标设备是手机，闲置回收该是默认；此前照桌面现状默认开）：
     * 关掉后引擎按需运行——没有任务 5 分钟就停下来（[EngineController] 的 scheduleIdleShutdown），
     * 下一个任务或 App 拉起时再回来（冷启动 2.2-3.8s）。开着 = :engine 一直驻留。
     * 与 0003 的空闲回收（智能体/会话/插件进程）正交——这个开关管的是 :engine 本体。
     * **不重启引擎**：scheduleIdleShutdown 排程时读它。
     */
    fun keepAlive(context: Context): Boolean = prefs(context).getBoolean(KEY_KEEP_ALIVE, false)

    fun setKeepAlive(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEEP_ALIVE, value).commit()
    }

    /**
     * 心跳保活（OPlus Hans 冻结器对策，2026-12-15）：开着时 EngineService 拉心跳子进程（每 20s curl
     * generate_204），让 uid 的网络流量常新——Hans 只看 importance：有流量 → traffic → 挡冻。没有心跳，
     * 切后台/灭屏 44s~2.5min 冻掉 QCode 三进程（内嵌 sshd :8022 陪葬），唤醒只能点屏。
     * 详见 research-n5-heartbeat-assets.md。默认开。
     */
    fun heartbeatKeepalive(context: Context): Boolean = prefs(context).getBoolean(KEY_HEARTBEAT, true)

    fun setHeartbeatKeepalive(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_HEARTBEAT, value).commit()
    }

    /** 同步写：另一个进程（引擎）启动时马上要读到新的值。 */
    fun setFileAccessScope(context: Context, scope: FileAccessScope) {
        prefs(context).edit().putString(KEY_FILE_SCOPE, scope.key).commit()
    }
}

/** ZCode 在工作区之外能碰哪些文件。默认是范围小的那一档（用户 2026-12-04 定）。 */
enum class FileAccessScope(val key: String) {
    /** 只能读写工作区和 Download 文件夹。 */
    Downloads("downloads"),

    /** 整个存储都能读写。 */
    Storage("storage");

    companion object {
        fun fromKey(key: String?): FileAccessScope = entries.firstOrNull { it.key == key } ?: Downloads
    }
}
