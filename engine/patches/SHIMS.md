# 对上游源码的垫片（shims）

> 照 DSH-Android 的「零补丁」纪律：每条垫片有**唯一标记字符串 + 启动期/构建期自检断言 + 登记理由与撤销条件**。
> 「零补丁」不是口号，是能被审计的清单。
>
> 上游：`upstream/ZCode`（`github.com/zai-org/ZCode`，当前钉 `82a618d4` v4.2.0）。
> 补丁由 `engine/build-engine.mjs` 开头的 `applyUpstreamPatches()` 按文件名顺序逐个 `git apply`；
> 已经打过的（`git apply --reverse --check` 能过）跳过；两边都对不上就报错，不带着半套改动去构建。

## 垫片清单

### S1 · `0001-toolset-order-and-probe.patch` —— 工具清单稳定排序 + 冻结 + 探针

| 项 | 内容 |
|---|---|
| **标记** | `ZCODE_TOOL_FREEZE`（冻结开关，默认关）/ `ZCODE_CACHE_DEBUG`（探针开关，`~/.zcode/cache-debug.flag` 存在时设） |
| **改的文件** | `adapters/src/skills/index.ts`（locale 排序→字节序）、`core/src/runtime/methods/config.ts`（getTools 加冻结/探针）、`core/src/tool/provider-visible-order.ts`（名单外本地工具也按名字排序）、**新增** `core/src/tool/tool-order.ts`（applyToolFreeze/cacheDebugEnabled/observeToolset/toolFreezeEnabled） |
| **理由** | 安卓上 ICU 的 locale 排序受进程语言影响——技能清单/工具清单的排序一变，请求前缀整段失效（缓存命中率掉）。改成字节序排序（`Buffer.compare`），和工具清单一致，不受 locale 影响。冻结（可选）让会话里第一次见到的工具集合定下来，中途新连上的工具不加入本次会话。探针记工具集指纹变化，便于对照命中率。 |
| **撤销条件** | 上游修了 locale 排序（改用字节序）或提供工具清单排序的扩展点（seam）。 |
| **自检** | **构建期**：build-engine 的 `applyUpstreamPatches()` 打补丁时 `git apply --check` 认出来（打不上/不像打过就报错）。**运行期**：`ZCODE_CACHE_DEBUG=1` 时探针记一行工具集指纹（变了才记）。 |

### S2 · `0002-git-snapshot-isomorphic-git.patch` —— git 快照 isogit 兜底

> **✅ 已于 2026-12-10 退役**——撤销条件「设备上有 git 二进制」达成：Termux git 2.56.1（files/bin/git → libzcode-git.so）在 AINOTE + P26 双机真机实验跑通全部快照命令（automaticGitEnv 同款 env 逐条验证，LD_LIBRARY_PATH 透传 ✓ 源码确认）。0002 补丁已从 patches/ 移除、快照走真 git。`vendor/isomorphic-git/` bundle 保留——modules/git 的九个 git_* 工具仍基于它（迁真 git 是后续独立工作，需先补 remote-https helper）。实验记录见 docs/04 阶段 1A-1。**配套测试 `tools/test-git-snapshot.mjs` 随退役删除**（1A-4）——它的被测对象 `isogit-fallback.ts` 随 0002 补丁移除，测试 import 它报 ERR_MODULE_NOT_FOUND；git MCP 九工具仍由 `tools/test-git.mjs` 覆盖。

| 项 | 内容 |
|---|---|
| **标记** | `ZCODE_GIT_BUNDLE`（EngineEnv 设，指 `engine/vendor/isomorphic-git/isomorphic-git.bundle.mjs`；**现仍是 modules/git 的模块开关标记**） |
| **改的文件** | `adapters/src/context/git-snapshot.ts`（execGitNoThrow 的 `executable === undefined` 分支走 isogit 兜底）、**新增** `adapters/src/context/isogit-fallback.ts`（runIsogit，只回答当前分支/远端主分支/提交用户名/状态/最近提交这几条只读命令） |
| **理由** | 设备上没有 git 二进制（Termux 的 git 缺 remote-https，且自动 git 快照不走 MCP）。`resolveGitExecutable()` 返回 undefined 时，用随引擎带的 isomorphic-git 回答「自动 git」会问的几条只读命令——工作区一旦被 init 成仓库，模型的环境信息里看到的就是真实的分支和状态，而不是「分支 HEAD、干净、没有提交」。 |
| **撤销条件** | 上游提供 git 的 seam（`resolveGitExecutable` 可注入）或设备上有 git 二进制。 |
| **自检** | **构建期**：`applyUpstreamPatches()` 打补丁时认出来。**运行期**：`ZCODE_GIT_BUNDLE` 指向的文件存在才生效（isogit-fallback.ts 读它，不存在就当没有结论）。 |

