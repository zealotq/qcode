#!/usr/bin/env node
// 验证内置 SSH 服务器的桥（engine/ssh-bridge.mjs）。
//
//   node tools/test-ssh-bridge.mjs
//
// ssh-bridge 不像 browser-bridge 那样有 MCP 工具服务，它只做三件事：起 sshd 子进程、备 host key、
// 把状态写进 files/run/ssh-status.json。这里用假的 sshd（一个 shell 脚本）替代真的 OpenSSH sshd：
//   - 「能起来」的假 sshd：监听 127.0.0.1 的某个端口（模拟 sshd listening）。
//   - 「起不来」的假 sshd：往 stderr 写一行错误然后退出（模拟 sshd 启动失败）。
// 验证：正常路径写状态文件、超时路径不抛 ReferenceError（2026-12-08 修的 P1）且日志带上 stderr、
// host key 生成、sshd_config 运行时生成（SetEnv 两行）。不碰任何真实的 ZCode 数据（home 是临时目录）。
//
// 注意：startSshBridge 的端口写死 8022（DEFAULT_PORT），所以测试前确认 8022 没被占；
// 假 sshd 也监听 8022。开发机上跑要先确认 8022 空闲。

import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { createConnection } from "node:net";
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import { startSshBridge } from "../engine/ssh-bridge.mjs";

const engineDir = resolve(import.meta.dirname, "..", "engine");
const PORT = 8022;
let passed = 0;
const root = mkdtempSync(join(tmpdir(), "qcode-sshbridge-"));

function portOpen(port) {
  return new Promise((resolveOpen) => {
    const socket = createConnection({ host: "127.0.0.1", port });
    const finish = (ok) => { socket.destroy(); resolveOpen(ok); };
    socket.setTimeout(800);
    socket.on("connect", () => finish(true));
    socket.on("timeout", () => finish(false));
    socket.on("error", () => finish(false));
  });
}

/** 造一个假的引擎目录：files/bin/sshd（假 sshd 脚本）+ files/engine/<ver>/ssh/etc/ssh/sshd_config + nativeLibraryDir 的 libzcode-*.so。 */
function makeFakeEngine(root, { sshdScript }) {
  const filesDir = join(root, "files");
  const binDir = join(filesDir, "bin");
  const runDir = join(filesDir, "run");
  const engineVersionDir = join(filesDir, "engine", "fakever");
  const sshDir = join(engineVersionDir, "ssh");
  const nativeDir = join(root, "native");
  mkdirSync(binDir, { recursive: true });
  mkdirSync(runDir, { recursive: true });
  mkdirSync(join(sshDir, "etc", "ssh"), { recursive: true });
  mkdirSync(nativeDir, { recursive: true });
  // 假 sshd：files/bin/sshd（shell 脚本，内容由 sshdScript 给）。
  const sshdBin = join(binDir, "sshd");
  writeFileSync(sshdBin, sshdScript);
  chmodSync(sshdBin, 0o755);
  // ssh-keygen（假：生成一个空文件当 host key）。ssh-bridge 调用是
  //   ssh-keygen -q -t <type> -f <key> -N ""  →  $1=-q $2=-t $3=<type> $4=-f $5=<key>
  const sshKeygenBin = join(binDir, "ssh-keygen");
  writeFileSync(sshKeygenBin, "#!/bin/sh\ntouch \"$5\"\n");
  chmodSync(sshKeygenBin, 0o755);
  // sshd_config 源文件（带一行写死 Termux 前缀的 Subsystem sftp，模仿真模板——
  // 这样 ssh-bridge 运行期的 sftp 改写能被用例 1 的断言覆盖）。
  writeFileSync(
    join(sshDir, "etc", "ssh", "sshd_config"),
    "Port 8022\n# fake sshd_config\nSubsystem\tsftp\t/data/data/com.termux/files/usr/libexec/sftp-server\n",
  );
  // nativeLibraryDir 里的 libzcode-sshd-session.so / libzcode-sshd-auth.so（存在即可，内容无所谓）。
  writeFileSync(join(nativeDir, "libzcode-sshd-session.so"), "fake");
  writeFileSync(join(nativeDir, "libzcode-sshd-auth.so"), "fake");
  return { filesDir, binDir, runDir, engineVersionDir, nativeDir, sshdBin };
}

