package com.tangzhuo.zcode.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.json.JsonObject
import com.tangzhuo.zcode.data.bool
import com.tangzhuo.zcode.ui.AppModel
import com.tangzhuo.zcode.ui.Texts
import com.tangzhuo.zcode.ui.Zh
import com.tangzhuo.zcode.ui.components.DoodleImage
import com.tangzhuo.zcode.ui.components.zClickable
import com.tangzhuo.zcode.ui.icons.DoodleIcon
import com.tangzhuo.zcode.ui.theme.DoodleColors
import com.tangzhuo.zcode.ui.theme.DoodleDisplay
import com.tangzhuo.zcode.ui.theme.DoodleTheme
import com.tangzhuo.zcode.ui.theme.scaled
import com.tangzhuo.zcode.ui.theme.rememberSketchCircle
import com.tangzhuo.zcode.ui.theme.sketchBorder


/** dock 上的一项：进哪个页面、用哪个图标、叫什么。顺序就是从上到下的顺序（用户 2026-12-05 定）。 */
private class DockEntry(val page: AppModel.Page, val icon: DoodleIcon, val label: String)

private val DOCK = listOf(
    DockEntry(AppModel.Page.NewTask, DoodleIcon.DockNewTask, Texts.NEW_TASK),
    DockEntry(AppModel.Page.Workflows, DoodleIcon.DockWorkflow, Zh.AUTOMATIONS_PAGE_TAB_WORKFLOW),
    DockEntry(AppModel.Page.Plugins, DoodleIcon.DockMarket, Texts.PLUGIN_MARKET),
    DockEntry(AppModel.Page.Projects, DoodleIcon.DockProjects, Texts.PROJECT_LIST),
    DockEntry(AppModel.Page.Settings, DoodleIcon.DockSettings, Texts.SETTINGS),
    DockEntry(AppModel.Page.Account, DoodleIcon.DockAccount, Texts.ACCOUNT_CENTER),
)

/** 带小字的时候一项的基准高度（Q25 那一档）；整屏不到六项这么高（输入法弹起来了）就只留图标。 */
private val ITEM_HEIGHT = 60.dp

/** 底部 dock（窄竖屏）的高度和单项宽度，按同一档缩放。 */
// 图标(32+10)+文字(14)+上下 padding(10)=66dp，60dp 会把文字裁掉；留 10dp 余量给系统字体缩放。
private val DOCK_BAR_HEIGHT = 76.dp
private val DOCK_ITEM_WIDTH = 62.dp

/**
 * 左侧的 dock（用户 2026-12-05 定，像 Ubuntu 的那种）：只有图标和一行小字，六项从上到上是
 * 新建任务、工作流、插件市场、项目列表、设置、个人中心。图标是 LibTV 按文字生成的涂鸦贴纸。
 * 现在所在的页面，图标背后用马克笔圈了一圈；别的页面上的文字是淡墨。
 * 「项目列表」的图标右上角有一个小点：有任务出错了是红的，有任务没看或者等着确认是蓝的。
 */
@Composable
fun Dock(model: AppModel, modifier: Modifier = Modifier, horizontal: Boolean = false) {
    val page by model.page.collectAsStateWithLifecycle()
    val tasks by model.store.tasks.collectAsStateWithLifecycle()
    val activity by model.store.activity.collectAsStateWithLifecycle()
    val doodle = DoodleTheme.colors
    // 尺寸按窗口短边连续缩放，见 UiScale.kt。
    val dockWidth = 58.dp.scaled()
    val itemHeight = ITEM_HEIGHT.scaled()
    val barHeight = DOCK_BAR_HEIGHT.scaled()
    val itemWidth = DOCK_ITEM_WIDTH.scaled()
    BoxWithConstraints(
        if (horizontal) modifier.fillMaxWidth().height(barHeight)
        else modifier.width(dockWidth).fillMaxHeight()
    ) {
        // 竖排：整屏放不下六项带字（输入法弹起）就只留图标；横排：高度够放图标+小字就显示。
        val showLabel = if (horizontal) maxHeight >= 66.dp.scaled() else maxHeight >= itemHeight * DOCK.size
        val entries: @Composable () -> Unit = {
            DOCK.forEach { entry ->
                val active = page == entry.page
                val badge = if (entry.page == AppModel.Page.Projects) attentionBadge(doodle, tasks, activity) else null
                DockItem(
                    entry,
                    active = active,
                    badge = badge,
                    showLabel = showLabel,
                    horizontal = horizontal,
                    itemWidth = itemWidth,
                ) { model.open(entry.page) }
            }
        }
        if (horizontal) {
            Row(
                Modifier.fillMaxSize().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) { entries() }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(6.dp))
                entries()
            }
        }
    }
}

