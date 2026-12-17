package com.qcode.zcode.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.system.Os
import android.util.Base64
import android.util.Log
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate

/**
 * `node::Start` 之前，在这里组装 :engine 进程的环境变量和 argv。做法沿用 DSH-Android 的 EngineRuntimeEnv：
 *
 * 从 zygote 派生的 App 进程带 AT_SECURE=1，Node 会因此忽略 NODE_OPTIONS、TMPDIR、NODE_COMPILE_CACHE、
 * NODE_EXTRA_CA_CERTS（process.env 里仍然看得到）。所以：NODE_OPTIONS 里的开关同时放进 argv；
 * 其余几项由预载脚本 android-env.cjs 从 process.env 恢复。
 */
object EngineEnv {
    private const val TAG = "EngineEnv"

    /** V8 不做即时编译：绕开 Android 16 上 JIT 引起的 SIGSEGV。更慢，WebAssembly 不可用。 */
    const val JITLESS = "--jitless"

    /**
     * V8 堆上限按设备总内存动态定（竖屏线 heapMbFor）：总内存的 15%，最少 512MB（再低 Node 自己都跑不顺）。
     * 之前写死 1536——是按 12GB 的方屏机定的，换到内存小的手机上不合适。[EngineService] 传 MemoryInfo.totalMem 进来。
     * 子进程（智能体）不继承这个上限。
     */
    private const val HEAP_PERCENT = 15
    private const val HEAP_MIN_MB = 512
    private const val MB = 1024L * 1024L

    /** semi-space（young gen）上限 MB：钉死省 ~24MB RSS（V8 默认 auto 更大）；P26 长会话 A/B（GC 频率 vs RSS）。 */
    private const val SEMI_SPACE_MB = 8

    /** 设备总内存是多少字节，引擎的堆上限就是多少 MB：内存的 15%，最少 512MB。 */
    fun heapMbFor(totalRamBytes: Long): Int = (totalRamBytes / MB * HEAP_PERCENT / 100).toInt().coerceAtLeast(HEAP_MIN_MB)

    /**
     * Happy-eyeballs 每个地址的尝试超时。Node 默认 250ms，在到境外 CDN 的高延迟链路上会把前几个地址
     * 都判成失败，然后全部超时压在最后一个地址上；1.5 秒足够完成一次慢往返（来自 DSH-Android）。
     */
    private val RUNTIME_NODE_OPTIONS = listOf("--network-family-autoselection-attempt-timeout=1500")

    /** V8 堆 flags：old-space 上限（按设备内存动态，见 heapMbFor）+ semi-space 钉死（young gen 省 RSS）。 */
    private fun heapFlags(heapMb: Int): List<String> = listOf("--max-old-space-size=$heapMb", "--max-semi-space-size=$SEMI_SPACE_MB")

    /** 完整的 Node argv（不含 argv[0]，libdshengine 会补上 "node"）。 */
    fun nodeArgv(engineDir: File, heapMb: Int, jitless: Boolean, proxyApplied: Boolean): List<String> {
        val options = RUNTIME_NODE_OPTIONS + heapFlags(heapMb) + if (jitless) listOf(JITLESS) else emptyList()
        val proxyFlag = if (proxyApplied) listOf("--use-env-proxy") else emptyList()
        val preload = File(engineDir, "android-env.cjs").path
        return options + proxyFlag + listOf("--require", preload, File(engineDir, "main.mjs").path)
    }

