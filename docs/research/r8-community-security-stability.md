# QCode 安全 + 稳定缺口 · 全社区调研报告

> 2026-12-11 调研。对象：QCode（安卓 ZCode 客户端，`$ROOT = /home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26`）的 16 项安全/稳定缺口（S1-S7 + T1-T7，总表见 `$ROOT/docs/06-工具链.md` 五/六/七节）。
> 方法：本地代码实证（QCode 引擎 + 壳层 + 前轮调研 t1-t5 + 内存/ADB/SSH 方案文档）+ 本轮社区源拉取（GitHub API/raw + googlesource + AOSP 文档，经本地 7890 代理）+ OpenSSH/Bionic/Linux 内核源码逐函数核对。
> 标注约定：**【实证】**= 本轮直接读到源（附仓库@ref + 路径，或本地文件 + 行号）；**【推断】**= 由实证推出；**【前轮】**= 来自 t1-t5/内存方案等已有文档。
> 只读调研，不改项目文件。

---

## 〇、来源地图

### 本地（QCode 项目内）

| 源 | 路径 | 本报告用到 |
|---|---|---|
| file-guard（785 行） | `$ROOT/engine/file-guard.cjs` | 缺口 1/2/3/14 |
| hardline（745 行） | `$ROOT/engine/hardline.cjs` | 缺口 2 |
| modules-boot（146 行） | `$ROOT/engine/modules-boot.mjs` | 缺口 9 |
| ssh-bridge（213 行） | `$ROOT/engine/ssh-bridge.mjs` | 缺口 4/5/6/11 |
| sshd_config 模板 | `$ROOT/engine/ssh/etc/ssh/sshd_config` | 缺口 6 |
| android-env（205 行） | `$ROOT/engine/android-env.cjs` | 缺口 1/5/13 |
| main.mjs（386 行） | `$ROOT/engine/main.mjs` | 缺口 3/14/16 |
| SHIMS.md + build-engine shim check | `$ROOT/engine/patches/SHIMS.md`、`$ROOT/engine/build-engine.mjs:320-334` | 缺口 13 |
| python-bridge（236 行） | `$ROOT/engine/python-bridge.mjs` | 缺口 12 |
| diag.mjs | `$ROOT/engine/diag.mjs` | 缺口 13 |
| 模块注册表（10 模块） | `$ROOT/engine/modules/`、`modules/index.mjs` | 缺口 14/15 |
| EngineController（412 行） | `$ROOT/android/app/src/main/java/com/tangzhuo/zcode/engine/EngineController.kt` | 缺口 10 |
| EngineService（259 行） | 同目录 `EngineService.kt` | 缺口 10/15 |
| EngineEnv（198 行） | 同目录 `EngineEnv.kt` | 缺口 5/14 |
| EngineInstaller（260 行） | 同目录 `EngineInstaller.kt` | 缺口 6/10 |
| EngineModules（40 行） | 同目录 `EngineModules.kt` | 缺口 14 |
| AdbController（595 行）+ AdbBootReceiver（73 行） | 同目录 | 缺口 7 |
| PythonHost（266 行） | 同目录 `PythonHost.kt` | 缺口 12 |
| fetch-termux-tools.py / fetch-build-tools.py | `$ROOT/tools/` | 缺口 5 |
| 缺口总表 + 内存方案 + 安全继承分析 | `$ROOT/docs/06-工具链.md`、`/home/zealotq/WorkBuddy/2026-12-08-20-13-00/outputs/q-zcode-内存电耗改善方案-20261208.md`、`/home/zealotq/WorkBuddy/2026-12-08-23-44-52/q-zcode-安全漏洞继承分析.md` | 全局 |
| 前轮调研 t1-t5 | `$ROOT/docs/research/t1…t5*.md` | 全局 |

### 本轮拉取的社区源（/tmp/community/）

| 仓库@ref | 文件 | 缺口 |
|---|---|---|
| **TANGZHUO12/zcode-android@932ce9d**（竖屏 1.6.2） | `tools/native/guard.c`（1255 行）、`tools/native/preload.c`（62）、`tools/native/run.c`（70）、`engine/guard-rules.cjs`（78）、`engine/allowlist.mjs`（39）、`engine/terminal-gateway.mjs`（426）、`engine/file-guard.cjs`（696，含 withNativeGuard）、`engine/main.mjs`（304）、`android/.../engine/NativeGuardPreload.kt`（36）、`engine/patches/0003-agent-and-session-idle-reclaim.patch`（51）、`engine/patches/README.md`、`tools/build-native.sh`、`tools/fetch-build-tools.py`（patch_runpath）、4 套护栏测试 | **1/2/3/5/11/14/15** |
| **jackwener/DSH-Android@main**（★1185，v0.3.11） | `js/packages/plugin-guard/hardline.js`（469，原版）、`js/packages/plugin-extensions/boot.js`（470，崩溃归因蓝本）、`js/patches/UPSTREAM.md`（263）、`docs/ENGINE-CONTRACT.md`（630，启动环境契约）、`docs/PLUGINS-CONTRACT.md`（273）、`docs/ARCHITECTURE.md`（203，引擎生命周期）、`core/engine/RestartPolicy.kt`（38）、`core/engine/EngineKeepAlive.kt`（41）、`core/diagnostics/Diagnostics.kt`（206，Redactor）、`feature/settings/RomKeepAlive.kt`（231）、`KeepAliveLauncher.kt`（66）、`js/packages/bundle-android/android-env.cjs`（73） | **1/2/9/10/11/13/15** |
| **fellow99/dsh-desktop-android@main** | `payload/bootstrap.js`（259，shims[] 登记表）、`payload/shims/fs-link.js`（64，MARKER 模式）、`payload/shims/node-addon-system-flock.js`（26）、`packages/facts-android/README.md`（/_android/facts） | **13** |
| **termux/termux-packages@master**（openssh 包） | `auth.c.patch`（getpwuid）、`pathnames.h.patch`、`sshd.c.patch`、`sshd-session.c.patch`、`sshd-auth.c.patch`（privsep + bionic atrace fd 修复）、`servconf.c.patch`（默认端口 8022）、`auth-passwd.c.patch`、`build.sh` | **5/6** |
| **openssh/openssh-portable@V_10_6_P1** | `servconf.c`（SshdSessionPath/SshdAuthPath 关键字）、`session.c`（do_setup_env 白名单 + SetEnv 顺序）、`misc.c`（safe_path/safe_path_fd）、`platform-misc.c`（platform_sys_dir_uid）、`auth2-pubkeyfile.c`（auth_openfile strict_modes）、`sshd-auth.c`（privsep_child_demote → ssh_sandbox_init）、`sandbox-seccomp-filter.c`（570 行） | **1/4/5/6/11** |
| **aosp-mirror/platform_bionic@master** | `libc/bionic/grp_pwd.cpp`（app_id_to_passwd：合成 pw_dir="/data"） | **6** |
| **torvalds/linux@master** | `Documentation/userspace-api/landlock.rst`（1161 行：ABI v1-v12、继承、no_new_privs、CONFIG_LSM） | **1/3** |
| **android.googlesource.com kernel/common** | `arch/arm64/configs/gki_defconfig` @ android14-5.15 / android14-6.1 / android15-6.6 / android16-6.12 + `kernel/configs/android-base.config` | **1** |
| **source.android.com** | Cached apps freezer 文档 | **4** |
| **MaliNamNam/pi-phone@HEAD**（★61） | 仓库树（loop-watch 出处核对） | **16** |
| **registry.npmjs.org** | unbash 6.0.6 | **2** |

### 构建机条件（本轮核实）

- **NDK 27.2.12479018 已在位**：`/home/zealotq/android-sdk/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang`【实证】——与 TANGZHUO build-native.sh 的默认 NDK 同版本，编 guard.c 零额外 setup（只改 prebuilt 目录名 darwin→linux）。
- QCode 的 `tools/fetch-build-tools.py` 已有**原地 ELF 手术**能力（NEEDED 库改名 libc++_shared.so→libzcxx.so，\0 补齐、文件大小不变）【实证：fetch-build-tools.py 头注释】——TANGZHUO 的 patch_runpath 是同一手法。

---

## 安全性缺口

---

### 缺口 1 · file-guard Node-only（无内核层硬墙）

**缺口**：file-guard.cjs 的 fs 包装（TABLE 30+ 函数）只约束「经过 Node 文件接口的访问」；Bash 子进程只在启动前查命令文本（offendingPath），刻意绕过可破（路径拆开拼、写进脚本）；非 Node 的 MCP 服务器/钩子命令/技能脚本不受约束；不 root 就没有 Landlock/用户命名空间——**无内核层硬墙**【实证：file-guard.cjs 文件头 1-33 行自述】。

**社区解法**：

**① TANGZHUO 竖屏线 1.5.8 原生护栏（最完整的答案，现成可 port）**【实证：TANGZHUO12/zcode-android@932ce9d】

- `tools/native/guard.c`（1255 行，编成 libzcguard.so）——**LD_PRELOAD 装进整棵进程树，在 libc 的门口按真实路径判**：
  - 包装的 libc 入口：open/openat/open64/openat64/creat/fopen/freopen/opendir/scandir/scandirat/fstatat/access/faccessat/readlink/readlinkat/realpath/unlink/unlinkat/rmdir/mkdir/mkdirat/rename/renameat/renameat2/link/linkat/symlink/symlinkat/chmod/fchmodat/lchmod/chown/lchown/fchownat/utimensat/utimes/lutimes/truncate/mkostemp/mkstemps/mkdtemp（文件类）+ **execve/execv/execvp/execvpe/fexecve/posix_spawn/posix_spawnp**（启动类）+ **setenv/unsetenv/putenv**（环境类）。
  - **规则不在代码里**：`engine/guard-rules.cjs` 的 `writeGuardRules()` 在引擎启动时（服务端起来之前）**借 file-guard.cjs 同一个 `createGuard` 判定函数**算出 rw/ro/protected 三组目录，写 `files/run/guard-rules.json`（0600，在受保护位置）——**两层永远一致，规则只在 file-guard.cjs 改一处**【实证：guard-rules.cjs 头注释 + borrowRuleFunction】。
  - **注入点**：竖屏线 file-guard.cjs 的 spawn 钩子 `withNativeGuard(options)`——每个子进程的环境补 `LD_PRELOAD=libzcguard.so + ZCODE_GUARD_RULES=…`（`ZCODE_NATIVE_GUARD=1` 开关，「整个存储」档不装；库不在记一行）【实证：tuya engine/file-guard.cjs:658-680】。
  - **execve 三件事**（guard.c:960-1006）：(a) `exec_refusal` 命令底线按**动作**判（见缺口 2）；(b) `is_so_program` 检测「编成共享库的程序」（ELF ET_DYN 无解释器且导出 main）→ 转交 libzcrun.so 加载器；(c) **LD_PRELOAD 自愈**——`environment_has_guard` 查子进程环境，env -i / exec -c 清掉的就 `environment_with_guard` 补回去（连同规则路径和模式），**unset LD_PRELOAD 无效**（真机探针抓到过）【实证：guard.c:843-891 + 文件头第 3 条】。
  - **seccomp 系统调用底线**（guard.c:1102-1128 `install_seccomp`）：`prctl(PR_SET_NO_NEW_PRIVS)` + `PR_SET_SECCOMP`，deny（EPERM）：reboot/swapon/swapoff/mount/umount2/init_module/finit_module/delete_module/kexec_load/kexec_file_load/**ptrace/process_vm_readv/process_vm_writev/unshare/setns/chroot/bpf/perf_event_open/userfaultfd/open_by_handle_at**；非 aarch64 → KILL_PROCESS。**所有后代继承、去不掉、静态链接的程序也逃不开**【实证：guard.c 文件头第 4 条】。
  - **observe 模式**：`ZCODE_GUARD_MODE=observe` 只记录不拦（刚上线先跑一遍看误伤）；`ZCODE_GUARD_VERBOSE=1` 每进程记一行【实证：guard.c:1226-1255 constructor】。
  - **源码指纹**：`-DZC_SOURCE_FP` 编进二进制，`tools/build-native.sh --check` 核对 .so 和源码对得上【实证：build-native.sh】。
- **配套**：`NativeGuardPreload.kt` + `tools/native/preload.c`——`:python` 进程不在模型命令的进程树里，在 `Python.start()` 之前（libpython3.12.so 还没加载）把同一个 libzcguard.so 以 RTLD_GLOBAL dlopen 进来，之后加载的原生扩展都过 libc 包装（防「模型把原生扩展写进可写目录、Python 加载它绕开审计钩子」的 lxml 先例）【实证：preload.c 头注释】。
- **终端**：`engine/terminal-gateway.mjs`（426 行）两层——每行输入在送回车前先过 hardline.checkCommand + offendingPath（拒了不送回车、印原因 + Ctrl-U 清行）；pty 里的 bash **整棵进程树** LD_PRELOAD。**护栏没做通就不开终端**（probe 回「护栏没装上」，用户定的红线）【实证：terminal-gateway.mjs:26-34】。
- **测试**：`tools/test-native-guard.cjs`（149）+ `test-terminal-guard.cjs`（143）+ `test-python-guard.py`（591）+ `test-allowlist.mjs`（107）。
- **强度自白**（guard.c 文件头，对用户只能照这里说）：「挡得住误操作和一般的绕法，挡不住存心钻研的人——静态链接、直接发系统调用的程序（rg、esbuild）不经过 libc 的门口；把递归删光工作区刻意用变量藏起来，只能保住根目录本身和受保护目录里的内容」【实证】。

**② ZCode 上游：filesystem permission adapter（seam 在长出来，未实现）**【实证：upstream/ZCode】

- `apps/zcode-cli/packages/core/src/tool/path-policy.ts`：`resolveWorkspacePath` 只把相对路径按 cwd 解析规范化，注释明写「**Current release intentionally does not hard-block paths outside workspaceRoot**. Cause: subagents may need to inspect user-requested sibling repos … before the **filesystem permission adapter** grows explicit ask/deny rules for them.」
- `docs/design/v2/tool/00-tool-change-chain.md:1709`：「路径边界策略：当前版本只负责…不在 core path-policy 层硬拒绝 workspace 外路径；读写审批、deny/ask 规则和 adapter 能力边界后续**统一收敛到 filesystem permission adapter**。」
- 判断：**QCode 的 file-guard 就是站在这个 seam 位置上的 preload 垫片**——上游哪天长出 adapter，file-guard 的撤销条件就达成（照 SHIMS.md 纪律登记）。

**③ Android 社区内核层（不 root 的可用性实测）**【实证：本轮 googlesource + landlock.rst】

- **Landlock**：Linux 5.13+，需 `CONFIG_SECURITY_LANDLOCK=y` 且 `CONFIG_LSM` 含 landlock（6.12 内核默认 LSM 列表以 landlock 开头）。**GKI 各分支 gki_defconfig 实测**：android14-5.15 / android14-6.1 / android15-6.6 **都没有**；**android16-6.12 有 `CONFIG_SECURITY_LANDLOCK=y`**。即 **Android 16（GKI 6.12）设备起，Landlock 是无 root 可用的内核硬墙**。访问权：ABI v1 文件类（EXECUTE/WRITE_FILE/**READ_FILE/READ_DIR**/REMOVE_*/MAKE_*）、v3 TRUNCATE、v4 **TCP bind/connect 端口**、v12 capability/namespace。**继承**：「Every new thread resulting from clone(2) inherits Landlock domain restrictions… the related security policy will stay enforced on all this thread's descendants」（landlock.rst Inheritance 节）——**agent 进程启动时自我施加，bash 脚本/非 Node MCP/静态链接程序全部逃不出**（内核路径解析层，不经 libc 门口）。需要 no_new_privs。
- **用户命名空间**：GKI 三分支 defconfig 均无 `CONFIG_USER_NS` → **安卓上 unprivileged userns 基本不可用**（proot 派存在的原因）。QCode「不 root 就没用户命名空间」的判断成立。
- **seccomp**：`CONFIG_SECCOMP=y`（android-base.config 5.15/6.1）+ unprivileged seccomp（no_new_privs）可用——**TANGZHUO 真机出货证明**。
- **LD_PRELOAD**：Termux 生态惯例，TANGZHUO 真机证明。

