# QCode 文件传输/互传 + 全功能缺口——全社区调研（2026-12-11）

> 任务：为缺口总表（`$ROOT/docs/06-工具链.md` 七节）里的 **11 项**（文件传输/互传 + 全功能）找优雅解法。
> 方法：本地源码逐文件读（QCode `$ROOT` + 涂鸦两线 + `upstream/ZCode`）+ GitHub API/raw 拉社区文件（TANGZHUO12/zcode-android@932ce9d、jackwener/DSH-Android@main、WSK-build/DSHBox@HEAD）+ Termux 软件源 Packages 索引实测 + QCode 构建产物 engine.zip 解剖。
> 标注：**【实证】**= 本次调研直接读到（文件原文 / 命令输出 / API 响应）；**【推测】**= 由实证推断。
> 项目根记 `$ROOT` = `/home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26/`。
> 只读调研，未改项目文件。

---

## 〇、一句话结论

**11 项缺口里 9 项社区有现成答案，而且最重的两项（缺口 3/4 真 git、缺口 6 一键交付）的答案都不在 ZCode 上游、在涂鸦竖屏线 1.6.2 和 DSH-Android 里。** 最大的意外收获：**涂鸦竖屏线补 git-remote-https 走了两条路——自编最小 git（build-git.py，NDK 27.2）+ 774 行 Node 手写 https 助手 + 90 行 ELF 启动器；但 QCode 根本不需要这两样**——QCode 已经带 Termux git 2.56.1（libzcode-git.so），Termux git 包的 `/libexec/git-core/git-remote-http` 就是一个 2.1MB 的 curl ELF，它的 7 个 DT_NEEDED（libcurl/libpcre2-8/libz/libiconv/libcrypto/libdl/libc）**全部已经在 QCode 的 jniLibs 里**（实测 226 个 .so 逐个核对），CA 证书链（CURL_CA_BUNDLE）也早就接好了——照 `SSH_RES` 的既有模式抽一个文件、建两个链接、设一个环境变量就完事（**代价比竖屏线低一个数量级**）。第二个意外收获：**缺口 7 的文件面板 git 状态和文件监听，引擎服务端早就带着**——QCode 构建产物 engine.zip 的 `server/entry-http.js` 里 grep 到 `file-watcher` + git 服务注册（上游 `createLocalServices` 统一注册 IFileWatcherService/createGitService），只是 QCode 的 Kotlin `Channels` 对象没列这两个频道、没人调——**接线的活，不是新建的活**。第三：缺口 6 的「一键交付」上游有约定（pdf/pptx/xlsx 插件 SKILL.md 的 `::zcode-file-citation{… purpose="output"}` HARD REQUIREMENT）、涂鸦竖屏线有现成实现（Artifacts.kt 159 行 + FileActions.kt 125 行，FileProvider + ACTION_SEND + 存下载），QCode 移植即可，**引擎侧零新增**。真正要自己写的只有缺口 5（文件传输 MCP 工具——DSH 的 FileTools 是蓝本但 QCode 需求是子集）和缺口 9（OCR——DSH 的 ScreenOcr.kt 是 ML Kit 现成模板，但接进 QCode 的桥/模块是新活）。

---

## 一、缺口 1 · sftp 修复无测试 + sshd 技能文档滞后

### 缺口

【实证：`$ROOT/engine/ssh-bridge.mjs:16-20,144-151` + `tools/test-ssh-bridge.mjs`（158 行）+ `engine/skills/sshd/SKILL.md:93-94`】

- 2026-12-11 修好：sshd_config 运行时生成时把 `Subsystem sftp`（模板写死 Termux 前缀路径 `/data/data/com.termux/files/usr/libexec/sftp-server`，机器上不存在）改写到 `nativeDir/libzcode-sftp-server.so`——和 sshd-session/sshd-auth 用 SshdSessionPath/SshdAuthPath 覆盖到 nativeDir 同一套办法。不修的话 scp/sftp 进设备 "Connection closed"。
- **测试覆盖**：test-ssh-bridge.mjs 三个用例（假 sshd 能起来 / 起不来 5s 超时 + stderr 进日志 / 开关关着），**grep sftp = 0 命中**——修复无回归用例。
- **文档滞后**：sshd SKILL.md「已知局限」仍写「sftp 子系统写死 Termux 路径，没装 Termux 时 sftp 不可用」（技能文件 12-08 vs 桥 12-11）。模型按技能文档判断会误判。

### 社区解法

**这项没有社区问题——是 QCode 自己的工程尾巴**（修复是 QCode 原创，sshd 桥是 QCode 独有）。社区参照只有两处「测试怎么写」的先例：

1. **QCode 自己的 test-ssh-bridge 假 sshd 模式**【实证】：测试用 `makeFakeEngine(root, {sshdScript})` 造假引擎目录（files/bin/sshd 是 shell 脚本 + nativeDir 放 libzcode-*.so 占位文件），起真 startSshBridge，然后**读 `files/run/sshd_config` 断言内容**（`assert.match(generated, /SetEnv LD_LIBRARY_PATH=/)`）。sftp 用例就是同一个模式加一条断言：`assert.match(generated, /^Subsystem\tsftp\t.+libzcode-sftp-server\.so$/m)` + `assert.ok(existsSync(join(fake.nativeDir, "libzcode-sftp-server.so")))`。**配置生成级测试，不需要真 sshd、不需要真 sftp 客户端**——正好覆盖「下次改 sshd_config 生成可能再坏」这个回归面。
2. **协议级测试（设备层）**：真机 `sftp -P 8022 u0_aNNN@… ` 传一个文件再拉回来——这是缺口 10 的拉取脚本顺带覆盖的（tools/pull.sh 的冒烟动作）。

### QCode adopt 落点

| 文件 | 改动 |
|---|---|
| `$ROOT/tools/test-ssh-bridge.mjs` | 用例 1 里加 sftp 断言（生成的 sshd_config 含 `Subsystem sftp <nativeDir>/libzcode-sftp-server.so`；makeFakeEngine 的 nativeDir 补一个 libzcode-sftp-server.so 占位文件）——约 10 行 |
| `$ROOT/engine/skills/sshd/SKILL.md` | 「已知局限」第二条改成「sftp 可用（2026-12-11 修：Subsystem sftp 运行时改写到 nativeDir/libzcode-sftp-server.so）」+ 补一段 scp/sftp 用法（`scp -P 8022 …`、`sftp -P 8022 …`）——约 8 行 |

### 代价

**半小时**（缺口总表原话「test-ssh-bridge 加 sftp 用例 + SKILL.md 改『sftp 可用』——半小时」，本次实证成立）。

### 优雅度：★★★★★

零新依赖、零架构改动，纯回归用例 + 文档对齐。唯一注意：SKILL.md 改完跑 `node tools/test-builtin-skills.cjs`（技能名单守卫）。

---

## 二、缺口 2 · 无 rsync / 增量传输

### 缺口

【实证：`android/prebuilts/termux-tools/termux-links.json` 228 链接 0 rsync；`tools/fetch-termux-tools.py:80-94` COMMANDS 约 37 包无 rsync；`research-filetransfer-efficiency.md` A.3】大文件重复传输只能全量（ssh 管道 151MB 11-24s / adb install 23-34s）。

### 社区解法

**Termux 软件源里有 rsync 包，现成的**【实证：packages.termux.dev/apt/termux-main Packages 索引 + 本地缓存 Packages.gz 双核】：

| 包 | 版本 | deb Size | Installed-Size | Depends |
|---|---|---|---|---|
| **rsync** | **3.5.2** | 307,496 B | **656 KB** | libiconv, libidn2, liblz4, libpopt, openssh \| dropbear, openssl, openssl-tool, xxhash, zlib, zstd |
| librsync | 2.3.4 | 27,276 B | 136 KB | libbz2（rsync 的 delta 算法库，依赖链自动带） |

**依赖链核对（QCode jniLibs 实测 226 个 .so）**：

| rsync 依赖 | QCode 现状 |
|---|---|
| libiconv | ✅ libiconv.so 在 |
| libidn2 | ✅ libidn2.so 在 |
| liblz4 | ✅ liblz4.so 在（缓存里也有 liblz4_1.11.1） |
| zlib | ✅ 系统自带（SYSTEM_LIBS 含 libz.so） |
| zstd | ✅ libzstd.so 在 |
| openssl | ✅ libcrypto.so/libssl.so 在（RENAME 链） |
| openssh（remote shell） | ✅ ssh/scp 客户端在 |
| **libpopt** | ❌ 新（136 KB） |
| **xxhash** | ❌ 新（420 KB） |
| **openssl-tool** | ❌ 新（972 KB，rsync 的随机数源） |

**净新增约 2.2MB**（三个小包 + rsync 本体 656KB）。fetch-termux-tools.py 的 `write_lock` 会沿 Depends 自动追依赖链（`:222-237`），build() 第 2 步自动抽库 + 第 4.5 步自动改带版本号的名字 + 第 6 步自动核对——**加一个包名的全链路自动化已经在了**。

**rsync 的用法前提**【实证：rsync 包描述 + 协议常识】：`rsync -e ssh` 要求**两端都有 rsync**。电脑→手机：电脑推（电脑有 rsync，手机收也要 rsync 二进制）✅ 加包解决；手机→电脑：手机推（手机有 rsync，电脑有）✅。本地目录同步（agent 工作区 ↔ Download/）不需要 ssh，直接 rsync ✅。**这正好补上缺口 10 的拉方向**（rsync 拉日志/数据库只传增量）。

### 有没有更优雅的（QCode 自己的条件）

替代方案（不上 rsync 也能增量）【实证：research A.3 已列】：
- `tar czf - dir | ssh host 'tar xzf -'`——流式但**每次全量**（无 delta）；
- git（仓库级增量）——只管仓库；
- **rsync 是唯一真 delta 算法**（rollsum + 块级比对）。2.2MB 的代价换「151MB 重复传输从全量变增量」，值。

注意 rsync 在 Android 上的一个坑【推测，需真机验证】：rsync 的 `--inplace`/临时文件 rename 在 App 私有目录没问题；写共享存储（Download/）要 allFiles 权限——和缺口 6 的 saveToDownloads 同一个权限面（readSystemGrants）。

### QCode adopt 落点

| 文件 | 改动 |
|---|---|
| `$ROOT/tools/fetch-termux-tools.py` | COMMANDS 加 `"rsync"`（依赖链自动追：libpopt/xxhash/openssl-tool/librsync）；跑 `--update-lock` 重写锁文件 |
| `android/prebuilts/termux-tools/termux.lock.json` + `termux-links.json` + `SOURCES.txt` | 自动生成 |
| `android/app/src/main/assets/termux-links.json` | build() 自动同步（rsync 链接） |
| Kotlin 侧 | **零改动**（EngineInstaller.linkTermuxTools 读 assets + 白名单 purge——rsync 是 termux-links.json 里的命令名，自动进白名单【实证：EngineInstaller.kt:137 清单校验注释】） |
| `$ROOT/engine/skills/android-cli/SKILL.md` | 228 工具清单补 rsync（+ 一句「重复传输用 rsync -e ssh --partial --progress」） |

### 代价

**半天**（缺口总表原话「fetch-termux-tools COMMANDS 加 rsync 包——半天」，本次实证成立：一个包名 + 重跑脚本 + 真机 diag.flag 探针验一个命令）。

### 优雅度：★★★★★

Termux 包现成、依赖链全自动、Kotlin 零改动、2.2MB 代价。唯一要真机验的是 rsync 二进制在 App uid 下跑通（和其余 228 个命令同一套验证流程）。

---

## 三、缺口 3 · 真 git 缺 git-remote-https

### 缺口

