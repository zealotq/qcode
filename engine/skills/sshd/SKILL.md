---
name: sshd
description: 这台手机内置的 SSH 服务器（sshd，端口 8022）——电脑怎么连进来、登录用户名是什么、files/b 是什么、公钥放哪。
---

# 内置 SSH 服务器（sshd）

这台手机跑着一个内置的 OpenSSH 服务器（sshd，Termux 打包的 OpenSSH 10.6），让电脑能 ssh 进来。
由引擎的 `ssh-bridge.mjs` 在「设置 → 权限 → SSH 服务器」打开时拉起（sshd 是引擎的 detached 子进程）。

## 怎么连进来

```bash
# 电脑上（手机 USB 连着电脑时，先转发端口）
adb forward tcp:8022 tcp:8022
ssh -p 8022 u0_aNNN@127.0.0.1

# 电脑经 Tailscale 远程连（不用 USB，sshd 监听所有接口，tailnet IP 直连）
ssh -p 8022 u0_aNNN@100.x.x.x    # 手机的 Tailscale IP
```

**登录用户名必须是 `u0_aNNN`**（这台手机 App 的 uid 用户名，用 `id -un` 查，形如 `u0_a132`）——
**不是电脑的用户名，也不是 root**。原因：termux-packages 的 openssh 打了 `auth.c.patch`，sshd 用
`getpwuid(getuid())` 找用户；Android 没有 `/etc/passwd`，Bionic 给 app uid 合成 `u0_aNNN` 条目。
客户端传别的用户名，sshd 的 `allowed_user` 检查对不上就拒（`invalid user`）。

端口 **8022**（不是 22）：termux-packages 对 sshd_config 的补丁写死的，Android 普通 app 绑不了 <1024。

**sshd 监听所有接口**：sshd_config 的 ListenAddress 全注释，OpenSSH 默认监听所有本地地址
（sshd_config(5)："The default is to listen on all local addresses"）——所以 Tailscale 的 tailnet IP、
局域网 IP 都能直连 8022，不用 adb forward。安全性靠 authorized_keys 公钥认证。

## 公钥放哪

`files/home/.ssh/authorized_keys`（sshd_config 的 `AuthorizedKeysFile` 指这个绝对路径）。
把电脑的公钥（`~/.ssh/id_ed25519.pub`）追加进去即可。`StrictModes no`（App 目录的权限挑不出 700/600）。

## files/b 是什么（sshd 的 shell fallback）

`files/b` 是一个符号链接 → `files/bin/bash` → `libbash.so`。它是 **sshd-session 的 shell fallback**：
sshd-session 里 Termux bash 字符串（偏移 0x16911，40 字符槽位）被字符串替换成 `files/b`——因为
`files/bin/bash` 的绝对路径 `/data/data/com.qcode.zcode/files/bin/bash` 是 44 字符，超过 40 字符槽位，
所以用 33 字符的短符号链接 `files/b`。

sshd 的 `allowed_user` 在公钥查询之前 `stat` 这个 shell，**不存在就报
`not allowed because shell … does not exist` 直接拒**。`files/b` 由 `EngineInstaller.linkTools()` 每次启动
自动重建（覆盖安装不丢）。如果 sshd 报 shell 不存在，先查 `files/b` 在不在。

## 排查

```bash
# sshd 状态（引擎写的）
run-as com.qcode.zcode cat files/run/ssh-status.json
# sshd 进程
run-as com.qcode.zcode sh -c 'ps -A | grep sshd'
# 引擎日志里的 ssh bridge 行
run-as com.qcode.zcode sh -c 'grep "ssh bridge" files/logs/engine.log'
# sshd 配置（运行时生成，含 SetEnv LD_LIBRARY_PATH/PATH）
run-as com.qcode.zcode cat files/run/sshd_config
# 手动诊断（-ddd，连一次再读日志）
run-as com.qcode.zcode sh -c 'LD_LIBRARY_PATH=<nativeDir> SSHD_PATH=<nativeDir> HOME=/data/data/com.qcode.zcode/files/home files/bin/sshd -ddd -p 8022 -o HostKey=… -o SshdSessionPath=<nativeDir>/libzcode-sshd-session.so -o SshdAuthPath=<nativeDir>/libzcode-sshd-auth.so -f files/run/sshd_config > files/logs/sshd-debug.log 2>&1 &'
```

`nativeDir` = `/data/app/~~<随机>/com.qcode.zcode-<随机>/lib/arm64`（每次覆盖安装变）。**直接 `echo $ZCODE_NATIVE_DIR` 就有**
（引擎注入的环境变量）；也可从 engine.log 或 `files/run/sshd_config` 的 SetEnv 行里取。

## Root 提权（设置 → 权限 → Root 权限）

root 开关开了之后（`QCODE_ROOT=1`），登录 shell 里可以 `su -c` 提权（设备要已 root + root 管理器
——Magisk/KernelSU——允许 QCode 的 su 请求，弹窗由 root 管理器决定，App 不管）：

```bash
su -c id                    # 标准写法
su 0 id                     # 明确 uid 0
su --preserve-environment -c '…'   # Magisk 保留环境变量
env su -c '…'               # env 前缀包装
```

文件护栏对 su 包装的命令**剥掉 su 前缀再检查内层命令**（rootUnwrap）——**su 只是提权，不是免检**：
内层命令照常过命令底线（`rm -rf /sdcard` 这类灾难命令照拦）和路径检查。rootUnwrap 认的写法：
`su -c` / `su 0 -c` / `su root -c` / `su sh -c` / `su <命令>`，加前缀包装（env / command / exec / nohup）
和 Magisk 扩展参数（--preserve-environment / -m / -mm / -g <组> / -G <组> / -t <uid> / -U <uid>）。

真机实测（elish，Magisk 31.1）：App 进程（untrusted_app 域）里直接 `su -c id` 成功
（`uid=0(root) context=u:r:magisk:s0`）——Magisk ≥25.2 加了 `allow untrusted_app su_file:file execute`，
不需要 sh 中转。

## 已知局限

- **登录 shell 里 `id`/`uname` 可能报 `libandroid-support.so not found`**：Termux 命令的依赖库靠
  `LD_LIBRARY_PATH` 兜底，sshd_config 的 SetEnv 补的是 sshd 主进程的环境，登录 shell 子进程偶尔丢。
  用全路径或 `files/bin/` 里的命令能绕。
- **sftp 子系统**：sshd_config 的 `Subsystem sftp` 写死 Termux 路径（`/data/data/com.termux/files/usr/libexec/sftp-server`），
  但 ssh-bridge 运行期把它改写到 nativeLibraryDir 的 `libzcode-sftp-server.so`（2026-12-11）——**sftp/scp 可用**
  （不依赖装 Termux；和 SshdSessionPath/SshdAuthPath 覆盖到 nativeDir 是同一套办法）。
- **cgroup freezer**：sshd 是引擎的 detached 子进程，App 进后台时 cgroup freezer 可能冻住它 →
  第二次连接 banner 超时（detached 只改进程组不改 cgroup，待真机验证）。