package com.qcode.zcode.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 界面主题（2026-12-09 起 5 套本地皮肤 + 系统）。
 *
 * [System] 是默认项：跟随系统深浅——**系统深色 = 终端风，系统浅色 = Omarchy 浅色**，
 * 拿不到系统深浅信息时兜底 Omarchy。其余 5 个是固定皮肤。
 */
enum class ThemeMode(val key: String) {
    System("system"), Omarchy("omarchy"), Gruvbox("gruvbox"), Terminal("terminal"), OmLight("omlight"), Eink("eink");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: System
    }
}

/**
 * 代码主题的选项，先后和名字照上游 `lib/codePreviewPreferences.ts` 的 `CODE_PREVIEW_THEME_OPTIONS`
 * （名字是主题的英文品牌名，上游也不翻译）。值是 shiki 的主题 ID。
 */
val CODE_THEMES: List<Pair<String, String>> = listOf(
    "github-light" to "GitHub Light",
    "github-dark" to "GitHub Dark",
    "vitesse-light" to "Vitesse Light",
    "vitesse-dark" to "Vitesse Dark",
    "min-light" to "Minimal Light",
    "min-dark" to "Minimal Dark",
    "github-light-high-contrast" to "GitHub HC Light",
    "github-dark-high-contrast" to "GitHub HC Dark",
    "catppuccin-latte" to "Catppuccin Latte",
    "catppuccin-mocha" to "Catppuccin Mocha",
)

/** 界面字号和代码字号的可选范围（上游 MIN_UI_FONT_SIZE_PX / MAX_UI_FONT_SIZE_PX）。 */
const val MIN_FONT_SIZE_PX = 12
const val MAX_FONT_SIZE_PX = 20

/**
 * 整套界面的文字是按 14 号写的（上游 `--ui-font-size` 的默认值，各档字号都是它加减出来的）。
 * 界面字号的缩放 = 界面字号 ÷ 这个值，和默认值是多少无关。
 */
const val BASE_UI_FONT_SIZE_PX = 14

/**
 * 只属于这台设备的界面偏好——上游存在浏览器 localStorage 里的那些：界面主题、界面字号、代码主题和显示方式、
 * 任务通知。它们只决定界面上怎么显示、要不要发通知，不参与服务端的行为，所以和服务端的设置（[SettingsStore]）分开存。
 * 每一项都是改完即存、立刻生效。
 */
