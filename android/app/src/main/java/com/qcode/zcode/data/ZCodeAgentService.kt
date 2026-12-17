package com.qcode.zcode.data

import com.qcode.zcode.rpc.RpcClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.UUID

/**
 * 会话 / 任务 / 智能体运行时的服务封装（C 档拆分，ZCodeServices 的第一个 service）。
 *
 * 三个频道：[Channels.ZCodeAgent]（会话 V4、任务实时状态、插件界面、附件、已保存工作流）、
 * [Channels.ZCodeSession]（工作区呈现）、[Channels.ZCodeTask]（任务列表操作）。
 *
 * 从 [ZCodeServices] 拆出来（2026-12-09 C1）：ZCodeServices 保留旧的 fun 委托到这里（兼容期），
 * 调用方逐步从 `services.xxx()` 改成 `services.agent.xxx()`，迁移完一个频道删对应委托。
 *
 * 握手状态（[handshaked]/[capabilities]/[hello]）和 [clientId] 跟着会话走，所以也在这里；
 * [ZCodeServices] 的 handshake/envelope 委托到这里。
 */
class ZCodeAgentService(val rpc: RpcClient, private val appVersion: String, val clientId: String) : PluginUiApi {
    /** 这条连接上握手是否已经完成。 */
    var handshaked: Boolean = false
        private set

    /** 握手里服务端宣告的能力（`hello.capabilities`）；握手之前为空。 */
    var capabilities: JsonObject = jsonObj()
        private set

    /** 服务端的 hello；握手之前为空对象。 */
    var hello: JsonObject = jsonObj()
        private set

    // ── 握手 ────────────────────────────────────────────────────────────────

    /**
     * V4 会话通道的握手：先读服务端的 hello，再回送 clientHello。必须在订阅会话之前完成。
     * 返回 hello（里面有连接 ID、投递模式、服务端能力）。
     */
    suspend fun handshake(): JsonObject {
        if (handshaked) return hello
        val hello = rpc.call(Channels.ZCodeAgent, "helloConversationV4").let { it as? JsonObject }
            ?: error("helloConversationV4 没有返回对象")
        capabilities = hello.sub("capabilities") ?: jsonObj()
        this.hello = hello
        rpc.call(
            Channels.ZCodeAgent,
            "initializeConversationV4",
            jsonObj(
                "kind" to "clientHello",
                "protocolVersion" to hello.int("protocolVersion"),
                "clientId" to clientId,
                "clientKind" to "desktop",
                "appVersion" to appVersion,
            ),
        )
        handshaked = true
        return hello
    }

    // ── 会话（V4 conversation）────────────────────────────────────────────────

    /** 服务端推下来的全部数据帧（按工作区）。调用方按 topic 自己路由。 */
    fun conversationFrames(workspacePath: String, onListen: (() -> Unit)? = null): Flow<JsonObject> =
        rpc.events(Channels.ZCodeAgent, "onDynamicConversationFrame", jsonObj("workspacePath" to workspacePath), onListen)
            .mapNotNull { it as? JsonObject }

    /** 订阅一个会话。返回里的 ack.subscriptionId 之后用来辨认属于自己的帧。 */
    suspend fun subscribeConversation(workspacePath: String, sessionId: String): JsonObject =
        rpc.call(Channels.ZCodeAgent, "subscribeConversationV4", jsonObj("workspacePath" to workspacePath, "sessionId" to sessionId))
            .let { it as? JsonObject } ?: jsonObj()

    /**
     * 断档后的恢复（上游的 `resyncConversationV4`）：带着自己手里的水位 [base]（`{logEpoch, seq}`；手里还没有
     * 一致的状态就是 null）请服务端补，[forceSnapshot] 为 true 时不要增量、要整份快照。返回应答里的模式
     * （`resume` / `snapshot`）。服务端不认这份订阅时抛出的错误信息里带 `fault.subscription.notOwned`。
     */
    suspend fun resyncConversation(workspacePath: String, subscriptionId: String, base: JsonObject?, forceSnapshot: Boolean = false): String {
        val ack = (
            rpc.call(
                Channels.ZCodeAgent,
                "resyncConversationV4",
                jsonObj(
                    "workspacePath" to workspacePath,
                    "subscriptionId" to subscriptionId,
                    "base" to (base ?: JsonNull),
                    "forceSnapshot" to (if (forceSnapshot) JsonPrimitive(true) else null),
                ),
            ) as? JsonObject
            )?.sub("ack")
        return ack?.str("mode") ?: "snapshot"
    }