### S3 · `android-env.cjs` —— 安卓环境恢复 preload（AT_SECURE）

> 与 S1/S2 不同：S3 **不是上游源码补丁**（不走 `applyUpstreamPatches()`），是 App 预载式垫片。三派安卓壳（jackwener / fellow99 / DSHBox）全都有 preload 式垫片——蓝本的真纪律不是「零垫片」，是「垫片带标记 + 登记 + 自检 + 可列举」。

| 项 | 内容 |
|---|---|
| **标记** | 运行期日志前缀 `android-env:`（`note()` 写 stderr）+ 测试开关 `ZCODE_ANDROID_ENV_FORCE=1`；构建期 = build-engine 收集 `android-env.cjs` 进 stage（文件存在性）。 |
| **改的文件** | `engine/android-env.cjs`（~207 行）。预载方式：`node --require <引擎目录>/android-env.cjs <引擎目录>/main.mjs`，并经 NODE_OPTIONS `--require` 装进每个智能体子进程。 |
| **理由** | 安卓 App 进程由 zygote 派生带 `AT_SECURE=1`，Node 把进程当特权进程，凡经过原生 `SafeGetenv()` 的环境变量读取都被拒绝（`process.env` 里仍看得到）。android-env.cjs 在 ZCode 加载前恢复：TMPDIR（安卓无 `/tmp`）、NODE_COMPILE_CACHE（V8 代码缓存）、NODE_EXTRA_CA_CERTS（App 导出的系统 CA）、时区（安卓无 TZ / `/etc/localtime`，ICU 跑 UTC）、平台标识（出站请求 `android-arm64` → `darwin-arm64`，官方接口只认桌面版取值）。做法来自 DSH-Android 的 android-env.cjs。 |
| **撤销条件** | 上游 ZCode 修了 `SafeGetenv` 行为（不再拒绝读环境变量）或提供 env 注入 seam。**平台标识伪装（darwin-arm64）是最该单独标注的一条**——它是「出站请求标识」而非「环境恢复」，上游若提供 platform 声明 seam 可单独撤销。 |
| **自检** | **构建期**：build-engine 收集 android-env.cjs 进 stage。**运行期**：第 8 段记一行垫片清单（`shims: S1 + S2 + S3`）+ `android-env: … restored …` 日志（Node 本来就尊重环境变量的进程里不产生任何改动）。 |

### S4 · `0003-agent-and-session-idle-reclaim.patch` —— 智能体/会话/插件进程空闲回收

| 项 | 内容 |
|---|---|
| **标记** | 五个环境变量（全可调，`|| 默认` 即生效、**不需 EngineEnv 接线**）：`ZCODE_SESSION_RESIDENT_TARGET`（默认 2）/ `ZCODE_SESSION_RESIDENT_HIGH_WATER`（默认 4）/ `ZCODE_SESSION_RESIDENT_IDLE_MS`（默认 5 分钟）/ `ZCODE_AGENT_IDLE_TIMEOUT_MS`（默认 30 分钟）/ `ZCODE_PLUGIN_AGENT_IDLE_TIMEOUT_MS`（默认 10 分钟）。 |
| **改的文件** | `bootstrap/src/zcode-protocol/session-resident-pool.ts`（常驻池 8/16/10 分钟 → 2/4/5 分钟）、`services/src/node.ts`（`createZCodeAgentService` 传 `idleTimeoutMs: 30 分钟`——智能体进程本身空闲整棵回收，含挂在它下面的 MCP 子进程）、`services/src/zcode-agent/zcodeAgentService.ts`（插件管理进程 10 分钟回收）。 |
| **理由** | 手机上内存和后台清理都比桌面紧。官方桌面版不传 idleTimeoutMs、智能体进程永不回收——每个工作区约 200MB、每个会话还挂着四个工具服务，打开过的都留下来，一天下来几十个进程、一个多 G（2026-12-09 在小小米真机上量到 24 个）。空闲就回收，**判定条件一个没改**（没在跑、没有待确认、没有排队、没有界面在订阅才算空闲），正在用的不会被收，只是用完 5 分钟就退。会话状态全部落盘 SQLite（M4 5.1 已验证可恢复），回收不丢状态。 |
| **撤销条件** | 上游把 `idleTimeoutMs` 变成默认或配置项（不用再打补丁接常数）。 |
| **自检** | **构建期**：`applyUpstreamPatches()` 的 `git apply --check` 认出来（t1 实测 v4.2.0/82a618d 干净，exit=0）。**真机**：观察 parked 子代理（v4.2.0 改了 parked 语义——后台子代理有工作时不结束）会不会被 30 分钟误收——判定条件没被上游改，低概率。 |

