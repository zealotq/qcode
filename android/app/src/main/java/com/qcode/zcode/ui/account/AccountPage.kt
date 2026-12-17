package com.qcode.zcode.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qcode.zcode.data.AccountState
import com.qcode.zcode.data.ThemeMode
import com.qcode.zcode.data.str
import com.qcode.zcode.data.sub
import com.qcode.zcode.engine.EngineState
import com.qcode.zcode.ui.AppModel
import com.qcode.zcode.ui.Texts
import com.qcode.zcode.ui.Zh
import com.qcode.zcode.ui.components.ZButton
import com.qcode.zcode.ui.components.ZDialog
import com.qcode.zcode.ui.components.zClickable
import com.qcode.zcode.ui.icons.ZIcons
import com.qcode.zcode.ui.settings.SettingsCard
import com.qcode.zcode.ui.settings.SettingsRow
import com.qcode.zcode.ui.settings.SettingsSegmentedTabs
import com.qcode.zcode.ui.settings.appVersionName
import androidx.compose.ui.text.font.FontFamily
import com.qcode.zcode.ui.theme.SketchTheme
import com.qcode.zcode.ui.theme.ZCodeTheme
import com.qcode.zcode.ui.theme.ZCodeType
import com.qcode.zcode.ui.theme.rememberSketchCircle
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * 个人中心（dock 的一项，Q25 版，用户 2026-12-05 定）。原来在左侧栏底部的账户菜单里的东西都在这里
 * （上游 WorkspaceSidebarFooter 的菜单）：账户（名字、套餐、用户 ID 和复制）、「界面主题」、
 * 「升级」、「断开连接」；没登录时是「界面主题」和「连接使用」。
 * 升级 / 续期不做内嵌的购买网页，直接用系统浏览器打开购买页（用户 2026-12-04 定）。
 * 头像图片暂时不加载（工程里没有图片库），先显示名字首字母。
 */
