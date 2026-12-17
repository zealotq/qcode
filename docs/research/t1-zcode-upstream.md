# T1：ZCode 上游现状与重建目标（社区调研）

> 2026-12-10 · 线程 1/4 · 方法：GitHub API（api.github.com + gh CLI）+ raw.githubusercontent + 本地克隆 fetch 实测 + 官网/changelog WebFetch + 内部文档交叉验证。
> 标注约定：**【实证】**= 本次调研直接验证（API 响应 / 本地 git 命令 / 文件内容）；**【推测】**= 由证据推断。

---

## ① 一句话结论

**截至 2026-12-10，上游 zai-org/ZCode 默认分支 main 的 HEAD 就是 v4.2.0 sync commit `82a618d`（2026-12-07，Source-Commit `1fef1eb9`），之后零 push；tags/releases 仍只到 v4.0.0（v4.2.0 未打 tag、无 GitHub release），但官网 zcode.z.ai 已发 4.2.0 全平台下载（含 Linux beta）。QCode 引擎基线 v4.0.0 落后 2 个版本（v4.1.2 + v4.2.0）：1,315 文件、+137,744/-14,719 行。本地实测三个补丁在 v4.2.0 上的重放代价——S1 toolset-order 干净应用（exit=0）；S2 git-snapshot 文本级 3-way 干净应用、但上游新增的 filter-driver 探测会短路 isogit 的 status 兜底（需补一个小 hunk，或学竖屏线 1.6.2 用真 git 直接退役）；竖屏线 0003 空闲回收也干净应用。v4 协议线格式变更几乎全是 optional/新增字段（上游在 schema 注释里明写「旧 App 不认识即忽略」的兼容纪律）→ 重建总代价约 2-4 天，且现在正是窗口期：下一次 sync（v4.3?）按历史节奏预计 12 月中下旬到来，越晚追漂移越大。**

---

## ② 上游版本现状（带证据）

### 2.1 仓库元数据【实证】

来源：`GET https://api.github.com/repos/zai-org/ZCode`（2026-12-10 查询）

| 项 | 值 |
|---|---|
| full_name | zai-org/ZCode（组织 zai-org = 智谱/Z.ai） |
| description | "Z.ai's coding agent harness. Powerful, intelligent, extensible." |
| default_branch | **main** |
| **pushed_at** | **2026-12-07T11:13:55Z** ← 最后一次 push 就是 v4.2.0 sync |
| created_at | 2026-09-20T12:01:16Z |
| stars / forks | 9,133 / 2,854 |
| open_issues | 11 |
| license | Apache-2.0 |
| homepage | https://zcode.z.ai/ |
| size | 154,833 KB（≈151 MB 全历史） |

### 2.2 main 分支完整 commit 链（13 个，线性无 merge）【实证】

来源：`GET /repos/zai-org/ZCode/commits?sha=main&per_page=30`

| commit | 版本 | 日期 | 备注 |
|---|---|---|---|
| 77432b6d | Initial commit | 2026-09-20 | |
| 872ad960 | feat: open source | 2026-09-20 | |
| 29628c9a | v3.14.3 | 2026-09-24 | tag |
| aac47556 | v3.15.1 | 2026-10-10 | tag |
| 0a1fc56d | （sync） | 2026-10-19 | |
| 3c5b2276 | （sync） | 2026-10-20 | |
| a60ba6a7 | （sync） | 2026-10-30 | tag v3.17.1 |
| a9fe401e | v3.17.2 | 2026-11-03 | tag |
| b95ebaff | v3.18.0 | 2026-11-11 | |
| c5904686 | v3.18.1 | 2026-11-12 | |
| fec97590 | v3.18.2 | 2026-11-13 | tag |
| **a4b44451** | **v4.0.0** | **2026-11-23** | **tag + release（QCode 基线）** |
| **82a618d4** | **v4.2.0** | **2026-12-07** | **← main HEAD，无 tag 无 release** |

- `commits?since=2026-11-23T07:00:00Z` 只返回 **1 个 commit**（82a618d）→ **v4.0.0 之后到 2026-12-10 没有任何新提交**。【实证】
- 82a618d 完整信息【实证】：`Source-Commit: 1fef1eb9a8b3ef6d46f5ef1ca617eef8204a1688`、`Source-Sync: zcode-open-source-v1`、单父（parent = a4b4445141eb）、stats `total 152,463 / +137,744 / -14,719`。
- **82a618d 在不在默认分支历史里？——在，它就是 main 的 HEAD。**【实证】

### 2.3 tags 与 releases【实证】

来源：`GET /repos/zai-org/ZCode/tags`、`GET /releases`

- **tags（6 个）**：v4.0.0（a4b4445141eb）、v3.18.2、v3.17.2、v3.17.1、v3.15.1、v3.14.3。**没有 v4.1.x / v4.2.x / v4.3 tag。**
- **releases（5 个）**：最新 = v4.0.0（published 2026-11-23T08:14:37Z），7 个 assets：mac-arm64/mac-x64 的 dmg+zip、win-arm64/win-x64 的 exe、SHA256SUMS。**GitHub release 不含 Linux**；**v4.2.0 无 release**。
- 结论：上游的发布节奏是「GitHub sync commit 为准、release/tag 滞后」——v3.18.0/v3.18.1 也一直没有 tag（只有 v3.18.2 有）。**追主线应钉 commit 而不是钉 tag。**【实证+推测】

### 2.4 branches【实证】

来源：`GET /repos/zai-org/ZCode/branches`

- **main**（82a618d）
- **feat/ui-plugin**（662c30bea4e8，2026-09-29，"feat: add UI plugins and Gen UI"，作者 wuweiqi \<weiqi.wu@aminer.cn\>，父 = 29628c9a 即 v3.14.3）——9 月的老分支，UI 插件/Gen UI 内容已随后续 sync 进入 main（v4.2.0 树里有 UI_PLUGIN.md、packages/ui-plugin 相关文档与 browser-use-plugin）。不是活跃开发分支。【实证】

### 2.5 官网 zcode.z.ai【实证，WebFetch 2026-12-10】

- 下载页全平台 **v4.2.0**：CDN `cdn-zcode.z.ai/zcode/electron/releases/4.2.0/{macos-arm64,macos-x64,windows-x64,windows-arm64,linux-x64,linux-arm64}/`；**Linux 标 Beta**（deb/rpm/AppImage）。
- changelog 在 `zcode.z.ai/cn/changelog`；hero 文案「Z.ai 官方 **GLM-5.4** Agent Harness，多智能体开发更进一步」；GLM-5.3-Flash 管多模态；支持微信/飞书/Telegram 远控 bot；Electron 应用；发布方北京智谱华章。
- 本地交叉验证：`/home/zealotq/WorkBuddy/2026-12-08-23-44-52/ZCode-4.2.0-linux-x64.deb`（211 MB，2026-12-09 下载）——**官网 Linux beta 包已到手**，里面就是 v4.2.0 的 server/agent 产物，可作重建对照。【实证】

### 2.6 官方 changelog 版本日期【实证，WebFetch zcode.z.ai/cn/changelog】

| 版本 | 官网日期 | 内容（摘要，详见③） |
|---|---|---|
| **v4.2.0** | 2026-12-08 | 加油包购买、**官方 Google API + Gemini 4 参数**、MiniMax M4 + TokenHub 聚合入口、应用打开文件进当前会话+图片预览、子代理名校验；修复：重复循环、Windows 卸载清单校验、**升级数据迁移韧性**、**memory 文件编辑默认模式需确认**、workflow 脚本命令限制、无效 API key 报错、远端服务器升级状态、Z.AI 登录 token 保存、SFTP 断连、分支对比、冲突文件 diff、**项目 memory 读错位置**、**反馈日志脱敏**、hooks 缺入口指引、**超长 description 技能可加载**、残留 worktree 重删、登录页语言、**会话附件上限 8→10（对齐移动端）**、分组工具记录图标 |
| **v4.1.2** | 2026-12-01 | **远程项目 worktree**（设置页管理）、右栏新标签页、**文本/PDF/视频/Office 附件右栏预览**、**MCP 设置「同项目跨会话共享一个进程」开关**、GLM-5.4 主+子代理默认自动配 GLM-5.3-Flash、**后台子代理回复后继续自己的任务**、**PDF 超 10 页分页引用**、浏览器任务可控 Chrome/Edge+默认浏览器设置、**agent 最新文件变更保留**、并行任务分阶段计数、目录/变更区 Git 菜单、5 个新 UI 语言、大文本预览 512KB、浏览器最近访问缩略图、会话标注不再限 8、JS 跨调用变量提示、分享停止/删除警告；修复：特殊字符会话冻结、**技能目录不可读条目崩溃**、代码块颜色、待更新恢复、Windows 更新校验、worktree 复制、浏览器接管、**手机/网页远控可开 worktree 内任务**、编辑重发回滚选项、草稿恢复、侧栏滚动、Windows 源工作区会话恢复、远端 Windows 命令行识别、.ts 误判视频、行内链接、代码注释、评论框、文件右键菜单、**Git filter 仓库不再触发外部程序**、未推送统计、手动归档、自定义模型档位、**会话创建 API 可指定思考档位**、仓库导航、错误语言、自动化/插件市场窗口按钮、模型切换提示、内置浏览器本地文件预览、预览写回校验 |
| v4.0.0 | 2026-11-23 | GLM-5.4 上 Coding Plan、插件商店按地区、workflow 按需启用、文档/表格/演示插件免视觉验收；修复：会话启动挂起、切模型丢上下文、归档批删、/workflow 提示、自动化 Run Now 报错、错误详情、adb 命令解析 |

