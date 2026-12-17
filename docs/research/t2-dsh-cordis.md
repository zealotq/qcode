# T2 · DSH-Android / Cordis 插件生态与「追主线」哲学 —— 社区调研结论

> 调研日期：2026-12-10 · 线程 2/4（DSH-Android / Cordis 插件生态与「追主线」哲学）
> 服务对象：QCode（zcode-P26）「下一步工作计划」的模块化/插件化方向。
> 方法：GitHub API + raw.githubusercontent + jsDelivr + 站点 HTML + **本地 QCode 项目实证**（`/home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26`）+ 本地 ZCode 桌面端资源实证（`/home/zealotq/.local/opt/zcode-extract/opt/ZCode/resources`）+ 5 份内部文档基线。
> 标注约定：**【实证】**= 本轮直接核实（附 URL/命令）；**【内部文档】**= 来自 WorkBuddy outputs（前轮已核实）；**【推测】**= 本轮推断。
> 注：调研期间 GitHub 未认证 API 限流（60/h），部分仓库元数据改由 dshseek 构建期快照（2026-12-09 20:37）与 GitHub HTML 页交叉核实。

---

## ① 一句话结论

**DSH 生态比项目自评的「蓝本」更厚**：上游本体 `deepseek-ai/deepseek-harness`（★292,703、npm 周下载 717,498、developer preview、逐版本 upgrade-guide）+ Cordis 内核（★10,195）+ 安卓壳至少**三派六家**（jackwener 原生 Compose 派 ★1,184 / fellow99 WebView 同源派 / dsh-go Flutter+PRoot 派 ★41,691 / DSHBox proot+Debian 派 ★847 / DSHA 容器派 ★3,915 / kelai141 Termux 快照派 ★1,197）+ 四个社区插件站点（29,680 / 15,274 / 3,568 / 89 条）已经沉淀出一套完整的「追主线」方法论。本轮最重要的修正是：**QCode 的 android-env.cjs preload 不是对蓝本的偏离——三派安卓壳全都有 preload 式垫片**（jackwener 的 `android-env.cjs`、fellow99 的 `bootstrap.js + shims/`、DSHBox 的 `node --import` 垫片），蓝本的真纪律不是「零垫片」而是「**垫片带标记 + 登记理由与撤销条件 + 自检断言 + 运行期可列举**」。QCode 已落地的 A/B/垫片审计/C1-C6 覆盖了蓝本主链路（且开关交叉校验比 DSH 更严），剩余差距是**四个低成本补强**：① android-env.cjs 登记进 SHIMS.md（S3）② S1/S2 补「upstreaming 纪律」（UPSTREAM.md 式 draft PR + 每次升级复查上游 seam）③ boot journal 加 engineVersion（安全模式升级清除）④ 垫片清单运行期诊断端点（`/_android/facts` 式）。C7 继续暂缓；2 个源码补丁继续保留（S2 已是准 seam，S1 等上游扩展点）；D 档继续缓期（DSHBox「随包插件保护」与 jackwener「三个内置不进市场」是将来做时的先例）。

---

## ② DSH-Android / Cordis 生态现状

### 2.1 上游本体：deepseek-ai/deepseek-harness

| 项 | 值 | 来源 |
|---|---|---|
| 仓库 | `deepseek-ai/deepseek-harness`，描述即口号「**DeepSeek Harness: Everything is a Plugin.**」 | 【实证】GitHub API |
| Star / Fork | ★292,745（API 实时）/ 292,703（dshseek 12-09 快照）；fork 36,772；open issues 0 | 【实证】 |
| npm 周下载 | **717,498** | 【实证】dshseek.com/stats/ |
| 语言 / 许可 | TypeScript / MIT | 【实证】 |
| 创建 / 最近 push | 2026-08-13 / 2026-12-05（4 个月长到 ★292k） | 【实证】 |
| 成熟度 | **developer preview**：README 原文「iterating rapidly. **THERE WILL BE COMPATIBILITY-BREAKING CHANGES.**」+ SAFETY.md 安全通告 | 【实证】README |
| 发版节奏 | dsh-v0.2.3-alpha.4（12-05）← alpha.3（11-28）← alpha.2/1（11-22）← 0.2.2-rc.5（11-18）——**周级 alpha** | 【实证】releases API |
| 底座 | **Cordis**（`cordiverse/cordis`，★10,195，「Meta-Framework of Spatiotemporal Composability」，2022-05 创建——Koishi 系框架，设计论文 arxiv 2608.25512），**vendored 进 dsh**（`vendor/README.md` 有同步程序） | 【实证】README + cordis-primer.md |
| 文档体系 | `deepseek-harness.github.io/deepseek-harness/`：architecture / cordis-primer / cordis-tutorial / cordis-api / capability-seams / module-graph / tool-catalog / config-catalog / subsystems / defensive-patterns / core-guidelines / cookbook / **upgrade-guide（逐版本目录 v0.1.7-rc.2 … v0.2.1-rc.3+，旧于根包版本即冻结）** / user/guide（含 **plugin-market.md**）/ user/develop（basic: config·publish·tool；framework: events·service；practice: dynamic-cordis·llm-adapter） | 【实证】docs/ 树 + raw |
| 官方 profile | `web` / `headless` / `sdk` / `sdk-minimal` / `acp` 五个模板；bundle：`dsh-base`（共享第一层：模型适配器/工具/持久化/沙箱与审批策略/设置/凭据/遥测）+ `dsh-web-app` / `dsh-headless` / `dsh-sdk-app`（SDK JSON-RPC 服务）/ `dsh-acp-app` / `dsh-sdk-minimal`（刻意例外：单 bundle 自持完整 SDK 树） | 【实证】architecture.md |
| patch 分层 | 「Layers apply to an empty entry list: the profile's ordered bundles, its `cordis.patch.yml`, the home patch, then `--patch` overlays. A patch targets a row by id and replaces its whole config, or inserts new rows.」`dsh --profile web --dump-config` 可打印整棵树，**任何一行都能被自己的 patch 替换** | 【实证】architecture.md |
| 核心包 | core/session（append-only 日志）、core/system-prompt、core/tools（scoped 注册表 + guarded 执行管线）、core/agent、core/agent-loop、core/scope、llm/llm——**「Every part of the product is a plugin, including the model adapter, the tool registry, the session log, and the agent loop itself, so each is replaceable from configuration. There is no privileged core to patch.」** | 【实证】architecture.md |
| 事件三域 | session events（持久事实）/ agent events（`agent/*` 活体）/ capability events（`fs/*`、`tools/*`、`telemetry/*` 挂策略与适配器）；dispatch 模式 emit/waterfall/parallel/serial/bail，waterfall 是 around-middleware | 【实证】architecture.md + cordis-primer.md |

**判断**：上游「追主线」的土壤是真实的——周级发版、显式宣告 breaking changes、逐版本 upgrade-guide、`--dump-config` 全树可 patch、无特权核心。**「一个外壳钉一个上游 tag」不是口号，是上游文档结构支持的标准动作。**【实证+推测】

### 2.2 DSH 官方插件/市场体系（上游自带）

- **Plugin Manager**：`packages/boot/plugin-manager`，「Base includes Plugin Manager for Web and agents」——dsh 自己的插件管理器（pnpm 安装/启用/移除），桌面与手机完全一致。【实证】architecture.md
- **Plugin index（市场索引）**：`docs/user/guide/plugin-market.md`——索引 = 一个 format-1 JSON 文件（≤128MiB，任意静态托管，2xx 无重定向）；开 **Custom plugin indexes** 实验 bundle 后 Plugins 页出现 **Discover** 标签 + Creator mode 获得只读 **`plugin_market`** 工具；**「DSH ships no index source」**——用户自己加索引 URL（每源属当前 profile）；搜索跨全语言匹配 name/author/keywords/title/description/category/label 且容忍拼写错误；推荐版本 = 与运行中 DSH 兼容的最高非 prerelease；安装确认展示来源（npm 包+registry 或 Git repo/commit/dir）+ 兼容性/registry 检查；**「Indexes are third-party content. DSH checks the file format but not those claims.」**【实证】
- **安装命令形态**：`dsh plugin --profile web add <spec>`（npm 名 / `github:owner/repo` / 绝对路径 / registry 别名）。【实证】dshplugin.app + awesome README
- **插件契约**：`export const name` + `export function apply(ctx)`（Cordis Service），能力全经 ctx 注册（Tool/Service/Event/Provider/UI/Policy/Storage），**凡经 ctx 注册的卸载时自动清理**，手动资源用 `ctx.effect()`；bundle 在 `package.json` 声明 `dsh.bundle.patch` 指向 `cordis.patch.yml`；profile 声明 `dsh.profile.bundles`（有序）。【内部文档，与 cordis-primer.md 实证一致】

### 2.3 安卓壳：三派六家 + 长尾

