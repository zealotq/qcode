package com.qcode.zcode.data

import com.qcode.zcode.rpc.RpcClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import java.util.UUID

/** 服务名（频道名），取自 ZCode 的 `packages/shared/src/channels.ts`（ServiceChannels）。 */
object Channels {
    const val File = "file"
    const val Setting = "setting"
    const val OAuth = "oauth"
    const val ZCodeTask = "zcode-task"
    const val ZCodeAgent = "zcode-agent"
    const val ZCodeSession = "zcode-session"
    const val Project = "project"
    const val ProviderSettings = "provider-settings"
    const val ModelSelection = "model-selection"
    const val UsageStats = "usage-stats"
    const val Subagents = "subagents"
    const val Broadcast = "broadcast"
    const val Bots = "bots"
    const val CodingPlanSubscription = "coding-plan-subscription"
    const val Memory = "memory"
    const val OnboardingRecord = "onboarding-record"
    const val PluginManagement = "plugin-management"
    const val Skills = "skills"
    const val Commands = "commands"
    const val Hooks = "hooks"
    const val McpSync = "mcp-sync"
    const val SettingsSync = "settings-sync"
    const val ClientScenes = "client-scenes"
    const val ClientConfig = "client-config"
}

/** 会话命令的信封（V4 command envelope，见 `packages/shared/src/zcode-protocol-v4/command.ts`）。 */
object V4Commands {
    fun envelope(
        clientId: String,
        type: String,
        payload: JsonObject,
        sessionId: JsonElement? = JsonNull,
        baseRevision: Long? = null,
        baseLogEpoch: String? = null,
    ): JsonObject = jsonObj(
        "commandId" to UUID.randomUUID().toString(),
        "clientId" to clientId,
        "sessionId" to sessionId,
        "baseRevision" to baseRevision,
        "baseLogEpoch" to baseLogEpoch,
        "type" to type,
        "payload" to payload,
        "issuedAt" to System.currentTimeMillis(),
    )
}

/**
 * ZCode 服务端各个服务的调用封装。每个函数对应一个官方界面也在用的服务方法，
 * 参数和返回值保持 ZCode 的 JSON 形状。按功能逐步补充。
 *
 * C 档拆分（2026-12-09）：会话/任务/智能体运行时拆到 [ZCodeAgentService]（`services.agent`），
 * 这里保留旧的 fun 委托过去（兼容期），调用方逐步从 `services.xxx()` 改成 `services.agent.xxx()`。
 */
class ZCodeServices(val rpc: RpcClient, private val appVersion: String) : PluginUiApi {
    /** 标识这一端发出的命令；同一次连接内不变。一条连接上只能握手一次，重复握手（或者换个身份再握）会被服务端以 `fault.connection.clientChanged` 拒掉。 */
    val clientId: String = "qcode-" + UUID.randomUUID()

    /** 会话 / 任务 / 智能体运行时的服务（C 档拆分的第一个 service）。握手状态和 clientId 跟着它走。 */
    val agent = ZCodeAgentService(rpc, appVersion, clientId)

    /** 模型供应商 / 登录 / 模型选择的服务（C 档拆分的第二个 service）。 */
    val provider = ZCodeProviderService(rpc)

    /** 智能体能力配置的服务：子智能体 / 技能 / 命令 / 外部导入 / MCP / 钩子 / 项目记忆（C 档拆分的第三个 service）。 */
    val capability = ZCodeCapabilityService(rpc)

    /** 全局设置与状态的服务：设置 / 用量统计 / 广播 / 引导记录 / 客户端配置（C 档拆分的第四个 service）。 */
    val settings = ZCodeSettingsService(rpc)

    /** 插件管理的服务（C 档拆分的第五个 service）。 */
    val plugin = ZCodePluginService(rpc)

    /** 项目与文件的服务：项目树 / 项目增删改 / 文件面板（C 档拆分的第六个 service）。 */
    val project = ZCodeProjectService(rpc)

    /** 这条连接上握手是否已经完成（委托给 [agent]）。 */
    val handshaked: Boolean
        get() = agent.handshaked

    /** 握手里服务端宣告的能力（`hello.capabilities`）；握手之前为空（委托给 [agent]）。 */
    val capabilities: JsonObject
        get() = agent.capabilities

    /** 服务端的 hello；握手之前为空对象（委托给 [agent]）。 */
    val hello: JsonObject
        get() = agent.hello

