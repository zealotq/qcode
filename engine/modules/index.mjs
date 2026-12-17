// 适配层模块清单（目录扫描）。
//
// engine/modules/ 下每个子目录是一个能力模块，导出 `module`（见各目录的 index.mjs）。
// 这里扫目录、按 order 排序，交给 main.mjs 的启动器骨架按序装配。
//
// 为什么目录扫描而不是静态清单：加一个能力 = 加一个 modules/xxx/ 目录，这里和 main.mjs
// 都不用改。build-engine.mjs 也是扫这个目录自动收集（不再硬编码每个文件）。
//
// 模块的三类形态（kind）：
//   bridge   —— 起回环桥（browser/python/ssh），start 返回 { port, token } 或 { port, pid }，
//               main.mjs 收集后写进 statusFile，界面进程拿它去连。
//   register —— 登记一个 MCP 服务（documents/git/openviking），写 config.json 的 mcp.servers，无返回值。
//   prepare  —— 准备（builtin-skills/build-tools/npm-tools/qwen-provider），装技能/shell 函数/供应商，无返回值。
//
// 开关（switchable）：marker 指向的环境变量是「真开关」（App 侧 EngineEnv 按 Kotlin 的 EngineModules
// 清单设 "0"/"1"）的模块标 `switchable: true`。main.mjs 装配前自检该变量必须已定义（缺了 = App 侧
// 缺接线，报 error）；build-engine.mjs 构建期还做双向交叉校验（引擎 switchable ↔ Kotlin 清单）。
// 没标 switchable 的模块（documents/git/…）不受开关控制，marker 只是审计标记。

import { readdir } from "node:fs/promises";
import { join } from "node:path";
import { pathToFileURL } from "node:url";

/**
 * 扫 modules/ 目录，返回按 order 升序排好的模块列表。
 * 每个模块是它 index.mjs 导出的 `module` 对象。
 */
export async function loadModules(modulesDir) {
  const entries = await readdir(modulesDir, { withFileTypes: true });
  const modules = [];
  for (const entry of entries) {
    if (!entry.isDirectory()) continue;
    const entryFile = join(modulesDir, entry.name, "index.mjs");
    const mod = await import(pathToFileURL(entryFile).href);
    if (mod.module) modules.push(mod.module);
  }
  // order 升序；没写 order 的排最后（按 id 字典序兜底，保证稳定）。
  modules.sort((a, b) => (a.order ?? 999) - (b.order ?? 999) || String(a.id).localeCompare(String(b.id)));
  return modules;
}