package com.qcode.zcode.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.qcode.zcode.ui.icons.SketchIcon
import com.qcode.zcode.ui.icons.OmarchyIcons
import com.qcode.zcode.ui.icons.PixelIcons
import com.qcode.zcode.ui.icons.ZIcons
import com.qcode.zcode.ui.theme.LocalSkin
import com.qcode.zcode.ui.theme.LocalZCodeColors
import com.qcode.zcode.ui.theme.Skin
import com.qcode.zcode.ui.theme.ZCodeColors

/**
 * 图标（原厂皮肤，2026-12-07 起）：改用 ZCode 桌面版自带的 Lucide 线性图标（ZIcons），
 * 不再是 LibTV 生成的手画贴纸。保留 [SketchIcon] 参数类型是为了不动 29 个调用点；
 * 颜色跟随 Material 的 LocalContentColor，与原生界面一致。
 *
 * 本地皮肤（2026-12-09）：[LocalSkin] 不是 [Skin.Zai] 时，28 个图标换成 [OmarchyIcons] 的几何单色矢量，
 * 单色图标按语义从 [ZCodeColors] 取色（tint，换主题自动变色），多色图标保持硬编码色。
 *
 * [Skin.Eink]（2026-12-12）：换 [PixelIcons] 的 16×16 网格像素图标——向 omarchy 官方品牌的
 * 矩形网格平涂像素字靠拢（启动器图标同一套语言，tools/make-pixel-icon.py / gen-pixel-icons.py）。
 * 图标自带 omarchy 色板，不吃 tint。
 * [Skin.Terminal]（2026-12-15）：同吃像素图标——Terminal 的色板就是 Catppuccin Mocha
 * （#11111B 底 / #F9E2AF / #89B4FA），与图标自带色正好同palette。
 */
@Composable
fun SketchImage(icon: SketchIcon, size: Dp, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val colors = LocalZCodeColors.current
    val skin = LocalSkin.current
    val local = skin != Skin.Zai
    val vector = when {
        skin == Skin.Eink || skin == Skin.Terminal -> pixelVector(icon)
        local -> omarchyVector(icon)
        else -> zcodeVector(icon)
    }
    val tint = if (local && skin != Skin.Eink && skin != Skin.Terminal) omarchyTint(icon, colors) ?: Color.Unspecified else Color.Unspecified
    Icon(imageVector = vector, contentDescription = contentDescription, modifier = modifier.size(size), tint = tint)
}

/**
 * 本地皮肤下单色图标的语义色（跟随 [ZCodeColors]，换主题自动变色）。
 * 多色图标（外观/插件/技能/命令/使用统计/项目管理/归档/截图/录屏/工作流/个性化/行为/子智能体/MCP）
 * 返回 null，保持 [OmarchyIcons] 里的硬编码色。Eink/Terminal 不走这里——它们吃 [PixelIcons] 的彩色像素图标。
 */
private fun omarchyTint(icon: SketchIcon, colors: ZCodeColors): Color? = when (icon) {
    SketchIcon.DockNewTask -> colors.accentForeground
    SketchIcon.DockMarket -> colors.accentForeground
    SketchIcon.DockSettings -> colors.accentForeground
    SketchIcon.DockProjects -> colors.success
    SketchIcon.DockAccount -> colors.iconPurple
    SketchIcon.TabChat -> colors.iconBlue
    SketchIcon.TabPreview -> colors.accentForeground
    SketchIcon.TabFiles -> colors.success
    SketchIcon.SetGeneral -> colors.accentForeground
    SketchIcon.SetModel -> colors.iconBlue
    SketchIcon.SetBrowser -> colors.success
    SketchIcon.SetPermissions -> colors.destructiveSurfaceForeground
    SketchIcon.SetMemory -> colors.success
    SketchIcon.SetHooks -> colors.success
    else -> null
}

private fun pixelVector(icon: SketchIcon) = when (icon) {
    SketchIcon.DockNewTask -> PixelIcons.DockNewTask
    SketchIcon.DockWorkflow -> PixelIcons.DockWorkflow
    SketchIcon.DockMarket -> PixelIcons.DockMarket
    SketchIcon.DockProjects -> PixelIcons.DockProjects
    SketchIcon.DockSettings -> PixelIcons.DockSettings
    SketchIcon.DockAccount -> PixelIcons.DockAccount
    SketchIcon.TabChat -> PixelIcons.TabChat
    SketchIcon.TabPreview -> PixelIcons.TabPreview
    SketchIcon.TabFiles -> PixelIcons.TabFiles
    SketchIcon.SetGeneral -> PixelIcons.SetGeneral
    SketchIcon.SetAppearance -> PixelIcons.SetAppearance
    SketchIcon.SetModel -> PixelIcons.SetModel
    SketchIcon.SetBrowser -> PixelIcons.SetBrowser
    SketchIcon.SetPermissions -> PixelIcons.SetPermissions
    SketchIcon.SetPersonalization -> PixelIcons.SetPersonalization
    SketchIcon.SetBehavior -> PixelIcons.SetBehavior
    SketchIcon.SetMemory -> PixelIcons.SetMemory
    SketchIcon.SetSubagents -> PixelIcons.SetSubagents
    SketchIcon.SetPlugin -> PixelIcons.SetPlugin
    SketchIcon.SetMcp -> PixelIcons.SetMcp
    SketchIcon.SetSkill -> PixelIcons.SetSkill
    SketchIcon.SetCommands -> PixelIcons.SetCommands
    SketchIcon.SetHooks -> PixelIcons.SetHooks
    SketchIcon.SetUsage -> PixelIcons.SetUsage
    SketchIcon.SetProjects -> PixelIcons.SetProjects
    SketchIcon.SetArchives -> PixelIcons.SetArchives
    SketchIcon.BrowserScreenshot -> PixelIcons.BrowserScreenshot
    SketchIcon.BrowserRecord -> PixelIcons.BrowserRecord
}

