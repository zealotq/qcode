# ZCode 桌面版界面清单（Android Jetpack Compose 移植用）

> 目标读者：从零用 Jetpack Compose 原生重写 ZCode（v4.0.0）桌面 UI 的工程师。
> 源码仓库（只读）：`/Users/tangzhuo/Desktop/zcode-P26/upstream/ZCode`。
> 本文所有组件名、文件名、design token 名保持原文；界面文案以 `packages/ui/src/i18n/locales/zh-CN.ts` 的简体中文词条为准（词条 id 均已标注，实现时可直接查该文件取精确文案）。
> 未标注行号时，路径均为仓库内相对路径（root = `upstream/ZCode/`）。

---

## 1. 设计系统要点

权威文件：
- `DESIGN.md`（仓库根，设计规则唯一来源）
- `packages/ui/src/styles.css`（全部 token 数值；Zai Light 在 `.theme-zai-light`（L636 起），Zai Dark 在 `.theme-zai-dark`（L802 起），fallback light/dark 在 `:root` / `.dark`）
- 基础组件库：`packages/ui/src/components/ui/`（button.tsx、dialog.tsx、dropdown-menu.tsx、select.tsx、tabs.tsx、toast.tsx、tooltip.tsx、popover.tsx、switch.tsx、checkbox.tsx、input.tsx、textarea.tsx、badge.tsx、avatar.tsx、progress.tsx、spinner.tsx、separator.tsx、scroll-area.tsx、resizable.tsx、diff-viewer.tsx、command.tsx、context-menu.tsx、alert-dialog.tsx、hover-card.tsx、kbd.tsx 等）

### 1.1 字号体系 `text-ui-*`（强制）

所有 UI 文本必须走 `text-ui-*` 刻度，由单一变量 `--ui-font-size`（默认 `14px`）驱动（styles.css L265-273）：

| Token | 公式 | 默认值 |
|---|---|---|
| `text-ui-xl` | `--ui-font-size + 4px` | 18px |
| `text-ui-lg` | `--ui-font-size + 2px` | 16px |
| `text-ui-base` | `--ui-font-size` | 14px |
| `text-ui-caption` | `--ui-font-size - 1px` | 13px |
| `text-ui-sm` | `--ui-font-size - 2px` | 12px |
| `text-ui-xs` | `--ui-font-size - 4px` | 10px |
| `text-ui-2xs` | `--ui-font-size - 5px` | 9px（仅限工作流图轴刻度，禁止用于内容） |
| `text-ui-settings-title` | `+10px`，行高 4/3 | 24px（仅设置页大标题） |
| `text-ui-settings-title-lg` | `+16px`，行高 1.2 | 30px（仅设置页大标题 lg 断点） |
| `text-mobile-input-safe` | 固定 16px | 移动 Web 输入框防 iOS 聚焦缩放专用 |

语义角色（DESIGN.md「Type roles」）：
- `text-ui-xl` = Markdown h1；`text-ui-lg` = h2；`text-ui-base` = h3-h6 + 正文 + 常规按钮 + 工作区标题（h3/h4 用 `font-semibold`、h5 `font-medium`、h6 `font-normal` 区分层级）
- `text-ui-sm` = 次要文案、Tooltip 正文、Markdown 行内代码；`text-ui-xs` = 快捷键帽、徽标、计数器、极弱元数据
- 代码/路径/命令用 `font-mono`（栈见下）；不允许 `text-[13px]` 等任意值。

### 1.2 字体族（styles.css L175-181, L230-233）

- `--font-sans`：`"ZCode Han JP", "ZCode Han SC", ui-sans-serif, system-ui, sans-serif, + Emoji 栈`（日/韩/中文按 lang 前缀切换专属栈）
- `--font-mono`：`ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", "Courier New", "Microsoft YaHei UI", "PingFang SC", "Noto Sans CJK SC", monospace`（CJK 无衬线显式插入 monospace 前，避免中文落宋体）
- Android 对应：正文用系统 sans（Roboto + Noto Sans CJK SC），代码用 Roboto Mono / JetBrains Mono + CJK 回退。

### 1.3 间距 / 尺寸约定

- 基础单位 4px；节奏：4px 图标-文字紧凑间距 / 8px 控件内边距 / 12px 密集列表行 / 16px 卡片面板内边距 / 20-24px 大区块与对话框内部。
- 图标尺寸档：`size-3`(12) `size-3.5`(14) `size-4`(16，默认) `size-5` `size-6`；控制高度档：`h-6` `h-7` `h-8` `h-9`；方形图标按钮：`size-6/7/8/9`。
- Button 组件尺寸（components/ui/button.tsx）：`default`=h-7、`xs`=h-5、`sm`=h-6、`lg`=h-8、`icon-*` 变体；常规输入框 h-9，紧凑过滤输入 h-7/h-8。

### 1.4 圆角规则（容器层级制）

- 第一个圆角容器从 `rounded-xl`(12px) 起；嵌套依次 `rounded-lg`(8px) → `rounded-md`(6px) → `rounded-sm`(4px，下限)。布局包装层不计层级。
- 控件（按钮/输入/Select 触发器）默认 `rounded-lg`，按最近圆角父级降档（父 `rounded-lg` → 控件 `rounded-md`）。
- 允许 `rounded-2xl`(16px) 的白名单：主聊天输入壳 `ChatPromptEditor`、会话状态浮面板（`ConversationStatusPanel`）、Side Pane 完整视图浮层、Toast、品牌图标底板；对话框壳一律 `rounded-2xl`（仅附件预览 / 反馈截图预览 / CUA 截图预览三个预览对话框为 `rounded-xl` 例外）。
- 菜单/下拉/Select 展开层/`@`-`/` 建议面板壳统一 `rounded-lg`，菜单项 hover 用 `rounded-md`；子菜单独立重启 `rounded-lg`。
- `rounded-full` 仅限刻意的胶囊/圆形（发送按钮为圆形 `rounded-full`；停止按钮同）。
- Linux 窗口壳 `16px` 外半径 + `12px` 工作区面板 + `4px` inset 同心圆（DesktopWindowFrame.tsx L40：`rounded-[16px] [clip-path:inset(0_round_16px)]`，最大化归零）。

### 1.5 颜色语义 token（Zai Light / Zai Dark 实值）

两套主题的实值都直接来自 styles.css；下表列出 Android 需要复刻的核心语义 token（Light / Dark）：

**结构与表面**
| Token | Zai Light | Zai Dark |
|---|---|---|
| `--color-background` | `#f8f8f8` | `#161616` |
| `--color-background-win-alt` | `#ececee` | `#2b2b2b` |
| `--color-background-alt` | background 70% 透明混合 | win-alt 60% 混合 |
| `--color-header` / `--color-panel` | `#ffffff` | `#202020` |
| `--color-sidebar` | `#f0f0f0` | `#161616` |
| `--color-surface` | rgba(13,13,13,0.03) | rgba(255,255,255,0.05) |
| `--color-surface-hover` | rgba(13,13,13,0.05) | rgba(255,255,255,0.1) |
| `--color-user-message-bubble` | rgba(13,13,13,0.05) | rgba(255,255,255,0.08) |
| `--color-card` | `#ffffff` | `#2b2b2b` |
| `--color-card-selected` | =`--color-input` | =`--color-input` |
| `--color-card-border` | =`--color-border` | =`--color-border` |
| `--color-popover` / `--color-popover-header` | `#ffffff` / `#f8f8f8` | `#2b2b2b` / `#202020` |
| `--color-menu` / `--color-menu-hover` | `#ffffff` / `#f0f0f0` | `#2b2b2b` / `#363636` |
| `--color-input` / `--color-input-focused` | `#ffffff` / 同 input | `#2b2b2b` / 同 input |
| `--color-tab` / `--color-tab-active` | `#f0f0f0` / `#ffffff` | `#202020` / `#161616` |
| `--color-tag` | `#e6e6e6` | `#363636` |
| `--color-tooltip` / `--color-toast` | `#f0f0f0` / `#ffffff` | `#2b2b2b` / `#2b2b2b` |

**前景 / 边框**
| Token | Zai Light | Zai Dark |
|---|---|---|
| `--color-foreground` | neutral-900（近黑） | neutral-100（近白） |
| `--color-foreground-subtle` | neutral-900 @70% | neutral-300 @60% |
| `--color-foreground-subtlest` | neutral-900 @40%（Lucide 图标 opacity 0.4） | neutral-300 @30%（opacity 0.3） |
| `--color-foreground-inverse` | `#ffffff` | `#000000` |
| `--color-border` / `--color-border-hover` | rgba(13,13,13,0.10/0.15) | rgba(255,255,255,0.10/0.15) |
| `--color-hover` / `--color-selected` | 0.05 / 0.05 黑 | 0.05 / 0.10 白 |
| `--color-remote-foreground-muted` | `#595959` | `#b3b3b3` |

**品牌与主色**
| Token | Zai Light | Zai Dark |
|---|---|---|
| `--color-brand` | `#000000` | `#ffffff`（品牌即黑白单色，克制使用） |
| `--color-primary` / `--color-primary-foreground` | `#000000` / `#ffffff` | `#ffffff` / `#000000` |
| `--color-secondary` | `#e6e6e6` | `#363636` |
| `--color-accent` | `#ebf4ff` | `#001d3d` |
| `--color-icon-blue` / `--color-icon-purple` | 终端亮蓝 / 亮洋红 | 同左系亮色 |

