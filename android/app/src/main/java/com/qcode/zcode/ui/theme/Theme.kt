package com.qcode.zcode.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

/**
 * ZCode 官方主题（Zai Light / Zai Dark）。
 *
 * 色值取自 ZCode 源码 `packages/ui/src/styles.css` 的 `.theme-zai-light` / `.theme-zai-dark`；
 * 字号对应它强制的 `text-ui-*` 刻度（基准 14px）。这样原生界面和桌面版的观感一致。
 * 清单见 `docs/design/02-ZCode桌面版界面清单.md` §1。
 */

private fun hex(value: Long) = Color(value.toInt())
private fun rgba(value: Long, alpha: Float) = Color(value.toInt()).copy(alpha = alpha)

/** Material 之外还需要语义色，按 ZCode 的 token 原样命名（去掉 `--color-` 前缀）。 */
@Immutable
data class ZCodeColors(
    val brand: Color,
    val accent: Color,
    val accentForeground: Color,
    /** 表面：轻微叠色，用于 hover / 选中之外的弱层次。 */
    val surface: Color,
    val surfaceHover: Color,
    val hover: Color,
    val selected: Color,
    val userMessageBubble: Color,
    val panel: Color,
    val card: Color,
    val tab: Color,
    val tabActive: Color,
    val tag: Color,
    val menu: Color,
    val menuHover: Color,
    val tooltip: Color,
    val tooltipForeground: Color,
    /** 图表色 `--color-usage-chart-1..5`：上下文来源的分段条和套餐额度条用。 */
    val usageChart1: Color,
    val usageChart2: Color,
    val usageChart3: Color,
    val usageChart4: Color,
    val usageChart5: Color,
    val toast: Color,
    val foregroundSubtle: Color,
    val foregroundSubtlest: Color,
    val borderHover: Color,
    val success: Color,
    val successForeground: Color,
    val successSurface: Color,
    val successSurfaceForeground: Color,
    val warning: Color,
    val warningForeground: Color,
    val warningSurface: Color,
    val warningSurfaceForeground: Color,
    val destructiveSurface: Color,
    val destructiveSurfaceForeground: Color,
    val interactionConfirmationSurface: Color,
    val interactionConfirmationForeground: Color,
    val interactionAskSurface: Color,
    val interactionAskForeground: Color,
    val idleTask: Color,
    val idleTaskSurface: Color,
    val markdownInlineCode: Color,
    val iconBlue: Color,
    val iconPurple: Color,
    val terminal: Color,
    /** 提及标签的颜色（输入框里的标签和气泡里的标记），按类别各一种。 */
    val fileNode: Color,
    val fileNodeBackground: Color,
    val skillNode: Color,
    val skillNodeBackground: Color,
    val commandNode: Color,
    val commandNodeBackground: Color,
    val subagentNode: Color,
    val subagentNodeBackground: Color,
    val sessionNode: Color,
    val sessionNodeBackground: Color,
    val pluginNode: Color,
    val pluginNodeBackground: Color,
    /** 是不是深色皮肤（显式声明，不再靠 brand 色值猜——本地皮肤的 brand 五花八门）。 */
    val isDark: Boolean,
)

private val Neutral900 = hex(0xFF171717)
private val Neutral600 = hex(0xFF525252)
private val Neutral300 = hex(0xFFD4D4D4)
private val Neutral100 = hex(0xFFF5F5F5)

/**
 * 界面皮肤（2026-12-09）。7 套：原有 Zai（System/Dark/Light 走 [LightZCode]/[DarkZCode]）+
 * 5 套 omarchy 系（Omarchy/Tokyo/Gruvbox/QWatermark/Terminal）+ 2 套新增（OmLight 浅色 / Eink 电子墨水）。
 * 每套皮肤一个 [SkinPalette] 色板 + 一套 [ZCodeColors] 语义色。
 */
enum class Skin { Zai, Omarchy, Tokyo, Gruvbox, QWatermark, Terminal, OmLight, Eink }

/** 一套皮肤的色板（Material ColorScheme 的色值来源）。 */
private data class SkinPalette(
    val background: Color,
    val foreground: Color,
    val border: Color,
    val borderHover: Color,
    val primary: Color,
    val onPrimary: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainerLowest: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val dark: Boolean,
)

