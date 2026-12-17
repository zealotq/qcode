package com.qcode.zcode.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 皮肤层：色值 + 形状 / 描边 / 底色 / 下划线 / 转圈。
 *
 * 2026-12-07 起按用户要求改回原厂观感：手绘歪边、双笔描边、马克笔高亮、手画下划线全部取消，
 * 换成标准圆角、单笔描边、圆角色块、直线和 Material 式转圈；色值对齐 ZCode 桌面版 Zai 主题。
 * 下面的 [sketchPath] / [wave] / [noise] 是历史手绘实现，现在无调用方，保留仅为方便回滚。
 * 所有公开 API 的名字和签名都没变，100 多处调用点一行都不用改。
 */
@Immutable
data class SketchColors(
    /** 墨线：描边的主笔，也是标题这类「用笔写」的字的颜色。 */
    val ink: Color,
    /** 补笔：主笔旁边那一道更淡的线。 */
    val inkEcho: Color,
    /** 细一点的墨线（分隔、次一级的描边）。 */
    val inkSoft: Color,
    /** 淡墨：没选中的标签、说明性的小字。 */
    val inkFaint: Color,
    /** 纸色：贴纸的边、浮起来的卡片。 */
    val paper: Color,
    val blue: Color,
    val red: Color,
    val yellow: Color,
    val green: Color,
    /** 马克笔高亮（已经带不透明度）：选中的标签页背后那一道。 */
    val highlight: Color,
    /** 选中项的底色：比高亮更淡、更中性的那一道，用在 dock 和列表的选中行上。 */
    val selectedInk: Color,
) {
    val isDark: Boolean get() = 0.2126f * ink.red + 0.7152f * ink.green + 0.0722f * ink.blue > 0.5f
}


private fun ink(value: Long, alpha: Float) = Color(value.toInt()).copy(alpha = alpha)

/**
 * 2026-12-07 起「原厂皮肤」：笔色改用 ZCode 桌面版 Zai 主题的原厂 token（见 Theme.kt 的 ZCodeColors），
 * 墨线即文字主色，纸色即表面色，蓝/红/黄/绿对应 accent / error / warning / success。
 * 手绘歪边、双笔描边、马克笔高亮这些视觉已取消，只保留这些色值作为语义色供调用方使用。
 */
internal val LightSketch = SketchColors(
    ink = ink(0xFF171717, 0.88f),
    inkEcho = ink(0xFF171717, 0.20f),
    inkSoft = ink(0xFF171717, 0.14f),
    inkFaint = ink(0xFF171717, 0.48f),
    paper = Color(0xFFFFFFFF),
    blue = Color(0xFF0066DD),
    red = Color(0xFFE03131),
    yellow = Color(0xFFE07B00),
    green = Color(0xFF1E8A3E),
    highlight = ink(0xFF0066DD, 0.12f),
    selectedInk = ink(0xFF0D0D0D, 0.06f),
)

internal val DarkSketch = SketchColors(
    ink = Color(0xFFF5F5F5),
    inkEcho = Color(0xFFF5F5F5).copy(alpha = 0.20f),
    inkSoft = Color(0xFFF5F5F5).copy(alpha = 0.14f),
    inkFaint = Color(0xFFD4D4D4).copy(alpha = 0.55f),
    paper = Color(0xFF202020),
    blue = Color(0xFF80BEFF),
    red = Color(0xFFFF5C5C),
    yellow = Color(0xFFFF8A30),
    green = Color(0xFF46BF72),
    highlight = ink(0xFF80BEFF, 0.14f),
    selectedInk = Color(0xFFFFFFFF).copy(alpha = 0.08f),
)

/**
 * E-Ink 皮肤（2026-12-09）：纯白底纯黑高对比，电子墨水无灰阶。
 * 和 [LightSketch] 的区别只在 inkFaint 更黑（0.70 vs 0.48）——纯白底上淡墨要够黑才看得清。
 */
internal val EinkSketch = SketchColors(
    ink = Color(0xFF000000),
    inkEcho = Color(0xFF000000).copy(alpha = 0.20f),
    inkSoft = Color(0xFF000000).copy(alpha = 0.14f),
    inkFaint = Color(0xFF000000).copy(alpha = 0.70f),
    paper = Color(0xFFFFFFFF),
    blue = Color(0xFF000000),
    red = Color(0xFF000000),
    yellow = Color(0xFF000000),
    green = Color(0xFF000000),
    highlight = Color(0xFF000000).copy(alpha = 0.12f),
    selectedInk = Color(0xFF000000).copy(alpha = 0.08f),
)

val LocalSketchColors = staticCompositionLocalOf { LightSketch }

