package com.qcode.zcode.data

import com.qcode.zcode.rpc.RpcClient
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 模型供应商 / 登录 / 模型选择的服务封装（C 档拆分，ZCodeServices 的第二个 service）。
 *
 * 三个频道：[Channels.ProviderSettings]（服务商设置，上游 IProviderSettingsService，协议文档 §8.3）、
 * [Channels.OAuth]（登录，上游 IOAuthService，协议文档 §8.1、§8.2）、
 * [Channels.ModelSelection]（模型目录）。
 *
 * 从 [ZCodeServices] 拆出来（2026-12-09 C2）：ZCodeServices 保留旧的 fun 委托到这里（兼容期），
 * 调用方逐步从 `services.xxx()` 改成 `services.provider.xxx()`，迁移完一个频道删对应委托。
 *
 * 注意：UsageStats 频道（appUsageSnapshot / codingPlanUsageSnapshot / entitlementSnapshot）
 * 按方案归 SettingsService（C4），不在这里。
 */
class ZCodeProviderService(val rpc: RpcClient) {
    // ── 模型目录（ModelSelection 频道）──────────────────────────────────────

    /**
     * 可选的模型目录：服务商、各自的模型、每个模型支持的推理强度档位。传入当前选择时，
     * 服务端还会算出它是否仍然可用。这是输入框里模型列表的唯一来源。
     */
    suspend fun modelSelectionView(selection: JsonObject? = null): JsonObject =
        (rpc.call(Channels.ModelSelection, "getView", jsonObj("selection" to selection)) as? JsonObject) ?: jsonObj()

    /** 模型目录变化的事件；收到后重新调 [modelSelectionView]。 */
    fun modelSelectionChanges(): Flow<JsonElement> = rpc.events(Channels.ModelSelection, "onDidChange")

    // ── 登录（OAuth 频道，上游 IOAuthService，协议文档 §8.1、§8.2）──────────

