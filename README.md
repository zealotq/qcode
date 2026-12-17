# QCode

> **在手机上本地运行一个智能体引擎**：QCode 自己的服务端和智能体跑在 App 自己的进程里（Node 24），界面是**原生的安卓程序**（Kotlin / Jetpack Compose）。
> 不 root，不用 Termux / proot，不拿 WebView 承载界面，模型直连各厂商 API。
> 项目起于两台 3.5 英寸方形屏实体全键盘手机——Zinwa / Xelex 的 **Q25**（720×720）和 **P26**（1440×1440），后来在 **OPPO Find N5**（折叠）与 **AINOTE-A2Turbo**（墨水屏）上真机验证。

- 版本：**1.7.1**，tag `v30` —— **主线的最后版本**（v31 起，Rust 移植轨 [qcode-lite](#姊妹项目qcode-lite) 分出成独立仓）。
- 应用名：**QCode**（`com.qcode.zcode`）。许可证：**MIT**（见 [LICENSE](LICENSE)）。

## 它能做什么

### 引擎与工具

- **内置 MCP 工具**：`git_*` 九件（Termux git 2.56 真身 + isomorphic-git 兜底）、`read_document`（docx/xlsx/pptx/pdf/rtf/odt/epub + GBK txt/csv，pdfjs 抽文本）、`ov_*` 十四件（OpenViking 记忆库 HTTP MCP 代理）、`browser_*` 七件（内置浏览器控制）、`python_run`（CPython 3.12，Chaquopy，独立 `:python` 进程）。
- **内置命令行**：Termux 40 个包（bash/git/rg/curl/wget/openssh/adb/fastboot/htop/jq/tmux/strace…）以 `lib*.so` 进 APK、`files/bin` 建符号链接（W^X：App 只允许执行 nativeLibraryDir 里的程序）。
- **在手机上编安卓 App**：`zc init` → `zc build` → `zc install`，aapt2 / javac（ECJ）/ d8 / apksigner 随包带（约 30MB，不装 JDK）；2026-12-05 Q25 真机从编译到安装实测通过。
- **pnpm + esbuild**：模型直接 `pnpm add`（扁平布局、安装脚本关掉、原生包闸门钉 esbuild 0.28.2 / rollup-wasm / TS 6.0.3）。

### 安全护栏（本项目的护城河，1,570 行 Rust 化）

- **文件护栏** `engine/file-guard.cjs`（810 行）：访问范围三档（storage / downloads / host）+ 受保护目录 + 拦截日志 `files/logs/file-guard.log`；Python 侧用审计钩子同套实现。
- **命令底线** `engine/hardline.cjs`（760 行，改编自 DSH-Android，MIT）：递归删整库 / 删引擎密钥目录 / 写块设备 / 格式化 / fork 炸弹 / 下载内容直接交给 shell……**任何权限档位下都不跑，用户同意也不跑**。
- **Rust 化**（rust-anything 管线）：file-guard-rs + hardline-rs 经 napi-rs 桥交叉编译成 `libzcode-guard-{file,hardline}.so` 进 APK；**46 组测试套件 + 录制回放 gate（map --check 漂移门禁 / held-out / bench）**——offendingPath 比 JS 快 6.4 倍；kill switch `RUST_ANYTHING_UNIT_*=original` 随时回 JS。

### 进程与保活

- **三进程**：`:main`（Compose 界面）+ `:engine`（Node 24 服务端+智能体）+ `:python`（卡死能杀、崩溃不连累界面）。
- **心跳保活**：`:main` 线程每 20s 一次 `generate_204`（https）→ uid 流量常新 → 挡 OPlus Hans 冻结器的 cgroup.freeze（N5 真机五分钟冻解测试 IDLE-ALIVE 闭环）。
- **闲置停止**：没任务 5 分钟停引擎（`引擎常驻`开关，默认关），下个任务或打开 App 拉回（冷启动 2-4s）。
- **空闲回收**（上游补丁 0003）：智能体进程 30 分钟整棵回收（含 MCP 子进程）/ 会话常驻池 2/4/5 分钟 / 插件管理进程 10 分钟——五个 `ZCODE_*` 环境变量可调；N5 真机实证（插件 10min 回收 10分02秒精确命中）。

### 远程与调试

- **内置 sshd :8022**（引擎子进程，tailnet 直达）+ **ADB 自调试**（LADB 式无线调试，dumpsys/settings 仪表）。
- **mihomo 代理**：Clash Meta 内核 v1.19.35 随包（`libmihomo.so` 61MB，官方 release 钉 sha lock），九件 `mihomo_*` 工具。
- 长任务系统通知（锁屏可见）/ 任务期 wake lock / 登录通知跟随任务开关。

### 界面

- **六套主题**：跟随系统（深=Terminal、浅=OmLight）/ Omarchy / Gruvbox / Terminal / OmLight / Eink——Skin 枚举内部有八个值（Zai / Tokyo / QWatermark 不在选择器里）。
- **28 个像素风图标**（Eink / Terminal 主题，`tools/gen-pixel-icons.py` 从素材生成，16×16 网格 omarchy 色板）。
- **一个 APK 适配多形态**：方屏 / 手机 / 折叠内外屏 / 平板 / 横屏 / 桌面窗口——尺寸连续缩放（UiScale）+ 布局三分类（dock 左/底/内容限宽）。
- **配置备份**：六存储快照（EnginePrefs / UiPrefs / setting.json / provider_config / MCP 登记 / 模块配置）→ 保存 / 恢复 / 删除 / 导出 Download/QCode/（卸载幸存）/ SAF 导入。

## 在这个项目里加工具前，先看三条铁律

在这台手机上跑外部程序有三条实测出来的规矩，违反其中任何一条，表现都是「命令没有输出、会话突然结束」：

1. **不能执行 App 数据目录里的程序**（`Permission denied`，退出码 126）。要执行的程序必须以 `lib*.so` 打进 APK（落在 `nativeLibraryDir`），再在 `files/bin` 里建链接。只被读取的内容（jar、脚本、数据）放数据目录没问题。
2. **自带的 bash 必须是打过补丁的**（`tools/patch-bash.py`，出包时会自动核对）。它是 Alpine 的 bash-static（musl 静态链接），
   判断「文件能不能执行」时会调 `faccessat2`，安卓对 App 的系统调用过滤直接把 bash 杀掉——这就是「裸命令静默中断」的真正原因。
   换 bash、或者新增任何 musl 静态链接的程序，都要先在 App 自己的进程里按 `docs/02` 的对照实验测一遍。
3. **不要再引入 BusyBox**：它在这个环境下跑不起来，还会连累整条命令会话。

细节、对照实验的完整表格和自查办法见 [`docs/02-架构设计.md`](docs/02-架构设计.md) 开头的「三条铁律」。
那一节还有一条用五个版本换来的教训：**验证必须在智能体真正走的链路上做**（上游会给每条命令套一层「快照」，不是随手起的 `bash -c`）。

## 界面截图

在 P26 尺寸（1440×1440）的模拟器上拍的，用的是测试用的模拟模型。浅色：

| 新建任务 | 项目列表 | 设置 |
|---|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="新建任务" width="260"> | <img src="docs/screenshots/p26-projects.png" alt="项目列表" width="260"> | <img src="docs/screenshots/p26-settings.png" alt="设置" width="260"> |
| **插件市场** | **工作流** | **个人中心** |
| <img src="docs/screenshots/p26-market.png" alt="插件市场" width="260"> | <img src="docs/screenshots/p26-workflows.png" alt="工作流" width="260"> | <img src="docs/screenshots/p26-account.png" alt="个人中心" width="260"> |

深色（同一套界面，墨线换成浅色）：

| 新建任务 | 项目列表 | 设置 |
|---|---|---|
| <img src="docs/screenshots/p26-newtask-dark.png" alt="新建任务（深色）" width="260"> | <img src="docs/screenshots/p26-projects-dark.png" alt="项目列表（深色）" width="260"> | <img src="docs/screenshots/p26-settings-dark.png" alt="设置（深色）" width="260"> |
| **插件市场** | **个人中心** | |
| <img src="docs/screenshots/p26-market-dark.png" alt="插件市场（深色）" width="260"> | <img src="docs/screenshots/p26-account-dark.png" alt="个人中心（深色）" width="260"> | |

**同一个 APK**，在 Q25 尺寸（720×720）和 P26 尺寸下各是哪一档：dock、图标、输入框卡片占屏幕的比例一样。

| P26 尺寸（放大一成的那一档） | Q25 尺寸（基准那一档） |
|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="P26 尺寸" width="300"> | <img src="docs/screenshots/q25-newtask.png" alt="Q25 尺寸" width="300"> |

## 构建

```bash
source tools/env.sh
git clone https://github.com/zai-org/ZCode upstream/ZCode && cd upstream/ZCode && git checkout 82a618d43999 && cd -
# 上游源码不进仓库（.gitignore 排除 /upstream/）；engine/patches/ 的五个补丁构建时自动 git apply

tools/dev-cycle.sh                # 全量：patch-bash → esbuild 核对 → build-guard-so（rust .so）
                                  #   → build-engine（engine.zip + 补丁 + 交叉校验）→ rust-gate（46 套件 + map --check + 打包守卫）
                                  #   → gradle assembleDebug → 装机 → 等引擎就绪
tools/dev-cycle.sh --no-engine    # 只改了安卓代码时（跳过引擎打包）
tools/dev-cycle.sh --fast         # rust-gate 跳打包守卫
node tools/test-build-engine-guard.cjs   # 打包链路守卫单跑
```

- **clean 重建必须两次调用**：`gradlew :app:clean` 和 `:app:assembleDebug` 分开跑（单次调用时 chaquopy 的 configuration-time 钩子写的 proguard 规则会被 clean 的 wipe 掉，R8 报「Supplied proguard configuration does not exist」——再跑一次 assemble 即愈）。
- 对设备执行 adb 都经过 `tools/device.sh`（`ZCODE_DEVICE` 选设备；只连一台真机时自动用它）。
- 构建纪律的完整说明见 [`docs/03-构建与安装.md`](docs/03-构建与安装.md)。

## 目录结构

```
zcode-P26/
├── README.md                 ← 本文件
├── LICENSE                   ← MIT
├── docs/                     ← 项目文档（01 决策 / 02 架构 / 03 构建 / 04 进度日志 / 05 计划 / 06 工具链 / 07 版本志）
├── upstream/ZCode/           ← ZCode 源码（v4.2.0，commit 82a618d4）。只读，不进仓库，构建前自己 clone
├── engine/                   ← 引擎入口、预载脚本、打包脚本；patches/ 是上游补丁；rust/ 是护栏 Rust 移植；skills/ 内置技能
├── android/                  ← 安卓工程（原生界面 + 引擎前台服务 + 心跳保活）
├── prebuilts/                ← 原生库（libnode/libmihomo/esbuild/termux 工具链/护栏 .so）和 build-tools
├── 素材/                     ← 图标素材与生成脚本（raw/ 和字体原件不进仓库）
├── dist/                     ← 产出的 APK（不进仓库）
└── tools/                    ← 工具链与调试脚本（dev-cycle / rust-gate / build-guard-so / fetch-* / test-*）
```

## 版本史

- **1.2 → 1.5.2**：界面重做（dock + 原厂主题）、一 APK 多形态、裸命令修复（bash 补丁 + toybox）、在手机上编安卓 App、内置 Python / pnpm / git / read_document、命令底线、前端工具链——详见 [`docs/07-版本志.md`](docs/07-版本志.md)。
- **1.6**（2026-12-09~12）：定名 QCode、全面 QCode 化（探针身份 / MCP 工具名 zcode_*→qcode_* / 技能目录）、28 像素图标、Eink 动画默认关、ADB 多设备与 N5 远程装机链、模块 A/B/C1-C6、ssh-bridge 看门狗。
- **1.7.0**（2026-12-12~14）：LuxiInfer NPU 集成时代（v4-v17 七层 bug 修复链）→ 教授拍板 revert 回 mihomo 集成版（v24，200.5MB）。
- **1.7.1 / v30**（2026-12-15，主线最后版本）：rust-anything 护栏化（file-guard-rs / hardline-rs / builtin-skills-rs，NDK 交叉编译 .so 进 APK + rust-gate 12 项 + 46 套件 + 录制回放）、OPlus Hans 冻解心跳保活（:main 线程，N5 五分钟冻解闭环）、配置备份（六存储快照 + 导出/导入）、终端风像素图标、设置文案规范化、速度/电耗/内存终审（readyMs 测量修复 + keepAlive 默认关 + 空闲回收实证）。**开源发布准备**（12-16/17）：README 重写 + 版本志移入 docs/07 + 敏感面 env 化（openviking 连接模板 / qwen-provider 端点三件 / mihomo 订阅模板化）+ rust-gate 试点守卫。全量编年史见 [`docs/04-进度日志.md`](docs/04-进度日志.md)。

## 姊妹项目：qcode-lite

**QCode 的 Rust 移植轨**：rpi 内核替换 `:engine` 的 node 运行时（libzcode-rpi 51.5MB 解包），壳侧 ProcessBuilder 起 rpi host，git/python/documents/browser/openviking 五个 MCP 改 cdylib Rust 插件（gix / 六固定工具 / read_document / 七工具 / ov_* 十四工具），Chaquopy 栈整只移出。2026-12-16 从本仓 `qcode-lite` 分支拆成独立项目（applicationId `com.qcode.lite`，label「QCode Lite」，与 QCode **并装分离**——数据目录/进程/包名全分）。本仓的 `qcode-lite` 分支保留开发史。

## 来源与许可

本项目自己的代码采用 **MIT**（[LICENSE](LICENSE)）。带着的第三方部分各有各的许可证：

| 部分 | 来源 | 许可证 |
|---|---|---|
| 引擎运行时（Node 24 安卓原生库等）、ripgrep | [jackwener/DSH-Android](https://github.com/jackwener/DSH-Android) 的预编译产物 | Node.js 许可 / Apache-2.0 |
| bash 5.2.15 | Alpine 的 `bash-static`（经 DSH-Android 的预编译产物带入）；**本项目打了一处二进制补丁**（`tools/patch-bash.py`，见「三条铁律」第 2 条） | GPL-3.0-or-later |
| 命令行工具 | Termux 软件源 40 包（`tools/fetch-termux-tools.py` 拉 deb、二进制改名 lib*.so 进 jniLibs，multi-call 去重）+ 系统 toybox | 各自的许可证 |
| mihomo 代理内核 | [MetaCubeX/mihomo](https://github.com/MetaCubeX/mihomo) release `mihomo-android-arm64-v8a` v1.19.35（`tools/fetch-mihomo.py` 钉版本 + sha lock） | GPL-3.0 |
| 内置 Python | [Chaquopy](https://chaquo.com/chaquopy/) CPython 3.12 + pip 包（requests/PyYAML/openpyxl/dateutil/black/isort/pyflakes/pycodestyle/mccabe/Pillow） | 各自的许可证 |
| aapt2 及其共享库（abseil、protobuf、fmt、libpng、expat、libc++） | Termux 软件源的预编译包（`tools/fetch-build-tools.py` 生成，版本和校验值锁在 `android/prebuilts/build-tools/termux.lock.json`）；**本项目改过它们**：依赖名原地改写，libc++ 改名 `libzcxx.so` | Apache-2.0（aapt2、abseil、libc++）；BSD-3-Clause（protobuf）；MIT（fmt、expat）；libpng 许可 |
| ECJ、d8、apksigner、android.jar（「在手机上编安卓 App」用） | Termux 软件源的 `ecj` 包；安卓 SDK 的 build-tools 和 platforms | EPL-2.0（ECJ）；BSD-3-Clause（d8）；Apache-2.0（apksigner）；安卓 SDK 许可（android.jar） |
| 智能体、服务端；界面照它的桌面版用 Kotlin 重写 | [zai-org/ZCode](https://github.com/zai-org/ZCode) v4.2.0（`82a618d4`，引擎主线追平；改动走 `engine/patches/` 五个补丁） | Apache-2.0 |
| 界面文案、线画的小图标 | ZCode 的中文语言包；图标库 lucide | Apache-2.0；ISC |
| 像素图标的原图 | 本项目用 LibTV（Seedream 5.5）按文字生成 + `gen-pixel-icons.py` 光栅化 | 本项目素材 |
| 手写体 | [站酷庆科黄油体](https://github.com/googlefonts/zcool-qingke-huangyou) | SIL Open Font License 1.1 |
| 护栏 Rust 移植（file-guard-rs / hardline-rs / builtin-skills-rs） | 本项目（rust-anything 管线，NDK 交叉编译） | MIT |

完整的第三方清单见 [`docs/licenses/第三方程序.md`](docs/licenses/第三方程序.md)。

**GPL-3.0 组件的对应源码**：bash 5.2.15 = Alpine aports 的 bash-static 5.2.15 源码 + 本仓 `tools/patch-bash.py`（只改一条指令 4 个字节的二进制补丁，原版和补丁版的指纹都记在脚本里，`tools/test-bash-patch.cjs` 出包前核对）；mihomo 内核 = [MetaCubeX/mihomo](https://github.com/MetaCubeX/mihomo) v1.19.35 官方 release `mihomo-android-arm64-v8a` **未改动**（`tools/fetch-mihomo.py` 钉版本 + sha256 lock）。

## 文档

- [`docs/01-决策与对齐.md`](docs/01-决策与对齐.md)：所有已经定下的需求（P26 时期、Q25 时期、合并之后的三部分）
- [`docs/02-架构设计.md`](docs/02-架构设计.md)：进程模型、各组成部分；开头是界面结构、皮肤、两档尺寸，后面是引擎、数据层、设置页、插件界面
- [`docs/03-构建与安装.md`](docs/03-构建与安装.md)：环境、构建、装机、调试、模拟器、贴图和字体
- [`docs/04-进度日志.md`](docs/04-进度日志.md)：每一步做了什么（全量编年史，到 v30）
- [`docs/05-下一步工作计划.md`](docs/05-下一步工作计划.md)：两条主线的升级节奏、五线程社区调研结论、阶段 0-3 工作计划与拍板问题
- [`docs/06-工具链.md`](docs/06-工具链.md)：Termux ↔ QCode 工具链关系理顺 + 六角度深调 + 缺口总表 + 全社区调研优雅解法总表
- [`docs/07-版本志.md`](docs/07-版本志.md)：1.2 → 1.5.2 的完整版本说明（原 README changelog 段）
- [`docs/协议/`](docs/协议/)、[`docs/design/`](docs/design/)、[`docs/research/`](docs/research/)：ZCode 客户端协议规范、界面清单、调研规格、社区调研结论（t1-t5 六角度 + r6-r8 全社区优雅解法）
- [`tools/desktop-skin/`](tools/desktop-skin/)：桌面版皮肤注入壳（Omarchy / Omarchy 浅色 / Gruvbox 三套，装进桌面 ZCode，重启生效）