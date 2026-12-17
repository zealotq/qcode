# 线程 5 · 涂鸦主线——Android 壳层主线的现状与同步策略

> 2026-12-10 调研。对象：QCode 骑的第二条主线——涂鸦（TANGZHUO12）壳层主线。
> 方法：GitHub API（repos/commits/tags/releases/readme/git-trees/git-blobs）+ 本地 QCode 仓库 git hash-object 逐文件比对 + 内部文档交叉验证。
> 标注约定：**【实证】**= GitHub API / 仓库源码 / 本地 git 读到；**【推测】**= 由实证推断。

---

## ① 一句话结论

**涂鸦壳层主线是「一个开发者、两条仓库线」：方屏线 `TANGZHUO12/zcode-P26`（QCode 的直接祖先，v1.5.7 @ `30fae09`，12-07 起静默）+ 竖屏线 `TANGZHUO12/zcode-android`（1.6.2 @ `5648554`，三天发七版、当天还在动，是壳层主线的活跃前沿）。两线壳层 73% 字节级同源（177 个共有 kt 文件里 130 个完全一致），QCode 的壳层与方屏 v1.5.7 也有 58% 字节级一致（173 个共有文件里 101 个一致）——这是一条「轻触式 fork」主线，同步代价已被 C 档拆分封顶。QCode 真正缺的是两块：方屏 v1.5.7 那次「竖屏 1.5.3–1.5.7 通用改动回灌」带来的 30 文件架构重构（RPC 水位 / 会话闸门 / browser_screenshot / 工具折叠 / 依赖管理 / 动态堆上限，12 项优势里 QCode 还缺 1–5、8、12），以及竖屏线 1.5.8–1.6.2 长出来的安卓侧新能力（真 git 2.56.1 退役 isogit 补丁、进程空闲回收、原生护栏、Termux 动态 bash、终端 / NAS / Go / JDK / GCC 工具链、文档查看器、平板适配）。节奏上：引擎基线两线都钉死在官方 v4.0.0（滞后官方两个版本、短期不动），所以「追官方引擎主线」仍是第一优先（线程 1 已论证 2–4 天封顶），「追涂鸦壳层主线」是第二优先且可以搭车——壳层同步便宜、竖屏线几乎日更，watch 坐标用两条线的 releases.atom + 腾讯云 COS 更新清单即可。【实证为主】**

---

## ② 涂鸦方屏线 TANGZHUO12/zcode-P26 现状

### 2.1 仓库元数据【实证，api.github.com/repos/TANGZHUO12/zcode-P26】

| 项 | 值 |
|---|---|
| 描述 | 「安卓版本的zcode，为P26深度适配优化，本地harness」 |
| license | **MIT**（本项目自己的代码；随包第三方各有许可，见 2.6） |
| ★ / forks / issues | **1 / 0 / 0** |
| default_branch | main |
| created_at | 2026-12-04T16:22:28Z |
| **pushed_at** | **2026-12-07T15:06:16Z**（截至 12-10 已静默 3 天） |
| fork / parent | false / null（**独立仓库，不是 GitHub fork**） |
| size | 84,328 KB |

### 2.2 HEAD / tag / 版本历史【实证，/commits、/tags、/releases、/readme】

- **HEAD = `30fae09`**（2026-12-07T15:05:45Z）= tag **v1.5.7**，commit 信息「chore: 仓库脱敏——开发文档不随仓库分发、README 精简、设备脚本去掉本机路径和序列号」。**v1.5.7 之后零新 commit**。
- **10 个 tag**：v1.3 → v1.3.6 → v1.3.7 → v1.4.1 → v1.4.2 → v1.4.3 → v1.5.0 → v1.5.1 → v1.5.2 → **v1.5.7**（全带 v 前缀）。
- **3 个 Release**（各带 `zcode.apk` 资产）：v1.5.1（12-06T15:05）、v1.5.2（12-06T21:54）、**v1.5.7（12-07T15:40）**。
- README 更新记录（方屏线自己的版本叙事）：
  - **1.4** — 在手机上编安卓 App（zc init/build/install，不装 JDK）
  - **1.5.0** — 文档读取（docx/xlsx/pptx/pdf/rtf/odt/epub + GBK）与工具清单稳定化
  - **1.5.1** — 内置 Python、pnpm、git、文档 outline、检查更新
  - **1.5.2** — 内置 Python（Chaquopy 3.12，requests/PyYAML/openpyxl/Pillow/black/isort）；pnpm 与原生包闸门（esbuild 自带、rollup 走 wasm、TypeScript 退 6.x）；9 个 git 工具（isomorphic-git）；命令底线；对话表格按内容排、输入法组合区
  - **1.5.7** — 修「新建任务后消息迟迟不出现、对话不刷新」（合并闸门 Job→布尔标记；断档恢复状态加 @Volatile）；**同时把竖屏版 1.5.3–1.5.7 里和屏幕形状无关的改动同步过来**（见 2.3）
  - 注意：**1.5.3–1.5.6 是竖屏线专属版本号**，方屏线从 1.5.2 直接跳到 1.5.7。【实证】

### 2.3 关键 commit：1.5.7 回灌同步 `773937a`【实证，/commits/773937a】

这是方屏线现状里**最重要的一条 commit**（65 文件，+2,942/−223），commit message 原文点破了两个仓库的关系：

> **「竖屏版是方屏线 1.5.2 的完整副本（从 1.5.3 起独立成一个 App）；两边以后大概会再合并，先把通用改动对齐。」**

- **带过来的**（屏幕形状无关）：收帧不丢 + 断档恢复（照桌面端 conversationProjectionStore 重写：不限长度队列、后台解码、**带水位续传**、同一时刻只跑一个恢复、迟到/重复帧丢弃；TopicFeed 恢复状态加 @Volatile）；工具调用折叠（ToolCollapse）；六个命令行工具（patch/make/tree/zip/xz/jq，Termux ELF，RUNPATH 原地改 `$ORIGIN`）；项目管理看/清依赖（StorageUsage + DependencyCleanup）；**browser_screenshot**（面板开着走 PixelCopy、后台走离屏渲染 OffscreenPageRenderer，第八个浏览器工具）；引擎三处（堆上限按设备内存 15%、通知栏「停止引擎」不再被界面拉回、Python 重启后能重连）；1.5.7 界面卡顿修复（合并闸门改布尔 publishing + republish）。
- **没带过来的**：竖屏两栏布局、独立包名/签名钥匙/更新目录。
- 验证：安卓单测 397 个全过；方屏模拟器确认。
- 改动落点（kt 文件）：data/（ConversationSession +62/−9、SessionsIndex、**StorageUsage 新增 128 行**、**TopicFeed +253/−24**、ZCodeServices）、engine/（EngineController、EngineEnv、EngineInstaller、EnginePaths、EngineService、PythonService）、rpc/（**RpcClient +67/−21**、**RpcTransport +41/−37**、ZCodeConnection）、ui/（MainActivity、**Timeline +74/−16**、**ToolCollapse 新增 59 行**、**BrowserCapture +103/−15**、BrowserCapturePlan 新增、BrowserPane、BrowserScripts、BrowserSession、**OffscreenPageRenderer 新增 208 行**、**DependencyCleanup 新增 152 行**、ProjectManagementSection）+ 6 个新测试文件（TopicFeedTest 250 行、WorkspaceDependenciesTest、EngineEnvTest、RpcClientTest、ToolCollapseTest、BrowserCapturePlanTest）+ 11 个新 jniLibs（libjq/libjqbin/libmake/libpatch/libtreebin/libxzbin/libzipbin/libbz2/liblzma/libonig/libandroid-support）+ engine/browser-bridge.mjs、browser-mcp.mjs、6 个技能、tools/（browser-bridge-call.mjs 新增、device.sh、fetch-build-tools.py、test-command-tools.cjs 新增）。

**这正好对应内部「涂鸦 12 项优势」里的 ①②③④⑤⑫**——即 QCode 基线（1.5.2）落后方屏 v1.5.7 的那批架构重构。【实证+内部文档交叉验证】

### 2.4 引擎同步关系【实证，README 许可表 + t1 线程 + patches 目录】

- **引擎基线 = 官方 ZCode v4.0.0（commit `a4b4445`）**。README 许可表：「智能体与服务端 | zai-org/ZCode v4.0.0 | Apache-2.0」。
- `upstream/ZCode` 源码**不进仓库**（构建前自己 clone）；补丁放 `engine/patches/`，构建时 `build-engine.mjs` 开头的 `applyUpstreamPatches()` 按文件名顺序 `git apply`（幂等：`--reverse --check` 能过就跳过）。
- **方屏线补丁 = 0001-toolset-order-and-probe + 0002-git-snapshot-isomorphic-git**（两个）。
- 与官方 main（v4.2.0 @ `82a618d`，12-07）的关系：**滞后 2 个版本 / 152K 行**（t1 线程 ⑤.2 结论；Yhoanes/zcode-android 也钉 v4.0.0，说明整个安卓本地派引擎基线普遍停在 v4.0.0）。【实证】

### 2.5 仓库规模与壳层【实证，/git/trees/30fae09?recursive=1】

