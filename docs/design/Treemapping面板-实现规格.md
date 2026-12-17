# 「Treemapping」面板实现规格（只读调研：ZCode v4.0.0 / a4b4445）

> 先纠正一个前提：**这个面板不是树图（treemap）**。它没有用 `d3-hierarchy`、没有 squarified、没有 Canvas/SVG，也没有任何"按面积铺方块"的算法；它是一组**嵌套的 CSS flex 换行盒子**（目录 = 容器，文件 = 叶子），尺寸由 `flex-grow` + `flex-basis` + `min-width/min-height` 共同决定。在 `packages/*/src` 与 `apps/*/src` 里 grep `treemap|Treemap|squarified|d3-hierarchy` 只命中组件名、tab 类型和文档；依赖里只有一个与层级布局无关的 `d3-path`（根 `package.json:97`），没有 `d3-hierarchy`，也没有 squarify 实现。

## 路径前缀

| 短前缀 | 绝对路径 |
|---|---|
| （无前缀，正文里直接写） | `/Users/tangzhuo/Desktop/zcode-P26/upstream/ZCode/`（源码根，下文所有 `packages/...`、`docs/...` 都相对它） |
| `android/` | `/Users/tangzhuo/Desktop/zcode-P26/android/app/src/main/java/com/tangzhuo/zcode/`（**不在**上游根内，是我们的安卓工程） |
| `p26docs/` | `/Users/tangzhuo/Desktop/zcode-P26/docs/` |

---

## 结论速查

1. **画的是什么**：外层方块 = 目录（可无限嵌套），叶子方块 = 文件。一个方块只代表"本轮（一个 assistant 轮）里被工具碰过的文件/目录"，不是整个工作区的文件树（`packages/ui/src/TreemappingPane.tsx:114-139`、`packages/ui/src/lib/treemappingActivity.ts:562-602`）。
2. **大小**：由"活动权重"决定——`added + removed`（行数，来自工具结果的 diff 元数据），下限 14；没有任何 diff 的变更也是 14；只被查看过的文件/目录是 6（`packages/ui/src/TreemappingPane.tsx:50-56`、`:206-222`）。没有文件字节数、没有代码行数、没有语言分类。
3. **颜色与文字**：按变更种类着色——写入绿、修改黄、删除红、仅查看蓝；目录一律中性描边（`packages/ui/src/TreemappingPane.tsx:266-278`）。文字只有文件名、所在目录、变更标签、`+N/-M`（或 `N views`），**没有文件大小/行数总量**；全部可见项见 §2。
4. **数据来源**：没有 treemap 专用 RPC。它订阅当前会话的 v4 conversation 投影，取**最后一个 assistant 轮**的全部 `toolCall` 行，在客户端派生（`packages/ui/src/v4/useTreemappingConversationMessage.ts:26-61`）。不是一次性拉全量文件树，也没有"逐层展开"请求——层级是从路径字符串里 `split("/")` 出来的。
5. **布局算法**：没有库。规则是"目录/文件按权重设 `flex-grow`，按 `sqrt(权重)` 设 `flex-basis` 和 `min-height`，交给 CSS flex-wrap 换行"（`packages/ui/src/TreemappingPane.tsx:543-556`、`:626-632`、`:585-606`）。根节点 = 工作区目录名；层级不限；`gap` 8px、目录内边距 8px、边框 2px；**没有**"太小就隐藏"的阈值，只有最小宽 80px / 最小高 58px（文件）。
6. **交互**：点方块只做"选中"（更新底部详情），**不打开文件、不下钻、不切换目录**；hover 只有浏览器原生 `title` 提示（`路径 · +N/-M · K views`）；没有排序、筛选、搜索、快捷键（`:568-571`、`:635-655`、`:637`）。
7. **桌面专属门**：面板本体没有 `hostId`/`isDesktop`/Electron 判断（`:300-474` 全文无）。数据链路是 `zcode-agent` 频道 v4 方法，手机远控 allowlist 明确包含该频道（`packages/desktop/src/host/windowHostAttachmentRpcPolicy.ts:38`）。
8. **但入口已被拔掉**：`handleOpenTreemapping` 是空实现，side pane 状态边界还会过滤 treemapping tab（`packages/ui/src/hooks/useAppPanels.ts:1237-1248`、`packages/ui/src/lib/workspaceSidePane.ts:639-643`）。v4.0.0 里除非手工注入 tab 状态，面板不可达。
9. **词条**：共 16 条 `treemapping.*`；`treemapping.detail.directoryFiles` 全仓无引用（死词条）；`treemapping.scope.turn` 只在已不可达的 `source.kind === "message"` 分支用（`packages/ui/src/i18n/locales/zh-CN.ts:2142`、`:2199-2214`）。
10. **手机结论**：能取到数据（安卓已经在用同一频道同一握手），但**不能照抄布局**：固定头+底约 120–180dp，200–280dp 的板子留给图的高度可能为 0；建议改成扁平 squarified + 单行头 + 选中才出底部（§8）。安卓工程里已经有 `squarifyLayout` 可直接用（`android/ui/panel/TreemapLayout.kt:24`）。

---

## 1. 页面骨架与状态

### 1.1 入口与可达性（上游 v4.0.0）

- 面板类型是 side pane 的一个 tab：`{ id: "treemapping", type: "treemapping", source?: { kind: "current" } | { kind: "message"; messageId; turnIndex? } }`（`packages/ui/src/lib/workspaceSidePane.ts:89-100`）。
- tab 图标 `MapIcon`、标题 `treemapping.title`（`packages/ui/src/app-shell/SidePaneTabTrigger.tsx:341-343`、`:558-560`）；tab 总览的搜索面是 `"file activity diff map treemapping"`（`packages/ui/src/app-shell/sidePaneTabPresentation.ts:78`）。
- **入口 1（消失）**：文档说 "Side Pane `+` 菜单打开当前轮 live map"、"Assistant message 赞/踩右侧的 Treemapping 按钮打开该轮 snapshot"（`docs/ui/treemapping.md:7-8`）。但代码里 `handleOpenTreemapping` 只打一行 debug 日志、不创建 tab（`packages/ui/src/hooks/useAppPanels.ts:1237-1248`），而且 `App.tsx` 根本没有从 `useAppPanels()` 解构它（`packages/ui/src/App.tsx:235-260`），`activateTreemappingSidePane` 也零调用点（`packages/ui/src/lib/workspaceSidePane.ts:1904-1910`）。
- **入口 2（被过滤）**：`normalizeWorkspaceSidePaneState` 在状态边界删除所有 `type === "treemapping"` 的 tab，注释写明"当前需要从侧边栏隐藏"（`packages/ui/src/lib/workspaceSidePane.ts:639-643`）。
- 结论：v4.0.0 里它是个**渲染得出来但打不开**的面板。真正挂载点只剩 `AnimatedSidePanePanel` 的 `tab.type === "treemapping"` 分支（`packages/ui/src/app-shell/AnimatedSidePanePanel.tsx:1372-1379`）。
- 安卓侧不同：`AppModel.Panel` 枚举里已经有 `Treemapping`（`android/ui/AppModel.kt:71-77`），面板栏顺序是 Browser / Preview / Files / Treemapping（`android/ui/panel/Panels.kt:31`、`:41-47`），内容仍是占位"暂不可用"（`android/ui/panel/Panels.kt:55-63`）。也就是说入口已经有了，缺的是内容。

### 1.2 组件树（渲染层）

```
<div flex h-full min-h-0 flex-col bg-background text-foreground>     // 面板根 :349
├── <div border-b px-4 py-3>                                          // 头部 :350
│   ├── 行1：<h2> 标题</h2> + <p> 范围副标题</p> + <span> Live/Snapshot 胶囊
│   └── 行2：<div grid grid-cols-3 gap-2> 三个 SummaryCell（文件 / Diff / 查看）
├── <div min-h-0 flex-1 overflow-auto p-3>                            // 可滚动主体 :389
│   └── summary.files === 0 ? <EmptyState/> : <DirectoryBox depth=0/>  // :390-400
└── <div border-t bg-card px-3 py-2>                                  // 底部详情 :403
    ├── 选中项（文件：图标+文件名+所在目录 / 目录：folder 图标+完整路径）+ 右侧 +N -M
    ├── 第二行：查看: N  ·  （文件：变更标签 / 目录：文件: N）
    └── 文件且 events>0：最近 4 条事件列表（可滚动）
```

递归体：`DirectoryBox` → 标题行 + `<div flex flex-wrap gap-2>` 子节点 → 目录继续 `DirectoryBox`，文件是 `FileBox`（`packages/ui/src/TreemappingPane.tsx:528-609`、`:611-696`）。

### 1.3 状态

| 状态 | 类型/位置 | 生命周期 | 说明 |
|---|---|---|---|
| `selectedPath` | `useState<string \| null>`，面板内（`packages/ui/src/TreemappingPane.tsx:312`） | 组件挂载期；切 tab 保活时保留（`docs/ui/side-pane-tabs.md:78`），关掉即丢 | 唯一的用户状态；不持久化 |
| `message` | 派生：当前 `activeTaskId` 的会话投影最后 assistant 轮（`packages/ui/src/v4/useTreemappingConversationMessage.ts:67-107`） | 每次 rows 变化重算 | 无 `activeTaskId` → null |
| `model` | `buildTreemappingActivityModel(message, workspacePath)`，`useMemo`（`packages/ui/src/TreemappingPane.tsx:321-324`） | 随 message 重算 | 纯函数 |
| `tree` | `buildTree(model, getPathLeaf(workspacePath) \|\| workspacePath)`（`packages/ui/src/TreemappingPane.tsx:325-328`） | 随 model 重算 | 纯函数 |
| `selectedNode` | `findNode(tree, selectedPath) ?? findFirstFile(tree) ?? tree`（`:329-330`） | 每次渲染 | 选中节点消失时自动回退到"第一个文件" |
| `isLive` | `source.kind === "current" \|\| Boolean(message?.streaming)`（`:345`） | 每次渲染 | 决定 Live/Snapshot 胶囊 |
| 无 | — | — | 没有刷新按钮、没有轮询、没有本地缓存、没有 Zustand store |

