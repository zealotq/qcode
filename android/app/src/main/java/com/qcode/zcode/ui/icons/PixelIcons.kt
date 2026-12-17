package com.qcode.zcode.ui.icons

// 由 tools/gen-pixel-icons.py 从 素材/scripts/gen-skins.py 的 ICONS 图元生成（omarchy 色板），不要手改。
// 16×16 网格像素图标：向 omarchy 官方品牌的矩形网格平涂像素字靠拢（启动器图标同一套语言，
// tools/make-pixel-icon.py）。Eink 与 Terminal 皮肤经 SketchImage.pixelVector 消费——图标自带色板，不吃 tint。

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

object PixelIcons {

    /** dock-new-task — 新任务 */
    val DockNewTask: ImageVector by lazy { build("pixel-dock-new-task", listOf(
        0xFFF9E2AF to "M3 2h10v1h-10Z M2 3h2v1h-2Z M12 3h2v1h-2Z M2 4h2v1h-2Z M12 4h2v1h-2Z M2 5h2v1h-2Z M7 5h2v1h-2Z M12 5h2v1h-2Z M2 6h2v1h-2Z M6 6h4v1h-4Z M12 6h2v1h-2Z M2 7h2v1h-2Z M7 7h2v1h-2Z M12 7h2v1h-2Z M2 8h2v1h-2Z M8 8h1v1h-1Z M12 8h2v1h-2Z M2 9h2v1h-2Z M12 9h2v1h-2Z M3 10h1v1h-1Z M5 10h8v1h-8Z M3 11h3v1h-3Z M3 12h1v1h-1Z",
    )) }

    /** dock-workflow — 工作流 */
    val DockWorkflow: ImageVector by lazy { build("pixel-dock-workflow", listOf(
        0xFFF9E2AF to "M6 4h2v1h-2Z M7 5h2v1h-2Z M8 6h2v1h-2Z M8 9h2v1h-2Z M7 10h2v1h-2Z M6 11h1v1h-1Z",
        0xFF89B4FA to "M3 2h3v1h-3Z M2 3h2v1h-2Z M5 3h2v1h-2Z M2 4h2v1h-2Z M5 4h1v1h-1Z M3 5h3v1h-3Z M10 6h3v1h-3Z M9 7h2v1h-2Z M12 7h2v1h-2Z M9 8h2v1h-2Z M12 8h2v1h-2Z M10 9h3v1h-3Z M3 10h3v1h-3Z M2 11h2v1h-2Z M5 11h1v1h-1Z M2 12h2v1h-2Z M5 12h2v1h-2Z M3 13h3v1h-3Z",
    )) }

    /** dock-market — 插件市场 */
    val DockMarket: ImageVector by lazy { build("pixel-dock-market", listOf(
        0xFFF9E2AF to "M4 2h8v1h-8Z M3 3h10v1h-10Z M3 4h1v1h-1Z M12 4h1v1h-1Z M3 5h1v1h-1Z M12 5h1v1h-1Z M2 6h2v1h-2Z M5 6h2v1h-2Z M9 6h1v1h-1Z M12 6h2v1h-2Z M3 7h10v1h-10Z M3 8h1v1h-1Z M12 8h1v1h-1Z M3 9h1v1h-1Z M7 9h2v1h-2Z M12 9h1v1h-1Z M3 10h1v1h-1Z M6 10h4v1h-4Z M12 10h1v1h-1Z M3 11h1v1h-1Z M6 11h1v1h-1Z M9 11h1v1h-1Z M12 11h1v1h-1Z M3 12h10v1h-10Z M3 13h10v1h-10Z",
    )) }

    /** dock-projects — 项目 */
    val DockProjects: ImageVector by lazy { build("pixel-dock-projects", listOf(
        0xFFA6E3A1 to "M2 3h5v1h-5Z M2 4h1v1h-1Z M6 4h8v1h-8Z M2 5h1v1h-1Z M13 5h1v1h-1Z M2 6h1v1h-1Z M13 6h1v1h-1Z M2 7h1v1h-1Z M5 7h6v1h-6Z M13 7h1v1h-1Z M2 8h1v1h-1Z M13 8h1v1h-1Z M2 9h1v1h-1Z M5 9h4v1h-4Z M13 9h1v1h-1Z M2 10h1v1h-1Z M13 10h1v1h-1Z M2 11h1v1h-1Z M13 11h1v1h-1Z M2 12h12v1h-12Z M3 13h10v1h-10Z",
    )) }

