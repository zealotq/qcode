#!/usr/bin/env node
// QCode 引擎入口。App 在 :engine 进程里用
//   node --require <引擎目录>/android-env.cjs <引擎目录>/main.mjs
// 启动它。它做的事和官方 `zcode --web` 的启动器一样，只是服务端跑在当前进程里：
//
//   1. 选定回环端口和访问令牌。两者都固定：界面按「地址 + 端口」隔离本地存储，
//      每次启动都变的话界面设置会丢。
//   2. 用环境变量配置 ZCode 服务端（server/entry-http.js）：端口、默认工作区、访问令牌，
//      以及拉起智能体子进程用的命令 —— node 启动器 + agent/zcode.cjs app-server --stdio。
//   3. 起内置浏览器的桥（browser-bridge.mjs）：回环端口 + 令牌，连接信息一起写进状态文件。
//   4. 加载服务端。服务端开始监听后写状态文件，App 读到它再去连接。
//
// 环境变量由 App 的 EngineEnv 设置（在 main.mjs 之前已经生效）：
//   ZCODE_ENGINE_DIR   引擎目录（本文件所在目录）
//   ZCODE_STATUS_FILE  就绪后写入的状态文件路径
//   ZCODE_NODE_BIN     node 启动器（nativeLibraryDir/libdshnode.so）
//   HOME                工作目录与 ZCode 数据目录（~/.zcode）所在

import { randomBytes } from "node:crypto";
import { mkdirSync, readFileSync, renameSync, statSync, unlinkSync, writeFileSync, existsSync } from "node:fs";
import { createConnection, createServer } from "node:net";
import { dirname, join } from "node:path";
import { pathToFileURL } from "node:url";
import { loadModules } from "./modules/index.mjs";
import { prepareBoot, selectModules, markBoot, installCrashRecorder, recordStartCrash } from "./modules-boot.mjs";
import { sweepLegacyServers } from "./mcp-config.mjs";

const LOG = "[qcode:engine]";
const log = (...args) => console.error(LOG, ...args);

const engineDir = process.env.ZCODE_ENGINE_DIR;
const statusFile = process.env.ZCODE_STATUS_FILE;
const nodeBin = process.env.ZCODE_NODE_BIN;
const home = process.env.HOME;
if (!engineDir || !statusFile || !nodeBin || !home) {
  log("missing environment:", { engineDir, statusFile, nodeBin, home });
  process.exit(2);
}

const serverEntry = join(engineDir, "server", "entry-http.js");
const agentEntry = join(engineDir, "agent", "zcode.cjs");
const preload = join(engineDir, "android-env.cjs");
for (const file of [serverEntry, agentEntry, preload, nodeBin]) {
  if (!existsSync(file)) {
    log(`missing ${file}`);
    process.exit(2);
  }
}

/** 界面连接服务端用的固定端口；被占用时退回随机端口。 */
const PREFERRED_PORT = Number(process.env.QCODE_PORT || 42626);
const HOST = "127.0.0.1";

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function canConnect(port) {
  return new Promise((resolve) => {
    const socket = createConnection({ host: HOST, port });
    const finish = (ok) => {
      socket.destroy();
      resolve(ok);
    };
    socket.once("connect", () => finish(true));
    socket.once("error", () => finish(false));
    socket.setTimeout(1000, () => finish(false));
  });
}

async function pickPort() {
  const probe = createServer();
  const free = await new Promise((resolve, reject) => {
    probe.once("error", reject);
    probe.listen(0, HOST, () => {
      const { port } = probe.address();
      probe.close((error) => (error ? reject(error) : resolve(port)));
    });
  });
  return free;
}

/** 访问令牌：同一个数据目录下保持不变，存在 App 私有目录里（其它 App 读不到）。 */
function readOrCreateToken() {
  mkdirSync(dirname(statusFile), { recursive: true });
  const file = join(dirname(statusFile), "access-token");
  try {
    const existing = readFileSync(file, "utf8").trim();
    if (existing.length >= 32) return existing;
  } catch (error) {
    if (error.code !== "ENOENT") log("cannot read the access token:", error.message);
  }
  const token = randomBytes(24).toString("base64url");
  writeFileSync(file, token, { mode: 0o600 });
  return token;
}