### 1.4 布局分区与尺寸

- 面板根是 `h-full` 的纵向 flex：头部/底部固定，中间 `flex-1 overflow-auto` 自己滚（`packages/ui/src/TreemappingPane.tsx:349`、`:389`、`:403`）。
- 头部：`px-4 py-3`（左右 16、上下 12）+ 底部 1px 边框；标题与副标题都是 14px（`text-ui-base` 只设字号，**不设行高**，行高继承浏览器默认 `normal`，编译产物见 `packages/web/dist/assets/index-4J5eLW1P.css` 的 `.text-ui-base{font-size:var(--text-ui-base)}`）；汇总格 `py-2 px-3` + `mt-1` + `mt-3`（`packages/ui/src/TreemappingPane.tsx:350`、`:373-386`、`:476-485`）。
- 底部：`px-3 py-2`（左右 12、上下 8），第二行 `mt-1`，事件列表 `mt-2` + `max-h-24`（96px）（`:403`、`:431`、`:451-452`）。
- 估算（14px 字号、默认行高 ≈ 1.2）：头部 ≈ 120–130px，底部 ≈ 55px（无事件）/ ≈ 160px（带事件）。**这是"手机上放不下"的根因**，见 §8。

### 1.5 空态

- 条件：`summary.files === 0`（注意：只看文件数；只有目录 view 事件、例如 `ls`，也会走空态）（`packages/ui/src/TreemappingPane.tsx:390-391`、`:161-200`）。
- 结构：虚线边框、垂直居中；`runningWithoutPathCount > 0` 时多一个旋转的 `LoaderCircle`（`packages/ui/src/TreemappingPane.tsx:506-526`）。
- 文案：标题 `treemapping.empty.title`；描述在有运行中工具时用 `treemapping.empty.running`（带 `{count}`），否则用 `treemapping.empty.description`（`:513-523`）。

---

## 2. 可见项穷举

> 顺序即从上到下、从外到内。所有 Tailwind 数值按 `--spacing = 4px` 折算（`packages/web/dist/assets/index-4J5eLW1P.css` 的 `--spacing:.25rem`）。

### 2.1 头部

| # | 元素 | 文案 / 词条 id | 中文值 | 位置与样式 | 交互 |
|---|---|---|---|---|---|
| 1 | 标题 | `treemapping.title` | 「Treemapping」 | `h2`，14px、`font-medium`、`truncate`（`packages/ui/src/TreemappingPane.tsx:353-355`） | 无 |
| 2 | 范围副标题 | `treemapping.scope.current` | 「当前轮 tool call 活动」 | `p`，14px、`text-foreground-subtle`、`truncate`（`:356-358`） | 无 |
| 2b | 范围副标题（另一分支） | `treemapping.scope.turn`，占位 `{turn}` = `turnIndex + 1` | 「第 {turn} 轮 tool call 活动」 | 同上（`:359-364`） | **不可达**（没有任何代码创建 `source.kind === "message"` 的 tab） |
| 3 | 状态胶囊 | `treemapping.badge.live` / `treemapping.badge.snapshot` | 「Live」/「Snapshot」 | `rounded-full border px-2 py-0.5`，14px、`text-foreground-subtle`（`:367-371`） | 无 |

### 2.2 汇总三格（`grid-cols-3`，间距 8px）

| # | 标签词条 | 中文 | 值 | 说明 |
|---|---|---|---|---|
| 4 | `treemapping.summary.files` | 「文件」 | 整棵树的文件叶子总数 | 每格：`rounded-lg border bg-card px-3 py-2`，标签 `foreground-subtle`，值 `font-mono font-medium`（`packages/ui/src/TreemappingPane.tsx:374-377`、`:476-485`） |
| 5 | `treemapping.summary.diff` | 「Diff」 | `<DiffCount added removed>` = `+N` 与 `-M` | 加号绿 `text-diff-added`、减号红 `text-diff-removed`；为 0 时用 `text-foreground-subtlest`（`:378-381`、`:487-504`） |
| 6 | `treemapping.summary.views` | 「查看」 | 所有 view 事件计数之和 | 纯数字（`:382-385`） |

注意：`summary` 里还算了 `written / modified / deleted / pending`，但**界面上没有用到**（`packages/ui/src/TreemappingPane.tsx:39-48`、`:175-199`）。

### 2.3 主体（可滚动区，padding 12px）

**目录框（DirectoryBox）**，每个目录一层：

| # | 元素 | 内容 | 位置与样式 |
|---|---|---|---|
| 7 | 目录标题行 | `FolderIcon`（14px，`text-foreground-subtle`）+ 目录名（`font-mono`，根节点显示完整 workspace 标签，子目录只显示最后一段） | `mb-2`，行内两端对齐（`packages/ui/src/TreemappingPane.tsx:573-579`） |
| 8 | 目录聚合 diff | `+N -M`（整棵子树求和） | 右侧 `inline-flex`，`text-foreground-subtle`（`:580-581`） |
| 9 | 目录自身 views | `· Nv`（**只算目录自己的 view 事件，不含子树**） | 同一行，`font-mono`，`node.views > 0` 才显示（`:582`） |
| 10 | 子节点区 | 目录与文件按顺序铺开、换行 | `flex flex-wrap content-stretch items-stretch gap-2 min-h-20`（`:585-606`） |

目录框容器：`flex flex-col rounded-lg border-2 border-border p-2`（圆角 8px、2px 边框、内边距 8px）；选中时边框换 `border-primary`；`transition-colors 150ms`（`:559-567`）。

**文件框（FileBox）**：

| # | 元素 | 内容 | 位置与样式 |
|---|---|---|---|
| 11 | 文件图标 | 14×14 的 material icon SVG（`public/material-icons/<name>.svg`，扩展名/文件名映射见 `packages/ui/src/lib/fileDisplayHelpers.ts:42-171`） | 名称行左侧（`packages/ui/src/TreemappingPane.tsx:663-667`） |
| 12 | 文件名 | 文件名（不是全路径），`font-mono font-medium`，`truncate` | 名称行（`:668-675`） |
| 13 | 所在目录 | 文件的目录前缀（带结尾 `/`），`font-mono text-foreground-subtle opacity-90`，`truncate` | 仅当文件不在工作区根时显示（`:677-681`、`packages/ui/src/lib/fileDisplay.tsx:101-114`） |
| 14 | 变更标签 | `treemapping.change.written/modified/deleted/viewed` → 写入/修改/删除/仅查看 | 底部第一行，`truncate`（`:683-684`） |
| 15 | diff 或 views | `diff > 0` 时 `+N -M`；否则 `N views`（**英文硬编码，未走 i18n**） | 底部第二行，`opacity-85`（`:683-692`） |
| 16 | 待处理小圆点 | 8×8、`animate-pulse`、右上角 | 有 `pendingToolCallIds` 时显示（`:657-659`） |

文件框容器：`button`，`relative min-w-20 flex-1 self-stretch rounded-md border-2 p-2 text-left`（最小宽 80px、圆角 6px、2px 边框、内边距 8px）（`:641-651`）。

### 2.4 底部详情（`border-t bg-card px-3 py-2`）

| # | 元素 | 内容 | 样式 |
|---|---|---|---|
| 17 | 选中项标识 | 文件：图标 16px + 文件名 + 所在目录（`FileDisplayInline`，`showFilePath: true`）；目录：`FolderIcon` 14px + **完整路径**（`font-mono`） | 左侧 `min-w-0 flex-1 overflow-hidden`（`packages/ui/src/TreemappingPane.tsx:406-423`） |
| 18 | 选中项 diff | `+N -M`（子树聚合） | 右侧 `shrink-0`（`:425-429`） |
| 19 | 查看计数 | 标签 `treemapping.summary.views` + 「:」+ 数字 | 第二行，`mt-1`，标签 `text-foreground-subtlest`，数字 `font-mono`（`:432-437`） |
| 20 | 变更标签或文件数 | 文件：`treemapping.change.*`；目录：`treemapping.summary.files` + 「:」+ 文件数 | 第二行（`:438-449`） |
| 21 | 事件列表 | 该文件最近 4 条事件：左侧动作标签（写入/修改/删除/仅查看），右侧 `+N -M` | 仅文件且 `events.length > 0`；`max-h-24 overflow-auto rounded-lg border bg-background/50`；行高 ≥ 32px、`px-2 py-1.5`、相邻行 `border-t border-border/60`（`:451-470`） |

注意：目录节点也收集了 `events`，但**从不显示**（`packages/ui/src/TreemappingPane.tsx:28-35`、`:451`）。

### 2.5 面板外、但用户能看到的