    /** dock-settings — 设置 */
    val DockSettings: ImageVector by lazy { build("pixel-dock-settings", listOf(
        0xFFF9E2AF to "M8 2h1v1h-1Z M7 3h2v1h-2Z M4 4h1v1h-1Z M11 4h1v1h-1Z M7 6h2v1h-2Z M3 7h1v1h-1Z M6 7h1v1h-1Z M9 7h1v1h-1Z M12 7h1v1h-1Z M2 8h2v1h-2Z M6 8h1v1h-1Z M9 8h1v1h-1Z M12 8h2v1h-2Z M7 9h3v1h-3Z M4 11h1v1h-1Z M11 11h1v1h-1Z M7 12h2v1h-2Z M8 13h1v1h-1Z",
    )) }

    /** dock-account — 账号 */
    val DockAccount: ImageVector by lazy { build("pixel-dock-account", listOf(
        0xFFCBA6F7 to "M7 2h2v1h-2Z M5 3h2v1h-2Z M9 3h2v1h-2Z M4 4h1v1h-1Z M11 4h1v1h-1Z M3 5h1v1h-1Z M6 5h4v1h-4Z M12 5h1v1h-1Z M3 6h1v1h-1Z M6 6h1v1h-1Z M9 6h1v1h-1Z M12 6h1v1h-1Z M2 7h1v1h-1Z M6 7h4v1h-4Z M13 7h1v1h-1Z M2 8h1v1h-1Z M13 8h1v1h-1Z M3 9h1v1h-1Z M12 9h2v1h-2Z M3 10h1v1h-1Z M5 10h6v1h-6Z M12 10h1v1h-1Z M4 11h2v1h-2Z M10 11h2v1h-2Z M5 12h2v1h-2Z M9 12h2v1h-2Z M7 13h3v1h-3Z",
    )) }

    /** tab-chat — 对话 */
    val TabChat: ImageVector by lazy { build("pixel-tab-chat", listOf(
        0xFF89B4FA to "M3 2h10v1h-10Z M2 3h2v1h-2Z M12 3h2v1h-2Z M2 4h2v1h-2Z M12 4h2v1h-2Z M2 5h2v1h-2Z M5 5h6v1h-6Z M12 5h2v1h-2Z M2 6h2v1h-2Z M12 6h2v1h-2Z M2 7h2v1h-2Z M5 7h4v1h-4Z M12 7h2v1h-2Z M2 8h2v1h-2Z M12 8h2v1h-2Z M2 9h2v1h-2Z M12 9h2v1h-2Z M3 10h1v1h-1Z M5 10h8v1h-8Z M3 11h3v1h-3Z M3 12h1v1h-1Z",
    )) }

    /** tab-preview — 预览 */
    val TabPreview: ImageVector by lazy { build("pixel-tab-preview", listOf(
        0xFFF9E2AF to "M5 5h6v1h-6Z M3 6h10v1h-10Z M2 7h2v1h-2Z M6 7h4v1h-4Z M12 7h2v1h-2Z M2 8h2v1h-2Z M6 8h4v1h-4Z M12 8h2v1h-2Z M3 9h10v1h-10Z M5 10h6v1h-6Z",
    )) }

    /** tab-files — 文件 */
    val TabFiles: ImageVector by lazy { build("pixel-tab-files", listOf(
        0xFFA6E3A1 to "M4 2h7v1h-7Z M3 3h2v1h-2Z M9 3h3v1h-3Z M3 4h2v1h-2Z M9 4h4v1h-4Z M3 5h2v1h-2Z M10 5h3v1h-3Z M3 6h2v1h-2Z M12 6h1v1h-1Z M3 7h2v1h-2Z M6 7h5v1h-5Z M12 7h1v1h-1Z M3 8h2v1h-2Z M12 8h1v1h-1Z M3 9h2v1h-2Z M6 9h4v1h-4Z M12 9h1v1h-1Z M3 10h2v1h-2Z M12 10h1v1h-1Z M3 11h2v1h-2Z M12 11h1v1h-1Z M3 12h2v1h-2Z M12 12h1v1h-1Z M4 13h9v1h-9Z",
    )) }

