# QCode 全社区调研：内存/效率 + 可扩展缺口（14 项）

> 2026-12-11 调研。对象：`zcode-P26`（QCode v1.7.0，记 `$ROOT`）。
> 任务：为 06-工具链.md 七节缺口总表里的**内存/效率 + 可扩展**这批缺口（14 项）找社区优雅解法——谁解决过、怎么解的、QCode 能不能 adopt、落点在哪、代价多大、有没有比社区更优雅的。
> 方法：本地源码实读（EngineEnv/EngineController/EngineService/main.mjs/build-engine.mjs/modules/*/fetch-termux-tools.py/ZCodeServices.kt/build.gradle.kts/patches/*）+ GitHub API（jackwener/DSH-Android 树+文件、TANGZHUO12/zcode-android@5648554 树+文件、nodejs/node deps/v8、termux/termux-packages）+ 本地 Node 24.14.0 二进制 `--v8-options` 实测 + 内部调研文档（t1/t3/t5、内存基线 P0-1、内存电耗方案、lite 完整方案/轻量化调研、两份 research agent 报告）。
> 标注：**【实证】**= 读到文件原文 / 命令输出 / API 返回；**【推测】**= 由实证推断。
> 评级口径：**🟢 白捡现成答案**（社区有可直接 adopt 的实现）/ **🟡 要自己写**（模式清楚但 QCode 侧要动手）/ **🔴 设计取舍不动**（延后或取舍即答案）。

---

## 缺口 1 · 2b 内存线（V8 三件套 / MCP 收敛 / 闲置还页 / 优雅退出 / loop-watch / 灭屏）

**现状【实证】**：`EngineEnv.kt` 只设 `--max-old-space-size=1536`（`HEAP_MB` 写死，注释「P26 有 12GB 内存」）；基线 22 进程 PSS 195MB / Swap 643MB——zcode-cli ×2 闲置 Swap 296MB（46%）+ MCP ×5 各 RSS ~11MB（Swap 13%）+ :engine 80MB PSS。loop-watch 0.5s 拍 + 1s 看（`main.mjs startLoopWatch`）。EngineService 只有任务期 WakeLock + `onTaskRemoved` 杀进程，无闲置停止。

### 1a. V8 堆调优——社区解法

**① 涂鸦竖屏 1.6.2 的 heapMbFor（缺口 1 的现成答案）【实证：TANGZHUO12/zcode-android@5648554】**

- `android/app/src/main/java/com/tangzhuo/zcode/engine/EngineEnv.kt`：
  ```kotlin
  private const val HEAP_PERCENT = 15
  private const val HEAP_MIN_MB = 512
  /** 设备总内存是多少字节，引擎的堆上限就是多少 MB：内存的 15%，最少 512MB（再低 Node 自己都跑不顺）。 */
  fun heapMbFor(totalRamBytes: Long): Int = (totalRamBytes / MB * HEAP_PERCENT / 100).toInt().coerceAtLeast(HEAP_MIN_MB)
  ```
  `nodeArgv`/`apply` 都收 `heapMb: Int` 参数；`nodeOptions = RUNTIME_NODE_OPTIONS + "--max-old-space-size=$heapMb" + jitless`。注释明说动机：「之前写死 1536MB，是按 12GB 的方屏机定的，换到内存小的手机上不合适」。
- `EngineService.kt:102-112`：`ActivityManager.MemoryInfo().totalMem` → `heapMbFor` → 日志 `heap=${heapMb}MB of ${totalMem}MB`。
- **`EngineEnvTest.kt` 三个测试**：15% 算例（7683100kB→1125 / 12000MB→1800 / 6000→900 / 4000→600）、地板（1024MB→512、0→512）、argv 接线（`--max-old-space-size=1125` 在 options 里、入口/预载排最后）。
- t5 文档已把它列进 B1 重放清单（「EngineEnv（heapMbFor）」，方屏 v1.5.7 回灌 30 文件之一）。【实证：docs/research/t5:302/389】

**② DSH-Android 的内存方案——不是 V8 flag，是「引擎闲置 5 分钟停止」【实证：jackwener/DSH-Android@f38c8bce】**

- `core/engine/EngineKeepAlive.kt`（41 行）KDoc 原文：「**By default the engine runs on demand: EngineManager stops it 5 minutes after the last turn**, and Android then reaps the empty `:engine` process. Plugins that work on their own (a heartbeat timer, a QQ/Telegram bot connection) live inside that process, so they stop too. With the setting on, the engine is started at app start, boot and app update, is never stopped for idling… and its foreground service is START_STICKY」+ `mayStopWhenIdle(keepAlive, running, accountBusy)` + `suggest()`（BACKGROUND_HINTS：heartbeat/cron/scheduler/qq/telegram/bot… 猜哪些插件要常驻）。
- `core/engine/EngineManager.kt`（638 行）：`IDLE_MS = 5 * 60_000L`（:634）；`scheduleIdleShutdown()`（:421，「Called when there is no running work; stops the engine after IDLE_MS (never with 引擎常驻)」）；`shutdownLocked()`（:460 附近）——**优雅退出三步**：`sdk.request("shutdown")` RPC（3s 超时）→ `teardown(generation)` → 5s 内没死才 `killEngineProcess()`；`keepAlive(restored)`（:437）；`setKeepAlive(on)`（:451）。
- `core/engine/EngineRuntimeEnv.kt`（187 行）：**没有任何 V8 堆 flag**——只有 happy-eyeballs 1500ms + `--jitless` 兼容模式（#66，Android 16 PAC SIGSEGV，`JIT_CRASHES=2` 连崩自动开）+ 用户自填 Node 参数（`DSH_ENGINE_NODE_OPTIONS`，`REFUSED_EXTRA_OPTIONS` 黑名单挡 `--require/-e/--inspect/--test…` + `parseExtraNodeOptions`/`rejectedNodeOptions` 把被拒的 token 报回设置页）。
- README:119「引擎按需运行：默认任务结束 5 分钟后引擎就停止……设置 → 关于 → 后台保活 打开『引擎常驻』」。【实证】

**③ Node/V8 社区——memory reducer 默认就在，`--max-executable-size` 已经死了【实证：本地 Node 24.14.0 二进制 + nodejs/node deps/v8】**

- `node --v8-options` 实测（Node 24.14.0）：`--memory-reducer` **default: --memory-reducer**（开）；`--memory-reducer-favors-memory`（GC 带 ReduceMemoryFootprint）；`--memory-reducer-for-small-heaps`；`--memory-reducer-gc-count=2`；`--gc-memory-reducer-start-delay-ms=8000`；`--max-semi-space-size` default 0（auto）。
- `deps/v8/src/heap/memory-reducer.cc/h`：自动机 DONE/WAIT/RUN——「detect transition of the mutator from high allocation phase to low allocation phase and to collect potential garbage」；js 调用率 + 分配率都低（或 `optimize_for_memory`）才起 incremental marking；`kWatchdogDelayMs=100_000`；另有 `LimitBasedMemoryReducer`（`--memory-reducer-limit-based`）。**即 Node 24 闲置收缩是内建的，不用写代码——前提是堆里真有可收的垃圾、且事件循环有空跑 timer task。**
- **`--max-executable-size` 在 Node 24 不存在**：`--v8-options | grep executable` 只有 `--jitless`；`deps/v8/src/flags/flag-definitions.h`（main）无 `max_executable_size`；nodejs/node 全库 code search 0 命中。它是 Node 8 时代的 flag（dmcquay 2017 博客那篇）；现代 V8 的 code range 是内部保留（只剩 `--trace-code-range-allocation`/`--better-code-range-allocation`/`--abort-on-far-code-range` 三个诊断 flag），**保留的是虚拟地址空间不是 RSS**。【实证 + 推测：内部文档「--max-executable-size=128 省 JIT 保留区（默认 512MB）」这条在 Node 24 上是空炮——flag 传进去要么被忽略要么报错，省不了内存】
- **`--max-old-space-size-percentage`（Node 24.6.0+ 原生 flag）**：`src/node_options.cc HandleMaxOldSpaceSizePercentage`——`uv_get_total_memory()` 或 `uv_get_constrained_memory()`（cgroup 限制优先），指针压缩下 `min(total, 4GiB)`，**takes precedence over --max-old-space-size**。PR 2025-07-28 合入、v24.6.0 backport（2025-08-12）。QCode 的 libnode 是 Node 24.22.1 → **有这个 flag**。【实证】
- V8 的 madvise 落点：`deps/v8` 里 4 个文件用 madvise——`base/platform/platform-posix.cc`（MADV_DONTFORK）、`sandbox/sandbox.cc`、`heap/memory-allocator.cc`、`wasm/wasm-code-manager.cc`。即 **V8 堆页的 decommit/还页是 V8 自己在 GC 收缩时做的**（memory-allocator），Node 层没有独立的 madvise 通道。【实证】

### 1b. MCP 收敛 + 闲置退出——0003 是现成答案【实证：/tmp/0003.patch + 上游源码】

- **竖屏线 0003-agent-and-session-idle-reclaim**（1.6.1，三个 hunk）：
  1. `session-resident-pool.ts`：常驻池 8/16/10 分钟 → **2/4/5 分钟**，三个常数全走环境变量（`ZCODE_SESSION_RESIDENT_TARGET`/`_HIGH_WATER`/`_IDLE_MS`）；「判定条件一个没改（没在跑、没有待确认、没有排队、没有界面在订阅才算空闲）」。
  2. `node.ts`：`createZCodeAgentService({ idleTimeoutMs: Number(process.env.ZCODE_AGENT_IDLE_TIMEOUT_MS) || 30 * 60_000 })`——「智能体进程本身空闲就**整棵回收（含挂在上面的工具服务子进程）**。官方桌面版不传这个值、进程永不回收；手机上每个工作区一个进程约 200MB……2026-12-09 在小小米真机上量到 24 个」。
  3. `zcodeAgentService.ts`：插件管理进程 `idleTimeoutMs` 10 分钟（`ZCODE_PLUGIN_AGENT_IDLE_TIMEOUT_MS`）。
- **上游 seam 已存在**：`packages/services/src/zcode-agent/zcodeAgentProcessManager.ts:98` `idleTimeoutMs?: number`、:721「主动回收整棵进程树（含挂在其下的 MCP 子进程）。归因为 expected/idle-timeout」——0003 只是把常数接进去，**MCP ×5 是 zcode-cli 的子进程，agent 整棵回收时跟着死**。即「MCP 进程收敛」的闲置态答案 = 0003（不用改 MCP 登记机制）；活跃态的 5 个 server 是设计如此（首次调用 spawn、会话期常驻）。
- t1 实测：0003 在 v4.2.0（82a618d）`git apply --check` **exit=0 干净**；唯一注意项——v4.2.0 改了 parked 子代理语义（后台子代理有工作时 parked 不结束），真机要观察 parked 会不会被 30 分钟误收（判定条件没被上游改，低概率）。【实证：docs/research/t1:159-163/246/271】
- 会话状态红线：M4 5.1 已验证「会话状态全部落盘 SQLite 可恢复」——回收不丢状态。【实证：内存电耗方案 P1-4】

### 1c. 还页（madvise）/ loop-watch / 灭屏

- **还页**：Android 官方 Page Advice = `madvise(MADV_DONTNEED)` 主动还页（立即释放匿名页与 ZRAM 槽）【实证：内存电耗方案引】。但 Node 侧没有现成 API 触发——V8 的还页跟着 memory reducer 的 GC 收缩走（1a③）。**QCode 条件下更优雅的还页 = 不还页、直接退进程**（0003 整棵回收 + DSH 5 分钟引擎停止）：会话在 SQLite、MCP 是子进程、还页省的是「退不掉但闲置」的中间态。madvise 自写（JNI 或 node addon）代价高、收益与 0003 重叠——**0003 落地后 madvise 这条可以不做**。
- **loop-watch 放宽**：内部方案 P2-6「beat 0.5s→2s、watch 1s→2s（发现卡死的延迟 2s→4s），闲置唤醒频率降 4 倍，零风险」。社区无对照（pi-phone 原创 0.5s 拍）——**自己改两个常数**。
- **灭屏策略**：内部方案 P2-8「灭屏 + 无任务时定时器放宽到 10s，亮屏/来任务恢复；sshd 独立进程不受影响」。DSH 对照：RomKeepAlive.kt 是 ROM 自启动白名单（不是灭屏）；EngineManager 的 `scheduleIdleShutdown` 不看屏幕状态——**DSH 的答案是「闲置 5 分钟停引擎」本身就把灭屏场景覆盖了**（灭屏 → 无任务 → 5 分钟 → 引擎停 → Android 收空进程）。QCode adopt 0003 + 引擎闲置停止后，灭屏策略只剩「定时器放宽」这点小收益。

### QCode adopt 落点 + 代价 + 评级

| 子项 | 落点 | 代价 | 评级 |
|---|---|---|---|
| heapMbFor 动态堆 | `EngineEnv.kt`（抄竖屏 15%/512 地板）+ `EngineService.kt`（MemoryInfo.totalMem 传参）+ `EngineEnvTest.kt`（抄 3 测试）——**B1 重放已立项** | 半小时（代码现成） | 🟢 白捡 |
| `--max-semi-space-size=8` | `EngineEnv.nodeOptions()` 加一个 flag（与 heapMb 同处） | 一行 + P26 长会话 A/B（GC 频率 vs RSS） | 🟢 白捡（要 A/B 验证） |
| `--max-executable-size=128` | **不做**——Node 24 无此 flag（实证），code range 是虚拟保留不占 RSS | 0（从计划里划掉） | 🔴 取舍即答案 |
| 闲置还页 madvise | **被 0003 覆盖**——不做自写 madvise；V8 memory reducer 默认开（实证），堆内收缩免费获得 | 0 | 🔴 取舍即答案 |
| MCP 收敛 + zcode-cli 优雅退出 | **采用 0003 补丁**（`engine/patches/0003-*.patch`，t1 实测 v4.2.0 干净）+ 三个环境变量按设备调 | 1h（补丁采用）+ 真机验证 parked 误收 | 🟢 白捡 |
| 引擎闲置停止（:engine 本体） | DSH 范式：`EngineController` 加 `scheduleIdleShutdown`（无任务 5 分钟 → `EngineService.ACTION_STOP`）+ 保活开关（EnginePrefs）——QCode 已有 `setTaskRunning` 通道，AppModel 知道任务状态 | 半天-1 天（要设计「ssh 连入算不算活跃」——sshd 是独立进程，引擎停了 ssh 还在，但智能体工具没了） | 🟡 要自己写（DSH 背书） |
| loop-watch 放宽 | `main.mjs startLoopWatch` 两个常数 500→2000 / 1000→2000 | 十分钟 | 🟢 白捡 |
| 灭屏策略 | 0003 + 引擎闲置停止落地后只剩定时器放宽——**延后** | — | 🔴 取舍即答案 |

**比社区更优雅的点**：QCode 的 `EngineController.setTaskRunning` 已经是「界面进程转告引擎任务状态」的现成通道（DSH 是 EngineManager 自己持有 sessions/account 状态）——闲置停止的判定信号 QCode 比 DSH 还好拿。另外 DSH 的 `DSH_ENGINE_NODE_OPTIONS` 用户自填参数 + 黑名单校验模式，值得 QCode 在设置页照搬（排障时不用重编包就能试 V8 flag）。

---

## 缺口 2 · 2c 体积线（flavor `edition` full/lite，砍 ~50-60MB）

**现状【实证】**：APK 158.6MB（lib 82.9 + assets 73.8 含 build-tools.zip 30 + engine.zip 16.4 + chaquopy 11.9 + dex 15.3 R8）。lite 要砍：build-tools.zip 30 + Chaquopy 16 + esbuild 4.5 + Termux 便利工具 11 ≈ 50-60MB。`build.gradle.kts` 无 flavor（grep 0 命中）。

### 社区解法【实证：t3 调研 + gh api】

- **Chaquopy FAQ 原文**（chaquo.com/chaquopy/doc/current/faq.html「How can I make my app smaller?」）：「You can also try reducing the number of ABIs……**Because of the way Chaquopy packages its native components, the APK splits and app bundle features won't help much.** Instead, use a product flavor dimension」——Chaquopy 场景 splits/bundle 帮助不大，**官方点名用 flavor**。QCode 已 arm64-only（这刀已收），剩下就是 flavor。
- **FadCam（anonfaded/FadCam）双轨先例**（app/build.gradle.kts）：`buildConfigField("boolean","LITE_EDITION","false")`（defaultConfig）+ `TIER`/`ENABLE_PRO_REMINDER` per-variant 覆盖 + `productFlavors`（notesPro/calcPro/weatherPro，dimension="pro"，各带 `applicationIdSuffix` + `resValue("string","app_name",…)` + `manifestPlaceholders["appLabel"]`）+「Lite tiers are flavors of their own」+ ABI 策略按 tier 分（Full Pro arm64-only、Lite universal「~no native code」）。**QCode 与 FadCam 相反**：FadCam 是 lite 无原生代码，QCode 是 lite 砍原生代码（lib/assets）→ 体积收益全在裁剪不在 dex。
- **社区规模**：`BuildConfig.LITE` 全 GitHub 318 命中、`create("lite")` in build.gradle.kts 161 命中——常见模式。
- **官方模块化指南**：「应用模块……支持 build 变体→单应用模块可编译多个二进制」——单 :app + flavor 合法。
- **DFM（on-demand feature module）**：sideload 不走 Play → 不可行；**flavor 是 sideload 口径的对的路**（t3 刀 6）。
- **lite 双轨路径**（lite 完整方案 + t3 §6.2）：**先 C 后 A**——C 档 `BuildConfig.LITE` 运行时开关（功能 lite：设置页 18→4、页面 6→3、面板 5→1、引擎模块 10→3-4、砍开机登录；dex ~7-10MB + 运行时 22-62MB RSS），A 档 flavor `edition`（体积 lite：lib/assets 裁剪 ~50-60MB）。落点 ~105MB（DSH 101MB 基线 + 必要增量）。

### QCode adopt 落点 + 代价 + 评级

- **落点**：`android/app/build.gradle.kts` 加 `flavorDimensions += "edition"` + `create("full"){ buildConfigField("Boolean","LITE","false") }` + `create("lite"){ … "true" }`；lite 的 lib/assets 裁剪**不用动 sourceSets**——`zcode.nativeOut`/`zcode.engineOut` 两个 gradle property 已经参数化（build.gradle.kts:98-99），lite 出包 = `-Pzcode.nativeOut=../prebuilts/jniLibs-lite -Pzcode.engineOut=../../engine/out-lite`（fetch-termux-tools.py 按 lite profile 生成 jniLibs-lite，build-engine.mjs `--lite` 生成 out-lite）。Chaquopy 插件级裁剪是 A 档唯一硬骨头（FAQ 原文点名的 flavor dimension 场景）：lite variant 去插件 + `PythonService`/`PythonHost`/`python` 模块按 `BuildConfig.LITE` 跳过。
- **代价**：C 档 1-2 天（BuildConfig 开关 + 入口过滤 + 引擎模块 lite 标记）；A 档 2-3 天（flavor + lite prebuilts 目录 + Chaquopy 按 variant 去 + 出包脚本双轨）。
- **评级**：🟢 白捡（FadCam + Chaquopy FAQ + 官方指南三重背书，路径「先 C 后 A」已定）——但**整体延后**（2026-12-10 秦教授拍板：三台机器 151MB 都正常，轻量化不是当前痛点）。

---

## 缺口 3 · libnode.so 82MB「全量构建」——small-icu 重编省 5-10MB（中期）

**现状【实证】**：`android/prebuilts/jniLibs/arm64-v8a/libnode.so` = 82,049,240 字节（78.25MiB），readelf 段：.text 48.06MB / .rodata 18.38MB / .eh_frame 6.11MB / .data.rel.ro 1.31MB。docs/02:528「复用 DSH 的 libnode.so（24.22.1）」。t3 推断「DSH/QCode 的 libnode 是全量构建（full ICU + 全 builtins）」，对照 Termux nodejs 26.14.0 deb 仅 10.6MB。

### 社区解法——**t3 的推断错了，small-icu 已经是现成的**【实证：jackwener/DSH-Android native/build.sh】

- **DSH `native/build.sh`（283 行）configure 原文**：
  ```
  GYP_DEFINES="host_os=linux" ./configure \
    --shared \
    --dest-os=android --dest-cpu=arm64 --cross-compiling \
    --without-npm --without-corepack \
    --with-intl=small-icu \
    --without-node-snapshot \
    --ninja
  ```
  Node 24.22.1（NODE_SHA256 钉死）、NDK r29、host clang 19（或 USE_NDK_CLANG=1）、ccache 可选、`llvm-strip --strip-unneeded`、16KB page 对齐（`-Wl,-z,max-page-size=16384`）、`stage_check`（ELF/NEEDED 白名单/导出符号/Android ident note 全检）。**small-icu 从第一个 native commit（43bdab87，2026-10-28）就在**——QCode 复用的这份 libnode 已经是 small-icu + 无 snapshot + 无 npm 的裁剪构建。78MB 是「small-icu 共享库」的地板：.text 48MB（V8+Node C++ 本体，不关功能裁不动）+ .rodata 18.4MB（small ICU 数据 + V8 表 + builtins 数据）。
- **DSH `native/prebuilt.sh`（71 行）——内容寻址预编译分发**：release tag = `native-node<v24.22.1>-<sha256(build.sh+patches+engine-jni+dshnode 全文件)前10位>`，「change any of them and the tag changes」；`key/fetch/package/publish` 四命令；fetch 时 `sha256sum -c` 校验；**unstripped symbols 单独发**（`libnode.so#libnode.so (unstripped symbols)`）。QCode 的 fetch 流程可照搬（现在 libnode 是手工拷进 prebuilts 的）。
- **Termux nodejs 26.14.0 build.sh 对照**【实证：termux/termux-packages packages/nodejs/build.sh】：`--with-intl=system-icu`（ICU 79.1 host-build，链接 libicu 包）+ `--shared-cares --shared-ffi --shared-openssl --shared-sqlite --shared-zlib` + `--without-npm` + Google LLVM 23 host 编译器。**Termux 小是因为 system-icu 把 ICU 数据挪出 libnode**（libicu 是单独的包）+ 它是可执行文件不是共享库（导出符号少）。
- **剩余可裁选项**（全需重编，t3 §4.1 + 本次补充）：
  1. `-fvisibility=hidden` + version script → .dynsym/.dynstr 省 ~3MB（Node 导出符号极多；DSH 的 stage_check 已经在查导出符号白名单，说明 DSH 知道这个面）。
  2. LTO / `-Os` → .text 省 5-15MB【推测：V8 对 LTO 友好（Chromium 用），但 Node 官方构建不用 LTO，重编验证成本中】。
  3. system-icu（Termux 路线）→ ICU 数据挪进单独 libicu.so——**总量不省多少**（small-icu 数据 ~10MB 挪出去），只有「多个 node 二进制共享」时才值。QCode 只有一个 libnode → 不值。
  4. .eh_frame 6.11MB（异常展开表）——V8 用 C++ 异常，难去。

