# QCode

> **在手机上本地运行的智能体引擎**：服务端和智能体跑在 App 自己的进程里（Node 24），界面是原生安卓程序（Kotlin / Jetpack Compose）。不 root，不用 Termux / proot，不拿 WebView 承载界面，模型直连各厂商 API。

- **1.7.1**（tag `v30`，主线最后版本）· `com.qcode.zcode` · **MIT**（[LICENSE](LICENSE)，© 2026 TANGZHUO12）
- 安装包：[Release v30](https://github.com/zealotq/qcode/releases/tag/v30)（APK 附件，debug 签名，arm64 / Android 10+）
- English: [README.en.md](README.en.md) · 架构 [docs/02](docs/02-架构设计.md) · 构建 [docs/03](docs/03-构建与安装.md)

## 初衷

起点是两台手机：Zinwa **Q25**（720×720）与 Xelex **P26**（1440×1440）——3.5 英寸方形屏、实体全键盘、Android 14。问题是：这种「能打电话的开发机」上能不能跑一个完整的智能体？三个不——**不连远端桌面**（远控派）、**不套 WebView**、**不装 Termux/proot**：服务端和智能体跑在 App 自己的进程里，界面原生，模型直连厂商 API。

再往前一步——**手机即开发机**：智能体自己在这台手机上把安卓工程从源码编成 APK 并装上（不装 JDK），2026-12-05 Q25 真机实测全通过。

约束都是真机踩出来的：**W^X**（App 只许执行 nativeLibraryDir 里的二进制，一切工具做成 `lib*.so`）；**5.10 内核没有 Landlock**（护栏只能建在 Node 文件接口层）；**musl 静态 bash 被 faccessat2 过滤当场杀掉**（4 字节补丁）；**OPlus Hans 冻结器**切后台冻掉整棵进程树（`:main` 心跳线程对策）。血统见[系谱](#系谱)。

## 设计思路

1. **三进程**——`:main`（Compose 壳 + 引擎管理）/ `:engine`（Node 24 服务端 + 智能体）/ `:python`（Chaquopy 独立进程：卡死能杀、崩溃不连累界面）。
2. **文件交接**——两进程只靠 statusFile（host/port/token）与 last-exit.txt 通信；重启完全由壳侧掌握（退避 + 熔断 + 孤儿引擎四重验证 fail-closed 守卫）。
3. **上游+补丁，不 fork**——ZCode 源码 clone 到 `upstream/`（不进仓库），`engine/patches/` 五补丁构建时 `git apply`（幂等）；front-door 锚 zcode.cjs 体积进打包守卫。升级 = 重 clone + 重打补丁。
4. **W^X 工具链**——要执行的程序全部以 `lib*.so` 落 nativeLibraryDir、`files/bin` 建 228 个符号链接；LD_LIBRARY_PATH 兜底依赖。
5. **双护栏 + 如实披露**——file-guard 管文件（三档范围 + realpath 逐级解析符号链接），hardline 管命令底线（递归删库 / 写块设备 / fork 炸弹 / 下载内容直灌 shell……**任何档位都不跑，用户同意也不跑**）。说明文字如实写「Bash 刻意绕过的写法挡不住」（docs/01 第 41 条——Bash 层是执行前检查，不是硬隔离）。
6. **Rust 移植 + 录制回放**——rust-anything 管线：port.rs 纯 Rust + napi 桥；cases.jsonl 内容指纹（漂移门禁）+ 46 组套件 + gate 12 项 + held-out + mutate 变异验收 + bench（offendingPath 快 6.4 倍）+ kill switch 随时回 JS。
7. **一 APK 多形态**——UiScale 按窗口短边连续缩放 + 布局三分类：方屏/手机/折叠/平板/横屏/桌面窗口通吃；展开折叠不重建。
8. **手机级生命周期**——keepAlive 默认关 + 无任务 5 分钟闲停（冷启 2–4s 拉回）；三层空闲回收（智能体 30min 整棵含 MCP 子进程 / 会话池 5min / 插件进程 10min），N5 实证到秒。
9. **心跳保活**——`:main` 线程每 20s 一次 https `generate_204` → uid 流量常新 → Hans 冻前查 importance → 挡冻（N5 五分钟冻解测试 IDLE-ALIVE 闭环）。
10. **模块系统 + 安全模式**——11 模块三形态（桥 4 / 登记 3 / 预置 4）+ 3 个真开关（browser/ssh/mihomo）+ 崩溃归因（连崩两次进安全模式只起核心，横幅一键恢复）。

## 系谱

- **zai-org/ZCode**（Apache-2.0，v4.2.0 @ `82a618d4`）= 上游引擎。**QCode = ZCode 引擎（构建期打五补丁）+ 原生安卓壳**——引擎是上游的，壳和工具链是 QCode 的。
- **涂鸦zcode 两线**（**TANGZHUO12**，MIT）= 安卓 ZCode「本地派」头部：方屏线 [`zcode-P26`](https://github.com/TANGZHUO12/zcode-P26)（v1.3→v1.5.7）+ 竖屏线 [`zcode-android`](https://github.com/TANGZHUO12/zcode-android)（v1.3→1.6.2）。调研实证：**本地派里只有涂鸦两线做到「原生界面 + 不 root + 不依赖开发者模式 + 真工具链」**——工具链是两线自带的，不走 Termux（竖屏线的 git 2.56 都是 `build-git.py` 自编的）。
- **erhai 交接**（2026-12-08）= 血统入口：erhai 设备带着方屏线 clone 交接进 master——本仓名 `zcode-P26`、LICENSE 版权人 TANGZHUO12、erhai.bundle 都是这段的实物。QCode 从方屏线继续演化：1.2 两线合并 → 涂鸦zcode 品牌 → 原厂主题 → 全面 QCode 化 → v30。**继承涂鸦的血统，走不同的方向——控制系 agent**：涂鸦两线把手机变成开发机（工具链自带）；QCode 把手机交给智能体控制——护栏让它放心走（文件三档 + 命令底线 + Rust 录制回放）、sshd/ADB 自调试让它自己上手、浏览器控制与 mihomo 代理让它自己上网、心跳保活与三层回收让它在国产 ROM 上活着；工具链也换成直接用 Termux 40 包重打包（228 链接，不再自编）。
- **DSH-Android**（jackwener，★1,184，MIT）= 进程范式与预编译产物来源（android-env / EngineInstaller / boot-journal 安全模式 / **hardline 底本** / Node+bash 预编译）。权限分区照「涂鸦版 DSH」。
- **qcode-lite**（姊妹项目）= Rust 移植轨：rpi 内核替 node 引擎、五个 MCP 改 cdylib 插件、Chaquopy 移出。2026-12-16 拆成独立仓（`com.qcode.lite`，与 QCode 并装）。**主线 = node 引擎世代（本仓）；lite = Rust 引擎世代。**

## 功能

### 引擎与护栏

- **引擎与智能体**——libnode.so（78MB）+ engine.zip（~2,580 文件）按 sha 版本化装进 `files/engine/<sha>/`，孤儿守卫防残留。服务端就绪 ~340ms；NODE_COMPILE_CACHE 重启加速；会话 → 智能体进程（zcode-cli）→ 空闲三层回收。
- **文件访问范围**——仅 Download（默认）/ 整个存储两档。file-guard.cjs（810 行）在智能体进程里做硬墙（真实路径白名单，realpath 逐级解析符号链接）；Bash 命令是执行前检查——范围外路径直接拒绝并说明原因；Python 侧审计钩子同套；拦截落 `file-guard.log`。
- **命令底线**——hardline.cjs（760 行，改编自 DSH-Android）：灾难命令白名单外**任何档位不跑，用户同意也不跑**；上游快照是 base64+eval 的，底线解出字面量查内容；root 开关下 su 剥前缀照检。
- **Rust 护栏移植**——file-guard-rs（3,047 行 crate）+ hardline-rs（2,836 行）+ builtin-skills-rs：NDK 28.2 交叉编译成 `libzcode-guard-*.so` 进 APK。验证链 = 内容指纹 + map --check 漂移门禁 + 46 套件 + gate 12 项 + held-out + mutate + bench；kill switch 随时回 JS。
- **内置命令行**——Termux 40 包（bash 补丁版/git/rg/curl/openssh+sshd/adb/fastboot/htop/jq/tmux/strace/nano/coreutils…）改名 `lib*.so` 进 jniLibs，`files/bin` 228 链接——涂鸦两线时代工具链自编，QCode 直接用 Termux 包重打包；系统 toybox 兜底；不引入 BusyBox。
- **在手机上编安卓 App**——`zc init/build/install` + aapt2/javac(ECJ)/d8/apksigner 随包（30MB）；签名密钥首启生成；「安装自己编出来的 App」单独权限。范围：纯 Java 8 + XML 工程；前端工具（vite/vitest/tsc）走 pnpm + 原生包闸门。
- **内置 Python**——Chaquopy CPython 3.12 独立 `:python` 进程（60s 默认/300s 上限/512MB 杀）。预装 requests/PyYAML/openpyxl/dateutil/black/isort/pyflakes/pycodestyle/mccabe/Pillow。

### 工具与模块

- **MCP 套件**——git 九件（push 每次确认；Termux git 2.56 真身 + isogit 兜底；凭据 0600 护栏保护）/ read_document（docx/xlsx/pptx/pdf/rtf/odt/epub + GBK 表 47KB；先 outline 后分页；zip 炸弹与超时上限）/ ov_\* 十四件（OpenViking 记忆库，连接 env 或文件，没配置回一句人话）/ browser 七件 / python_run / mihomo 九件。登记幂等 + 免确认清单 + 启动遗留清扫。
- **内置浏览器**——系统 WebView + 回环桥（端口/token 进 statusFile）。截图/录屏是**给用户**的（面板按钮，只截浏览器网页，存 Download/）；`browser_pdf` 是给模型的工具（整页转 PDF 按纸张分页）。
- **mihomo 代理**——Clash Meta 内核 v1.19.35（官方 release 钉 sha lock）；开关默认关（按需拉）；mixed-port 7890 喂设置页 HTTP 代理三项 + Clash API :9090 给 MCP；config.yaml 通用模板（订阅自填），地理库 mmdb/dat 随包。
- **sshd + ADB 自调试**——权限页开关起 sshd :8022（tailnet 直达，公钥免密）；LADB 式无线自调试（配对一次，智能体自己 dumpsys/settings 看内存电耗）。

### 保活与数据

- **心跳保活 + 闲停**——`:main` 线程 20s 一次 https generate_204 挡 Hans 冻结（N5 冻解闭环）；EngineService curl 环双保险；keepAlive 默认关 + 5 分钟闲停；任务期 PARTIAL_WAKE_LOCK（只占 CPU 不亮屏）。
- **配置备份**——六存储快照（两本 SharedPreferences + 四件引擎侧 JSON）→ `files/backups/`；保存/恢复（停引擎→写回→起引擎）/删除/**导出 Download/QCode/**（MediaStore，卸载幸存）/导入（SAF + schemaVersion 校验）。**导出文件含 provider API key——等于钥匙。**

### 界面

- **布局与项目**——dock 六项（新建任务/工作流/插件市场/项目列表/设置/个人中心）；项目列表页顶条两下拉 + 三标签（对话/预览/文件）；文件树 Treemapping；项目管理 + 归档管理。
- **主题与图标**——**六套主题**：跟随系统（深=Terminal、浅=OmLight）/ Omarchy / Gruvbox / Terminal / OmLight / Eink；Skin 枚举内部 8 值分派（Zai/Tokyo/QWatermark 不在选择器）。**28 个像素风图标**（`tools/gen-pixel-icons.py` 从素材生成：16×16 网格 omarchy 色板；**Terminal 与 Eink 主题走像素分派免 tint**——终端风主题的图标全部改成 eink 像素风是 1.7.1 的改进）；Eink 动画默认关（墨水屏拖影）。界面字号 12–20px 可调。
- **代码预览**——**10 套代码主题**（GitHub / Vitesse / Minimal / 高对比 × 深浅 + Catppuccin Latte/Mocha）+ 代码字号 + 长行换行开关；对话表格自研组件（列宽按内容、先换行再横滚）；输入框保留输入法组合区（中文修复）。
- **会话与输入**——会话分叉/编辑/重试（上游 ZCode 能力照单保留）；斜杠命令；提及与触发符（打分选候选）；草稿文本模型；附件元信息；输入框工具条：收起档位、思考档位进度、上下文用量。
- **工作流**——保存的工作流（创建/运行/运行增量合并）；定时自动化按 docs/01 第 47 条整体不做（引擎没有派发器，锁屏保准点要耗电），只留工作流。
- **设置体系**——17 分区（顶条横滚 + 搜索：名称顺序子序列匹配）+ 面包屑；模型供应商设置页（列表分组/表单校验/套餐额度/用量卡）；命令、钩子、子智能体、MCP 四个管理表单；使用统计；权限分区照涂鸦版 DSH。
- **插件**——插件市场 + 带界面插件（iframe 面板实时显示）+ 插件管理独立进程（10 分钟空闲回收——它一个就 ~200MB）。
- **技能与更新**——内置技能 12 份（使用引导/adb/android-build/android-cli/documents/git/mihomo/npm-packages/openviking/python-run/qcode-browser/sshd；双副本同步不用重启）；检查更新（COS 清单比内部版本号 → 边下边算 sha256 → 系统安装器覆盖装不丢数据）；长任务结束系统通知（锁屏可见）+ 任务通知/声音开关。

## 差异与优劣势

| 维度 | QCode 主线 | 对照 |
|---|---|---|
| 引擎 | node 引擎（libnode 78MB + engine.zip） | 上游桌面：同引擎不同壳；lite 轨：rpi Rust 内核 |
| 界面 | 原生 Compose（非 WebView） | 远控派：手机操控桌面；本地派其余：引擎基线停在 v4.0.0 |
| 工具执行 | W^X lib\*.so 全家桶（228 链接 + 编安卓工具链） | 涂鸦两线已有真工具链；QCode 加 sshd/ADB 自调试/护栏 |
| 护栏 | 双护栏 + Rust 录制回放（JS 1,570 行 + crate ~5,900 行） | 桌面 ZCode 无此层；t1 评「本地派工程深度第一」 |
| 保活 | 心跳挡 Hans 冻（国产 ROM 特化） | 桌面没这问题；DSH 的 RomKeepAlive 是厂商跳转页 |
| 生命周期 | 三层空闲回收 + 闲停（N5 实证到秒） | 桌面常驻无所谓 |

**优势**（每条 = 主张 + 为什么重要）：

1. **真·本地**——模型直连厂商 API，手机就是服务器：不装任何东西、不租任何机器，飞行模式 + 自带网络就能干活；数据（会话/凭据/配置）全在 App 私有目录。
2. **不 root 不 Termux**——系统 App 形态，W^X 全过（228 个 lib\*.so 链接 + 补丁版 bash + 机上工具链）：没有 root 机的厂商杀后台、没有 Termux 的电池优化豁免问题，普通手机装上就用。
3. **手机上编安卓 App**——智能体自己 `zc build` 出 APK 再 `zc install`：手机即开发机，模型改的代码当场编当场装当场验——这是生态里独一份的闭环（涂鸦两线有工具链，QCode 把它和智能体、护栏接成了自举环）。
4. **护栏是验证过的，不是裸正则**——1,570 行 JS 护栏移植 Rust 后每条行为有录制回放门禁钉住（内容指纹 + 46 套件 + held-out + mutate 变异验收）：改原版代码指纹漂移就拦下不出包，kill switch 随时回 JS——**安全层自己也有回归网**。
5. **国产 ROM 真机打磨**——Hans 冻结器冻解（心跳挡冻，N5 五分钟实证）、LADB 式无线自调试、sshd tailnet 遥控、三层空闲回收 + 闲停、配置备份导出：都是在 ColorOS 真机上一个个踩出来的对策，不是桌面移植。
6. **文档密度**——docs/01–08（56 条决策语料 / 架构 / 构建 / 2,100 行编年史 / 版本志 / 工具链 / 大纲）+ 上游与生态调研（t1–t5、r6–r8）：每个「为什么这么做」都有出处。

**劣势**：① APK 178MB（node+mihomo+build-tools+chaquopy 全带；裁剪菜单 T1–T7 ≈ −45MB 未做）② 冷启 2–4s（引擎按需拉）③ 仅 arm64 + Android 10+ ④ 护栏对 Bash 刻意绕过非硬墙（如实披露）⑤ 构建链要私有工具（rust-anything CLI / NDK 28.2 / Python 3.12）⑥ 中文优先。

**vs qcode-lite**：主线 = 成熟稳定面（node 引擎全兼容 + v30 收官）；lite = 极小体积/快冷启，插件重写面在演进。

## 使用

- **安装**：Release APK 侧载 → 设置 → 权限 →「所有文件访问」→ 选范围（默认仅 Download）。
- **模型**：设置 → 模型供应商（OpenAI 兼容端点直连）；或 env 预置本地模型：`ZCODE_QWEN_BASE_URL / API_KEY / MODEL`（BASE_URL 没设就跳过预置）。
- **OpenViking**：`~/.zcode/openviking.json` 或 env `ZCODE_OV_*`（没配置时工具回一句人话）。
- **远程**：sshd :8022（权限页开关 + 公钥免密）；ADB 自调试（首次无线调试配对）。
- **备份**：设置 → 常规 → 保存/恢复/删除/导出 Download/QCode/（卸载幸存）/导入。

### 截图

P26 尺寸（1440×1440）模拟器，测试用模拟模型。浅色：

| 新建任务 | 项目列表 | 设置 |
|---|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="新建任务" width="260"> | <img src="docs/screenshots/p26-projects.png" alt="项目列表" width="260"> | <img src="docs/screenshots/p26-settings.png" alt="设置" width="260"> |
| **插件市场** | **工作流** | **个人中心** |
| <img src="docs/screenshots/p26-market.png" alt="插件市场" width="260"> | <img src="docs/screenshots/p26-workflows.png" alt="工作流" width="260"> | <img src="docs/screenshots/p26-account.png" alt="个人中心" width="260"> |

| P26 尺寸（放大一成档） | Q25 尺寸（基准档） |
|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="P26 尺寸" width="300"> | <img src="docs/screenshots/q25-newtask.png" alt="Q25 尺寸" width="300"> |

## 从源码构建

```bash
source tools/env.sh                # 按 uname 自动分 macOS/Linux 路径
git clone https://github.com/zai-org/ZCode upstream/ZCode
cd upstream/ZCode && git checkout 82a618d43999 && cd -

tools/dev-cycle.sh                 # patch-bash → esbuild 核对 → build-guard-so（rust .so）
                                   # → build-engine → rust-gate（46 套件+漂移门禁+打包守卫）
                                   # → gradle assembleDebug → 装机 → 等就绪
tools/dev-cycle.sh --no-engine     # 只改安卓代码时
```

**clean 重建必须两次调用**（chaquopy 的配置期写盘会被 clean 的 wipe 掉，R8 报 proguard 缺失——再跑一次 assemble 即愈）。依赖：JDK 21 / Android SDK + **NDK 28.2** / cargo + rustup target aarch64-linux-android30 + **rust-anything CLI** / Node 24 / Python 3.12（`ZCODE_BUILD_PYTHON`）。细节 [docs/03](docs/03-构建与安装.md)。

```
engine/        引擎入口、patches/ 五补丁、rust/ 护栏、skills/ 技能
android/       Compose 壳 + 引擎服务 + 心跳
prebuilts/     libnode/libmihomo/esbuild/termux 工具链/护栏 .so + build-tools
tools/         dev-cycle / rust-gate / build-guard-so / fetch-* / test-*
docs/          01 决策 / 02 架构 / 03 构建 / 04 编年史 / 05 计划 / 06 工具链 / 07 版本志 / 08 大纲
```

### 加工具前的三条铁律

1. **不能执行 App 数据目录里的程序**（退出码 126）——要执行的必须以 `lib*.so` 打进 APK（nativeLibraryDir），`files/bin` 建链接；只读的内容（jar/脚本/数据）放数据目录没问题。
2. **自带的 bash 必须是补丁版**（`tools/patch-bash.py`，出包自动核对）——musl 静态 bash 调 `faccessat2` 会被系统当场杀掉，这就是「裸命令静默中断」的真凶；新增 musl 静态程序先进 App 进程实测。
3. **不引入 BusyBox**——跑不起来还连累整条命令会话。

完整对照表见 [docs/02](docs/02-架构设计.md)。

## 风险

- **debug 签名**——同钥匙覆盖装不丢数据；换钥匙/降级要卸载重装（丢数据）。
- **护栏不是内核墙**——硬墙只在 Node 文件接口层；Bash 是执行前检查，刻意绕过挡不住；root 开关剥 su 前缀照检。
- **保活代价**——心跳每 20s 一次 radio 唤醒；keepAlive 开 = 引擎常驻；Hans 冻解只在 ColorOS 实证。
- **W^X 脆弱面**——覆盖安装删旧目录会断 files/bin 链接（修过两次）；musl 静态程序先进 App 实测。
- **构建面**——rust-gate 不过不出包；Chaquopy 要同大版本 Python 3.12；增量打包可能留孤儿洞（体积异常先 gap 探针）。
- **隐私面**——凭据文件全在私有目录（不进日志不进工具返回）；**配置备份导出的快照含 API key——导出文件等于钥匙**。

## 版本史

- **1.2 → 1.5.2**：dock 界面重做 + 原厂主题、一 APK 多形态、裸命令修复、机上编安卓、内置 Python/pnpm/git/read_document、命令底线、前端工具链——[docs/07](docs/07-版本志.md)。
- **1.6**（12-09~12）：定名 QCode + 全面 QCode 化（工具名/技能/身份）、28 像素图标、Eink 动画、ADB 多设备、模块化 + 安全模式、ssh-bridge。
- **1.7.0**（12-12~14）：LuxiInfer NPU 时代（七层修复链）→ revert 回 mihomo 集成版（v24）。
- **1.7.1 / v30**（12-15，最后版本）：Rust 护栏化 + NDK 交叉编译、心跳冻解（N5 闭环）、配置备份、终端风像素图标、文案规范化、速度/电耗/内存终审（readyMs 修复 + keepAlive 默认关 + 回收实证）。全量 [docs/04](docs/04-进度日志.md)。

## 致谢

**涂鸦zcode 作者 TANGZHUO12**——两条线的奠基人（[`zcode-P26`](https://github.com/TANGZHUO12/zcode-P26) v1.3→v1.5.7 + [`zcode-android`](https://github.com/TANGZHUO12/zcode-android) v1.3→1.6.2，MIT）：本地派里只有涂鸦两线做到原生界面 + 不 root + 真工具链；补丁 0001/0002/0003 源头；**QCode 的血统入口**（erhai 交接的方屏线 clone——仓名、LICENSE 版权人、bundle 都是实物）；涂鸦皮肤一代（LibTV 图标/站酷字体/马克笔高亮）是这个项目的视觉原点。

**AIMI_Lab**——方向与拍板、真机设备史（Q25/P26/N5/AINOTE/Thor）、分发、docs/01 的 56 条决策语料。

**上游与第三方**——zai-org/ZCode（Apache-2.0，引擎+语言包+lucide）· jackwener/DSH-Android（MIT，进程范式+hardline 底本+预编译）· MetaCubeX/mihomo（GPL-3.0，内核官方 release 未改动）· Chaquopy（MIT，CPython 3.12）· Termux 社区（40 包）· Alpine（bash-static，GPL-3.0-or-later）· 安卓 SDK 生态（aapt2/abseil/protobuf/ECJ/d8/apksigner）· 站酷庆科黄油体（OFL 1.1）· LibTV/Seedream（图标原图）· rust-anything（录制回放管线）。**GPL 对应源码**：bash = Alpine aports 源码 + `tools/patch-bash.py`（4 字节补丁，双指纹 + test-bash-patch 核对）；mihomo = 官方 release 未改动（版本+sha lock 即指向）。完整清单 [docs/licenses/第三方程序.md](docs/licenses/第三方程序.md)。

## 文档

[01 决策与对齐](docs/01-决策与对齐.md)（56 条）· [02 架构设计](docs/02-架构设计.md) · [03 构建与安装](docs/03-构建与安装.md) · [04 进度日志](docs/04-进度日志.md)（编年史 2,100 行）· [05 工作计划](docs/05-下一步工作计划.md) · [06 工具链](docs/06-工具链.md) · [07 版本志](docs/07-版本志.md) · [08 说明大纲](docs/08-GITHUB-说明大纲.md) · docs/协议·design·research（协议规范/界面清单/调研 t1–t5 + r6–r8）· [tools/desktop-skin](tools/desktop-skin/)（桌面版皮肤注入）