    /** set-general — 常规 */
    val SetGeneral: ImageVector by lazy { build("pixel-set-general", listOf(
        0xFFF9E2AF to "M3 3h10v1h-10Z M2 4h1v1h-1Z M13 4h1v1h-1Z M2 5h1v1h-1Z M5 5h6v1h-6Z M13 5h1v1h-1Z M2 6h1v1h-1Z M4 6h8v1h-8Z M13 6h1v1h-1Z M2 7h1v1h-1Z M6 7h1v1h-1Z M13 7h1v1h-1Z M2 8h1v1h-1Z M4 8h8v1h-8Z M13 8h1v1h-1Z M2 9h1v1h-1Z M6 9h1v1h-1Z M13 9h1v1h-1Z M2 10h1v1h-1Z M5 10h3v1h-3Z M13 10h1v1h-1Z M2 11h1v1h-1Z M4 11h5v1h-5Z M13 11h1v1h-1Z M3 12h10v1h-10Z",
    )) }

    /** set-appearance — 外观 */
    val SetAppearance: ImageVector by lazy { build("pixel-set-appearance", listOf(
        0xFFF9E2AF to "M5 4h5v1h-5Z M3 5h2v1h-2Z M10 5h2v1h-2Z M3 6h1v1h-1Z M11 6h1v1h-1Z M2 7h2v1h-2Z M12 7h1v1h-1Z M2 8h2v1h-2Z M12 8h1v1h-1Z M3 9h1v1h-1Z M11 9h1v1h-1Z M3 10h2v1h-2Z M10 10h2v1h-2Z M5 11h5v1h-5Z M12 11h1v1h-1Z M13 12h1v1h-1Z",
        0xFF89B4FA to "M5 6h1v1h-1Z M5 7h1v1h-1Z",
        0xFFA6E3A1 to "M9 7h2v1h-2Z",
        0xFFF38BA8 to "M7 5h2v1h-2Z M7 6h2v1h-2Z",
    )) }

    /** set-model — 模型 */
    val SetModel: ImageVector by lazy { build("pixel-set-model", listOf(
        0xFF89B4FA to "M5 4h6v1h-6Z M4 5h2v1h-2Z M10 5h2v1h-2Z M4 6h1v1h-1Z M6 6h4v1h-4Z M11 6h2v1h-2Z M4 7h1v1h-1Z M11 7h1v1h-1Z M4 8h1v1h-1Z M6 8h4v1h-4Z M11 8h2v1h-2Z M4 9h1v1h-1Z M11 9h1v1h-1Z M4 10h2v1h-2Z M10 10h3v1h-3Z M5 11h6v1h-6Z M6 12h1v1h-1Z M8 12h1v1h-1Z M10 12h1v1h-1Z",
    )) }

    /** set-browser — 浏览器 */
    val SetBrowser: ImageVector by lazy { build("pixel-set-browser", listOf(
        0xFFA6E3A1 to "M7 2h2v1h-2Z M5 3h6v1h-6Z M4 4h1v1h-1Z M11 4h1v1h-1Z M4 5h3v1h-3Z M11 5h1v1h-1Z M3 6h2v1h-2Z M7 6h2v1h-2Z M11 6h2v1h-2Z M3 7h2v1h-2Z M9 7h2v1h-2Z M12 7h1v1h-1Z M4 8h5v1h-5Z M11 8h1v1h-1Z M4 9h2v1h-2Z M11 9h1v1h-1Z M5 10h2v1h-2Z M9 10h2v1h-2Z M7 11h2v1h-2Z M7 12h2v1h-2Z M5 13h6v1h-6Z",
    )) }

    /** set-permissions — 权限 */
    val SetPermissions: ImageVector by lazy { build("pixel-set-permissions", listOf(
        0xFFF38BA8 to "M4 3h3v1h-3Z M3 4h1v1h-1Z M7 4h1v1h-1Z M3 5h1v1h-1Z M7 5h1v1h-1Z M3 6h1v1h-1Z M7 6h1v1h-1Z M4 7h4v1h-4Z M8 8h1v1h-1Z M11 8h1v1h-1Z M9 9h2v1h-2Z M12 9h1v1h-1Z M10 10h2v1h-2Z M11 11h1v1h-1Z",
    )) }