**状态色**
| Token | Zai Light | Zai Dark |
|---|---|---|
| `--color-success` (+foreground) | `#1e8a3e` / `#ffffff` | `#46bf72` / `#000000` |
| `--color-warning` (+foreground) | `#e07b00` / `#ffffff` | `#ff8a30` / `#000000` |
| `--color-destructive` (+foreground) | `#e03131` / `#ffffff` | `#ff5c5c` / `#ffffff` |
| `--color-success-surface` / fg | `#eaf7ee` / `#166b32` | rgba(70,191,114,0.16) / `#87d9a4` |
| `--color-warning-surface` / fg | warning 12% 混合 / `#914e00` | warning 16% / `#ffa159` |
| `--color-destructive-surface` / fg | destructive 10% / `#b42020` | destructive 16% / `#ff8585` |
| `--color-progress-surface` / fg（远程进行中） | blue-50 / blue-700 | rgba(70,130,240,0.16) / blue-300 |
| `--color-idle-task` / `--color-idle-task-surface`（闲置队列标签） | `#9e77ed` / `#f5f3ff` | `#7b5ce5` / `#160d38` |
| `--color-diff-added` / `--color-diff-removed` | `#1e8a3e` / `#e03131` | `#46bf72` / `#ff5c5c`（各配白/黑 foreground） |

**阻塞交互色（等待徽标统一绿色）**
| Token | Zai Light | Zai Dark |
|---|---|---|
| `--color-interaction-confirmation-surface` / fg | `#eaf7ee` / `#166b32` | rgba(70,191,114,0.16) / `#87d9a4` |
| `--color-interaction-ask-surface` / fg（AskUserQuestion 兼容） | `#ebf4ff` / `#0066dd` | `#001d3d` / `#80beff` |
| `--color-interaction-ask-fill`（倒计时进度） | rgba(70,191,114,0.2) | rgba(70,191,114,0.24) |

**Mention 节点色（@ 提示 chips）**：`--color-file-node*`（蓝系 `#1a70b8`）、`--color-skill-node*`（紫系 `#7453b0`）、`--color-command-node*`（灰系 `#566270`）、`--color-subagent-node*`（橄榄 `#6f7a2f`）、`--color-session-node*`（青 `#14807a`）、`--color-plugin-node*`（橙 `#b87a1a`）——各含 base / hover / foreground 三个值（见 styles.css 主题块尾段）。

**Git 状态色**：`--color-git-modified/added/deleted/renamed/untracked/ignored/descendant`（橙/绿/红/蓝/绿/弱化/橙；两主题有各自实值）。

### 1.6 阴影 / 海拔

- 日常布局不靠阴影，靠背景对比 + 边框 + 圆角分层。
- 菜单/Popover/对话框：`shadow-md`；Toast/重要浮卡：`shadow-lg`。
- Composer 状态浮板：专用 `--shadow-status-panel: 0 4px 20px rgb(0 0 0 / 8%)`（styles.css L91），聚焦期间保留。
- Composer 软阴影：`--shadow-composer-soft: 0 1px 3px rgb(0 0 0 / 4%), 0 6px 18px rgb(0 0 0 / 4%)`（Zai Light）。
- Toast 具体形态：`bg-toast/60` + 背景模糊 + `rounded-2xl` 壳。

### 1.7 图标库

- **lucide-react**（lucide）为全应用图标来源；扩展插件图标限用白名单（`packages/ui/src/extension-slots/components/extensionIcons.ts`：activity, bell, bot, chart-bar, chart-pie, clock, cpu, database, eye, file-text, gauge, git-branch, git-merge, git-pull-request, globe, info, layers, list, log-in, log-out, message-square, puzzle, sparkles, terminal, timer, zap；其余回退 Puzzle 图标）。
- 次级/三级前景的 Lucide 图标用不透明描边整体混合（次级 60%、三级浅色 40% / 深色 30%，由 `--lucide-subtlest-opacity` 控制），避免多路径交点加深。Android 端可用 lucide 官方 compose 移植或自行导入 SVG path。
- 少量自研图标在 `packages/ui/src/components/icons/` 与 `GlmMonochromeIcon.tsx`、`ZCodeAboutLogo.tsx`。

### 1.8 Do / Don't 速查（DESIGN.md 末节）

Do：语义 token 一致使用；区分 page/card/overlay 三层表面；控件紧凑、操作向；用文字层级表达密度；技术内容用 mono；适配所有主题与国际化长文案。
Don't：UI 内写死一次性色值；品牌色铺满大表面；无系统理由的任意圆角/阴影/宽高；菜单对话框做得松散；非语义场景滥用 success/warning/destructive；单主题才正确的组件；工具密集界面牺牲清晰度。
其它硬规则：仅语义色用于真实语义态；`*-surface` 半透明芯片必须配对 `*-surface-foreground` 且 ≥4.5:1 对比；悬停选中用 `bg-hover`/`bg-selected`；菜单默认 2px 垂直间距（`gap-0.5`）、`p-1`、`border border-popover-border`。

---

## 2. 桌面整体布局（App Shell）

### 2.1 窗口层

- 桌面壳入口：`packages/desktop/src/renderer/`（Electron renderer；index.html + src/main.tsx 挂载 `packages/ui/src/Root.tsx` → `App.tsx` → `WorkspaceShellLayout`）。
- `DesktopWindowFrame.tsx`：macOS 用 `bg-background-alt`，Windows/Linux/Web 用 `bg-background-win-alt`；Linux 16px 外壳圆角。
- `DesktopWindowControls.tsx` / `DesktopOverlayWindowControls.tsx` / `WindowsTopLeftLogo.tsx` / `WindowsCaptionMenuButton.tsx`：Windows/Linux 内联窗控（右上最小化/最大化/关闭），macOS 用系统红绿灯；登录、Coding Plan 升级、Rewards 等全页覆盖层必须把窗控保持在右上可达（DESIGN.md「Full-page desktop overlays」）。
- 主题模式用户可选：System / Light（=Zai Light）/ Dark（=Zai Dark）。

### 2.2 工作区 Shell 结构

编排文件：`packages/ui/src/app-shell/WorkspaceShellLayout.tsx`（3218 行，单文件收口布局联动）。
从左到右、从上到下四个框架（frame），框架间是 **4px 可拖拽调整间隙**（resize handle：透明 4px 命中区 + hover/drag 时 2px `foreground-subtlest/50` 指示线，两端按面板圆角内缩、圆头）：

1. **左侧边栏（sidebar frame）**：`data-project-sidebar-panel`，内容即 `WorkspaceSidebar`（=`ProjectSidebar`，见 §3）。
   - 宽度：默认/最小 `264px`（`WORKSPACE_SIDEBAR_DEFAULT_WIDTH_PX`/`MIN_WIDTH_PX`，L145-146），最大 = 容器 50%（`WORKSPACE_SIDEBAR_MAX_WIDTH_RATIO`），持久化在 localStorage `zcode:workspace-shell:sidebar-width-px`；收起时桌面端保留 4-6px 的收起条（`collapsedSidebarWidthPx`）。
   - 可整体隐藏（`toggleSidebar`，快捷键 Cmd/Ctrl+B；侧栏隐藏时内容区左上出现浮层按钮组，`resolveTopOverlayLeadingPaddingClass` 让 WorkspaceHeader 让出 pl-38~pl-66 的空间）。
2. **对话区（conversation frame）**：`data-workspace-conversation-frame="true"`。竖向再分：`WorkspaceHeader`（h-12 顶栏）→ 对话时间线 → 可选**下侧终端面板**（`AnimatedTerminalPanel`，独立 frame，有自己背景与边框；高度可拖拽，可整体关闭）→ 底部 Composer。
3. **右 Side Pane（side frame）**：`AnimatedSidePanePanel` + `SidePaneTabTrigger`/`SidePaneTabOverview` 自己的 tab 栏。
   - 默认展开宽度 = 容器 45%（`sidePaneLayout.ts`：`SIDE_PANE_DEFAULT_EXPANDED_SIZE = "45%"`）；tab 最小宽 60px；支持多 tab、拖拽重排、关闭其它/全部、重开已关闭 tab（`recentClosedSidePaneTabs`）。
   - **完整视图（Full View）**：`side-pane-full-view/` 可把 Side Pane 切成占满对话区、主聊天输入壳浮在独立浮窗（`ConversationHost`/`ConversationTab`/`ToggleButton`）。
   - 打开方式：`WorkspaceSidePaneToggleButton`（顶栏右侧）、任务行/消息内动作、命令面板。
4. **底面板**：只有终端（无全局 status bar；会话状态在对话内浮板呈现，见 §4.6）。

Workspace tab（多工作区）：一个窗口可有多个 workspace tab + 最多一个设置 tab（`store/tabStore.ts`：`WindowTabState = WorkspaceTabState | SettingsTabState`；设置 tab id `__settings__` 窗口内唯一）。tab 切换主要走侧栏项目树/命令中心，header 上的「更多」菜单也带工作区切换列表（`WorkspaceHeaderSections.tsx` L132 起）。

### 2.3 顶栏 WorkspaceHeader（h-12）

