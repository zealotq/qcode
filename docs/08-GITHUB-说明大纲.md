# GitHub 说明大纲（中文 / English）

> 2026-12-17，zealotq/qcode 开源说明的写作大纲。落地形式建议：
> **README.md = 中文主页**（现有，按本大纲补「初衷/设计思路/关系/差异优劣势/风险/致谢」六节）
> **+ README.en.md = 英文镜像**（逐节对译）+ 互链。
> 每节给要点与事实依据；写全文时从 docs/01-07 与编年史取细节。

---

## 0. 页头（Front matter）

**CN**：QCode + 一句话——「在手机上本地运行的智能体引擎：Node 24 服务端+智能体、原生 Compose 壳、1,570 行 Rust 化护栏，不 root、不用 Termux/proot、不拿 WebView 承载界面」+ 徽标（v1.7.1 · tag v30 · MIT · Android 10/arm64）+ 链接（Release APK / docs/02 架构 / docs/03 构建）。

**EN**: QCode + one-liner — "An agent engine running locally on your phone: Node 24 server & agent, native Compose shell, 1,570 lines of Rust-ported guardrails. No root, no Termux/proot, no WebView." + badges (v1.7.1 · v30 · MIT · Android 10/arm64) + links.

---

## 1. 初衷（Motivation）

**CN 要点**：
- 起点是两台 3.5 英寸方形屏实体全键盘手机：Zinwa **Q25**（720×720）与 Xelex **P26**（1440×1440），Android 14——受限硬件上跑智能体的实验。
- 核心问题：**手机自己能不能跑一个完整的智能体引擎**？不是连远端、不是 WebView 套壳、不是 Termux 侧装——服务端和智能体跑在 App 自己的进程里（Node 24），界面是原生 Kotlin/Compose，模型直连各厂商 API。
- 再往前一步：**智能体在这台手机上编安卓 App**（zc init/build/install + aapt2/javac/d8/apksigner 随包）——手机即开发机，模型自己从源码编到安装。
- **约束驱动的工程**（每条都是真机踩出来的）：W^X——App 只能执行 nativeLibraryDir 里的二进制（一切工具做成 lib*.so）；5.10 内核没有 Landlock/用户命名空间（护栏只能建在 Node 文件接口层）；musl 静态 bash 被 faccessat2 过滤杀掉（4 字节补丁）；OPlus Hans 冻结器切后台冻整棵进程树（心跳保活对策）。
- 后续演进：rust-anything 护栏化（录制回放验证 + 性能）、全面 QCode 化（品牌与身份）、配置备份与三层空闲回收（手机级生命周期）。

**EN 要点**：mirror——two square-screen keyboard phones (Q25/P26) as the proving ground; can a phone run a **full agent engine on-device** (not remote, not WebView, not Termux)?; the agent **builds Android apps on the phone** (self-hosted development); constraint-driven engineering (W^X nativeLibraryDir exec, no Landlock on 5.10, musl-bash faccessat2 kill → 4-byte patch, OPlus Hans freezer → heartbeat); evolution (Rust port with record-replay, rebranding, phone-grade lifecycle).

---

## 2. 设计思路（Design）