### S5 · `0004-mcp-stdio-env-strip-guard.patch` —— MCP 子进程剥护栏预载

> 2026-12-11 架构优化 C 档随 0004 落地，但当时漏了在本文件登记，2026-12-12 补上。

| 项 | 内容 |
|---|---|
| **标记** | NODE_OPTIONS 里含 `file-guard.cjs` 的 token（`stripQcodeGuardPreloads` 只认它，别处继承来的 NODE_OPTIONS 原样不动）。 |
| **改的文件** | `adapters/src/mcp/network.ts`（`buildMcpStdioEnv` 链上加 `stripQcodeGuardPreloads`）。 |
| **理由** | android-env.cjs 把 `--require=<engineDir>/file-guard.cjs` 塞进 NODE_OPTIONS，好让它继承给智能体进程和模型命令起的子进程。MCP 服务子进程（git/documents/openviking/browser/python）是纯工具服务、不跑模型命令，不需要文件护栏——从它的 NODE_OPTIONS 里剥掉 file-guard 那一项，省每个 MCP 进程一份护栏加载。根因：`sanitizeZCodeRuntimeEnv` 剥 NODE_ENV/PROXY/CA/CUA/OTEL/telemetry 但**不剥 NODE_OPTIONS**，护栏预载一路继承给全部 MCP 子进程。 |
| **撤销条件** | 上游 `buildMcpStdioEnv` 提供 NODE_OPTIONS 过滤 seam，或护栏预载改走别处注入。 |
| **自检** | **构建期**：`applyUpstreamPatches()` 的 `git apply --check` 认出来（幂等：已打过走 `--reverse --check` 跳过）。 |

### S6 · `0005-android-shell-path-bootstrap.patch` —— 安卓 shell PATH 引导串降级成兜底

| 项 | 内容 |
|---|---|
| **标记** | `process.platform === "android"`（检测；无新环境变量、无 EngineEnv 接线）。 |
| **改的文件** | `services/src/runtime-tools/runtimeLoginShellEnvCapture.ts`（`buildShellBootstrapPath`：安卓上把 `DEFAULT_POSIX_BOOTSTRAP_PATH` 从前置 `prependPathEntries` 改成追加 `appendPathEntries`）。 |
| **理由** | 服务端的 login-shell 环境捕获（`captureLoginShellEnvSnapshot`）给探测 shell 拼一个通用系统默认串（`/usr/local/sbin:…:/bin`）**前置**到 PATH——本意是 GUI/remote 进程的 PATH 不经 login shell 初始化时给探测 shell 兜底。但捕获到的 PATH 经 `buildRuntimeProcessEnvPatch` 的 `pathBase = loginShellPath` 写回服务端 process.env（`initializeRuntimeProcessEnv` 的 `Object.assign`），智能体、sshd、MCP 子进程全部继承。安卓上这个默认串抢在引擎自带的 `files/bin` 前面，`/bin/curl`（→`/system/bin`，BoringSSL 缺 `EVP_MD_CTX_create`）遮住 `files/bin` 的好 curl——模型照 android-cli 技能写 `curl` 就命中坏副本。安卓引擎 PATH 已完整（`files/bin:/system/bin:/system/xbin`，EngineEnv.kt），引导串降级成兜底（追加在引擎 PATH 之后）即可；桌面/GUI 的捕获逻辑不变。N5 真机快照 `export PATH=` 实测前置了默认串（`/usr/local/sbin:…:/bin` 在 `files/bin` 前）。 |
| **撤销条件** | 上游给 login-shell 捕获一个不污染捕获结果 PATH 的探测 env，或提供平台感知的 bootstrap seam。 |
| **自检** | **构建期**：`applyUpstreamPatches()` 的 `git apply --check` 认出来（v4.2.0/82a618d4 实测正反向都过）。**真机**：N5 重启后看快照 `export PATH=` 首位是不是 `files/bin`（`command -v curl` 落在 `files/bin`）。 |

### S7 · `0006-agent-identity-qcode.patch` —— 智能体自述产品名跟着客户端品牌走（QCode）