| 玩家 | Star/形态 | 引擎跑法 | UI | 追主线手段 | 来源 |
|---|---|---|---|---|---|
| **jackwener/DSH-Android**（原 DeepseekHarness-Android，repo id 1436184001 重定向实证） | ★1,184 / fork 140 / open issues 30 / Apache-2.0 / Kotlin / 创建 2026-10-27 / push 2026-12-01 | Node 24.22.1 交叉编译 bionic（libdshengine.so/libdshnode.so/librg.so），**独立 `:engine` 前台服务进程**，`dsh --profile android` + 4 插件（device/guard/mode/account）+ plugin-extensions + vendored llm-service-lite | **原生 Compose**（视觉 token 对齐 dsh ui-theme，design-tokens.md） | 钉 dsh **0.2.2-rc.5**（js/engine/package.json 精确锁定）+ **22 个 js patches**（构建期 `patch -p1` 打 node_modules，dry-run 先行）+ UPSTREAM.md 逐条登记可上游性 + app-layer.patch.yml（App 独占 `--patch` overlay）+ android-env.cjs preload | 【实证】API + docs/ARCHITECTURE.md + ENGINE-CONTRACT.md + PLUGINS-CONTRACT.md + js/README.md + js/patches/ 树 |
| **fellow99/dsh-desktop-android** | ★1 / JavaScript / 创建 2026-10-26 / push 2026-11-16 / 「The official DSH Web UI, **unmodified**, running on Android」 | libnode **v26.13.0**（small-icu，aosp-node-runtime 锁 sha256 + 八项 ELF 门禁），**App 进程内** node::Start（单进程，C4：崩溃即终态只能重启 App），dsh Host webserver 127.0.0.1:0 | **系统 WebView 同源 loadUrl**（`?token=` 一次性 → 303 + 签名 cookie，壳不参与鉴权；导航围栏只放行本机 origin） | 上游基线 dsh-v0.2.2-rc.3（**submodule 钉 tag**）+ **零补丁原则**：android profile + @dsh-android/bundle（三类 patch 操作）+ **带标记垫片 S1-S5**（payload/shims/：flock/sharp/require-builtin/fs-link/fs-symlink/s6-node-pty）+ **12 个 seam 插件**（packages/*-android）+ 宪法 C1-C17 + 24 份模块 spec + P0 门禁 G1-G12 | 【实证】API + README_zh.md + specs/constitution.md + specs/ARCHITECTURE.md + docs/000-工程规划.md + payload/shims/ 树 |
| **ccch1mneyyy/dsh-go** | ★41,691（dshseek）/41,962（search）/ AGPL-3.0 / **Dart（Flutter）** / push 2026-12-10 / Trendshift 全语言日榜 #1（2026-10-30）/ Android 已发布、iOS 在开发 | **PRoot Ubuntu 24.04 用户态**跑官方 `dsh web --patch /etc/dsh-app/dsh-web.patch.yml`（官方引擎 + runtime/patches + dsh-go-bridge Cordis 插件 `/dsh-go/v1/*`） | **Flutter 原生**（Riverpod + DshClient → HTTP+WS 127.0.0.1:3080；Kotlin 原生层管 PRoot 生命周期/无障碍/Shizuku/ADB） | 官方 dsh 引擎 + **`--patch` CLI overlay**（同一套 patch 分层机制）+ 鸿蒙版共用 Dart（ArkTS 宿主 + App 进程内 Node）+ iOS 版 Swift + NodeMobile + runtime.zip + 可选 iSH guest | 【实证】search API + docs/architecture.md raw |
| **WSK-build/DSHBox** | ★847 / Kotlin / push 2026-12-09 | **PRoot + Debian 13 (trixie) 三层**：base（rootfs）/ node（26.14.0/24.23.0/24.19.0 可选）/ dsh（独立 Agent 层 /opt/dshapp/runtime，**版本自由选择**）——三层由流水线构建、**Release 附件单独发布，不进源码仓库不进 APK** | WebView（系统 WebView 版 / 内置 GeckoView 158 版，同包名同签名互覆） | **「DSH 源码零修改」**：兼容逻辑全在 App/渲染适配层/内置扩展/运行环境接线 + **运行期垫片 `node --import` 替换 `node:fs/promises.link`**（FBE/FUSE 拒硬链接 → 保留不覆盖语义的内容拷贝）+ 写者锁原子（wx 锁先写 PID 再 renameat2 RENAME_NOREPLACE，历史空锁 F_SETLEASE 回收）+ **DSH 层与 App 分离可独立升级**（npm 取最新 RC 装配 runtime-current/dsh，旧层备份 previous/dsh，不触碰用户数据）+ interlock-relay 信箱通道（文件投递、无网络无共享内存，Apache-2.0 独立仓库）+ 插件管理器（装配控制/市场目录取数/兼容判定/安装守卫/官方插件开关/绝对安全模式/崩溃修复辅助）+ **随包插件保护**（移动端适配/Pilot/browser-use 写入 profile dependencies，第三方插件装卸后不被 pnpm 重算顶出）+ 市场数据源 awesome-dsh-plugin + **awesome-dsh-mobile-plugins**（移动端插件生态新仓库） | 【实证】GitHub HTML 页（★847 + README 全文关键词） |
| **qiannianhuanxiang/DSHA** | ★3,915 / MIT / push 2026-11-27 | 容器派：完整 Ubuntu 24.04 rootfs + proot，177-253MB【内部文档】 | — | — | 【实证】dshseek stats 表；形态【内部文档】 |
| **kelai141/dsh-mobile-apk** | ★1,197 / Kotlin / push 2026-12-09 | 「dsh 安卓壳 APK——WebView UI + **内嵌 Termux 运行时快照**（解压即跑）」 | WebView | Termux 快照派 | 【实证】search API |
| 长尾 | WNLUO/dsh-mobile-plugin ★865（AI-HUB：iOS/Android client + mobile API `/api/mobile/v1` + outbound relay tunnel，**遥控派**）；Clarklevis1995/dsh-plugin-mobile-gateway ★178（websocket 网关插件）；YOYOFeelings/DeepSeek-Harness-Android ★35（jackwener fork/二改：Termux 快照 + WebView + SAF 目录桥 + 保活 + 加固看门狗 + 在线更新）；lehhair/dsh-app ★1（Tauri 2 壳）；Yhoanes/deepseek-android ★8（standalone port）；hi-wenw/dsh-telegram-channel ★15（Telegram 遥控）；zy953634718/dsh-mobile-bridge（Cordis 插件遥控桌面 dsh） | | | | 【实证】search API |
| DSH Tavern（SUNNYYUBER） | bionic 派：Termux 编译的 Node 直接跑 bionic libc，135MB，14 个 .so；**拆包成「主插件 + R10 四独立包」，每个插件是标准可安装包（`dsh.bundle.patch` 声明），可 `dsh plugin add` 进任何 DSH 部署**；T-88 结论「权威路径从来都是拆包形态」 | | | | 【内部文档】（本轮 GitHub 探测 404/限流未复核，仓库名待确认） |

**判断**：
1. **「安卓侧 agent 引擎追主线」不止一个玩家**——至少六家，且分四种引擎跑法（进程内 bionic Node / PRoot Debian / PRoot Ubuntu / Termux 快照）× 三种 UI（原生 Compose / 系统 WebView 同源 / Flutter 原生）。【实证】
2. **QCode 的原生 Compose 界面不是孤例**：jackwener（★1,184，生态最大安卓壳）和 dsh-go（★41,691）都是原生 UI，只有 fellow99 是 WebView 同源。**「WebView 同源」是 fellow99 一派的哲学（C1：不做 Compose 原生聊天界面），不是 DSH-Android 全体的纪律。**【实证+推测】
3. **拆包成标准 bundle 是社区公认权威形态**（DSH Tavern T-88【内部文档】+ DSHBox 随包插件保护【实证】+ jackwener 的 bundle-android【实证】）——这为 QCode 将来做 D 档（模块导出成标准插件）提供了先例路径。【推测】

### 2.4 社区插件站点与索引

| 站点 | 规模 | 形态/特色 | 来源 |
|---|---|---|---|
| **dsh-plugin.org** | **29,680** 条索引（598K stars / 55.6K forks 合计），11 分类，「7000+ 发 npm 包可一键安装」，日更，人工审核徽章 | 社区维护市场站（自称 unofficial，「A professional technical team reviews and updates daily」） | 【实证】站点 HTML |
| **awesome-dsh-plugin**（GitHub ★26,452，CC0-1.0） | badge 计数 **15,274** 插件；npm `dsh-plugin-catalog` 的 format-1 索引 **7,987** 条 | **curated list 同时是插件市场索引**：dsh 0.2.1+ 在 Plugins → Discover → Index sources 加 `https://cdn.jsdelivr.net/npm/dsh-plugin-catalog/index.json`（jsDelivr 分发，「dsh gives a source 15 seconds」——GitHub Pages 副本在部分网络会超时）；Discover 标签 + `plugin_market` 工具搜同一份条目；收录门槛 = `dsh plugin add` 可装 + 描述属实 + 分类正确 + 在维护（「if a description claims '46 tools', someone counts them」）；**安装安全警告**：「Installing a plugin runs third-party code with your own permissions… Tool approvals don't sandbox plugin code.」 | 【实证】README + count.json + catalog index |
| **dshplugin.app** | **3,568** 条索引，8 分类，「community sources updated today」 | 独立 registry：install commands + **source-grounded capability analysis + security signals + compatibility evidence + repository activity**（比 awesome 更重审核信号） | 【实证】站点 HTML |
| **dshseek.com** | **89** 条已验证条目，9 sectors（Themes 3 / UI 8 / Agent 7 / Memory 7 / Clients 10 / Channels 8 / Tools 29 / Fun 8 / Resources 9） | 「verified data, zero fluff」：构建期从 GitHub+npm API 取数（无手写数字）；**data API + MCP**；discover queue（自动发现、star 排序、未验证）；周 star 增量（两次真实快照 diff）；「Plugin market index — add dshseek as a DSH index source」（10-30）；Packs（场景包，槽位按规则自填） | 【实证】站点 HTML + stats 页 |
| **dsh-market**（★14,429，MIT） | 收录 awesome 全列表 | **DSH 应用内可视化插件市场**（Settings 里的插件浏览器：一键安装/升级/主题切换）；`dsh plugin --profile web add dshmarket`；多个桌面客户端（dataelement/dsh-desktop、hairyf、anywhere-labs）内置 | 【实证】awesome README + dshseek |
| **jackwener plugins/index.json** | **2** 条精选（@fffangchenghao/dsh-web-search、dsh-plugin-guide） | 「DSH-Android picks」——**纯 JS、无原生模块、无 DSH 网页版服务**的插件（手机门禁筛过的子集），jsDelivr gh 分发，是 DSH-Android 市场页的默认索引源 | 【实证】index.json |
| awesome-dsh-mobile-plugins | — | DSHBox 专为**移动端** DSH 插件生态新建的索引仓库（可 PR 共建） | 【实证】DSHBox README |

**判断**：插件形态高度一致——**`dsh.bundle` 清单（package.json 的 `dsh.bundle.patch`）+ format-1 索引 + `dsh plugin add`**；站点分层是「官方 plugin manager（无索引源）→ 社区索引（awesome/dshseek/dsh-plugin.org/dshplugin.app）→ 应用内市场（dsh-market）→ 手机精选子集（DSH-Android picks，加了『无原生模块/无 web 服务』门禁）」。【实证+推测】

---

## ③ 追主线哲学与垫片/seam 纪律要点

### 3.1 三条机制（fellow99 版，腾讯云文章口径【内部文档】+ 仓库实证）

| 机制 | 做法 | 省掉了什么 | 本轮实证 |
|---|---|---|---|
| **同源数据面** | Node 进程内起 dsh Host，webserver 绑 127.0.0.1:0，WebView 同源 loadUrl | 零 CORS、零 Host 头改写、零自定义协议、零 cookie 注入 | specs/ARCHITECTURE.md §4：「WebView 直连 http://127.0.0.1:<随机端口>；?token= → 303 + 签名 cookie；**壳不参与鉴权**」+ C9「明文只属于 loopback」 |
| **适配层放在上游扩展点里** | android profile + bundle（YAML patch 层），把 dsh 的能力 seam（`ctx.subprocess`/`ctx.shell`/`ctx.sandbox`/`ctx.directoryPicker`/`ctx.fs`/`ctx.tools`/`ctx.credentials`/`ctx.terminals`/`ctx.jobs`…）换成 Android 实现 | 上游零源码补丁 | docs/000-工程规划.md §119「能力 seam 是官方扩展点」+ §3.1 方案 A；packages/ 12 个 seam 插件 |
| **宿主能力走 JNI 桥** | Node ⇄ Kotlin 用 `@fellow99/node-bridge` 槽位表（JSON 进出、`anb_host_call` 同步等待、10s 硬超时），**不向网页注入 preload** | 零 preload 注入 | README_zh「JNI 槽位表桥」+ C14「每个能力结构化进出、永不抛，结果 ≤64KiB」 |

**注意**：第三条「零 preload 注入」说的是**不向 WebView 网页注入**（网页侧零注入），不是「Node 侧零垫片」——fellow99 自己就有 `payload/bootstrap.js`（env 断言/垫片登记）+ `shims/` 6 个垫片文件。**QCode 项目背景里「DSH 是零注入 JNI 槽位表」的表述需要按此修正。**【实证+推测】

### 3.2 fellow99 宪法 C1-C17（specs/constitution.md，「约束性文档：与本文件冲突的实现一律视为缺陷」）

- **C1 上游是唯一事实源，本工程只做装配**：不 fork、不改写 dsh Web 前端、不做 Compose 原生聊天界面；平台适配优先走上游扩展点（profile/bundle/seam 插件）；**上游源码补丁为 0 是目标**。违反症状：deepseek-harness 工作区出现未登记改动。
- **C2 平台真相不隐藏**：未实现回 `not-implemented` + hint；未注册回 `unregistered`；不返回伪造成功；降级必须显式登记。
- **C3 证据优先**：任何「可用/通过」附可复现证据（命令输出/截图/ready.json/probe.json/logcat）；禁止判据：单条日志、「目录存在」、「看起来生效」、模拟器截图。
- **C4 单进程、单实例、不可重启**：node::Start 每进程一次；崩溃即终态只能重启 App；端口必须随机（--port 0）。
- **C5 载荷单一事实链**：package-payload.mjs 打包 → PayloadInstaller 解包 → Node 只读；三方同一份 dsh.version sha256 对账；资产是**裸 ustar**（AAPT2 会解压 .gz 改名——已实测）。
- **C6 路径只用绝对路径**（DSH_HOME/HOME/DSH_USER_ROOT 全由 Kotlin 下发，Node 侧禁拼 /sdcard）。
- **C7 主线程不作恶**（绝不 dlopen/node::Start/大 IO；handler 只做内存/系统查询）。
- **C8 失败必须可见且终态化**（FAILED 终态 + 错误页：stage/日志尾/last-crash + 「重启应用」；禁止静默重试到成功、吞异常白屏、Exited 后仍显示 running）。
- **C9 明文只属于 loopback**；**C10 凭据不落盘文档不进日志**；**C11 权限最小化按需触发**；**C12 二进制不入库**（libnode.so/载荷/keystore 全 gitignore，入库只有脚本/清单/校验值/文档）。
- **C13 常量单一事实源**；**C14 能力结构化进出永不抛**。
- **C15-C17 编号即契约**：0XX=子工程公共模块 / 1XX=本工程基础功能 / 2XX=补丁/插件模块；父工程 specs 管整体、本工程 specs 管实现；目录名/FR-* 前缀/README 索引/SPECS_CHECKLIST 必须一致。

### 3.3 垫片纪律：三派对照（本轮最重要的横向证据）

| 派 | 垫片位置 | 垫片清单 | 标记 | 自检 | 登记 | 运行期可列举 |
|---|---|---|---|---|---|---|
| **fellow99** | `payload/shims/`（Node 入口最早期） | S1-S5 实为 6 文件：node-addon-system-flock.js / sharp/ / require-builtin.js / fs-link.js / fs-symlink.js / s6-node-pty.js【实证：GitHub 树】 | 唯一标记字符串（如 `DSH_ANDROID_SHIM flock`） | `payload/selfcheck.js` 断言 + 每条打印 `[shim] <标记> installed` | 000-工程规划.md §5.3 白名单表（位置/上游行为/垫片/标记/撤销条件）+ 理由与撤销条件逐条登记 | `/_android/facts` 的 `shims[]`（DSH_ANDROID_DEBUG=1） |
| **jackwener** | `js/patches/*.patch`（构建期 `patch -p1` 打 node_modules，dry-run 先行） | **22 个编号补丁**（01-24，缺 03/08）：flock loader / require-builtin→--expose-internals / shell→/system/bin/sh / hardlink→copy / ripgrep path / android profile 模板 / sharp wasm / **SDK extension methods（10）** / SDK prompt 时区（11）/ spill sweep（12）/ attachment dir sync（13）/ llm-lite transport cause（14）/ http-proxy globs（15）/ llm-lite usage null（16）/ llm-lite reasoning echo（17）/ llm-lite route headers（18）/ tool-command owners（19）/ plugin-market fetch hook（20）/ SDK prompt steer（21）/ llm-lite declared reasoning（22）/ llm-lite responses encrypted reasoning（23）/ proxy direct fallback（24） | 补丁内 `DSH-Android (patch N)` 注释 | 构建期 dry-run + `js/test/` 8 套单测（hardline/prompt/mode/provider-network/provider-protocol/provider-headers/provider-reasoning/**gateway-replay：16+ 厂商录制的 SSE/JSON 响应回放**） | **UPSTREAM.md**：逐补丁「改什么/上游是谁/是否 Android 特有/可否上游」+ **draft issue/PR 全文**（状态：nothing submitted） | engine.log + 契约文档 |
| **DSHBox** | App 启动 `node --import`（运行期模块替换） | 硬链接兼容垫片（`node:fs/promises.link` 替换）+ 写者锁原子（wx 锁 renameat2 RENAME_NOREPLACE + F_SETLEASE 回收） | — | 遇平台拒绝时退化为保留不覆盖语义的内容拷贝 | README 登记（「**DSH 源码零修改**：兼容逻辑位于 App、渲染适配层、内置扩展和运行环境接线」） | — |

**关键洞察**：
1. **三派都有「Node 入口期垫片」**——jackwener 的 `android-env.cjs`（AT_SECURE 恢复 TMPDIR/NODE_COMPILE_CACHE/NODE_EXTRA_CA_CERTS + 时区）与 QCode 的 android-env.cjs **同源同性质**（QCode 文件头自注「做法来自 DSH-Android 的 android-env.cjs」【实证：本地项目】；ENGINE-CONTRACT.md §1 有完整 AT_SECURE 说明【实证】）。
2. **垫片数量成绩单的准确口径**：fellow99 规划文档说「ark 6 条 → Android 4 条（fs.link/fs.symlink 不需要、--jitless/undici 不需要）」，但**实际仓库 shims/ 有 6 个文件**（fs-link/fs-symlink/s6-node-pty 是后加的）——README 写 S1-S5。腾讯云文章的「Android 5 条」与仓库现状基本吻合（差一个 s6-node-pty）。【实证+推测】
3. **UPSTREAM.md 是垫片纪律的最高形态**：每条补丁不仅登记「理由/撤销条件」，还登记「**可上游性 + draft PR 全文**」——垫片的终极归宿是变成上游代码或上游 seam。QCode 的 SHIMS.md 有理由/撤销条件/自检，**缺 upstreaming 一栏**。【实证】
4. **垫片只做「平台能力缺失的等价替代」，禁止掩盖业务逻辑差异**（fellow99 §5.3 纪律原文）。【实证】

### 3.4 seam 插件与「两个运行时，一个接口」

- **fellow99 的 12 个 seam 插件**（packages/*-android）：bundle-android（patch）/ subprocess-android（含进程内 rg 替身）/ shell-android（哨兵协议 shell）/ market-android（desktopPnpm 契约+lookup）/ git-android（单一 git passthrough 工具）/ notify-android（通知+保活接线）/ facts-android（/_android/facts，debug-only）/ workspace-picker-android(+client) / open-in-app-android / attachment-image-android / branding-android（Web 品牌位：标题/侧栏/hero，官方 logo 几何，**移植 branding-ohos，上游零补丁**）/ sandbox-android。【实证】README_zh + 000-工程规划 §5.2
- **jackwener 的远程模式（#51）= seam 的终极形态**：App 驱动电脑上的 dsh（≥0.2.2）——SSH（Apache MINA SSHD）exec `dsh --profile sdk`，stdin/stdout 交给**同一个 JsonRpcPeer**，走同样的 SDK 协议；`core/engine/SdkEngine` 接口由 EngineManager（本机 :engine）和 RemoteEngine（每远程主机一个）实现；「**两个运行时，一个接口**」；对话/轨迹/审批/提问卡片/会话列表全复用，只换运行时。协议差异显式登记（远程没有 android/session/*、能力桥、steer、fork、附件、断网等待）。【实证】ARCHITECTURE.md + ENGINE-CONTRACT.md §5
- **dsh-go 的 dsh-go-bridge**：Cordis 插件暴露 `/dsh-go/v1/*`（原生插件协议/伙伴/删除/配置）——seam 插件经 HTTP 而非 socketpair。【实证】docs/architecture.md
- **对照 QCode**：QCode 的 browser/python/ssh 回环桥 + documents/git/openviking MCP 登记，性质上就是 seam 插件（换后端、工具名参数与上游一致）；ssh-bridge 是「ssh 进手机」（DSH 远程模式是「ssh 出到电脑」，方向相反）。【实证+推测】

### 3.5 崩溃归因 + 安全模式（蓝本细节，PLUGINS-CONTRACT §1.3）

- 每次 boot 追加 `{phase:'booting', pid, bundles, engineVersion}` 到 boot-journal.json；dsh 树起来变 `ready`；SIGTERM/SIGINT 前 → `stopped`（不算失败）。
- 致命错误（uncaught exception / fail-loud rejection → exit≠0）写 last-crash.json（带栈）。下次 boot：**栈里的文件若属于 profiles/android/node_modules/ 下恰好一个选中的第三方 bundle（自身或依赖闭包），就 deselect 它并 suspended {reason:'crash'}**。
- **安全模式三触发**：① 本引擎构建的最后两次 boot 没 ready（**journal 条目带 engineVersion，旧构建的 boot 不计数**；App initialize 超时的 SIGKILL 计数）② App 设 `DSH_ANDROID_SAFE_MODE=1`（用户「安全模式启动」）③ `crash-loop`（App 熔断器打开）→ bundles 重置为**三个内置**（dsh-base/dsh-sdk-app/bundle-android），第三方全 suspended {reason:'safe-mode'}，`safeMode={active, savedBundles, reason, engineVersion}`。
- **安全模式是「已安装插件的状态」**：没有插件被它暂停即结束（resume/removed），每次 boot、list、每次变更后检查；不再安装的插件的挂起记录被丢弃。App 只在 safeMode 且至少一个插件 suspended{safe-mode} 时显示横幅。
- **升级清除**：旧引擎构建记录的安全模式（无 engineVersion：v0.3.2 及更早）在新构建首次 boot 清除一次、插件重新选中（notice `safe-mode-cleared`）——「旧构建的病因可能没了」；**crash 挂起（栈归因的）保留**。
- 只有「引擎没起来或意外退出」计数（App 侧 EngineManager start failures + channel losses 喂 RestartPolicy）；`android/ext/…` 结果解不开是扩展页的 `bad-result`，**永不算引擎失败/重启/安全模式请求**。
- QCode 对照【实证：本地 modules-boot.mjs + main.mjs】：三文件齐（boot-journal 留最近 10 条 / last-crash / safe-mode）、SAFE_MODE_AFTER=2、CORE_MODULES=documents/git、safe-mode.json 写入闭环已修（10dd19f：进安全模式写、ready 清）、三态横幅（0c2cdd8/7ea5972）。**差异**：QCode 模块是显式的（start() 包一层直接记模块 id，不需要依赖闭包栈归因；运行阶段崩才靠栈归因——modules-boot.mjs 头注释自述）；**journal 无 engineVersion 字段**（grep 实证）→ 缺「升级清除」语义。

### 3.6 升级管线与 P0 门禁（fellow99）

```bash
node scripts/assemble-payload.mjs --deploy --apply   # 载荷装配（物化上游 dsh 运行树 + packages/* + bundle patch + 垫片）
node scripts/package-payload.mjs --src build/payload-stage/root   # 打包 → assets/dsh-payload/{dsh.tar,dsh.version}（裸 ustar）
node scripts/provision-engine.mjs                     # 引擎投放（libnode.so 锁 sha256，八项 ELF 门禁）
./gradlew assembleFullDebug                           # 构建（full=侧载线含 All-files；store=SAF-only 线）
adb install -r ...                                    # 部署
```

- **P0 门禁 G1-G12 + G-WV**（先 spike 再定版）：node:sqlite FTS5 / libnode 加载 dsh Host / Intl 缺失影响 / Kotlin 解包 / pnpm in worker / 图像桥 / All-files 读写 / sh 哨兵协议 / 包体与首启 / Activity 重建 / 16KB 页 / WebView 版本下限。
- **方案 A（seam+垫片）vs B（patch 集）vs C（fork）对比表**：A 可解释性/可审计**高**（垫片有标记、有理由、有撤销条件），B 低，C 低；**结论：A 为主线，B 只作兜底且只允许出现在 §5.3 白名单里**。
- deepseek-harness 以 **submodule 钉 tag**（dsh-v0.2.1-rc.5）：「唯一上游。只消费其 bundle/profile/seam 扩展点与公开 API；不在源码里留改动。」
- dsh-desktop-ark（鸿蒙 ArkWeb 版）= **同构基线 + 资产源**：seam 插件、bundle 覆盖层、垫片、载荷管线、市场/pnpm/git 设计逐份移植，平台相关部分重写。【实证】000-工程规划.md

---

## ④ ZCode 插件体系 vs DSH Cordis 插件体系对照

### 4.1 ZCode 插件体系现状（本地实证）

- **官方市场**：`https://cdn-zcode.z.ai/zcode/official-plugin/marketplace.json`——**50 个 listed 插件**（known_marketplaces.json 记 pluginCount **67**，含 unlisted），lastUpdated 2026-12-09T23:44。分类生态：craft 家族（pdfcraft/wordcraft/gridcraft/deckcraft/designcraft/cadcraft/soundcraft/excalidraw/photocraft/vectorcraft）、CLI 工作流（github/gitlab/lark/dingtalk/wecom/tencent-meeting/alibaba-cloud-cli）、金融（hexin/wind/tianyancha/sec-search/finance）、3D（tripo/hyper3d/meshy/hi3d）、游戏（godot/blender/unity/unreal/kicad）、媒体（video-agent-kit/image-generation/video-generation）、护栏（mimosa）、研究（autoresearch）等。【实证】CDN 拉取
- **第二市场源**：claude-plugins-official（github anthropics/claude-plugins-official，本地 pluginCount 0 未拉取）。个人市场：本地目录/git/URL（agent 里 local/directory/git/url/github/cdn 类型【内部文档审核 4】）。【实证+内部文档】
- **内置插件 17 包**（桌面端 resources/glm/packages/）：android-emulator / browser-use / design / documents / image-search / ios-simulator / node-repl-host / pdf / plugin-creator / presentations / restore-legacy-sessions / skill-creator / spreadsheets / visualize / zcode-cua / zcode-guide / zcode-site + bundled-skills。客户端文档口径「16 个官方插件随客户端」+ node-repl-host 自述「**Not user-facing: carries no skill and appears in no marketplace listing; Browser Use and Computer Use enable it and contribute their own skills, docs and runtime assets**」——**共享运行时宿主 + 依赖启用模式**。【实证】
- **plugin.json 结构**（documents-plugin 实证）：name/version/description/**description_i18n**（en/zh-CN）/author/license/**skills**/**mcpServers**（stdio，`command: node`，`args: ["${ZCODE_PLUGIN_ROOT}/dist/server.mjs"]`，`cwd: ${ZCODE_PROJECT_DIR}`，`isolation: workspace`）/**ui.surfaces**（`{id, title i18n, icon, server, resourceUri: "ui://documents/panel.html", availability: "session"}`）。【实证】
- **五种组件 + 扩展字段**（zcode.z.ai/cn/docs/plugin）：commands/*.md（斜杠命令，$ARGUMENTS）/ skills/<名>/SKILL.md（自动触发）/ agents/*.md（子智能体）/ hooks/hooks.json（SessionStart/UserPromptSubmit/PreToolUse/PermissionRequest/PostToolUse/PostToolUseFailure/Stop）/ .mcp.json 或清单 mcpServers（stdio/http/sse）；另 **userConfig**（string/number/boolean/directory/file + sensitive，MCP 声明里 `${user_config.键}` 引用）、**dependencies**（name@market）、channels/lspServers/outputStyles/settings（**注册但运行时不执行，仅诊断警告**）。清单探测：`.zcode-plugin/plugin.json` → `.claude-plugin/plugin.json` → `.codex-plugin/plugin.json`。【实证 WebFetch + 内部文档】
- **extension-host 扩展进程**（upstream docs/plugins/extension-host.md，基线 staging 2015563fc3）：插件可带运行时代码在**全 App 唯一扩展进程**（utilityProcess）里跑；向壳层预留**插槽**提供数据、打开**扩展视图**（侧栏标签页，不依赖会话）、经**能力**调 App 功能。**阶段状态：P1（进程基础设施/贡献表/两插槽/重载 + 六能力/数据泵/Renderer 报告/扩展视图 + context-inspector 示例）、P2（静态声明移 Window Host/清单顶层 slots/视图门面拆分/nav.primary/file.viewer/composer.mention/插件设置与能力 settings.*/日志控制台）、P3（授权骨架+facade 读/读连接与商店安装激活确认/八个写动作+来源标识+写审计/插件项目/**类型包 @zcode-dev/plugin-api**）已实现；P4 宿主能力 H1-H12 已实现（H13 不做）、示例插件 Jarvis 已实现、GitLab 插件本体（第 4-9 步）与开发者文档未做；P5 只列要点。**进程拓扑**：Electron Main → Window Host（utilityProcess 每窗口）+ cron scheduler + 扩展进程；L0 控制面 parentPort、L1 业务面 MessageChannelMain 一对牵线后 Window Host ⇄ 扩展进程直连（@zcode/rpc 双向）。**不做什么**：不按插件隔离进程、不支持多窗口、CLI 不连扩展进程、Renderer 只经 Window Host、业务服务不知道插件存在、**远程工作区插件不跑扩展代码**、扩展没有工作区级、插槽不接受 HTML/SVG/样式、**Web 与手机远控不显示插槽也没有扩展视图**。【实证：本地文档】
- **workspace 级两级配置**：`workspace.plugins.enabledPlugins[pluginId] ?? user.plugins.enabledPlugins[pluginId] ?? manifest.defaultEnabled`。【内部文档】
- **agent 包证据**：zcode.cjs（16.1MB）grep：zcode-plugin 17 / claude-plugin 9 / codex-plugin 6 / marketplace 43 / CapabilityId 1 / **extension-host 0**（extension-host 在 server/entry-http.js 43 处 + 客户端，不在 agent 包【内部文档解包实证】）。【实证】
- **管理面**：安装即生效 / 启停可逆 / 卸载删缓存+数据+配置 / 更新新会话生效（或 /reload）/ **按 workspace 作用域启停** / SSH/WSL 远程工作区手动同步 / 插件详情高级配置区。【实证 WebFetch】

### 4.2 对照表

| 维度 | DSH（Cordis） | ZCode（plugin.json） | 谁强 |
|---|---|---|---|
| 插件契约 | `export apply(ctx)` + `inject`（Cordis Service，进程内） | `.zcode-plugin/plugin.json` 清单（兼容 .claude/.codex） | 各擅：DSH 是代码级契约，ZCode 是声明级清单 |
| 分发单元 | bundle（npm 包 + cordis.patch.yml，`dsh.bundle` 字段） | 插件目录（plugin.json + 组件目录） | 平 |
| 组合单元 | profile（`dsh.profile.bundles` 有序；web/headless/sdk/sdk-minimal/acp 模板） | 市场（marketplace.json）+ User/Workspace 两级启用 | ZCode（两级作用域） |
| 配置分层 | **patch 四层**：bundle → profile cordis.patch.yml → home patch → `--patch` overlay（高层整行替换/插行/preset） | config.json mcp.servers + allowedTools + userConfig + workspace 覆盖 | **DSH**（分层可审计、行级替换） |
| 贡献能力 | Tool/Service/Event/Provider/UI/Policy/Storage（ctx.* 全可替换，**含 agent loop 本身**） | commands/skills/agents/hooks/mcpServers + ui.surfaces | **DSH**（引擎内 seam 更深）vs **ZCode**（组件类型更多、有 UI surface） |
| 运行时代码 | Cordis 插件进程内 + dynamic-cordis（practice 文档） | extension-host 扩展进程（utilityProcess，P1-P4）+ MCP servers | 平（隔离性 ZCode 强，进程内深度 DSH 强） |
| 工具裁剪 | `ctx.tools.restrict({deny})` + `tools.guard` + deferred tools/load_tools | 市场启停 + workspace 覆盖 + allowedTools | DSH（会话级动态裁剪） |
| 崩溃归因 | **boot-journal + last-crash + 安全模式（engineVersion 升级清除）** | 无插件级归因（extension-host 有崩溃恢复） | **DSH** |
| 市场 | plugin manager（pnpm）+ **Discover 索引源（format-1，DSH 不自带索引源）** + plugin_market 工具 | 官方 CDN 市场（50 listed/67）+ claude-plugins-official + 个人市场（本地/git/URL） | **ZCode**（官方策展）vs **DSH**（去中心化索引，社区 29,680 条） |
| 插件 UI | dsh-client-ui-*（web client 渲染；手机侧无 web 栈 → 标 web-only） | ui.surfaces（resourceUri ui://）+ 扩展视图（slots/nav.primary/file.viewer/composer.mention） | ZCode（原生 UI 集成） |
| 配置 schema | Schemastery Config → JSON Schema 2020-12 表单（x-cordis.role: secret） | userConfig（5 类型 + sensitive） | 平 |
| i18n | LocalizedText（{tag: text}，app 解码选择链） | description_i18n（en/zh-CN） | 平 |
| 文档 | cordis-primer/tutorial/api + develop/{basic,framework,practice} + capability-seams + module-graph + tool-catalog + config-catalog + **upgrade-guide 逐版本** | zcode.z.ai/cn/docs/plugin（13 节）+ upstream docs/plugins/{extension-host, workspace-level-plugin-architecture, plugin-publishing, agent-plugin-discovery, …12 份} | DSH（生成式目录 + 逐版本升级指南） |
| 生态规模 | 29,680（dsh-plugin.org）/15,274（awesome）/7,987（catalog）/3,568（dshplugin.app）/89（dshseek） | 67（官方市场）+ 16 内置 + claude-plugins-official | **DSH**（数量级优势） |
| 安装安全 | 三门禁（pnpmfile 拒原生模块 → 二进制扫描 .node/ELF/prebuilds/binding.gyp → row 模块 worker 导入 + web-only 服务检查）+「tool approvals don't sandbox plugin code」警告 | 市场启停 + 社区插件安全章节 + workspace-plugin-dir-trust | DSH（门禁更工程化） |

### 4.3 哪个更适合作为 QCode 适配层模块化的终态？

**结论：两者不是竞争关系，是两层东西——QCode 的方向修正（2026-12-09）被本轮生态证据进一步坐实。**【推测，基于实证】

1. **QCode 的 10 个引擎能力是「平台适配 seam」，不是「用户可安装插件」**。DSH 生态对同类问题的答案分两层：引擎内适配走 **bundle/profile/patch + seam 插件**（@dsh-android/* 12 个、bundle-android、llm-service-lite vendored），用户可安装能力走 **plugin manager + 索引市场**。DSH-Android 的内置三 bundle（dsh-base/dsh-sdk-app/bundle-android）**不进市场列表**（PLUGINS-CONTRACT §2「Only third-party bundles are listed」）；DSHBox 的随包插件（移动端适配/Pilot/browser-use）**写入 profile dependencies 防 pnpm 重算顶出**——**「随包能力」与「市场插件」在 DSH 生态里也是分开的两套机制**。
2. **ZCode 插件体系作为「用户可安装」系统更完整**（市场/启停/userConfig/两级作用域/UI surfaces/extension-host），但它的 extension-host 是 **Electron utilityProcess 概念**——「Web 与手机远控不显示插槽，也没有扩展视图」「远程工作区的插件不跑扩展代码」——**安卓侧没有 extension-host 宿主**，D 档导出的插件只能贡献 commands/skills/agents/hooks/mcpServers 四类组件 + ui.surfaces 的 MCP App 部分，插槽/扩展视图在 QCode 上无处渲染。【实证：extension-host.md §2】
3. **DSH 的 Cordis 作为「引擎内可替换」系统更深**（无特权核心、行级 patch、会话级工具裁剪、崩溃归因），但 QCode 要照搬它等于把 ZCode 的 server/agent 换成 dsh 的——**那是换上游，不是模块化**。QCode 的 A 档 modules/ 注册表在形态上更接近 **bundle-android 的 main.mjs 装配清单**（启动器骨架 + 按序装配 + 记账），而不是 Cordis profile——**这个选择是对的**：升级内核时 modules/ 不动，与 fellow99 的「载荷管线重跑、profile 不动」同构。
4. **终态判断**：QCode 适配层模块化的终态 = **A 档 modules/（随包 seam，不进市场）+ SHIMS.md 垫片审计（含 upstreaming 栏）+ 可选 D 档 lite（模块导出 plugin.json 形态、登记进个人本地市场源，让插件管理 UI 能看见/启停）**。DSHBox 的「随包插件保护」和 jackwener 的「内置三 bundle 不列市场」是 D 档 lite 的两个先例。【推测】

---

## ⑤ QCode 已落地方案 vs 蓝本的差距清单

### 5.1 已覆盖（逐项对照，本地项目实证）

| 蓝本机制 | QCode 现状 | 判定 |
|---|---|---|
| bundle/profile 装配清单 | `engine/modules/` 10 模块目录 + index.mjs 目录扫描 + order 装配 + 三类形态（bridge/register/prepare） | ✅ 等价（更简形态：无 patch 分层，但升级面已量化） |
| 崩溃归因 boot-journal/last-crash | modules-boot.mjs 三文件（journal 留 10 条 / last-crash / safe-mode）+ SAFE_MODE_AFTER=2 + CORE_MODULES=documents/git | ✅ 等价（显式模块 id 免依赖闭包栈归因；**缺 engineVersion**） |
| 安全模式 + App 横幅 | 引擎侧降级 + safe-mode.json 写/清闭环（10dd19f）+ EngineSafeModeBanner 三态（安全模式/本次失败/崩溃跳过）+ 一键重启恢复（0c2cdd8/7ea5972） | ✅ 等价（DSH 的横幅条件「safeMode 且至少一个 suspended」QCode 用三态覆盖更宽） |
| 垫片纪律（标记/理由/撤销/自检） | SHIMS.md S1/S2（标记 ZCODE_TOOL_FREEZE+ZCODE_CACHE_DEBUG / ZCODE_GIT_BUNDLE；理由/撤销条件/构建期 git apply --check + 运行期 selfCheck 全登记）+ 加/改垫片五步流程 | ✅ 主链路齐（**缺 upstreaming 栏 + 运行期垫片清单端点**） |
| 开关清单单一事实源 | EngineModules.kt（BROWSER/SSH 两开关）+ 构建期双向交叉校验 + 默认值一致性断言（R1 修复后负路径实测） | ✅ **比 DSH 更严**（DSH 无对应机制；这是 QCode 自创的审计点） |
| Kotlin 服务层拆分 | C1-C6：ZCodeServices 969→193 行聚合器 + 6 频道 service + ~160 处调用方迁移 + 380 单测 | ✅ 功能等价（C7 物理拆分暂缓） |
| 升级管线 | build-engine.mjs（applyUpstreamPatches + modules/ 扫描收集 + 交叉校验 + 确定性 zip + engine-version.txt） | ✅ 雏形（fellow99 五步管线 + P0 门禁更细） |
| 同源数据面 | WebSocket /ws/host（桌面通道）+ 三条回环桥 + statusFile | ⚠️ 主动放弃（原生 Compose）——**但 jackwener/dsh-go 也是原生 UI，此条非 QCode 独有代价** |
| 零源码补丁 | 2 个补丁（S1/S2） | ⚠️ 硬约束（上游无 seam 点，垫片纪律对冲） |
| 零 preload 注入 | android-env.cjs | ⚠️ **修正：三派蓝本全有 preload 垫片**（见 5.3） |
| 插件状态唯一事实源是引擎 | QCode：config.json mcp.servers 由 register 类模块写（引擎侧）；App 侧 plugin/ service（81 行/14 fun）+ PluginUi（429 行）渲染 | ✅ 方向一致 |

### 5.2 差距清单（按性质分档）

| # | 差距 | 性质 | 蓝本对应 | 成本 |
|---|---|---|---|---|
| G1 | **android-env.cjs 未登记进 SHIMS.md**——它是垫片（AT_SECURE 环境恢复 + 时区 + 平台标识伪装成 Mac 桌面版）却不在可审计清单里 | 补强机会 | fellow99：bootstrap.js 垫片登记 + selfcheck.js 断言 + `[shim]` 日志 + /_android/facts shims[]；jackwener：ENGINE-CONTRACT §1 完整登记 | ~1 天 |
| G2 | **S1/S2 缺 upstreaming 纪律**——没有「可否上游/上游是谁/draft PR」栏，升级时只问「打不打得上」不问「上游收没收」 | 补强机会 | jackwener UPSTREAM.md：逐补丁 draft issue/PR 全文 + 「nothing submitted」状态 + 公共约定（DSH-Android (patch N) 注释上游要删/改写） | ~0.5 天/补丁 |
| G3 | **boot journal 无 engineVersion**——引擎升级后旧安全模式状态/旧 crash 记录可能误计数 | 补强机会 | PLUGINS-CONTRACT §1.3：journal 带 engineVersion，旧构建 boot 不计数；旧构建安全模式新构建首 boot 清除（notice safe-mode-cleared），crash 挂起保留 | ~0.5 天 |
| G4 | **无运行期垫片/模块清单诊断端点**——selfCheck 只进 statusFile 日志，用户/开发者看不到「现在装了哪些垫片、哪些模块、各自标记」 | 补强机会 | fellow99 /_android/facts（debug-only，同 cookie 鉴权：node 版本/profile/端口/插件行状态/**垫片清单**/能力标志/WebView 版本）；jackwener 诊断页（ReliabilityDoctor + exit-*.txt + tombstone） | ~1 天 |
| G5 | **升级检查点未成文**——适配层模块化方案 §3.2 有六项检查点（server 入口/agent 入口/MCP 配置格式/插件体系/node_modules 清单/ICU），但没进 SHIMS.md 或升级 runbook | 补强机会 | fellow99 P0 门禁 G1-G12 + D.3 核对单 + docs/BUILD_RUNBOOK 式手册 | ~0.5 天 |
| G6 | **安全模式横幅可见范围**——挂 Composer（会话/空白页），设置页/项目页看不到 | 已知（内部文档 Finding B/R8） | DSH：扩展页 notice + 横幅（safeMode 且 suspended 时） | 记录不动或挪 AppShell |
| G7 | **D 档（模块导出标准插件）缓期** | 有意缓期 | DSHBox 随包插件保护（profile dependencies 写入防顶出）；jackwener 内置三 bundle 不列市场；DSH Tavern 拆包形态 | 3-5 天（将来） |
| G8 | **C7 包级物理拆分暂缓** | 有意缓期（不影响升级） | DSH core/engine、core/capability 分层 | 1-2 周（将来） |
| G9 | **WebView 同源主动放弃** | 主动选择 | fellow99 C1 | 不解（秦教授已定原生界面） |
| G10 | **2 个源码补丁保留** | 硬约束（上游无 seam） | fellow99 零补丁（但它是 dsh 上游，seam 点天然多；ZCode 上游是闭源打包发行，seam 点少） | 见 5.4 |