文件：`WorkspaceHeader.tsx` + `WorkspaceHeaderSections/`。variant：`task`（有活动任务，下边框 `border-border/50`）| `draft`（无任务，透明边框；支持拖文件进来创建任务，`new-task-draft-drop-mask` 高亮遮罩）。
- 左：`WorkspaceHeaderTitleSection` —— 项目名/路径面包屑（`WorkspaceContextPath`）、任务标题（点击可重命名）、变更摘要、远程目标标识、Git 摘要（脏文件数）、最近活动时间（`WorkspaceLastActivity`）、provider 徽标、session 状态（重载按钮）。
- 右：`WorkspaceHeaderActionSection` —— 反馈、帮助菜单（`WorkspaceHelpMenuButton`）、终端开关（`WorkspaceTerminalToggleButton`）、Side Pane 开关（`WorkspaceSidePaneToggleButton`，带快捷键提示）、更新按钮（`UpdateStatusButton`）、Windows/Linux 下内联窗控。
- 草稿变体由 Shell 决定是否渲染（`shouldRenderWorkspaceHeader = shouldRenderMainViewHeader && (activeTaskId !== null || isDesktop)`）。

---

## 3. 左侧边栏详表

装配：`packages/ui/src/project-sidebar/index.tsx`（`ProjectSidebar`，`aside[data-testid=TID_SIDEBAR]`，flex 纵向：顶部 48px 拖拽区 → 导航 → 任务列表区 → footer；滑入式二级面板用绝对定位覆盖）。

### 3.1 头部导航 `ProjectSidebarNavigation.tsx`（px-2 py-3，纵向 gap-1）

1. `NewTaskButtonGroup`（`NewTaskButtonGroup.tsx`）：**新建任务**分段按钮（主按钮 + 下拉箭头的 segmented shell；下拉可选项由宿主注入，如指定项目/分组新建）。动作 → `props.onCreateTask({projectId, taskGroupId, hostId?})` → Shell `handleCreateTask` → 会话服务创建草稿。
2. **自动化**行：`CalendarClock` 图标 + 文案 `workspace.openScheduledSettings`（「自动化」）；选中态 `bg-selected`；点击 → `onOpenAutomations()`（切到 workspaceMainView = "automations"）。远控手机端隐藏。
3. **插件市场**行：`Blocks` 图标 + `workspace.openPluginsSettings`（「插件市场」）；点击 → `onOpenPluginStore()`。远控手机端隐藏。
4. `nav.primary` 扩展插槽：插件注入的一级导航行（`extension-slots/NavPrimarySlot`，样式同内置行；未读徽标 `bg-tag` 计数或 7px 圆点）。手机远控隐藏。

### 3.2 列表头 `ProjectSidebarListHeader.tsx`（border-t 上方 pt-3 区块首行）

- 左：标题 `taskList.title`（「任务列表」，`text-ui-base font-medium text-foreground-subtle`）。
- 「搜索」按钮：`Search` 图标 → 打开命令中心 `CommandCenterDialog`（`onOpenCommandCenter`，快捷键 ⌘K/ Ctrl+K，tooltip 用 `ControlHintTooltip` + 键帽）。
- 「筛选视图」下拉：`ListFilter` 图标，`DropdownMenuRadioGroup` 四选一（`ProjectSidebarView`）：
  - `projects` = 按项目（Folder 图标）
  - `grouped` = 按分组（Hash）
  - `timeline` = 最近更新（Clock）
  - `unread` = 按未读（Bell）
- grouped 视图时头部另有分组操作容器（`groupedActionsRef`，由 `TaskGroupedView` 注入工具条）。

### 3.3 任务/项目树主体（ScrollFadeViewport 内 flex-col gap-3）

- **置顶任务行** `ProjectTaskRows kind="pinned"`（各视图都先渲染）。
- **projects 视图**：置顶项目区 `SortableProjects`（可拖拽排序，`preferences.reorder`，置顶与未置顶不互拖）→ `ProjectSections`（未置顶项目分组 + 尾部「新建任务/添加项目/全部展开折叠」操作）。
  - 项目节点 `ProjectSidebarNode` → `ProjectNode`/`ProjectNodeContent`：
    - 行内容：项目图标（`ProjectFolderIcon`）、名称、任务计数、未读点（`project.hasUnread` aria）、离线/请选择项目状态标签（`project.offline`/`project.unresolved`）、设备名标签（可隐藏 `hideProjectDeviceNames`）、展开箭头、hover 动作（新建任务 + 更多菜单）。
    - 右键/更多菜单项（`ProjectNodeContent.tsx` L141-196）：远程设备设置（`project.deviceSettings` → `setPendingSettingsSectionIntent("remoteDevices")` + `openSettingsTab()`）、编辑项目（`project.edit` → `ProjectEditor` 对话框）、置顶/取消置顶（`project.pin/unpin` → `service.saveProject({pinned})`）、删除项目（`project.delete`，destructive → `service.deleteProject`）、管理项目…（`projectManagement.manage` → 设置页 projects）、查看文件（`showFiles · root.rootPath` → `openFiles`，即 WorkspaceFileTree 打开）、新建任务（`project.createTask` → `onCreateTask({projectId})`）、additionalActions（远端项目行的 `remoteActions` + Worktrees（`project.worktrees` → `ManagedWorktreesDialog`，仅本机）+ 连接（`project.connect` → `remoteService.connectHost` 或重连意图））、从本机移除（`project.removeEntry` → `remoteService.removeEntry`）。
    - 任务拖到项目上 = 移动任务（`service.moveTask`，根目录缺失时弹 `ProjectFolderTrustDialog` 确认 `project.addFolder`）。
  - 项目下任务行：`TaskListItem.tsx`（标题 + 状态胶囊 + 未读标记 + hover 操作 + 右键菜单）。
- **grouped 视图**：`TaskGroupedView.tsx` 按任务组（task group）分节，支持吸顶组头、组内新建、组菜单（`TaskGroupTaskMenu.tsx`）。
- **timeline / unread 视图**：`ProjectTaskRows` 按 `selectProjectRows` 分桶渲染。
- **任务行右键菜单**（`TaskListItemContextMenu.tsx` + 共享内容 `TaskActionMenuContent.tsx`，逐项 → 服务）：
  1. 置顶任务/取消置顶任务（`taskList.pin/unpin`）
  2. 重命名任务（`taskList.rename` → `TaskRenameDialog`）
  3. 归档任务/取消归档（`taskList.archive`；运行中禁用，理由 archiveDisabledReason）
  4. 标记为未读（`taskList.markAsUnread`）
  5. 重启任务（`taskList.restart` → session runtime restart，pending 时显示「重启中」）
  6. ——分隔—— 在文件管理器中打开（`taskList.openInFileManager`，手机隐藏）
  7. 复制路径（`appHeader.copyPath`）
  8. 复制任务路径（`appHeader.copyTaskPath`）
  9. 复制日志路径（`appHeader.copyLogPath`）
  10. 复制会话 ID（`appHeader.copySessionId`）
  11. 前往配置（`appHeader.goToProviderConfig`）
  12. ——分隔—— 查看调用轨迹（`taskList.viewModelTrajectory` → ModelTrajectoryPane）
  13. ——分隔—— 反馈问题（`taskList.feedback` → FeedbackCenter）
- 底部活动横幅 `SidebarBottomActivity`（`sidebar-activity/`）+ 归档组卡 `ArchiveGroupCard`、归档管理 `ArchiveManagement`（`DeleteAllArchivedTasksButton.tsx`）。
- 加载态文案 `common.loading`、错误态 `role=alert text-destructive`。

### 3.4 底部 `WorkspaceSidebarFooter.tsx`（px-4 pt-2 pb-4）

- 横幅位 `banner`（=SidebarBottomActivity）。
- **账户按钮**（Avatar + 用户名，`TID_LOGIN_TRIGGER`）→ 下拉菜单（顺序固定）：
  1. 头部卡：头像、名字、套餐徽标（`WorkspaceSidebarFooterPlanBadge`）、账户 ID + 复制按钮
  2. 语言（Globe 子菜单：System 默认 + `SUPPORTED_LOCALES` 各语言本名）
  3. 主题模式（Palette 子菜单：System / `zai-dark` / `zai-light`）
  4. 界面模式（PencilRuler：coding / office）
  5. 界面缩放（ZoomIn，仅桌面：放大/缩小/实际大小 → `DesktopCommandIds.ZoomIn/ZoomOut/ResetZoom`）
  6. 用量摘要（`WorkspaceSidebarFooterUsageSummaryContent`：套餐进度 → 点击开设置用量页；升级入口 → `openCodingPlanUpgrade`）
  7. 礼品 Reward 菜单（Gift + 徽标，`rewards.menuTitle`）
  8. 登录（未登录时 `app.login`）/ 退出登录（`app.logout`）
- 右侧两个入口：**手机远控**触发器 `WorkspaceWebRemoteControlTrigger`（compact，桌面且有 workspacePath 时）；**设置**齿轮（`Settings`，`TID_TASK_SETTINGS_BUTTON` → `tabStore.openSettingsTab()`）。

---

## 4. 主对话界面详表

竖切会话组件链：`v4/V4ChatPane.tsx`（workspace 主 pane 入口）→ `V4ConversationProvider`（会话订阅）→ `v4/SessionPane.tsx`（pane 编排：header、时间线、composer、交互弹窗）→ 时间线 `v4/ConversationTimeline.tsx`（2235 行）→ 轮组装 `ConversationTurnRow/ConversationTurnGroup`，行分发 `v4/ConversationRowView.tsx`（2094 行）。渲染单元由 `conversationTurnRenderUnits.ts` 组装为 `ConversationTurnRenderUnit`（含 header / visibleUserInputs / flowItems / workSegments / latestAssistantTextRow / browserTurnEndRows / hookInvocations 等）。

