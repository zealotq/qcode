package com.qcode.zcode.engine

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import android.Manifest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.PrintStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

/** 无线调试在 mDNS 上广播的服务类型（连接服务；配对服务是 _adb-tls-pairing._tcp，我们用手输端口）。 */
private const val SERVICE_TYPE = "_adb-tls-connect._tcp"

/**
 * 同机 ADB 自调试（fix11b，用户 2026-12-08 拍板「完全对齐 LADB，server 常驻，开关关闭时清理出内存」）。
 *
 * 机制照 LADB v2.6 源码（tytydraco/LADB 的 ADB.kt + DnsDiscover.kt）复刻，P26 实测我们的 adb
 * 1.0.41（Termux android-tools）server 模式完整可用（start-server 起 tcp:5037，无 --one-device 限制）：
 *
 *  - server 常驻：`adb start-server` fork 的 server 是本 App 的子进程，HOME 指到 files/home 让
 *    adbkey（$HOME/.android/adbkey，1.0.41 实测；不是老教程写的 ~/.adb）持久化——配对一次永久免密；开关打开期间一直活着，agent 直接 `adb shell` 就能用。
 *  - mDNS 自动发现连接端口：NsdManager 扫 `_adb-tls-connect._tcp`，无线调试每次开关端口都会漂移
 *    （系统的安全设计），扫描让漂移对用户透明。多服务按 txtRecord 的 expirationTime / 服务名序号
 *    竞选最新的（LADB 原逻辑）。
 *  - 配对：`adb pair <设备IP>:<端口>` + stdin 输 6 位码（37.0.0 用 localhost 会 protocol fault，必须设备 IP）；配对端口是一次性的（配对成功后再连它没用）。
 *  - 自提权闭环（LADB 精髓，ADB.kt:265）：连上拿到 shell(uid 2000) 后立刻 `pm grant` 自己
 *    WRITE_SECURE_SETTINGS——之后 App 自己就能开关无线调试（Settings.Global adb_wifi_enabled），
 *    端口漂移全自动处理，用户只在第一次配对时抄一次端口和码。
 *  - 自愈：server 死了（客户端命令异常退出）→ kill-server → 停 3 秒 → 重启重连（LADB
 *    waitForDeathAndReset 的协程版）。
 *
 * 开关关掉时 [stop] 会 cancel 全部协程并 `adb kill-server`，server 进程与内存彻底清理；
 * adbkey 保留，重新打开不用再配对。
 */
class AdbController(private val context: Context) {

    /** AdbController 的生命周期跟随开关，不跟随引擎重启（server 与引擎进程无关）。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val adbFile: File = File(context.filesDir, "bin/adb")
    private val homeDir: File = File(context.filesDir, "home")
    private val nsdManager get() = context.getSystemService(Context.NSD_SERVICE) as NsdManager

    private val secureSettingsGranted: Boolean
        get() = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    // ---- mDNS 发现（照 LADB DnsDiscover.kt） ----

    /** 扫到的最优连接端口；null = 还没扫到。 */
    @Volatile
    private var discoveredPort: Int? = null

    /** 有 resolve 还没跑完（LADB 用它让 start-server 之前的等待可判终态）。 */
    private val pendingResolves = AtomicBoolean(false)

    private var bestExpirationTime: Long? = null
    private var bestServiceName: String? = null

    /** 当前最优端口是否探活成功（R4-R6 ②：过期端口 connect 必败，活的优先于死的）。 */
    private var bestAlive: Boolean = false
    private val pendingServices = java.util.Collections.synchronizedList(ArrayList<NsdServiceInfo>())
    private var discoveryStarted = false

    // ---- 状态 ----

    private val _state = MutableStateFlow<AdbState>(AdbState.Idle)
    val state: StateFlow<AdbState> = _state.asStateFlow()

    /** 上一次配对失败了（fix11b 真机教训：失败静默回弹，用户以为按钮没反应）。配对开始/放弃时清掉。 */
    private val _pairFailed = MutableStateFlow(false)
    val pairFailed: StateFlow<Boolean> = _pairFailed.asStateFlow()

    private var runner: Job? = null

    /** 有没有配对成功过（记在 EnginePrefs，跨重启）。 */
    var pairedBefore: Boolean
        get() = EnginePrefs.adbPaired(context)
        private set(value) = EnginePrefs.setAdbPaired(context, value)