### 5.3 android-env.cjs preload 收敛分析（关键修正）

**项目背景原文**：「② android-env.cjs preload 仍在（DSH 是零注入 JNI 槽位表）」。**本轮实证修正**：

1. **jackwener/DSH-Android 有 android-env.cjs**：ENGINE-CONTRACT.md §1 启动命令原文 `node --expose-internals <NODE_OPTIONS> --require <ENGINE_DIR>/node_modules/@dsh-android/bundle-android/android-env.cjs <ENGINE_DIR>/…/main.mjs`；§1 AT_SECURE 段：「Zygote-forked app processes run with AT_SECURE=1, so Node's SafeGetenv ignores NODE_OPTIONS, NODE_COMPILE_CACHE, NODE_EXTRA_CA_CERTS and the TMPDIR lookup… **the android-env.cjs preload restores os.tmpdir(), the compile cache and the extra CA certificates from process.env**（it logs `android-env: … restored …` when it acts）」。【实证】
2. **fellow99 有 payload/bootstrap.js + shims/ 6 文件**（env 断言/垫片登记 + flock/sharp/require-builtin/fs-link/fs-symlink/node-pty 垫片）。【实证】
3. **DSHBox 有 node --import 运行期垫片**（fs/promises.link 替换 + 写者锁）。【实证】
4. **dsh-go 有 runtime/patches**（官方引擎打补丁跑在 PRoot 里）。【实证】