private fun paletteOf(skin: Skin): SkinPalette = when (skin) {
    Skin.Zai -> SkinPalette(
        background = hex(0xFF161616), foreground = Neutral100,
        border = rgba(0xFFFFFF, 0.10f), borderHover = rgba(0xFFFFFF, 0.15f),
        primary = hex(0xFFFFFFFF), onPrimary = hex(0xFF000000),
        surfaceContainer = hex(0xFF202020), surfaceContainerHigh = hex(0xFF2B2B2B), surfaceContainerHighest = hex(0xFF363636),
        surfaceContainerLow = hex(0xFF1B1B1B), surfaceContainerLowest = hex(0xFF111111),
        surface = hex(0xFF2B2B2B), surfaceVariant = hex(0xFF161616), onSurfaceVariant = Neutral300,
        tertiary = hex(0xFF80BEFF), onTertiary = hex(0xFF000000), tertiaryContainer = hex(0xFF001D3D),
        error = hex(0xFFFF5C5C), onError = hex(0xFFFFFFFF), errorContainer = rgba(0xFF5C5C, 0.16f), onErrorContainer = hex(0xFFFF8585),
        dark = true,
    )
    Skin.Omarchy, Skin.QWatermark -> SkinPalette(
        background = hex(0xFF1E1E2E), foreground = hex(0xFFCDD6F4),
        border = rgba(0xFFCDD6F4, 0.12f), borderHover = rgba(0xFFCDD6F4, 0.18f),
        primary = hex(0xFFF9E2AF), onPrimary = hex(0xFF1E1E2E),
        surfaceContainer = hex(0xFF313244), surfaceContainerHigh = hex(0xFF3B3D52), surfaceContainerHighest = hex(0xFF45475A),
        surfaceContainerLow = hex(0xFF262637), surfaceContainerLowest = hex(0xFF181825),
        surface = hex(0xFF2A2A3C), surfaceVariant = hex(0xFF1E1E2E), onSurfaceVariant = hex(0xFFA6ADC8),
        tertiary = hex(0xFF89B4FA), onTertiary = hex(0xFF1E1E2E), tertiaryContainer = hex(0xFF262637),
        error = hex(0xFFF38BA8), onError = hex(0xFF1E1E2E), errorContainer = rgba(0xFFF38BA8, 0.16f), onErrorContainer = hex(0xFFF38BA8),
        dark = true,
    )
    Skin.Tokyo -> SkinPalette(
        background = hex(0xFF1A1B26), foreground = hex(0xFFC0CAF5),
        border = rgba(0xFFC0CAF5, 0.12f), borderHover = rgba(0xFFC0CAF5, 0.18f),
        primary = hex(0xFF7AA2F7), onPrimary = hex(0xFF1A1B26),
        surfaceContainer = hex(0xFF24283B), surfaceContainerHigh = hex(0xFF2F3447), surfaceContainerHighest = hex(0xFF3B4261),
        surfaceContainerLow = hex(0xFF1F2335), surfaceContainerLowest = hex(0xFF16161E),
        surface = hex(0xFF24283B), surfaceVariant = hex(0xFF1A1B26), onSurfaceVariant = hex(0xFF565F89),
        tertiary = hex(0xFFBB9AF7), onTertiary = hex(0xFF1A1B26), tertiaryContainer = hex(0xFF24283B),
        error = hex(0xFFF7768E), onError = hex(0xFF1A1B26), errorContainer = rgba(0xFFF7768E, 0.16f), onErrorContainer = hex(0xFFF7768E),
        dark = true,
    )
    Skin.Gruvbox -> SkinPalette(
        background = hex(0xFF282828), foreground = hex(0xFFEBDBB2),
        border = rgba(0xFFEBDBB2, 0.12f), borderHover = rgba(0xFFEBDBB2, 0.18f),
        primary = hex(0xFFFE8019), onPrimary = hex(0xFF282828),
        surfaceContainer = hex(0xFF3C3836), surfaceContainerHigh = hex(0xFF504945), surfaceContainerHighest = hex(0xFF665C54),
        surfaceContainerLow = hex(0xFF32302F), surfaceContainerLowest = hex(0xFF1D2021),
        surface = hex(0xFF3C3836), surfaceVariant = hex(0xFF282828), onSurfaceVariant = hex(0xFFA89984),
        tertiary = hex(0xFF83A598), onTertiary = hex(0xFF282828), tertiaryContainer = hex(0xFF32302F),
        error = hex(0xFFFB4934), onError = hex(0xFF282828), errorContainer = rgba(0xFFFB4934, 0.16f), onErrorContainer = hex(0xFFFB4934),
        dark = true,
    )
    Skin.Terminal -> SkinPalette(
        background = hex(0xFF11111B), foreground = hex(0xFFCDD6F4),
        border = rgba(0xFFCDD6F4, 0.12f), borderHover = rgba(0xFFCDD6F4, 0.18f),
        primary = hex(0xFFF9E2AF), onPrimary = hex(0xFF11111B),
        surfaceContainer = hex(0xFF1E1E2E), surfaceContainerHigh = hex(0xFF2A2A3C), surfaceContainerHighest = hex(0xFF313244),
        surfaceContainerLow = hex(0xFF181825), surfaceContainerLowest = hex(0xFF11111B),
        surface = hex(0xFF1E1E2E), surfaceVariant = hex(0xFF11111B), onSurfaceVariant = hex(0xFFA6ADC8),
        tertiary = hex(0xFF89B4FA), onTertiary = hex(0xFF11111B), tertiaryContainer = hex(0xFF181825),
        error = hex(0xFFF38BA8), onError = hex(0xFF11111B), errorContainer = rgba(0xFFF38BA8, 0.16f), onErrorContainer = hex(0xFFF38BA8),
        dark = true,
    )
    Skin.OmLight -> SkinPalette(
        background = hex(0xFFEFF1F5), foreground = hex(0xFF3C3E52),
        border = rgba(0xFF3C3E52, 0.14f), borderHover = rgba(0xFF3C3E52, 0.22f),
        primary = hex(0xFFDF8E1D), onPrimary = hex(0xFFEFF1F5),
        surfaceContainer = hex(0xFFE6E9EF), surfaceContainerHigh = hex(0xFFDCE0E8), surfaceContainerHighest = hex(0xFFCCD0DA),
        surfaceContainerLow = hex(0xFFE9ECF1), surfaceContainerLowest = hex(0xFFFFFFFF),
        surface = hex(0xFFFFFFFF), surfaceVariant = hex(0xFFEFF1F5), onSurfaceVariant = hex(0xFF6C6F85),
        tertiary = hex(0xFF1E66F5), onTertiary = hex(0xFFEFF1F5), tertiaryContainer = hex(0xFFE9ECF1),
        error = hex(0xFFD20F39), onError = hex(0xFFEFF1F5), errorContainer = rgba(0xFFD20F39, 0.12f), onErrorContainer = hex(0xFFD20F39),
        dark = false,
    )
    Skin.Eink -> SkinPalette(
        background = hex(0xFFFFFFFF), foreground = hex(0xFF000000),
        border = rgba(0xFF000000, 0.30f), borderHover = rgba(0xFF000000, 0.45f),
        primary = hex(0xFF000000), onPrimary = hex(0xFFFFFFFF),
        surfaceContainer = hex(0xFFF2F2F2), surfaceContainerHigh = hex(0xFFE8E8E8), surfaceContainerHighest = hex(0xDDDDDD),
        surfaceContainerLow = hex(0xFAFAFA), surfaceContainerLowest = hex(0xFFFFFFFF),
        surface = hex(0xFFFFFFFF), surfaceVariant = hex(0xFFFFFFFF), onSurfaceVariant = hex(0xFF333333),
        tertiary = hex(0xFF000000), onTertiary = hex(0xFFFFFFFF), tertiaryContainer = hex(0xFFF2F2F2),
        error = hex(0xFF000000), onError = hex(0xFFFFFFFF), errorContainer = rgba(0xFF000000, 0.12f), onErrorContainer = hex(0xFF000000),
        dark = false,
    )
}

