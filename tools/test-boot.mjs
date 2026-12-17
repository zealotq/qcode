#!/usr/bin/env node
// B 档验证：崩溃归因 + 安全模式（modules-boot.mjs）。
//
// 测三件事：
//   1. 崩溃归因：上次崩在 browser → prepareBoot 读到 crash.module=browser → selectModules 跳过 browser。
//   2. 安全模式：journal 尾部连续 2 次 booting 没 ready → selectModules 只起核心模块（documents/git）。
//   3. markBoot：ready 后 journal 里那条 booting → ready。

import { mkdtempSync, rmSync, readFileSync, writeFileSync, existsSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { pathToFileURL } from "node:url";

const engineDir = join(import.meta.dirname, "..", "engine");
const { prepareBoot, selectModules, markBoot, recordStartCrash } = await import(pathToFileURL(join(engineDir, "modules-boot.mjs")).href);
const { loadModules } = await import(pathToFileURL(join(engineDir, "modules", "index.mjs")).href);
const log = (...args) => console.error("[test-boot]", ...args);

const modules = await loadModules(join(engineDir, "modules"));
const runDir = mkdtempSync(join(tmpdir(), "zcode-boottest-"));
log(`runDir=${runDir}`);

// ── 测 1：崩溃归因（上次崩在 browser → 这次跳过 browser）──
log("\n── 测 1：崩溃归因 ──");
recordStartCrash(runDir, "browser", new Error("browser bridge 起不来（模拟）"));
const boot1 = prepareBoot(runDir);
log(`  crashModule=${boot1.crashModule}（期望 browser）`);
const active1 = selectModules(modules, { crashModule: boot1.crashModule, inSafeMode: boot1.inSafeMode });
const skipped = modules.filter((m) => !active1.includes(m)).map((m) => m.id);
log(`  跳过的模块：${skipped.join(", ") || "（无）"}（期望 browser）`);
if (boot1.crashModule !== "browser") throw new Error(`crashModule 期望 browser，实际 ${boot1.crashModule}`);
if (!skipped.includes("browser")) throw new Error(`browser 没被跳过`);
if (skipped.length !== 1) throw new Error(`期望只跳过 browser，实际跳过 ${skipped.length} 个`);
log("  ✓ 崩溃归因 OK");

// ── 测 2：安全模式（journal 尾部连续 2 次 booting → 只起核心模块）──
log("\n── 测 2：安全模式 ──");
// 清掉 runDir，重新来（模拟连续两次 booting 没 ready）。
rmSync(runDir, { recursive: true, force: true });
mkdtempSync; // noop
const runDir2 = mkdtempSync(join(tmpdir(), "zcode-boottest2-"));
// 手动写 journal：两条 booting（没 ready）。
const journalFile = join(runDir2, "boot-journal.json");
writeFileSync(journalFile, JSON.stringify({ boots: [
  { phase: "booting", at: Date.now() - 2000, pid: 111 },
  { phase: "booting", at: Date.now() - 1000, pid: 222 },
] }, null, 2));
const boot2 = prepareBoot(runDir2);
log(`  trailing=${boot2.trailing}（期望 ≥2）  inSafeMode=${boot2.inSafeMode}（期望 true）`);
const active2 = selectModules(modules, { crashModule: boot2.crashModule, inSafeMode: boot2.inSafeMode });
const coreIds = active2.map((m) => m.id);
log(`  安全模式起的模块：${coreIds.join(", ")}（期望 documents, git）`);
if (!boot2.inSafeMode) throw new Error(`inSafeMode 期望 true`);
if (coreIds.length !== 2 || !coreIds.includes("documents") || !coreIds.includes("git")) {
  throw new Error(`安全模式期望只起 documents/git，实际 ${coreIds.join(", ")}`);
}
log("  ✓ 安全模式 OK");

// ── 测 3：markBoot（ready 后 journal 里那条 booting → ready）──
log("\n── 测 3：markBoot ──");
// 用测 1 的 runDir（prepareBoot 写了一条 booting，pid=当前进程）。
const boot3 = prepareBoot(runDir); // 再 prepare 一次（读 crash 已 handled，写新 booting）
markBoot("ready", boot3.journalFile);
const journal = JSON.parse(readFileSync(boot3.journalFile, "utf8"));
const mine = journal.boots.findLast((b) => b.pid === process.pid && b.phase === "ready");
log(`  journal 里 pid=${process.pid} 的 ready 记录：${mine ? "有" : "无"}`);
if (!mine) throw new Error(`markBoot 没标 ready`);
log("  ✓ markBoot OK");

rmSync(runDir, { recursive: true, force: true });
rmSync(runDir2, { recursive: true, force: true });
log("\nB 档验证全部通过");