**结论**：「零注入 JNI 槽位表」是 fellow99 一派的**网页侧**纪律（不向 WebView 注入 preload，宿主能力全走桥），**不是 Node 侧零垫片纪律**。安卓 AT_SECURE 是 Node-on-Android 的普遍问题，**四派全用 preload/import 式垫片解决**。QCode 的 android-env.cjs 与蓝本同源同性质（文件头自注「做法来自 DSH-Android 的 android-env.cjs」）。**收敛条件**（写进 S3 登记的 revoke 栏）：上游 ZCode 的 Node 运行时修复 AT_SECURE/SafeGetenv 行为，或提供 env 注入 seam——**在那之前，正确动作不是消灭它，而是把它登记成 S3 垫片**（标记/理由/撤销/自检）。【实证+推测】

### 5.4 两个源码补丁能不能变成真正的 seam/垫片？

- **S2（git-snapshot isogit 兜底）**：**已经是准 seam**。`execGitNoThrow` 的 `resolveGitExecutable()` 返回 undefined 分支走 isogit 兜底，`ZCODE_GIT_BUNDLE` 环境变量就是标记（EngineEnv 设，指 vendor/isomorphic-git/isomorphic-git.bundle.mjs；文件不存在就当没有结论——运行期自检已有）。撤销条件已登记：「上游提供 git 的 seam（resolveGitExecutable 可注入）或设备上有 git 二进制」。**补强**：照 UPSTREAM.md 给 S2 写 draft PR（「resolveGitExecutable 可注入 / git 二进制缺失时的 JS 兜底」——对 ZCode 上游是通用改进，桌面版无 git 的环境同样受益）。【实证+推测】
- **S1（toolset-order-and-probe）**：**上游无扩展点**（改的是 skills/index.ts 排序逻辑 + config.ts getTools + provider-visible-order.ts + 新增 tool-order.ts），只能源码补丁。标记 ZCODE_TOOL_FREEZE（默认关）/ZCODE_CACHE_DEBUG（探针）。**补强**：① draft PR 提「工具/技能清单排序 seam 或字节序排序」② 每次升级复查上游是否已修 locale 排序（撤销条件已登记）。**注意**：S1 的撤销条件「上游修了 locale 排序（改用字节序）或提供工具清单排序的扩展点」——ZCode v4.0.0 钉 a4b44451，上游活跃（QCode 跟的是 zcode 主线），**值得在下次升级时实际复查**。【实证+推测】
- **形态对照**：QCode 用 `git apply` 打**上游源码**（upstream/ZCode 是源码树）；jackwener 用 `patch -p1` 打**构建期 node_modules**（dsh 是 npm 包）；fellow99 用**载荷物化期补丁 + 垫片**（零源码补丁）。三者都是「构建期补丁」，QCode 的 SHIMS.md 审计形态最接近 fellow99 的白名单表。**QCode 不需要变成 fellow99 的零补丁——它需要的是 fellow99 的登记纪律 + jackwener 的 upstreaming 栏。**【实证+推测】

