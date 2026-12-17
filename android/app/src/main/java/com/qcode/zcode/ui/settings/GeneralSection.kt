package com.qcode.zcode.ui.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qcode.zcode.data.ConfigBackup
import com.qcode.zcode.data.Notice
import com.qcode.zcode.data.UpdateStore
import com.qcode.zcode.data.jsonObj
import com.qcode.zcode.data.str
import com.qcode.zcode.ui.AppModel
import com.qcode.zcode.ui.Texts
import com.qcode.zcode.ui.Zh
import com.qcode.zcode.ui.components.ZButton
import com.qcode.zcode.ui.components.ZTextField
import com.qcode.zcode.ui.theme.ZCodeTheme
import com.qcode.zcode.ui.theme.ZCodeType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 设置里的「常规」（上游 `settingsPageHelpers.tsx` 的 GeneralSectionContent）。
 *
 * Mac 版这一页有 19 项。这里只放后端真的会用、而且在安卓上有对应概念的（用户 2026-12-04 定的做法，`docs/01` 第 36 条）：
 * 目前是网络代理三项——服务端读它决定模型请求和智能体子进程的网络出口（`packages/services/src/node.ts`）。
 * Mac 版这一页里的「任务通知」「通知声音」是带系统权限的开关，按 `docs/01` 第 38 条放在「权限」分区（`PermissionsSection.kt`）。
 * 其余的去处见 `docs/02`「设置页」一节：桌面专属的不做；依赖还没做的功能的（终端字体、引导）等功能做的时候一起接。
 */
@Composable
fun GeneralSection(model: AppModel) {
    val context = LocalContext.current
    SettingsSectionFrame(model, Zh.SETTINGS_SYSTEM_TITLE) {
        SettingsCard {
            ProxyRow(
                title = Zh.SETTINGS_HTTP_PROXY,
                description = Zh.SETTINGS_HTTP_PROXY_DESCRIPTION,
                placeholder = Zh.SETTINGS_HTTP_PROXY_PLACEHOLDER,
                key = "httpProxy",
                model = model,
            )
            ProxyRow(
                title = Zh.SETTINGS_HTTP_PROXY_NO_PROXY,
                description = Zh.SETTINGS_HTTP_PROXY_NO_PROXY_DESCRIPTION,
                placeholder = Zh.SETTINGS_HTTP_PROXY_NO_PROXY_PLACEHOLDER,
                key = "httpProxyNoProxy",
                model = model,
                // 多条规则用英文逗号隔开；保存时去掉多余的空格和空项。
                normalize = { value -> value.split(',').map(String::trim).filter(String::isNotEmpty).joinToString(",") },
            )
            ProxyRow(
                title = Zh.SETTINGS_HTTP_PROXY_CA_CERT_PATH,
                description = Zh.SETTINGS_HTTP_PROXY_CA_CERT_PATH_DESCRIPTION,
                placeholder = Zh.SETTINGS_HTTP_PROXY_CA_CERT_PATH_PLACEHOLDER,
                key = "httpProxyCaCertPath",
                model = model,
            )
        }
        // 「回车键发送消息」（fix10b，用户 2026-12-08 要求）：纯界面偏好，改完立即生效，不碰引擎、不用重启。
        SettingsCard {
            val enterSends by model.uiPrefs.enterSendsMessage.collectAsStateWithLifecycle()
            SettingsRow(
                title = Texts.ENTER_SENDS_MESSAGE,
                description = Texts.ENTER_SENDS_MESSAGE_DESC,
            ) {
                ZSwitch(checked = enterSends, onCheckedChange = model.uiPrefs::setEnterSendsMessage)
            }
        }
        // 版本号和检查更新（原来是单独一行居中的版本号；用户 2026-12-06 要求在这里能检查更新、下载、安装）。
        UpdateCard(model)
        // 配置备份（2026-12-15）：六存储快照存 files/backups/；从快照恢复要重启引擎。
        BackupCard(model)
    }
}

/**
 * 版本 + 检查更新：读 COS 上的清单、比内部版本号；有新版本就在这一张卡片里下载、安装（[UpdateStore]）。
 * 按钮只有一个是主操作，随状态换：检查更新 → 下载更新 → 安装更新；失败时按失败的那一步重试。
 */