    // ---- 多设备（2026-12-12 教授要求：本机能断开 + 配对别的设备 + 设备列表） ----

    /** 配对过的外接设备清单（持久化在 EnginePrefs.adb_devices）。port 空 = 还没查到连接端口（mDNS 现查）。 */
    private val _savedDevices = MutableStateFlow(readSavedDevices())
    val savedDevices: StateFlow<List<AdbDevice>> = _savedDevices.asStateFlow()

    /** 每个 serial 的实时状态（`adb devices` 全行解析），watchServer 和每次设备操作后刷新。 */
    private val _liveStates = MutableStateFlow<Map<String, LiveState>>(emptyMap())
    val liveStates: StateFlow<Map<String, LiveState>> = _liveStates.asStateFlow()

    /** 本机自连被手动断开过：只拆 transport（server 常驻），自连不再自动重连，直到用户点「连接」。 */
    @Volatile
    var selfDisconnected: Boolean = EnginePrefs.adbSelfDisconnected(context)
        private set

    /** mDNS 扫到的所有服务：host → 连接端口（多设备连接用；本机的竞选逻辑照旧走 [discoveredPort]）。 */
    private val discoveredHosts = java.util.Collections.synchronizedMap(LinkedHashMap<String, Int>())

    /** 开关打开：拉起自愈主循环。已经开着就什么都不做。 */
    @Synchronized
    fun start() {
        if (runner?.isActive == true) return
        runner = scope.launch { runLoop() }
    }

    /** 开关关闭：停掉一切并 kill-server，把 server 的进程和内存彻底清出去。自提权的 WRITE_SECURE_SETTINGS 也连带 revoke。 */
    @Synchronized
    fun stop() {
        runner?.cancel()
        runner = null
        stopDiscovery()
        discoveredPort = null
        pendingResolves.set(false)
        // 权限最小化（fellow99 C11 纪律，r8 缺口 7）：自调试开关关掉时连带 revoke 自提权的
        // WRITE_SECURE_SETTINGS——放在 kill-server 之前（server 还活着才能跑 shell）；下次打开
        // grantSelf 会重新 grant（配对内多一次 shell 调用，零用户操作）。自调试关 → 权限也关。
        if (secureSettingsGranted) {
            waitForExit(runAdb(listOf("shell", "pm", "revoke", context.packageName, "android.permission.WRITE_SECURE_SETTINGS")), 15)
        }
        waitForExit(runAdb(listOf("kill-server")), 3)
        _state.value = AdbState.Idle
    }

    /**
     * 用户在配对框里点了「配对」：端口 + 6 位码。结果从 [state] 流出去（WaitingPair → Starting → …）。
     * [host] 是目标设备：null = 本机（[adbHost]）；配对的别的设备 = 对方 IP（2026-12-12 多设备）——
     * 配成功后进持久化清单，主循环负责连上它。
     */
    fun pair(host: String? = null, port: String, code: String) {
        // 配对任务也占 runner 的位：开关关闭时 stop() cancel 的就是它，不会在关掉后还把 server 拉起来。
        runner?.cancel()
        _pairFailed.value = false
        runner = scope.launch {
            _state.value = AdbState.Pairing
            val ok = pairInternal(host, port, code)
            if (ok) {
                pairedBefore = true
                if (host != null) {
                    val list = _savedDevices.value.toMutableList()
                    if (list.none { it.host == host }) list.add(AdbDevice(host, ""))
                    saveDevices(list)
                    _savedDevices.value = list
                }
                // 配对后 server 里的授权缓存要清一下才干净（LADB pair 成功后同样 kill-server 再重来）。
                waitForExit(runAdb(listOf("kill-server")), 3)
                start()
            } else {
                _pairFailed.value = true
                _state.value = AdbState.WaitingPair
            }
        }
    }

    /** 放弃配对（关掉配对框且不想再试）：回到未连接的空闲提示态。 */
    fun dismissPairing() {
        _pairFailed.value = false
        if (_state.value is AdbState.WaitingPair) _state.value = AdbState.Idle
    }

    // ---- 主循环（对齐 LADB initServer + waitForDeathAndReset） ----

