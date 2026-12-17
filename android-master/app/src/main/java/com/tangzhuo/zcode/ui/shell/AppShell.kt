package com.tangzhuo.zcode.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tangzhuo.zcode.ui.AppModel
import com.tangzhuo.zcode.ui.account.AccountPage
import com.tangzhuo.zcode.ui.theme.LayoutForm
import com.tangzhuo.zcode.ui.theme.LocalUiScale
import com.tangzhuo.zcode.ui.theme.layoutFormFor
import com.tangzhuo.zcode.ui.theme.uiScaleFor
import com.tangzhuo.zcode.ui.conversation.ConversationPane
import com.tangzhuo.zcode.ui.settings.PluginStorePage
import com.tangzhuo.zcode.ui.settings.SettingsPage
import com.tangzhuo.zcode.ui.settings.WorkflowsPage

/**
 * 整个界面的外壳：一条常驻 dock + 当前页面。dock 的位置按窗口形态走：
 *
 * ```
 * Square（Q25 / P26 方屏）      CompactPortrait（手机 / 折叠屏外屏）
 * ┌────┬────────────────┐       ┌──────────────────┐
 * │    │                │       │                  │
 * │ D  │  当前页面       │       │   当前页面        │
 * │ O  │                │       │                  │
 * │ C  │                │       ├──────────────────┤
 * │ K  │                │       │ D O C K（横排）   │
 * └────┴────────────────┘       └──────────────────┘
 *
 * Wide（平板 / 折叠屏内屏 / 横屏）
 * ┌────┬──────────┬──────────┐
 * │    │          │          │
 * │ D  │  当前页面（限宽居中）│
 * │ O  │          │          │
 * │ C  │          │          │
 * │ K  │          │          │
 * └────┴──────────┴──────────┘
 * ```
 *
 * 判断只看窗口实际宽高（见 [layoutFormFor]）、不看设备型号，所以折叠/展开、分屏、旋转都会自动切换。
 * 每个页面里的状态（滚到哪、在哪个二级页）各存一份，切形态或切页面再切回来还在。
 * 背景一直是 ZCode 自己的素色。
 */
@Composable
fun AppShell(model: AppModel) {
    val page by model.page.collectAsStateWithLifecycle()
    val holder = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth.value
        val height = maxHeight.value
        val scale = remember(width, height) { uiScaleFor(minOf(width, height)) }
        val form = remember(width, height) { layoutFormFor(width, height) }
        CompositionLocalProvider(LocalUiScale provides scale) {
            val surface = Modifier.background(MaterialTheme.colorScheme.background)
            when (form) {
                LayoutForm.CompactPortrait -> Column(surface.fillMaxSize()) {
                    ShellContent(model, holder, page, Modifier.fillMaxWidth().weight(1f))
                    SquiggleDivider(horizontal = true)
                    Dock(model, horizontal = true)
                }

                LayoutForm.Square -> Row(surface.fillMaxSize()) {
                    Dock(model)
                    SquiggleDivider()
                    ShellContent(model, holder, page, Modifier.fillMaxHeight().weight(1f))
                }

                LayoutForm.Wide -> Row(surface.fillMaxSize()) {
                    Dock(model)
                    SquiggleDivider()
                    // 内屏/平板上内容限宽居中，免得对话文字拉成一整行读不下去。
                    Box(Modifier.fillMaxHeight().weight(1f), contentAlignment = Alignment.TopCenter) {
                        ShellContent(
                            model, holder, page,
                            // 固定 880dp（不跟外壳缩放）：dp 本身已密度无关，正文舒适宽度不该跟着涨。
                            Modifier.fillMaxHeight().widthIn(max = 880.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 当前页面。holder 放在 AppShell 这一层，形态切换（Row → Column）时页面状态不丢。 */
@Composable
private fun ShellContent(
    model: AppModel,
    holder: SaveableStateHolder,
    page: AppModel.Page,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        holder.SaveableStateProvider(page.name) {
            when (page) {
                AppModel.Page.NewTask -> ConversationPane(model)
                AppModel.Page.Projects -> ProjectsPage(model)
                AppModel.Page.Workflows -> WorkflowsPage(model)
                AppModel.Page.Plugins -> PluginStorePage(model)
                AppModel.Page.Settings -> SettingsPage(model)
                AppModel.Page.Account -> AccountPage(model)
            }
        }
    }
}
