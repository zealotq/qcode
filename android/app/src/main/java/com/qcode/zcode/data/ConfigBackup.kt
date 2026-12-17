package com.qcode.zcode.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 配置备份（2026-12-15）：把全部配置存成本地快照（files/backups/config-<时间戳>.json），
 * 从快照恢复。
 *
 * 快照六个存储：
 * ① EnginePrefs（SharedPreferences "engine"）——平台开关：文件范围/Root/ADB/引擎常驻/心跳/模块开关
 * ② UiPrefs（SharedPreferences "zcode-ui"）——界面偏好：主题/字号/代码主题/通知/声音/回车发送/动画
 * ③ v2/setting.json——引擎侧设置（项目/浏览器/来源/会话…）
 * ④ v2/provider_config.json——模型供应商（含 API key）
 * ⑤ cli/config.json——MCP 服务登记与 allowedTools
 * ⑥ mihomo.json / openviking.json / python-bridge.json——模块配置
 *
 * 恢复顺序（AppModel.restoreConfigBackup 编排）：停引擎 → 等退出 → 写回六存储 →
 * uiPrefs.reload() → 起引擎。备份在 App 私有目录，随覆盖安装存活；**卸载会连私有目录一起删**，
 * 所以有 [export]：复制一份到 Download/QCode/（用户可见），重装后再 [importFrom] 导回来。
 */