**CN 要点**（十件）：
1. **三进程模型**：`:main`（Compose 界面）+ `:engine`（Node 24 服务端+智能体）+ `:python`（Chaquopy 独立进程——卡死能杀、崩溃不连累界面）。
2. **文件交接**：两进程只通过 statusFile（host/port/token）与 last-exit.txt 通信；EngineController 绑定不带 BIND_AUTO_CREATE——重启完全由壳侧掌握（指数退避 + 熔断 + 孤儿引擎四重验证 fail-closed 守卫）。
3. **上游+补丁，不 fork**：ZCode 源码 clone 到 `upstream/`（不进仓库），`engine/patches/` 五个补丁构建时 `git apply`（reverse-check 幂等）；front-door 锚 zcode.cjs 16,068,989 B ±5% 进打包守卫——升级 = 重 clone + 重打补丁。
4. **W^X 工具链**：要执行的程序全部以 `lib*.so` 落 nativeLibraryDir、`files/bin` 建符号链接（termux 40 包 / 补丁版 bash / node 启动器 / mihomo / esbuild / 护栏 .so）；LD_LIBRARY_PATH 兜底依赖解析。
5. **双护栏 + 如实披露**：file-guard（范围三档 storage/downloads/host + realpath 逐级解析符号链接）管文件；hardline（命令底线：rm -rf 整库/写块设备/fork 炸弹/下载内容直灌 shell……**任何档位都不跑，用户同意也不跑**）管命令。说明文字如实写「**Bash 刻意绕过的写法挡不住**」（docs/01 第 41 条：Bash 层是执行前检查，不是硬隔离——诚实比好看重要）。
6. **Rust 移植 + 录制回放**：rust-anything 管线——port.rs 纯 Rust + napi-rs 桥；cases.jsonl 内容指纹（map --check 漂移门禁）+ 46 组套件 + gate 12 项 + held-out 新鲜输入 + bench（offendingPath 6.4x）+ kill switch（`RUST_ANYTHING_UNIT_*=original` 随时回 JS）。
7. **原生 UI 一 APK 多形态**：UiScale 按窗口短边连续缩放 + layoutFormFor 三分类（dock 左/底/内容限宽）——方屏/手机/折叠内外屏/平板/横屏/桌面窗口通吃，展开折叠不重建。
8. **手机级生命周期**：keepAlive 开关默认关 + 无任务 5 分钟闲停引擎；0003 补丁三层空闲回收（智能体进程 30min 整棵含 MCP 子进程 / 会话常驻池 2·4·5min / 插件管理进程 10min）——五个 env 可调。
9. **心跳保活**：`:main` 线程每 20s 一次 https generate_204 → uid 流量常新 → Hans 冻前查 importance=traffic → 挡冻（N5 五分钟冻解测试 IDLE-ALIVE 闭环；https 不是 http——cleartext 策略挡明文）。
10. **模块系统 + 安全模式**：13 个模块三形态（bridge 起回环桥 / register 登记 MCP / prepare 预置）+ 3 个真开关（browser/ssh/mihomo）+ 崩溃归因（boot journal——连崩两次进安全模式只起核心模块，App 侧横幅可恢复）。

**EN 要点**：mirror 十件——three-process model; file-based handoff (statusFile + controller-driven restart with backoff/breaker/orphan guard); upstream+patches not fork (five patches, front-door anchor); W^X toolchain (everything executable lives in nativeLibraryDir as lib*.so); dual guardrails with honest disclosure (scope guard + command floor; "deliberate Bash bypass isn't blockable" documented on purpose); Rust port with record-replay (fingerprinted cases, 46 suites, gate, held-out, bench 6.4x, kill switch); one APK many form factors (UiScale + layout classes); phone-grade lifecycle (idle stop + three-tier reclaim); heartbeat keep-alive (blocks Hans cgroup.freeze via uid traffic importance); module system + safe mode (13 modules, crash attribution, boot journal).

---

## 3. 与 ZCode / 涂鸦zcode / DSH-Android 的关系（Lineage）

**CN 要点**：
- **zai-org/ZCode**（Apache-2.0，v4.2.0 @ `82a618d4`）= **上游引擎**：服务端、智能体、CLI 与桌面界面。QCode = **ZCode 引擎（构建期打五补丁，不改源码树）+ 原生安卓壳**——壳用 Kotlin/Compose 照桌面版重写界面，经回环 HTTP/WS 连引擎。**引擎是上游的，壳和工具链是 QCode 的。**
- **涂鸦zcode（Tuya ZCode）= QCode 的旧名**：1.2-1.5 时代的品牌——LibTV 生成的涂鸦贴纸图标、站酷庆科黄油体、COS 更新清单 `apps/tuya-zcode/version.json`、`Download/涂鸦zcode浏览器/`。2026-12-12 **全面 QCode 化**（b6f22fb + 84ad1ea）：MCP 工具名 zcode_*→qcode_*（sed 扫 40 文件）、技能目录改名、智能体自述身份补丁（0006）、界面回归原厂主题。**同一条血统的两代品牌**，不是两个项目。
- **DSH-Android**（jackwener）= **进程范式与预编译产物的来源**：android-env.cjs（AT_SECURE 下 NODE_OPTIONS 恢复）、EngineInstaller、EngineRuntimeEnv（argv 组装）、boot-journal 安全模式、hardline.cjs 的底本（MIT 改编），以及 Node 24 / 补丁版 bash 的预编译产物。
- **qcode-lite**（姊妹项目）= **Rust 移植轨**：rpi 内核替掉 `:engine` 的 node 运行时（libzcode-rpi 51.5MB），git/python/documents/browser/openviking 五个 MCP 改 cdylib Rust 插件，Chaquopy 栈整只移出。2026-12-16 从本仓 `qcode-lite` 分支拆成独立项目（applicationId `com.qcode.lite`，与 QCode 并装分离）。**主线 = node 引擎世代（本仓，v30 收官）；lite = Rust 引擎世代（独立仓）。**
- 仓库谱系：erhai 设备 → master 交接（zcode-p26-erhai.bundle + android-master/ 快照 61 文件）→ 开源仓（fresh init，全史存档 bundle）。

