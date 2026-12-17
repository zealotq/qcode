package com.qcode.zcode.data

import com.qcode.zcode.rpc.RpcClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * 智能体能力配置的服务（C 档拆分的第三个 service，方案见 outputs/q-zcode-C档-Kotlin侧模块拆分方案-20261209.md）。
 * 聚合「配置智能体本身能干什么」的七个频道：子智能体、技能、命令、外部导入、MCP 服务器、钩子、项目记忆。
 * 这些都是设置页在管的东西，跟一次具体对话无关（那些在 [ZCodeAgentService]）。
 */
class ZCodeCapabilityService(private val rpc: RpcClient) {

    // ── 子智能体设置（上游 ISubagentsService）──────────────────────────────
    // 用户级的是 ~/.zcode/agents/<名字>.md，项目级的是 <工作区>/.zcode/agents/<名字>.md；启用状态和模型覆盖记在 v2/agents-state.json。

    /** 输入框里 @ 出来的子智能体清单。返回 `{ agents }`。 */
    suspend fun listSubagents(workspacePath: String): List<JsonObject> =
        (rpc.call(Channels.Subagents, "list", jsonObj("workspacePath" to workspacePath)) as? JsonObject)?.objects("agents") ?: emptyList()

    /**
     * 设置页要的完整列表。用户页只看用户级的（[userOnly] 为 true，带 `settingsUserOnly`），项目页看那个项目的全部。
     * 返回 `{ agents, userAgents, pluginAgents, capability: { userScopeAvailable }, diagnostics }`；内置的 general-purpose 和 Explore 总在。
     */
    suspend fun listSubagentSettings(workspacePath: String, userOnly: Boolean): JsonObject =
        (rpc.call(
            Channels.Subagents,
            "list",
            jsonObj("workspacePath" to workspacePath, "provider" to "zcode", "mode" to if (userOnly) "settingsUserOnly" else "allRuntimeScopes"),
        ) as? JsonObject) ?: jsonObj()

    /** 新建一个子智能体。[scope] 是 user 或 workspace；项目级的要带项目的目录。返回 `{ agent }`。 */
    suspend fun createSubagent(config: JsonObject, scope: String, workspacePath: String?): JsonObject =
        (rpc.call(Channels.Subagents, "createAgent", jsonObj("config" to config, "provider" to "zcode", "scope" to scope, "workspacePath" to workspacePath)) as? JsonObject)
            ?: jsonObj()

    /** 保存对一个子智能体的修改。[oldFilePath] 是它现在的文件。 */
    suspend fun updateSubagent(agentId: String, config: JsonObject, oldFilePath: String, scope: String, workspacePath: String?): JsonObject =
        (rpc.call(
            Channels.Subagents,
            "updateAgent",
            jsonObj("agentId" to agentId, "config" to config, "oldFilePath" to oldFilePath, "provider" to "zcode", "scope" to scope, "workspacePath" to workspacePath),
        ) as? JsonObject) ?: jsonObj()

    suspend fun deleteSubagent(agentId: String, filePath: String) {
        rpc.call(Channels.Subagents, "deleteAgent", jsonObj("agentId" to agentId, "filePath" to filePath))
    }

    suspend fun setSubagentEnabled(agentId: String, enabled: Boolean) {
        rpc.call(Channels.Subagents, "setEnabled", jsonObj("agentId" to agentId, "enabled" to enabled))
    }

    /** 给内置的子智能体（general-purpose、Explore）单独指定模型和推理档位；[modelSelection] 为空表示跟随默认。 */
    suspend fun setBuiltInSubagentModelOverride(agentName: String, modelSelection: JsonObject?) {
        rpc.call(Channels.Subagents, "setBuiltInModelOverride", jsonObj("agentName" to agentName, "modelSelection" to modelSelection))
    }

    /** 插件带来的子智能体只能改模型和推理档位。 */
    suspend fun setPluginSubagentModelOverride(agentId: String, modelSelection: JsonObject?) {
        rpc.call(Channels.Subagents, "setPluginAgentModelOverride", jsonObj("agentId" to agentId, "modelSelection" to modelSelection))
    }

    // ── 技能（上游 ISkillsService）──────────────────────────────────────────
    // 用户级技能在 ~/.zcode/skills，工作区级在 <工作区>/.zcode/skills，另有启用着的插件自带的。

    /** 一个工作区能看到的技能：`{ skills: SkillSummary[], capability: { userScopeAvailable }, diagnostics }`。[workspacePath] 是工作区目录。 */
    suspend fun listSkills(workspacePath: String?): JsonObject =
        (rpc.call(Channels.Skills, "list", jsonObj("workspacePath" to workspacePath, "provider" to "glm")) as? JsonObject) ?: jsonObj()