【实证：`engine/skills/git/SKILL.md:73-82`（体检记录：「HTTPS 远端助手 git-remote-https 缺失（在 Termux git 包的 /libexec/git-core/ 里，打包时只取了 /bin/*）」；`git push/pull/ls-remote` 报 `remote helper 'https' aborted session`）；`tools/fetch-termux-tools.py:240-395`（build() 第 1 步只抽 `/bin/*` ELF）】真 git 2.56.1 只本地（init/add/commit/log/diff/status），推拉全走 isomorphic-git。

### 社区解法（三条路，QCode 条件下第一条最优）

**路 (a) · Termux git 包自己的 git-remote-http ELF——QCode 现成的【实证，本次新挖】**

把 Termux git 包（`~/.zcode-p26/termux-tools-cache/git_2.56.1-1_aarch64.deb`）拆开看 `/libexec/git-core/`：

```
F  git-remote-http      2,110,904 B   ← 真 ELF（git 的 http 远端助手，链 libcurl）
L  git-remote-https     → git-remote-http   ← 符号链接（同一个二进制，名字定协议）
L  git-remote-ftp/ftps  → git-remote-http
F  git-submodule            10,524 B   ← shell 脚本
F  git-sh-setup / git-sh-i18n           ← shell 脚本
L  git-<其余一百多个命令>   → ../../bin/git   ← multi-call 符号链接
F  git-daemon / git-http-backend / git-http-fetch / git-http-push / git-imap-send / git-sh-i18n--envsubst  ← 各 ~2MB ELF（服务端/邮件，用不上）
```

**git-remote-http 的 DT_NEEDED 实测**（ELF .dynamic 段解析）：`libcurl.so, libdl.so, libpcre2-8.so, libz.so.1, libiconv.so, libcrypto.so.3, libc.so`——**逐个核对 QCode jniLibs**：libcurl.so ✅、libpcre2-8.so ✅、libiconv.so ✅、libcrypto.so ✅（.so.3 已被 4.5 步改名）、libz.so/libdl.so/libc.so ✅（系统库，SYSTEM_LIBS）。**七个依赖零新增**。

**为什么 QCode 走这条路比竖屏线便宜一个数量级**——build-git.py 头注释给了竖屏线不用 Termux git 的理由【实证：`/tmp/tuya/tools_build-git.py:17-23`】：

> 「Termux 的 git 写死依赖 libcurl、openssl、pcre2、libiconv 这一组，压缩后一共约 6.5 MB；其中 openssl 就占 2.7 MB。我们只要 git 本身：https 交给 App 自带的 Node，不编 curl 和 openssl……这样 git 压缩后约 1.75 MB，只依赖系统自带的 libz 和 libc。」

**这个「6.5MB 代价」对竖屏线成立、对 QCode 不成立**——竖屏线是为了省体积自编 git；**QCode 的 curl 包 + openssl 依赖链早就在 jniLibs 里了**（libzcode-curl.so、libcrypto.so、libssl.so、libpcre2-8.so 全在，2026-12-07 装机时查明的那批 RENAME/PATCHES 就是为它们加的）。git-remote-http 抽进来是**纯增量 2.1MB，零新库**。CA 证书也不用管：QCode 的 CaBundle（AndroidCAStore 导出 PEM）→ `CURL_CA_BUNDLE` 环境变量早就接上了【实证：缺口总表五节 CA/代理 + git-remote-https.mjs 头注释反证「https 走 Node 用 Node 的证书」——Termux 路线走 curl，CURL_CA_BUNDLE 即生效】。代理跟环境变量走（curl 认 http_proxy/https_proxy）。

**摆法（照 SSH_RES 的既有模式）**【实证：fetch-termux-tools.py:63-68 SSH_RES + build_ssh_resources():525-560】：

```python
# git 的远端助手 ELF → jniLibs（libzcode-* 改名，W^X 合规）——和 sshd-session 同一套办法。
GIT_RES = [
    ("git", "/libexec/git-core/git-remote-http", "libzcode-git-remote-http.so"),
]
```

链接：termux-links.json 加 `git-remote-https → libzcode-git-remote-http.so` + `git-remote-http → libzcode-git-remote-http.so`（EngineInstaller.linkTermuxTools 自动建，git 按「自己被叫什么名字」办事——和 files/bin/git 指向 libzcode-git.so 同一原理）。EngineEnv 加 `GIT_EXEC_PATH = files/bin`（照竖屏线 EngineEnv.kt:122；其实 PATH 首位就是 files/bin，git 的 locate_helper 先查 GIT_EXEC_PATH 再查 PATH，两条都通）。

**W^X 合规**【实证：gitremote.c 头注释 + fetch-termux-tools.py:50-57 注释】：git-remote-http 是 ELF 不是脚本 → 落 nativeLibraryDir（apk_data_file 标签，可执行）→ files/bin 符号链接指过去 → execvp 跟随符号链接执行 nativeDir 里的 ELF——**和 sshd-session 完全同一条已验证的路**（2026-12-07 阶段 1 重构就是这么从 engine/ssh/libexec/ 挪进 jniLibs 的）。

**git-remote-https 入口脚本不需要**——竖屏线要 git-remote-https.mjs + gitremote.c ELF 启动器，是因为他们的 git 是自编最小版（没 curl，https 得靠 Node 走）+ 安卓不让 execve `#!` 脚本。**QCode 的 git-remote-http 本身就是 ELF**，直接链就行，启动器/Node 助手全省。

**路 (b) · 竖屏线 1.6.2 全套（TANGZHUO12/zcode-android@932ce9d）**【实证：tree 932ce9d + 逐文件拉读】：

- `tools/build-git.py`（336 行，NDK 27.2.12479018，API 29）：下 git 2.56.1 源码（kernel.org sha256sums.asc 核对）→ 打补丁（run-command.c 的 pthread_setcancelstate——安卓 libc 没有线程取消，和 Termux 同一个补丁）→ 编 libzcgit.so + 三个自带脚本（解释器行换 /system/bin/sh）+ templates/ + SOURCES.txt。`--check` 只核对不重编。
- `engine/git-core/`（30 文件）：git-remote-http、git-remote-https（入口脚本）、**git-remote-https.mjs（774 行，手写——App 自带 Node 走 git 智能 HTTP 协议**：pkt-line 分包、info/refs 列引用、v2/v0 协议、credential fill 问凭据、证书不许关、只支持智能 HTTP、跟踪 ZCODE_GIT_HELPER_TRACE、地址匿名化不带令牌）、git-sh-i18n、git-sh-setup（358）、git-submodule（671）、no-hooks/README、templates/。
- `tools/native/gitremote.c`（90 行）+ zcgitremote.fp：**ELF 启动器**——「安卓不允许 App 直接 execve 一个『以 #! 开头的脚本』——不管解释器写 /system/bin/sh 还是 App 自带的 bash，都报 bad interpreter: Permission denied（2026-12-10 在小米上实测）。而 git 找 git-remote-https / git-submodule 这些名字时是直接执行它们的，所以这些名字不能是脚本，必须是安装库目录里的 ELF」。按 argv[0] 分流：git-remote-* → `node --use-env-proxy <engineDir>/git-core/git-remote-https.mjs`；其它 → `bash <engineDir>/git-core/<名字>`。路径全从环境变量拿（ZCODE_NODE_BIN/ZCODE_ENGINE_DIR/ZCODE_BASH——**QCode 的 EngineEnv.kt:70,85 已经设了前两个**【实证】）。
- `engine/git-tools.mjs`（258 行）：prepareGitTools() 启动准备 + 升级迁移（见缺口 4）。
- 测试：test-git-https.cjs（362）+ test-git-tools.cjs（320）+ test-fixtures/smart-http-server.cjs（79）。
- 能力边界：「clone/commit/push/pull/branch/merge/rebase/stash/submodule/tag 都能用，脚本里也能用；只支持 https 仓库（不带 ssh）、不带 git-lfs」。

**路 (c) · 混合**：路 (a) 的 ELF 解决 https，路 (b) 的 git-submodule 脚本 + 启动器解决 submodule（脚本在数据目录 execve 被拒，必须 ELF 启动器转交 bash）。**QCode 若只做路 (a)，submodule 暂缺**（isogit 也没有，不算倒退）；要做 submodule 再补 gitremote.c（90 行 + NDK）或——更省——**把 git-submodule 脚本也抽进 engine/git-core/ + 链接 files/bin/git-submodule → 启动器**。注意 QCode 没有 NDK 构建基建（tools/ 里只有 fetch-build-tools.py 下载 aapt2/javac/d8，无 build-native.sh【实证：tools/ 目录列表】），补启动器要带 NDK 或找预编译。

### QCode adopt 落点（路 a 为主）

| 文件 | 改动 |
|---|---|
| `$ROOT/tools/fetch-termux-tools.py` | 加 `GIT_RES`（仿 SSH_RES）+ build_git_resources()（或直接复用 build_ssh_resources 的抽 ELF 逻辑——两段代码 90% 相同）；git-submodule/git-sh-setup/git-sh-i18n 脚本 → engine/git-core/（仿 SSH_CFG 数据文件模式，0644 不需执行位——但被 bash 读的话执行位无所谓） |
| `android/prebuilts/termux-tools/termux-links.json` + assets 副本 | git-remote-https/git-remote-http 两个链接（build() 第 7 步写 LINKS + ASSETS_LINKS，手动补条目或让 GIT_RES 也进 links） |
| `android/.../engine/EngineEnv.kt` | `vars["GIT_EXEC_PATH"] = binDir`（照竖屏线 :122）；ZCODE_NODE_BIN/ZCODE_ENGINE_DIR 已有（:70,85）不用动 |
| `android/.../engine/EngineInstaller.kt` | linkTermuxTools 自动建链接（零改动）；白名单校验自动过（链接名在 termux-links.json） |
| 真机验证 | `git clone https://github.com/…` + `git ls-remote` + diag.flag 探针；CURL_CA_BUNDLE 已接（CaBundle） |

### 代价

**路 (a)：1 天**（fetch 脚本 ~40 行 + EngineEnv 1 行 + 真机验证 clone/push/pull/ls-remote 四条 + 证书/代理冒烟）。**路 (a)+(c) submodule：+1-2 天**（gitremote.c 移植 + NDK 或预编译 + test）。**路 (b) 全套：2-3 天**（build-git.py 336 行 + NDK 27.2 下载 + git-core/ 30 文件 + git-tools.mjs 258 行 + 两个测试文件——竖屏线已把答案写好，是「移植」不是「发明」，但 QCode 用不上它的省体积动机）。

### 优雅度

- 路 (a)：**★★★★★**——Termux 包现成 ELF、依赖零新增、SSH_RES 模式现成、CA/代理已接、W^X 已验证（sshd 同路）。**比社区（竖屏线）更优雅**：竖屏线的 774 行 Node 助手 + 90 行启动器 + 336 行构建脚本，本质是「没有 curl 的自编 git」的补偿；QCode 有 curl，补偿不需要。
- 路 (b)：★★★☆☆——模板完整但动机不匹配（QCode 不缺那 6.5MB）。唯一价值：git-remote-https.mjs 的**护栏纪律**（令牌只在内存、报错匿名化、不写磁盘、trace 不带令牌）值得路 (a) 借鉴——不过 Termux 的 git-remote-http 是 git 官方代码，同样的纪律本来就在（credential fill 走 ~/.git-credentials，令牌不进参数）。
- 路 (c)：★★★★☆——submodule 补齐时再上。

---

## 四、缺口 4 · isogit 能力边界

### 缺口

【实证：`engine/git/index.mjs`（47KB）+ `engine/skills/git/SKILL.md`「这里没有的」+ `research-filetransfer-efficiency.md` B.2】九个 git_* MCP 工具（isomorphic-git 纯 JS bundle，vendor 644KB）：无 rebase/submodule/hooks/stash/tag/cherry-pick/SSH 远端；远端只 HTTPS + 本地目录；大仓库慢；GitHub git 端点部分网络连不上（Gitee 可以）。git_push 是唯一不免确认的工具。

### 社区解法

**竖屏线 1.6.2 整个退役了 isogit**【实证：t5 §3.4 + commit 5648554（105 文件，+6,529/−23,105）】：

- 删 `engine/vendor/isomorphic-git/`（bundle 18,341 行 + LICENSES 1,311 + SOURCES 53）+ 删 `engine/git/`（diff.mjs 166 / index.mjs 886 / register.mjs 49 / server.mjs 72）+ 删 patches/0002 + 删 build-isogit-bundle.mjs + 删 test-git.mjs（386）/test-git-snapshot.mjs（99）。
- 换上真 git 后**模型直接用 Bash 跑 `git …`**——rebase/stash/tag/cherry-pick/submodule/worktree 全有了（git 本体能力）。
- **`engine/git-tools.mjs`（258 行）prepareGitTools()** 管四件迁移（引擎启动时、服务端起来之前调一次，见 main.mjs）【实证：逐行读】：
  1. **清旧 MCP 登记**：`~/.zcode/cli/config.json` 的 `mcp.servers.zcode_git` + 免确认项 `mcp__zcode_git__*` 每启动都删（已经没有了就什么都不写）——「这条登记是 App 自己的一部分（每版启动时都会重写的），不是用户数据，直接删；别的内容一个不动」。
  2. **令牌迁移**：`~/.zcode/git-credentials.json`（旧格式 `{host: {username, password}}`）→ `~/.git-credentials`（credential.helper=store，一行一个 `https://用户:令牌@主机`）。**不丢是底线**：先写新文件 → 读回核对 → 才删旧文件；旧文件有一条迁不过去就一条都不迁、原样不动；GitHub 补 x-access-token / Gitee 补 oauth2 惯例。
  3. **默认配置五项**（用户设过不动）：init.defaultBranch=main、core.quotepath=false、credential.helper=store、**user.name/user.email**（安卓没有系统用户信息，不配所有提交都失败；2026-12-10 小米实测没配身份时 clone 写 HEAD 引用日志会段错误）。
  4. **core.hooksPath 指到空目录**（git-core/no-hooks）——钩子默认不跑：「项目里的钩子要用户信任之后才执行（workspace-hook-trust-evaluation.ts 的 pending_trust 不放行），而 git 的钩子是 git 自己 execve 的，护栏的命令文本检查看不到内容」。要用的仓库自己 `git config core.hooksPath .git/hooks`。
- **git SKILL.md 重写**（108 行，+86/−44）【实证：拉读】：真 git 常用命令表（init/status/diff/add/commit/log/branch/switch/merge/rebase/stash/tag/submodule/worktree/restore/reset）、远端只 https（`unable to find remote helper for 'ssh'`）、令牌两种写法、**推送前让用户确认（提示词级）**、钩子默认不跑、护栏和边界如实说（没有 ssh/git-lfs/git-svn/git-p4/`git grep -P`/git daemon/unix socket）、出错了怎么看表（9 行现象→怎么做）、和 pnpm `git+https://` 依赖/子模块/artifacts .gitignore 的配合。
- **EngineEnv.kt:116-125**【实证：拉读】：GIT_EXEC_PATH=files/bin（git 找远端助手和 git-子命令的地方，那几个名字是 ELF 启动器）、GIT_TEMPLATE_DIR=engine/git-core/templates、ZCODE_BASH=files/bin/bash（启动器转交用）。「证书不用给：https 走 Node，用的是 Node 自己的证书。」

**DSH-Android 对照**【实证：ENGINE-CONTRACT.md §4】：DSH 的 shell 工具走 `/system/bin/sh`、git 类操作靠引擎内 node——DSH 没有真 git 问题（它的 FileTools/ScreenTools 是 App 侧能力桥，git 是桌面引擎的事）。**这条线上 QCode 的参照系就是竖屏线，不是 DSH**。

### QCode 的取舍（比竖屏线多一个选项）

竖屏线退役 isogit 是因为「两个 git 并存 confuse 模型 + 自编 git 已全能」。**QCode 缺口 3 修好后真 git 同样全能**，但 QCode 多一个保留理由：**git_push 的免确认 seam**——isogit MCP 的 git_push 不在 allowedTools 里，ZCode 审批是**强制的**；真 git 走 Bash 后 push 确认只剩提示词级（竖屏线 SKILL.md「推送前让用户确认」）+ hardline 不管 push。**三个选项**：

- **(i) 竖屏线式退役**：prepareGitTools 四件迁移照抄 + SKILL.md 重写照抄 + 删 vendor/isomorphic-git（engine.zip −644KB + 九个工具前缀消失）。push 确认靠提示词。**最省、和竖屏线对齐**（壳层同步时少一个分叉点）。
- **(ii) 九个 git_* 工具改薄壳真 git**：tools 登记不变（mcp__zcode_git__* 免确认清单不动、git_push 审批 seam 保留），index.mjs 的 isogit 调用换成 spawn git 子命令。**保 UX 但要写 9 个映射 + 测试**（~2 天）。
- **(iii) 并存**：isogit MCP 留着（HTTPS/本地目录远端），真 git 补 ssh 远端/高级操作。**最不用动**，但模型面对两套 git（竖屏线退役的理由成立）。

**SSH 远端的彩蛋**【推测，需真机验证】：git 的 ssh 传输（`git@github.com:…`）是**内建**的（connect.c 直接 execvp `ssh`），不需要远端助手——QCode 的 files/bin 里有 Termux ssh 客户端（228 链接含 ssh/scp/sftp 全家）！所以缺口 3 修好后，真 git 的 SSH 远端**可能直接就能用**（要 files/home/.ssh/ 里有客户端密钥 + known_hosts）。竖屏线 SKILL.md 说「没有 ssh」是**他们自编最小 git 的边界**（build-git.py 没带 ssh 传输或 PATH 里没 ssh）——QCode 有 Termux ssh，边界可能更宽。真机验一把 `git clone git@github.com:user/repo.git` 就知道。

### QCode adopt 落点

| 文件 | 改动（选项 i 为主） |
|---|---|
| `$ROOT/engine/git-tools.mjs`（新，照竖屏线 258 行移植） | prepareGitTools()：清 zcode_git MCP 登记（QCode 的 register.mjs 写的就是这条，名字同）+ 令牌迁移（QCode 旧文件同名 `~/.zcode/git-credentials.json`【实证：file-guard protectedFiles 列表】）+ 默认配置（user.name 改「Q-zcode」系）+ hooksPath 空目录 |
| `$ROOT/engine/main.mjs` | 启动序列调 prepareGitTools()（服务端起来之前） |
| `$ROOT/engine/modules/git/` | 退役（删目录）或保留改薄壳（选项 ii）；EngineModules.kt 清单 + build-engine 交叉校验同步 |
| `$ROOT/engine/git/`（index/diff/register/server.mjs）+ `engine/vendor/isomorphic-git/` + `tools/build-isogit-bundle.mjs` + `tools/isogit-bundle/` + `tools/test-git.mjs` | 删除（选项 i）|
| `$ROOT/engine/skills/git/SKILL.md` | 照竖屏线 108 行重写（QCode 化：署名/边界表加「ssh 远端待验证」） |
| `EngineEnv.kt` | GIT_EXEC_PATH=files/bin（缺口 3 已加）；ZCODE_GIT_BUNDLE 注释更新（S2 已退役 12-10，bundle 只剩 MCP 用——选项 i 后整个删） |
| 测试 | 照竖屏线 test-git-tools.cjs（320 行）移植；真机 clone/push/pull/ls-remote + SSH 远端彩蛋验证 |

### 代价

**选项 (i)：2-3 天**（缺口总表原话「fetch-termux-tools 抽 git-core 的 remote-https helper + git MCP 迁真 git——2-3 天」；含缺口 3 的路 a 则增量 ~1.5 天——git-tools.mjs 移植 + SKILL 重写 + 真机验证 + 删除 isogit 全家）。**选项 (ii)：+1 天**（九个工具薄壳映射）。**选项 (iii)：+0**（只修缺口 3）。

### 优雅度

- (i) 退役：**★★★★★**——竖屏线在真机上打磨过（三天七版里 1.6.2 专门做这个），模板逐行可抄；−644KB bundle、−23,105 行口径、九个工具前缀让位给一个 `git` 命令（模型最熟）。扣分项：push 确认从强制变提示词（可接受——hardline 本来也管不住刻意，ZCode 审批对 Bash 命令也有一层）。
- (ii) 薄壳：**★★★★☆**——保审批 seam 最优雅，但要写映射 + 测试，且「git_* 工具 vs git 命令」两套并存于 SKILL（模型要学什么时候用哪个——恰恰是 documents 模块「刻意只加一个工具」哲学想避的）。
- (iii) 并存：**★★★☆☆**——最省但漂移（竖屏线退役理由原样成立）。

---

## 五、缺口 5 · 引擎侧无文件传输 MCP 工具

### 缺口

【实证：`research-filetransfer-efficiency.md` A.1#5 + D.2#1（grep transfer/文件传输 = 0 命中）】模型传文件只能 Bash（curl/wget/scp/ssh 客户端）或 read_document。没有「把电脑的文件拉进来/推出去」的一等工具，也没有「agent 把文件交到用户手里」的工具。

### 社区解法

**DSH-Android 的 FileTools + CapabilityHub + ENGINE-CONTRACT §3——最完整的蓝本**【实证：jackwener/DSH-Android@main 逐文件拉读】：

- **`core/capability/tools/FileTools.kt`（514 行）**：十个工具——`file_search`（递归找，Risk.read）、`file_list`、`file_read`（文本/图片/文档分派，DocText 兜底）、`file_stat`（目录大小会算）、`file_write`（建/覆盖/追加）、`file_mkdir`、`file_move`（copy=true 可选）、`file_delete`（**Risk.dangerous**）、`archive_create`（zip）、`archive_extract`。共享存储（All files access）+ Android/data|obb 走 Shizuku shell user（PrivateStorage/ShellFiles，同限额同风险级）。
- **`CapabilityHub.kt`（334 行）**：设备能力的**唯一闸门**——列启用的工具 + 执行调用（group/会话模式/无人值守白名单/锁状态四道检查之后）。`allTools` = 11 个 ToolSet flatMap。**描述静态化纪律**：「live state（Shizuku 起落、权限）经常变，每次描述变化都重列工具、重计费缓存提示词」——可用性在调用的结果/错误里报（`path=…`、`shizuku_unavailable`、`permission_missing`），不在描述里。
- **`docs/ENGINE-CONTRACT.md` §3（capability channel，socketpair AF_UNIX，JSON-RPC 2.0 双向）**【实证：630 行文档拉读】：
  - `capability/list {}` → `{tools: ToolDescriptor[]}`；`capability/invoke {sessionId, callId, tool, args, timeoutMs?}` → `ToolResult`（content = text/image 块数组，image 是 base64）。
  - **ToolDescriptor**：`{name, group, description, inputSchema, risk: "read"|"write"|"sensitive"|"dangerous", needsUnlock, timeoutMs}`。**risk → 审批映射**：read 直跑；write/sensitive/dangerous 走 `tools/pre-execute` 瀑布 → ctx.approval → 用户点。
  - **§3.1 超时/取消纪律（六条）**：一工具一预算（descriptor.timeoutMs 是唯一事实源，插件登记 +15s、桥请求 +10s）；App 先答（hub 用 timeoutMs−5s 跑，等用户解锁/权限卡/接管卡都是可取消挂起，到点回 `waiting_for_user` 或 `timeout`）；动作前复查（ensureCallActive，取消了的调用绝不在两小时后解锁时点出过期坐标）；引擎取消（超时/轮中止发 `capability/cancel`）；引擎丢失（teardown 全取消）；Rule 步骤同预算。
  - **`js/packages/plugin-device/index.js`（331 行）**：dsh 侧——socketpair 开 net.Socket、capability/list 注册成 dsh 工具（raw JSON Schema）、capability/changed 换工具集、图片结果存附件库回 dsh image 块、budget/update 经 androidBridge 服务重发布。
- **`DocText.kt`（82 行）**：file_read 读不了纯文本时的文档抽取——PDF 走 **pdfbox-android**（PDFTextStripper，sortByPosition，分页参数，加密检测「password-protected」人话报错），docx/xlsx/pptx 走 ZipFile + XML 正则（sharedStrings 解析、公式取末值）。**扫描件 PDF 的提示**：「no text layer (a scanned PDF); use screen tools on a viewer or ask the user」——DSH 也没有文档 OCR（它的 OCR 是屏幕的）。
- **`Images.kt`（37 行）**：图片给模型前统一压——最长边 ≤1280px、恒 JPEG q80（media type 永远是 image/jpeg）、ImageDecoder 子采样解码（相机大照片不爆内存）、EXIF 摆正。

**ZCode 上游对照**【实证：apps/zcode-cli/packages/core/src/tool/handlers/ 目录列表】：上游内建文件工具是 `read.ts/write.ts/edit.ts/glob.ts/grep.ts/bash.ts/webfetch.ts/websearch.ts/node-repl.ts/read-image.ts/read-pdf.ts/read-video.ts/read-text.ts/apply-patch.ts`——**Read/Write/Edit 就是「文件传输工具」的上游形态**（QCode 的 agent 已经有，护栏包底下的 node:fs）。上游**没有**专门的 transfer/share 工具；agent→用户靠引用约定（缺口 6）+ 附件事务（用户→agent）。**上游的 file 频道**（packages/services：readdir/readTextFile/readMediaPreview/file-watcher/git）是 **UI 侧**的文件访问，不是模型侧。

**DSHBox 对照**【实证：WSK-build/DSHBox@HEAD 拉读】：DSHBox 是 proot 容器壳——guest 里的引擎看不到宿主文件，所以 App 侧做了 `WorkspaceTransferRunner.kt`（428 行，沙箱↔工作区传输）+ `ShareArea.kt`（144 行，`/storage/emulated/0/DSHBox` 公共共享区，所有应用与电脑可见，guest 侧 PRoot 绑定 /root/share/DSHBox）+ `InboundShare.kt`（121 行，系统分享进来）。**QCode 没有容器边界**（引擎直接跑在 App 进程树里，node:fs 直接读工作区）——DSHBox 的传输问题 QCode 天然没有，**QCode 缺的是反方向**（agent→用户交付，缺口 6）。

### QCode 能不能 adopt / 落点

**QCode 的通道已经有一半**：browser-bridge 就是「MCP stdio → 回环 socket → Kotlin 界面进程」的能力桥（tool 名分派，BrowserSession.execute 的 when 分支【实证：BrowserSession.kt:107-141】）。DSH 的 capability channel 是它的泛化版。两个落点：

- **落点 A · 泛化桥 + file 工具组**（DSH 模式）：browser-bridge 升级成「device-bridge」（或新起一条），Kotlin 侧加 `FileActions`（缺口 6 移植的那个，share/saveToDownloads/openInFileManager）+ 新引擎模块 `modules/filetransfer/`（kind=register，MCP 工具 `file_share`/`file_save`/`file_open`，risk 映射照 DSH：share=read（只是弹面板）、save=write（动公共存储））。**代价 2-3 天**（桥泛化 + 3 工具 + 审批接线 + 测试）。
- **落点 B · 不做工具，靠约定 + UI**（QCode 条件更优）：缺口 3/4 修好后 **Bash scp/rsync/sftp 覆盖电脑↔手机**（rsync 增量、scp 双向、sftp 浏览）；缺口 6 的引用卡片覆盖 **agent→用户交付**；用户→agent 已有附件事务。**引擎侧文件传输 MCP 工具的增量价值只剩「file_share 一键弹分享面板」**——而这个在缺口 6 里以 UI 按钮形态已经有了（产物卡片上的分享键）。**代价 0**。

**DSH 纪律里 QCode 无论哪个落点都该抄的三条**【实证：ENGINE-CONTRACT §3】：① 描述静态化（可用性进结果不进描述，缓存提示词不重计费——QCode 的 MCP 工具描述每次启动重写，本来就静态，天然合规）；② risk → 审批映射（file_share 弹系统面板是 write 级——用户点分享键才发出去，read 级也说得通：只是「递到用户面前」）；③ 超时/取消（QCode 桥已有 COMMAND_TIMEOUT_MS 分工具超时，browser_pdf 85s 先例）。

### 代价

落点 A：2-3 天。落点 B：0（被缺口 3/4/6 覆盖）。

### 优雅度

- 落点 A（DSH 能力桥泛化）：★★★★☆——架构最正（risk/审批/取消纪律成套），但 QCode 的桥已经能跑、工具需求是子集，**为 3 个工具泛化一条桥有点重**。
- 落点 B（约定 + UI 覆盖）：★★★★★——**QCode 条件比 DSH 好**（无容器边界、有 sshd/scp/rsync、有附件事务），缺口 5 的「一等工具」诉求被 1/2/3/4/6 五项联合覆盖后剩下的只有重复建设。**建议：先 B，将来工具多了（OCR/截图/分享/打开）再升级成 A**——DSH 的 FileTools 十工具就是「多了之后」的样子。

---

## 六、缺口 6 · agent→用户文件导出/分享工具（一键交付）

### 缺口

【实证：缺口总表四节 agent ready #2 + `research-filetransfer-efficiency.md` B 节】互传闭环：用户→agent 走附件事务（`AttachmentUploader.kt` 83 行，begin/chunk/commit，384KiB 分片，照上游 attachmentUploadTransaction.ts【实证：逐行读】）；**agent→用户只有路径约定**（写文件 + 告诉用户路径），无 ACTION_SEND/文件管理器打开/分享按钮。

### 社区解法（三层，涂鸦竖屏线是最完整的现成答案）

**① 上游的引用约定（模型侧，零工具）**【实证：upstream/ZCode】：

- `apps/zcode-cli/packages/pdf-plugin/skills/pdf/SKILL.md:953-955`（pptx/xlsx 插件同）：**HARD REQUIREMENT**——「Create/edit: cite each final file exactly once with a plain output citation. Example: `Created ::zcode-file-citation{path="/abs/path/launch-plan.docx" purpose="output"}`」；`purpose="source"` 是 Q&A/无操作，`purpose="output"` 是创建/编辑。引用指令内联在散文里（不是尾随列表）。还有细粒度形态：`artifact_kind="document" page_number=4`、`slide_number=3 slide_id=… object_id=… label="ARR by segment chart"`。
- UI 解析：`packages/ui/src/lib/zcodeFileCitation.ts`（ZCodeFileCitation/Directive/Projection，ARTIFACT_KIND_TO_PREVIEW_KIND 映射）+ `assistantFileReferences.ts`（AssistantPreviewFileKind：markdown/html/docx/xlsx/pptx/pdf/video/audio）+ `v4/assistantPreviewCards.ts`（buildAssistantPreviewCardsForAssistantTextRow——**只对终态行**（complete/interrupted）+ 最新行构建卡片，输入含 changedFilePaths）。
- **即上游桌面端的产品形态：模型在正文里引用产物 → UI 出预览卡片（查看/打开/分享）**。QCode 的引擎带 pdf/pptx/xlsx 插件吗？【实证：engine.zip agent/zcode.cjs 是 cli+server 构建，插件是独立 marketplace 装——QCode 默认不带，但**约定本身（citation 指令）是协议级的**，Kotlin 侧解析即可，不依赖插件在场。】

**② 涂鸦竖屏线 1.5.9 的对话产物卡片（Kotlin 侧，现成实现）**【实证：TANGZHUO12/zcode-android@932ce9d 拉读】：

- **`ui/conversation/Artifacts.kt`（159 行）**：`ArtifactReferences` 从助手正文找产物——**四种写法都认**（和上游 assistantPreviewCards.ts 同一套来源）：① 上游引用指令 `::zcode-file-citation{…}`（purpose="output" 的连指令本身都从显示正文里去掉）；② Markdown 链接 `[报告.docx](报告.docx)` / `[报告](file:///…)`；③ file:// URL；④ 反引号文件名 `` `报告.docx` ``。只认常见产物扩展名（DOCUMENTS=docx/xlsx/pptx/pdf、IMAGES=png/jpg/…、OTHERS=md/html/txt/csv/json/zip/apk），相对路径按工作区补全，%20 转义解码（DocumentViewer.percentDecode 同一实现），Windows 反斜杠不认，最多 6 个。`ArtifactCards` Composable：列**确实还在磁盘上**的文件（produceState + Dispatchers.IO 问磁盘），每个文件三个动作——**查看（openPreview）/ 分享（fileActions.share）/ 存到下载（fileActions.saveToDownloads）**。
- **`ui/panel/FileActions.kt`（125 行）**：两个动作的实现【逐行读】：
  - **share(path)**：`FileProvider.getUriForFile(context, "${packageName}.files", file)` 临时授权一个 content:// 地址（**不要任何权限**——工作区在 App 私有目录，别的 App 看不到）→ `Intent(ACTION_SEND).setType(mimeOf(path)).putExtra(EXTRA_STREAM, uri).addFlags(FLAG_GRANT_READ_URI_PERMISSION)` → `createChooser` 弹系统分享面板。res/xml/file_paths.xml 划定 FileProvider 能给哪些目录。
  - **saveToDownloads(path)**：复制到 `Environment.getExternalStoragePublicDirectory(DIRECTORY_DOWNLOADS)`，重名自动加「 (2)」「 (3)」序号（uniqueTarget，不覆盖别人的文件）；**规矩（用户 2026-12-09 定）：没开「所有文件访问」就不存**，提示没权限、去哪儿开（readSystemGrants(context).allFiles，和设置→权限那个开关同一个判断，现读不缓存）；安卓 10 起新建自己的文件其实不要权限，但「能不能存」必须和开关对得上。失败不留半个文件（target.delete()）。Toast 必须回主线程弹（1.5.9 真机踩过「Can't toast on a thread that has not called Looper.prepare()」崩一次）。
  - 两样都只动副本，原文件留工作区（它是项目产物）。
- **`ui/conversation/ArtifactReferencesTest.kt`**：解析的单测（竖屏线 51 个 Kotlin 测试之一）。
- **产物按会话存**（1.6.1）：`<工作区>/.zcode/artifacts/<会话ID>/`——截图/录屏/PDF/文档产物都写这里，不再写公共下载目录（BrowserCapture 的 outputRoot/sessionTarget 同一套【实证：BrowserCapture.kt 头注释】）。

**③ DSHBox 的分享区 + 入站分享（反方向参照）**【实证：WSK-build/DSHBox@HEAD 拉读】：

- `util/ShareArea.kt`（144 行）：`/storage/emulated/0/DSHBox` 公共共享区——「用户资产：所有应用与电脑可见」，guest 侧 PRoot 绑定。`hasAccess` = MANAGE_EXTERNAL_STORAGE（11+）/ WRITE_EXTERNAL_STORAGE（10）。
- `ui/files/InboundShare.kt`（121 行）：**外部 App 分享进来**——ACTION_SEND/ACTION_SEND_MULTIPLE/ACTION_VIEW 三入口；URI 从 EXTRA_STREAM（Uri/Iterable/Array 三形态，API 33 以下裸转型会 ClassCastException）+ clipData 双收（平台带读授权标志时会把 EXTRA_STREAM 迁进 clipData）；只认 content scheme；**本应用自身 FileProvider 的 URI 直接忽略**（我方文件被送回没有意义）；纯文字无文件 → 落盘 .txt；显示名可信（含扩展名/主干非纯数字/≤80 字符）原样用，否则时间戳命名。
- **QCode 的对应**：共享区 = Download/（rwRoots downloads 档已含）；入站分享 = QCode 缺（manifest 没接 ACTION_SEND intent-filter）——**用户→agent 的第三条路**（附件事务之外的「分享文件到 QCode」）。可选增强。

### QCode adopt 落点

| 文件 | 改动 |
|---|---|
| `android/.../ui/panel/FileActions.kt`（新，照竖屏线 125 行移植） | share（FileProvider + ACTION_SEND + chooser）+ saveToDownloads（唯一序号 + allFiles 权限判断 + 主线程 Toast） |
| `android/.../res/xml/file_paths.xml` + AndroidManifest provider（新） | FileProvider 注册（竖屏线同款：划给工作区 + Download + artifacts 目录） |
| `android/.../ui/conversation/Artifacts.kt`（新，照竖屏线 159 行移植） | ArtifactReferences 四写法解析 + ArtifactCards 卡片（查看/分享/存下载三键） |
| `android/.../ui/conversation/Timeline.kt` | 助手终态行挂 ArtifactCards（上游 buildAssistantPreviewCardsForAssistantTextRow 的「终态 + 最新行」纪律照抄） |
| `android/.../ui/Texts.kt` / Zh.kt | ARTIFACTS_TITLE/ARTIFACT_OPEN/FILE_SHARE/FILE_SAVE_TO_DOWNLOADS/FILE_GONE/FILE_SAVE_NEED_PERMISSION/FILE_SAVED_TO_DOWNLOADS 等词条 |
| `android/.../ui/panel/FilesPane.kt` | 长按菜单加「分享 / 存到下载」（缺口 7 一起做） |
| 测试 | ArtifactReferencesTest 移植（解析规则纯函数，单测好写） |
| 技能（可选） | Q-zcode使用引导 补一句「交付文件时用 `::zcode-file-citation{path=… purpose="output"}` 引用」——让模型主动出卡片（上游插件 SKILL 的 HARD REQUIREMENT 写法） |

### 代价

**1-2 天**（缺口总表原话「新增一个 MCP 工具或文件面板『分享』按钮——1-2 天」；本次实证：竖屏线两个文件 284 行 Kotlin + manifest/res + Timeline 挂载点 + 词条 + 单测，全是移植，无发明）。若加「分享文件到 QCode」入站 intent-filter：+0.5 天（DSHBox InboundShare 模板）。

### 优雅度：★★★★★

**社区有现成答案里最值钱的一个**——互传闭环的最后一块，竖屏线真机打磨过（1.5.9 用户 12-08 定、12-09 补权限规矩），解析规则有上游协议级背书（citation 指令是 zai-org 自家约定，将来上游加解析不冲突）。**引擎侧零新增**（不是 MCP 工具，是 UI 约定 + FileProvider）——比「新增一个 file_share MCP 工具」更优雅：模型不用学新工具，正文引用自然变卡片；用户不用等模型，文件面板长按也能分享。唯一取舍：saveToDownloads 要 allFiles 权限（和缺口 7 的权限开关同一判断，readSystemGrants 现成）。

---

## 七、缺口 7 · 文件面板只读

### 缺口

【实证：`android/.../ui/panel/FilesPane.kt`（226 行）KDoc 原文】「点文件是在预览面板里只读查看；没有右键，长按一行弹出能对它做的事（打开、复制绝对路径、复制相对路径）；**没有 Git 状态和『仅显示变更』**（手机上没有 git 程序，后端给不出）；**『打开方式 / 另存为 / 在文件管理器中打开 / 用内置浏览器打开』是桌面能力，不做**；**『添加到聊天』等对话那边的文件提及做好了再接**；**没有文件监听**，进面板、回到前台、手动刷新时重读；搜索只在已经读出来的目录里按名字找」。

### 社区解法

**① 上游桌面规格（QCode 自己的设计文档已经抄好了）**【实证：`$ROOT/docs/design/文件树面板-实现规格.md`（基准 v4.0.0 a4b4445，逐行号）】：

- **Git 状态**：`useWorkspaceFileTreeData` 的 `gitStatusByPath`/`gitStatusAvailable`（model.ts:87-96）——`IGitService.refresh()` 返回 unstagedChanges/stagedChanges → `buildWorkspaceFileGitStatusByPath`；行右侧 Git 字母（M A D R U）或目录聚合圆点 ●；「仅显示变更文件」开关；gitignore 命中的变灰不隐藏。
- **文件监听**：`file-watcher.watch({path})`（**非递归**）+ `onDynamicChange(id)` 动态事件，300ms 防抖后重读对应目录并刷新 Git 状态。**规格文档原话：「独立服务器模式该频道已注册且无白名单限制，可用」**。
- **右键菜单 8 项**：打开、打开方式（已装 IDE）、用内置浏览器打开（仅 .html/.htm 且非远程）、另存为…、在文件管理器中打开、复制绝对路径、复制相对路径、**添加到聊天**。桌面门：`canOpenLocalFileManager = Boolean(isDesktop)`（Android 恒 false）。
- **预览**：`file.readTextFile` ≤256KB；图片 `file.readMediaPreview` ≤4MB。
- 搜索索引：`useWorkspaceFileSearchIndex`（上游走单独索引，QCode 的 searchWorkspaceFiles 频道已有【实证：ZCodeProjectService.kt:69】）。

**② 关键实证：QCode 引擎服务端已经带着 git + file-watcher 两个频道**【实证，本次新挖】：

- 上游 `packages/services/src/node.ts`：`createLocalServices` 里 `.register(IFileWatcherService, createFileWatcherService())`（:3090）+ `createGitService({...})`（:2771）+ `createMediaPreviewService`（:2969）+ gitCheckpointService（:1470）。
- `packages/server/src/stdioServices.ts`：server 入口（stdio/http 两个）都走 createLocalServices。
- **QCode 构建产物解剖**：`engine/out/engine.zip` 的 `server/entry-http.js`（5.4MB 级 bundle）里 grep `file-watcher` → 命中（ServiceChannels 表 + 注册代码都在）；grep git 服务（`getRepositorySummary`）→ 命中。
- **QCode 的 Kotlin 侧只差接线**：`data/ZCodeServices.kt:14-39` 的 `object Channels` 列了 24 个频道（File/Setting/OAuth/ZCodeTask/ZCodeAgent/ZCodeSession/Project/…），**没有 Git = "git"、没有 FileWatcher = "file-watcher"**；ZCodeProjectService 有 fileReaddir/fileReadText/fileReadMedia/searchWorkspaceFiles，没有 git.refresh / file-watcher.watch。
- git 服务要真 git 二进制：`gitCommandProvider.ts` 的 `resolveGitBinary()` → spawn PATH 上的 git——**QCode 的 EngineEnv PATH 首位就是 files/bin，Termux git 2.56.1 在**（S2 退役时真机验证过快照路径跑通【实证：EngineEnv.kt:88-89】）。**FilesPane KDoc 那句「手机上没有 git 程序，后端给不出」是 1.5.2 时代的注释，已经过时**——后端给得出了。

**③ fileWatcherService 实现细节**【实证：upstream packages/services/src/fileWatcher/fileWatcherService.ts 头 50 行】：fs.watch 非递归 + 150ms 防抖（MAX_WAIT 1s）+ 批量变更收口（pendingChangedPaths/hasUnknownChangedPath/sawRename）+ 目录身份校验（dev/ino/isDirectory，rename 后重绑）+ 事件按 watcherId 流式（onDynamicChange RPC 自动路由）。**Android 上 fs.watch 走 inotify**——单目录非递归 watch 是 inotify 的舒适区（整树递归 watch 才有 watch 数上限问题，规格文档明写非递归）。

**④ DSHBox 的「在文件管理器中打开」答案（SAF DocumentsProvider）**【实证：WSK-build/DSHBox documents/ContainerDocumentsProvider.kt 421 行拉读】：把容器工作区呈现为**一个独立 SAF 文档根**（`root:/<guest 相对路径>`），外部应用（MT 管理器等）经 SAF 浏览与读写。保护模型：「MANAGE_DOCUMENTS 系统独占 + 用户在选择器里逐次授权」，**无内容级门禁**；两类拒绝是视图完整性（段根拒绝 rename/delete；符号链接越出段按无此文档——FileNotFoundException 是 SAF 契约标准失败信号，不卡死选择器）。路径桥接委托 ContainerRoots.resolve（PathMapper 文件页同源，映射逻辑仅此一份）。
- **QCode 的对应**：不需要容器路径桥接（工作区就在 App 私有目录，宿主直接能读）——QCode 版 SAF provider 简单得多：一个根（当前工作区）+ 文件 id = 相对路径 + queryDocumentParents/queryChildDocuments/openDocument。**421 行的模板，QCode 化 ~200 行**。但这是「外部文件管理器进来看」——优先级低于面板自身的 git 状态/分享/监听。
- 上游 file-menu 的对应件：`packages/ui/src/file-menu/CONTRACT.md`（「系统应用只查询和打开本机真实文件，远程工作区不把路径交给本机应用」「保存由 stat/readFileRange 读取，最多 50 MiB，读取前后核对尺寸和修改时间」「saveFile 是唯一保存端口」「关联应用按『工作区+路径』缓存候选 10 分钟」）+ `ArtifactOpenAsFileButton.tsx`/`FileSaveAsMenuItem.tsx`/`FileApplicationSubmenu.tsx`。

**⑤「添加到聊天」**：上游是 composer 的文件提及（@ 提及附件）；FilesPane KDoc 说「等对话那边的文件提及做好了再接」——**QCode 的附件事务（AttachmentUploader）已经是半成品**（用户选文件 → begin/chunk/commit → zcode-artifact:// 引用 → 随消息发出）。缺的是 FilesPane 长按菜单 → 选目录/文件 → 走附件事务挂到输入框。模板：AttachmentUploader.put() 现成 + ZTextField 附件 chip（ui/composer/AttachmentMetadata.kt 现成）。

### QCode adopt 落点

| 文件 | 改动 | 对应缺口子项 |
|---|---|---|
| `data/ZCodeServices.kt` Channels | 加 `Git = "git"`、`FileWatcher = "file-watcher"` 两行 | 前置 |
| `data/ZCodeProjectService.kt`（或新 GitService.kt） | `gitRefresh(path)` = rpc.call(Channels.Git, "refresh", …)；`fileWatch(path)` = rpc.call(Channels.FileWatcher, "watch", …) + onDynamicChange 订阅 | git 状态 + 监听 |
| `ui/panel/FilesPane.kt` | 行右侧 Git 字母/圆点 + 「仅显示变更」开关 + 监听驱动的重读（替换 inForeground 全量重读）+ 长按菜单加「分享 / 存到下载 / 添加到聊天 / 用内置浏览器打开（.html）」 | 全部 |
| `ui/panel/FileActions.kt`（缺口 6 移植的） | 复用 | 分享 |
| `documents/`（可选，中期） | SAF DocumentsProvider（DSHBox 模板 QCode 化） | 文件管理器打开 |

### 代价

- **git 状态**：**半天-1 天**（频道已在 bundle 里，Kotlin 接线 + 行渲染 + 「仅显示变更」——上游 gitStatus.ts/buildWorkspaceFileGitStatusByPath 是 TS 参考实现，Kotlin 重写映射逻辑 ~80 行）。真机验一把 git.refresh 走 Termux git（resolveGitBinary 找 PATH）。
- **文件监听**：**半天**（watch + onDynamicChange 订阅 + 防抖重读；fs.watch 非递归在 Android inotify 下要真机验——node 的 fs.watch 在 Android bionic 上走 inotify，引擎进程是 Termux 打包的 Node 24，应该没问题，验一把）。
- **添加到聊天**：**1 天**（附件事务已有，缺菜单接线 + 输入框 chip；上游 composer.mention 是参考）。
- **SAF provider**：**1-2 天**（中期，外部文件管理器场景）。
- 合计：**git 状态 + 监听 + 分享 + 添加聊天 ≈ 2-3 天**；SAF 再 +1-2 天。

### 优雅度

- git 状态 + 监听：**★★★★★**——**引擎服务端早就注册了，纯粹是 Kotlin 没接线**（本次调研最意外的发现之一）；规格文档（文件树面板-实现规格.md）连行号都抄好了；Termux git 已验证在快照路径跑通。
- 添加到聊天：**★★★★☆**——附件事务现成，接线活；依赖「文件提及」做好（KDoc 原话），上游 composer.mention 是参考。
- SAF provider：**★★★☆☆**——DSHBox 421 行模板在，但 QCode 无容器桥接更简单；场景是「外部文件管理器进来看工作区」，低频但优雅（一次注册，所有文件管理器都认）。

---

## 八、缺口 8 · agent 无截图/录屏工具

### 缺口

【实证：缺口总表四节 #4 + `research-filetransfer-efficiency.md` D.1】看画面要人肉中转（用户按按钮 → agent 读文件）；browser_screenshot 是 1B P1。QCode 现状：BrowserCapture.kt（691 行级，PixelCopy + MediaCodec H.264 录屏 + pdf()）**有**，但截图/录屏按钮只给用户用；browser-mcp.mjs 七个工具（open/read/click/type/scroll/state/pdf），**无 browser_screenshot**；无离屏渲染（面板收起/App 后台抓不到）。

### 社区解法

**① 涂鸦竖屏线 1.5.3 → 方屏 1.5.7 回灌的 browser_screenshot（模型自截图，现成答案）**【实证：t5 §2.3 + TANGZHUO12/zcode-android@932ce9d 拉读 browser-mcp.mjs + BrowserCapture.kt】：

- **browser-mcp.mjs（竖屏版 11 工具）**：`browser_screenshot`（1.5.3 加）——描述原文：「把内置浏览器里当前页面画成一张图：**图直接随结果给你看**，同时存成 PNG（回文件路径）。要检查版面、图片、图表、样式，或者确认自己做的网页长什么样时用——browser_read 只能读文字，看不到样子。你这个标签正显示在面板上时，截的就是你现在操作的这个页面（点过、填过的状态都在）；没有显示出来时（用户在看自己的页面、面板关着、App 在后台），**不会去抢屏幕，而是在后台把这个地址重新加载画一遍**（结果里 mode 是 offscreen：页面里操作过的状态不会保留，视口宽度可以用 width 定）。」参数：fullPage（整页长图，切前 3 片发）、tabId、width（320-960，默认 393）。
- **图片回传纪律**（browser-mcp.mjs 头注释）：「结果里带 `images`：界面进程把压好的 JPEG（base64）放在结果里，这里把它拆成 MCP 的图片内容，**排在文字前面**——上游会直接把图片给模型看（200KB 以内的），而且图片必须在最前面，后面跟一个文字说明（**文字领先后面的图会被有的网关丢掉**）。文字里只留 JSON 的其余部分，不把一大串 base64 打给模型看。」TOOL_TIMEOUT_MS：browser_screenshot 65s。
- **BrowserCapture.kt（691 行）**：截图三条路——① PixelCopy（App 窗口上「浏览器那一块」的像素拷出来，截到的就是用户看到的；要页面显示着）；② WebView.capturePicture（拿不到窗口时退它，只有视口里看得见那块）；③ **OffscreenPageRenderer.kt（259 行，离屏渲染）**——面板没显示/后台时，一个不在窗口里的 WebView 重新加载地址画一遍，从它的画面缓冲取帧（「不依赖屏幕」）。录屏 = Chrome DevTools screencast 同款：按帧率连拍 → MediaCodec Surface 输入 → H.264 MP4（MediaMuxer）。PDF = 整页滚一遍截下来拼长图按纸张比例分页（PdfDocument 写文件，文字不能选中但版面和屏幕一致——Chrome 的打印管线第三方 App 走不了）。
- **产物落点**：`sessionTarget()` 每次现问当前会话 → 写进 `<工作区>/.zcode/artifacts/<会话ID>/`（1.6.1 产物按会话存）；没会话退回 App 专属外部目录（BrowserOutputDir）。
- **方屏 1.5.7 回灌件**（t5 §2.3）：BrowserCapture +103/−15、BrowserCapturePlan 新增、OffscreenPageRenderer 新增 208 行、BrowserPane/BrowserScripts/BrowserSession 小改、BrowserCapturePlanTest 新增。**这批改动的来源是竖屏 1.5.3**——QCode 基线 1.5.2，全部缺。
- **QCode 的分派点现成**：BrowserSession.execute 的 `when (tool)` 七分支【实证：BrowserSession.kt:123-140】——加 `BrowserTools.SCREENSHOT -> controller.screenshot(...)` 一个分支；browser_pdf 的「等面板把 WebView 放上来」逻辑（reveal() + shown.first）就是 screenshot 显示态的现成参照；offscreen 态不需要 reveal。

**② DSH-Android 的 ScreenTools（全屏幕操作，更大的答案）**【实证：jackwener/DSH-Android@main 拉读 ScreenTools.kt 650 行 + AGENT-SCREEN-V2.md 142 行】：

- **无障碍服务读屏操作任意 App**：screen_read（稳定编号 e1/e2…，相邻两次读屏没变的元素沿用同一编号；**只发差异**——动作后的读屏只发新增/消失/改变的元素，页面切换才发全屏）、screen_tap/screen_type/screen_key（GLOBAL_ACTION_BACK/HOME/…）、**OCR 兜底**（控件树可读文字太少时 ML Kit 识别，输出每行文字 + 点击中心坐标 t1/t2…可直接 tap）、动作效果报告（点击前后界面指纹相同 → 「界面没有变化」；防打转 ActionGuard：同一动作+同一目标 3/6/12 次提醒叫停）、**后台屏**（Shizuku 虚拟显示：每会话一块屏，模型在后台屏干活用户照常用手机；不受信任屏的 flag 降级链 + vivo Android 16 焦点抢占实测）、hand_to_user（登录/验证码/付款/FLAG_SECURE 接管卡片三态）、App 知识包（18 个常用 App 的 APP.md 自动注入）、双击悬浮球把当前屏发进对话。
- **对 QCode 的意义**：这是「agent 看屏幕」的**终极形态**（读屏操作 App），但要无障碍服务权限 + Shizuku 基建——**比 QCode 缺口的量级大得多**（QCode 缺的是「浏览器画面给模型看」，DSH 做的是「任意 App 给模型看 + 操作」）。参照价值：① OCR 兜底思路（缺口 9）；② 差异发送/稳定编号/防打转的纪律（将来做 screen 工具时）；③ ShotStore/悬浮球小画面（UX 参照）。

**③ 录屏**：QCode 的 BrowserCapture 已有录屏（用户按钮）；竖屏线没把录屏给模型（模型要连续画面就 fullPage 截图多张）。DSH 的 AgentScreen 有小画面帧流（~2fps 宽 360）给对话页顶部。**QCode 的录屏工具化 = 把用户按钮的录屏包成 MCP 命令**（browser_record start/stop，回 MP4 路径）——竖屏线没做，QCode 自己条件好做（MediaCodec 已在）。

### QCode adopt 落点

| 文件 | 改动 |
|---|---|
| `engine/browser-mcp.mjs` | 加 browser_screenshot 工具定义（照竖屏线描述 + 参数 + 65s 超时 + images 拆 MCP 图片内容排文字前） |
| `engine/browser-bridge.mjs` | BROWSER_TOOLS 加 browser_screenshot；COMMAND_TIMEOUT_MS 加 browser_screenshot: 60_000 |
| `android/.../ui/panel/BrowserCapture.kt` | screenshot(fullPage, tabId, width) 方法（竖屏线 1.5.7 回灌 +103/−15 的 QCode 版）：显示态 PixelCopy、后台态离屏 |
| `android/.../ui/panel/OffscreenPageRenderer.kt`（新，208-259 行） | 离屏 WebView 渲染（不在窗口里，从画面缓冲取帧） |
| `android/.../ui/panel/BrowserSession.kt` | when 分支 + BrowserTools 常量 |
| `android/.../ui/panel/BrowserPane.kt` / BrowserScripts.kt | 面板配合（显示态 WebView 的挂接） |
| `engine/modules/browser/index.mjs` | tools 字段对齐（缺口 11 一起）+ 技能 zcode-browser/SKILL.md 补 browser_screenshot 用法 |
| （可选）录屏工具化 | browser_record start/stop——BrowserCapture 录屏已在，包一层桥命令 |

### 代价

**1-2 天**（竖屏线五件套移植：BrowserCapture 增量 + OffscreenPageRenderer 新 + BrowserSession 分支 + browser-mcp 工具 + 桥超时；t5 §5.3 把 browser_screenshot 列为 QCode 缺的 12 项优势第 3 项 P1）。录屏工具化 +0.5 天。真机验证：显示态/后台态/整页长图/200KB 图片块给模型。

### 优雅度

- browser_screenshot（竖屏线模板）：**★★★★★**——五件套现成、分派点现成（BrowserSession.execute 七分支加一个）、图片回传纪律有真机教训背书（「文字领先后面的图会被有的网关丢掉」）、offscreen 不抢屏幕是正确设计。
- DSH ScreenTools 全家：**★★★☆☆**（对 QCode 当下）——架构最完整（读屏操作任意 App + 后台屏 + 接管），但要无障碍权限 + Shizuku 基建 + ActionGuard 防打转——**是下一个大项目，不是补缺口**。留作 screen 工具演进的方向参照。

---

## 九、缺口 9 · documents 无 OCR

### 缺口

【实证：`engine/documents/pdf.mjs:1,73`（「PDF：用 pdfjs 只做文本抽取（不渲染页面）。扫描件（没有文本层）明确告诉模型需要 OCR」）+ `engine/documents/index.mjs:78`（emptyHint「没读到文字。如果是扫描件或纯图片，需要 OCR，这里做不到。」）+ `engine/skills/documents/SKILL.md:23,39`（「pdf 的文本层（按页）；扫描件会明确说『需要 OCR』」/「纯图片页读不出文字：告诉用户需要 OCR，或让用户截图后按图片看」）+ LEGACY doc/xls/ppt 只提示另存】

### 社区解法（四条路）

**① DSH-Android 的 ScreenOcr.kt——ML Kit 现成模板（最直接）**【实证：jackwener/DSH-Android@main 拉读 ScreenOcr.kt 47 行 + AGENT-SCREEN-V2.md §3.3】：

```kotlin
// ML Kit Text Recognition v2，bundled 中文模型（也读拉丁）
private val recognizer by lazy {
    TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
}
suspend fun read(bitmap: Bitmap): List<OcrLine> {
    val image = InputImage.fromBitmap(bitmap, 0)
    val result = suspendCancellableCoroutine { … recognizer.process(image) … }
    return result.textBlocks.flatMap { it.lines }.mapNotNull { … OcrLine(l.text, box.centerX(), box.centerY()) }
        .sortedWith(compareBy({ it.y / ROW_PX }, { it.x }))   // 行排序：上到下、左到右
}
```

- 设计文档原话（AGENT-SCREEN-V2.md §3.3）：「随 APK 带 **Google ML Kit 离线文字识别（中文 + 拉丁，bundled 模型，约 +8MB）**。触发：控件树里可读文字太少（自绘界面、Flutter、游戏、WebView 没暴露），或模型传 `ocr: true`。输出：每行文字 + 点击中心坐标，编号 t1, t2…，可直接给 screen_tap。禁止截屏的页面不识别。」
- gradle 坐标：`com.google.mlkit:text-recognition-chinese`（bundled 中文模型，~8MB；拉丁文本 `text-recognition` 更小但中文差——DSH 选 chinese 一锅端）。**纯 Kotlin、on-device、无网络、无权限**（InputImage.fromBitmap 不碰 MediaStore）。
- **QCode 的 PDF 渲染不需要 WebView**：`android.graphics.pdf.PdfRenderer`（系统 API）把 PDF 页渲染成 Bitmap——**DSH 的 ScreenOcr 模板 + QCode 的 PdfRenderer = 完整 OCR 链，零网页库**。（竖屏线用 viewer assets 214 文件 + WebView 是因为他们要**看**文档（用户面板 + 模型截图），渲染要忠实 pdf.js 的版面；纯 OCR 只要像素，PdfRenderer 够。）

**② 涂鸦竖屏线的 document_screenshot（模型视觉读页，无 OCR 引擎）**【实证：browser-mcp.mjs 头注释 + DocumentViewer.kt 335 行拉读 + t5 §3.3（1.5.9 加、1.6.0 扩到任意页和图片）】：

- 「document_screenshot：1.5.9 加的、1.6.0 扩到任意页和图片——**把文档的一页画成图给模型看**」。实现：DocumentViewer（assets/viewer 214 文件：pdf.js + docx-preview + SheetJS + pptx-renderer，`index.html?type=<pdf|docx|xlsx|pptx>&src=<文件地址>&page=<页码>`，`&mode=shot` 只画第一页不带工具条）在离屏 WebView 里渲染 → 画面缓冲取帧 → Images 式压缩（≤1280px JPEG q80）→ MCP 图片块给模型。
- **前提：模型有视觉**（GLM-4.5V/Qwen-VL 类）。QCode 的 qwen-provider 预置了什么模型？【实证：engine/modules/qwen-provider + provider 目录——qwen 本地模型预置，视觉与否看用户配什么模型】。**视觉路线的优雅**：不光学文字，连版面/图表/图片一起「看」了；**代价**：viewer assets 214 文件进 APK + 依赖视觉模型 + 每页一次 WebView 渲染（慢，document_pdf 185s 超时先例）。
- 竖屏线还有 document_pdf（1.6.1/1.6.2，Office→PDF，image 型 PDF）——和 OCR 互补（交付形态）。

**③ Termux tesseract（零新代码，最重）**【实证：Packages 索引】：tesseract 5.5.5，deb 9.76MB / installed 28.6MB，依赖 fontconfig/glib/harfbuzz/leptonica/libarchive/libc++/libcairo/libcurl/libicu/pango——**全树估计 +40-60MB**。agent 直接 `tesseract img.png -`（Bash）或 `tesseract scan.pdf out`（要 pdf 光栅化——tesseract 只吃图片，PDF 页得先转，链条断）。**语言包**：tesseract 包带 eng；中文要 chi_sim traineddata（Termux 没单独语言包【实证：索引里无 tesseract-* 包】——得自己塞，又是数据文件活）。**结论：体积/链条/中文数据三面都输，除非 APK 体积不在乎**。

**④ DSH 的 DocText.kt（pdfbox-android 文本层，非 OCR）**【实证：拉读 82 行】：file_read 的文档兜底——pdfbox-android PDFTextStripper（sortByPosition、分页、加密人话报错）+ Office 的 ZipFile+XML 正则。**这是「读文本层」的第二实现**（QCode 已有 pdfjs 文本层 + docx/xlsx/pptx 解析），扫描件同样无解（「use screen tools on a viewer or ask the user」）——**DSH 也没做文档 OCR**，印证：文档 OCR 在社区里是「屏幕 OCR 顺带覆盖」或「模型视觉」，不是独立工具。

### QCode adopt 落点（路 ① 为主）

| 文件 | 改动 |
|---|---|
| `android/app/build.gradle.kts` | 加 `com.google.mlkit:text-recognition-chinese`（bundled ~8MB） |
| `android/.../ui/panel/Ocr.kt`（新，~120 行） | PdfRenderer 渲染 PDF 页（或 BitmapFactory 读图片）→ ScreenOcr 式 ML Kit 识别 → 行文本（含坐标可选）；EXIF 摆正照 DSH Images.kt |
| 引擎侧 MCP 工具（两条路二选一） | **(A) 新模块 `modules/ocr/`**（kind=register，工具 `ocr_read`：path + pages 参数，经桥转 Kotlin——桥泛化照缺口 5 落点 A）；**(B) 搭 browser 桥便车**（照竖屏线 document_screenshot「借这条桥」：browser-mcp 加 ocr_read 工具，BrowserSession.execute 加分派——**零新桥，最快**） |
| `engine/documents/pdf.mjs` + `skills/documents/SKILL.md` | 扫描件提示从「需要 OCR，这里做不到」改成「有 ocr_read 工具 / 或让用户提供文字版」 |
| 测试 | OCR 单测（固定样本图 → 期望文本子串）+ 真机验（中文/拉丁/扫描件 PDF） |

### 代价

**路 ①（ML Kit + 桥 B 便车）：2-3 天**（gradle 依赖 8MB + Ocr.kt ~120 行 + browser-mcp 工具 + BrowserSession 分支 + 真机验证）。**路 ①（桥 A 泛化）：+1 天**（和缺口 5 落点 A 合并做更划算）。**路 ②（document_screenshot 视觉路线）：3-4 天**（viewer assets 214 文件 fetch-viewer-assets.mjs 移植 + DocumentViewer 离屏 + 视觉模型依赖）。**路 ③（tesseract）：半天**（COMMANDS 加一个包名）但 +40-60MB、中文数据自己塞、PDF 页先要光栅化。

### 优雅度

- ① ML Kit + PdfRenderer：**★★★★☆**——DSH 47 行模板 + 系统 PdfRenderer，on-device 无权限无网络，8MB 换「扫描件能读」；扣分：Kotlin 侧新工具要过桥（桥 B 便车最省，桥 A 泛化更正）。
- ② document_screenshot（视觉）：**★★★★☆**（若模型有视觉）——最优雅（连版面图表一起看，无 OCR 引擎），但依赖视觉模型 + 214 文件 viewer assets + 渲染慢；**和 ① 不冲突**：① 管文字提取（便宜），② 管「看」③ 将来做文档查看面板时顺带（缺口 7 的预览升级）。
- ③ tesseract：**★★☆☆☆**——零代码但 40-60MB + 中文数据 + PDF 光栅化断链。社区（Termux）有包，但不优雅。
- ④ pdfbox 文本层：**——**（QCode 已有等价物，不是缺口答案）。

---

## 十、缺口 10 · scp/sftp 拉取脚本 + 传输基准

### 缺口

【实证：`research-filetransfer-efficiency.md` A.4 + D.1#13 + docs/UPGRADE-RUNBOOK.md §六】开发机侧的「拉」全是 `run-as tail`/`logcat`（流式按行：enginelog.sh/applog.sh/guardlog.sh）；「推」只有 `adb install -r` 和 ssh 管道 `cat >`。**没有 scp/sftp 拉取脚本**（整份拉日志/文件/数据库要自己写 ssh 管道）；RUNBOOK §六只有推的耗时表（166MB：N5 adb ~18s / AINOTE ssh ~10s / P26 ssh ~19s），**拉方向和 sftp 实测速度空白**。

### 社区解法

**没有社区问题——QCode 开发机工程尾巴**。参照件全在 QCode tools/ 里【实证：逐文件读】：

- `tools/device.sh`（adb 统一包装，ZCODE_DEVICE=p26/q25/emu-*/auto + 模拟器验明正身）——**拉取脚本的现成底座**。
- `tools/shot.sh`/`rec.sh`（adb pull 截图/录屏 + imageio_ffmpeg 抽帧）——「拉回本机」的既有形态（adb 通道，不是 ssh 通道）。
- `tools/env.sh`（构建环境双平台探测）。
- sftp 修复后的通道：`ssh -p 8022 u0_aNNN@<tailnet-ip>` + scp/sftp 客户端（电脑侧）——缺口 1 修好后这条通道双向可用。