---

## ⑥ 对「下一步工作计划」的建议

### 6.1 模块化方向还该补什么（按优先级）

| 优先级 | 项 | 内容 | 成本 | 依据 |
|---|---|---|---|---|
| **P0** | **G1：android-env.cjs 登记 S3** | SHIMS.md 加 S3 条目（标记 `QCODE_ANDROID_ENV`（或现有日志前缀 `android-env:`）/ 理由：AT_SECURE 恢复 TMPDIR+COMPILE_CACHE+CA_CERTS+时区+平台标识 / 撤销：上游修 SafeGetenv 或提供 env seam / 自检：构建期文件存在性 + 运行期 `android-env: … restored …` 日志）；可选：main.mjs 启动时把「已装垫片清单」写进 statusFile（照 fellow99 /_android/facts shims[]） | ~1 天 | 三派蓝本全登记垫片；QCode 的 SHIMS.md 头注释自己说「照 DSH-Android 的零补丁纪律」却漏了最大的那条 preload 垫片 |
| **P0** | **G3：boot journal 加 engineVersion** | modules-boot.mjs 的 journal 条目加 engineVersion（读 engine-version.txt）；prepareBoot 计数 trailing 时**只数同 engineVersion 的 boot**；新构建首 boot 清除旧构建的 safe-mode.json（notice 记日志） | ~0.5 天 | PLUGINS-CONTRACT §1.3 升级清除语义；QCode 升级内核是常规动作（钉 tag 重跑管线），旧安全模式误持续是真实风险 |
| **P1** | **G2：S1/S2 补 upstreaming 栏** | SHIMS.md 每补丁加「上游是谁/是否安卓特有/可否上游/draft PR 要点」；S2 的 draft PR 主题「resolveGitExecutable 可注入」；S1 的主题「工具清单排序 seam」；状态栏「nothing submitted」如实记 | ~0.5 天 | jackwener UPSTREAM.md 是垫片纪律最高形态；ZCode 上游活跃，收编概率真实存在 |
| **P1** | **G4：诊断端点/页面** | statusFile 或 diag.mjs 暴露「模块清单 + 垫片清单 + 开关状态 + 安全模式状态」结构化 JSON（照 /_android/facts，debug-only）；设置页自检区（ReliabilityDoctor 式）消费它 | ~1 天 | fellow99 facts + jackwener 诊断页；QCode 已有 diag.mjs 雏形（沙箱自检） |
| **P2** | **G5：升级 runbook 成文** | 把适配层模块化方案 §3.2 六检查点 + SHIMS.md 五步流程 + fellow99 P0 门禁思路合成一份 `docs/UPGRADE-RUNBOOK.md`（换 tag → 重跑 build-engine → 补丁打不上明确报错 → 复查 S1/S2 撤销条件 → 交叉校验 → 出包 → 推设备） | ~0.5 天 | fellow99 D.3 核对单 + BUILD_RUNBOOK；QCode 升级面已量化（45/53 零改动 + 6 小补丁 + 6 service）但流程散在四份文档里 |
| **P2** | **G6：横幅挪 AppShell** | 安全模式/降级横幅从 Composer 挪到 AppShell 层全局可见（或设置页加一行） | ~0.5 天 | 内部文档 Finding B/R8；DSH 扩展页 notice 常驻 |

