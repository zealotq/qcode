package com.qcode.zcode.ui

/**
 * 界面文案。取自 QCode 的中文语言包（`packages/ui/src/i18n/locales/zh-CN.ts`），
 * 每个常量后面注明词条 id，方便对照和以后做多语言。
 */
object Texts {
    const val NEW_TASK = "新建任务" // taskList.untitled / workspaceSidebar.newConversation
    const val TASK_LIST = "任务列表" // taskList.title
    // ---- Q25 版的外壳（左侧 dock、项目列表页、个人中心）自己的文案，Mac 版没有对应的词条 ----
    const val PROJECT_LIST = "项目列表"
    const val ACCOUNT_CENTER = "个人中心"
    /** 项目列表页右边下拉的占位：还没打开这个项目里的哪个任务。 */
    const val PICK_TASK = "选择任务"
    const val PROJECT_EMPTY_TASKS = "这个项目里还没有任务"
    const val TASK_COUNT = "{count} 个任务"
    /** 项目列表页的第一个标签页。另外两个（预览、文件）用的是面板的名字。 */
    const val TAB_CONVERSATION = "对话"
    /** 登录：授权网页在 App 内的页面里打开（不再是「浏览器授权登录」），这两个是那一页上的文案。 */
    const val OAUTH_LOGIN = "授权登录"
    const val OAUTH_BACK = "返回"
    /** 选项目的菜单里那一项（原来在侧栏「任务列表」标题右边是一个加号）。 */
    const val NEW_WORKSPACE = "新建工作区"
    const val PROJECT_PICK_PROMPT = "选择项目"
    // 设置 → 常规最底下的版本号（用户 2026-12-04 要求加的；Mac 版这一页没有）。
    const val APP_VERSION = "版本 {version}"
    // 版本号旁边的检查更新（用户 2026-12-06 要求加的）：清单在腾讯云 COS 上，下载后交给系统安装器。
    const val UPDATE_CHECK = "检查更新"
    const val UPDATE_DESCRIPTION = "有新版本时在这里下载并安装"
    const val UPDATE_CHECKING = "正在检查…"
    const val UPDATE_UP_TO_DATE = "已是最新版本"
    const val UPDATE_AVAILABLE = "发现新版本 {version}"
    const val UPDATE_DOWNLOAD = "下载更新"
    const val UPDATE_DOWNLOADING = "正在下载更新…"
    const val UPDATE_DOWNLOADED = "下载完成。点「安装更新」后，在系统确认框里点「安装」即可更新"
    const val UPDATE_INSTALL = "安装更新"
    const val UPDATE_FAILED = "检查更新失败"
    const val UPDATE_OPEN_PERMISSION = "去打开"
    const val UPDATE_NEED_PERMISSION = "安装更新需要先打开「设置 → 权限 → 开发」里的「安装自己编出来的 App」。"
    // 关于 QCode（2026-12-17 用户要求）：个人中心最底下——软件版本、引擎内核、AIMI_Lab 作品、中英致谢。
    // 设置→常规里的检查更新卡片同时撤掉（免得误升级），版本信息挪到这里。
    const val ABOUT_APP_VERSION = "软件版本"
    const val ABOUT_ENGINE = "引擎内核"
    const val ABOUT_ENGINE_PENDING = "引擎未就绪"
    const val ABOUT_LAB = "AIMI_Lab 作品"
    const val ABOUT_LAB_DESC = "在手机上本地运行的智能体引擎——不 root、不用电脑、不套 WebView，智能体自己操作手机、编安卓 App、干活。"
    const val ABOUT_CREDITS = "致谢"
    const val ABOUT_CREDITS_CN = "涂鸦zcode（TANGZHUO12）——来源与视觉原点。完整名单见 README 的系谱与致谢。"
    const val ABOUT_CREDITS_EN = "Credits (EN)"
    const val ABOUT_CREDITS_EN_TEXT = "Tuya ZCode (TANGZHUO12) — origin and visual starting point. Full list: the README's lineage & acknowledgments."
    // 工作流详情里的脚本（安卓版自己的：Mac 版是一个限高的只读代码块，这里长的先只显示前面几十行）。
    const val SHOW_ALL_LINES = "展开全部"
    const val SHOW_FEWER_LINES = "只显示前面几行"
    const val PLUGIN_MARKET = "插件市场" // workspace.openPluginsSettings
    const val RENAME_TASK = "重命名任务" // taskList.rename
    const val PIN_TASK = "置顶任务" // taskList.pin
    const val UNPIN_TASK = "取消置顶任务" // taskList.unpin
    const val ARCHIVE_TASK = "归档任务" // taskList.archive
    const val UNARCHIVE_TASK = "取消归档任务" // taskList.unarchive
    const val MARK_UNREAD = "标记为未读" // taskList.markAsUnread
    const val ARCHIVED_TASKS = "已归档任务" // 侧栏里的归档分组标题

