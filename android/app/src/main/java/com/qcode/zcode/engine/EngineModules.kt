package com.qcode.zcode.engine

/**
 * 引擎模块开关的清单（唯一事实源，2026-12-09 清单驱动化）。
 *
 * 每一项对应引擎侧一个 `switchable: true` 的模块（`engine/modules/<id>/index.mjs`）：
 * 引擎 main.mjs 装配前自检 marker 环境变量必须已定义；build-engine.mjs 构建期做双向交叉校验
 * （引擎 switchable ↔ 本清单），两边对不上就报错不出包。
 *
 * 加一个带开关的模块 = 引擎 `modules/<id>/` 加目录（含 `switchable: true` 和 `env` 默认值）+ 本清单加一行。
 * [EngineEnv] 据此循环设环境变量、[EnginePrefs] 据此读写偏好（接线只有这一处）；设置页用通用的
 * `moduleEnabled/setModuleEnabled` 绑定，但开关行的摆放与文案仍按页面需要手工加（呈现按需）。
 *
 * [EngineModuleSwitch.default] 必须和引擎模块 `env` 里声明的默认值一致——build-engine 构建期交叉校验，
 * 不一致不出包（第二轮审核 R1：ssh 曾声明 "1" 而默认 false，一旦有人实现 env 兜底 sshd 会默认打开）。
 *
 * 开关语义：引擎启动时读值，所以换开关要重启引擎（[com.qcode.zcode.ui.AppModel] 的
 * 通用 `setModuleEnabled` 已带重启）。
 */
data class EngineModuleSwitch(
    /** 与 engine/modules/<id> 目录名一致。 */
    val id: String,
    /** 环境变量名（引擎侧模块的 marker）。 */
    val marker: String,
    /** SharedPreferences 的 key（沿用各开关历史上的 key，用户已存的偏好不丢）。 */
    val prefsKey: String,
    /** 没碰过开关时的默认值（必须与引擎模块 env 的默认值一致）。 */
    val default: Boolean,
)

object EngineModules {
    /**
     * 11 个模块的 marker 分三类（集中说明——不然读 `modules/<id>/index.mjs` 要逐个猜哪个 marker 是哪类）：
     *
     * - **真开关**（switchable，3 个）：`QCODE_BROWSER_ENABLED`（browser）/ `QCODE_SSH`（ssh）/ `QCODE_MIHOMO`（mihomo）。
     *   [EngineEnv] 按**下面这份 switches 清单**设 "1"/"0"，模块 start 真读，是设置页开关（换开关要重启引擎）。
     *   只有这三个进 `switches`；build-engine 的双向交叉校验只覆盖 switchable ↔ 本清单。
     * - **功能变量**（env，2 个）：`ZCODE_GIT_BUNDLE`（git，指 isomorphic-git bundle 路径）/
     *   `ZCODE_SIGNING_DIR`（build-tools，指签名密钥目录）。[EngineEnv] 写死设值、模块 start 真读——不是开关，是路径/配置。
     * - **纯审计标记**（audit，6 个）：`QCODE_PYTHON` / `QCODE_DOCUMENTS` / `QCODE_OPENVIKING` /
     *   `QCODE_SKILLS` / `QCODE_NPM` / `QCODE_QWEN`。EngineEnv 不设、模块也不读，只是 index.mjs 里的登记字段
     *   （id/kind/order/reason/revoke）——DSH 垫片纪律「标记必须可审计」的延伸。
     *
     * `modules/index.mjs` 的注释已点破这层：「没标 switchable 的模块（documents/git/…）不受开关控制，
     * marker 只是审计标记」。这一块是那句话的集中版。（r7 缺口 11；构建期可校验的 `markerKind` 字段随 modules/ 重构搭车。）
     */
    /** 「设置 → 浏览器控制」（engine/modules/browser/）。默认开：内置 qcode-browser 技能要靠这些工具。 */
    val BROWSER = EngineModuleSwitch(id = "browser", marker = "QCODE_BROWSER_ENABLED", prefsKey = "browser_control_enabled", default = true)

    /** 「设置 → 权限 → SSH 服务器」（engine/modules/ssh/）。默认关：不开就不起 sshd，不占端口。 */
    val SSH = EngineModuleSwitch(id = "ssh", marker = "QCODE_SSH", prefsKey = "ssh_server_enabled", default = false)

    /** 「设置 → 代理 → mihomo」（engine/modules/mihomo/）。默认关：不开就不起 mihomo 守护、不占 7890/9090；打开后重启引擎生效。 */
    val MIHOMO = EngineModuleSwitch(id = "mihomo", marker = "QCODE_MIHOMO", prefsKey = "mihomo_enabled", default = false)

    /** 全部引擎模块开关。 */
    val switches: List<EngineModuleSwitch> = listOf(BROWSER, SSH, MIHOMO)
}