function writeStatus(status) {
  mkdirSync(dirname(statusFile), { recursive: true });
  const tmp = `${statusFile}.tmp`;
  writeFileSync(tmp, JSON.stringify(status, null, 2));
  renameSync(tmp, statusFile);
}

/**
 * 安全模式状态文件（和 statusFile 同目录，modules-boot.mjs 启动时读它）：
 * 进安全模式时写（active + 原因 + 挂起的模块），成功起来后删——「起来了就清标记」，
 * 下次启动不再强制降级。App 侧横幅的「重启恢复」也是删它再重启。
 */
function writeSafeMode(file, value) {
  mkdirSync(dirname(file), { recursive: true });
  const tmp = `${file}.tmp`;
  writeFileSync(tmp, JSON.stringify(value, null, 2));
  renameSync(tmp, file);
}

/**
 * 凭据加密密钥。ZCode 把 API Key、登录令牌等加密后存在 ~/.zcode/v2/credentials.json，密钥优先用操作系统的
 * 钥匙串；安卓没有它对应的模块（加载即失败），这时 ZCode 要求同目录下有一个仅本人可读（0600）、32 字节以上的
 * `credential-secret` 文件。首次启动时在这里创建；之后必须保持不变，否则已加密的数据解不开。
 */
function ensureCredentialSecret() {
  const dir = join(home, ".zcode", "v2");
  const file = join(dir, "credential-secret");
  try {
    if (statSync(file).size >= 32) return;
  } catch (error) {
    if (error.code !== "ENOENT") log("cannot read the credential secret:", error.message);
  }
  mkdirSync(dir, { recursive: true });
  writeFileSync(file, randomBytes(32).toString("base64"), { mode: 0o600 });
  log("created the credential secret");
}

/**
 * 配置健康快照（2026-12-08 W3，配置自愈的第一层）：把 provider_config.json 复制一份到 files/run/config-snapshot.json。
 * 引擎连续异常退出（EngineService 的 recordAbnormalExit 连挂 2 次）时，App 把快照复制回去再拉起——防的是
 * 「配置被写坏 → 引擎起不来 → 越重启越坏」的死循环（2026-12-08 的 qwen 幂等坑就是这类故障实例）。
 * 只在快照不存在时拍（第一次成功启动的那份配置就是健康基线）；引擎稳定运行后 App 删掉快照，下次重新拍。
 */
function ensureConfigSnapshot() {
  const source = join(home, ".zcode", "v2", "provider_config.json");
  const snapshot = join(dirname(statusFile), "config-snapshot.json");
  try {
    if (existsSync(snapshot)) return;
    if (!existsSync(source)) return;
    mkdirSync(dirname(snapshot), { recursive: true });
    const tmp = `${snapshot}.tmp`;
    writeFileSync(tmp, readFileSync(source));
    renameSync(tmp, snapshot);
    log("config snapshot taken");
  } catch (error) {
    log("cannot take the config snapshot:", error.message);
  }
}

/**
 * 事件循环卡死监控（2026-12-08 W9b，学 pi-phone 的 loop-watch）。
 *
 * 主线程每 2s 打一次拍子（beat）；一个独立 timer 每 2s 看拍子，旧于 4s 就判卡死，
 * 在 10/30/60/120/300/600s 各写一条诊断到 engine.log（rss、最后启动的操作、likely cause），
 * 恢复时写一条「runs again after N s」。治「:python 8169 读线程卡死 70s 静默」这类无诊断故障。
 *
 * 2026-12-11 合 fix13（内存方案 P2-6，master 机已真机验证）：拍子 0.5s→2s、看拍 1s→2s、阈值 2s→4s——
 * 闲置唤醒频率降 4 倍，发现卡死的延迟从 2s 变 4s（里程碑诊断 10s 起报，不变）。绝对收益小但零风险。
 *
 * 静止成本：一个 2s 的 timer + 一个 2s 的 timer，每次读两个 /proc 文件（≤240 字节）。
 * 注意：主线程真卡死时这两个 timer 都不跑（它们靠事件循环），所以「卡死」是在主线程恢复后
 * 才被发现并补记的——但诊断信息（卡了多久、最后操作是什么）仍然有价值。
 */