    const val DELETE = "删除" // common.delete
    const val SAVE = "保存" // common.save
    const val CANCEL = "取消" // common.cancel
    const val CONFIRM = "确认" // common.confirm
    const val CLOSE = "关闭" // common.close
    const val COPY = "复制" // chat.message.copy
    const val SETTINGS = "设置" // settings.title
    const val MORE = "更多" // common.more

    const val SEND = "发送" // chat.send
    const val STOP = "停止生成" // chat.stop
    const val THINKING = "正在思考" // chat.reasoning.thinking
    const val NEED_PERMISSION = "需要权限" // chat.permission.title
    const val AWAITING_APPROVAL = "等待确认" // chat.permission.awaitingApproval
    const val ALLOW = "允许" // chat.permission.approve
    const val ALLOW_ALWAYS = "始终允许" // chat.permission.approveAlways
    const val DENY = "拒绝" // chat.permission.deny
    const val SELECT_MODEL = "选择模型" // chat.toolbar.model.label
    const val THOUGHT_LEVEL = "推理强度" // chat.toolbar.thoughtLevel.label
    const val SWITCH_MODE = "切换模式" // chat.toolbar.mode.label
    const val ATTACHMENT = "附件" // chat.composer.attachment
    const val ADD = "添加" // chat.composer.addSection
    const val ENQUEUE = "加入队列" // chat.queue.enqueue
    const val QUEUE_TITLE = "待发送消息" // chat.queue.title

    // 输入框的占位文字（lib/chatPlaceholder.ts 按状态挑一条）
    const val PLACEHOLDER_NEW_TASK = "向 QCode 提问，使用 @ 添加上下文，使用 / 选择命令或能力" // chat.placeholder.newTask
    const val PLACEHOLDER_FOLLOW_UP = "提出后续修改要求" // chat.placeholder.followUpAsk
    const val PLACEHOLDER_QUEUE = "继续输入以排队后续修改" // chat.placeholder.followUpQueue

    // 「+」号菜单
    const val ACTION_MENU = "添加上下文" // chat.composer.actionMenu
    const val GOAL = "目标" // chat.goalBanner.label
    const val ADD_WORKFLOW = "工作流" // chat.composer.addWorkflow
    const val SHORTCUT_CONTEXT = "添加上下文" // chat.composer.contextShortcut
    const val SHORTCUT_CAPABILITY = "选择能力" // chat.composer.capabilityShortcut
    const val SHORTCUT_SKILL = "选择技能" // chat.composer.skillShortcut
    const val CONTEXT_SEARCH_HINT = "输入内容以搜索插件、文件和对话" // chat.composer.contextSearchHint