private fun material(dark: Boolean): ColorScheme = materialFor(skinOf(dark))

private fun skinOf(dark: Boolean): Skin = if (dark) Skin.Zai else Skin.Zai

private fun materialFor(skin: Skin): ColorScheme {
    val p = paletteOf(skin)
    val builder = if (p.dark) darkColorScheme(primary = p.primary, onPrimary = p.onPrimary)
    else lightColorScheme(primary = p.primary, onPrimary = p.onPrimary)
    return builder
        .copy(
            primaryContainer = p.surfaceContainerHigh,
            onPrimaryContainer = p.foreground,
            secondaryContainer = p.surfaceContainerHigh,
            onSecondaryContainer = p.foreground,
            tertiary = p.tertiary,
            onTertiary = p.onTertiary,
            tertiaryContainer = p.tertiaryContainer,
            onTertiaryContainer = p.tertiary,
            error = p.error,
            onError = p.onError,
            errorContainer = p.errorContainer,
            onErrorContainer = p.onErrorContainer,
            background = p.background,
            onBackground = p.foreground,
            surface = p.surface,
            onSurface = p.foreground,
            surfaceVariant = p.surfaceVariant,
            onSurfaceVariant = p.onSurfaceVariant,
            outline = p.border,
            outlineVariant = p.borderHover,
            inverseSurface = p.foreground,
            inverseOnSurface = p.background,
            surfaceTint = Color.Transparent,
            surfaceBright = p.surface,
            surfaceDim = p.background,
            surfaceContainerLowest = p.surfaceContainerLowest,
            surfaceContainerLow = p.surfaceContainerLow,
            surfaceContainer = p.surfaceContainer,
            surfaceContainerHigh = p.surfaceContainerHigh,
            surfaceContainerHighest = p.surfaceContainerHighest,
        )
}

private val LightZCode = ZCodeColors(
    brand = hex(0xFF000000),
    isDark = false,
    accent = hex(0xFFEBF4FF),
    accentForeground = hex(0xFF0066DD),
    surface = rgba(0x0D0D0D, 0.03f),
    surfaceHover = rgba(0x0D0D0D, 0.05f),
    hover = rgba(0x0D0D0D, 0.05f),
    selected = rgba(0x0D0D0D, 0.05f),
    userMessageBubble = rgba(0x0D0D0D, 0.05f),
    panel = hex(0xFFFFFFFF),
    card = hex(0xFFFFFFFF),
    tab = hex(0xFFF0F0F0),
    tabActive = hex(0xFFFFFFFF),
    tag = hex(0xFFE6E6E6),
    menu = hex(0xFFFFFFFF),
    menuHover = hex(0xFFF0F0F0),
    tooltip = hex(0xFFF0F0F0),
    toast = hex(0xFFFFFFFF),
    foregroundSubtle = Neutral900.copy(alpha = 0.70f),
    foregroundSubtlest = Neutral900.copy(alpha = 0.40f),
    borderHover = rgba(0x0D0D0D, 0.15f),
    success = hex(0xFF1E8A3E),
    successForeground = hex(0xFFFFFFFF),
    successSurface = hex(0xFFEAF7EE),
    successSurfaceForeground = hex(0xFF166B32),
    warning = hex(0xFFE07B00),
    warningForeground = hex(0xFFFFFFFF),
    warningSurface = rgba(0xE07B00, 0.12f),
    warningSurfaceForeground = hex(0xFF914E00),
    destructiveSurface = rgba(0xE03131, 0.10f),
    destructiveSurfaceForeground = hex(0xFFB42020),
    interactionConfirmationSurface = hex(0xFFEAF7EE),
    interactionConfirmationForeground = hex(0xFF166B32),
    interactionAskSurface = hex(0xFFEBF4FF),
    interactionAskForeground = hex(0xFF0066DD),
    idleTask = hex(0xFF9E77ED),
    idleTaskSurface = hex(0xFFF5F3FF),
    markdownInlineCode = rgba(0x0D0D0D, 0.06f),
    iconBlue = hex(0xFF0066DD),
    iconPurple = hex(0xFF7453B0),
    terminal = hex(0xFF1B1B1F),
    fileNode = hex(0xFF1A70B8),
    fileNodeBackground = rgba(0x1A70B8, 0.10f),
    skillNode = hex(0xFF7453B0),
    skillNodeBackground = rgba(0x7453B0, 0.10f),
    commandNode = hex(0xFF566270),
    commandNodeBackground = rgba(0x566270, 0.10f),
    subagentNode = hex(0xFF6F7A2F),
    subagentNodeBackground = rgba(0x6F7A2F, 0.10f),
    sessionNode = hex(0xFF14807A),
    sessionNodeBackground = rgba(0x14807A, 0.10f),
    pluginNode = hex(0xFFB87A1A),
    pluginNodeBackground = rgba(0xB87A1A, 0.10f),
    tooltipForeground = hex(0xFF0D0D0D),
    usageChart1 = hex(0xFF0B7FFF),
    usageChart2 = hex(0xFF1E8A3E),
    usageChart3 = hex(0xFF9E77ED),
    usageChart4 = hex(0xFFE03131),
    usageChart5 = hex(0xFFE07B00),
)