### 4.1 行类型（`ConversationRowView` switch，L2049+）

| row.kind | 组件 | 视觉/行为 |
|---|---|---|
| `userInput` | `ConversationUserInputBubble/Body/Content/Epilogue` | 右对齐用户气泡：`rounded-xl rounded-tr-xs border border-border bg-surface px-4 py-3 text-ui-base`，`@min-[624px]` 限宽 max-w-xl；带附件/引用 chips、状态（队列中/已编辑）、操作栏（复制/编辑/分叉/重试/反馈） |
| `assistantText` | `AssistantTextRowView`（ai-elements/message.tsx Markdown） | Markdown 层级：h1=`text-ui-xl` h2=`text-ui-lg` h3-h6=`text-ui-base` 加权区分；行内代码 `font-mono text-ui-sm bg-markdown-inline-code`；代码块带 header（语言 + 复制）；表格/引用/图片（`markdown-table.tsx` 等）；链接 `--color-icon-blue`；下方操作栏（复制、重试、分叉 `chat.message.fork.here/toWorktree…`、预览卡 `AssistantPreviewCards`、代码评论卡 `AssistantCodeCommentCards`） |
| `reasoning` | `ReasoningRowView`（ai-elements/reasoning.tsx + chain-of-thought） | 可折叠「思考」块；标题 `chat.reasoning.thinking`（正在思考，流式时） / `chat.reasoning.thought`（思考）；设置关闭时仅保留每轮首条 |
| `turnHeader` | `TurnHeaderRowView` | 轮头（时间/轮次元数据） |
| `timelineMarker` | `TimelineMarkerRowView` | 轻边界（如 modelChange 分隔） |
| `toolCall` | `ToolCallRowView` → `ToolCallBlocks.tsx` | 见 4.2 |
| `subagent` | `SubagentRowView`（L1996） | 子代理行（`--color-subagent-node*` 色 chips；`chat.toolCall.agent.openInSidePane`「在右侧打开」→ SubagentSessionSidePane；钻取 `SubagentDrilldown.tsx`） |
| `artifact` | `ArtifactRowView`（L161） | 产物卡片（ai-elements/artifact.tsx），可打开 Side Pane 查看 |
| `unreadable` | `UnreadableRowView` | 无法解析的历史行占位 |

- **Todo/计划**：todo 工具族（`resolveToolCallIdentity().family === "todo"`）由 `messageStreamShowTodos` 设置决定显隐；独立面板 `TodoPanel.tsx`（折叠显示 `完成数/总数`，展开隐藏已完成项，状态色 pending=subtle / completed=`text-success`）。
- **文件变更摘要**：`ConversationFileSummaryPanel.tsx` + `MessageChangeSummaryPanel.tsx`（`chat.changeSummary.filesChanged`「{count} 个文件已更改」，可展开文件列表 + diff，动作：审查 `chat.changeSummary.review` → GitPane、在编辑器中打开、撤销 `chat.changeSummary.rewind` → `ConversationFileRewindDialog`（安全/不安全/已忽略三组预检）、重新应用）。
- **目标（goal）**：`ConversationGoalBanner.tsx`（标签 `chat.goalBanner.label`「目标」；状态 `chat.capsule.goal.*`：验证中/已完成/已暂停/未达成/失败；`/goal` 斜杠命令设置，移除标记 `chat.plan.removeMarker`）。
- **队列**：`ConversationQueuePanel.tsx`（标题 `chat.queue.title`「待发送消息（{count}）」；条目可拖拽排序、立即发送 `chat.queue.runNow`、编辑 `chat.queue.edit`、移除；暂停态文案 `chat.queue.paused.*` + 继续按钮 `chat.queue.resume`；发消息时若队列非空弹确认 `chat.queue.sendConfirm.*`：清空队列/发送消息）。
- **错误**：`ChatErrorBanner.tsx`、`SessionSubscriptionErrorPanel.tsx`、`AgentRuntimeExitBanner.tsx`（`chat.runtimeExit.*`）、配额横幅 `ConversationQuotaBanner.tsx`。
- **轮导航**：`ConversationTurnNavigator.tsx`（`chat.turnNavigator.label`「对话问题导航」，按问题跳转）。
- **状态浮板**：`ConversationStatusPanel.tsx`（1672 行，`rounded-2xl` 白名单壳 + `--shadow-status-panel`）：折叠/展开的运行状态胶囊 `StatusCapsule`（活跃、todo 处理中、文件变更 N、子代理、后台 bash 等 `chat.capsule.*` 文案），运行中子代理可点入 Side Pane。
- **工作流轮**：`workflowLaunch` 轮由 run 卡呈现（无用户气泡），`WorkflowToolSummary/WorkflowNotificationArtifactChips` 等渲染；时间线 token 见 DESIGN.md「Workflow timeline colors」。

### 4.2 工具调用行 `ToolCallBlocks.tsx` + `ToolCallBlocks/`

- 结构：`ToolLayout`（图标 + 标题行 `ToolSummaryRow` + 可展开 body `ToolCallBody`）；状态映射 `mapToolStatus`（运行中转圈 `ToolCallProgressIndicator`、完成、错误 `getToolCallErrorText`）；嵌套子调用 `ml-2 border-l pl-3.5`；数据行 mono。
- 每 renderer 一文件的目录：`ToolCallBlocks/renderers/`（execute、read、edit（内联 diff `EditInlineDiffContent`）、agent、explore、mcp、cua（截图/点击详情）、goal、plan-guidance、ask-question、cron-create、offpeak-create、create-workflow、resume-workflow-run、node-repl、list-models、escalate、fallback 等）。文件摘要 `fileSummaries.ts`。
- 按设置可隐藏 todo 工具卡；summary-only 模式由 `SummaryIconOnlyContext` 控制。

### 4.3 流式与停止

- 流式经 v4 transport（`replaceableConversationTransport.ts`/`agentConversationTransport.ts`），token 批次高频重渲，composer 控制簇 useMemo 隔离。
- 运行中且草稿为空 → 发送钮变 **停止钮**：圆形 `variant="secondary" size="icon-md"`，`SquareIcon` 实心，tooltip `chat.stop`「停止生成」+ Esc；点击 → `onStop()`（v4 stop 命令）。停止后队列进入 paused 态（见 4.1）。
- 有草稿时发送 → 入队 `chat.queue.enqueue`「加入队列」（modified Enter 可反转投递方向，`followupModeSettings.ts` 的 follow-up 机制）。

### 4.4 阻塞交互卡（pending interactions）`v4/V4InteractionDialogs.tsx`

接线 projection.pendingInteractions → 三类 UI：
1. **权限请求** `PermissionDialog.tsx`（1291 行）：标题 `chat.permission.title`「需要权限」；等待徽标用 `--color-interaction-confirmation-*`（`chat.permission.awaitingApproval`「等待确认」）。选项按 `ZCodePermissionOption` 渲染，wire kind → 文案：allowOnce=`chat.permission.approve`「允许」、allowAlways=`chat.permission.approveAlways`「始终允许」/ fullAccess「完全访问」/ allowForProject「项目内始终允许」等；deny=`chat.permission.deny`、denyAlways；工作流会话有「允许本会话」（`chat.permission.allowForSession`）和「允许，并切换为{mode}」（`chat.permission.allowAndSwitch`）；拒绝时可填可选反馈（placeholder「告诉模型接下来应该怎么做...」）。应答走 v4 命令（pendingCommandRegistry 记录、支持自动应答倒计时 snooze `interactionAutoResolutionCommand`）。
2. **AskUserQuestion / 表单** `V4UserInputDialog.tsx` + `ElicitationDialog.tsx`：选项按钮列表 + 自由文本提交；Bot 代答进度覆盖同一 request 投影。
3. **插件安装卡** `PluginInstallCard.tsx`；**工作区 Hook/MCP 待审横幅** `WorkspaceHookPendingBanner.tsx`（`chat.workspaceHookPending.*`「待审核的工作区 Hook… 去审核/忽略」、`chat.workspaceMcpPending.*`）。
- 计划模式确认（ExitPlanMode）同样走确认交互；计划详情在 Side Pane `PlanDetailSidePane.tsx`。

### 4.5 Composer（消息输入区）`v4/ConversationComposer.tsx`（3204 行）