    // 提及面板
    const val MENTION_TITLE = "提及" // chat.mention.title
    const val MENTION_SEARCH_HINT = "输入内容以搜索插件、文件或对话" // chat.mention.searchHint
    const val SESSIONS_SEARCH_HINT = "输入内容以搜索近期会话" // chat.mention.sessions.searchHint
    const val SKILLS_SEARCH_HINT = "输入内容以搜索技能" // chat.mention.skills.searchHint
    const val MENTION_EMPTY_RESULTS = "没有匹配的提及结果" // chat.mention.emptyResults
    const val CATEGORY_LOADING = "搜索中..." // chat.mention.category.loading
    const val GROUP_FILES = "文件" // chat.mention.files.title
    const val GROUP_FILES_EMPTY = "没有匹配的文件" // chat.mention.files.empty
    const val GROUP_SKILLS = "技能" // chat.mention.skills.title
    const val GROUP_SKILLS_EMPTY = "没有匹配的技能" // chat.mention.skills.empty
    const val GROUP_SUBAGENTS = "子智能体" // chat.mention.subagents.title
    const val GROUP_SUBAGENTS_EMPTY = "没有匹配的子智能体" // chat.mention.subagents.empty
    const val GROUP_SESSIONS = "会话" // chat.mention.sessions.title
    const val GROUP_SESSIONS_EMPTY = "没有匹配的近期会话" // chat.mention.sessions.empty
    const val GROUP_PLUGINS = "插件" // chat.mention.plugins.title
    const val GROUP_PLUGINS_EMPTY = "没有可引用的插件" // chat.mention.plugins.empty
    const val PLUGIN_CONFLICT = "同名插件冲突，暂不可引用" // chat.mention.plugins.conflict
    const val UNGROUPED_TASKS = "未分组任务" // project.tasks
    const val SLASH_TITLE = "命令与能力" // chat.slash.title
    const val SLASH_SEARCH_HINT = "输入内容以搜索命令、技能或子智能体" // chat.slash.searchHint
    const val GROUP_COMMANDS = "命令" // chat.slash.commands.title
    const val SLASH_EMPTY_UNAVAILABLE = "没有匹配的命令" // chat.slash.emptyUnavailable
    const val SLASH_EMPTY_RESULTS = "没有匹配的 slash command" // chat.slash.emptyResults
    const val STROKE_COUNT = "{count} 条笔画" // chat.mention.whiteboards.strokeCount

    // 附件
    const val ATTACHMENTS_MAX = "最多只能添加 {count} 个附件" // chat.attachments.maxFiles
    const val ATTACHMENT_TOO_LARGE = "附件不能超过 {sizeMb} MB" // chat.attachments.maxFileSize
    const val ATTACHMENT_READ_FAILED = "读取附件失败：{message}" // chat.attachments.readFailed
    const val REMOVE_ATTACHMENT = "移除附件" // chat.attachments.remove
    const val UPLOAD_WAITING_SESSION = "正在等待会话" // chat.attachments.upload.waitingSession
    const val UPLOAD_QUEUED = "等待上传" // chat.attachments.upload.queued
    const val UPLOAD_UPLOADING = "正在上传 {progress}%" // chat.attachments.upload.uploading
    const val UPLOAD_COMMITTING = "正在完成上传" // chat.attachments.upload.committing
    const val UPLOAD_READY = "上传完成" // chat.attachments.upload.ready
    const val UPLOAD_FAILED = "上传失败：{message}" // chat.attachments.upload.failed
    const val UPLOAD_RETRY = "重试上传" // chat.attachments.upload.retry

    // 协作模式菜单和计划标记（mode.label.* / mode.description.*）
    const val MODE_BUILD = "变更前确认" // mode.label.glm.build
    const val MODE_BUILD_DESCRIPTION = "改文件前先问我。" // mode.description.glm.build
    const val MODE_GUARDED = "自主模式" // mode.label.glm.guarded
    const val MODE_GUARDED_DESCRIPTION = "在有风险时询问" // mode.description.glm.guarded
    const val MODE_YOLO = "完全访问" // mode.label.glm.yolo
    const val MODE_YOLO_DESCRIPTION = "减少确认次数。" // mode.description.glm.yolo
    const val MODE_EDIT = "自动编辑" // mode.label.glm.edit
    const val MODE_PLAN = "计划模式" // mode.label.glm.plan
    const val MODE_PLAN_DESCRIPTION = "编辑前先出计划。" // mode.description.glm.plan
    const val PLAN_MARKER = "计划" // mode.plan
    const val REMOVE_PLAN_MARKER = "取消下一次提交的计划模式" // chat.plan.removeMarker

    // 队列停着消息时的确认框
    const val QUEUE_CONFIRM_TITLE = "发送消息？" // chat.queue.sendConfirm.title
    const val QUEUE_CONFIRM_CLEAR = "清空队列" // chat.queue.sendConfirm.clear
    const val QUEUE_CONFIRM_KEEP = "发送消息" // chat.queue.sendConfirm.keep
    const val QUEUE_CONFIRM_DESCRIPTION = "你即将发送一条消息。要清除之前已排队的 {count} 条消息吗？" // chat.queue.sendConfirm.description