**脚本设计（拉三件套）**：

```bash
# tools/pull.sh <设备路径（App 内相对）> [本地目标]  —— ssh 管道拉整份文件
#   ssh -p 8022 u0_aNNN@host 'cat <files/…>' > <本地>     （无 sftp 依赖，和推的 cat > 对称）
# tools/pulllog.sh [名字]  —— 整份拉 engine.log/file-guard.log/last-crash.json（run-as tail 的整份版）
# tools/bench.sh  —— 传输基准：推/拉 × ssh 管道/scp/sftp/rsync/adb 各测一遍，耗时+MB/s 进表
```

- **ssh 管道拉**（`ssh host 'cat file' > local`）：和推完全对称，零新依赖，**主力**。
- **scp/sftp 拉**：缺口 1 修好后 `scp -P 8022 u0_aNNN@host:…` 直接可用——sftp 批量/目录拉取比管道强（一次拉多个）。
- **rsync 拉**（缺口 2 修好后）：`rsync -avP -e 'ssh -p 8022' host:… ./local/`——**重复拉（日志追加场景）只传增量**，这是拉方向相对推方向更大的收益（engine.log 每天几 MB，rsync 增量后秒级）。
- **run-as 拉**（adb 通道兜底，无 sshd 时）：`adb exec-out run-as com.tangzhuo.zcode cat files/logs/engine.log > local`——exec-out 是二进制安全的（adb shell 会吞 \r），enginelog.sh 的 tail 版升级成整份版。