- tab 条：`MapIcon` + 「Treemapping」（`packages/ui/src/app-shell/SidePaneTabTrigger.tsx:341-343`、`:558-560`）。
- tab 总览里：类型标签同名，搜索面含 `file activity diff map treemapping`（`packages/ui/src/app-shell/sidePaneTabPresentation.ts:78`、`:152`）。

---

## 3. 涉及的服务调用表

**没有任何 treemap 专用 RPC。** 面板只消费 v4 conversation 投影，底层是 `zcode-agent` 频道（`ServiceChannels.ZCodeAgent = "zcode-agent"`，`packages/shared/src/channels.ts:131`）。

调用链（打开面板且 `activeTaskId != null` 时）：

| 时机 | 通道 | 方法 | 参数 | 返回 / 事件 |
|---|---|---|---|---|
| 面板挂载 | `zcode-agent` | `getSessionLifecycle` | `{ workspacePath, workspaceIdentity?, sessionId }` | `SessionLifecycleSnapshot \| null`（`packages/ui/src/v4/agentConversationTransport.ts:265-267`；类型 `packages/services/src/zcode-agent/zcodeAgent.ts:1095-1097`） |
| 首次 RPC（每个 service proxy 一次，全局共享 Promise） | `zcode-agent` | `helloConversationV4` | 无 | `HelloMessage`（含 `protocolVersion`、`clientMode`、`capabilities`）（`packages/ui/src/v4/agentV4ConnectionHandshake.ts:27-36`） |
| 紧接握手 | `zcode-agent` | `initializeConversationV4` | `{ kind:"clientHello", protocolVersion, clientId, clientKind:"desktop"\|"web", appVersion:"unknown", capabilities:{workspaceHookReviewUi:true, ...} }` | void（`packages/ui/src/v4/agentV4ConnectionHandshake.ts:37-47`） |
| 订阅会话 | `zcode-agent` | `subscribeConversationV4` | `{ workspacePath, workspaceIdentity?, sessionId, base? }` | `{ ack: { subscriptionId, mode, logEpoch, ... } }`（`packages/ui/src/v4/agentConversationTransport.ts:279-387`；schema `packages/shared/src/zcode-protocol-v4/transport.ts:490-495`） |
| 持续 | `zcode-agent` | `onDynamicConversationFrame`（事件） | `{ workspacePath, workspaceIdentity? }` | 每条帧带 `topic: "conversation/<sessionId>"`、`payload.kind: "snapshot" \| "deltas"`（`packages/ui/src/v4/agentConversationTransport.ts:214-216`；schema `packages/shared/src/zcode-protocol-v4/transport.ts:175-201`） |
| 持续 | `zcode-agent` | `onDynamicSessionLifecycle`（事件） | 同上 | `SessionLifecycleSnapshot`（`packages/ui/src/v4/agentConversationTransport.ts:268-273`） |
| 订阅失效 / runtime 重启 | `zcode-agent` | `resyncConversationV4` | `{ ..., subscriptionId, base, forceSnapshot? }` | 新快照（`packages/ui/src/v4/agentConversationTransport.ts:388-401`） |
| 释放（引用计数归零后 30s keep-warm） | `zcode-agent` | `unsubscribeConversationV4` | `{ workspacePath, workspaceIdentity?, subscriptionId }` | void（`packages/ui/src/v4/sessionDataLayer.ts:31`、`:134-160`；`packages/ui/src/v4/agentConversationTransport.ts:402-448`） |
| 面板不调用 | `zcode-agent` | `conversationRowsRangeV4` | `{ ..., beforeRowId?, limit }` | 只被时间线的 `loadOlder` 用；本面板不翻历史（`packages/ui/src/v4/conversationProjectionStore.ts:1319-1350`） |

关键事实：

- **面板自己新建一条 `SessionDataLayer`**，因为 side pane 挂在 `V4ConversationProvider` 之外（`packages/ui/src/v4/useTreemappingConversationMessage.ts:1-8`、`:74-86`）。所以桌面侧同一会话可能有两个订阅、两条帧监听（聊天一个、面板一个）；共享的只是同一个 RPC service proxy（也就是同一条频道连接），`SessionDataLayer` 每次都会自建 transport 并各自 `onFrame`（`packages/ui/src/v4/sessionDataLayer.ts:60-70`）。
- 初始快照是**尾部窗口 60 行**（`packages/shared/src/zcode-protocol-v4/core.ts:76` 的 `snapshotTailWindowRows: 60`），之后靠 `row.appended / row.upserted / row.delta / row.removed` 增量增长（`packages/shared/src/zcode-protocol-v4/delta.ts:111-124`）。面板只看这份窗口，不调 `rowsRange`。
- 安卓侧已在用同一组方法：`helloConversationV4` / `initializeConversationV4` / `onDynamicConversationFrame` / `subscribeConversationV4` / `unsubscribeConversationV4` / `conversationRowsRangeV4`（`android/data/ZCodeServices.kt:91-131`、`:311`），**只传 `workspacePath`，不合成 `workspaceIdentity`**（`android/data/SavedWorkflowStore.kt:8-11` 的约定）。→ 安卓不需要新建订阅，直接用 `AppStore.session.value.model.rows` 即可（见 §8）。

---

## 4. 数据形状

### 4.1 面板入参（组件 props）

```ts
export function TreemappingPane({
  activeTaskId, workspacePath, workspaceIdentity, source,
}: {
  activeTaskId: string | null;
  workspacePath: string;
  workspaceIdentity?: string;
  source: TreemappingSidePaneSource;   // { kind:"current" } | { kind:"message"; messageId; turnIndex? }
})
```

原文：`packages/ui/src/TreemappingPane.tsx:300-310`。

### 4.2 协议类型（原文摘录）

`ToolCallRow`（`packages/shared/src/zcode-protocol-v4/rows.ts:212-242`）：

```ts
export const toolCallRowSchema = z.object({
  ...rowBaseFields,                       // rowId, turnId, createdAt, actions, ...
  kind: z.literal("toolCall"),
  assistantResponseId: z.string().min(1).optional(),
  toolCallId: z.string(),
  toolName: z.string(),
  status: z.enum(["inputStreaming", "pendingApproval", "running", "success", "error", "cancelled"]),
  inputText: z.string(),
  input: z.unknown().optional(),
  ...
  output: toolOutputSchema.optional(),
  display: toolCallDisplaySchema.optional().catch(undefined),
  ...
  startedAt: timestampSchema.optional(),
  endedAt: timestampSchema.optional(),
});
```

`toolOutputSchema`（`packages/shared/src/zcode-protocol-v4/toolDisplay.ts:177-182`）：

```ts
export const toolOutputSchema = z.object({
  text: z.string(),
  display: toolResultDisplaySchema.optional().catch(undefined),
  truncated: z.object({ totalBytes: z.number(), ref: z.string() }).optional(),
});
```

`file_diff` 展示载荷（`packages/shared/src/zcode-protocol-v4/toolDisplay.ts:24-42`，`.strict()`）：

```ts
{
  kind: "file_diff",
  filePath: string,
  additions: number,          // int >= 0
  deletions: number,          // int >= 0
  structuredPatch: Array<{ oldStart; oldLines; newStart; newLines; lines: string[] }>,
  truncated?: boolean,
}
```

> 注意：UI 里还处理了 `kind === "file_diffs"`（多文件，`packages/ui/src/ToolCallBlocks/fileSummaries.ts:33-37`），但**协议 union 里没有 `file_diffs`**（只有 `file_diff`，`packages/shared/src/zcode-protocol-v4/toolDisplay.ts:24-42`）。在 v4 链路上这条路走不到，属于历史兼容。

`rows.window`（`packages/shared/src/zcode-protocol-v4/snapshot.ts:510-520`）：

```ts
export const rowsWindowSchema = z.object({
  window: z.array(displayConversationRowSchema),  // 尾部窗口，rowId 升序
  totalCount: z.number(),
  firstRowId: z.number().nullable(),
});
```

### 4.3 派生模型（原文摘录，`packages/ui/src/lib/treemappingActivity.ts:7-44`）

```ts
export type TreemappingFileKind = "viewed" | "written" | "modified" | "deleted";
export type TreemappingEventAction = "view" | "write" | "modify" | "delete";

export interface TreemappingActivityEvent {
  toolCallId: string;
  toolName: string;
  action: TreemappingEventAction;
  path: string;
  target: "file" | "directory";
  added: number;
  removed: number;
  timestamp: number;
  pending: boolean;
}

export interface TreemappingFileActivity {
  path: string;
  kind: TreemappingFileKind;
  added: number;
  removed: number;
  views: number;
  pendingToolCallIds: string[];
  lastTouchedAt: number;
  events: TreemappingActivityEvent[];
}

export interface TreemappingDirectoryActivity {
  path: string;
  views: number;
  lastTouchedAt: number;
  events: TreemappingActivityEvent[];
}

export interface TreemappingActivityModel {
  files: TreemappingFileActivity[];
  directories: TreemappingDirectoryActivity[];
  runningWithoutPathCount: number;
}
```

树节点（渲染层，`packages/ui/src/TreemappingPane.tsx:24-37`）：

```ts
interface TreemappingFileNode extends TreemappingFileActivity { type: "file" }
interface TreemappingDirectoryNode {
  type: "directory";
  path: string; views: number; lastTouchedAt: number;
  children: TreemappingNode[];
  events: TreemappingActivityEvent[];
}
```

汇总（`packages/ui/src/TreemappingPane.tsx:39-48`）：`{ added, removed, views, files, written, modified, deleted, pending }`。

