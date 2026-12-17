package com.qcode.zcode.data

import com.qcode.zcode.rpc.RpcClient
import kotlinx.serialization.json.JsonObject

/**
 * 插件管理的服务（C 档拆分的第五个 service，方案见 outputs/q-zcode-C档-Kotlin侧模块拆分方案-20261209.md）。
 * 上游 IPluginManagementService。事实源在智能体那边（~/.zcode/cli/plugins/ 下的缓存和 installed_plugins.json），服务端只是转发。
 * 装了、卸了、启停了都只对新会话生效：一个会话的插件集在它创建时就定下来了。
 */
class ZCodePluginService(private val rpc: RpcClient) {

    /** 一个作用域里的插件（已装的 + 内置的）：`{ plugins: ZCodePluginInfo[], diagnostics }`。[configScope] 是 user 或 workspace。 */
    suspend fun listPlugins(workspacePath: String, configScope: String = "user"): JsonObject =
        (rpc.call(Channels.PluginManagement, "listPlugins", jsonObj("workspacePath" to workspacePath, "configScope" to configScope)) as? JsonObject) ?: jsonObj()

    /** 插件总览：`{ marketplaces, availablePlugins, installedPlugins, restorableBuiltins, diagnostics, capability }`——市场目录。 */
    suspend fun pluginsOverview(workspacePath: String, configScope: String = "user"): JsonObject =
        (rpc.call(Channels.PluginManagement, "getPluginsOverview", jsonObj("workspacePath" to workspacePath, "configScope" to configScope)) as? JsonObject) ?: jsonObj()

    suspend fun setPluginEnabled(workspacePath: String, pluginId: String, enabled: Boolean, scope: String) {
        rpc.call(Channels.PluginManagement, "setPluginEnabled", jsonObj("workspacePath" to workspacePath, "pluginId" to pluginId, "enabled" to enabled, "scope" to scope))
    }

    /** 从市场装一个插件，连它依赖的插件一起装。返回 `{ installedPlugins, dependencyClosure, diagnostics }`。 */
    suspend fun installPlugin(workspacePath: String, pluginName: String, marketplace: String, scope: String): JsonObject =
        (rpc.call(
            Channels.PluginManagement,
            "installPlugin",
            jsonObj("workspacePath" to workspacePath, "pluginName" to pluginName, "marketplace" to marketplace, "scope" to scope),
        ) as? JsonObject) ?: jsonObj()

    /** 卸载一个插件。[removeCache] 为 true 时连下载的缓存一起删。 */
    suspend fun uninstallPlugin(workspacePath: String, pluginId: String, removeCache: Boolean): JsonObject =
        (rpc.call(Channels.PluginManagement, "uninstallPlugin", jsonObj("workspacePath" to workspacePath, "pluginId" to pluginId, "removeCache" to removeCache)) as? JsonObject)
            ?: jsonObj()

    /** 把一个已装的插件更新到市场里的最新版。 */
    suspend fun updatePlugin(workspacePath: String, pluginId: String): JsonObject =
        (rpc.call(Channels.PluginManagement, "updatePlugin", jsonObj("workspacePath" to workspacePath, "pluginId" to pluginId)) as? JsonObject) ?: jsonObj()

    /** 恢复一个被卸掉（抑制掉）的内置插件。返回 `{ pluginId, diagnostics }`。 */
    suspend fun restoreBuiltinPlugin(workspacePath: String, pluginId: String): JsonObject =
        (rpc.call(Channels.PluginManagement, "restoreBuiltinPlugin", jsonObj("workspacePath" to workspacePath, "pluginId" to pluginId)) as? JsonObject) ?: jsonObj()

    /** 信任项目目录里声明的插件（信任之前智能体强制停用它）。返回 `{ accepted, reasonCode? }`。 */
    suspend fun setWorkspacePluginTrust(workspacePath: String, pluginRoot: String, declarationDigest: String): JsonObject =
        (rpc.call(
            Channels.PluginManagement,
            "setWorkspacePluginTrust",
            jsonObj("workspacePath" to workspacePath, "pluginRoot" to pluginRoot, "declarationDigest" to declarationDigest, "trusted" to true),
        ) as? JsonObject) ?: jsonObj()

    /** 保存一个插件的配置。[options] 是这次改了的键；[clearOptionKeys] 是要清掉、恢复继承的键。 */
    suspend fun configurePlugin(workspacePath: String, pluginId: String, options: JsonObject, scope: String, clearOptionKeys: List<String>): JsonObject =
        (rpc.call(
            Channels.PluginManagement,
            "configurePlugin",
            jsonObj("workspacePath" to workspacePath, "pluginId" to pluginId, "options" to options, "scope" to scope, "clearOptionKeys" to clearOptionKeys.takeIf { it.isNotEmpty() }),
        ) as? JsonObject) ?: jsonObj()

    /** 把一个插件在工作区里的配置恢复成用户级的默认。 */
    suspend fun resetPluginConfig(workspacePath: String, pluginId: String, scope: String): JsonObject =
        (rpc.call(Channels.PluginManagement, "resetPluginConfig", jsonObj("workspacePath" to workspacePath, "pluginId" to pluginId, "scope" to scope)) as? JsonObject) ?: jsonObj()

    /** 添加一个市场源：GitHub 仓库、Git 地址、zip 的地址。返回新的市场列表。 */
    suspend fun addPluginMarketplace(workspacePath: String, source: String): JsonObject =
        (rpc.call(Channels.PluginManagement, "addPluginMarketplace", jsonObj("workspacePath" to workspacePath, "source" to source)) as? JsonObject) ?: jsonObj()

    suspend fun removePluginMarketplace(workspacePath: String, marketplace: String): JsonObject =
        (rpc.call(Channels.PluginManagement, "removePluginMarketplace", jsonObj("workspacePath" to workspacePath, "marketplace" to marketplace)) as? JsonObject) ?: jsonObj()

    /** 重新拉市场的目录。[marketplace] 为 null 是全部市场。 */
    suspend fun updatePluginMarketplace(workspacePath: String, marketplace: String?): JsonObject =
        (rpc.call(Channels.PluginManagement, "updatePluginMarketplace", jsonObj("workspacePath" to workspacePath, "marketplace" to marketplace)) as? JsonObject) ?: jsonObj()

    /** 还没装的插件带哪些组件（MCP、技能、命令、子智能体、钩子）：`{ components, diagnostics?, metadata? }`。 */
    suspend fun describePlugin(workspacePath: String, pluginName: String, marketplace: String): JsonObject =
        (rpc.call(Channels.PluginManagement, "describePlugin", jsonObj("workspacePath" to workspacePath, "pluginName" to pluginName, "marketplace" to marketplace)) as? JsonObject)
            ?: jsonObj()
}