**EN 要点**：mirror——**ZCode** (Apache-2.0) = upstream engine; QCode = upstream engine (five build-time patches) + native Android shell (Kotlin/Compose rewrite of the desktop UI over loopback HTTP/WS). **Tuya ZCode (涂鸦zcode)** = QCode's former brand (1.2-1.5 era: LibTV doodle icons, COS manifest `apps/tuya-zcode`), fully QCode-ified 2026-12-12 (tool renames zcode_*→qcode_*, identity patch)——two brand generations of one lineage. **DSH-Android** = source of the process paradigm (android-env/EngineInstaller/boot-journal) and prebuilt Node/bash artifacts; hardline.cjs adapted from it (MIT). **qcode-lite** = the Rust-port sister track (rpi kernel replaces node engine; split into its own repo 12-16, side-by-side install).

---

## 4. 技术架构（Architecture）

**CN 要点**（配一张进程图）：
```
┌─ :main（Kotlin/Compose 壳）────────────────────────────┐
│  EngineController（statusFile 轮询/重启/退避/熔断）      │
│  hb-keepalive 线程（20s generate_204 挡 Hans 冻）        │
│  Compose 界面（八皮肤分派/28 像素图标/dock/三分类布局）   │
│  ConfigBackup（六存储快照）· EnginePrefs/UiPrefs          │
└──────────────┬──────────────────────────────────────────┘
               │ startForegroundService / 文件交接
┌─ :engine（Node 24 进程）────────────────────────────────┐
│  android-env.cjs 预载（AT_SECURE 恢复 + file-guard 安装）│
│  main.mjs：sweep → loadModules(13) → 桥 → server(:42626)│
│  智能体 zcode.cjs（app-server --stdio）                   │
│  MCP：python-mcp / openviking / mihomo / browser-mcp /   │
│       documents / git（各为智能体子进程）                  │
│  护栏：file-guard.cjs + hardline.cjs（enable 块重绑 Rust）│
└──────────────┬──────────────────────────────────────────┘
               │ fork/exec（ZCODE_NODE_BIN=libdshnode.so）
┌─ 工具层（nativeLibraryDir 的 lib*.so + files/bin 链接）──┐
│  bash(补丁) git rg curl openssh/sshd adb mihomo esbuild  │
│  guard-file.so guard-hardline.so（rust-anything napi）    │
└─ :python（Chaquopy CPython 3.12 独立进程）───────────────┘
```
- 引擎包：build-engine.mjs 把 upstream 构建产物 + 补丁 + 模块 + rust .so 收成 engine.zip（2583 文件/80.4MB 解包）→ APK assets；装机时 EngineInstaller 解压到 files/engine/<sha>/（sha 版本化，孤儿守卫防残留）。
- 设置六存储：EnginePrefs / UiPrefs（SharedPreferences）+ setting.json / provider_config.json / cli/config.json（MCP 登记）/ 模块配置——ConfigBackup 快照的就是这六件。
- 细节全在 docs/02-架构设计.md。

**EN 要点**：mirror 图 + engine.zip packaging (build-engine stages upstream build + patches + modules + rust .so → assets → files/engine/<sha>/) + six config stores + pointer to docs/02.

---

## 5. 主要差异与优劣势（Differences & Trade-offs）

**CN 要点**（vs 上游 ZCode 桌面版 & vs 同类手机 agent 方案）：

| 维度 | QCode 主线 | 说明 |
|---|---|---|
| 引擎 | **node 引擎**（libnode 78MB + engine.zip） | lite 轨换 rpi Rust 内核（~22MB 级）；主线保 node = 上游兼容面最大 |
| 界面 | **原生 Compose**（非 WebView） | 桌面 UI 的安卓重写；一 APK 多形态 |
| 工具执行 | **W^X lib*.so 全家桶** | 手机自带 40 包终端工具 + 编安卓 App 工具链 |
| 护栏 | **双护栏 + Rust 录制回放** | 桌面 ZCode 无此层；QCode 独有 1,570 行 JS + ~5,900 行 Rust |
| 保活 | **心跳挡 Hans 冻** | 国产 ROM（OPlus/ColorOS）特化；桌面没有这问题 |
| 生命周期 | **三层空闲回收 + 闲停** | 手机内存纪律；桌面常驻无所谓 |