    suspend fun unsubscribeConversation(workspacePath: String, subscriptionId: String) {
        runCatching { rpc.call(Channels.ZCodeAgent, "unsubscribeConversationV4", jsonObj("workspacePath" to workspacePath, "subscriptionId" to subscriptionId)) }
    }

    /** 发一条会话命令，返回裁决结果（accepted / rejected / stale / duplicate / noop / failed）。 */
    suspend fun sendCommand(workspacePath: String, envelope: JsonObject, projectId: String? = null): JsonObject =
        rpc.call(
            Channels.ZCodeAgent,
            "sendConversationCommandV4",
            jsonObj("workspacePath" to workspacePath, "projectId" to projectId, "envelope" to envelope),
        ).let { it as? JsonObject } ?: jsonObj()

    fun envelope(type: String, payload: JsonObject, sessionId: String? = null, baseRevision: Long? = null, baseLogEpoch: String? = null): JsonObject =
        V4Commands.envelope(clientId, type, payload, sessionId?.let { JsonPrimitive(it) } ?: JsonNull, baseRevision, baseLogEpoch)

    // ── 任务（ZCodeTask 频道）────────────────────────────────────────────────

    /** 一个工作区的变化事件：任务列表变了、斜杠命令目录变了等。 */
    fun workspaceEvents(workspacePath: String): Flow<JsonObject> =
        rpc.events(Channels.ZCodeTask, "onDynamicWorkspaceEvent", JsonPrimitive(workspacePath)).mapNotNull { it as? JsonObject }

    suspend fun renameTask(workspacePath: String, taskId: String, title: String) {
        rpc.call(Channels.ZCodeTask, "renameTask", jsonObj("workspacePath" to workspacePath, "taskId" to taskId, "title" to title))
    }

    suspend fun setTaskPinned(workspacePath: String, taskId: String, pinned: Boolean) {
        rpc.call(Channels.ZCodeTask, "setTaskPinned", jsonObj("workspacePath" to workspacePath, "taskId" to taskId, "pinned" to pinned))
    }

    suspend fun archiveTask(workspacePath: String, taskId: String) {
        rpc.call(Channels.ZCodeTask, "archiveTask", jsonObj("workspacePath" to workspacePath, "taskId" to taskId))
    }

    /**
     * 永久删除已归档会话之前的预检（上游每批 20 条，协议一次最多 100 条）。
     * 返回 `{ results: ({ preview } | { error: { code } })[] }`，和传入的顺序一一对应。
     */
    suspend fun previewArchivedTaskDeletions(tasks: List<JsonObject>): JsonObject =
        (rpc.call(Channels.ZCodeTask, "previewArchivedTaskDeletions", jsonObj("tasks" to tasks)) as? JsonObject) ?: jsonObj()

    /** 永久删除一个已归档的会话（连同它的分叉和文件）。[revision] 来自预检结果；没归档的会被挡下（`status: blocked`）。 */
    suspend fun permanentlyDeleteArchivedTask(taskId: String, workspacePath: String, revision: String, operationId: String): JsonObject =
        (rpc.call(
            Channels.ZCodeTask,
            "permanentlyDeleteArchivedTask",
            jsonObj("taskId" to taskId, "workspacePath" to workspacePath, "revision" to revision, "operationId" to operationId),
        ) as? JsonObject) ?: jsonObj()

    suspend fun unarchiveTask(workspacePath: String, taskId: String) {
        rpc.call(Channels.ZCodeTask, "unarchiveTask", jsonObj("workspacePath" to workspacePath, "taskId" to taskId))
    }

    /** 从列表里隐藏（任务的数据还保留）。 */
    suspend fun deleteTask(workspacePath: String, taskId: String) {
        rpc.call(Channels.ZCodeTask, "deleteTask", jsonObj("workspacePath" to workspacePath, "taskId" to taskId))
    }

    /**
     * 标记已读 / 未读。标记已读时带上当时看到的 unreadAt（[expectedUnreadAt]）：只有 unreadAt 还是那个值才清掉，
     * 不会把打开之后才到达的新未读一起清了。
     */
    suspend fun setTaskUnread(workspacePath: String, taskId: String, unread: Boolean, expectedUnreadAt: Long? = null): JsonObject? =
        (rpc.call(
            Channels.ZCodeTask,
            "setTaskUnread",
            jsonObj("workspacePath" to workspacePath, "taskId" to taskId, "unread" to unread, "expectedUnreadAt" to expectedUnreadAt),
        ) as? JsonObject)