**基准表（RUNBOOK §六扩列）**：

| 场景 | 通道 | 方向 | 166MB 实测 | 增量（1MB 改动） |
|---|---|---|---|---|
| N5 adb install -r | adb | 推 | ~18s（~9.2MB/s） | 全量 |
| AINOTE ssh 管道 | sshd:8022 | 推 | ~10s（~16.6MB/s） | 全量 |
| P26 ssh 管道 | sshd:8022 | 推 | ~19s（~8.7MB/s） | 全量 |
| **拉日志（待测）** | ssh 管道/scp/rsync | 拉 | — | rsync 增量 |
| **sftp 目录（待测）** | sftp:8022 | 双 | — | — |

### QCode adopt 落点

| 文件 | 改动 |
|---|---|
| `$ROOT/tools/pull.sh`（新） | ssh 管道拉整份文件（ZCODE_DEVICE 解析 tailnet IP/serial；u0_aNNN 从 `id -un` 或 ssh-status.json 拿） |
| `$ROOT/tools/pulllog.sh`（新） | engine.log/file-guard.log/last-crash.json/boot-journal.json 整份拉（run-as 兜底 + ssh 主路） |
| `$ROOT/tools/bench.sh`（新） | 推/拉 × 四通道基准（耗时 + sha256 核对——和 build-release.sh 的端到端核对同款） |
| `docs/UPGRADE-RUNBOOK.md` §六 | 表扩拉方向列 + sftp 实测 + rsync 增量实测（缺口 2 修好后） |