private val DarkZCode = LightZCode.copy(
    brand = hex(0xFFFFFFFF),
    isDark = true,
    accent = hex(0xFF001D3D),
    accentForeground = hex(0xFF80BEFF),
    surface = rgba(0xFFFFFF, 0.05f),
    surfaceHover = rgba(0xFFFFFF, 0.10f),
    hover = rgba(0xFFFFFF, 0.05f),
    selected = rgba(0xFFFFFF, 0.10f),
    userMessageBubble = rgba(0xFFFFFF, 0.08f),
    panel = hex(0xFF202020),
    card = hex(0xFF2B2B2B),
    tab = hex(0xFF202020),
    tabActive = hex(0xFF161616),
    tag = hex(0xFF363636),
    menu = hex(0xFF2B2B2B),
    menuHover = hex(0xFF363636),
    tooltip = hex(0xFF2B2B2B),
    toast = hex(0xFF2B2B2B),
    foregroundSubtle = Neutral300.copy(alpha = 0.60f),
    foregroundSubtlest = Neutral300.copy(alpha = 0.30f),
    borderHover = rgba(0xFFFFFF, 0.15f),
    success = hex(0xFF46BF72),
    successForeground = hex(0xFF000000),
    successSurface = rgba(0x46BF72, 0.16f),
    successSurfaceForeground = hex(0xFF87D9A4),
    warning = hex(0xFFFF8A30),
    warningForeground = hex(0xFF000000),
    warningSurface = rgba(0xFF8A30, 0.16f),
    warningSurfaceForeground = hex(0xFFFFA159),
    destructiveSurface = rgba(0xFF5C5C, 0.16f),
    destructiveSurfaceForeground = hex(0xFFFF8585),
    interactionConfirmationSurface = rgba(0x46BF72, 0.16f),
    interactionConfirmationForeground = hex(0xFF87D9A4),
    interactionAskSurface = hex(0xFF001D3D),
    interactionAskForeground = hex(0xFF80BEFF),
    idleTask = hex(0xFF7B5CE5),
    idleTaskSurface = hex(0xFF160D38),
    markdownInlineCode = rgba(0xFFFFFF, 0.08f),
    iconBlue = hex(0xFF80BEFF),
    iconPurple = hex(0xFFBDA5E6),
    terminal = hex(0xFF161616),
    fileNode = hex(0xFF8FC5EF),
    fileNodeBackground = rgba(0x70AEE0, 0.16f),
    skillNode = hex(0xFFBDA5E6),
    skillNodeBackground = rgba(0xA689DA, 0.16f),
    commandNode = hex(0xFFB5C0CC),
    commandNodeBackground = rgba(0x9AA6B4, 0.14f),
    subagentNode = hex(0xFFC8CD90),
    subagentNodeBackground = rgba(0xB7BD75, 0.16f),
    sessionNode = hex(0xFF93D8D2),
    sessionNodeBackground = rgba(0x68C4BC, 0.16f),
    pluginNode = hex(0xFFEFC58F),
    pluginNodeBackground = rgba(0xE0AE70, 0.16f),
    tooltipForeground = hex(0xFFF8F8F8),
    usageChart1 = hex(0xFF4099FF),
    usageChart2 = hex(0xFF46BF72),
    usageChart3 = hex(0xFF7B5CE5),
    usageChart4 = hex(0xFFFF5C5C),
    usageChart5 = hex(0xFFFF8A30),
)

val LocalZCodeColors = staticCompositionLocalOf { LightZCode }

/**
 * omarchy 皮肤的语义色（Catppuccin Mocha）。结构照 [DarkZCode]，色值换成 Mocha：
 * 暖黑底 #1e1e2e、橙黄强调 #f9e2af、蓝 #89b4fa、绿 #a6e3a1、紫 #cba6f7、红 #f38ba8、文字 #cdd6f4。
 */
private val OmarchyDark = DarkZCode.copy(
    brand = hex(0xFFF9E2AF),
    accent = hex(0xFF313244),
    accentForeground = hex(0xFFF9E2AF),
    surface = rgba(0xFFCDD6F4, 0.05f),
    surfaceHover = rgba(0xFFCDD6F4, 0.10f),
    hover = rgba(0xFFCDD6F4, 0.05f),
    selected = rgba(0xFFCDD6F4, 0.10f),
    userMessageBubble = rgba(0xFFCDD6F4, 0.08f),
    panel = hex(0xFF1E1E2E),
    card = hex(0xFF2A2A3C),
    tab = hex(0xFF1E1E2E),
    tabActive = hex(0xFF313244),
    tag = hex(0xFF45475A),
    menu = hex(0xFF2A2A3C),
    menuHover = hex(0xFF313244),
    tooltip = hex(0xFF313244),
    toast = hex(0xFF313244),
    foregroundSubtle = hex(0xFFCDD6F4).copy(alpha = 0.70f),
    foregroundSubtlest = hex(0xFFCDD6F4).copy(alpha = 0.40f),
    borderHover = rgba(0xFFCDD6F4, 0.18f),
    success = hex(0xFFA6E3A1),
    successForeground = hex(0xFF1E1E2E),
    successSurface = rgba(0xFFA6E3A1, 0.16f),
    successSurfaceForeground = hex(0xFFA6E3A1),
    warning = hex(0xFFF9E2AF),
    warningForeground = hex(0xFF1E1E2E),
    warningSurface = rgba(0xFFF9E2AF, 0.16f),
    warningSurfaceForeground = hex(0xFFF9E2AF),
    destructiveSurface = rgba(0xFFF38BA8, 0.16f),
    destructiveSurfaceForeground = hex(0xFFF38BA8),
    interactionConfirmationSurface = rgba(0xFFA6E3A1, 0.16f),
    interactionConfirmationForeground = hex(0xFFA6E3A1),
    interactionAskSurface = hex(0xFF313244),
    interactionAskForeground = hex(0xFF89B4FA),
    idleTask = hex(0xFFCBA6F7),
    idleTaskSurface = hex(0xFF262637),
    markdownInlineCode = rgba(0xFFCDD6F4, 0.08f),
    iconBlue = hex(0xFF89B4FA),
    iconPurple = hex(0xFFCBA6F7),
    terminal = hex(0xFF1E1E2E),
    fileNode = hex(0xFF89B4FA),
    fileNodeBackground = rgba(0xFF89B4FA, 0.16f),
    skillNode = hex(0xFFCBA6F7),
    skillNodeBackground = rgba(0xFFCBA6F7, 0.16f),
    commandNode = hex(0xFFA6ADC8),
    commandNodeBackground = rgba(0xFFA6ADC8, 0.14f),
    subagentNode = hex(0xFFA6E3A1),
    subagentNodeBackground = rgba(0xFFA6E3A1, 0.16f),
    sessionNode = hex(0xFF94E2D5),
    sessionNodeBackground = rgba(0xFF94E2D5, 0.16f),
    pluginNode = hex(0xFFF9E2AF),
    pluginNodeBackground = rgba(0xFFF9E2AF, 0.16f),
    tooltipForeground = hex(0xFFCDD6F4),
    usageChart1 = hex(0xFF89B4FA),
    usageChart2 = hex(0xFFA6E3A1),
    usageChart3 = hex(0xFFCBA6F7),
    usageChart4 = hex(0xFFF38BA8),
    usageChart5 = hex(0xFFF9E2AF),
)