    // 队列面板
    const val QUEUE_RUN_NOW = "立即" // chat.queue.runNow
    const val QUEUE_EDIT = "编辑" // chat.queue.edit
    const val QUEUE_REMOVE = "移除待发送消息" // chat.queue.remove
    const val QUEUE_RESUME = "继续" // chat.queue.resume

    // 提示
    const val NOTICE_SWITCH_FAILED = "切换连接失败，请重新选择后重试。" // chat.toolbar.connection.switchFailed
    const val NOTICE_NO_MODEL = "当前没有可用模型。请开通编程套餐或配置自定义模型。" // chat.error.noAvailableModel
    const val NOTICE_CONFIGURE = "配置" // chat.error.setModels
    const val NOTICE_GOAL_IN_PLAN = "Goal 无法在 Plan 模式下使用，请切换模式。" // chat.goal.planModeBlocked
    const val NOTICE_SESSION_NOT_READY = "会话还没有准备好，请稍后重试" // 自拟：上游遇到这种情况只记日志

    const val LOGIN = "连接使用" // app.login
    const val LOGIN_TITLE = "欢迎来到 QCode" // login.title
    const val LOGIN_DESCRIPTION = "登录 Z.AI，开始使用 QCode" // login.description
    const val BROWSER_LOGIN = "浏览器授权登录" // login.singleLogin.browserButton
    const val NOT_SIGNED_IN = "未登录"

    const val FILES_CHANGED = "个文件已更改" // chat.changeSummary.filesChanged
    const val TASK_FAILED = "任务出错"
    const val NOT_AVAILABLE_YET = "这部分还在开发中"