    /** set-personalization — 个性化 */
    val SetPersonalization: ImageVector by lazy { build("pixel-set-personalization", listOf(
        0xFFF9E2AF to "M4 3h8v1h-8Z M3 4h1v1h-1Z M12 4h1v1h-1Z M3 5h1v1h-1Z M12 5h1v1h-1Z M3 6h1v1h-1Z M9 6h2v1h-2Z M12 6h1v1h-1Z M3 7h1v1h-1Z M12 7h1v1h-1Z M3 8h1v1h-1Z M9 8h2v1h-2Z M12 8h1v1h-1Z M3 9h1v1h-1Z M12 9h1v1h-1Z M3 10h1v1h-1Z M12 10h1v1h-1Z M3 11h1v1h-1Z M9 11h2v1h-2Z M12 11h1v1h-1Z M4 12h8v1h-8Z M12 13h1v1h-1Z",
        0xFF89B4FA to "M5 5h2v1h-2Z M4 6h1v1h-1Z M7 6h1v1h-1Z M5 7h2v1h-2Z",
    )) }

    /** set-behavior — 行为 */
    val SetBehavior: ImageVector by lazy { build("pixel-set-behavior", listOf(
        0xFFF9E2AF to "M10 10h1v1h-1Z M11 11h1v1h-1Z M12 12h1v1h-1Z",
        0xFF89B4FA to "M7 3h2v1h-2Z M8 4h1v1h-1Z M5 5h6v1h-6Z M4 6h2v1h-2Z M10 6h2v1h-2Z M4 7h1v1h-1Z M6 7h1v1h-1Z M9 7h1v1h-1Z M11 7h1v1h-1Z M4 8h1v1h-1Z M6 8h1v1h-1Z M9 8h1v1h-1Z M11 8h1v1h-1Z M4 9h1v1h-1Z M10 9h2v1h-2Z M4 10h2v1h-2Z M9 10h1v1h-1Z M11 10h1v1h-1Z M5 11h6v1h-6Z",
    )) }

    /** set-memory — 记忆 */
    val SetMemory: ImageVector by lazy { build("pixel-set-memory", listOf(
        0xFFA6E3A1 to "M7 2h2v1h-2Z M5 3h6v1h-6Z M4 4h2v1h-2Z M10 4h2v1h-2Z M4 5h1v1h-1Z M6 5h4v1h-4Z M11 5h1v1h-1Z M4 6h1v1h-1Z M11 6h1v1h-1Z M4 7h1v1h-1Z M6 7h4v1h-4Z M11 7h1v1h-1Z M4 8h2v1h-2Z M10 8h2v1h-2Z M5 9h2v1h-2Z M10 9h1v1h-1Z M5 10h2v1h-2Z M9 10h2v1h-2Z M5 11h2v1h-2Z M9 11h2v1h-2Z M6 12h4v1h-4Z M7 13h2v1h-2Z",
    )) }

    /** set-subagents — 子智能体 */
    val SetSubagents: ImageVector by lazy { build("pixel-set-subagents", listOf(
        0xFFF9E2AF to "M10 7h2v1h-2Z M9 8h1v1h-1Z M12 8h1v1h-1Z M9 9h4v1h-4Z M9 10h1v1h-1Z M12 10h1v1h-1Z M10 11h3v1h-3Z",
        0xFF89B4FA to "M5 4h1v1h-1Z M5 5h1v1h-1Z M3 6h5v1h-5Z M3 7h2v1h-2Z M6 7h2v1h-2Z M3 8h2v1h-2Z M6 8h2v1h-2Z M3 9h1v1h-1Z M7 9h1v1h-1Z M3 10h5v1h-5Z",
    )) }

    /** set-plugin — 插件 */
    val SetPlugin: ImageVector by lazy { build("pixel-set-plugin", listOf(
        0xFFF9E2AF to "M6 3h4v1h-4Z M6 4h1v1h-1Z M9 4h1v1h-1Z M6 5h1v1h-1Z M9 5h1v1h-1Z M6 6h1v1h-1Z M9 6h1v1h-1Z M6 7h4v1h-4Z",
        0xFF89B4FA to "M4 8h4v1h-4Z M3 9h1v1h-1Z M7 9h1v1h-1Z M3 10h1v1h-1Z M7 10h1v1h-1Z M3 11h1v1h-1Z M7 11h1v1h-1Z M4 12h4v1h-4Z",
        0xFFF38BA8 to "M8 8h4v1h-4Z M8 9h1v1h-1Z M12 9h1v1h-1Z M8 10h1v1h-1Z M12 10h1v1h-1Z M8 11h1v1h-1Z M12 11h1v1h-1Z M9 12h3v1h-3Z",
    )) }