/**
 * 系统默认字体（Android 上是 Roboto / 系统 CJK）。
 *
 * 原先这里用内置的站酷庆科黄油体（马克笔手写体）。
 * 2026-12-07 按用户要求改回原厂字体：不再随包带 5.5MB 的 ttf，界面文字走系统字体，
 * 字形缺失、粗体、中文渲染都交给系统，观感与原生 Android 一致。
 * 只有代码块和等宽内容仍用等宽字体。
 */
/** Tokyo Night 皮肤的语义色（蓝紫冷调）。 */
private val TokyoDark = DarkZCode.copy(
    brand = hex(0xFF7AA2F7),
    accent = hex(0xFF24283B),
    accentForeground = hex(0xFF7AA2F7),
    surface = rgba(0xFFC0CAF5, 0.05f),
    surfaceHover = rgba(0xFFC0CAF5, 0.10f),
    hover = rgba(0xFFC0CAF5, 0.05f),
    selected = rgba(0xFFC0CAF5, 0.10f),
    userMessageBubble = rgba(0xFFC0CAF5, 0.08f),
    panel = hex(0xFF1A1B26),
    card = hex(0xFF24283B),
    tab = hex(0xFF1A1B26),
    tabActive = hex(0xFF24283B),
    tag = hex(0xFF3B4261),
    menu = hex(0xFF24283B),
    menuHover = hex(0xFF2F3447),
    tooltip = hex(0xFF24283B),
    toast = hex(0xFF24283B),
    foregroundSubtle = hex(0xFFC0CAF5).copy(alpha = 0.70f),
    foregroundSubtlest = hex(0xFFC0CAF5).copy(alpha = 0.40f),
    borderHover = rgba(0xFFC0CAF5, 0.18f),
    success = hex(0xFF9ECE6A),
    successForeground = hex(0xFF1A1B26),
    successSurface = rgba(0xFF9ECE6A, 0.16f),
    successSurfaceForeground = hex(0xFF9ECE6A),
    warning = hex(0xFFE0AF68),
    warningForeground = hex(0xFF1A1B26),
    warningSurface = rgba(0xFFE0AF68, 0.16f),
    warningSurfaceForeground = hex(0xFFE0AF68),
    destructiveSurface = rgba(0xFFF7768E, 0.16f),
    destructiveSurfaceForeground = hex(0xFFF7768E),
    interactionConfirmationSurface = rgba(0xFF9ECE6A, 0.16f),
    interactionConfirmationForeground = hex(0xFF9ECE6A),
    interactionAskSurface = hex(0xFF24283B),
    interactionAskForeground = hex(0xFF7AA2F7),
    idleTask = hex(0xFFBB9AF7),
    idleTaskSurface = hex(0xFF1F2335),
    markdownInlineCode = rgba(0xFFC0CAF5, 0.08f),
    iconBlue = hex(0xFF7AA2F7),
    iconPurple = hex(0xFFBB9AF7),
    terminal = hex(0xFF1A1B26),
    fileNode = hex(0xFF7AA2F7),
    fileNodeBackground = rgba(0xFF7AA2F7, 0.16f),
    skillNode = hex(0xFFBB9AF7),
    skillNodeBackground = rgba(0xFFBB9AF7, 0.16f),
    commandNode = hex(0xFF565F89),
    commandNodeBackground = rgba(0xFF565F89, 0.14f),
    subagentNode = hex(0xFF9ECE6A),
    subagentNodeBackground = rgba(0xFF9ECE6A, 0.16f),
    sessionNode = hex(0xFF7DCFFF),
    sessionNodeBackground = rgba(0xFF7DCFFF, 0.16f),
    pluginNode = hex(0xFFE0AF68),
    pluginNodeBackground = rgba(0xFFE0AF68, 0.16f),
    tooltipForeground = hex(0xFFC0CAF5),
    usageChart1 = hex(0xFF7AA2F7),
    usageChart2 = hex(0xFF9ECE6A),
    usageChart3 = hex(0xFFBB9AF7),
    usageChart4 = hex(0xFFF7768E),
    usageChart5 = hex(0xFFE0AF68),
)