    /** 启用或停用一个技能。写的是 `~/.zcode/cli/config.json` 里按 SKILL.md 路径记的开关；插件自带的技能不能单独停。 */
    suspend fun setSkillEnabled(workspacePath: String?, skillId: String, scope: String?, enabled: Boolean) {
        rpc.call(Channels.Skills, "setEnabled", jsonObj("workspacePath" to workspacePath, "provider" to "glm", "scope" to scope, "skillId" to skillId, "enabled" to enabled))
    }

    /** 从磁盘上删掉一个技能目录（插件自带的会被拒）。 */
    suspend fun deleteSkill(workspacePath: String?, skillId: String) {
        rpc.call(Channels.Skills, "deleteSkill", jsonObj("workspacePath" to workspacePath, "skillId" to skillId))
    }

    // ── 命令（上游 ICommandsService）────────────────────────────────────────
    // 用户级命令是 ~/.zcode/commands/<名字>.md，项目级是 <工作区>/.zcode/commands/<名字>.md。

    /** 一个作用域能用的命令：`{ commands, userCommands, pluginCommands, capability }`。用户作用域不传目录（上游的规矩）。 */
    suspend fun listCommands(workspacePath: String?): JsonObject =
        (rpc.call(Channels.Commands, "list", jsonObj("workspacePath" to workspacePath, "agentSource" to "zcodeAgent")) as? JsonObject) ?: jsonObj()

    /** 新建一个命令文件。[config] 是 `{ name, prompt, description?, argumentHint? }`；[storageLevel] 是 user 或 project。 */
    suspend fun writeCommandFile(config: JsonObject, storageLevel: String, workspacePath: String?): JsonObject =
        (rpc.call(
            Channels.Commands,
            "writeCommandFile",
            jsonObj("config" to config, "agentSource" to "zcodeAgent", "storageLevel" to storageLevel, "workspacePath" to workspacePath),
        ) as? JsonObject) ?: jsonObj()

    /** 改一个命令文件（改名时 [oldFilePath] 是原来的文件）。 */
    suspend fun updateCommandFile(commandId: String, oldFilePath: String, config: JsonObject, storageLevel: String, workspacePath: String?): JsonObject =
        (rpc.call(
            Channels.Commands,
            "updateCommandFile",
            jsonObj("agentSource" to "zcodeAgent", "commandId" to commandId, "config" to config, "oldFilePath" to oldFilePath, "storageLevel" to storageLevel, "workspacePath" to workspacePath),
        ) as? JsonObject) ?: jsonObj()

    suspend fun deleteCommandFile(commandId: String, filePath: String) {
        rpc.call(Channels.Commands, "deleteCommandFile", jsonObj("agentSource" to "zcodeAgent", "commandId" to commandId, "filePath" to filePath))
    }

    /** 启用或停用一个命令。开关记在 `~/.zcode/cli/config.json` 里（按文件路径）。 */
    suspend fun setCommandEnabled(commandId: String, filePath: String, enabled: Boolean) {
        rpc.call(Channels.Commands, "setCommandEnabled", jsonObj("agentSource" to "zcodeAgent", "commandId" to commandId, "filePath" to filePath, "enabled" to enabled))
    }

    // ── 从外部 Agent 导入（上游 ISettingsSyncService）──────────────────────
    // 扫描这台设备上别的 AI 工具的配置目录（Claude Code、Codex、OpenCode…），把它们已有的技能 / 命令 / MCP 服务器复制过来。

    /** 扫描有哪些可导入的：`{ agents: [{ agent, discovered, categories: [{ category, sourceRoots: [{ scope, path, skills | commands | mcpServers }] }] }] }`。 */
    suspend fun settingsSyncDetect(workspacePath: String?, category: String): JsonObject =
        (rpc.call(Channels.SettingsSync, "detect", jsonObj("workspacePath" to workspacePath, "categories" to listOf(category), "intent" to "manualImport")) as? JsonObject)
            ?: jsonObj()

    /** 导入选中的那些。返回 `{ successCount, skippedCount, failedCount, taskResults }`。 */
    suspend fun settingsSyncImport(workspacePath: String?, selections: List<JsonObject>): JsonObject =
        (rpc.call(Channels.SettingsSync, "importSelected", jsonObj("workspacePath" to workspacePath, "selections" to selections)) as? JsonObject) ?: jsonObj()