@Composable
fun AccountPage(model: AppModel) {
    val account by model.account.state.collectAsStateWithLifecycle()
    val themeMode by model.themeMode.collectAsStateWithLifecycle()
    val activity by model.store.activity.collectAsStateWithLifecycle()
    val entitlement by model.providers.entitlement.collectAsStateWithLifecycle()
    val signedIn = account as? AccountState.SignedIn
    var confirmLogout by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val colors = ZCodeTheme.colors
    val sketch = SketchTheme.colors
    // 进页面读一次套餐（上游只在展开后的菜单头上显示套餐徽标）；快照由 ProviderStore 取和缓存。
    LaunchedEffect(signedIn?.id) { if (signedIn != null) model.providers.refreshEntitlement() }
    val name = when (val state = account) {
        is AccountState.SignedIn -> state.displayName
        AccountState.Unknown -> Zh.COMMON_LOADING
        else -> Zh.SIDEBAR_PROFILE_NOT_LOGGED_IN
    }
    val planText = if (signedIn != null) planBadgeText(entitlement.snapshot) else null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(Texts.ACCOUNT_CENTER, style = ZCodeType.settingsTitle, color = sketch.ink, maxLines = 1)

        // 账户：头像、名字、套餐徽标；用户 ID 点一下复制。
        SettingsCard {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(signedIn, Modifier.size(44.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(name, style = ZCodeType.uiLg, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (planText != null) {
                            Text(
                                planText,
                                style = ZCodeType.uiXs,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(colors.tag).padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    val id = signedIn?.id
                    if (id != null) {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .zClickable(shape = RoundedCornerShape(4.dp)) { clipboard.setText(AnnotatedString(id)) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                Zh.SIDEBAR_PROFILE_ACCOUNT_ID.replace("{id}", id),
                                style = ZCodeType.uiSm,
                                color = colors.foregroundSubtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(ZIcons.Copy, contentDescription = Zh.SIDEBAR_PROFILE_COPY_USER_ID, tint = colors.foregroundSubtlest, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }

        // 界面主题（上游存在本地，三个值）。
        SettingsCard {
            SettingsRow(title = Zh.SETTINGS_THEME_MODE, wide = true) {
                SettingsSegmentedTabs(
                    items = ThemeMode.entries,
                    selected = themeMode,
                    label = { mode ->
                        when (mode) {
                            ThemeMode.System -> Zh.SETTINGS_THEME_MODE_SYSTEM
                            ThemeMode.Omarchy -> Zh.SETTINGS_THEME_MODE_OMARCHY
                            ThemeMode.Gruvbox -> Zh.SETTINGS_THEME_MODE_GRUVBOX
                            ThemeMode.Terminal -> Zh.SETTINGS_THEME_MODE_TERMINAL
                            ThemeMode.OmLight -> Zh.SETTINGS_THEME_MODE_OMLIGHT
                            ThemeMode.Eink -> Zh.SETTINGS_THEME_MODE_EINK
                        }
                    },
                    onSelect = model::setThemeMode,
                )
            }
        }

        if (signedIn != null) {
            // 升级 / 续期：用系统浏览器打开购买页。
            SettingsCard {
                Box(Modifier.padding(16.dp)) {
                    val domain = model.account.providerFamilyDomain ?: "bigmodel"
                    ZButton(Zh.SIDEBAR_USAGE_PLAN_UPGRADE, secondary = true, modifier = Modifier.fillMaxWidth(), onClick = {
                        model.account.openExternal("https://zcode.z.ai/coding-plan?provider=$domain&lang=cn")
                    })
                }
            }
            SettingsCard {
                Box(Modifier.padding(16.dp)) {
                    ZButton(Zh.APP_LOGOUT, outline = true, modifier = Modifier.fillMaxWidth(), onClick = { confirmLogout = true })
                }
            }
        } else {
            SettingsCard {
                Box(Modifier.padding(16.dp)) {
                    ZButton(Zh.APP_LOGIN, primary = true, modifier = Modifier.fillMaxWidth(), onClick = model::openLoginPage)
                }
            }
        }

        // 关于 QCode（2026-12-17，用户要求）：软件版本、引擎内核、AIMI_Lab 作品、中英致谢。
        // 设置→常规里的检查更新卡片同时撤掉（免得误升级），版本信息挪到这里。
        SettingsCard {
            val context = LocalContext.current
            val engineState by model.engine.state.collectAsStateWithLifecycle()
            val engineVersion = (engineState as? EngineState.Ready)?.version?.trim().orEmpty()
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AboutRow(Texts.ABOUT_APP_VERSION, appVersionName(context))
                AboutRow(Texts.ABOUT_ENGINE, if (engineVersion.isNotEmpty()) "Node 24 · $engineVersion" else Texts.ABOUT_ENGINE_PENDING)
                AboutRow(Texts.ABOUT_LAB, Texts.ABOUT_LAB_DESC)
                AboutRow(Texts.ABOUT_CREDITS, Texts.ABOUT_CREDITS_CN)
                AboutRow(Texts.ABOUT_CREDITS_EN, Texts.ABOUT_CREDITS_EN_TEXT)
            }
        }
    }
    if (confirmLogout) {
        val running = activity.values.count { it.str("phase") in setOf("prewarming", "running") }
        ZDialog(onDismissRequest = { confirmLogout = false }, title = Zh.LOGOUT_CONFIRM_TITLE) {
            Text(
                if (running > 0) Zh.LOGOUT_CONFIRM_DESCRIPTION_WITH_RUNNING_SESSIONS.replace("{count}", running.toString()) else Zh.LOGOUT_CONFIRM_DESCRIPTION_DEFAULT,
                style = ZCodeType.uiBase,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZButton(Zh.LOGOUT_CONFIRM_CANCEL, onClick = { confirmLogout = false })
                ZButton(Zh.LOGOUT_CONFIRM_OK, primary = true, onClick = {
                    confirmLogout = false
                    // 上游登出后会重启 App；这里重启引擎，正在运行的任务同样会被中断。
                    model.account.logout { model.restartEngine() }
                })
            }
        }
    }
}

/** 关于卡里的一行：标题 + 说明（ProxyRow 头部同款）。 */
@Composable
private fun AboutRow(title: String, description: String) {
    Column {
        Text(title, style = ZCodeType.uiBaseMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(description, style = ZCodeType.uiBase.copy(lineHeight = 24.sp), color = ZCodeTheme.colors.foregroundSubtle, modifier = Modifier.padding(top = 4.dp))
    }
}

/** 头像：先显示名字的首字母（大写），没有名字显示 Z（上游 AvatarFallback），暂时不加载头像图片。 */
@Composable
private fun Avatar(account: AccountState.SignedIn?, modifier: Modifier = Modifier) {
    val letter = account?.displayName?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: 'Z'
    val sketch = SketchTheme.colors
    val shape = rememberSketchCircle(seed = 40, wobble = 0.8.dp)
    Box(modifier.clip(shape).background(sketch.blue), contentAlignment = Alignment.Center) {
        Text(letter.toString(), style = TextStyle(fontFamily = FontFamily.Default, fontSize = 22.sp, color = sketch.paper))
    }
}

/** 套餐徽标的文字（上游 WorkspaceSidebarFooterPlanBadgeHelpers）：取 quota.level，去掉「GLM Coding」这样的前缀，词首大写。 */
internal fun planBadgeText(snapshot: JsonObject?): String? {
    if (snapshot?.str("unavailableReason") == "no_plan") return null
    // subscription.details 是个数组，取第一项的 productName。
    val level = snapshot?.sub("quota")?.str("level")
        ?: (snapshot?.get("subscription") as? JsonObject)?.get("details").let { it as? JsonArray }?.firstOrNull()?.let { it as? JsonObject }?.str("productName")
        ?: return null
    val cleaned = level.replace(Regex("^glm\\s+coding\\s+", RegexOption.IGNORE_CASE), "").trim()
    if (cleaned.isEmpty()) return null
    return cleaned.replaceFirst(cleaned.first().toString(), cleaned.first().uppercase().toString())
}