壳：`prompt-editor/ChatPromptEditor.tsx`（Lexical 编辑器 + 动作菜单 + 拖拽反馈 + sticky 底座；主输入壳允许 `rounded-2xl`）。
- **顶部内容**（进入编辑/带附件时）：编辑条（退出编辑）、附件行 `components/ai-elements/attachments.tsx`（图片/PDF/媒体/文本预览 chips，可删；媒体点开 `ChatMediaAttachmentPreviewDialog`）、代码评论/网页元素/PPT 元素引用 chips（`v4/composer/*Chip.tsx`）。
- **`@` / `/` / `$` / `#` 面板**：`mentions/components/MentionPanel.tsx`；分组标题：文件 `chat.mention.files.title`「文件」、会话「会话」、插件「插件」、技能「技能」（+扩展组）；`mentions/providers/*Provider.ts` 提供候选。行密度：`size-3.5` 图标 + `text-ui-base font-medium` 标签 + `text-ui-xs text-foreground-subtlest` 描述；选中 chip 用对应 mention 节点色。`/` 面板分节见 `slashCommandPanelSections.tsx`；命令数据 `hooks/useSlashCommands.ts` + `slashCommandHelpers.ts`。
- **左下「+」动作菜单** `prompt-editor/ChatPromptActionMenu.tsx`：Plus 图标按钮 → Popover 面板，分区「添加」（`chat.composer.addSection`）：附件（Paperclip，`chat.composer.attachment`）、目标（Goal，仅空草稿新会话）、工作流（Workflow）；后接插件/文件/会话组；页脚提示 `@ 添加上下文 · / 选择能力 · $ 选择技能` + 搜索提示 `chat.composer.contextSearchHint`。
- **工具条**（左簇 + 右簇）：
  - 左簇 `V4ComposerModelControls`（在 `v4/composer/V4ComposerToolbar.tsx`）：
    - **模型选择** `ModelConfigSelect`/`ComposerModelMenu`：触发器显示当前模型（ZAI/BigModel - 名称），tooltip `chat.toolbar.model.label`「选择模型」，快捷键 Ctrl+M；面板含分组（`buildRegistryModelSelectGroups`）、管理模型入口（→ 设置 modelProvider）、「模型加载失败，重试」等态（`chat.toolbar.model.*`）。
    - **推理强度** `ThoughtLevelCycleControl`：循环切换档位（tooltip `chat.toolbar.thoughtLevel.label`「推理强度」，Ctrl+T）；档位词表 `thoughtLevelLabels.ts` → zh：关闭/开启/极低/低/中/高/极高/最高/超。
    - **模式切换** `ChatModeSwitchControl`（SlidersHorizontal 图标，Ctrl+Shift+M，tooltip `chat.toolbar.mode.label`「切换模式」）：选项来自 provider configOptions（plan/acceptEdits/fullAccess 等，`getModeOptionLabelMessageId`）。
    - **上下文用量环** `ChatContextUsage`（`chat-input-toolbar/contextUsage.tsx` L261）：HoverCard 浮板 `!w-80`，含用量环 + 上下文构成 breakdown（`--color-context-breakdown-1..7`）、Coding Plan 余量（`CodingPlanContextUsage`）或 Start Plan 余额（`StartPlanContextBalance`）、配额重置提醒与弹窗、压缩命令入口（`/compact`）。
    - 扩展插槽 `composer.status`：紧邻用量环左侧的 ghost 小按钮（DESIGN.md §Extension slots）。
    - Highspeed 激活态：`HighspeedModelIndicator` + 专用发光 token（`--color-highspeed-composer-border-idle`、`--color-highspeed-glow-*`）。
  - 右簇：语音输入按钮 `VoiceInputButton`（`voice-input/`，录音胶囊色 `--color-voice-input-surface/-wave`，快捷键 Cmd+Shift+D）→ **停止/发送圆钮**（见 4.3；发送 `chat.send`「发送」，ArrowUp 图标，`bg-brand text-foreground-inverse rounded-full`，pending 时 Spinner）。
- 草稿持久化 `composerDraftStore.ts`（多草稿 scope、跨工作区迁移）；发送链路 `composerSubmissionConfig/Settlement.ts`；附件上传 `useComposerAttachments` + `attachmentUpload.ts`。
- **空会话态**：`ConversationDraftEmptyState.tsx` + 建议提示 `ConversationDraftSuggestedPrompts(.Container).tsx`、办公模式主动推荐（`chat.officeSuggestions.*`）、品牌艺术字（`openWorkspacePageThemeHero.tsx`）。
- **会话头部动作**（`ConversationHeader.tsx` + Header 更多菜单）：重命名（TaskRenameDialog）、置顶、归档、重启会话（reload session）、分叉（fork：当前目录 / 新 worktree，`chat.message.fork.*`）、分享（`ConversationShareMenu/ConversationShareLinkRow` + 权限选择 `ConversationSharePermissionPicker`）、历史（session log/native log 路径入口）、复制路径/会话 ID、查看调用轨迹、反馈。

---

## 5. 右侧 / 次级面板与对话框

Side Pane tab 类型全集（`lib/workspaceSidePane.ts` L17-577）与对应内容组件：

| tab.type | 内容组件 / 说明 |
|---|---|
| `browser` | 内嵌浏览器（非 agent 接管）：`EmbeddedBrowserPaneParts.tsx`（工具条：后退/前进/刷新 + 圆角地址栏 `browser.addressPlaceholder`「输入网址后回车」+ 站点设置 + 更多菜单）+ `PreviewPane.tsx` 复用 |
| `browser-permissions` | 浏览器站点权限页 `browser-use/BrowserSitePermissionsPage.tsx` |
| `browser-use` | Agent 接管浏览器视图：`browser-use/UnifiedBrowserView.tsx`（人类视角 `HumanBrowserView` + 视口工具条 `BrowserViewportToolbar`：设备预设 phone 390×844 / tablet 834×1112 / desktop 1440×900 / slide 1920×1080（`packages/shared/src/browser-use/command-metadata.ts` `BROWSER_VIEWPORT_PRESETS`）+ 自定义宽高 + 缩放；`BrowserDesignToolbar/Inspector` 设计模式；agent 操作中指示 `BrowserUseTabIcon`） |
| `git` | `GitPane.tsx`：staged/unstaged 数据集切换（`gitState.datasets`）、变更分区列表（`GitPaneChangeCard`）、分支切换器 `GitBranchSwitcher.tsx`、右键 `GitActionMenu.tsx`；行色用 `text-git-*`/`bg-git-*` |
| `file-manager` | 文件树 `WorkspaceFileTree.tsx` + `workspace-file-tree/`、目录浏览 `DirectoryBrowser.tsx`、文件搜索 `workspace-file-search/` |
| `code-viewer` | 代码/补丁查看（`lib/codeViewer.ts` 的 CodeViewerSource：patch/text/image/media/pdf/file/pptx/multi-file-diff/code-review） |
| `treemapping` | `TreemappingPane.tsx` 可视化 |
| `whiteboard` | `WhiteboardPane.tsx` 白板 |
| `model-trajectory` | 调用轨迹 `ModelTrajectoryPane.tsx`（时间线/搜索/角色配色 `--color-trajectory-*`） |
| `plugin-market` | 插件市场页（见 settings/plugin） |
| `developer-tools` | `DeveloperToolsPane.tsx` |
| `terminal` | 终端 `Terminal.tsx` + `terminal/TerminalSession.tsx`（xterm；主题 `terminalTheme.ts` 用 `--color-terminal-*` 全套 16 色；底栏 tab 由 `TerminalTabTrigger` 渲染；Side Pane 终端 PTY 由 `sidePaneTerminalSessionRegistry` 常驻回收） |
| `bash-output` | 后台 bash 输出 `BackgroundBashOutputSidePane.tsx` |
| `subagent-session` | 子代理会话 `SubagentSessionSidePane.tsx` |
| `subagent-directory` | 子代理目录 `SubagentDirectorySidePane.tsx` |
| `selection-side-chat` | 选中内容辅助对话 `SelectionSideChatPane.tsx`（`chat.selections.*`：添加到当前任务/在辅助对话中提问/注释） |
| `plan-detail` | 计划详情 `PlanDetailSidePane.tsx` |
| `workflow-run` / `workflow-directory` / `workflow-actor-session` / `workflow-workspace` / `workflow-artifact` | 动态工作流运行面板族（`WorkflowRunSidePane.tsx`、时间线 spine、阶段 pills、留白 fill-frames、问答行等，token 见 DESIGN.md「Workflow timeline colors」） |
| `plugin-ui` / `extension-view` | 插件 MCP App 页（共享沙箱 iframe，`plugin-ui/`、desktop renderer plugin-sandbox.html） |
| `new-tab` | 新标签页启动器：内置应用 + UI 插件 + Extensions 分区（`SidePaneLauncherRow` 行） |