### 4.4 一份示例（按 schema 组装，非抓包）

上游 e2e 里有一模一样的真实工具参数（Read + Edit 单文件，`packages/desktop/test/e2e/fixtures/upstream/conversation-session/conversation-session-background-file-diff.json:148-220`），CLI 侧 `file_diff` 的产生条件见 `apps/zcode-cli/packages/core/src/tool/executor/result-display.ts:280-296`。下面把两段拼成一条合法的 v4 行（字段值取自 fixture，display 按 `file_diff` schema 补全）：

```json
{
  "rowId": 43, "turnId": "turn_demo_1", "kind": "toolCall",
  "toolCallId": "toolu_e2e_background_file_diff_edit",
  "toolName": "Edit", "status": "success",
  "inputText": "{\"file_path\":\"background-file-diff-e2e/result.md\",\"old_string\":\"before-background-diff\",\"new_string\":\"after-background-diff\"}",
  "input": {
    "file_path": "background-file-diff-e2e/result.md",
    "old_string": "before-background-diff",
    "new_string": "after-background-diff"
  },
  "output": {
    "text": "The file background-file-diff-e2e/result.md has been updated successfully",
    "display": {
      "kind": "file_diff",
      "filePath": "background-file-diff-e2e/result.md",
      "additions": 1,
      "deletions": 1,
      "structuredPatch": [
        { "oldStart": 1, "oldLines": 1, "newStart": 1, "newLines": 1,
          "lines": ["-before-background-diff", "+after-background-diff"] }
      ]
    }
  },
  "startedAt": 1760000000200, "endedAt": 1760000000400
}
```

同一轮前面还有一行 `Read`（`toolCallId: toolu_e2e_background_file_diff_read`，`input.file_path` 同路径，`status:"success"`）。走一遍派生：

1. Read：`resolveToolCallIdentity` → family `file-read` → `inferReadAction` 返回 `"file"`（`packages/ui/src/lib/treemappingActivity.ts:147-167`）→ 产出一个 `action:"view", target:"file", path:"background-file-diff-e2e/result.md"`（`:444-487`）。
2. Edit：family `file-write` → `readRawToolCallFileSummaries` 命中 `display.file_diff`，`changeStat = { added:1, removed:1 }`、`actionLabel:"Edited"`（`packages/ui/src/ToolCallBlocks/fileSummaries.ts:66-101`）→ 动作判定：`rawOutputContentAction` 为 null（v4 的 `raw.rawOutput` 是字符串），`actionLabel === "Edited"` → `"modify"`（`packages/ui/src/lib/treemappingActivity.ts:418-428`）。
3. 合并同一个文件：`kind` 取 `modified`（优先级 deleted > written > modified > viewed，`:350-358`），`added=1, removed=1, views=1`，`events=[view, modify]`（`:360-396`）。
4. `buildTree`：`directories` 为空，文件按父路径 `background-file-diff-e2e` 挂到 root 下（`packages/ui/src/TreemappingPane.tsx:129-135`）。
5. 权重：文件 `max(1+1, 14) = 14`；目录聚合 diff 2 → `max(2,14) = 14`（`:206-222`）。
6. 默认选中：`findFirstFile` → 该文件；底部显示 `result.md` + 目录 `background-file-diff-e2e/` + `+1 -1`、`查看: 1`、`修改`，事件列表两行（先 `仅查看` 后 `修改`，按 `slice(-4)` 的时间顺序）（`:329-330`、`:451-470`）。

### 4.5 字段消费矩阵（安卓按这个取，别照抄全部启发式）

| 用途 | 桌面来源 | v4 行上的真实位置 | 安卓建议 |
|---|---|---|---|
| 文件路径 | `summary.path` | `input.file_path` / `input.path` / `input.filePath`…；`Read`、`Edit`、`Write` 都在 `input` 里（`packages/ui/src/lib/treemappingActivity.ts:169-221`） | 直接读 `input`，键顺序同上 |
| 增删行数 | `display.additions/deletions` | `output.display`（kind=`file_diff`） | 首选 |
| 增删行数（兜底） | `computeLineChangeStat(old,new)` | `input.old_string/new_string`（Edit）或 `input.content`（Write） | LCS 行级统计，见 `packages/shared/src/lineChangeStat.ts:20-83` |
| 是否待处理 | 旧 status ∈ {pending, in_progress} | `status ∈ {inputStreaming, pendingApproval, running}` | 直接判 v4 status |
| 时间 | `startedAt ?? Date.now()` | `startedAt`（CLI 时钟） | 见 §10 时钟坑 |
| 目录 view | `target:"directory"` 的事件 | Grep/Glob 的 `input.path`（`packages/ui/src/lib/treemappingActivity.ts:456-487`） | 可选，建议后置 |

---

## 5. 布局与配色算法

### 5.1 树构建（纯函数，`packages/ui/src/TreemappingPane.tsx:114-139`）

1. `root = createDirectory(workspaceLabel)`，`workspaceLabel = getPathLeaf(workspacePath) || workspacePath`（`:326`；`getPathLeaf` 取最后一段，`packages/ui/src/lib/path.ts:5-9`）。
2. 遍历 `model.directories`：`ensureDirectory(root, path)` 逐段建目录；把该目录的 `views` 加到节点、`lastTouchedAt` 取 max、`events` 追加（`packages/ui/src/TreemappingPane.tsx:121-127`、`:83-107`）。
3. 遍历 `model.files`：`ensureDirectory(root, getParentPath(file.path))`，把文件 push 到父目录的 `children`（`:129-135`）。
4. `sortTree(root)`（`:141-159`）：
   - 目录排在文件前；
   - 同类型按"子树 `added+removed` 降序"；
   - 再按 `path.localeCompare` 升序。
5. 根节点 `path` = workspace 标签，**不是** `"."`；而模型里 `"."` 的目录事件会被 `ensureDirectory` 归并到根（`:87-89`）。

路径归一化（`packages/ui/src/lib/treemappingActivity.ts:82-103`）：

```
1) 去空白、反斜杠换 "/"；空串或含 "\n" → 丢弃
2) 以 "<workspacePath>/" 开头 → 去掉该前缀（变成工作区相对路径）
3) 是绝对路径（"/" 开头 / Windows 盘符 / UNC）→ 去掉开头的 "/"（注意：工作区外的绝对路径会变成 "Users/xxx/..." 这样的假顶层目录）
4) 否则去掉开头的 "./"
目录路径额外去掉结尾的 "/"
```

### 5.2 权重（决定面积意图）

常量（`packages/ui/src/TreemappingPane.tsx:50-56`）：

| 常量 | 值 | 用途 |
|---|---|---|
| `VIEWED_ONLY_WEIGHT` | 6 | 只有 view、没有 diff 的文件/目录 |
| `MIN_CHANGE_WEIGHT` | 14 | 有变更但 diff 为 0，或"没活动"的兜底 |
| `ROOT_PATH` | `"."` | 根 |
| `DIRECTORY_BASIS_SCALE` | 64 | 目录 `flex-basis = sqrt(w) * 64` |
| `DIRECTORY_HEIGHT_SCALE` | 34 | 目录 `min-height = sqrt(w) * 34` |
| `FILE_BASIS_SCALE` | 52 | 文件 `flex-basis = sqrt(w) * 52` |
| `FILE_HEIGHT_SCALE` | 24 | 文件 `min-height = sqrt(w) * 24` |

公式（`:206-230`）：

```
fileWeight(f)   = (f.added + f.removed) > 0 ? max(added+removed, 14)
                : f.kind === "viewed" ? 6 : 14
dirWeight(d)    = diff = Σ子树(added+removed)
                  diff > 0 ? max(diff,14)
                  : Σ子树views > 0 ? 6 : 14
areaSide(w)     = sqrt(max(w, 1))
clamp(v,min,max) = min(max(v,min),max)
```

> 实现意图是"面积 ∝ 权重"（注释写的是"让矩形面积更接近活动权重"），但因为 `flex-grow` 又用了线性权重，实际是 **basis ≈ sqrt(w)、剩余空间按 w 线性分**，大 diff 被二次放大。安卓若想忠实，就照抄这两条；若想更接近"面积 ∝ 权重"，应把 grow 也改成 `w` 且 basis 也用 `w`（或直接用 squarified）。

### 5.3 尺寸（px；CSS 为 `box-sizing: border-box`）

目录（`:543-556`）：

```
flex-grow   = dirWeight
flex-shrink = 1
flex-basis  = depth === 0 ? auto : clamp(areaSide(w) * 64, 160, 360)
min-height  = depth === 0 ? auto : clamp(areaSide(w) * 34, 96, 220)
```
另外 depth > 0 时类里有 `flex-1`（`flex: 1 1 0%`）和 `min-w-0`；行内样式覆盖 grow/basis。

文件（`:626-632`）：

```
flex-grow   = fileWeight
flex-shrink = 1
flex-basis  = clamp(areaSide(w) * 52, 88, 260)
min-height  = clamp(areaSide(w) * 24, 58, 156)
min-width   = 80  (min-w-20)
```

算例（554dp 面板 → 主体内宽 530，根目录内部 510）：

| 节点 | w | sqrt | basis | min-height |
|---|---|---|---|---|
| 目录（depth 1） | 14 | 3.742 | 239.5 | 127.2 |
| 文件（diff 20） | 20 | 4.472 | 232.6（clamp 内） | 107.3 |
| 文件（仅查看） | 6 | 2.449 | 127.4 | 58.8 |
| 文件（diff 100） | 100 | 10 | 520 → 260 | 240 → 156 |