### 代价

**半天-1 天**（缺口总表原话「tools/ 加脚本——半天」；三个脚本 + RUNBOOK 扩表；真机各跑一遍出数）。rsync 增量基准要等缺口 2 的包进去（可以先 adb/ssh 两条，rsync 后补）。

### 优雅度：★★★★★

纯开发机脚本，device.sh 底座现成，ssh 管道和推对称（`cat >` ↔ `cat <`），rsync 修好后拉方向从「全量 11-24s」变「增量秒级」。**和缺口 1/2 是同一批工程清理**（sftp 修好 → 拉脚本 → 基准表，一条线）。

---

## 十一、缺口 11 · 模块 tools 清单滞后

### 缺口

【实证：逐个读四个 index.mjs 的 tools 字段 vs 实际注册】

| 模块 | 声明（modules/*/index.mjs tools） | 实际（工具定义文件） | 差 |
|---|---|---|---|
| git | git_status, git_log, git_diff, **git_add**, git_commit, git_branch, git_clone, git_push, git_pull | engine/git/index.mjs TOOLS：git_init, git_status, git_diff, git_log, git_commit, git_branch, git_clone, git_pull, git_push | **git_add ↔ git_init** |
| openviking | ov_remember, ov_find, ov_read, ov_forget, ov_list, ov_tree, ov_search, ov_write, ov_edit, ov_glob, ov_grep, **ov_acl, ov_watch**, ov_health | engine/openviking/index.mjs TOOLS（14 个）：ov_find, ov_search, **ov_rule_search**, ov_read, ov_list, ov_tree, ov_grep, ov_glob, ov_remember, ov_write, ov_edit, ov_forget, **ov_download**, ov_health | **ov_acl/ov_watch ↔ ov_rule_search/ov_download** |
| browser | browser_open, browser_read, **browser_screenshot, browser_navigate, browser_click, browser_type, browser_close** | engine/browser-mcp.mjs：browser_open, browser_read, browser_click, browser_type, **browser_scroll, browser_state, browser_pdf** | **screenshot/navigate/close ↔ scroll/state/pdf**（注意：声明的 browser_screenshot 是「将来要有」，实际七工具里没有——缺口 8 修完才对得上一个） |
| builtin-skills | （注释/reason 字段）「现在有**十份**」「engine/skills/ 的**十份** SKILL.md」 | engine/skills/ 11 个目录；builtin-skills.mjs:9 自己写「现在有**十一份**（名单以 tools/test-builtin-skills.cjs 为准）」 | **十 ↔ 十一**（模块注释滞后于 builtin-skills.mjs） |

**为什么没被抓到**【实证：缺口总表二节 #2 + EngineModules.kt 注释】：build-engine.mjs 的双向交叉校验只覆盖 **switchable/marker/default**（引擎 switchable ↔ Kotlin 清单），tools 字段只是审计文档，无校验。

### 社区解法

**QCode 自己的守卫模式现成**——不需要社区答案，需要的是**把已有的「名单守卫」纪律扩展到 tools 字段**：

1. **test-builtin-skills.cjs 的先例**【实证：builtin-skills.mjs:7「名单以 tools/test-builtin-skills.cjs 为准」+「过时说法禁入」】：技能名单 + 过时说法（「十份」这类）有测试守卫。**同一把尺子量 tools 字段**：模块 index.mjs 的 tools 数组 == 对应 server 的 TOOLS 注册名（git→engine/git/index.mjs、openviking→engine/openviking/index.mjs、browser→browser-mcp.mjs BROWSER_TOOLS、builtin-skills→engine/skills/ 目录数）。
2. **DSH 的静态描述纪律**（ENGINE-CONTRACT §3）：描述静态化是因为「每次描述变化都重列工具、重计费缓存提示词」——**tools 字段是同一类「审计面静态声明」**，滞后 = 模型/审计者按错清单判断能力（缺口 1 的 sshd SKILL.md「sftp 不可用」就是同病：声明面滞后于实现面）。
3. **t1 §4.4 的垫片审计三件套**（标记/理由/撤销条件）：modules/*/index.mjs 的 marker/reason/revoke/tools 是一族——**给 tools 加和 marker 同级的构建期校验**（build-engine.mjs 交叉校验那一步顺带）。

