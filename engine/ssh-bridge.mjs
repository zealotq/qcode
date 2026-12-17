#!/usr/bin/env node
// 内置 SSH 服务器（sshd）的桥：引擎进程里起一个 sshd 子进程，让电脑能 ssh 进 P26。
//
//   电脑 ──ssh -p 8022──→ P26 的 sshd（本模块起的子进程）──→ bash shell
//
// 为什么 sshd 要单独一个桥（不像 browser-bridge/python-bridge 那样是回环 socket）：
//   browser-bridge 和 python-bridge 都是「引擎 ↔ 界面进程」的回环转发（界面进程拿着 WebView / Python 进程）。
//   sshd 不一样：它是一个独立的守护进程，自己监听 8022 端口、自己 fork 子进程处理连接。本模块只负责
//   「把它起起来、把 host key 备好、把状态写进文件给界面进程看」，不参与 SSH 协议本身。
//
// sshd 找 sshd-session/sshd-auth 的路径是编译时写死的（/data/data/com.termux/files/usr/libexec/…），
// 但 OpenSSH 9.8+ 的 sshd_session_path() 先查 SSHD_PATH 环境变量。所以起 sshd 时设 SSHD_PATH 指到
// engine/ssh/libexec/（fetch-termux-tools.py 从 Termux 的 openssh 包里抽出来的）。
//
// sshd_config 里写死了 Termux 的路径（Include/Subsystem/ModuliFile），但 sshd 对找不到的 Include 容忍
// （跳过），ModuliFile 找不到只影响 DH-GEX（不影响 ed25519/ecdsa 的 host key），Subsystem sftp 找不到
// 只影响 sftp 子系统（不影响 shell 登录）。所以第一版不用 -f，靠 SSHD_PATH + HostKey 就够；
// sftp 子系统 2026-12-11 补上：运行时生成 sshd_config（files/run/）时把 Subsystem sftp 改写到
// nativeDir/libzcode-sftp-server.so——和 sshd-session/sshd-auth 用 SshdSessionPath/SshdAuthPath 覆盖到
// nativeDir 是同一套办法。不改的话 scp/sftp 进设备会 "Connection closed"（sshd 起不了 sftp 子系统）。
//
// 端口 8022（>1024）：Android 普通 app 禁绑 <1024 的端口，8022 是 Termux 的惯例。普通 uid 就能绑，
// 不需要 root。root 只提升权限（绑 22、root shell、读别的 app 数据），不是 SSH 成立的关键。
//
// 状态文件：files/run/ssh-status.json（{ port, pid, startedAt }），界面进程读它显示「SSH 服务器运行中」。