**④ OpenSSH 社区先例（seccomp 沙箱）**【实证：openssh-portable@V_10_6_P1】

- `sandbox-seccomp-filter.c`（570 行，deny-by-default 白名单）；`sshd-auth.c:184` 的 `privsep_child_demote()` 调 `ssh_sandbox_init()`——**OpenSSH 自己就用 seccomp 沙箱化认证子进程**。TANGZHUO 的 exec 层 seccomp 不是孤例，是「守护进程自我沙箱化」的社区常规。

**⑤ DSH-Android 对照**：jackwener 的 plugin-guard/hardline.js 挂在插件 tools/pre-execute 上——**同样只有文本层，没有原生层**【实证：hardline.js 头注释】。DSH 生态里唯一比 QCode 多一层的是 TANGZHUO 竖屏线（同一个 DSH 谱系的后代）。

**QCode adopt 落点**：

1. **port TANGZHUO 原生护栏**（首选，2-3 天）：
   - `tools/native/{guard.c, preload.c, run.c}` + `tools/build-native.sh`（NDK 已在位，改 prebuilt 路径 darwin→linux）→ 编出 libzcguard/libzcpreload/libzcrun 三个 .so 进 `android/prebuilts/jniLibs/arm64-v8a/`；
   - `engine/guard-rules.cjs`（env 名迁移：ZCODE_P26_APP_DIR/FILE_SCOPE/FILE_GUARD_DRY → QCODE_*；QCode 的 file-guard.cjs 已是竖屏版超集——rootUnwrap/protectedFiles/P19/P20 都在，`createGuard` 导出也已有）；
   - `engine/file-guard.cjs` spawn 钩子加 `withNativeGuard`（照竖屏版 658-680，加 QCODE_NATIVE_GUARD 开关 + EngineModules 第三个 switchable）；
   - `engine/main.mjs` 服务端启动前调 `writeGuardRules()`（照竖屏版 main.mjs:171-178）；
   - `NativeGuardPreload.kt` + PythonHost 调用点（缺口 12 的 Python 原生扩展绕面一起补）；
   - 终端将来做时直接用 terminal-gateway 模式（QCode 现在无终端面板，可缓）。
   - **QCode 特有加分**：sshd 登录 shell 树——竖屏线没有 sshd，QCode 可以在生成的 sshd_config 追加 `SetEnv LD_PRELOAD=<nativeDir>/libzcguard.so` + `SetEnv ZCODE_GUARD_RULES=<filesDir>/run/guard-rules.json`（do_setup_env 最后应用 SetEnv，实证见缺口 5）→ **ssh 进手机跑的整棵 shell 树也套上原生护栏**。这是 QCode 比竖屏线条件更好的地方。
   - **root 开关交互**：guard.c 的 exec_refusal 拦 `su`——QCode 要加一条「QCODE_ROOT=1 时 su 规则跳过」（照 file-guard rootUnwrap 同一开关）。
2. **Landlock 内核硬墙**（中期，设备到 GKI 6.12 即 Android 16 后生效）：小 .so constructor（或 node addon）在 agent 进程启动时按 guard-rules.json 施加 Landlock 域（rw/ro/protected + **READ_FILE 把凭据文件也锁上**，见缺口 3）→ 后代继承。设备探测：`landlock_create_ruleset` 返回 ENOSYS/EPERM 就降级（照 observe 纪律：先只记日志）。落点可以和原生护栏同一个 .so（guard.c 加一段）。
3. **上游 seam 追踪**：SHIMS.md 给 file-guard 加撤销条件「上游 filesystem permission adapter 长出 ask/deny 规则」（照 t2 §5.4 的 upstreaming 纪律）。

**代价**：原生护栏 port 2-3 天（源码现成，NDK 现成，规则函数现成，测试现成）；Landlock 1-2 天（等设备的多）；upstreaming 登记 0.5 天。

**优雅度**：原生护栏 ★★★★★（同一规则源两层一致 + 真机出货 + exec 层动作判定 + seccomp 继承 + QCode 还能加 sshd SetEnv 这一竖屏线没有的落点）；Landlock ★★★★★（内核层、继承、免 libc、连静态链接都管——但 GKI 6.12 以下没有，只能做「有就硬墙、没有就降级」）；上游 seam ★★★（最优雅但还没长出来，只能追踪）。

---

### 缺口 2 · hardline 启发式（命令文本解析）

**缺口**：hardline.cjs 是手写 shell 启发式分词器（splitCommands + 15 条规则）：运行时拼命令看不到（`x=$(echo rm); $x -rf ~`）、>10 层嵌套不查（MAX_DEPTH=10）、只管 shell 命令不管文件/网络工具、不保护凭据内容【实证：hardline.cjs 文件头 27-28 行自述「已知局限（和原版一样）」】。

**社区解法**：

**① TANGZHUO guard.c `exec_refusal`（按动作判，不查文本）**【实证：guard.c:790-841 + 960-1006】

- 在 **execve 门口**按「要执行的程序 + argv」判：reboot/shutdown/poweroff/halt、blkdiscard/wipefs/sgdisk/sfdisk/fdisk/gdisk/parted/flash_image/erase_image/flash_eraseall/mtd、mkfs*、**su**、wipe、recovery …wipe、`svc power reboot|shutdown`、`setprop sys.powerctl`、`cmd power|settings delete`、`content delete …content://settings`、`am …MASTER_CLEAR|FACTORY_RESET|action.REBOOT`、`pm uninstall（系统包）|uninstall-system-updates`、`dd of=/dev/*`。
- **为什么变量拼不出来就逃不掉**：`r=reboot; $r` 在文本层看不到 rm/reboot，但**最后那一下 execve("reboot") 是 libc 门口的真实调用**——guard.c 文件头第 2 条：「这一层不看命令文本，所以变量拼出来的（r=reboot; $r）、套了几层 shell 的，**到最后那一下都跑不掉**」【实证】。嵌套深度也无关（每层 exec 都过）。
- **挡不住什么**（诚实声明）：「递归删光工作区」刻意用变量藏——rm 在 rw 范围内，exec 层只能保住**根目录本身和受保护目录**里的内容（libc 门口的 unlink/rmdir/renameat2 按真实路径判，范围外的删得住，范围内的删不住——范围内删除是「允许的范围」，本来就该删）。

**② ZCode 上游 unbash AST（真 bash 解析器，服务审批层）**【实证：upstream/ZCode docs/bash-tool-ast-permission-semantics.md 143 行 + npm unbash 6.0.6】

- 选型过程（文档原文）：bash-parser 0.5.0 维护不足；tree-sitter-bash 是 native package（构建风险）；web-tree-sitter 要异步 WASM 初始化；**unbash = 维护中的纯 TypeScript bash AST parser，0 依赖、同步 API** → 当选。
- 语义边界：权限判断**先解析 AST 再提取 top-level simple command argv**；遇到**命令替换/进程替换/子 shell/函数/循环/条件/case/here-doc/解析错误/未知动态结构 → fallback open**（read-only/concurrent-safe 返回 false，回审批路径）；只读自动放行按 data-driven safeFlags policy table（命令级声明允许哪些 flag）；`sed` 改完整脚本白名单；`find -delete/-exec` 拒绝表；**`printenv` 不放行**——「它会把全部环境变量（含 API key、token）带进模型上下文，与需要审批的 `echo $TOKEN`、`env` 保持同一边界」（缺口 3 的呼应）。
- 2026-10-28 回归证据：旧策略放行 sed `e`/`w` 标志创建文件；封堵后 Plan 下零执行零文件改动、cat/grep 继续放行（文档原文）。
- **定位**：上游这套服务的是「**只读命令免审批**」的判定（PermissionService 的 allow/ask/deny），不是「永远不跑」的底线——但它是**社区对「启发式文本解析」的正面回答**：真 AST + 动态结构保守化。

**③ DSH-Android hardline 原版对照**【实证：jackwener/DSH-Android js/packages/plugin-guard/hardline.js 469 行】

- MAX_DEPTH=**6**（QCode 放到 10）、SHELL_SINK 是正则全文匹配（QCode 改成命令位置识别 + fetch 头白名单，避免「这台手机没有 curl/wget」误拦）、无 noTouch 凭据文件（QCode 加）、无别家 App 数据目录规则（QCode 加）、无 node fetch 规则（QCode 加）、读脚本不挑 shell（QCode 加 .sh/解释器行过滤）。**QCode 的 6 处改动全部是改进**——原版没有更好的答案，只有 TANGZHUO 的原生层和上游的 AST 层。

**④ seccomp（系统调用底线）**：guard.c 的 DENY_SYSCALL 列表（缺口 1 ①）——reboot/mount/ptrace/unshare/setns/chroot/bpf 等直接 EPERM，**所有后代继承**。这是「灾难动作」的最深层底线：连 exec_refusal 都漏的（直接发 syscall 的程序），seccomp 还管着。

**QCode adopt 落点**：

1. **exec_refusal 随缺口 1 的原生护栏 port 进来**（0 额外代价）——「运行时拼命令看不到」和「>10 层嵌套」两个子缺口由 exec 层动作判定消掉。QCode 要做的适配：su 规则认 QCODE_ROOT；dd 规则认 QCODE 的 /dev 白名单（guard.c 已有 is_plain_device）。
2. **unbash AST 升级 file-guard 的 offendingPath**（1-2 天）：落点 `engine/file-guard.cjs` 的 offendingPath（现在用手写 ABSOLUTE 正则 + 逐词扫描）——换成 unbash 解析 AST 后遍历所有字符串节点/重定向目标/变量赋值提取路径；**动态结构（命令替换/子 shell/循环）→ 保守化**：含危险关键词（rm -rf/mkfs/dd…）就拦、干净的放行。hardline 的 splitCommands 也可以换 unbash（但 hardline 是同步纯函数、unbash 也是同步 0 依赖——兼容）。unbash 进 engine vendor/（照 isomorphic-git bundle 的打包法）。
3. **凭据内容**（缺口 2 第四子项）→ 见缺口 3。
4. **网络工具**：Landlock ABI v4 的 TCP bind/connect 端口限制（中期）或 hardline 加 curl/wget 目标域名白名单（现阶段「下载喂 shell」规则已覆盖最危险的形态）。

**代价**：exec_refusal 随 port（0）；unbash AST 1-2 天（含 test-hardline/test-file-guard 回归）。

**优雅度**：exec_refusal ★★★★★（动作层判定，真机出货，变量/嵌套/脚本全免——「到最后那一下都跑不掉」）；unbash AST ★★★★（上游真解析器 + 保守 fallback 纪律 + 回归证据，但服务审批层不服务底线，QCode 要自己定义 fallback 语义）；seccomp ★★★★★（最深底线，继承去不掉）。

---

### 缺口 3 · 凭据文件 cat 泄露面

**缺口**：protectedFiles（file-guard.cjs:138-142：openviking.json / git-credentials.json / gitconfig.json）管 Node fs 读 + 命令文本绝对路径（offendingPath 的 firstBad 查 protected），但**脚本里读**（`bash script.sh` 内 cat ~/.zcode/openviking.json）拦不住；0600 同 uid——**任何同 uid 进程都能 cat**（已知泄露面，文档注明）【实证：file-guard.cjs:132-142 + hardline.cjs:117-122 + docs/06 S3】。

**社区解法**：

**① DSH-Android：凭据走 env 注入，不落盘明文**【实证：jackwener/DSH-Android docs/ENGINE-CONTRACT.md §1 环境表】

- `DEEPSEEK_API_KEY`：「decrypted key (**never logged**); absent when the user has no API key」；
- `DSH_ANDROID_KEY_<ID>`：每个启用的第三方 provider 一把 key——「decrypted from **Keystore-encrypted storage, never logged, never written to disk in plaintext**」；`DSH_ANDROID_HDR_<ID>_<HEADER>` 同理（secret 请求头）。
- 即 DSH 谱系的答案：**凭据的「家」是 Keystore 加密存储 + 引擎启动时解密注入 env**，模型脚本面对的不是「一个可枚举路径的 0600 文件」而是「进程环境里的一个值」。强度上限：/proc/self/environ 同 uid 可读（推断——但模型要先知道读哪个进程的 environ，比 cat 一个固定路径难一步）。

**② ZCode 上游 credential-security CONTRACT（headless 分支）**【实证：upstream/ZCode packages/shared/src/credential-security/CONTRACT.md】

- 「无桌面可显式挂载 `ZCODE_CREDENTIAL_SECRET_FILE`（32–4096 字节、原字节、不与直接环境密钥并用），**只传文件位置，不把文件内容写入环境或日志**。缺失/不可读的后端阻止 Server 就绪。」
- QCode 的 main.mjs `ensureCredentialSecret()`（files/home/.zcode/v2/credential-secret，0600 32 字节）就是这个 headless 分支——**管的是 ZCode 自己的 API key/登录令牌加密**（credentials.json enc:v2），不是 OV 的 openviking.json。上游还给了一个纪律：**凭据密钥文件不进日志、不被环境携带**。

**③ Landlock READ_FILE/READ_DIR（唯一能拦「cat 读」的方案）**【实证：landlock.rst 访问权表】

- Landlock ABI v1 有 `LANDLOCK_ACCESS_FS_READ_FILE` / `READ_DIR`——**按路径拦读**，内核层。agent 进程启动时施加：rw 范围可读写、**凭据文件所在路径不给 READ_FILE** → 后代（bash 脚本、非 Node MCP、静态链接程序）的 open/read 全部 EACCES。**这是社区里唯一把「同 uid cat」也拦住的方案**（LD_PRELOAD 护栏拦不住：guard.c 的 judge 里 READ 只判 `grade == GRADE_NONE`，protected 是**写保护**不是读保护【实证：guard.c:282-307】——凭据在 files/home/.zcode 属 rw 范围，原生护栏照放）。
- 设备条件：GKI 6.12+（Android 16）。P26/N5/AINOTE 现状没有 → **降级纪律**：探测不到 Landlock 就只记日志（照 guard.c observe 模式 + fellow99 facts 的诚实标志）。
- 强度上限（诚实声明）：拦得住「按路径读」，拦不住「读引擎进程的内存/smaps」（P0-1 基线实证：同 uid 进程 /proc/<pid>/smaps_rollup 可读，无需 root【前轮：内存基线文档】；ptrace/process_vm_readv 被 guard.c seccomp 拦，但 Landlock 单独不管这个——两层叠加才完整）。

**④ 把凭据挪进受保护根（写保护 + 模型进程只读）**【实证：file-guard.cjs:127-130 protectedRoots 含 files/run】