### 5.4 CSS flexbox 到底怎么排（必须照着实现的部分）

容器（`packages/ui/src/TreemappingPane.tsx:585`）：

```
display: flex; flex-wrap: wrap;
align-items: stretch; align-content: stretch;
gap: 8px; min-height: 80px; flex: 1 1 0%;
```

单行内的解析（Chromium 行为，逐条可实现）：

1. **换行判定**：按顺序累加每个 item 的 hypothetical main size（= `flex-basis` 被 `min-width`/`max-width` 夹过之后的 border-box 宽）+ 间距 8px；超过容器内宽就换行（当前行至少保留 1 个 item）。
2. **主轴上分配**：每行 `free = 容器内宽 - Σbasis - gap*(n-1)`；按 `flex-grow` 比例分给各 item：`w_i = basis_i + free * g_i / Σg`。`Σg = 0` 时按 `justify-content: flex-start` 靠左。
3. **交叉轴**：每个 item 的"内容高"与 `min-height` 取大 → 行高 = 行内最大者（`align-items: stretch` 把每个 item 拉到行高）；容器有确定高度且多余空间时，`align-content: stretch` 把多余高度均分给各行。
4. **高度是内容驱动的**：目录的高度 = 标题行（约 17px + `mb-2` 8px）+ 子节点区（其各行高度之和 + 行间距）+ 内边距 16px + 边框 4px；文件的高度 = 内容（名称行 20px + 可选目录行 20px + 间距 8px + 两行元信息 40px + `space-y-0.5`）+ 内边距 16px + 边框 4px ≈ 90–112px，再与 `min-height` 取大。父级的行高又依赖子级高度 → 自底向上迭代。
5. 根目录是**块级**（父容器 `div.p-3.overflow-auto` 是 block），`flex-grow/basis` 对它无效，宽度撑满。

> 精确到像素地复刻 Chromium 的嵌套 flex-wrap 内在高度，代价很高且没有产品收益。§8 给出可实现的替代方案；若要忠实，建议只做"一级目录 + 文件"两层，并按上面的 1–4 步自底向上算高度。

### 5.5 配色

着色只看 `kind`（`packages/ui/src/TreemappingPane.tsx:266-278`）：

| kind | 边框 | 背景 | 文字 | 其它 |
|---|---|---|---|---|
| `written`（写入） | `border-success/50` | `bg-success/15` | `text-foreground` | — |
| `modified`（修改） | `border-warning/50` | `bg-warning/20` | `text-foreground` | — |
| `deleted`（删除） | `border-destructive/60` | `bg-destructive/15` | `text-foreground` | 文件名加 `line-through`（`:671`） |
| `viewed`（仅查看） | `border-file-node-foreground/45` | `bg-file-node` | `text-foreground` | 无 |

边框宽度统一 2px；圆角：目录 8px、文件 6px。选中：`border-primary`（2px）；hover：`border-primary/60`；"最近 2s 被触碰"也用 `border-primary/60`（`:647`、`:650`）。

token 实际值（`packages/ui/src/styles.css`）。应用默认主题是 **zai-dark**（`packages/ui/src/useTheme.ts:86`，注释"默认主题统一收敛到 Zai dark"），落盘偏好 `light→zai-light`、`dark→zai-dark`（`:20-25`），同时挂 `.dark` 与 `.theme-zai-*`（`:60-68`）；`.theme-zai-*` 在样式表里更靠后，实际生效的是它。

| 语义 | token | zai-light | zai-dark |
|---|---|---|---|
| 面板背景 | `--color-background` | `#f8f8f8`（`:640`） | `#161616`（`:805`） |
| 卡片/底栏 | `--color-card` | `#ffffff`（`:665`） | `#2b2b2b`（`:830`） |
| 边框 | `--color-border` | `rgba(13,13,13,.10)`（`:655`） | `rgba(255,255,255,.10)`（`:820`） |
| ink | `--color-foreground` / `-subtle` / `-subtlest` | neutral-900 / 70% / 40%（`:734-737`） | neutral-100 / neutral-300@60% / @30%（`:899-902`） |
| 选中/主色 | `--color-primary` | `#000000`（`:722`） | `#ffffff`（`:887`） |
| 写入 | `--color-success` | `#1e8a3e`（`:740`） | `#46bf72`（`:905`） |
| 修改 | `--color-warning` | `#e07b00`（`:746`） | `#ff8a30`（`:912`） |
| 删除 | `--color-destructive` | `#e03131`（`:744`） | `#ff5c5c`（`:909`） |
| 仅查看底 | `--color-file-node` | `rgba(26,112,184,.10)`（`:780`） | `rgba(112,174,224,.16)`（`:946`） |
| 仅查看边/字 | `--color-file-node-foreground` | `#1a70b8`（`:782`） | `#8fc5ef`（`:948`） |
| `+N` | `--color-diff-added` | `#1e8a3e`（`:753`） | `#46bf72`（`:919`） |
| `-M` | `--color-diff-removed` | `#e03131`（`:755`） | `#ff5c5c`（`:921`） |

按 alpha 叠加到面板背景后的近似值（`/50` 等是 `color-mix(in oklab, color X%, transparent)`，合成结果与 sRGB alpha 叠加一致）：

| 样式 | 浅色（叠 `#f8f8f8`） | 深色（叠 `#161616`） |
|---|---|---|
| 写入 底 15% / 边 50% | `#d7e7dc` / `#8bc19b` | `#1d2f24` / `#2e6a44` |
| 修改 底 20% / 边 50% | `#f3dfc6` / `#ecba7c` | `#452d1b` / `#8a5023` |
| 删除 底 15% / 边 60% | `#f4dada` / `#ea8181` | `#392020` / `#a24040` |
| 仅查看 底 10/16% / 边 45% | `#e2eaf2` / `#94bbdb` | `#293239` / `#4c6578` |
| `+N` / `-M` | `#1e8a3e` / `#e03131` | `#46bf72` / `#ff5c5c` |

> 另有 Tailwind 默认调色板那套 token（`:396-412`、`:574-590`、`:436-438`、`:614-616`），只在非 zai 主题（纯 light/dark，如分享页）生效；数值是 oklch（`node_modules/tailwindcss/theme.css:15-124`），此处不展开。

### 5.6 图标与字体

- 目录：Lucide `FolderIcon`，14px，`text-foreground-subtle`，线宽 1.5（`packages/ui/src/Root.tsx:154`、`packages/ui/src/components/icons/windowIcons.ts:8`）。
- 文件：material-icons 的彩色 SVG，14px（文件框）/16px（底栏），路径 `public/material-icons/<icon>.svg`，共 1146 个；文件名别名见 `packages/ui/src/lib/fileDisplayHelpers.ts:42-72`、扩展名映射见 `:74-171`；加载失败回退 `INLINE_FALLBACK_FILE_ICON_SRC`（`packages/ui/src/lib/fileDisplay.tsx:10-20`、`:264-282`）。
- 字体：等宽 `--font-mono`（`ui-monospace, SFMono-Regular, Menlo, …, PingFang SC, …`，`packages/ui/src/styles.css:257-260`）；正文 14px，随设置 12–20px 缩放（`--ui-font-size`，`:92`、`:267`）。

### 5.7 动效

- 文件框入场：`animate-in fade-in zoom-in-95`（`packages/ui/src/TreemappingPane.tsx:643`），Tw animate 默认约 150ms（未在仓库中固定，**未确认**精确值）。
- 颜色过渡：`transition-colors duration-150`（目录 `:564`、文件 `:642`）。
- 待处理点：`animate-pulse`（`:658`）。
- 空态 loading：`animate-spin`（`:511`）。

---

## 6. 交互规则

### 6.1 点按一个方块

| 目标 | 行为 | 证据 |
|---|---|---|
| 文件 | `event.stopPropagation()` 后 `setSelectedPath(path)`：只更新底部详情，**不打开文件、不跳转、不请求 RPC** | `packages/ui/src/TreemappingPane.tsx:652-655` |
| 目录 | 同样只选中该目录（`onClick` 在 `<section>` 上），子级的 `stopPropagation` 防止点文件时顺带选中父目录 | `:568-571` |
| 根目录空白处 | 选中根（显示整棵树的汇总） | 同上 |
| 双击 / 长按 | 无任何处理 | 无监听 |

**没有下钻/上钻**：所有层级一次性渲染；"进入目录"这个概念不存在。

### 6.2 选中态

- 文件：`aria-pressed`、`data-selected`、2px `border-primary`（`:638-650`）。
- 目录：2px `border-primary`（`:566`）。
- 默认选中：`findFirstFile(tree)`——按排序后的 DFS 找到的第一个文件；没有文件时选根（`:329-330`、`:251-264`）。
- 选中节点在下一轮消失时自动回退到"第一个文件/根"（不是清空）。

### 6.3 hover / 提示

- 只对文件有 hover：`hover:border-primary/60`（`:642`）；目录**故意不做 hover**（注释说明避免父级被子级 hover 牵连，`:561-563`）。
- 唯一提示是原生 `title`：`${path} · +${added}/-${removed} · ${views} views`（`:637`），浏览器默认延迟/样式；没有自定义 Tooltip 组件。
- 触屏没有 hover，`title` 在 Android 上不会出现。

### 6.4 键盘与无障碍