    // ── 智能体运行时 ────────────────────────────────────────────────────────

    /** 重启一个任务的后台进程。旧版本的服务端没有这个方法，会报方法不存在。 */
    suspend fun restartSessionRuntime(workspacePath: String, sessionId: String) {
        rpc.call(Channels.ZCodeAgent, "restartSessionRuntime", jsonObj("workspacePath" to workspacePath, "sessionId" to sessionId))
    }

    /** 智能体进程意外退出的事件（内存不足等）。参数是原因，例如 native_out_of_memory。 */
    fun runtimeExited(): Flow<JsonElement?> = rpc.events(Channels.ZCodeAgent, "onAgentRuntimeExited")

    // ── 历史分页与任务实时状态 ──────────────────────────────────────────────

    /** 取更早的一页消息：rowId 小于 [beforeRowId] 的行，最多 [limit] 条（上限 200）。返回里 hasMore 说明之前还有没有。 */
    suspend fun conversationRows(workspacePath: String, sessionId: String, beforeRowId: Long?, limit: Int): JsonObject =
        (rpc.call(
            Channels.ZCodeAgent,
            "conversationRowsRangeV4",
            jsonObj("workspacePath" to workspacePath, "sessionId" to sessionId, "beforeRowId" to beforeRowId, "limit" to limit),
        ) as? JsonObject) ?: jsonObj()

    /**
     * 订阅一个工作区的任务实时状态（谁在运行、谁在等确认）。`existing-only`：只观察已经在跑的智能体，
     * 智能体没起来时订阅会失败，由调用方等它起来后再订。
     */
    suspend fun subscribeSessionsIndex(workspacePath: String): JsonObject =
        (rpc.call(Channels.ZCodeAgent, "subscribeSessionsIndexV4", jsonObj("workspacePath" to workspacePath, "runtimePolicy" to "existing-only")) as? JsonObject)
            ?: jsonObj()

    /** 任务实时状态的重新同步，规矩同 [resyncConversation]。 */
    suspend fun resyncSessionsIndex(workspacePath: String, subscriptionId: String, base: JsonObject?, forceSnapshot: Boolean = false): String {
        val ack = (
            rpc.call(
                Channels.ZCodeAgent,
                "resyncSessionsIndexV4",
                jsonObj(
                    "workspacePath" to workspacePath,
                    "subscriptionId" to subscriptionId,
                    "base" to (base ?: JsonNull),
                    "forceSnapshot" to (if (forceSnapshot) JsonPrimitive(true) else null),
                ),
            ) as? JsonObject
            )?.sub("ack")
        return ack?.str("mode") ?: "snapshot"
    }

    suspend fun unsubscribeSessionsIndex(workspacePath: String, subscriptionId: String) {
        runCatching { rpc.call(Channels.ZCodeAgent, "unsubscribeSessionsIndexV4", jsonObj("workspacePath" to workspacePath, "subscriptionId" to subscriptionId)) }
    }

    /** 任务实时状态的下行帧（按工作区）。调用方按 topic 自己筛。 */
    fun sessionsIndexFrames(workspacePath: String, onListen: (() -> Unit)? = null): Flow<JsonObject> =
        rpc.events(Channels.ZCodeAgent, "onDynamicSessionsIndexFrame", jsonObj("workspacePath" to workspacePath), onListen).mapNotNull { it as? JsonObject }

    // ── 某一轮的文件改动 ────────────────────────────────────────────────────

    /** 某一轮改了哪些文件（路径、增删行数、工具名、补丁）。[target] 必须是那一轮的 turnHeader 行。 */
    suspend fun conversationFileChanges(workspacePath: String, sessionId: String, rowId: Long, entityId: String, baseRevision: Long, baseLogEpoch: String): JsonObject =
        fileQuery("conversationFileChangesV4", workspacePath, sessionId, rowId, entityId, baseRevision, baseLogEpoch)

    /** 撤销某一轮的文件改动之前的预检：哪些能安全撤销、哪些不能、哪些被忽略。 */
    suspend fun conversationFileRewindPreview(workspacePath: String, sessionId: String, rowId: Long, entityId: String, baseRevision: Long, baseLogEpoch: String): JsonObject =
        fileQuery("conversationFileRewindPreviewV4", workspacePath, sessionId, rowId, entityId, baseRevision, baseLogEpoch)

