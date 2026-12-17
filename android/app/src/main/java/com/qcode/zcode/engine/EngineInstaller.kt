package com.qcode.zcode.engine

import android.content.Context
import android.system.Os
import android.util.Log
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 把 assets 里的 engine.zip 解压到 files/engine/<版本>，每个引擎版本只做一次。在 :engine 进程里执行。
 * 做法与 DSH-Android 的 EngineInstaller 相同。
 */
object EngineInstaller {
    private const val TAG = "EngineInstaller"

    /** assets/engine.sha256 的前 16 位十六进制作为版本目录名。 */
    fun version(context: Context): String =
        context.assets.open("engine.sha256").bufferedReader().readText().trim().take(16)

    fun install(context: Context): File {
        val dir = installAssetZip(context, "engine", EnginePaths.engineRoot(context), "engine")
        linkTools(context)
        // 在手机上编安卓 App 的工具包（ECJ、d8、apksigner 的 jar 等），见 BuildToolsInstaller。
        BuildToolsInstaller.install(context)
        return dir
    }

    /**
     * 把 assets 里的一对文件（`[name].zip`、`[name].sha256`）解压到 [root]/<指纹的前 16 位>，每个版本只解一次；
     * 换了版本就把别的版本的目录删掉。解完留一个 `.installed` 标记。引擎包和「在手机上编安卓 App」的工具包都走这里。
     */
    internal fun installAssetZip(context: Context, name: String, root: File, label: String): File {
        val version = context.assets.open("$name.sha256").bufferedReader().readText().trim().take(16)
        val dir = File(root, version)
        val marker = File(dir, ".installed")
        if (!marker.exists()) {
            Log.i(TAG, "installing $label $version")
            root.mkdirs()
            root.listFiles()?.filter { it.name != version }?.forEach { it.deleteRecursively() }
            dir.deleteRecursively()
            dir.mkdirs()
            ZipInputStream(context.assets.open("$name.zip").buffered()).use { zip ->
                generateSequence { zip.nextEntry }.forEach { e ->
                    val out = File(dir, e.name).canonicalFile
                    require(out.path.startsWith(dir.canonicalPath)) { "bad entry ${e.name}" }
                    if (e.isDirectory) out.mkdirs() else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
            marker.writeText(version)
            Log.i(TAG, "$label $version installed")
        }
        return dir
    }

    /**
     * 在 files/bin 下给自带的三个可执行文件建链接（node、rg、bash），让它们能按普通名字被 PATH 找到；
     * 同时把之前版本留下的、已经不能用的链接清掉。
     *
     * 安卓每次覆盖安装都会换一个库目录（nativeLibraryDir），旧目录随即被系统删掉，上一次建的链接就全成了死链。
     * 这里凡是「指向已经不存在的文件」的链接一律删掉。
     *
     * **BusyBox 不再用了**（2026-12-05 在 P26 上查明）：Alpine 那个 busybox-static 是「静态 PIE」，在这台手机的
     * 系统调用过滤下，一执行具体的工具（`head`、`ls`、`busybox true`）就被 SIGSYS 杀掉，而且它一死会把整个命令会话
     * 一起带走（模型看到的就是「所有命令都没有输出」）。只有 `busybox --help` 这种还没进到工具里的调用能活。
     * 系统自带的 /system/bin 里的工具（toybox 的两百来个命令，加 awk、unzip 这些独立程序）在我们自己的进程里
     * 是能执行的（同一轮探测：cat、head、grep、sed、find、cp、mv、rm、tar、gzip、awk、unzip 全部正常），
     * 所以命令一律走 /system/bin。BusyBox 的链接要主动删掉——它们排在 PATH 前面，会把系统的好命令遮住。
     */
    private fun linkTools(context: Context) {
        val bin = EnginePaths.binDir(context).apply { mkdirs() }
        val nativeDir = context.applicationInfo.nativeLibraryDir
        // 先清死链和旧的 BusyBox 链接。
        var removed = 0
        runCatching {
            bin.listFiles()?.forEach { file ->
                val target = runCatching { Os.readlink(file.path) }.getOrNull() ?: return@forEach
                if (!File(target).exists() || File(target).name == "libbusybox.so") {
                    if (file.delete()) removed++
                }
            }
        }.onFailure { Log.w(TAG, "clean stale links failed", it) }
        mapOf("rg" to "librg.so", "node" to "libdshnode.so", "bash" to "libbash.so").forEach { (name, lib) ->
            val link = File(bin, name)
            val target = File(nativeDir, lib)
            if (!target.exists()) {
                Log.w(TAG, "$lib missing in nativeLibraryDir")
                return@forEach
            }
            runCatching { if (Os.readlink(link.path) == target.path) return@forEach }
            link.delete()
            Os.symlink(target.path, link.path)
        }
        // files/b：内置 sshd 的 shell fallback（2026-12-08 从手动补进代码）。
        // sshd-session 里 Termux bash 字符串（偏移 0x16911，40 字符槽位）被阶段 1 字符串替换成这个路径——
        // files/bin/bash 的绝对路径 /data/data/com.qcode.zcode/files/bin/bash 是 44 字符，超过 40 字符槽位，
        // 所以用短符号链接 files/b（→ bin/bash，解析到 libbash.so）。sshd 的 allowed_user 在公钥查询之前
        // stat 这个 shell，不存在就报「not allowed because shell … does not exist」直接拒（真机实测）。
        // 覆盖安装后 nativeLibraryDir 变、链接要重建——和 node/rg/bash 同一个道理，所以每次启动都建。
        val shellFallback = File(context.filesDir, "b")
        val bashLink = File(bin, "bash")
        if (bashLink.exists()) {
            runCatching {
                // readlink 对不存在的链接抛 ENOENT，所以先判存在（死链 exists() 也是 false，正好重建）。
                val current = if (shellFallback.exists()) Os.readlink(shellFallback.path) else null
                if (current != "bin/bash") {
                    shellFallback.delete()
                    Os.symlink("bin/bash", shellFallback.path)
                }
            }.onFailure { Log.w(TAG, "creating files/b (sshd shell fallback) failed", it) }
        }
        linkTermuxTools(context, bin, File(nativeDir))
        // su 遮罩（2026-12-08 W2，学 DSH Mobile）：files/bin 在 PATH 首位，root 权限关着的时候放一个
        // `su → libzcode-coreutils.so`（multi-call 的 false 语义，退出码 1）——设备一旦 root 了，任何 shell
        // 都能提权，遮罩让「默认根本走不到 su」。root 开关打开时删掉（file-guard 的 rootUnwrap 照常剥壳放行）。
        // 与 rootUnwrap 双保险：遮罩管「默认走不到」，护栏管「走得到时放行」。
        val suLink = File(bin, "su")
        val suTarget = File(nativeDir, "libzcode-coreutils.so")
        if (EnginePrefs.rootAccessEnabled(context)) {
            runCatching { if (suLink.exists()) suLink.delete() }
                .onFailure { Log.w(TAG, "removing the su mask failed", it) }
        } else if (suTarget.exists()) {
            runCatching {
                // readlink 对不存在的链接抛 ENOENT（files/b 同款坑，2026-12-08），先判存在。
                val current = if (suLink.exists()) Os.readlink(suLink.path) else null
                if (current != suTarget.path) {
                    suLink.delete()
                    Os.symlink(suTarget.path, suLink.path)
                }
            }.onFailure { Log.w(TAG, "creating the su mask failed", it) }
        }
        // 2026-12-08 清单校验（P0）：files/bin 里的链接，名字必须在白名单（三个手工链接 + termux-links.json 的命令），
        // 且 readlink 目标必须是 nativeLibraryDir 里白名单指定的那个 lib。防的是智能体往 files/bin 塞野链接
        // （`ln -sf /sdcard/Download/evil files/bin/ls` 遮住系统命令）——死链清理只清「指向不存在的文件」的，
        // 野链接指向存在的文件（/sdcard/Download/evil）清不掉；这里按清单逐个核对，不在清单或目标不对的一律删。
        // 每次启动都跑：清单很小（228 个命令），核对一遍不贵。
        val purged = purgeForeignLinks(context, bin, File(nativeDir))
        Log.i(TAG, "tools linked (removed $removed stale links, $purged foreign links)")
        cleanShellWorkarounds(context)
        // 注：file-guard（file-guard.cjs）的 downloads root 是公共 /storage/emulated/0/Download，
        // 不是这里的 filesDir/Download——后者无人引用，不要在这里预建（2026-12-08 审核勘误）。
    }

    /**
     * 清单校验：files/bin 里的每个链接，名字必须在白名单里，且 readlink 目标必须是 nativeLibraryDir 里
     * 白名单指定的那个 lib。不在白名单、或目标不对（被智能体改过/塞过野链接）的一律删。
     *
     * 白名单 = 三个手工链接（node/rg/bash）+ termux-links.json 的所有命令（命令名 → lib*.so）。
     * 返回删掉的链接数。
     */
    private fun purgeForeignLinks(context: Context, bin: File, nativeDir: File): Int {
        // 白名单：命令名 → 期望的 lib 文件名。
        val allowed = HashMap<String, String>()
        allowed["rg"] = "librg.so"
        allowed["node"] = "libdshnode.so"
        allowed["bash"] = "libbash.so"
        val text = runCatching { context.assets.open("termux-links.json").bufferedReader().readText() }.getOrNull()
        if (text != null) {
            val links = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            if (links != null) {
                for ((cmd, lib) in links) allowed[cmd] = lib.jsonPrimitive.content
            }
        }
        // su 遮罩（W2）：root 关着时 files/bin/su 是合法的遮罩链接（指向 coreutils 的 false），加进白名单，
        // 免得清单校验把它当野链接删掉。root 开着时遮罩已被 linkTools 删掉，不在白名单里也无所谓。
        if (!EnginePrefs.rootAccessEnabled(context)) allowed["su"] = "libzcode-coreutils.so"
        var purged = 0
        runCatching {
            bin.listFiles()?.forEach { file ->
                val target = runCatching { Os.readlink(file.path) }.getOrNull() ?: return@forEach
                val expectedLib = allowed[file.name]
                // 名字不在白名单，或目标不是 nativeLibraryDir 里白名单指定的 lib → 删。
                if (expectedLib == null || target != File(nativeDir, expectedLib).path) {
                    if (file.delete()) purged++
                }
            }
        }.onFailure { Log.w(TAG, "purge foreign links failed", it) }
        return purged
    }

    /**
     * Termux 命令行组件（tools/fetch-termux-tools.py 生成）：assets/termux-links.json 里是「命令名 → lib*.so」
     * 的映射，在 files/bin 里给每个命令建一个链接指向 nativeLibraryDir 里的 lib*.so。
     *
     * multi-call 的命令（ls、cat 等都是 coreutils 主程序的符号链接）在打包时已经解析到主程序，
     * 所以这里每个命令名都指向同一个 libzcode-coreutils.so，不重复占空间。
     *
     * 死链清理在 linkTools 开头已经做过（指向不存在的文件一律删），这里只建新的。
     */
    private fun linkTermuxTools(context: Context, bin: File, nativeDir: File) {
        val text = runCatching { context.assets.open("termux-links.json").bufferedReader().readText() }.getOrNull() ?: return
        val links = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: run {
            Log.w(TAG, "termux-links.json 解析失败")
            return
        }
        var linked = 0
        var missing = 0
        for ((cmd, lib) in links) {
            val libName = lib.jsonPrimitive.content
            val target = File(nativeDir, libName)
            if (!target.exists()) {
                missing++
                continue
            }
            val link = File(bin, cmd)
            runCatching { if (Os.readlink(link.path) == target.path) continue }
            link.delete()
            Os.symlink(target.path, link.path)
            linked++
        }
        Log.i(TAG, "termux tools linked ($linked, $missing missing)")
    }

    /**
     * 清掉 1.3–1.3.5 留下的「命令路径预先登记」：`BASH_ENV` 指的 `~/.zcode/shell-env.sh`、`~/.bash_profile` 里带标记的那一段、
     * 两个「已加载」标记文件，以及最早的 `files/bin/bash-env.sh`。
     *
     * 那一套是为了绕开「bash 按 PATH 找命令时整个进程被杀」加的。当时把原因记成了「系统的调用过滤拦掉了 PATH 查找」，
     * 其实是自带的 bash（musl 静态库）会调 439 号 `faccessat2`——1.3.6 起直接在 bash 里修掉了（见 `tools/patch-bash.py`），
     * 不需要任何登记。留着它们只会误导：尤其 `.bash_profile` 那一段——智能体的命令根本不在登录 shell 里跑
     * （上游先生成一份「快照」，每条命令是 `bash -c "source 快照; …"`，快照末尾的 `export PATH` 还会把登记冲掉）。
     *
     * 每次启动都跑一遍：只是读一个很小的文件，而且要照顾「从旧版本直接升上来」的用户。
     */
    private fun cleanShellWorkarounds(context: Context) {
        val home = EnginePaths.homeDir(context)
        runCatching {
            val profile = File(home, ".bash_profile")
            if (!profile.exists()) return@runCatching
            val lines = profile.readLines()
            val marker = "# zcode-android-shell-env"
            val start = lines.indexOfFirst { it.startsWith(marker) }
            if (start == -1) return@runCatching
            // 我们写进去的最多三行：标记、留下标记文件的那行、引用 shell-env.sh 的那行。只摘这几行，别的内容原样保留。
            var end = start
            for (prefix in listOf(": > \"\$HOME/.zcode/profile.loaded\"", "if [ -f \"")) {
                val next = end + 1
                if (next < lines.size && lines[next].startsWith(prefix)) end = next
            }
            val kept = (lines.take(start) + lines.drop(end + 1)).joinToString("\n").trimEnd()
            if (kept.isEmpty()) profile.delete() else profile.writeText(kept + "\n")
        }.onFailure { Log.w(TAG, "removing the old login shell block failed", it) }
        val zcodeDir = File(home, ".zcode")
        listOf(
            File(zcodeDir, "shell-env.sh"),
            File(zcodeDir, "shell-env.loaded"),
            File(zcodeDir, "profile.loaded"),
            File(EnginePaths.binDir(context), "bash-env.sh"),
        ).forEach { file ->
            runCatching { file.exists() && file.delete() }
                .onFailure { Log.w(TAG, "removing ${file.name} failed", it) }
                .onSuccess { if (it) Log.i(TAG, "removed ${file.name}") }
        }
    }
}