    /** 设置环境变量；返回是否给引擎配置了系统代理（调用方据此决定 argv 里要不要加 `--use-env-proxy`）。 */
    fun apply(context: Context, engineDir: File, heapMb: Int, jitless: Boolean): Boolean {
        val vars = LinkedHashMap<String, String>()
        val home = EnginePaths.homeDir(context).apply { mkdirs() }
        val tmp = EnginePaths.tmpDir(context).apply { mkdirs() }
        EnginePaths.statusFile(context).parentFile?.mkdirs()

        vars["HOME"] = home.path
        vars["TMPDIR"] = tmp.path
        // files/bin 里有 node、rg、bash 的符号链接；/system/bin 里有 sh、toybox 的常用命令。
        // 先 App 自己带的（node、rg、bash），再用系统自带的工具（/system/bin 里的 toybox 两百来个命令、awk、unzip）。
        // 不要把 BusyBox 的链接放进这里：它在本机上一执行具体的工具就被杀，还会把后面同名的好命令遮住。
        vars["PATH"] = "${EnginePaths.binDir(context).path}:/system/bin:/system/xbin"
        // 自带的 bash 必须是打过补丁的（tools/patch-bash.py）：原版按 PATH 找命令时会调 faccessat2，被系统直接杀掉。
        // 找得到 bash 时 ZCode 走和桌面版一样的完整 bash 模式；找不到时会退回写死的 /bin/sh —— 安卓上不存在，智能体就无法执行命令。
        vars["SHELL"] = File(EnginePaths.binDir(context), "bash").path
        // 「在这台手机上编安卓 App」的工具。模型那边的 aapt2/javac/d8/apksigner/zc 函数最后都落到 cli.mjs：
        // jar 在 files/build-tools/<版本>（只读）；系统 Java 运行时的缓存要放在 App 自己可写的目录里；
        // 签名密钥由引擎启动时生成在 files/signing（护栏里的进程写不进去，见 engine/build-tools.mjs）。
        vars["ZCODE_BUILD_TOOLS_DIR"] = BuildToolsInstaller.dir(context).path
        vars["ZCODE_BUILD_TOOLS_CLI"] = File(engineDir, "build-tools/cli.mjs").path
        vars["ZCODE_ART_CACHE_DIR"] = File(context.cacheDir, "build-tools-art").apply { mkdirs() }.path
        vars["ZCODE_SIGNING_DIR"] = EnginePaths.signingDir(context).path
        vars["ZCODE_INSTALL_STATUS_FILE"] = EnginePaths.installStatusFile(context).path
        val nativeDir = context.applicationInfo.nativeLibraryDir
        // node 启动器：引擎的子进程（智能体、插件宿主、MCP）用它执行 Node。
        vars["ZCODE_NODE_BIN"] = File(nativeDir, "libdshnode.so").path
        vars["ZCODE_NATIVE_DIR"] = nativeDir
        // Termux 命令组件的依赖库搜索路径（用户 2026-12-07 装机时查明）：files/bin 里的命令是符号链接，
        // 指向 nativeLibraryDir 里的 libzcode-*.so；动态链接器找 NEEDED 库时按 RUNPATH → LD_LIBRARY_PATH →
        // 系统路径的顺序，而 Termux 的包 RUNPATH 写的是 /data/data/com.termux/files/usr/lib（不存在），
        // 所以必须设 LD_LIBRARY_PATH 指到 nativeLibraryDir，否则 ls/git/ssh 一跑就 CANNOT LINK EXECUTABLE。
        // aapt2 的先例就是这么跑的（build-tools.mjs：LD_LIBRARY_PATH="$ZCODE_NATIVE_DIR" libaapt2.so）。
        // nativeLibraryDir 里没有和系统同名的库（libc/libm/libdl/liblog/libz 都被 fetch-termux-tools.py
        // 的 SYSTEM_LIBS 排除了），不会顶替系统的。
        vars["LD_LIBRARY_PATH"] = nativeDir
        // esbuild：Vite、vitest 这些前端工具要用它。JS 层由模型用 pnpm 装（闸门把版本钉在 0.28.2，见 engine/npm/pnpmfile.cjs），
        // 程序由 App 自带（tools/fetch-esbuild.mjs 取的，以 libesbuild.so 打进原生库目录，和自带的 bash 同一个办法——
        // App 不能运行数据目录里的程序）。esbuild 的 JS 包启动时先看这个变量，有就直接用。放在环境变量里、不放进 pnpm 的封装里：
        // vite build、开发服务器是模型直接用 node 起的，不经过封装；放进环境变量，所有子进程都继承得到。
        vars["ESBUILD_BINARY_PATH"] = File(nativeDir, "libesbuild.so").path
        vars["ZCODE_ENGINE_DIR"] = engineDir.path
        vars["ZCODE_STATUS_FILE"] = EnginePaths.statusFile(context).path
        // git MCP（九个 git_* 工具，isomorphic-git 纯 JS 子集）的模块开关标记（modules/git 的 marker）
        // + bundle 路径。原来兼作 git 快照的 isogit 兜底（engine/patches/0002）——2026-12-10 退役
        // （真机实验：Termux git 2.56.1 在快照路径全跑通，撤销条件「设备上有 git 二进制」达成）。
        vars["ZCODE_GIT_BUNDLE"] = File(engineDir, "vendor/isomorphic-git/isomorphic-git.bundle.mjs").path
        // git 模板（init/clone 时复制 hooks 样板、info/exclude、description）：Termux git 编译死的默认模板
        // 路径指向 Termux 前缀（本机不存在），不给的话每次 git init/clone 都警告 "templates not found"
        // （2026-12-08 体检报告跟进项 ①）。模板由 fetch-termux-tools.py 从 Termux git 包抽出来放进
        // 引擎包的 git/templates/（数据文件，不需执行），引擎包里有才设。
        File(engineDir, "git/templates").takeIf { it.isDirectory }?.let { vars["GIT_TEMPLATE_DIR"] = it.path }
        // 缓存探针：files/home/.zcode/cache-debug.flag 存在时打开（排「为什么缓存命中率掉了」用，正式包也能开）。
        // 打开后智能体每轮把工具集指纹记进日志，变了才记一行；不开不产生任何日志。
        if (File(home, ".zcode/cache-debug.flag").exists()) vars["ZCODE_CACHE_DEBUG"] = "1"
        // 文件访问范围：预载脚本据此把护栏（engine/file-guard.cjs）装进每个智能体进程。范围在引擎启动时定下，
        // 所以换范围要重启引擎。
        vars["QCODE_FILE_SCOPE"] = EnginePrefs.fileAccessScope(context).key
        vars["QCODE_APP_DIR"] = context.applicationInfo.dataDir
        // 引擎模块开关（清单见 EngineModules，唯一事实源）：逐个设 "1"/"0"，引擎 main.mjs 装配前
        // 自检每个 switchable 模块的变量必须已定义。引擎启动时读值，所以换开关要重启引擎。
        EngineModules.switches.forEach { switch ->
            vars[switch.marker] = if (EnginePrefs.moduleEnabled(context, switch)) "1" else "0"
        }
        // Root 权限开关（用户 2026-12-07 要求）：开了之后智能体的命令可以经 su 提权，文件护栏对 su 包装的
        // 命令文本不再按范围拒绝（engine/file-guard.cjs）。引擎启动时定下，所以换开关要重启引擎。
        vars["QCODE_ROOT"] = if (EnginePrefs.rootAccessEnabled(context)) "1" else "0"
        // 引擎版本（engine-version.txt 由打包脚本生成），只用于日志和关于页。
        runCatching { context.assets.open("engine-version.txt").bufferedReader().readLine() }
            .getOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let {
                vars["QCODE_ENGINE_VERSION"] = it
                vars["QCODE_ZCODE_VERSION"] = it.removePrefix("qcode ").trim()
            }
        CaBundle.export(context)?.let { pem ->
            vars["NODE_EXTRA_CA_CERTS"] = pem.path
            // 2026-12-08 体检改进：curl/wget/openssl 不吃 NODE_EXTRA_CA_CERTS（那是 node 的 tls 专用）。
            // curl 编译时把 CA 路径写死成 Termux 的 /data/data/com.termux/.../cert.pem（本机不存在），
            // 所有 HTTPS 请求返回 000 + error 77。CURL_CA_BUNDLE 给 curl，SSL_CERT_FILE 给 wget/openssl/
            // 其他读环境变量的 TLS 工具，都指向同一份导出的 android-ca.pem。
            vars["CURL_CA_BUNDLE"] = pem.path
            vars["SSL_CERT_FILE"] = pem.path
        }
        vars["NODE_COMPILE_CACHE"] = File(context.cacheDir, "node-compile-cache").apply { mkdirs() }.path

        val proxy = systemProxy(context)
        Log.i(TAG, proxy?.let { "engine proxy ${it.first}:${it.second}" } ?: "no engine proxy")
        var proxyApplied = false
        if (proxy != null) {
            val (host, port) = proxy
            val address = "http://$host:$port"
            // 回环地址永远直连。
            val noProxy = "127.0.0.1,localhost"
            vars["HTTP_PROXY"] = address
            vars["HTTPS_PROXY"] = address
            vars["http_proxy"] = address
            vars["https_proxy"] = address
            vars["NO_PROXY"] = noProxy
            vars["no_proxy"] = noProxy
            vars["NODE_USE_ENV_PROXY"] = "1"
            proxyApplied = true
        } else {
            listOf("HTTP_PROXY", "HTTPS_PROXY", "http_proxy", "https_proxy", "NO_PROXY", "no_proxy", "NODE_USE_ENV_PROXY")
                .forEach { runCatching { Os.unsetenv(it) } }
        }

        val options = RUNTIME_NODE_OPTIONS + heapFlags(heapMb) + if (jitless) listOf(JITLESS) else emptyList()
        vars["NODE_OPTIONS"] = options.joinToString(" ")

        vars.forEach { (k, v) -> Os.setenv(k, v, true) }
        // x86_64 模拟器 + ARM translation 兜底（2026-12-17）：app 进程从 zygote 起就是翻译态，
        // Os.setenv 写的是宿主侧 environ，而进程内嵌的 node::Start（DSH nativeStart，不带 envp）
        // 读的是翻译层 guest environ 的进程启动快照（zygote 时代）→ process.env 全空、main.mjs
        // 报 missing environment exit(2)。同一套 vars 再写一份 engineDir/engine-env.json，
        // android-env.cjs 预载时合并回去。arm64 实机与子进程（execve 传 envp）文件与 environ
        // 一致，合并幂等无副作用。
        runCatching {
            val body = vars.entries.joinToString(",\n") { (k, v) -> "  ${jsonString(k)}: ${jsonString(v)}" }
            File(engineDir, "engine-env.json").writeText("{\n$body\n}\n")
        }.onFailure { Log.w(TAG, "cannot write engine-env.json", it) }
        return proxyApplied
    }