- 文件是 `<button type="button">`：可 Tab 聚焦、Enter/Space 触发、`focus-visible:border-primary`、`focus-visible:outline-none`（`:635-642`）。
- 目录是 `<section onClick>`：**不可聚焦、无 role、键盘不可达**（`:559-571`）。
- 没有方向键导航、没有快捷键、没有 roving tabindex。

### 6.5 排序 / 筛选 / 搜索

- 全部没有。顺序固定为 §5.1 的排序；用户不能改。
- 没有"只看变更""只看某类型"的开关。
- 没有虚拟化/分页：所有文件一次渲染（长会话可能几十上百个方块）。

### 6.6 滚动

- 主体 `overflow-auto`：竖向滚动（内容超高时）；横向不会滚（`flex-wrap` 永远换行）。
- 底部事件列表 `max-h-24 overflow-auto`：最多显示 4 条，超出滚。

---

## 7. 后端确认（独立服务器模式下的可达性）

### 7.1 门禁扫描

- `TreemappingPane.tsx` 全文没有 `hostId` / `isDesktop` / `window.zcode` / Electron 判断；唯一的"环境"输入是 `workspacePath`、`workspaceIdentity`、`activeTaskId`（`packages/ui/src/TreemappingPane.tsx:300-346`）。
- 外层 side pane 的 `isDesktop` 只传给 `GitPane`、`FileManager` 等（`packages/ui/src/app-shell/AnimatedSidePanePanel.tsx:1325`、`:1361`、`:1421`），treemapping 分支没传（`:1372-1379`）。
- `handleOpenTreemapping` 的隐藏与 host 无关，是产品决策（`packages/ui/src/hooks/useAppPanels.ts:1239-1243`）。

### 7.2 数据接口是否可达

- 频道：`zcode-agent`；手机远控 allowlist 明确包含 `ServiceChannels.ZCodeAgent`（`packages/desktop/src/host/windowHostAttachmentRpcPolicy.ts:21-78`，第 38 行）。代码注释也写明"ZCodeAgent 频道经 RPC 暴露（桌面 Renderer；手机远控 allowlist 也含它）"（`packages/services/src/zcode-agent/zcodeAgent.ts:1123-1124`）。
- 独立服务器：`packages/zcode-server-cli` 的 HTTP/WS 入口把整份 `ServiceCollection` 直接暴露到 `/ws`（`clientMode: "web-remote-replayable"`），没有桌面那层 allowlist（`packages/zcode-server-cli/src/server-core/http.ts:104-115`、`:273-284`）；`/ws/host` 另走 capability 校验（`:287-306`）。
- 安卓实测链路：同一个 `@zcode/rpc` 客户端已经在调用 `helloConversationV4` / `initializeConversationV4` / `onDynamicConversationFrame` / `subscribeConversationV4`（`android/data/ZCodeServices.kt:88-131`），时间线能正常出数据 → 订阅/帧/行解析这条路已实测可用。面板额外只用到 `getSessionLifecycle`，而它在消费者侧是**可选**的（`packages/ui/src/v4/conversationProjectionStore.ts:637-643` 先判存在再调），安卓不实现也能跑。
- `hostId` 不会被面板读取；它只在外层项目/工作区解析时用到。安卓侧显式**不合成 `workspaceIdentity`**（`android/data/SavedWorkflowStore.kt:8-11`），订阅参数只有 `workspacePath`（`android/data/ZCodeServices.kt:118`）——这与上游 `ZCodeAgentWorkspaceTarget.workspaceIdentity?` 是可选的相符（`packages/services/src/zcode-agent/zcodeAgentPluginParams.ts:9-14`）。
- 因此：**不会因为 `hostId !== "local"` 拿不到数据**。唯一会拿不到数据的情况是 `activeTaskId` 为空（桌面面板直接空态，`packages/ui/src/TreemappingPane.tsx:316-320`）或会话订阅失败。

### 7.3 独立服务器模式下会走哪边

| 分支点 | 桌面 local | 独立服务器（`remote:server:localhost` / 安卓） | 对本面板的影响 |
|---|---|---|---|
| `workspaceIdentity` | 无（空） | 上游会合成 `remote:server:localhost:/path`（`packages/shared/src/remote-workspace-identity.ts:191-195`）；**安卓当前不传** | transport 里只影响 TTFT 校准与 lifecycle 过滤（`packages/ui/src/v4/agentConversationTransport.ts:143-163`），不影响行数据 |
| `clientMode` | `desktop-continuous` | 服务端 `/ws` 固定给 `web-remote-replayable`（`packages/zcode-server-cli/src/server-core/http.ts:281`） | 投递 profile 从 continuous 换 replayable：流式只推 `text`，不推 `inputText`/`output.text`（`packages/shared/src/zcode-protocol-v4/core.ts:35-59`）。**运行中的写文件工具在终态前可能没有 `input`/`display`**，方块会晚一拍出现（终态行一定有）——"是否早于终态可见"**未确认**，取决于 CLI 投影 |
| 握手 `clientKind` | `desktop` | 上游按 `hello.clientMode` 选 desktop/web（`packages/ui/src/v4/agentV4ConnectionHandshake.ts:43`）；安卓写死 `"desktop"`（`android/data/ZCodeServices.kt:102`） | 不影响数据；schema 还接受 `mobileRemote` / `mobileApp`（`packages/shared/src/zcode-protocol-v4/transport.ts:84`） |
| `snapshotTailWindowRows` | 60 | 60 | 最后一轮如果行数 > 60（超多工具调用），最早的工具可能不在窗口里 |

### 7.4 数据量与刷新

- 一次订阅、持续推送；面板不轮询、不手动刷新。流式期间每来一帧就重算 model/tree 并重渲染（`packages/ui/src/TreemappingPane.tsx:321-328`）。
- 只取**最后一个 assistant 轮**：从 rows 末尾往前找第一条 `assistantText / reasoning / toolCall / subagent` 行所在的 `turnId`，再筛该 turn 的所有 `toolCall` 行（`packages/ui/src/v4/useTreemappingConversationMessage.ts:18-23`、`:29-51`）。
- 由此产生两个反直觉行为：① 刚发出一条用户消息、新轮还没产出任何行时，面板仍显示**上一轮**；② `source.kind === "message"` 的 `messageId` 被完全忽略，永远看"当前最后一个 assistant 轮"（`:26-61`）。

---

## 8. 手机上能不能做的初判

### 8.1 空间预算（554dp 宽、200–280dp 高）

- 头部（标题 17 + 副标题 17 + `py-3` 24 + `mt-3` 12 + 汇总格 54 + 边框 1）≈ **125px**。
- 底部（`py-2` 16 + 两行 34 + `mt-1` 4）≈ **54px**；选中文件且带事件时再加 `mt-2` 8 + 最多 96 = **158px**。
- 板上还有一条面板栏（安卓 `PanelBar` 固定 36dp，`android/ui/panel/Panels.kt:40`）。
- 结论：280dp 的面板 → 内容 ≈ 244dp；扣掉头 125 + 底 54 ≈ **只剩 65dp 给图**；200dp 的面板 → **负数**。而一个文件框的自然高度就有 90–112px。**照抄必挂**。

### 8.2 安卓已有骨架（可直接复用）

| 已有 | 位置 | 说明 |
|---|---|---|
| 面板槽位 + 高度可拖 | `android/ui/shell/WorkspaceShell.kt:92-113`、`:55-57` | 默认占主内容区 50%，可拖 20%–80% |
| 面板栏（切换 + 关闭） | `android/ui/panel/Panels.kt:38-51` | 36dp 高，已有 Treemapping 标签 |
| 占位内容 | `android/ui/panel/Panels.kt:53-63` | 只需替换 `Panel.Treemapping` 分支 |
| squarified 布局（纯计算） | `android/ui/panel/TreemapLayout.kt:24-97` | `squarifyLayout(weights, bounds)`：按面积、长宽比最优化；已处理 0/NaN 权重 |
| 主题色 | `android/ui/theme/Theme.kt:150-270` | 已有 `success/warning/error/fileNode/fileNodeBackground/card/foregroundSubtle/foregroundSubtlest`，数值与桌面 token 一致（见附录 B） |
| 文案 | `android/ui/Zh.kt:1974`、`:2031-2045` | 16 条都已抄好，但目前只有标题被用 |
| 会话数据 | `android/data/AppStore.kt:134`、`ConversationSession.model` | `ConversationModel.rows: List<ConversationRow>`，行里有 `json`（可取 `input` / `output.display`） |

### 8.3 建议的改法（按优先级）

1. **别复刻嵌套 flex**：用已有的 `squarifyLayout` 做**一层**（或"根 + 一级目录"）扁平树图。目录用外框/留白表达，文件是唯一可点方块；点目录框的标题区＝把它当"选中目录"（等价于桌面点目录）。
2. **头部压成一行**：`Treemapping · 12 文件 · +34 -12 · 5 查看`（12–14sp，单行，超出省略）；`Live/Snapshot` 做成标题右侧的小圆点或胶囊。省约 90dp。
3. **底部只在选中时出现**：默认不占高度；选中后用一个 44–56dp 的横条（文件名 + 变更标签 + `+N -M`），或直接弹 bottom sheet 显示事件列表。别常驻 158dp。
4. **方块内文字只留文件名**（11–12sp，1 行，超出用 `…`），`+N/-M` 画在方块右下角（可选）；方块小于 64×40dp 时只画颜色不画字。
5. **没有 hover → 点按选中，长按显示信息**：长按弹一个小卡片（全路径、`+N/-M`、views、最近事件），替代桌面原生 `title`。双击/再次点按已选中的目录可以"聚焦该子树"（可选增强，桌面没有）。
6. **Top-N 降噪**：按权重取前 40–60 个文件；其余聚合成一个灰色的"N 个其他文件"方块（点它展开列表）。桌面没有这个，但 200dp 高的板子需要。
7. **空态保留**：文案短版「本轮暂无文件活动」+ 运行中转圈；不要整段描述（占 3 行）。
8. **数据直接从现有会话取**：`AppStore.session.value?.model.value?.rows`，不要为面板再开一条订阅（桌面是被架构逼的，安卓没必要）。