class UiPrefs(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("zcode-ui", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(ThemeMode.fromKey(prefs.getString(KEY_THEME, null)))
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _uiFontSizePx = MutableStateFlow(readFontSize(KEY_UI_FONT_SIZE, DEFAULT_UI_FONT_SIZE_PX))
    val uiFontSizePx: StateFlow<Int> = _uiFontSizePx.asStateFlow()

    private val _lightCodeTheme = MutableStateFlow(readCodeTheme(KEY_LIGHT_CODE_THEME, DEFAULT_LIGHT_CODE_THEME))
    val lightCodeTheme: StateFlow<String> = _lightCodeTheme.asStateFlow()

    private val _darkCodeTheme = MutableStateFlow(readCodeTheme(KEY_DARK_CODE_THEME, DEFAULT_DARK_CODE_THEME))
    val darkCodeTheme: StateFlow<String> = _darkCodeTheme.asStateFlow()

    private val _wrapCodeLines = MutableStateFlow(prefs.getBoolean(KEY_CODE_WRAP, false))
    val wrapCodeLines: StateFlow<Boolean> = _wrapCodeLines.asStateFlow()

    private val _codeFontSizePx = MutableStateFlow(readFontSize(KEY_CODE_FONT_SIZE, DEFAULT_CODE_FONT_SIZE_PX))
    val codeFontSizePx: StateFlow<Int> = _codeFontSizePx.asStateFlow()

    private val _taskNotifications = MutableStateFlow(prefs.getBoolean(KEY_TASK_NOTIFICATIONS, true))
    val taskNotifications: StateFlow<Boolean> = _taskNotifications.asStateFlow()

    private val _notificationSound = MutableStateFlow(prefs.getBoolean(KEY_NOTIFICATION_SOUND, true))
    val notificationSound: StateFlow<Boolean> = _notificationSound.asStateFlow()

    /** 「回车键发送消息」（fix10b，用户 2026-12-08 要求）：开会话输入框的发送键直接发送。纯界面偏好，改完立即生效。 */
    private val _enterSendsMessage = MutableStateFlow(prefs.getBoolean(KEY_ENTER_SENDS_MESSAGE, false))
    val enterSendsMessage: StateFlow<Boolean> = _enterSendsMessage.asStateFlow()

    /** 动画效果开关（2026-12-12，电子墨水用）：关掉后界面动画瞬时完成。
     *  默认跟主题走：Eink 关（墨水屏拖影闪烁），其余开；用户拨过开关就以显式值为准。 */
    private val _animationsEnabled = MutableStateFlow(prefs.getBoolean(KEY_ANIMATIONS_ENABLED, _theme.value != ThemeMode.Eink))
    val animationsEnabled: StateFlow<Boolean> = _animationsEnabled.asStateFlow()

    /** 「暂时跳过」欢迎页的标志（2026-12-17，AINOTE 实机）：引擎的 settings 服务会丢掉不认识的键，
     *  跳过标志放不进 setting.json——存壳侧，启动门（MainActivity）读它。 */
    private val _welcomeSkipped = MutableStateFlow(prefs.getBoolean(KEY_WELCOME_SKIPPED, false))
    val welcomeSkipped: StateFlow<Boolean> = _welcomeSkipped.asStateFlow()

    fun setTheme(mode: ThemeMode) {
        _theme.value = mode
        prefs.edit().putString(KEY_THEME, mode.key).apply()
    }

    /** 界面字号（像素，和上游同单位）。范围外的值会被夹到范围内。 */
    fun setUiFontSizePx(size: Int) = update(KEY_UI_FONT_SIZE, size.coerceIn(MIN_FONT_SIZE_PX, MAX_FONT_SIZE_PX), _uiFontSizePx)

    fun setLightCodeTheme(id: String) = update(KEY_LIGHT_CODE_THEME, id, _lightCodeTheme)

    fun setDarkCodeTheme(id: String) = update(KEY_DARK_CODE_THEME, id, _darkCodeTheme)

    fun setWrapCodeLines(wrap: Boolean) = update(KEY_CODE_WRAP, wrap, _wrapCodeLines)

    fun setCodeFontSizePx(size: Int) = update(KEY_CODE_FONT_SIZE, size.coerceIn(MIN_FONT_SIZE_PX, MAX_FONT_SIZE_PX), _codeFontSizePx)

    fun setTaskNotifications(enabled: Boolean) = update(KEY_TASK_NOTIFICATIONS, enabled, _taskNotifications)

    fun setNotificationSound(enabled: Boolean) = update(KEY_NOTIFICATION_SOUND, enabled, _notificationSound)

    fun setEnterSendsMessage(enabled: Boolean) = update(KEY_ENTER_SENDS_MESSAGE, enabled, _enterSendsMessage)

    fun setAnimationsEnabled(enabled: Boolean) = update(KEY_ANIMATIONS_ENABLED, enabled, _animationsEnabled)

    fun setWelcomeSkipped(enabled: Boolean) = update(KEY_WELCOME_SKIPPED, enabled, _welcomeSkipped)

    /** 配置备份恢复后重读（ConfigBackup.restore 写了 SharedPreferences 之后调）：内存 flow 全部刷新，界面立刻跟着变。 */
    fun reload() {
        _theme.value = ThemeMode.fromKey(prefs.getString(KEY_THEME, null))
        _uiFontSizePx.value = readFontSize(KEY_UI_FONT_SIZE, DEFAULT_UI_FONT_SIZE_PX)
        _lightCodeTheme.value = readCodeTheme(KEY_LIGHT_CODE_THEME, DEFAULT_LIGHT_CODE_THEME)
        _darkCodeTheme.value = readCodeTheme(KEY_DARK_CODE_THEME, DEFAULT_DARK_CODE_THEME)
        _wrapCodeLines.value = prefs.getBoolean(KEY_CODE_WRAP, false)
        _codeFontSizePx.value = readFontSize(KEY_CODE_FONT_SIZE, DEFAULT_CODE_FONT_SIZE_PX)
        _taskNotifications.value = prefs.getBoolean(KEY_TASK_NOTIFICATIONS, true)
        _notificationSound.value = prefs.getBoolean(KEY_NOTIFICATION_SOUND, true)
        _enterSendsMessage.value = prefs.getBoolean(KEY_ENTER_SENDS_MESSAGE, false)
        _animationsEnabled.value = prefs.getBoolean(KEY_ANIMATIONS_ENABLED, _theme.value != ThemeMode.Eink)
        _welcomeSkipped.value = prefs.getBoolean(KEY_WELCOME_SKIPPED, false)
    }

    /** 先改内存里的值（界面立刻跟着变），再落到本地。界面主题存的是它的键名，所以单独写。 */
    private inline fun <reified T> update(key: String, value: T, flow: MutableStateFlow<T>) {
        flow.value = value
        val editor = prefs.edit()
        when (value) {
            is String -> editor.putString(key, value)
            is Int -> editor.putInt(key, value)
            is Boolean -> editor.putBoolean(key, value)
            else -> error("不支持的类型")
        }
        editor.apply()
    }

    private fun readFontSize(key: String, default: Int) = prefs.getInt(key, default).coerceIn(MIN_FONT_SIZE_PX, MAX_FONT_SIZE_PX)

    /** 存过的主题 ID 要是已经不在清单里了（换了 ZCode 版本），退回默认的那套。 */
    private fun readCodeTheme(key: String, default: String): String =
        prefs.getString(key, default)?.takeIf { id -> CODE_THEMES.any { it.first == id } } ?: default

    companion object {
        // 主题这一项沿用了最早的键名（已经装机的用户选过的不丢）；其余键名照上游 localStorage 里那一份的子字段拆开存。
        private const val KEY_THEME = "theme"
        private const val KEY_UI_FONT_SIZE = "zcode-ui-font-size-px"
        private const val KEY_LIGHT_CODE_THEME = "zcode-code-preview-light-theme"
        private const val KEY_DARK_CODE_THEME = "zcode-code-preview-dark-theme"
        private const val KEY_CODE_WRAP = "zcode-code-preview-wrap-long-lines"
        private const val KEY_CODE_FONT_SIZE = "zcode-code-preview-font-size-px"
        private const val KEY_TASK_NOTIFICATIONS = "zcode-notification-enabled"
        private const val KEY_NOTIFICATION_SOUND = "zcode-notification-sound-enabled"
        private const val KEY_ENTER_SENDS_MESSAGE = "zcode-enter-sends-message"
        private const val KEY_ANIMATIONS_ENABLED = "zcode-animations-enabled"
        private const val KEY_WELCOME_SKIPPED = "zcode-welcome-skipped"

        // 两项的默认值是用户 2026-12-04 在 P26 上试过定的：12 和 12（上游是 14 和 12）。默认的界面字号下整套文字缩到 6/7。
        const val DEFAULT_UI_FONT_SIZE_PX = 12
        const val DEFAULT_CODE_FONT_SIZE_PX = 12
        const val DEFAULT_LIGHT_CODE_THEME = "github-light"
        const val DEFAULT_DARK_CODE_THEME = "github-dark"
    }
}