/** Gruvbox 皮肤的语义色（暖棕老终端）。 */
private val GruvboxDark = DarkZCode.copy(
    brand = hex(0xFFFE8019),
    accent = hex(0xFF3C3836),
    accentForeground = hex(0xFFFE8019),
    surface = rgba(0xFFEBDBB2, 0.05f),
    surfaceHover = rgba(0xFFEBDBB2, 0.10f),
    hover = rgba(0xFFEBDBB2, 0.05f),
    selected = rgba(0xFFEBDBB2, 0.10f),
    userMessageBubble = rgba(0xFFEBDBB2, 0.08f),
    panel = hex(0xFF282828),
    card = hex(0xFF3C3836),
    tab = hex(0xFF282828),
    tabActive = hex(0xFF3C3836),
    tag = hex(0xFF504945),
    menu = hex(0xFF3C3836),
    menuHover = hex(0xFF504945),
    tooltip = hex(0xFF3C3836),
    toast = hex(0xFF3C3836),
    foregroundSubtle = hex(0xFFEBDBB2).copy(alpha = 0.70f),
    foregroundSubtlest = hex(0xFFEBDBB2).copy(alpha = 0.40f),
    borderHover = rgba(0xFFEBDBB2, 0.18f),
    success = hex(0xFFB8BB26),
    successForeground = hex(0xFF282828),
    successSurface = rgba(0xFFB8BB26, 0.16f),
    successSurfaceForeground = hex(0xFFB8BB26),
    warning = hex(0xFFFABD2F),
    warningForeground = hex(0xFF282828),
    warningSurface = rgba(0xFFFABD2F, 0.16f),
    warningSurfaceForeground = hex(0xFFFABD2F),
    destructiveSurface = rgba(0xFFFB4934, 0.16f),
    destructiveSurfaceForeground = hex(0xFFFB4934),
    interactionConfirmationSurface = rgba(0xFFB8BB26, 0.16f),
    interactionConfirmationForeground = hex(0xFFB8BB26),
    interactionAskSurface = hex(0xFF3C3836),
    interactionAskForeground = hex(0xFF83A598),
    idleTask = hex(0xFFD3869B),
    idleTaskSurface = hex(0xFF32302F),
    markdownInlineCode = rgba(0xFFEBDBB2, 0.08f),
    iconBlue = hex(0xFF83A598),
    iconPurple = hex(0xFFD3869B),
    terminal = hex(0xFF282828),
    fileNode = hex(0xFF83A598),
    fileNodeBackground = rgba(0xFF83A598, 0.16f),
    skillNode = hex(0xFFD3869B),
    skillNodeBackground = rgba(0xFFD3869B, 0.16f),
    commandNode = hex(0xFFA89984),
    commandNodeBackground = rgba(0xFFA89984, 0.14f),
    subagentNode = hex(0xFFB8BB26),
    subagentNodeBackground = rgba(0xFFB8BB26, 0.16f),
    sessionNode = hex(0xFF8EC07C),
    sessionNodeBackground = rgba(0xFF8EC07C, 0.16f),
    pluginNode = hex(0xFFFABD2F),
    pluginNodeBackground = rgba(0xFFFABD2F, 0.16f),
    tooltipForeground = hex(0xFFEBDBB2),
    usageChart1 = hex(0xFF83A598),
    usageChart2 = hex(0xFFB8BB26),
    usageChart3 = hex(0xFFD3869B),
    usageChart4 = hex(0xFFFB4934),
    usageChart5 = hex(0xFFFABD2F),
)

/** 终端风皮肤的语义色（纯黑底 + 直角）。 */
private val TerminalDark = DarkZCode.copy(
    brand = hex(0xFFF9E2AF),
    accent = hex(0xFF1E1E2E),
    accentForeground = hex(0xFFF9E2AF),
    surface = rgba(0xFFCDD6F4, 0.05f),
    surfaceHover = rgba(0xFFCDD6F4, 0.10f),
    hover = rgba(0xFFCDD6F4, 0.05f),
    selected = rgba(0xFFCDD6F4, 0.10f),
    userMessageBubble = rgba(0xFFCDD6F4, 0.08f),
    panel = hex(0xFF11111B),
    card = hex(0xFF1E1E2E),
    tab = hex(0xFF11111B),
    tabActive = hex(0xFF1E1E2E),
    tag = hex(0xFF313244),
    menu = hex(0xFF1E1E2E),
    menuHover = hex(0xFF2A2A3C),
    tooltip = hex(0xFF1E1E2E),
    toast = hex(0xFF1E1E2E),
    foregroundSubtle = hex(0xFFCDD6F4).copy(alpha = 0.70f),
    foregroundSubtlest = hex(0xFFCDD6F4).copy(alpha = 0.40f),
    borderHover = rgba(0xFFCDD6F4, 0.18f),
    success = hex(0xFFA6E3A1),
    successForeground = hex(0xFF11111B),
    successSurface = rgba(0xFFA6E3A1, 0.16f),
    successSurfaceForeground = hex(0xFFA6E3A1),
    warning = hex(0xFFF9E2AF),
    warningForeground = hex(0xFF11111B),
    warningSurface = rgba(0xFFF9E2AF, 0.16f),
    warningSurfaceForeground = hex(0xFFF9E2AF),
    destructiveSurface = rgba(0xFFF38BA8, 0.16f),
    destructiveSurfaceForeground = hex(0xFFF38BA8),
    interactionConfirmationSurface = rgba(0xFFA6E3A1, 0.16f),
    interactionConfirmationForeground = hex(0xFFA6E3A1),
    interactionAskSurface = hex(0xFF1E1E2E),
    interactionAskForeground = hex(0xFF89B4FA),
    idleTask = hex(0xFFCBA6F7),
    idleTaskSurface = hex(0xFF181825),
    markdownInlineCode = rgba(0xFFCDD6F4, 0.08f),
    iconBlue = hex(0xFF89B4FA),
    iconPurple = hex(0xFFCBA6F7),
    terminal = hex(0xFF11111B),
    fileNode = hex(0xFF89B4FA),
    fileNodeBackground = rgba(0xFF89B4FA, 0.16f),
    skillNode = hex(0xFFCBA6F7),
    skillNodeBackground = rgba(0xFFCBA6F7, 0.16f),
    commandNode = hex(0xFFA6ADC8),
    commandNodeBackground = rgba(0xFFA6ADC8, 0.14f),
    subagentNode = hex(0xFFA6E3A1),
    subagentNodeBackground = rgba(0xFFA6E3A1, 0.16f),
    sessionNode = hex(0xFF94E2D5),
    sessionNodeBackground = rgba(0xFF94E2D5, 0.16f),
    pluginNode = hex(0xFFF9E2AF),
    pluginNodeBackground = rgba(0xFFF9E2AF, 0.16f),
    tooltipForeground = hex(0xFFCDD6F4),
    usageChart1 = hex(0xFF89B4FA),
    usageChart2 = hex(0xFFA6E3A1),
    usageChart3 = hex(0xFFCBA6F7),
    usageChart4 = hex(0xFFF38BA8),
    usageChart5 = hex(0xFFF9E2AF),
)