### 2.7 README 更新记录（82a618d 树内）【实证】

`raw.githubusercontent.com/zai-org/ZCode/82a618d.../README.md` 第 18-20 行：
- **2026-12-07：更新至 ZCode v4.2.0 版本**
- **2026-12-07：更新至 ZCode v4.1.2 版本**
- 2026-11-23：更新至 ZCode v4.0.0 版本

→ **一个 sync commit（82a618d）覆盖 v4.1.2 + v4.2.0 两个内部版本**，与内部分析文档的推测一致。【实证】

### 2.8 sync 节奏【实证+推测】

13 个 commit / 78 天（9-20 → 12-07）。版本 sync 间隔：v3.14.3→v3.15.1 约 2.5 周；v3.15.1→v3.17.1 约 3 周；v3.17.2→v3.18.0 约 1 周；v3.18.2→v4.0.0 约 1.5 周；**v4.0.0→v4.2.0 整 14 天**。【推测】下一次 sync（v4.3?）按节奏预计 **2026-12 月中下旬**——但 pushed_at 显示 12-07 后已静默 3 天，也可能顺延。

### 2.9 官方 ZCode 与涂鸦两线 + QCode 的版本全景【实证】

| 线 | 仓库 | HEAD / 最新 tag | 最后 push | 引擎基线 | 引擎补丁 |
|---|---|---|---|---|---|
| **官方** | zai-org/ZCode | main `82a618d`（v4.2.0 sync）/ tag v4.0.0 | 2026-12-07T11:13:55Z | — | — |
| **方屏线** | TANGZHUO12/zcode-P26（MIT，★1） | `30fae09` = tag **v1.5.7** | 2026-12-07T15:06:16Z | **v4.0.0**（a4b4445） | 0001 toolset-order + 0002 git-snapshot-isogit |
| **竖屏线** | TANGZHUO12/zcode-android（MIT，★2） | `5648554` = tag **1.6.2**（versionName "1.6.2"） | **2026-12-10T00:43:10Z（当天！）** | **v4.0.0**（0003 补丁 pre-image blob 与 a4b4445 逐一吻合：session-resident-pool `c9a2bdbe`、node.ts `5b4b636f`、zcodeAgentService `902bbb07`） | 0001 toolset-order + **0003 agent-and-session-idle-reclaim**（1.6.1）；**0002 在 1.6.2 退役**（真 git 2.56.1 自编 + Node https 助手 + ELF 启动器替换九个 git_* 工具） |
| **QCode** | 本地（erhai-inherit/zcode-P26 系） | 1.6.1，git main 53 提交 | 2026-12-09（APK qcode-2026120918） | **v4.0.0**（engine-version.txt：`zcode 4.0.0 a4b4445141eb 2026-12-08`） | S1 toolset-order + S2 git-snapshot（= 方屏线 0001+0002） |

- 方屏线 10 个 tag：v1.3 → v1.5.7；竖屏线 16 个 tag：v1.3 → 1.6.2（1.5.5/1.5.7/1.5.8/1.5.9/1.6.0/1.6.1/1.6.2 用无 v 前缀 tag）。【实证】
- 竖屏线 1.6.x 演进（commit 信息）：1.5.8 终端+NAS+原生护栏+Termux bash+浏览器标签页 → 1.5.9 泛办公+Go 工具链+文档查看 → 1.6.0 JDK/Kotlin/Gradle 项目级依赖+GCC+多模态读图 → 1.6.1 Python 装包+PDF 导出修复+7zz+**进程空闲回收**+Python 原生护栏 → **1.6.2 真 git 替换九个 git_* 工具 + Office 转 PDF（document_pdf）**。【实证】
- **同步滞后**：涂鸦两线的引擎都停在 v4.0.0，与官方差 2 个版本/152K 行——**QCode 不是唯一落后的，整个安卓生态都落后**。竖屏线壳层活跃（当天还在发版）但引擎基线没动过。【实证】
- 竖屏线 engine/ 比方屏线多：git-core/（真 git）、git-tools.mjs（1.6.2 迁移逻辑）、go-tools/go-wasi、java-tools、gcc-tools、project-deps.mjs（61KB）、terminal-gateway.mjs（20KB）、node-pty、allowlist.mjs、guard-rules.cjs、deps/termux-deb.mjs；vendor/ 只剩 office+pnpm（**isomorphic-git 已撤**）。build-engine.mjs 的 pnpm 命令与方屏线完全相同（`@zcode/cli... build` + `build:desktop-agent` + `@zcode/server exec tsup`）。【实证】
- 竖屏线 1.6.2 真 git 的迁移设计（engine/git-tools.mjs 头注释）：prepareGitTools() 引擎启动时、服务端起来之前调一次；① 清掉旧 isogit MCP 登记（mcp.servers.zcode_git + 免确认项，每启动都清）；② 令牌从 ~/.zcode/git-credentials.json 迁到 ~/.git-credentials（credential.helper=store，先写新读回核对再删旧）；③ 默认配置三项（init.defaultBranch/core.quotepath/credential.helper，用户设过不动）；④ core.hooksPath 指到空目录（钩子默认不跑）。git-core/README：libzcgit.so 由 tools/build-git.py 自编（git 2.56.1），files/bin 建 git/git-upload-pack/git-receive-pack/git-upload-archive 链接，GIT_EXEC_PATH/GIT_TEMPLATE_DIR 指向 git-core/。【实证】
- **QCode 本地已有 Termux git**：android/prebuilts/termux-tools/termux-links.json 共 **228 个链接**，含 `git/git-receive-pack/git-upload-pack/git-upload-archive → libzcode-git.so`、`git-shell → libzcode-git-shell.so`；EngineInstaller.linkTermuxTools 装到 files/bin；EngineEnv PATH 首位就是 files/bin。但 EngineEnv.kt 第 87-89 行注释仍写「手机上没有 git 程序」并设 ZCODE_GIT_BUNDLE（S2 退路）——**注释是 1.5.2 时代的，Termux git 是 12-07 后加的；S2 在 QCode 上可能已是死代码（fallback 只在 executable===undefined 时触发），需真机确认 Termux git 是否真能被引擎快照路径找到并跑通**。【实证+推测】

---

## ③ v4.0.0 → v4.2.0 关键变更（按对安卓重建的影响排序）

### 3.0 总规模与分布【实证，本地 `git diff --name-status a4b44451 82a618d4`】

**1,315 文件**（269 A / 20 D / 1,025 M / 1 R084），+137,744 / -14,719。区域分布：

| 区域 | 文件数 | 对安卓重建的意义 |
|---|---|---|
| apps/zcode-cli/packages（core 93+57t、bootstrap 40+57t、adapters 36+35t、contracts 15、dynamic-workflow、cli、browser-use-plugin、android-emulator-plugin） | 374 | **引擎本体**（agent zcode.cjs 的构建图） |
| packages/desktop（test/e2e 240+、src 50、resources 14、scripts 11） | 315 | 桌面壳（Electron）——安卓不直接受影响，e2e 夹具是行为规格参考 |
| packages/ui（src 237、test 17） | 254 | 共享 UI（React）——安卓原生界面不直接用，观感/功能对照参考 |
| packages/services（src 69） | 69 | **服务端业务服务**（git/worktree/feedback-privacy/bots/conversation-share…）——进 engine 的 server 构建 |
| packages/shared（src 58） | 58 | **zcode-protocol-v4 线格式 + 共享契约**——RPC 协议漂移的主战场 |
| apps/zcode-cli/docs（design/v2 17 + 其他） | 19+ | 设计文档（变更的权威说明） |
| packages/zcode-server-cli（7）、web（5）、client（3）、server（3） | 18 | 服务端入口/远控 |
| 根（patches/ 11、config/provider、specs、docs、.agents、mise 等） | ~20 | 依赖补丁、provider 目录、统一发行规格 |

### 3.1 第一梯队：直接命中重建面（补丁目标 + RPC 协议 + 构建）

#### (1) git-snapshot.ts +135/-12 —— **S2 补丁目标，实测冲突**【实证】

