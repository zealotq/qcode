package com.qcode.zcode.ui.icons

import androidx.annotation.DrawableRes
import com.qcode.zcode.R

// 由 素材/scripts/install_icons.py 生成，不要手改：图标清单在 素材/gen/prompts.sh 的 ALL_ICONS，
// 改了就重新生成（gen-all.sh）、处理（process_icons.py）、安装（install_icons.py）。

/**
 * 手画风的图标：LibTV（Seedream 5.5）按文字生成、处理成贴纸的透明底图（见 `素材/`）。
 * 用在左侧 dock、项目列表页的三个标签页、设置的分区顶条、浏览器面板工具条（截图、录屏）上。界面里其它小图标还是线画的 ZIcons。
 * 每一项的名字就是图标 id 的驼峰写法，资源名是 sketch_<id>（三个密度档里各有一张同名的）。
 */
enum class SketchIcon(@DrawableRes val res: Int) {
    DockNewTask(R.drawable.sketch_dock_new_task),
    DockWorkflow(R.drawable.sketch_dock_workflow),
    DockMarket(R.drawable.sketch_dock_market),
    DockProjects(R.drawable.sketch_dock_projects),
    DockSettings(R.drawable.sketch_dock_settings),
    DockAccount(R.drawable.sketch_dock_account),
    TabChat(R.drawable.sketch_tab_chat),
    TabPreview(R.drawable.sketch_tab_preview),
    TabFiles(R.drawable.sketch_tab_files),
    SetGeneral(R.drawable.sketch_set_general),
    SetAppearance(R.drawable.sketch_set_appearance),
    SetModel(R.drawable.sketch_set_model),
    SetBrowser(R.drawable.sketch_set_browser),
    SetPermissions(R.drawable.sketch_set_permissions),
    SetPersonalization(R.drawable.sketch_set_personalization),
    SetBehavior(R.drawable.sketch_set_behavior),
    SetMemory(R.drawable.sketch_set_memory),
    SetSubagents(R.drawable.sketch_set_subagents),
    SetPlugin(R.drawable.sketch_set_plugin),
    SetMcp(R.drawable.sketch_set_mcp),
    SetSkill(R.drawable.sketch_set_skill),
    SetCommands(R.drawable.sketch_set_commands),
    SetHooks(R.drawable.sketch_set_hooks),
    SetUsage(R.drawable.sketch_set_usage),
    SetProjects(R.drawable.sketch_set_projects),
    SetArchives(R.drawable.sketch_set_archives),
    BrowserScreenshot(R.drawable.sketch_browser_screenshot),
    BrowserRecord(R.drawable.sketch_browser_record),
}