    private suspend fun runLoop() {
        while (currentCoroutineContext().isActive) {
            // 外接设备：每轮先把清单里 NONE 的重连上（本机断开期间 server 也得活着给它们用）。
            reconnectSavedDevices()
            val connected = if (selfDisconnected) {
                // 本机断开着：不自连，server 的看护交给下面的 else 分支（5 秒一轮，死了下轮 start-server 拉回）。
                _state.value = AdbState.Idle
                false
            } else bringUp()
            if (connected) {
                // Connected 后只看护 server 死活 + 外接设备（agent 在用的时候 server 不该悄悄没了）。
                watchServer()
            } else when (_state.value) {
                // 等用户在配对框里动作；pair() 成功会 cancel 本协程重开。返回而不是空转。
                // （2026-12-09 真机教训：状态会一直停在这里，UI 拿它当弹框依据就成了
                // 「每次进权限页都自动弹配对框」——弹框已改为 UI 动作驱动，这里保持返回。）
                is AdbState.WaitingPair -> return
                // 其余（WaitingApproval=连上了等屏幕上的「允许」、Failed=无线调试没开等、Idle=本机断开着）：
                // 停 5 秒重探。WaitingApproval 原来也 return——用户后来在屏幕上点了「允许」，
                // 状态也永远不会变 Connected（只能重启 App），2026-12-09 修。
                else -> delay(5_000)
            }
        }
    }

    /** 一次「server 起来 + 发现端口 + 连上」的完整尝试（本机自连）。 */
    private suspend fun bringUp(): Boolean {
        _state.value = AdbState.Starting
        if (!adbFile.exists()) {
            _state.value = AdbState.Failed("adb 二进制缺失（files/bin/adb 不存在），请反馈")
            return false
        }

        // server 常驻：起来就不动它（LADB 同款：start-server 只在 bringUp 时调用）。
        waitForExit(runAdb(listOf("start-server")), 30)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            _state.value = AdbState.Failed("同机自调试需要 Android 11+ 的无线调试")
            return false
        }

        // 没配对过且没拿到 WRITE_SECURE_SETTINGS：只能走人工配对（第一次必然如此）。
        if (!pairedBefore && !secureSettingsGranted) {
            _state.value = AdbState.WaitingPair
            return false
        }

        // 拿到过 WRITE_SECURE_SETTINGS：全自动。无线调试可能被用户/系统关了——直接开（LADB cycleWirelessDebugging）。
        if (secureSettingsGranted && !wirelessDebuggingEnabled()) {
            enableWirelessDebugging()
        }

        // mDNS 发现连接端口（无线调试开着才会广播）。
        val port = discoverPort() ?: run {
            if (!wirelessDebuggingEnabled()) {
                if (!pairedBefore) {
                    _state.value = AdbState.WaitingPair
                } else {
                    _state.value = AdbState.Failed("无线调试没开着：设置 → 开发者选项 → 无线调试，打开后自动重连")
                }
                return false
            }
            // 扫不到端口（厂商 ROM 的 mDNS 有时不广播）：降级为等用户手抄端口。
            _state.value = AdbState.WaitingPair
            return false
        }