| 项 | 内容 |
|---|---|
| **标记** | `You are QCode`（字符串字面量，压缩后保留；build-engine 垫片自检查它）。 |
| **改的文件** | `core/src/context/sections/cli-prefix.ts`（`CLI_PREFIX_PROMPT`："You are ZCode, an interactive agent" → "You are QCode, an interactive agent"）；`core/src/context/sections/env-info.ts`（git 会话上下文的归属行 "ZCode attached this context automatically" → "QCode attached …"）；`core/src/subagent/explore.ts`（Explore 子智能体自述 "You are ZCode Explore … for ZCode CLI" → QCode）；`core/src/subagent/general-purpose.ts`（general-purpose 子智能体自述 "You are an agent for ZCode CLI" → QCode）；`core/src/runtime/methods/workspace-generate-text.ts`（探针自述 "You are ZCode connectivity probe." → QCode，2026-12-12 教授「全面 QCode 化」补上）。 |
| **理由** | 系统提示词的第一段就是智能体的自述——上游硬编码 "You are ZCode"，问 QCode 的 agent「你是谁」它答 ZCode（2026-12-12 教授报的）。QCode 是独立品牌的客户端（app 名 涂鸦zcode→QCode 同一事由），自述和归属行的产品名跟着客户端品牌走；Explore/general-purpose 两个内置子智能体的自述同款，子智能体的转写界面里看得见，一起改。三处刻意不动：`sections/desktop.ts` 的 "ZCode Desktop Context"（只在 host 带 `runtimeSurface=desktop_local_host` / `serviceAuthorityMode=desktop-attached-remote` 事实时注入——QCode 引擎两个都不设，agent 保持 terminal 面，这段不出现）、`tool/handlers/agent.ts` 的 `capability: "…launching a ZCode subagent"`（内部字段，不进模型可见的 description——Agent 工具的 description 本身不含 ZCode）、MCP 工具名（`mcp__zcode_*`，内部管线不是身份——**2026-12-12 教授拍板「全面 QCode 化」后另案改 qcode_***，见 S7 补记）。 |
| **撤销条件** | 上游给身份/产品名一个 seam（客户端声明自己的品牌名），或 QCode 品牌收回 ZCode。 |
| **自检** | **构建期**：`applyUpstreamPatches()` 的 `git apply --check` 认出来 + 垫片自检标记 `You are QCode`（build-engine.mjs S7）。**真机**：问 N5 agent「你是谁」，答 QCode。 |

## 加/改垫片的步骤

1. 在 `upstream/ZCode` 里改源码；
2. 从仓库根目录生成：
   ```bash
   cd upstream/ZCode
   git add -N <新文件…>          # 新增的文件要先登记意图，diff 里才有
   git diff -- <文件…> > ../../engine/patches/000N-xxx.patch
   git reset -q -- <新文件…>
   ```
   > **坑（0006 于 2026-12-12 实测）**：`upstream` 是符号链接，指向旧工作区的 `upstream/`（真 checkout 在 `2026-12-07-00-45-42/zcode-P26/upstream/ZCode`，那是个独立的旧 git 仓库）。路径里的 `..` 由内核按**真实 cwd** 解析、不走 bash 的 PWD 字符串——`cd upstream/ZCode` 后写 `../../engine/patches/` 会落到**旧工作区**的 engine/patches 里，本仓库 `git add -A` 收不到、`applyUpstreamPatches` 也认不到（构建日志只有旧补丁的 "already applied" 行、缺新补丁的行就是信号）。稳妥：重定向目标用**绝对路径**，或先回仓库根再 `git -C upstream/ZCode diff`。
3. 验证正反向都能应用：
   ```bash
   cd upstream/ZCode
   git apply --reverse --check ../../engine/patches/000N-xxx.patch && git apply --reverse ../../engine/patches/000N-xxx.patch
   git apply --check ../../engine/patches/000N-xxx.patch && git apply ../../engine/patches/000N-xxx.patch
   ```
4. **在本文件登记**（标记/改的文件/理由/撤销条件/自检）。
5. 升级上游后先跑一次构建：补丁打不上会明确报错，按提示重做补丁 + 更新本文件。

## 和 DSH-Android 的对照

| 维度 | DSH-Android（fellow99 版） | QCode |
|---|---|---|
| 垫片数 | 5 条（S1-S5，全是平台能力缺失的等价替代） | 3 条（S1-S3；S3 是 preload 式垫片，三派安卓壳全有） |
| 标记 | 唯一标记字符串 + 启动期自检断言 | 环境变量/日志标记 + 构建期/运行期自检 |
| 登记 | 每条垫片登记理由与撤销条件 | 本文件（SHIMS.md） |
| 性质 | 平台能力缺失的等价替代（flock/sharp/require-builtin/fsync/fs-link） | 平台能力缺失的等价替代（ICU locale 排序 / git 二进制 / AT_SECURE 环境恢复） |

**zcode 的 3 条垫片和 DSH 的 5 条性质一样**——都是「平台能力缺失的等价替代」，不是业务补丁。所以它们可枚举、可标记、可撤销、可审计。