上游变更内容（filter-driver 安全加固，对应 changelog v4.1.2「Git filter 仓库不再触发外部程序」+ meta-user-context.md 文档化）：
- 新增 `readHardenedGitStatusOutput()`：自动 status 前先跑 `git config --includes --null --name-only --get-regexp '^filter\..*\.(clean|smudge|process|required)$'` 探测全部作用域的 filter driver；发现 driver 就用 `-c filter.X.clean= ""` 等覆盖（不含 `=` 的）或 GIT_CONFIG_COUNT/KEY_n/VALUE_n 环境变量（含 `=` 的，需 git ≥ 2.31，`supportsSnapshotGitConfigCount` 判定）；探测失败/解析异常 **fail-closed 不跑 status**。
- `execGitNoThrow` / `automaticGitArgs` / `automaticGitEnv` 都加了第 4 参 `extraConfigPairs`。
- 新导出 `parseSnapshotGitFilterDrivers`、`supportsSnapshotGitConfigCount`。

**S2 重放实测**（在 /tmp/zcode-v420 worktree，82a618d 检出）：
- `git apply --check 0002` → **失败**：`git-snapshot.ts:208` 上下文对不上（execGitNoThrow 签名变了）。
- `git apply --3way 0002` → **成功，0 个冲突标记**（pre-image blob 52aa3ca9 在浅克隆里存在，3-way 合并干净）。
- **但有一个语义坑**：3-way 重放后，`readHardenedGitStatusOutput` 的探测命令 `config --includes ...` 走 `execGitNoThrow` → S2 的 `executable === undefined` 分支 → `runIsogit()` 只认 symbolic-ref/show-ref/config user.name/status/log 六类，**`config --get-regexp` 不认 → 返回 undefined → probe.code === undefined → `probe.code !== 0 && probe.code !== 1` 成立 → 直接 return ""**。即：**无 git 二进制的设备上，分支/主分支/用户名/log 四项快照的 isogit 兜底仍然工作，唯独 status 快照被新探测短路成空**（模型看到「无变更」）。
- 修法（二选一）：
  - **(a) 补一个小 hunk**：`readHardenedGitStatusOutput` 开头加 `const executable = await resolveGitExecutable(); if (executable === undefined) return (await runIsogit([...GIT_STATUS_SNAPSHOT_ARGS], workingDirectory)) ?? "";`（isogit-fallback.ts 本身零冲突，statusMatrix 分支现成）。
  - **(b) 退役 S2**：竖屏线 1.6.2 的答案——设备上放真 git（QCode 已有 Termux git 228 链接；或照竖屏线自编 2.56.1 + Node https 助手）。真 git 在 PATH 上时 `resolveGitExecutable()` 找得到，S2 整条退路不再触发。**注意 (b) 的前提是真机验证 Termux git 能被引擎快照路径跑通**（EngineEnv 注释「手机上没有 git 程序」暗示 1.5.2 时代跑不通，12-07 加 Termux 打包后未验证过）。
- 安全视角：v4.2.0 的 filter 加固对安卓是**白赚的**——Termux git/真 git 时代，仓库 `.gitattributes` 里恶意 filter driver 不再能借自动 status 执行外部程序。【实证】

#### (2) skills/index.ts +48/-7 —— **S1 补丁目标，实测干净**【实证】

上游变更：① 扫描失败分级——非插件根下单个条目读不出只跳自己并记 `skill_scan_failed` 诊断（onEntryError 回调），ENOTDIR 视为常态缺失不报；插件根保持整根失败；② description 超 1024 字符**截断加载**（truncateDescription，防 UTF-16 代理对切断）而不是丢弃整个 skill，诊断降为 warning；③ scanSkillRoot 加 options 参。
- S1 改的是 `listSkills` 返回处的 `toSorted`（localeCompare → Buffer.compare 字节序）——**上游没动排序**，区域不重叠。
- **`git apply --check 0001` → exit=0，干净应用**（实测）。S1 的另两个目标文件 `core/runtime/methods/config.ts`、`core/tool/provider-visible-order.ts` 在 v4.2.0 **零改动**（diff --stat 六文件里只出现 git-snapshot.ts 和 skills/index.ts），新增文件 tool-order.ts 无冲突。
- 协同收益：上游的「超长 description 截断」+「扫描失败分级」正好强化 S1 的「技能清单稳定」主题（changelog v4.2.0「Skills with very long descriptions now load properly」）。【实证】

#### (3) 0003 agent-and-session-idle-reclaim（竖屏线 1.6.1，QCode 若跟进空闲回收需要）——**实测干净**【实证】

- 目标文件：session-resident-pool.ts（**v4.2.0 零改动**）、packages/services/src/node.ts（87 行变更）、zcodeAgentService.ts（86 行变更）。
- `git apply --check /tmp/0003.patch` → **exit=0**：node.ts 的上游变更在 managed-worktree/cua/quitBlocker 区域，`createZCodeAgentService({credentialCipherProvider, ...})` 调用点上下文未动；zcodeAgentService.ts 的 `waitForSpawnAdmission` 附近未动。
- 语义注意：v4.2.0 改了 session-runtime-lifecycle.md（**后台子代理 parked 语义**：运行结束关 child runtime、后台启动的子代理有后台工作时进 parked 不结束；`onResidencyWorkChanged` 回调在命令队列清空时也调用）——与 0003 的空闲判定同属 residency 主题，**判定条件没被上游改**（0003 只改三个常数 + 加 idleTimeoutMs 传参），但真机验证时应顺带看 parked 子代理会不会被 30 分钟回收误伤。【实证+推测】

#### (4) RPC 协议线格式（packages/shared/src/zcode-protocol-v4/，8 文件）——**几乎全 additive**【实证】

| 文件 | 变更 | 兼容性 |
|---|---|---|
| transport.ts | 新通知 topic `v4/telemetry/turn-failure`（失败轮归因，live-only）；file changes row +`discontinuous?`；**attachment read mediaType 放宽**（isTextLikeMimeType ∪ isOfficeMimeType ∪ octet-stream，原来只 image/video/pdf/text-plain） | 旧 App 不认识新 topic 即忽略；新字段 optional |
| command.ts | editUserQuery payload +`replacementKind?/contextAttachmentCount?/genUiContext?/context_refs?/source?`；rewind 结果 +`replacementKind?` | 全 optional |
| submission.ts +117 | 新 `parseV4VisibleSlashCommand`（/compact、/goal resume\|replace\|pause\|clear\|show）、`parseSelectionSideSlashCommand`（/side、/btw 选区侧会话） | 纯新增 |
| snapshot.ts | +`clientId?`（primaryTurn 输入，sessions-index 派生 activeInputClientId 供**手机推送识别 ZBot 派发**，mobile-event-push.md §3.3）；+`parked?`（后台子代理）——**注释明写：「用可选字段而不是 status 新值：status 是闭集，加值会让旧桌面拒收整帧」** | optional |
| sessions-index.ts | +`activeInputClientId?`——「optional 兼容旧 frame / 旧 CLI，缺失按非 ZBot 处理」 | optional |
| delta.ts | +`latestFileChanges`（nullable optional）、+`activityAvatarDismissed?` | optional |
| rows.ts | +`version?/discontinuous?/inputKind?`（sendText\|sendGoalCommand） | optional |
| telemetry.ts | `turnFailureTelemetrySchema`——「绝不能扩展 strict 的 turn.terminal 分支……走独立通知，旧 App 不认识即忽略」 | 独立通知 |

**结论：v4.2.0 引擎对 v4.0.0 时代的 Kotlin 壳是向后兼容的**——上游在 schema 注释里明写了兼容纪律（optional 字段、独立通知、闭集 status 不扩值）。6 个 service 的对照是「**新功能要不要 opt-in**」，不是「**断链要不要修**」。【实证】

#### (5) 引擎侧协议实现（apps/zcode-cli/packages/bootstrap/src/zcode-protocol*，21 文件，合计约 +2,444/-626 含 contracts）【实证】