    private suspend fun fileQuery(method: String, workspacePath: String, sessionId: String, rowId: Long, entityId: String, baseRevision: Long, baseLogEpoch: String): JsonObject =
        (rpc.call(
            Channels.ZCodeAgent,
            method,
            jsonObj(
                "workspacePath" to workspacePath,
                "sessionId" to sessionId,
                "target" to jsonObj("rowId" to rowId, "entityId" to entityId),
                "baseRevision" to baseRevision,
                "baseLogEpoch" to baseLogEpoch,
            ),
        ) as? JsonObject) ?: jsonObj()

    // ── 输入框要用的目录 ────────────────────────────────────────────────────

    /** 工作区的呈现信息：当前模式和斜杠命令目录。官方界面进入一个工作区时读它。 */
    suspend fun readWorkspacePresentation(workspacePath: String): JsonObject =
        (rpc.call(Channels.ZCodeSession, "readWorkspacePresentation", jsonObj("workspacePath" to workspacePath)) as? JsonObject) ?: jsonObj()

    /** 对话里可以引用的技能目录。带上会话 ID 时读的是这个会话创建时冻结的那一份。 */
    suspend fun skillReferenceCatalog(workspacePath: String, sessionId: String?): List<JsonObject> =
        catalog("getSkillReferenceCatalog", workspacePath, sessionId, "skills")

    /** 可以引用的插件目录。同名冲突的插件在这里带着非空的 conflictingPluginIds，面板里可见但不可选。 */
    suspend fun pluginReferenceCatalog(workspacePath: String, sessionId: String?): List<JsonObject> =
        catalog("getPluginReferenceCatalog", workspacePath, sessionId, "plugins")

    private suspend fun catalog(method: String, workspacePath: String, sessionId: String?, key: String): List<JsonObject> =
        (rpc.call(Channels.ZCodeAgent, method, jsonObj("workspacePath" to workspacePath, "sessionId" to sessionId)) as? JsonObject)
            ?.objects(key) ?: emptyList()

    // ── 插件界面（MCP Apps 的宿主这一侧，上游 zcodeAgentService 的 mcp/ui* 方法）─────────────
    // 这一组都打到持有这个会话的智能体进程：实例凭证、网页、页面发起的工具调用都由它校验归属再转给插件的 MCP 服务。

    /**
     * 给一个插件面板签发实例凭证：`{ runtimeId, generation, appIdentity, token }`。之后读网页、页面调工具都要带上它。
     * 智能体会先等这个会话和它的 MCP 连接就绪（最长约 30 秒），连不上时拒绝。
     * [scopeId] 是沙箱作用域：面板是 `surface:<id>`，工具卡片是 `tool:<调用 id>`。
     */
    override suspend fun openPluginUiInstance(workspacePath: String, sessionId: String, pluginId: String, serverName: String, scopeId: String, resourceUri: String): JsonObject =
        pluginUi(
            "openMcpUiInstance",
            jsonObj("sessionId" to sessionId, "pluginId" to pluginId, "serverName" to serverName, "scopeId" to scopeId, "resourceUri" to resourceUri, "ownerWebContentsId" to 1),
            workspacePath,
        )

    /** 收回一个实例。[onlyIfIdle] 为 true 时智能体那边还有进行中的调用就不收（返回 `{ closed: false }`）。 */
    override suspend fun closePluginUiInstance(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, onlyIfIdle: Boolean): JsonObject? =
        (rpc.call(
            Channels.ZCodeAgent,
            "closeMcpUiInstance",
            jsonObj(
                "workspacePath" to workspacePath, "instance" to instance, "sessionId" to sessionId, "pluginId" to pluginId, "serverName" to serverName,
                "onlyIfIdle" to if (onlyIfIdle) true else null,
            ),
        ) as? JsonObject)

    /** 取面板的网页（`ui://` 资源）：`{ contents: [{ uri, mimeType, text | blob, _meta? }] }`。只有宿主自己取网页用它；页面读资源走 [readPluginUiResource]。 */
    override suspend fun readPluginUiDocument(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, uri: String): JsonObject =
        pluginUi("readMcpResource", jsonObj("instance" to instance, "sessionId" to sessionId, "pluginId" to pluginId, "serverName" to serverName, "uri" to uri), workspacePath)

    /** 页面发起的工具调用（`tools/call`）。和模型调用工具走同一套审批，不产生对话记录。[callId] 由宿主生成，取消时用它。 */
    override suspend fun callPluginUiTool(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, toolName: String, arguments: JsonElement?, callId: String): JsonObject =
        pluginUi(
            "callMcpToolForUi",
            jsonObj(
                "instance" to instance, "sessionId" to sessionId, "pluginId" to pluginId, "serverName" to serverName, "toolName" to toolName,
                "arguments" to arguments, "callId" to callId,
            ),
            workspacePath,
        )