/**
 * 「项目列表」图标上的小点。只看没归档的任务：出错的红点最要紧；其次是有没看过的（未读）或者在等用户确认的。
 * 都没有就不画。
 */
private fun attentionBadge(doodle: DoodleColors, tasks: List<JsonObject>, activity: Map<String, JsonObject>): Color? {
    var unread = false
    for (task in tasks) {
        if (task.bool("archived", false)) continue
        when (TaskPresentation.marker(task, activity)) {
            TaskPresentation.Marker.Error -> return doodle.red
            TaskPresentation.Marker.Unread -> unread = true
            else -> Unit
        }
        if (TaskPresentation.waitingCount(task, activity) > 0) unread = true
    }
    return if (unread) doodle.blue else null
}

@Composable
private fun DockItem(
    entry: DockEntry,
    active: Boolean,
    badge: Color?,
    showLabel: Boolean,
    horizontal: Boolean,
    itemWidth: Dp,
    onClick: () -> Unit,
) {
    val doodle = DoodleTheme.colors
    val circle = rememberSketchCircle(seed = entry.page.ordinal + 1, wobble = 0.8.dp)
    val pressedShape = RoundedCornerShape(14.dp)
    val iconSize = (if (showLabel) 32.dp else 28.dp).scaled()
    Column(
        Modifier
            .then(if (horizontal) Modifier.width(itemWidth) else Modifier.fillMaxWidth())
            .zClickable(shape = pressedShape, onClick = onClick)
            .padding(top = if (showLabel) 5.dp else 3.dp, bottom = if (showLabel) 5.dp else 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(iconSize + 10.dp), contentAlignment = Alignment.Center) {
            if (active) {
                // 马克笔圈的一圈：淡底，加一道雾霭蓝的墨线。
                Box(Modifier.fillMaxSize().background(doodle.selectedInk, circle).sketchBorder(circle, doodle.blue, width = 1.4.dp, echo = doodle.inkEcho))
            }
            DoodleImage(entry.icon, size = iconSize)
            badge?.let {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(1.dp)
                        .size(8.dp)
                        .background(it, CircleShape)
                        .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape),
                )
            }
        }
        if (showLabel) {
            Text(
                entry.label,
                style = TextStyle(fontFamily = DoodleDisplay, fontSize = 11.sp.scaled(), lineHeight = 14.sp.scaled()),
                color = if (active) doodle.ink else doodle.inkFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * dock 和内容之间的分隔线（原厂皮肤，2026-12-07 起）：一条直的细线，横竖都通用。
 */
@Composable
fun SquiggleDivider(
    modifier: Modifier = Modifier,
    color: Color = DoodleTheme.colors.inkSoft,
    horizontal: Boolean = false,
) {
    Canvas(if (horizontal) modifier.height(1.dp).fillMaxWidth() else modifier.width(1.dp).fillMaxHeight()) {
        drawLine(
            color = color,
            start = Offset.Zero,
            end = if (horizontal) Offset(size.width, 0f) else Offset(0f, size.height),
            strokeWidth = 1.dp.toPx(),
        )
    }
}