- protectedRoots 的语义是「**只许读、写拒**」（check()：`needed === 'rw' && isProtected(real)` → denied）——openviking.json 挪到 files/run/ 下，模型进程写不了（防篡改/防替换成自己的 key），但 **cat 还是读得到**。单用不够，配合 ③ 才有读保护。DSHBox 的写者锁（wx 锁先写 PID 再 renameat2 RENAME_NOREPLACE + F_SETLEASE 回收）是「防别人替换」的另一派答案【前轮：t2 §2.3】。

**⑤ 上游 bash 权限语义的呼应**：unbash 文档「printenv 不放行——会把全部环境变量（含 API key、token）带进模型上下文，与需要审批的 echo $TOKEN、env 保持同一边界」【实证：bash-tool-ast-permission-semantics.md】——上游把「env 携带凭据」也当泄露面管。QCode 若做 ①（env 注入），hardline 也该把 `printenv`/`env`/`cat /proc/*/environ` 纳入 noTouch 级规则（现状不管）。

**QCode adopt 落点**：

1. **短期（无新依赖）**：hardline 加规则——命令文本里的 `printenv`/`env`（光秃秃）/`/proc/*/environ`/`/proc/*/smaps_rollup`/`/proc/*/mem` 进 noTouch 名单（读凭据的三条路：文件路径、env、/proc）。落点 `engine/hardline.cjs` dirsFor/noTouch + 规则表。代价半天。
2. **中期（随缺口 1 的 Landlock .so）**：guard-rules.json 加一组 `noRead`（凭据文件路径），Landlock 施加时这些路径不给 READ_FILE；LD_PRELOAD 层（没 Landlock 的设备）照旧只写保护。落点：guard.c（port 时加）+ guard-rules.cjs（QCODE 版加 noRead 字段）。
3. **结构性（OV 侧）**：openviking.json 的 api_key 改 Keystore 加密 + env 注入（照 DSH 的 DSH_ANDROID_KEY_<ID> 模式）——OV 模块本来就在引擎/服务端进程里读它，MCP 工具走 ov_* 不需要模型进程读文件。代价 1-2 天（Keystore 封装 + 模块读取改造）。**这是唯一把「泄露面」从「文件」变成「进程内存」的社区先例**。
4. **登记**：docs/06 S3 的「已知泄露面」注明三层强度（文本层已拦 / 原生层写保护 / Landlock 读保护待设备）。

**代价**：hardline 规则半天；Landlock noRead 随 port（+0.5 天）；Keystore env 注入 1-2 天。

**优雅度**：Landlock READ_FILE ★★★★★（内核层拦读、后代继承、静态链接也逃——但等 GKI 6.12 设备）；DSH env 注入 ★★★★（社区先例最老，把泄露面从文件挪进内存，但 /proc/environ 同 uid 还是能读——强度上限诚实）；hardline /proc 规则 ★★★（文本层，脚本里 cat 还是拦不住——只堵「直接敲命令」的形态）。

---

### 缺口 4 · sshd cgroup freezer 口径不一

**缺口**：ssh-bridge.mjs 注释说「detached 只改进程组，不改 cgroup——但 Android 的 cgroup freezer 对 setsid 的进程**可能不冻（待真机验证）**」；内存方案 §1.3 说「sshd：detached 独立进程，在 /foreground cgroup，**不被冻（M4 已验证）**」。App 进后台第二次连接 banner 超时的根因候选【实证：ssh-bridge.mjs:178-185 + 内存方案:22】。

**社区解法**：

**① AOSP Cached apps freezer 文档（机制定论）**【实证：source.android.com/docs/core/perf/cached-apps-freezer，本轮代理拉取】

- 「Android freezes cached apps by **migrating their processes into a frozen cgroup**」——冻结是**按 cgroup**（整组冻），不是按进程。
- 冻的是 **cached 状态**的 app：「If Android determines that an app shouldn't be doing work but might be needed in the future」——**有前台服务（FGS）的 app 不进 cached**【前轮：内存方案 §1.2「引擎 = …SPECIAL_USE 前台服务，进程有 FGS 不会被 cached-freezer 冻」同源】。
- **Android 14+ 的关键行为**：「If **all processes for a particular app** are frozen, the system **terminates any active TCP sockets** maintained by the app.」——**这正是 banner 超时的机制**：cgroup 冻住 → 内核照常收 TCP（listen backlog 是内核行为，SYN-ACK 照发）→ sshd 的 task 不被调度 → 永远不读 banner → 客户端 banner 超时。而且 A14+ 会把 active TCP socket 直接 terminate（连 backlog 里的连接都不留）。
- 豁免（Freezer exemptions）：file locks（持有阻塞别人的文件锁不冻）、BIND_WAIVE_PRIORITY bindings（多进程 app，如浏览器 Custom Tabs）——**sshd 桥都不沾**。
- 解冻：lifecycle event（intent/job service/activity resume）即时解冻；context-registered broadcast 排队到解冻才投；manifest-declared broadcast 立即解冻投。

**② 两条口径为什么兼容（推断 + 实证交叉）**

- 桥注释（12-07 写的）：「detached 不改 cgroup，setsid 的进程**可能**不冻，待真机验证」——**注释本身是对的**（setsid 确实不改 cgroup），「待验证」是写注释时的状态。
- 内存方案（12-08/09，M4）：「sshd 在 /foreground cgroup，不被冻（M4 已验证）」——**M4 验证的结论与 AOSP 机制自洽**：sshd 是 :engine 的子进程，继承 :engine 的 cgroup；:engine 有 FGS → app importance 不是 cached → app 的 cgroup 不进 frozen 组 → sshd 跟着不冻。**detached 在这里的作用不是「逃出一个 cgroup」（逃不出），而是「不被引擎的 pipe/进程组连带」**（stdio ignore 防 pipe 满阻塞、unref 防引擎退出等它）——桥注释把「防冻结」也归功 detached，是**归因偏了**，真正防冻结的是 FGS。
- 所以口径统一的写法：**「sshd 不冻的前提是 :engine 的 FGS 在（AOSP freezer 只冻 cached app）；detached/unref 管的是 pipe 阻塞和退出连带，不管冻结。厂商 greeze（按 UID 冻）和 phantom process killer（子进程 >32 杀）是 FGS 也管不了的两个例外」**【推断：基于 AOSP 文档 + 桥注释 + 内存方案三方交叉】。

**③ 真正的风险面（厂商层）**【前轮：内存方案 §1.2 社区调研表】

- **Phantom Process Killer**（Android 12+）：每 app 子进程上限 32，超限杀——QCode 家族 22 进程 + adb server 1 = 23，**余量 9**；sshd 会话期间每个登录 shell 再 +1-2。社区配方：`settings put global settings_enable_monitor_phantom_procs false`（有耗电代价）。
- **厂商 greeze**：OPPO/HyperOS 的冻结**按 UID**，FGS 也冻——「电池白名单是 sshd 稳定性前提（**OPPO 抖动根因已证**）」【前轮：内存方案 §1.2 + docs/04:1609「OPPO Find N5 sshd 复测恢复（省电设置是关键变量）」】。
- 内存方案 P2-7 已立项：**电池白名单引导**（PowerManager.isIgnoringBatteryOptimizations，未白名单设置页给引导跳转）——「保功能价值大于省电价值」。

**QCode adopt 落点**：

1. **口径统一（半天，纯文档 + 注释）**：ssh-bridge.mjs:178-185 注释改成「detached/unref/stdio 管 pipe 阻塞与退出连带；防冻结靠 :engine 的 FGS（AOSP freezer 只冻 cached app，M4 真机已验证）；厂商 greeze 按 UID 冻是例外 → 电池白名单引导（P2-7）兜底」。docs/06 S4/T3 同步。
2. **真机验证协议（半天）**：三台（P26 stock/类 stock、N5 ColorOS、AINOTE）各跑——连上 → App 进后台 5 分钟 → 第二次连接 → banner 应在 2s 内；N5 再跑「电池白名单关/开」对照。写进 docs/UPGRADE-RUNBOOK 或 test-ssh-bridge。
3. **sshd 运行期看门狗（随缺口 11）**：isPortAlive 周期探针 + 死了重拉（greeze/phantom 杀了 sshd 时 App 侧能救回——sshd 不是 FGS 进程本身，被杀了没人知道）。
4. **可选（有 root 的 P26）**：cgroup 迁移把 sshd 挪进自己的 cgroup（root 写 /sys/fs/cgroup）——**不建议**（fgs 前提已覆盖 stock 场景，root 场景 greeze 照冻 UID）。

**代价**：口径统一 + 验证协议 1 天；看门狗随缺口 11（+0.5 天）。

**优雅度**：★★★★★（**这是 16 个缺口里「社区答案最便宜」的一个**——AOSP 文档把机制讲死，两条口径其实兼容，缺的只是一次真机验证 + 注释归因修正。detached 的「防冻结」归因是桥注释自己的过度声明，M4 验证的是 FGS 前提）。

---

### 缺口 5 · 登录 shell LD_LIBRARY_PATH 偶尔丢

**缺口**：sshd_config 的 SetEnv 补的是 sshd 会话环境，**子进程偶尔丢** → id/uname 等 Termux 命令 CANNOT LINK EXECUTABLE（libandroid-support.so 找不到）【实证：ssh-bridge.mjs:132-138 注释「do_setup_env 重建子进程环境时只保留白名单变量…LD_LIBRARY_PATH 不在白名单里」+ docs/06 S5】。

**社区解法**：

**① OpenSSH do_setup_env 机制定论（为什么 SetEnv 有效、为什么「偶尔丢」）**【实证：openssh-portable@V_10_6_P1 session.c:939-1130】

- `do_setup_env` **从零建环境**（`env = xcalloc(...); env[0] = NULL`），不是继承 sshd 主进程环境。顺序：(1) `s->num_env`（会话携带的 env，来自认证阶段的 AcceptEnv/SendEnv）→ (2) USER/LOGNAME/HOME/PATH（编译死路径或 /etc/default/login）→ (3) PAM 环境（use_pam 时；QCode UsePAM=no 跳过）→ (4) **SetEnv（admin 指定，最后应用，覆盖前面的同名）** → (5) SSH_CLIENT/SSH_TTY/SSH_CONNECTION。
- 所以 **SetEnv LD_LIBRARY_PATH + SetEnv PATH 在机制上是全覆盖的**（每个会话连接都过 do_setup_env）。「偶尔丢」的候选根因（推断）：
  - (a) **生成的 sshd_config 没带上 SetEnv**——ssh-bridge.mjs:141-154 只在 `existsSync(sshdConfigSrc)` 时才生成 files/run/sshd_config（template + Subsystem sftp 改写 + SetEnv 两行）；**模板缺失/读取失败就回退 engine/ssh/etc/ssh/sshd_config 原模板（无 SetEnv）**——此时 LD_LIBRARY_PATH 全丢（不是偶尔，是必然，但只发生在模板缺失的装机）。s3-checkup 实证过这个坑的亲戚：「重跑 fetch-termux-tools.py 会把 sshd_config 的手工定制（AuthorizedKeysFile/StrictModes）冲掉」——**生成/模板两条路径的内容不一致**是真实发生过的。
  - (b) **登录 shell 自己的 profile 重置**——ssh 登录是 login shell（`bash -l`），读 .profile/.bash_profile/.bashrc；QCode 的 cleanShellWorkarounds（EngineInstaller.kt:230-259）清过 1.3 时代的 BASH_ENV 登记，但**用户/模型后来往 .bashrc 写 export PATH=… 不带 LD_LIBRARY_PATH** 的话，PATH 丢（LD_LIBRARY_PATH 一般没人动）。
  - (c) **su 包装**（root 开时）——Magisk su 的环境白名单剥掉 LD_LIBRARY_PATH（file-guard rootUnwrap 管文本不管环境）。
- **Termux 社区对照**：Termux 正常安装时这些命令本来就能跑——因为 Termux 的 .so 在 $TERMUX_PREFIX/lib，而 **Termux 的 bash/login 环境里 LD_LIBRARY_PATH 由 profile.d 或 RUNPATH 覆盖**。QCode 的坑是**重打包**（Termux ELF 的 RUNPATH 写死 /data/data/com.termux/files/usr/lib，本机不存在）——EngineEnv.kt:72-79 注释自己说破了：「Termux 的包 RUNPATH 写的是 /data/data/com.termux/files/usr/lib（不存在），所以**必须设 LD_LIBRARY_PATH** 指到 nativeLibraryDir」。**根因是 RUNPATH 坏了，SetEnv 是补丁**。

**② TANGZHUO patch_runpath：RUNPATH 原地改 `$ORIGIN`（根因修复）**【实证：TANGZHUO12/zcode-android@932ce9d tools/fetch-build-tools.py:229-264 + 63-64 注释】

- 方屏 1.5.7 回灌带来的「六个命令行工具（patch/make/tree/zip/xz/jq，Termux ELF，**RUNPATH 原地改 $ORIGIN**）」【前轮：t5 §2.3】。竖屏线把它做成了通用函数 `patch_runpath(data)`：
  - 纯 Python ELF 手术：找 .dynamic 段 → DT_RPATH(15)/DT_RUNPATH(29) → 把字符串原地替换成 `$ORIGIN`（7 字节 < 35 字节，**补 \0，文件大小和布局都不变**，不需要 patchelf）；
  - 注释原文：「Termux 的程序写的是 RUNPATH = /data/data/com.termux/files/usr/lib（35 字节），我们这儿没有这个路径，依赖库就找不到。改成 $ORIGIN 之后，它和 node 一样**在自己那个目录里找库**——于是可以做裸符号链接，脚本里也能直接用（不用 shell 函数）」。
  - `$ORIGIN` 由动态链接器展开成**加载对象的 realpath 所在目录**——files/bin/id 是符号链接 → nativeLibraryDir/libzcode-coreutils.so，realpath 解析后 $ORIGIN = nativeLibraryDir，**所有 libzcode-*.so 依赖就地解决，零环境变量**。
- 竖屏线在 fetch-build-tools.py:375 把它应用到「C 工具链和终端能力表要的包」；方屏线只做了六个工具。**QCode 的 fetch-termux-tools.py（228 个链接）一个都没改 RUNPATH**——这就是「偶尔丢」的土壤：只要 SetEnv 哪条路径漏了（装机模板缺失/su 剥环境/profile 重置），命令就 CANNOT LINK。

**③ QCode 自己的同类手术先例**【实证：fetch-build-tools.py 头注释】

- aapt2 打包时已经做过「**依赖它的文件里的依赖名原地改掉**（新名字不长于旧名字，补 \0，文件大小不变）」（libc++_shared.so→libzcxx.so）——**同一手法、同一代码风格**，patch_runpath 搬进 fetch-termux-tools.py 是 35 行的事。

**QCode adopt 落点**：

