package com.qcode.zcode.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.qcode.zcode.data.Notice
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qcode.zcode.engine.AdbDevice
import com.qcode.zcode.engine.AdbState
import com.qcode.zcode.engine.EngineModules
import com.qcode.zcode.engine.FileAccessScope
import com.qcode.zcode.engine.LiveState
import kotlinx.coroutines.launch
import com.qcode.zcode.ui.AppModel
import com.qcode.zcode.ui.Texts
import com.qcode.zcode.ui.Zh
import com.qcode.zcode.ui.components.ZButton
import com.qcode.zcode.ui.components.ZDialog
import com.qcode.zcode.ui.components.ZSelect
import com.qcode.zcode.ui.components.ZTextField
import com.qcode.zcode.ui.theme.ZCodeTheme
import com.qcode.zcode.ui.theme.ZCodeType

/**
 * 设置里的「权限」分区。ZCode 桌面版没有这一页——这是安卓平台自己的东西，照DSH 的「设置 → 权限设置」做
 * （`docs/01` 第 9 条「权限按 DSH」、第 38 条「所有带权限开关的都放这里」）。
 *
 * 每一行是一项系统权限：右边的开关反映现在给没给；点开关去申请，或者跳到对应的系统设置页；
 * 从系统设置或授权框回来时重新看一眼状态。只放 ZCode 用得到的（`docs/02` 的权限表）：
 *
 *  - 基础能力：网络访问、后台常驻（这两项不用申请，只显示状态）；任务通知、通知声音
 *    （Mac 版常规页里的这两个开关在这里，和系统的通知权限合在一起：没权限先去要权限，有了权限再当开关用）。
 *  - 文件：所有文件访问；文件访问范围（开了所有文件访问之后选：仅 Download 文件夹 / 整个存储，`docs/01` 第 41 条）。
 *  - 后台运行：这台设备的名字和「在最近任务里锁住卡片」的提示；电池优化豁免。
 *  - 开发：安装自己编出来的 App（在手机上编安卓 App 时安装用；不做安卓开发不需要开，用户 2026-12-05 定）。
 *
 * DSH 权限页里的其它项（DSH 自己的文件三档、麦克风、短信、位置、定时任务）ZCode 用不到，不放。
 */