其它对话框 / 全屏页：
- **设置窗口**：`SettingsPage.tsx`（工作区内设置 tab；窗口化桌面由 `WorkspaceSettingsLayer.tsx`/desktop 打开独立窗口）。左侧二级导航（分组 + 分区，`settings/settingsPageConfig.ts` L52-224），顶部搜索框（`SettingsSearchInput.tsx`，`settings-search/` 全文检索分区）、面包屑 + 返回钮。分区清单（词条 id → zh-CN 标题，逐区控件）：
  - 分组 `basics`「基础设置」：
    - `general`（`settings.systemTitle`「常规」）：界面语言 Select（`settings.locale`）、界面主题 Select（`settings.themeMode`：System/Zai Dark/Zai Light）、界面模式 Select（`settings.interfaceMode`：coding/office）、数据目录位置（`DataBaseDirControl.tsx`）等本机偏好。
    - `appearance`（`settings.appearanceTitle`「外观」）：分「界面设置」（`settings.appearance.interfaceTitle`：主题 + 界面文字大小滑杆/档位，只写 `--ui-font-size`）与「代码设置」（`settings.appearance.codeTitle`：代码主题、`settings.fontSize` 代码字号、显示方式——不受界面字号影响；`settingsCodePreview.tsx` 实时预览）。
    - `modelProvider`（`settings.modelProviderTitle`）：`model-provider-section/`——provider 连接卡（OAuth 登录/断开 `oauthActions.ts`、ApiKey 表单）、Coding Plan 状态卡（`StatusCards.tsx`：套餐、用量、重置时间）、产品购买入口（`codingPlanPricingCards.ts` + 内嵌购买 webview）、团队/个人 access 切换、自定义模型管理。
    - `browser`（`settings.browser.title`「浏览器控制」：`BrowserSettingsSection.tsx`，含 `FileTreeHtmlOpenSetting`、插件自动推荐开关 `PluginAutoRecommendationSetting` 等）。
    - `computerUse`（`settings.computerUse.title`「电脑控制」，仅桌面；可用性探测 `computerUseAvailability.ts`、CUA 权限准备 `cuaPermissionPreparation.ts`）。
    - `remoteDevices`（`settings.remoteDevicesTitle`「远程设备」：`SourceServerManagementPanel.tsx` 设备行 `SourceServerDeviceRow`、迁移卡 `MigrationCandidatesCard`、更新活动 `SourceServerUpdateActivity`）。
    - `shortcuts`（`settings.shortcuts.title`「键盘快捷键」：`ShortcutSettingsSection.tsx`——按命令列表 + `ShortcutBindingRow`（录制 `useShortcutRecording.ts`）、搜索 `ShortcutSearchBar.tsx`、冲突提示 `shortcuts/conflicts.ts`）。
    - `workspaceFileSearch`（`settings.workspaceFileSearch.title`「工作区搜索范围」：.zcodeignore 编辑）。
  - 分组 `agentCapabilities`「Agent 能力」：
    - `personalization`（`settings.personalization.title`）：编辑 `~/.zcode/AGENTS.md` 的大文本编辑器（placeholder `settings.personalization.placeholder`、保存/失败 toast、字数超限提示 `sizeOverLimit`、`localOnly` 标注）。
    - `agentBehavior`（`settings.agentBehavior.title`「行为与工具」：行为开关组 Switch/Select）。
    - `memory`（`settings.memory`「记忆」：`MemorySettingsSection.tsx` 工作区记忆开关 `settings.memory.workspaceMemory` + `MemorySettingsViewer.tsx` 记忆查看器（工作区选择、文件列表、搜索 `settings.memory.viewer.searchPlaceholder`））。
    - `subagents`（`settings.subagents.title`「子智能体」：管理用户级子智能体 Markdown；模型选择（模型加载失败提示 `settings.subagents.modelLoadFailed`）、`SubagentReasoningField.tsx` 推理配置；`settings.subagents.workspaceScopeUnsupported` 工作区级限制）。
    - `plugin`（`settings.plugins.title`「插件」：已安装管理 `InstalledPluginManagement`（启用开关、作用域菜单 `PluginScopeMenu`、配置 `PluginConfigControls`、卸载确认 `PluginUninstallConfirmDialog`）+ 插件市场 `PluginStorePage/ListView/Card/DetailView`（推荐列表 `recommendedPlugins.json`、来源管理 `AddMarketplaceSourceDialog`/`PluginStoreSourcesDialog`、付费徽标 `--color-plugin-paid-plan-badge*`、权限授予/撤销）、`pluginCreatorPrefill.ts` 一键创建插件）。
    - `mcp`（`settings.mcpTitle`「MCP 服务器」：`McpServerList`/`McpServerForm`（服务器增删改、启用）、失败状态呈现 `McpFailurePresentation`）。
    - `skill`（`settings.skills.title`「技能」：技能资源组列表与启用）。
    - `commands`（`settings.commands.title`「命令」：斜杠命令资源组 `CommandCard`/`CommandForm`）。
    - `automations`（`settings.automations.title`「自动化」+ Beta 徽标：定时任务卡片列表（状态过滤 `EnabledStatusFilterSelect`、模板目录 `automationTemplateCatalog.ts`、`AutomationEditView` 编辑、`AutomationSwitchToggle` 启停）+ 闲时任务 `OffPeakEditView`/`OffPeakHistoryTab`/`OffPeakTaskList`/`OffPeakEditActionsMenu`）。
    - `hooks`（`settings.hooks.title`「钩子」：`HooksList`/`HookForm` + 工作区 Hook 信任通知 `WorkspaceHookTrustNotice`/`useWorkspaceHookInlineTrust`）。
  - 分组 `dataAndStats`「数据与统计」：
    - `dataSync`（`remoteSync.title`，仅桌面：`data-sync/` 远程同步状态与操作）。
    - `usage`（`settings.usageTitle`「使用统计」：`usage-stats/`——App 用量（范围 tabs、`AppUsageDailyModelTrendChart` 日模型趋势、`AppUsageModelUsagePieChart` 模型占比、`UsageHeatmap` 热力图 `--color-usage-heatmap-0..4`）+ Coding Plan 面板（`CodingPlanUsageBarChart/LineChart`，范围/指标/主体三重选择，图表色 `--color-usage-chart-1..6`））。
    - `projects`（`projectManagement.nav`「项目管理」：项目列表编辑/删除/排序）。
    - `archives`（`archives.nav`「归档管理」：归档任务列表 + `DeleteAllArchivedTasksButton`）。
    - `shares`（`conversationShare.manage.nav`「分享管理」，仅桌面：分享链接列表与撤销）。
  - 设置页骨架：`SettingsPageParts.tsx`、`SettingsHeaderBreadcrumb.tsx`、`SettingsBackButton.tsx`、`SettingsScopeBadge.tsx`（用户/工作区作用域徽标）、`SettingsSegmentedTabs.tsx`、`SettingsResourceGroup*.tsx`（资源组行交互 `settingsResourceRowInteraction.ts`）、`SettingsFormActions/Textarea.tsx`。
- **登录/首次启动**：`WelcomeScreen.tsx`（730 行）：全页覆盖层（保留窗控），`LoginPanel`：OAuth provider 网格（`resolveVisibleLoginProviders`，单 provider 时直出区域选择：国内/国际 `SingleLoginRegion`）、API Key 表单（`login/LoginApiKeyForm.tsx`）、错误/等待态；职业引导 Onboarding `onboarding/OnboardingDialog.tsx`（模式选择 `OnboardingModeSelector`、职业网格、AGENTS.md 迁移步骤）。
- **Coding Plan 订阅/升级**：`settings/CodingPlanUpgradeDialog.tsx` + `CodingPlanEmbeddedWebviewDialog.tsx`（内嵌购买 webview）、定价卡 `codingPlanPricingCards.ts`、额度重置 `components/coding-plan-quota-reset/`；侧栏用量剩余面板 `CodingPlanUsageRemainingPanel.tsx`。
- **反馈中心**：`feedback/FeedbackCenter.tsx`（提交表单 + 截图挑选 `FeedbackScreenshotPicker`（隐私提醒 `--color-feedback-privacy-hint`）+ 工单列表 `TicketsView`/详情 `TicketDetail` + 功能建议 `FeatureRequestDialog`）。
- **关于/更新**：`UpdateStatusDialog.tsx` + `UpdateReleaseNotesTooltip.tsx`（Release Notes 富文本）；关于见 `components/ui/ZCodeAboutLogo.tsx`。
- **远程连接**：`RemoteConnectionDialogContent.tsx`/`SSHDialog.tsx`/`RemoteConnectionWizardChrome.tsx`、进度色 `--color-progress-surface`、类型标签 `--color-remote-ssh/wsl/docker-*`；managed worktrees 对话框 `project-sidebar/ManagedWorktreesDialog.tsx`。
- **确认/警示**：`ConfirmDialog.tsx`、`AlertDialogHost.tsx`、`BotsDialog.tsx`（Bot 群发）、`ElicitationDialog.tsx`。
- **命令中心（QuickPick）**：`command-center/CommandCenterDialog.tsx`（⌘K：任务搜索、文件搜索、命令、工作区 tab 切换；搜索历史 `commandCenterSearchHistory.ts`；另有任务内查找 `TaskSearchDialog.tsx`、对话内查找 `chatFind` 高亮 `--color-find-highlight(-active)`）。
- **手机远控对话框（桌面端入口）**：`web-remote-control/WebRemoteControlDialog.tsx` + `WebRemoteControlDeviceHeader.tsx`。
- **CUA 权限面板**：`cua-permission/` + desktop `cuaPermissionPanel.html`（独立小窗）。
- **资源管理器**：`resource-manager/`（desktop `resource-manager.html` 独立窗口）。

---

## 6. 导航模型

- **Tab/路由**：窗口内 tab（workspace/settings，`store/tabStore.ts`）+ workspace 主视图切换（chat / automations / plugin-store，`workspaceMainView` state）+ Side Pane 多 tab + Side Pane Full View。无 URL 路由；一切经 store action（`openSettingsTab`、`addTab`、`activateTab`、`setWorkspaceMainView`）。
- **覆盖层**：模态对话框（权限/AskUser/确认/分享/远控等）、全页覆盖（登录/升级/Rewards/Onboarding）、Popover 菜单与面板、Toast 栈（共享组件管理位置）。
- **命令面板** ⌘K `CommandCenterDialog` 是全局搜索/跳转入口。
- **前进/后退**：任务导航历史（`useTaskSidePaneMemoryBridge`/`handleTaskNavBack/Forward`，快捷键 ⌘[ / ⌘]；侧栏底部也有返回/前进钮）。
- **键盘快捷键**（`packages/shared/src/shortcutCommands.ts` `SHORTCUT_COMMANDS`，Android 不实现、仅对齐功能语义）：
  - ⌘K openCommandCenter；⌘, openSettings；⌘F findInTask；⌘B toggleSidebar；⌘Shift+L switchTheme；⌘J toggleTerminal；⌘Alt+B toggleSidePane；⌘Shift+F toggleSidePaneFullView；⌘Shift+[ / ] previous/nextConversation；⌘[ / ] navigateBack/Forward；Ctrl+M openModelMenu；Ctrl+Shift+M cycleSessionMode；Ctrl+T cycleThoughtLevel；⌘N newTask；⌘O openWorkspace；⌘W closeActiveContext；⌘=/-/0 zoom；Enter composerSend；⌘Shift+U toggleInterfaceMode；⌘Shift+O openOnboarding；⌘Shift+D toggleVoiceInput；Esc 停止生成（composer 作用域）。可在设置 shortcuts 页改绑。