    // ── MCP 服务器（上游 IMcpSyncService）──────────────────────────────────
    // 用户级的记在 ~/.zcode/cli/config.json 的 mcp.servers，工作区级的在 <工作区>/.zcode/config.json；智能体会盯着这些文件，改完就重连。

    /** 用户级和工作区级的 MCP 服务器目录：`{ servers: [{ source, scope, name, config, enabled, projectPath?, location?, file? }] }`。 */
    suspend fun loadMcpServers(workspacePath: String?): JsonObject =
        (rpc.call(Channels.McpSync, "loadMcpFromUserDirectory", jsonObj("workspacePath" to workspacePath)) as? JsonObject) ?: jsonObj()

    /**
     * 问智能体每个服务器的连接状态：`{ statuses: { <名字>: { status, transport, toolCount, updatedAt, error?, failureKind?, authorization? } } }`。
     * [connect] 为 true 会真的去连一遍；false 只看运行态的快照。
     */
    suspend fun mcpServerStatuses(workspacePath: String, connect: Boolean): JsonObject =
        (rpc.call(Channels.McpSync, "listWorkspaceMcpServerStatuses", jsonObj("workspacePath" to workspacePath, "mode" to if (connect) "connect" else "status")) as? JsonObject)
            ?: jsonObj()

    /**
     * 写一条服务器记录：[action] 是 upsert（新建或覆盖，带 [config]）、delete、set-enabled（带 [enabled]）。
     * 用户级的不带 [projectPath]；[location] 是这条记录原来在哪个文件里（从 `.agents/mcp.json` 读来的启停要写回原处）。
     */
    suspend fun saveMcpServer(action: String, name: String, config: JsonObject?, projectPath: String?, enabled: Boolean? = null, location: JsonObject? = null) {
        rpc.call(
            Channels.McpSync,
            "saveMcpToUserDirectory",
            jsonObj("action" to action, "source" to "zcodeagentmcp", "name" to name, "config" to config, "projectPath" to projectPath, "enabled" to enabled, "location" to location),
        )
    }

    /** 信任（或撤销信任）工作区里的一个 MCP 服务器。信任不会启用它，只在新建或重启会话时生效。 */
    suspend fun setMcpWorkspaceTrust(workspacePath: String, serverName: String, declarationDigest: String, trusted: Boolean): JsonObject? =
        (rpc.call(
            Channels.McpSync,
            "setWorkspaceMcpTrust",
            jsonObj("workspacePath" to workspacePath, "serverName" to serverName, "declarationDigest" to declarationDigest, "trusted" to trusted),
        ) as? JsonObject)

    // ── 钩子（上游 IHooksService）──────────────────────────────────────────
    // 用户级钩子在 ~/.zcode/cli/config.json 的 hooks 里，项目级在 <工作区>/.zcode/config.json（要先信任才执行）。

    /** 一个作用域里的钩子：`{ hooks: Hook[], hooksEnabled, workspaceHookSnapshot?, trustStoreCorrupt? }`。[scope] 传 "user" 只看用户级的。 */
    suspend fun loadHooks(workspacePath: String, scope: String?): JsonObject =
        (rpc.call(Channels.Hooks, "loadHooks", jsonObj("workspacePath" to workspacePath, "scope" to scope)) as? JsonObject) ?: jsonObj()

    /** 整份保存一个作用域里的钩子（新建、编辑、删除、启停、导入都是改完整列表再保存）。 */
    suspend fun saveHooks(workspacePath: String, scope: String?, hooks: List<JsonObject>) {
        rpc.call(Channels.Hooks, "saveHooks", jsonObj("workspacePath" to workspacePath, "scope" to scope, "hooks" to hooks))
    }

    /** 信任一个项目级的钩子（不经过会话里的审核流程）。 */
    suspend fun grantWorkspaceHookTrust(workspacePath: String, workspaceIdentity: String?, bundleDigest: String, hookDeclarationDigest: String): JsonObject? =
        (rpc.call(
            Channels.Hooks,
            "grantWorkspaceHookTrust",
            jsonObj("workspacePath" to workspacePath, "workspaceIdentity" to workspaceIdentity, "bundleDigest" to bundleDigest, "hookDeclarationDigest" to hookDeclarationDigest),
        ) as? JsonObject)

    // ── 项目记忆（上游 IMemoryService）─────────────────────────────────────
    // 记忆文件在 <工作区>/.zcode/memories/；这条只读清单，编辑走会话。

    /** 当前项目已保存的记忆清单。 */
    suspend fun listProjectMemories(): List<JsonObject> =
        (rpc.call(Channels.Memory, "listProjectMemories") as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
}
