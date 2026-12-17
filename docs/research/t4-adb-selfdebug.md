# T4：ADB 自调试 State of the Art（增强场景）——社区调研结论

> 线程 4/4 · 2026-12-10 · 调研对象：LADB / Shizuku / adb-auto-enable / Termux android-tools / AOSP / 社区生态
> 目的：为 QCode「下一步工作计划」提供 ADB 自调试增强方向的一手结论——已打通的闭环（fix14→fix18b，N5 验证）还差哪些增强、社区有什么可借鉴。
> 标注约定：**【实证】**= 本次读到的源码 / README / release notes / issue / commit diff；**【内部实证】**= QCode 团队真机实测（内部文档）；**【推测】**= 由证据推断、未直接验证。
> 素材落盘：`/tmp/t4research/`（LADB_ADB.kt、LADB_DnsDiscover.kt、shizuku_*.kt、aae_AdbHelper.java、adb_auto_enable_README.md、LADB_libadb.so 等）。

---

## ① 一句话结论

**「设备重启后无线调试归零」不是 QCode 独有的坑，而是 Android 14+ 的官方安全行为**（stock Android 冷重启关闭无线调试 + 端口随机化，adb_mdns README 原话 "Stock Android disables the Wireless Debugging toggle on cold reboot for security reasons"【实证】），社区已有三个成熟解法且全部收敛到同一套配方——**WRITE_SECURE_SETTINGS 自提权 + App 直写 `adb_wifi_enabled=1` + mDNS 拿端口 + 127.0.0.1 自连**（LADB / Shizuku BootCompleteReceiver / adb-auto-enable 三家源码互证【实证】）；QCode 的 R4-R6 增强场景**代码链路已完整、不需要 root**，缺的是三块拼图：**① `adb_allowed_connection_time=0` 防授权过期（Shizuku/adb-auto-enable 都做了，QCode 没做）、② mDNS 发现服务不要按本机 IP 过滤（LADB v2.6 刚把过滤注释掉，正是 tailscale 场景）、③ 开机自拉起要覆盖 BOOT_COMPLETED 而不只是 App 启动**；另有一个重要纠偏——**LADB 内置的 adb 是 34.0.0 而非任务假设的 30/31**（二进制 strings 实证），而 `protocol fault (couldn't read status message)` 这条报错本身是 **34.0.5 才引入的配对失败显性化**，termux #24984 最终按 not-bug 关闭（维护者用设备 IP 复现成功、OP 自认输错码）——「37.0.0 弄坏 loopback 配对」的说法证据比预想弱。

---

## ② LADB / Shizuku 现状

### 2.1 LADB（tytydraco/LADB）

**仓库状态**【实证：GitHub API，2026-12-10 查询】
- 2502 star / 635 fork / 59 open issue；创建 2020-12-12；**最后 push 2026-07-26**（仍活着，但节奏很慢：2025-07 之后只有零星提交）。
- **无 GitHub release、无 tag**——版本走 versionCode，分发靠 F-Droid/IzzyOnDroid。
- 最新提交 `60f48029`（2026-07-26）："Update version code + allow non-matching IP"：compileSdk/targetSdk 35→36，versionName 2.5.6→**2.6**（versionCode 55）。**即 v2.6 就是最新版**，内部文档对齐的 v2.6 没有过时。
- 提交历史里值得注意的：`e784b3d7`（2025-07-08）"Warn about mobile data always on"——mobile_data_always_on 干扰 mDNS 的问题 2025 年才修，说明这个坑很新。

**内置 adb 二进制 = 34.0.0**【实证：下载 `jniLibs/arm64-v8a/libadb.so`（5.1MB）strings 提取】
- 版本串 `34.0.0`（AOSP platform-tools 34.0.0，2023-02 发布），旁边还有 `--one-device option is required` 串（one_device_required 机制）。
- libadb.so 最后一次更新是 `e11b862c`（2023-03-25）"Update libs + add A12 libs @ rendiix"——**三年没换过二进制**。
- **纠偏**：任务背景假设「LADB 用 localhost 能成是因为内置旧版 AOSP 30/31 adb」——实际是 **34.0.0**。34.0.0 早于 34.0.5（见 §4.2），所以 LADB 的 adb **连 protocol fault 报错都还没有**，配对失败会静默返回成功码。这对「LADB loopback 配对为什么稳」是一个新的解释维度（见 §4.3）。

**ADB.kt（463 行）机制拆解**【实证：raw 源码全文】
- `adbPath = nativeLibraryDir/libadb.so`；ProcessBuilder 环境只设 `HOME=filesDir`、`TMPDIR=cacheDir`（adbkey 落 `filesDir/.android/`）。
- `initServer()` 全自动链路（autoShell=true）：
  1. 查 WRITE_SECURE_SETTINGS 是否已授予；
  2. 已授予 → `disableMobileDataAlwaysOn()`（写 `mobile_data_always_on=0`，sleep 3s）；
  3. SDK≥R → `cycleWirelessDebugging()`：**关(3s)→开(3s)→关(3s)→开(3s)**，源码注释原话 *"For whatever reason, Wireless Debugging needs to be cycled twice to broadcast a valid port."*（ADB.kt:316-321）——**cycle 两次的社区先例就是这里**；
  4. SDK<R 的降级：写 `ADB_ENABLED=1` 开 USB 调试；
  5. 轮询 `isWirelessDebuggingEnabled()`（读 `adb_wifi_enabled`），没开就 1s 一次死等用户手开；
  6. 等 DnsDiscover：最小扫描时间 3s + pendingResolves 清空，**上限 10s** 超时放弃；
  7. `adb start-server`（1min 超时）→ **`adb connect localhost:$adbPort`**（没拿到端口则 `adb wait-for-device`）；
  8. 连接失败 → 检查 mobile_data_always_on 并提示用户去关。
- **connect 用 `localhost`**（不是 mDNS 解析出的 IP）——端口来自 mDNS、地址写死 loopback。pair 同理（见下）。
- 多设备竞选：serial 含 "localhost" 优先 → 非 emulator 优先 → 第一个。
- **自提权闭环**：shell 起来后 `sendToShellProcess("pm grant com.draco.ladb android.permission.WRITE_SECURE_SETTINGS &> /dev/null")`（仅当未授予时）——**首次手输配对后，之后每次开机/开关全自动**，与 QCode grantSelf 同构。
- `pair(port, code)`：`adb pair localhost:$port` + stdin 灌 6 位码 + sleep 5s + waitFor 10s + **kill-server**（配对后杀 server 回主循环重来）。
- `waitForDeathAndReset()`：shell 进程死 → kill-server → sleep 3s → initServer() 无限循环（死亡自愈）。
- shell 里 `alias adb="$adbPath"`（用户在 shell 内也能调 adb）。

