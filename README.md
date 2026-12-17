# QCode

> **在手机上本地运行的智能体引擎**：服务端和智能体跑在 App 自己的进程里（Node 24），界面是原生的安卓程序（Kotlin / Jetpack Compose）。不 root，不用 Termux / proot，不拿 WebView 承载界面，模型直连各厂商 API。

- 版本：**1.7.1**（tag `v30` —— 主线最后版本）。应用名：**QCode**（`com.qcode.zcode`）。许可证：**MIT**（[LICENSE](LICENSE)，© 2026 TANGZHUO12）。
- 安装包：[Release v30](https://github.com/zealotq/qcode/releases/tag/v30)（APK 附件，debug 签名，arm64 / Android 10+）。
- English: [README.en.md](README.en.md) · 架构：[docs/02](docs/02-架构设计.md) · 构建：[docs/03](docs/03-构建与安装.md)

## 初衷

起点是两台手机：Zinwa **Q25**（720×720）与 Xelex **P26**（1440×1440）——3.5 英寸方形屏、实体全键盘、Android 14。问题是：这种「能打电话的开发机」上，能不能跑一个完整的智能体？

三个不：**不连远端桌面**（远控派）、**不套 WebView**、**不装 Termux/proot**——服务端和智能体跑在 App 自己的进程里，界面是原生 Compose，模型直连各厂商 API。

再往前一步——**手机即开发机**：智能体自己在这台手机上把安卓工程从源码编成 APK 并装上（`zc init/build/install` + aapt2/javac/d8/apksigner 随包，不装 JDK）。2026-12-05 Q25 真机实测从编译到安装全通过。

约束都是真机踩出来的，不是设计出来的：**W^X**——App 只许执行 nativeLibraryDir 里的二进制（一切工具做成 `lib*.so`）；**5.10 内核没有 Landlock**/用户命名空间（文件护栏只能建在 Node 文件接口层）；**musl 静态 bash 被 faccessat2 系统调用过滤当场杀掉**（4 字节补丁）；**OPlus Hans 冻结器**切后台冻掉整棵进程树（`:main` 心跳线程对策）。

血统见[系谱](#系谱)：QCode 从涂鸦zcode 的方屏线经 erhai 设备交接进 master，接着往下走——护栏 Rust 化、mihomo 代理、心跳保活、配置备份、全面 QCode 化。

## 设计思路

十件：

1. **三进程模型**——`:main`（Compose 界面 + 引擎管理）/ `:engine`（Node 24 服务端 + 智能体）/ `:python`（Chaquopy 独立进程：卡死能杀、崩溃不连累界面）。
2. **文件交接**——两进程只通过 statusFile（host/port/token）与 last-exit.txt 通信；EngineController 绑定不带 BIND_AUTO_CREATE，重启完全由壳侧掌握（指数退避 + 熔断 + 孤儿引擎四重验证 fail-closed 守卫）。
3. **上游+补丁，不 fork**——ZCode 源码 clone 到 `upstream/`（不进仓库），`engine/patches/` 五个补丁构建时 `git apply`（reverse-check 幂等）；front-door 锚 zcode.cjs（16,068,989 B ±5%）进打包守卫。升级 = 重 clone + 重打补丁。
4. **W^X 工具链**——要执行的程序全部以 `lib*.so` 落 nativeLibraryDir、`files/bin` 建符号链接（termux 40 包 / 补丁版 bash / node 启动器 / mihomo / esbuild / 护栏 .so，共 228 个链接）；LD_LIBRARY_PATH 兜底依赖解析；multi-call 去重（coreutils 197→47.9MB 先例）。
5. **双护栏 + 如实披露**——file-guard 管文件（范围三档 + realpath 逐级解析符号链接），hardline 管命令（递归删整库 / 写块设备 / fork 炸弹 / 下载内容直灌 shell……**任何档位都不跑，用户同意也不跑**）。说明文字如实写「Bash 刻意绕过的写法挡不住」（docs/01 第 41 条：Bash 层是执行前检查，不是硬隔离——诚实比好看重要）。
6. **Rust 移植 + 录制回放**——rust-anything 管线：port.rs 纯 Rust + napi-rs 桥；cases.jsonl 内容指纹（map --check 漂移门禁）+ 46 组套件 + gate 12 项 + held-out 新鲜输入 + bench（offendingPath 快 6.4 倍）+ kill switch（`RUST_ANYTHING_UNIT_*=original` 随时回 JS）。
7. **一 APK 多形态**——UiScale 按窗口短边连续缩放（0.9–1.25）+ layoutFormFor 三分类（dock 左/底/内容限宽）：方屏/手机/折叠内外屏/平板/横屏/桌面窗口通吃；展开折叠不重建（configChanges）。
8. **手机级生命周期**——keepAlive 开关默认关 + 无任务 5 分钟闲停引擎（冷启 2–4s 拉回）；补丁 0003 三层空闲回收（智能体进程 30min 整棵含 MCP 子进程 / 会话常驻池 2·4·5min / 插件管理进程 10min），五个 env 可调，N5 真机实证回收精度到秒。
9. **心跳保活**——`:main` 线程每 20s 一次 https `generate_204` → uid 流量常新 → Hans 冻前查 importance=traffic → 挡冻（N5 五分钟冻解测试 IDLE-ALIVE 闭环；https 不是 http——cleartext 策略挡明文，真机实证）。
10. **模块系统 + 安全模式**——11 个模块三形态（bridge 起回环桥 4 / register 登记 MCP 3 / prepare 预置 4）+ 3 个真开关（browser/ssh/mihomo）+ 崩溃归因（boot journal——连崩两次进安全模式只起核心模块，App 侧横幅一键恢复）。

## 系谱

- **zai-org/ZCode**（Apache-2.0，v4.2.0 @ `82a618d4`）= **上游引擎**：服务端、智能体、CLI 与桌面界面。**QCode = ZCode 引擎（构建期打五补丁，不改源码树）+ 原生安卓壳**——壳用 Kotlin/Compose 照桌面版重写，经回环 HTTP/WS 连引擎。引擎是上游的，壳和工具链是 QCode 的。
- **涂鸦zcode 两线**（**TANGZHUO12**，MIT）= 安卓 ZCode 生态「本地派」的头部：方屏线 [`TANGZHUO12/zcode-P26`](https://github.com/TANGZHUO12/zcode-P26)（v1.3→v1.5.7，引擎 v4.0.0 + 补丁 0001/0002）与竖屏线 [`TANGZHUO12/zcode-android`](https://github.com/TANGZHUO12/zcode-android)（v1.3→1.6.2，补丁 0001/0003）。上游调研（docs/research/t1）实证：**本地派里只有涂鸦两线做到「原生界面 + 不 root + 不依赖开发者模式 + 真工具链」**；远控派（Zemote/ZGo/zcode-go）与 hbgdjb/Yhoanes/Leoid/zcodea 各有一头。
- **erhai 交接**（2026-12-08）= **血统入口**：erhai 设备带着方屏线的 zcode-P26 clone 交接进 master——本仓名 `zcode-P26`、LICENSE 版权人 TANGZHUO12、`zcode-p26-erhai.bundle` 都是这段的实物。QCode 从方屏线继续演化：1.2 两线合并 → 涂鸦zcode 品牌 → 原厂主题 → 全面 QCode 化 → v1.3–v1.7.1/v30。
- **DSH-Android**（jackwener，★1,184，MIT）= **进程范式与预编译产物的来源**：android-env.cjs（AT_SECURE 下 NODE_OPTIONS 恢复）、EngineInstaller、EngineRuntimeEnv（argv 组装）、boot-journal 安全模式、**hardline.cjs 的底本**（改编自它），以及 Node 24 / 补丁版 bash 的预编译产物。权限分区照「涂鸦版 DSH」的「设置 → 权限设置」（docs/01 第 9/38 条）。
- **qcode-lite**（姊妹项目）= **Rust 移植轨**：rpi 内核替掉 `:engine` 的 node 运行时（libzcode-rpi 51.5MB 解包），git/python/documents/browser/openviking 五个 MCP 改 cdylib Rust 插件，Chaquopy 栈整只移出。2026-12-16 从本仓 `qcode-lite` 分支拆成独立项目（applicationId `com.qcode.lite`，与 QCode 并装分离）。**主线 = node 引擎世代（本仓，v30 收官）；lite = Rust 引擎世代（独立仓）。**

## 功能详述

### 引擎与智能体

Node 24 引擎内嵌：libnode.so（78MB 解包，DSH-Android 预编译）+ engine.zip（约 2,580 文件 / 80MB 解包：agent zcode.cjs 15.3MB + server + vendor/pnpm + mihomo + documents + licenses + rust seam）。EngineInstaller 按 sha 版本化解压到 `files/engine/<sha>/`，孤儿守卫（四重验证 fail-closed）防残留。会话 → 智能体进程（zcode-cli）→ 空闲三层回收。启动性能：服务端就绪约 340ms；readyMs 测量走 `process.uptime()`；NODE_COMPILE_CACHE 重启加速。

### 文件访问范围（三档）

设置 → 权限 →「文件访问范围」：**仅 Download 文件夹**（默认）/ **整个存储**，先决权限是「所有文件访问」。file-guard.cjs（810 行）在智能体进程里做硬墙：读写/编辑/搜索工具走 Node 文件接口，按真实路径白名单（realpath 逐级解析符号链接）；Bash 命令是**执行前检查**——范围外路径直接拒绝并在对话里说明原因。说明文字如实披露：刻意绕过的写法挡不住（docs/01 第 41 条）。Python 侧用审计钩子同套实现；拦截日志 `files/logs/file-guard.log`；换范围要重启引擎。

### 命令底线（hardline）

hardline.cjs（760 行，改编自 DSH-Android，MIT）：递归删整个存储/工作区/Download、删引擎/密钥/凭据目录、往块设备写、格式化、重启、恢复出厂、fork 炸弹、把下载或解码的内容直接交给 shell……**任何权限档位下都不跑，用户同意也不跑**。上游的命令快照是 base64 + eval 定义函数的，所以底线把字面量解出来查内容。root 开关打开后，su 包装的命令剥前缀照检——提权不免检。

### Rust 护栏移植（rust-anything）

file-guard-rs（crate 3,047 行）+ hardline-rs（2,836 行）+ builtin-skills-rs：port.rs 纯 Rust + napi-rs 桥；NDK 28.2 交叉编译（aarch64-linux-android30 五件套 toolchain）→ llvm-strip → `libzcode-guard-{file,hardline}.so` 进 jniLibs（W^X）。验证链：cases.jsonl 内容指纹 + map --check 漂移门禁 + 46 组套件（16+20+3+7）+ gate 12 项 + held-out 新鲜输入 + mutate 变异验收 + bench（offendingPath 快 6.4 倍，port 本体 74 倍）。kill switch 随时回 JS；设备侧加载器 `ZCODE_NATIVE_DIR` 优先、回落 `.node`。

### 内置命令行（Termux 40 包）

`tools/fetch-termux-tools.py` 从 Termux 源拉 40 个 deb → 二进制改名 `lib*.so` 进 jniLibs（237 件）→ EngineInstaller 按 termux-links.json 在 `files/bin` 建 **228 个链接**：bash（补丁版）/git/rg/curl/wget/openssh（sshd/ssh-keygen/…）/adb/fastboot/htop/jq/tmux/strace/nano/coreutils（multi-call 去重 197→47.9MB）/e2fsprogs…系统 toybox 兜底；`LD_LIBRARY_PATH=nativeLibraryDir` 解析依赖。铁律：不引入 BusyBox。

### 在手机上编安卓 App

`zc init` → `zc build` → `zc install`（另 run/key/doctor/install-status）+ 单步 aapt2 / javac（ECJ）/ d8 / apksigner——借系统 Java 运行时 + 原生 aapt2，全部随包（build-tools.zip 30MB，android.jar 占 86%）。签名密钥首次启动生成（`files/signing`）；权限「安装自己编出来的 App」单独开关。范围：纯 Java 8 + XML 资源的工程（Kotlin/Compose/Gradle 不支持）；前端工具链（vite/vitest/tsc）走 pnpm + 原生包闸门（esbuild 钉 0.28.2 / rollup-wasm / TS 6.0.3）。

### 内置 Python（Chaquopy）

CPython 3.12 跑在独立 `:python` 进程：卡死、吃光内存都能直接杀，下次调用自动重启。`python_run` 工具：默认 60 秒 / 上限 300 秒 / 内存超 512MB 结束 / 输出各截 100KB。预装包：requests、PyYAML（自制 wheel）、openpyxl、python-dateutil、black、isort、pyflakes/pycodestyle/mccabe（flake8 三底层——flake8 本身要 multiprocessing，Chaquopy 没带）、Pillow（chaquopy 仓库原生编译）。文件读写同一套护栏（Python 侧审计钩子）。qcode-lite 轨已整只移出（Rust python 插件替代）。

### MCP 工具套件

智能体按 `~/.zcode/cli/config.json` 的登记把各 MCP 服务拉成子进程（登记幂等 + allowedTools 免确认清单 + 启动时遗留清扫）：

- **git 九件**：`git_init/status/diff/log/commit/branch/clone/pull/push`（push 每次确认）——Termux git 2.56 真身（isogit 补丁 12-10 退役）+ isomorphic-git bundle 兜底；凭据 `~/.zcode/git-credentials.json`（0600，护栏保护，不进日志不出现在工具返回里）。
- **read_document**：docx/xlsx/pptx/pdf/rtf/odt/epub + GBK/GB18030 的 txt/csv（安卓 Node 是 small ICU 不带 GB 解码 → 随包 47KB 映射表）；大文档先 `mode="outline"` 看结构再分页读；zip 炸弹上限/解析超时/返回字数上限。
- **ov_\* 十四件**：OpenViking 记忆库（HTTP MCP 代理成 stdio）——检索/读/写/改/删/规则/健康；`ov_forget` 不免确认；连接配置 `~/.zcode/openviking.json`（env `ZCODE_OV_*` 可覆盖，没配置时工具回一句人话）。
- **browser_\* 七件**：内置浏览器控制（见下节）。
- **python_run**：见上节。
- **mihomo_\* 九件**：version/proxies/select/rules/providers/connections/traffic/logs/config（config 重载要确认）——Clash RESTful API :9090 包成 stdio MCP。

### 内置浏览器

系统 WebView + browser-bridge（回环端口 + token，写进 statusFile）；设置 → 浏览器控制开关默认开。**截图/录屏是给用户用的**（面板工具条按钮，只截浏览器里的网页，存 Download/）；`browser_pdf` 是给模型的工具（整页转 PDF 按纸张分页，参数照 Chrome 打印框）。带界面的插件也在面板里实时显示（1.2 修过 iframe 0 高与 4096 贴图上限两处共用层）。

### mihomo 代理

Clash Meta 内核 v1.19.35（MetaCubeX 官方 release，`tools/fetch-mihomo.py` 钉版本 + sha256 lock）→ `libmihomo.so` 61MB 解包。模块开关**默认关**（按需拉——守护常驻几十 MB）；开了之后 mixed-port 7890 喂设置页的 HTTP 代理三项 + external-controller :9090 给 MCP。config.yaml 是通用模板（订阅自填，权威源在部署者手里）；地理库 Country.mmdb 7.3MB + geosite.dat 4.2MB 随包。tailnet/LAN 段 DIRECT 保护在模板 rules 里。

### sshd :8022 + ADB 自调试

**sshd 桥**：权限页开关（默认关）→ 引擎子进程起 sshd（libzcode-sshd-session.so，W^X）听 :8022；tailnet 直达，免密 = 电脑公钥进 authorized_keys。ssh-bridge 282 行（看门狗 + sftp 修复）也 Rust 化了。**ADB 自调试**：LADB 式无线自调试——adb server 常驻，首次在系统「无线调试」里配对一次；智能体自己 dumpsys/settings 看内存与电耗。

### 心跳保活 + 闲停

`:main` 的 hb-keepalive 线程每 20s 一次 https `generate_204`（https 不是 http——cleartext 策略挡明文，真机实证）→ uid 网络流量常新 → OPlus Hans 冻结器冻前查 importance=traffic → 挡冻。N5 五分钟冻解测试 IDLE-ALIVE 闭环。EngineService 另有 curl 子进程环作双保险。开关 `engine_heartbeat_keepalive` 默认开，Ready 时即时拉/停。闲停：keepAlive 默认关 + 无任务 5 分钟停引擎，任务进来自动拉回（setTaskRunning 双职责）。任务期持 PARTIAL_WAKE_LOCK（只占 CPU 不亮屏）。

### 配置备份

设置 → 常规 → 配置备份：**六存储快照**（EnginePrefs / UiPrefs 两本 SharedPreferences + setting.json / provider_config.json / cli/config.json 三件引擎侧 JSON + 模块配置）→ `files/backups/config-<时间戳>.json`。保存 / 恢复（停引擎 → 等退出 → 写回 → 界面 flow 重读 → 起引擎）/ 删除 / **导出 Download/QCode/**（MediaStore 写入，卸载幸存）/ **导入**（SAF 文件选择器，schemaVersion 校验）。

### 界面与主题

dock 六项：新建任务 / 工作流 / 插件市场 / 项目列表 / 设置 / 个人中心；项目列表页顶条两下拉 + 三标签（对话 / 预览 / 文件）。**六套主题**：跟随系统（深=Terminal、浅=OmLight）/ Omarchy / Gruvbox / Terminal / OmLight / Eink——Skin 枚举内部有八个值（Zai/Tokyo/QWatermark 不在选择器里）。**28 个像素风图标**（`tools/gen-pixel-icons.py` 从素材生成，16×16 网格 omarchy 色板；Eink/Terminal 走 pixelVector 免 tint；Eink 动画默认关——墨水屏拖影）。对话里的表格用自研组件（列宽按内容算、放不下先换行）。输入框保留输入法组合区（中文输入修复）。

### 插件系统

插件市场页 + 带界面插件（iframe 面板实时显示）+ 插件管理独立进程（只在装/卸/查插件时用，10 分钟空闲回收——它一个就占约 200MB）。

### 技能与更新

**内置技能 12 份**（`engine/skills/`，装完即有默认开启）：QCode 使用引导 / adb / android-build / android-cli / documents / git / mihomo / npm-packages / openviking / python-run / qcode-browser / sshd——双副本同步（引擎源 → 已安装副本，内容不同才重写，不用重启引擎）。**检查更新**：设置 → 常规最底下（清单在腾讯云 COS，比内部版本号）→ 下载（边下边算 sha256，校验通过才留）→ 系统安装器（用户点「安装」，覆盖安装不丢数据）。

### 长任务与通知

任务从「在跑」变「都结束了」发系统通知（锁屏可见，独立通道）；任务通知/通知声音两个开关；登录完成通知跟随任务开关。

## 差异与优劣势

| 维度 | QCode 主线 | 对照 |
|---|---|---|
| 引擎 | **node 引擎**（libnode 78MB + engine.zip） | 上游桌面：同引擎不同壳；lite 轨：rpi Rust 内核 |
| 界面 | **原生 Compose**（非 WebView） | 远控派（Zemote/ZGo）：手机操控桌面；本地派其余：引擎基线普遍停在 v4.0.0 |
| 工具执行 | **W^X lib\*.so 全家桶**（228 链接 + 编安卓工具链） | 涂鸦两线已有真工具链；QCode 加了 sshd / ADB 自调试 / 护栏 |
| 护栏 | **双护栏 + Rust 录制回放**（JS 1,570 行 + crate ~5,900 行） | 桌面 ZCode 无此层；t1 调研评「本地派工程深度第一」 |
| 保活 | **心跳挡 Hans 冻**（国产 ROM 特化） | 桌面没有这问题；DSH 的 RomKeepAlive 是厂商跳转页 |
| 生命周期 | **三层空闲回收 + 闲停**（N5 实证到秒） | 桌面常驻无所谓 |

**优势**：① 真·本地（模型直连 API，不装服务器）② 不 root 不 Termux（系统 App 形态，W^X 全过）③ 手机上编安卓 App ④ 护栏是**验证过的**（录制回放 + 46 套件 + gate + held-out + mutate，不是裸正则）⑤ 国产 ROM 真机打磨（Hans 冻解 / 无线自调试 / sshd tailnet 遥控 / 配置备份）⑥ 文档密度（docs/01–08 + 2,100 行编年史 + 上游/生态调研）。

**劣势/代价**：① APK 178MB（node+mihomo+build-tools+chaquopy 全带；裁剪菜单 T1–T7 约 −45MB 未做——build-tools 按需是现成方案）② 冷启动 2–4s（引擎按需拉）③ 仅 arm64 + Android 10+ ④ 护栏对 Bash 刻意绕过不是硬墙（如实披露）⑤ 构建链依赖私有工具（rust-anything CLI / NDK 28.2 / Chaquopy Python 3.12）⑥ 中文优先（英文文档后补）。

**vs qcode-lite**：主线 = 成熟稳定面（node 引擎全兼容 + v30 收官）；lite = 极小体积 / 快冷启（Rust 内核）但插件重写面还在演进。

## 使用说明

### 安装与授权

Release 的 APK 侧载（debug 签名，arm64，Android 10+）。首次：设置 → 权限 → 开「所有文件访问」→ 选文件访问范围（默认仅 Download）。

### 模型

设置 → 模型供应商：OpenAI 兼容端点直连（本地网关或厂商 API）。也可用 env 预置本地模型（qwen-provider 模块）：`ZCODE_QWEN_BASE_URL` / `ZCODE_QWEN_API_KEY` / `ZCODE_QWEN_MODEL`——BASE_URL 没设就不预置（设置页自加）。

### 给模型的工具

git 九件（push 要确认）/ read_document（大文档先 outline）/ ov_\* 十四件（OpenViking 连接在 `~/.zcode/openviking.json` 或 env `ZCODE_OV_*`）/ browser 七件（截图录屏是用户按钮）/ python_run / mihomo 九件（代理开关默认关）。

### 远程与调试

sshd :8022（权限页开关 + 公钥免密）；ADB 自调试（首次无线调试配对一次）。

### 备份

设置 → 常规 → 保存 / 恢复 / 删除 / 导出 Download/QCode/（卸载幸存）/ 导入（SAF）。**导出的快照含 provider API key——导出文件等于钥匙。**

### 界面截图

P26 尺寸（1440×1440）模拟器上拍的（测试用模拟模型）。浅色：

| 新建任务 | 项目列表 | 设置 |
|---|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="新建任务" width="260"> | <img src="docs/screenshots/p26-projects.png" alt="项目列表" width="260"> | <img src="docs/screenshots/p26-settings.png" alt="设置" width="260"> |
| **插件市场** | **工作流** | **个人中心** |
| <img src="docs/screenshots/p26-market.png" alt="插件市场" width="260"> | <img src="docs/screenshots/p26-workflows.png" alt="工作流" width="260"> | <img src="docs/screenshots/p26-account.png" alt="个人中心" width="260"> |

**同一个 APK**，Q25 尺寸（720×720）和 P26 尺寸下各是哪一档：

| P26 尺寸（放大一成的那一档） | Q25 尺寸（基准那一档） |
|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="P26 尺寸" width="300"> | <img src="docs/screenshots/q25-newtask.png" alt="Q25 尺寸" width="300"> |

## 从源码构建

```bash
source tools/env.sh                # 按 uname 自动分 macOS/Linux 两套路径
git clone https://github.com/zai-org/ZCode upstream/ZCode
cd upstream/ZCode && git checkout 82a618d43999 && cd -
# 上游源码不进仓库（.gitignore 排除）；engine/patches/ 五个补丁构建时自动 git apply

tools/dev-cycle.sh                 # 全量：patch-bash → esbuild 核对 → build-guard-so（rust .so）
                                   #   → build-engine（engine.zip）→ rust-gate（46 套件 + map --check + 打包守卫）
                                   #   → gradle assembleDebug → 装机 → 等引擎就绪
tools/dev-cycle.sh --no-engine     # 只改了安卓代码时
tools/rust-gate.sh --fast          # 跳打包守卫
```

**clean 重建必须两次调用**：`gradlew :app:clean` 与 `:app:assembleDebug` 分开跑——chaquopy 的 configuration-time 钩子把 proguard 规则写到 `build/python/`，单次调用里 clean（执行期）会把配置期刚写的文件 wipe 掉，R8 报「Supplied proguard configuration does not exist」；再跑一次 assemble 即愈。

依赖：JDK 21 / Android SDK + **NDK 28.2.13676358**（build-guard-so 交叉编译）/ cargo + `rustup target add aarch64-linux-android30` + **rust-anything CLI**（门禁）/ Node 24 / Python 3.12（`ZCODE_BUILD_PYTHON`）。环境表与细节见 [docs/03](docs/03-构建与安装.md)。

### 目录结构

```
zcode-P26/
├── README.md / README.en.md       ← 本文件（中/英）
├── LICENSE                        ← MIT
├── docs/                          ← 01 决策 / 02 架构 / 03 构建 / 04 进度日志 / 05 计划 / 06 工具链 / 07 版本志 / 08 说明大纲
├── upstream/ZCode/                ← 上游源码（不进仓库，构建前自己 clone）
├── engine/                        ← 引擎入口、预载、打包；patches/ 五补丁；rust/ 护栏移植；skills/ 内置技能
├── android/                       ← 安卓工程（Compose 壳 + 引擎服务 + 心跳）
├── prebuilts/                     ← 原生库（libnode/libmihomo/esbuild/termux 工具链/护栏 .so）+ build-tools
├── 素材/                          ← 图标素材与生成脚本（raw/ 与字体原件不进仓库）
├── dist/                          ← 产出的 APK（不进仓库）
└── tools/                         ← dev-cycle / rust-gate / build-guard-so / fetch-* / test-*
```

### 加工具前的三条铁律

在这台手机上跑外部程序有三条实测出来的规矩，违反任何一条，表现都是「命令没有输出、会话突然结束」：

1. **不能执行 App 数据目录里的程序**（`Permission denied`，退出码 126）。要执行的程序必须以 `lib*.so` 打进 APK（落 nativeLibraryDir），再在 `files/bin` 里建链接。只被读取的内容（jar、脚本、数据）放数据目录没问题。
2. **自带的 bash 必须是打过补丁的**（`tools/patch-bash.py`，出包时自动核对）。Alpine 的 bash-static（musl 静态链接）判断「文件能不能执行」时调 `faccessat2`，安卓对 App 的系统调用过滤直接把 bash 杀掉——这就是「裸命令静默中断」的真正原因。新增任何 musl 静态程序都要先在 App 自己的进程里按 docs/02 的对照实验测一遍。
3. **不要再引入 BusyBox**：它在这个环境下跑不起来，还会连累整条命令会话。

完整表格与自查办法见 [docs/02](docs/02-架构设计.md) 开头的「三条铁律」。

## 风险提示

- **debug 签名**：Release APK 是 debug 构建（正式签名钥匙全盘没有的定案，docs/04）。同一把钥匙覆盖安装不丢数据；**换钥匙或降级要卸载重装（丢数据）**。
- **护栏不是内核墙**：5.10 内核无 Landlock——file-guard 的硬墙只在智能体进程的 Node 文件接口层；**Bash 是执行前检查，刻意绕过的写法挡不住**（命令底线兜灾难类，不兜蓄意绕过）；root 开关打开后 su 包装的命令剥前缀照检。
- **保活的代价**：心跳每 20s 一次网络（radio 唤醒）；keepAlive 开着 = 引擎常驻（内存）；Hans 冻解只在 OPlus/ColorOS 上实证过，别家 ROM 行为未知。
- **W^X 脆弱面**：`files/bin` 链接指向 nativeLibraryDir——覆盖安装后旧目录被删会断链（1.2/1.3 修过两次）；新增 musl 静态程序必须先进 App 进程实测。
- **模块/引擎面**：安全模式 = 连崩两次的降级态（横幅一键恢复）；引擎目录按 sha 版本化，残留靠孤儿守卫清理。
- **构建面**：rust-gate 不过不出包（录制指纹漂移会拦）；Chaquopy 要同大版本 Python 3.12；clean 重建两次调用；增量打包可能留孤儿洞（体积异常先做 gap 探针——v30 实测 21.19MB）。
- **隐私面**：openviking.json / git-credentials.json / mihomo.json 都在 App 私有目录（不进日志、不出现在工具返回里）；**配置备份导出的快照含 provider API key——导出文件等于钥匙**，网盘/Download 里的副本自管。

## 版本史

- **1.2 → 1.5.2**：界面重做（dock + 原厂主题）、一 APK 多形态、裸命令修复（bash 补丁 + toybox）、在手机上编安卓 App、内置 Python / pnpm / git / read_document、命令底线、前端工具链——详见 [docs/07-版本志.md](docs/07-版本志.md)。
- **1.6**（2026-12-09~12）：定名 QCode、全面 QCode 化（探针身份 / MCP 工具名 zcode_\*→qcode_\* / 技能目录改名）、28 像素图标、Eink 动画默认关、ADB 多设备与远程装机链、模块化与安全模式、ssh-bridge 看门狗。
- **1.7.0**（2026-12-12~14）：LuxiInfer NPU 集成时代（v4–v17 七层 bug 修复链）→ 拍板 revert 回 mihomo 集成版（v24，200.5MB）。
- **1.7.1 / v30**（2026-12-15，主线最后版本）：rust-anything 护栏化（NDK 交叉编译 .so 进 APK + rust-gate 12 项 + 录制回放）、OPlus Hans 冻解心跳保活（N5 五分钟冻解闭环）、配置备份（六存储快照 + 导出/导入）、终端风像素图标、设置文案规范化、速度/电耗/内存终审（readyMs 测量修复 + keepAlive 默认关 + 三层空闲回收实证）。全量编年史见 [docs/04-进度日志.md](docs/04-进度日志.md)。

## 致谢

### 涂鸦zcode 作者：TANGZHUO12

两条线的奠基人——方屏线 [`TANGZHUO12/zcode-P26`](https://github.com/TANGZHUO12/zcode-P26)（MIT，v1.3→v1.5.7）与竖屏线 [`TANGZHUO12/zcode-android`](https://github.com/TANGZHUO12/zcode-android)（MIT，v1.3→1.6.2）。安卓 ZCode 生态的本地派里，**只有涂鸦两线做到「原生界面 + 不 root + 不依赖开发者模式 + 真工具链」**（上游调研实证）；补丁 0001 toolset-order / 0002 git-snapshot / 0003 idle-reclaim 的源头；**QCode 的血统入口**——erhai 设备带着方屏线 clone 交接进 master，本仓名 zcode-P26、LICENSE 版权人 TANGZHUO12 都是这段的实物。涂鸦皮肤一代（LibTV 图标 / 站酷字体 / 马克笔高亮）是这个项目的视觉原点。

### AIMI_Lab

方向与拍板、真机设备史（Q25 / P26 / N5 / AINOTE / Thor）、分发、docs/01 的 56 条决策语料——一路的产品决策与设备侧。

### 上游与第三方

- **zai-org/ZCode**（Apache-2.0）：上游引擎——服务端、智能体、CLI 与桌面界面的全部底子；中文语言包与 lucide 图标库。
- **jackwener/DSH-Android**（★1,184，MIT）：安卓进程范式（android-env / EngineInstaller / EngineRuntimeEnv / boot-journal 安全模式）+ hardline.cjs 底本 + Node 24 / 补丁版 bash 预编译产物。
- **MetaCubeX/mihomo**（GPL-3.0）：Clash Meta 代理内核（官方 release v1.19.35 未改动）。
- **Chaquopy**（MIT）：安卓上的 CPython 3.12。
- **Termux 社区**：40 个命令行组件的预编译包。
- **Alpine**：bash-static 底本（GPL-3.0-or-later）。
- **安卓 SDK 生态**：aapt2 及 abseil/protobuf/fmt/libpng/expat/libc++ 依赖链、ECJ / d8 / apksigner。
- **站酷庆科黄油体**（SIL OFL 1.1）+ **LibTV / Seedream 5.5**（涂鸦图标原图）。
- **rust-anything**：护栏 Rust 化的录制回放 / gate / bench / mutate 管线。

### 来源与许可

本项目自己的代码采用 **MIT**（[LICENSE](LICENSE)）。带着的第三方部分各有各的许可证：

| 部分 | 来源 | 许可证 |
|---|---|---|
| 引擎运行时（Node 24 安卓原生库等）、ripgrep | DSH-Android 的预编译产物 | Node.js 许可 / Apache-2.0 |
| bash 5.2.15 | Alpine `bash-static`（经 DSH-Android 带入）；**本项目打了一处二进制补丁**（`tools/patch-bash.py`） | GPL-3.0-or-later |
| 命令行工具 | Termux 软件源 40 包（`tools/fetch-termux-tools.py`）+ 系统 toybox | 各自的许可证 |
| mihomo 代理内核 | MetaCubeX/mihomo release `mihomo-android-arm64-v8a` v1.19.35（钉版本 + sha lock） | GPL-3.0 |
| 内置 Python | Chaquopy CPython 3.12 + pip 包（requests/PyYAML/openpyxl/dateutil/black/isort/pyflakes/pycodestyle/mccabe/Pillow） | 各自的许可证 |
| aapt2 及共享库 | Termux 软件源预编译包（`tools/fetch-build-tools.py`，锁在 termux.lock.json）；**本项目改过**：依赖名原地改写，libc++ 改名 libzcxx.so | Apache-2.0 / BSD-3-Clause / MIT / libpng |
| ECJ、d8、apksigner、android.jar | Termux `ecj` 包；安卓 SDK build-tools 与 platforms | EPL-2.0 / BSD-3-Clause / Apache-2.0 / 安卓 SDK 许可 |
| 智能体、服务端；界面照桌面版用 Kotlin 重写 | zai-org/ZCode v4.2.0（`82a618d4`；改动走 `engine/patches/` 五补丁） | Apache-2.0 |
| 界面文案、图标 | ZCode 中文语言包；lucide | Apache-2.0；ISC |
| 涂鸦图标原图 | LibTV（Seedream 5.5）按文字生成 | 本项目素材 |
| 手写体 | 站酷庆科黄油体 | SIL OFL 1.1 |
| 护栏 Rust 移植 | 本项目（rust-anything 管线，NDK 交叉编译） | MIT |

**GPL-3.0 组件的对应源码**：bash 5.2.15 = Alpine aports 的 bash-static 5.2.15 源码 + 本仓 `tools/patch-bash.py`（只改一条指令 4 个字节的补丁，原版和补丁版指纹都记在脚本里，`tools/test-bash-patch.cjs` 出包前核对）；mihomo = MetaCubeX 官方 release **未改动**（版本 + sha256 lock 即对应源码指向）。完整第三方清单见 [docs/licenses/第三方程序.md](docs/licenses/第三方程序.md)。

## 文档

- [docs/01-决策与对齐.md](docs/01-决策与对齐.md)：56 条已定需求（P26 时期、Q25 时期、合并之后）
- [docs/02-架构设计.md](docs/02-架构设计.md)：进程模型、界面结构、皮肤、引擎、数据层、设置页、三条铁律
- [docs/03-构建与安装.md](docs/03-构建与安装.md)：环境、构建、装机、调试、模拟器、Rust 门禁
- [docs/04-进度日志.md](docs/04-进度日志.md)：全量编年史（到 v30）
- [docs/05-下一步工作计划.md](docs/05-下一步工作计划.md)：升级节奏、社区调研结论、阶段计划
- [docs/06-工具链.md](docs/06-工具链.md)：工具链关系 + 六角度深调 + 缺口总表 + 优雅解法总表
- [docs/07-版本志.md](docs/07-版本志.md)：1.2 → 1.5.2 的完整版本说明
- [docs/08-GITHUB-说明大纲.md](docs/08-GITHUB-说明大纲.md)：本文件的中英写作大纲
- docs/协议/ · docs/design/ · docs/research/：客户端协议规范、界面清单、调研（t1–t5 六角度 + r6–r8 全社区）
- [tools/desktop-skin/](tools/desktop-skin/)：桌面版皮肤注入壳（三套皮肤，装进桌面 ZCode）