- **v4-bridge.ts（217 行变更）**：replacement input 语义（resolveEditedInput；kind = createSelectionSideSession/resumeGoal/compact 的分派）、sharedContextRefs/source 透传、compact 的 delivery 强制 startNow、settleCompactCommandInput（timeline 来源的 compact 回执落账 + memory pin 释放）、targetCwd/worktree 信任身份解析重构（ownerProjectPath）。**全部是服务端内部逻辑，不改线格式。**
- product-projection.ts 371 行、canonical-intent-replay.ts 319 行、fork-edit-retry.ts 288 行（+118/-170 重写）、transcript-hydration.ts 98 行、goal-compact.ts 94 行、subagent-session-query.ts 86 行、server-operations.ts 74 行、workspace.ts 56 行、v4-gateway.ts 46 行、cold-file-change-summaries.ts 138 行、permanent-deletion.ts 68 行、input-intent.ts 63 行、persistent-command-facts.ts 62 行、materialization 44 行、conversation-telemetry-facts +48、sessions-index-projection +6、message-mapper 22、command-inbox 14、browser-control-broker 10。
- **zcode-protocol-entrypoint.ts +44**：新 `createProtocolEffectiveModelSelectionResolver`——模型选择解析 + 缺档位补全（completeMissingReasoningLevel，内置子代理默认换 Flash 时替用户补档位）。
- **contracts/src（15 文件）**：model/index.ts +46（`ModelAnomalyGuardMarker`、`providerReplay`（只含 google 命名空间，Gemini thoughtSignature 原样回传，「其他 Provider 的 metadata 不进入这里，避免改变已有协议的回放请求」）、`pageCount`）；**media-policy.ts +92 全新**；rewind +60；session-store.port +16；session.events +15；config +12；browser-control.port +9；subagent.port +5；session.port +4；read-pdf.ts 30（分页引用）；task-output +2。
- packages/server：remote/backend.ts 5、**ssh-backend.ts 55**（QCode 的 ssh-bridge 相关面）、sourceServerProbe 29；packages/client：globals.d.ts +21、messageport +2、remoteServiceAccess +9；packages/zcode-server-cli：cli.ts 69、server-core/core.ts 58、immutableRelease 40、http.ts +23、releaseManager 28、updateReadiness 8。

#### (6) Provider 目录（config/provider/ + packages/provider/）【实证】

- **zcode-builtin.json +1,479 行**（test.json 同）：revision 53 = 在 52 之上**新增 3 个 Google 协议模板 + OpenRouter 4 个 Gemini 4 成员**；revision 52（2026-12-04，**动态下发**）= MiniMax M4 + TokenHub 聚合入口两站第三方主力型号、移除 hy4-preview。
- **关键区分**：revision 52 的型号目录是**热更新**（不发版也生效）；**revision 53 的 Google 协议模板「依赖新协议 Adapter，随客户端发版，不动态下发给旧客户端」**——即 **Gemini 协议必须 v4.2.0+ 引擎**，光热更新目录没用。【实证（current-state.md 原文）】
- provider-data-schema.ts +3：api.type 枚举新增 `google-interactions`、`google-generative-ai`。
- 新维护文档：gemini-4.md、glm-5-4.md、minimax-m4.md、tokenhub-aggregator.md（A）；README/configuration/current-state/expansion-plan/scope/validation/minimax-m31-flash（M）。规模：37 个普通 API/套餐模板、10 个固定账号 Provider、362 条模板成员（默认启用 171）。
- 回归夹具：providers.glm54.example.json、test-list.glm54.json、video-test.mp4（A）。
- **对安卓 provider service（132 行/25 fun）的影响**：模型目录热更新机制若被安卓壳复用，M4/TokenHub 不用重建就能拿到；Gemini 两协议要重建后才能在 provider 配置里出现。【实证+推测】

#### (7) 构建工具链【实证】

- **mise.toml 零改动**：Node 24.14.0 + pnpm 10.33.2（与 v4.0.0 相同）→ 交叉编译环境不用动。
- 根 package.json：version 4.0.0→4.2.0；新 script test:worktree-lifecycle；**pnpm patch 新增 `chokidar@4.0.3`**（watcher 加固：close() 后无监听者的 error 不再抛进程级未处理拒绝——skills-live-catalog.md 明写）。根 patches/ 目录共 11 个依赖补丁（@ai-sdk/anthropic、@ai-sdk/openai-compatible、pptx-renderer、rum-electron、react-xlsx、open-pencil/core、radix-ui×2、chokidar、vitest、wdio-electron-service）。
- pnpm-lock.yaml + package-lock.json 都变了 → 重建时 `pnpm install` 会拉新依赖树（**node_modules 体积/清单变化，copyRuntimeNodeModules 的官方清单要重新核对**——模块化深挖文档的升级检查点之一）。
- build-engine.mjs 的三条构建命令（`pnpm --filter @zcode/cli... build` / `build:desktop-agent` / `@zcode/server exec tsup`）在竖屏线 1.6.2 里原样未变 → 管线兼容。【实证】

### 3.2 第二梯队：安卓侧可见的功能变更（设计文档 + 新运行时代码）

按对安卓体验/行为的影响排：

1. **Google Gemini 协议接入**（google-gemini-protocols.md +219 全新，状态 L1 Implemented，2026-12-01，基线 eadc5c44f1）：两个新 api.type（generateContent 流式 + Interactions）；thoughtSignature 经 providerReplay 原样回传；**「已有三种协议的请求和存储结果保持不变」**；非目标：Vertex AI、服务端状态、Deep Research、Search grounding、文件上传 API、图像/音频输出、AI SDK 大版本升级。新测试：google-wire/google-signature-replay/google-provider-replay（+532 行）。
2. **模型异常回退 + 重复循环防护**（model-anomaly-fallbacks.md +70 全新；core 新文件 repetition-loop.ts、turn-repetition-guard.ts）：相同 tool name+stable JSON input 在最近 10 个批次拿到相同结果的提醒（阈值默认 2，`repeatedToolResultWarningThreshold` 可配）；单轮重复循环最多中断重发几次（预算默认 2/请求）；provider 异常结束、流式请求失败、上下文溢出、malformed tool call 的兜底；`x-zcode-anomaly-guard` header（repetition_loop_resend / repeated_tool_result_reminder）；**出站文本孤立代理项修复**（JSON.stringify 的 \udXXX 被严格网关 400 拒收——对走 LiteLLM/第三方网关的安卓用户是实打实的健壮性）。streaming-tool-execution-and-recovery.md：ModelRepetitionLoopError 复用流恢复路径。
3. **消息附件**（message-attachments.md +96）：**PDF 超 10 页 → 分页引用**（PdfDocumentPort.getPageCount 走 pdfinfo，与 Read 工具同规则；read-pdf.ts 契约 +30；pdf-attachment-page-limit.e2e.test.ts +610 全新）；**会话附件上限 8→10（changelog 明写「matching mobile」）**；附件预览 mediaType 放宽（文本类/Office/octet-stream）；attachment-resume-wire.test.ts +324。
4. **记忆系统**（memory/README.md +12/-16）：本地 viewer 只读 `~/.zcode/cli/memories/projects/<project-key>/memory/`（dataBaseDir 改变不迁移）；**前台 Write/Edit 写 memory 目录在默认 build 模式下必须进 permission broker 请求用户确认**（plan 模式照旧拒绝）——changelog「Memory file edits now require confirmation in default mode」。memory-file-permission.ts 模式位变更。
5. **会话持久化**（session-persistence.md +10/-6）：V4 createSession 可带 cwd；workspace ref = {workspaceKey, workspaceIdentity, workspacePath}；**worktreeSessionIds**（Host 订阅时精确提供 id，冷列表目录扫描看不到）；isLocalSessionDirectoryInWorkspace 归属判定（realpath/受管 worktree 映射/已删除 worktree 用创建时 projectID）；Windows source 历史目录 /C:/... 表示 + repairPersistedRemoteSessionPaths 窄 CAS 修复。session-persistence.test.ts +406、session-permanent-deletion.test.ts +115、sessions-index-projection.test.ts +78。
6. **子代理**（07-subagent.md +369/-52）：**parked 中间态**（后台子代理一轮结束但还有后台工作→parked，命令结束后开新一轮；status 闭集不加值，用 optional parked 字段）；task-notification 固定文案 + parked 通知；`<usage>` 块（subagent_tokens/tool_uses/duration_ms）；**主代理与子代理没有 TaskOutput**（只给 workflow actor），提醒按工具调用计审批；child-run-end.ts 新文件；subagent-directory-runtime-rebuild.test.ts +333。
7. **Bash 权限语义**（04-bash.md +24/-4、bash-tool-ast-permission-semantics.md +17/-2）：同步子代理里转后台命令的文案（final response 时终止、不再通知）；run_in_background 加「do not poll your output file」；bash-model-result-wire.e2e.test.ts +403。**与 QCode hardline.cjs（命令底线）同层**——底线是引擎外装的，协议层变更不直接冲撞，但文案/权限判定变化会影响模型行为。
8. **技能体系**（skill.md、skills-live-catalog.md）：扫描失败分级 + 诊断去重（只对上次采纳没有的记 warn）；chokidar ignorePermissionErrors + watcher bind 超时（最多 2 个 watcher 后停止）；skill-catalog-diagnostics.test.ts +160、skills-entry-errors.test.ts +185、watched-source-real-chokidar-errors.test.ts +197。
9. **命令/输入**（commands.md）：`inputSyntax: "resolved"` 标记——结构化 V4 输入由协议层裁决 kind，sendText 固定字面执行不再被解释为 /compact、/rewind、/fork；队列提升和历史重放从 canonical kind 重建标记，**不新增持久化协议字段**。
10. **日志脱敏**（logging.md + 新模块 packages/shared/src/feedback-privacy/：logRedaction.ts、tokenCountKey.ts、CONTRACT.md）：日志 payload 先过 redactor；敏感 key（apiKey/token/authorization/cookie/password/secret/credential）→ [Redacted]；**计数键白名单 isTokenCountKeyName**（inputTokens/cacheReadTokens 等原样保留，逐个列出不放行任意 *Tokens）；反馈诊断包上传脱敏共用同一白名单。changelog「Uploaded feedback logs are now sanitized; originals are not sent on failure」。**对 QCode 发布合规清单的「数据不出本机」声明是加分项。**
11. **auth-login**（auth-login.md +22/-14）：oauth:zai:access_token → Z.AI business token（/api/auth/z/login）；Desktop/Standalone 用 business token 换 Coding Plan PAT；找/建名为 zcode-api-key 的 API key；zai-business-token-cache.ts **删除**（-125，测试同删）→ server-credential-file.test.ts +85、project-token-clock-skew.test.ts +81 接替。
12. **Coding Plan 指导技能**：.agents/skills/guide-coding-plan/SKILL.md（+15 全新）。
13. **loop 用户上下文**（meta-user-context.md +10/-2）：git filter 探测的文档化（见 3.1(1)）。
14. **工具搜索**（19-tool-search.md）：TaskOutput 只出现在 workflow actor 目录；deferred 示例 TaskOutput→TaskStop。
15. **新测试基建**：model-request-well-formed(.wire).test.ts +504、deferred-call-product-projection.test.ts +311、product-projection(-cold-hydration).test.ts +361、cold-event-merge.test.ts +151、conversation-telemetry-identity.test.ts +92、protocol-effective-model-selection-resolver.test.ts +90、failure-classifier.test.ts +71、file-lock-windows-mkdir-eperm.test.ts +112、script-workflow-child-runtime.test.ts +110、dynamic-workflow-run-service.test.ts +704、cli-session-control/runtime.test.ts +721、marketplace-import-e2e.test.ts +77、session-features-workflow-command.test.ts +80、auth-login.test.ts +71/-8。