    /** 最小 JSON 字符串转义（vars 的值全是字符串）。 */
    private fun jsonString(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    /** Android 为当前网络设置的代理（Wi-Fi 代理、全局代理、VPN 的代理模式）；PAC 没法处理，当作没有。 */
    private fun systemProxy(context: Context): Pair<String, Int>? = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val info = cm?.defaultProxy
        if (info != null && info.pacFileUrl != null && info.pacFileUrl != Uri.EMPTY) return null
        if (info != null && !info.host.isNullOrBlank() && info.port > 0) return info.host to info.port
        val host = System.getProperty("https.proxyHost")?.takeIf { it.isNotBlank() }
            ?: System.getProperty("http.proxyHost")?.takeIf { it.isNotBlank() } ?: return null
        val port = (System.getProperty("https.proxyPort") ?: System.getProperty("http.proxyPort"))?.toIntOrNull() ?: 80
        host to port
    }.onFailure { Log.w(TAG, "reading the system proxy failed; the engine connects directly", it) }.getOrNull()

    /**
     * 把系统证书库 `AndroidCAStore`（系统 CA 减去用户停用的，加上用户自己装的）导出成 PEM，
     * 供 NODE_EXTRA_CA_CERTS 使用。证书摘要没变就不重写。做法与 DSH-Android 相同。
     */
    private object CaBundle {
        fun export(context: Context): File? = runCatching {
            val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
            val certs = ks.aliases().toList().sorted().mapNotNull { a -> (ks.getCertificate(a) as? X509Certificate)?.let { a to it } }
            if (certs.isEmpty()) return null
            val md = MessageDigest.getInstance("SHA-256")
            certs.forEach { (alias, c) -> md.update(alias.toByteArray()); md.update(c.encoded) }
            val digest = md.digest().joinToString("") { "%02x".format(it) }
            val dir = EnginePaths.certsDir(context).apply { mkdirs() }
            val pem = File(dir, "android-ca.pem")
            val stamp = File(dir, "android-ca.sha256")
            if (pem.exists() && stamp.takeIf { it.exists() }?.readText()?.trim() == digest) return pem
            val tmp = File(dir, "android-ca.pem.tmp")
            tmp.bufferedWriter().use { w ->
                certs.forEach { (alias, c) ->
                    w.write("# $alias\n-----BEGIN CERTIFICATE-----\n")
                    w.write(Base64.encodeToString(c.encoded, Base64.NO_WRAP).chunked(64).joinToString("\n"))
                    w.write("\n-----END CERTIFICATE-----\n")
                }
            }
            check(tmp.renameTo(pem)) { "rename failed" }
            stamp.writeText(digest)
            Log.i(TAG, "exported ${certs.size} CA certificates")
            pem
        }.onFailure { Log.w(TAG, "CA export failed; Node uses its bundled roots only", it) }.getOrNull()
    }
}