    // 门面其余部分不再自带函数（C 档拆分后都搬进了六个 service），这里只留「功能面 → service」的小节索引。

    // ── 握手 ────────────────────────────────────────────────────────────────
    // 握手状态与服务端能力 → [agent]：handshaked / capabilities / hello 三个委托 getter（上面）。
    // 握手必须在订阅会话之前完成；重复握手（或换身份再握）被服务端以 fault.connection.clientChanged 拒掉。

    // ── 会话（V4 conversation）────────────────────────────────────────────────
    // 命令信封 → [agent].envelope（下面这个委托是门面仅存的会话函数）。

    fun envelope(type: String, payload: JsonObject, sessionId: String? = null, baseRevision: Long? = null, baseLogEpoch: String? = null): JsonObject =
        agent.envelope(type, payload, sessionId, baseRevision, baseLogEpoch)

    // ── 任务与项目 ──────────────────────────────────────────────────────────
    // 整个项目树 / 添加项目（打开文件夹）/ 项目增删改 → [project]（项目树 / 文件面板）。
    // 永久删除已归档会话的预检 / 标记已读·未读 → [agent]（会话侧）。

    // ── 模型 ────────────────────────────────────────────────────────────────
    // 可选模型目录（输入框模型列表的唯一来源）→ [provider]。
    // 应用用量（本地 SQLite 统计）/ 个人·团队套餐用量 → [settings]（用量统计区）。

    // ── 历史分页与任务实时状态 ──────────────────────────────────────────────
    // 工作区任务实时状态订阅（谁在运行、谁在等确认；existing-only 只观察已跑起来的）→ [agent]。

    // ── 某一轮的文件改动 / 输入框要用的目录 ────────────────────────────────────
    // 某一轮的文件改动 → [agent]（会话 topic 区）。输入框要用的目录（附件 / 文件面板）→ [project]。

    // ── 插件界面（MCP Apps 的宿主这一侧，上游 zcodeAgentService 的 mcp/ui* 方法）─────────────
    // 这一组都打到持有这个会话的智能体进程：实例凭证、网页、页面发起的工具调用都由它校验归属再转给插件的 MCP 服务。

    /**
     * 给一个插件面板签发实例凭证：`{ runtimeId, generation, appIdentity, token }`。之后读网页、页面调工具都要带上它。
     * 智能体会先等这个会话和它的 MCP 连接就绪（最长约 30 秒），连不上时拒绝。
     * [scopeId] 是沙箱作用域：面板是 `surface:<id>`，工具卡片是 `tool:<调用 id>`。
     */
    override suspend fun openPluginUiInstance(workspacePath: String, sessionId: String, pluginId: String, serverName: String, scopeId: String, resourceUri: String): JsonObject =
        agent.openPluginUiInstance(workspacePath, sessionId, pluginId, serverName, scopeId, resourceUri)

    override suspend fun closePluginUiInstance(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, onlyIfIdle: Boolean): JsonObject? =
        agent.closePluginUiInstance(workspacePath, instance, sessionId, pluginId, serverName, onlyIfIdle)

    override suspend fun readPluginUiDocument(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, uri: String): JsonObject =
        agent.readPluginUiDocument(workspacePath, instance, sessionId, pluginId, serverName, uri)

    override suspend fun callPluginUiTool(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, toolName: String, arguments: JsonElement?, callId: String): JsonObject =
        agent.callPluginUiTool(workspacePath, instance, sessionId, pluginId, serverName, toolName, arguments, callId)

    override suspend fun cancelPluginUiToolCall(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, callId: String): JsonObject? =
        agent.cancelPluginUiToolCall(workspacePath, instance, sessionId, pluginId, serverName, callId)

    override suspend fun readPluginUiResource(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, uri: String): JsonObject =
        agent.readPluginUiResource(workspacePath, instance, sessionId, pluginId, serverName, uri)

    override suspend fun listPluginUiResources(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, cursor: String?): JsonObject =
        agent.listPluginUiResources(workspacePath, instance, sessionId, pluginId, serverName, cursor)

    override suspend fun listPluginUiResourceTemplates(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, cursor: String?): JsonObject =
        agent.listPluginUiResourceTemplates(workspacePath, instance, sessionId, pluginId, serverName, cursor)

    override suspend fun subscribePluginUiResource(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, scopeId: String, uri: String, subscribe: Boolean): JsonObject? =
        agent.subscribePluginUiResource(workspacePath, instance, sessionId, pluginId, serverName, scopeId, uri, subscribe)
}