private fun zcodeVector(icon: SketchIcon) = when (icon) {
    SketchIcon.DockNewTask -> ZIcons.Plus
    SketchIcon.DockWorkflow -> ZIcons.Workflow
    SketchIcon.DockMarket -> ZIcons.Store
    SketchIcon.DockProjects -> ZIcons.FolderOpen
    SketchIcon.DockSettings -> ZIcons.Settings2
    SketchIcon.DockAccount -> ZIcons.CircleUserRound
    SketchIcon.TabChat -> ZIcons.MessagesSquare
    SketchIcon.TabPreview -> ZIcons.Eye
    SketchIcon.TabFiles -> ZIcons.FileText
    SketchIcon.SetGeneral -> ZIcons.Settings
    SketchIcon.SetAppearance -> ZIcons.Palette
    SketchIcon.SetModel -> ZIcons.Bot
    SketchIcon.SetBrowser -> ZIcons.Globe
    SketchIcon.SetPermissions -> ZIcons.ShieldCheck
    SketchIcon.SetPersonalization -> ZIcons.SlidersHorizontal
    SketchIcon.SetBehavior -> ZIcons.Workflow
    SketchIcon.SetMemory -> ZIcons.Brain
    SketchIcon.SetSubagents -> ZIcons.Blocks
    SketchIcon.SetPlugin -> ZIcons.Puzzle
    SketchIcon.SetMcp -> ZIcons.Plug
    SketchIcon.SetSkill -> ZIcons.Sparkles
    SketchIcon.SetCommands -> ZIcons.Terminal
    SketchIcon.SetHooks -> ZIcons.GitBranch
    SketchIcon.SetUsage -> ZIcons.BarChart3
    SketchIcon.SetProjects -> ZIcons.FolderOpen
    SketchIcon.SetArchives -> ZIcons.Archive
    SketchIcon.BrowserScreenshot -> ZIcons.Camera
    SketchIcon.BrowserRecord -> ZIcons.CircleDot
}

private fun omarchyVector(icon: SketchIcon) = when (icon) {
    SketchIcon.DockNewTask -> OmarchyIcons.DockNewTask
    SketchIcon.DockWorkflow -> OmarchyIcons.DockWorkflow
    SketchIcon.DockMarket -> OmarchyIcons.DockMarket
    SketchIcon.DockProjects -> OmarchyIcons.DockProjects
    SketchIcon.DockSettings -> OmarchyIcons.DockSettings
    SketchIcon.DockAccount -> OmarchyIcons.DockAccount
    SketchIcon.TabChat -> OmarchyIcons.TabChat
    SketchIcon.TabPreview -> OmarchyIcons.TabPreview
    SketchIcon.TabFiles -> OmarchyIcons.TabFiles
    SketchIcon.SetGeneral -> OmarchyIcons.SetGeneral
    SketchIcon.SetAppearance -> OmarchyIcons.SetAppearance
    SketchIcon.SetModel -> OmarchyIcons.SetModel
    SketchIcon.SetBrowser -> OmarchyIcons.SetBrowser
    SketchIcon.SetPermissions -> OmarchyIcons.SetPermissions
    SketchIcon.SetPersonalization -> OmarchyIcons.SetPersonalization
    SketchIcon.SetBehavior -> OmarchyIcons.SetBehavior
    SketchIcon.SetMemory -> OmarchyIcons.SetMemory
    SketchIcon.SetSubagents -> OmarchyIcons.SetSubagents
    SketchIcon.SetPlugin -> OmarchyIcons.SetPlugin
    SketchIcon.SetMcp -> OmarchyIcons.SetMcp
    SketchIcon.SetSkill -> OmarchyIcons.SetSkill
    SketchIcon.SetCommands -> OmarchyIcons.SetCommands
    SketchIcon.SetHooks -> OmarchyIcons.SetHooks
    SketchIcon.SetUsage -> OmarchyIcons.SetUsage
    SketchIcon.SetProjects -> OmarchyIcons.SetProjects
    SketchIcon.SetArchives -> OmarchyIcons.SetArchives
    SketchIcon.BrowserScreenshot -> OmarchyIcons.BrowserScreenshot
    SketchIcon.BrowserRecord -> OmarchyIcons.BrowserRecord
}