/** 浅色 om 皮肤的语义色（Catppuccin Latte）。 */
private val OmLightColors = LightZCode.copy(
    brand = hex(0xFFDF8E1D),
    accent = hex(0xFFE6E9EF),
    accentForeground = hex(0xFFDF8E1D),
    surface = rgba(0xFF4C4F69, 0.05f),
    surfaceHover = rgba(0xFF4C4F69, 0.10f),
    hover = rgba(0xFF4C4F69, 0.05f),
    selected = rgba(0xFF4C4F69, 0.10f),
    userMessageBubble = rgba(0xFF4C4F69, 0.08f),
    panel = hex(0xFFEFF1F5),
    card = hex(0xFFFFFFFF),
    tab = hex(0xFFEFF1F5),
    tabActive = hex(0xFFFFFFFF),
    tag = hex(0xFFDCE0E8),
    menu = hex(0xFFFFFFFF),
    menuHover = hex(0xFFE6E9EF),
    tooltip = hex(0xFFE6E9EF),
    toast = hex(0xFFFFFFFF),
    foregroundSubtle = hex(0xFF3C3E52).copy(alpha = 0.85f),
    foregroundSubtlest = hex(0xFF3C3E52).copy(alpha = 0.60f),
    borderHover = rgba(0xFF4C4F69, 0.18f),
    success = hex(0xFF40A02B),
    successForeground = hex(0xFFFFFFFF),
    successSurface = rgba(0xFF40A02B, 0.14f),
    successSurfaceForeground = hex(0xFF40A02B),
    warning = hex(0xFFDF8E1D),
    warningForeground = hex(0xFFFFFFFF),
    warningSurface = rgba(0xFFDF8E1D, 0.14f),
    warningSurfaceForeground = hex(0xFFDF8E1D),
    destructiveSurface = rgba(0xFFD20F39, 0.12f),
    destructiveSurfaceForeground = hex(0xFFD20F39),
    interactionConfirmationSurface = rgba(0xFF40A02B, 0.14f),
    interactionConfirmationForeground = hex(0xFF40A02B),
    interactionAskSurface = hex(0xFFE6E9EF),
    interactionAskForeground = hex(0xFF1E66F5),
    idleTask = hex(0xFF8839EF),
    idleTaskSurface = hex(0xFFE9ECF1),
    markdownInlineCode = rgba(0xFF4C4F69, 0.08f),
    iconBlue = hex(0xFF1E66F5),
    iconPurple = hex(0xFF8839EF),
    terminal = hex(0xFFEFF1F5),
    fileNode = hex(0xFF1E66F5),
    fileNodeBackground = rgba(0xFF1E66F5, 0.14f),
    skillNode = hex(0xFF8839EF),
    skillNodeBackground = rgba(0xFF8839EF, 0.14f),
    commandNode = hex(0xFF6C6F85),
    commandNodeBackground = rgba(0xFF6C6F85, 0.14f),
    subagentNode = hex(0xFF40A02B),
    subagentNodeBackground = rgba(0xFF40A02B, 0.14f),
    sessionNode = hex(0xFF179299),
    sessionNodeBackground = rgba(0xFF179299, 0.14f),
    pluginNode = hex(0xFFDF8E1D),
    pluginNodeBackground = rgba(0xFFDF8E1D, 0.14f),
    tooltipForeground = hex(0xFF4C4F69),
    usageChart1 = hex(0xFF1E66F5),
    usageChart2 = hex(0xFF40A02B),
    usageChart3 = hex(0xFF8839EF),
    usageChart4 = hex(0xFFD20F39),
    usageChart5 = hex(0xFFDF8E1D),
)

/** eink 电子墨水皮肤的语义色（纯白底 + 纯黑，高对比无灰阶）。 */
private val EinkColors = LightZCode.copy(
    brand = hex(0xFF000000),
    accent = hex(0xFFF2F2F2),
    accentForeground = hex(0xFF000000),
    surface = rgba(0xFF000000, 0.04f),
    surfaceHover = rgba(0xFF000000, 0.08f),
    hover = rgba(0xFF000000, 0.04f),
    selected = rgba(0xFF000000, 0.08f),
    userMessageBubble = rgba(0xFF000000, 0.06f),
    panel = hex(0xFFFFFFFF),
    card = hex(0xFFFFFFFF),
    tab = hex(0xFFF2F2F2),
    tabActive = hex(0xFFFFFFFF),
    tag = hex(0xFFE8E8E8),
    menu = hex(0xFFFFFFFF),
    menuHover = hex(0xFFF2F2F2),
    tooltip = hex(0xFFF2F2F2),
    toast = hex(0xFFFFFFFF),
    foregroundSubtle = hex(0xFF000000).copy(alpha = 0.75f),
    foregroundSubtlest = hex(0xFF000000).copy(alpha = 0.45f),
    borderHover = rgba(0xFF000000, 0.45f),
    success = hex(0xFF000000),
    successForeground = hex(0xFFFFFFFF),
    successSurface = rgba(0xFF000000, 0.10f),
    successSurfaceForeground = hex(0xFF000000),
    warning = hex(0xFF000000),
    warningForeground = hex(0xFFFFFFFF),
    warningSurface = rgba(0xFF000000, 0.10f),
    warningSurfaceForeground = hex(0xFF000000),
    destructiveSurface = rgba(0xFF000000, 0.10f),
    destructiveSurfaceForeground = hex(0xFF000000),
    interactionConfirmationSurface = rgba(0xFF000000, 0.10f),
    interactionConfirmationForeground = hex(0xFF000000),
    interactionAskSurface = hex(0xFFF2F2F2),
    interactionAskForeground = hex(0xFF000000),
    idleTask = hex(0xFF000000),
    idleTaskSurface = hex(0xFFF2F2F2),
    markdownInlineCode = rgba(0xFF000000, 0.08f),
    iconBlue = hex(0xFF000000),
    iconPurple = hex(0xFF000000),
    terminal = hex(0xFFFFFFFF),
    fileNode = hex(0xFF000000),
    fileNodeBackground = rgba(0xFF000000, 0.10f),
    skillNode = hex(0xFF000000),
    skillNodeBackground = rgba(0xFF000000, 0.10f),
    commandNode = hex(0xFF333333),
    commandNodeBackground = rgba(0xFF333333, 0.10f),
    subagentNode = hex(0xFF000000),
    subagentNodeBackground = rgba(0xFF000000, 0.10f),
    sessionNode = hex(0xFF000000),
    sessionNodeBackground = rgba(0xFF000000, 0.10f),
    pluginNode = hex(0xFF000000),
    pluginNodeBackground = rgba(0xFF000000, 0.10f),
    tooltipForeground = hex(0xFF000000),
    usageChart1 = hex(0xFF000000),
    usageChart2 = hex(0xFF000000),
    usageChart3 = hex(0xFF000000),
    usageChart4 = hex(0xFF000000),
    usageChart5 = hex(0xFF000000),
)