class ConfigBackup(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    private val readable = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    /** ~/.zcode（引擎 home 数据目录）。 */
    private val zcodeDir: File get() = File(context.filesDir, "home/.zcode")
    private val backupDir: File get() = File(context.filesDir, "backups")

    /** 一份备份：文件 + 保存时间 + 保存时的版本名。 */
    data class Backup(val file: File, val savedAt: String, val versionName: String)

    /** 备份清单（新到旧，坏文件跳过）。 */
    fun list(): List<Backup> {
        val dir = backupDir
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles { f -> f.isFile && f.name.startsWith("config-") && f.name.endsWith(".json") }
            ?.sortedByDescending { it.name } ?: return emptyList()
        return files.mapNotNull { f ->
            runCatching {
                val obj = json.parseToJsonElement(f.readText()) as? JsonObject ?: return@mapNotNull null
                Backup(f, obj.str("savedAt").orEmpty(), obj.str("versionName").orEmpty())
            }.getOrNull()
        }
    }

    /** 保存：六存储快照 → backups/config-<时间戳>.json。失败返回 null。 */
    fun save(versionName: String): File? = runCatching {
        val snapshot = jsonObj(
            "schemaVersion" to 1,
            "savedAt" to readable.format(Date()),
            "versionName" to versionName,
            "enginePrefs" to prefsSnapshot("engine"),
            "uiPrefs" to prefsSnapshot("zcode-ui"),
            "engineSettings" to fileSnapshot(File(zcodeDir, "v2/setting.json")),
            "providerConfig" to fileSnapshot(File(zcodeDir, "v2/provider_config.json")),
            "mcpConfig" to fileSnapshot(File(zcodeDir, "cli/config.json")),
            "moduleConfigs" to jsonObj(
                "mihomo.json" to fileSnapshot(File(zcodeDir, "mihomo.json")),
                "openviking.json" to fileSnapshot(File(zcodeDir, "openviking.json")),
                "python-bridge.json" to fileSnapshot(File(zcodeDir, "python-bridge.json")),
            ),
        )
        backupDir.mkdirs()
        val file = File(backupDir, "config-${stamp.format(Date())}.json")
        file.writeText(snapshot.toString())
        file
    }.getOrNull()

    /** 恢复：写回六存储（调用方先停引擎）。返回失败的存储名清单（空 = 全部成功）。 */
    fun restore(backup: File): List<String> {
        val failures = mutableListOf<String>()
        val root = runCatching { json.parseToJsonElement(backup.readText()) as? JsonObject }.getOrNull()
            ?: return listOf("快照读不出：${backup.name}")
        restorePrefs(root, "enginePrefs", "engine", failures)
        restorePrefs(root, "uiPrefs", "zcode-ui", failures)
        writeJson(root, "engineSettings", File(zcodeDir, "v2/setting.json"), failures)
        writeJson(root, "providerConfig", File(zcodeDir, "v2/provider_config.json"), failures)
        writeJson(root, "mcpConfig", File(zcodeDir, "cli/config.json"), failures)
        val modules = root.sub("moduleConfigs")
        if (modules != null) {
            for (name in listOf("mihomo.json", "openviking.json", "python-bridge.json")) {
                writeJson(modules, name, File(zcodeDir, name), failures)
            }
        }
        return failures
    }

    /** 删除一份快照（files/backups/ 下的文件）。返回是否删成。 */
    fun delete(backup: Backup): Boolean = backup.file.delete()

    /**
     * 导出一份快照到 Download/QCode/（用户可见的副本，卸载幸存）。走 MediaStore 写入，
     * 不依赖「所有文件访问」权限；API 29 没有 RELATIVE_PATH，落 Download 根目录。
     * 返回导出的文件名，失败 null。
     */
    fun export(backup: Backup): String? = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, backup.file.name)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) put(MediaStore.Downloads.RELATIVE_PATH, "Download/QCode/")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore 没给 uri")
        context.contentResolver.openOutputStream(uri)?.use { out -> backup.file.inputStream().use { it.copyTo(out) } }
            ?: error("打不开输出流")
        backup.file.name
    }.getOrNull()

    /**
     * 导入：从系统文件选择器拿到的 uri（比如导出到 Download 的副本）读回一份快照 JSON，
     * 存进 files/backups/（新时间戳命名）。解析不出、或没有 schemaVersion（不是 QCode 快照）返回 null。
     */
    fun importFrom(uri: Uri): Backup? = runCatching {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: error("读不出")
        val obj = json.parseToJsonElement(text) as? JsonObject ?: error("不是 JSON")
        obj["schemaVersion"] ?: error("不是 QCode 配置快照")
        backupDir.mkdirs()
        val file = File(backupDir, "config-${stamp.format(Date())}.json")
        file.writeText(text)
        Backup(file, obj.str("savedAt").orEmpty(), obj.str("versionName").orEmpty())
    }.getOrNull()

    /** SharedPreferences.all → JsonObject（String/Int/Long/Boolean/Float/Set 都能回来）。 */
    private fun prefsSnapshot(name: String): JsonObject {
        val obj = LinkedHashMap<String, JsonElement>()
        for ((key, value) in context.getSharedPreferences(name, Context.MODE_PRIVATE).all) {
            obj[key] = when (value) {
                is Set<*> -> JsonArray(value.map { (it ?: "").toJsonElement() })
                else -> value.toJsonElement()
            }
        }
        return JsonObject(obj)
    }

    /** JSON 文件 → JsonElement（缺或坏 = JsonNull，恢复时跳过）。 */
    private fun fileSnapshot(file: File): JsonElement = runCatching {
        json.parseToJsonElement(file.readText())
    }.getOrDefault(JsonNull)

    /** 写回一份 SharedPreferences：先清旧键再按快照写（commit——引擎进程启动时马上要读到）。 */
    private fun restorePrefs(root: JsonObject, key: String, name: String, failures: MutableList<String>) {
        val snapshot = root.sub(key) ?: return
        runCatching {
            val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            for (existing in prefs.all.keys) editor.remove(existing)
            for ((k, v) in snapshot) {
                when (v) {
                    is JsonPrimitive -> {
                        val content = v.content
                        when {
                            v.isString -> editor.putString(k, content)
                            content == "true" -> editor.putBoolean(k, true)
                            content == "false" -> editor.putBoolean(k, false)
                            else -> {
                                val long = content.toLongOrNull()
                                if (long != null) {
                                    // 两本 prefs 实际只有 Int（没有 Long/Float）——Int 范围写回 Int，
                                    // 否则日后 getInt 读 Long 会 ClassCastException。
                                    if (long >= Int.MIN_VALUE.toLong() && long <= Int.MAX_VALUE.toLong()) editor.putInt(k, long.toInt())
                                    else editor.putLong(k, long)
                                }
                            }
                        }
                    }
                    is JsonArray -> {
                        // Set<String>（当前 prefs 没有，兜底）
                        editor.putStringSet(k, v.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.toSet())
                    }
                    else -> {}
                }
            }
            editor.commit()
        }.onFailure { failures.add(key) }
    }

    /** 写回一份引擎侧 JSON（快照里是 JsonNull = 当时就没有这个文件，跳过）。 */
    private fun writeJson(root: JsonObject, key: String, target: File, failures: MutableList<String>) {
        val element = root[key] ?: return
        if (element is JsonNull) return
        runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(element.toString())
            tmp.renameTo(target)
        }.onFailure { failures.add("${key} → ${target.name}") }
    }
}