function startLoopWatch() {
  let beat = Date.now();
  let label = "startup";
  let stalled = false;
  let stallStartedAt = 0;
  const reported = new Set();
  const MILESTONES = [10_000, 30_000, 60_000, 120_000, 300_000, 600_000];

  const beatTimer = setInterval(() => { beat = Date.now(); }, 2000);
  beatTimer.unref();

  const watchTimer = setInterval(() => {
    const now = Date.now();
    const age = now - beat;
    if (age < 4000) {
      if (stalled) {
        stalled = false;
        log(`loop watch: runs again after ${Math.round((now - stallStartedAt) / 1000)} s still`);
      }
      return;
    }
    if (!stalled) {
      stalled = true;
      stallStartedAt = now;
      reported.clear();
    }
    const stillMs = now - stallStartedAt;
    for (const milestone of MILESTONES) {
      if (stillMs >= milestone && !reported.has(milestone)) {
        reported.add(milestone);
        let rss = "?";
        try {
          const status = readFileSync("/proc/self/status", "utf8");
          const match = status.match(/VmRSS:\s+(\d+)/);
          if (match) rss = `${Math.round(Number(match[1]) / 1024)} MB`;
        } catch { /* /proc 读不到就算了 */ }
        log(`loop watch: the event loop has stood still for ${Math.round(stillMs / 1000)} s (since ${new Date(stallStartedAt).toISOString()}); last started: ${label}; rss ${rss}`);
      }
    }
  }, 2000);
  watchTimer.unref();

  // 启动任何耗时操作前调一下，记下「最后启动的是什么」。
  globalThis.__zcodeLoopLabel = (text) => { label = text; };
}