**DnsDiscover.kt（259 行）机制拆解**【实证：raw 源码全文 + commit diff】
- `NsdManager.discoverServices("_adb-tls-connect._tcp", PROTOCOL_DNS_SD)`——**只扫 connect 服务，pairing 服务不做自动发现**（配对端口仍手输）。
- 竞选最新端口：txtRecord 里正则抽 `expirationTime: (\S+)`（格式 `yyyy-MM-dd'T'HH:mm:ss'Z'`）比大小；无 expirationTime 则比服务名序号（`ADB (2)` > `ADB`，正则 `\((\d+)\)`）。
- `resolveService` 失败 `FAILURE_ALREADY_ACTIVE` → 递归重试。
- **v2.6 关键改动**（commit `60f48029` diff）：`handleResolvedService()` 里原本「发现的服务 host IP ≠ 本机 WiFi IP 就 skip」的过滤被**注释掉**，日志改成 *"IP does not match device, but not skipping..."`。`getLocalIpAddress()` 只认 `TRANSPORT_WIFI` 的第一个非 loopback IPv4。
  - **对 QCode 的直接意义**：N5 上 connect 服务绑在 tailscale IP（100.67.191.55）、pair 绑 wlan IP（192.168.31.15）——**旧版 LADB 会把 tailscale IP 上的 connect 服务当「不匹配」直接丢弃**，v2.6 才放行。QCode 的 discoverPort 若也做了 IP 匹配过滤，应学 v2.6 去掉（或只用于竞选排序、不用于淘汰）。【推测：QCode 当前实现未读源码，按 fix18 文档的 connectHosts 枚举逻辑推断】

**README 三条**【实证：raw README】
- 原理自述：*"LADB bundles an ADB server within the app libraries... Android's Wireless ADB Debugging feature allows the server and the client to speak to each other locally."*
- 分屏配对：*"Android will invalidate the pairing information if the dialog gets dismissed"*——配对对话框被关会失效，必须分屏保持无线调试页在前台。
- **Shizuku 不兼容**（README 原文）：*"LADB is sadly incompatible with Shizuku at the current moment... if you have Shizuku installed, LADB will usually fail to connect properly. You must uninstall it and reboot to use LADB."*——内部文档记载的坑在 README 里是官方承认的。【推测：根因是两者都抢同机 adbd 的 TLS 连接/授权，或 Shizuku 的 server 占用导致 LADB 的 shell 起不来；README 未给根因】
- 排障：清 app data + 删所有无线调试连接 + 重启。

### 2.2 Shizuku（RikkaApps/Shizuku）

**仓库状态**【实证：GitHub API】
- 35965 star / 3930 fork；最新 release **v13.6.0（2025-05-25）**；最后 push 2025-06-18。
- **BootCompleteReceiver 的 ADB 自启是 v13.6.0 时代加的**：该文件提交史 `58e8bfd4`（2022，root 自启修复）→ `de83bd11`（2025-05-22 "Remove start.sh"）→ `a9ee6ceb`（2025-05-24 "Add WRITE_SECURE_SETTINGS permission"，manifest 加权限 + AdbMdns 改 Observer 模式）。

**最大架构差异：Shizuku 不用 adb 二进制，纯 Kotlin 实现 ADB 协议**【实证：源码】
- `AdbClient.kt`（178 行）：裸 Socket → `A_CNXN "host::"` → 对端回 `A_STLS` 则 TLS 握手（`key.sslContext`）/ 回 `A_AUTH` 则 RSA 签名应答 → `A_OPEN "shell:<cmd>"` → A_WRTE/A_OKAY/A_CLSE 流控。**没有 server、没有 fork、没有 5037/5038 端口**——App 直接当 adbd 的客户端。
- `AdbPairingClient.kt`（316 行）+ `jni/adb_pairing.cpp`（230 行）：SPAKE2 配对。流程：TCP → TLS 握手 → `Conscrypt.exportKeyingMaterial(sslSocket, "adb-label\0", null, 64)` → password = 6 位码 + keyMaterial → JNI（BoringSSL curve25519/hkdf/EVP_AEAD，角色 alice/bob，名字 "adb pair client"/"adb pair server"）→ SPAKE2 消息交换 → 加密 PEER_INFO 交换 RSA 公钥。解密失败抛 `AdbInvalidPairingCodeException`。
- `AdbKey.kt`：RSA 密钥对存 SharedPreferences（`PreferenceAdbKeyStore`），**配对一次永久免密**（公钥进系统 adb 授权列表）。
- 对 QCode 的意义：这是「**不嵌 adb 二进制也能自调试**」的完整先例——QCode 已选二进制路线（Termux android-tools 37），但 Shizuku 路线证明了协议层可以纯 Kotlin + 一个 JNI 库搞定，且 **libadb-android（MuntashirAkon，424 star，v3.1.1，JitPack）把这个库化了**：`AdbConnectionManager.pair(host, port, code)` / `connectTls()` / `autoConnect()`，Spake2-Java 依赖，GPL-3.0-or-later / Apache-2.0 双许可【实证：WebFetch README】。adb-auto-enable 就是用它。

**AdbMdns.kt（131 行）两个过滤条件**【实证：源码】
- 常量：`TLS_CONNECT = "_adb-tls-connect._tcp"`、`TLS_PAIRING = "_adb-tls-pairing._tcp"`。
- `onServiceResolved` 接受条件：**① 服务 host 地址必须命中本机任一网络接口的 IP**（`NetworkInterface.getNetworkInterfaces()` 全接口遍历，比 LADB 的「只认 WiFi」宽）；**② `isPortAvailable(port)`**——用 `ServerSocket().bind(127.0.0.1:port)` 试探，**bind 抛 IOException（端口被占）才算可用**，即「这个端口确实有 adbd 在听」。条件②是个很巧的活性探针。
- 与 LADB v2.6 对比：Shizuku 保留 IP 过滤（但匹配全接口），LADB 干脆去掉过滤。**QCode 的 tailscale 场景下 Shizuku 式全接口匹配也能命中 100.67.191.55**【推测】。

**AdbPairingService.kt（330 行）通知栏配对**【实证：源码】
- 前台服务（channel `adb_pairing`，IMPORTANCE_HIGH）→ `AdbMdns(TLS_PAIRING)` 扫配对服务 → 发现端口后弹通知，通知 Action 带 **RemoteInput**（直接在通知栏输 6 位码，不用分屏抄端口）→ `replyIntent` 把端口塞进 Intent extra（注释：*"the service could be killed before user finishing input"*）→ `AdbPairingClient("127.0.0.1", port, code, key).start()`。
- **配对也走 127.0.0.1**——Shizuku 的 pair 和 connect 都是 loopback。
- 错误分类：ConnectException→「连不上」、AdbInvalidPairingCodeException→「码错」、AdbKeyException→keystore 错。
- `START_REDELIVER_INTENT` + ForegroundServiceStartNotAllowedException 兜底（Android 12+ 前台服务限制）。

**AdbDialogFragment.kt（107 行）日常启动流**【实证：源码】
- 点「Start」→ 弹发现对话框，同时：
  1. `AdbMdns(TLS_CONNECT)` 开始扫；
  2. **若 WRITE_SECURE_SETTINGS 已授予 → App 直接写三个设置**：`adb_wifi_enabled=1`、`ADB_ENABLED=1`、`adb_allowed_connection_time=0`（AdbDialogFragment.kt:64-69）——**Shizuku 自己就能开无线调试，且不做 cycle**（单次写 1）；
  3. 对话框正按钮 → **深链开发者选项的无线调试页**：`ACTION_APPLICATION_DEVELOPMENT_SETTINGS` + `:settings:fragment_args_key = "toggle_adb_wireless"`（AdbDialogFragment.kt:71-79）——QCode 向导的「直跳无线调试开关」可以抄这个 key；
  4. mDNS 拿到端口（或 `EnvironmentUtils.getAdbTcpPort()` 读 `service.adb.tcp.port` 属性走 legacy 5555）→ `StarterActivity(host=127.0.0.1, port)` → AdbClient 连上 → `shellCommand(Starter.internalCommand)` 拉起 server。
- `Starter.kt`：`internalCommand = "$userCommand --apk=<sourceDir>"`。

**BootCompleteReceiver.kt 开机自启（重启归零的 Shizuku 答案）**【实证：源码全文】
- 触发：`ACTION_LOCKED_BOOT_COMPLETED` / `ACTION_BOOT_COMPLETED`，且非多用户、Shizuku 未跑。
- 分支：上次启动方式 = ROOT → root 自启；**上次 = ADB 且 SDK≥T（Android 13）且 WRITE_SECURE_SETTINGS 已授予 → `adbStart()`**（注释引 AOSP 变更 `r.android.com/2128832`，即 Android 13 起 App 写 adb_wifi_enabled 才真正生效——【推测：该 Gerrit 让 AdbService 的 observer 对 WRITE_SECURE_SETTINGS 应用开放写入，未直接读到 Gerrit 内容，r.android.com 被墙】）。
- `adbStart()` 四步：
  1. `Settings.Global.putInt(cr, "adb_wifi_enabled", 1)` + `ADB_ENABLED=1` + **`putLong(cr, "adb_allowed_connection_time", 0L)`**；
  2. `goAsync()` + 协程里 `AdbMdns(TLS_CONNECT)` 扫端口，**latch 只等 3 秒**；
  3. 拿到端口 → `AdbClient("127.0.0.1", port, key).connect()` → `shellCommand(Starter.internalCommand)` 拉起 server；
  4. `pending.finish()`。
- **这就是「重启后 App 凭 WRITE_SECURE_SETTINGS 自动重开无线调试 + 重连」的生产级先例**——与 QCode R4-R6 场景完全同构，且证明**不需要 root**。

**Shizuku 的 WRITE_SECURE_SETTINGS 怎么来的**【实证：manifest + 通用知识】
- 不是自提权，是**用户从电脑 adb 授的**：配对教程（AdbPairingTutorialActivity）里展示 `adb shell pm grant moe.shizuku.manager android.permission.WRITE_SECURE_SETTINGS`。QCode 走的是 LADB 式自提权（shell 里 pm grant 自己），两条路都通。

### 2.3 三家对比表

| 维度 | LADB v2.6 | Shizuku v13.6 | adb-auto-enable | QCode（现状） |
|---|---|---|---|---|
| adb 实现 | 内嵌二进制 **34.0.0**（jniLibs） | **纯 Kotlin 协议** + JNI SPAKE2（无二进制） | **libadb-android** 库（无二进制） | 内嵌二进制 **37.0.0**（Termux android-tools） |
| 配对 | 手输端口+码，`adb pair localhost:port` | 通知栏 RemoteInput 输码，`AdbPairingClient(127.0.0.1)` | Web UI 输码，自配对 localhost | 手输（fix18b 按钮），`adb pair <wlanIP>:port` |
| connect 地址 | `localhost:<mDNS端口>` | `127.0.0.1:<mDNS端口>` | `127.0.0.1` → LAN IP 兜底 | connectHosts 枚举（wlan 优先 + tailscale + 127.0.0.1 兜底） |
| 开无线调试 | cycle 两次（关开×2，各 sleep 3s） | 单次写 1（AdbDialogFragment + BootReceiver） | 单次写 1（Step 0，开机立即） | enableWirelessDebugging cycle（LADB 同款） |
| 自提权 | shell 里 `pm grant` 自己 | 电脑 adb 授（教程展示命令） | 配对后自申请（loopback→LAN 兜底，#8 修复） | grantSelf（pm grant 自己） |
| 开机自启 | 无（App 打开才跑） | **BOOT_COMPLETED receiver**（A13+） | **BOOT_COMPLETED receiver**（前台服务） | AppModel.init 自拉起（仅 App 启动时） |
| 授权过期防护 | 无 | **adb_allowed_connection_time=0** | **adb_allowed_connection_time=0** | **无（缺口）** |
| mDNS IP 过滤 | v2.6 去掉（不过滤） | 全接口匹配 + 端口活性探针 | mDNS → 64 线程 socket 扫 32768-60999 兜底 | 未确认（fix18 文档未提过滤） |
| server 常驻 | 是（随 App 存活，死亡自愈循环） | 是（Shizuku server 进程） | 否（连上发 tcpip 就断） | 5038 按需短命 + watchServer 探活 |

---

## ③ 无线调试自动化与「重启归零」的社区解法

### 3.1 AOSP 机制：谁在消费 adb_wifi_enabled

【实证：aosp-mirror commit `2076c043`（2020-01-02 "Add Settings.Global.ADB_WIFI_ENABLED."）diff，WebFetch 读取】
- `core/java/android/provider/Settings.java` 定义常量 `ADB_WIFI_ENABLED = "adb_wifi_enabled"`（@hide）。
- **主要消费者：`services/core/java/com/android/server/adb/AdbService.java`**——注册 ContentObserver 盯 `ADB_WIFI_ENABLED` URI，`onChange` 里读值 → `setAdbEnabled(AdbTransportType.WIFI)` 切换 adbd 的 WiFi transport（即起/停 TLS 监听）。**所以 App 持 WRITE_SECURE_SETTINGS 直写这个设置，系统服务会响应、真的会开关无线调试**——这是 LADB/Shizuku/adb-auto-enable 三家写法的机制基础。
- 配套：`UserRestrictionsUtils`（`DISALLOW_DEBUGGING_FEATURES` 限制时把 ADB_WIFI_ENABLED 也置 0）、`DevicePolicyManagerService` 的 GLOBAL_SETTINGS_WHITELIST、SettingsProvider 的 onUserRestrictionsChanged。
- 【推测】Android 13 的 `r.android.com/2128832`（Shizuku BootReceiver 注释引用）进一步放开了 App 侧写入路径（此前可能只有 shell/system 写生效）；Gerrit 被墙未读到原文。

### 3.2 Android 14 增强安全：重启/休眠归零 + 端口随机化 + 网络授权

【实证：adb-auto-enable README + adb_mdns README + home-assistant#148359】
- **adb-auto-enable README 原话**：*"Android 14 introduces enhanced ADB security which disables and randomises the port used after sleep/reboot, breaking automation setups."*
- **adb_mdns README 原话**：*"stock Android disables the Wireless Debugging toggle on cold reboot for security reasons"*——**不是 ColorOS 独有，是 stock 行为**；重新打开后（手动或 boot utility）mDNS 能发现新随机端口、**无需重新配对**（RSA 授权还在）。
- **home-assistant/core#148359**（2025-07-07 开，至今 open）：Android 14 拿走静态 5555、改配对码+动态端口，HA androidtv 集成全断；kg333（2025-07-28）的 `adb pair` + `adb tcpip 5555` workaround *"doesn't appear to be persistent through a reboot"*；btreinders/gregeeh（2026）：**无线调试需要 Wi-Fi 连接，插以太网会直接禁用无线调试**（Bravia TV A12→A14）。
- **「Allow wireless debugging on this network」授权弹窗**（adb-auto-enable README Requirements）：用户必须一次性选 **"Always allow on this network"**，*"Without it, the boot-time enable is reverted"*——**开机写 adb_wifi_enabled=1 后若网络未授权，系统会把设置弹回 0**。【推测：这很可能就是 QCode 在 ColorOS 上观察到「settings put 退出码 0 但读回仍 0」的机制之一——写入成功、随后被网络授权检查回滚；另一可能是 ROM 级写保护，见 §3.6】
- mouldybread 在 #148359 的评论（2026-11-14）：mDNS 端口跟踪**解决不了**「Android 开机把无线调试关掉」，且 *"pairing can expire after inactivity unless the ADB authorization timeout is disabled"*——理想分工：**设备侧只负责重开无线调试 + 关授权过期，主机侧负责 mDNS + SPAKE2 配对**。

### 3.3 adb-auto-enable（mouldybread/adb-auto-enable）——R4-R6 场景的最完整社区先例

【实证：README 291 行全文 + AdbHelper.java 源码】
- 定位：*"Automatically enable wireless ADB debugging and switch to your chosen port (default 5555) on every boot, no root required!"* Android 14+，面向 Chromecast/Google TV/自动化设备（Home Assistant 场景），但机制完全通用。
- **How It Works（README 原文八步）**：
  1. **一次性配对：App 通过 localhost 给自己配对**，密钥存 `/data/data/com.tpn.adbautoenable/files/`（RSA keypair + 自签 X509，SimpleAdbManager 本地生成）；
  2. 配对后经本地 ADB 连接**自申请 WRITE_SECURE_SETTINGS**（`selfGrantPermission`：先试 127.0.0.1，失败再试 LAN IP——注释 *"Fixes #8"*；grant 后 sleep 1s 等 PMS 生效，再 `dumpsys` 验证 granted）；
  3. 开机 `BootReceiver`（LOCKED_BOOT_COMPLETED/BOOT_COMPLETED）立即拉 `AdbConfigService` 前台服务（满足 Android 14+ 前台服务启动规则）；
  4. **Step 0：有权限就立即写 `adb_wifi_enabled=1`**（赶在网络/休眠延迟之前）；
  5. 等 Wi-Fi IP（≤60s）+ 30s 系统稳定期；
  6. **端口发现：mDNS → 失败则 64 线程并行 socket 扫 32768-60999** 兜底；
  7. **自连：127.0.0.1 loopback → 设备 LAN IP 兜底**，发 `tcpip:<target_port>` 服务命令（`manager.openStream("tcpip:5555")`，AdbHelper.switchToPort）；
  8. 完成，3 次重试。
- **端口切换可选**：关掉则只重开无线调试、用随机端口（Web UI 显示 "Last known port"）；开着则固化 5555（embedded-Shizuku 同款代价：5555 暴露局域网）。
- **OEM 差异（README 原文）**：Xiaomi/HyperOS 要先开 **Settings → Developer options → USB debugging (Security settings)**，`pm grant WRITE_SECURE_SETTINGS` 才被接受；*"If the device rejects that command too, the restriction is enforced by the system and the app cannot get around it without root"*。TCL 设备有 AUTO_START 权限步骤。
- **休眠坑**：5555 重启后能连、**休眠几小时后连不上** = 设备网络栈省电，App 只管开机不管电源策略；解法是关 Wi-Fi 省电/后台限制。
- 日志 tag：`adb logcat "adbd:V ADBAutoEnable:V *:S"`。
- 协议库：**libadb-android**（MuntashirAkon）；致谢 home-assistant#148359。

### 3.4 Shizuku BootCompleteReceiver（见 §2.2）

A13+ / WRITE_SECURE_SETTINGS / 上次启动方式=ADB → 开机写 `adb_wifi_enabled=1` + `adb_allowed_connection_time=0` → mDNS 3s latch → 127.0.0.1 自连拉 server。**与 adb-auto-enable 同配方，差别是 Shizuku 不切 5555、latch 只 3s、且要求「上次是 ADB 启动」才自启**。

### 3.5 adb_allowed_connection_time：授权过期是第二个「归零」

【实证：AOSP commit search + Shizuku 源码 + 社区多仓】
- AOSP 起源：`aosp-mirror/platform_frameworks_base` commit `209bb313`（2019-04-25）"Remove keys from adb_keys after period of inactivity"——**adb 授权 key 会按闲置时长从 adb_keys 里被清掉**，`adb_allowed_connection_time`（Settings.Global，long）控制这个窗口。
- 社区现状（2026）：多个独立仓库都在设 0 防过期——mouldybread/adb-auto-enable（*"disable automatic ADB authorization revocation"*）、DesktopECHO/ika（*"Android no longer drops the host's adb key after 7 days"*——**7 天是社区常引的过期窗口**）、BierDav/prism（*"adb authorizations expire again #164"*）、sullrich/ah4c、v1b3coder/adb-anywhere、YNWho-0/idle_obelisk_bot。Shizuku 两处写 0（AdbDialogFragment + BootCompleteReceiver）。
- **对 QCode 的意义**：「配对一次永久免密」的假设在 Android 14+ 上**可能不成立**——若 N5/P26 的 adbd 侧也按闲置清授权，QCode 的 adbkey 会在若干天后失效、重启归零场景叠加授权过期 = 双重断连。**grantSelf 之后应补一条 `Settings.Global.putLong(cr, "adb_allowed_connection_time", 0)`**（QCode 已有 WRITE_SECURE_SETTINGS，零成本）。【推测：该设置是主机侧 adb server 的还是设备侧 adbd 的，AOSP 2019 commit 在 frameworks_base（设备侧），Shizuku 从 App 写（设备侧）——倾向设备侧 adbd/PMS 行为，未读 209bb313 diff 原文】

### 3.6 OEM 写保护差异汇总

| ROM/厂商 | 行为 | 来源 |
|---|---|---|
| **Stock Android 14+** | 冷重启/休眠后无线调试被关 + 端口随机化；网络未授权时 boot 写入被回滚 | adb-auto-enable README、adb_mdns README【实证】 |
| **Xiaomi/HyperOS** | `pm grant WRITE_SECURE_SETTINGS` 需先开「USB debugging (Security settings）」 | adb-auto-enable README【实证】 |
| **ColorOS/OPPO** | QCode 实测：`settings put global adb_wifi_enabled` 退出码 0 但读回仍 0（只针对无线调试开关）；mDNS 由 adbd 内置 stub 扫不到自己（version 0.0.0） | 内部文档【内部实证】；【推测】与 stock A14 网络授权回滚机制叠加 |
| **TCL** | AUTO_START 权限步骤 | adb-auto-enable README【实证】 |
| **vivo** | 息屏掉线（mobile_auto_qa 仓「四层兜底」） | commit search【实证：仓库提交标题】 |
| **AINOTE A2Turbo** | 第一版 mDNS 调研探错设备的教训（serial↔设备映射） | 内部文档【内部实证】 |

### 3.7 社区生态波（2026-12 commit search 信号）

【实证：GitHub commit search `adb_wifi_enabled`，61089 命中，按日期取前 30】——**「开机自动重开无线调试」在 2026 下半年形成了一波独立开发**，说明这是普遍痛点而非 QCode 个案：
- BackSlasher/shamash：*"Phone: turn wireless debugging back on whenever Wi-Fi connects"* + *"Keep adb reachable: AdbKeeper, Wireless debugging page, status row"*（2026-12-05）
- kasimeka/kirizuku：*"Loopback with Wi-Fi bounces wireless debugging when it reads on"*（2026-12-05）
- jessepwj/daily-pilot：*"hands-free wireless ADB auto-restore"*（2026-12-04）
- m00sfett/KeepADB：*"follow the Wifi-ADB state, explain refused ports"*（2026-12-09）
- vicparramain/kodyfin：*"Cast's keeper gets in after a reboot by wireless debugging, and pairs"*（2026-12-09）
- rushiranpise/Shizuku-Next：*"don't wait for wireless debugging authorization without Wi-Fi"*（2026-12-09）
- MateusCelestinoProX/adb-glass-sentinel：*"respect and toggle adb_wifi_enabled state reliably"*（2026-12-08）
- ArchChen1/gaokun-coloros：ColorOS 事故文档 *"adb_wifi_enabled=0，从未开过系统无线调试"*（2026-12-05）
- stevene1919/adb_mdns：HA 自定义集成，mDNS + SPAKE2（见 §3.2）
【推测：这些仓多为个人项目、star 少，质量参差，但方向高度一致——都收敛到「写 adb_wifi_enabled + mDNS + loopback 自连」配方，配方本身的可信度因此更高】

---

## ④ Termux adb 37 loopback 配对 protocol fault 坑

### 4.1 termux-packages #24984 拆解

【实证：GitHub API issue + comments】
- 标题 *"[Bug]: adb protocol fault when pairing client"*，2025-06-07，OP=813ethan，**已关闭，label `not-bug`**。
- OP 场景：**就是同机自配对**——Termux 里 `adb pair 192.168.0.7:38353`（设备自己的 wlan IP）→ 输码 → `error: protocol fault (couldn't read status message): Success`。
- 维护者 Biswa96 回复：*"I can not reproduce the issue"*，用 `adb pair 192.168.0.100:33109`（设备 IP）复现**成功**。
- OP 自认：*"Ok nvm, i probably just mistyped the pairing code."*
- **关键细节**：报错尾巴的 `: Success` 是 errno=0 的 strerror——状态消息为空/流被关时的兜底文案，不是真错误码。
- GitHub issue 搜索 `repo:termux/termux-packages "protocol fault" pair` **只命中这一条**【实证：WebFetch GitHub search】——termux 侧没有同类 issue 群。

### 4.2 platform-tools 版本演进（34→37）

【实证：android-docs.cn 镜像的官方 release notes】
- **34.0.5（2023-10）——报错的诞生**：*"以前，当无线配对失败时，adb 会返回成功代码。通过返回失败代码 (1) 和用户可见的错误（error: protocol fault (couldn't read status message...)）解决了此问题。"*——**这条报错是 34.0.5 才加上的配对失败显性化**，不是 37 的新 bug。
- **35.0.2（2024-07）**：openscreen mDNS 后端成为全平台默认。
- **36.0.0（2025-04）**：server-status 显示 mdns 是否启用；macOS 零长度包修复。
- **37.0.0（2026-02）**：*"默认的 mDNS 后端现在是 libadbmdns。库 openscreen 仍作为故障转移包含在内，但已弃用。"* + libadbmdns 返回 .local 主机名——**37 的 mDNS 后端换了**（host 侧 `adb mdns services` 的行为基础，与 QCode 观察到的 ColorOS stub 现象相关【推测】）。
- 34.0.4：`-a (gListenAll)` 在 fork server 时传播。

### 4.3 结论：「37.0.0 弄坏 loopback 配对」有多硬

- **任务背景的假设**：「Termux 37.0.0（adb Wi-Fi 2.0）同机配对连 loopback 报 protocol fault；维护者用设备 IP 配对成功；LADB 用 localhost 能成是因为内置旧版 AOSP 30/31 adb」。
- **证据修正**：
  1. LADB 内置的是 **34.0.0**（非 30/31）【实证：二进制 strings】；
  2. #24984 的 OP 用的是**设备 IP**（192.168.0.7）而非 loopback，且最终按**输错码**关闭【实证】；
  3. QCode 自己的 fix14「localhost 配对 protocol fault」后来证实是 **LD_LIBRARY_PATH 缺失、adb 进程根本起不来**的误判【内部实证：fix17/fix18 文档】；
  4. protocol fault 报错文案 **34.0.5 才引入**【实证：release notes】——LADB 的 34.0.0 时代配对失败是静默成功码，**「LADB loopback 稳」可能部分是「LADB 看不见失败」**【推测】；
  5. 34.0.0→37.0.0 的 release notes 里**没有**任何「loopback 配对回归」条目【实证：notes 全文扫读】。
- **综合判断**：「adb 37 破坏 loopback 配对」**目前只有 QCode 内部 fix14 的误判记录 + #24984 的 not-bug 关闭**，没有独立的社区实锤；但 **LADB（34.0.0）+ Shizuku（纯协议）+ adb-auto-enable（libadb-android）三家生产级 loopback 配对/自连都工作**，说明 loopback 路径本身在 adbd 侧是通的。**QCode 的实操结论（pair 走 wlan IP、connect 走枚举命中）更可能是 tailscale 抢路由导致的接口绑定问题**（tailscale issue #1990：Android adb only listens on the Wifi IP【内部实证/任务背景】），而非 adb 版本问题。
- **降版本先例**：LADB 钉死 34.0.0 三年没动【实证】——若 QCode 未来真撞上 37 的配对回归，**换回 platform-tools 34.0.5 二进制是社区有先例的退路**（34.0.5 比 34.0.0 多了配对失败显性化，排障更友好）。【推测：退路可行性未实测】
- 「adb Wi-Fi 2.0」一词未在任何 release notes/issue 里出现【实证：扫读】——【推测】是任务作者对 37 新 mDNS 后端（libadbmdns）或配对流程的俗称，写 SKILL 时不要当官方术语用。

---

## ⑤ 同机自调试（self-adb）先例

| 先例 | 内容 | 来源 |
|---|---|---|
| **kairusds gist** | Termux 同机 adb 指南（多人验证）：`adb pair 127.0.0.1:<配对端口>` + `adb connect 127.0.0.1:<连接端口>`，**IP 全用 127.0.0.1**；分屏显示无线调试页+终端即可完成配对 | 内部文档引用【内部实证】（gist URL 本次未抓到，GFW 超时） |
| **rigacci.org wiki** | 同流程独立验证；pairing 一次性、connect 端口每次开关都变 | 内部文档引用【内部实证】 |
| **LADB** | 生产级同机 adb（2502 star，2020 至今）：pair+connect 全走 localhost，shell 自提权闭环 | §2.1【实证】 |
| **Shizuku** | 生产级同机 adb（35965 star）：pair+connect 全走 127.0.0.1，纯协议实现，开机自启 | §2.2【实证】 |
| **adb-auto-enable** | *"App pairs with itself via localhost, storing authentication keys"*——开机自配对+自提权+切 5555 | §3.3【实证】 |
| **termux #24984** | OP 在 Termux 里配对自己的手机（设备 IP），维护者复现成功 | §4.1【实证】 |
| **adb_mdns（HA）** | 主机侧 mDNS+SPAKE2 跟踪随机端口，设备侧靠 boot utility 重开 | §3.2【实证】 |
| **embedded-Shizuku** | 配对后 `tcpip 5555` 固化，本次开机内离线重连，代价 5555 暴露局域网 | 内部文档（AzurPilot）【内部实证】 |
| **OV/Thor 双实例** | `ANDROID_ADB_SERVER_PORT` 多实例并存；mDNS serial 比 IP:port 稳；user 版 `adb root` 不可用 | 内部文档【内部实证】 |

**phantom process 限制**【内部实证 + 通用知识】
- Android 12+ 每应用子进程上限 32（`ro.config.phantom_process_monitor`/phantom process killer），超限杀子进程并告警；QCode 家族已 22 进程，adb server +1 = 23，余量充足但**引擎侧 python/node 再 fork 时会逼近**。
- 社区配方（内部文档记载）：`adb shell settings put global settings_enable_monitor_phantom_procs false`（有耗电代价，按需）；排障顺序「adb 起不来先查 phantom」。
- 【推测】adb-auto-enable 的 64 线程 socket 扫在 phantom 限制下是 App 内线程（非子进程），不占进程额度；QCode 若抄 socket 扫兜底也安全。

---

## ⑥ 对「下一步工作计划」的建议

### 6.1 R4-R6 增强场景（重启归零）怎么做——配方已收敛，QCode 缺三块

社区三个生产级实现（LADB / Shizuku BootReceiver / adb-auto-enable）+ HA 生态讨论（mouldybread 的分工论）收敛到同一配方：

```
BOOT_COMPLETED（或 App 启动）
  → 有 WRITE_SECURE_SETTINGS？
      → 写 adb_wifi_enabled=1（+ ADB_ENABLED=1）
      → 写 adb_allowed_connection_time=0        ← QCode 缺口①
  → 等网络（Wi-Fi IP 就绪 + 稳定期）
  → mDNS 扫 _adb-tls-connect._tcp 拿端口
      → 服务 host IP 不做本机过滤（或全接口匹配）  ← QCode 缺口②（学 LADB v2.6 / Shizuku）
      → 兜底：socket 扫 32768-60999（adb-auto-enable 式，可选）
  → connect 127.0.0.1:<port>（QCode 的 connectHosts 枚举已覆盖，保留）
  → shell 验证 uid=2000 → grantSelf（已有）
```

**QCode 现状对照**：AppModel.init 自拉起 + enableWirelessDebugging cycle + mDNS + connectAny + grantSelf **已全部实现**（P26 报告逐段核实）；**缺**：
1. **`adb_allowed_connection_time=0`**——grantSelf 后补一行 `Settings.Global.putLong`，防 Android 14+ 授权闲置过期（Shizuku 两处都写、adb-auto-enable 专门修过、HA issue 里 mouldybread 点名）。**这是本次调研最高性价比的单点改动**。
2. **mDNS 服务过滤策略**——确认 discoverPort 是否按本机 IP 过滤；tailscale 环境下 connect 服务绑 100.67.191.55，过滤会误杀。学 LADB v2.6（不过滤）或 Shizuku（全接口匹配 + 端口活性探针）。
3. **BOOT_COMPLETED 覆盖**——QCode 目前只在 App 启动时自拉起；Shizuku/adb-auto-enable 都有 boot receiver。**但注意**：QCode 是编程智能体客户端、不是常驻 keeper，开机自启 adb server 吃内存（与隔离六条的「OFF 净身」原则冲突）——【建议】**boot receiver 只做「重开无线调试 + 通知」，server 仍等 App 打开再拉**；或者干脆接受「App 打开即自愈」的现状，把 R4-R6 的验收标准定为「重启后打开 App → 状态流自动走回 Connected」而非「重启后无人值守自动连」。后者与 QCode 产品形态更合，且 Shizuku 的 BootReceiver 也要求「上次是 ADB 启动」才自启（有先例）。
4. **（可选）cycle 保留还是学 Shizuku 单次写**——LADB cycle 两次是因为要「强制广播新端口」；Shizuku/adb-auto-enable 单次写 1 就够（开机场景端口本来就是新的）。QCode 的 cycle 在「已开着」的场景下会白白闪断一次——【建议】保留 cycle 但加前置判断：`adb_wifi_enabled` 已是 1 且 mDNS 能扫到端口 → 跳过 cycle。
5. **（P26 有 root 的可选固化）** `tcpip 5555`：embedded-Shizuku/adb-auto-enable 先例，重启后本次开机内离线可连；代价 5555 暴露局域网 + 重启失效需重跑。QCode 的隔离六条已把它列为「显式可选项」——维持。

### 6.2 要不要 root

**不要。** 三家先例全部 no-root：
- Shizuku BootReceiver：WRITE_SECURE_SETTINGS（A13+）即可开机重开无线调试【实证】；
- adb-auto-enable：README 标题就是 *"no root required"*【实证】；
- LADB：shell 自提权 pm grant 自己【实证】。
root 只在两个场景加分：① P26 的 `tcpip 5555` 固化（其实配对后 shell 里发 `tcpip:5555` 服务命令也行，adb-auto-enable 就是这么干的、不需要 root——**连固化都不一定需要 root**【实证：AdbHelper.switchToPort 走 openStream("tcpip:5555")】）；② ColorOS 写保护若证实是 ROM 级拦截（§3.6），root 可绕过——但先验证 App 侧写入是否同样被拦（QCode 已有 WRITE_SECURE_SETTINGS，N5 上跑一次 enableWirelessDebugging 看读回值即可判）。

### 6.3 借鉴点清单（按优先级）

| # | 借鉴点 | 出处 | 落点 |
|---|---|---|---|
| 1 | `adb_allowed_connection_time=0` 防授权过期 | Shizuku AdbDialogFragment:68 / BootReceiver；adb-auto-enable；HA#148359 | grantSelf 后补写；SKILL 排障节加「配对突然失效先查这个」 |
| 2 | mDNS 服务不按本机 IP 过滤（或全接口匹配） | LADB v2.6 commit 60f48029；Shizuku AdbMdns | discoverPort 竞选逻辑 |
| 3 | 端口活性探针（bind 127.0.0.1:port 试探） | Shizuku AdbMdns.isPortAvailable | discoverPort 过滤过期端口（fix18 文档里「12121 vs 40967 过期端口」问题的解法） |
| 4 | 深链无线调试页 `:settings:fragment_args_key="toggle_adb_wireless"` | Shizuku AdbDialogFragment:74 | 配对向导的「去开无线调试」按钮 |
| 5 | 通知栏 RemoteInput 输配对码（免分屏抄端口） | Shizuku AdbPairingService | 配对体验增强（fix18b 之后） |
| 6 | socket 扫 32768-60999 兜底 mDNS | adb-auto-enable | mDNS 全灭时的降级路径（可选） |
| 7 | 开机重开无线调试（boot receiver 或 App 启动自愈） | Shizuku BootCompleteReceiver / adb-auto-enable BootReceiver | R4-R6 主体验收 |
| 8 | 「Always allow on this network」一次性授权写进向导文案 | adb-auto-enable README | 向导步骤①（A14+ 设备不授权则 boot 写入被回滚） |
| 9 | Xiaomi「USB debugging (Security settings)」前置说明 | adb-auto-enable README | 兼容矩阵/排障节（A2Turbo 若是 MIUI 系） |
| 10 | libadb-android 作为「去二进制化」备选 | MuntashirAkon/libadb-android v3.1.1 | 远期：若 37.0.0 二进制真撞配对回归，换库或换 34.0.5 二进制 |
| 11 | mobile_data_always_on 干扰 mDNS → 只提示不改 | LADB ADB.kt:298（QCode 已定只提示） | 维持现状，SKILL 写明 |

### 6.4 验证清单（R4-R6 落地后）

1. **N5 重启归零主验证**：重启 N5 → 打开 QCode → 状态流应自动走 Starting→（enableWirelessDebugging）→mDNS→Connected；master 侧 `adb connect 100.67.191.55:<新端口>` 交叉验证。
2. **授权过期验证**：grantSelf 后 `settings get global adb_allowed_connection_time` 应为 0；放置 >7 天（或模拟）后重连不应要求重新配对。
3. **tailscale 开关矩阵**：tailscale on/off × 重启/App 启动，connectAny 命中 wlan/tailscale/127.0.0.1 至少一条。
4. **ColorOS 写保护判定**：App 侧 `Settings.Global.putInt("adb_wifi_enabled",1)` 后 3s 读回——若回 0 则是 ROM 级回滚（网络授权或写保护），向导文案提示用户手动开 + 「Always allow on this network」。
5. **5038 状态流**：N5 上 `adb_debug_enabled=true` 但 5038 关的挂账（P26 报告 §2.2）——打开 App 看 watchServer 是否拉回。
6. **phantom 回归**：adb server 常驻后 `ps -A | wc -l` 家族进程数 ≤ 23，`dumpsys activity | grep -i phantom` 无杀进程记录。

---

## ⑦ 来源清单

### GitHub 仓库 / 源码（raw + API）
- LADB 仓库：https://github.com/tytydraco/LADB（API：repo/releases/tags/commits/tree 查询）
- LADB ADB.kt：https://raw.githubusercontent.com/tytydraco/LADB/main/app/src/main/java/com/draco/ladb/utils/ADB.kt
- LADB DnsDiscover.kt：https://raw.githubusercontent.com/tytydraco/LADB/main/app/src/main/java/com/draco/ladb/utils/DnsDiscover.kt
- LADB README：https://raw.githubusercontent.com/tytydraco/LADB/main/README.md
- LADB build.gradle（versionCode 55 / 2.6）：https://raw.githubusercontent.com/tytydraco/LADB/main/app/build.gradle
- LADB 最新 commit diff（allow non-matching IP）：https://github.com/tytydraco/LADB/commit/60f48029
- LADB libadb.so（34.0.0 版本串）：https://raw.githubusercontent.com/tytydraco/LADB/main/app/src/main/jniLibs/arm64-v8a/libadb.so
- Shizuku 仓库：https://github.com/RikkaApps/Shizuku（v13.6.0，2025-05-25）
- Shizuku AdbMdns.kt：https://raw.githubusercontent.com/RikkaApps/Shizuku/master/manager/src/main/java/moe/shizuku/manager/adb/AdbMdns.kt
- Shizuku AdbClient.kt / AdbPairingClient.kt / AdbPairingService.kt / AdbDialogFragment.kt / BootCompleteReceiver.kt / StartWirelessAdbViewHolder.kt / Starter.kt：同目录 `manager/src/main/java/moe/shizuku/manager/...`
- Shizuku JNI SPAKE2：https://raw.githubusercontent.com/RikkaApps/Shizuku/master/manager/src/main/jni/adb_pairing.cpp
- adb-auto-enable README：https://raw.githubusercontent.com/mouldybread/adb-auto-enable/main/README.md
- adb-auto-enable AdbHelper.java：https://raw.githubusercontent.com/mouldybread/adb-auto-enable/main/app/src/main/java/com/tpn/adbautoenable/AdbHelper.java
- libadb-android：https://github.com/MuntashirAkon/libadb-android（v3.1.1，424 star）
- adb_mdns（HA 集成）：https://github.com/stevene1919/adb_mdns

### Issue / AOSP
- termux-packages #24984（protocol fault when pairing client，not-bug）：https://github.com/termux/termux-packages/issues/24984
- home-assistant/core #148359（Android 14 ADB 破坏）：https://github.com/home-assistant/core/issues/148359
- AOSP commit 2076c043（Add Settings.Global.ADB_WIFI_ENABLED + AdbService observer）：https://github.com/aosp-mirror/platform_frameworks_base/commit/2076c043
- AOSP commit 209bb313（Remove keys from adb_keys after period of inactivity，adb_allowed_connection_time 起源）：https://github.com/aosp-mirror/platform_frameworks_base/commit/209bb313834c9b7330eb819ea0f0d5f4e2af25cc
- AOSP Gerrit r.android.com/2128832（Shizuku BootReceiver 引用，A13 起 App 写生效；被墙未读）：https://r.android.com/2128832
- tailscale issue #1990（Android adb only listens on Wifi IP；内部文档引用）

### Release notes / 文档
- SDK Platform Tools release notes（34.0.5 protocol fault 报错引入、37.0.0 libadbmdns 默认）：https://developer.android.google.cn/tools/releases/platform-tools（镜像 android-docs.cn 抓取）
- 官方：https://developer.android.com/tools/releases/platform-tools

### 社区生态（commit search 命中，2026-12）
- BackSlasher/shamash（AdbKeeper）、kasimeka/kirizuku、jessepwj/daily-pilot、m00sfett/KeepADB、vicparramain/kodyfin、rushiranpise/Shizuku-Next、MateusCelestinoProX/adb-glass-sentinel、DesktopECHO/ika、sullrich/ah4c、BierDav/prism、v1b3coder/adb-anywhere、YNWho-0/idle_obelisk_bot、wuhaiyuan-byte/mobile_auto_qa、ArchChen1/gaokun-coloros

### 内部文档（QCode 团队）
- /home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-同机adb自调-调研与方案-20261208.md（kairusds gist、rigacci wiki、--one-device）
- /home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-同机adb自调-优雅方案v2-20261208.md（LADB/Shizuku/embedded-Shizuku 拆解、隔离六条）
- /home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-同机adb-LADB对齐方案-fix11-20261208.md（LADB v2.6 源码拆解、P26 实测）
- /home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-mDNS实机调研-20261209.md（N5 闭环打通、两套 mDNS 栈）
- /home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-fix18-连接闭环修复-20261209.md（pair/connect 接口绑定、connectHosts）
- /home/zealotq/WorkBuddy/2026-12-09-18-00-14/P26-QCode-P2验证报告-20261209.md（AdbController 551 行链路、5038 挂账、R4-R6）

### 本次调研素材落盘
- /tmp/t4research/（LADB/Shizuku/adb-auto-enable 源码、libadb.so、README、tree）

---

## 附：调研缺口（下次可补）

1. **r.android.com/2128832 原文**（Gerrit 被墙）——确认 A13 起 App 写 adb_wifi_enabled 生效的具体变更内容。
2. **AOSP commit 209bb313 diff**（rate limit 耗尽未读）——确认 adb_allowed_connection_time 的默认值与单位（毫秒？天？）。
3. **kairusds gist URL**（gist.github.com 被墙）——内部文档只记了内容没记链接。
4. **QCode discoverPort 是否做 IP 过滤**——需读 AdbController.kt 当前源码确认缺口②是否真实存在。
5. **ColorOS 写保护 vs 网络授权回滚的判定**——N5 上 App 侧写入后读回测试（§6.4 验证 4）。
6. **LADB-Shizuku 不兼容的根因**——README 只说现象；【推测】与同机 adbd TLS 连接数/授权列表竞争有关，可在 LADB issues 里翻（59 open issue 未逐个查）。