object SketchTheme {
    val colors: SketchColors
        @Composable get() = LocalSketchColors.current
}

/** 伪随机（0..1）：同一个种子、同一个序号每次都给同一个数。 */
private fun noise(index: Int, seed: Int): Float {
    val x = sin((index + 1) * 12.9898 + (seed + 1) * 78.233) * 43758.5453
    return (x - kotlin.math.floor(x)).toFloat()
}

/** 沿着一条边弯一点点的波：按周长循环，首尾接得上。 */
private fun wave(t: Float, seed: Int): Float {
    val slow = sin(2.0 * PI * (3f * t + noise(1, seed))).toFloat()
    val quick = sin(2.0 * PI * (7f * t + noise(2, seed))).toFloat()
    return 0.62f * slow + 0.38f * quick
}

/**
 * 手绘感的圆角轮廓：四个角的半径略有不同，边也不是笔直的（向外或向内偏不超过 [wobble]）。
 * 沿周长取 96 个点连成一条闭合线。
 */
private fun sketchPath(size: Size, radius: Float, wobble: Float, seed: Int): Path {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return Path()
    val limit = min(w, h) / 2f
    val tl = (radius * (0.84f + 0.32f * noise(11, seed))).coerceIn(0f, limit)
    val tr = (radius * (0.84f + 0.32f * noise(12, seed))).coerceIn(0f, limit)
    val br = (radius * (0.84f + 0.32f * noise(13, seed))).coerceIn(0f, limit)
    val bl = (radius * (0.84f + 0.32f * noise(14, seed))).coerceIn(0f, limit)
    // 直边的长度和四段弧的长度；周长按这个分配采样点。
    val straight = max(0f, w - tr - tl) + max(0f, h - tr - br) + max(0f, w - br - bl) + max(0f, h - bl - tl)
    val arcs = (tl + tr + br + bl) * PI.toFloat() / 2f
    val total = straight + arcs
    val amp = min(wobble, limit * 0.25f)
    val path = Path()

    /** 走到周长的比例 [t] 处：返回点和朝外的法线。 */
    fun at(t: Float, out: FloatArray) {
        var s = t * total
        // 上边：从左上角的弧结束处到右上角的弧开始处。
        val top = max(0f, w - tr - tl)
        if (s < top) {
            val x = tl + s
            out[0] = x; out[1] = 0f; out[2] = 0f; out[3] = -1f
            return
        }
        s -= top
        var arc = tr * PI.toFloat() / 2f
        if (s < arc && tr > 0f) {
            val a = -PI.toFloat() / 2f + s / tr
            out[0] = w - tr + tr * cos(a); out[1] = tr + tr * sin(a); out[2] = cos(a); out[3] = sin(a)
            return
        }
        s -= arc
        val right = max(0f, h - tr - br)
        if (s < right) {
            val y = tr + s
            out[0] = w; out[1] = y; out[2] = 1f; out[3] = 0f
            return
        }
        s -= right
        arc = br * PI.toFloat() / 2f
        if (s < arc && br > 0f) {
            val a = s / br
            out[0] = w - br + br * cos(a); out[1] = h - br + br * sin(a); out[2] = cos(a); out[3] = sin(a)
            return
        }
        s -= arc
        val bottom = max(0f, w - br - bl)
        if (s < bottom) {
            val x = w - br - s
            out[0] = x; out[1] = h; out[2] = 0f; out[3] = 1f
            return
        }
        s -= bottom
        arc = bl * PI.toFloat() / 2f
        if (s < arc && bl > 0f) {
            val a = PI.toFloat() / 2f + s / bl
            out[0] = bl + bl * cos(a); out[1] = h - bl + bl * sin(a); out[2] = cos(a); out[3] = sin(a)
            return
        }
        s -= arc
        val left = max(0f, h - bl - tl)
        if (s < left) {
            val y = h - bl - s
            out[0] = 0f; out[1] = y; out[2] = -1f; out[3] = 0f
            return
        }
        s -= left
        val a = PI.toFloat() + (if (tl > 0f) s / tl else 0f)
        out[0] = tl + tl * cos(a); out[1] = tl + tl * sin(a); out[2] = cos(a); out[3] = sin(a)
    }

    val point = FloatArray(4)
    val steps = 96
    for (i in 0 until steps) {
        val t = i.toFloat() / steps
        at(t, point)
        val d = amp * wave(t, seed)
        // 墨线别画出边界：只往里偏，往外偏的那一半收掉。
        val off = if (d > 0f) d * 0.35f else d
        val x = (point[0] + point[2] * off).coerceIn(0f, w)
        val y = (point[1] + point[3] * off).coerceIn(0f, h)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/**
 * 标准圆角形状（原厂皮肤，2026-12-07 起）。
 * [seed] / [wobble] 保留签名是为了不动 100 多处调用点，现已忽略——不再有手绘抖动。
 */
fun sketchShape(radius: Dp, seed: Int = 1, wobble: Dp = 1.dp): Shape = RoundedCornerShape(radius)

/** 标准圆形；[seed] / [wobble] 同样保留签名、已忽略。 */
fun sketchCircle(seed: Int = 1, wobble: Dp = 1.dp): Shape = CircleShape

/** 记住一个形状：同一个种子不要每次重组都造一个新的（新对象会让底色和描边重画）。 */
@Composable
fun rememberSketchShape(radius: Dp, seed: Int = 1, wobble: Dp = 1.dp): Shape =
    remember(radius, seed, wobble) { sketchShape(radius, seed, wobble) }

@Composable
fun rememberSketchCircle(seed: Int = 1, wobble: Dp = 1.dp): Shape =
    remember(seed, wobble) { sketchCircle(seed, wobble) }

private fun Shape.toPath(size: Size, direction: LayoutDirection, density: Density): Path =
    when (val outline = createOutline(size, direction, density)) {
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Generic -> outline.path
    }

/**
 * 标准单笔描边（原厂皮肤，2026-12-07 起）：贴着 [shape] 描一圈，不再补第二道淡墨。
 * [echo] / [seed] 保留签名是为了不动调用点，现已忽略。
 */
fun Modifier.sketchBorder(
    shape: Shape,
    color: Color,
    width: Dp = 1.2.dp,
    echo: Color? = null,
    seed: Int = 1,
): Modifier = this.drawWithCache {
    val path = shape.toPath(size, layoutDirection, this)
    val w = width.toPx()
    val inset = w / 2f
    onDrawBehind {
        translate(inset, inset) {
            scale((size.width - 2 * inset) / size.width, (size.height - 2 * inset) / size.height, Offset.Zero) {
                drawPath(path, color, style = Stroke(w))
            }
        }
    }
}

/** 给一个矩形区域画标准圆角框（原厂皮肤）。 echo / seed 保留签名、已忽略。 */
fun Modifier.sketchFrame(
    radius: Dp = 12.dp,
    color: Color,
    width: Dp = 1.2.dp,
    echo: Color? = null,
    seed: Int = 1,
): Modifier = this.drawWithCache {
    val path = RoundedCornerShape(radius).toPath(size, layoutDirection, this)
    val w = width.toPx()
    val inset = w / 2f
    onDrawBehind {
        translate(inset, inset) {
            scale((size.width - 2 * inset) / size.width, (size.height - 2 * inset) / size.height, Offset.Zero) {
                drawPath(path, color, style = Stroke(w))
            }
        }
    }
}

/**
 * 标准圆角底色（原厂皮肤，2026-12-07 起）：在控件背后铺一块圆角色块，不再画不齐的马克笔痕迹。
 * [seed] 保留签名、已忽略。
 */
fun Modifier.markerHighlight(color: Color, seed: Int = 1, radius: Dp = 6.dp): Modifier = this.drawBehind {
    val r = min(with(this) { radius.toPx() }, min(size.width, size.height) / 2f)
    drawRoundRect(color = color, cornerRadius = CornerRadius(r, r))
}

/** 标准下划线（原厂皮肤）：一条直线；[progress] 用来做成动画，从左往右画出来。 amplitude / seed 已忽略。 */
fun Modifier.squiggleUnderline(color: Color, width: Dp = 1.4.dp, amplitude: Dp = 1.dp, seed: Int = 1, progress: Float = 1f): Modifier =
    this.drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width * progress, size.height / 2f),
            strokeWidth = with(this) { width.toPx() },
            cap = StrokeCap.Round,
        )
    }

/**
 * 标准转圈（原厂皮肤，2026-12-07 起）：单段圆弧匀速旋转，和 Material 的进度指示一致。
 * 原先是两段不等长、带抖动的「手绘弧」，已取消。
 */
@Composable
fun SketchSpinner(modifier: Modifier = Modifier, color: Color = SketchTheme.colors.ink, size: Dp = 16.dp, strokeWidth: Dp = 1.6.dp) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        val r = (this.size.minDimension - stroke) / 2f
        drawArc(
            color,
            startAngle = angle,
            sweepAngle = 280f,
            useCenter = false,
            style = Stroke(stroke, cap = StrokeCap.Round),
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(r * 2, r * 2),
        )
    }
}

/** 在一块区域里画一个小圆点（状态标记）。 */
fun DrawScope.dot(color: Color, radius: Float, center: Offset = Offset(size.width / 2f, size.height / 2f)) {
    drawCircle(color, radius, center)
}