    /** set-mcp — MCP */
    val SetMcp: ImageVector by lazy { build("pixel-set-mcp", listOf(
        0xFFF9E2AF to "M5 3h2v1h-2Z M3 4h1v1h-1Z M5 4h3v1h-3Z M7 5h1v1h-1Z M7 6h1v1h-1Z M7 7h4v1h-4Z M7 8h1v1h-1Z M10 8h2v1h-2Z M7 9h1v1h-1Z M10 9h3v1h-3Z M7 10h6v1h-6Z M8 11h4v1h-4Z",
        0xFF89B4FA to "M3 3h2v1h-2Z M2 4h1v1h-1Z M4 4h1v1h-1Z M2 5h1v1h-1Z M4 5h1v1h-1Z M3 6h2v1h-2Z",
    )) }

    /** set-skill — 技能 */
    val SetSkill: ImageVector by lazy { build("pixel-set-skill", listOf(
        0xFFF9E2AF to "M9 6h1v1h-1Z M8 7h1v1h-1Z M7 8h1v1h-1Z M6 9h1v1h-1Z M5 10h1v1h-1Z M4 11h1v1h-1Z",
        0xFF89B4FA to "M10 3h2v1h-2Z M9 4h4v1h-4Z M9 5h4v1h-4Z M10 6h2v1h-2Z",
        0xFFCDD6F4 to "M6 4h2v1h-2Z M6 5h3v1h-3Z",
    )) }

    /** set-commands — 命令 */
    val SetCommands: ImageVector by lazy { build("pixel-set-commands", listOf(
        0xFFF9E2AF to "M5 4h2v1h-2Z",
        0xFF89B4FA to "M4 3h8v1h-8Z M3 4h1v1h-1Z M12 4h1v1h-1Z M3 5h10v1h-10Z M3 6h1v1h-1Z M12 6h1v1h-1Z M3 7h1v1h-1Z M12 7h1v1h-1Z M3 8h1v1h-1Z M12 8h1v1h-1Z M3 9h1v1h-1Z M12 9h1v1h-1Z M3 10h1v1h-1Z M12 10h1v1h-1Z M3 11h3v1h-3Z M10 11h1v1h-1Z M12 11h1v1h-1Z M4 12h8v1h-8Z",
        0xFFA6E3A1 to "M7 4h1v1h-1Z",
        0xFFF38BA8 to "M4 4h1v1h-1Z",
        0xFFCDD6F4 to "M5 8h1v1h-1Z M6 9h1v1h-1Z M5 10h1v1h-1Z M7 11h3v1h-3Z",
    )) }

    /** set-hooks — 钩子 */
    val SetHooks: ImageVector by lazy { build("pixel-set-hooks", listOf(
        0xFFA6E3A1 to "M7 3h2v1h-2Z M7 4h2v1h-2Z M7 5h2v1h-2Z M7 6h2v1h-2Z M5 7h6v1h-6Z M7 8h2v1h-2Z M7 9h2v1h-2Z M7 10h2v1h-2Z M7 11h2v1h-2Z M4 12h1v1h-1Z M7 12h2v1h-2Z M11 12h1v1h-1Z M5 13h6v1h-6Z",
    )) }

    /** set-usage — 使用统计 */
    val SetUsage: ImageVector by lazy { build("pixel-set-usage", listOf(
        0xFFF9E2AF to "M10 9h3v1h-3Z M10 10h1v1h-1Z M12 10h1v1h-1Z M10 11h3v1h-3Z M11 12h1v1h-1Z",
        0xFF89B4FA to "M5 7h1v1h-1Z M4 8h3v1h-3Z M4 9h1v1h-1Z M6 9h1v1h-1Z M4 10h1v1h-1Z M6 10h1v1h-1Z M4 11h3v1h-3Z M5 12h1v1h-1Z",
        0xFFA6E3A1 to "M7 5h2v1h-2Z M7 6h1v1h-1Z M9 6h1v1h-1Z M7 7h1v1h-1Z M9 7h1v1h-1Z M7 8h1v1h-1Z M9 8h1v1h-1Z M7 9h1v1h-1Z M9 9h1v1h-1Z M7 10h1v1h-1Z M9 10h1v1h-1Z M7 11h3v1h-3Z M8 12h1v1h-1Z",
        0xFFF38BA8 to "M11 3h2v1h-2Z M6 4h3v1h-3Z M10 4h1v1h-1Z M4 5h2v1h-2Z M9 5h1v1h-1Z",
        0xFFCDD6F4 to "M3 12h2v1h-2Z M6 12h2v1h-2Z M9 12h2v1h-2Z M12 12h1v1h-1Z",
    )) }