1. **fetch-termux-tools.py 加 patch_runpath**（首选，半天）：对所有抽出来的 Termux ELF（jniLibs 的 libzcode-*.so + engine/ssh/libexec/*）原地改 RUNPATH/RPATH → `$ORIGIN`。改完 **sshd_config 的 SetEnv LD_LIBRARY_PATH 从「必须」降级为「保险」**——id/uname/ls/git/ssh 在裸链接下就能跑，SetEnv 丢不丢不再致命。落点：`tools/fetch-termux-tools.py`（照竖屏线 fetch-build-tools.py:229-264 抄函数）+ 重跑生成 jniLibs。
2. **sshd_config 生成路径收口**（防 ①a）：ssh-bridge.mjs 的生成逻辑加自检——`existsSync(sshdConfigSrc)` 为假时**报错进日志**（现在静默回退无 SetEnv 模板）；生成的 files/run/sshd_config 记进 ssh-status.json 或 engine.log 一行（「sshd_config generated: sftp=… setenv=…」）。半天。
3. **su 环境补回**（防 ①c）：root 开时 file-guard 的 rootUnwrap 已经剥文本查内层；环境层——guard.c 的 `environment_with_guard` 模式（exec 时补回 LD_LIBRARY_PATH/ZCODE_GUARD_RULES）照搬给 su 场景，或 sshd_config SetEnv 本身在 su 后仍在（su -c 继承会话环境，Magisk su 默认保留——只有 `su -m`/`--preserve-environment` 反向语义才丢，风险低，登记即可）。
4. **验证**：test-ssh-bridge 加用例——`ssh -p 8022 u0_aNNN@phone 'id && uname -a && echo $LD_LIBRARY_PATH'`，再跑一遍 `env -i HOME=$HOME PATH=… /system/bin/sh -lc 'id'`（模拟 SetEnv 丢失）确认 $ORIGIN 兜住。

**代价**：patch_runpath 半天 + sshd_config 自检半天 + 测试用例半天 ≈ 1-1.5 天。

**优雅度**：patch_runpath ★★★★★（**根因修复**——RUNPATH $ORIGIN 是动态链接器原生机制，零环境变量依赖，竖屏线真机出货，QCode 工具链已有同类手术先例；SetEnv 从「承重墙」变「保险丝」）。sshd_config 收口 ★★★（工程卫生）。

---

### 缺口 6 · sshd StrictModes no + authorized_keys 在 App 目录

**缺口**：sshd_config 写死 `StrictModes no` + `AuthorizedKeysFile /data/data/com.tangzhuo.zcode/files/home/.ssh/authorized_keys`——「App 目录权限挑不出 700/600，StrictModes 只能关——同 uid 的进程能读 authorized_keys」【实证：engine/ssh/etc/ssh/sshd_config:44-45 + docs/06 S6 + s3-checkup「手工定制 AuthorizedKeysFile/StrictModes 被冲」记忆】。

**社区解法（本轮逐函数核开的完整链条）**：

**① OpenSSH 10.6 的 StrictModes 到底查什么**【实证：openssh-portable@V_10_6_P1】

- `auth2-pubkeyfile.c:455-499 auth_openfile()`：打开 authorized_keys → fstat → 非 regular file 拒 → **strict_modes 时调 `safe_path_fd(fileno(f), file, pw, …)`**（用已打开的 fd 防 TOCTOU）。
- `misc.c:2332-2393 safe_path()`：(a) `realpath(name)` 解析；(b) **文件本身**：`(!platform_sys_dir_uid(st_uid) && st_uid != uid) || (st_mode & 022)` → 拒（owner 必须是 root 或登录用户，且无 group/other 写位）；(c) **逐级往上走目录**（dirname 循环），每级同样查 owner + 022 位；(d) **走到 `realpath(pw->pw_dir)`（homedir）就停**，或走到 `/` 停。
- `platform-misc.c:26-34 platform_sys_dir_uid()`：**只有 uid==0（root）算「系统目录 uid」**（或编译期 PLATFORM_SYS_DIR_UID）。
- 即 StrictModes 的语义：**防「另一个本地用户/进程在 authorized_keys 路径链上放了自己 owner 的文件或可写目录」**（经典攻击：world-writable 的 ~/.ssh 里别人塞一个 authorized_keys）。

**② Bionic 合成 passwd 条目把 walk 缩到最短**【实证：aosp-mirror/platform_bionic libc/bionic/grp_pwd.cpp:495-523 app_id_to_passwd】

- app uid 范围（AID_APP_START..AID_ISOLATED_START）的 getpwuid：`print_app_name_from_uid` → **pw_name = "u0_aNNN"**；**pw_dir = "/data"**（appid < AID_APP_START 的才是 "/"）；**pw_shell = "/bin/sh"**。
- 所以 QCode 场景：homedir = realpath("/data") = "/data"。safe_path 从 authorized_keys 往上走：文件 → .ssh → files/home → files → com.tangzhuo.zcode → /data/data → **/data（== homedir，查完即停）**。**只查 7 个组件**，/data 以下全在 App 目录体系内。
- Termux 对照【实证：termux/termux-packages packages/openssh/auth.c.patch】：`#ifdef __ANDROID__ pw = getpwuid(getuid()); #else pw = getpwnam(user)`——「Effectively a single-user system, use current user no matter supplied user」。sshd-session.c.patch/sshd-auth.c.patch 的 privsep user 同样用 `getpwuid(st.st_uid)`（stat @TERMUX_PREFIX@ 的 uid）。**QCode 的 sshd 10.6 打包继承这些补丁**（fetch-termux-tools.py 从 Termux 包抽的）。

**③ 逐组件判定（推断，基于 ①②）**

| 组件 | owner | mode（典型） | 022 位 | 结果 |
|---|---|---|---|---|
| authorized_keys | u0_aNNN | 0600/0644 | 无 | 过 |
| files/home/.ssh | u0_aNNN | 0700/0755 | 无 | 过 |
| files/home、files | u0_aNNN | 0700/0755 | 无 | 过 |
| /data/data/com.tangzhuo.zcode | u0_aNNN（app 数据目录归 app uid） | 0700/0711 | 无 | 过 |
| /data/data | root | 0711（部分 ROM 0771？） | **待真机核** | 过/疑 |
| /data（== homedir，查完停） | root | 0755 | 无 | 过 |

- **结论 1**：标准 Android 上 StrictModes yes **理论上能过**——walk 被 Bionic 的 pw_dir="/data" 截短，查的全是 app 自己的目录 + root 的 /data/data、/data。Termux 用户默认 StrictModes yes 跑得通就是活证。
- **结论 2**：QCode 关 StrictModes 的真实动因（推断 + 文档交叉）：(a) **挑不出保证**——.ssh/authorized_keys 是用户/模型后来放的（handoff 文档：「免密登录要手动放公钥（或模型用 bash 工具放）」），放的时候 mode 取决于 umask 和放置工具，**App 侧没有启动期 chmod 收口**；(b) **单 uid 语义弱**——/data/data 下全是一个 uid 的进程，StrictModes 防的「别的本地用户塞文件」在安卓上**不存在**（gap 表自己说「同 uid 的进程能读 authorized_keys」——StrictModes yes 也拦不住同 uid 读，它只拦「owner 不对/可写」）；(c) 手工定制被 fetch 脚本冲掉的记忆 → 「no」是**定下来的定制**，不是权宜。
- **结论 3**：StrictModes no 的**实际代价**很小：authorized_keys 被同 uid 进程**读**本来就拦不住（0600 同 uid）；被同 uid 进程**写/替换**——files/home 在 rw 范围内（工作区=home），模型确实能写——**但模型能写 authorized_keys 时它已经能写整个 home，SSH 提权通道本身就在它的权限面里**（ssh 开关注释：「提权通道默认不开」）。真正的防线是 **modules/ssh 开关默认关 + 公钥认证无密码 + host key 在 ~/.ssh**。

**④ 社区把 authorized_keys 放稳的三个先例**

- **Termux 本体**：$HOME=/data/data/com.termux/files/home，StrictModes yes 默认——walk 截短到 /data，app 目录全过（活证结论 1）。
- **OpenSSH AuthorizedKeysFile 通配/多文件**：sshd_config 可以 `AuthorizedKeysFile %h/.ssh/authorized_keys <额外路径>`——**把第二个可信位置指到受保护根**（files/run/ 在 protectedRoots，模型进程只读不能写）。
- **DSH 谱系的「随包保护」哲学**：DSHBox 随包插件写 profile dependencies 防 pnpm 重算顶出【前轮：t2 §2.3】——同一思路：**可信文件放模型写不了的地方**。

**QCode adopt 落点**：

1. **启动期 chmod 收口（首选，1 小时）**：ssh-bridge.mjs 生成 host key 的同一处（mkdirSync sshDirHome 之后）加：`chmod ~/.ssh 0700` + 若 authorized_keys 存在 `chmod 0600`（app own 这两个路径，chmod 一定成功）。**这样 StrictModes yes 的「挑不出保证」就消掉了**——放公钥的入口只有两个：用户经 ssh/sftp（登录 shell 里放，umask 由 shell 定）或 App UI/引擎（收口过）。
2. **真机翻回 yes 验证（半天，随缺口 4 的验证协议）**：三台各跑 `ssh -v` 看 sshd 日志的 safe_path 拒绝行（`logit("Authentication refused: %s")` + debug 的「Ignored authorized keys: …」）——**特别核 /data/data 的 mode 在 ColorOS/HyperOS 上是不是 0771**（结论 2 表里唯一「待真机核」的格子）。过了就把 sshd_config 模板的 StrictModes 翻回 yes，模板/生成两条路径一起改（s3-checkup 的冲掉坑教训：fetch 脚本重跑后核对）。
3. **登记设计取舍（0.5 小时）**：docs/06 S6 补一段——「单 uid Android 上 StrictModes 的语义：walk 被 Bionic pw_dir=/data 截短（grp_pwd.cpp 实证），只查 app 目录 + /data/data + /data；防的是『别的本地用户塞文件』，安卓上不存在；同 uid 读拦不住是已知面（防线在 ssh 开关默认关 + 公钥认证）。**no 是设计取舍不是权宜**；要 yes 就配启动期 chmod 收口」。
4. **可选（中期）**：AuthorizedKeysFile 加第二位置 files/run/ssh/authorized_keys（受保护根，模型写不了）——App UI 放公钥时写这里。

**代价**：chmod 收口 1 小时；真机翻 yes 半天（随缺口 4 验证）；登记半小时。

**优雅度**：★★★★☆（**这缺口的优雅解是「把问题拆开」**：Bionic pw_dir="/data" 的 walk 截短是社区送的隐藏礼物（grp_pwd.cpp 实证），StrictModes no 在单 uid 安卓上语义本来就弱——**真正要做的不是「找回 700/600」而是「启动期 chmod 收口 + 真机翻 yes 验证 + 把取舍写进文档」**。差一星因为翻 yes 还差一次真机验证（/data/data 的 mode 格子没核）。）

---

### 缺口 7 · ADB grantSelf WRITE_SECURE_SETTINGS + adb_allowed_connection_time=0 + 开机重开

**缺口**：AdbController 连上自己的 adb server（shell uid 2000）后立刻 `pm grant` 自己 WRITE_SECURE_SETTINGS（自提权写全局设置）+ `adb_allowed_connection_time=0`（防授权闲置过期）+ AdbBootReceiver 开机重开无线调试——自调试的权限面【实证：AdbController.kt:265-273 grantSelf + AdbBootReceiver.kt:32-39 + docs/06 S7「设计如此，0d 三块」】。

**社区解法**：

**① LADB（tytydraco/LADB，★2502，2020 至今）——QCode 复刻的对象**【前轮：t4 §2.1 + AdbController.kt 头注释「机制照 LADB v2.6 源码复刻」】

- 同机 adb 的生产级先例：pair+connect 全走 localhost、shell 自提权闭环（连上拿到 uid 2000 后 `pm grant` 自己 WRITE_SECURE_SETTINGS）、mDNS DnsDiscover 竞选最新端口、waitForDeathAndReset 自愈。
- QCode 已复刻全部四块（mDNS 发现/pair/connectAny/grantSelf/isPortAlive 活性探针 + server 常驻 + 开关关闭时 kill-server 清理出内存）。

**② Shizuku（RikkaApps，★35965）——WRITE_SECURE_SETTINGS 的两处写 0 + boot receiver**【前轮：t4 §2.2/§3.5】

- Shizuku 的 AdbDialogFragment + BootCompleteReceiver **两处都写 `adb_allowed_connection_time=0`**（防 7 天闲置过期窗口）；BootCompleteReceiver 开机重开无线调试（A13+ 要 WRITE_SECURE_SETTINGS；要求「上次是 ADB 启动」才自启）。
- AOSP 起源：platform_frameworks_base commit 209bb313（2019-04-25）「Remove keys from adb_keys after period of inactivity」——**授权 key 按闲置时长被清**，窗口由这个 Settings.Global 控制【前轮：t4 §3.5】。

**③ adb-auto-enable（mouldybread）——no-root 配方收敛**【前轮：t4 §3.3/§6.2】

- README 标题就是 "no root required"：App 用 localhost 跟自己配对、存认证 key、开机自配对+自提权+切 5555（`tcpip:5555` 服务命令走 openStream，**连固化都不需要 root**）；专门修过 "disable automatic ADB authorization revocation"。
- **社区生态波**（t4 §3.7）：GitHub commit search `adb_wifi_enabled` **61089 命中**，2026 下半年形成一波独立开发（shamash/kirizuku/daily-pilot/KeepADB/kodyfin/Shizuku-Next/gaokun-coloros…）——「开机自动重开无线调试」是普遍痛点，配方收敛在「写 adb_wifi_enabled + mDNS + loopback 自连」。

**④ QCode 现状对照（t4 §6.1 的「缺三块」已全部落地）**【实证：AdbController.kt + AdbBootReceiver.kt】

- t4 建议 1「grantSelf 后补 adb_allowed_connection_time=0」→ **已落地**（AdbController.kt:271 grantSelf 里写 + AdbBootReceiver.kt:37 boot 里也写——两处，Shizuku 模式）。
- t4 建议 3「BOOT_COMPLETED 覆盖」→ **已落地**（AdbBootReceiver，且按 t4 的建议「只做重开无线调试 + 通知，不起 server」——QCode 产品形态优先）。
- t4 建议 2「mDNS 不过滤本机 IP」+ 建议 3「端口活性探针」→ 已落地（isPortAlive，R4-R6 ②「活的优先于死的」）。
- 剩余的是 **t4 §6.2 的「要不要 root」结论：不要**（三家先例全 no-root）+ **phantom process 限制**（22+1=23 进程，余量 9；排障顺序「adb 起不来先查 phantom」）。

**判断**：缺口 7 在 t4 调研时是「最高性价比的单点改动」，**现在已经是「社区配方全采纳 + 三台真机验证过」的状态**。剩下的不是工程缺口，是**权限面声明缺口**：WRITE_SECURE_SETTINGS 是自调试里最大的一个权限（能写任意 Settings.Global），它的「优雅」解法是**把权限面写明白 + 给撤销路径**，不是去掉它（去掉就回到人工配对抄端口，LADB/Shizuku/adb-auto-enable 三家都证明自提权闭环是 no-root 同机 adb 的唯一形态）。

**QCode adopt 落点**：

1. **权限面文档化（1 小时）**：docs/06 S7 补一段——「grantSelf 的三个先例（LADB pm grant 自己 / Shizuku AdbDialogFragment / adb-auto-enable no-root 配方）；WRITE_SECURE_SETTINGS 能写什么（adb_wifi_enabled/adb_allowed_connection_time/settings_enable_monitor_phantom_procs 等）；撤销路径 = `pm revoke`（App 开关关掉时 grantSelf 已清 server+内存，**可选：开关关闭时连带 pm revoke WRITE_SECURE_SETTINGS**——下次打开重新 grant，多一次配对内 shell 调用）」。
2. **可选加固（半天）**：开关 stop 时 `pm revoke android.permission.WRITE_SECURE_SETTINGS`（自调试关闭 → 权限也关，最小化原则——fellow99 C11「权限最小化按需触发」的同一纪律【前轮：t2 §3.2】）。代价：重新打开要重走 grantSelf（shell 还在，零用户操作）。
3. **Xiaomi/ColorOS 写保护矩阵**（t4 §3.6 已有表，落进 SKILL 排障节）：MIUI 要「USB debugging (Security settings)」、ColorOS adb_wifi_enabled 写 0 读回仍 0 的 ROM 级回滚——**向导文案提示用户手动开 + "Always allow on this network"**。

