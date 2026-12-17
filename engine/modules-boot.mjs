// 适配层模块的崩溃归因 + 安全模式（B 档，照 DSH-Android 的 plugin-extensions/boot.js）。
//
// 三个文件（都在 files/run/ 下，和 statusFile 同目录）：
//   boot-journal.json   历次启动：booting → ready | stopped（追加，留最近 10 条）
//   last-crash.json     上次致命错误 + 崩在哪个模块（start 阶段崩的记模块 id；运行阶段崩的靠栈归因）
//   safe-mode.json      安全模式状态（active + 挂起的模块 + 原因）
//
// 和 DSH 的差异：DSH 归因到「恰好一个第三方 bundle」（栈里的文件属于哪个 bundle 要算依赖闭包）；
// zcode 的模块是显式的——start() 包一层就知道是哪个模块崩的，不需要栈归因，直接记模块 id。
// 运行阶段崩的（服务端起来后模块内部崩）才靠栈归因（模块的 index.mjs 路径在栈里）。

import { mkdirSync, readFileSync, writeFileSync, renameSync, existsSync, unlinkSync } from "node:fs";
import { dirname, join } from "node:path";

const JOURNAL_KEEP = 10;
const SAFE_MODE_AFTER = 2;

/** 核心模块（安全模式下只起这些）：server 本身不在清单里（main.mjs 直接起），documents/git 是智能体的基础。 */
const CORE_MODULES = new Set(["documents", "git"]);

function readJson(file, fallback) {
  try { return JSON.parse(readFileSync(file, "utf8")); } catch { return fallback; }
}
function writeJson(file, value) {
  mkdirSync(dirname(file), { recursive: true });
  const tmp = `${file}.tmp`;
  writeFileSync(tmp, JSON.stringify(value, null, 2));
  renameSync(tmp, file); // 原子替换（和 main.mjs 的 writeStatus 一样）。
}

/**
 * 启动前准备：读 journal + crash + safe-mode，决定这次起哪些模块。
 * engineVersion（G3，照 DSH-Android 的 boot-journal 带 engineVersion）：标识这次引擎是哪个构建——
 *   ① journal 每条 boot 记上它；② trailing 只数同 engineVersion 的 boot（换构建后旧构建的
 *   「连续没 ready」不再累加）；③ 上一条 boot 的 engineVersion 与本次不同 = 新构建首 boot，
 *   清掉旧构建留下的 safe-mode.json（升级内核是常规动作，旧安全模式不该误持续）。
 * 返回 { journalFile, crashFile, safeModeFile, journal, crash, crashModule, trailing, inSafeMode, forced, newBuild }。
 */
export function prepareBoot(runDir, engineVersion) {
  mkdirSync(runDir, { recursive: true });
  const journalFile = join(runDir, "boot-journal.json");
  const crashFile = join(runDir, "last-crash.json");
  const safeModeFile = join(runDir, "safe-mode.json");

  const journal = readJson(journalFile, { boots: [] });
  if (!Array.isArray(journal.boots)) journal.boots = [];
  const crash = readJson(crashFile, undefined);
  let safeMode = readJson(safeModeFile, { active: false });

  // 0. 新构建检测（G3）：上一条 boot 的 engineVersion 与本次不同（含旧 journal 没记 engineVersion 的情况）
  //    → 引擎换了构建/版本。旧构建留下的 safe-mode.json 清掉，免得把新构建也拖进安全模式。
  const prev = journal.boots.length ? journal.boots[journal.boots.length - 1] : null;
  const newBuild = engineVersion !== undefined && prev !== null && prev.engineVersion !== engineVersion;
  if (newBuild && safeMode.active === true) {
    try { unlinkSync(safeModeFile); } catch { /* 没有/删不动就算了 */ }
    safeMode = { active: false };
  }

  // 1. 上次崩溃归因：crash 没被处理过（handled !== true）→ 看它崩在哪个模块，下次跳过它。
  let crashModule = null;
  if (crash !== undefined && crash.handled !== true && crash.module) {
    crashModule = crash.module;
    writeJson(crashFile, { ...crash, handled: true });
  }

  // 2. 安全模式：连续 SAFE_MODE_AFTER 次 booting 没 ready（journal 尾部连续 booting）。
  //    G3：只数同 engineVersion 的 boot——换构建后旧构建的 trailing 不再累加进来。
  let trailing = 0;
  for (const b of [...journal.boots].reverse()) {
    if (b.phase === "booting" && (engineVersion === undefined || b.engineVersion === engineVersion)) trailing += 1;
    else break;
  }
  const forced = process.env.QCODE_SAFE_MODE === "1";
  let inSafeMode = safeMode.active === true || trailing >= SAFE_MODE_AFTER || forced;

  // 3. 写 journal（booting，带 engineVersion）。
  journal.boots = [...journal.boots, { phase: "booting", at: Date.now(), pid: process.pid, engineVersion }].slice(-JOURNAL_KEEP);
  writeJson(journalFile, journal);

  return { journalFile, crashFile, safeModeFile, journal, crash, crashModule, trailing, inSafeMode, forced, newBuild };
}