### QCode adopt 落点

| 文件 | 改动 |
|---|---|
| `engine/modules/git/index.mjs` | tools：git_add → git_init |
| `engine/modules/openviking/index.mjs` | tools：ov_acl/ov_watch → ov_rule_search/ov_download |
| `engine/modules/browser/index.mjs` | tools：对齐实际七工具（scroll/state/pdf）；**缺口 8 修完后再加 browser_screenshot**（声明「将来」不如等实现） |
| `engine/modules/builtin-skills/index.mjs` | 注释 + reason「十份」→「十一份」（或干脆写「名单见 builtin-skills.mjs」不写数——**数字会过时，指向事实源不会**） |
| `tools/test-modules.mjs`（或新 test-module-tools.cjs） | 守卫：四个模块的 tools 字段 == 实际注册名（import 各 server 的 TOOLS 数组比对）+ builtin-skills 目录数 == 注释数 |
| `engine/build-engine.mjs`（可选） | 交叉校验那一步加 tools 字段核对（构建期兜底） |

### 代价

**半小时-1 小时**（四个字段对齐 + 一个守卫测试；缺口总表原话「改 4 个 index.mjs 的 tools 字段对齐实现——半小时」，本次实证成立 + 守卫测试防再漂移）。

### 优雅度：★★★★★