**代价**：文档 1 小时；pm revoke 加固半天。

**优雅度**：★★★★☆（**社区现成答案最全的一个缺口**——LADB/Shizuku/adb-auto-enable 三家先例 + t4 调研已把配方收敛 + QCode 已全采纳。剩下的优雅度在「权限面声明 + 开关关闭连带 revoke」的纪律化，fellow99 C11 给了现成语汇。差半星因为 revoke 加固还没做、ColorOS 矩阵还没进 SKILL）。

---
## 稳定性缺口

---

### 缺口 8 · RPC 水位版（断档恢复/收帧不丢/卡顿修复）

**缺口**：刚 cherry-pick 方屏 v1.5.7 水位版（1B-B）——TopicFeed 398 行 + RpcClient 不限长度队 + ConversationSession publishing/republish 闸门，TopicFeedTest 8 + RpcClientTest 3 覆盖。缺口是**对照上游确认水位版的完整性**（cherry-pick 有没有漏边）【实证：docs/06 六节现状表 + git log 1f1dfbc/7bd58f1/00e9dd4】。

**社区解法（上游源头 = 桌面 conversationProjectionStore）**：

**① ZCode 上游 packages/ui/src/v4/conversationProjectionStore.ts（1789 行）**【实证：本轮本地读 + 文件头三规则】

- 文件头三条规则（TopicFeed 的蓝本）：
  1. 「snapshot → **整体替换，绝不 merge**」；
  2. 「delta 帧仅在**区间衔接**（frame.fromSeq === snapshot.seq）时 apply，**断档不猜、不缓存补偿**」；
  3. 「base 与状态同生共死——断档时状态未被污染，**携当前水位重订阅，由服务端裁决 resume/snapshot**」。
- 还有 revision 机制（snapshot 整体替换时递增 revision 使终态缓存失效）、delivery: "snapshot" | "deltas" 双通道、hasOlderRows 分页。
- 方屏 773937a 回灌 commit 原话：「照桌面端 conversationProjectionStore 重写：不限长度队列、后台解码、带水位续传、同一时刻只跑一个恢复、迟到/重复帧丢弃」【前轮：t5 §2.3】。

**② 方屏 v1.5.7 的 Keva 血统**【前轮：t5 §2.3 + EngineController W10a 注释】

- RpcClient 注释一锤定音（docs/04:1828）：「2026-12-07 之前这里是缓冲 256 条满了就悄悄丢的通道，处理还在界面线程上：**锁屏期间界面进程被系统冻住，解锁后几千条一齐涌进来**，界面线程处理不过来，多出来的就被丢了，对话停在半截」——**缺口 8 和缺口 4 是同一个系统现象的两面**（freezer 冻界面进程 → 解锁帧涌进 → 旧版丢帧）。
- Keva 的 EngineOrphanGuard（W10a 学来的）和 pi-phone 的 ExitReasons（W10d 学来的）是同一批安卓壳社区沉淀【前轮：docs/04:1828 对照表】。

**③ QCode 现状核对**【实证：docs/04:1828 P0 四文件 diff 表】

- RpcTransport 120→124 / RpcClient 160→206 / TopicFeed 169→398 / ConversationSession 374→427 / SessionsIndex 93→102 / ZCodeConnection 117→117（**2**）/ RpcCodec·WireAssembler 字节一致——**1B-B 已把四件套 + 两小件全部对齐**。

**判断**：缺口 8 **已经关闭**（cherry-pick 完成 + 11 个测试用例 + 三台冒烟）。剩下的社区对照动作只有一个：**上游 conversationProjectionStore 后续演进 watch**（t1 §6.3 的升级检查点已列「ZCodeServices 拆分层频道签名变了吗」）——1B-B 之后上游若再改投影协议（v4.2.0 已加 discontinuous?/latestFileChanges 等 optional 字段），QCode 跟引擎重建时顺带核对。

**QCode adopt 落点**：无新落点（已落地）。**watch 项**：`upstream/ZCode packages/ui/src/v4/conversationProjectionStore.ts` + `packages/shared/src/zcode-protocol-v4/` 的 diff（引擎重建时对照）。

**代价**：0（watch 随引擎重建）。

**优雅度**：★★★★★（**上游 1789 行桌面 store 的 Kotlin 398 行水位移植 + 不限长度队 + 闸门布尔标记——社区三个先例（桌面 store/Keva/pi-phone）各取所长，且RpcClient 注释把「锁屏冻住→解锁丢帧」的根因写死在代码里**。这个缺口是 16 个里「社区答案→落地」完成度最高的）。

---

### 缺口 9 · 崩溃归因 / 安全模式

**缺口**：modules-boot.mjs（B 档照 DSH boot.js）——三文件（boot-journal 留 10 条带 engineVersion / last-crash / safe-mode）、SAFE_MODE_AFTER=2、CORE_MODULES={documents, git}、QCODE_SAFE_MODE=1 强制、新构建清旧 safe-mode（G3）、运行阶段崩靠栈归因（modules/<id>/ 路径）【实证：modules-boot.mjs 全文 146 行 + main.mjs:235-268 装配循环】。

**社区解法（蓝本逐条对照）**：

**① DSH-Android boot.js（470 行）——QCode 没抄到的四个细节**【实证：jackwener/DSH-Android js/packages/plugin-extensions/boot.js + PLUGINS-CONTRACT §1.3 + docs/ARCHITECTURE.md:57】

- **(a) 归因到「恰好一个」才挂起**：`attributeCrash` 走 `packagesOnStack`（栈里 node_modules/ 下的包名，最外层 owner）→ `bundlesOwning`（**依赖闭包** BFS：bundle 自身 + dependencies + optionalDependencies）→ **owners.length === 1 才 suspend，>1 放弃**（两个 bundle 共享一个崩的包时不猜）。QCode 的显式模块 id 免了依赖闭包（modules-boot.mjs 头注释自认），但**运行阶段栈归因**（attributeModule：栈里含 `modules/<id>/` 就记）没有「恰好一个」约束——两个模块的栈帧都出现时取第一个匹配【推断：modules-boot.mjs:128-135 的 for 循环顺序敏感】。
- **(b) crash-loop 第三触发**：`DSH_ANDROID_SAFE_MODE` 的值是 **`1`（用户）或 `crash-loop`（App 熔断器打开）**——App 侧 RestartPolicy 熔断时把引擎拉进安全模式（不只用户手动）。QCode 只有 `1`【实证：main.mjs:73 forced 判定 + EngineController 熔断不喂安全模式】。
- **(c) settleSafeMode（安全模式是「已安装插件的状态」）**：每次 boot/list/变更后检查——suspended 里**不再安装的插件记录丢弃**；safeMode.active 但**没有任何 reason==='safe-mode' 的挂起**了 → 安全模式自然结束。QCode 的 safe-mode.json 是「文件在 = 安全模式」，恢复靠用户删文件/横幅一键重启（clearSafeModeAndRestart）——**没有「挂起集合空了自然结束」的语义**（QCode 用「ready 后清文件」近似，10dd19f 已修闭环）。
- **(d) notices（升级清除的用户可见性）**：`state.notices` 每次 boot 清、App 从 ext/list 读——`safe-mode-cleared` notice 带中文文案（「App 已更新：之前安全模式暂停的 N 个插件已重新启用」）+ `crash-suspended` notice 带崩因。QCode 的 newBuild 清除**只记一行日志**（main.mjs:255）——用户看不到「升级后安全模式被清了」。
- **(e) journal 的 failed 标记**：`if (explained) journal.boots = … phase: 'failed'`——崩溃归因解释掉的那次 boot 在 journal 里标 failed（不算 trailing）。QCode 的 markBoot 只有 ready/stopped【推断：modules-boot.mjs:96-103】。

**② QCode 已对齐的部分**【实证：modules-boot.mjs + t2 §3.5 对照表】

- 三文件齐 / engineVersion（G3，t2 写的时候还缺，**现在已有**——prepareBoot 的 newBuild 检测 + trailing 只数同版本 + 新构建清旧 safe-mode）/ SAFE_MODE_AFTER=2 / JOURNAL_KEEP=10（DSH 是 8）/ 原子写（tmp+rename）/ uncaughtExceptionMonitor + unhandledRejection + exit 三钩子 / start 阶段直接记模块 id（比 DSH 的依赖闭包简单——**显式模块注册表是 QCode 的条件优势**）。
- App 侧三态横幅（EngineSafeModeBanner：安全模式/本次失败/崩溃跳过）+ 一键重启恢复——**DSH 只有「safeMode 且至少一个 suspended」一个条件**，QCode 更宽（t2 §5.1 判定「等价更宽」）。

**QCode adopt 落点**：

1. **(b) crash-loop 触发**（半天）：EngineController 熔断打开（lost() 的 failures > BREAKER_COUNT 分支）时，下次 restart 前**写 safe-mode.json（reason: crash-loop）或设 QCODE_SAFE_MODE=crash-loop 环境变量**（EngineEnv 按 EnginePrefs 读）——引擎侧 main.mjs 的 forced 判定扩成 `=== "1" || === "crash-loop"`。DSH 的语义：熔断 = 「连续崩 3 次」比「连续 2 次没 ready」更确凿，进安全模式只起核心模块，让用户在最小环境里点恢复。
2. **(d) notices**（半天）：statusFile 加 `notices` 数组（safe-mode-cleared / crash-suspended / 本次 skipped+reason），EngineSafeModeBanner 消费——「升级后安全模式被清了」从日志变成用户可见。
3. **(a) 栈归因「恰好一个」**（0.5 天）：attributeModule 收集**所有**匹配的模块 id，>1 个时记 null（不猜）+ last-crash 里留 candidates 数组供诊断。
4. **(e) failed 标记**（0.5 天）：markBoot 加 'failed' phase（crash 归因解释掉的那次），journal 语义和 DSH 对齐。
5. **(c) settleSafeMode**——**不建议抄**：DSH 的「挂起集合空了自然结束」服务的是**第三方插件可卸载**的生态；QCode 的模块是随包的（CORE_MODULES 之外的 8 个永远不会被用户卸载），「ready 后清文件」已经等价。登记取舍即可。

**代价**：1.5-2 天（b/d/a/e 四项）。

**优雅度**：★★★★☆（**蓝本 90% 已对齐**——三文件/engineVersion/横幅三态都是 QCode 自洽实现，显式模块注册表还比 DSH 的依赖闭包简单。剩四个细节里 (b) crash-loop 触发和 (d) notices 是真增量（熔断信号喂安全模式 + 升级清除可见性），(a)/(e) 是语义卫生，(c) 是设计取舍不抄）。

---

### 缺口 10 · 引擎启动稳定性（install -r 后引擎不起）

**缺口**：EngineController 每 100ms 读 statusFile + Os.kill(pid,0) 验活；START_TIMEOUT_MS=90s；**install -r 后 monkey 拉起引擎不起**（statusFile 没了、logcat 无 EngineController、python 桥 ECONNREFUSED）→ force-stop 再拉才行（每次装机踩）【实证：docs/04:1856 注记 + EngineController.kt 全文】。

**社区解法**：

**① DSH-Android ARCHITECTURE.md §引擎生命周期（203 行文档的定论）**【实证：jackwener/DSH-Android docs/ARCHITECTURE.md:28-63】

- **残留 :engine 先杀再绑**：「EngineManager 调 startForegroundService 并 bindService(BIND_IMPORTANT)（**不带 BIND_AUTO_CREATE**，崩溃后系统不会自行重启服务，重启由 RestartPolicy 统一处理）。**如果残留的 :engine 已经跑过 Node（上一个 :main 死了而 :engine 还活着），先杀掉再重新绑定**。」——install -r 杀进程时 :main 死了 :engine 还活着（或反过来）的半边状态，DSH 的答案是**启动路径上无条件先清残留**。
- **START_STICKY + ACTION_RESTORE**（EngineKeepAlive.kt:14-20）：keep-alive 模式下 EngineService 以 START_STICKY 运行，「进程被系统杀掉后由系统重建服务，服务再发 EngineKeepAlive.ACTION_RESTORE 广播唤醒 :main 重新启动 Node」——**null intent 不是 shutdown 而是 restore 信号**。QCode 的 EngineService.onStartCommand 对 null intent 直接 shutdown()（「系统重建了服务，但这个进程里还没有 Node」）【实证：EngineService.kt:62-65】。
- **崩溃恢复三信号只算一次**：「SDK 管道 EOF、binder 死亡、onServiceDisconnected 三个信号只算一次」+ RestartPolicy 1/2/4s 退避 + 10 分钟 3 次熔断 + 60s 稳定清零 + **每个中断的根会话 resume**（session/resume 关悬空工具调用 + 续跑提示，每任务最多自动续跑一次）+ LogSeqs 按引擎代次给序号加偏移。
- **诊断**：ApplicationExitInfo → exit-*.txt + tombstone-*.pb 各留 3 份，设置自检页显示；debug 包 GWP-ASan。

**② QCode 已有的对照**【实证：EngineController.kt + EngineService.kt】

- 孤儿守卫 reclaimOrphanEngine（W10a 学 Keva）：**statusFile 在 + pid 活 + 四重验证**（isAlive/starttime/cmdline 含 main.mjs/owner uid）才杀，fail-closed——**覆盖「statusFile 在」的残留**；install -r 的坑是「**statusFile 没了**」的残留（孤儿守卫直接 return）【推断：EngineController.kt:355-365 第一行 `if (!file.isFile) return`】。
- AMS force-stop 标志重试（W10 修复）：startForegroundService 抛 SecurityException（"process is bad"）→ lost() 退避重试——**覆盖「install 杀进程后几秒内 AMS 拒绝拉前台服务」**。
- 熔断：BREAKER_COUNT=3 / WINDOW=10min / STABLE=60s——和 DSH RestartPolicy 同参数（继承）。
- exit-reasons.log（W10d 学 pi-phone）+ last-exit.txt + 配置快照自愈（W3）+ jitless 回退。

**③ install -r 坑的根因链（推断，基于 ①② + docs/04:1856）**

- 现象：app 进程活（pid 25721）但**引擎没起、logcat 无 EngineController**、statusFile 没了。
- 「statusFile 没了」只有两个来源：EngineService.startNode 的 delete（说明 service 起过）或 **install -r 本身**（App 数据目录不动，statusFile 在 files/run/——install -r 不删它！）。所以更可能：**上一轮的 statusFile 被 EngineController.start() 的 liveStatus() 认了（pid 复用/残留）→ bind() 直接 return，没走 startForegroundService**——但 note 说 statusFile 没了…
- 最自洽的解释（推断）：monkey 拉起时 **AMS 的 force-stop 标志还在**（install -r 杀进程设置），App 进程起来了但 **startForegroundService 被拒**（SecurityException）→ W10 修复的 lost() 重试路径走退避（1s/2s/4s）——**三次重试全落在标志窗口内**（慢机上标志清除要几秒到十几秒）→ 熔断打开 → Down(autoRestart=false) → **用户看到「引擎不起」**。force-stop 再拉 = 标志已清 + 进程干净 → 一次成功。
- 旁证：EngineController 的 W10 修复注释自己说「force-stopped 标志在进程完全启动后几秒内清除。原来这里直接 Down(autoRestart=false)，要用户手动从启动器点一次才恢复（真机实测踩到）」——**修复把「一次拒绝就死」改成「退避重试」，但没改「重试也全在窗口内 → 熔断误计」**。