### 3.3 第三梯队：桌面/UI/services（安卓不直接构建，但值得对照）

- **packages/services（69 文件）**：managed-worktree 重构（createManagedWorktreeService→createManagedWorktreeServices + router + inventory + worktreeSupport.ts 新 + CONTRACT.md）；project-storage 新三件（migration-source-walk、startup-integrity、task-index-file-recovery）；remote-projects/server-update.ts 新；git 服务群（config、gitService、gitCommandProvider、gitEnvironmentProvider、gitCliHelpers/Repo/Types）；conversation-share 三件；bots 三件；feedbackLogArchive；highspeedCardService；workspaceHookSettingsModel；cua-permission-broker/cuaHelperInstaller.ts **删除**（重构进 @zcode/zcode-cua）；quitBlockerReporter→**worktreeActivityReporter**（onDidChangeWorktreeActivities）。
- **packages/ui（237 文件）**：GitPane 模块化（CONTRACT.md + contract.ts + module.ts + GitBranchComparisonNotices）；attachment-preview 侧栏（AttachmentPreviewSidePane + CONTRACT.md）；model-provider-section（**model-provider-google.png 新图标**）；i18n locales 10 文件（5 新语言）；App/SettingsPage/PreviewPane/WorkspaceHeader 群/UpdateStatusDialog/TaskListItem/ToolSummaryRow/ChatErrorBanner/BotsDialog 等。
- **packages/desktop（315 文件）**：**chrome-extension 桥全新**（main/browserView/chromeExtension/ 11 文件 + CONTRACT.md + resources/chrome-extension/ 9 文件 + chrome-extension-bridge-smoke.ts）——对应 v4.1.2「浏览器任务可控 Chrome/Edge」；extension-host（P1-P4 已实现，见⑤）；e2e 夹具 240+（conversation-session 69、fixtures 111、helpers 17、settings 10、browser 6、ui-shell 6）。
- **specs/zcode-unified-distribution.md**：统一 `zcode` 发行（bin/zcode.mjs 启动器；TUI 默认、`--web` 起本地 HTTP/WS 服务；`pnpm build:zcode` → dist/zcode/releases/<version>/zcode-<version>.tar.gz + checksum + latest.json + install.sh；与 build:lite 并存；TUI 资产进 agent/node_modules；provider/ 配置 + third-party notices 随 agent/zcode.cjs；6 个 SEA 目标；node-pty 共享 JS 树的 Linux resize 已知缺陷）。**对安卓的意义：官方发行管线在向「一个 launcher 带 TUI+Web」收敛，engine 构建（cli+server tsup）短期内不受影响，但值得盯着 build:zcode 是否会成为新的抽取源。**【实证+推测】
- **UI_PLUGIN.md / UI_PLUGIN.en.md**：UI 插件 = 普通插件带交互页面，走 **MCP Apps**（官方 `@modelcontextprotocol/ext-apps` SDK 2.0.0 + MCP server SDK 1.29.0，钉在 zcode-plugins 仓库 lockfile）；能力表：interactive tool results（`_meta.ui.resourceUri` + HTML resource）、session side panels（manifest `ui.surfaces` + tool `_meta.ui.surface`）、callServerTool、updateModelContext/sendMessage、createSamplingMessage、registerTool/onlisttools+oncalltool、live page retention/widgetState/resource subscriptions；**「交互页面目前只在 ZCode Desktop 的 local workspace 运行；Web、mobile、remote workspace 只保留普通 MCP 工具记录，不支持交互面板」**；插件开发在独立的 zcode-plugins 仓库；示例 Excalidraw（create_diagram/read_scene/apply_operations/commit_scene）+ Gen UI。
- **docs/plugins/extension-host.md 变更**：新增 `$<level>` 推理档位后缀规格（createSession/sendToSession 的 model 可写 `providerId/modelId$level`；只在 App owner 生效，独立 CLI 的 CreateSession 不解析；歧义双读法报 invalid_input；档位必须命中 reasoningLevel.values 唯一档；失败边界与验收断言；2026-11-24/25/26 三轮真机验证记录）——对应 changelog v4.1.2「会话创建 API 无法指定思考档位」修复。
- **browser-use-plugin**：plugin.json/README/package.json/SKILL.md 小改 + docs/chrome-extension.md 新 + docs/browser-use/browser-use-plugin-runtime-boundary.md 改。
- **android-emulator-plugin**（apps/zcode-cli/packages/，官方 Z.ai 出品，v0.1.3，MIT）：Android 开发工作流 + 模拟器自动化 MCP（sdk_path/default_avd/api_level/build_tools_version/system_image_variant/abi/jdk_major 等 userConfig）——**就是本调研环境里挂的同一个插件**（~/.zcode/cli/plugins/cache/zcode-plugins-official/android-emulator/0.1.3）。

---

## ④ 重建代价与收益评估

### 4.1 代价（全部本地实测）【实证】

| 项 | 实测结果 | 估时 |
|---|---|---|
| 取 v4.2.0 源码 | **已 fetch 进本地克隆**（`git fetch --depth=2 origin 82a618d...`，3 分 9 秒；对象已在 .git，worktree /tmp/zcode-v420 已检出 265MB） | 0（已完成） |
| S1 toolset-order | `git apply --check` **exit=0 干净** | ~0.5h（含复核） |
| S2 git-snapshot | `--check` 失败 → `--3way` **干净应用 0 冲突**；**但需补 readHardenedGitStatusOutput 的 isogit 守卫 hunk**（方案 a，~20 行内）或**退役**（方案 b，前提真机验证 Termux git 可被快照路径跑通） | 0.5-1 天（含真机验证） |
| 0003 空闲回收（可选跟进竖屏线） | `git apply --check` **exit=0 干净** | ~1h |
| 构建 | mise.toml 不变（Node 24.14.0/pnpm 10.33.2）；三条 pnpm 命令不变；chokidar 新补丁自动生效；**pnpm-lock 变了 → 重装依赖 + copyRuntimeNodeModules 清单重新核对** | 0.5-1 天 |
| 6 个 service RPC 对照 | 线格式全 additive/optional（上游明写兼容纪律）→ 对照面是「新功能 opt-in」：agent（createSession model$level、subagent parked、TaskStop 语义）、provider（Gemini api.type、anomaly-guard header）、capability/settings/plugin/project（worktreeSessionIds、附件上限 10、mediaType 放宽）；376 单测兜底 | 0.5-1 天 |
| 真机验证 | file-guard/hardline/ssh-bridge/builtin-skills 四组 + 380 测试 + 真机冒烟 | 0.5-1 天 |
| **合计** | | **≈ 2-4 天** |

> 对比：内部文档估的「C 档 Kotlin 侧跟主线 0.5-1 天」是**壳层**补丁重放；**引擎**重建（本次）多出来的主要是 S2 语义坑 + 依赖树重装 + provider 目录核对，量级仍是「天」不是「周」。