try {
  // 前置：8022 必须空闲（startSshBridge 写死这个端口）。
  if (await portOpen(PORT)) {
    console.log("skip：127.0.0.1:8022 已被占用（真 sshd 或上一个测试没清干净），跳过");
    process.exit(0);
  }

  // ── 用例 1：假 sshd 能起来（监听 8022）────────────────────────────────────
  {
    const home = join(root, "home1");
    mkdirSync(home, { recursive: true });
    // 假 sshd：监听 8022 并保持（用 node 起一个 TCP server）。
    const goodScript = `#!/bin/sh\nexec ${process.execPath} -e 'require("node:net").createServer(()=>{}).listen(${PORT},"127.0.0.1")'\n`;
    const fake = makeFakeEngine(root, { sshdScript: goodScript });
    process.env.ZCODE_NATIVE_DIR = fake.nativeDir;
    const logs = [];
    const result = await startSshBridge({
      home,
      engineDir: fake.engineVersionDir,
      enabled: true,
      log: (line) => logs.push(String(line)),
    });
    assert.equal(result.port, PORT, "假 sshd 起来了，端口应是 8022");
    assert.ok(result.pid > 0, "应有 pid");
    assert.ok(logs.some((l) => /sshd listening/.test(l)), logs.join("\n"));
    // 状态文件。
    const status = JSON.parse(readFileSync(join(fake.runDir, "ssh-status.json"), "utf8"));
    assert.equal(status.port, PORT);
    assert.equal(status.pid, result.pid);
    // host key 生成（假 ssh-keygen touch 出文件）。
    assert.ok(existsSync(join(home, ".ssh", "ssh_host_ed25519_key")), "ed25519 host key 应生成");
    // sshd_config 运行时生成（SetEnv 两行）。
    const generated = readFileSync(join(fake.runDir, "sshd_config"), "utf8");
    assert.match(generated, /SetEnv LD_LIBRARY_PATH=/);
    assert.match(generated, /SetEnv PATH=/);
    // sftp 子系统改写（2026-12-11 ffa25a1）：模板 Subsystem sftp 写死 Termux 前缀（机器上不存在）
    // → scp/sftp 进设备 "Connection closed"；运行期改写到 nativeLibraryDir 的 libzcode-sftp-server.so。
    const sftpLine = generated.split("\n").find((l) => /^Subsystem\s+sftp\s/.test(l));
    assert.ok(sftpLine, "生成 config 应有 Subsystem sftp 行");
    assert.ok(
      sftpLine.includes(join(fake.nativeDir, "libzcode-sftp-server.so")),
      `Subsystem sftp 应指向 nativeDir/libzcode-sftp-server.so：${sftpLine}`,
    );
    assert.ok(!/com\.termux\.files/.test(generated), "生成 config 不应再带 Termux 前缀的 sftp 路径");
    passed++;
    console.log(`用例 1 通过：假 sshd 起来 + 状态文件 + host key + sshd_config 生成（SetEnv + sftp 改写）`);
    // 清掉假 sshd（detached 进程，kill 进程组确保杀干净）。
    try { process.kill(-result.pid, "SIGTERM"); } catch { try { process.kill(result.pid, "SIGTERM"); } catch { /* 没了 */ } }
    await new Promise((r) => setTimeout(r, 400));
  }

  // ── 用例 2：假 sshd 起不来（stderr 有错误，5s 超时）——P1 回归 ──────────────
  {
    const home = join(root, "home2");
    mkdirSync(home, { recursive: true });
    // 假 sshd：往 stderr 写错误然后退出（不监听端口）。
    const badScript = `#!/bin/sh\necho "sshd: fatal: cannot bind port 8022" >&2\nexit 1\n`;
    const fake = makeFakeEngine(root, { sshdScript: badScript });
    process.env.ZCODE_NATIVE_DIR = fake.nativeDir;
    const logs = [];
    const result = await startSshBridge({
      home,
      engineDir: fake.engineVersionDir,
      enabled: true,
      log: (line) => logs.push(String(line)),
    });
    assert.equal(result.port, 0, "假 sshd 没起来，端口应是 0");
    // P1 回归：超时日志应带上 stderr 内容，且不抛 ReferenceError。
    const timeoutLog = logs.find((l) => /did not come up in 5s/.test(l));
    assert.ok(timeoutLog, "应有超时日志：" + logs.join("\n"));
    assert.match(timeoutLog, /cannot bind port 8022/, "超时日志应带上 sshd 的 stderr：" + timeoutLog);
    assert.ok(!/ReferenceError/.test(logs.join("\n")), "不应有 ReferenceError");
    passed++;
    console.log(`用例 2 通过：5s 超时 + stderr 进日志（P1 回归）`);
  }

  // ── 用例 3：开关关着（enabled=false）──────────────────────────────────────
  {
    const home = join(root, "home3");
    mkdirSync(home, { recursive: true });
    const fake = makeFakeEngine(root, { sshdScript: "#!/bin/sh\nexit 0\n" });
    const logs = [];
    const result = await startSshBridge({
      home,
      engineDir: fake.engineVersionDir,
      enabled: false,
      log: (line) => logs.push(String(line)),
    });
    assert.equal(result.port, 0);
    assert.equal(result.pid, 0);
    assert.ok(logs.some((l) => /disabled/.test(l)), logs.join("\n"));
    passed++;
    console.log(`用例 3 通过：开关关着不起 sshd`);
  }

  console.log(`ok：${passed} 组检查全部通过`);
} finally {
  rmSync(root, { recursive: true, force: true });
}
process.exit(0);