### 6.2 C7 取舍

**建议：继续无限期暂缓，且把理由写进计划。**【推测，基于实证】
- C1-C6 已把升级对照面从「整包」收敛到「6 个 service 文件 + 6 个 UI 小补丁」（项目总结实证：45/53 上游文件零改动）。
- DSH 蓝本的 core/ 分层（engine/capability/session/provider/plugin/settings）服务的是「改 UI 不动全身」，**不服务升级**——fellow99 宪法 C1 的升级面是「上游 submodule 钉 tag + 载荷管线重跑」，与 Kotlin 包结构无关。
- 新包结构已自然形成分层（data/engine/ui 目录已存在），C7 只是物理移动文件——**重构税最高、升级收益最低**的一档。
- 触发条件（写进计划）：当 C 档拆分出现「改一个设置页要动三个文件」的实际维护痛，或 Kotlin 侧要接 extension-host 式插槽时再做。

### 6.3 补丁 seam 化

**建议：S1/S2 都保留源码补丁形态，seam 化靠「登记 + 复查」不靠「改造」。**【推测，基于实证】
- S2 已是准 seam（ZCODE_GIT_BUNDLE 标记 + 文件存在性自检 + 撤销条件登记）——**不需要再做什么**，补 draft PR 即可。
- S1 上游无扩展点——**强行 seam 化 = 在 main.mjs 里包一层排序钩子**，那是把补丁从上游源码挪进适配层，审计面没变小（反而 main.mjs 变厚）。正确动作：每次升级复查上游 locale 排序/工具清单 seam（撤销条件已登记），上游收编就删补丁。
- **纪律升级**：SHIMS.md 加一行总则——「垫片/补丁的终极归宿是上游代码或上游 seam；每条登记 draft PR 要点，每次升级复查撤销条件」（照 UPSTREAM.md）。