    /** 可以用来登录的渠道：`[{ id, displayName, enabled, order }]`。 */
    suspend fun oauthProviders(): List<JsonObject> = (rpc.call(Channels.OAuth, "getProviders") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

    /** 只查本地缓存的登录态（不发网络请求）：`{ status: "authenticated" | "signed-out" | "reauthentication-required", userInfo?, reason? }`。 */
    suspend fun restoreCachedSession(): JsonObject = (rpc.call(Channels.OAuth, "restoreCachedSessionState") as? JsonObject) ?: jsonObj()

    /** 刷新账号资料和它可用的服务商区域（上游 oauthService.refreshAccountProfile）。 */
    suspend fun refreshAccountProfile(): JsonObject = (rpc.call(Channels.OAuth, "refreshAccountProfile") as? JsonObject) ?: jsonObj()

    /** 当前登录的渠道，没登录是 null。 */
    suspend fun activeOAuthProvider(): String? = (rpc.call(Channels.OAuth, "getActiveProvider") as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    /** 账号能用哪几家服务商：`{ loginProvider, userId, sessionRevision, families: ["zai" | "bigmodel"] }`。 */
    suspend fun accountAvailability(): JsonObject = (rpc.call(Channels.OAuth, "getAccountAvailability") as? JsonObject) ?: jsonObj()

    /** 登录态变化的事件，值是 "signed-in" 或 "signed-out"。 */
    fun oauthSessionChanges(): Flow<JsonElement> = rpc.events(Channels.OAuth, "onDidChangeSession")

    /** 发起登录：返回 `{ provider, authorizeUrl, state }`。用系统浏览器打开 authorizeUrl，然后每秒调一次 [pollPendingOAuth]。 */
    suspend fun startOAuthWithPolling(providerId: String): JsonObject =
        (rpc.call(Channels.OAuth, "startOAuthWithPolling", JsonPrimitive(providerId)) as? JsonObject) ?: jsonObj()

    /**
     * 浏览器把授权结果送回来了（`zcode://oauth/callback?state=…&code=…`）。返回 `{ kind: "session" | "attribution" | "duplicate", provider, userInfo? }`；
     * 对不上或者已过期会抛错。
     */
    suspend fun handleOAuthCallback(url: String): JsonObject? = rpc.call(Channels.OAuth, "handleCallback", JsonPrimitive(url)) as? JsonObject

    /** 问一次「用户在浏览器里授权完了没有」。还没好返回 null；好了返回 `{ kind: "session", provider, userInfo }`。 */
    suspend fun pollPendingOAuth(): JsonObject? = rpc.call(Channels.OAuth, "pollPendingOAuth") as? JsonObject

    /** 用户放弃登录时取消等待中的授权。 */
    suspend fun cancelPendingOAuth(providerId: String? = null) {
        if (providerId == null) rpc.call(Channels.OAuth, "cancelPending") else rpc.call(Channels.OAuth, "cancelPending", JsonPrimitive(providerId))
    }

    suspend fun logoutOAuth(providerId: String? = null) {
        if (providerId == null) rpc.call(Channels.OAuth, "logout") else rpc.call(Channels.OAuth, "logout", JsonPrimitive(providerId))
    }

    // ── 模型与服务商设置（ProviderSettings 频道，上游 IProviderSettingsService，协议文档 §8.3）──

    /** 服务商设置的完整视图：模板、顺序、每家服务商的配置和模型。 */
    suspend fun providerSettingsView(): JsonObject = (rpc.call(Channels.ProviderSettings, "getView") as? JsonObject) ?: jsonObj()

    /** 服务商配置变了（别处改了、账号状态变了）。值是最新的视图。 */
    fun providerSettingsChanges(): Flow<JsonElement> = rpc.events(Channels.ProviderSettings, "onDidChange")

    /** 强制重读配置、重建服务商目录；登录、登出之后都要调一次，账号附带的套餐才会进（出）目录。返回最新视图。 */
    suspend fun refreshProviderSettings(reason: String): JsonObject =
        (rpc.call(Channels.ProviderSettings, "refresh", JsonPrimitive(reason)) as? JsonObject) ?: jsonObj()

    /**
     * 新建自定义服务商。可以带着模板（`templateId`）、名字（`providerName`）和初始配置（`initialConfig`）。
     * 返回 `{ providerId, view }`。
     */
    suspend fun createPersonalProvider(input: JsonObject): JsonObject =
        (rpc.call(Channels.ProviderSettings, "createPersonalProvider", input) as? JsonObject) ?: jsonObj()

    /** 保存一家服务商的个人配置（接口地址、接口格式、API Key、模型清单）。[metadata] 是名字（`providerName`）和是否启用（`enabled`）。返回最新视图。 */
    suspend fun savePersonalProviderOverlay(providerId: String, config: JsonObject, metadata: JsonObject? = null): JsonObject =
        (rpc.call(Channels.ProviderSettings, "savePersonalProviderOverlay", JsonPrimitive(providerId), config, metadata) as? JsonObject) ?: jsonObj()

    suspend fun deletePersonalProvider(providerId: String): JsonObject =
        (rpc.call(Channels.ProviderSettings, "deletePersonalProvider", JsonPrimitive(providerId)) as? JsonObject) ?: jsonObj()

    /** 在一家服务商下加一个自定义模型。返回最新视图。 */
    suspend fun addPersonalModel(providerId: String, modelId: String, config: JsonObject, useRecommendedConfig: Boolean = true): JsonObject =
        (rpc.call(Channels.ProviderSettings, "addPersonalModel", JsonPrimitive(providerId), JsonPrimitive(modelId), config, JsonPrimitive(useRecommendedConfig)) as? JsonObject) ?: jsonObj()

    /**
     * 保存一个模型的配置（「添加模型 / 编辑模型」弹窗的保存）。[input] 是 `SavePersonalModelDraftInput`：
     * `{ providerId, originalModelId, nextModelId, personalConfig, useRecommendedConfig?, basedOnRevision? }`。返回最新视图。
     */
    suspend fun savePersonalModelDraft(input: JsonObject): JsonObject =
        (rpc.call(Channels.ProviderSettings, "savePersonalModelDraft", input) as? JsonObject) ?: jsonObj()

    /**
     * 解析一个模型最终的配置（内置的推荐值和个人填的值合起来，缺的项用推荐值补上）。
     * [input] 是 `ResolveModelConfigInput`：`{ providerId, modelId, originalModelId?, personalConfig? }`。
     */
    suspend fun resolveModelConfig(input: JsonObject): JsonObject =
        (rpc.call(Channels.ProviderSettings, "resolveModelConfig", input) as? JsonObject) ?: jsonObj()

    suspend fun setPersonalModelEnabled(providerId: String, modelId: String, enabled: Boolean): JsonObject =
        (rpc.call(Channels.ProviderSettings, "setPersonalModelEnabled", JsonPrimitive(providerId), JsonPrimitive(modelId), JsonPrimitive(enabled)) as? JsonObject) ?: jsonObj()

    suspend fun deletePersonalModel(providerId: String, modelId: String): JsonObject =
        (rpc.call(Channels.ProviderSettings, "deletePersonalModel", JsonPrimitive(providerId), JsonPrimitive(modelId)) as? JsonObject) ?: jsonObj()

    /** 测一个模型的连通性：`{ success }` 或 `{ success: false, error: { message, code? } }`。要带一个工作区路径，没有打开的项目就用对话工作区。 */
    suspend fun testModelConnectivity(workspacePath: String, providerId: String, modelId: String): JsonObject =
        (rpc.call(Channels.ProviderSettings, "testModelConnectivity", jsonObj("workspacePath" to workspacePath, "providerId" to providerId, "modelId" to modelId)) as? JsonObject) ?: jsonObj()
}