/** 当前皮肤（SketchImage / BannerQ 等按它判定，不再靠 brand 色值猜）。 */
val LocalSkin = staticCompositionLocalOf { Skin.Zai }

/**
 * 动画效果开关（2026-12-12，电子墨水用）：关掉后 Crossfade / 思考光带 / 开关滑块滑动 / 展开收起
 * 全部瞬时完成——墨水屏上动画会拖影闪烁。[ZCodeTheme] 提供，动画调用点消费。默认开。
 */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }


/** ZCode 的 `text-ui-*` 字号刻度（基准 14px）。用系统字体；等宽的两档（模型 ID、代码这类）除外。 */
object ZCodeType {
    val uiXl = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 26.sp)
    val uiLg = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp)
    val uiBase = TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, lineHeight = 22.sp)
    val uiBaseMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 22.sp)
    val uiBaseSemiBold = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 22.sp)
    val uiCaption = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 19.sp)
    val uiSm = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp, lineHeight = 18.sp)
    val uiXs = TextStyle(fontFamily = FontFamily.Default, fontSize = 10.sp, lineHeight = 14.sp)
    val settingsTitle = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp)
    val settingsTitleLg = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp)

    /** 正文（对话里的 Markdown）比 UI 基准大一号，和桌面版一致。 */
    val body = TextStyle(fontFamily = FontFamily.Default, fontSize = 15.sp, lineHeight = 25.sp)

    val mono = FontFamily.Monospace
    val monoSm = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp)
    val monoBase = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp)
}

/** 映射到 Material 的 Typography，方便直接用 Material 组件时不跑偏。 */
private val ZCodeTypography = Typography(
    displayLarge = ZCodeType.settingsTitleLg,
    displayMedium = ZCodeType.settingsTitle,
    headlineMedium = ZCodeType.uiXl,
    headlineSmall = ZCodeType.uiLg,
    titleLarge = ZCodeType.uiBaseSemiBold,
    titleMedium = ZCodeType.uiBaseMedium,
    titleSmall = ZCodeType.uiSm,
    bodyLarge = ZCodeType.uiBase,
    bodyMedium = ZCodeType.body,
    bodySmall = ZCodeType.uiCaption,
    labelLarge = ZCodeType.uiBaseMedium,
    labelMedium = ZCodeType.uiSm,
    labelSmall = ZCodeType.uiXs,
)

object ZCodeTheme {
    val colors: ZCodeColors
        @Composable get() = LocalZCodeColors.current
}

/**
 * @param uiFontScale 界面字号的缩放（界面字号 ÷ [com.qcode.zcode.data.BASE_UI_FONT_SIZE_PX]）。所有用 sp 的文字跟着变，
 * dp 的图标和间距不变；
 * 代码块自己把这个缩放抵消掉（`CodeText`）。
 * @param skin 界面皮肤（2026-12-09）。Zai 走原厂 LightZCode/DarkZCode；其余 7 套各走自己的 [ZCodeColors] + [materialFor] 色板。
 * @param animationsEnabled 动画效果开关（2026-12-12，电子墨水用）：关掉后界面动画瞬时完成。
 */
@Composable
fun ZCodeTheme(darkTheme: Boolean = isSystemInDarkTheme(), uiFontScale: Float = 1f, skin: Skin = Skin.Zai, animationsEnabled: Boolean = true, content: @Composable () -> Unit) {
    val zcode = when (skin) {
        Skin.Zai -> if (darkTheme) DarkZCode else LightZCode
        Skin.Omarchy, Skin.QWatermark -> OmarchyDark
        Skin.Tokyo -> TokyoDark
        Skin.Gruvbox -> GruvboxDark
        Skin.Terminal -> TerminalDark
        Skin.OmLight -> OmLightColors
        Skin.Eink -> EinkColors
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * uiFontScale),
        LocalUiFontScale provides uiFontScale,
        LocalZCodeColors provides zcode,
        LocalSkin provides skin,
        LocalAnimationsEnabled provides animationsEnabled,
        LocalSketchColors provides when (skin) {
            Skin.Eink -> EinkSketch
            else -> if (darkTheme) DarkSketch else LightSketch
        },
    ) {
        MaterialTheme(colorScheme = materialFor(if (skin == Skin.Zai) skinOf(darkTheme) else skin), typography = ZCodeTypography, content = content)
    }
}
