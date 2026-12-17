---
name: android-cli
description: 在这台安卓手机的 App 里跑命令行时用。说明本机有哪些工具（files/bin 里有 node、rg、bash、curl、wget、git、zip、tar、make、jq、tmux、ssh、adb 等一大套，外加系统 toybox）、哪些没有（python3、xz、busybox、JDK），以及几条限制（能读写哪些地方、什么程序不能运行）。要在手机上编安卓 App 用 zc（见 android-build 技能）。
---

# 本机的命令行环境

这是一个安卓手机上的 App，服务端和智能体跑在 App 自己的进程里。PATH 里能用的有三部分：

1. **App 自带的 `files/bin`（PATH 首位，最常用都在这）**：`node`（24.x）、`rg`（ripgrep）、`bash`（5.2），以及一套完整的 GNU 工具链——coreutils 全家（`ls`、`cat`、`cp`、`mv`、`rm`、`head`、`tail`、`sort`、`cut`、`tr`、`od`、`stat`、`dd`、`shuf`、`truncate`…约两百个）、`curl`（8.23）、`wget`（1.25）、`git`（2.56，含 `ssh-keygen`、`git-upload-pack` 这些配套）、`zip`/`unzip`（Info-ZIP，可打包可解压）、`bzip2`/`zstd`/`gzip`/`tar`、`patch`、`make`（4.4）、`jq`、`fd`、`ssh`/`scp`/`sftp`、`tmux`、`htop`、`nano`、`tree`、`socat`、`strace`、`lsof`、`less`、`watch`、`file`、`dos2unix`、`adb`（1.0.41）和 `fastboot`、net-tools（`ifconfig`/`route`/`arp`）、iproute2（`ip`/`ss`/`netstat`）、`awk`/`gawk`、`mksh`/`dash`
2. 安卓系统自带的 `/system/bin`：toybox 提供约两百个常用命令，外加独立的 `unzip`、`sh`，以及 `pm`、`settings`、`getprop`、`logcat` 这些安卓命令
3. `/system/xbin`（通常为空）

`command -v ls` 可能显示 `/bin/ls` 或 `/sbin/ls`：在安卓上这些目录都指向 `/system/bin`，是同一个程序，正常。

**没有**：`python3`（要跑 Python 用 `python_run` 工具，见 python-run 技能，有 requests、openpyxl、Pillow 这些）、`xz`、`busybox`、任何 JDK / gradle / Android SDK（编 App 用 android-build 技能的 zc 工具链）。

## 规则

- 命令直接写名字就行（`ls`、`cat`、`curl`…），不需要 `/system/bin/` 或 `files/bin/` 前缀。`[[ -x 文件 ]]`、`[ -r 文件 ]`、`type`、`command -v`、`which` 都能用。
- **curl 必须直接写名字，绝不要写绝对路径**：部分系统（2026-12-08 OPPO Find N5 / ColorOS 实测）的 `/system/bin/curl` 是坏的（链接的 BoringSSL 缺 `EVP_MD_CTX_create` 符号，一跑就 abort），而 PATH 首位恒为 App 自带的 `files/bin`，直接写 `curl` 用到的是自带的好版本（8.23）。`/bin`、`/usr/bin` 在安卓上都指向 `/system/bin`，所以 `/bin/curl` 同样是坏的。也不要在脚本里改 PATH 把系统目录排到前面——那会把好 curl 顶掉。判断 `command -v curl` 落在 `files/bin` 就是好的。
  - **PATH 首位由引擎保证**（2026-12-12）：QCode 服务端的 login-shell 环境捕获会往 PATH 上拼一个通用系统默认串（`/usr/local/sbin:…:/bin`，给桌面/GUI 拉起的进程兜底用）。安卓上引擎已把这个默认串降级成兜底——排在 `files/bin` 之后而不是之前，所以 `files/bin` 稳定第一。
  - **万一默认串又跑到前面**（`command -v curl` 落在 `/bin` 或 `/usr/bin`、或 curl 一跑就 `EVP_MD_CTX_create` abort）：兜底用 App 自带的全路径 `/data/user/0/com.qcode.zcode/files/bin/curl`。文件护栏**放行**它——`files/bin/curl` 是指向原生库目录的符号链接，护栏解析真实路径后落在只读放行根（`/data/app`），不算受保护目录（2026-12-12 N5 实测 offendingPath 返回 null）。其它命令同理（`files/bin/<命令>`）。