    // 设置里的「权限」分区：QCode 桌面版没有这一页，是安卓平台自己的，照DSH 的「设置 → 权限设置」
    // （`DSH-Android/app/src/main/java/io/github/jackwener/dsh/feature/settings/PermissionsSection.kt`）。
    const val PERMISSIONS = "权限"
    const val PERMISSION_GROUP_BASICS = "基础能力"
    const val PERMISSION_GROUP_FILES = "文件"
    const val PERMISSION_GROUP_BACKGROUND = "后台运行"
    // 「开发」组：在手机上编安卓 App（用户 2026-12-05 定：放在权限页里，写明是干什么的，不做安卓开发就不需要开）。
    const val PERMISSION_GROUP_DEVELOPMENT = "开发"
    const val PERMISSION_INSTALL_APPS = "安装自己编出来的 App"
    const val PERMISSION_INSTALL_APPS_DESC = "让 QCode 安装你在手机上编出来的 App。只在开发安卓 App 时需要；每次安装仍会弹出系统确认框。"
    const val PERMISSION_NETWORK = "网络访问"
    const val PERMISSION_NETWORK_DESC = "模型 API · 插件下载 · MCP"
    const val PERMISSION_REQUIRED = "必需"
    const val PERMISSION_BACKGROUND_SERVICE = "后台常驻"
    const val PERMISSION_BACKGROUND_SERVICE_DESC = "引擎前台服务 · 任务进行时自动开启"
    const val PERMISSION_ALWAYS_ON = "常开"
    const val PERMISSION_NOTIFICATIONS_DESC = "任务完成、出错或需要确认时提醒你"
    const val PERMISSION_BATTERY = "电池优化豁免"
    const val PERMISSION_BATTERY_DESC = "锁屏和后台时也能执行任务、调用模型"
    const val PERMISSION_FILES = "所有文件访问"
    const val PERMISSION_FILES_DESC = "让 QCode 读写 App 目录之外的文件，范围见下方「文件访问范围」"
    // 文件访问范围（用户 2026-12-04 定，docs/01 第 41 条）。这里的话如实写明每一档挡得住什么、挡不住什么。
    const val FILE_ACCESS_SCOPE = "文件访问范围"
    const val FILE_ACCESS_SCOPE_DOWNLOADS = "仅 Download 文件夹"
    const val FILE_ACCESS_SCOPE_STORAGE = "整个存储"
    const val FILE_ACCESS_SCOPE_DOWNLOADS_DESC = "QCode 只能读写工作区和 Download 文件夹。读、写、编辑工具会被硬性拦截；Bash 命令访问别处会被拒绝，但刻意绕过的写法挡不住。"
    const val FILE_ACCESS_SCOPE_STORAGE_DESC = "QCode 可以读写手机上的所有文件。"
    // 说明下面单独一行的提醒（和浏览器控制的开关一样，用户 2026-12-04 要求写明会重启引擎）。
    const val FILE_ACCESS_SCOPE_RESTART_HINT = "切换会重启引擎，正在运行的任务会中断。"
    const val FILE_ACCESS_SCOPE_NEEDS_ALL_FILES = "需要先打开「所有文件访问」才能选择范围"
    const val FILE_ACCESS_SCOPE_RESTARTING = "正在重启引擎以应用新范围…"
    const val FILE_ACCESS_SCOPE_RESTART_TITLE = "有任务正在运行"
    const val FILE_ACCESS_SCOPE_RESTART_DESC = "更换「文件访问范围」会重启引擎，正在运行的任务会中断。现在更换吗？"
    const val PERMISSION_RECENTS_LOCK = "在最近任务里锁定 QCode 卡片，一键清理时不会被结束"
    const val PERMISSION_OPEN_SETTINGS = "去设置"
    // Root 权限（用户 2026-12-07 要求）。如实写明：开了之后 su 提权的命令不再被文件范围护栏拦，
    // 但命令底线（灾难命令）照拦；su 的授权弹窗由 root 管理器（Magisk/KernelSU 等）决定。
    const val PERMISSION_ROOT = "Root 权限"
    const val PERMISSION_ROOT_DESC = "让智能体的命令可以经 su 提权执行，需要设备已 root。开启后 su 命令不再受文件访问范围限制，灾难命令底线仍然拦截。"
    const val PERMISSION_ROOT_RESTART_HINT = "切换会重启引擎，正在运行的任务会中断。"
    const val PERMISSION_ROOT_RESTART_TITLE = "有任务正在运行"
    const val PERMISSION_ROOT_RESTART_DESC = "更换「Root 权限」会重启引擎，正在运行的任务会中断。现在更换吗？"
    // SSH 服务器（用户 2026-12-07 要求）。如实写明：开了之后引擎里起 sshd（端口 8022），电脑能 ssh 进来。
    const val PERMISSION_SSH_SERVER = "SSH 服务器"
    const val PERMISSION_SSH_SERVER_DESC = "让电脑通过 SSH 连进这台手机（端口 8022），不需要 root。免密登录把电脑公钥加入 authorized_keys 即可。"
    const val PERMISSION_SSH_RESTART_HINT = "切换会重启引擎，正在运行的任务会中断。"
    const val PERMISSION_SSH_RESTART_TITLE = "有任务正在运行"
    const val PERMISSION_SSH_RESTART_DESC = "更换「SSH 服务器」会重启引擎，正在运行的任务会中断。现在更换吗？"
    // 改完开关后给用户的确认提示（和浏览器控制开关的 toast 同一套：改完立刻重启引擎，说一声让用户知道）。
    // 文件访问范围不用新词条，直接用上面已有的 FILE_ACCESS_SCOPE_RESTARTING。
    const val PERMISSION_ROOT_ENABLED_TOAST = "已开启 Root 权限，正在重启引擎…"
    const val PERMISSION_ROOT_DISABLED_TOAST = "已关闭 Root 权限，正在重启引擎…"
    const val PERMISSION_SSH_ENABLED_TOAST = "已开启 SSH 服务器，正在重启引擎…"
    const val PERMISSION_SSH_DISABLED_TOAST = "已关闭 SSH 服务器，正在重启引擎…"
    // mihomo 代理（Clash Meta 内核，2026-12-13）。开了之后引擎里起 mihomo 守护：mixed-port 7890 当外网代理出口
    //（喂上面的 HTTP 代理三项）+ external-controller 9090 包成九个 mihomo_* 工具（智能体管代理）。换开关要重启引擎。
    const val PERMISSION_MIHOMO_PROXY = "mihomo 代理"
    const val PERMISSION_MIHOMO_PROXY_DESC = "代理控制与外网出口（mihomo / Clash Meta 内核）：智能体可以查看状态、切换节点、重载订阅，同时为模型 API 提供代理出口。"
    const val PERMISSION_MIHOMO_RESTART_TITLE = "有任务正在运行"
    const val PERMISSION_MIHOMO_RESTART_DESC = "更换「mihomo 代理」会重启引擎，正在运行的任务会中断。现在更换吗？"
    const val PERMISSION_MIHOMO_ENABLED_TOAST = "已开启 mihomo 代理，正在重启引擎…"
    const val PERMISSION_MIHOMO_DISABLED_TOAST = "已关闭 mihomo 代理，正在重启引擎…"
    // 引擎常驻（DSH 范式，2026-12-11 r7 缺口 1）。不重启引擎：scheduleIdleShutdown 排程时读它。
    const val KEEP_ALIVE = "引擎常驻"
    const val KEEP_ALIVE_DESC = "开着：引擎一直驻留。关掉：闲置 5 分钟自动停止（收回约 80MB 内存），下一个任务或打开 App 时再拉起（冷启动约 2-4 秒）。内存小的设备关掉更省。"
    const val KEEP_ALIVE_ENABLED_TOAST = "引擎将保持常驻"
    const val KEEP_ALIVE_DISABLED_TOAST = "引擎闲置 5 分钟后停止（下次任务或打开 App 时拉起）"