### 4.2 收益（按安卓用户可感知度排）

1. **Gemini 协议**（2 个新 api.type + thoughtSignature 回放）——模型自选多一条官方原生协议；注意 revision 53 模板**随客户端发版**，热更新目录不给旧客户端。
2. **稳定性三件套**：重复循环防护（turn-repetition-guard + 重发预算）、模型异常回退（provider 异常结束/流式失败/上下文溢出/malformed tool call）、**孤立代理项 wire 修复**（严格网关 400 拒收——走 LiteLLM/第三方网关的安卓用户直接受益）。
3. **附件体验**：PDF 超 10 页分页引用（省 token）、附件上限 8→10、预览 mediaType 放宽（文本/Office）、attachment-resume-wire 加固。
4. **安全**：git filter-driver 加固（自动 status 不再执行仓库 filter 外部程序）、**memory 文件编辑默认需确认**、反馈日志脱敏（redactor + 计数键白名单）、workflow 脚本限声明命令、hooks 缺入口指引。
5. **会话/子代理**：createSession 带 cwd、worktreeSessionIds 精确归属、后台子代理 parked 续跑、TaskStop 语义收口、会话持久化迁移韧性（升级中断可恢复）。
6. **技能体系**：扫描失败分级（一个坏条目不再拖垮整根）、超长 description 截断加载、watcher 加固（chokidar 补丁 + bind 超时）——与 S1 同主题协同。
7. **MCP**：同项目跨会话共享一个进程开关（手机内存友好）。
8. **远控/推送**：activeInputClientId（手机推送识别 ZBot 派发）、turn-failure 归因遥测、远端服务器升级状态、SFTP 断连修复、ssh-backend 55 行变更（QCode ssh-bridge 对照面）。
9. **战略收益**：基线追平后，下一次官方 sync 的漂移从「152K 行」缩到「一个 sync 的增量」；钉住 82a618d 即钉住「v4.2.0 无 tag 时代」的明确坐标。

### 4.3 风险

1. **S2 的语义坑**（已定位，见 3.1(1)）：不补 hunk 就重放 → 无 git 设备上 status 快照静默变空。**这是本次调研发现的最大单点风险。**
2. **engine.zip 体积**：净增 12.3 万行源码 → agent zcode.cjs（压缩构建）与 server tsup 产物变大；APK assets 膨胀（推测 +10-30%，未实测）。
3. **依赖树**：pnpm-lock 变更 + chokidar 新补丁 → copyRuntimeNodeModules 清单要重新核对（模块化深挖文档的升级检查点）。
4. **0003 与 parked 语义交互**：后台子代理 parked 等后台工作 vs 30 分钟整棵回收——判定条件没变，但真机要观察 parked 子代理会不会被误收（推测，低概率）。
5. **provider 目录热更新通道**：安卓壳是否复用官方 revision 热更新机制未确认；不复用则 M4/TokenHub 也要靠重建拿到（推测）。
6. **上游未打 tag**：82a618d 是「裸 commit」，若官方后续 force-push 或重排历史（sync 仓库历史上没发生过）——风险极低，但钉 commit sha 比钉 tag 多一层心。【推测】

### 4.4 seam 点分析：S1/S2 能不能变成「带标记的垫片」？【实证】

- **S1（toolset-order）**：v4.2.0 的 `getTools` 仍是 `this.cachedTools ??= filterRuntimeVisibleTools.call(this, this.registry.toContracts())`（与 v4.0.0 逐字相同）；provider-visible-order.ts 零改动；skills 排序逻辑上游没碰。**上游没有给工具排序/冻结/探针任何扩展点**——与模块化深挖文档的判断一致：「0001 更像 seam（换排序后端）但上游没有扩展点，只能源码补丁，保留但加标记+自检」。v4.2.0 之后**结论不变**。
- **S2（git-snapshot）**：`resolveGitExecutable()` 仍只走 `findExecutableOnPath("git", process.env)`，**没有 git 路径的环境变量钩子**；唯一 seam 还是 `execGitNoThrow` 的 `executable === undefined` 分支（ZCODE_GIT_BUNDLE 即标记）。v4.2.0 新增的 filter 探测是**第二个隐式 seam 点**（readHardenedGitStatusOutput 内部），重放必须同时处理。
- **上游的模块化趋势（seam 在长出来）**：v4.2.0 树里 CONTRACT.md 模式扩散——GitPane、feedback-privacy、chromeExtension、attachment-preview、plugins/discovery、workspace-plugin-declaration、managed-worktree、managed-worktree-tasks、adapters watch 都有 CONTRACT.md + contract.ts + contract.example.ts + module.ts 四件套；根目录有 architecture-policy.yaml、dependency-graph.mmd、.architecture-baseline.json。**但还没有任何一个 contract 覆盖「工具排序」或「git 可执行文件解析」**——S1/S2 短期内仍是源码补丁。【实证】
- **DSH-Android 对照**（内部文档）：fellow99 版 5 条带标记垫片（唯一标记字符串 + 启动期自检断言 + 登记理由与撤销条件）。QCode 的对应动作 = 给 S1/S2（+0003 若采用）补三件套审计，而不是等上游给 seam。

---

## ⑤ 生态/社区观察

### 5.1 官方发行与插件市场【实证】