**QCode adopt 落点**：

1. **「process is bad」不计入熔断**（首选，2 小时）：lost() 的失败分类——SecurityException 带 "process is bad"/"Unable to launch app" 的，**退避重试但不 increments failures**（或熔断窗口放宽到 30s 内不算）。DSH 的语义参照：RestartPolicy 计的是「unexpected exits or start failures」，AMS 拒绝拉起是**环境态**不是引擎崩。
2. **残留 :engine 无条件清**（DSH 模式，半天）：EngineController.start() 在 liveStatus() 为 null 时，**也扫一遍 /proc 找 cmdline 含 main.mjs 且 owner uid == 自己的残留进程**（verifyEnginePid 的四重验证已经有了，缺的是「statusFile 没了」时的发现路径）——kill 再走 startForegroundService。落点：reclaimOrphanEngine 扩展成「无 statusFile 也扫」。
3. **START_STICKY + ACTION_RESTORE**（DSH keep-alive 模式，1 天，可选）：EngineService null intent 从 shutdown() 改成发 ACTION_RESTORE 广播让 :main 重拉 Node——**只在「引擎常驻」开关下启用**（DSH 的 mayStopWhenIdle 语义），默认关模式维持现状。QCode 将来做 2b 内存线（闲置优雅退出）时这个开关是前置。
4. **运维收口（0.5 小时）**：tools/device.sh 的 install 路径加 `am force-stop <pkg>` 再 monkey（runbook 级答案——t5 §5.2 的「标准动作」本来就有 force-stop 的坑记忆）。
5. **诊断**：startNode 前记一行「engine dir version / statusFile exists / node launcher exists」（EngineController 或 EngineService logcat）——下次再踩直接看根因。

**代价**：1 计 2 小时 + 2 半天 + 4 半小时 + 5 随 2 ≈ 1 天；3 可选 1 天。

**优雅度**：★★★★☆（**DSH 的「残留先杀再绑 + START_STICKY restore + 三信号合一」是现成答案**，QCode 的孤儿守卫/AMS 重试/熔断已经覆盖了 80%，缺的是「statusFile 没了的残留发现」和「AMS 拒绝不计熔断」两个边角。install -r 是开发态高频动作（每次装机踩），产品态低频——优先级中上）。

---

### 缺口 11 · sshd 生命周期

**缺口**：ssh-bridge 起停（isPortAlive 5s 探针每 250ms、stderr 收集供超时日志、sshd.pid、detached 防冻结）；**运行期没有看门狗**——sshd 被杀（phantom/greeze/OOM/误杀）没人重拉，ssh-status.json 成孤儿【实证：ssh-bridge.mjs:198-212（只有启动期 5s 探针）+ docs/06 六节】。

**社区解法**：

**① DSH RestartPolicy 模式（应用到 sshd）**【实证：RestartPolicy.kt 38 行 + ARCHITECTURE.md:57】

- 退避 1/2/4s（BASE_DELAY_MS shl）+ 10 分钟 3 次熔断 + 60s 稳定清零 + **用户显式动作（发送/继续/Doctor 重启）是 half-open trial**。QCode 的 EngineController.lost() 已经复刻了同参数版本——**把同一个模式套到 sshd 上**：桥侧周期探针（isPortAlive 已有）+ 死了重拉 + 退避 + 熔断（sshd 起不来 3 次就停，状态文件记 reason）。

**② OpenSSH 自身的 sshd -D 监管惯例**【实证：openssh-portable@V_10_6_P1 sshd.c（daemon(1,0) + PidFile）+ termux sshd.c.patch（daemon(1,0)）】

- sshd 是**单进程监管模型**（-D 前台 + PidFile）：sshd 主进程 accept，每连接 re-exec/fork sshd-session。**sshd 主进程死了 = 全死**（session 子进程跟着 orphan）——所以看门狗要盯的是 **8022 端口的 listen 态**（isPortAlive 正好是这个），不是 pid 文件。
- Termux 的 sshd.c.patch 把 daemon(0,0) 改 daemon(1,0)（nochdir）+ 各种 #ifndef __ANDROID__——QCode 打包的 libzcode-sshd.so 继承。

**③ QCode 已有的素材**【实证：ssh-bridge.mjs + EngineController.kt:430 isPortAlive（AdbController 里也有一个同名的）】

- portOpen（ssh-bridge 内）/ isPortAlive（AdbController）/ stderr 收集（sshdStderr 环形 4096）/ ssh-status.json（port/pid/startedAt）/ sshd.pid（PidFile）——**探针、日志、状态三件都齐，缺的只是「周期跑 + 死了重拉」的循环**。

**QCode adopt 落点**：

1. **sshd 看门狗**（首选，半天）：ssh-bridge.mjs 加 `watchSshd()`——启动期探针成功后起一个 **unref 的周期 timer**（30s 一次，静止成本同 loop-watch 一个 timer），portOpen 失败 → 重拉 sshd（退避 1/2/4s，熔断 3 次/10min，照 RestartPolicy）→ 重拉成功更新 ssh-status.json + engine.log 记一行「sshd watchdog: restarted (pid N)」。App 侧 PermissionsSection 的「SSH 服务器运行中」读 statusFile 自动反映。
2. **onTaskRemoved 语义**（0.5 小时，决策）：EngineService.onTaskRemoved 现在 shutdown() 整个 :engine——**sshd 是 detached 的，:engine 死了它还活着**（orphan，监听 8022 继续服务）。两个选择：(a) 用户划掉 App = 停引擎也停 sshd（ssh-bridge 加 stopSshd：kill pid from sshd.pid）；(b) sshd 跟引擎共存亡（现状，划掉后 sshd 成孤儿但能连）。**DSH 的先例**：onTaskRemoved 是 QCode 自己加的（上游没有）——「视为我关掉了」的产品语义下 (a) 更一致，但 (b) 的「划掉 App 后 ssh 还能进」其实是特性（远程调试场景）。**建议登记取舍 + 看门狗里加「statusFile 没了但 8022 还活着 → 记 orphan sshd」**。
3. **验证**：test-ssh-bridge 加用例——kill sshd → 30s 内看门狗重拉 → 端口复活；连杀 3 次 → 熔断停 + statusFile 记 reason。

**代价**：看门狗半天 + 取舍登记 0.5 小时 + 测试半天 ≈ 1 天。

**优雅度**：★★★★☆（**素材全齐（探针/stderr/pid/状态文件），缺的只是一个 unref timer + RestartPolicy 同款退避**——DSH 的 RestartPolicy 参数 QCode 壳层已经复刻过一遍（EngineController.lost），套到 sshd 是第二遍。onTaskRemoved 的 orphan sshd 语义是 QCode 特有的决策点，社区没有现成答案（DSH 无 sshd）——登记取舍即可）。

---

### 缺口 12 · python 桥稳定性

**缺口**：Chaquopy :python 连回环桥（随机端口 + token）；bridge-probe.mjs 验证；重启重连【实证：docs/06 六节 + python-bridge.mjs 头注释】。

**社区解法（本轮核对 = QCode 已反超）**：

**① TANGZHUO 对照**【实证：tuya engine/python-bridge.mjs 228 行 vs QCode 236 行 diff】

- 两版唯一差异：**QCode 多了两个修复**——(a) hello+cmd 同 chunk 吞命令的根因修复（`return` → `continue`，注释：「客户端把 hello 和 cmd 合在一个 chunk 里发时（TCP 合并很常见），hello 处理完 return 就把 buffer 里的 cmd 吞了——真机 OPPO/P26 探针 70s 超时实锤」）；(b) duplicate command id 不静默丢（记一笔，「Keva §5.1 不能指名关账的信号不得关账」）。**TANGZHUO 版还是 return（有 bug）**。
- 方屏 1.5.7 回灌带来的「Python 重启后能重连」【前轮：t5 §2.3】——QCode 的 PythonHost.kt:177「断了不重连：引擎重启时 start 会带着新端口再调一次」（**重连走引擎重启路径，不做桥内重连**——更简单，语义等价：桥端口随引擎变，App 侧 start 带新地址）。

**② bridge-probe.mjs**【实证：tools/bridge-probe.mjs 头 25 行】

- 真机调试工具：以 MCP 角色连桥、发 python_run、70s 超时——**就是发现 (a) chunk bug 的探针**（注释里「真机 OPPO/P26 探针 70s 超时实锤」同源）。

**③ 护栏侧（随缺口 1）**：TANGZHUO 1.6.1 给 :python 加了 NativeGuardPreload（libzcpreload.so，dlopen RTLD_GLOBAL 同一个 libzcguard.so）——防「模型把原生扩展写进可写目录、Python 加载它绕开 zcode_runner 审计钩子（lxml 先例）」【实证：preload.c 头注释】。QCode 的 zcode_runner/__init__.py 已有 CPython 审计钩子层（「护栏只有一层、装上就不能卸」+ 拆 Chaquopy 导入机制 + Java 互调入口换拒绝桩 + 资源上限）【实证：android/app/src/main/python/zcode_runner/__init__.py 头注释】——**审计钩子在，原生扩展绕面不在**（缺口 1 port 时一起补）。

**判断**：缺口 12 **基本关闭**——桥协议两个根因修复已落地（QCode 比 TANGZHUO 新），重连走引擎重启路径（语义等价且更简单），probe 工具在。剩的是**原生护栏 preload**（随缺口 1）+ **python_run 每次审批**（docs/06 七节已列「设计取舍：安全 > 顺滑」）。

**QCode adopt 落点**：无新落点（已落地）。随缺口 1 port 时加 NativeGuardPreload.kt + PythonHost 调用点（install 失败只记日志不拦启动——preload.c 的纪律）。

**代价**：随缺口 1（+0.5 天）。

**优雅度**：★★★★★（**「断了不重连，引擎重启带新端口再调一次」是比桥内重连更优雅的解**——桥的生命周期绑引擎、Python 的生命周期绑服务，重连语义天然落在 AppModel.bindPythonService 一处；加上 QCode 独有的两个 chunk/duplicate-id 修复和 70s 探针工具，这块是 16 个缺口里 QCode 领先社区的）。

---

### 缺口 13 · 垫片自检

**缺口**：build-engine shim check（S1 标记 applyToolFreeze 必须在 agent/zcode.cjs 里）+ android-env.cjs section 8（S1+S3 注记）+ ZCODE_ANDROID_ENV_FORCE 测试开关【实证：build-engine.mjs:320-334 + android-env.cjs:197-205 + SHIMS.md】。

**社区解法（三派垫片纪律对照）**：

**① fellow99（登记纪律的最高形态）**【实证：fellow99/dsh-desktop-android@main payload/bootstrap.js:204-245 + payload/shims/fs-link.js + facts-android/README.md】

- **bootstrap.js 的 shims[] 登记表**：每个垫片 `{ marker: 'DSH_ANDROID_SHIM <name>', installed: bool }`——fs-link/fs-symlink/s6-node-pty 三个从 `require('./shims/*.js').install(log)` 拿返回值（install 返回 `{marker, installed, changed}`）；flock/sharp/require-builtin 三个靠**包内标记探测**（`sharpPkg.dshAndroidShim === 'S2'`、`rbPkg.dshAndroidShim === 'S3'`、node_modules 里 flock.js 存在性）；**每条启动期打一行 `shim <marker>: installed|MISSING`**；清单挂 `globalThis.__DSH_ANDROID_SHIMS__` + `DSH_ANDROID_SHIMS` env。
- **垫片文件模式**（fs-link.js）：`const MARKER = 'DSH_ANDROID_SHIM fs.link'` 唯一标记 + FALLBACK_CODES 白名单 + install(log) 幂等 + 「selfcheck 与 /_ohos/facts 依赖它」。
- **/_android/facts 诊断端点**：默认关、正式构建不可开（FR-105-013）；cookie 鉴权；返回 node 版本/profile/bundleRows/**shims[]**/env（非敏感 DSH_ANDROID_*）/**redactedEnv**（敏感名字只列名）/**capabilities 诚实标志**（`sandbox:'none'`、`pty:false`、**`kernelIsolation:false`**）/honesty 声明（「绝不输出 token」「诊断用途」）。

**② jackwener（upstreaming 纪律）**【实证：js/patches/UPSTREAM.md 263 行 + t2 §3.3】

- 22 个编号补丁（01-24 缺 03/08），每个登记「改什么/上游是谁/是否 Android 特有/可否上游」+ **draft issue/PR 全文**（状态 nothing submitted）；补丁内 `DSH-Android (patch N)` 注释（上游要删/改写）；构建期 dry-run + js/test/ 8 套单测（hardline/prompt/mode/provider-*/gateway-replay）。

**③ DSHBox（运行期替换派）**【前轮：t2 §2.3/§3.3】

- `node --import` 运行期模块替换（fs/promises.link → 内容拷贝保留不覆盖语义）+ **写者锁原子**（wx 锁先写 PID 再 renameat2 RENAME_NOREPLACE，历史空锁 F_SETLEASE 回收）+ README 登记（「DSH 源码零修改」）。

**④ QCode 现状**【实证：SHIMS.md + build-engine.mjs:320-334 + android-env.cjs section 8】

- SHIMS.md：S1（标记 ZCODE_TOOL_FREEZE/ZCODE_CACHE_DEBUG + 构建期 git apply --check + 运行期探针）/ S2（已退役，撤销条件达成记录完整）/ S3（android-env.cjs 登记，标记 android-env: 日志前缀 + ZCODE_ANDROID_ENV_FORCE）。**理由/撤销条件/自检三件齐**（t2 §5.1 判定「主链路齐」）。
- build-engine shim check：打补丁后**在压缩产物里 grep 标记字符串**（applyToolFreeze 不在 agent/zcode.cjs 就 throw 不出包）——**构建期断言，fellow99/jackwener 都没有的形态**（他们是 dry-run + 单测）。
- android-env section 8：运行期一行注记（`shims: S1 toolset-order + S3 android-env preload`）。
- **缺的**：(a) 运行期 **shims[] 结构化登记**（fellow99 模式——QCode 的注记是硬编码字符串，不是从安装结果收集的）；(b) **facts 端点**（QCode 有 diag.mjs 但是「沙箱自检」不是「垫片/模块/开关清单」）；(c) **upstreaming 栏**（t2 §5.2 G2 已列：S1/S2 缺「可否上游/draft PR」）。

**QCode adopt 落点**：

1. **shims[] 登记表**（半天）：android-env.cjs section 8 从硬编码注记改成**收集式**——`const shims = [{id:'S1', marker:'applyToolFreeze', installed: <探测>}, {id:'S3', marker:'android-env:', installed: true}]`，每条打 `shim <id> <marker>: installed|MISSING`（fellow99 的启动期断言纪律），清单挂 `globalThis.__QCODE_SHIMS__`。S1 的探测：file-guard 装好后从 `Symbol.for('zcode.p26.fileGuard')` 拿 installed 对象（已有）+ 构建期标记已在 build-engine 查过。
2. **diag.mjs 扩 facts**（半天）：statusFile 或 diag 输出加「模块清单（id/kind/switchable/marker/本次 started|skipped|failed）+ shims[] + 开关状态（QCODE_* 值）+ 安全模式状态 + **capabilities 诚实标志**（nativeGuard/kernelIsolation/landlock 有没有装）」——fellow99 facts 的 QCode 形态（debug-only，设置页自检区消费，t2 §5.2 G4 已立项）。
3. **SHIMS.md 加 upstreaming 栏**（0.5 天）：S1/S3 各加「上游是谁/可否上游/draft PR 要点/状态 nothing submitted」（t2 §5.2 G2）。S1 的 draft PR 主题「工具/技能清单排序 seam」；S3 的主题「AT_SECURE SafeGetenv 修复或 env 注入 seam」+ **平台标识伪装单独一条**（t2 §6.4：「上游若提供 platform 声明 seam 可单独撤销」）。