- **911 个文件**（blob）。顶层目录：`素材/`、`android/`、`engine/`、`prebuilts/`、`tools/`（**无 docs/**——脱敏 commit 30fae09 把开发文档移出仓库）。
- 分区：android/app 348、engine/documents 202、android/prebuilts 82、素材/out 28、engine/vendor 14、engine/skills 8、engine/npm 5、engine/git 4、engine/build-tools 4。
- **壳层 Kotlin（android/app/src/main/java）= 178 个 .kt**（包名 `com.tangzhuo.zcode`）。
- **jniLibs = 71 个 .so**（含 libdshengine/libdshnode/libnode/librg 的 DSH 预编译产物 + libbash.so 补丁版 Alpine bash + Termux 少量工具）。
- **8 个内置技能**：涂鸦zcode使用引导、android-build、android-cli、documents、git、npm-packages、python-run、zcode-browser。
- build.gradle.kts：namespace/applicationId `com.tangzhuo.zcode`，versionName "1.5.7"，versionCode 动态（`zcode.versionCode` 属性，形如 2026120501）。

### 2.6 许可链【实证，README 许可表】

| 部分 | 来源 | 许可证 |
|---|---|---|
| 引擎运行时（Node 24 安卓原生库等）、ripgrep | **jackwener/DSH-Android** 预编译产物 | Node.js / Apache-2.0 |
| bash 5.2.15 | Alpine `bash-static`，**本项目打过一处二进制补丁**（tools/patch-bash.py） | GPL-3.0-or-later |
| 命令行工具（patch/make/tree/zip/xz/jq 及库） | Termux 软件源预编译包 | GPL-3.0 / GPL-2.0 / Info-ZIP / MIT / BSD-2 |
| 智能体与服务端 | zai-org/ZCode v4.0.0 | Apache-2.0 |
| 内置 Python | Chaquopy + CPython | MIT / PSF |
| 文档解析 | pdfjs 等 | Apache-2.0 |
| 图标 | lucide | ISC |
| 手写体 | 站酷庆科黄油体（res/font/zcode_doodle.ttf，5.7MB） | SIL OFL 1.1 |

### 2.7 活跃度判断【实证+推测】

方屏线 12-04 建仓、12-07 发到 v1.5.7 后**静默 3 天**。结合 773937a 的原话「两边以后大概会再合并」——**方屏线是「稳定基线」，竖屏线是「活跃前沿」**；方屏线的下一次动作大概率是把竖屏 1.5.8–1.6.x 再回灌一轮（或两线合并）。【推测】

---

## ③ 涂鸦竖屏线 TANGZHUO12/zcode-android 现状

### 3.1 仓库元数据【实证，api.github.com/repos/TANGZHUO12/zcode-android】

| 项 | 值 |
|---|---|
| 描述 | 「涂鸦zcode 竖屏版：把 ZCode『AI 编程智能体』整个搬进安卓手机本地运行。原生界面、竖屏两栏、不 root、不依赖开发者模式。」 |
| license | **MIT** |
| ★ / forks / issues | **2 / 0 / 0** |
| created_at | **2026-12-07T12:08:07Z**（比方屏线晚 3 天建仓） |
| **pushed_at** | **2026-12-10T02:00:09Z**（**当天还在推！**） |
| fork / parent | false / null（独立仓库） |
| size | 192,532 KB（方屏线的 2.3 倍） |

README 自述两线关系：「这个仓库是**竖屏版**。另有一条方屏线（3.5 英寸方形屏手机），包名 `com.tangzhuo.zcode`，**两者可以装在同一台手机上，数据不互通**。」【实证】

### 3.2 HEAD / tag / 发版节奏【实证，/commits、/tags、/releases】

- **HEAD = `932ce9d`**（2026-12-10T02:00:04Z）「docs(1.6.2): 更新说明补一句『完成平板适配』」——**比 tag 1.6.2（`5648554`，12-10T00:33:54Z）新一个 docs commit**。
- **16 个 tag**：v1.3 → v1.3.6 → v1.3.7 → v1.4.1 → v1.4.2 → v1.4.3 → v1.5.0 → v1.5.1 → v1.5.2 → 1.5.5 → 1.5.7 → v1.5.8 → 1.5.9 → 1.6.0 → 1.6.1 → **1.6.2**（1.5.5 起改用无 v 前缀；1.5.6 是纯修复版无 tag）。
- **7 个 Release，三天发完**（各带 APK 资产 `zcode.-vX.Y.Z.apk`）：

| Release | 发布时刻（UTC） | 间隔 |
|---|---|---|
| 1.5.5 | 12-07T12:42 | — |
| 1.5.7 | 12-07T15:21 | +2.6h |
| v1.5.8 | 12-08T00:30 | +9.2h |
| 1.5.9 | 12-08T17:53 | +17.4h |
| 1.6.0 | 12-09T08:38 | +14.8h |
| 1.6.1 | 12-09T17:22 | +8.7h |
| **1.6.2** | **12-10T00:43** | +7.4h |

**几乎日更、一天两版**——这是整个安卓 ZCode 生态里发版最勤的项目。【实证】

### 3.3 版本历史 1.5.3 → 1.6.2（README 更新记录）【实证】

- **1.5.3** — 竖屏两栏布局；系统状态栏适配；**独立的包名与签名**；浏览器截图工具（含离屏渲染）；引擎堆上限按设备内存 15%；修「停止引擎」被拉回、Python 重连。
- **1.5.4** — 修锁屏后对话拉不到底（**收帧不丢、断档恢复照桌面端重写**）；工具调用折叠；六个命令行工具（RUNPATH→`$ORIGIN`）；项目依赖查看与清理。
- **1.5.5** — 修「项目依赖」卡片文字重叠；「重新扫描」显示扫描时间；技能说明改成把产物放工作区。
- **1.5.6** — 修 1.5.4 引入的卡顿（合并闸门位置写错，重建被放大成每帧一次）；合并间隔 16→50ms。
- **1.5.7** — 修界面卡顿：合并闸门 Job→布尔标记；断档恢复状态加 @Volatile。
- **1.5.8** — **终端**（设置开关默认关；每行命令先过护栏，整棵进程树套**原生护栏**）；**C 工程**（TinyCC、cc/ar、make）；**命令外壳换成安卓动态 bash**（重定向也能被护栏看到）；会话折叠把思考并进去；界面字体可跟随系统；新增「应用文档」；浏览器加**标签页**并修卡死/崩溃；新增 **NAS 辅助**（配对、体检、下载工具站）。
- **1.5.9** — **泛办公**：文档查看面板（「文件」标签下看 PDF/Word/Excel/PPT）、对话产物卡片（查看/分享/存下载）、写 Word/Excel/PPT 并自检（docx_lint/xlsx_lint/pptx_lint、document_screenshot）；Python 加 numpy/pandas；**Go 整套工具链**进安装包（go-run/go-test 编成 wasm 交 Node WASI 跑）；依赖和编译缓存按项目分；工具调用行显示中文种类+简介；**自动提示更新**；内置技能只能开关、内置 MCP 不能删除。
- **1.6.0** — **JDK/Kotlin/Gradle 项目级依赖**（外源下载+固定转换+逐文件校验+测速选镜像）；**GCC 16.2.0** 进安装包（C/C++，-O2、C17、C++17、as/ld/ar、混编，zc-run 跑共享库，TinyCC 留着「改一行马上跑」）；工作流技能随包带；读文档改进（PDF 无文字层页列页码、document_screenshot 看任意页、图片直接读）；修若干崩溃。
- **1.6.1** — **Python 装包 py-data**（matplotlib 一组，项目级依赖，`zc_dep_install py-data` 约 9MB）；存 PDF/EPS 修复（fontTools 的 timeit 封存前预加载）；**7zz**（7-Zip 26.06，+1.2MB，解 7z/zip/gzip/bzip2/xz/tar/rar/zstd/iso/wim）；体验套餐显示修复；平台标识补 `android-aarch64`；**产物按会话存**（`<工作区>/.zcode/artifacts/<会话ID>/`，不再写公共下载目录）；胶囊面板限高可滚动；修浏览器双标签崩溃；**进程空闲回收**（照官方那套收紧：会话常驻池 8/16/10 分钟→2/4/5 分钟，智能体进程 30 分钟没请求整棵回收，插件进程 10 分钟）；Python 进程预加载原生护栏（先 observe）。
- **1.6.2** — **真 git 替换九个 git_\* 工具**（见 3.4）；**Office 转 PDF**（document_pdf，图片型 PDF）；**PDF 工具箱**（pypdf，项目级依赖 py-pdf）；`zc build` 支持把 jniLibs 里的 .so 打进 APK（不压缩、16KB 对齐）；dynamic-workflows 技能说明中文化；**完成平板适配**（宽屏自动用左侧 dock 布局，平板实测可用）。**体积只涨约 1.75MB**。

### 3.4 1.6.2 真 git 的具体做法【实证，/commits/5648554（105 文件，+6,529/−23,105）+ git-core/README.md + patches/README.md】

**退役 isomorphic-git（−23,105 行的主体）**：
- 删 `engine/vendor/isomorphic-git/`（isomorphic-git.bundle.mjs **18,341 行** + LICENSES.txt 1,311 + SOURCES.txt 53）
- 删 `engine/git/`（diff.mjs 166、index.mjs 886、register.mjs 49、server.mjs 72——九个 git_* MCP 工具）
- 删 `engine/patches/0002-git-snapshot-isomorphic-git.patch`（135 行）
- 删 `tools/build-isogit-bundle.mjs`（159）+ `tools/isogit-bundle/`（entry/package-lock 1,095/package.json）
- 删 `tools/test-git-snapshot.mjs`（99）+ `tools/test-git.mjs`（386）

**换上真 git 2.56.1（+6,529 行的主体）**：
- `android/prebuilts/jniLibs/arm64-v8a/libzcgit.so` + `libzcgitremote.so`——由 **`tools/build-git.py`（336 行）自编**（git 本体 + 三个自带脚本 git-submodule/git-sh-setup/git-sh-i18n，解释器行换 `/system/bin/sh` + templates/ + SOURCES.txt 校验值）。
- `engine/git-core/`（30 文件）：git-remote-http、git-remote-https（入口脚本）、**git-remote-https.mjs（774 行，手写——用 App 自带 Node 走 git 智能 HTTP 协议）**、git-sh-i18n、git-sh-setup（358）、git-submodule（671）、no-hooks/README、templates/（各色 hook 样例）。
- `engine/git-tools.mjs`（258 行）：prepareGitTools() 引擎启动时、服务端起来之前调一次——① 清掉旧 isogit MCP 登记（每启动都清）；② 令牌从 `~/.zcode/git-credentials.json` 迁到 `~/.git-credentials`（credential.helper=store，先写新读回核对再删旧）；③ 默认配置三项；④ core.hooksPath 指到空目录（**钩子默认不跑**，要用的仓库用户自己打开）。
- `tools/native/gitremote.c`（90 行）+ `zcgitremote.fp`——**ELF 启动器**（安卓不允许直接执行 `#!` 脚本，git 的远端助手和自带脚本用一个小 ELF 启动器转交，https 走 App 自带 Node，不额外带 curl/openssl）。
- 测试：`tools/test-git-https.cjs`（362）+ `tools/test-git-tools.cjs`（320）+ `tools/test-fixtures/smart-http-server.cjs`（79）。
- 能力边界：**clone/commit/push/pull/branch/merge/rebase/stash/submodule/tag 都能用，脚本里也能用；只支持 https 仓库（不带 ssh）、不带 git-lfs**。
- 摆法：`files/bin/git`、`git-upload-pack`、`git-receive-pack`、`git-upload-archive` → libzcgit.so（git 按「自己被叫什么名字」办事）；`GIT_EXEC_PATH`/`GIT_TEMPLATE_DIR` 指 git-core/（EngineEnv.kt）；git-core/ 里脚本每次启动补执行位（引擎目录对模型只读 0644）。

**1.6.2 其余改动**：DocumentPdfExport.kt（376）+ DocumentPdfPlan.kt（196）+ DocumentPdfPlanTest.kt（147）；viewer assets（docx/pdf/pptx/xlsx viewer JS）；BuiltinMcp.kt、EngineEnv.kt（+10/−3）、EngineInstaller.kt（+45）、ToolDisplay.kt、BrowserScripts.kt、BrowserSession.kt（+31）、zcode_runner/__init__.py（+20/−12）、browser-bridge.mjs、browser-mcp.mjs（+27/−3）、build-engine.mjs、build-tools/cli.mjs、project-deps.mjs、main.mjs、python-mcp.mjs、6 个技能（git/SKILL.md +86/−44 重写）、fetch-python-wheels.py（+76/−39）、build-native.sh、大量测试。

### 3.5 引擎同步关系【实证】

- **引擎基线同样 = 官方 ZCode v4.0.0**（README 许可表；t1 线程用 0003 补丁 pre-image blob 与 a4b4445 逐一吻合验证：session-resident-pool `c9a2bdbe`、node.ts `5b4b636f`、zcodeAgentService `902bbb07`）。
- **竖屏线补丁 = 0001-toolset-order-and-probe + 0003-agent-and-session-idle-reclaim**（0002 在 1.6.2 退役）。0003 三个常数各有环境变量可调（`ZCODE_SESSION_RESIDENT_TARGET`/`_HIGH_WATER`/`_IDLE_MS`、`ZCODE_AGENT_IDLE_TIMEOUT_MS`、`ZCODE_PLUGIN_AGENT_IDLE_TIMEOUT_MS`），判定条件一个没改（没在跑、没有待确认、没有排队、没有界面在订阅才算空闲）。
- build-engine.mjs 的 pnpm 命令与方屏线完全相同（`@zcode/cli... build` + `build:desktop-agent` + `@zcode/server exec tsup`）。【实证，t1】

### 3.6 仓库规模与壳层【实证，/git/trees/932ce9d?recursive=1】

- **2,787 个文件**（方屏线的 3 倍）。顶层：`素材/`、`android/`、`engine/`、**`nas/`**、`tools/`（无 docs/、无顶层 prebuilts/）。
- 分区：android/prebuilts **1,459**（Termux 工具链全家：go/java/gcc/7zz/node-pty 等）、android/app 611（kt + **viewer assets 211** + res）、engine/documents 203、engine/skills 36、素材/out 32、engine/git-core 30、engine/vendor 17、tools/native 14、nas/ 5+。
- **壳层 Kotlin = 200 个 .kt**（namespace 仍 `com.tangzhuo.zcode`，applicationId `com.tangzhuo.zcode.android`）。
- **jniLibs = 106 个 .so**（方屏 71 的基础上加 lib7zz、libegcc/libzcgcc*（GCC）、libzcgit/libzcgitremote（真 git）、libzcgo*（Go：go/go_asm/go_compile/go_link/go_vet/gofmt）、libzcjava 等）。
- **10 个内置技能**：涂鸦zcode使用引导、**c-go-projects**、documents、**dynamic-workflows**、git、**java-projects**、**nas**、npm-packages、python-run、zcode-browser（**去掉了方屏的 android-build/android-cli**——被 java-projects 的 JDK/Kotlin/Gradle 项目级依赖取代）。
- engine/ 比方屏多：allowlist.mjs、gcc-tools.mjs、git-core/、git-tools.mjs、go-tools.mjs、go-wasi.mjs、guard-rules.cjs、java-tools.mjs、node-pty/（android-arm64/pty.node 预编译 + .fp）、project-deps.mjs（61KB）、project-tools.mjs、terminal-gateway.mjs（20KB）、deps/termux-deb.mjs；vendor/ 只剩 office+pnpm（isomorphic-git 已撤）。
- **tools/native/**（NDK 编译，MIT，本项目自己写）：guard.c（原生护栏）、preload.c、run.c（zc-run 启动器）、cc.c、ar.c、java.c、gitremote.c + 各 .fp。
- **nas/**（顶层）：build.mjs、package.mjs、check-compat.sh、local-check.mjs、skill/（SKILL-强配合/SKILL-必要配合）、src/（docker-compose 模板）、发布到GitHub用/——NAS 工具站（配对、体检、下载）。
- build.gradle.kts：versionName "1.6.2"，minSdk 29，targetSdk 36，abiFilters arm64-v8a。
- **平板适配**：`ui/theme/WindowShape.kt`（方屏线没有的新文件）——`enum WindowShape { LeftDock, TopBars }`，高≥宽×1.2（TALL_ASPECT）算竖屏手机走 TopBars（顶上两栏、无左侧栏），其余（方屏 1:1、横屏手机、平板）走 LeftDock（左侧 dock 老布局）。「同一个安装包，按窗口的形状选布局，不看型号。」

### 3.7 更新通道【实证，data/UpdateStore.kt（竖屏线版）】

- 腾讯云 COS 清单：`https://tuyaos-update-1443675672.cos.ap-guangzhou.myqcloud.com/apps/tuya-zcode-android/version.json`（**竖屏目录 `apps/tuya-zcode-android/`，方屏目录 `apps/tuya-zcode/`**，同一个桶）。
- 只看清单里 versionCode 是否比手机上的大；下载边下边算 SHA-256 核对；安装交 ApkInstaller。
- 竖屏线 UpdateStore.kt 与方屏线**不同**（在 47 个分叉文件里——主要是 COS 目录路径不同）。【实证】

### 3.8 许可链差异（比方屏多出来的）【实证，README 许可表】

| 部分 | 方屏线 | 竖屏线 |
|---|---|---|
| bash | Alpine bash-static 5.2.15（**打过补丁**，GPL-3.0） | **Termux bash 5.3.20 + readline 8.3（动态版，没打补丁）**，GPL-3.0 |
| 终端依赖 | 无 | ncurses、libiconv、libandroid-support（Termux 同名包），X11/LGPL-2.1/Apache-2.0 |
| C 编译器 | 无 | TinyCC 0.9.28（Termux tcc + ndk-sysroot），LGPL-2.1/安卓 SDK |
| 7-Zip | 无 | 7zz 26.06（Termux 7zip 包），LGPL-2.1/BSD-3/unRAR |
| 原生护栏/启动器 | 无 | **本项目自己写（tools/native/，NDK 编译），MIT** |

**关键洞察**：竖屏线用「Termux 动态 bash 5.3.20」替掉了方屏线「Alpine 静态 bash + patch-bash.py 二进制补丁」——即 1.5.8 的「命令外壳换新」解决了 faccessat2/SIGSYS 那套铁律 2 的补丁依赖（动态链接的 musl→glibc? 不，Termux 是 bionic 动态链接，本来就不撞 faccessat2 过滤）。【实证+推测】

---

## ④ 两线壳层差异 + QCode 能借鉴什么

### 4.1 两线壳层 hash 级对比【实证，git/trees 双仓 + blob sha 比对】

对 `android/app/src/main/java` 下全部 .kt 按相对路径 + blob sha 比对（方屏 30fae09 vs 竖屏 932ce9d）：

| 指标 | 数 |
|---|---|
| 方屏线 kt | 178 |
| 竖屏线 kt | 200 |
| 共有路径 | 177 |
| **字节级一致** | **130（73%）** |
| 内容不同 | 47 |
| 方屏独有 | 1（ui/panel/PreviewPane.kt） |
| 竖屏独有 | 23 |

- **竖屏独有 23 文件**（竖屏线长出来的新能力）：data/AppDocuments、BuiltinMcp、NasClient、NasPrefs、ProjectCaches；engine/GccToolchain、GoToolchain、NativeGuardPreload；ui/conversation/Artifacts、ToolDisplay、TurnGroups；ui/panel/DocumentPdfExport、DocumentPdfPlan、DocumentViewer、FileActions、TerminalPane、ViewerPane；ui/settings/AppDocumentsSection、NasSection、TerminalSection、UpdatePromptDialog；ui/shell/PrimaryBar；ui/theme/WindowShape。
- **47 个分叉文件**（两线各自演进）：ConversationSession、McpStore、ProviderStore、UiPrefs、UpdateStore、UsageEntitlement、BuildToolsInstaller、EngineController、EngineEnv、EngineInstaller、EnginePrefs、PythonHost、AppModel、MainActivity、Texts、AccountPage、ComposerToolbar、ConversationPane、DraftEmptyState、StatusCapsules、Timeline、ToolCollapse、DoodleIcons、BrowserCapture、BrowserCapturePlan、BrowserPane、BrowserScripts、BrowserSession、OffscreenPageRenderer、Panels、AgentBehaviorSection、AppearanceSection、DependencyCleanup、McpSection、ModelProviderLogic、ModelProviderSection、PermissionsSection、PlanCards、ResourceGroups、SettingsPage、SettingsSearch、SettingsSection、SkillSection、AppShell、Dock、ProjectsPage、Theme。
- **注意**：UiScale.kt **不在分叉列表里**——两线的 UiScale.kt 字节级一致（都是 39 行两档版）。Doodle.kt 也不在（两线一致，都是原厂观感版）。【实证】

### 4.2 QCode vs 方屏 v1.5.7 壳层 hash 级对比【实证，本地 git hash-object vs p26-tree blob sha】

对 QCode 本地仓库（`erhai-inherit/zcode-P26`，HEAD e4f5e84，versionName 1.6.1，git main 53 提交）的 `android/app/src/main/java` 全部 .kt 与方屏 v1.5.7 比对：

| 指标 | 数 |
|---|---|
| QCode kt | 184 |
| 方屏 v1.5.7 kt | 178 |
| 共有路径 | 173 |
| **字节级一致** | **101（58%）** |
| 内容不同 | 72 |
| QCode 独有 | 10 |
| 方屏独有 | 4 |

- **QCode 独有 10 文件**（自研）：data/ZCodeAgentService、ZCodeCapabilityService、ZCodePluginService、ZCodeProjectService、ZCodeProviderService、ZCodeSettingsService（**C 档拆分的 6 个 service**）；engine/AdbController（**ADB 同机自调试**）；engine/EngineModules（**A 档模块注册表**）；ui/conversation/EngineSafeModeBanner（**安全模式横幅**）；ui/icons/OmarchyIcons（**QCode 28 图标**）；io/github/jackwener/dsh/engine/NodeRuntime（路径归一化差异，实际两线都有，见下）。
- **方屏独有 4 文件**（QCode 缺的 1.5.7 回灌）：data/StorageUsage、ui/conversation/ToolCollapse、ui/panel/OffscreenPageRenderer、ui/settings/DependencyCleanup。
- **NodeRuntime.kt 两线字节级一致**（blob `f5e26dd` 相同）——QCode 原样继承 DSH 谱系的 Node 启动器（JNI 函数名写死 `Java_io_github_jackwener_dsh_engine_NodeRuntime_nativeStart`，靠同包同名类复用预编译 libdshengine.so，不需要 NDK）。【实证】
- **UpdateStore.kt 两线字节级一致**（blob `f84a9cb` 相同）——QCode 原样继承方屏的「检查更新」（读 COS `apps/tuya-zcode/version.json`）。【实证】

### 4.3 72 个分叉文件的三类拆解【实证+内部文档交叉验证】

内部「代码级差异深度分析（第二版）」把 QCode vs 方屏 v1.5.7 的 88 个内容不同文件（含非 kt）分三类；本次 kt 级比对（72 个）与之吻合：

- **A 类 · QCode 原创功能（22 文件，kt 级约 10+）**：SSH（sshd 8022 跑 App 进程内）、root/su 提权、Termux 40 包全家桶（161 个 jniLibs）、ADB 同机自调试（AdbController 488 行）、OpenViking 记忆库（14 个 ov_* 工具）、qwen 本地模型预置、健壮性增强 10 项、回车键发送（fix10b）、项目改名（QCode 定名）。
- **B 类 · 上游 1.5.7 重构、QCode 基线 1.5.2 落后（30 文件，kt 级约 24）**：RPC 层（RpcClient/RpcTransport/ZCodeConnection/TopicFeed）、会话层（ConversationSession/SessionsIndex/ZCodeServices）、浏览器（BrowserCapture/BrowserCapturePlan/BrowserPane/BrowserScripts/BrowserSession）、UI（MainActivity/Timeline）、主题（Doodle/Theme/UiScale/DoodleImage）、技能/工具（browser-mcp.mjs 等）、测试（5 个新测试文件）。
- **C 类 · 混合改造（36 文件，kt 级约 38）**：权限/设置区（PermissionsSection 206 行 ADB UI、AppearanceSection 21 行皮肤、GeneralSection 10 行回车、ImportDialog、ModelProviderSection）、引擎配置（EngineEnv/EngineService/EngineController/EngineInstaller/EnginePaths/EnginePrefs/PythonHost/PythonService）、布局/主题、技能/工具、其他。

### 4.4 两个「归属反转」的发现（内部优势分析写反了）【实证】

本次 hash 级比对 + git 历史核实，纠正了内部「上游优势分析」的两处归属：

1. **优势 7「UiScale 连续缩放 + 三形态」其实是 QCode 的，不是上游的。**
   - 方屏 v1.5.7 的 `UiScale.kt` = **39 行、两档**（`uiScaleFor(shortSideDp) = if (shortSideDp >= 520) 1.1 else 1.0`，无 LayoutForm）。竖屏线同款（字节级一致）。
   - QCode 的 `UiScale.kt` = **128 行、连续缩放 + 三形态**（`uiScaleFor` 线性插值 + `coerceIn(0.9, 1.25)`；`layoutFormFor` 出 CompactPortrait/Square/Wide；矮窗口识别）。
   - git 历史：QCode 的 fork 快照（ec381ad，12-07）里 UiScale.kt 还是 39 行两档版（blob `24ad289`，与方屏仓库一致）；**QCode 在 92e9dad（root/Termux/adb/SSH 那个大 commit）里把它重写成 128 行连续版**（blob `6c94549`）。
   - 所以优势分析里「上游 1.5.7 连续缩放、Q-ZCode 两档」**写反了**——实际是 QCode 反超两线。【实证】

2. **优势 6「原厂皮肤 + 字体」QCode 已部分反超（皮肤系统 8 套），只缺字体。**
   - 方屏 v1.5.7 的 `Doodle.kt`（blob `4466043`）= QCode fork 快照（ec381ad）里的同一份——即「改回原厂观感」发生在 fork 之前，QCode 继承时就是原厂版。
   - QCode 当前 `Doodle.kt`（blob `4e41ca7`）被 **1.6.1 皮肤系统（c24f529）改过**：`enum Skin { Zai, Omarchy, Tokyo, Gruvbox, QWatermark, Terminal, OmLight, Eink }`（注释说 7 套、枚举 8 值），Zai = 官方 ZCode 主题，其余 7 套是 QCode 自研。`LocalSkin` composition local，DoodleImage/BannerQ 按皮肤判定。
   - **字体**：方屏/竖屏都带 `res/font/zcode_doodle.ttf`（站酷庆科黄油体 5.7MB）；QCode 的 fork 快照里有（blob `cc4a27f`）但**当前 res/ 已无 font 目录**（`DoodleDisplay = FontFamily.Default`）——QCode 主动删了字体（APK 瘦身 / 皮肤系统改用系统默认）。
   - 所以优势 6 的「原厂皮肤」QCode 用 8 套皮肤系统覆盖且反超，真正缺的只是那 5.7MB 字体（且是 QCode 主动删的）。【实证】

### 4.5 QCode 能从竖屏线借鉴/同步什么（按价值排序）【实证+推测】

**第一梯队 · 架构/健壮性（与引擎重建强相关）：**
1. **真 git 2.56.1 退役 isogit 补丁**（1.6.2）——QCode 的 S2/0002 补丁可能已是死代码（t1 洞察：QCode 已有 Termux git 228 链接，`resolveGitExecutable()` 走 PATH 找得到真 git，S2 的 `executable===undefined` 退路不触发）。竖屏线给了完整做法：build-git.py 自编 + git-core/ 脚本 + git-tools.mjs 迁移 + ELF 启动器 + 令牌迁移 + hooksPath 空目录。**QCode 若走 t1 的方案 (b)「退役 S2」，竖屏线 1.6.2 就是现成模板。**
2. **进程空闲回收 0003**（1.6.1）——t1 实测在 v4.2.0 上 `git apply --check` 干净（exit=0）。QCode 跟进只需采用 0003 补丁（三个常数环境变量可调）。
3. **原生护栏**（1.5.8，tools/native/guard.c + NativeGuardPreload.kt + guard-rules.cjs + allowlist.mjs）——QCode 现有 file-guard/hardline 是 Node 层护栏；竖屏线加了**原生层**（整棵进程树、每行命令先过）。QCode 的 Termux 全家桶 + sshd 子进程场景下，原生护栏能补「Bash 子进程里范围外文件」那道 QCode 自己承认做不到的硬隔离。
4. **Termux 动态 bash 5.3.20**（1.5.8）——QCode 已带 Termux 全家桶（226 jniLibs），但 bash 仍是补丁版 Alpine 静态 5.2.15（libbash.so）。换 Termux 动态 bash 可去掉 patch-bash.py 的二进制补丁依赖（铁律 2 的 4 字节补丁）。【推测：需真机验证动态 bash 在 QCode 的 files/bin 链接体系下能跑】

**第二梯队 · 功能（安卓侧新能力）：**
5. **终端**（terminal-gateway.mjs 20KB + node-pty/pty.node 预编译 + TerminalPane.kt + TerminalSection.kt）——QCode 无终端面板（方屏线 1.5.2 时代「终端不做」）。
6. **工具链**：Go（go-tools/go-wasi，go-run/go-test 编 wasm）、JDK/Kotlin/Gradle（java-tools + project-deps.mjs 61KB，项目级依赖外源下载+转换+校验+测速）、GCC 16.2（gcc-tools，C/C++ 混编）、7zz、py-data（matplotlib）、numpy/pandas。QCode 的 Termux 全家桶有 git/curl/wget/tmux/fd/coreutils/ssh，但**没有 Go/JDK/GCC 工具链**（QCode 的「编安卓 App」还是 1.4 时代的 ECJ 纯 Java+XML 方案）。
7. **文档查看器 + Office→PDF**（DocumentViewer/ViewerPane/FileActions + viewer assets 211 文件 + DocumentPdfExport/Plan + document_screenshot + docx_lint/xlsx_lint/pptx_lint）——QCode 只有 read_document（读），没有「看」（查看面板）和「写+自检」（生成 Word/Excel/PPT）。
8. **browser_screenshot + 离屏渲染**（方屏 v1.5.7 已有，QCode 缺）——模型自截图，做前端开发时能看到自己做的网页。
9. **产物按会话存**（`<工作区>/.zcode/artifacts/<会话ID>/`）——QCode 的产物还写公共下载目录。
10. **浏览器标签页**（两槽、谁的归谁）——QCode 单页。

**第三梯队 · 体验/工程：**
11. **平板适配**（WindowShape LeftDock/TopBars）——QCode 的 UiScale 已有 Wide 形态（限宽居中），竖屏线的 WindowShape 是另一套（TopBars 竖屏两栏）。两者可互补。
12. **自动提示更新**（UpdatePromptDialog，打开 App 查一次、同一新版本只提示一次）——QCode 有「检查更新」（手动）但无自动提示。
13. **4 个新技能**（c-go-projects、java-projects、nas、dynamic-workflows）——QCode 11 技能 vs 竖屏 10 技能，交集 6（documents/git/npm-packages/python-run/zcode-browser/使用引导），QCode 多 adb/openviking/sshd/android-build/android-cli，竖屏多 c-go-projects/java-projects/nas/dynamic-workflows。
14. **会话折叠把思考并进去**（TurnGroups/ToolDisplay）——QCode 的 Timeline 是 1.5.2 版。
15. **NAS 辅助**（nas/ + NasClient/NasPrefs/NasSection，docker-compose 工具站）——QCode 无。

---

## ⑤ 壳层同步策略（代价 / 流程 / 值得同步的项）

### 5.1 QCode 的对照面现状【实证】

- **C 档拆分已把升级对照面封顶**（内部「升级能力评估」）：`diff -rq android-master/app/src android/app/src` 全量对比——上游 53 个 kt 文件（android-master 快照 = 方屏 settings+shell 切片）里 **45 个零改动**（字节级一致），全部差异 = **6 个小补丁（~255 行）+ 一批全新文件**。6 个补丁：PermissionsSection 206（ADB UI）、AppearanceSection 21（皮肤接线）、GeneralSection 10（回车发送）、ImportDialog 4（settingsSync 走 capability）、ModelProviderSection 2（refreshAccountProfile 直连）、python/zcode_runner/__init__ 6（Chaquopy 启动微调）。
- **本次 hash 级比对进一步确认**：QCode vs 方屏 v1.5.7 全壳层 173 个共有文件里 **101 个字节级一致（58%）**——比「45/53」的切片口径更完整地证明这是**轻触式 fork**：所有改动都是「新增文件 + 少数文件的小补丁」，没有大范围侵入式改写。
- **android-master 快照的性质**：53 个 kt（48 ui/settings + 5 ui/shell）+ settings.gradle.kts（aliyun maven 镜像「与 DSH-Android 相同的做法」）+ gradle wrapper + libs.versions.toml + app/wheels/PyYAML + res/font 无 + assets/termux-links.json + python/zcode_runner/__init__.py。**非 git 管理，只是对照基线**（升级评估的「残余风险」里点名：真正升级时要确认新版安卓端源码的获取渠道）。

### 5.2 同步流程（如果涂鸦两线出了新版本，QCode 怎么跟）【实证+推测】

**来源选择**：
- **方屏线 v1.5.7**（QCode 直接祖先）→ 同步「30 文件架构重构」（B 类，12 项优势里 QCode 缺的 1–5、8、12）。
- **竖屏线 1.6.2**（活跃前沿）→ 同步「安卓侧新能力」（4.5 的 15 项）。
- 两线 73% 同源，**优先从竖屏线取**（它比方屏多 1.5.8–1.6.2 的全部演进，且方屏 v1.5.7 的 1.5.3–1.5.7 回灌内容竖屏线本来就有）。

**标准动作（跟一个新主线版本）**：
1. **零成本部分（101/173 文件）**：直接用新版覆盖，不做任何事。
2. **B 类重构重放（约 24 个 kt + 6 个测试）**：拿竖屏线/方屏的新版 TopicFeed（398 行水位版）、RpcClient（callbackFlow）、RpcTransport（SharedFlow）、ConversationSession（publishing/republish 闸门）、SessionsIndex、ZCodeServices、Timeline、BrowserCapture 五件套、OffscreenPageRenderer、ToolCollapse、StorageUsage、DependencyCleanup、EngineEnv（heapMbFor）、EngineService、ProjectManagementSection 覆盖；**注意 ZCodeServices 在 QCode 已被 C 档拆成 6 个 service**——覆盖时要对照拆分层（上游 RPC 协议频道/字段变化只需改对应 service，376 单测兜底）。
3. **A/C 类补丁重放（6 个小补丁 + QCode 自研层）**：PermissionsSection（ADB UI 206 行，最大冲突候选——上游若也活跃改该页）、AppearanceSection（皮肤 themeId）、GeneralSection（回车发送）、ImportDialog、ModelProviderSection、python __init__。QCode 自研的 10 个文件（6 service + AdbController + EngineModules + EngineSafeModeBanner + OmarchyIcons + NodeRuntime）不动。
4. **竖屏独有能力 cherry-pick（23 文件 + engine 新模块）**：按 5.3 的优先级挑（真 git、0003、原生护栏、Termux bash、终端、工具链、文档查看器…）。
5. **引擎侧**：patches 0001（QCode S1，t1 实测 v4.2.0 干净）+ 0003（竖屏线，t1 实测干净）；0002/S2 按 t1 阶段 0 决策（真机验证 Termux git 跑通 → 退役，照竖屏线 git-tools.mjs）。engine-version.txt 核对。
6. **验证**：376 单测 + 竖屏线新增的 5 个测试文件（TopicFeedTest/WorkspaceDependenciesTest/RpcClientTest/ToolCollapseTest/EngineEnvTest）+ file-guard/hardline/ssh-bridge/builtin-skills 四组 + 真机冒烟。

**代价估计**【推测】：
- 补丁重放（6 文件 ~255 行）：0.5–1 天/次（升级评估原话）。
- B 类 30 文件重构同步：1–2 天（TopicFeed/RpcClient/ConversationSession 是核心，浏览器五件套 + UI 是机械覆盖）。
- 竖屏独有能力 cherry-pick：按挑多少而定，全量 15 项约 3–5 天（终端/工具链/文档查看器各占一块）。
- **合计**：「方屏 v1.5.7 重构同步」约 2–3 天；「再加竖屏 1.6.2 全量能力」约 5–8 天。与引擎重建（t1 的 2–4 天）**可并行或搭车**——壳层同步不依赖引擎重建完成，但一起发版（QCode 1.7.0）更顺。

### 5.3 12 项优势里哪些还没进 QCode（同步清单）【实证+内部文档】

| # | 优势 | 方屏 v1.5.7 | QCode 现状 | 进 QCode？ |
|---|---|---|---|---|
| 1 | RPC 层断档恢复带水位 | TopicFeed 398 行 + 水位 resync | **169 行 + 全量快照** | ❌ 缺（P0） |
| 2 | 会话层 publishing/republish 闸门 | 已修（1.5.6/1.5.7） | **旧写法（有 bug 风险）** | ❌ 缺（P0） |
| 3 | browser_screenshot 模型自截图 | 八工具 + 离屏渲染 | **七工具 + 请用户按按钮** | ❌ 缺（P1） |
| 4 | 工具调用折叠 | ToolCollapse.kt | **无** | ❌ 缺（P1） |
| 5 | 依赖管理 | StorageUsage + DependencyCleanup | **无** | ❌ 缺（P1） |
| 6 | 原厂皮肤 + 字体 | Zai 主题 + Lucide + 5.7MB 字体 | **8 套皮肤系统（反超）+ 无字体（主动删）** | ⚠️ 皮肤已反超，只缺字体 |
| 7 | UiScale 连续缩放 + 三形态 | **39 行两档**（写反了） | **128 行连续 + 三形态（反超）** | ✅ QCode 已有 |
| 8 | 测试覆盖 | 51 个 Kotlin 测试 | **46 个**（缺 5 个新测试文件） | ❌ 缺（P3） |
| 9 | 工具脚本健壮性 | device.sh 序列号环境变量 | **device.sh 序列号写死** | ❌ 缺（P3） |
| 10 | 仓库脱敏 | 已脱敏 | **未脱敏** | ❌ 缺（P3） |
| 11 | 六个命令行工具 | 6 个精选（RUNPATH $ORIGIN） | **161 个全家桶（+63MB，反超）** | ✅ QCode 反超 |
| 12 | 引擎堆上限 | 按设备内存 15% 动态算 | **写死 1536 MB** | ❌ 缺（P2） |

**结论**：12 项里 QCode 真正缺 **9 项**——功能/架构缺口 7 项（1 RPC 水位、2 会话闸门、3 browser_screenshot、4 工具折叠、5 依赖管理、8 测试、12 堆上限）+ 工程缺口 2 项（9 device.sh 脱敏、10 仓库脱敏）；**3 项已反超或部分反超**（6 皮肤系统 8 套反超只缺字体、7 UiScale 连续+三形态反超、11 工具链 161 个反超）。同步优先级沿用内部文档：**P0 架构级（RPC 水位 + 会话闸门）→ P1 功能级（browser_screenshot + ToolCollapse + 依赖管理）→ P2 体验级（字体、堆上限动态算）→ P3 工程级（测试、脱敏）**。【实证+内部文档】

**竖屏线额外可同步（方屏 v1.5.7 也没有的）**：真 git（退役 S2）、0003 空闲回收、原生护栏、Termux 动态 bash、终端、Go/JDK/GCC 工具链、文档查看器 + Office→PDF、产物按会话、浏览器标签页、平板适配、自动提示更新、4 新技能、会话折叠并思考、NAS。

---

## ⑥ 涂鸦主线 vs 官方引擎主线的升级节奏与 watch 坐标

### 6.1 三条主线的节奏对比【实证】

| 主线 | 仓库/坐标 | 当前基线 | 节奏 | 最后动作 |
|---|---|---|---|---|
| **官方引擎** | zai-org/ZCode main | v4.2.0（`82a618d`，12-07，无 tag） | sync 约 1–3 周一发（13 commit/78 天） | 12-07T11:13 push |
| **涂鸦方屏壳层** | TANGZHUO12/zcode-P26 | v1.5.7（`30fae09`）+ 引擎 v4.0.0 | 12-04 建仓→12-07 发 v1.5.7 后**静默** | 12-07T15:06 push |
| **涂鸦竖屏壳层** | TANGZHUO12/zcode-android | 1.6.2（`5648554`+`932ce9d`）+ 引擎 v4.0.0 | **三天七版、几乎日更** | **12-10T02:00 push（当天）** |
| **QCode** | 本地 erhai-inherit/zcode-P26 | 1.6.1（`e4f5e84`，53 提交）+ 引擎 v4.0.0 | 12-07 fork→12-09 定版 1.6.1 | 12-09（APK qcode-2026120918） |

### 6.2 哪个收益大、该什么节奏【实证+推测】

- **引擎基线两线都钉死 v4.0.0**（涂鸦两线 + QCode + Yhoanes 全停在 v4.0.0，与官方差 2 个版本/152K 行）——**整个安卓生态都落后**，不是 QCode 一家。竖屏线壳层活跃（当天发版）但引擎基线没动过。【实证，t1 ⑤.2】
- **t1 的节奏判断**：「官方 sync 约 1–3 周一发；安卓侧（涂鸦两线）引擎基线滞后官方约 2 个版本且短期不动——**QCode 追官方主线比追涂鸦壳层主线收益大**（壳层可等竖屏线 1.6.3/1.7 再跟）。」【实证，t1 ⑥.3】
- **本线程的补充判断**：
  1. **追官方引擎主线（v4.2.0）是第一优先**——收益里有「只能重建拿到」的硬货（Gemini 协议模板、孤立代理项 wire 修复、memory 编辑确认、filter-driver 加固、PDF 分页引用），且 S2 的坑随上游 git-snapshot 演进而加深。t1 已论证 2–4 天封顶。
  2. **追涂鸦壳层主线是第二优先，且可以搭车**——壳层同步便宜（轻触式 fork，101/173 一致），竖屏线 1.5.8–1.6.2 的演进（真 git、0003、原生护栏、工具链、文档查看器）是 QCode 自己长不出来的（涂鸦原作者在真机上反复打磨）。**但壳层同步不依赖引擎重建完成**——两者可并行，一起发 QCode 1.7.0 更顺。
  3. **壳层主线的「活跃前沿」是竖屏线，不是方屏线**——方屏线 v1.5.7 后静默，且 773937a 原话「两边以后大概会再合并」。所以 **watch 竖屏线的 releases 比 watch 方屏线更有信息量**；方屏线下次动作（回灌竖屏 1.5.8–1.6.x 或合并）是「两线归一」的信号，届时 QCode 的同步目标就从「方屏 v1.5.7」变成「合并后的新基线」。【推测】
  4. **节奏建议**：引擎重建（v4.2.0）先行 2–4 天 → 壳层同步（方屏 v1.5.7 重构 + 竖屏 1.6.2 能力 cherry-pick）跟进 2–5 天 → 期间 watch 竖屏线是否出 1.6.3/1.7（若出，壳层同步直接对齐最新）。**总窗口约 1–2 周**，赶在 12 月中下旬官方下一次 sync（v4.3?）之前把引擎追平、壳层对齐竖屏 1.6.x。

### 6.3 涂鸦壳层主线的 watch 坐标【实证】

| 坐标 | 用途 | 验证 |
|---|---|---|
| `https://github.com/TANGZHUO12/zcode-android/releases.atom` | **竖屏线发版**（活跃前沿，主 watch） | ✅ 本次拉通（最新 1.6.2，12-10T00:43） |
| `https://github.com/TANGZHUO12/zcode-P26/releases.atom` | 方屏线发版（稳定基线，次 watch） | ✅ 本次拉通（最新 v1.5.7，12-07T15:40） |
| `api.github.com/repos/TANGZHUO12/zcode-android/commits?sha=main` | 竖屏线 pushed_at 变化（比 release 更早的信号） | ✅ 12-10T02:00 |
| `api.github.com/repos/TANGZHUO12/zcode-P26/commits?sha=main` | 方屏线 pushed_at（「两线合并」信号） | ✅ 12-07T15:06 |
| `api.github.com/repos/TANGZHUO12/zcode-android/tags` | 新 tag（1.6.3?） | ✅ 16 tag |
| **腾讯云 COS 更新清单**（App 自己的更新通道） | `apps/tuya-zcode/version.json`（方屏）+ `apps/tuya-zcode-android/version.json`（竖屏），桶 `tuyaos-update-1443675672.cos.ap-guangzhou.myqcloud.com` | ✅ UpdateStore.kt 读到 |
| `api.github.com/repos/zai-org/ZCode/commits?sha=main` | 官方引擎 sync（线程 1 的 watch） | ✅ t1 |

**注意**：涂鸦两线**没有 GitHub Release notes 长文**（release body 简短，详细更新记录在 README「更新记录」节）；**docs/ 开发文档不随仓库分发**（脱敏 commit 移出）——所以 watch 时 README 的更新记录节 + releases.atom 是两个信息源。COS 清单是 App 内「检查更新」实际读的文件，**versionCode 变化即发版**（比 GitHub release 更早）。【实证+推测】

---

## ⑦ 对「下一步工作计划」的建议

### 7.1 壳层主线该不该追？——**该追，但作为引擎主线的「第二优先 + 可搭车」**

理由：
1. **同步代价已封顶**：轻触式 fork（101/173 字节级一致），C 档拆分把对照面收敛到「6 service + 6 小补丁 + 引擎 patches」，376 单测兜底。跟一个新主线版本 = 覆盖 + 补丁重放 + cherry-pick，**2–5 天**，不是无底洞。
2. **竖屏线 1.5.8–1.6.2 的演进是 QCode 自己长不出来的**：真 git 2.56.1（退役 S2 的现成模板）、0003 空闲回收（t1 实测干净）、原生护栏（补 Bash 子进程硬隔离）、Termux 动态 bash（去 patch-bash.py 补丁依赖）、Go/JDK/GCC 工具链、文档查看器 + Office→PDF、终端、NAS——都是涂鸦原作者在真机上反复打磨的产物。
3. **方屏 v1.5.7 的 30 文件重构 QCode 还缺 8 项优势**（RPC 水位、会话闸门、browser_screenshot、工具折叠、依赖管理、堆上限、测试、脱敏）——其中 RPC 水位 + 会话闸门是 P0 架构级（锁屏跑完解锁后对话能翻到底的关键）。
4. **壳层同步不依赖引擎重建**——可并行，一起发 QCode 1.7.0。
5. **两线归一信号在积累**：773937a 原话「两边以后大概会再合并」；方屏线静默 3 天、竖屏线日更——**watch 竖屏线即可**，方屏线下次动作就是合并信号。

### 7.2 何时追？——**引擎重建（v4.2.0）先行，壳层同步搭车，总窗口 1–2 周**

- **阶段 A（引擎重建，t1 的 2–4 天）**：`git -C upstream/ZCode checkout 82a618d4`（钉 commit sha 不钉 tag）→ 重放 S1（干净）+ S2（按真机验证决策：Termux git 跑通→退役照竖屏线 git-tools.mjs；跑不通→补 hunk）+ 0003（若采用，干净）→ build-engine.mjs → engine-version.txt 核对 v4.2.0。
- **阶段 B（壳层同步，2–5 天，可与 A 并行）**：
  - B1 · 方屏 v1.5.7 重构同步（P0/P1）：TopicFeed 水位版、RpcClient callbackFlow、ConversationSession 闸门、browser_screenshot + OffscreenPageRenderer、ToolCollapse、StorageUsage + DependencyCleanup、EngineEnv heapMbFor、5 个新测试文件。对照 C 档 6 service 拆分层。
  - B2 · 竖屏 1.6.2 能力 cherry-pick（按 5.3 优先级）：真 git（若阶段 A 选退役 S2）、0003、原生护栏、Termux 动态 bash、文档查看器 + Office→PDF、工具链（Go/JDK/GCC/7zz）、终端、产物按会话、浏览器标签页、平板适配、自动提示更新、4 新技能。
  - B3 · 6 小补丁重放：PermissionsSection（ADB UI）、AppearanceSection（皮肤）、GeneralSection（回车）、ImportDialog、ModelProviderSection、python __init__。
- **阶段 C（验证，0.5–1 天）**：376 单测 + 5 新测试 + 四组工具测试 + 真机冒烟（git 快照四项、技能清单排序、空闲回收、附件预览、memory 确认、终端、文档查看器）。
- **节奏锚点**：赶在 12 月中下旬官方下一次 sync（v4.3?）之前把引擎追平；壳层对齐竖屏 1.6.x（若期间出 1.6.3/1.7 直接对齐最新）。

### 7.3 怎么追？——**单列工作项「壳层主线同步」，但 sequenced 在引擎重建之后/并行**

- **要不要单列**：**要**。理由：① 壳层主线和引擎主线是两条独立的 watch 坐标（涂鸦两仓 vs zai-org/ZCode）；② 壳层同步的对照面（6 service + 6 补丁 + 23 竖屏独有文件）和引擎重建的对照面（patches + 6 service opt-in）虽然都落在 service 层，但**决策点不同**（引擎重建决策「S2 去留 + 0003 采用」，壳层同步决策「15 项竖屏能力挑哪些」）；③ 单列后可以在工作计划里给壳层主线独立的优先级（P0 架构级 8 项优势 + P1/P2 竖屏能力）。
- **建议的工作项拆分**：
  - **W5-a · 壳层基线对齐方屏 v1.5.7**（P0/P1，2–3 天）：30 文件重构同步 + 8 项优势补齐。
  - **W5-b · 竖屏 1.6.2 能力 cherry-pick**（P1/P2，3–5 天）：真 git、0003、原生护栏、Termux bash、工具链、文档查看器、终端等（按 5.3 优先级挑）。
  - **W5-c · 壳层 watch 机制**（长期项）：钉坐标（README/合规清单写明「壳层基线 TANGZHUO12/zcode-android@1.6.2 + zcode-P26@v1.5.7」）+ releases.atom watch + COS 清单 watch + 「两线合并」信号监测。
  - **W5-d · 补丁审计三件套**（随 W5-a/b）：给 QCode 的 S1/S2/0003 补标记/理由/撤销条件（照 DSH fellow99 版零补丁哲学 + QCode 已有的 SHIMS.md）。
- **升级检查点**（壳层侧，模块化深挖文档六条 + 本次新增）：6 小补丁还打得上的吗 / ZCodeServices 拆分层频道签名变了吗 / 23 竖屏独有文件的依赖（node-pty、tools/native、nas/）带得动吗 / UiScale 连续版与竖屏 WindowShape 冲突吗 / 皮肤系统 8 套与上游 Doodle 原厂观感怎么合 / **（新）真 git 退役 S2 后 EngineEnv 的 ZCODE_GIT_BUNDLE 注释还成立吗** / **（新）Termux 动态 bash 换补丁版 Alpine bash 后铁律 2 的 patch-bash.py 能删吗**。

### 7.4 一句话建议

> **追。壳层主线是「轻触式 fork + 日更前沿」：QCode 与方屏 v1.5.7 有 58% 字节级一致、与竖屏线两线有 73% 同源，C 档拆分已把对照面封顶到 6 service + 6 小补丁。先花 2–4 天跟引擎重建到 v4.2.0（t1 方案，S2 去留靠真机验证 Termux git），壳层同步搭车跟进 2–5 天——P0 补方屏 v1.5.7 的 8 项优势（RPC 水位 + 会话闸门 + browser_screenshot + 工具折叠 + 依赖管理 + 堆上限 + 测试 + 脱敏），P1 从竖屏 1.6.2 cherry-pick 真 git/0003/原生护栏/工具链/文档查看器。watch 坐标钉竖屏线 releases.atom（活跃前沿）+ 方屏线 pushed_at（两线合并信号）+ COS 更新清单（versionCode 即发版）。单列工作项 W5-a/b/c/d，总窗口 1–2 周，赶在 12 月中下旬官方下一次 sync 前把引擎追平、壳层对齐竖屏 1.6.x。**

---

## ⑧ 来源清单

### GitHub API（api.github.com，2026-12-10 查询）

1. `https://api.github.com/repos/TANGZHUO12/zcode-P26` —— 仓库元数据（MIT、★1、forks 0、created 12-04T16:22、pushed 12-07T15:06、size 84328、非 fork）
2. `https://api.github.com/repos/TANGZHUO12/zcode-P26/commits?per_page=30` —— HEAD 30fae09 = v1.5.7 脱敏；773937a 回灌同步；1.5.2→1.5.7 全链
3. `https://api.github.com/repos/TANGZHUO12/zcode-P26/tags?per_page=100` —— 10 tag（v1.3→v1.5.7）
4. `https://api.github.com/repos/TANGZHUO12/zcode-P26/releases?per_page=30` —— 3 release（v1.5.1/v1.5.2/v1.5.7，各带 zcode.apk）
5. `https://api.github.com/repos/TANGZHUO12/zcode-P26/readme`（Accept: raw） —— 更新记录 1.4→1.5.7 + 许可表
6. `https://api.github.com/repos/TANGZHUO12/zcode-P26/commits/773937a` —— 回灌同步 65 文件 +2942/−223，commit message 点破「竖屏版是方屏线 1.5.2 的完整副本…两边以后大概会再合并」
7. `https://api.github.com/repos/TANGZHUO12/zcode-P26/git/trees/30fae09?recursive=1` —— 911 文件树（壳层 178 kt、jniLibs 71、skills 8、patches 0001+0002、无 docs/）
8. `https://api.github.com/repos/TANGZHUO12/zcode-P26/git/blobs/24ad289d…` —— UiScale.kt（39 行两档版）
9. `https://api.github.com/repos/TANGZHUO12/zcode-android` —— 仓库元数据（MIT、★2、forks 0、created 12-07T12:08、pushed 12-10T02:00、size 192532、非 fork）
10. `https://api.github.com/repos/TANGZHUO12/zcode-android/commits?per_page=50` —— HEAD 932ce9d（1.6.2 docs）；1.5.5→1.6.2 全链
11. `https://api.github.com/repos/TANGZHUO12/zcode-android/tags?per_page=100` —— 16 tag（v1.3→1.6.2）
12. `https://api.github.com/repos/TANGZHUO12/zcode-android/releases?per_page=30` —— 7 release（1.5.5→1.6.2，三天发完）
13. `https://api.github.com/repos/TANGZHUO12/zcode-android/readme`（Accept: raw） —— 更新记录 1.5.3→1.6.2 + 许可表（Termux bash/ncurses/TinyCC/7zz/原生护栏）
14. `https://api.github.com/repos/TANGZHUO12/zcode-android/commits/5648554` —— 1.6.2 真 git 105 文件 +6529/−23105（退役 isogit + 真 git 2.56.1 + document_pdf）
15. `https://api.github.com/repos/TANGZHUO12/zcode-android/git/trees/932ce9d?recursive=1` —— 2787 文件树（壳层 200 kt、jniLibs 106、skills 10、patches 0001+0003、git-core 30、tools/native 14、nas/、viewer assets 211）
16. `https://api.github.com/repos/TANGZHUO12/zcode-android/git/blobs/…`（UpdateStore.kt、WindowShape.kt、patches/README.md、git-core/README.md、build.gradle.kts） —— COS 竖屏目录、平板适配、0003 环境变量、真 git 摆法、versionName 1.6.2
17. `https://api.github.com/repos/jackwener/DSH-Android` + `/tags` —— ★1185、forks 140、Apache-2.0、created 10-27、pushed 12-01、最新 tag v0.3.11
18. `https://github.com/TANGZHUO12/zcode-P26/releases.atom` + `https://github.com/TANGZHUO12/zcode-android/releases.atom` —— watch 坐标验证

### 本地 git / 源码实测

19. QCode 本地仓库 `/home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26`：`git log --oneline`（53 提交，ec381ad fork 快照→e4f5e84）；`git hash-object` 全壳层 184 kt 与方屏 v1.5.7 树 blob sha 比对（**101 一致 / 72 不同 / 10 QCode 独有 / 4 方屏独有**）；两线仓库树互比（**130 一致 / 47 不同 / 23 竖屏独有 / 1 方屏独有**）
20. `git show ec381ad:…/UiScale.kt`（39 行两档，blob 24ad289）vs `git show 92e9dad:…/UiScale.kt`（128 行连续+三形态，blob 6c94549）——**UiScale 归属反转实证**
21. `git show ec381ad:…/Doodle.kt`（blob 4466043）== 方屏 v1.5.7 Doodle.kt（blob 4466043）；QCode 当前 Doodle.kt（blob 4e41ca7，1.6.1 皮肤系统改过）——**皮肤归属实证**
22. QCode `engine/browser-mcp.mjs`（7 工具，无 browser_screenshot）；`EngineEnv.kt`（HEAP_MB=1536 写死）；`TopicFeed.kt`（169 行）；`res/font` 无（字体已删）；`Theme.kt`（enum Skin 8 值）；`engine/patches/`（0001+0002+README+**SHIMS.md**）；`engine/`（modules/、modules-boot.mjs、openviking/、qwen-provider.mjs、ssh/、ssh-bridge.mjs）；`android/prebuilts/jniLibs/arm64-v8a/`（226 .so，含 libdshengine/libdshnode/libnode/librg/libbash）；`build.gradle.kts`（versionName 1.6.1）
23. QCode `engine/npm/DSH-Android-NOTICE.txt` —— npm 闸门改编自 DSH-Android js/packages/plugin-extensions/（Apache-2.0，DSHA_NATIVE→ZCODE_NATIVE）
24. QCode `data/UpdateStore.kt`（blob f84a9cb == 方屏 v1.5.7）—— COS `apps/tuya-zcode/version.json`
25. `android-master/`（53 kt 切片：48 ui/settings + 5 ui/shell + settings.gradle.kts aliyun 镜像 + termux-links.json + zcode_runner）

### 内部文档（交叉验证）

26. `/home/zealotq/.zcode/workspace/3c330e53-91a5-4b2b-991b-6a45e363aee2/research/t1-zcode-upstream.md` —— 线程 1（官方引擎主线）：⑤.2 涂鸦两线生态、②.9 版本全景表、⑥.3 节奏判断、S2 退役方案 (b)
27. `/home/zealotq/WorkBuddy/2026-12-08-23-44-52/q-zcode-上游优势分析.md` —— 涂鸦 12 项优势（本线程纠正了优势 6/7 的归属）
28. `/home/zealotq/WorkBuddy/2026-12-08-23-44-52/q-zcode-核心差异总结.md` —— 六大核心差异（SSH/root/Termux/本地模型/OV/防护）+「上游有、Q-ZCode 继承的（未动）」清单
29. `/home/zealotq/WorkBuddy/2026-12-08-23-44-52/q-zcode-代码级差异深度分析.md` —— 88 文件三分类（A 原创 22 / B 上游重构 30 / C 混合 36）
30. `/home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-项目总结与升级能力评估-20261209.md` —— C 档拆分成果 + 升级对照面（45/53 零改动 + 6 补丁）+ 残余风险
31. `/home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26/docs/01-决策与对齐.md` —— Q1–Q28 涂鸦方屏线开发史（P26/Q25 合并、权限按 DSH、版本号 1.0→1.4.1）
32. `/home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26/docs/02-架构设计.md` —— 三条铁律（faccessat2/SIGSYS、patch-bash.py、BusyBox）+ DSH-Android 谱系（hardline、NodeRuntime、权限分区、libc++_shared 隐性依赖）
33. `/home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26/docs/04-进度日志.md` —— DSH-Android 架构（Cordis 内核、双进程、profile+插件、崩溃归因/安全模式）+ 涂鸦DSH-P26 权限页参考

### 官网 / 更新通道

34. `https://tuyaos-update-1443675672.cos.ap-guangzhou.myqcloud.com/apps/tuya-zcode/version.json`（方屏）+ `…/apps/tuya-zcode-android/version.json`（竖屏）—— App 内「检查更新」实际读的 COS 清单（watch 坐标）

---

## 附 · DSH-Android 谱系（壳层主线的「更上游」）

> 任务问题 6：涂鸦版 DSH-P26 跟 jackwener/DSH-Android 的关系——壳层主线的「更上游」是不是 DSH-Android？

**结论：是，但只限「原生库 + 闸门 + 护栏 + 权限页 + 崩溃归因哲学」五处，Kotlin/Compose 壳层本身是涂鸦自己的。**【实证】

谱系链：
```
jackwener/DSH-Android（DeepSeek Harness 安卓化，★1185，Apache-2.0，v0.3.11，Cordis 内核「Everything is a plugin」）
  │  提供：预编译原生库（libdshengine.so/libdshnode.so/libnode.so 24.22.1/librg.so）
  │        + npm 闸门（pnpmfile.cjs/native-rules.json/scan.mjs）
  │        + hardline.cjs（js/packages/plugin-guard/hardline.js）
  │        + 权限页设计（feature/settings/PermissionsSection/PermissionCatalog/RomKeepAlive/KeepAliveLauncher）
  │        + 崩溃归因/安全模式哲学（boot-journal + last-crash，fellow99 版「零补丁追主线」）
  ▼
涂鸦版 DSH-P26（~/Desktop/涂鸦DSH-P26/DSH-Android/，包名 io.github.jackwener.dsh，装在 P26 真机上作参考）
  │  涂鸦开发者把 DSH 装到 P26/Q25 上，读它的权限页 + 复用它的预编译原生库
  ▼
涂鸦 zcode-P26 方屏线（换内核：DSH 引擎 → ZCode 引擎 v4.0.0；壳层重写：原生 Kotlin/Compose 照 ZCode 桌面版）
  │  复用 DSH 的方式：NodeRuntime.kt（io.github.jackwener.dsh.engine.NodeRuntime）JNI 函数名写死
  │  Java_io_github_jackwener_dsh_engine_NodeRuntime_nativeStart——放一个同包同名的类即可复用预编译
  │  libdshengine.so，不需要 NDK。npm 闸门 DSHA_NATIVE→ZCODE_NATIVE。hardline 改编。
  │  引擎/数据层/设置页/权限页/护栏 源自 DSH；Kotlin 壳层（ui/）是涂鸦自己写的（照 ZCode 桌面版）
  ▼
涂鸦 zcode-android 竖屏线（1.5.3 起从方屏 1.5.2 完整副本独立成 App；包名 com.tangzhuo.zcode.android）
  │  竖屏两栏 + 原生护栏（tools/native/，NDK 自编，MIT）+ Termux 动态 bash + 工具链 + 真 git
  ▼
QCode（erhai-inherit/zcode-P26，12-07 从方屏 1.5.2 fork；+ SSH/root/Termux 全家桶/ADB/OV/qwen/模块化 C1-C6/皮肤系统 8 套/QCode 定名）
     NodeRuntime.kt 字节级继承涂鸦（blob f5e26dd）；DSH-Android-NOTICE.txt 原样保留
```

**关键证据**：
- QCode `engine/npm/DSH-Android-NOTICE.txt`：「pnpmfile.cjs（原生包闸门）、native-rules.json（规则表）、scan.mjs（安装后的二进制扫描）改编自 DSH-Android … js/packages/plugin-extensions/ … Copyright the DSH-Android authors. Licensed under Apache 2.0 … 改动：去掉了 DSH 专有的部分；拒绝时抛出的记号从 DSHA_NATIVE 改成 ZCODE_NATIVE；规则表里把 sharp 列为原生包。」【实证】
- QCode `docs/02` 行 996：「hardline 改编自 DSH-Android 的 hardline（js/packages/plugin-guard/hardline.js，MIT）。」【实证】
- QCode `docs/04` 行 23：「native/engine-jni/dshengine.cc：JNI 函数名写死为 Java_io_github_jackwener_dsh_engine_NodeRuntime_nativeStart。新工程里放一个同包名同名的 NodeRuntime 类即可复用预编译的 libdshengine.so，不需要 NDK。」【实证】
- QCode `docs/04` 行 1651：「DSH-Android（jackwener/DeepseekHarness-Android）：双进程 + 两条通道（SDK JSON-RPC + socketpair 能力桥），dsh 不 fork，安卓适配全放 profile + 插件（@dsh-android/plugin-device/guard/mode/account）+ 少量补丁。插件化底座是 Cordis 内核『Everything is a plugin』。崩溃归因 + 安全模式（boot-journal + last-crash，连续两次没 ready 进安全模式）。」【实证】
- QCode `docs/02` 行 418：权限分区「照涂鸦版 DSH 的『设置 → 权限设置』做（~/Desktop/涂鸦DSH-P26/DSH-Android/app/src/main/java/io/github/jackwener/dsh/feature/settings/ 下的 PermissionsSection.kt、PermissionCatalog.kt、RomKeepAlive.kt、KeepAliveLauncher.kt，以及 SettingsScreen.kt 里的 KeepAliveCard）。」【实证】
- QCode `docs/02` 行 528：「Node 版本 | 复用 DSH 的 libnode.so（24.22.1，满足 ZCode ≥ 24.14 的要求）。」【实证】
- QCode `docs/02` 行 546：「libc++_shared.so | libnode.so、libdshengine.so 依赖它 … 哈希与 DSH 的那份相同。」【实证】
- jackwener/DSH-Android：★1185、forks 140、Apache-2.0、created 2026-10-27、pushed 2026-12-01、最新 tag v0.3.11。【实证】

**「追不追 DSH 主线」的判断**【推测】：
- 涂鸦两线**没有追 DSH-Android 主线**——预编译原生库（libdshengine/libdshnode/libnode/librg）是**钉死的副本**（Node 24.22.1），DSH-Android 发到 v0.3.11（12-01 push）涂鸦也没跟着换。QCode 同样继承这份钉死副本（NodeRuntime.kt 字节级一致）。
- DSH-Android 对涂鸦/QCode 的价值是**「方法论输出方」而非「版本上游」**：零补丁追主线哲学（fellow99 版）、崩溃归因/安全模式、权限页设计、npm 闸门/hardline 的代码改编——这些被 QCode 的模块化 A/B 档（EngineModules + modules-boot + SHIMS.md + 安全模式横幅）吸收了。
- 所以壳层主线的「更上游」分两层：**版本上游 = 涂鸦两线**（QCode 直接 fork 自方屏 1.5.2）；**方法论上游 = DSH-Android**（原生库 + 闸门 + 护栏 + 权限页 + 追主线哲学）。QCode 追壳层主线时追的是涂鸦两线，不需要追 DSH-Android 的 v0.3.x（除非要换 Node 版本或拿 DSH 的新插件底座）。