- **zcode.z.ai**：v4.2.0 全平台（mac/win/linux-beta），CDN cdn-zcode.z.ai；changelog /cn/changelog；GLM-5.4 hero；微信/飞书/Telegram 远控 bot。
- **zai-org/zcode-plugins**（官方插件市场仓库）：★172、177 forks、pushed 2026-12-08；结构 = plugins/ + **ui-plugins/** + external_plugins/ + marketplace.json（**50 个插件 + 1 个 unlisted**）+ docs/ + scripts/ + tests/。市场插件覆盖：CLI 工具类（github、gitlab、lark-cli、dingtalk-cli、wecom-cli、tencent-meeting-cli、alibaba-cloud-cli）、craft 系列（pdfcraft、wordcraft、deckcraft、designcraft、vectorcraft、photocraft、gridcraft、cadcraft、soundcraft）、3D（tripo-3d、meshy-3d、hyper3d-3d、hyper3d-rodin、hi3d-3d）、游戏引擎（unreal-engine、godot、blender、unity）、知识（obsidian、zotero、jupyter-notebook、typst-workbench、autoresearch）、金融/数据（finance、finance-search、tianyancha、wind、sec-search、hexin）、其他（excalidraw、mimosa、cloudbase-skills、video-agent-kit、image-generation、video-generation、happyhorse-video、rfauto、anet、ruic-card、libtv-cli、jev-decisions、zcode-mcp-app-dev）。
- **CLI 仓库内置官方插件**：browser-use-plugin（含 chrome-extension 文档）、**android-emulator-plugin**（v0.1.3，Z.ai 出品，MCP + 模拟器自动化）。
- **extension-host 成熟度**（docs/plugins/extension-host.md）：**P1-P4 已实现**——P1 进程基础设施/贡献表/两插槽/重载 + context-inspector 示例；P2 静态声明移 Window Host/清单顶层 slots/视图门面拆分/nav.primary/file.viewer/composer.mention/插件设置/settings.* 能力/日志控制台；P3 授权骨架/读连接+商店安装激活确认/八个写动作+来源标识+写审计/插件项目/类型包 @zcode-dev/plugin-api；P4 宿主能力 H1-H12（H13 不做）+ Jarvis 示例插件；**GitLab 插件本体与开发者文档未做；P5 只列要点**。架构：Electron Main → Window Host（utilityProcess/窗口）→ CLI agent（stdio）+ cron scheduler + **扩展进程（utilityProcess/全 App 一个）**；扩展不隔离进程、不支持多窗口、CLI/Renderer 不直连扩展进程（全经 Window Host 的 extensions-service）；**「Web 与手机远控不显示插槽，也没有扩展视图」**。v4.2.0 对该文档的变更 = `$<level>` 档位规格（见 3.3）。**对安卓的意义：extension-host 是桌面专属（Electron utilityProcess），安卓壳的 10 个 main.mjs 注册模块是平行物；UI 插件的交互页面在 mobile/remote 路径不支持——安卓原生界面短期吃不到 UI 插件红利，但 MCP 工具记录路径通用。**【实证】

### 5.2 安卓化尝试（社区全景）【实证，gh search repos】

| 项目 | ★ | 形态 | 备注 |
|---|---|---|---|
| **Damianjiang/ZCode-Android（Zemote）** | 11 | **远控客户端**（Kotlin+Compose） | 逆向官方 Web 远控页面协议；手机操控桌面 ZCode；sid/hash 即设备凭据（Keystore AES/GCM 本地存）；「官方一更新就可能失效」——**协议逆向的活样本，与 QCode 的 rpc/ 层可互证** |
| mithun50/zcode-android | 9 | Flutter WebView 客户端 | 连 ZCode webapp（com.z.zcode） |
| hbgdjb/zcode-android | 5 | **本地全栈**（CLI+Agent+本地服务+Web UI 装进手机，断网可跑） | 仓库放交付文档，源码与 APK 另发 |
| Yhoanes/zcode-android | 4 | 本地全栈 | **钉 v4.0.0**，原生 ARM64 APK，zero PR（AI 生成系） |
| Leoid/zcode-android | 3 | 本地工作区 | chat/files/Git/Bash |
| **TANGZHUO12/zcode-android** | 2 | **本地全栈（竖屏线）** | 原生 Compose、不 root、不依赖开发者模式；1.6.2 当天发版 |
| 5287234586/zcodea | 0 | Android Launcher | 「Run ZCode on your phone, no root」 |
| hsliuustc0106/zcode-go | 0 | 远控客户端 | 智谱 ZCode Android 远程客户端 |
| KiMelody/ZGo | 0 | Flutter 远控 | Android/iOS |
| happy-everyday-everyweek/zcode-android | 0 | 构建实验 | Node.js SEA 嵌 APK |
| 1parado/zcode_android | 0 | 远控 | 「Control your coding agent from anywhere」 |

**观察**：安卓 ZCode 生态分两派——**远控派**（Zemote/ZGo/zcode-go：手机操控桌面）和**本地派**（涂鸦两线/hbgdjb/Yhoanes/Leoid/zcodea：引擎进手机）。本地派里只有涂鸦两线做到「原生界面 + 不 root + 不依赖开发者模式 + 真工具链（Python/Go/JDK/git/浏览器/编 APK）」；Yhoanes 钉 v4.0.0 说明**本地派的引擎基线普遍停在 v4.0.0**（与涂鸦一致）。QCode 在本地派里工程深度第一（228 Termux 链接 + ssh-bridge + file-guard + hardline + OpenViking + qwen 预置）。【实证+推测】

### 5.3 姊妹社区 DSH-Android（DeepSeek Harness 安卓化）【实证，gh search repos】

- **jackwener/DSH-Android ★1,184**（2026-12-09）：「免 ROOT 免 Termux，一个 APK 在安卓手机上跑 DeepSeek Harness。引擎内嵌 App 进程 · 读屏操作 App · 改系统设置」——**DSH 安卓化的头部项目，星数是 ZCode 安卓化的 100 倍**。
- ZSeven-W/dsh-android ★380（模拟器插件）、Tongyu3/Tdsh ★234（no-root 移植）、bekov001/dsh-android ★186（原生 messenger 客户端）、Tony-Chen-Stark/dsh-pet-android ★146（悬浮桌宠）、hongshuxifan321/dsh-mobile-app ★114（DSH Remote）、Hakunm/dsh-android-app ★41、sunflower2333/dsh-android ★27（自包含离线安装包）。
- 内部文档引用的「DSH-Android（fellow99 版）」零补丁哲学（profile/bundle/seam 插件 + 5 条带标记垫片 + 钉 tag 重跑管线）就出自这个社区。**DSH 社区比 ZCode 安卓社区大一个量级，是「追主线」方法论的主要输出方。**【实证】

### 5.4 社区插件/harness 工具【实证】

- ONEGAYI/ZCode-Plugins（AI 会话自动命名、会话操控 MCP：Stop Hook + 官方远控通道）、luxi233/ZcodePro（开源构建的官方市场镜像）、2BE-ops/zcode-prompt-toolkit ★6（注入首条 system message、编辑一切）、Momojie-S/zcode-harness-101（插件合集与心得）、Adamaik/dsh-zcode-plugins（DSH 捆绑 ZCode 内置插件）、Luks3110/pstack-zcode（Cursor 插件移植）、supermomonga/paseo-plugin-zcode-provider、huguangyu666/dsh-plugin-session-import（**导入 claude-code/codex/reasonix/zcode 会话**）、tmdgusya/glm-hammer、o-r-h/zcode-harness-template、LBurny/zcode-plugin、kolokolovg/myzcodeskills。
- **跨 harness 会话导入**（dsh-plugin-session-import）说明 ZCode 的会话存储格式已被第三方解析——会话持久化（3.2(5)）的变更会波及这些工具。【实证+推测】

### 5.5 forks【实证】

2,854 个 fork，绝大多数是「pushed_at = 2026-12-07T11:13:55Z」的同步型（fork 后没动）。有独立叙事的：
- **finalish0/ZCode**：「Unofficial ZCode fork: Node 26 + upstream OpenTUI 0.8.4 (renderer memory fix)」（compare main 显示 0/0，改动可能在其他分支或已回收）。
- **ictrektech/ZCode**：「for VOS」。
- **suryastef/zcode-cli**：「CLI version of ZCode」。
- lblfgbr/WeCode、wood-sheep/ZXCode：改名 fork。
- shij10/1673beta/xiyewuqiu：12-09 有 push（个人跟进）。

---

## ⑥ 对「下一步工作计划」的建议

### 6.1 追主线该不该做？——**该做，且窗口就是现在**

理由：
1. **代价已实测封顶**：S1 干净、S2 3-way 干净（+一个已定位的 hunk）、0003 干净、构建管线不变（mise.toml 零改动）、协议全 additive。**2-4 天**，不是无底洞。
2. **漂移在涨**：v4.0.0→v4.2.0 已 152K 行/1,315 文件；按 1-3 周 sync 节奏，**下一次 sync（v4.3?）预计 12 月中下旬**——现在追是「追一个版本」，月底追就是「追两个版本」，且 S2 的坑会随上游 git-snapshot 继续演进而加深。
3. **收益里有「只能重建拿到」的硬货**：Gemini 协议模板（revision 53 随客户端发版，热更新不给旧客户端）、孤立代理项 wire 修复、memory 编辑确认、filter-driver 加固、PDF 分页引用。
4. **生态压力**：竖屏线当天发 1.6.2（真 git + Office 转 PDF），QCode 1.6.1 与竖屏线的壳层差距在拉大；引擎基线若也追平，「QCode = 方屏壳 + 竖屏线引擎演进 + 官方 v4.2.0」的叙事就完整了。
5. **C 档拆分买的保险正是此刻兑现**：升级对照面已收敛到「6 service + 6 小补丁 + 引擎 patches」，376 单测兜底。

### 6.2 怎么做（建议顺序）

**阶段 0：决策（半天）**
- [ ] S2 走方案 (a) 补 hunk 还是方案 (b) 退役？**先做真机实验**：在 QCode 1.6.1 真机上确认 Termux git（files/bin/git → libzcode-git.so）能否被引擎快照路径找到并跑通（`resolveGitExecutable` 走 PATH）。跑通 → 方案 (b) 退役 S2（顺带学竖屏线 1.6.2 把九个 git_* 工具也换真 git，isogit MCP 登记清理逻辑照抄 git-tools.mjs）；跑不通 → 方案 (a) 补 hunk 保留 isogit 退路。
- [ ] 0003 空闲回收要不要随本次一起采用（竖屏线 1.6.1 已有，QCode 1.6.1 是否已含需核对本地源码）。

**阶段 1：引擎重建（1-1.5 天）**
- [ ] `git -C upstream/ZCode checkout 82a618d4`（对象已 fetch 在本地，3 分钟那次）；**钉 commit sha 不钉 tag**（v4.2.0 无 tag）。
- [ ] 重放 S1（干净）+ S2（按阶段 0 决策）+ 0003（若采用，干净）。
- [ ] `pnpm install`（lock 变了）→ `node engine/build-engine.mjs` → **核对 copyRuntimeNodeModules 清单**（chokidar 新补丁、依赖树变化）。
- [ ] engine-version.txt 应显示 `zcode 4.2.0 82a618d4...`；engine.zip 体积记录（对照 deb 里的官方产物）。

**阶段 2：壳层对照（0.5-1 天）**
- [ ] 6 个 service 按 3.1(4)(5)(6) 的 additive 清单逐项 opt-in 决策：agent（model$level、parked、TaskStop）、provider（Gemini api.type、anomaly-guard）、capability（MCP 共享进程开关）、settings（附件上限 10）、plugin（discovery 协议）、project（worktreeSessionIds、createSession cwd）。
- [ ] 45 个零改动 kt 文件直接覆盖（若同时跟竖屏线 1.6.2 壳层）+ 6 个小补丁重放。

**阶段 3：验证（0.5-1 天）**
- [ ] 380 单测 + file-guard/hardline/ssh-bridge/builtin-skills 四组 + 真机冒烟（重点：git 快照四项、技能清单排序、空闲回收、附件预览、memory 确认弹窗）。
- [ ] 垫片审计三件套（标记/理由/撤销）随 S1/S2 补上（模块化深挖文档的「垫片审计」档）。

### 6.3 追踪机制（写进工作计划的长期项）

- [ ] **钉坐标**：README/合规清单写明「引擎基线 zai-org/ZCode@82a618d43999（v4.2.0 sync，Source-Commit 1fef1eb9，2026-12-07）」——v4.2.0 无 tag，commit sha 是唯一坐标。
- [ ] **watch 项**：`api.github.com/repos/zai-org/ZCode/commits?sha=main`（pushed_at 变化即新 sync）；tags（v4.2.0 若补打）；releases（Linux 资产若上 GitHub）；zcode.z.ai/cn/changelog（v4.3?）；zai-org/zcode-plugins（市场插件数）。
- [ ] **升级检查点**（模块化深挖文档六条 + 本次新增）：补丁打得上吗 / server 入口还是 entry-http.js 吗 / agent 入口还是 zcode.cjs 吗 / MCP 配置格式 / node_modules 清单 / ICU / **（新）git-snapshot 的 filter 探测有没有再变** / **（新）provider 目录 revision 是热更新还是随发版**。
- [ ] **节奏判断**：官方 sync 约 1-3 周一发；安卓侧（涂鸦两线）引擎基线滞后官方约 2 个版本且短期不动——**QCode 追官方主线比追涂鸦壳层主线收益大**（壳层可等竖屏线 1.6.3/1.7 再跟）。

### 6.4 一句话建议

> **做。先花半天真机验证 Termux git 决定 S2 去留，然后 2-4 天把引擎重建到 82a618d（v4.2.0），S1/0003 实测干净、S2 补一个 hunk 或退役，协议全 additive 只需 6 service opt-in 对照；钉 commit sha 不钉 tag，建一个 main 分支 pushed_at 的 watch，赶在 12 月中下旬下一次 sync 之前把基线追平。**

---

## ⑦ 来源清单

### GitHub API（api.github.com / gh CLI，2026-12-10 查询）
1. `https://api.github.com/repos/zai-org/ZCode` —— 仓库元数据（default_branch=main、pushed_at=2026-12-07T11:13:55Z、★9133、forks2854、Apache-2.0、homepage zcode.z.ai）
2. `https://api.github.com/repos/zai-org/ZCode/tags?per_page=100` —— 6 个 tag，最新 v4.0.0
3. `https://api.github.com/repos/zai-org/ZCode/releases?per_page=30` —— 5 个 release，最新 v4.0.0（2026-11-23，7 assets，无 Linux）
4. `https://api.github.com/repos/zai-org/ZCode/branches?per_page=100` —— main + feat/ui-plugin
5. `https://api.github.com/repos/zai-org/ZCode/commits?sha=main&per_page=30` —— 13 commit 全链
6. `https://api.github.com/repos/zai-org/ZCode/commits?sha=main&since=2026-11-23T07:00:00Z` —— v4.0.0 后仅 1 commit
7. `https://api.github.com/repos/zai-org/ZCode/commits/82a618d43999` —— Source-Commit 1fef1eb9、stats 152,463、单父
8. `https://api.github.com/repos/zai-org/ZCode/compare/a4b4445141eb...82a618d43999` —— 300 文件（截断，覆盖率 10.1%）
9. `https://api.github.com/repos/zai-org/ZCode/branches/feat%2Fui-plugin` + commits —— 662c30be（2026-09-29，wuweiqi@aminer.cn）
10. `https://api.github.com/repos/TANGZHUO12/zcode-P26`（+ /commits、/tags、/contents/engine/patches）—— v1.5.7、0001+0002
11. `https://api.github.com/repos/TANGZHUO12/zcode-android`（+ /commits、/tags、/contents/engine、/contents/engine/patches、/contents/engine/git-core/README.md、/contents/engine/git-tools.mjs、/contents/android/app/build.gradle.kts、/readme）—— 1.6.2、0001+0003、真 git、versionName 1.6.2
12. `https://api.github.com/repos/zai-org/zcode-plugins`（+ /contents/marketplace.json）—— ★172、50 插件
13. `gh search repos 'zcode android' / 'zcode harness' / 'DSH-Android' / 'zcode-plugins'` —— 社区项目清单
14. `gh api repos/finalish0/ZCode/compare/main...finalish0:main` —— 0/0
15. `gh api repos/Damianjiang/ZCode-Android/readme` —— Zemote 远控客户端

### raw.githubusercontent / 本地 git 实测
16. `https://raw.githubusercontent.com/zai-org/ZCode/82a618d43999f50b22115cfba5d602ec2c6b9e8b/README.md` —— 更新记录（v4.2.0/v4.1.2 均 2026-12-07）
17. 本地克隆 `/home/zealotq/WorkBuddy/2026-12-07-00-45-42/zcode-P26/upstream/ZCode`：`git fetch --depth=2 origin 82a618d...`（3m09s）；`git diff --name-status a4b44451 82a618d4`（1,315 文件）；`git diff --stat`（六补丁目标文件：仅 git-snapshot.ts +135/-12、skills/index.ts +48/-7 变更）；`git worktree add --detach /tmp/zcode-v420 82a618d4`；`git apply --check`（S1 exit=0、S2 失败:208、0003 exit=0）；`git apply --3way`（S2 成功 0 冲突）；`git show 82a618d4:...`（git-snapshot.ts、isogit-fallback.ts、config.ts getTools、UI_PLUGIN.en.md、extension-host.md、unified-distribution spec、current-state.md、google-gemini-protocols.md、git-core/README.md）
18. 补丁文件：`engine/patches/0001-toolset-order-and-probe.patch`、`0002-git-snapshot-isomorphic-git.patch`、`README.md`（applyUpstreamPatches 幂等流程）；竖屏线 `0003-agent-and-session-idle-reclaim.patch`（gh api 取回 /tmp/0003.patch）
19. QCode 本地：`engine/out/engine-version.txt`（zcode 4.0.0 a4b4445141eb 2026-12-07T23:39:09Z）、`engine/build-engine.mjs`（构建命令 + 包内容注释）、`android/app/build.gradle.kts`（versionName 1.5.2 快照）、`android/prebuilts/termux-tools/termux-links.json`（228 链接含 git）、`EngineInstaller.kt`（linkTermuxTools）、`EngineEnv.kt`（PATH/LD_LIBRARY_PATH/ZCODE_GIT_BUNDLE）、`tools/fetch-termux-tools.py`（COMMANDS 含 git）、`README.md`（1.5.2 更新记录）

### 官网 / Web
20. `https://zcode.z.ai/` —— v4.2.0 下载（CDN 路径、Linux beta）、GLM-5.4 hero、远控 bot
21. `https://zcode.z.ai/cn/changelog` —— v4.2.0（2026-12-08）/ v4.1.2（2026-12-01）/ v4.0.0（2026-11-23）全量条目

### 内部文档（交叉验证）
22. `/home/zealotq/WorkBuddy/2026-12-08-23-44-52/q-zcode-ZCode核心更新分析.md` —— v4.0.0→v4.2.0 分析（commit 链、152,463 行、更新方向）
23. `/home/zealotq/WorkBuddy/2026-12-08-23-44-52/q-zcode-发布合规清单.md` —— 许可链（MIT+Apache-2.0）、引擎版本声明义务
24. `/home/zealotq/WorkBuddy/2026-12-08-23-44-52/q-zcode-代码级差异深度分析.md` —— QCode vs P26 v1.5.7（88 文件差异、22 原创、30 重构落后）
25. `/home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-项目总结与升级能力评估-20261209.md` —— C 档拆分、45 零改动/6 小补丁、0.5-1 天估时
26. `/home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-模块化深挖-追主线与维护-20261209.md` —— DSH-Android 零补丁哲学、S1/S2 seam 分析、升级检查点六条
27. `/home/zealotq/WorkBuddy/2026-12-08-23-44-52/q-zcode-上游优势分析.md` —— 方屏线 1.5.7 优势（RPC 水位、parked 前身、browser_screenshot、ToolCollapse）
28. `/home/zealotq/WorkBuddy/2026-12-08-23-44-52/ZCode-4.2.0-linux-x64.deb`（211MB，2026-12-09 下载）—— 官网 Linux beta 包实物

### 遗留物（可清理/可复用）
- `/tmp/zcode-v420`（265MB worktree，82a618d 检出 + S1/S2/0003 已应用）——清理：`git -C .../upstream/ZCode worktree remove /tmp/zcode-v420 --force`
- 本地克隆新增 FETCH_HEAD + 82a618d 对象（depth=2）——**重建时直接可用，不必重新 fetch**
- `/tmp/zcode-*.json`、`/tmp/zcode-namestatus.txt`、`/tmp/zcode-full-diffstat.txt`、`/tmp/0003.patch` —— 调研中间产物

---

*T1 完。线程 2/3/4 可引用本文件的 ③（变更清单）、④（重建代价）、⑥（建议）作为上游追踪方向的输入。*