async function main() {
  process.chdir(home);
  ensureCredentialSecret();
  // 遗留清扫（2026-12-15）：LuxiInfer 移除后的设备残留——config.json 的 MCP 登记与 allowedTools、luxiinfter.json。幂等。
  sweepLegacyServers(home, log);

  // 适配层模块清单（目录扫描）：engine/modules/ 下每个子目录是一个能力模块。
  // qwen-provider（order=10）要在 ensureConfigSnapshot 之前装配（服务端起来后界面就读 provider_config.json）；
  // 其余模块（桥/MCP 登记/准备）在快照之后、服务端启动之前按 order 装配。
  const modules = await loadModules(join(engineDir, "modules"));
  const moduleCtx = { home, nodeBin, engineDir, env: process.env, log };

  // 模块开关自检（2026-12-09 照 DSH-Android 的垫片纪律）：switchable 模块的开关环境变量
  // 必须由 App 侧（EngineEnv 按 Kotlin 的 EngineModules 清单循环设值）设好——缺了说明
  // App 侧缺接线（清单和 EngineEnv 脱节），模块会静默变成「关」，这里报 error 让日志里看得到。
  // 构建期 build-engine.mjs 还有双向交叉校验兜底（引擎 switchable ↔ Kotlin 清单）。
  const selfCheck = [];
  for (const mod of modules) {
    if (!mod.switchable) continue;
    if (process.env[mod.marker] === undefined) {
      const message = `模块 ${mod.id} 的开关 ${mod.marker} 没设（App 侧 EngineEnv 缺接线？）——按关处理`;
      log(`self-check: ${message}`);
      selfCheck.push(message);
    }
  }

  // 崩溃归因 + 安全模式（B 档，照 DSH-Android 的 boot.js）：
  //   boot-journal.json（booting→ready）+ last-crash.json（崩在哪个模块）+ safe-mode.json。
  //   上次崩在某个模块 → 这次跳过它；连续两次没 ready → 安全模式（只起核心模块 documents/git）。
  //   runDir 和 statusFile 同目录（files/run/）。
  const runDir = dirname(statusFile);
  const boot = prepareBoot(runDir, process.env.QCODE_ENGINE_VERSION);
  const active = selectModules(modules, { crashModule: boot.crashModule, inSafeMode: boot.inSafeMode });
  // 没起来的模块（安全模式挂起的 + 崩溃归因跳过的）：写进 statusFile，App 侧横幅给用户看。
  const activeIds = new Set(active.map((m) => m.id));
  const skippedModules = modules.filter((m) => !activeIds.has(m.id)).map((m) => m.id);
  // 进安全模式时落盘 safe-mode.json（modules-boot.mjs 下次启动读它——文件路径的「持续安全模式」：
  // 就算 journal 尾部被 ready 冲掉，只要用户没恢复，下次启动仍按安全模式起）。成功 ready 后删掉。
  if (boot.inSafeMode) {
    writeSafeMode(boot.safeModeFile, {
      active: true,
      reason: boot.forced ? "forced（QCODE_SAFE_MODE=1）" : `连续 ${boot.trailing} 次启动没就绪`,
      skipped: skippedModules,
      at: new Date().toISOString(),
    });
  }
  if (boot.newBuild) log(`boot: 新构建（engineVersion 变了），已清除旧构建的 safe-mode.json`);
  if (boot.crashModule) log(`boot: 上次崩在模块 ${boot.crashModule}，这次跳过它`);
  if (boot.inSafeMode) log(`boot: 安全模式（trailing=${boot.trailing} forced=${boot.forced}），只起核心模块`);
  // 运行阶段崩的靠栈归因模块（start 阶段崩的由装配循环直接记）。
  installCrashRecorder(runDir, modules);

  // 本次启动 start 失败的模块（status.failed，App 侧横幅用）：和 skipped 不同——它们是选了但没起来，
  // 之前只进日志和 next-boot 的 last-crash，用户端看不到（第二轮审核 R2）。
  const failedModules = [];

  // 供应商预置先装配（qwen-provider order=10），在快照之前
  //（服务端起来后界面就读 provider_config.json 了）。
  for (const presetId of ["qwen-provider"]) {
    const mod = active.find((m) => m.id === presetId);
    if (!mod) continue;
    try {
      await mod.start(moduleCtx);
    } catch (error) {
      log(`${presetId} preset failed:`, error && error.stack ? error.stack : error);
      recordStartCrash(runDir, mod.id, error);
      failedModules.push(mod.id);
    }
  }

  // 配置健康快照（W3）：要在供应商预置之后（provider 已就位）、服务端启动之前拍。
  ensureConfigSnapshot();

  let port = PREFERRED_PORT;
  if (await canConnect(port)) {
    log(`port ${port} is already in use; picking another one`);
    port = await pickPort();
  }
  const token = readOrCreateToken();
  const preloadArg = ["--require", preload];

  // 与官方启动器（scripts/zcode-distribution/runner.mjs）给服务端的环境变量一致，
  // 只是不设网页静态目录（界面是原生的），并把智能体子进程的命令换成 node 启动器。
  Object.assign(process.env, {
    PORT: String(port),
    ZCODE_SERVER_HOST: HOST,
    ZCODE_SERVER_WORKSPACE: home,
    ZCODE_SERVER_AUTH_TOKEN: token,
    ZCODE_AGENT_SERVER_COMMAND: nodeBin,
    ZCODE_AGENT_SERVER_ARGS_JSON: JSON.stringify([...preloadArg, agentEntry, "app-server", "--stdio"]),
  });

  // 其余模块按 order 装配（桥/MCP 登记/准备）。桥类的返回值收集起来写进 statusFile。
  // 失败只记日志、跳过那个模块 + 记 last-crash.json（下次启动跳过它），不拖垮引擎。
  const bridges = {};
  for (const mod of active) {
    if (mod.id === "qwen-provider") continue; // 已在快照之前装配
    try {
      const result = await mod.start(moduleCtx);
      if (mod.kind === "bridge" && result) bridges[mod.id] = result;
    } catch (error) {
      log(`${mod.id} failed:`, error && error.stack ? error.stack : error);
      recordStartCrash(runDir, mod.id, error);
      failedModules.push(mod.id);
    }
  }

  log(`starting ZCode server (engine ${process.env.QCODE_ENGINE_VERSION || "dev"}, pid ${process.pid})`);
  await import(pathToFileURL(serverEntry).href);

  // 服务端开始监听后才告诉 App。最多等 60 秒；服务端启动失败时会设置退出码但不主动退出，这里替它结束进程。
  const deadline = Date.now() + 60_000;
  for (;;) {
    if (await canConnect(port)) break;
    if (process.exitCode) {
      log(`the server failed to start (exit code ${process.exitCode})`);
      process.exit(process.exitCode);
    }
    if (Date.now() > deadline) {
      log("the server did not start listening within 60 s");
      process.exit(1);
    }
    await sleep(150);
  }

  // readyMs：node 初始化 → ready 的真耗时（EngineController.watchStartup 拿它与 App 侧 elapsedRealtime
  // 双口径对照，差值是「startForegroundService → node 出生」的 App 侧开销）。
  // 终审 O2 2026-12-15：改用 process.uptime()（node 原生单调钟，不走 /proc）。原来是 /proc/self/stat
  // starttime − /proc/uptime，N5 上两头都坏：index 19 取到第 22 字段 realtime_priority（恒 0），
  // /proc/uptime 对 app uid 又是 Permission denied → readyMs 永远记 0。口径从「exec 出生」变成
  // 「node 初始化出生」（差动态链接器 + 预载，几十 ms，可接受）。
  const readyMs = Math.max(0, Math.round(process.uptime() * 1000));

  writeStatus({
    pid: process.pid,
    host: HOST,
    port,
    token,
    url: `http://${HOST}:${port}`,
    wsUrl: `ws://${HOST}:${port}/ws/host`,
    startedAt: new Date().toISOString(),
    readyMs,
    version: (process.env.QCODE_ZCODE_VERSION || process.env.QCODE_ENGINE_VERSION || "dev").replace(/^qcode\s+/, ""),
    // 适配层桥类模块的返回值（browser/python/ssh）：界面进程拿它们去连。
    // 没起来的桥（开关关着或 start 失败）不在 bridges 里，界面进程按「没有桥」处理。
    browserBridge: bridges.browser ? { port: bridges.browser.port, token: bridges.browser.token } : { port: 0, token: "" },
    pythonBridge: bridges.python ? { port: bridges.python.port, token: bridges.python.token } : { port: 0, token: "" },
    sshBridge: bridges.ssh ? { port: bridges.ssh.port, pid: bridges.ssh.pid } : { port: 0, pid: 0 },
    mihomoBridge: bridges.mihomo ? { started: bridges.mihomo.started, port: bridges.mihomo.port, ctrl: bridges.mihomo.ctrl, pid: bridges.mihomo.pid } : { started: false, port: 0, ctrl: 0, pid: 0 },
    // 模块降级状态（B 档 App 侧横幅，2026-12-09）：安全模式 + 这次没起的模块 + 上次崩在哪个模块。
    safeMode: {
      active: boot.inSafeMode,
      forced: boot.forced,
      trailing: boot.trailing,
      skipped: skippedModules,
      lastCrashModule: boot.crashModule,
    },
    // 模块开关自检的报错（空数组 = 全部通过；App 侧不展示，只进日志与状态文件备查）。
    selfCheck,
    // 本次启动 start 失败的模块（选了但没起来，区别于 skipped=启动前被筛掉的）。
    failed: failedModules,
  });
  log(`ready: http://${HOST}:${port}`);
  // 崩溃归因（B 档）：服务端起来了，标本次启动 ready（journal 里这条 booting → ready）。
  // 下次启动读 journal，尾部连续 booting 没 ready 就是「上次没起来」，配合 last-crash 跳过崩的模块。
  markBoot("ready", boot.journalFile);
  // 就绪后清安全模式标记（第二轮审核 Finding A）。语义：安全模式只兜「这一次」——
  // 降级组合能正常起来，下次启动就重新试全部模块（真崩的那个仍会被 last-crash 跳过，不会反复拖垮）。
  // 文件只在「安全模式这次也没起来」时留着，下次启动继续只起核心模块，直到用户恢复或某次就绪。
  try {
    unlinkSync(boot.safeModeFile);
    log("boot: 已清除 safe-mode.json（本次启动就绪）");
  } catch { /* 文件本来就不存在 */ }
  // 事件循环卡死监控（2026-12-08 W9b，学 pi-phone loop-watch）：主线程每 0.5s 打一次拍子，
  // 一个独立 timer 看拍子旧于 2s 就判卡死，在 10/30/60/120/300/600s 各写一条诊断（rss/最后操作/likely cause）。
  // 治「:python 8169 读线程卡死 70s 静默」这类无诊断故障——卡死时至少留下「卡在哪、卡了多久」。
  startLoopWatch();
  // 诊断包的自检（files/diag.flag 存在时）：在 App 自己的进程里试一遍自带命令，结果写 files/logs/diag.log。
  try {
    const { runDiagnostics } = await import("./diag.mjs");
    await runDiagnostics({ engineDir, nodeBin });
  } catch (error) {
    log("diagnostics failed:", error && error.stack ? error.stack : error);
  }
}

main().catch((error) => {
  log("startup failed:", error && error.stack ? error.stack : error);
  process.exit(1);
});
