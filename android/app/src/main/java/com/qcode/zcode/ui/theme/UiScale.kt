package com.qcode.zcode.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/**
 * 尺寸与布局适配：同一个 APK 在不同分辨率、不同屏幕比例的机器上都能用。
 *
 * 原来的两档设计只服务 Q25（720×720，约 497dp）和 P26（1440×1440，约 554dp）两台方屏：
 * 短边 < 520dp 用 1.0，≥ 520dp 用 1.1。换成手机、平板、横屏、桌面窗口就不合适了——
 * 短边 360dp 的手机外壳偏小、800dp 的平板外壳偏大，而且恒定的左侧 dock 在竖屏上很浪费。
 *
 * 现在分两层：
 * 1. [uiScaleFor]：连续的缩放倍数，按窗口短边线性插值并上下限夹住。
 *    Q25 的 497dp → 1.0、P26 的 554dp → 1.1（保持原来的物理大小一致），
 *    其间线性插值；更小/更大的屏夹在 [MIN_UI_SCALE, MAX_UI_SCALE] 里，避免无限放大或缩到摸不着。
 * 2. [layoutFormFor]：按窗口宽度选布局形态（见 [LayoutForm]）。
 *    方屏维持左侧 dock；窄竖屏（手机、折叠屏外屏）把 dock 挪到底部；
 *    宽屏/横屏（平板、折叠屏内屏）保留左侧 dock 但给内容区限宽居中，免得对话文字拉成一整行。
 *    只用宽度作主要判据，是因为软键盘弹出只压缩高度、不动宽度——
 *    否则在折叠屏上打字时形态会来回跳。Activity 已声明 configChanges，展开/折叠只重组不重建。
 *
 * 3. [layoutFormFor] 还会识别「矮窗口」：横屏但高度不到 [SHORT_HEIGHT_DP] 时，左侧 dock 放不下
 *    六项带字，改用底部横排 dock，把高度让给正文（旧机横屏、多窗口里常见）。
 *
 * 缩放只作用在外壳尺寸（[Dp.scaled]、[TextUnit.scaled]）：dock、顶条、标签页、图标。
 * 正文的字体大小仍由用户在「设置 → 外观」里调，不跟着窗口缩放；细线、留白、手绘抖动幅度也不放大。
 * 两项判断都只看窗口实际大小，不看设备型号（P26 会把自己报成 Q25）。
 */
val LocalUiScale = staticCompositionLocalOf { 1f }

/** 基准短边：Q25 这一档，缩放为 1.0。 */
const val BASE_SHORT_SIDE_DP = 497f

/** 参考短边：P26 这一档，缩放为 1.1。两档之间线性插值。 */
const val REFERENCE_SHORT_SIDE_DP = 554f

/** P26 这一档的缩放倍数：两台方屏的物理长度之比。 */
const val REFERENCE_SCALE = 1.1f

/** 每 1dp 短边带来的缩放增量。 */
private val SCALE_PER_DP: Float = (REFERENCE_SCALE - 1f) / (REFERENCE_SHORT_SIDE_DP - BASE_SHORT_SIDE_DP)

/** 缩放下限：再小的屏也不能把 dock 缩到摸不着。 */
const val MIN_UI_SCALE = 0.9f

/** 缩放上限：大屏/桌面窗口上外壳也不要涨到占据半屏。 */
const val MAX_UI_SCALE = 1.25f

/**
 * 短边是多少 dp，该用几倍的外壳尺寸。
 *
 * 497dp → 1.0，554dp → 1.1，中间线性；两端夹在 [0.9, 1.25]。
 * 非正数按基准 1.0 处理（BoxWithConstraints 不会给出负值，但纯函数不该因此返回怪值）。
 */
fun uiScaleFor(shortSideDp: Float): Float {
    if (shortSideDp <= 0f) return 1f
    return (1f + (shortSideDp - BASE_SHORT_SIDE_DP) * SCALE_PER_DP).coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
}

/** 外壳布局形态。 */
enum class LayoutForm {
    /** 竖屏窄屏（如普通手机）：dock 在底部，内容占满上方。 */
    CompactPortrait,

    /** 接近正方（Q25 / P26）：dock 在左侧，内容占满右侧。 */
    Square,

    /** 横屏 / 平板 / 桌面窗口：dock 在左侧，内容限宽居中，避免长行。 */
    Wide,
}

/** 横屏判定：宽至少比高多 50%。 */
private const val LANDSCAPE_ASPECT = 1.5f

/** 横屏还要这么宽才算 Wide，否则方屏手机打字（高度被键盘压缩）会被误判成横屏。 */
private const val LANDSCAPE_MIN_WIDTH_DP = 600f

/** 宽度小于这个值一律用底部 dock（手机 / 折叠屏外屏 2616×1140，约 380dp 宽）。 */
const val COMPACT_WIDTH_DP = 480f

/** 宽度到这个值就算大屏（平板 / 折叠屏内屏 2480×2248，约 827dp 宽）。 */
const val LARGE_WIDTH_DP = 680f

/**
 * 高度低于这个值、且宽度大于高度时，左侧 dock 放不下六项带标签，改用底部 dock。
 * 经典例子：1600×720 的旧机横屏约 582×262dp；分屏的小窗口也落在这里。
 */
const val SHORT_HEIGHT_DP = 340f

/**
 * 按窗口宽高选布局形态。
 *
 * - 宽度 < 480dp，或「横屏且高度 < 340dp」→ [LayoutForm.CompactPortrait]（底部 dock）
 * - 宽度 ≥ 680dp，或「宽度 ≥ 600dp 且明显横屏」→ [LayoutForm.Wide]
 * - 其余（含 Q25/P26 方屏）→ [LayoutForm.Square]
 *
 * 判据以宽度为主：软键盘弹出只压缩高度，形态不会因此跳变。
 * 矮横屏那条例外是为了让 1600×720 这类旧机横屏用底部 dock——否则左侧竖排六项放不下。
 * 典型设备的落点：Q25 497×497、P26 554×554 → Square；
 * Find N5 外屏约 380×872 → CompactPortrait；内屏约 827×749 → Wide；
 * 普通手机 360×780 → CompactPortrait；平板 800×1280 → Wide。
 *
 * 宽高非正数时退回 [LayoutForm.Square]（最保守的形态）。
 */
fun layoutFormFor(widthDp: Float, heightDp: Float): LayoutForm {
    if (widthDp <= 0f || heightDp <= 0f) return LayoutForm.Square
    val landscape = widthDp > heightDp * LANDSCAPE_ASPECT && widthDp >= LANDSCAPE_MIN_WIDTH_DP
    // 矮横屏：左侧六项带字放不下（6×60dp 缩放后仍要 330dp），改用底部 dock。
    // 比例到 2.0 才算真横屏：方屏被软键盘压到 554×300（比例 1.85）时保持 Square 不动。
    val shortLandscape = widthDp >= heightDp * 2f && heightDp < SHORT_HEIGHT_DP
    return when {
        widthDp < COMPACT_WIDTH_DP -> LayoutForm.CompactPortrait
        landscape || widthDp >= LARGE_WIDTH_DP -> LayoutForm.Wide
        shortLandscape -> LayoutForm.CompactPortrait
        else -> LayoutForm.Square
    }
}

/** 按当前档位放大的尺寸。 */
@Composable
fun Dp.scaled(): Dp = this * LocalUiScale.current

/** 按当前档位放大的字号（只给外壳上那几处不是用户调的字用）。 */
@Composable
fun TextUnit.scaled(): TextUnit = this * LocalUiScale.current
