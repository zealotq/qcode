package com.qcode.zcode.ui.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qcode.zcode.engine.EngineState
import com.qcode.zcode.ui.AppModel
import com.qcode.zcode.ui.Zh
import com.qcode.zcode.ui.components.zClickable
import com.qcode.zcode.ui.icons.ZIcons
import com.qcode.zcode.ui.theme.ZCodeTheme
import com.qcode.zcode.ui.theme.ZCodeType

/**
 * 引擎降级横幅（2026-12-09，B 档 App 侧暴露 + 第二轮审核 R2/R3）。三种降级态，一条横幅统管：
 *
 * 1. **安全模式**（safeMode.active）：连续两次没起来，本次只起核心模块，其余能力挂起；
 * 2. **启动失败**（failedModules）：本次启动选了但没起来的模块（桥起不来等）；
 * 3. **崩溃跳过**（非安全模式的 skipped/lastCrashModule）：上次崩在某模块，这次跳过它。
 *
 * 数据都来自 statusFile（main.mjs 写）经 [com.qcode.zcode.engine.EngineController] 进
 * [EngineState.Ready]。「重启恢复」= 删 safe-mode.json + 重启（clearSafeModeAndRestart）；
 * 如果根因还在，引擎会再次记 crash 并跳过——如实反映，不掩盖。「忽略」只在内存里。
 */
@Composable
internal fun EngineSafeModeBanner(model: AppModel) {
    val state by model.engine.state.collectAsStateWithLifecycle()
    val ready = state as? EngineState.Ready ?: return
    if (engineSafeModeDismissed) return
    val safe = ready.safeMode
    val failed = ready.failedModules
    val skipped = safe?.skipped.orEmpty()
    val (title, message) = when {
        safe?.active == true -> Zh.ENGINE_SAFE_MODE_TITLE to
            Zh.ENGINE_SAFE_MODE_MESSAGE.replace("{count}", skipped.size.toString())
        failed.isNotEmpty() -> Zh.ENGINE_DEGRADED_TITLE to
            Zh.ENGINE_DEGRADED_FAILED_MESSAGE.replace("{modules}", failed.joinToString("、"))
        skipped.isNotEmpty() || safe?.lastCrashModule != null -> Zh.ENGINE_DEGRADED_TITLE to
            Zh.ENGINE_DEGRADED_SKIPPED_MESSAGE.replace(
                "{modules}",
                (if (skipped.isNotEmpty()) skipped else listOfNotNull(safe?.lastCrashModule)).joinToString("、"),
            )
        else -> return
    }
    val colors = ZCodeTheme.colors
    val material = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, bottom = 2.dp).clip(RoundedCornerShape(8.dp))
            .background(colors.warning.copy(alpha = 0.12f)).padding(start = 10.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(ZIcons.Anchor, contentDescription = null, tint = colors.warning, modifier = Modifier.size(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = ZCodeType.uiBaseMedium, color = material.onSurface)
            Text(message, style = ZCodeType.uiSm, color = colors.foregroundSubtle)
        }
        Text(
            Zh.ENGINE_SAFE_MODE_RECOVER, style = ZCodeType.uiSm, color = material.onSurface,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).zClickable { model.engine.clearSafeModeAndRestart() }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
        Text(
            Zh.ENGINE_SAFE_MODE_DISMISS, style = ZCodeType.uiSm, color = colors.foregroundSubtle,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).zClickable { engineSafeModeDismissed = true }.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

/** 「忽略」只在内存里（照 WorkspaceHookPendingBanner 的做法），重启 App 之后再出现一次。 */
private var engineSafeModeDismissed by mutableStateOf(false)