纯元数据对齐 + 守卫测试。**守卫测试是真正的价值**——没有它，下次加工具/退役工具（比如缺口 4 退役 git MCP、缺口 8 加 browser_screenshot）还会再漂。指向事实源（「名单见 builtin-skills.mjs」）比写死数字优雅。

---

## 十二、优先级排序

### 12.1 社区有现成答案的（移植即可）vs 要自己写的

| 缺口 | 社区答案 | 答案位置 | 成熟度 |
|---|---|---|---|
| **1** sftp 测试+文档 | QCode 自己（假 sshd 模式加断言） | tools/test-ssh-bridge.mjs + SKILL.md | 现成模式 ✅ |
| **2** rsync | **Termux 包**（rsync 3.5.2，2.2MB 净增） | packages.termux.dev + fetch-termux-tools COMMANDS | 现成包 ✅ |
| **3** git-remote-https | **Termux git 包的 ELF**（比竖屏线全套低一个数量级）+ 竖屏线模板兜底 | git_2.56.1 deb /libexec/git-core/ + SSH_RES 模式 | 现成 ELF ✅（真机验一次） |
| **4** isogit 退役 | **竖屏线 1.6.2 全套**（git-tools.mjs 258 行 + SKILL 108 行 + 迁移纪律） | TANGZHUO12/zcode-android@932ce9d | 现成模板 ✅（真机打磨过） |
| **5** 文件传输 MCP 工具 | **DSH FileTools + CapabilityHub + ENGINE-CONTRACT §3** | jackwener/DSH-Android | 蓝本 ✅ 但 QCode 需求是子集（⚠️ 可被 1/2/3/4/6 联合覆盖） |
| **6** 一键交付 | **涂鸦竖屏线 1.5.9**（Artifacts.kt + FileActions.kt + 上游 citation 约定） | TANGZHUO12 + zai-org 插件 SKILL HARD REQUIREMENT | 现成实现 ✅（真机打磨过） |
| **7** 文件面板 | **上游 file-watcher/git 频道（引擎 bundle 里已有！）+ QCode 自己的规格文档 + DSHBox SAF 模板** | engine.zip entry-http.js + docs/design/文件树面板-实现规格.md | 频道现成 ✅（纯接线） |
| **8** 截图工具 | **涂鸦竖屏线 1.5.3/1.5.7**（browser_screenshot 五件套 + offscreen）；DSH ScreenTools 是终极形态参照 | TANGZHUO12 + jackwener | 现成模板 ✅ |
| **9** OCR | **DSH ScreenOcr.kt**（ML Kit 中文 bundled ~8MB）+ QCode 用 PdfRenderer 渲染；竖屏线 document_screenshot 视觉路线；Termux tesseract 重路 | jackwener + TANGZHUO12 + Termux | 模板 ✅ 集成要自己写（⚠️ 桥/模块接线是新活） |
| **10** 拉取脚本+基准 | QCode 自己（device.sh 底座 + ssh 管道对称） | tools/ | 现成模式 ✅ |
| **11** tools 元数据 | QCode 自己（test-builtin-skills 守卫模式扩展） | tools/ | 现成模式 ✅ |

**结论**：**9 项半有现成答案**（1/2/3/4/6/7/8/10/11 移植或接线即可），**2 项要自己写集成**（5 的桥泛化——可推迟；9 的 ML Kit 接桥）。**最重的两项（3/4 git、6 交付）答案都在涂鸦竖屏线，不在 ZCode 上游**；**架构蓝本（5/8/9 的通道与纪律）在 DSH-Android**。

### 12.2 该先补的顺序

**第一批 · 工程清理（一次扫掉，~2 天）**——缺口总表七节 🔴 高优先的同款判断，本次调研补强：

1. **缺口 1**（sftp 测试 + SKILL 文档，半小时）+ **缺口 11**（四个 tools 字段 + 守卫测试，1 小时）+ **缺口 10**（pull.sh/pulllog.sh/bench.sh + RUNBOOK 扩表，半天-1 天）。三项都是「声明面对齐实现面 + 开发机脚本」，零风险零依赖，**和 sftp 修复提交（ffa25a1）同一批收尾**。

**第二批 · 功能最实的一刀（~3-4 天）**——缺口 3 + 4 联合（git 迁真 git）：

2. **缺口 3**（fetch-termux-tools 抽 git-remote-http ELF + 链接 + GIT_EXEC_PATH + 真机验证 clone/push/pull/ls-remote，1 天）→ **缺口 4**（git-tools.mjs 移植 + 令牌迁移 + SKILL 重写 + isogit 退役，2-3 天）。**为什么排这**：① 功能完整度最实的一刀（rebase/stash/tag/cherry-pick/大仓库全解）；② 路 (a) 比竖屏线便宜一个数量级（依赖零新增，本次实证）；③ SSH 远端彩蛋可能白赚（Termux ssh 在 PATH）；④ 退役 isogit 后 vendor −644KB + 九个工具前缀让位。**顺带**：缺口 11 的 browser tools 字段在缺口 8 做完前别写 screenshot（等实现）。

**第三批 · 互传闭环（~3-5 天）**——缺口 6 + 7 联合（文件交付 + 面板接线）：

3. **缺口 6**（FileActions.kt + Artifacts.kt 移植 + Timeline 挂载 + citation 约定进使用引导技能，1-2 天）——**六角度里最实的功能缺口**（缺口总表八节原话），竖屏线模板真机打磨过，引擎侧零新增。
4. **缺口 7**（Channels 加 Git/FileWatcher 两行 + gitRefresh/fileWatch 接线 + FilesPane 行渲染/长按菜单/添加到聊天，2-3 天）——**引擎 bundle 里频道已有，纯接线**；规格文档行号现成。
5. **缺口 2**（rsync 包，半天）——和第三批一起发（rsync 增量基准进 bench.sh 的表）。

**第四批 · 模型看画面 + 读扫描件（~3-5 天，可延后）**：

6. **缺口 8**（browser_screenshot 五件套移植，1-2 天）——1B P1（缺口总表五节），竖屏线模板；录屏工具化 +0.5 天（QCode 自己条件好做，竖屏线没做）。
7. **缺口 9**（ML Kit OCR：gradle 依赖 + Ocr.kt + 桥 B 便车，2-3 天）——DSH ScreenOcr 47 行模板 + PdfRenderer；视觉路线（document_screenshot）等文档查看面板（缺口 7 的预览升级/竖屏线 viewer assets）时再上。
8. **缺口 5**（文件传输 MCP 工具泛化，2-3 天）——**最后做或不做**：被 1/2/3/4/6/7 联合覆盖后，增量只剩 file_share/file_open 一键动作；等缺口 6/7/8/9 的工具都上桥时**顺手泛化成 device-bridge**（DSH ENGINE-CONTRACT §3 的 risk/取消/静态描述纪律一次抄齐），不单独开。

### 12.3 一张图

```
第一批（清理，~2 天）          第二批（git，~3-4 天）         第三批（互传，~3-5 天）        第四批（画面+OCR，~3-5 天）
┌─────────────────────┐    ┌─────────────────────┐    ┌─────────────────────┐    ┌─────────────────────┐
│ #1 sftp 测试+文档 ★5 │    │ #3 remote-https ★5  │    │ #6 一键交付 ★5       │    │ #8 截图 ★5           │
│    （半小时，自己的）  │→   │   （Termux ELF，1天） │→   │   （竖屏线模板，1-2天）│→   │   （竖屏线五件套，1-2天）│
│ #11 tools 字段 ★5    │    │ #4 isogit 退役 ★5   │    │ #7 面板接线 ★5       │    │ #9 OCR ★4           │
│    （守卫测试，1小时）  │    │   （git-tools.mjs，  │    │   （频道已有！2-3天）  │    │   （ML Kit+桥，2-3天）  │
│ #10 拉脚本+基准 ★5    │    │     2-3 天）         │    │ #2 rsync ★5         │    │ #5 泛化桥 ★4        │
│    （device.sh 底座）  │    │   [SSH 远端彩蛋]     │    │   （Termux 包，半天）  │    │   （可推迟/不做）      │
└─────────────────────┘    └─────────────────────┘    └─────────────────────┘    └─────────────────────┘
     社区：QCode 自己            社区：Termux + 竖屏线         社区：竖屏线 + 上游           社区：DSH + 竖屏线
```

