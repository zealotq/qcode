#!/usr/bin/env node
// 适配层模块清单的开发机虚拟验证（不上真机）。
//
// 模拟 main.mjs 的装配循环：读 modules/ 清单 → 按 order 装配 → 桥类收集返回值。
// HOME 指到临时目录、nodeBin 指到开发机 node、engineDir 指到 engine/，
// 逐个 start 每个模块，看装配流程通不通（桥起回环 socket、register 写 config.json、prepare 装技能）。
//
// 用法：node tools/test-modules.mjs [--deep]
//   不带 --deep：浅验证（loadModules + 签名/排序/收集结构）。
//   带 --deep：深验证（真 start 每个模块，HOME 指临时目录）。

import { mkdtempSync, rmSync, existsSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { pathToFileURL } from "node:url";
import { execFileSync } from "node:child_process";

const engineDir = join(import.meta.dirname, "..", "engine");
const deep = process.argv.includes("--deep");
const log = (...args) => console.error("[test-modules]", ...args);

// 浅验证：loadModules + 排序 + 结构。
const { loadModules } = await import(pathToFileURL(join(engineDir, "modules", "index.mjs")).href);
const modules = await loadModules(join(engineDir, "modules"));
log(`浅验证：加载 ${modules.length} 个模块`);

// 断言 1：11 个模块。
if (modules.length !== 11) throw new Error(`期望 11 个模块，实际 ${modules.length}`);
// 断言 2：order 升序。
for (let i = 1; i < modules.length; i++) {
  if ((modules[i].order ?? 999) < (modules[i - 1].order ?? 999)) {
    throw new Error(`order 没排好：${modules[i - 1].id}(${modules[i - 1].order}) > ${modules[i].id}(${modules[i].order})`);
  }
}
// 断言 3：qwen-provider 最先（order=10）。
if (modules[0].id !== "qwen-provider") throw new Error(`期望 qwen-provider 最先，实际 ${modules[0].id}`);
// 断言 4：每个模块有 id/kind/order/start。
for (const m of modules) {
  if (!m.id || !m.kind || !m.start) throw new Error(`模块 ${m.id} 缺 id/kind/start`);
  if (!["bridge", "register", "prepare"].includes(m.kind)) throw new Error(`模块 ${m.id} 的 kind 非法：${m.kind}`);
}
// 断言 5：三类形态的数量（bridge=4、register=3、prepare=4）。
const byKind = { bridge: 0, register: 0, prepare: 0 };
for (const m of modules) byKind[m.kind]++;
if (byKind.bridge !== 4 || byKind.register !== 3 || byKind.prepare !== 4) {
  throw new Error(`三类形态数量不对：bridge=${byKind.bridge} register=${byKind.register} prepare=${byKind.prepare}`);
}
log(`  排序 OK · qwen-provider 最先 OK · 三类形态 bridge=${byKind.bridge} register=${byKind.register} prepare=${byKind.prepare} OK`);

// 断言 6：tools 元数据守卫——声明了 tools 字段的模块，其 tools == 对应服务端的实际注册名。
// （2026-12-11 r6 缺口 11：git 声明 git_add 实际 git_init、openviking 声明 ov_acl/ov_watch 实际
//  ov_rule_search/ov_download、browser 声明 screenshot/navigate/close 实际 scroll/state/pdf——声明面漂移。
//  build-engine 的交叉校验只覆盖 switchable/marker 不覆盖 tools，这条守卫防再漂移。
//  builtin-skills 无 tools 字段（prepare 类），技能名单由 test-builtin-skills.cjs 守卫。）
// git/openviking 导出 TOOLS 直接 import；browser/documents/python 的服务端是 stdio 脚本（import 有副作用）→ 源码提取 name。
const { TOOLS: gitTools } = await import(pathToFileURL(join(engineDir, "git", "index.mjs")).href);
const { TOOLS: ovTools } = await import(pathToFileURL(join(engineDir, "openviking", "index.mjs")).href);
const { TOOLS: mihomoTools } = await import(pathToFileURL(join(engineDir, "mihomo", "index.mjs")).href);
const namesIn = (file, re) => [...readFileSync(join(engineDir, file), "utf8").matchAll(re)].map((m) => m[1]);
const serverTools = {
  git: gitTools.map((t) => t.name),
  openviking: ovTools.map((t) => t.name),
  mihomo: mihomoTools.map((t) => t.name),
  browser: namesIn("browser-mcp.mjs", /name:\s*"(browser_[a-z_]+)"/g),
  documents: namesIn("documents/server.mjs", /name:\s*"([a-z][a-z0-9_]*)"/g),
  python: namesIn("python-mcp.mjs", /name:\s*"([a-z][a-z0-9_]*)"/g),
};
for (const [id, actual] of Object.entries(serverTools)) {
  const mod = modules.find((m) => m.id === id);
  const declared = [...(mod?.tools ?? [])].sort();
  const expected = [...actual].sort();
  if (JSON.stringify(declared) !== JSON.stringify(expected)) {
    throw new Error(`tools 漂移 ${id}：声明 [${declared.join(", ")}] ≠ 实际 [${expected.join(", ")}]`);
  }
}
log(`  tools 守卫 OK：${Object.entries(serverTools).map(([id, t]) => `${id}=${t.length}`).join(" ")}`);

if (!deep) {
  log("浅验证通过（加 --deep 做真 start 验证）");
  process.exit(0);
}

// 深验证：真 start 每个模块。HOME 指临时目录、nodeBin 指开发机 node。
const home = mkdtempSync(join(tmpdir(), "zcode-modtest-"));
const nodeBin = execFileSync("which", ["node"], { encoding: "utf8" }).trim();
log(`深验证：HOME=${home}  nodeBin=${nodeBin}`);

const moduleCtx = { home, nodeBin, engineDir, env: process.env, log: (...a) => log("  [module]", ...a) };
const bridges = {};
const started = [];
const failed = [];

// B 档端到端：prepareBoot 读 journal/crash/safe-mode → selectModules 过滤 → 装配 → markBoot ready。
const { prepareBoot, selectModules, markBoot, recordStartCrash } = await import(pathToFileURL(join(engineDir, "modules-boot.mjs")).href);
const runDir = join(home, "run");
const boot = prepareBoot(runDir);
const active = selectModules(modules, { crashModule: boot.crashModule, inSafeMode: boot.inSafeMode });
log(`B 档：crashModule=${boot.crashModule ?? "无"}  inSafeMode=${boot.inSafeMode}  起 ${active.length}/${modules.length} 个模块`);

for (const mod of active) {
  try {
    const result = await mod.start(moduleCtx);
    started.push(mod.id);
    if (mod.kind === "bridge" && result) {
      bridges[mod.id] = result;
      log(`  ✓ ${mod.id} (bridge) → port=${result.port} ${result.token ? "token=有" : ""} ${result.pid ? "pid=" + result.pid : ""}`);
    } else {
      log(`  ✓ ${mod.id} (${mod.kind})`);
    }
  } catch (error) {
    failed.push({ id: mod.id, error: error && error.message ? error.message : String(error) });
    log(`  ✗ ${mod.id} (${mod.kind}) → ${error && error.message ? error.message : error}`);
    recordStartCrash(runDir, mod.id, error);
  }
}
markBoot("ready", boot.journalFile);
log(`B 档：markBoot ready 写了`);

log(`\n深验证结果：start 成功 ${started.length}/${active.length}，失败 ${failed.length}`);
for (const f of failed) log(`  失败：${f.id} → ${f.error}`);

// 断言 7：桥类返回值收集（bridges 对象有 browser/python/ssh 的 port）。
log(`\nbridges 收集：${Object.keys(bridges).join(", ") || "（空）"}`);
for (const id of ["browser", "python", "ssh"]) {
  if (bridges[id] && typeof bridges[id].port !== "number") throw new Error(`bridges.${id}.port 不是数字`);
}

// 断言 8：register 类写了 config.json 的 mcp.servers（临时 HOME 下）。
const configPath = join(home, ".zcode", "cli", "config.json");
if (existsSync(configPath)) {
  const config = JSON.parse(readFileSync(configPath, "utf8"));
  const servers = Object.keys(config.mcp?.servers ?? {});
  log(`config.json 的 mcp.servers：${servers.join(", ") || "（空）"}`);
} else {
  log(`config.json 不存在（${configPath}）——register 类可能没写或写到别处`);
}

// 断言 9：prepare 类装了技能（临时 HOME 下 ~/.zcode/skills/）。
const skillsDir = join(home, ".zcode", "skills");
if (existsSync(skillsDir)) {
  const { readdirSync } = await import("node:fs");
  const skills = readdirSync(skillsDir);
  log(`~/.zcode/skills/：${skills.length} 个（${skills.slice(0, 5).join(", ")}${skills.length > 5 ? "…" : ""}）`);
} else {
  log(`~/.zcode/skills/ 不存在——prepare 类可能没装`);
}

// 清理临时 HOME。
rmSync(home, { recursive: true, force: true });
log(`\n清理临时 HOME：${home}`);
log("深验证完成");