# GitHub 说明大纲（中文 / English）· v2

> 2026-12-17 v2：功能逐件详述（§4）+ 涂鸦zcode 作者重点致谢（§8，TANGZHUO12）+ 秦教授→AIMI_Lab。
> 落地形式：**README.md = 中文主页**（§1-§8 + 现有「构建/目录/截图/文档」节）+ **README.en.md 英文镜像**互链。
> 系谱依据：docs/research/t1-zcode-upstream.md §2.9 版本全景表 + docs/01 #56/Q22 + docs/04:1577（erhai 交接）。

---

## 0. 页头（Front matter）

**CN**：**QCode** + 一句话——「在手机上本地运行的智能体引擎：Node 24 服务端+智能体、原生 Compose 壳、1,570 行 Rust 化护栏。不 root，不用 Termux/proot，不拿 WebView 承载界面，模型直连各厂商 API。」+ 徽标（v1.7.1 · tag v30 · MIT · Android 10+ · arm64）+ 三链接（[Release APK] · [构建 docs/03] · [架构 docs/02]）。

**EN**：**QCode** — "An agent engine that runs locally on your phone: Node 24 server & agent, a native Compose shell, 1,570 lines of Rust-ported guardrails. No root, no Termux/proot, no WebView — models connect directly to vendor APIs." + badges + three links.

---

## 1. 初衷（Motivation）

**CN 要点**：
- **起点是两台手机**：Zinwa **Q25**（720×720）与 Xelex **P26**（1440×1440）——3.5 英寸方形屏、实体全键盘、Android 14。问题是：这种「能打电话的开发机」上，能不能跑一个完整的智能体？
- **三个不**：不连远端桌面（远控派）、不套 WebView、不装 Termux/proot——**服务端和智能体跑在 App 自己的进程里**（Node 24 引擎内嵌），界面是原生 Kotlin/Compose，模型直连各厂商 API。
- **再往前一步——手机即开发机**：智能体自己在这台手机上把安卓工程从源码编成 APK 并装上（zc init/build/install + aapt2/javac/d8/apksigner 随包，不装 JDK）——2026-12-05 Q25 真机实测从编译到安装全通过。
- **约束驱动的工程**（每条都是真机踩出来的，不是设计出来的）：W^X——App 只许执行 nativeLibraryDir 里的二进制（一切工具做成 lib*.so）；5.10 内核没有 Landlock/用户命名空间（文件护栏只能建在 Node 文件接口层）；musl 静态 bash 被 faccessat2 系统调用过滤当场杀掉（4 字节补丁）；OPlus Hans 冻结器切后台冻掉整棵进程树（:main 心跳线程对策）。
- **血统**（详 §3）：涂鸦zcode 作者（TANGZHUO12）的两条线（方屏 zcode-P26 + 竖屏 zcode-android）证明了「原生界面+不 root+真工具链」在安卓 ZCode 生态里做得到；QCode 从方屏线经 erhai 设备交接进 master，接着往下走——护栏 Rust 化、mihomo 代理、心跳保活、配置备份、全面 QCode 化。