**评级汇总**：★5 × 9（缺口 1/2/3/4/6/7/8/10/11 + 缺口 5 按推荐的落点 B 计）、★4 × 2（缺口 5 落点 A 泛化桥、缺口 9 路 ① ML Kit 接桥）。**没有一项低于 ★4**——11 项缺口全部有优雅解法，差别只在「现成移植」还是「自己接线」。

---

## 十三、来源清单

### 本地源码（$ROOT，2026-12-11 逐文件读）

1. `$ROOT/docs/06-工具链.md`（347 行，缺口总表七节）+ `$ROOT/docs/research/t1-zcode-upstream.md`（421 行）+ `t5-tuya-shell-mainline.md`（504 行）
2. `$ROOT/engine/ssh-bridge.mjs`（213 行：:16-20 sftp 修复注释、:144-151 Subsystem sftp 改写）+ `$ROOT/engine/skills/sshd/SKILL.md`（95 行：:93-94 sftp 不可用）+ `$ROOT/tools/test-ssh-bridge.mjs`（158 行：三用例 + makeFakeEngine + sshd_config 断言模式）
3. `$ROOT/tools/fetch-termux-tools.py`（652 行：:63-68 SSH_RES、:80-94 COMMANDS、:101-175 RENAME/PATCHES、:222-237 write_lock 依赖链、:240-395 build() 七步、:525-560 build_ssh_resources、:590 git templates 抽取）
4. `$ROOT/android/prebuilts/termux-tools/termux-links.json`（228 链接）+ `termux.lock.json` + `jniLibs/arm64-v8a/`（226 个 .so：libcurl/libcrypto/libssl/libpcre2-8/libiconv/liblz4/libzstd/libandroid-support 实测在列）
5. `$ROOT/engine/modules/{git,documents,browser,openviking,builtin-skills,ssh,python,index}.mjs`（tools 字段 vs 实际注册逐个比对）+ `$ROOT/engine/{git,openviking}/index.mjs`（TOOLS 数组）+ `$ROOT/engine/browser-mcp.mjs`（239 行七工具）+ `$ROOT/engine/builtin-skills.mjs`（:9「十一份」）+ `$ROOT/engine/skills/`（11 目录）
6. `$ROOT/engine/documents/{index.mjs,pdf.mjs,server.mjs}`（:78 emptyHint、pdf.mjs:1,73「需要 OCR」、read_document 单工具）+ `$ROOT/engine/skills/{git,documents,android-cli}/SKILL.md`（git SKILL :73-82 remote-https 体检记录）
7. `$ROOT/engine/git/register.mjs`（zcode_git MCP 登记 + AUTO_APPROVED + git_push 不免确认）+ `$ROOT/engine/vendor/isomorphic-git/`（644KB）+ `$ROOT/engine/out/engine.zip`（2567 文件；server/entry-http.js grep file-watcher/git 服务命中——**频道已在 bundle 的实证**）
8. `$ROOT/android/app/src/main/java/com/tangzhuo/zcode/`：`ui/panel/FilesPane.kt`（226 行 KDoc 只读声明）+ `PreviewPane.kt` + `ui/conversation/Attachments.kt`/`FileSummary.kt` + `data/AttachmentUploader.kt`（83 行附件事务）+ `data/ZCodeProjectService.kt`（:76-86 file 频道三方法）+ `data/ZCodeServices.kt`（:14-39 Channels 24 频道，无 Git/FileWatcher）+ `engine/EngineEnv.kt`（:70,85 ZCODE_NODE_BIN/ENGINE_DIR、:87-95 S2 退役注释 + GIT_TEMPLATE_DIR）+ `engine/EngineInstaller.kt`（:117-137 linkTermuxTools + su 遮罩 + 白名单校验、:195-207 链接安装）+ `engine/EngineModules.kt`（:33-39 BROWSER/SSH switchable）+ `ui/panel/BrowserCapture.kt`（PixelCopy/MediaCodec/pdf）+ `ui/panel/BrowserSession.kt`（:107-141 when 分派七工具）
9. `$ROOT/docs/design/文件树面板-实现规格.md`（桌面规格：gitStatusByPath、file-watcher 非递归 + 300ms 防抖、右键 8 项、readTextFile 256KB/readMediaPreview 4MB、canOpenLocalFileManager 桌面门）+ `预览面板-实现规格.md` + `$ROOT/tools/{device.sh,shot.sh,rec.sh,enginelog.sh,env.sh,build-release.sh}` + `$ROOT/docs/UPGRADE-RUNBOOK.md`（§六推送表）
10. `~/.zcode-p26/termux-tools-cache/git_2.56.1-1_aarch64.deb`（**拆包实证**：/libexec/git-core/ 全清单——git-remote-http 2,110,904B ELF、git-remote-https→git-remote-http 符号链接、git-submodule/git-sh-setup/git-sh-i18n 脚本、百余个 multi-call 符号链接；git-remote-http DT_NEEDED 七项实测）
11. `~/.zcode/workspace/3c330e53-…/research-filetransfer-efficiency.md`（321 行：A.1 九条传输路径、A.3 rsync、A.4 开发机脚本、A.5 实测耗时表、B.2 isogit 边界、D.1/D.2 缺口清单）

### 涂鸦竖屏线 TANGZHUO12/zcode-android@932ce9d（GitHub raw/API 拉读）

12. `engine/git-core/README.md`（25 行：生成 vs 手写分工 + 手机摆法）+ `engine/git-core/git-remote-https.mjs`（774 行头 80 行：Node 智能 HTTP 协议、pkt-line、v0/v2、credential fill、护栏纪律、ZCODE_GIT_HELPER_TRACE）
13. `engine/git-tools.mjs`（258 行全文：prepareGitTools 四件迁移——清 MCP 登记/令牌迁移不丢底线/默认配置五项含 user.name 段错误教训/hooksPath 空目录）
14. `tools/native/gitremote.c`（90 行全文：ELF 启动器，bad interpreter 实测注释，argv[0] 分流 node/bash）+ `tools/build-git.py`（336 行头 50 行：**不用 Termux git 的理由——6.5MB vs 1.75MB**，NDK 27.2.12479018，run-command.c 补丁）
15. `android/.../engine/EngineEnv.kt`（:116-125 GIT_EXEC_PATH=files/bin、GIT_TEMPLATE_DIR、ZCODE_BASH、「证书不用给：https 走 Node」）
16. `engine/skills/git/SKILL.md`（108 行全文：真 git 命令表/只 https/令牌/推送确认/钩子/边界表/排错表 9 行）
17. `android/.../ui/conversation/Artifacts.kt`（159 行全文：ArtifactReferences 四写法 + ArtifactCards 三动作）+ `ui/panel/FileActions.kt`（125 行全文：share FileProvider+ACTION_SEND / saveToDownloads 权限规矩+唯一序号+主线程 Toast）
18. `engine/browser-mcp.mjs`（竖屏版：:4-8 工具史、:35 超时表、browser_screenshot 描述+参数、document_screenshot/document_pdf）+ `ui/panel/BrowserCapture.kt`（691 行头 100 行：截图三条路/录屏/PDF/产物按会话）+ `OffscreenPageRenderer.kt`（259 行）+ `DocumentViewer.kt`（335 行头 75 行：viewer assets 虚拟域名/不联网/allowedRoots/mode=shot）+ `DocumentPdfExport.kt`（376 行头 70 行）
19. `git/trees/932ce9d?recursive=1`（2787 文件：viewer assets 214、git-core 30、tools/native 14、竖屏独有 23 kt）

### DSH-Android（jackwener/DSH-Android@main，★1189）

20. `docs/ENGINE-CONTRACT.md`（630 行：§3 capability channel——ToolDescriptor/ToolResult/risk 映射/§3.1 超时取消六条纪律/静态描述纪律；§4 dsh 侧职责）+ `docs/AGENT-SCREEN-V2.md`（142 行：§3.3 ML Kit 中文+拉丁 bundled ~8MB、稳定编号、只发差异、防打转表、后台屏、hand_to_user）
21. `core/capability/ScreenOcr.kt`（47 行全文：ML Kit ChineseTextRecognizerOptions、OcrLine 坐标、行排序、SPARSE=4 触发线）+ `tools/ScreenTools.kt`（650 行头 120 行）+ `tools/FileTools.kt`（514 行：十工具 + 风险级 + Shizuku 私存储）+ `tools/DocText.kt`（82 行全文：pdfbox-android + Office XML 正则 + 扫描件提示）+ `tools/Images.kt`（37 行全文：≤1280px JPEG q80）+ `tools/MediaTools.kt`（56 行）+ `CapabilityHub.kt`（334 行头 110 行：唯一闸门 + allTools + 静态描述）+ `js/packages/plugin-device/index.js`（331 行头 100 行：socketpair 注册/审批/图片块）

### DSHBox（WSK-build/DSHBox@HEAD，★853）

22. `ui/files/InboundShare.kt`（121 行全文：ACTION_SEND/SEND_MULTIPLE/VIEW 三入口、EXTRA_STREAM 三形态 + clipData 双收、自身 FileProvider 忽略、显示名净化）+ `util/ShareArea.kt`（144 行头 50 行：公共共享区 + MANAGE_EXTERNAL_STORAGE）+ `documents/ContainerDocumentsProvider.kt`（421 行头 60 行：SAF 文档根、保护模型、视图完整性拒绝）+ `ui/files/WorkspaceTransferRunner.kt`（428 行）+ `git/trees/HEAD`（2354 文件：files/ viewer/ util/ 全景）

### ZCode 上游（$ROOT/upstream/ZCode @ v4.0.0 基线）

23. `packages/shared/src/channels.ts:108-226`（ServiceChannels 全表：Git/FileWatcher/MediaPreview/PromptAttachmentTransfer…）+ `packages/services/src/node.ts`（:2771 createGitService、:3090 register(IFileWatcherService)、:2969 mediaPreview）+ `packages/server/src/stdioServices.ts`（64 行：createLocalServices 统一入口）
24. `packages/services/src/fileWatcher/{fileWatcher.ts,fileWatcherService.ts}`（watch 非递归/递归 + onDynamicChange；150ms 防抖 + 身份校验）+ `git/git.ts`（IGitService：refresh/stage/commit/…）+ `git/providers/gitCommandProvider.ts`（resolveGitBinary + filter-driver 加固）
25. `packages/ui/src/workspace-file-tree/gitStatus.ts`（loadWorkspaceFileTreeGitStatus）+ `file-menu/CONTRACT.md`（系统应用只查本机真实文件/saveFile 唯一保存端口/50MiB/候选缓存 10 分钟）+ `lib/{zcodeFileCitation.ts,assistantFileReferences.ts}` + `v4/assistantPreviewCards.ts`（终态行 + 最新行 + changedFilePaths）
26. `apps/zcode-cli/packages/{pdf,pptx,spreadsheets}-plugin/skills/*/SKILL.md`（`::zcode-file-citation{path=… purpose="output"}` HARD REQUIREMENT + source/output 之分 + artifact_kind/page_number/slide_number 细粒度）+ `core/src/tool/handlers/`（Read/Write/Edit/Glob/Grep/Bash/WebFetch/WebSearch/NodeRepl/read-image/read-pdf/read-video 全景）
27. `packages/server/src/entry-http.ts` + QCode engine.zip 解剖交叉验证（见 7）

### Termux 软件源（2026-12-11 实测）

28. `packages.termux.dev/apt/termux-main/dists/stable/main/binary-aarch64/Packages.gz`（740KB 索引拉读）：**rsync 3.5.2**（307,496B / 656KB / Depends 十项）、librsync 2.3.4、**tesseract 5.5.5**（9,755,684B / 28.6MB / Depends 十二项）、libpopt 1.19（136KB）、xxhash 0.8.4（420KB）、openssl-tool（972KB）、liblz4 1.11.1（372KB）+ 本地缓存 `~/.zcode-p26/termux-tools-cache/Packages.gz` 双核 + git_2.56.1 deb 拆包（见 10）

### 社区生态检索

29. `gh api repos/jackwener/DSH-Android`（★1189、pushed 12-01、main）+ forks 列表（140 个）+ `gh search repos DSHBox`（WSK-build/DSHBox ★853、Nexus-Aethra ★36、wangyingjie-wyj ★1）+ fellow99 检索（fellow99/pi-desktop-ark ★2 等——**fellow99 的 DSH 垫片 fork 未在本次检索中直接命中**，t1/t5 引用的「fellow99 版零补丁哲学」出自内部文档交叉验证，本次未独立复核【推测：垫片纪律对 11 项缺口的增量价值低——S1-S5 是 toolset-order/git-snapshot/环境变量类垫片，与文件传输面交集小】）
30. ML Kit：DSH AGENT-SCREEN-V2.md §3.3 的「bundled 中文模型约 +8MB」为实证口径（ChineseTextRecognizerOptions API 形态由 ScreenOcr.kt 47 行实证）；developers.google.com 直连超时（本次网络），未独立复核 gradle 坐标版本号【推测：com.google.mlkit:text-recognition-chinese 16.x】

---

*报告完。十一项缺口：九项半有社区现成答案（涂鸦竖屏线 1.6.2 供 git/交付/截图三件、DSH-Android 供能力桥/OCR/文件工具蓝本、Termux 供 rsync/git-remote-http/SAF 生态、ZCode 上游供频道/规格/citation 约定），两项要自己写集成（缺口 5 桥泛化可推迟、缺口 9 ML Kit 接桥）。建议按「清理（#1/#10/#11，~2 天）→ git（#3/#4，~3-4 天）→ 互传（#6/#7/#2，~3-5 天）→ 画面+OCR（#8/#9/#5，~3-5 天）」四批走。*