    // 心跳保活（OPlus Hans 冻结器对策，2026-12-15）。Ready 时即时生效：ACTION_HEARTBEAT 拉/停子进程。
    const val HEARTBEAT_KEEPALIVE = "心跳保活"
    const val HEARTBEAT_KEEPALIVE_DESC = "防止系统冻结器（OPlus Hans 等）在切后台或灭屏后冻结 QCode。开启后引擎定期发送网络心跳保持活跃；关闭后冻结发生时需点一下屏幕唤醒。"
    const val HEARTBEAT_KEEPALIVE_ENABLED_TOAST = "心跳保活已开启"
    const val HEARTBEAT_KEEPALIVE_DISABLED_TOAST = "心跳保活已关闭"

    // 配置备份（2026-12-15）：六存储快照存 files/backups/；恢复 = 停引擎 → 写回 → 起引擎；
    // 删除 = 删私有目录文件；导出 = MediaStore 复制到 Download/QCode/（卸载幸存）；导入 = SAF 选文件读回。
    const val CONFIG_BACKUP = "配置备份"
    const val CONFIG_BACKUP_DESC = "把全部配置存成本地快照：平台开关、界面偏好、引擎设置、模型供应商、MCP 登记和模块配置。从快照恢复会重启引擎；导出到 Download/QCode/ 的副本随卸载幸存。"
    const val CONFIG_BACKUP_SAVE = "保存配置"
    const val CONFIG_BACKUP_SAVED = "配置快照已保存"
    const val CONFIG_BACKUP_SAVE_FAILED = "配置快照保存失败"
    const val CONFIG_BACKUP_LIST = "可恢复的快照"
    const val CONFIG_BACKUP_RESTORE = "恢复"
    const val CONFIG_BACKUP_RESTORE_TITLE = "恢复配置快照"
    const val CONFIG_BACKUP_RESTORE_DESC = "恢复 {at} 的快照会写回全部配置并重启引擎，正在运行的任务会中断。"
    const val CONFIG_BACKUP_RESTORED = "配置已恢复，引擎已重启"
    const val CONFIG_BACKUP_RESTORED_PARTIAL = "配置已恢复，部分存储写回失败"
    const val CONFIG_BACKUP_EXPORT = "导出"
    const val CONFIG_BACKUP_EXPORTED = "已导出到 Download/QCode/{name}"
    const val CONFIG_BACKUP_EXPORT_FAILED = "快照导出失败"
    const val CONFIG_BACKUP_DELETE = "删除"
    const val CONFIG_BACKUP_DELETE_TITLE = "删除配置快照"
    const val CONFIG_BACKUP_DELETE_DESC = "删除 {at} 的快照，只移除本机 files/backups/ 里的副本；已导出到 Download 的副本不受影响。"
    const val CONFIG_BACKUP_DELETED = "快照已删除"
    const val CONFIG_BACKUP_IMPORT = "导入"
    const val CONFIG_BACKUP_IMPORTED = "快照已导入"
    const val CONFIG_BACKUP_IMPORT_FAILED = "导入失败：不是有效的 QCode 配置快照"