/**
 * 给定模块清单，返回这次要起的模块（过滤掉崩溃归因跳过的 + 安全模式挂起的）。
 * 安全模式只起核心模块（CORE_MODULES）。
 */
export function selectModules(modules, { crashModule, inSafeMode }) {
  return modules.filter((m) => {
    if (crashModule && m.id === crashModule) return false; // 上次崩在它身上，跳过
    if (inSafeMode && !CORE_MODULES.has(m.id)) return false; // 安全模式只起核心
    return true;
  });
}

/** 标本次启动的 phase（ready / stopped）。 */
export function markBoot(phase, journalFile) {
  const journal = readJson(journalFile, { boots: [] });
  const boots = Array.isArray(journal.boots) ? journal.boots : [];
  const mine = boots.findLastIndex((b) => b.pid === process.pid && b.phase === "booting");
  if (mine < 0) return;
  boots[mine] = { ...boots[mine], phase, [`${phase}At`]: Date.now() };
  writeJson(journalFile, { ...journal, boots });
}

/**
 * 装崩溃记录器：uncaughtExceptionMonitor + unhandledRejection + exit 时写 last-crash.json。
 * start 阶段崩的由 main.mjs 的装配循环直接记（知道模块 id）；这里记运行阶段崩的（靠栈归因模块）。
 */
export function installCrashRecorder(runDir, modules) {
  const crashFile = join(runDir, "last-crash.json");
  let last;
  const remember = (error, origin) => {
    last = { origin, message: String(error?.message ?? error).slice(0, 2000), stack: String(error?.stack ?? "").slice(0, 20000), at: Date.now() };
  };
  process.on("uncaughtExceptionMonitor", (error, origin) => remember(error, origin));
  process.on("unhandledRejection", (error) => { if (last === undefined) remember(error, "unhandledRejection"); });
  process.on("exit", (code) => {
    if (code === 0 || last === undefined) return;
    try {
      // 栈归因：栈里的文件路径若落在某个模块的 index.mjs 里，就记那个模块 id。
      const module = attributeModule(last.stack, modules);
      writeJson(crashFile, { ...last, code, module });
    } catch {}
  });
}

/** 栈归因：栈里的文件路径落在哪个模块目录里（modules/xxx/），就记那个模块 id。 */
function attributeModule(stack, modules) {
  if (!stack) return null;
  for (const m of modules) {
    // 模块的 index.mjs 路径特征：modules/<id>/index.mjs
    if (stack.includes(`modules/${m.id}/`)) return m.id;
  }
  return null;
}

/** start 阶段崩的：main.mjs 的装配循环直接记（知道模块 id）。 */
export function recordStartCrash(runDir, moduleId, error) {
  const crashFile = join(runDir, "last-crash.json");
  writeJson(crashFile, {
    origin: `start:${moduleId}`,
    module: moduleId,
    message: String(error?.message ?? error).slice(0, 2000),
    stack: String(error?.stack ?? "").slice(0, 20000),
    at: Date.now(),
  });
}