- **移动 Web 适配（可借鉴的手机布局）**：
  - 断点：`compact-web:`（<40rem 窄 Web）、`max-md:`；DESIGN.md「Responsive Behavior」+「Breakpoint roles」。
  - `WebRemoteControlMobileShell.tsx`：手机远控双页模型 **Home（任务列表）⇄ Chat（会话）**，`renderTaskHome`（复用整个侧栏）与 `renderChatHeader`（WorkspaceHeader 的 `simplifyForNarrowRemote` 精简版 + 返回 Home 按钮 `webRemoteControl.mobileShell.backHome`）；Side Pane 打开时 chat surface 置 inert；`webRemoteNavigationLayout.ts` 处理拖拽状态；composer 在窄屏收敛（`isMobileTextInputViewport`、`text-mobile-input-safe`）。
  - 手机上隐藏：自动化入口、插件市场入口、nav.primary 扩展行、桌面专用任务菜单项（`hideMobileUnsupportedActions`）。
  - `components/mobile-ui/bottom-sheet.tsx`：底部弹层原语。

---

## 7. Android 移植优先级清单

> 顺序 = 建议实现顺序。P0 是可用客户端的最小闭环；P1 覆盖日常强度；P2 补齐桌面全量体验。fidelity 注意为视觉/行为还原关键点。

| # | 优先级 | 屏幕/组件 | 用途 | 关键子组件 | 需要的数据（服务/命令） | 还原要点 | 上游源文件 |
|---|---|---|---|---|---|---|---|
| 1 | P0 | 设计系统基座 | 主题/排版/组件原语 | Color/Type/Shape token 映射 Compose Material3 自定义；Button/Dialog/DropdownMenu/Tooltip/Toast/TextField | — | `text-ui-*` 全刻度随单一字号设置缩放；Zai Light/Dark 全 token 实值；圆角层级规则；菜单 2px 行距 | `DESIGN.md`、`packages/ui/src/styles.css`、`packages/ui/src/components/ui/*` |
| 2 | P0 | 侧栏 Home（项目/任务树） | 任务入口与组织 | ProjectSidebarNavigation、ListHeader（搜索+视图切换）、ProjectSections、TaskListItem、右键/长按菜单、Footer（账户/设置） | project/task 列表服务（IProjectService.listTasks、saveProject、moveTask、pin/archive/unread/restart 命令）、tabStore.openSettingsTab | 264px 逻辑宽；置顶分区；未读点；四种视图；任务菜单 13 项全量；footer 菜单顺序固定 | `project-sidebar/index.tsx`、`ProjectSidebarNavigation/ListHeader/Node*.tsx`、`TaskActionMenuContent.tsx`、`WorkspaceSidebarFooter.tsx`、`i18n/locales/zh-CN.ts` |
| 3 | P0 | 对话时间线（只读渲染） | 核心内容消费 | ConversationTimeline、ConversationRowView（userInput/assistantText/reasoning/toolCall/subagent/artifact/unreadable）、Markdown 渲染、TodoPanel、ChangeSummary | v4 会话快照/行流（ConversationSnapshot、ConversationRow） | 气泡规格 `rounded-xl rounded-tr-xs bg-surface`；Markdown 字号角色映射；reasoning 折叠与「正在思考」；toolCall 折叠/状态色；流式增量渲染 | `v4/ConversationTimeline.tsx`、`v4/ConversationRowView.tsx`、`v4/conversationTurnRenderUnits.ts`、`components/ai-elements/message.tsx`、`TodoPanel.tsx`、`MessageChangeSummaryPanel.tsx` |
| 4 | P0 | Composer | 发消息 | ChatPromptEditor、附件 chips、`@`// 面板、V4ComposerToolbar（模型/强度/模式/用量环）、发送/停止圆钮、队列面板 | sendText/createSession v4 命令、模型目录（ModelSelectionView）、usage.contextWindow、slashCommands、mention providers | 圆形发送钮（ArrowUp，bg-brand）；运行中空草稿→停止（Esc 语义）；队列确认弹窗（清空/保留）；thinking 档位词表；`+` 菜单页脚快捷键提示 | `v4/ConversationComposer.tsx`、`prompt-editor/ChatPromptEditor.tsx`、`prompt-editor/ChatPromptActionMenu.tsx`、`v4/composer/V4ComposerToolbar.tsx`、`chat-input-toolbar/contextUsage.tsx`、`v4/ConversationQueuePanel.tsx` |
| 5 | P0 | 会话头部（精简版） | 任务标题/动作 | WorkspaceHeader simplifyForNarrowRemote、任务菜单（重命名/置顶/归档/重启/分享/轨迹） | task meta、rename/restart/share 命令 | h-12 顶栏内容在窄屏只留标题+溢出菜单 | `WorkspaceHeader.tsx`、`WorkspaceHeaderSections*.tsx` |
| 6 | P0 | 阻塞交互卡 | 会话可继续 | PermissionDialog（选项+倒计时+拒绝反馈）、V4UserInputDialog、ConfirmDialog | v4 交互应答命令（permission option optionId / freeText） | 等待徽标统一 `--color-interaction-confirmation-*` 绿；允许/始终允许/拒绝文案与排序 | `v4/V4InteractionDialogs.tsx`、`PermissionDialog.tsx`、`v4/V4UserInputDialog.tsx`、`ElicitationDialog.tsx` |
| 7 | P1 | 登录/Onboarding | 账号接入 | LoginPanel（OAuth 网格/区域选择/API Key）、OnboardingDialog | OAuth startLogin/refreshProviders、apiKey 提交 | 全页覆盖层；provider 等待/取消/错误态 | `WelcomeScreen.tsx`、`onboarding/OnboardingDialog.tsx`、`login/LoginApiKeyForm.tsx` |
| 8 | P1 | 设置页（首版分区） | 基础配置 | 分组导航 + general/appearance/modelProvider/shortcuts/usage | settings 服务（locale/theme/ui font/model provider OAuth/shortcut bindings/usage stats） | 22 分区清单见 §5；分组顺序 basics→agentCapabilities→dataAndStats；设置页大标题 `text-ui-settings-title` | `SettingsPage.tsx`、`settings/settingsPageConfig.ts`、`settings/model-provider-section/`、`settings/usage-stats/` |
| 9 | P1 | 命令中心 | 全局搜索/跳转 | CommandCenterDialog（任务/文件/命令/工作区分组） | quickpick 数据源 | ⌘K 等价物=顶栏常驻搜索入口；最近搜索历史 | `command-center/CommandCenterDialog.tsx` |
| 10 | P1 | 会话高级交互 | 完整对话体验 | 分叉/重试/编辑用户消息/反馈/reasoning 显隐设置/turn 导航 | fork/retry/edit v4 命令 | `chat.message.fork.*` 三种分叉目标；消息操作栏 defer 到轮尾 | `ConversationUserInputEpilogue.tsx`、assistant 操作栏（`ConversationRowView.tsx`） |
| 11 | P1 | 目标/工作流入口 | 高级自动化 | ConversationGoalBanner、`/goal` `/workflow` 命令、WorkflowRun 卡（只读） | workflow run 状态流 | goal 状态胶囊五种；run 卡不画用户气泡 | `v4/ConversationGoalBanner.tsx`、`ToolCallBlocks/renderers/goal.tsx`、`create-workflow.tsx` |
| 12 | P2 | 文件/Diff 查看器 | 代码审阅 | code-viewer tab、diff-viewer、FileTree、GitPane（只读列表） | codeViewer source、git status/diff 服务 | diff 色必须用 `--color-diff-*`；git 行色 `text-git-*` | `PreviewPane.tsx`、`components/ui/diff-viewer.tsx`、`GitPane.tsx`、`WorkspaceFileTree.tsx` |
| 13 | P2 | 内嵌浏览器 | Web 预览/agent 浏览 | EmbeddedBrowserPaneParts、UnifiedBrowserView、设备预设 | browser-use 服务、viewport presets | 预设 phone/tablet/desktop/slide；agent 操作中指示 | `EmbeddedBrowserPaneParts.tsx`、`browser-use/UnifiedBrowserView.tsx`、`BrowserViewportToolbar.tsx`、`packages/shared/src/browser-use/command-metadata.ts` |
| 14 | P2 | 终端 | 本地/远端 shell | TerminalSession、终端 tab 栏、主题 | PTY 数据流 | xterm 16 色 token 全套；Side Pane 常驻会话回收语义可简化 | `Terminal.tsx`、`terminal/TerminalSession.tsx`、`terminal/terminalTheme.ts` |
| 15 | P2 | MCP/Hooks/Skills/Commands/Plugins/Automations 设置页 | 扩展管理 | 各 Section 组件 | 对应 config 服务 | 资源组行交互（SettingsResourceGroup）、作用域徽标 | `settings/McpSettingsSection.tsx`、`HooksSection.tsx`、`SkillsSection.tsx`、`CommandsSection.tsx`、`PluginsSection.tsx`、`AutomationsSection.tsx`、`OffPeakEditView.tsx` |
| 16 | P2 | 子代理/轨迹/白板/树图 | 深度调试可视化 | SubagentSessionSidePane、ModelTrajectoryPane、WhiteboardPane、TreemappingPane | 子代理转录、model-io 日志 | 轨迹角色色 `--color-trajectory-*` | `app-shell/SubagentSessionSidePane.tsx`、`ModelTrajectoryPane.tsx`、`WhiteboardPane.tsx`、`TreemappingPane.tsx` |
| 17 | P2 | 分享/反馈/更新/About | 周边能力 | ConversationShareWorkflow、FeedbackCenter、UpdateStatusDialog | share 服务、feedback 服务、update 检查 | 分享权限选择器；反馈截图隐私提示 | `v4/ConversationShareWorkflow.tsx`、`feedback/FeedbackCenter.tsx`、`UpdateStatusDialog.tsx` |
| 18 | P2 | 多工作区/远控/数据同步 | 平台级 | workspace tab、远程项目连接、WebRemoteControl 双页壳、dataSync | tabStore、remote host 服务 | 手机端直接采用远控双页模型做底层导航 | `store/tabStore.ts`、`WebRemoteControlMobileShell.tsx`、`web-remote-control/`、`packages/web/src` |