**代价**：1.5-2 天（三项）。

**优雅度**：★★★★☆（**QCode 的构建期标记断言是社区没有的强项**（fellow99 靠包内标记探测、jackwener 靠 dry-run+单测、DSHBox 靠 README 登记——QCode 直接在压缩产物里 grep 标记，出包级断言）；缺的是 fellow99 的**运行期收集式登记 + facts 端点 + upstreaming 栏**——三个都是半天级的小增量，拼起来就是「三派纪律各取所长」）。

---

### 缺口 14 · 范围/开关都引擎启动时定死

**缺口**：QCODE_FILE_SCOPE/QCODE_ROOT/QCODE_BROWSER_ENABLED/QCODE_SSH 都是 EngineEnv 在 node::Start 前设的 env，引擎 main.mjs 装配时读——**换范围/开关/root 都要重启引擎**【实证：EngineEnv.kt:99-110 注释「引擎启动时读值，所以换开关要重启引擎」×3 + EngineModules.kt 头注释 + docs/06 T5「设计取舍」】。

**社区解法**：

**① ZCode 上游：permission broker 是 per-call 异步契约（seam 的答案）**【实证：upstream/ZCode packages/core/src/permission/broker.ts + docs/design/v2/permission-broker.md 133 行 + path-policy.ts:33-36】

- PermissionService（同步策略：mode/capability/规则/风险/副作用范围 → allow/ask/deny）+ **PermissionBroker（异步客户端协商：ask → 客户端 → allow/modify/deny/escalate，取消/超时/可观测）**——**审批是每次工具调用过 broker 的**，不是启动期定死的。
- `DenyPermissionBroker` fail-closed 默认 + `ManualPermissionBroker` 可注入；TUI/app-server 经 `registerPermissionRequester` 登记审批入口（**忙时输入、resume 后 continuation、排队输入、通知驱动回合、后台会话都到同一个审批队列**；未登记 fail closed）。
- path-policy.ts 的注释（缺口 1 ② 引过）：「until the **filesystem permission adapter** grows explicit ask/deny rules」——**文件范围的未来形态是 per-call 的 ask/deny 规则**（adapter 能力边界），不是 env。
- v4.2.0 增量：memory 文件前台写「统一服从 PermissionService（默认 build 确认、plan 拒绝）」+ PermissionRequest hook 改写 updatedInput 指向 memory 目录时**重新进 broker**（00-tool-change-chain.md:1710-1714）——**per-call 策略 + hook 改写重判**的活例。

**② TANGZHUO/竖屏线对照**：guard-rules.json 也是启动期写（「文件访问范围是引擎启动时定下的（换了要重启引擎），所以**每次启动写一遍就够**」——guard-rules.cjs 头注释原话）【实证：guard-rules.cjs】。**竖屏线也没解决**——和 QCode 同一取舍。

**③ DSH-Android 对照**：bundle/profile/patch 四层配置（`dsh --profile web --dump-config` 全树可 patch）+ **app-layer.patch.yml 是 launcher --patch overlay**（运行时层）——但 DSH 的开关（safe-mode/keep-alive/registry）也是 env 启动期定【前轮：t2 §3.1/§2.3】。**DSH 的答案是「配置分层可审计」不是「热生效」**。

**判断**：缺口 14 在社区里**没有热生效的现成答案**——三派（ZCode 上游/TANGZHUO/DSH）全是启动期定死 + 重启生效。上游的 filesystem permission adapter 是**未来的 per-call seam**（未实现）。QCode 的现状（重启引擎）就是社区形态。

**QCode adopt 落点**：

1. **登记设计取舍 + 收窄重启面**（半天）：docs/06 T5 补「三派对照：上游 permission broker 是 per-call 契约但 fs adapter 未实现；TANGZHUO guard-rules 启动期写；DSH 配置分层不热生效——**启动期定死是社区形态，不是 QCode 的债**」。
2. **guard-rules.json 热读（随缺口 1，可选 1 天）**：QCode 比竖屏线多一个条件——**file-guard 的判定函数已经在引擎进程里**（createGuard 导出），guard-rules.json 每次启动写。若 file-guard 的 check() 改成**读 guard-rules.json（带 mtime 缓存）而不是闭包里的 env 快照**，则换范围时 App 只需重写 rules 文件 + 重启**智能体进程池**（不用重启引擎）——agent 进程是 session-resident-pool 管的（0003 的空闲回收 2/4/5 分钟会自然换血）。**但开关类（QCODE_SSH/QCODE_BROWSER）还是得重启引擎**（桥/模块注册是启动期装配）。优雅度中上，代价 1 天。
3. **上游 seam 追踪**（0）：SHIMS.md 给 file-guard 登记撤销条件「上游 filesystem permission adapter 长出 ask/deny 规则」（同缺口 1 ③）。

**代价**：登记半天；热读可选 1 天。

**优雅度**：★★★☆☆（**社区三派全是启动期定死——这是「设计取舍不动」档**，QCode 不需要愧疚。唯一的增量是 guard-rules.json 热读把「换范围」的重启面从整引擎缩到智能体池，以及上游 adapter seam 的追踪登记）。

---

### 缺口 15 · MCP ×5 常驻（崩溃归因只覆盖 start 阶段）

**缺口**：documents/git/openviking/browser/python 五个 MCP 服务常驻；安全模式 CORE_MODULES 只 documents/git；运行阶段崩靠栈归因【实证：docs/06 T6 + modules/index.mjs 三类形态注释】。

**社区解法**：

**① TANGZHUO 0003 agent-and-session-idle-reclaim（现成补丁，t1 实测 v4.2.0 干净）**【实证：tuya engine/patches/0003-*.patch 51 行 + t1 §3.1(3)】

- 三个文件三组常数（**全部环境变量可调**）：
  - `session-resident-pool.ts`：会话常驻池 8/16/10 分钟 → **2/4/5 分钟**（ZCODE_SESSION_RESIDENT_TARGET/_HIGH_WATER/_IDLE_MS）；
  - `node.ts`：`createZCodeAgentService({ idleTimeoutMs: 30 * 60_000 })`——**智能体进程本身 30 分钟没请求整棵回收**（官方桌面版不传这个值、永不回收；注释：「手机上每个工作区一个进程约 200MB、**每个会话还挂着四个工具服务**，打开过的都留下来，一天下来就是几十个进程、一个多 G（2026-12-09 在小小米真机上量到 24 个）」——ZCODE_AGENT_IDLE_TIMEOUT_MS）；
  - `zcodeAgentService.ts`：插件管理进程 **10 分钟**回收（ZCODE_PLUGIN_AGENT_IDLE_TIMEOUT_MS，注释：「它一个就占约 200MB，而且只在打开插件市场那一下用过（2026-12-09 真机实测）」）。
- **判定条件一个没改**（没在跑、没有待确认、没有排队、没有界面在订阅才算空闲）——正在用的不会被收。t1 实测：v4.2.0 上 `git apply --check` exit=0 干净（node.ts 上游变更在 managed-worktree/cua/quitBlocker 区域，createZCodeAgentService 调用点上下文未动）【前轮：t1 §3.1(3)】。
- **v4.2.0 交互注意**（t1 §4.3 风险 4）：parked 后台子代理语义（session-runtime-lifecycle.md）与空闲回收同属 residency 主题——判定条件没被上游改，但真机要观察 parked 子代理会不会被 30 分钟误收。

**② ZCode v4.1.2：MCP 同项目跨会话共享一个进程开关**【前轮：t1 §2.6 changelog v4.1.2「MCP 设置『同项目跨会话共享一个进程』开关」+ §3.2(7) capability service opt-in】

- 上游把 MCP 进程从「每会话一套」收敛到「同项目共享一套」——**QCode 引擎重建到 v4.2.0 后这个开关自动在**（capability service 对照面的一项）。五个 MCP 服务若共享进程，常驻内存从 ×5 降到 ×1-2。

**③ DSH-Android EngineKeepAlive（空闲停止 + 常驻开关）**【实证：EngineKeepAlive.kt 41 行 + ARCHITECTURE.md:55】

- 默认按需：「EngineManager **stops it 5 minutes after the last turn**」+ 引擎常驻开关（设置→关于→后台保活，默认关）打开后不停 + START_STICKY + ACTION_RESTORE。**DSH 停的是整个引擎**（比 QCode 的「停 MCP 工具服务」更激进）；QCode 的 0003 停的是**智能体进程 + 插件进程 + 会话池**（引擎本体常驻）——粒度更细，更适合「引擎是产品本体」的 QCode。

**④ QCode 现状**【实证：EngineService.kt wake lock + main.mjs 模块装配】

- 引擎本体常驻（FGS，产品形态）；五个 MCP 登记进 config.json mcp.servers（register 类模块）；**无空闲回收**（0003 未采用）；崩溃归因只覆盖 start 阶段（modules-boot 头注释自认）+ 运行阶段栈归因。

**QCode adopt 落点**：

1. **采用 0003**（首选，1 天含真机验证）：`engine/patches/0003-agent-and-session-idle-reclaim.patch` 进 patches/（t1 实测 v4.2.0 干净）+ SHIMS.md 登记（标记 = 三个 ZCODE_* 环境变量，撤销条件 = 上游把 idleTimeoutMs 变成默认/配置项）+ 真机观察 parked 子代理误收（t1 风险 4）。**收益**：智能体进程 30 分钟整棵回收（含挂着的工具服务）+ 会话池 2/4/5 分钟 + 插件进程 10 分钟——**22 进程家族的「换页大户」（两个闲置 zcode-cli 各 148MB Swap，P0-1 基线）直接消掉**。
2. **MCP 共享进程开关 opt-in**（随引擎重建 v4.2.0，0.5 天）：capability service 对照面的一项（t1 §6.2 阶段 2）——设置页开「同项目跨会话共享一个进程」。
3. **崩溃归因扩运行阶段**（半天，随缺口 9）：0003 回收的是**进程**，归因的是**模块**——modules-boot 的 installCrashRecorder 已经覆盖运行阶段（uncaughtExceptionMonitor + exit 钩子 + 栈归因），缺的是「MCP 服务进程崩了」的归因（栈归因靠 modules/<id>/ 路径，MCP server 的栈在引擎目录里）——登记取舍：MCP 进程崩了由 ZCode 上游的 agent-crash-diagnostic（exitCode/errorFingerprint/diagnosticClass 纯函数 + redactAgentDiagnosticSecrets 凭据遮盖【实证：packages/shared/src/agent-crash-diagnostic/CONTRACT.md】）接住，QCode 壳层消费（engine-status.json 或 last-crash 加 MCP 段）。

**代价**：0003 采用 1 天；共享开关随重建 0.5 天；归因扩展 0.5 天。

**优雅度**：★★★★★（**0003 是现成补丁 + t1 已实测 v4.2.0 干净 + 三个常数全环境变量可调 + 判定条件零改动**——「社区有现成答案」档里代价最低的一个。MCP 共享进程开关是上游 v4.1.2 白赚的。DSH 的 5 分钟空闲停引擎是更激进的对照（QCode 不需要——引擎是产品本体）。）

---

### 缺口 16 · loop-watch 0.5s 拍

**缺口**：主线程 0.5s 打拍 + 独立 timer 1s 看拍（旧于 2s 判卡死，10/30/60/120/300/600s 里程碑诊断）；**静止成本 = 两个 unref timer + 每次读两个 /proc 文件**（≤240 字节）【实证：main.mjs:154-209 startLoopWatch + docs/06 T7「2b 放宽候选」】。

**社区解法**：

**① 内存方案 P2-6（已立项，master 机已进 fix13）**【前轮：内存方案 §三 P2-6 + .workbuddy/memory/2026-12-08.md「内存方案第一批进 fix13：…P2-6 loop-watch 0.5s/1s→2s/2s 阈值 4s」】

- **beat 0.5s→2s、watch 1s→2s**：发现卡死的延迟从 2s 变 4s，里程碑诊断不变（10s 起报）。「闲置唤醒频率降 4 倍。绝对收益小但零风险」。
- **P2-8 灭屏策略（保守）**：灭屏 + 无任务时 loop-watch 与心跳类定时器进一步放宽（如 10s），亮屏/来任务立即恢复。
- **注意**：fix13 在 **master 机**（2026-12-08-20-13-00 工作区）——**erhai-inherit 这棵树（1.7.0）的 main.mjs 还是 500ms/1000ms**【实证：main.mjs:173/204】。缺口 = 把这个批次合进来（或重做）。

**② pi-phone 出处核对**【实证：MaliNamNam/pi-phone@HEAD 仓库树 56 文件】