- **优势**：① 真·本地（模型直连 API，不装服务器）② 不 root 不 Termux（系统 App 形态，W^X 全过）③ 手机上编安卓 App（独占能力）④ 护栏是**验证过的**（录制回放 + 46 套件 + gate + held-out，不是裸正则）⑤ 国产 ROM 真机打磨（Hans 冻解/无线自调试/sshd tailnet 遥控）⑥ 文档密度（docs/01-07 + 380K 编年史）。
- **劣势/代价**：① APK 178MB（node+mihomo+build-tools+chaquopy 全带；裁剪菜单 T1-T7 ≈ −45MB 未做）② 冷启动 2-4s（引擎按需拉）③ 只支持 arm64 Android 10+ ④ 护栏对 Bash 刻意绕过不是硬墙（如实披露——执行前检查层）⑤ 调试面依赖私有工具链（rust-anything CLI / NDK / chaquopy python 3.12）⑥ 中文优先（EN 文档后补）。
- **vs qcode-lite**：主线 = 成熟稳定面（node 引擎全兼容 + 已收官 v30）；lite = 极小体积/快冷启（Rust 内核）但插件重写面还在演进。

**EN 要点**：mirror 表 + 六优势 + 六劣势 + lite 对比。

---

## 6. 使用说明（Usage）

**CN 要点**：
- **安装**：Release 的 APK（debug 签名，arm64，Android 10+）侧载；或网盘 `qcode-1.7.1-20261217-b3ffd191-v30-rust.apk`。设置 → 权限 →「所有文件访问」授予后选范围（默认仅 Download）。
- **模型**：设置 → 模型供应商——OpenAI 兼容端点直连（本地网关/厂商 API）；`ZCODE_QWEN_BASE_URL/API_KEY/MODEL` env 可预置本地模型（qwen-provider 模块，不设则跳过）。
- **界面**：dock 六项（新建任务/工作流/插件市场/项目列表/设置/个人中心）；对话页三标签（对话/预览/文件）；主题六档在设置 → 个性化。
- **给模型的工具**：git 九件 / read_document / ov_* 十四件（OpenViking，`ZCODE_OV_*` env 或设置里填连接）/ browser 七件 / python_run / mihomo 九件（代理开关默认关）。
- **ssh :8022**（设置 → 权限 → SSH 开关）+ **ADB 自调试**（首次无线调试配对）。
- **配置备份**：设置 → 常规 → 保存/恢复/删除/导出 Download/QCode/（卸载幸存）/导入。
- **从源码构建**：`source tools/env.sh` → clone upstream/ZCode @82a618d4 → `tools/dev-cycle.sh`（全量链：patch-bash → esbuild 核对 → build-guard-so → build-engine → rust-gate → gradle → 装机）；**clean 重建必须两次调用**（chaquopy 配置期写盘坑）。依赖：JDK 21 / Android SDK + **NDK 28.2** / cargo + rustup target aarch64-linux-android30 + rust-anything CLI / Node 24 / Python 3.12（ZCODE_BUILD_PYTHON）。
- 细节：docs/03-构建与安装.md。

**EN 要点**：mirror——sideload APK; grant "all files access" then pick scope; model provider via settings or ZCODE_QWEN_* env; dock/three tabs/themes; tool suites; sshd :8022 + ADB self-debug; config backup/export; build from source (env.sh → upstream clone → dev-cycle; clean = two invocations); toolchain list; docs/03.

---

## 7. 风险提示（Risks & Caveats）

**CN 要点**：
- **debug 签名**：Release APK 是 debug 构建（master 无正式签名钥匙的定案，docs/04:1586）——覆盖安装同钥匙不丢数据；**换钥匙/降级要卸载重装（丢数据）**。
- **护栏不是内核墙**：5.10 内核无 Landlock——file-guard 挡的是智能体进程的 Node 文件接口 + Bash 执行前检查；**Bash 刻意绕过的写法挡不住**（命令底线兜灾难类，不兜蓄意绕过）；root 开关打开后 su 包装的命令只剥前缀照检（su 提权不免检）。
- **保活的代价**：心跳每 20s 一次网络（radio 唤醒）；keepAlive 开着 = 引擎常驻（内存）；Hans 冻解只在 OPlus/ColorOS 实证过，别家 ROM 行为未知。
- **W^X 脆弱面**：files/bin 链接指向 nativeLibraryDir——覆盖安装后旧目录被删会断链（1.2/1.3 修过两次）；新增 musl 静态程序必须先进 App 进程实测（铁律 2/3）。
- **模块/引擎面**：安全模式 = 连崩两次的降级态（横幅提示）；engine.zip sha 版本化目录——旧目录残留靠孤儿守卫清理。
- **构建面**：rust-gate 不过不出包（录制指纹漂移会拦）；chaquopy pip 需要同大版本 Python 3.12；clean 两次调用纪律；增量打包可能留孤儿洞（体积异常先 gap 探针）。
- **隐私面**：openviking.json / git-credentials.json / mihomo.json 都在 App 私有目录（0600 语义，不进日志不出现在工具返回里）；导出快照含 provider API key——**导出文件等于钥匙**，网盘/Download 自管。