**EN 要点**：mirror——two square-screen keyboard phones as the proving ground; three "no"s (not remote-control, not WebView, not Termux); **the phone as a development machine** (the agent builds and installs Android apps on-device, Q25 verified 2026-12-05); constraint-driven engineering (W^X nativeLibraryDir-only exec; no Landlock on kernel 5.10; musl bash killed by faccessat2 → 4-byte patch; OPlus Hans freezer → :main heartbeat); lineage (TANGZHUO12's two 涂鸦 lines proved native+no-root+real-toolchain; QCode continued from the square-screen line via an erhai-device handoff).

---

## 2. 设计思路（Design）

**CN 要点**（十件，每件一两句）：
1. **三进程模型**：`:main`（Compose 界面+引擎管理）/ `:engine`（Node 24 服务端+智能体）/ `:python`（Chaquopy 独立进程——卡死能杀、崩溃不连累界面）。
2. **文件交接**：两进程只通过 statusFile（host/port/token）与 last-exit.txt 通信；EngineController 绑定不带 BIND_AUTO_CREATE——重启完全由壳侧掌握（指数退避 + 熔断 + 孤儿引擎四重验证 fail-closed 守卫）。
3. **上游+补丁，不 fork**：ZCode 源码 clone 到 `upstream/`（不进仓库），`engine/patches/` 五个补丁构建时 `git apply`（reverse-check 幂等，升级=重 clone+重打）；front-door 锚 zcode.cjs 16,068,989 B ±5% 进打包守卫。
4. **W^X 工具链**：要执行的程序全部以 `lib*.so` 落 nativeLibraryDir、`files/bin` 建符号链接（termux 40 包/补丁版 bash/node 启动器/mihomo/esbuild/护栏 .so）；LD_LIBRARY_PATH 兜底依赖解析；multi-call 去重（coreutils 197→47.9MB 先例）。
5. **双护栏 + 如实披露**：file-guard（范围三档 + realpath 逐级解析符号链接）管文件；hardline（命令底线：rm -rf 整库/写块设备/fork 炸弹/下载内容直灌 shell……任何档位都不跑，用户同意也不跑）管命令。**说明文字如实写「Bash 刻意绕过的写法挡不住」**（docs/01 第 41 条：Bash 层是执行前检查，不是硬隔离——诚实比好看重要）。
6. **Rust 移植 + 录制回放**：rust-anything 管线——port.rs 纯 Rust + napi-rs 桥；cases.jsonl 内容指纹（map --check 漂移门禁）+ 46 组套件 + gate 12 项 + held-out 新鲜输入 + bench（offendingPath 6.4x）+ kill switch（`RUST_ANYTHING_UNIT_*=original` 随时回 JS）。
7. **原生 UI 一 APK 多形态**：UiScale 按窗口短边连续缩放 + layoutFormFor 三分类（dock 左/底/内容限宽）——方屏/手机/折叠内外屏/平板/横屏/桌面窗口通吃；展开折叠不重建（configChanges）。
8. **手机级生命周期**：keepAlive 开关默认关 + 无任务 5 分钟闲停引擎（冷启 2-4s 拉回）；0003 补丁三层空闲回收（智能体进程 30min 整棵含 MCP 子进程 / 会话常驻池 2·4·5min / 插件管理进程 10min）——五个 env 可调，N5 真机实证回收精度到秒。
9. **心跳保活**：`:main` 线程每 20s 一次 https generate_204 → uid 流量常新 → Hans 冻前查 importance=traffic → 挡冻（N5 五分钟冻解测试 IDLE-ALIVE 闭环；https 不是 http——cleartext 策略挡明文，v27 真机实证）。
10. **模块系统 + 安全模式**：11 个模块三形态（bridge 起回环桥 / register 登记 MCP / prepare 预置）+ 3 个真开关（browser/ssh/mihomo）+ 崩溃归因（boot journal——连崩两次进安全模式只起核心模块，App 侧横幅一键恢复）。

**EN 要点**：mirror 十件——three-process model; file-based handoff (statusFile; controller-driven restart with backoff/breaker/orphan quadruple-verification); upstream+patches not fork (five patches, front-door anchor ±5%); W^X toolchain (everything executable as lib*.so in nativeLibraryDir + files/bin symlinks); dual guardrails with honest disclosure (scope guard + command floor; "deliberate Bash bypass isn't blockable" documented on purpose); Rust port with record-replay (fingerprinted cases, 46 suites, gate 12, held-out, bench 6.4x, kill switch); one APK many form factors (UiScale + layout classes); phone-grade lifecycle (idle stop + three-tier reclaim, second-accurate on N5); heartbeat keep-alive (blocks Hans cgroup.freeze; https not http — cleartext policy); module system + safe mode (13 modules, boot-journal crash attribution).

---

## 3. 与 ZCode / 涂鸦zcode / DSH-Android 的关系（Lineage）

**CN 要点**（五段系谱，t1 §2.9 实证表为据）：
- **zai-org/ZCode**（Apache-2.0，v4.2.0 @ `82a618d4`）= **上游引擎**：服务端、智能体、CLI 与桌面界面。**QCode = ZCode 引擎（构建期打五补丁，不改源码树）+ 原生安卓壳**——壳用 Kotlin/Compose 照桌面版重写，经回环 HTTP/WS 连引擎。引擎是上游的，壳和工具链是 QCode 的。
- **涂鸦zcode 两线**（**TANGZHUO12**，MIT）= **安卓 ZCode 的本地派头部**：方屏线 `TANGZHUO12/zcode-P26`（v1.3→v1.5.7，引擎 v4.0.0 + 补丁 0001/0002）与竖屏线 `TANGZHUO12/zcode-android`（v1.3→1.6.2，补丁 0001/0003）。t1 调研实证：**本地派（引擎进手机）里只有涂鸦两线做到「原生界面 + 不 root + 不依赖开发者模式 + 真工具链（Python/Go/JDK/git/浏览器/编 APK）」**——工具链是两线自带的，不走 Termux（竖屏线的 git 2.56 都是 `build-git.py` 自编的）；远控派（Zemote/ZGo/zcode-go）与 hbgdjb/Yhoanes/Leoid/zcodea 各有一头。
- **erhai 交接**（2026-12-08）= **血统入口**：erhai 设备（tailnet 五节点之一）带着方屏线的 zcode-P26 clone 交接进 master——本仓名 `zcode-P26`、LICENSE 版权人 TANGZHUO12、`zcode-p26-erhai.bundle` 都是这段的实物。QCode 项目从方屏线继续演化（1.2 两线合并 → 涂鸦zcode 品牌 → 原厂主题 → 全面 QCode 化 → v1.3-v1.7.1/v30）。**继承涂鸦的血统，走不同的方向——控制系 agent**：涂鸦两线把手机变成开发机（工具链自带）；QCode 把手机交给智能体控制（护栏让它放心走 / sshd·ADB 让它自己上手 / 浏览器·mihomo 让它自己上网 / 心跳·回收让它在国产 ROM 上活着）；工具链换成 Termux 40 包重打包（228 链接，不再自编）。
- **DSH-Android**（jackwener，★1,184，MIT）= **进程范式与预编译产物的来源**：android-env.cjs（AT_SECURE 下 NODE_OPTIONS 恢复）、EngineInstaller、EngineRuntimeEnv（argv 组装）、boot-journal 安全模式、**hardline.cjs 的底本**（改编自它），以及 Node 24 / 补丁版 bash 的预编译产物。权限分区照「涂鸦版 DSH」的「设置 → 权限设置」（docs/01 第 9/38 条）。
- **qcode-lite**（姊妹项目）= **Rust 移植轨**：rpi 内核替掉 `:engine` 的 node 运行时（libzcode-rpi 51.5MB），五个 MCP 改 cdylib Rust 插件，Chaquopy 栈整只移出。2026-12-16 从本仓 `qcode-lite` 分支拆成独立项目（applicationId `com.qcode.lite`，与 QCode 并装分离）。**主线 = node 引擎世代（本仓，v30 收官）；lite = Rust 引擎世代（独立仓）。**

**EN 要点**：mirror——**ZCode** (Apache-2.0) = upstream engine; QCode = upstream engine (five build-time patches) + native Android shell. **涂鸦zcode two lines** (TANGZHUO12, MIT) = the leading "local school" of Android ZCode (engine on-device): square-screen zcode-P26 (v1.3→v1.5.7) + portrait zcode-android (v1.3→1.6.2); the only local-school line with native UI + no root + no developer mode + real toolchains — toolchains the two lines carried themselves, not via Termux (the portrait line's git 2.56 was self-built). **erhai handoff** (2026-12-08) = the lineage entry: an erhai device carried the square-screen clone into master (repo name, LICENSE copyright, bundle all date from it) — **QCode inherits the Tuya lineage but heads a different way: a control-oriented agent** (the Tuya lines turned the phone into a development machine; QCode hands the phone to the agent to control — guardrails let it roam / sshd·ADB let it operate / browser·mihomo let it browse / heartbeat·reclaim keep it alive on domestic ROMs; the toolchain switched to repackaged Termux packages, 228 links). **DSH-Android** (jackwener) = process paradigm + prebuilt Node/bash + hardline's source (MIT). **qcode-lite** = the Rust-port sister track (split 12-16, side-by-side install).

---

## 4. 功能详述（Features in detail）

> 写全文时每件 3-6 句：是什么 + 怎么做到的 + 关键数字/坑。以下逐件列。

### 4.1 引擎与智能体
- **Node 24 引擎内嵌**：libnode.so（78MB 解包，DSH-Android 预编译）+ engine.zip（2583 文件/80.4MB 解包：agent zcode.cjs 15.3MB + server + vendor/pnpm + mihomo + documents + licenses + rust seam）。EngineInstaller 按 sha 版本化解压到 files/engine/<sha>/，孤儿守卫四重验证防残留。
- **智能体生命周期**：会话→agent 进程（zcode-cli，libdshnode.so 启动器）→空闲三层回收（30min 整棵/池 5min/插件 10min）。
- **启动性能**：服务端就绪 ~340ms（engine.log 实证）；readyMs 测量走 process.uptime()（O2 修复后真机首测 1155ms）；NODE_COMPILE_CACHE 重启加速。

### 4.2 文件访问范围（三档）
- **仅 Download 文件夹**（默认）/ **整个存储** / host 档；权限页「所有文件访问」先决。
- file-guard.cjs 810 行：智能体进程的 Node 文件接口硬墙（realpath 逐级解析符号链接）+ Bash 命令执行前检查（范围外路径直接拒绝，对话里说明原因）+ **如实披露 Bash 刻意绕过挡不住**（docs/01 #41）。
- Python 侧审计钩子同套实现；拦截日志 files/logs/file-guard.log；换范围要重启引擎。

### 4.3 命令底线（hardline）
- hardline.cjs 760 行（改编自 DSH-Android，MIT）：递归删整库/删引擎密钥目录/写块设备/格式化/重启/恢复出厂/fork 炸弹/下载内容直灌 shell……**任何权限档位都不跑，用户同意也不跑**。
- 上游命令快照是 base64+eval 定义的 → 底线把字面量解出来查内容（真机才知道的，否则每条命令都被拦）。
- root 开关：su 包装的命令剥前缀照检（提权不免检）。

### 4.4 Rust 护栏移植（rust-anything）
- file-guard-rs（3,047 行 crate）+ hardline-rs（2,836 行）+ builtin-skills-rs：port.rs 纯 Rust + napi-rs 桥；NDK 28.2 交叉编译（aarch64-linux-android30，五件套 toolchain）→ llvm-strip → libzcode-guard-{file,hardline}.so 进 jniLibs。
- 验证链：cases.jsonl 内容指纹 + map --check 漂移门禁 + 46 组套件（16+20+3+7）+ gate 12 项 + held-out 新鲜输入 + mutate 变异验收 + bench（offendingPath 6.4x，port 本体 74x）。
- kill switch：RUST_ANYTHING_UNIT_FILE_GUARD=original / RUST_ANYTHING_MODE=old 随时回 JS；设备侧加载器 ZCODE_NATIVE_DIR 优先、回落 .node。

### 4.5 内置命令行（Termux 40 包）
- fetch-termux-tools.py 拉 deb → 二进制改名 lib*.so 进 jniLibs（237 件）→ EngineInstaller 按 termux-links.json 在 files/bin 建 228 个链接。
- bash/git/rg/curl/wget/openssh(+sshd)/adb/fastboot/htop/jq/tmux/strace/nano/coreutils(multi-call 去重 197→47.9MB)/e2fsprogs/…
- 补丁版 bash（Alpine bash-static 5.2.15 + patch-bash.py 4 字节补丁修 faccessat2）；toybox 系统兜底；LD_LIBRARY_PATH=nativeLibraryDir。

### 4.6 在手机上编安卓 App
- zc init/build/install/run/key/doctor + 单步 aapt2/javac(ECJ)/d8/apksigner（build-tools.zip 30MB，android.jar 86%）。
- 借系统 Java 运行时 + 原生 aapt2；签名密钥首启生成（files/signing）；权限「安装自己编出来的 App」。
- 范围：纯 Java 8 + XML 资源（Kotlin/Compose/Gradle 工程不支持——闸门钉 esbuild/TS 版本供前端工具）。
- 2026-12-05 Q25 真机实测编译到安装全通过。

### 4.7 内置 Python（Chaquopy）
- CPython 3.12 独立 `:python` 进程：卡死能杀、崩溃不连累界面、下次调用自动重启。
- python_run 工具：默认 60s/上限 300s/内存 512MB 杀进程/输出各截 100KB。
- 预装包：requests/PyYAML（自制 wheel）/openpyxl/dateutil/black/isort/pyflakes/pycodestyle/mccabe（flake8 三底层，multiprocessing 缺）/Pillow（chaquopy 仓库原生编译）。
- 文件读写同一套护栏（Python 侧审计钩子）。
- **qcode-lite 轨已整只移出**（D 路 payoff——Rust python 插件六固定工具替代）。

### 4.8 MCP 工具套件
- **git 九件**：git_init/status/diff/log/commit/branch(含合并)/clone/pull/push（push 每次确认）；Termux git 2.56 真身（0002 isogit 补丁 12-10 退役）+ isomorphic-git bundle 兜底；凭据 ~/.zcode/git-credentials.json（0600，护栏保护）。
- **read_document**：docx/xlsx/pptx/pdf/rtf/odt/epub + GBK/GB18030 txt/csv（small ICU 不带 GB 解码→随包 47KB 映射表）；outline 模式先结构后分页；zip 炸弹/超时/字数上限。
- **ov_* 十四件**：OpenViking 记忆库 HTTP MCP 代理（stdio 包装）；连接 ~/.zcode/openviking.json（v30 起 env 模板化）；ov_forget 不免确认。
- **browser_* 七件**：内置浏览器控制（WebView + browser-bridge 回环桥）；截图/录屏给用户、browser_pdf 给模型（整页转 PDF 按纸张分页）。
- **python_run**：见 4.7。
- **mihomo_* 九件**：见 4.10。
- 登记幂等（mcp-config.mjs）+ allowedTools 免确认清单 + sweepLegacyServers 遗留清扫。

### 4.9 内置浏览器
- 系统 WebView + browser-bridge（回环 :port + token，statusFile 报告）；插件面板承载带界面插件（iframe 0 高 + 4096 贴图上限两修）。
- 开关 browser_control_enabled 默认开；截图存 Download/（用户按钮，模型读文件）；录屏 MP4 计时。

### 4.10 mihomo 代理
- Clash Meta 内核 v1.19.35（MetaCubeX 官方 release，fetch-mihomo.py 钉版本+sha lock）→ libmihomo.so 61MB。
- 模块开关默认关（按需拉，守护常驻几十 MB）；mixed-port 7890 喂 GeneralSection 的 HTTP_PROXY + external-controller :9090 给 MCP。
- config.yaml 模板（v30 开源化）+ 地理库（Country.mmdb 7.3MB + geosite.dat 4.2MB 随包）；九件 mihomo_* 工具（version/proxies/select/rules/providers/connections/traffic/logs/config）。
- 订阅 URL 权威源 = privacy 库 mihomo-subscription-*。

### 4.11 sshd :8022 + ADB 自调试
- **sshd 桥**：引擎子进程起 sshd（libzcode-sshd-session.so W^X）听 :8022；tailnet 直达；免密 = 电脑公钥进 authorized_keys；ssh-bridge 看门狗 + sftp 修复（282 行 Rust 化）。
- **ADB 自调试**：LADB 式无线自调试（adb server 常驻，首次「无线调试」配对一次）——智能体自己 dumpsys/settings 看内存电耗；wrapper :5038。
- 两开关都在权限分区（ssh_server_enabled 默认关 / adb 自调试）。

### 4.12 心跳保活 + 闲停
- :main hb-keepalive 线程每 20s https generate_204（cleartext 策略挡 http——v27 实证改 https）→ uid importance=traffic 挡 Hans cgroup.freeze；N5 五分钟冻解测试 IDLE-ALIVE。
- EngineService curl 子进程环双保险（用户裁决保留）；开关 engine_heartbeat_keepalive 默认开，Ready 时即时拉/停。
- 闲停：keepAlive 默认关 + 无任务 5min 停引擎；任务进来自动拉回（setTaskRunning 双职责）。
- 唤醒锁：任务期 PARTIAL_WAKE_LOCK qcode:tasks（只占 CPU 不亮屏）。

### 4.13 配置备份
- 六存储快照：EnginePrefs/UiPrefs（SharedPreferences→JSON）+ setting.json/provider_config.json/cli/config.json/模块配置（mihomo/openviking/python-bridge）。
- 保存（时间戳文件）/恢复（停引擎→awaitStopped→写回→uiPrefs.reload→起引擎）/删除/导出 Download/QCode/（MediaStore，卸载幸存）/导入（SAF，schemaVersion 校验）。
- files/backups/ 私有目录；Int 范围写回防 ClassCastException。

### 4.14 界面与主题
- **dock 六项**：新建任务/工作流/插件市场/项目列表/设置/个人中心；项目列表页顶条两下拉+三标签（对话/预览/文件）。
- **六套主题**：跟随系统（深=Terminal 浅=OmLight）/Omarchy/Gruvbox/Terminal/OmLight/Eink；Skin 枚举内部 8 值（Zai/Tokyo/QWatermark 不在选择器）。
- **28 像素图标**：gen-pixel-icons.py 从素材生成（16×16 网格 omarchy 色板）；Eink/Terminal 走 pixelVector 免 tint；Eink 动画默认关（墨水屏拖影）。
- **一 APK 多形态**：UiScale 0.9-1.25 连续缩放 + layoutFormFor 三分类 + configChanges 不重建。
- 表格组件（列宽按内容/换行/横滚兜底）+ 输入法组合区保留（中文输入修复）。

### 4.15 插件系统
- 插件市场页 + 带界面插件（iframe 面板）+ 插件管理独立进程（10min 空闲回收，~200MB 按需）。
- DeckCraft 做 PPT 等真机验证（1.2 修两处共用层）。

### 4.16 技能与更新
- **内置技能 ~12 份**（engine/skills/，守卫 test-builtin-skills）：adb/android-build/android-cli/documents/git/npm-packages/openviking/python-run/sshd/qcode-browser/使用引导/工作流——装完即有默认开启，双副本同步（引擎源→已安装副本，改内容才重写不用重启）。
- **检查更新**：COS 清单 apps/tuya-zcode/version.json（内部版本号比较）→ 下载（边下边算 sha256）→ 系统安装器（用户点安装）；签名指纹核对。

### 4.17 长任务与通知
- 任务结束系统通知（锁屏可见，task_done 通道）；任务通知/声音开关；登录完成通知跟随任务开关。

**EN 要点**：mirror 全部 17 件（写全文时逐件对译，术语表：file guard 文件护栏 / command floor 命令底线 / record-replay 录制回放 / idle reclaim 空闲回收 / heartbeat keep-alive 心跳保活 / W^X / form factors 形态 / builtin skills 内置技能 / update manifest 更新清单）。

---

## 5. 主要差异与优劣势（Differences & Trade-offs）

**CN 要点**：

| 维度 | QCode 主线 | 对照 |
|---|---|---|
| 引擎 | **node 引擎**（libnode 78MB + engine.zip 20.3MB 压缩） | 上游桌面：同引擎不同壳；lite 轨：rpi Rust 内核 |
| 界面 | **原生 Compose**（非 WebView） | 远控派（Zemote/ZGo）：手机操控桌面；本地派其余（hbgdjb/Yhoanes…）：引擎 v4.0.0 基线 |
| 工具执行 | **W^X lib*.so 全家桶**（228 链接 + 编安卓 App 工具链） | 涂鸦两线已有真工具链；QCode 加了 sshd/adb 自调试/护栏 |
| 护栏 | **双护栏 + Rust 录制回放**（1,570 行 JS + ~5,900 行 Rust crate） | 桌面 ZCode 无此层；t1 评「本地派工程深度第一」 |
| 保活 | **心跳挡 Hans 冻**（国产 ROM 特化） | 桌面没有这问题；竖屏线 RomKeepAlive 有厂商跳转子页面 |
| 生命周期 | **三层空闲回收 + 闲停**（N5 实证到秒） | 桌面常驻无所谓 |

- **优势**：① 真·本地（模型直连 API，不装服务器）② 不 root 不 Termux（系统 App 形态，W^X 全过）③ 手机上编安卓 App ④ 护栏是**验证过的**（录制回放+46 套件+gate+held-out+mutate，不是裸正则）⑤ 国产 ROM 真机打磨（Hans 冻解/无线自调试/sshd tailnet 遥控/配置备份）⑥ 文档密度（docs/01-08 + 2106 行编年史 + 调研 t1-t5/r6-r8）。
- **劣势/代价**：① APK 178MB（node+mihomo+build-tools+chaquopy 全带；裁剪菜单 T1-T7 ≈ −45MB 未做——build-tools 按需是现成方案）② 冷启动 2-4s（引擎按需拉）③ 仅 arm64 + Android 10+ ④ 护栏对 Bash 刻意绕过非硬墙（如实披露）⑤ 构建链依赖私有工具（rust-anything CLI/NDK 28.2/chaquopy Python 3.12）⑥ 中文优先（EN 文档后补）。
- **vs qcode-lite**：主线 = 成熟稳定面（node 引擎全兼容 + v30 收官）；lite = 极小体积/快冷启（Rust 内核 ~22MB 级）但插件重写面在演进（v37+）。

**EN 要点**：mirror 表 + 6 pros + 6 cons + lite 对比。

---

## 6. 使用说明（Usage）

**CN 要点**：
- **安装**：Release APK（debug 签名，arm64，Android 10+）侧载；设置 → 权限 →「所有文件访问」授予后选范围（默认仅 Download）。
- **模型**：设置 → 模型供应商（OpenAI 兼容端点直连）；或 `ZCODE_QWEN_BASE_URL/API_KEY/MODEL` env 预置本地模型（qwen-provider 模块——不设则跳过，冒烟验证过双路）。
- **界面**：dock 六项；项目列表页三标签（对话/预览/文件）；主题在设置 → 个性化。
- **工具**：git 九件（push 要确认）/ read_document（大文档先 outline）/ ov_*（OpenViking 连接在 ~/.zcode/openviking.json 或 ZCODE_OV_* env）/ browser 七件（截图录屏是用户按钮）/ python_run / mihomo 九件（代理开关默认关）。
- **远程**：sshd :8022（权限页开关 + 公钥免密）；ADB 自调试（首次无线调试配对）。
- **备份**：设置 → 常规 → 保存/恢复/删除/导出 Download/QCode/（卸载幸存）/导入（SAF）。
- **从源码构建**：`source tools/env.sh`（按 uname 分两套）→ clone upstream/ZCode @82a618d4 → `tools/dev-cycle.sh`（patch-bash → esbuild 核对 → build-guard-so → build-engine → rust-gate → gradle → 装机）；**clean 重建必须两次调用**（chaquopy 配置期写盘坑）。依赖：JDK 21 / Android SDK + NDK 28.2.13676358 / cargo + rustup target aarch64-linux-android30 + rust-anything CLI / Node 24 / Python 3.12（ZCODE_BUILD_PYTHON）。
- 细节：docs/03-构建与安装.md（环境表平台感知版）。

**EN 要点**：mirror——sideload; grant all-files-access then pick scope; model provider (settings or ZCODE_QWEN_* env); dock/tabs/themes; tool suites; sshd + ADB self-debug; config backup/export; build from source (env.sh uname-aware → upstream clone → dev-cycle; clean = two invocations; toolchain list incl. NDK 28.2 + rust-anything).

---

## 7. 风险提示（Risks & Caveats）

**CN 要点**：
- **debug 签名**：Release APK 是 debug 构建（正式钥匙全盘没有的定案，docs/04:1586——erhai 也没有，2026120809 出包机器不明）。同钥匙覆盖安装不丢数据；**换钥匙/降级要卸载重装（丢数据）**。
- **护栏不是内核墙**：5.10 无 Landlock——file-guard 硬墙只在智能体进程的 Node 文件接口层；**Bash 是执行前检查，刻意绕过的写法挡不住**（命令底线兜灾难类不兜蓄意绕过）；root 开关开 = su 包装照检（提权不免检）。
- **保活的代价**：心跳每 20s 一次 radio 唤醒；keepAlive 开 = 引擎常驻（内存）；Hans 冻解只在 OPlus/ColorOS 实证，别家 ROM 未知。
- **W^X 脆弱面**：files/bin 链接指向 nativeLibraryDir——覆盖安装旧目录被删会断链（1.2/1.3 修过两次）；新增 musl 静态程序必须先进 App 进程实测（铁律 2/3）；**不能再引入 BusyBox**。
- **模块/引擎面**：安全模式 = 连崩两次降级态（横幅恢复）；engine 目录 sha 版本化——残留靠孤儿守卫；mcp sweep 幂等。
- **构建面**：rust-gate 不过不出包（指纹漂移会拦）；chaquopy 要同大版本 Python 3.12；clean 两次调用；增量打包可能留孤儿洞（体积异常先 gap 探针——v30 实测 21.19MB）。
- **隐私面**：openviking.json / git-credentials.json / mihomo.json 全在 App 私有目录（不进日志、不出现在工具返回里）；**导出快照含 provider API key——导出文件等于钥匙**，网盘/Download 自管。

**EN 要点**：mirror——debug signing (same-key upgrade preserves data; rekey/downgrade = uninstall = data loss); guardrails aren't a kernel wall (no Landlock; Bash pre-exec checks, deliberate bypass not blockable; root switch strips su prefix but keeps checks); heartbeat cost (radio wake; ColorOS-proven only); W^X fragility (symlink breakage on reinstall; musl-static rule; no BusyBox); module/engine面 (safe mode; sha-versioned dirs; orphan guard); build面 (gate blocks; Python 3.12; clean two-invocation; incremental zip holes); privacy面 (credential files private-dir only; **exported snapshot contains API keys**).

---

## 8. 致谢（Acknowledgments）

**CN 要点**：
- **重点：涂鸦zcode 作者 TANGZHUO12**——两条线的奠基人：方屏线 `TANGZHUO12/zcode-P26`（MIT，v1.3→v1.5.7）与竖屏线 `TANGZHUO12/zcode-android`（MIT，v1.3→1.6.2）。安卓 ZCode 生态的本地派里**只有涂鸦两线做到「原生界面 + 不 root + 不依赖开发者模式 + 真工具链」**（t1 调研实证）；补丁 0001 toolset-order / 0002 git-snapshot / 0003 idle-reclaim 的源头；**QCode 的血统入口**——erhai 设备带着方屏线 clone 交接进 master，本仓名 zcode-P26、LICENSE 版权人 TANGZHUO12 都是这段的实物。涂鸦皮肤一代（LibTV 图标/站酷字体/马克笔高亮）是这个项目的视觉原点。
- **AIMI_Lab**（替代旧称「秦教授」）：方向与拍板、真机设备史（Q25/P26/N5/AINOTE/Thor）、网盘分发、docs/01 的 56 条决策语料——一路的产品决策与设备侧。
- **zai-org/ZCode**（Apache-2.0）：上游引擎——服务端、智能体、CLI 与桌面界面的全部底子；语言包与 lucide 图标库。
- **jackwener/DSH-Android**（★1,184，MIT）：安卓进程范式（android-env/EngineInstaller/EngineRuntimeEnv/boot-journal 安全模式）+ hardline.cjs 底本 + Node 24/补丁版 bash 预编译产物；「追主线」方法论的社区输出方。
- **MetaCubeX/mihomo**（GPL-3.0）：Clash Meta 代理内核（官方 release v1.19.35 未改动）。
- **Chaquopy**（MIT）：安卓上的 CPython 3.12。
- **Termux 社区**：40 个命令行组件的预编译包。
- **Alpine**：bash-static 底本（GPL-3.0-or-later；4 字节补丁 + 双指纹 + test-bash-patch 核对）。
- **安卓 SDK 生态**：aapt2 及 abseil/protobuf/fmt/libpng/expat/libc++ 依赖链、ECJ/d8/apksigner。
- **站酷庆科黄油体**（SIL OFL 1.1）+ **LibTV/Seedream 5.5**（涂鸦图标原图）。
- **rust-anything**：护栏 Rust 化的录制回放/gate/bench/mutate 管线。
- 完整清单：docs/licenses/第三方程序.md。

**EN 要点**：
- **Lead credit — the 涂鸦zcode (Tuya ZCode) author, TANGZHUO12**: founder of the two lines — square-screen `TANGZHUO12/zcode-P26` (MIT, v1.3→v1.5.7) and portrait `TANGZHUO12/zcode-android` (MIT, v1.3→1.6.2). Of the whole Android-ZCode "local school," **only the two 涂鸦 lines achieved native UI + no root + no developer mode + real toolchains** (t1 survey); patches 0001/0002/0003 originate there; **QCode's lineage entry** — an erhai device carried the square-screen clone into master (repo name, LICENSE copyright, bundle all date from it). The doodle-skin era (LibTV icons, zcool font, marker highlights) is this project's visual origin.
- **AIMI_Lab**: direction and decisions, device history (Q25/P26/N5/AINOTE/Thor), distribution, the 56 decisions in docs/01.
- **zai-org/ZCode** (Apache-2.0): upstream engine + language packs + lucide icons.
- **jackwener/DSH-Android** (★1,184, MIT): process paradigm, hardline source, prebuilt Node/bash.
- **MetaCubeX/mihomo** (GPL-3.0) · **Chaquopy** (MIT) · **Termux community** (40 packages) · **Alpine** (bash-static, GPL-3.0-or-later, 4-byte patch disclosed) · **Android SDK ecosystem** (aapt2/abseil/protobuf/ECJ/d8/apksigner) · **zcool font** (OFL 1.1) · **LibTV/Seedream** (icon originals) · **rust-anything** (record-replay/gate/bench/mutate pipeline).
- Full list: docs/licenses/第三方程序.md.

---

## 附：写作备忘

- **事实源**：docs/01（决策 56 条 + Q&A）/ docs/02（架构）/ docs/03（构建+环境表）/ docs/04（编年史 2106 行）/ docs/07（版本志）/ docs/research/t1-zcode-upstream.md（§2.9 版本全景 + §309 生态两派）/ docs/licenses/第三方程序.md / LICENSE。
- **数字口径**（2026-12-17 核过）：护栏 JS 1,570（810+760）/ Rust crate 5,883（3,047+2,836 含 napi 胶）/ 46 套件 / 395 单测 / engine.zip 2583 文件 / APK 186,660,069 B / 主题 6 档（Skin 8 值）/ termux 228 链接 / 模块 11（真开关 3）。
- **敏感面纪律**：CN/EN 全文**不出现** tailnet IP、序列号、privacy 库引用、订阅 URL、key——个人部署细节只留 docs/04 编年史（D1 裁决）。**TANGZHUO12/AIMI_Lab 是公开名（GitHub 仓 + LICENSE 版权人），可出现。**
- **落地顺序**：① CN 按 §1-§8 补进 README（现有构建/目录/截图/许可表/文档节保留）② README.en.md 逐节对译 ③ 互链 ④ Release notes 同步。