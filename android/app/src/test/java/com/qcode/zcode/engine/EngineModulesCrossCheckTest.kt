package com.qcode.zcode.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 引擎模块开关的交叉校验（2026-12-09 清单驱动化）：[EngineModules] 清单 ↔ 引擎侧
 * `engine/modules/<id>/index.mjs` 的 `switchable: true` 模块，两边必须一一对应。
 *
 * 引擎侧 build-engine.mjs 出包前做同样的校验（读到的是 stage 里的模块）；这里是 Kotlin 侧
 * 的对应断言——单测跑得比出包勤，改清单或改模块忘了另一边，测试阶段就红。
 */
class EngineModulesCrossCheckTest {

    /** 从测试工作目录向上找仓库根（含 engine/modules 的祖先目录）。 */
    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            val candidate = dir ?: return@repeat
            if (File(candidate, "engine/modules").isDirectory) return candidate
            dir = candidate.parentFile
        }
        error("找不到仓库根（含 engine/modules），测试工作目录是 ${System.getProperty("user.dir")}")
    }

    /** 引擎侧：每个模块 index.mjs 的 (marker, switchable)。 */
    private fun engineModules(): List<Pair<String, Boolean>> {
        val modulesDir = File(repoRoot(), "engine/modules")
        return modulesDir.listFiles { f -> f.isDirectory }.orEmpty().mapNotNull { dir ->
            val src = File(dir, "index.mjs").takeIf { it.isFile }?.readText() ?: return@mapNotNull null
            val marker = Regex("""marker:\s*"([^"]+)"""").find(src)?.groupValues?.get(1) ?: return@mapNotNull null
            val switchable = Regex("""switchable:\s*true""").containsMatchIn(src)
            marker to switchable
        }
    }

    /** 引擎侧：switchable 模块的 marker → env 里声明的默认值（没声明就是 null，不参与比较）。 */
    private fun engineEnvDefaults(): Map<String, Boolean?> {
        val modulesDir = File(repoRoot(), "engine/modules")
        return modulesDir.listFiles { f -> f.isDirectory }.orEmpty().mapNotNull { dir ->
            val src = File(dir, "index.mjs").takeIf { it.isFile }?.readText() ?: return@mapNotNull null
            if (!Regex("""switchable:\s*true""").containsMatchIn(src)) return@mapNotNull null
            val marker = Regex("""marker:\s*"([^"]+)"""").find(src)?.groupValues?.get(1) ?: return@mapNotNull null
            val envDefault = Regex("""env:\s*\{[^}]*:\s*"([01])"""").find(src)?.groupValues?.get(1)?.let { it == "1" }
            marker to envDefault
        }.toMap()
    }

    @Test
    fun `清单里的每个开关在引擎侧都有 switchable 模块`() {
        val switchableMarkers = engineModules().filter { it.second }.map { it.first }
        for (switch in EngineModules.switches) {
            assertTrue(
                "清单里的 ${switch.marker} 在引擎侧没有 switchable: true 的模块（engine/modules/）",
                switchableMarkers.contains(switch.marker),
            )
        }
    }

    @Test
    fun `引擎侧每个 switchable 模块都在清单里`() {
        val catalogMarkers = EngineModules.switches.map { it.marker }
        val switchableMarkers = engineModules().filter { it.second }.map { it.first }
        for (marker in switchableMarkers) {
            assertTrue(
                "引擎侧 switchable 的 $marker 不在 EngineModules 清单里（加开关 = 引擎 modules/ + 清单各一处）",
                catalogMarkers.contains(marker),
            )
        }
    }

    @Test
    fun `清单的 id 与 prefsKey 唯一且 marker 与引擎模块一致`() {
        val ids = EngineModules.switches.map { it.id }
        assertEquals("清单里的 id 有重复", ids.size, ids.toSet().size)
        val prefsKeys = EngineModules.switches.map { it.prefsKey }
        assertEquals("清单里的 prefsKey 有重复", prefsKeys.size, prefsKeys.toSet().size)
        val moduleIds = File(repoRoot(), "engine/modules").listFiles { f -> f.isDirectory }.orEmpty().map { it.name }
        for (switch in EngineModules.switches) {
            assertTrue("清单里的 id ${switch.id} 在 engine/modules/ 下没有对应目录", moduleIds.contains(switch.id))
        }
    }

    /**
     * 默认值单一事实源（第二轮审核 R1）：清单的 default 必须等于引擎模块 env 声明的默认值。
     * ssh 曾经声明 "1" 而清单默认 false——一旦有人实现 env 兜底，sshd 会默认打开。
     */
    @Test
    fun `清单的默认值与引擎模块 env 一致`() {
        val envDefaults = engineEnvDefaults()
        for (switch in EngineModules.switches) {
            val declared = envDefaults[switch.marker] ?: continue // 引擎侧没声明 env 默认值就不比较
            assertEquals(
                "默认值不一致：${switch.marker} 引擎侧 env=${if (declared) "1" else "0"}，清单 default=${switch.default}",
                declared,
                switch.default,
            )
        }
    }
}
