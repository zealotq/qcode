package com.qcode.zcode.ui.settings

import com.qcode.zcode.ui.Texts
import com.qcode.zcode.ui.Zh
import com.qcode.zcode.ui.icons.SketchIcon

/** 设置的分组（上游 `settings/settingsPageConfig.ts` 的 `SETTINGS_SECTION_GROUPS`）。 */
enum class SettingsGroup(val title: String) {
    Basics(Zh.SETTINGS_SIDEBAR_GROUP_BASICS),
    AgentCapabilities(Zh.SETTINGS_SIDEBAR_GROUP_AGENT_CAPABILITIES),
    DataAndStats(Zh.SETTINGS_SIDEBAR_GROUP_DATA_AND_STATS),
}

/**
 * 设置的分区，先后和分组照上游 `settings/settingsPageConfig.ts`（也就是 Mac 版设置页左栏的顺序）。
 * 去掉的只有用户明确说不做的：电脑控制、远程设备、键盘快捷键、分享管理，以及依附于远程设备的「数据同步」
 * （它是把本机配置推送到 SSH / WSL / Docker 远端设备，见 `docs/01` 的功能取舍）。
 * 多出来一个 Mac 版没有的「权限」：安卓平台自己的，照DSH 的「设置 → 权限设置」，所有带系统权限开关的项都放那里
 * （`docs/01` 第 9、38 条）。
 * 其余每一页都照 Mac 版做，只做手机版的布局适配；每一项都要后端真有、连得通才做（`docs/01` 第 36 条）。
 */
enum class SettingsSection(val key: String, val group: SettingsGroup, val title: String, val sketch: SketchIcon) {
    General("general", SettingsGroup.Basics, Zh.SETTINGS_SYSTEM_TITLE, SketchIcon.SetGeneral),
    Appearance("appearance", SettingsGroup.Basics, Zh.SETTINGS_APPEARANCE_TITLE, SketchIcon.SetAppearance),
    ModelProvider("modelProvider", SettingsGroup.Basics, Zh.SETTINGS_MODEL_PROVIDER_TITLE, SketchIcon.SetModel),
    Browser("browser", SettingsGroup.Basics, Zh.SETTINGS_BROWSER_TITLE, SketchIcon.SetBrowser),
    Permissions("permissions", SettingsGroup.Basics, Texts.PERMISSIONS, SketchIcon.SetPermissions),

    Personalization("personalization", SettingsGroup.AgentCapabilities, Zh.SETTINGS_PERSONALIZATION_TITLE, SketchIcon.SetPersonalization),
    AgentBehavior("agentBehavior", SettingsGroup.AgentCapabilities, Zh.SETTINGS_AGENT_BEHAVIOR_TITLE, SketchIcon.SetBehavior),
    Memory("memory", SettingsGroup.AgentCapabilities, Zh.SETTINGS_MEMORY, SketchIcon.SetMemory),
    Subagents("subagents", SettingsGroup.AgentCapabilities, Zh.SETTINGS_SUBAGENTS_TITLE, SketchIcon.SetSubagents),
    Plugin("plugin", SettingsGroup.AgentCapabilities, Zh.SETTINGS_PLUGINS_TITLE, SketchIcon.SetPlugin),
    Mcp("mcp", SettingsGroup.AgentCapabilities, Zh.SETTINGS_MCP_TITLE, SketchIcon.SetMcp),
    Skill("skill", SettingsGroup.AgentCapabilities, Zh.SETTINGS_SKILLS_TITLE, SketchIcon.SetSkill),
    Commands("commands", SettingsGroup.AgentCapabilities, Zh.SETTINGS_COMMANDS_TITLE, SketchIcon.SetCommands),
    Hooks("hooks", SettingsGroup.AgentCapabilities, Zh.SETTINGS_HOOKS_TITLE, SketchIcon.SetHooks),

    Usage("usage", SettingsGroup.DataAndStats, Zh.SETTINGS_USAGE_TITLE, SketchIcon.SetUsage),
    Projects("projects", SettingsGroup.DataAndStats, Zh.PROJECT_MANAGEMENT_NAV, SketchIcon.SetProjects),
    Archives("archives", SettingsGroup.DataAndStats, Zh.ARCHIVES_NAV, SketchIcon.SetArchives);

    companion object {
        /** 上游打开设置页落在上次看的分区，没有记录就是「常规」。认不出的值也回到「常规」。 */
        fun fromKey(key: String?): SettingsSection = entries.firstOrNull { it.key == key } ?: General
    }
}