### 无法从仓库确定 / 需运行时确认的点

- 精确动效时长/缓动曲线：仓库只有规则（"fast and low-drama"、fade/zoom/slide），无统一 motion token；需对照实机或逐组件源码（如 `AnimatedSidePanePanel` 的面板动画参数）。
- 终端、浏览器等 web 依赖（xterm.js、iframe webview）在 Android 上的替代方案选型超出本清单范围。
- 部分桌面专属能力（Linux 窗口壳圆角、Windows 内联窗控、缩放命令、CUA 权限小窗）与 Android 无对应物，移植时按 §7 建议省略。
- 服务层方法名以 `packages/services`、`packages/rpc` 与 `@zcode/shared` 协议（`zcode-protocol-v4`）为准，本文仅标注 UI 调用点；命令 wire 格式需另行对照协议文档。

---

## 附录 A：核心界面文案速查（zh-CN 词条 id → 中文）

> 全量文案在 `packages/ui/src/i18n/locales/zh-CN.ts`（8691 行）。以下为移植高频词条（已核对源文件）。

**通用 / 侧栏**
| 词条 id | 中文 |
|---|---|
| `taskList.title` | 任务列表 |
| `project.view` | 筛选视图 |
| `project.viewByProject` / `taskGroup.view` / `project.viewRecentlyUpdated` / `project.viewUnread` | 按项目 / 按分组 / 最近更新 / 按未读 |
| `workspace.openScheduledSettings` / `workspace.openPluginsSettings` | 自动化 / 插件市场 |
| `commandCenter.open` | 搜索 |
| `taskList.pin` / `taskList.unpin` | 置顶任务 / 取消置顶任务 |
| `taskList.rename` / `taskList.archive` / `taskList.markAsUnread` / `taskList.restart` | 重命名任务 / 归档任务 / 标记为未读 / 重启任务 |
| `taskList.feedback` / `taskList.viewModelTrajectory` | 反馈问题 / 查看调用轨迹 |
| `appHeader.copyPath` / `copyTaskPath` / `copyLogPath` / `copySessionId` / `goToProviderConfig` | 复制路径 / 复制任务路径 / 复制日志路径 / 复制会话 ID / 前往配置 |
| `project.edit` / `project.pin` / `project.unpin` / `project.delete` / `project.createTask` | 编辑项目 / 置顶 / 取消置顶 / 删除项目 / 新建任务 |
| `project.worktrees` / `project.connect` / `project.removeEntry` / `project.offline` | Worktrees / 连接 / 从本机移除 / 离线 |
| `projectManagement.manage` / `project.deviceSettings` | 管理项目… / 远程设备设置 |
| `sidebar.settings.systemDefault` | 跟随系统（语言/主题共用） |

**Composer / 会话**
| 词条 id | 中文 |
|---|---|
| `chat.send` / `chat.stop` | 发送 / 停止生成 |
| `chat.queue.enqueue` (+description) | 加入队列（把当前草稿加入发送队列，等这一轮回复结束后自动继续） |
| `chat.queue.title` / `runNow` / `edit` / `remove` / `resume` | 待发送消息（{count}） / 立即 / 编辑 / 移除待发送消息 / 继续 |
| `chat.queue.sendConfirm.title/description/clear/keep` | 发送消息？ / 你即将发送一条消息。要清除之前已排队的 {count} 条消息吗？ / 清空队列 / 发送消息 |
| `chat.composer.addSection` / `attachment` / `addWorkflow` | 添加 / 附件 / 工作流 |
| `chat.composer.contextShortcut` / `capabilityShortcut` / `skillShortcut` / `insertSessionShortcut` | 添加上下文（@） / 选择能力（/） / 选择技能（$） / 插入 # 会话 |
| `chat.composer.contextSearchHint` | 输入内容以搜索插件、文件和对话 |
| `chat.mention.files.title` / `sessions.title` / `plugins.title` / `skills.title` | 文件 / 会话 / 插件 / 技能 |
| `chat.toolbar.model.label` / `chat.toolbar.mode.label` / `chat.toolbar.thoughtLevel.label` | 选择模型 / 切换模式 / 推理强度 |
| `chat.toolbar.thoughtLevel.value.off/on/minimal/low/medium/high/xhigh/max` | 关闭 / 开启 / 极低 / 低 / 中 / 高 / 极高 / 最高 |
| `chat.goalBanner.label` | 目标 |
| `chat.reasoning.thinking` / `chat.reasoning.thought` | 正在思考 / 思考 |
| `chat.capsule.todo.running/pending/completed`、`chat.capsule.files`、`chat.capsule.goal.*` | 处理中 / 待处理 / 已完成；{count} 个文件变更；验证中/已完成/已暂停/未达成/失败 |
| `chat.changeSummary.filesChanged` / `review` / `rewind` / `reapply` / `openInEditor` | {count} 个文件已更改 / 审查 / 撤销 / 重新应用 / 在编辑器中打开 |
| `chat.message.fork.here` / `toWorktree` / `toWorktreeHint` | 在当前目录分叉 / 在新 worktree 中分叉 / 带上未提交的改动 |
| `chat.permission.title` / `awaitingApproval` | 需要权限 / 等待确认 |
| `chat.permission.approve` / `approveAlways` / `allowForSession` / `allowForProject` / `fullAccess` / `deny` / `denyAlways` | 允许 / 始终允许 / 允许本会话 / 项目内始终允许 / 完全访问 / 拒绝（`chat.permission.deny`） / 始终拒绝 |
| `chat.permission.allowAndSwitch` / `switchProjectHint` | 允许，并切换为{mode} / 同一项目的新会话也会使用所选模式 |
| `chat.permission.feedback.placeholder` | 告诉模型接下来应该怎么做... |
| `chat.turnNavigator.label` | 对话问题导航 |
| `chat.history.loadOlderMessages` / `loadingOlderMessages` | 加载更早消息 / 正在加载更早消息... |
| `chat.workspaceHookPending.review` / `dismiss`；`chat.workspaceMcpPending.review` / `dismiss` | 去审核 / 忽略（Hook 与 MCP 待审横幅） |
| `chat.initialization.failed` / `retry` | 初始化失败，暂时无法发送 / 重试 |

**设置**
| 词条 id | 中文 |
|---|---|
| `settings.sidebar.group.basics` / `agentCapabilities` / `dataAndStats` | 基础设置 / Agent 能力 / 数据与统计 |
| `settings.systemTitle` / `appearanceTitle` / `modelProviderTitle` | 常规 / 外观 / 模型提供方 |
| `settings.locale` / `themeMode` / `interfaceMode` | 界面语言 / 界面主题 / 界面模式 |
| `settings.appearance.interfaceTitle` / `codeTitle`；`settings.fontSize` | 界面设置 / 代码设置；代码字号 |
| `settings.personalization.title` | 个性化（AGENTS.md 编辑） |
| `settings.agentBehavior.title` / `settings.memory` / `settings.subagents.title` | 行为与工具 / 记忆 / 子智能体 |
| `settings.plugins.title` / `settings.mcpTitle` / `settings.skills.title` / `settings.commands.title` | 插件 / MCP 服务器 / 技能 / 命令 |
| `settings.automations.title` (+betaBadge「Beta」) / `settings.hooks.title` | 自动化 / 钩子 |
| `settings.browser.title` / `settings.computerUse.title` / `settings.remoteDevicesTitle` | 浏览器控制 / 电脑控制 / 远程设备 |
| `settings.shortcuts.title` / `settings.workspaceFileSearch.title` | 键盘快捷键 / 工作区搜索范围 |
| `remoteSync.title` / `settings.usageTitle` / `projectManagement.nav` / `archives.nav` / `conversationShare.manage.nav` | 数据同步 / 使用统计 / 项目管理 / 归档管理 / 分享管理 |

**浏览器**
| 词条 id | 中文 |
|---|---|
| `browser.back` / `forward` / `reload` / `addressPlaceholder` | 后退 / 前进 / 刷新 / 输入网址后回车 |