        _state.value = AdbState.Connecting
        // connect 枚举候选地址（fix18）：connect 的 IP 随 tailscale 开关/默认路由动态变化
        // （tailscale 抢默认路由后 adbd 连接端口绑 tailscale IP，关掉又回 wlan/loopback），写死会错；
        // 逐个试，第一个 device/unauthorized 即停，全试完才是失败。
        return when (connectAny(port)) {
            DeviceState.DEVICE -> {
                grantSelf()
                _state.value = AdbState.Connected
                true
            }
            DeviceState.UNAUTHORIZED -> {
                _state.value = AdbState.WaitingApproval
                false
            }
            DeviceState.NONE -> {
                _state.value = AdbState.Failed("连接失败：无线调试的连接端口/IP 可能已变，请到系统「无线调试」页确认后稍等自动重试")
                false
            }
        }
    }

    /**
     * server 看护：每 10 秒跑一次轻量探活 + 外接设备重连。server 死了（LADB waitForDeathAndReset
     * 场景）→ kill-server 清干净 → 停 3 秒 → 回主循环重连。本机断开着时不拆 server（外接设备还在用）。
     */
    private suspend fun watchServer() {
        while (currentCoroutineContext().isActive) {
            delay(10_000)
            reconnectSavedDevices()
            if (deviceLineState() == DeviceState.NONE) {
                waitForExit(runAdb(listOf("kill-server")), 3)
                delay(3_000)
                break // 回 runLoop 的 bringUp
            }
        }
    }

    // ---- 配对（对齐 LADB ADB.pair） ----

    private fun pairInternal(host: String?, port: String, code: String): Boolean {
        val pairProcess = runAdb(listOf("pair", "${host ?: adbHost()}:$port"))
        // adb pair 会提示输码，等它起完再写（LADB sleep 5s 的对齐做法）。
        Thread.sleep(5_000)
        PrintStream(pairProcess.outputStream).apply {
            println(code)
            flush()
        }
        pairProcess.let { waitForExit(it, 10) }
        return pairProcess.exitValue() == 0
    }

    /**
     * 自提权闭环（LADB ADB.kt:265）：shell(uid 2000) 里把自己抬成能写系统设置——之后无线调试
     * 的开、关、cycle 全自动。grant 幂等，连上后每次都发一次无害。
     *
     * R4-R6 ①（照 Shizuku AdbDialogFragment / adb-auto-enable）：grant 成功后把授权闲置过期时间
     * 设成 0（永不过期）。Android 14+ 的无线调试授权默认闲置一段时间自动失效，失效后已配对的连接
     * 会被踢掉、又要用户重新点「允许」；设 0 防这个。需要 WRITE_SECURE_SETTINGS（刚 grant 的就有），
     * 写失败（个别 ROM 拦）只吞掉，不影响主流程。
     */
    private fun grantSelf() {
        waitForExit(runAdb(listOf("shell", "pm", "grant", context.packageName, "android.permission.WRITE_SECURE_SETTINGS")), 15)
        runCatching {
            Settings.Global.putLong(context.contentResolver, "adb_allowed_connection_time", 0L)
        }
    }

    // ---- 无线调试开关（有 WRITE_SECURE_SETTINGS 才会走到；照 LADB cycleWirelessDebugging） ----

    private fun wirelessDebuggingEnabled(): Boolean = try {
        Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1
    } catch (_: Exception) {
        false
    }

    /**
     * 直接打开无线调试。LADB 的经验：刚开的第一次广播的端口无效，要关→开 cycle 一次才广播有效端口——
     * 这里按它同款做一轮完整 cycle（开→关→开，间隔 3 秒）。
     */
    private suspend fun enableWirelessDebugging() {
        fun put(enabled: Boolean) {
            Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", if (enabled) 1 else 0)
        }
        put(false); delay(3_000)
        put(true); delay(3_000)
        put(false); delay(3_000)
        put(true); delay(3_000)
    }

    // ---- mDNS（照 LADB DnsDiscover.kt） ----

    /**
     * 扫描并等 resolve 收敛：最多 10 秒；扫到端口返回，超时/无结果返回 null。
     * 扫描只在 bringUp 期间短暂进行，连上或超时即停（不常驻监听，对齐内存纪律）。
     */
    private suspend fun discoverPort(): Int? {
        discoveredPort = null
        bestExpirationTime = null
        bestServiceName = null
        bestAlive = false
        pendingServices.clear()
        startDiscovery()
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (!pendingResolves.get() && discoveredPort != null) break
            delay(500)
        }
        stopDiscovery()
        return discoveredPort
    }

    @SuppressLint("NewApi")
    private fun startDiscovery() {
        if (discoveryStarted) return
        discoveryStarted = true
        try {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)        } catch (_: Exception) {
            discoveryStarted = false
        }
    }

    private fun stopDiscovery() {
        if (!discoveryStarted) return
        try {
            nsdManager.stopServiceDiscovery(discoveryListener)
        } catch (_: Exception) {
        }
        discoveryStarted = false
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String) {}
        override fun onDiscoveryStopped(serviceType: String) {}
        override fun onServiceLost(serviceInfo: NsdServiceInfo) {}

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            discoveryStarted = false
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            discoveryStarted = false
        }

        override fun onServiceFound(service: NsdServiceInfo) {
            pendingServices.add(service)
            pendingResolves.set(true)
            resolveService(service)
        }
    }

    private fun resolveService(service: NsdServiceInfo) {
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                // LADB：resolve 并发上限撞了（FAILURE_ALREADY_ACTIVE）就重排，直到解出来。
                if (errorCode == NsdManager.FAILURE_ALREADY_ACTIVE) {
                    resolveService(info)
                    return
                }
                pendingServices.removeAll { it.serviceName == info.serviceName }
                if (pendingServices.isEmpty()) pendingResolves.set(false)
            }

            override fun onServiceResolved(info: NsdServiceInfo) {
                handleResolved(info)
                pendingServices.removeAll { it.serviceName == info.serviceName }
                if (pendingServices.isEmpty()) pendingResolves.set(false)
            }
        }
        try {
            nsdManager.resolveService(service, listener)
        } catch (_: Exception) {
            pendingServices.removeAll { it.serviceName == service.serviceName }
            if (pendingServices.isEmpty()) pendingResolves.set(false)
        }
    }

    /** 解析出一个服务：跟当前最优比新旧，新的留下（LADB updateIfNewest）。 */
    private fun handleResolved(info: NsdServiceInfo) {
        val port = info.port
        if (port == 0) return
        val expirationTime = parseExpirationTime(info)
        val serviceName = info.serviceName ?: return
        // R4-R6 ②（端口活性探针，照 Shizuku AdbMdns.isPortAvailable）：无线调试每次开关端口都漂移，
        // mDNS 可能同时报新旧端口，过期端口 connect 必败。探活——TCP connect 候选 host:port，活的才参与竞选。
        // 这正好补上 parseExpirationTime 在 ColorOS 上恒 null（txtRecord 值是 byte[]、toString 显示 [B@hash）
        // 退化成「比服务名序号、而服务名都是 ADB(-1) → 后 resolve 覆盖前者 → 新旧端口并存时选错」的坑。
        val alive = isPortAlive(info.host, port)

        // 多设备（2026-12-12）：活的服务都记进 host → 端口（外接设备的连接端口从这里查；
        // 本机的竞选逻辑不变，照走 discoveredPort）。
        if (alive) info.host?.hostAddress?.let { h -> discoveredHosts[h] = port }

        fun update() {
            discoveredPort = port
            bestExpirationTime = expirationTime
            bestServiceName = serviceName
            bestAlive = alive
        }

        if (discoveredPort == null) return update()

        // 活的优先于死的（过期端口直接出局）；都活或都死再比 expirationTime / 服务名序号。
        if (alive != bestAlive) {
            if (alive) update()
            return
        }

        if (expirationTime != null) {
            val best = bestExpirationTime
            if (best == null || expirationTime > best) update()
            return
        }

        // 没有 expirationTime 就比服务名序号（"ADB (3)" > "ADB (2)" > "ADB"）。
        val candidate = highestNumbered(serviceName)
        val best = highestNumbered(bestServiceName ?: "")
        if (candidate > best || (candidate == -1 && best == -1)) update()
    }

    private fun highestNumbered(name: String): Int =
        Regex("""\((\d+)\)""").find(name)?.groupValues?.get(1)?.toIntOrNull() ?: -1

    /**
     * 端口活性探针：TCP connect 候选 host:port（400ms 超时），连得上 = 服务真在监听 = 活端口。
     * host 取 mDNS 服务报的地址（同机自调试时就是设备自己的 wlan/tailscale IP）。探活失败/超时按死处理。
     */
    private fun isPortAlive(host: java.net.InetAddress?, port: Int): Boolean {
        if (host == null || port == 0) return false
        return try {
            java.net.Socket().use { it.connect(java.net.InetSocketAddress(host, port), 400); true }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 无线调试的 mDNS txtRecord 里带过期时间，越新越可信（LADB parseExpirationTime）。
     * R4-R6 ②：直接读 txtRecord 属性（getAttributes() 取 byte[] 再解码），不再从 toString() 正则抠——
     * toString() 里是 `expirationTime=[B@hash`（byte[] 的 toString），冒号正则恒匹配不到。
     * 解不出来（个别 ROM 不带这个键）返回 null，由 [handleResolved] 的活性探针 + 服务名序号兜底。
     */
    private fun parseExpirationTime(info: NsdServiceInfo): Long? = try {
        val raw = info.attributes["expirationTime"] ?: return null
        val s = String(raw, Charsets.UTF_8).trim()
        if (s.isEmpty()) return null
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        format.parse(s)?.time
    } catch (_: Exception) {
        null
    }

    // ---- adb 子进程与状态读取 ----

    /** 跑一条 adb 命令。不重定向输出（要看输出的地方自己读流），环境与引擎一致。 */
    private fun runAdb(args: List<String>): Process = ProcessBuilder(mutableListOf<String>().apply {
        add(adbFile.absolutePath)
        addAll(args)
    }).apply {
        directory(homeDir)
        environment()["HOME"] = homeDir.absolutePath // adbkey 落 $HOME/.android/adbkey（1.0.41 实测，非老教程写的 ~/.adb）
        environment()["TMPDIR"] = context.cacheDir.absolutePath
        // 关键（fix17）：adb 是 nativeLibraryDir 里的 libzcode-adb.so，依赖 libabsl_* 等库，而它的 RUNPATH
        // 指向不存在的 Termux 前缀。App 进程本身没有 LD_LIBRARY_PATH，不设的话 adb 一跑就
        // CANNOT LINK EXECUTABLE (libabsl_log_internal_message.so not found)。必须和引擎其他工具
        // （EngineEnv 给 ls/git/ssh 设的）一样，把 LD_LIBRARY_PATH 指到 nativeLibraryDir。
        environment()["LD_LIBRARY_PATH"] = context.applicationInfo.nativeLibraryDir
    }.start()

    /**
     * 设备实际 IPv4（同机配对用）。adbd 只监听 WiFi 接口（tailscale issue #1990 官方确认：
     * Android adb only listens on the Wifi IP）。tailscale 会抢默认路由，让 ColorOS 把 100.x
     * 虚拟 IP 当「设备 IP」显示在无线调试页，但 adbd 根本不绑它——所以必须优先取 wlan 接口，
     * 排除 tailscale0/tun/dummy 等虚拟网卡。拿不到 wlan（有线/平板）再取其它非虚拟接口。
     */
    private fun deviceIp(): String? = try {
        val ifaces = java.util.Collections.list(NetworkInterface.getNetworkInterfaces() ?: return null)
        fun ipOf(iface: NetworkInterface): String? =
            iface.interfaceAddresses.asSequence()
                .map { it.address }.filterNotNull()
                .filterIsInstance<Inet4Address>()
                .filterNot { it.isLoopbackAddress || it.isLinkLocalAddress }
                .map { it.hostAddress }
                .firstOrNull()

        val wifi = ifaces.asSequence()
            .filter { it.isUp && !it.isLoopback && it.name.startsWith("wlan", ignoreCase = true) }
            .mapNotNull { ipOf(it) }
            .firstOrNull()
        if (wifi != null) return wifi

        ifaces.asSequence()
            .filter { it.isUp && !it.isLoopback }
            .filterNot { it.name.startsWith("tailscale", ignoreCase = true) || it.name.startsWith("tun", ignoreCase = true) || it.name.startsWith("dummy", ignoreCase = true) }
            .mapNotNull { ipOf(it) }
            .firstOrNull()
    } catch (_: Exception) { null }

    /** pair 的目标主机：配对端口绑在 wlan IP（fix16 实测），拿不到回退 localhost。connect 不走这里（见 [connectHosts]）。 */
    private fun adbHost(): String = deviceIp() ?: "localhost"

    /**
     * connect 的候选地址（fix18）：connect 端口绑哪个 IP 随 tailscale 开关/默认路由动态变化，
     * 写死会错。返回去重后的有序列表：wlan 优先，其余 up 非 loopback 接口（含 tailscale 等虚拟网卡）
     * 其后，最后 127.0.0.1 兜底（同机自连标准做法，Shizuku/Termux 社区验证）。
     */
    private fun connectHosts(): List<String> {
        val hosts = LinkedHashSet<String>()
        try {
            val ifaces = java.util.Collections.list(NetworkInterface.getNetworkInterfaces())
            fun ipOf(iface: NetworkInterface): String? =
                iface.interfaceAddresses.asSequence()
                    .map { it.address }.filterNotNull()
                    .filterIsInstance<Inet4Address>()
                    .filterNot { it.isLoopbackAddress || it.isLinkLocalAddress }
                    .map { it.hostAddress }
                    .firstOrNull()

            val up = ifaces.asSequence().filter { it.isUp && !it.isLoopback }.toList()
            up.filter { it.name.startsWith("wlan", ignoreCase = true) }.forEach { ipOf(it)?.let(hosts::add) }
            up.forEach { ipOf(it)?.let(hosts::add) }
        } catch (_: Exception) { }
        hosts.add("127.0.0.1")
        return hosts.toList()
    }

    /** 枚举候选地址逐个 connect：第一个 device/unauthorized 就返回，全试完 NONE。查的是这个 serial 自己的行（多设备下别的设备活着不算）。 */
    private fun connectAny(port: Int): DeviceState {
        for (host in connectHosts()) {
            val p = runAdb(listOf("connect", "$host:$port"))
            if (!waitForExit(p, 15)) continue
            return when (lineState("$host:$port")) {
                LiveState.CONNECTED -> DeviceState.DEVICE
                LiveState.UNAUTHORIZED -> DeviceState.UNAUTHORIZED
                else -> continue
            }
        }
        return DeviceState.NONE
    }

    private enum class DeviceState { DEVICE, UNAUTHORIZED, NONE }

    /**
     * 等子进程在超时内退出；超时就强杀掉再等干净。返回 true = 正常退出（之后读 exitValue 才安全）。
     * 所有「超时后还要读 exitValue()」的地方都必须走它——waitFor(timeout) 超时后进程还活着，
     * 直接读 exitValue() 会抛 IllegalThreadStateException，毁掉看护协程。
     */
    private fun waitForExit(process: Process, timeoutSeconds: Long): Boolean {
        if (process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) return true
        process.destroyForcibly()
        process.waitFor()
        return false
    }

    /** 解析 `adb devices`：所有设备行里最好的状态（有一条活着 server 就活着）。server 没响应/挂了按 NONE 处理。 */
    private fun deviceLineState(): DeviceState {
        val states = lineStates()
        return when {
            states.values.any { it == LiveState.CONNECTED } -> DeviceState.DEVICE
            states.values.any { it == LiveState.UNAUTHORIZED } -> DeviceState.UNAUTHORIZED
            else -> DeviceState.NONE
        }
    }

    // ---- 多设备操作（2026-12-12 教授要求） ----

    /** `adb devices` 全行解析：serial → 状态。 */
    private fun lineStates(): Map<String, LiveState> {
        // 符号链接重建窗口的护栏（照 bringUp 的 exists 检查）：files/bin/adb 是软链、指 nativeLibraryDir
        // 的 libzcode-adb.so，重装 App 后 codePath 变了、链接悬空几秒——runLoop 第一轮 reconnectSavedDevices
        // 比 EngineInstaller 重建链接先到的话，ProcessBuilder.start 抛 IOException 一路没人接，
        // 直接 FATAL 整个 :main（2026-12-13 N5 v7 两次安装各崩一次：17:11:01 + 19:21:20，
        // crash buffer 同款栈 runAdb:518 ← lineStates:619 ← reconnectSavedDevices:643 ← runLoop:187）。
        if (!adbFile.exists()) return emptyMap()
        val probe = runAdb(listOf("devices"))
        if (!waitForExit(probe, 15)) return emptyMap()
        if (probe.exitValue() != 0) return emptyMap()
        val out = probe.inputStream.bufferedReader().use { it.readText() }
        val map = LinkedHashMap<String, LiveState>()
        for (line in out.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size < 2 || parts[0].isBlank()) continue
            map[parts[0]] = when {
                parts[1].contains("device") -> LiveState.CONNECTED
                parts[1].contains("unauthorized") -> LiveState.UNAUTHORIZED
                parts[1].contains("offline") -> LiveState.OFFLINE
                else -> LiveState.ABSENT
            }
        }
        return map
    }

    private fun refreshLiveStates() {
        _liveStates.value = lineStates()
    }

    /** 清单里 NONE/没见过的重连上（runLoop 和 watchServer 每轮都调）。端口空的先 mDNS 现查。 */
    private suspend fun reconnectSavedDevices() {
        // 同 lineStates 的护栏：adb 二进制缺失窗口里整轮跳过（lookupPortForHost/connectHostLocked
        // 也都走 runAdb，一个 exists 检查把这条路径全保住）。
        if (!adbFile.exists()) return
        val states = lineStates()
        for (device in _savedDevices.value) {
            if (device.port.isBlank()) {
                val port = lookupPortForHost(device.host) ?: continue
                rememberPort(device.host, port)
                connectHostLocked(device.host, port)
            } else if (states["${device.host}:${device.port}"] !in listOf(LiveState.CONNECTED, LiveState.UNAUTHORIZED)) {
                connectHostLocked(device.host, device.port)
            }
        }
        refreshLiveStates()
    }

    /** 连一台外接设备（UI 的「连接」按钮 / 配对成功后主循环也会连）。 */
    suspend fun connectDevice(device: AdbDevice): LiveState {
        val port = device.port.ifBlank { lookupPortForHost(device.host) } ?: return LiveState.ABSENT
        rememberPort(device.host, port)
        return connectHostLocked(device.host, port)
    }

    /** 断开一台外接设备：只拆 transport，server 常驻。 */
    fun disconnectDevice(device: AdbDevice) {
        for (serial in lineStates().keys) {
            if (serial.substringBeforeLast(':', "") == device.host) {
                waitForExit(runAdb(listOf("disconnect", serial)), 5)
            }
        }
        refreshLiveStates()
    }

    /** 删掉一台（断开 + 出清单）。 */
    fun removeDevice(device: AdbDevice) {
        disconnectDevice(device)
        val list = _savedDevices.value.filterNot { it.host == device.host }
        saveDevices(list)
        _savedDevices.value = list
    }

    private fun connectHostLocked(host: String, port: String): LiveState {
        waitForExit(runAdb(listOf("connect", "$host:$port")), 15)
        val st = lineState("$host:$port")
        refreshLiveStates()
        return st
    }

    private fun lineState(serial: String): LiveState = lineStates()[serial] ?: LiveState.ABSENT

    private fun rememberPort(host: String, port: String) {
        val list = _savedDevices.value.map { if (it.host == host) it.copy(port = port) else it }
        saveDevices(list)
        _savedDevices.value = list
    }

    /** mDNS 现查一个 host 的连接端口：最多扫 10 秒（和 [discoverPort] 同窗），查不到 null。 */
    private suspend fun lookupPortForHost(host: String): String? {
        discoveredHosts[host]?.let { return it.toString() }
        startDiscovery()
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            discoveredHosts[host]?.let { p ->
                stopDiscovery()
                return p.toString()
            }
            delay(500)
        }
        stopDiscovery()
        return null
    }

    /** 本机自连断开：拆掉本机的 transport（server 常驻），标志落盘，runLoop 不再自动重连。 */
    fun disconnectSelf() {
        selfDisconnected = true
        EnginePrefs.setAdbSelfDisconnected(context, true)
        val hosts = connectHosts().toSet()
        for (serial in lineStates().keys) {
            if (serial.substringBeforeLast(':', "") in hosts) {
                waitForExit(runAdb(listOf("disconnect", serial)), 5)
            }
        }
        _state.value = AdbState.Disconnected
        refreshLiveStates()
    }

    /** 本机自连重连：清标志，主循环回来（bringUp 照旧发现端口 + connectAny）。 */
    fun connectSelf() {
        selfDisconnected = false
        EnginePrefs.setAdbSelfDisconnected(context, false)
        start()
    }

    private fun readSavedDevices(): List<AdbDevice> = try {
        val arr = JSONArray(EnginePrefs.adbDevices(context))
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val host = o.optString("host")
            if (host.isBlank()) null else AdbDevice(host, o.optString("port"))
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun saveDevices(list: List<AdbDevice>) {
        val arr = JSONArray()
        for (d in list) arr.put(JSONObject().put("host", d.host).put("port", d.port))
        EnginePrefs.setAdbDevices(context, arr.toString())
    }
}