- QCode 注释「学 pi-phone 的 loop-watch」——pi-phone 仓库树里**没有** watch/loop/beat/stall 字样的文件（src/extension/phone-runtime.ts、session-pool/* 都 grep 过，0 命中）【推断：loop-watch 的实现可能在 pi-phone 的更早版本/别的分支，或 QCode 是「学思路」不是「学代码」——思路（beat + 独立看门 timer + 里程碑诊断）本身是安卓壳社区通用形态（DSH 的 ReliabilityDoctor/exit-*.txt/tombstone 是同一思路的 crash 侧）】。

**③ 诚实声明（main.mjs 注释自己写的）**【实证：main.mjs:161-163】

- 「主线程真卡死时这两个 timer 都不跑（它们靠事件循环），所以『卡死』是在主线程恢复后才被发现并补记的——但诊断信息（卡了多久、最后操作是什么）仍然有价值」。**事件循环内的看门狗治不了事件循环外的卡死**（native 卡死/GC 风暴/IO 阻塞）——那是 Kotlin 侧 watchdog（ApplicationExitInfo/ANR trace/tombstone）的活，DSH 的 Diagnostics.kt + exit-*.txt + tombstone-*.pb 三件是社区答案【实证：ARCHITECTURE.md:63】。

**QCode adopt 落点**：

1. **合 fix13 批次**（首选，10 分钟）：main.mjs beat 500→2000、watch 1000→2000、阈值 2000→4000（master 机已验证的数值）+ 顺带 P0-2（10 分钟内存快照 heap/rss/swap 进 engine.log）和 P1-3（V8 三件套 --max-semi-space-size=8/--max-executable-size=128）——**这三个都是 EngineEnv/main.mjs 的小改，fix13 在 master 机已过真机**。
2. **P2-8 灭屏放宽**（可选，半天）：EngineController.setTaskRunning 已经有「任务在跑」信号（AppModel 转告）——灭屏判定加 PowerManager.isInteractive + 无任务时 watch timer 放宽到 10s，亮屏/来任务恢复。
3. **Kotlin 侧看门狗登记**（取舍）：事件循环外的卡死（native/GC/IO）——DSH 的答案是 ApplicationExitInfo（QCode 已有 exit-reasons.log W10d）+ tombstone；**不缺**，登记「loop-watch 管事件循环内、exit-reasons 管进程级、tombstone 管 native」三层分工。

**代价**：fix13 合并 10 分钟；P2-8 半天；登记 0.5 小时。

**优雅度**：★★★★★（**「社区答案最便宜」并列缺口 4**——数值改动 3 行、master 机已验证、erhai 树合并即可。pi-phone 出处核不出代码但思路是社区通用形态。唯一的诚实声明（事件循环内看门狗治不了循环外卡死）QCode 已经有 exit-reasons/tombstone 侧的配套）。

---

## 优先级排序

### 总览表

| 缺口 | 社区有现成答案？ | 答案出处 | QCode 落点 | 代价 | 评级 |
|---|---|---|---|---|---|
| **1** file-guard Node-only | **有（port 级）** | TANGZHUO guard.c 全家桶 + Landlock（GKI 6.12+） | tools/native/ + guard-rules.cjs + file-guard spawn 钩子 + sshd SetEnv | 2-3 天 | ★★★★★ |
| **2** hardline 启发式 | **有（随 1）+ 上游 AST** | guard.c exec_refusal（动作层）+ unbash AST | 随缺口 1 port；file-guard offendingPath 换 unbash | +0（随 1）/ 1-2 天 | ★★★★★ |
| **3** 凭据 cat 泄露 | **半有** | DSH env 注入先例 + Landlock READ_FILE + 上游 credential CONTRACT | hardline /proc 规则（半天）→ Landlock noRead（随 1）→ OV Keystore env 注入（1-2 天） | 0.5-3 天 | ★★★★ |
| **4** cgroup freezer 口径 | **有（文档级）** | AOSP freezer 文档 + 内存方案 M4 | ssh-bridge 注释归因修正 + 三台验证协议 | 1 天 | ★★★★★ |
| **5** LD_LIBRARY_PATH 丢 | **有（根因修复）** | TANGZHUO patch_runpath $ORIGIN | fetch-termux-tools.py 加 35 行函数 + sshd_config 生成自检 | 1-1.5 天 | ★★★★★ |
| **6** StrictModes no | **有（分析级）** | OpenSSH safe_path + Bionic grp_pwd（pw_dir=/data 截短） | 启动期 chmod 收口（1h）+ 真机翻 yes + 取舍文档 | 1 天 | ★★★★ |
| **7** ADB grantSelf | **有（已全采纳）** | LADB/Shizuku/adb-auto-enable 三先例（t4 已收敛） | 权限面文档 + 开关关闭连带 pm revoke + ColorOS 矩阵进 SKILL | 1 天 | ★★★★ |
| **8** RPC 水位版 | **已关闭** | 上游 conversationProjectionStore 1789 行（Kotlin 398 移植） | watch 项（随引擎重建核对） | 0 | ★★★★★ |
| **9** 崩溃归因/安全模式 | **有（细节级）** | DSH boot.js：crash-loop 触发/notices/「恰好一个」/failed 标记 | EngineController 熔断喂安全模式 + statusFile notices + 栈归因约束 | 1.5-2 天 | ★★★★ |
| **10** install -r 引擎不起 | **有（模式级）** | DSH：残留先杀再绑 + START_STICKY/ACTION_RESTORE + 三信号合一 | 「process is bad」不计熔断 + 无 statusFile 也扫残留 + device.sh force-stop | 1 天 | ★★★★ |
| **11** sshd 生命周期 | **半有** | DSH RestartPolicy 模式（壳层已复刻过一遍）+ OpenSSH -D 监管 | ssh-bridge 看门狗（unref timer + 退避 + 熔断）+ onTaskRemoved orphan 取舍 | 1 天 | ★★★★ |
| **12** python 桥 | **已关闭（QCode 反超）** | TANGZHUO 228 行是 QCode 236 行的子集（QCode 多两个根因修复） | 随缺口 1 加 NativeGuardPreload | +0.5 天 | ★★★★★ |
| **13** 垫片自检 | **有（登记纪律）** | fellow99 shims[] 收集式登记 + facts 端点 + jackwener upstreaming 栏 | android-env 收集式注记 + diag.mjs facts + SHIMS.md upstreaming 栏 | 1.5-2 天 | ★★★★ |
| **14** 范围/开关定死 | **无（三派全定死）** | 上游 permission broker per-call（fs adapter 未实现）/ TANGZHUO 启动期写 / DSH 不热生效 | 取舍登记 + 可选 guard-rules.json 热读（重启面缩到智能体池） | 0.5-1.5 天 | ★★★ |
| **15** MCP ×5 常驻 | **有（补丁级）** | TANGZHUO 0003（t1 实测 v4.2.0 干净）+ 上游 v4.1.2 MCP 共享进程开关 | 0003 进 patches/ + SHIMS.md 登记 + 共享开关 opt-in | 1-1.5 天 | ★★★★★ |
| **16** loop-watch 0.5s | **有（已验证数值）** | 内存方案 P2-6（master 机 fix13 已进）| 合 fix13 批次（3 行）+ 可选 P2-8 灭屏放宽 | 10 分钟-半天 | ★★★★★ |

### A 档 · 社区有现成答案，直接 adopt（按「代价 ÷ 收益」排）

1. **缺口 16 loop-watch**（10 分钟）——fix13 批次合并，master 机已真机验证。**全表最便宜**。
2. **缺口 4 freezer 口径**（1 天）——AOSP 文档把机制讲死（freezer 按 cgroup 冻 cached app、FGS 豁免、A14+ 冻了杀 TCP socket），两条口径兼容，缺的只是注释归因修正 + 三台验证协议。**纯文档 + 验证，零代码风险**。
3. **缺口 15 MCP 常驻**（1-1.5 天）——0003 现成补丁 + t1 实测干净 + 三常数环境变量可调 + 判定条件零改动；顺带 v4.1.2 的 MCP 共享进程开关。**消掉 22 进程家族的换页大户**（P0-1 基线：两个闲置 zcode-cli 各 148MB Swap）。
4. **缺口 5 LD_LIBRARY_PATH**（1-1.5 天）——patch_runpath $ORIGIN 根因修复（35 行，竖屏线真机出货，QCode fetch-build-tools.py 已有同类 ELF 手术）+ sshd_config 生成自检。**SetEnv 从承重墙变保险丝**。
5. **缺口 1+2 原生护栏 port**（2-3 天，A 档最大件）——guard.c/preload.c/run.c + guard-rules.cjs + withNativeGuard + NativeGuardPreload + build-native.sh（**NDK 27.2 构建机已在位**）+ 4 套测试。一次 port 消掉缺口 1（内核外硬墙：libc 门口 + exec 动作层 + seccomp 继承）、缺口 2 前三项（变量拼命令/嵌套深度/只管 shell）、缺口 12 的 Python 绕面；**QCode 特有加分：sshd_config SetEnv LD_PRELOAD 让 ssh 登录树也进护栏**（竖屏线没有的落点）。先 observe 模式真机跑一遍再 enforce（TANGZHUO 纪律）。
6. **缺口 6 StrictModes**（1 天）——启动期 chmod 收口（1h）+ 真机翻 yes 验证（/data/data 的 mode 格子）+ 取舍文档。Bionic pw_dir="/data" 的 walk 截短是社区送的隐藏礼物。
7. **缺口 10 install -r**（1 天）——「process is bad」不计熔断 + 无 statusFile 也扫残留（DSH 残留先杀再绑）+ device.sh force-stop 运维收口。
8. **缺口 11 sshd 看门狗**（1 天）——RestartPolicy 同款退避套到 sshd（壳层已复刻过一遍参数）+ onTaskRemoved orphan 取舍登记。
9. **缺口 9 崩溃归因四细节**（1.5-2 天）——crash-loop 触发（App 熔断喂安全模式）+ notices（升级清除可见）+ 栈归因「恰好一个」+ failed 标记。settleSafeMode 登记不抄（随包模块无卸载语义）。
10. **缺口 13 垫片纪律三件**（1.5-2 天）——shims[] 收集式登记 + diag.mjs facts 端点（capabilities 诚实标志）+ SHIMS.md upstreaming 栏。QCode 的构建期标记断言是社区没有的强项，补上运行期登记就是三派所长齐活。
11. **缺口 3 凭据**（0.5 天起步）——先 hardline 加 /proc/*/environ|smaps_rollup|mem + printenv/env 规则（半天，文本层）；Landlock noRead 随 A5 的 .so（+0.5 天）；OV Keystore env 注入（1-2 天，DSH 先例，结构性最优）。
12. **缺口 7 ADB 权限面**（1 天）——文档化 + 开关关闭连带 pm revoke（fellow99 C11 纪律）+ ColorOS/MIUI 写保护矩阵进 SKILL。配方已全采纳，剩纪律化。

### B 档 · 要自己写（社区只有思路/半答案）

- **缺口 3 的 Landlock noRead**：landlock.rst 的 READ_FILE 访问权 + GKI 6.12 实证给了「可行」，但「agent 进程启动时按 guard-rules.json 施加 Landlock 域 + 设备探测降级」的 .so 要自己写（~100 行 C，constructor 里 ruleset/restrict_self）。**等 P26/N5/AINOTE 里有一台升 Android 16 才生效**——先登记，设备到了再写。
- **缺口 14 的 guard-rules.json 热读**：三派全启动期定死，热读是 QCode 自己的增量（file-guard check() 读文件带 mtime 缓存，重启面从整引擎缩到智能体池）。**可选**——上游 filesystem permission adapter 长出来之前，这是唯一能把「换范围不重启」做优雅的路。
- **缺口 2 的 unbash AST 升级**：上游文档给了选型理由和 fallback 纪律（动态结构 → 保守），但「hardline 底线语义下的 fallback」（动态结构含危险关键词才拦 vs 全拦要审批）要自己定。unbash 6.0.6 纯 TS 0 依赖可 vendor。

### C 档 · 设计取舍不动（登记 + 文档）

- **缺口 7 本体**（grantSelf 自提权）：LADB/Shizuku/adb-auto-enable 三家先例证明是 no-root 同机 adb 的唯一形态——**不去掉，声明它**（权限面文档 + 可选 revoke 加固）。
- **缺口 8**（RPC 水位版）：已关闭，watch 上游投影协议演进即可。
- **缺口 12 本体**（python 桥）：已关闭（QCode 反超 TANGZHUO），重连走引擎重启路径是更优雅的解。
- **缺口 14 本体**（启动期定死）：社区三派同形态，不是 QCode 的债。
- **缺口 6 的「同 uid 能读 authorized_keys」**：单 uid 安卓上 StrictModes 语义本来就弱（防的是别的本地用户，安卓上不存在）——防线在 ssh 开关默认关 + 公钥认证。翻 yes 是卫生，不翻是取舍。
- **缺口 16 的「事件循环内看门狗治不了循环外」**：main.mjs 注释自己声明过；exit-reasons.log（W10d）+ tombstone 是进程级/native 级的配套——三层分工登记。
- **缺口 4 的 detached 归因**：「detached 防冻结」是桥注释的过度声明（真正防冻结的是 FGS；detached 管 pipe/退出连带）——注释修正后，「cgroup 迁移（要 root）」明确不做。

### D 档 · 中期（设备/上游到了再做）

- **Landlock 内核硬墙**（缺口 1/3 的终态）：GKI 6.12+（Android 16）设备 → guard.c 加 Landlock 段（或独立 .so）→ 内核层拦读/写/exec/网络（ABI v4 TCP）→ 静态链接程序也逃不出。**P26/N5/AINOTE 现状 5.15/6.6 都没有——等设备**。
- **上游 filesystem permission adapter**（缺口 1/14 的 seam 终态）：path-policy.ts 注释 + 00-tool-change-chain.md:1709 明写「后续统一收敛」——SHIMS.md 登记撤销条件，每次引擎重建复查（t2 §6.3 的 upstreaming 纪律）。
- **上游 unbash 权限语义下沉**（缺口 2）：v4.2.0 已有 bash-tool-ast-permission-semantics + bash-command-registry（生成物）——QCode 引擎重建到含这套的版本后，hardline 的 AST 升级可以消费上游的 registry 而不是自己 vendor unbash。
- **0003 与 parked 子代理的真机观察**（缺口 15 的尾巴）：t1 §4.3 风险 4——后台子代理 parked 等后台工作 vs 30 分钟整棵回收，判定条件没变但真机要看。

### 一句话总结

> **16 个缺口里，社区现成答案最厚的是「护栏线」（缺口 1/2/3/12：TANGZHUO 竖屏线 guard.c 全家桶真机出货 + NDK 构建机已在位 + QCode file-guard 是超集 + sshd SetEnv 是竖屏线没有的加分落点，一次 port 2-3 天消掉四个缺口）；最便宜的是「文档线」（缺口 4/16：AOSP freezer 文档讲死机制 + fix13 批次 3 行合并，合计 1 天）；最完整的是「已关闭线」（缺口 8/12：RPC 水位版 cherry-pick 完成 + python 桥 QCode 反超 TANGZHUO）；剩下的是「模式线」（缺口 9/10/11/13：DSH boot.js/RestartPolicy/fellow99 facts 的纪律细节，各 1-2 天）和「取舍线」（缺口 6/7/14：Bionic pw_dir 截短 / LADB 三先例 / 三派全启动期定死——登记文档，不动代码）。**

---

## 附 · 本轮调研的诚实声明

1. **TANGZHUO 竖屏线源码是 932ce9d（1.6.2 + 一个 docs commit）拉的**——guard.c 1255 行读的是文件头 + exec_refusal + judge + install_seccomp + constructor 五段全量，libc 包装表是 grep 全量（40+ 入口）；`tools/test-python-guard.py`（591 行）没逐行读（zcode_runner 审计钩子的测试，QCode 已有同源代码）。
2. **DSH-Android 拉的是 main（pushed 12-01，v0.3.11 时代）**——QCode fork 自方屏 1.5.2（12-07），hardline.js/boot.js 的改编基线一致；UPSTREAM.md 263 行读了目录没逐条读 22 个补丁。
3. **fellow99 拉的是 main**——bootstrap.js 的 shims[] 段（204-245）+ fs-link.js 全量 + facts README 全量；12 个 seam 插件没逐个拉（t2 §3.4 已有清单）。
4. **GKI config 只核了 gki_defconfig + android-base.config 两个 fragment**——设备最终 config 还叠 vendor fragment（P26/N5/AINOTE 三台的 /proc/config.gz 没核，报告里「GKI 6.12 才有 Landlock」是** common kernel 口径**，个别 OEM 可能提前/延后）。**真机验证项**：`zgrep LANDLOCK /proc/config.gz`。
5. **install -r 坑的根因链（缺口 10 ③）是推断**——基于 EngineController 的 W10 修复注释 + docs/04:1856 注记 + AMS force-stop 标志机制三方交叉，没有真机复现记录（「process is bad」不计熔断是针对性修复，不是确诊）。
6. **StrictModes 的 /data/data mode 格子（缺口 6 ③ 表）标了「待真机核」**——ColorOS/HyperOS 上 /data/data 是不是 0771（group-writable）没核，这是翻 yes 前唯一要真机确认的。
7. **pi-phone 的 loop-watch 代码没找到**（仓库树 56 文件 grep 0 命中）——QCode 注释「学 pi-phone」按「学思路」处理，不影响 adopt（数值改动是内存方案定的）。
8. **M4 里程碑的定义文档没找到**（内存方案/基线文档都只引用不定义）——按「内存方案的验证批次」处理，「M4 已验证不冻」与 AOSP freezer 机制自洽（FGS 豁免）。
9. **7890 代理只用于 source.android.com/googlesource/Bing**——GitHub（api/raw）直连就通；Bing 搜索质量差（区域redirect 出娱乐结果），Landlock/userns 的结论改用 **googlesource 的 GKI defconfig 逐分支实证**替代搜索引擎。
