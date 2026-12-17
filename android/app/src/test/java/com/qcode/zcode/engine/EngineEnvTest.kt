package com.qcode.zcode.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * [EngineEnv] 的堆上限接线（2026-12-11 r7 缺口 1a，抄竖屏线 heapMbFor）：heapMbFor 的 15% / 512 地板算例
 * + nodeArgv 的 flag 接线。纯函数单测，不上真机。
 */
class EngineEnvTest {

    private fun mb(megabytes: Long): Long = megabytes * 1024L * 1024L

    @Test
    fun `heapMbFor 取总内存的百分之十五`() {
        // 竖屏线算例：7503MB（≈7683100kB）→ 1125 / 12000MB → 1800 / 6000MB → 900 / 4000MB → 600。
        assertEquals(1125, EngineEnv.heapMbFor(mb(7503)))
        assertEquals(1800, EngineEnv.heapMbFor(mb(12000)))
        assertEquals(900, EngineEnv.heapMbFor(mb(6000)))
        assertEquals(600, EngineEnv.heapMbFor(mb(4000)))
    }

    @Test
    fun `heapMbFor 有 512MB 地板`() {
        // 1024MB × 15% = 153 < 512 → 地板 512；0（totalMem 读不到）→ 512。
        assertEquals(512, EngineEnv.heapMbFor(mb(1024)))
        assertEquals(512, EngineEnv.heapMbFor(0))
    }

    @Test
    fun `nodeArgv 接上堆 flags 且入口预载排最后`() {
        val argv = EngineEnv.nodeArgv(File("/tmp/engine"), 1125, jitless = false, proxyApplied = false)
        assertTrue("--max-old-space-size=1125 应在 options 里：$argv", argv.contains("--max-old-space-size=1125"))
        assertTrue("--max-semi-space-size=8 应在 options 里：$argv", argv.contains("--max-semi-space-size=8"))
        // 入口 main.mjs 排最后；--require 指 android-env.cjs（预载）。
        assertEquals("main.mjs", File(argv.last()).name)
        val requireIdx = argv.indexOf("--require")
        assertTrue("--require 应在：$argv", requireIdx > 0)
        assertTrue("预载应是 android-env.cjs：${argv[requireIdx + 1]}", argv[requireIdx + 1].endsWith("android-env.cjs"))
    }
}