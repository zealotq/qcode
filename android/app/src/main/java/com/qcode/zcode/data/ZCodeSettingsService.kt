package com.qcode.zcode.data

import com.qcode.zcode.rpc.RpcClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 全局设置与状态的服务（C 档拆分的第四个 service，方案见 outputs/q-zcode-C档-Kotlin侧模块拆分方案-20261209.md）。
 * 聚合五个「跟单个会话无关、跟智能体运行时配置有关」的频道：全局设置、用量统计、跨窗口广播、引导记录、客户端配置。
 */
class ZCodeSettingsService(private val rpc: RpcClient) {

    // ── 跨窗口广播（上游 IBroadcastService）────────────────────────────────

    /** 跨窗口的状态广播。`state:projects` 表示项目或任务的组织关系变了（任何工作区的都要刷新左侧栏）。 */
    fun broadcastMessages(): Flow<JsonObject> = rpc.events(Channels.Broadcast, "onMessage").mapNotNull { it as? JsonObject }

    /** 向别的窗口广播一条消息（[channel] 是广播频道名，不是服务频道）。 */
    suspend fun broadcast(channel: String, payload: JsonObject) {
        rpc.call(Channels.Broadcast, "send", jsonObj("channel" to channel, "payload" to payload))
    }

    // ── 用量统计（上游 IUsageStatsService）─────────────────────────────────

    /**
     * 应用用量（本地智能体的 SQLite 统计）。[range] 是 all、7d 或 30d。返回的摘要、热力图、每日各模型的用量、模型和工具的汇总。
     * 「近 7 日」实际是 8 个自然日（今天在内）。需要有一个活跃的工作区（智能体在跑）。
     */
    suspend fun appUsageSnapshot(range: String, timeZone: String): JsonObject =
        (rpc.call(Channels.UsageStats, "getAppUsageSnapshot", jsonObj("range" to range, "timeZone" to timeZone)) as? JsonObject) ?: jsonObj()

    /**
     * 个人 / 团队套餐的用量（官方接口）。对套餐类服务商必须带 [target] 的 accountAccess（`usageEntitlementTarget` 算出来的），
     * 否则服务端当作没有配置。额度那部分失败是整体失败。
     */
    suspend fun codingPlanUsageSnapshot(range: String, target: EntitlementTarget, timeZone: String): JsonObject =
        (rpc.call(
            Channels.UsageStats,
            "getCodingPlanUsageSnapshot",
            jsonObj(
                "range" to range, "customStartDate" to null, "customEndDate" to null,
                "preferredProviderId" to target.providerId, "accountAccess" to target.accountAccess, "timeZone" to timeZone,
            ),
        ) as? JsonObject) ?: jsonObj()

    /**
     * 套餐权益快照：还剩多少额度（5 小时 / 每周 / 工具调用 / MCP）、订阅信息。
     * 套餐类服务商（`account:` 开头）必须带上 [accountAccess]（问的是哪一家的哪一种套餐）才会返回数据，
     * 否则服务端当作「没有配置」；[preferredProviderId] 和 [accountAccess] 的算法见 `usageEntitlementTarget`。
     * 不带任何参数只用来判断登录状态。参数照上游 `hooks/useUsageEntitlement.ts`。
     */
    suspend fun entitlementSnapshot(preferredProviderId: String? = null, accountAccess: JsonObject? = null): JsonObject =
        (rpc.call(
            Channels.UsageStats,
            "getEntitlementSnapshot",
            jsonObj(
                "includeSubscription" to true,
                "preferredProviderId" to preferredProviderId,
                "accountAccess" to accountAccess,
                "allowDisabledPreferredProvider" to true,
                "requirePreferredProvider" to true,
                "allowEnvApiKey" to false,
            ),
        ) as? JsonObject) ?: jsonObj()

    // ── 全局设置（上游 ISettingService）────────────────────────────────────

    suspend fun getSettings(): JsonObject = (rpc.call(Channels.Setting, "get") as? JsonObject) ?: jsonObj()

    /**
     * 只改传进来的这几项设置（其余保持不变）。[expected] 是并发校验用的旧值：账号相关的设置
     * （`providerFamilyDomain`、`providerFamilyConnectionSelections`、`providerFamilyDomainUpdatedAt`）必须带，
     * 服务端会拿它和当时的值比对，不一致就拒绝（`Account connection CAS required`）。
     */
    suspend fun updateSettings(changes: JsonObject, expected: JsonObject? = null): JsonObject =
        (rpc.call(Channels.Setting, "update", changes, expected) as? JsonObject) ?: jsonObj()

    /** 用户指令文件的内容和路径：`{ content, filePath }`。文件还不存在时 content 是空串。 */
    suspend fun getUserInstructions(): JsonObject = (rpc.call(Channels.Setting, "getUserInstructions") as? JsonObject) ?: jsonObj()

    /**
     * 整份覆盖用户指令文件，返回 `{ filePath }`。服务端会再校验一次 100 KB 的上限（超了报 `user_instructions_too_large`），
     * 写入是加锁的原子替换。智能体在新建会话和压缩上下文之后读这个文件。
     */
    suspend fun saveUserInstructions(content: String): JsonObject =
        (rpc.call(Channels.Setting, "saveUserInstructions", JsonPrimitive(content)) as? JsonObject) ?: jsonObj()

    /** 把 App 的全局运行时偏好同步给所有已经在跑的工作区；不会为此启动空闲的智能体（上游 zcodeAgentService / botsService 的同名方法）。 */
    suspend fun syncRuntimePreferences(channel: String, preferences: JsonObject) {
        rpc.call(channel, "syncAppRuntimePreferences", preferences)
    }

    // ── 引导记录（上游 IOnboardingRecordService）───────────────────────────

    /** 用户手动改了偏好之后回写引导记录（上游 onboardingRecordService.updateRecordPreferences）。只影响引导记录，不影响运行。 */
    suspend fun updateOnboardingRecordPreferences(memoryEnabled: Boolean) {
        rpc.call(Channels.OnboardingRecord, "updateRecordPreferences", jsonObj("memoryEnabled" to memoryEnabled))
    }

    // ── 客户端配置（上游 IClientConfigService）─────────────────────────────

    /** 官方下发的客户端配置（上游 IClientConfigService.getSnapshot）：插件商店的分类排序、界面插件的推荐名单等。 */
    suspend fun clientConfigSnapshot(): JsonObject =
        (rpc.call(Channels.ClientConfig, "getSnapshot", jsonObj()) as? JsonObject) ?: jsonObj()
}