    // ADB 自调试（fix11b，用户 2026-12-08 拍板完全对齐 LADB）。不重启引擎：server 和引擎进程无关，
    // 开关直接启停 adb server；关掉时 server 进程和内存一起清出去。
    const val PERMISSION_ADB_DEBUG = "ADB 自调试"
    const val PERMISSION_ADB_DEBUG_DESC = "让智能体在本机直接用 adb 调试（dumpsys、settings 等），补齐无 root 设备的内存与电耗仪表。开启后 adb server 常驻；首次使用需在系统「无线调试」里配对一次。"
    const val PERMISSION_ADB_STATUS_STARTING = "正在启动 adb server…"
    const val PERMISSION_ADB_STATUS_WAIT_PAIR = "未配对：需要配对一次"
    const val PERMISSION_ADB_STATUS_WAIT_APPROVAL = "已连上：请在屏幕上点「允许无线调试」"
    const val PERMISSION_ADB_STATUS_CONNECTING = "正在连接…"
    const val PERMISSION_ADB_STATUS_CONNECTED = "已连接"
    const val PERMISSION_ADB_ENABLED_TOAST = "已开启 ADB 自调试，adb server 启动中…"
    const val PERMISSION_ADB_DISABLED_TOAST = "已关闭 ADB 自调试"
    // 配对框（LADB dialog_pair 对齐）：端口在系统的无线调试页上抄，码也是。
    const val PERMISSION_ADB_PAIR_TITLE = "配对无线调试"
    const val PERMISSION_ADB_PAIR_DESC = "在 设置 → 开发者选项 → 无线调试 里找到配对端口和 6 位配对码，填入后配对。配对一次后不用再配。"
    const val PERMISSION_ADB_PAIR_PORT = "配对端口（如 39075）"
    const val PERMISSION_ADB_PAIR_CODE = "6 位配对码"
    const val PERMISSION_ADB_PAIR_GO = "配对"
    const val PERMISSION_ADB_PAIR_SKIP = "稍后再说"
    const val PERMISSION_ADB_PAIR_FAILED = "配对失败：检查端口和配对码，确认无线调试已开启，再试一次。"
    const val PERMISSION_ADB_NEEDS_ANDROID_11 = "需要 Android 11+ 的无线调试"
    const val PERMISSION_ADB_PAIR_WIRELESS_OFF = "无线调试未开启：请到 设置 → 开发者选项 → 无线调试 打开后再配。"
    // 多设备（2026-12-12 教授要求）：本机能断开 + 配对别的设备 + 设备列表（实时状态 + 断/连/删）。
    const val PERMISSION_ADB_SELF = "本机"
    const val PERMISSION_ADB_STATUS_DISCONNECTED = "已断开"
    const val PERMISSION_ADB_DISCONNECT = "断开"
    const val PERMISSION_ADB_CONNECT = "连接"
    const val PERMISSION_ADB_ADD = "添加设备"
    const val PERMISSION_ADB_ADD_TITLE = "配对新设备"
    const val PERMISSION_ADB_ADD_DESC = "在对方手机的 设置 → 开发者选项 → 无线调试 →「使用配对码配对设备」里抄下 IP、配对端口和 6 位配对码。配对成功后自动连接。"
    const val PERMISSION_ADB_ADD_HOST = "对方 IP（如 192.168.31.15）"
    const val PERMISSION_ADB_ADD_PAIR_PORT = "配对端口（如 39075）"
    const val PERMISSION_ADB_REMOVE = "删除"
    const val PERMISSION_ADB_LIVE_CONNECTED = "已连接"
    const val PERMISSION_ADB_LIVE_UNAUTHORIZED = "未授权：在对方屏幕上点「允许无线调试」"
    const val PERMISSION_ADB_LIVE_OFFLINE = "离线"
    const val PERMISSION_ADB_LIVE_ABSENT = "未连接"

    // 「回车键发送消息」（fix10b，放在设置 → 常规）：纯界面偏好，改完立即生效。
    // 安卓输入法会截走回车键直接提交换行（应用侧收不到按键事件），所以开着的实现是
    // ImeAction.Send（输入法显示发送键）+ 兜底拦截输入框里出现的换行字符。
    const val ENTER_SENDS_MESSAGE = "回车键发送消息"
    const val ENTER_SENDS_MESSAGE_DESC = "开启后，输入法的发送键直接发送消息；关闭时该键为换行，用发送按钮提交。"