### 8.4 Canvas 实现要点

- 单位统一用 dp 计算、绘制时 `with(LocalDensity.current) { dp.toPx() }`；不要混 px。
- 文本测量用 `rememberTextMeasurer()` + `drawText`，按 `maxWidth` 做省略（或用 `TextOverflow.Ellipsis` 的 `TextMeasurer` 重载）；中文文件名按字符截断，不要按 word。
- 方块间隙 4–6dp（桌面 8px 在 554dp 上偏大）；圆角 4–6dp；边框 1–2dp。
- 点击命中：保存"文件方块列表 + Rect"，用 `pointerInput { detectTapGestures(onTap=…) }` 反查；不要靠 Compose 子组件（会退回布局系统）。
- 长按：`detectTapGestures(onLongPress=…)`，弹 `Popup`/`ModalBottomSheet`。
- 深色：直接用 `ZCodeTheme.colors`，不要写死色值；`isDark` 判断可用 `brand == Color.White`（`android/ui/theme/Theme.kt:87`）。
- 每次 rows 变化重算：`remember(rowsRevision)` 里做纯函数（`ConversationModel.revision` 已经在变）。
- 性能：单 Canvas 一次 `drawRect` 循环（<100 个方块足够）；不要为每个方块建 Composable。

### 8.5 能保留 / 建议砍掉

| 桌面元素 | 手机 |
|---|---|
| 标题 / 范围副标题 / Live 胶囊 | 保留（压成一行） |
| 三格汇总（文件/Diff/查看） | 保留为一行内联数字，不做三张卡 |
| 目录嵌套框 | **砍**（改扁平 + 目录分组标题，或一级嵌套） |
| 文件框（图标/文件名/目录/变更标签/diff） | 保留文件名 + diff；目录行与变更标签并入长按卡 |
| 底部详情 + 事件列表 | 选中时才出；事件列表放 sheet |
| 原生 `title` | 改长按卡 |
| 选中边框 | 保留（2dp primary） |

---

## 9. 顺序总表（从协议到像素）

1. 会话已订阅（`zcode-agent` / `subscribeConversationV4`），`rows.window` 就绪（60 行起，增量增长）。
2. 取最后一个 assistant 轮：从 rows 末尾向前找第一条 `assistantText|reasoning|toolCall|subagent` 的 `turnId`（`packages/ui/src/v4/useTreemappingConversationMessage.ts:29-40`）。
3. 收集该 turn 的所有 `toolCall` 行（`:41-51`）。
4. 逐行解析成事件（`packages/ui/src/lib/treemappingActivity.ts:562-593`）：
   a. 写类工具（`Write/Edit/ApplyPatch`）→ 文件事件（`display.file_diff` 优先，否则 input 启发式）；
   b. 非写类：`Read` → 文件 view；`Grep/Glob` → 目录 view；`Bash` 等 → 不产生事件；
   c. 没有事件的运行中工具 → `runningWithoutPathCount++`。
5. 按路径合并成 `files` / `directories`（kind 取优先级最高，added/removed/views 累加，events 保序）。
6. `buildTree`：逐段建目录、挂文件、根 = workspace 叶子名。
7. `sortTree`：目录优先 → 子树 diff 降序 → 路径升序。
8. 选默认节点：`selectedPath` 命中则用之，否则第一个文件，否则根。
9. 计算每个节点的 weight（diff 下限 14 / 仅查看 6 / 兜底 14）。
10. 布局：根块级撑满；子级按 `basis=clamp(sqrt(w)*scale,…)` 换行、按 `grow=w` 分配剩余宽度、按内容/min-height 定行高。
11. 绘制：目录 2px 中性边框 + 标题行（folder 图标 + 名称 + 聚合 diff + `· Nv`）；文件 2px 状态色边框 + 状态色 15–20% 底 + 图标 + 文件名 + 目录 + 变更标签 + `+N/-M` 或 `N views`（选中/hover/最近触碰改边框色）。
12. 命中测试：点文件/目录 → 更新 `selectedPath`（只此一件事）。
13. 底部按选中节点重算：标识 + 聚合 diff + views + 变更标签/文件数 +（文件）最近 4 条事件。
14. 头部汇总按根节点重算：文件数 / 总 diff / 总 views。
15. 流式期间重复 1–14（没有防抖、没有节流）。

---

## 10. 无调用点的导出、死代码、移植坑

### 10.1 死代码 / 死词条 / 不可达分支

| 项 | 证据 | 说明 |
|---|---|---|
| `activateTreemappingSidePane` | `packages/ui/src/lib/workspaceSidePane.ts:1904-1910` | 全仓零调用点（只定义） |
| `createTreemappingSidePaneTab` | `packages/ui/src/lib/workspaceSidePane.ts:721-731` | 只被上面那个函数调用 |
| `handleOpenTreemapping` | `packages/ui/src/hooks/useAppPanels.ts:1237-1248`、`:2146` | 只被 return，不被解构/调用 |
| `source.kind === "message"` 分支 | `packages/ui/src/TreemappingPane.tsx:356-365` | 没有任何代码创建该 source；`messageId` 也从未被读 |
| `treemapping.detail.directoryFiles` | `packages/ui/src/i18n/locales/zh-CN.ts:2214` | 全仓零引用（5 种语言都翻了，都没用） |
| `file_diffs` 多文件分支 | `packages/ui/src/ToolCallBlocks/fileSummaries.ts:33-37` | 协议 union 没有 `file_diffs`（`packages/shared/src/zcode-protocol-v4/toolDisplay.ts:24-42`），v4 链路不可达 |
| `summary.written/modified/deleted/pending` | `packages/ui/src/TreemappingPane.tsx:39-48`、`:175-199` | 算了但没渲染 |
| 目录节点的 `events` | `packages/ui/src/TreemappingPane.tsx:28-35`、`:451` | 收集了，只在文件分支显示 |
| 目录节点的 `lastTouchedAt` | `:125` | 只写不读（只有文件用 `recentlyTouched`） |
| 安卓侧同名死词条 | `android/ui/Zh.kt:2031-2045` | 16 条里 15 条当前未引用（只有标题被 `Panels.kt:31` 用） |

### 10.2 移植坑（按踩坑概率排序）