**EN 要点**：mirror——debug signing (same-key upgrade preserves data; downgrade/rekey = uninstall = data loss); guardrails aren't a kernel wall (no Landlock; Bash deliberate bypass not blockable; root switch strips su prefix but keeps checks); heartbeat cost (radio wake every 20s; Hans proven on ColorOS only); W^X fragility (symlinks into nativeLibraryDir; musl-static rule); module/engine面 (safe mode; sha-versioned engine dirs; orphan guard); build面 (gate blocks packaging; Python 3.12; clean two-invocation; incremental zip holes); privacy面 (credential files in private dir; **exported snapshot contains API keys**).

---

## 8. 致谢（Acknowledgments）

**CN 要点**：
- **zai-org/ZCode**：上游引擎（Apache-2.0）——服务端、智能体、CLI 与桌面界面的全部底子；语言包与图标库（lucide）。
- **jackwener/DSH-Android**：安卓进程范式（android-env/EngineInstaller/EngineRuntimeEnv/boot-journal）+ hardline.cjs 底本（MIT）+ Node/bash 预编译产物。
- **MetaCubeX/mihomo**：Clash Meta 代理内核（GPL-3.0，官方 release v1.19.35 未改动）。
- **Chaquopy**：安卓上的 CPython 3.12（MIT）。
- **Termux 社区**：40 个命令行组件的预编译包（bash/git/rg/curl/openssh/adb/fastboot…）。
- **Alpine**：bash-static 底本（GPL-3.0-or-later；本仓 4 字节补丁 + 指纹 + 核对测试）。
- **Termux/安卓 SDK 生态**：aapt2 及 abseil/protobuf/fmt/libpng/expat/libc++ 依赖链、ECJ/d8/apksigner。
- **站酷庆科黄油体**（SIL OFL 1.1）+ **LibTV/Seedream**（涂鸦图标原图，历史品牌资产）。
- **rust-anything**：护栏 Rust 化的录制回放/gate/bench 管线。
- **秦教授**：真机、网盘分发与一路拍板（Q25/P26/N5/AINOTE 设备史 + docs/01 的决策语料）。
- 完整清单：docs/licenses/第三方程序.md。

**EN 要点**：mirror——ZCode (Apache-2.0) / DSH-Android (jackwener, MIT) / MetaCubeX mihomo (GPL-3.0) / Chaquopy (MIT) / Termux community (40 packages) / Alpine bash-static (GPL-3.0-or-later, 4-byte patch disclosed) / Android SDK toolchain / zcool font (OFL) / LibTV icons / rust-anything pipeline / Prof. Qin (devices & decisions) / full list docs/licenses.

---

## 附：写作备忘

- 事实源：docs/01（决策 41 条）/ docs/02（架构）/ docs/03（构建+环境表）/ docs/04（编年史 2106 行）/ docs/07（版本志 1.2-1.5.2）/ docs/licenses/第三方程序.md / README 现版。
- 数字口径（2026-12-17 核过）：护栏 JS 1,570 行（810+760）/ Rust crate 5,883 行（3,047+2,836 含 napi 胶）/ 46 套件 / 395 单测 / engine.zip 2583 文件（v30 出包口径）/ APK 186,660,069 B / 主题 6 档（Skin 枚举 8 值）。
- 敏感面纪律：EN/CN 全文里**不出现** tailnet IP、序列号、privacy 库引用、订阅 URL、key——个人部署细节只留在 docs/04 编年史（D1 裁决）。
- 落地顺序建议：① CN 六节补进 README ② README.en.md 逐节对译 ③ 互链（README ↔ README.en.md ↔ docs/02/03）④ GitHub Release notes 同步。