    override suspend fun cancelPluginUiToolCall(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, callId: String): JsonObject? =
        (rpc.call(
            Channels.ZCodeAgent,
            "cancelMcpToolCallForUi",
            jsonObj("workspacePath" to workspacePath, "instance" to instance, "sessionId" to sessionId, "pluginId" to pluginId, "serverName" to serverName, "callId" to callId),
        ) as? JsonObject)

    /** 页面读自己这个服务的资源（`resources/read`）：只能读同一个插件的，单次总量不超过 8 MiB、类型要在白名单里（智能体那边查）。 */
    override suspend fun readPluginUiResource(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, uri: String): JsonObject =
        pluginUi("readMcpResourceForUi", jsonObj("instance" to instance, "sessionId" to sessionId, "pluginId" to pluginId, "serverName" to serverName, "uri" to uri), workspacePath)

    override suspend fun listPluginUiResources(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, cursor: String?): JsonObject =
        pluginUi("listMcpResourcesForUi", jsonObj("instance" to instance, "sessionId" to sessionId, "pluginId" to pluginId, "serverName" to serverName, "cursor" to cursor), workspacePath)

    override suspend fun listPluginUiResourceTemplates(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, cursor: String?): JsonObject =
        pluginUi("listMcpResourceTemplatesForUi", jsonObj("instance" to instance, "sessionId" to sessionId, "pluginId" to pluginId, "serverName" to serverName, "cursor" to cursor), workspacePath)

    /** 订阅 / 退订插件服务的资源变更通知（ZCode 的扩展；服务不支持时智能体那边会拒绝）。 */
    override suspend fun subscribePluginUiResource(workspacePath: String, instance: JsonObject, sessionId: String, pluginId: String, serverName: String, scopeId: String, uri: String, subscribe: Boolean): JsonObject? =
        (rpc.call(
            Channels.ZCodeAgent,
            if (subscribe) "subscribeMcpResourceForUi" else "unsubscribeMcpResourceForUi",
            jsonObj(
                "workspacePath" to workspacePath,
                "instance" to instance,
                "sessionId" to sessionId,
                "pluginId" to pluginId,
                "serverName" to serverName,
                "scopeId" to scopeId,
                "generation" to instance.long("generation"),
                "uri" to uri,
            ),
        ) as? JsonObject)

    private suspend fun pluginUi(method: String, params: JsonObject, workspacePath: String): JsonObject =
        (rpc.call(Channels.ZCodeAgent, method, JsonObject(params + ("workspacePath" to JsonPrimitive(workspacePath)))) as? JsonObject) ?: jsonObj()

    // ── 附件上传事务 ────────────────────────────────────────────────────────
    // 三个步骤都在 zcode-agent 频道上，参数都带着会话 ID：上传是挂在会话上的。见 AttachmentUploader。

    suspend fun attachmentBegin(
        workspacePath: String,
        sessionId: String,
        uploadId: String,
        fileName: String,
        mime: String,
        totalBytes: Int,
        totalChunks: Int,
        checksum: String,
    ): JsonObject = attachmentCall(
        "attachmentBeginV4",
        jsonObj(
            "workspacePath" to workspacePath,
            "sessionId" to sessionId,
            "uploadId" to uploadId,
            "fileName" to fileName,
            "mime" to mime,
            "totalBytes" to totalBytes,
            "totalChunks" to totalChunks,
            "checksum" to checksum,
        ),
    )

    suspend fun attachmentChunk(workspacePath: String, sessionId: String, uploadId: String, chunkIndex: Int, dataBase64: String): JsonObject = attachmentCall(
        "attachmentChunkV4",
        jsonObj("workspacePath" to workspacePath, "sessionId" to sessionId, "uploadId" to uploadId, "chunkIndex" to chunkIndex, "dataBase64" to dataBase64),
    )

    /** 提交后返回 `{ ref }`，ref 就是随消息发出的附件引用。 */
    suspend fun attachmentCommit(workspacePath: String, sessionId: String, uploadId: String): JsonObject =
        attachmentCall("attachmentCommitV4", jsonObj("workspacePath" to workspacePath, "sessionId" to sessionId, "uploadId" to uploadId))