import { spawn, spawnSync } from "node:child_process";
import { createConnection } from "node:net";
import { chmodSync, existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";

const DEFAULT_PORT = 8022;

function writeJson(file, value) {
  mkdirSync(dirname(file), { recursive: true });
  const tmp = `${file}.tmp`;
  writeFileSync(tmp, JSON.stringify(value, null, 2) + "\n");
  renameSync(tmp, file);
}

function portOpen(port) {
  return new Promise((resolve) => {
    const socket = createConnection({ host: "127.0.0.1", port });
    const finish = (ok) => { socket.destroy(); resolve(ok); };
    socket.setTimeout(1000);
    socket.on("connect", () => finish(true));
    socket.on("timeout", () => finish(false));
    socket.on("error", () => finish(false));
  });
}

/**
 * 起 sshd。[enabled] 是「设置 → 权限 → SSH 服务器」开关（引擎启动时由环境变量 QCODE_SSH 给出）。
 * 返回 Promise<{ port, pid }>。
 *
 * sshd 的启动参数：
 *   -D                    前台运行（不 daemonize，引擎能管着它）
 *   -p 8022               端口（>1024，普通 uid 可绑）
 *   -o UsePrivilegeSeparation=no   普通 uid 不用降权（privsep 要 root）
 *   -o UsePAM=no          安卓上没有 PAM
 *   -o UseLogin=no        不用 login
 *   -o HostKey=<…>        host key（首次启动时生成到 ~/.ssh/）
 *   -o PidFile=<…>        pid 文件
 *
 * 环境变量：
 *   SSHD_PATH=<engine>/ssh/libexec   sshd 找 sshd-session/sshd-auth 的路径
 *   HOME=<home>                      sshd 找 ~/.ssh/authorized_keys
 */
export function startSshBridge({ home, engineDir, enabled, log }) {
  if (!enabled) {
    log("ssh bridge: disabled (QCODE_SSH != 1)");
    return Promise.resolve({ port: 0, pid: 0 });
  }

  const sshDir = join(engineDir, "ssh");
  // 2026-12-07 阶段 1 重构：sshd-session/sshd-auth/sftp-server/ssh-keysign 从 engine/ssh/libexec/
  // （app_data_file，Android 10+ W^X 拒 exec，Gentoo #941234 同款）挪进 nativeLibraryDir
  // （apk_data_file 标签，可执行），改名 libzcode-*.so（fetch-termux-tools.py 的 SSH_RES）。
  // sshd 用 SshdSessionPath/SshdAuthPath 指到 nativeLibraryDir 里的 libzcode-*.so。
  const nativeDir = process.env.ZCODE_NATIVE_DIR;
  // filesDir：engineDir 是 filesDir/engine/<版本>，所以 filesDir = dirname(dirname(engineDir))。
  // binDir = filesDir/bin（EngineInstaller 建的命令链接）；runDir = filesDir/run（状态文件）。
  // 不能用 dirname(engineDir)——那是 files/engine，不是 filesDir。
  const filesDir = dirname(dirname(engineDir));
  const binDir = join(filesDir, "bin");
  const runDir = join(filesDir, "run");
  const statusFile = join(runDir, "ssh-status.json");
  const sshdBin = join(binDir, "sshd");
  const sshKeygenBin = join(binDir, "ssh-keygen");
  const sshDirHome = join(home, ".ssh");

  if (!sshdBin || !existsSync(sshdBin)) {
    log(`ssh bridge: ${sshdBin} missing (files/bin/sshd 链接没建？)`);
    return Promise.resolve({ port: 0, pid: 0 });
  }
  if (!nativeDir) {
    log("ssh bridge: ZCODE_NATIVE_DIR missing（EngineEnv 没设？）");
    return Promise.resolve({ port: 0, pid: 0 });
  }
  const sshdSession = join(nativeDir, "libzcode-sshd-session.so");
  const sshdAuth = join(nativeDir, "libzcode-sshd-auth.so");
  if (!existsSync(sshdSession) || !existsSync(sshdAuth)) {
    log(`ssh bridge: ${sshdSession} / ${sshdAuth} missing（jniLibs 没打进 APK？）`);
    return Promise.resolve({ port: 0, pid: 0 });
  }

  // 1. host key：首次启动时生成（ed25519 + ecdsa + rsa）。已有就不重新生成。
  //    不用 ssh-keygen -A（它生成到编译时写死的 /data/data/com.termux/files/usr/etc/ssh/），
  //    逐个类型用 -t <type> -f <key> 生成到 ~/.ssh/。
  mkdirSync(sshDirHome, { recursive: true });
  // StrictModes 收口（r8 缺口 6）：sshd_config 写 StrictModes no 是因为 App 目录挑不出 700/600——
  // 但 ~/.ssh 和 authorized_keys 是**我们**放的（host key 在这儿生成、公钥由用户/引擎放），启动期
  // chmod 收一下：~/.ssh 0700 + authorized_keys 0600。这样 safe_path 的 walk（被 Bionic 合成的
  // pw_dir="/data" 截短到只查 app 目录 + /data/data + /data）里 App 自己那几级有了保证——
  // 真翻 StrictModes yes 还差一步真机核 /data/data 的 mode（ColorOS/HyperOS 是不是 0771）。
  chmodSync(sshDirHome, 0o700);
  const authorizedKeys = join(sshDirHome, "authorized_keys");
  if (existsSync(authorizedKeys)) chmodSync(authorizedKeys, 0o600);
  const hostKey = join(sshDirHome, "ssh_host_ed25519_key");
  if (!existsSync(hostKey) && existsSync(sshKeygenBin)) {
    for (const type of ["ed25519", "ecdsa", "rsa"]) {
      const key = join(sshDirHome, `ssh_host_${type}_key`);
      if (existsSync(key)) continue;
      const r = spawnSync(sshKeygenBin, ["-q", "-t", type, "-f", key, "-N", ""], { encoding: "utf8" });
      if (r.status !== 0) log(`ssh bridge: host key ${type} failed: ${(r.stderr || "").slice(0, 200)}`);
    }
    log(`ssh bridge: host keys generated (${existsSync(hostKey) ? "ed25519 ok" : "ed25519 missing"})`);
  }

  // 2. 起 sshd。
  //    Termux 的 sshd（OpenSSH 10.6）编译时没开 PAM/login，UsePrivilegeSeparation 也废弃了（9.8+ 会话拆分），
  //    这三个选项都不传（传了报 Deprecated/Unsupported）。只留 HostKey 和 PidFile。
  //    -f 指到我们自己的 sshd_config（engine/ssh/etc/ssh/sshd_config）：sshd 默认读编译时写死的
  //    /data/data/com.termux/files/usr/etc/ssh/sshd_config，不存在就报错退出。
  //    SshdSessionPath / SshdAuthPath：Termux 编译时把 sshd-session/sshd-auth 的路径写死成
  //    /data/data/com.termux/files/usr/libexec/…，但 OpenSSH 10.6 的 sshd_config 有 SshdSessionPath
  //    关键字（和 PrintMotd/AuthorizedKeysFile 在一起），用它覆盖到 nativeLibraryDir 里的 libzcode-*.so
  //    （2026-12-07 阶段 1：W^X 合规，apk_data_file 标签可执行）。
  //
  //    2026-12-07 阶段 2：sshd_config 里追加 SetEnv（LD_LIBRARY_PATH + PATH）。
  //    do_setup_env 重建子进程环境时只保留白名单变量（USER/LOGNAME/HOME/PATH/SHELL/TERM/…），
  //    LD_LIBRARY_PATH 不在白名单里 → 登录 shell 里丢了 → id/uname 等 Termux 命令 CANNOT LINK
  //    （libandroid-support.so 找不到）。PATH 也是（Termux 编译时 --with-default-path 写死成
  //    /data/data/com.termux/files/usr/bin，不存在）。SetEnv 在 do_setup_env 的最后设置（覆盖 PATH），
  //    所以用它把两个变量补回去。nativeLibraryDir 每次覆盖安装变，所以 sshd_config 在运行时生成
  //    （files/run/sshd_config），把 nativeDir 写进 SetEnv。
  const sshdConfigSrc = join(sshDir, "etc", "ssh", "sshd_config");
  const sshdConfigRun = join(runDir, "sshd_config");
  if (existsSync(sshdConfigSrc)) {
    const base = readFileSync(sshdConfigSrc, "utf8");
    const binDir = join(filesDir, "bin");
    // sftp 子系统：模板里 `Subsystem sftp` 写死的是 Termux 前缀路径（/data/data/com.termux/files/usr/libexec/sftp-server，
    // 机器上不存在），scp/sftp 进设备时 sshd 起不了这个子系统 → "Connection closed"。改写到 nativeLibraryDir 里的
    // libzcode-sftp-server.so（fetch-termux-tools.py 从 openssh-sftp-server 包抽的，W^X 合规可执行；和上面
    // sshd-session/sshd-auth 用 SshdSessionPath/SshdAuthPath 覆盖到 nativeDir 是同一套办法）。nativeDir 每次覆盖
    // 安装变，所以和 SetEnv 一样在运行时生成 sshd_config 时一并改写。
    const sftpServer = join(nativeDir, "libzcode-sftp-server.so");
    const withSftp = base.replace(/^Subsystem\s+sftp\s+.*$/m, `Subsystem\tsftp\t${sftpServer}`);
    const generated = `${withSftp}\nSetEnv LD_LIBRARY_PATH=${nativeDir}\nSetEnv PATH=${binDir}:${nativeDir}:/system/bin:/system/xbin\n`;
    mkdirSync(runDir, { recursive: true });
    writeFileSync(sshdConfigRun, generated);
    log(`ssh bridge: sshd_config generated（Subsystem sftp→${sftpServer} + SetEnv LD_LIBRARY_PATH/PATH）`);
  } else {
    // 生成路径收口（r8 缺口 5 ①a）：模板缺失时原来**静默**回退到 sshdConfigSrc（也没有 SetEnv/sftp 改写）
    // → 登录 shell 丢 LD_LIBRARY_PATH/PATH（Termux 命令 CANNOT LINK）+ scp/sftp "Connection closed"。
    // 记一行进 engine.log，装机时一眼看到（s3-checkup 实证过这个坑的亲戚：fetch 重跑冲掉手工定制）。
    log(`ssh bridge: WARNING sshd_config template missing (${sshdConfigSrc})——回退 sshd 编译期默认（无 SetEnv/sftp 改写）`);
  }
  const sshdConfig = existsSync(sshdConfigRun) ? sshdConfigRun : sshdConfigSrc;
  const args = [
    "-D",
    "-p", String(DEFAULT_PORT),
    "-o", `HostKey=${hostKey}`,
    "-o", `PidFile=${join(runDir, "sshd.pid")}`,
    "-o", `SshdSessionPath=${sshdSession}`,
    "-o", `SshdAuthPath=${sshdAuth}`,
  ];
  if (existsSync(sshdConfig)) args.push("-f", sshdConfig);
  const env = {
    ...process.env,
    SSHD_PATH: nativeDir,
    HOME: home,
  };

  let child;
  // sshd 的 stderr 收集：起来失败时（5 秒内端口没开）把最后一段错误写进日志，
  // 不然只看到「did not come up」不知道 sshd 为什么没起来（2026-12-08 修 P1：原来这里引用了一个
  // 从未定义的 stderr 变量，超时路径自己抛 ReferenceError）。stderr 用 pipe 收，同时挂一个排空
  // 监听防止 pipe 缓冲（64 KB）满了阻塞 sshd——sshd -D 的 stderr 输出量很小，排空只是保险。
  let sshdStderr = "";
  try {
    // 2026-12-07 阶段 3：detached + unref + stdio ignore。
    // 它们管什么（2026-12-11 归因修正，r8 缺口 4）：detached（setsid）让 sshd 脱离引擎的进程组、
    // unref 让引擎退出不等 sshd、stdio ignore 让 sshd 的输出不占引擎的 pipe（64KB）阻塞 sshd——
    // 都是「进程组 / pipe / 退出连带」的管理，**不是**「防冻结」的管理。
    // 防冻结靠什么：AOSP cached-apps freezer 按 **cgroup** 冻、只冻 cached 态的 app；:engine 有 FGS
    // （SPECIAL_USE 前台服务）→ app importance 不是 cached → cgroup 不进 frozen 组，sshd 继承 :engine
    // 的 cgroup → 跟着不冻（M4 真机验证过「不冻」）。旧注释把「防冻结」归功 detached 是过度声明
    // （detached 只改进程组、不改 cgroup），真正防冻结的是 FGS。
    // FGS 管不了的两个例外：厂商 greeze（OPPO/HyperOS 按 UID 冻——电池白名单是 sshd 稳定性的前提，
    // OPPO 抖动根因已证）+ phantom process killer（子进程超 32 杀，22 进程家族余量 9）。A14+「全冻时
    // 杀 TCP socket」正是 banner 超时的机制。看门狗（下面）是 greeze/phantom 杀了 sshd 时的 App 侧救回。
    // 2026-12-08：stderr 从 ignore 改成 pipe（收集错误供超时日志用），stdout 仍 ignore。
    child = spawn(sshdBin, args, { env, stdio: ["ignore", "ignore", "pipe"], detached: true });
    child.stderr.on("data", (chunk) => {
      sshdStderr += chunk;
      if (sshdStderr.length > 4096) sshdStderr = sshdStderr.slice(-2048);
    });
    child.stderr.on("error", () => {});
    child.unref();
  } catch (error) {
    log(`ssh bridge: spawn failed: ${error && error.message}`);
    return Promise.resolve({ port: 0, pid: 0 });
  }

  // ⑤ sshd 看门狗（r8 缺口 11）：sshd 是 detached 的独立进程——运行期被杀（phantom process killer /
  // 厂商 greeze / OOM / 误杀）没人重拉，ssh-status.json 成孤儿、电脑连不上 8022。RestartPolicy 同款退避
  // （壳层 EngineController.lost 已复刻过一遍同参数）：每 30s 探一次端口，死了重拉 sshd，退避 1/2/4s，
  // 熔断 3 次/10min（连拉 3 次起不来就放弃，等手动/引擎重启）。静止成本 = 一个 unref 的 30s timer。
  //
  // onTaskRemoved 取舍登记：EngineService.onTaskRemoved 停整个 :engine——sshd 是 detached（引擎死了它
  // 还活着、继续听 8022）。「划掉 App 连 sshd 一起停」是产品决策（DSH 无 sshd、没有现成答案），当前取舍
  // 是 (b) sshd 跟引擎共存亡：划掉 App 后 ssh 还能进其实是特性（远程调试场景）。看门狗只管「引擎活着时
  // sshd 被杀」；引擎停了 sshd 成孤儿的情形不在这里救（statusFile 没了但 8022 还活着 → 记 orphan）。
  const WATCH_INTERVAL_MS = 30_000;
  const WATCH_BACKOFF_MS = [1_000, 2_000, 4_000];
  const WATCH_BREAKER_COUNT = 3;
  const WATCH_BREAKER_WINDOW_MS = 10 * 60_000;

  function launchSshd() {
    const c = spawn(sshdBin, args, { env, stdio: ["ignore", "ignore", "pipe"], detached: true });
    c.stderr.on("data", () => {}); // 排空（防 64KB pipe 满阻塞 sshd）；看门狗重拉不需要收集错误
    c.stderr.on("error", () => {});
    c.unref();
    return c;
  }

  function startWatchdog() {
    let failures = 0;
    let firstAt = 0;
    const timer = setInterval(async () => {
      if (await portOpen(DEFAULT_PORT)) return; // 端口还活着
      const now = Date.now();
      if (now - firstAt > WATCH_BREAKER_WINDOW_MS) { failures = 0; firstAt = now; }
      if (failures === 0) firstAt = now;
      failures++;
      if (failures > WATCH_BREAKER_COUNT) {
        clearInterval(timer);
        log(`ssh bridge: sshd watchdog: ${WATCH_BREAKER_COUNT} 次重拉没起来；熔断打开（等手动/引擎重启）`);
        writeJson(statusFile, { port: 0, pid: 0, startedAt: new Date().toISOString(), reason: "watchdog-breaker" });
        return;
      }
      const wait = WATCH_BACKOFF_MS[Math.min(failures - 1, WATCH_BACKOFF_MS.length - 1)];
      log(`ssh bridge: sshd watchdog: 端口死了，重拉 sshd（第 ${failures} 次，退避 ${wait}ms）`);
      const c = launchSshd();
      await new Promise((r) => setTimeout(r, wait));
      if (await portOpen(DEFAULT_PORT)) {
        log(`ssh bridge: sshd watchdog: 重拉成功（pid ${c.pid}）`);
        failures = 0;
        writeJson(statusFile, { port: DEFAULT_PORT, pid: c.pid, startedAt: new Date().toISOString() });
      }
    }, WATCH_INTERVAL_MS);
    timer.unref();
  }

  // 给 sshd 一点时间起来，然后确认端口在听。
  const deadline = Date.now() + 5000;
  return (async () => {
    while (Date.now() < deadline) {
      if (await portOpen(DEFAULT_PORT)) {
        log(`ssh bridge: sshd listening on 127.0.0.1:${DEFAULT_PORT} (pid ${child.pid})`);
        writeJson(statusFile, { port: DEFAULT_PORT, pid: child.pid, startedAt: new Date().toISOString() });
        startWatchdog();
        return { port: DEFAULT_PORT, pid: child.pid };
      }
      await new Promise((r) => setTimeout(r, 250));
    }
    const detail = sshdStderr.trim() ? `: ${sshdStderr.trim().slice(0, 300)}` : "";
    log(`ssh bridge: sshd did not come up in 5s${detail}`);
    return { port: 0, pid: child.pid };
  })();
}