### 6.4 android-env preload 收敛

**建议：不收敛，登记成 S3。**【实证+推测】
- 四派蓝本全有 preload 式垫片（5.3 节）；AT_SECURE 是 Node-on-Android 普遍问题，不是 QCode 的实现债。
- 收敛的唯一真实路径是上游 ZCode 修 SafeGetenv 行为或提供 env 注入 seam——写进 S3 撤销条件，升级时复查。
- 平台标识伪装（Mac 桌面版）是 S3 里**最该单独标注**的一条：它是「出站请求标识」而非「环境恢复」，上游若提供 platform 声明 seam 可单独撤销。

### 6.5 D 档（可选增强）的社区先例

若将来做「模块导出成标准 zcode 插件」：
- **形态**：每模块加 `.zcode-plugin/plugin.json`（mcpServers 写绝对路径 nodeBin——审核 5 已确认无 ZCODE_NODE_BIN 变量）+ 登记进**个人本地市场源**（local/directory 类型，审核 4 已确认支持）。
- **先例 1（DSHBox 随包插件保护）**：随包能力写入 profile dependencies，第三方插件装卸后不被 pnpm 重算顶出——QCode 对应「内置模块不被插件管理器卸载」。
- **先例 2（jackwener 内置三 bundle 不列市场）**：PLUGINS-CONTRACT §2「Only third-party bundles are listed」——内置能力在市场页**可见但标 Provided by DSH**（dsh 索引卡片有「Provided by DSH」态）。
- **先例 3（DSH Tavern 拆包）**：「权威路径从来都是拆包形态」——每能力一个标准可安装包。
- **边界**：extension-host 插槽/扩展视图在安卓无宿主（「Web 与手机远控不显示插槽」），D 档只导出 commands/skills/agents/hooks/mcpServers + ui.surfaces 的 MCP App 部分。

### 6.6 其它可借鉴点（低优先级）

- **gateway-replay 测试形态**（jackwener）：16+ 厂商录制的 SSE/JSON 响应回放套件——QCode 的 qwen-provider 若接多厂商，可照做「录制-回放」兼容测试。【实证】
- **fetch-sources 多镜像错峰**（jackwener patch 20）：jsDelivr cdn/fastly/gcore/testingcf + raw.githubusercontent 错峰启动、首个 2xx 胜出、2s 间隔、25s 总限——QCode 的 openviking/npm-tools 下载若走 GitHub/jsDelivr，GFW 波动下可照做。【实证】
- **dshseek 的 data API + MCP**：生态数据本身做成 MCP 服务——QCode 的 openviking 记忆库若要做「社区调研」类技能可参考。【实证】
- **deferred tools / load_tools**（jackwener #36）：全设备组时一句「Hi」花 ~19k input token（90% 是 schema）→ 按需加载后 ~5k——QCode 的 MCP 工具若膨胀（openviking 14 工具 + documents + git 9 + browser + python + ssh），**工具描述进每次请求**的 token 账值得算一次。【实证+推测】
- **C4 单进程纪律的反面教材**：fellow99「崩溃即终态只能重启 App」vs jackwener「:engine 独立进程，引擎崩溃不影响 UI + RestartPolicy 1/2/4s 退避 + 10 分钟 3 次熔断 + 60s 稳定清零」——QCode 已是 :engine 独立进程（jackwener 同构），**熔断/退避参数可对照 jackwener 的 RestartPolicy 核一遍**。【实证+推测】

