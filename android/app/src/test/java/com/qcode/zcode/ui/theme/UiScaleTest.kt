package com.qcode.zcode.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 缩放与布局形态的纯函数测试。原先只钉了 Q25/P26 两档，现在覆盖连续缩放和折叠屏。
 * 所有数值都按窗口 dp 算，不依赖设备型号。
 */
class UiScaleTest {
    @Test
    fun `q25 and p26 keep their original physical sizes`() {
        assertEquals(1f, uiScaleFor(497f), 0.0001f)
        assertEquals(1.1f, uiScaleFor(554f), 0.0001f)
    }

    @Test
    fun `scale interpolates continuously between the two square screens`() {
        assertEquals(1.05f, uiScaleFor(525.5f), 0.0001f)
        assertEquals(1.025f, uiScaleFor(511.25f), 0.0001f)
    }

    @Test
    fun `scale is clamped outside the reference range`() {
        assertEquals(MIN_UI_SCALE, uiScaleFor(300f), 0.0001f)   // Find N5 外屏 / 小手机
        assertEquals(1f, uiScaleFor(0f), 0.0001f)                // 非法尺寸按基准兜底
        assertEquals(MAX_UI_SCALE, uiScaleFor(900f), 0.0001f)   // 平板 / 桌面窗口
    }

    @Test
    fun `square screens keep the left dock`() {
        assertEquals(LayoutForm.Square, layoutFormFor(497f, 497f))  // Q25
        assertEquals(LayoutForm.Square, layoutFormFor(554f, 554f))  // P26
    }

    @Test
    fun `find n5 cover screen uses the bottom dock and unfolded screen limits content width`() {
        // 外屏 2616×1140、约 431dpi、density≈3 → 约 380×872dp
        assertEquals(LayoutForm.CompactPortrait, layoutFormFor(380f, 872f))
        // 内屏 2480×2248、约 412dpi、density≈3 → 约 827×749dp
        assertEquals(LayoutForm.Wide, layoutFormFor(827f, 749f))
    }

    @Test
    fun `phones tablets and landscape windows get the right form`() {
        assertEquals(LayoutForm.CompactPortrait, layoutFormFor(360f, 780f))
        assertEquals(LayoutForm.Wide, layoutFormFor(800f, 1280f))
        assertEquals(LayoutForm.Wide, layoutFormFor(872f, 380f))
    }

    @Test
    fun `soft keyboard does not flip the layout form because width stays the same`() {
        // 外屏竖屏打字，高度被压缩但形态仍在窄竖屏。
        assertEquals(LayoutForm.CompactPortrait, layoutFormFor(380f, 420f))
        // 方屏打字，仍按方屏处理（限宽对 554dp 窗口无影响）。
        assertEquals(LayoutForm.Square, layoutFormFor(554f, 300f))
    }

    @Test
    fun `normal widescreen phones use the bottom dock in portrait and left dock in landscape`() {
        assertEquals(LayoutForm.CompactPortrait, layoutFormFor(360f, 800f))  // 1080×2400 竖
        assertEquals(LayoutForm.Wide, layoutFormFor(800f, 360f))            // 2400×1080 横
        assertEquals(LayoutForm.CompactPortrait, layoutFormFor(393f, 698f)) // 1080×1920 竖
        assertEquals(LayoutForm.Wide, layoutFormFor(698f, 393f))            // 1920×1080 横
    }

    @Test
    fun `short landscape windows move the dock to the bottom`() {
        assertEquals(LayoutForm.CompactPortrait, layoutFormFor(582f, 262f)) // 1600×720 旧机横屏
        // 比例不到 2.0 的矮窗口（分屏）仍走 Square，dock 会自动收成仅图标。
        assertEquals(LayoutForm.Square, layoutFormFor(500f, 260f))
    }

    @Test
    fun `invalid dimensions fall back to the conservative square form`() {
        assertEquals(LayoutForm.Square, layoutFormFor(0f, 0f))
        assertEquals(LayoutForm.Square, layoutFormFor(-1f, 500f))
    }
}