@Composable
private fun UpdateCard(model: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by model.updates.state.collectAsStateWithLifecycle()
    val info = state.info
    val permission = remember { installAppsIntent(context) }
    SettingsCard {
        SettingsRow(
            title = Texts.APP_VERSION.replace("{version}", appVersionName(context)),
            description = when (state.phase) {
                UpdateStore.Phase.Idle -> Texts.UPDATE_DESCRIPTION
                UpdateStore.Phase.Checking -> Texts.UPDATE_CHECKING
                UpdateStore.Phase.UpToDate -> Texts.UPDATE_UP_TO_DATE
                UpdateStore.Phase.Available -> Texts.UPDATE_AVAILABLE.replace("{version}", info?.versionName.orEmpty())
                UpdateStore.Phase.Downloading -> Texts.UPDATE_DOWNLOADING
                UpdateStore.Phase.Downloaded -> Texts.UPDATE_DOWNLOADED
                UpdateStore.Phase.Failed -> state.error ?: Texts.UPDATE_FAILED
            },
            detail = {
                when {
                    state.phase == UpdateStore.Phase.Downloading -> Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                        val progress = state.progress
                        if (progress >= 0) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        if (state.totalBytes > 0) {
                            Text(
                                "${mb(state.downloadedBytes)} / ${mb(state.totalBytes)} MB",
                                style = ZCodeType.uiXs,
                                color = ZCodeTheme.colors.foregroundSubtle,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    state.phase == UpdateStore.Phase.Available && info != null && info.changelog.isNotBlank() -> Text(
                        info.changelog.trim(),
                        style = ZCodeType.uiSm,
                        color = ZCodeTheme.colors.foregroundSubtle,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                    state.phase == UpdateStore.Phase.Failed && state.needsInstallPermission -> Text(
                        Texts.UPDATE_NEED_PERMISSION,
                        style = ZCodeType.uiSm,
                        color = ZCodeTheme.colors.warning,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                }
            },
            control = {
                when {
                    state.phase == UpdateStore.Phase.Downloaded || (state.phase == UpdateStore.Phase.Failed && state.file != null) ->
                        ZButton(Texts.UPDATE_INSTALL, onClick = { model.updates.install() }, primary = true)
                    state.phase == UpdateStore.Phase.Available ||
                        (state.phase == UpdateStore.Phase.Failed && info != null && !state.needsInstallPermission) ->
                        ZButton(Texts.UPDATE_DOWNLOAD, onClick = { scope.launch { model.updates.download() } }, primary = true)
                    state.phase == UpdateStore.Phase.Failed && state.needsInstallPermission ->
                        ZButton(Texts.UPDATE_OPEN_PERMISSION, onClick = { runCatching { context.startActivity(permission) } })
                    state.phase == UpdateStore.Phase.Checking ->
                        ZButton(Texts.UPDATE_CHECK, onClick = {}, enabled = false, loading = true)
                    state.phase == UpdateStore.Phase.Downloading ->
                        ZButton(Texts.UPDATE_DOWNLOAD, onClick = {}, enabled = false, loading = true)
                    else -> ZButton(Texts.UPDATE_CHECK, onClick = { scope.launch { model.updates.check() } })
                }
            },
        )
    }
}

/** 下载进度里的兆数：一位小数。 */
private fun mb(bytes: Long): String = "%.1f".format(bytes / 1048576.0)

/** 装在手机上的这一版的版本名（来自构建配置里的 versionName）。 */
@Suppress("DEPRECATION")
private fun appVersionName(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }.getOrDefault("")

/**
 * 网络代理的一行（上游 `settingsPageHelpers.tsx` 的代理三行）：标题、说明，下面是等宽的输入框和「保存」。
 * 输入只改草稿，点「保存」（或按键盘上的完成键）才写进服务端的设置；没改动时「保存」是灰的。
 * 清空输入再保存表示删掉这一项。服务端收下后提示要重启才生效。
 */
@Composable
private fun ProxyRow(title: String, description: String, placeholder: String, key: String, model: AppModel, normalize: (String) -> String = { it.trim() }) {
    val settings by model.settings.settings.collectAsStateWithLifecycle()
    val saved = settings?.str(key).orEmpty()
    var draft by remember(saved) { mutableStateOf(saved) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalFocusManager.current

    fun save() {
        if (draft == saved || saving) return
        keyboard.clearFocus()
        saving = true
        scope.launch {
            try {
                model.settings.update(jsonObj(key to normalize(draft)))
                model.store.notify(Notice.Message(Zh.SETTINGS_HTTP_PROXY_SAVED_HINT))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                model.store.notify(Notice.Message(error.message ?: error.toString()))
            } finally {
                saving = false
            }
        }
    }

    Column(Modifier.fillMaxWidth().background(ZCodeTheme.colors.card).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(title, style = ZCodeType.uiBaseMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = ZCodeType.uiBase.copy(lineHeight = 24.sp), color = ZCodeTheme.colors.foregroundSubtle, modifier = Modifier.padding(top = 4.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                placeholder = placeholder,
                mono = true,
                enabled = !saving,
                onSearch = { save() },
            )
            ZButton(Zh.SETTINGS_DATA_BASE_DIR_SAVE, primary = true, enabled = draft != saved && !saving, loading = saving, onClick = ::save)
        }
    }
}

/**
 * 配置备份（2026-12-15）：六个配置存储（EnginePrefs/UiPrefs/setting.json/provider_config.json/
 * MCP 配置/模块配置）快照存进 files/backups/。四个动作：恢复（停引擎 → 写回 → 起引擎，
 * [AppModel.restoreConfigBackup]）、删除（只删私有目录副本）、导出（MediaStore 复制到
 * Download/QCode/，卸载幸存）、导入（SAF 文件选择器读回，重装后恢复用）。
 * 恢复和删除确认走同一套 [ConfirmDialog]。
 */
@Composable
private fun BackupCard(model: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var backups by remember { mutableStateOf(model.configBackup.list()) }
    var confirm by remember { mutableStateOf<ConfigBackup.Backup?>(null) }
    var deleteTarget by remember { mutableStateOf<ConfigBackup.Backup?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = model.configBackup.importFrom(uri)
                backups = model.configBackup.list()
                model.store.notify(Notice.Message(if (imported != null) Texts.CONFIG_BACKUP_IMPORTED else Texts.CONFIG_BACKUP_IMPORT_FAILED))
            }
        }
    }
    SettingsCard {
        SettingsRow(
            title = Texts.CONFIG_BACKUP,
            description = Texts.CONFIG_BACKUP_DESC,
            detail = {
                if (backups.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(Texts.CONFIG_BACKUP_LIST, style = ZCodeType.uiXs, color = ZCodeTheme.colors.foregroundSubtle)
                        for (b in backups.take(10)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    b.savedAt + if (b.versionName.isNotEmpty()) "（${b.versionName}）" else "",
                                    style = ZCodeType.uiSm,
                                    color = ZCodeTheme.colors.foregroundSubtle,
                                    modifier = Modifier.weight(1f),
                                )
                                ZButton(Texts.CONFIG_BACKUP_RESTORE, onClick = { confirm = b })
                                ZButton(
                                    Texts.CONFIG_BACKUP_EXPORT,
                                    onClick = {
                                        scope.launch {
                                            val name = model.configBackup.export(b)
                                            model.store.notify(
                                                Notice.Message(
                                                    if (name != null) Texts.CONFIG_BACKUP_EXPORTED.replace("{name}", name)
                                                    else Texts.CONFIG_BACKUP_EXPORT_FAILED
                                                )
                                            )
                                        }
                                    },
                                )
                                ZButton(Texts.CONFIG_BACKUP_DELETE, onClick = { deleteTarget = b }, danger = true)
                            }
                        }
                    }
                }
            },
            control = {
                ZButton(Texts.CONFIG_BACKUP_IMPORT, onClick = { importLauncher.launch(arrayOf("*/*")) })
                ZButton(
                    Texts.CONFIG_BACKUP_SAVE,
                    onClick = {
                        scope.launch {
                            val file = model.configBackup.save(appVersionName(context))
                            backups = model.configBackup.list()
                            model.store.notify(Notice.Message(if (file != null) Texts.CONFIG_BACKUP_SAVED else Texts.CONFIG_BACKUP_SAVE_FAILED))
                        }
                    },
                )
            },
        )
    }
    val wanted = confirm
    if (wanted != null) {
        ConfirmDialog(
            title = Texts.CONFIG_BACKUP_RESTORE_TITLE,
            description = Texts.CONFIG_BACKUP_RESTORE_DESC.replace("{at}", wanted.savedAt),
            confirmLabel = Zh.COMMON_CONFIRM,
            onDismiss = { confirm = null },
            onConfirm = {
                confirm = null
                scope.launch {
                    val failures = model.restoreConfigBackup(wanted)
                    model.store.notify(
                        Notice.Message(
                            if (failures.isEmpty()) Texts.CONFIG_BACKUP_RESTORED
                            else Texts.CONFIG_BACKUP_RESTORED_PARTIAL + "：" + failures.joinToString("、")
                        )
                    )
                }
            },
        )
    }
    val doomed = deleteTarget
    if (doomed != null) {
        ConfirmDialog(
            title = Texts.CONFIG_BACKUP_DELETE_TITLE,
            description = Texts.CONFIG_BACKUP_DELETE_DESC.replace("{at}", doomed.savedAt),
            confirmLabel = Zh.COMMON_CONFIRM,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    model.configBackup.delete(doomed)
                    backups = model.configBackup.list()
                    model.store.notify(Notice.Message(Texts.CONFIG_BACKUP_DELETED))
                }
            },
        )
    }
}