### QCode adopt 落点 + 代价 + 评级

- **落点**：缺口本身**先修正认知**——「small-icu 重编省 5-10MB」这条从计划里划掉（已经是 small-icu）。真要做中期瘦身：照 DSH `native/build.sh` + `prebuilt.sh` 建 QCode 自己的 native 构建（或干脆继续 fetch DSH release——内容寻址 tag 让「DSH 升级 Node」变成 `prebuilt.sh fetch` 一条命令），加 `-fvisibility=hidden`（~3MB）+ 试 LTO/-Os（A/B 出包对比）。
- **代价**：认知修正 0；visibility 重编 ~半天（DSH build.sh 现成）；LTO 实验 1-2 天【推测】。
- **评级**：🟢 白捡（**答案就是「已经做过了」**——DSH build.sh 实证 small-icu 在第一个 commit 就有）+ 中期选项 🟡（visibility/LTO 要自己试）。**这是 14 项里「调研纠偏」收益最大的一条**：t3 的「全量构建」推断被一手构建脚本推翻。

---

## 缺口 4 · statusFile 无 readyAt（启动耗时只在 logcat）

**现状【实证】**：`main.mjs writeStatus`（:332-358）字段 = pid/host/port/token/url/wsUrl/**startedAt**（写状态文件那一刻的墙钟 ISO）/version/三桥/safeMode/selfCheck/failed——**没有 readyMs/readyAt**。App 侧 `EngineController.watchStartup`（:223-248）每 200ms 轮询，ready 时 `Log.i(TAG, "engine ready on port ${port} after ${elapsedRealtime - startedAt} ms")`——**只在 logcat**。实测冷启动 2215-3832ms（三台）。

### 社区解法

- **DSH-Android EngineManager**【实证：EngineManager.kt:110/397/402】：`var startupMillis: Long = 0; private set` + 启动完成时 `startupMillis = System.currentTimeMillis() - t0` + **分段日志**「engine gen $gen ready in ${startupMillis}ms (bind ${tBound - t0}, boot ${tBooted - tBound}, initialize ${…})」——App 侧结构化记录 + bind/boot/initialize 三段分解。DSH 不用 statusFile（AIDL/JsonRpcPeer 直连），所以它的 readyAt 活在内存里。
- **ZCode 上游**：`scripts/zcode-distribution/runner.mjs` 无 writeStatus（grep 0 命中）——statusFile 是 QCode 自己的交接机制（两进程只通过文件交接，EngineController KDoc 原文）。上游没有现成 readyAt 可抄。
- **Node 侧真进程启动时刻**：`/proc/self/stat` 第 22 字段 starttime（clock ticks since boot）+ `/proc/uptime`——main.mjs 里 `Date.now() - (starttime/HZ)` 可得「node 进程出生 → ready」的真耗时（含 libnode 初始化 + 模块装配 + 服务端启动，比 App 侧 elapsedRealtime 更贴近引擎本体）。QCode 的 `verifyEnginePid` 已经在读 /proc/<pid>/stat 第 22 字段（孤儿守卫四重验证之一）——**读法现成**。

### QCode adopt 落点 + 代价 + 评级

- **落点**：`engine/main.mjs`——文件头记 `const bootT0 = readProcStarttime()`（或简单点：`process.hrtime` 不行，进程出生才是靶子；用 /proc/self/stat starttime + /proc/uptime 换算），`writeStatus` 加 `readyMs: Date.now() - bootT0`（或 `readyAt` 墙钟 + `readyMs` 耗时双字段）；`EngineController.liveStatus()` 的 `Status` data class 加对应字段，`watchStartup` 的 logcat 行改读 statusFile 的 readyMs（App 侧 elapsedRealtime 与引擎侧 readyMs 双口径对照——差值就是「startForegroundService → node 出生」的 App 侧开销）。可选：照 DSH 把 readyMs 追加进 `files/logs/startup.log`（结构化历史，排障不用 logcat）。
- **代价**：十分钟-半小时（06-工具链.md 七节自己估的「main.mjs writeStatus 加一个字段——十分钟」）。
- **评级**：🟢 白捡（DSH startupMillis 分段模式背书 + QCode 自己的 /proc 读法现成）。

---

## 缺口 5 · install -r 后引擎不起（要 force-stop 再拉）

**现状【实证：docs/04:1856】**：「`install -r` 后第一次 monkey 拉起，app 进程活了（pid 25721）但**引擎没起**（engine-status.json 没了、logcat 无 EngineController、python 桥 ECONNREFUSED）——`am force-stop` + 重新拉起才触发引擎冷启动（3832ms ready）。install 杀进程后 monkey 拉起的启动没走 EngineService 的引擎引导，force-stop 清干净再拉才行。」

### 根因分析 + 社区解法

- **根因候选【推测，由实证推断】**：`pm install -r` 杀进程是**异步的**（AMS 先标记 dying，进程组 kill 随后）；monkey 的 `am start` 紧跟其后时 **AMS 认为 app「已在运行」**（stale task / dying 进程还挂着）→ 不创建新进程、不重走 `Activity.onCreate` → `AppModel.init`（:391 `engine.start()`）没执行 → logcat 无 EngineController。force-stop 把 stale task/进程状态清干净，monkey 才触发真冷启动。三个症状全对上：app 进程活（dying 残留）、无 EngineController 日志（init 没跑）、statusFile 没了（旧引擎被 install 杀、新引擎没起）。
- **DSH-Android 的对照**【实证：EngineKeepAlive.kt KDoc】：「With the setting on, the engine is started at **app start, boot and app update**」——DSH 把「app update」列为引擎启动的三个触发点之一（EngineManager.keepAlive 在 update 后主动拉）。即 DSH 的答案：**更新事件是引擎生命周期的一等公民**，不靠 monkey 碰运气。
- **Google 官方流程**：`adb install -r` + `adb shell monkey -p <pkg> 1` 是官方推荐的装机拉起组合；已知坑的社区标准解就是 **install 后先 `am force-stop` 再 monkey**（AOSP 文档/StackOverflow 常见答案【推测：未逐条 fetch，社区常识级】）。
- **QCode 已有的半套答案**【实证：EngineController.kt:122-127】：`start()` 里 `startForegroundService` 失败（AMS 对 force-stop 后立刻启动的 App 拒绝拉起前台服务，SecurityException "process is bad"）已经改成**按退避重试**（复用 lost() 的退避 + 熔断）——扛的是「force-stop 后太早拉」这个反方向坑。正方向（install -r 后 monkey 拉不起）还没扛。

### QCode adopt 落点 + 代价 + 评级

- **落点（三层，按优雅度排）**：
  1. **运维层（最便宜）**：推送脚本固化「install -r → `am force-stop com.tangzhuo.zcode` → monkey」三连（tools/device.sh 加一个 `install-and-launch` 子命令；RUNBOOK §六推送表同步）。代价：半小时。
  2. **App 层（治本）**：`AppModel`/`MainActivity` 检测「刚更新」——`PackageInfo.lastUpdateTime`（或 `ApplicationInfo` 的 versionCode）与进程启动时刻比较，**进程比包旧 = install -r 杀了引擎但 AppModel 没重跑** → 主动 `engine.start()` 补一次。更稳的变体：`EngineController.start()` 已经幂等（liveStatus 验活 + 孤儿守卫），在 `onResume` 加「state 是 Down 且 wantRunning 且无任务 → start()」的自愈钩子。代价：半天。
  3. **引擎层（DSH 范式）**：EngineService 的 `onStartCommand(null)`（系统重建服务但进程里没 Node）已经 `shutdown()` 自杀——配合 2 的自愈钩子，「服务被重建但引擎没起」也能收敛。代价：含在 2 里。
- **评级**：🟡 要自己写（根因是 AMS stale task 竞态，社区只有「force-stop 再拉」的运维解；App 层自愈是 QCode 自己的条件——`lastUpdateTime` 检测 + 幂等 start 都是现成件）。**先做 1（运维层）止血，2 随 1B 壳层同步搭车**。

---

## 缺口 6 · build-engine.mjs cp 清单手写（加新模块带新文件要动第 2 处）

**现状【实证：build-engine.mjs:246-292】**：「本项目的五个脚本」起头（实际 ~25 个 cp 条目）——main.mjs/android-env.cjs/file-guard.cjs/hardline.cjs/browser-bridge.mjs/browser-mcp.mjs/ssh-bridge.mjs/ssh//python-bridge.mjs/python-mcp.mjs/diag.mjs/builtin-skills.mjs/qwen-provider.mjs/build-tools.mjs/bashrc.mjs/npm-tools.mjs/build-tools//vendor//npm//git//openviking//documents//skills//modules//modules-boot.mjs 逐个手写。`modules/` 目录整体拷（:290），但**模块的实现文件不在 modules/<id>/ 里**——`modules/browser/index.mjs` 用 `import("../../browser-bridge.mjs")` 跨出目录引用（stage 里 `../../` 正好是 stage 根）。可扩展报告原话：「加一个模块带新文件 = +1 处 cp 清单——这是当前模块系统唯一的『非目录扫描』残留」。

### 社区解法

- **convention over configuration**（Gradle sourceSets / Rails 约定优于配置的同款哲学）：QCode 自己的 `modules/index.mjs` 注释已经写了设计意图——「加一个能力 = 加一个 `modules/xxx/` 目录，这里和 main.mjs 都不用改。**build-engine.mjs 也是扫这个目录自动收集（不再硬编码每个文件）**」——但 build-engine 实际只自动收集了 `modules/` 目录本身，目录外的实现文件还是手写 cp。**约定已经立了，差最后一步把实现文件挪进约定里**。
- **DSH-Android 对照**【实证：js/packages/bundle-android/】：DSH 的引擎侧文件全在 `bundle-android` 一个包里（boot.js/android-env.cjs/main.mjs 同目录），没有 modules/ 拆分——QCode 的 10 模块注册表比 DSH 更进一格，cp 清单是 QCode 自己的新问题。
- **saturn-agent 对照**【实证：t3 §4.5】：`runtime/import_termux.py` 的 WANT/SKIP 清单 + `usr-data.zip`（数据文件与可执行文件分离）——「清单驱动 + 目录约定」的 agent 类应用打包范式。

### QCode adopt 落点 + 代价 + 评级

- **落点（重构 modules/ 目录结构）**：
  1. **实现文件挪进模块目录**：`browser-bridge.mjs` + `browser-mcp.mjs` → `modules/browser/`；`python-bridge.mjs` + `python-mcp.mjs` → `modules/python/`；`ssh-bridge.mjs` → `modules/ssh/`（ssh/ 配置目录跟着挪或留根）；`qwen-provider.mjs` → `modules/qwen-provider/`；`builtin-skills.mjs` → `modules/builtin-skills/`（skills/ 数据目录留根或挪）；`build-tools.mjs` → `modules/build-tools/`；`npm-tools.mjs` → `modules/npm-tools/`。index.mjs 的 import 改 `./browser-bridge.mjs`（目录内相对路径）。
  2. **根清单只剩真全局文件**：main.mjs / android-env.cjs / file-guard.cjs / hardline.cjs / modules-boot.mjs / diag.mjs / bashrc.mjs（build-tools 与 npm-tools 共用——放 `modules/_shared/` 或留根）+ vendor/ + npm/ + git/ + documents/ + openviking/ + skills/（数据目录）。
  3. **构建期交叉校验兜底**（照现有 switch cross-check 的模式，build-engine.mjs:338-376 同款）：扫 `modules/*/index.mjs` 的所有 `import("…")`，断言目标在 stage 里存在——**漏拷/挪漏直接报错不出包**，cp 清单就算再手写也漏不了。
- **代价**：1 天（06-工具链.md 七节自估「重构 modules/ 目录结构——1 天」）+ 测试（test-modules.mjs / test-browser-bridge.mjs 等 import 路径跟着改）。
- **评级**：🟡 要自己写（无社区现成实现，但**约定是 QCode 自己立的**——modules/index.mjs 注释已经承诺「加目录即加模块」，这是兑现承诺 + 加构建期断言）。**比社区更优雅**：DSH/saturn-agent 都没有「模块目录 + 构建期 import 断言」这层，QCode 的 10 模块注册表 + 双向交叉校验是同类里最完整的。

---

## 缺口 7 · Termux COMMANDS 单一平铺清单，无 lite 子集 profile

**现状【实证：fetch-termux-tools.py:80-94】**：`COMMANDS` 37 个包名平铺（coreutils/findutils/grep/…/tmux/strace/lsof/psmisc/dash/mksh）→ 展开 228 命令 / 89 包 / jniLibs 226 文件。lite 要 228→~60（砍 tmux/strace/lsof/psmisc/htop/ncdu/less/nano/dos2unix/wget/socat/net-tools/iproute2 + 依赖链）。

### 社区解法

- **saturn-agent（gouravraghuwanshi/saturn-agent）`runtime/import_termux.py`**【实证：t3 §4.5，gh raw】：同款机制（解析包索引 + 依赖闭包 + .deb 验 SHA-256 + 解包 + `libx_<name>.so` 改名 + DT_NEEDED/DT_SONAME 原地改写 + 硬编码 Termux 路径重写 + 数据文件进 `assets/usr-data.zip`），**关键差异 = WANT 只有 9 个包**（nodejs-lts/bash/git/ripgrep/fd/curl/ca-certificates/gh/openssh）+ SKIP 5 个——「按需工具子集」的社区实证：agent 类应用不需要全量 89 包，按实际要跑的命令挑。
- **QCode 机制现成**【实证：可扩展报告 A2】：「裁子集 = 改 COMMANDS 清单——**机制现成，只改清单**」；lock 文件（termux.lock.json）按清单展开依赖闭包；EngineInstaller 读 assets/termux-links.json 建链接 + purgeForeignLinks 白名单校验（**lite 的 links json 换了，野链接清洗自动跟着换**——Kotlin 侧零改动）。

### QCode adopt 落点 + 代价 + 评级

- **落点**：`fetch-termux-tools.py` 加 `PROFILES = {"full": COMMANDS, "lite": LITE_COMMANDS}`（lite 清单 = lite 方案 §2.4 的保留集：coreutils/findutils/grep/sed/gawk/tar/gzip/bzip2/zstd/diffutils/patch/which/file/iconv/dash/mksh/curl/git/make/unzip/zip/procps/tree/fd/jq + android-tools 若留 adb）+ `--profile lite` CLI 参数 → 锁文件/links json/jniLibs 各出一份（`termux.lock.lite.json` / `jniLibs-lite/`）。Gradle 侧 `zcode.nativeOut` property 指 lite 目录（缺口 2 的 A 档已铺好）。
- **代价**：半天（清单 + 参数 + 跑一遍 `--update-lock` 出 lite 锁文件；依赖闭包自动展开）。
- **评级**：🟢 白捡（saturn-agent 9 包子集先例 + QCode 机制现成「只改清单」）。**延后**（跟 2c A 档一起，lite 拍板时做）。

---

## 缺口 8 · 无 flavor/LITE 雏形（build.gradle.kts grep 0 命中）

**现状【实证】**：`grep -rn "flavor|productFlavors|buildConfigField|LITE|edition"` 在 build.gradle.kts / settings.gradle.kts / 全部 Kotlin 源码 = **0 命中**。`buildFeatures { buildConfig = true }` 已开（BuildConfig 类存在，加字段即可）。单 :app 模块。Chaquopy 17.2.0 顶层插件。

### 社区解法

与缺口 2 同源（FadCam LITE_EDITION + Chaquopy FAQ flavor dimension + 官方「单应用模块支持 build 变体」+ BuildConfig.LITE 318 命中）——**缺口 8 是缺口 2 的「雏形状态」描述**，解法就是缺口 2 的「先 C 后 A」：

- **C 档雏形（最小一步）**：`defaultConfig { buildConfigField("Boolean", "LITE", "false") }` 一个字段 + 调用点 `if (BuildConfig.LITE)` 过滤入口——**连 flavor 都不用加**，一个 buildConfigField 就是「LITE 雏形」。FadCam 的 `LITE_EDITION` 就住在 defaultConfig（per-variant 覆盖才进 flavor）。
- **A 档**：flavor dimension `edition`（缺口 2 落点）。

### QCode adopt 落点 + 代价 + 评级

- **落点**：`android/app/build.gradle.kts` defaultConfig 加 `buildConfigField`（C 档雏形，半小时）；flavor `edition`（A 档，缺口 2）。
- **代价**：C 档半小时（字段）+ 1-2 天（入口过滤接线）；A 档 2-3 天。
- **评级**：🟢 白捡（同缺口 2）。**与缺口 2 合并执行**——报告里 2/8 是同一刀的两段（C 档先、A 档后），延后拍板。

---

## 缺口 9 · 门面孤儿 KDoc + 「第五个 service」×2 编号笔误

**现状【实证：ZCodeServices.kt（193 行，原 969）】**：
- **编号笔误**：:85「插件管理的服务（C 档拆分的**第五个** service）」（plugin）+ :88「项目与文件的服务：……（C 档拆分的**第五个** service）」（project）——两个「第五个」，project 应是第六个。
- **孤儿 KDoc**（函数搬进 6 service 后留下的文档注释，下面没有函数）：:105-108（握手 KDoc 悬在「── 会话 ──」小节头上）、:116-134（整个项目树 / 添加项目 / 永久删除预检 / 标记已读 四块）、:137-148（模型目录 / 应用用量 / 套餐用量 三块）、:151-154（任务实时状态订阅）、:155-157（「某一轮的文件改动」「输入框要用的目录」两个空小节头）。

### 社区解法

无社区对照——**QCode 自己的 C 档拆分残留**（969→193 拆 6 service 时「兼容期委托」没扫干净）。同类先例：DSH-Android 的 EngineManager 拆分（638 行单文件，委托 getter 带 KDoc「委托给 [agent]」——QCode 的 handshaked/capabilities/hello 三个委托 getter 就是照这个模式写的，:91-101 是干净的）。

### QCode adopt 落点 + 代价 + 评级

- **落点**：`ZCodeServices.kt` 一个文件——:88「第五个」→「第六个」；孤儿 KDoc 二选一：**(a) 删**（函数已在 6 service 里，KDoc 跟着搬过去——若 service 类里已有就纯删）或 **(b) 留作小节索引**（把「── 任务与项目 ──」等小节头 + KDoc 改成一行注释指向持有它的 service：「// 任务与项目 → ZCodeAgentService」）。推荐 (b) 的变体：小节头保留、KDoc 压成「→ agent.service」指路注释——门面 193 行变成「频道 → service」的地图，比纯删更有审计价值。
- **代价**：半小时（06-工具链.md 七节自估「扫干净——半小时」）。
- **评级**：🟢 白捡（纯清理，无设计）。**🔴 高优先批次**（七节 🔴 表里就有它）。

---

## 缺口 10 · patches/README.md 过时（仍写「现在有两个」含 0002）

**现状【实证：engine/patches/README.md（28 行）】**：「补丁只改少量、集中的文件。**现在有两个**：0001-toolset-order-and-probe + **0002-git-snapshot-isomorphic-git**」——0002 已于 2026-12-10 退役（S2 撤销条件达成，SHIMS.md 有完整退役记录），patches/ 目录里只剩 0001 一个 .patch。SHIMS.md（73 行）是事实源（S1 现役/S2 退役/S3 preload 全登记）。

### 社区解法——**涂鸦竖屏的 README 就是现成模板**【实证：TANGZHUO12/zcode-android@5648554 engine/patches/README.md】

竖屏线同一个 README 的写法：「现在有两个：0001-toolset-order-and-probe + **0003-agent-and-session-idle-reclaim**（1.6.1）：照官方那套空闲回收改，数值比官方收紧——会话常驻池 8/16/10 分钟 → 2/4/5 分钟；智能体进程本身 30 分钟没请求整棵回收（官方永不回收）；插件管理那个进程 10 分钟。判定条件一个没改……三个数各有环境变量可调」+ **0002 用括号注记退役**（「（0002-git-snapshot-isomorphic-git.patch 在 1.6.2 退役：手机上有了真的 git 命令……从上游源码里撤掉的办法：`git apply --reverse` 那份补丁；已经撤过了。）」）。即竖屏线的答案：**README 跟着补丁走，退役的留一行注记（怎么撤的），现役的写全（改了什么 + 常数 + 环境变量）**。

### QCode adopt 落点 + 代价 + 评级

- **落点**：`engine/patches/README.md` 改一段——「现在有两个」→ 照竖屏线写法：0001（现役）+ 0002（括号注记退役，撤销条件 + `git apply --reverse` 撤法）+ **0003（若缺口 1 采用，照竖屏线原文抄）**；头部加一行「事实源是 SHIMS.md，本文件只列 .patch 清单」消双源漂移。
- **代价**：改一行-半小时（06-工具链.md 七节自估「改一行」）。
- **评级**：🟢 白捡（竖屏线 README 是逐字模板）。**🔴 高优先批次**（七节 🔴 表里就有它）。

---

## 缺口 11 · 非 switchable marker 6 个纯审计（功能变量 vs 审计标记没集中说明）

**现状【实证：modules/*/index.mjs 逐个提取 + EngineEnv.kt grep】**：10 模块的 marker 分三类——
- **真开关（switchable，EngineEnv 按 EngineModules 清单设 "1"/"0"）**：`QCODE_BROWSER_ENABLED`（browser）、`QCODE_SSH`（ssh）。
- **功能变量（EngineEnv 设值，模块 start 真读）**：`ZCODE_GIT_BUNDLE`（git，指 isomorphic-git bundle 路径）、`ZCODE_SIGNING_DIR`（build-tools，指签名密钥目录）。
- **纯审计标记（EngineEnv 不设、模块也不读，只是 index.mjs 里的登记字段）**：`QCODE_PYTHON`（python）、`QCODE_DOCUMENTS`（documents）、`QCODE_OPENVIKING`（openviking）、`QCODE_SKILLS`（builtin-skills）、`QCODE_NPM`（npm-tools）、`QCODE_QWEN`（qwen-provider）——**6 个**。
- `modules/index.mjs` 注释已点破：「没标 switchable 的模块（documents/git/…）不受开关控制，marker 只是审计标记」——但**读代码要逐个猜**哪个 marker 是哪类。

### 社区解法

- **DSH-Android 垫片纪律**【实证：SHIMS.md「和 DSH-Android 的对照」表】：「每条垫片有**唯一标记字符串 + 启动期/构建期自检断言 + 登记理由与撤销条件**」——DSH 的 marker 哲学是「标记必须可审计」，QCode 的 6 个纯审计 marker 正是这个哲学的延伸（标记在、没人读、但登记了 id/kind/order/reason/revoke）。
- **ZCode 上游 seam 文档**（CONTRACT.md / extension-host.md）：上游用「契约文档」集中说明扩展点的变量语义——QCode 的对应物是 EngineModules.kt KDoc + modules/index.mjs 注释，**散在两个文件里**。

### QCode adopt 落点 + 代价 + 评级

- **落点（三选一，按优雅度排）**：
  1. **EngineModules.kt 加一张「marker 分类表」KDoc**（最小）：object 里加注释块列三类（真开关 2 / 功能变量 2 / 纯审计 6）+ 每类一句语义。半小时。
  2. **modules/index.mjs 的 module 对象加 `markerKind: "switch" | "env" | "audit"` 字段**（构建期可校验）：build-engine 交叉校验顺手断言「markerKind=switch ↔ switchable:true ↔ EngineModules.kt 有接线」——**把「读代码要猜」变成「构建期报错」**。1 天（10 个 index.mjs 加字段 + 校验逻辑）。
  3. **docs/02 架构设计加一节「模块 marker 全景表」**（文档层）：照 A1 全景表（可扩展报告里已有现成表格）搬进 docs/02。半小时。
- **推荐**：1 + 3 先做（文档集中说明，半小时级），2 随缺口 6 的 modules/ 重构搭车（反正要动 10 个 index.mjs）。
- **评级**：🟢 白捡（设计如此，加集中说明——06-工具链.md 七节 🟢 表原话「设计如此（加集中说明）」）。

---

## 缺口 12 · fetch-termux-tools.py 4.5 步自动补的 PATCHES 条目不在源码里

**现状【实证：fetch-termux-tools.py:452-475】**：4.5 步「带版本号的库名自动改名」——扫 outputs 里 `lib*.so.N` 的库（VERSIONED 正则），改名成 `lib*.so`，**`PATCHES.append((out_name, base))` 运行时补进 PATCHES 列表**，第 5 步 `patch_needed` 据此把所有文件 NEEDED 里的旧名字原地改新。源码里的 PATCHES（:143-175，31 条）是手写的——**4.5 步补的条目（如 libncursesw.so.6→libncursesw.so）只活在运行序里**：跨机器复现 = 锁文件 + 脚本重跑才能重建（可扩展报告 A2 原话：「生成物依赖运行序的一个小坑」）。

### 社区解法

- **saturn-agent `import_termux.py`**【实证：t3 §4.5】：同款问题同款解——「版本 soname `libfoo.so.3` 变 `libfoo3.so`，DT_NEEDED/DT_SONAME 原地改写」，但 saturn-agent 是**在 patch 函数里按规则改写**（不是维护 (旧,新) 列表）——即「规则驱动」而非「清单驱动」。
- **ELF 改名的通用规则**（社区常识）：`lib*.so.N[.M]` → `lib*.so`（去版本号），NEEDED/SONAME 里同名替换，**新名字不长于旧名字**（QCode 注释：「补 \0」——原地改写不重排字符串表）。QCode 的 PATCHES 列表本质是这条规则的**展开缓存**。

### QCode adopt 落点 + 代价 + 评级

- **落点（两选一）**：
  1. **规则驱动（优雅）**：`patch_needed` 改成「扫 NEEDED 里所有匹配 `VERSIONED` 正则的名字 → 按规则算新名 → 原地改写」——**PATCHES 列表整个删掉**（31 条手写 + 4.5 步自动补全归一），4.5 步只负责改名 outputs 的 key，不再 append。复现 = 纯函数（锁文件 → 产物），无运行序依赖。代价：半天（patch_needed 重写 + 全量重跑对比 SHA256SUMS 验证逐字节一致）。
  2. **生成物落盘（保守）**：4.5 步补完后把完整 PATCHES（手写 + 自动）写进 `termux.lock.json` 或单独 `termux-renames.json`，下次跑先读它——复现靠锁文件不靠运行序。代价：两小时。
- **评级**：🟡 要自己写（方案 1 是 saturn-agent 范式的 QCode 化——规则驱动比清单驱动优雅，且**消掉「手写 31 条 + 自动补 N 条」的双源**）。**🟢 低优先**（七节 🟢 表「可复现性小坑」），但方案 1 一旦做，缺口 7 的 lite profile 也受益（清单更短）。

---

## 缺口 13 · pm install 被 SELinux 拦（AINOTE/P26，ssh 用户是 app uid 非 root）

**现状【实证：docs/04:1695/1794/1854】**：推送自动化了（ssh 管道 151MB → Download/，11.4-19.7s，sha256 端到端一致），**安装要手点**——`pm install -r` 被 SELinux 拒：P26「system_server 读不了 fuse 文件，ssh 用户是 app uid 非 root」；AINOTE「跨用户权限 INTERACT_ACROSS_USERS_FULL」。docs/02:804 同源：「App 进程里 `pm install`、`am` 都用不了（系统服务读不到 App 的私有文件；也没权限）。要走系统的安装会话，只有界面进程能做。」

### 社区解法

- **PackageInstaller session API（QCode 自己已经有！）**【实证：AppModel.kt:353-363 + UpdateStore.kt:172-179 + docs/02 安装节】：QCode 的 `zc install` 链路 = 引擎经 browser-bridge 发 `install_apk` → `AppModel.installApk` → `ApkInstaller.request(path, launch)`——**App 自己开安装会话、自己把 APK 写进去**（session 文件在 App 私有目录，installd 从 session 读，**不走 fuse 路径**）→ 系统弹确认框 → 用户点「安装」。`UpdateStore.install()`（检查更新）走同一条路。**即「app uid 安装」的社区标准解 QCode 已实现，只是没接到远程推送场景上。**
- **SELinux 机理【实证 + 推测】**：`pm install <path>` 从 app uid 进程跑 → pm 把路径交给 system_server 的 installd 会话 → installd 要**读那个路径**——文件在 /storage/emulated/0（FUSE），是 ssh 会话（app uid）经自己的 FUSE 挂载写的 → system_server/installd 的挂载命名空间/权限读不到（fuse 路径 + 跨用户）→ 拒。`/data/local/tmp`（shell uid）能读但 app uid 写不进。**PackageInstaller session 绕开这一切**：APK 字节由 App 进程自己写进 session（App 读自己的 Download 文件没问题——同 uid 同 FUSE 挂载），installd 读的是 session 文件（系统侧）。
- **Termux 社区对照**【推测：常识级】：Termux 的 `termux-open`/`pkg install` 走的是「App 进程开 PackageInstaller 会话 + 用户点确认」同一范式（Termux 无 root 装包也是这条路）；Shizuku 路线（pm 走 shell uid）QCode 没有 Shizuku。

### QCode adopt 落点 + 代价 + 评级

- **落点（按优雅度排）**：
  1. **推送脚本接 install_apk 桥（最优雅，零新代码）**：推完 APK 到 Download/ 后，ssh 会话里**调 QCode 自己的 browser-bridge**（回环 socket + statusFile 里的 token，`install_apk` 工具已存在）→ App 开安装会话 → 用户点一次「安装」（和手点文件管理器一样，但**不用找文件**）。落点：tools/ 加 `push-and-install.sh`（sha256 → ssh 管道推 → `tailscale ping` 判路（缺口 14）→ curl/nc 调桥 install_apk）。代价：半天（脚本 + 桥调用封装）。**前提：引擎活着**（install_apk 经桥）——引擎没起时退回手点。
  2. **App 侧「Download 里发现新包」自愈**：UpdateStore 加一个本地检查——`/storage/emulated/0/Download/qcode-*.apk` 的 versionCode 比已装高 → 设置页/通知出「本地更新」入口 → `install()`（现成）。代价：半天-1 天。
  3. **纯运维（现状）**：RUNBOOK 写死「推 Download/ → 手点」。代价：0（已存在）。
- **评级**：🟢 白捡（**ApkInstaller/install_apk 桥是 QCode 自己的现成件**，社区范式 = PackageInstaller session，缺的只是一根「推送脚本 → 桥」的线）。**🟡 中优先**（七节 🟢 表「手点安装（产品形态）」——方案 1 把它从「产品形态」降成「脚本一步」）。

---

## 缺口 14 · tailscale relay 质量波动 0.013~15.7MB/s（推前必须 ping）

**现状【实证：research-filetransfer-efficiency A.5/29】**：tailnet 五节点（master/p26-zcode/oppo-n5/a2turbo/erhai）SSH 互测 20/20，但**直连 vs relay 差异极大：0.013~15.7MB/s 都实测过**；「推前 `tailscale ping` 看直连」；**105 中转兜底**（master→105 LAN 秒传 → 105→目标 relay）。RUNBOOK §六只有推的耗时表，无判路步骤。

### 社区解法

- **tailscale 官方工具链**【实证：tailscale.com/kb 常识级 + 内部文档已用】：
  - `tailscale ping <host>`——输出 `via DERP(xxx)` 还是 `via <ip>:port`（直连）+ RTT；多次 ping 会显示「direct connection established」升级过程。
  - `tailscale status`——每个 peer 一行，relay/direct 标注。
  - `tailscale netcheck`——本机 DERP 地图延迟报告（哪几个中继最近）。
  - DERP 选择是 tailscale 自动的（最低延迟中继），**吞吐波动是中继服务器质量 + 节点位置**（0.013MB/s 的 relay 是拥塞/远端 DERP）。
- **QCode 条件下的优雅解**：推前判路 = `tailscale ping -c 3 <target>` 解析 `via DERP` vs `via <ip>`——**直连就推，relay 就 (a) 等直连打洞（ping 几次后常升级）或 (b) 走 105 中转**（master→105 LAN 秒传 → 105→目标，内部已验证的兜底）。

### QCode adopt 落点 + 代价 + 评级

- **落点**：`tools/` 加 `push-apk.sh`（与缺口 13 方案 1 合并成一根脚本）：
  ```
  1. sha256 本地算 → 2. tailscale ping -c 3 判路（direct/relay/RTT 打印）
  → 3. relay 且 105 可达 → 走 105 中转；direct → 直推
  → 4. ssh 管道 cat > Download/（ServerAliveInterval=30，300s 超时教训）
  → 5. 远端 sha256sum 核对 → 6.（可选）调 install_apk 桥
  ```
  RUNBOOK §六推送表加「判路」列。代价：半天（脚本 + 三台实测）。
- **评级**：🟢 白捡（tailscale ping/status/netcheck 现成 + 105 中转内部已验证）——**纯运维脚本，无新代码**。**🟡 中优先**（每次推包都踩）。

---

## 优先级排序

### 第一梯队：🔴 高优先批次（半小时-半天，社区/内部有现成答案，一次扫掉）

| 缺口 | 解法一句话 | 落点 | 代价 | 评级 |
|---|---|---|---|---|
| **9 门面 KDoc + 编号** | 扫干净（小节头改指路注释） | ZCodeServices.kt | 半小时 | 🟢 |
| **10 patches/README** | 照竖屏线模板改（0002 退役注记 + 0003 若采用） | engine/patches/README.md | 半小时 | 🟢 |
| **4 statusFile readyAt** | writeStatus 加 readyMs（/proc/self/stat starttime 换算）+ EngineController 双口径 | engine/main.mjs + EngineController.kt | 十分钟-半小时 | 🟢 |
| **11 marker 分类说明** | EngineModules.kt KDoc 三类表 + docs/02 全景表 | EngineModules.kt / docs/02 | 半小时 | 🟢 |
| **1 loop-watch 放宽** | 500→2000 / 1000→2000 两个常数 | engine/main.mjs | 十分钟 | 🟢 |
| **5 install -r 运维层** | 推送脚本固化 force-stop → monkey 三连 | tools/device.sh + RUNBOOK | 半小时 | 🟡（运维解） |

### 第二梯队：🟡 中优先（1-2 天，现成答案 + QCode 接线）

| 缺口 | 解法一句话 | 落点 | 代价 | 评级 |
|---|---|---|---|---|
| **1 0003 空闲回收** | 采用竖屏线 0003 补丁（t1 实测 v4.2.0 干净）——MCP 收敛 + zcode-cli 优雅退出一次解决（Swap 296MB 大头） | engine/patches/0003-*.patch + 三个环境变量 | 1h + 真机验证 parked | 🟢 白捡 |
| **1 heapMbFor** | 抄竖屏 15%/512 地板 + EngineEnvTest 3 测试（B1 重放已立项） | EngineEnv.kt + EngineService.kt | 半小时 | 🟢 白捡 |
| **1 semi-space=8** | nodeOptions 加一个 flag + P26 长会话 A/B | EngineEnv.kt | 一行 + A/B | 🟢 白捡 |
| **1 引擎闲置停止** | DSH 范式：无任务 5 分钟 → ACTION_STOP + 保活开关（setTaskRunning 通道现成） | EngineController.kt + EnginePrefs | 半天-1 天 | 🟡 要自己写 |
| **13+14 推送脚本** | push-apk.sh：ping 判路 → 推 → sha 核对 → install_apk 桥（SELinux 绕开 + relay 波动一次解决） | tools/ + RUNBOOK | 半天 | 🟢 白捡 |
| **6 cp 清单重构** | 实现文件挪进 modules/<id>/ + 构建期 import 断言（兑现「加目录即加模块」） | engine/modules/ + build-engine.mjs | 1 天 | 🟡 要自己写 |
| **12 PATCHES 规则驱动** | patch_needed 按 VERSIONED 规则改写，删 31 条手写清单（消双源） | fetch-termux-tools.py | 半天 | 🟡 要自己写 |
| **5 install -r App 层** | lastUpdateTime 检测「进程比包旧」→ 自愈 engine.start() | AppModel/EngineController | 半天 | 🟡 要自己写 |

### 第三梯队：🟢 低优先 / 延后（拍板或中期）

| 缺口 | 解法一句话 | 状态 |
|---|---|---|
| **2+8 flavor lite** | 先 C（BuildConfig.LITE 雏形，半小时字段）后 A（flavor edition + lite prebuilts + Chaquopy 按 variant 去）——FadCam + Chaquopy FAQ 双背书 | **延后**（2026-12-10 拍板：三台 151MB 都正常） |
| **7 Termux lite profile** | PROFILES dict + --profile lite（saturn-agent 9 包先例，机制现成只改清单） | **延后**（跟 2c A 档） |
| **3 libnode 中期瘦身** | **认知纠偏：已是 small-icu**（DSH build.sh 实证）；剩余 = -fvisibility=hidden（~3MB）+ LTO/-Os 实验（1-2 天）；prebuilt.sh 内容寻址分发可照搬 | **中期**（先纠偏再决定做不做） |
| **1 灭屏策略** | 0003 + 引擎闲置停止落地后只剩定时器放宽 | **延后** |
| **1 madvise 自写还页** | 被 0003 整棵回收覆盖（V8 memory reducer 默认开，堆内收缩免费） | **不做** |
| **1 --max-executable-size** | Node 24 无此 flag（实证），code range 虚拟保留不占 RSS | **划掉** |

### 三条「比社区更优雅」的 QCode 自有条件

1. **setTaskRunning 通道**（EngineController→EngineService 的任务状态转告）——DSH 的闲置停止要 EngineManager 自己持有 sessions/account 状态，QCode 的判定信号是现成的 IPC。
2. **install_apk 桥 + ApkInstaller**（zc install 链路）——缺口 13 的「app uid 安装」社区标准解（PackageInstaller session）QCode 已实现，缺的只是一根推送脚本的线。
3. **10 模块注册表 + 构建期双向交叉校验**（switch cross-check + shim check + import 断言）——缺口 6/11 的「约定驱动」在 DSH/saturn-agent 那里都没有这层审计，QCode 把「漏拷/脱节」从运行期报错提前到出包期报错。

### 调研纠偏两条（写进报告的价值）

- **缺口 3**：t3 推断「libnode 是全量构建（full ICU）」→ **DSH native/build.sh 实证 `--with-intl=small-icu --without-node-snapshot` 从第一个 commit（43bdab87，2026-10-28）就在**——QCode 复用的 78MB 已是裁剪构建，「small-icu 重编省 5-10MB」是空炮。
- **缺口 1**：内部文档「V8 三件套」的第三件 `--max-executable-size=128` 在 Node 24 上**不存在**（--v8-options 实测 + flag-definitions.h + code search 三重实证）——三件套实为两件套（old-space 动态 + semi-space），且 memory reducer 默认开（闲置收缩免费）。

---

## 附：证据索引

### 本地实读（$ROOT = /home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26）

- `android/app/src/main/java/com/tangzhuo/zcode/engine/EngineEnv.kt`（198 行，HEAP_MB=1536 写死 + markers）
- `android/app/src/main/java/com/tangzhuo/zcode/engine/EngineController.kt`（412 行，watchStartup/liveStatus/reclaimOrphanEngine/lost 退避）
- `android/app/src/main/java/com/tangzhuo/zcode/engine/EngineService.kt`（259 行，FGS SPECIAL_USE/WakeLock/ACTION_KEEP_AWAKE/onTaskRemoved）
- `android/app/src/main/java/com/tangzhuo/zcode/engine/EngineModules.kt`（40 行，BROWSER/SSH 清单）
- `android/app/src/main/java/com/tangzhuo/zcode/ui/AppModel.kt`（:391 engine.start()、:353 installApk）
- `android/app/src/main/java/com/tangzhuo/zcode/data/ZCodeServices.kt`（193 行，「第五个」×2 + 孤儿 KDoc）
- `android/app/src/main/java/com/tangzhuo/zcode/data/UpdateStore.kt`（235 行，check/download/install）
- `android/app/build.gradle.kts`（165 行，无 flavor + Chaquopy 顶层 + zcode.nativeOut/engineOut property）
- `engine/main.mjs`（386 行，writeStatus 字段表 + startLoopWatch）
- `engine/build-engine.mjs`（399 行，cp 清单 :246-292 + 交叉校验 :338-376 + 垫片自检 :318-336 + node-pty 清理 :228-243）
- `engine/modules/index.mjs` + `engine/modules/*/index.mjs`（10 模块元数据逐个提取）
- `engine/patches/README.md`（28 行）+ `engine/patches/SHIMS.md`（73 行）
- `tools/fetch-termux-tools.py`（652 行，COMMANDS :80-94 / RENAME :101-140 / PATCHES :143-175 / 4.5 步 :452-475）
- `tools/device.sh` + `tools/p26.sh`（adb 包装）
- `android/prebuilts/jniLibs/arm64-v8a/libnode.so`（82,049,240 字节 + readelf 段解剖）
- `docs/06-工具链.md`（347 行，缺口总表）+ `docs/02-架构设计.md`（:528 libnode 复用 / :804 pm install）+ `docs/04-进度日志.md`（:1639/1695/1794/1854/1856）+ `docs/research/t1/t3/t5`
- 内部文档：`q-zcode-内存电耗改善方案-20261208.md`（74 行）+ `q-zcode-内存基线-P0-1-20261209.md`（37 行）+ `q-zcode-Qcode-lite完整方案-20261209.md`（343 行）+ `q-zcode-Qcode-lite轻量化调研-20261209.md`（291 行）
- 两份 research agent 报告（本 workspace）：`research-filetransfer-efficiency.md`（321 行）+ `research-toolchain-extensibility.md`（401 行）

### GitHub（API/raw 实取）

- **jackwener/DSH-Android**@f38c8bce：`core/engine/EngineKeepAlive.kt`（41 行）+ `EngineManager.kt`（638 行，IDLE_MS/scheduleIdleShutdown/shutdownLocked/startupMillis）+ `EngineRuntimeEnv.kt`（187 行）+ `native/build.sh`（283 行，small-icu 实证）+ `native/prebuilt.sh`（71 行，内容寻址 tag）+ `js/packages/plugin-extensions/boot.js`（470 行）+ README（:94/:119）+ commits（43bdab87/2ed759f3/9188654c）
- **TANGZHUO12/zcode-android**@5648554（竖屏 1.6.2）：`engine/EngineEnv.kt`（heapMbFor 15%/512）+ `EngineService.kt`（:102-112 MemoryInfo 接线）+ `EngineEnvTest.kt`（3 测试）+ `engine/patches/0003-agent-and-session-idle-reclaim.patch` + `engine/patches/README.md`（退役注记模板）
- **nodejs/node**@main：`deps/v8/src/heap/memory-reducer.cc/h`（自动机 + 常数）+ `deps/v8/src/flags/flag-definitions.h`（memory_reducer default true / 无 max_executable_size）+ `src/node_options.cc`（HandleMaxOldSpaceSizePercentage：uv_get_total_memory/constrained_memory + 4GiB cap）+ PR/issue（percentage flag 2025-07-28 合入、v24.6.0 backport 2025-08-12）
- **termux/termux-packages**@master：`packages/nodejs/build.sh`（system-icu + shared-* + without-npm + ICU 79.1 host-build）
- **本地 Node 24.14.0 二进制**：`--v8-options` 实测（memory-reducer 系列 default / max-semi-space-size / 无 max-executable-size）+ `--help`（max-old-space-size-percentage）
- **/tmp/0003.patch**（t1 调研取回的竖屏线补丁，3912 字节，三 hunk 全文）

### 社区文档（t3 调研已 fetch，本次引用）

- Chaquopy FAQ「How can I make my app smaller?」（splits/bundle 帮助不大用 flavor dimension）
- FadCam app/build.gradle.kts（LITE_EDITION + productFlavors + applicationIdSuffix + resValue）
- Android 官方模块化指南（单应用模块支持 build 变体）+ shrink-code（R8 full mode）
- saturn-agent runtime/import_termux.py（WANT 9 包/SKIP 5/libx_<name>.so/DT_NEEDED 改写/usr-data.zip）
- dmcquay「nodejs-memory-allocation」（2017，--max-executable-size 出处——Node 8 时代）
- V8 flag-definitions.h（max_semi_space_size/max_old_space_size 原文）
- gh code search：BuildConfig.LITE 318 / create("lite") 161 / termux.lock.json 15