---

## ⑦ 来源清单

### 上游本体与内核
- https://github.com/deepseek-ai/deepseek-harness （★292,745，MIT，「Everything is a Plugin」，developer preview）
- https://raw.githubusercontent.com/deepseek-ai/deepseek-harness/master/README.md
- https://raw.githubusercontent.com/deepseek-ai/deepseek-harness/master/docs/architecture.md （profiles/bundles/patch 分层/核心包/事件三域/turn flow）
- https://raw.githubusercontent.com/deepseek-ai/deepseek-harness/master/docs/cordis-primer.md （Cordis 五理念/dispatch 模式/waterfall/loader）
- https://raw.githubusercontent.com/deepseek-ai/deepseek-harness/master/docs/capability-seams.md （服务/seam 全图：pluginManager/pluginMarket/connection/browserUse/computerUse/environments…）
- https://raw.githubusercontent.com/deepseek-ai/deepseek-harness/master/docs/user/guide/plugin-market.md （format-1 索引/Discover/plugin_market 工具/发布索引）
- https://github.com/deepseek-ai/deepseek-harness/tree/master/docs/upgrade-guide （逐版本升级指南目录）
- https://github.com/deepseek-ai/deepseek-harness/tree/master/docs/user/develop （basic: config·publish·tool / framework: events·service / practice: dynamic-cordis·llm-adapter）
- https://github.com/cordiverse/cordis （★10,195，「Meta-Framework of Spatiotemporal Composability」，arxiv 2608.25512）
- https://deepseek-harness.github.io/deepseek-harness/ （文档站）

### DSH-Android 三派 + 其它安卓玩家
- https://github.com/jackwener/DSH-Android （★1,184，Apache-2.0，原 DeepseekHarness-Android）
- https://raw.githubusercontent.com/jackwener/DSH-Android/main/docs/ARCHITECTURE.md （进程模型/两条通道/能力层/会话模式/远程模式/模型服务/构建）
- https://raw.githubusercontent.com/jackwener/DSH-Android/main/docs/ENGINE-CONTRACT.md （启动/env 表/AT_SECURE/android-env.cjs/app-layer.patch.yml/SDK 通道/能力桥/超时取消/远程模式）
- https://raw.githubusercontent.com/jackwener/DSH-Android/main/docs/PLUGINS-CONTRACT.md （插件 SDK android/ext/* 全表/崩溃归因/安全模式/安装三门禁/错误码/fetch-sources）
- https://raw.githubusercontent.com/jackwener/DSH-Android/main/js/README.md （引擎包布局/8 套测试/gateway-replay）
- https://raw.githubusercontent.com/jackwener/DSH-Android/main/js/patches/UPSTREAM.md （22 补丁可上游性 + draft PR 全文）
- https://github.com/jackwener/DSH-Android/tree/main/js/patches （补丁文件树）
- https://cdn.jsdelivr.net/gh/jackwener/DSH-Android@main/plugins/index.json （市场索引「DSH-Android picks」2 条）
- https://github.com/fellow99/dsh-desktop-android （★1，WebView 同源派）
- https://raw.githubusercontent.com/fellow99/dsh-desktop-android/main/README_zh.md （零补丁原则/运行模型/仓库结构/五步管线）
- https://raw.githubusercontent.com/fellow99/dsh-desktop-android/main/specs/constitution.md （C1-C17 宪法）
- https://raw.githubusercontent.com/fellow99/dsh-desktop-android/main/specs/ARCHITECTURE.md （分层/线程模型/启动时序/数据面/状态机）
- https://raw.githubusercontent.com/fellow99/dsh-desktop-android/main/docs/000-工程规划.md （三机制/seam 清单/垫片白名单 S1-S4/方案 ABC 对比/P0 门禁 G1-G12）
- https://github.com/fellow99/dsh-desktop-android/tree/main/payload/shims （垫片文件树：flock/sharp/require-builtin/fs-link/fs-symlink/s6-node-pty）
- https://github.com/ccch1mneyyy/dsh-go （★41,691，AGPL-3.0，Flutter+PRoot Ubuntu）
- https://raw.githubusercontent.com/ccch1mneyyy/dsh-go/main/docs/architecture.md （Android/鸿蒙/iOS 三宿主 + dsh-go-bridge Cordis 插件）
- https://github.com/WSK-build/DSHBox （★847，proot+Debian 三层 + interlock-relay + node --import 垫片 + 随包插件保护）
- https://github.com/qiannianhuanxiang/DSHA （★3,915，容器派）
- https://github.com/kelai141/dsh-mobile-apk （★1,197，Termux 快照派）
- https://github.com/WNLUO/dsh-mobile-plugin （★865，遥控派）
- https://github.com/YOYOFeelings/DeepSeek-Harness-Android （★35，jackwener 二改）
- https://github.com/lehhair/dsh-app （Tauri 2 壳）· https://github.com/Yhoanes/deepseek-android （★8）· https://github.com/Clarklevis1995/dsh-plugin-mobile-gateway （★178）

### 社区插件站点
- https://dsh-plugin.org （29,680 条，11 分类，日更）
- https://github.com/awesome-dsh-plugin/awesome-dsh-plugin （★26,452，CC0；badge 15,274）
- https://cdn.jsdelivr.net/npm/dsh-plugin-catalog/index.json （format-1 索引 7,987 条）
- https://dshplugin.app （3,568 条，8 分类，security signals/compatibility evidence）
- https://dshseek.com （89 条，9 sectors，data API + MCP）· https://dshseek.com/stats/ （生态快照 2026-12-09：上游 ★292,703 / npm 周下载 717,498 / 索引仓库表）
- https://github.com/dsh-market/dsh-market （★14,429，应用内市场插件）

### ZCode 插件体系（本地实证）
- https://cdn-zcode.z.ai/zcode/official-plugin/marketplace.json （官方市场 50 listed）
- https://zcode.z.ai/cn/docs/plugin （客户端插件文档 13 节）
- /home/zealotq/.zcode/cli/plugins/known_marketplaces.json （官方 + claude-plugins-official 两源）
- /home/zealotq/.local/opt/zcode-extract/opt/ZCode/resources/glm/packages/ （17 内置插件包）
- /home/zealotq/.local/opt/zcode-extract/opt/ZCode/resources/glm/packages/documents-plugin/.zcode-plugin/plugin.json （清单结构实证）
- /home/zealotq/.local/opt/zcode-extract/opt/ZCode/resources/glm/packages/node-repl-host/.zcode-plugin/plugin.json （共享运行时宿主自述）
- /home/zealotq/.local/opt/zcode-extract/opt/ZCode/resources/glm/zcode.cjs （16.1MB agent 包 grep 计数）
- /home/zealotq/WorkBuddy/2026-12-07-00-45-42/zcode-P26/upstream/ZCode/docs/plugins/extension-host.md （P1-P5 状态/进程拓扑/不做什么）
- 同目录 workspace-level-plugin-architecture.md / plugin-publishing.md / agent-plugin-discovery.md 等 12 份

### QCode 项目（本地实证）
- /home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26/engine/modules/ （10 模块 + index.mjs 目录扫描）
- …/engine/modules-boot.mjs （B 档三文件/SAFE_MODE_AFTER=2/CORE_MODULES）
- …/engine/main.mjs （safe-mode.json 写/清闭环 L245-248/L366-367）
- …/engine/patches/SHIMS.md + 0001/0002 补丁 （S1/S2 登记）
- …/engine/android-env.cjs （文件头「做法来自 DSH-Android 的 android-env.cjs」）
- …/android/app/src/main/java/com/tangzhuo/zcode/engine/EngineModules.kt （开关清单唯一事实源）
- …/git log （e4f5e84…7aea78c 20+ 提交）

### 内部文档（基线）
- /home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-模块化深挖-追主线与维护-20261209.md
- …/q-zcode-适配层模块化方案-20261209.md
- …/q-zcode-模块化插件化改造方案-20261209.md
- …/q-zcode-C档-Kotlin侧模块拆分方案-20261209.md
- …/q-zcode-项目总结与升级能力评估-20261209.md
- …/q-zcode-功能模块化三缺口-审核与阶段总结-20261209.md

---

## 附：本轮调研的诚实声明

- **限流影响**：GitHub 未认证 API 60/h 用尽（10:00 前后），dsh-go/DSHA/DSH Tavern 的元数据部分来自 dshseek 构建期快照（2026-12-09 20:37）与 search API 缓存结果；DSHBox 来自 GitHub HTML 页（★847 + README 全文）。**DSH Tavern 仓库名未复核成功**（SUNNYYUBER/dsh-tavern 404，用户页超时）——【内部文档】口径保留，标注待确认。
- **fellow99 垫片数**：规划文档说 4 条（S1-S4），README 说 S1-S5，实际 shims/ 树 6 文件（含 s6-node-pty.js）——三个口径并存，报告按「实际树 6 文件」记，腾讯云文章「Android 5 条」与 S1-S5 口径吻合。
- **jackwener 补丁数**：js/patches/ 树 22 个编号补丁（01-24 缺 03/08）+ UPSTREAM.md；ENGINE-CONTRACT §4 的 patches/ 描述与树一致。内部文档「Electron on HarmonyOS 13 个源码补丁」是另一派（hos）的口径，未本轮复核。
- **ZCode extension-host 在安卓侧的可用性**：extension-host.md 明说「Web 与手机远控不显示插槽，也没有扩展视图」——QCode 安卓侧无 extension-host 宿主是【实证】；「D 档只导出四类组件 + MCP App」是【推测】。