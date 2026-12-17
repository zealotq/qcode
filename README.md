<div align="center" markdown="1">

# QCode

在手机上本地运行的智能体引擎。服务端、智能体跑在 App 自己的进程里（Node 24），界面是原生安卓程序（Kotlin / Compose）。
不用 root，不用电脑，不套 WebView——模型直连厂商 API，命令行工具链随包自带，智能体自己操作手机、编安卓 App、干活。

![Version](https://img.shields.io/badge/version-1.7.1%20(v30)-4D6BFE?style=flat-square)
![Android](https://img.shields.io/badge/Android-10%2B-34A853?style=flat-square)
![ABI](https://img.shields.io/badge/ABI-arm64--v8a-555?style=flat-square)
![Engine](https://img.shields.io/badge/engine-Node%2024%20·%20Rust%20guardrails-4D6BFE?style=flat-square)
![Root](https://img.shields.io/badge/root-不需要-34A853?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-blue?style=flat-square)

**[下载 APK](https://github.com/zealotq/qcode/releases/tag/v30)** · **[快速开始](#快速开始)** · **[功能](#能做什么)** · **[架构](#架构)** · **[从源码构建](#开发者)** · **[English](README.en.md)**

</div>

---

## 亮点

- **手机就是服务器**——Node 24 引擎和智能体嵌在 App 进程里：不装任何东西、不租任何机器，模型直连厂商 API，自带网络就能干活。
- **它自己上手操作手机**——ADB 自调试、Root 控制、双向 SSH，控制系三件套（见下节）；外加内置浏览器控制与 mihomo 代理上网。
- **智能体在手机上编安卓 App**——`zc init` → `build` → `install`：aapt2/javac/d8/apksigner 随包（不装 JDK），改的代码当场编、当场装、当场验。Q25 真机实测全通过。
- **护栏让它放心走**——文件范围两档 + 命令底线（灾难命令任何档位都不跑，用户同意也不跑）+ **1,570 行护栏 Rust 化**，录制回放门禁钉住每条行为（46 套件 + held-out + mutate 变异验收），kill switch 随时回 JS；Root 权限是可选开关——su 提权照检，提权不免检。
- **国产 ROM 上活着**——`:main` 心跳每 20s 挡 OPlus Hans 冻结器（N5 五分钟冻解闭环）+ 无任务 5 分钟闲停 + 三层空闲回收（N5 实证到秒）。
- **配置能备份**——六存储快照：保存/恢复/删除/导出 Download（**卸载幸存**）/SAF 导入；12 份内置技能；六套主题 + 28 像素图标。

## 控制系三件套

QCode 与「手机上能聊天的 agent」最大的分别：智能体不只对话——它**自己上手操作这台手机**，还能从手机伸手出去。三件开关都在 设置 → 权限。

- **ADB 自调试**——LADB 式无线 ADB：在系统「无线调试」里配对一次（mDNS 自动发现），智能体就拥有了 adb——`dumpsys` 自查内存电耗、`am` 拉起应用、装拆 APK、看活动栈。不用电脑，不用 root。
- **Root 控制**——权限页开关（默认关，切换重启引擎）：开启后智能体的命令可经 su 提权执行，不再受文件访问范围限制；护栏剥 su 前缀照检内层命令，灾难底线仍然拦截——**提权不免检**。在已 root 的手机上，这是「能看」与「能管」的分界。
- **双向 SSH**——入向：引擎拉起内置 sshd :8022（Termux OpenSSH 10.6，权限页开关、默认关——它是提权通道，不该未经同意就开），电脑经 tailnet/局域网直连进来驱动手机，公钥免密、scp/sftp 齐全；出向：ssh/scp/sftp 客户端随包，智能体从手机 ssh 进电脑、服务器或另一台手机去干活。

## 界面一览

P26 尺寸（1440×1300）模拟器，v30 实捕。同一个 APK 适配方屏/手机/折叠/平板/横屏/桌面窗口。

**主界面 · 浅色**

| 新建任务 | 项目列表 | 设置 |
|---|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="新建任务" width="260"> | <img src="docs/screenshots/p26-projects.png" alt="项目列表" width="260"> | <img src="docs/screenshots/p26-settings.png" alt="设置" width="260"> |

| 插件市场 | 工作流 | 个人中心 |
|---|---|---|
| <img src="docs/screenshots/p26-market.png" alt="插件市场" width="260"> | <img src="docs/screenshots/p26-workflows.png" alt="工作流" width="260"> | <img src="docs/screenshots/p26-account.png" alt="个人中心" width="260"> |

**主界面 · 深色（终端风）**

| 新建任务 | 项目列表 | 设置 |
|---|---|---|
| <img src="docs/screenshots/p26-newtask-dark.png" alt="新建任务（深色）" width="260"> | <img src="docs/screenshots/p26-projects-dark.png" alt="项目列表（深色）" width="260"> | <img src="docs/screenshots/p26-settings-dark.png" alt="设置（深色）" width="260"> |

| 插件市场 | 工作流 | 个人中心 |
|---|---|---|
| <img src="docs/screenshots/p26-market-dark.png" alt="插件市场（深色）" width="260"> | <img src="docs/screenshots/p26-workflows-dark.png" alt="工作流（深色）" width="260"> | <img src="docs/screenshots/p26-account-dark.png" alt="个人中心（深色）" width="260"> |

**设置深页 · 控制系与个性化**

| 权限：文件范围与 Root | 权限：SSH 与 ADB 自调试 | 模型供应商 |
|---|---|---|
| <img src="docs/screenshots/p26-permissions.png" alt="权限：文件范围与 Root" width="260"> | <img src="docs/screenshots/p26-permissions-remote.png" alt="权限：SSH 与 ADB 自调试" width="260"> | <img src="docs/screenshots/p26-model-provider.png" alt="模型供应商" width="260"> |

| 外观主题 | 技能 | 配置备份 |
|---|---|---|
| <img src="docs/screenshots/p26-appearance.png" alt="外观主题" width="260"> | <img src="docs/screenshots/p26-skills.png" alt="技能" width="260"> | <img src="docs/screenshots/p26-backup.png" alt="配置备份" width="260"> |

**E-Ink 实机（AINOTE A2Turbo · Eink 主题）**

| 新建任务 | 权限：SSH · ADB · 心跳保活 | 外观主题 |
|---|---|---|
| <img src="docs/screenshots/ainote-newtask.png" alt="E-Ink 实机：新建任务" width="200"> | <img src="docs/screenshots/ainote-permissions.png" alt="E-Ink 实机：权限页" width="200"> | <img src="docs/screenshots/ainote-appearance.png" alt="E-Ink 实机：外观主题" width="200"> |

**形态对照**

| Q25 尺寸（720×720，基准档） | P26 尺寸（放大一成档） |
|---|---|
| <img src="docs/screenshots/q25-newtask.png" alt="Q25 尺寸" width="300"> | <img src="docs/screenshots/p26-newtask.png" alt="P26 尺寸" width="300"> |

## 快速开始

1. 从 [Release v30](https://github.com/zealotq/qcode/releases/tag/v30) 下载 APK 侧载（arm64，Android 10+；debug 签名——同钥匙覆盖安装不丢数据）。
2. 设置 → 权限 → 开「所有文件访问」→ 选文件范围（默认仅 Download）。
3. 设置 → 模型供应商：接 OpenAI 兼容端点（本地网关或厂商 API）；本地模型也可用 env 预置（`ZCODE_QWEN_BASE_URL / API_KEY / MODEL`，不设则跳过）。
4. 直接派活。用到哪项权限，App 会引导你开。控制系三件的开关都在权限页：SSH 服务器（:8022）、ADB 自调试（首次在系统「无线调试」里配对一次）、Root 权限。

## 能做什么

**引擎与护栏**

- Node 24 引擎内嵌（libnode 78MB + engine.zip ~2,580 文件，sha 版本化目录 + 孤儿守卫防残留）；服务端就绪 ~1.2s（N5 实测 readyMs=1155），NODE_COMPILE_CACHE 重启加速。
- 文件访问范围：仅 Download（默认）/ 整个存储。file-guard（810 行）在智能体进程里做硬墙（真实路径白名单，realpath 逐级解析符号链接）；Bash 命令是执行前检查——范围外直接拒绝并说明原因。
- 命令底线 hardline（760 行，改编自 DSH-Android）：递归删整库/写块设备/格式化/fork 炸弹/下载内容直灌 shell……**任何档位不跑，用户同意也不跑**；root 开关下 su 剥前缀照检。
- Root 权限（可选）：权限页开关，默认关（切换重启引擎，运行中任务会中断）。开启后智能体命令可经 su 提权执行，su 命令不再受文件访问范围限制——但护栏剥 su 前缀照检内层命令，灾难底线仍然拦截，**提权不免检**。没 root 的设备 su 不存在，开了也只是白装一道放行。
- Rust 护栏移植：file-guard-rs（3,047 行 crate）+ hardline-rs（2,836 行）经 NDK 28.2 交叉编译成 `libzcode-guard-*.so` 进 APK；验证链 = 内容指纹 + map --check 漂移门禁 + 46 套件 + gate 12 项 + held-out + mutate + bench（offendingPath 快 6.4 倍）。

**工具**

- 内置命令行：Termux 40 包（补丁版 bash/git/rg/curl/openssh/adb/fastboot/htop/jq/tmux/strace/nano/coreutils…）改名 `lib*.so` 进 jniLibs，`files/bin` 228 链接；系统 toybox 兜底，不引入 BusyBox。
- 在手机上编安卓 App：`zc init/build/install/run/key/doctor` + aapt2/javac(ECJ)/d8/apksigner（build-tools 30MB）；签名密钥首启生成。范围：纯 Java 8 + XML 工程；前端工具（vite/vitest/tsc）走 pnpm + 原生包闸门。
- 内置 Python：Chaquopy CPython 3.12 独立 `:python` 进程（60s 默认/300s 上限/512MB 杀）；预装 requests/PyYAML/openpyxl/dateutil/black/isort/pyflakes/pycodestyle/mccabe/Pillow。
- MCP 工具：git 九件（push 每次确认；凭据 0600 护栏保护）/ read_document（docx/xlsx/pptx/pdf/rtf/odt/epub + GBK 表；先 outline 后分页）/ ov_\* 十四件（OpenViking 记忆库）/ browser 七件 / python_run / mihomo 九件。登记幂等 + 免确认清单 + 启动遗留清扫。
- 内置浏览器：系统 WebView + 回环桥。截图/录屏是**给用户**的（存 Download/）；`browser_pdf` 是给模型的（整页转 PDF 按纸张分页）。
- mihomo 代理：Clash Meta 内核 v1.19.35（官方 release 钉 sha lock）；开关默认关（按需拉）；mixed-port 7890 喂设置页 HTTP 代理 + Clash API :9090 给 MCP；config 通用模板，地理库随包。

**远程与保活**

- 双向 SSH：入向 sshd :8022（引擎子进程拉起，tailnet 直达，公钥免密，scp/sftp 齐全）+ 出向 ssh/scp/sftp 客户端随包；ADB 自调试（LADB 式无线，mDNS 发现）；Root 提权开关（见[控制系三件套](#控制系三件套)）。
- 心跳保活：`:main` 线程 20s 一次 https generate_204 挡 Hans 冻结；EngineService curl 环双保险。闲停：keepAlive 默认关 + 5 分钟无任务停引擎（任务拉回）；任务期 PARTIAL_WAKE_LOCK（只占 CPU 不亮屏）。
- 三层空闲回收：智能体进程 30min 整棵（含 MCP 子进程）/ 会话池 5min / 插件进程 10min，五个 env 可调。
- 配置备份：六存储快照 → `files/backups/`；保存/恢复（停引擎→写回→起引擎）/删除/**导出 Download/QCode/**（MediaStore，卸载幸存）/导入（SAF + schemaVersion 校验）。

**界面**

- dock 六项（新建任务/工作流/插件市场/项目列表/设置/个人中心）；项目列表页三标签（对话/预览/文件）+ Treemapping 文件树 + 项目/归档管理。
- 六套主题：跟随系统（深=Terminal、浅=OmLight）/ Omarchy / Gruvbox / Terminal / OmLight / Eink（Skin 枚举内部 8 值）；**28 像素风图标**（gen-pixel-icons.py 生成，Terminal/Eink 走像素分派免 tint——1.7.1 的改进）；Eink 动画默认关；界面字号 12–20px。
- 代码预览：10 套代码主题（GitHub/Vitesse/Minimal/高对比 × 深浅 + Catppuccin Latte/Mocha）+ 代码字号 + 换行开关；对话表格自研组件；输入框保留 IME 组合区。
- 会话与输入：分叉/编辑/重试 + 斜杠命令 + 提及与触发符 + 草稿 + 附件元信息 + 输入框工具条（思考档位进度/上下文用量）。
- 工作流：保存的工作流 + 运行增量合并（定时自动化按 docs/01 #47 整体不做——引擎没有派发器，只留工作流）。
- 设置：17 分区 + 子序列搜索；模型供应商页（分组/表单校验/套餐额度/用量卡）；命令/钩子/子智能体/MCP 四表单；使用统计；权限分区照涂鸦版 DSH。
- 插件：市场 + iframe 面板实时显示 + 插件管理独立进程（10min 回收——它一个 ~200MB）。
- 技能与更新：内置技能 12 份（双副本同步不用重启）；检查更新（COS 清单比内部版本号 → 边下边算 sha256 → 系统安装器覆盖装）；长任务结束系统通知（锁屏可见）。

## 架构

```
:main（Compose 壳）── statusFile ──:engine（Node 24：main.mjs → 11 模块 → server :42626 → 智能体 → 6 MCP 子进程）
  │  hb-keepalive 线程（20s 挡 Hans）        │ fork/exec（libdshnode.so）
  │  EngineController（退避/熔断/孤儿守卫）   :python（Chaquopy 独立进程）
  └  ConfigBackup / Prefs                    工具层：lib*.so（nativeLibraryDir）+ files/bin 228 链接
```

- 引擎嵌在 App 进程里：Node 24 是安卓原生共享库（DSH-Android 预编译），JNI 起在 `:engine` 前台服务；两进程只靠文件交接。
- ZCode 不 fork：源码 clone + 五补丁构建期打上；安卓适配全在壳侧（engine/ + android/ + prebuilts/ + tools/）。
- 一切可执行的都是 nativeLibraryDir 里的 `lib*.so`（W^X），`files/bin` 建链接。

细节：[docs/02-架构设计.md](docs/02-架构设计.md)。

## 术语表

- **涂鸦zcode**——TANGZHUO12 的安卓 ZCode 两线（方屏/竖屏），QCode 的来源。见[系谱与致谢](#系谱与致谢)。
- **ZCode**——[zai-org](https://github.com/zai-org/ZCode) 上游引擎：服务端、智能体、CLI 与桌面界面（Apache-2.0）。QCode 不 fork，源码 clone + 五补丁构建期打上。
- **DSH-Android**——[jackwener](https://github.com/jackwener/DSH-Android) 的「Node 进 App 进程」范式（★1,184）：QCode 壳跟随的进程模型 + hardline 底本。
- **Termux 40 包**——QCode 的命令行工具链：Termux 的 40 个包改名 `lib*.so` 进 jniLibs、`files/bin` 建 228 链接——**不用装 Termux App**。
- **护栏**——两层：file-guard（文件范围硬墙，JS 810 行 / Rust 3,047 行）与 hardline（命令底线，JS 760 行 / Rust 2,836 行）。
- **QCode**——本项目：建立在这些之上的控制系 agent（手机交给智能体控制）。

## 系统要求

Android 10+，arm64-v8a；APK 约 178MB，建议预留 500MB；需要能访问模型 API（直连或本地网关）。

## 当前限制

- **debug 签名**：Release 是 debug 构建（正式钥匙全盘没有的定案）。同钥匙覆盖装不丢数据；换钥匙/降级要卸载重装（丢数据）。侧载可能弹「已屏蔽有害应用/恶意应用拦截」——核对 SHA-256 后点「仍要安装」。
- **护栏不是内核墙**：5.10 无 Landlock——硬墙只在 Node 文件接口层；Bash 是执行前检查，刻意绕过的写法挡不住（命令底线兜灾难类，不兜蓄意绕过）。
- **保活代价**：心跳每 20s 一次 radio 唤醒；keepAlive 开 = 引擎常驻；Hans 冻解只在 ColorOS 实证，别家 ROM 未知。
- **冷启动**：引擎闲停后拉回约 2–4s。
- **机上编安卓的范围**：纯 Java 8 + XML 工程（Kotlin/Compose/Gradle 工程不支持）；`.node` 外部原生模块装不了（启动器没开放 Node 接口）。
- **W^X**：files/bin 链接指向 nativeLibraryDir，覆盖安装删旧目录会断链（修过两次）；musl 静态程序必须先进 App 进程实测。
- **Python 限制**：Chaquopy 无 multiprocessing（flake8 装不了，只装它的三个底层库）；asyncio/numpy/pandas 类原生扩展受限（Pillow 有）。

## 开发者

<details>
<summary><b>从源码构建</b></summary>

```bash
source tools/env.sh                # 按 uname 自动分 macOS/Linux 路径
git clone https://github.com/zai-org/ZCode upstream/ZCode
cd upstream/ZCode && git checkout 82a618d43999 && cd -

tools/dev-cycle.sh                 # patch-bash → esbuild 核对 → build-guard-so（rust .so）
                                   # → build-engine → rust-gate（46 套件+漂移门禁+打包守卫）
                                   # → gradle assembleDebug → 装机 → 等就绪
tools/dev-cycle.sh --no-engine     # 只改安卓代码时
tools/rust-gate.sh --fast          # 跳打包守卫
```

依赖：JDK 21 / Android SDK + **NDK 28.2.13676358** / cargo + `rustup target add aarch64-linux-android30` + **rust-anything CLI** / Node 24 / Python 3.12（`ZCODE_BUILD_PYTHON`）。

**clean 重建必须两次调用**：`gradlew :app:clean` 与 `:app:assembleDebug` 分开跑——chaquopy 的配置期写盘会被 clean 的执行期 wipe 掉，R8 报 proguard 缺失；再跑一次 assemble 即愈。增量打包可能留孤儿洞（体积异常先 gap 探针）。

</details>

<details>
<summary><b>目录结构</b></summary>

```text
engine/        引擎入口、预载、patches/ 五补丁、rust/ 护栏移植、skills/ 内置技能
android/       Compose 壳 + 引擎服务 + 心跳 + 设置
prebuilts/     libnode/libmihomo/esbuild/termux 工具链/护栏 .so + build-tools
tools/         dev-cycle / rust-gate / build-guard-so / fetch-* / test-*（16 套件）
docs/          01 决策 / 02 架构 / 03 构建 / 04 编年史 / 05 计划 / 06 工具链 / 07 版本志 / 08 大纲
素材/          图标素材与生成脚本
```

</details>

<details>
<summary><b>加工具前的三条铁律</b></summary>

1. **不能执行 App 数据目录里的程序**（退出码 126）——要执行的必须以 `lib*.so` 打进 APK（nativeLibraryDir），`files/bin` 建链接；只读内容放数据目录没问题。
2. **自带的 bash 必须是补丁版**（`tools/patch-bash.py`，出包自动核对）——musl 静态 bash 调 `faccessat2` 会被系统当场杀掉，这是「裸命令静默中断」的真凶；新增 musl 静态程序先进 App 进程实测。
3. **不引入 BusyBox**——跑不起来还连累整条命令会话。

完整对照表见 [docs/02](docs/02-架构设计.md)。

</details>

<details>
<summary><b>测试</b></summary>

16 组工具套件（`node tools/test-*.mjs|cjs`，护栏 46 组检查 + documents 26 + git 14 + openviking 21 + qwen-provider 5 + …）+ JVM 单测 395 个（`gradlew :app:testDebugUnitTest`）+ rust-gate 12 项（不过不出包）。

</details>

## 系谱与致谢

**QCode 是一个新项目，来源于涂鸦zcode。** 安卓 ZCode 生态分两派：远控派（手机操控桌面）和本地派（引擎进手机）。本地派头部是 TANGZHUO12 的涂鸦两线——方屏线 [`zcode-P26`](https://github.com/TANGZHUO12/zcode-P26)（v1.3→v1.5.7）与竖屏线 [`zcode-android`](https://github.com/TANGZHUO12/zcode-android)（v1.3→1.6.2），只有它们做到「原生界面 + 不 root + 不依赖开发者模式 + 真工具链」——工具链两线自带，不走 Termux（竖屏线的 git 2.56 都是自编的）。2026-12-08，一台 erhai 设备带着方屏线 clone 交接进 master，QCode 从这里出发。

**但 QCode 走的是不同的方向——控制系 agent。** 涂鸦两线把手机变成开发机；QCode 把手机交给智能体控制：护栏让它放心走、sshd/ADB 让它自己上手、浏览器与 mihomo 让它自己上网、心跳与回收让它在国产 ROM 上活着；工具链也换成直接用 Termux 40 包重打包（228 链接，不再自编）。

- **TANGZHUO12**——涂鸦zcode 两线作者，QCode 的来源与视觉原点（涂鸦皮肤一代：LibTV 图标/站酷字体/马克笔高亮）；补丁 0001/0002/0003 源头；LICENSE 版权人。
- **AIMI_Lab**——方向与拍板、真机设备史（Q25/P26/N5/AINOTE/Thor）、分发、docs/01 的 56 条决策语料。
- **zai-org/ZCode**（Apache-2.0）——上游引擎：服务端、智能体、CLI 与桌面界面；中文语言包与 lucide 图标。
- **jackwener/DSH-Android**（MIT，★1,184）——进程范式（android-env/EngineInstaller/boot-journal）+ hardline 底本 + Node/bash 预编译产物。
- **MetaCubeX/mihomo**（GPL-3.0）——Clash Meta 内核（官方 release v1.19.35 未改动）。
- **Chaquopy**（MIT）——安卓上的 CPython 3.12。
- **Termux 社区**——40 个命令行组件的预编译包。
- **Alpine**——bash-static 底本（GPL-3.0-or-later）。
- **安卓 SDK 生态**——aapt2 及 abseil/protobuf/fmt/libpng/expat/libc++、ECJ/d8/apksigner。
- **站酷庆科黄油体**（OFL 1.1）+ **LibTV/Seedream 5.5**（涂鸦图标原图）。
- **rust-anything**——护栏 Rust 化的录制回放/gate/bench/mutate 管线。

**GPL-3.0 对应源码**：bash = Alpine aports 源码 + `tools/patch-bash.py`（4 字节补丁，双指纹 + test-bash-patch 核对）；mihomo = MetaCubeX 官方 release 未改动（版本 + sha lock 即指向）。完整清单 [docs/licenses/第三方程序.md](docs/licenses/第三方程序.md)。

## 版本史

- **1.2 → 1.5.2**：dock 界面重做 + 原厂主题、一 APK 多形态、裸命令修复、机上编安卓、内置 Python/pnpm/git/read_document、命令底线、前端工具链——[docs/07](docs/07-版本志.md)。
- **1.6**（12-09~12）：定名 QCode + 全面 QCode 化、28 像素图标、Eink 动画、ADB 多设备、模块化 + 安全模式、ssh-bridge。
- **1.7.0**（12-12~14）：LuxiInfer NPU 时代（七层修复链）→ revert 回 mihomo 集成版（v24）。
- **1.7.1 / v30**（12-15，最后版本）：Rust 护栏化 + NDK 交叉编译、心跳冻解（N5 闭环）、配置备份、终端风像素图标、文案规范化、速度/电耗/内存终审。全量 [docs/04](docs/04-进度日志.md)。

## 声明

QCode 是社区项目，基于 [ZCode](https://github.com/zai-org/ZCode)（Apache-2.0）引擎与 [DSH-Android](https://github.com/jackwener/DSH-Android) 的进程范式，来源于 TANGZHUO12 的涂鸦zcode 方屏线；与上述项目及其商标持有人无关联、无背书。「QCode」「涂鸦zcode」「ZCode」「DSH」及相关商标归各自所有者。

## 许可证

[MIT](LICENSE)（© 2026 TANGZHUO12）。内置第三方组件（Node.js、ZCode、mihomo、Chaquopy、Termux 包、bash、aapt2 工具链等）遵循各自的许可证，清单见 [docs/licenses/第三方程序.md](docs/licenses/第三方程序.md)。

## 文档

[01 决策](docs/01-决策与对齐.md)（56 条）· [02 架构](docs/02-架构设计.md) · [03 构建与安装](docs/03-构建与安装.md) · [04 进度日志](docs/04-进度日志.md)（编年史 2,100 行）· [05 计划](docs/05-下一步工作计划.md) · [06 工具链](docs/06-工具链.md) · [07 版本志](docs/07-版本志.md) · [08 说明大纲](docs/08-GITHUB-说明大纲.md) · docs/协议·design·research · [tools/desktop-skin](tools/desktop-skin/)（桌面版皮肤注入）