@Composable
fun PermissionsSection(model: AppModel) {
    val prefs = model.uiPrefs
    val taskNotifications by prefs.taskNotifications.collectAsStateWithLifecycle()
    val notificationSound by prefs.notificationSound.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    // 用户可能刚从系统设置或授权框回来：回到前台、或者申请返回之后，都重新读一遍系统的状态。
    val inForeground by model.inForeground.collectAsStateWithLifecycle()
    var requestTick by remember { mutableIntStateOf(0) }
    val grants = remember(inForeground, requestTick) { readSystemGrants(context) }

    // 跳系统页面一律用「要结果」的方式启动：从那个页面回来时回调一定会触发，在这里把系统的状态重读一遍。
    // 不能只靠「回到前台」：电池优化的豁免确认框是盖在上面的对话框式页面，本页不会经历「停止 → 重新开始」，
    // 在确认框里点了允许、回来之后开关还停在关（2026-12-04 用户实测）。
    val systemPageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { requestTick++ }
    fun open(intents: List<android.content.Intent>) = openSystemPage(context, intents) { intent ->
        // 「要结果」的启动不能带「新任务」标志（带了结果会立刻以取消返回）；这里是从 Activity 启动的，本来也不需要它。
        systemPageLauncher.launch(android.content.Intent(intent).apply { flags = flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK.inv() })
    }

    val requestNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result ->
        // 系统没弹框（权限被固定拒绝了）或者用户拒绝了：以后还问得出来就等下次再点，问不出来了就直接带去系统设置。
        if (!result) {
            val canAskAgain = activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS) } ?: true
            if (afterNotificationRequest(granted = false, canAskAgain = canAskAgain) != null) open(listOf(notificationSettingsIntent(context)))
        }
        requestTick++
    }

    fun perform(toggle: NotificationToggle) {
        when (toggle) {
            NotificationToggle.RequestPermission -> requestNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
            NotificationToggle.OpenSettings -> open(listOf(notificationSettingsIntent(context)))
            is NotificationToggle.SetEnabled -> prefs.setTaskNotifications(toggle.enabled)
        }
    }

    // 开关开着 = 系统让发通知，并且「任务通知」这个偏好也开着。
    val notificationsOn = grants.notifications && taskNotifications

    SettingsSectionFrame(model, Texts.PERMISSIONS) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionCaption(Texts.PERMISSION_GROUP_BASICS)
            SettingsCard {
                SettingsRow(Texts.PERMISSION_NETWORK, description = Texts.PERMISSION_NETWORK_DESC) { StaticTag(Texts.PERMISSION_REQUIRED) }
                SettingsRow(Texts.PERMISSION_BACKGROUND_SERVICE, description = Texts.PERMISSION_BACKGROUND_SERVICE_DESC) { StaticTag(Texts.PERMISSION_ALWAYS_ON) }
                SettingsRow(Zh.SETTINGS_NOTIFICATION, description = Texts.PERMISSION_NOTIFICATIONS_DESC) {
                    ZSwitch(checked = notificationsOn, onCheckedChange = { perform(notificationToggle(grants.notifications, taskNotifications, notificationRuntimeRequestSupported())) })
                }
                // 通知声音是任务通知的子项：任务通知没开时它也没意义。
                SettingsRow(Zh.SETTINGS_NOTIFICATION_SOUND, description = Zh.SETTINGS_NOTIFICATION_SOUND_DESCRIPTION) {
                    ZSwitch(checked = notificationSound, enabled = notificationsOn, onCheckedChange = prefs::setNotificationSound)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionCaption(Texts.PERMISSION_GROUP_FILES)
            SettingsCard {
                // 这几项是纯粹的系统权限：点开关就是打开对应的系统页面，在那里开或者关。
                SettingsRow(Texts.PERMISSION_FILES, description = Texts.PERMISSION_FILES_DESC) {
                    ZSwitch(checked = grants.allFiles, onCheckedChange = { open(listOf(allFilesAccessIntent(context))) })
                }
                // 文件访问范围（docs/01 第 41 条）：开了「所有文件访问」才有意义。换了要重启引擎，有任务在跑时先问一句。
                val fileScope by model.fileAccessScope.collectAsStateWithLifecycle()
                val taskRunning by model.taskRunning.collectAsStateWithLifecycle()
                var confirmScope by remember { mutableStateOf<FileAccessScope?>(null) }
                // 下拉比较宽：放到说明文字下面占满一行（不这样它会被挤成 0 宽、文字一个字一行）。
                SettingsRow(
                    Texts.FILE_ACCESS_SCOPE,
                    description = (if (grants.allFiles) fileScopeDescription(fileScope) else Texts.FILE_ACCESS_SCOPE_NEEDS_ALL_FILES) +
                        "\n" + Texts.FILE_ACCESS_SCOPE_RESTART_HINT,
                    wide = true,
                ) {
                    ZSelect(
                        value = fileScope.key,
                        options = listOf(FileAccessScope.Downloads.key to Texts.FILE_ACCESS_SCOPE_DOWNLOADS, FileAccessScope.Storage.key to Texts.FILE_ACCESS_SCOPE_STORAGE),
                        onSelect = { key -> confirmScope = FileAccessScope.fromKey(key) },
                        enabled = grants.allFiles,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                // 副作用纪律（fix11a）：applyX 里会写 StateFlow、重启引擎、发 toast——这些不能在组合期间直接跑
                // （2026-12-08 真机实测：旧写法 confirmX?.let{ else 分支组合期直调 }，切换开关直接崩退）。
                // 统一改成：组合期只负责显示确认对话框（有任务在跑时），副作用全部进 LaunchedEffect 协程。
                fun applyFileScope(wanted: FileAccessScope) {
                    model.setFileAccessScope(wanted)
                    model.store.notify(Notice.Message(Texts.FILE_ACCESS_SCOPE_RESTARTING))
                    confirmScope = null
                }
                val wantedScope = confirmScope
                if (wantedScope != null && taskRunning) {
                    ConfirmDialog(
                        title = Texts.FILE_ACCESS_SCOPE_RESTART_TITLE,
                        description = Texts.FILE_ACCESS_SCOPE_RESTART_DESC,
                        onDismiss = { confirmScope = null },
                        confirmLabel = Zh.COMMON_CONFIRM,
                        onConfirm = { applyFileScope(wantedScope) },
                    )
                }
                LaunchedEffect(confirmScope, taskRunning) {
                    val wanted = confirmScope ?: return@LaunchedEffect
                    if (!taskRunning) applyFileScope(wanted)
                }
                // Root 权限（用户 2026-12-07 要求）：开了之后智能体的命令可以经 su 提权，文件护栏对 su 包装的
                // 命令文本不再按范围拒绝。换了要重启引擎，有任务在跑时先问一句（和文件访问范围同一套确认）。
                val rootEnabled by model.rootAccessEnabled.collectAsStateWithLifecycle()
                var confirmRoot by remember { mutableStateOf<Boolean?>(null) }
                SettingsRow(
                    Texts.PERMISSION_ROOT,
                    description = Texts.PERMISSION_ROOT_DESC + "\n" + Texts.PERMISSION_ROOT_RESTART_HINT,
                    wide = true,
                ) {
                    ZSwitch(checked = rootEnabled, onCheckedChange = { confirmRoot = it })
                }
                fun applyRootAccess(wanted: Boolean) {
                    model.setRootAccessEnabled(wanted)
                    model.store.notify(Notice.Message(if (wanted) Texts.PERMISSION_ROOT_ENABLED_TOAST else Texts.PERMISSION_ROOT_DISABLED_TOAST))
                    confirmRoot = null
                }
                val wantedRoot = confirmRoot
                if (wantedRoot != null && taskRunning) {
                    ConfirmDialog(
                        title = Texts.PERMISSION_ROOT_RESTART_TITLE,
                        description = Texts.PERMISSION_ROOT_RESTART_DESC,
                        onDismiss = { confirmRoot = null },
                        confirmLabel = Zh.COMMON_CONFIRM,
                        onConfirm = { applyRootAccess(wantedRoot) },
                    )
                }
                LaunchedEffect(confirmRoot, taskRunning) {
                    val wanted = confirmRoot ?: return@LaunchedEffect
                    if (!taskRunning) applyRootAccess(wanted)
                }
                // 引擎常驻（DSH 范式，2026-12-11 r7 缺口 1）：开 = :engine 一直驻留；关 = 闲置 5 分钟停、
                // 下一个任务或 App 拉起时回来。不用重启引擎（scheduleIdleShutdown 排程时读），所以没有确认框。
                val keepAlive by model.keepAlive.collectAsStateWithLifecycle()
                SettingsRow(
                    Texts.KEEP_ALIVE,
                    description = Texts.KEEP_ALIVE_DESC,
                    wide = true,
                ) {
                    ZSwitch(checked = keepAlive, onCheckedChange = {
                        model.setKeepAlive(it)
                        model.store.notify(Notice.Message(if (it) Texts.KEEP_ALIVE_ENABLED_TOAST else Texts.KEEP_ALIVE_DISABLED_TOAST))
                    })
                }
                // 心跳保活（OPlus Hans 冻结器对策，2026-12-15）：引擎拉心跳子进程挡 Hans 冻进程。
                // Ready 时即时生效（ACTION_HEARTBEAT），不用重启引擎，所以没有确认框。
                val heartbeatKeepalive by model.heartbeatKeepalive.collectAsStateWithLifecycle()
                SettingsRow(
                    Texts.HEARTBEAT_KEEPALIVE,
                    description = Texts.HEARTBEAT_KEEPALIVE_DESC,
                    wide = true,
                ) {
                    ZSwitch(checked = heartbeatKeepalive, onCheckedChange = {
                        model.setHeartbeatKeepalive(it)
                        model.store.notify(Notice.Message(if (it) Texts.HEARTBEAT_KEEPALIVE_ENABLED_TOAST else Texts.HEARTBEAT_KEEPALIVE_DISABLED_TOAST))
                    })
                }
                // SSH 服务器（用户 2026-12-07 要求）：开了之后引擎里起 sshd（端口 8022），电脑能 ssh 进来。
                // 换了要重启引擎，有任务在跑时先问一句（和 Root 权限同一套确认）。
                val sshEnabled by model.moduleEnabled(EngineModules.SSH).collectAsStateWithLifecycle()
                var confirmSsh by remember { mutableStateOf<Boolean?>(null) }
                SettingsRow(
                    Texts.PERMISSION_SSH_SERVER,
                    description = Texts.PERMISSION_SSH_SERVER_DESC + "\n" + Texts.PERMISSION_SSH_RESTART_HINT,
                    wide = true,
                ) {
                    ZSwitch(checked = sshEnabled, onCheckedChange = { confirmSsh = it })
                }
                fun applySshServer(wanted: Boolean) {
                    model.setModuleEnabled(EngineModules.SSH, wanted)
                    model.store.notify(Notice.Message(if (wanted) Texts.PERMISSION_SSH_ENABLED_TOAST else Texts.PERMISSION_SSH_DISABLED_TOAST))
                    confirmSsh = null
                }
                val wantedSsh = confirmSsh
                if (wantedSsh != null && taskRunning) {
                    ConfirmDialog(
                        title = Texts.PERMISSION_SSH_RESTART_TITLE,
                        description = Texts.PERMISSION_SSH_RESTART_DESC,
                        onDismiss = { confirmSsh = null },
                        confirmLabel = Zh.COMMON_CONFIRM,
                        onConfirm = { applySshServer(wantedSsh) },
                    )
                }
                LaunchedEffect(confirmSsh, taskRunning) {
                    val wanted = confirmSsh ?: return@LaunchedEffect
                    if (!taskRunning) applySshServer(wanted)
                }
                // mihomo 代理（Clash Meta 内核，2026-12-13）：开了之后引擎里起 mihomo 守护（mixed-port 7890 当外网
                // 代理出口 + external-controller 9090 给 mcp-mihomo 的九个工具），智能体能管代理。换了要重启引擎，
                // 有任务在跑时先问一句（和 SSH 同一套确认）。
                val mihomoEnabled by model.moduleEnabled(EngineModules.MIHOMO).collectAsStateWithLifecycle()
                var confirmMihomo by remember { mutableStateOf<Boolean?>(null) }
                SettingsRow(
                    Texts.PERMISSION_MIHOMO_PROXY,
                    description = Texts.PERMISSION_MIHOMO_PROXY_DESC + "\n" + Texts.PERMISSION_SSH_RESTART_HINT,
                    wide = true,
                ) {
                    ZSwitch(checked = mihomoEnabled, onCheckedChange = { confirmMihomo = it })
                }
                fun applyMihomo(wanted: Boolean) {
                    model.setModuleEnabled(EngineModules.MIHOMO, wanted)
                    model.store.notify(Notice.Message(if (wanted) Texts.PERMISSION_MIHOMO_ENABLED_TOAST else Texts.PERMISSION_MIHOMO_DISABLED_TOAST))
                    confirmMihomo = null
                }
                val wantedMihomo = confirmMihomo
                if (wantedMihomo != null && taskRunning) {
                    ConfirmDialog(
                        title = Texts.PERMISSION_MIHOMO_RESTART_TITLE,
                        description = Texts.PERMISSION_MIHOMO_RESTART_DESC,
                        onDismiss = { confirmMihomo = null },
                        confirmLabel = Zh.COMMON_CONFIRM,
                        onConfirm = { applyMihomo(wantedMihomo) },
                    )
                }
                LaunchedEffect(confirmMihomo, taskRunning) {
                    val wanted = confirmMihomo ?: return@LaunchedEffect
                    if (!taskRunning) applyMihomo(wanted)
                }
                // ADB 自调试（fix11b，用户 2026-12-08 拍板完全对齐 LADB）：App 侧 adb server 常驻 +
                // mDNS 自动发现 + 配对一次永久免密；关掉开关 server 连同内存一起清出去。**不重启引擎**
                //（server 和引擎进程无关），所以没有「任务在跑先确认」一问；开关点击回调直接启停。
                val adbEnabled by model.adbDebugEnabled.collectAsStateWithLifecycle()
                val adbState by model.adb.state.collectAsStateWithLifecycle()
                val adbSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                // 配对框只跟着用户的动作走（2026-12-09 真机教训：不能拿 AdbState.WaitingPair 当弹框依据——
                // 开关开着而没配对过时状态会停在那（runLoop 直接返回），结果每次进权限页都自动弹框；
                // dismiss 之后状态回 Idle，又没有任何入口能重新配对）。改成 UI 本地 flag：
                // 只有「用户拨开关到开（未配对）」或「点配对按钮」才弹；dismiss / 配对成功后收起。
                var showPairDialog by remember { mutableStateOf(false) }
                LaunchedEffect(adbState) {
                    if (adbState is AdbState.Connected) showPairDialog = false
                }
                SettingsRow(
                    Texts.PERMISSION_ADB_DEBUG,
                    description = adbDescription(adbEnabled, adbState, adbSupported),
                    wide = true,
                ) {
                    // 手动入口：开关开着且没连上时都能点「配对」重开配对框。不能只按「没配对过」给入口——
                    // 配对过也可能要重配（授权失效 / 无线调试重置 / 换包），fix18 真机报「配对按钮没了没法重配」。
                    if (adbEnabled && adbState !is AdbState.Connected) {
                        ZButton(Texts.PERMISSION_ADB_PAIR_GO, onClick = { showPairDialog = true })
                    }
                    ZSwitch(checked = adbEnabled, enabled = adbSupported, onCheckedChange = { want ->
                        model.setAdbDebugEnabled(want)
                        // 开关刚打开且从没配对过：主动弹配对框——这是用户动作触发的，不是状态自己弹的。
                        if (want && !model.adb.pairedBefore) showPairDialog = true
                    })
                }
                if (showPairDialog && adbEnabled) {
                    AdbPairDialog(model, onDismiss = { showPairDialog = false })
                }
                // 多设备（2026-12-12 教授要求）：本机行可断开 + 配对过的外接设备清单
                //（实时状态 + 断/连/删）+ 添加设备入口。
                if (adbEnabled) {
                    val savedDevices by model.adb.savedDevices.collectAsStateWithLifecycle()
                    val liveStates by model.adb.liveStates.collectAsStateWithLifecycle()
                    val scope = rememberCoroutineScope()
                    var showAddDialog by remember { mutableStateOf(false) }
                    SettingsRow(
                        Texts.PERMISSION_ADB_SELF,
                        description = if (model.adb.selfDisconnected) Texts.PERMISSION_ADB_STATUS_DISCONNECTED else adbSelfStatus(adbState),
                    ) {
                        if (model.adb.selfDisconnected) {
                            ZButton(Texts.PERMISSION_ADB_CONNECT, onClick = { model.adb.connectSelf() })
                        } else if (adbState is AdbState.Connected) {
                            ZButton(Texts.PERMISSION_ADB_DISCONNECT, onClick = { model.adb.disconnectSelf() })
                        }
                    }
                    for (device in savedDevices) {
                        val live = liveFor(liveStates, device)
                        SettingsRow(device.host, description = liveText(live)) {
                            if (live == LiveState.CONNECTED) {
                                ZButton(Texts.PERMISSION_ADB_DISCONNECT, onClick = { model.adb.disconnectDevice(device) })
                            } else {
                                ZButton(Texts.PERMISSION_ADB_CONNECT, enabled = live != LiveState.UNAUTHORIZED, onClick = { scope.launch { model.adb.connectDevice(device) } })
                            }
                            ZButton(Texts.PERMISSION_ADB_REMOVE, onClick = { model.adb.removeDevice(device) })
                        }
                    }
                    SettingsRow(Texts.PERMISSION_ADB_ADD, description = Texts.PERMISSION_ADB_ADD_DESC) {
                        ZButton(Texts.PERMISSION_ADB_ADD, onClick = { showAddDialog = true })
                    }
                    if (showAddDialog) {
                        AdbAddDeviceDialog(model, onDismiss = { showAddDialog = false })
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionCaption(Texts.PERMISSION_GROUP_BACKGROUND)
            SettingsCard {
                SettingsRow(deviceTitle(), description = Texts.PERMISSION_RECENTS_LOCK) {}
                SettingsRow(Texts.PERMISSION_BATTERY, description = Texts.PERMISSION_BATTERY_DESC) {
                    ZSwitch(
                        checked = grants.batteryExempt,
                        onCheckedChange = {
                            // 没豁免时先弹系统的确认框，弹不出来就去这个 App 的电池用量页；已经豁免了就打开电池用量页，可以在那里改回去。
                            open(if (grants.batteryExempt) listOf(appBatteryUsageIntent(context)) else listOf(batteryExemptionRequestIntent(context), appBatteryUsageIntent(context)))
                        },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionCaption(Texts.PERMISSION_GROUP_DEVELOPMENT)
            SettingsCard {
                // 纯粹的系统权限：点开关就是打开系统那个页面，在那里开或者关。开了之后每次安装仍要用户在系统弹窗里点「安装」。
                SettingsRow(Texts.PERMISSION_INSTALL_APPS, description = Texts.PERMISSION_INSTALL_APPS_DESC) {
                    ZSwitch(checked = grants.installApps, onCheckedChange = { open(listOf(installAppsIntent(context))) })
                }
            }
        }
    }
}

/** 分组的小标题。 */
@Composable
private fun SectionCaption(text: String) {
    Text(text, style = ZCodeType.uiSm.copy(fontWeight = FontWeight.SemiBold), color = ZCodeTheme.colors.foregroundSubtlest, modifier = Modifier.padding(start = 4.dp))
}

/** ADB 开关的说明行：功能一句话 + 实时状态（启动中 / 未配对 / 等授权 / 已连接 / 环境问题）。 */
private fun adbDescription(enabled: Boolean, state: AdbState, supported: Boolean): String {
    val status = when {
        !supported -> Texts.PERMISSION_ADB_NEEDS_ANDROID_11
        state is AdbState.Starting -> Texts.PERMISSION_ADB_STATUS_STARTING
        state is AdbState.WaitingPair -> Texts.PERMISSION_ADB_STATUS_WAIT_PAIR
        state is AdbState.Pairing -> Texts.PERMISSION_ADB_STATUS_WAIT_PAIR
        state is AdbState.WaitingApproval -> Texts.PERMISSION_ADB_STATUS_WAIT_APPROVAL
        state is AdbState.Connecting -> Texts.PERMISSION_ADB_STATUS_CONNECTING
        state is AdbState.Connected -> Texts.PERMISSION_ADB_STATUS_CONNECTED
        state is AdbState.Failed -> state.message
        else -> ""
    }
    val base = Texts.PERMISSION_ADB_DEBUG_DESC
    return if (status.isEmpty()) base else "$base\n状态：$status"
}

/**
 * ADB 配对框（LADB dialog_pair 对齐）：端口 + 6 位配对码，都从系统的「无线调试」页抄。
 * 只在用户动作触发时显示（开关刚打开未配对 / 点「配对」按钮），[onDismiss] 同时关掉 UI 的弹框 flag。
 * 点配对交给 [AdbController.pair]；没成功会回到 WaitingPair 状态，框里显示失败原因可以再试。
 */
@Composable
private fun AdbPairDialog(model: AppModel, onDismiss: () -> Unit) {
    var port by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val adbState by model.adb.state.collectAsStateWithLifecycle()
    val pairFailed by model.adb.pairFailed.collectAsStateWithLifecycle()
    fun close() {
        model.adb.dismissPairing()
        onDismiss()
    }
    ZDialog(
        onDismissRequest = ::close,
        title = Texts.PERMISSION_ADB_PAIR_TITLE,
    ) {
        Text(Texts.PERMISSION_ADB_PAIR_DESC, style = ZCodeType.uiBase, color = MaterialTheme.colorScheme.onSurface)
        // 配对失败要说话（fix11b 真机教训：静默回弹让用户以为按钮没反应）。
        if (pairFailed) {
            Text(Texts.PERMISSION_ADB_PAIR_FAILED, style = ZCodeType.uiSm, color = MaterialTheme.colorScheme.error)
        } else if (adbState is AdbState.Failed) {
            // 无线调试没开时提示一句（连不上多半是它）。
            Text(Texts.PERMISSION_ADB_PAIR_WIRELESS_OFF, style = ZCodeType.uiSm, color = MaterialTheme.colorScheme.error)
        }
        // numeric = true 弹数字键盘（fix11b 真机教训：文本键盘 + 中文输入法组合态会被
        // filter(Char::isDigit) 打断，用户打了字进不去，像「输入无效」）。
        ZTextField(
            value = port,
            onValueChange = { port = it.filter(Char::isDigit).take(5) },
            placeholder = Texts.PERMISSION_ADB_PAIR_PORT,
            enabled = adbState !is AdbState.Pairing,
            numeric = true,
        )
        ZTextField(
            value = code,
            onValueChange = { code = it.filter(Char::isDigit).take(6) },
            placeholder = Texts.PERMISSION_ADB_PAIR_CODE,
            enabled = adbState !is AdbState.Pairing,
            numeric = true,
        )
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZButton(Texts.PERMISSION_ADB_PAIR_SKIP, onClick = ::close)
            ZButton(
                Texts.PERMISSION_ADB_PAIR_GO,
                enabled = port.length >= 4 && code.length == 6 && adbState !is AdbState.Pairing,
                onClick = { model.adb.pair(port = port, code = code) },
            )
        }
    }
}

/**
 * 添加设备的配对框（2026-12-12 多设备）：对方 IP + 配对端口 + 6 位码（对方手机的「使用配对码
 * 配对设备」页抄）。配对成功后 [AdbController.pair] 把它进清单，主循环负责连上。
 */
@Composable
private fun AdbAddDeviceDialog(model: AppModel, onDismiss: () -> Unit) {
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val adbState by model.adb.state.collectAsStateWithLifecycle()
    val pairFailed by model.adb.pairFailed.collectAsStateWithLifecycle()
    fun close() {
        model.adb.dismissPairing()
        onDismiss()
    }
    ZDialog(
        onDismissRequest = ::close,
        title = Texts.PERMISSION_ADB_ADD_TITLE,
    ) {
        Text(Texts.PERMISSION_ADB_ADD_DESC, style = ZCodeType.uiBase, color = MaterialTheme.colorScheme.onSurface)
        if (pairFailed) {
            Text(Texts.PERMISSION_ADB_PAIR_FAILED, style = ZCodeType.uiSm, color = MaterialTheme.colorScheme.error)
        }
        ZTextField(
            value = host,
            onValueChange = { host = it.trim() },
            placeholder = Texts.PERMISSION_ADB_ADD_HOST,
            enabled = adbState !is AdbState.Pairing,
        )
        ZTextField(
            value = port,
            onValueChange = { port = it.filter(Char::isDigit).take(5) },
            placeholder = Texts.PERMISSION_ADB_ADD_PAIR_PORT,
            enabled = adbState !is AdbState.Pairing,
            numeric = true,
        )
        ZTextField(
            value = code,
            onValueChange = { code = it.filter(Char::isDigit).take(6) },
            placeholder = Texts.PERMISSION_ADB_PAIR_CODE,
            enabled = adbState !is AdbState.Pairing,
            numeric = true,
        )
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZButton(Texts.PERMISSION_ADB_PAIR_SKIP, onClick = ::close)
            ZButton(
                Texts.PERMISSION_ADB_PAIR_GO,
                enabled = host.isNotBlank() && port.length >= 4 && code.length == 6 && adbState !is AdbState.Pairing,
                onClick = { model.adb.pair(host = host, port = port, code = code) },
            )
        }
    }
}

/** 本机行的状态字（没断开时）：跟 [adbDescription] 同一套，不带基础句。 */
private fun adbSelfStatus(state: AdbState): String? = when (state) {
    is AdbState.Connected -> Texts.PERMISSION_ADB_STATUS_CONNECTED
    is AdbState.WaitingApproval -> Texts.PERMISSION_ADB_STATUS_WAIT_APPROVAL
    is AdbState.Connecting -> Texts.PERMISSION_ADB_STATUS_CONNECTING
    is AdbState.Starting -> Texts.PERMISSION_ADB_STATUS_STARTING
    is AdbState.WaitingPair, is AdbState.Pairing -> Texts.PERMISSION_ADB_STATUS_WAIT_PAIR
    is AdbState.Failed -> state.message
    is AdbState.Idle, is AdbState.Disconnected -> null
}

/** 外接设备的实时状态：端口已知按 serial 查，没查到过就找同 host 的任意行。 */
private fun liveFor(liveStates: Map<String, LiveState>, device: AdbDevice): LiveState {
    if (device.port.isNotBlank()) return liveStates["${device.host}:${device.port}"] ?: LiveState.ABSENT
    return liveStates.entries.firstOrNull { it.key.startsWith("${device.host}:") }?.value ?: LiveState.ABSENT
}

private fun liveText(live: LiveState): String = when (live) {
    LiveState.CONNECTED -> Texts.PERMISSION_ADB_LIVE_CONNECTED
    LiveState.UNAUTHORIZED -> Texts.PERMISSION_ADB_LIVE_UNAUTHORIZED
    LiveState.OFFLINE -> Texts.PERMISSION_ADB_LIVE_OFFLINE
    LiveState.ABSENT -> Texts.PERMISSION_ADB_LIVE_ABSENT
}

/** 不用申请的那几项右边的状态字（「必需」「常开」）。 */
@Composable
private fun StaticTag(text: String) {
    Text(text, style = ZCodeType.uiSm, color = ZCodeTheme.colors.foregroundSubtlest)
}

/** 这台设备的名字：厂商 · Android 版本。P26 报的是「Xelex · Android 14」。 */
private fun deviceTitle(): String =
    "${Build.MANUFACTURER.replaceFirstChar { it.uppercaseChar() }} · Android ${Build.VERSION.RELEASE}"