/** 配对过的外接设备（持久化在 EnginePrefs.adb_devices）。port 空 = 连接端口还没查到。 */
data class AdbDevice(val host: String, val port: String)

/** 一台设备在 `adb devices` 里的实时状态。 */
enum class LiveState { CONNECTED, UNAUTHORIZED, OFFLINE, ABSENT }

/** ADB 自调试的状态（UI 和 SKILL 都按它出提示）。 */
sealed interface AdbState {
    /** 开关关着 / 干净待机。 */
    data object Idle : AdbState

    /** server 起来了，正在发现端口和连接。 */
    data object Starting : AdbState

    /** 正在配对（用户点了配对按钮之后）。 */
    data object Pairing : AdbState

    /** 端口已发现，正在 connect。 */
    data object Connecting : AdbState

    /** 没配对过（或端口扫不到）：等用户在配对框里输端口 + 6 位码。 */
    data object WaitingPair : AdbState

    /** 连上了但系统还没授权：等用户在屏幕的「允许无线调试」上点允许。 */
    data object WaitingApproval : AdbState

    /** 全通：server 常驻、shell(uid 2000) 可用。 */
    data object Connected : AdbState

    /** 本机自连被用户断开了（server 还常驻着给外接设备用；点「连接」回来）。 */
    data object Disconnected : AdbState

    /** 环境问题（有提示语），主循环会自动重试。 */
    data class Failed(val message: String) : AdbState
}