- **要在手机上编安卓 App**：用 `zc init` / `zc build` / `zc install`（还有 `aapt2`、`javac`、`d8`、`apksigner`），做法和限制见 android-build 技能。只能编纯 Java 8 的 App。
- 读写文件只能在 App 自己的目录（所有工作区都在里面，`~` 也算）和 `Download` 里；`files/bin`、`files/engine`、`files/build-tools`、`files/signing`、`files/chaquopy`、`files/chaquopy-ext`（内置 Python 的运行时和包）这些是只读的受保护目录，命令里提到它们会被直接拒绝（退出码 126）。
- **有一道命令底线**：递归删掉整个 `Download` 文件夹、删光工作区或主目录、往块设备写、重启、恢复出厂、fork 炸弹、把下载的内容直接交给 shell 执行——这几类永远不会运行（用户同意也不行），退出码 126，输出里有「命令底线」。不要换写法去绕，如实告诉用户，提出更小范围的做法（删具体的文件或子目录是可以的）。
- 临时文件放 `$TMPDIR`（已经指到 App 自己的临时目录）。安卓上没有 `/tmp`、`/var/tmp`，别往那里写。
- **可执行文件都能跑**：files/bin 里自带的没问题；运行时放进数据目录的可执行文件（下载的、复制过去的）也能直接执行（2026-12-08 在 A2Turbo 实测：把 curl 复制到 `$TMPDIR` 加执行权限后正常运行）。脚本当然没问题：`node 脚本.mjs`、`bash 脚本.sh`、`python 脚本.py`（经 python_run）都能跑。个别命令被系统拒（Permission denied）多半是 SELinux 域限制，不是命令坏了。
- 不要用 `busybox`：没有这个命令；就算从哪弄来了，它的命令在本机上也可能被系统杀掉并连带丢掉整条命令的输出。
- 搜索文件内容优先用 `rg`（快、支持正则），不要用 `grep -r`。
- 需要 JS 脚本时用 `node`（`node -e '…'` 或写成 .mjs 再跑）。没有 `python` 命令；要跑 Python 用 `python_run` 工具（见 python-run 技能）。
- 下载直接用 `curl -fsSL <url> -o 文件` 或 `wget <url>`（都自带）。
- 打包压缩：`zip`/`unzip`、`tar -czf`/`tar -xzf`、`zstd`、`bzip2` 都有，按需选。`.xz` 没有（改用 gzip/zstd）。
- `git` 自带（2.56，见 git 技能）；要连接 GitHub 这类远端，凭据配置见 git 技能的说明。
- 读 `/proc/version` 这类内核文件会被系统拒绝（Permission denied），这是正常的，不是命令坏了。
- **网络异常先查代理**：App 配置的代理会以 `HTTP_PROXY` / `HTTPS_PROXY` / `NO_PROXY` 注入每条命令（`NODE_USE_ENV_PROXY` 让 node 的 fetch 也走代理）。某个站点连不通/超时时，先 `env | grep -i proxy` 看是否走了代理再下结论——代理挂了所有 HTTPS 都会挂，不是目标站的问题。

## Root 权限（设置 → 权限 → Root 权限）

设备已 root（Magisk / KernelSU）且 App 设置里开了「Root 权限」（对应环境 `QCODE_ROOT=1`）时，命令里可以 `su -c` 提权：

```bash
su -c id                            # 标准写法，输出 uid=0(root) 即成功
su 0 id                             # 明确 uid 0
su --preserve-environment -c '…'    # Magisk 保留环境变量（PATH / LD_LIBRARY_PATH 不丢，能继续用 files/bin 的命令）
env su -c '…'                       # env 前缀包装同效
```

什么时候用：读/写其他 App 的私有目录、改系统属性（`setprop`）、操作 `/data/local/tmp`、`pm` 深度操作、看被 SELinux 挡住的系统文件——这些普通 uid 做不了。

- **第一次 `su` 会弹 root 管理器的授权框**，允许/拒绝由用户在弹窗里点，App 管不了；被拒就是被拒，不要换写法重试，告诉用户去管理器里放行。
- **护栏不免检**：护栏对 su 包装的命令会剥掉前缀（rootUnwrap）检查内层——命令底线（`rm -rf /sdcard` 这类灾难命令）和路径检查照常生效。**su 只是提权，不是越权通行证。**
- 认的写法：`su -c` / `su 0 -c` / `su root -c` / `su sh -c` / `su <命令>`，可加 env / command / exec / nohup 前缀包装，以及 Magisk 扩展参数（`--preserve-environment` / `-m` / `-mm` / `-g <组>` / `-G <组>` / `-t <uid>` / `-U <uid>`）。其他花式写法剥不开，内层检查不到就整条拒。
- 详细机制与真机实测记录（Magisk 31.1）见 sshd 技能的「Root 提权」节。
- 系统自带命令是 toybox 提供的，参数比 GNU 的少：`--version`、`-P` 这类常见参数可能不支持；不过 files/bin 里的 GNU 版本参数齐全，同名命令优先用到的是 files/bin 那份。命令失败先看退出码和 stderr。

## 已验证可用（2026-12-08，A2Turbo 真机 App 的 SSH shell 里实测执行）

curl 8.23.0、git 2.56.1、zip（Info-ZIP）、wget 1.25.0、make 4.4.1、jq 1.8.2、tmux 3.8、adb 1.0.41、patch 2.8.1、fd 10.5.2 全部能执行；
整套 coreutils、tar/gzip/bzip2/zstd/unzip、ssh/scp/sftp/ssh-keygen、htop、nano、tree、socat、strace、lsof、awk、file 同批在列；
python3、xz、java、gradle 没有（javac/aapt2/d8/apksigner 走 android-build 技能的构建工具，不在 files/bin）。
（2026-12-05 P26 上验证过的系统 toybox 命令清单继续有效。）