1. **别按名字找 treemap 算法**。上游没有；安卓已有 `squarifyLayout` 反而是"更好的实现"，不要为了"忠实"去写 flex-wrap 仿真。
2. **权重不是面积**。`flex-grow=w` + `basis≈sqrt(w)` 会让大 diff 被二次放大；照抄公式前先决定你要"像桌面"还是"面积正比"。
3. **`views` 有两套语义**：目录标题里的 `· Nv` 只算该目录自己的 view 事件（`packages/ui/src/TreemappingPane.tsx:582`），底部/汇总里的 views 是子树求和（`:344`、`:161-200`）。照抄时别合并。
4. **`views` 文案是硬编码英文**：文件框 `{n} views`（`:689`）、目录 `· {n}v`（`:582`）；i18n 里没有这两条。安卓要本地化就得自己补。
5. **时间戳跨进程**：`lastTouchedAt` 来自 `toolCall.startedAt`（CLI 时钟，`packages/shared/src/zcode-protocol-v4/rows.ts:239`），却和 `Date.now()` 比较做"2 秒内高亮"（`packages/ui/src/TreemappingPane.tsx:624`）。设备与服务端时钟有偏差时高亮会永远亮或永远不亮。安卓建议改成"本次会话内最近一次变化"或直接用帧到达时间。
6. **`recentlyTouched` 不会自己刷新**：没有定时器，只在别的状态触发重渲染时才算一次（`:624`）。所以它其实依赖"流式期间频繁重渲染"，空闲后不会褪色。
7. **初始窗口只有 60 行**（`packages/shared/src/zcode-protocol-v4/core.ts:76`）。最后一轮工具特别多时，最早的文件活动会缺；桌面没有补偿（不调 `rowsRange`）。安卓的行窗口更大（会 prepend 历史），但要小心"最后一轮"可能跨页。
8. **只取最后一个 assistant 轮**，且"assistant 轮"的判定是"含 assistantText/reasoning/toolCall/subagent 行的 turn"（`packages/ui/src/v4/useTreemappingConversationMessage.ts:18-23`）。用户刚发消息时仍显示上一轮。
9. **写类判定靠工具身份**：`hasWritableToolSemantic` 只认 family `file-write`（`packages/ui/src/ToolCallBlocks/fileSummaryHeuristics.ts:21-29`）；`Bash` 里的 `sed -i`、`cat >`、`rm` 一律不算（`docs/ui/treemapping.md:10`）。安卓若想更准，得自己解析 shell 命令（不建议）。
10. **diff 行数的兜底是 LCS**，不是 git diff：`computeLineChangeStat` 先剥公共前后缀，再 O(n·m) LCS；`trimmedBefore.length * trimmedAfter.length > 400_000` 时退化成"整段算增+整段算删"（`packages/shared/src/lineChangeStat.ts:1-18`、`:64-66`）。
11. **空态只看文件数**：只有目录 view（例如一连串 `ls`/`Grep`）时 `files === 0` → 显示空态，哪怕目录树非空（`packages/ui/src/TreemappingPane.tsx:390`）。
12. **工作区外路径会造出假顶层目录**：绝对路径去掉了开头的 `/`（`packages/ui/src/lib/treemappingActivity.ts:93-95`），`/etc/hosts` 会变成 `etc/hosts` 挂在根下。安卓在服务端模式下工作区固定，问题较小，但跨项目/附加目录时会出现。
13. **Grep 的 `path` 若是文件也会被当目录**：`readAction === "search" && rawPaths.length === 0` → `target = "directory"`（`packages/ui/src/lib/treemappingActivity.ts:460-465`）。v4 下 `output.text` 是字符串、解析不出结果路径，几乎总走这条。
14. **`file_diff` 只有单文件**；协议里没有多文件版本（见 10.1）。一次 `apply_patch` 改多个文件时，v4 行最多给一个 `file_diff`。
15. **replayable 投递**下 `inputText`/`output.text` 不流式（`packages/shared/src/zcode-protocol-v4/core.ts:48-59`），运行中的写工具可能既无 `input` 也无 `display`，方块要等终态。桌面自己也是这个 profile 的服务端（`packages/zcode-server-cli/src/server-core/http.ts:281`）。
16. **递归渲染没有深度/数量上限**：模型里的每个文件都会变成一个 `<button>`，深目录会层层套框。安卓放 200dp 高的板子里必须先做 Top-N。
17. **目录不可聚焦**（`<section>` 而非 button），照抄会丢掉键盘可达性；安卓触屏无所谓，但如果接外接键盘，建议目录也做成可聚焦。
18. **`flex-basis` 的 clamp 是 88–260px**：在 554dp 宽、只有 2–3 个文件时每个文件会被拉到 260px 上限再 grow 填满，所以"大 diff"在小数量下看不出差别；这是桌面设计的一部分，别以为是 bug。
19. **样式类 `animate-in` 需要 `tw-animate-css`**（`packages/ui/src/TreemappingPane.tsx:643`）；安卓对应 `AnimatedVisibility` + `fadeIn/scaleIn`，默认 150ms 即可。
20. **`text-ui-base` 不设行高**（编译产物只有 `font-size`）。桌面的实际行高是浏览器默认 `normal`，不是 1.5；按 21px 去算会高估 20%。

---

## 附录 A：全部 `treemapping.*` 词条（zh-CN 原文）

| id | 中文 | 行号（`packages/ui/src/i18n/locales/zh-CN.ts`） | 使用点 |
|---|---|---|---|
| `treemapping.title` | Treemapping | 2142 | 头部标题、tab 标题、tab 总览 |
| `treemapping.badge.live` | Live | 2199 | 头部胶囊（live） |
| `treemapping.badge.snapshot` | Snapshot | 2200 | 头部胶囊（snapshot） |
| `treemapping.scope.current` | 当前轮 tool call 活动 | 2201 | 副标题 |
| `treemapping.scope.turn` | 第 {turn} 轮 tool call 活动 | 2202 | 副标题（不可达分支） |
| `treemapping.summary.files` | 文件 | 2203 | 汇总格 / 底栏 |
| `treemapping.summary.diff` | Diff | 2204 | 汇总格 |
| `treemapping.summary.views` | 查看 | 2205 | 汇总格 / 底栏 |
| `treemapping.empty.title` | 本轮暂无文件活动 | 2206 | 空态 |
| `treemapping.empty.description` | 当前轮读取、搜索、编辑、新建或删除文件后，Treemapping 会显示在这里。 | 2207-2208 | 空态 |
| `treemapping.empty.running` | {count} 个 tool call 正在运行，但还没有解析到文件路径。 | 2209 | 空态 |
| `treemapping.change.written` | 写入 | 2210 | 文件框 / 底栏 / 事件列表 |
| `treemapping.change.modified` | 修改 | 2211 | 同上 |
| `treemapping.change.deleted` | 删除 | 2212 | 同上 |
| `treemapping.change.viewed` | 仅查看 | 2213 | 同上 |
| `treemapping.detail.directoryFiles` | {count} 个文件 | 2214 | **无引用（死词条）** |

en-US / ja-JP / ko-KR / ru-RU 各 16 条齐全（`packages/ui/src/i18n/locales/en-US.ts:2320`、`:2377-2392`）。

## 附录 B：颜色 → 安卓 `ZCodeColors` 映射

| 桌面 token | 安卓字段 | 浅色 | 深色 |
|---|---|---|---|
| `--color-success` | `success` | `#1e8a3e` | `#46bf72` |
| `--color-warning` | `warning` | `#e07b00` | `#ff8a30` |
| `--color-destructive` | `MaterialTheme.colorScheme.error` | `#e03131` | `#ff5c5c` |
| `--color-file-node` | `fileNodeBackground` | `rgba(26,112,184,.10)` | `rgba(112,174,224,.16)` |
| `--color-file-node-foreground` | `fileNode` | `#1a70b8` | `#8fc5ef` |
| `--color-diff-added` | `success` | `#1e8a3e` | `#46bf72` |
| `--color-diff-removed` | `MaterialTheme.colorScheme.error` | `#e03131` | `#ff5c5c` |
| `--color-background` | `MaterialTheme.colorScheme.background` | `#f8f8f8` | `#161616` |
| `--color-card` | `card` | `#ffffff` | `#2b2b2b` |
| `--color-border` | `MaterialTheme.colorScheme.outline` | `rgba(13,13,13,.10)` | `rgba(255,255,255,.10)` |
| `--color-primary` | `MaterialTheme.colorScheme.primary` | `#000000` | `#ffffff` |
| `--color-foreground-subtle` | `foregroundSubtle` | neutral-900@70% | neutral-300@60% |
| `--color-foreground-subtlest` | `foregroundSubtlest` | neutral-900@40% | neutral-300@30% |

安卓定义见 `android/ui/theme/Theme.kt:150-270`（浅色 `LightZCode`、深色 `DarkZCode`）。

## 附录 C：常量表

| 常量 | 值 | 证据 |
|---|---|---|
| `VIEWED_ONLY_WEIGHT` | 6 | `packages/ui/src/TreemappingPane.tsx:50` |
| `MIN_CHANGE_WEIGHT` | 14 | `:51` |
| `ROOT_PATH` | `"."` | `:52` |
| `DIRECTORY_BASIS_SCALE` / 上下限 | 64 / 160–360 | `:53`、`:551` |
| `DIRECTORY_HEIGHT_SCALE` / 上下限 | 34 / 96–220 | `:54`、`:555` |
| `FILE_BASIS_SCALE` / 上下限 | 52 / 88–260 | `:55`、`:628` |
| `FILE_HEIGHT_SCALE` / 上下限 | 24 / 58–156 | `:56`、`:631` |
| 间距 | gap 8px、目录 padding 8px、主体 padding 12px、头部 `12/16`、底部 `8/12` | `:350`、`:389`、`:403`、`:559`、`:585`、`:641` |
| 边框/圆角 | 2px；目录 8px、文件 6px、汇总格 8px | `:478`、`:559`、`:641`、`:564` |
| 文件最小宽 / 最小高 | 80px / 58–156px | `:631`、`:641` |
| 事件列表上限 | 4 条、最高 96px | `:452-453` |
| 最近触碰窗口 | 2000ms | `:624` |
| 初始快照窗口 | 60 行 | `packages/shared/src/zcode-protocol-v4/core.ts:76` |
| keep-warm | 30s | `packages/ui/src/v4/sessionDataLayer.ts:31` |

## 附录 D：与安卓现有代码的对接点（建议）

1. `android/ui/panel/Panels.kt:55-63`：把 `Panel.Treemapping` 的占位分支换成 `TreemappingPane(model)`，其余面板不变。
2. 新建 `android/ui/panel/TreemappingPane.kt`：
   - 数据：`AppStore.session` → `ConversationSession.model` → `ConversationModel.rows`（`android/data/AppStore.kt:134`、`android/data/ConversationSession.kt:71`）。
   - 派生：新建 `TreemappingModel.kt`（纯函数，输入 `rows: List<ConversationRow>, workspacePath: String`，输出 `files/directories/runningWithoutPathCount` + 树 + 权重），逻辑照 §5.1–5.2，但**直接从 `row.json` 读 `input` / `output.display`**，不要复刻 `fileSummaryHeuristics` 那一整套文本嗅探。
   - 绘制：`Canvas` + `squarifyLayout`（`android/ui/panel/TreemapLayout.kt:24`）。
   - 颜色：`ZCodeTheme.colors`（附录 B）。
   - 文案：`Zh.TREEMAPPING_*`（`android/ui/Zh.kt:2031-2045`），删掉或忽略 `TREEMAPPING_DETAIL_DIRECTORY_FILES`。
3. 入口已经在面板栏里（`android/ui/AppModel.kt:71-77`），不需要改导航。
4. 高度：利用 `WorkspaceShell` 的可拖比例（默认 0.5、最小 0.2，`android/ui/shell/WorkspaceShell.kt:55-57`）；图本身要能在 160dp 内可读（见 §8.3）。