    // 新建工作区（用户 2026-12-04 定，docs/01 第 42 条）。名称、选择文件夹、创建、取消这些上游有词条，用 Zh 里的。
    const val NEW_WORKSPACE_LOCATION = "工作区建在 App 自己的目录下。"
    const val NEW_WORKSPACE_IMPORT = "从文件夹导入"
    const val NEW_WORKSPACE_IMPORT_DESC = "把这个文件夹里的内容复制进新工作区。"
    const val NEW_WORKSPACE_IMPORT_LIMITED = "文件访问范围是「仅 Download 文件夹」，只能从 Download 里选。"
    const val NEW_WORKSPACE_IMPORT_PICKED = "已选：{path}"
    const val NEW_WORKSPACE_IMPORT_REPICK = "换一个文件夹"
    const val NEW_WORKSPACE_IMPORT_NONE = "打开「所有文件访问」后，可以把外部文件夹的内容导进来。"
    const val NEW_WORKSPACE_CREATING = "正在创建…"
    const val NEW_WORKSPACE_IMPORTING = "正在导入，已复制 {count} 个文件…"
    const val NEW_WORKSPACE_CREATE_FAILED = "项目没能建起来"
    const val NEW_WORKSPACE_FAILED = "创建失败：{reason}"
    const val NEW_WORKSPACE_UP = "上一级"
    const val NEW_WORKSPACE_CHOOSE = "选这个文件夹"
    const val NEW_WORKSPACE_NO_FOLDERS = "这里没有能打开的子文件夹"

    // 下半部分面板的开关键和内置浏览器（docs/01 第 42 条）。浏览器面板自己的文案（标题、后退、前进、刷新、地址栏）上游有词条，用 Zh 里的。
    const val PANEL_TOGGLE = "打开或收起下方的面板"
    const val BROWSER_CONTROL_DESC = "让新会话用内置浏览器打开和操作网页。模型打开网页时自动展开浏览器面板，可用任务标题栏的开关收起。"
    // 开关下面单独一行的提醒（用户 2026-12-04 要求）。
    const val BROWSER_CONTROL_RESTART_HINT = "切换会重启引擎，正在运行的任务会中断。"
    const val BROWSER_CONTROL_RESTART_DESC = "更换「浏览器控制」会重启引擎，正在运行的任务会中断。现在更换吗？"
    // 浏览器面板工具条上的「截图」「录屏」两个按钮（1.4.2）。只给用户用，不做成给模型的工具（用户 2026-12-06 定）。
    const val BROWSER_SCREENSHOT = "截图"
    const val BROWSER_SCREENSHOT_SAVED = "已截图，存在 {path}"
    const val BROWSER_CAPTURE_FAILED = "没截到：{reason}"
    const val BROWSER_RECORD = "录屏"
    const val BROWSER_RECORD_STOP = "结束录屏"
    const val BROWSER_RECORD_STARTED = "开始录屏，只录浏览器里的网页；再按一下结束"
    const val BROWSER_RECORD_SAVED = "录屏已保存，存在 {path}"
    const val BROWSER_RECORD_FAILED = "录屏没做成：{reason}"

    // 项目管理里「最近活动」的相对时间：分钟和小时用上游的词条（common.minutesAgo / hoursAgo），周和月上游是用运行库现拼的，没进语言包。
    const val TIME_DAYS_AGO = "{count} 天前"
    const val TIME_WEEKS_AGO = "{count} 周前"
    const val TIME_MONTHS_AGO = "{count} 个月前"

    // MCP 表单的 JSON 模式解析失败时的三句话：上游是写在代码里的中文（`settings/mcpSettingsShared.ts` 的 jsonDraftToForm），没进语言包。
    const val MCP_JSON_ONE_SERVER = "JSON 模式暂时只支持一次编辑一个 MCP server"
    const val MCP_JSON_NOT_SERVER = "JSON 内容不是有效的 MCP server 配置对象"
    const val MCP_JSON_NEED_NAME = "JSON 模式需要提供 server 名称"
}