    /** set-projects — 项目管理 */
    val SetProjects: ImageVector by lazy { build("pixel-set-projects", listOf(
        0xFFF38BA8 to "M7 4h2v1h-2Z M7 5h2v1h-2Z M7 8h2v1h-2Z M7 9h2v1h-2Z M7 12h2v1h-2Z",
        0xFFCDD6F4 to "M4 3h8v1h-8Z M3 4h1v1h-1Z M12 4h1v1h-1Z M3 5h1v1h-1Z M12 5h1v1h-1Z M4 6h8v1h-8Z M4 7h8v1h-8Z M3 8h1v1h-1Z M12 8h1v1h-1Z M3 9h1v1h-1Z M12 9h1v1h-1Z M4 10h8v1h-8Z M4 11h8v1h-8Z M3 12h2v1h-2Z M11 12h2v1h-2Z M4 13h8v1h-8Z",
    )) }

    /** set-archives — 归档 */
    val SetArchives: ImageVector by lazy { build("pixel-set-archives", listOf(
        0xFFA6E3A1 to "M4 3h8v1h-8Z M3 4h10v1h-10Z M3 5h10v1h-10Z M3 6h10v1h-10Z M3 7h1v1h-1Z M12 7h1v1h-1Z M3 8h1v1h-1Z M12 8h1v1h-1Z M3 9h1v1h-1Z M12 9h1v1h-1Z M3 10h1v1h-1Z M12 10h1v1h-1Z M3 11h1v1h-1Z M12 11h1v1h-1Z M3 12h1v1h-1Z M12 12h1v1h-1Z M3 13h10v1h-10Z",
        0xFFCDD6F4 to "M6 8h4v1h-4Z M6 9h1v1h-1Z M9 9h1v1h-1Z M6 10h4v1h-4Z",
    )) }

    /** browser-screenshot — 截图 */
    val BrowserScreenshot: ImageVector by lazy { build("pixel-browser-screenshot", listOf(
        0xFFF9E2AF to "M9 2h5v1h-5Z M9 3h5v1h-5Z M9 4h5v1h-5Z",
        0xFF89B4FA to "M6 3h3v1h-3Z M5 4h1v1h-1Z M3 5h10v1h-10Z M2 6h1v1h-1Z M7 6h2v1h-2Z M13 6h1v1h-1Z M2 7h1v1h-1Z M6 7h4v1h-4Z M13 7h1v1h-1Z M2 8h1v1h-1Z M5 8h6v1h-6Z M13 8h1v1h-1Z M2 9h1v1h-1Z M5 9h6v1h-6Z M13 9h1v1h-1Z M2 10h1v1h-1Z M6 10h4v1h-4Z M13 10h1v1h-1Z M2 11h1v1h-1Z M7 11h2v1h-2Z M13 11h1v1h-1Z M3 12h10v1h-10Z",
    )) }

    /** browser-record — 录屏 */
    val BrowserRecord: ImageVector by lazy { build("pixel-browser-record", listOf(
        0xFFA6E3A1 to "M3 5h8v1h-8Z M13 5h1v1h-1Z M2 6h2v1h-2Z M6 6h2v1h-2Z M10 6h5v1h-5Z M2 7h1v1h-1Z M5 7h4v1h-4Z M11 7h1v1h-1Z M14 7h1v1h-1Z M2 8h1v1h-1Z M5 8h4v1h-4Z M11 8h1v1h-1Z M14 8h1v1h-1Z M2 9h1v1h-1Z M5 9h4v1h-4Z M11 9h1v1h-1Z M14 9h1v1h-1Z M2 10h1v1h-1Z M6 10h2v1h-2Z M11 10h1v1h-1Z M14 10h1v1h-1Z M3 11h8v1h-8Z M12 11h3v1h-3Z",
        0xFFF38BA8 to "M3 3h2v1h-2Z M3 4h2v1h-2Z",
    )) }

    private fun build(name: String, paths: List<Pair<Long, String>>): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 16.dp, defaultHeight = 16.dp, viewportWidth = 16f, viewportHeight = 16f).apply {
            // Color(Long) 而非 Color(ULong)：ULong 是宽色域打包构造器，会把高 32 位当 colorSpace ID 解析，
            // 裸 0xAARRGGBB.toULong() 解出非法 ID 46 → drawPath 填色崩（eink 像素图标崩溃循环，2026-12-12）。
            for ((argb, d) in paths) addPath(pathData = addPathNodes(d), fill = SolidColor(Color(argb)))
        }.build()
}