    suspend fun attachmentAbort(workspacePath: String, sessionId: String, uploadId: String) {
        rpc.call(Channels.ZCodeAgent, "attachmentAbortV4", jsonObj("workspacePath" to workspacePath, "sessionId" to sessionId, "uploadId" to uploadId))
    }

    private suspend fun attachmentCall(method: String, params: JsonObject): JsonObject =
        (rpc.call(Channels.ZCodeAgent, method, params) as? JsonObject) ?: jsonObj()

    /** 把一个已经发出去的附件的内容读回来（分块，每块不超过 512 KiB）。用来在气泡里显示图片。 */
    suspend fun readAttachment(workspacePath: String, sessionId: String, ref: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var offset = 0
        while (true) {
            val chunk = rpc.call(
                Channels.ZCodeAgent,
                "attachmentReadV4",
                jsonObj("workspacePath" to workspacePath, "sessionId" to sessionId, "ref" to ref, "offset" to offset, "limit" to 512 * 1024),
            ) as? JsonObject ?: break
            val data = chunk.str("dataBase64") ?: break
            java.util.Base64.getDecoder().decode(data).let(out::write)
            // nextOffset 为空表示读完了。
            val next = chunk.long("nextOffset") ?: break
            if (next <= offset) break
            offset = next.toInt()
        }
        return out.toByteArray()
    }

    // ── 动态工作流的用户模式（上游 ICodingPlanSubscriptionService、IZCodeAgentService）────

    /**
     * 动态工作流的灰度快照：`{ mode, enabled, source, offeredMode, userMode? }`。
     * `offeredMode` 是服务端提供的默认模式（设置页里标「默认」的那一项），`mode` 是算上用户的选择之后实际生效的模式。
     * 平时不要带 [forceRefresh]：服务端把远端配置缓存一小时，界面单独强制重取会让它和智能体拿到的策略对不上。
     */
    suspend fun dynamicWorkflowClientConfig(forceRefresh: Boolean = false): JsonObject =
        (rpc.call(Channels.CodingPlanSubscription, "getDynamicWorkflowClientConfig", jsonObj("forceRefresh" to if (forceRefresh) true else null)) as? JsonObject)
            ?: jsonObj()

    /**
     * 用户在设置里改了动态工作流的模式之后告诉智能体（上游 zcodeAgentService.syncDynamicWorkflowUserMode）：
     * 它记下这个选择并给在线的智能体重发策略，不等智能体应答。[mode] 为空表示跟随服务端提供的默认模式。
     */
    suspend fun syncDynamicWorkflowUserMode(mode: String?) {
        rpc.call(Channels.ZCodeAgent, "syncDynamicWorkflowUserMode", jsonObj("mode" to mode))
    }

    // ── 已保存的工作流（SavedWorkflowStore；上游 IZCodeAgentService 的 listSavedWorkflows 一组）────

    /** 一个组的工作流清单：`{ workflows, invalid, dir }`。项目档带 `workspacePath`，全局档带 `scope: "global"`。 */
    suspend fun listSavedWorkflows(params: JsonObject): JsonObject = (rpc.call(Channels.ZCodeAgent, "listSavedWorkflows", params) as? JsonObject) ?: jsonObj()

    /** 运行历史：`{ runs, truncated? }`，一次最多 50 条。 */
    suspend fun listSavedWorkflowRuns(params: JsonObject): JsonObject = (rpc.call(Channels.ZCodeAgent, "listSavedWorkflowRuns", params) as? JsonObject) ?: jsonObj()

    /** 一个工作流的详情：成了带 `name / path / scope / meta / script`，没成带 `reason`。 */
    suspend fun getSavedWorkflow(params: JsonObject): JsonObject = (rpc.call(Channels.ZCodeAgent, "getSavedWorkflow", params) as? JsonObject) ?: jsonObj()

    suspend fun updateSavedWorkflowMeta(params: JsonObject): JsonObject = (rpc.call(Channels.ZCodeAgent, "updateSavedWorkflowMeta", params) as? JsonObject) ?: jsonObj()

    suspend fun deleteSavedWorkflow(params: JsonObject): JsonObject = (rpc.call(Channels.ZCodeAgent, "deleteSavedWorkflow", params) as? JsonObject) ?: jsonObj()

    /** 把一个全局工作流移进项目：成了 `{ ok, from, to }`，没成 `{ ok: false, reason }`。 */
    suspend fun moveSavedWorkflow(params: JsonObject): JsonObject = (rpc.call(Channels.ZCodeAgent, "moveSavedWorkflow", params) as? JsonObject) ?: jsonObj()
}