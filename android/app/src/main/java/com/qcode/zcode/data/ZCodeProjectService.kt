package com.qcode.zcode.data

import com.qcode.zcode.rpc.RpcClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * 项目与文件的服务（C 档拆分的第五个 service，方案见 outputs/q-zcode-C档-Kotlin侧模块拆分方案-20261209.md）。
 * 聚合 Project 频道（项目树、增删改）和 File 频道的文件面板方法（列目录、读文本、读媒体预览）。
 */
class ZCodeProjectService(private val rpc: RpcClient) {

    // ── 项目（上游 IProjectService）────────────────────────────────────────

    /** 左侧栏要的全部数据：项目和它们下面的任务。 */
    suspend fun readTree(): JsonObject = readProjectTree(includeDeleted = false)

    /**
     * 整个项目树。[includeDeleted] 为 true 时连软删除的项目和已删除的任务一起给（设置里的项目管理、归档管理用）；
     * 平时（侧栏）不要已删除的。
     */
    suspend fun readProjectTree(includeDeleted: Boolean): JsonObject =
        (rpc.call(Channels.Project, "readTree", jsonObj("includeDeleted" to if (includeDeleted) true else null, "includeDeletedTasks" to if (includeDeleted) true else null)) as? JsonObject)
            ?: jsonObj()

    /** 改一个已有项目的名字和 / 或置顶（上游只传要改的字段）。 */
    suspend fun updateProject(id: String, name: String? = null, pinned: Boolean? = null): JsonObject =
        (rpc.call(Channels.Project, "saveProject", jsonObj("id" to id, "name" to name, "pinned" to pinned)) as? JsonObject) ?: jsonObj()

    /** 移除项目（软删除：侧栏和项目选择器里不再出现，会话保留，磁盘上的文件不动）。 */
    suspend fun deleteProject(id: String) {
        rpc.call(Channels.Project, "deleteProject", jsonObj("id" to id))
    }

    /** 把移除的项目恢复回来。 */
    suspend fun restoreProject(id: String): JsonObject =
        (rpc.call(Channels.Project, "restoreProject", jsonObj("id" to id)) as? JsonObject) ?: jsonObj()

    /**
     * 添加项目（相当于「打开文件夹」）。返回建好的项目。
     *
     * 「打开一个目录」（[reuseExistingRoot]）时服务端要求请求里**只能有** `roots`（恰好一个）、`reuseExistingRoot`
     * 和可选的 `hostId`，多带任何别的字段都会被拒（`project.invalid-directory-open`）。它的含义是：已经有项目
     * 包含这个目录就复用那个项目，否则新建一个只有这个目录的项目。
     */
    suspend fun saveProject(roots: List<String>, name: String? = null, reuseExistingRoot: Boolean = false): JsonObject {
        val params = if (reuseExistingRoot) {
            jsonObj("roots" to roots.take(1), "reuseExistingRoot" to true)
        } else {
            jsonObj("roots" to roots, "primaryRoot" to roots.firstOrNull(), "name" to name?.takeIf { it.isNotBlank() })
        }
        return (rpc.call(Channels.Project, "saveProject", params) as? JsonObject) ?: jsonObj()
    }

    /** 全部项目（项目选择器用）。 */
    suspend fun readProjects(): List<JsonObject> = (rpc.call(Channels.Project, "readProjects", jsonObj()) as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    /** 一个任务的全部目录：主目录加上项目的附加目录。文件引用要在这些目录里搜。 */
    suspend fun resolveSessionDirectories(workspacePath: String, taskId: String): JsonObject =
        (rpc.call(Channels.Project, "resolveSessionDirectories", jsonObj("workspacePath" to workspacePath, "taskId" to taskId)) as? JsonObject) ?: jsonObj()

    // ── 文件（上游 IFileService）───────────────────────────────────────────

    /** 官方首次启动时准备的对话工作区目录（`~/.zcode/workspace/default`）。 */
    suspend fun ensureConversationWorkspace(): JsonObject =
        (rpc.call(Channels.File, "ensureConversationWorkspace") as? JsonObject) ?: jsonObj()

    /** 在一个根目录下搜文件。宿主侧先建好文件索引再匹配，返回不超过 limit 条的候选。 */
    suspend fun searchWorkspaceFiles(rootPath: String, query: String, limit: Int? = null, refresh: Boolean = false): List<JsonObject> =
        (rpc.call(
            Channels.File,
            "searchWorkspaceFiles",
            jsonObj("rootPath" to rootPath, "query" to query, "limit" to limit, "refresh" to if (refresh) true else null),
        ) as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    /** 一个目录下的条目 `{ name, path, type: "directory" | "file", isSymbolicLink }`，目录在前；带点开头的隐藏条目。 */
    suspend fun fileReaddir(path: String): List<JsonObject> =
        (rpc.call(Channels.File, "readdir", jsonObj("path" to path, "includeHidden" to true)) as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    /** 文本文件的一段 `{ path, content, offset, bytesRead, totalBytes, truncated, isBinary }`；最多读 256 KB。 */
    suspend fun fileReadText(path: String): JsonObject =
        (rpc.call(Channels.File, "readTextFile", jsonObj("path" to path, "length" to 262_144)) as? JsonObject) ?: jsonObj()

    /** 图片等媒体 `{ path, mediaType, dataBase64, totalBytes }`。 */
    suspend fun fileReadMedia(path: String): JsonObject =
        (rpc.call(Channels.File, "readMediaPreview", jsonObj("path" to path)) as? JsonObject) ?: jsonObj()
}
