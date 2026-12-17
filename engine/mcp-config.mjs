// 把 MCP 服务登记进 ZCode 的配置（`~/.zcode/cli/config.json` 的 `mcp.servers` + `allowedTools`）。
// git/documents/openviking 三个 register 模块和 browser-bridge 的登记是同一种做法，共用这里。
//
// 幂等（2026-12-11 优化 D）：node 启动器和引擎目录的路径每次重装/换引擎版本才会变，正常重启不变。
// 之前每次启动都重写一遍（写盘 + mtime 抖动）。现在先比对待登记的 server 条目和 allowedTools，
// 逐字段一样就跳过写盘——只有真变了（重装、换引擎版本、开关改了 enabled）才落盘。
// 配置里的其它内容（用户加的 MCP、别的 allowedTools）原样保留。

import { existsSync, mkdirSync, readFileSync, renameSync, unlinkSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";

/** 配置文件路径。 */
export function mcpConfigPath(home) {
  return join(home, ".zcode", "cli", "config.json");
}

function read(file) {
  try {
    const parsed = JSON.parse(readFileSync(file, "utf8"));
    return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
  } catch {
    return {};
  }
}

/**
 * 登记一个 MCP 服务。
 *
 * @param home        引擎 home（~/.zcode 的上一级）。
 * @param serverName  MCP 服务名（qcode_git / qcode_documents / …）。
 * @param mutate      `(servers, config) => void`：往 servers 里写 serverName 这一条，并改 config.allowedTools。
 *                    在这里完成「增」和「删」（比如 git_push 退回要确认）。
 * @param log         日志。
 * @returns 登记后的 server 配置条目（不论写没写盘）。
 */
export function registerMcpServer(home, serverName, mutate, log = () => {}) {
  const file = mcpConfigPath(home);
  const config = read(file);
  const servers = (config.mcp && typeof config.mcp === "object" && config.mcp.servers) || {};
  config.mcp = { ...(config.mcp || {}), servers };

  // 旧名迁移（2026-12-12 全面 QCode 化）：zcode_* → qcode_*。有旧条目就删掉（新条目由 mutate 写），
  // allowedTools 里的 mcp__zcode_*__ 前缀跟着改。幂等：没有旧键就是空操作。
  const legacyName = serverName.startsWith("qcode_") ? "zcode_" + serverName.slice("qcode_".length) : null;
  if (legacyName && servers[legacyName]) {
    delete servers[legacyName];
    if (Array.isArray(config.allowedTools)) {
      const legacyPrefix = `mcp__${legacyName}__`;
      const newPrefix = `mcp__${serverName}__`;
      for (let i = 0; i < config.allowedTools.length; i++) {
        const tool = config.allowedTools[i];
        if (typeof tool === "string" && tool.startsWith(legacyPrefix)) {
          config.allowedTools[i] = newPrefix + tool.slice(legacyPrefix.length);
        }
      }
    }
    log(`${legacyName} → ${serverName}：迁移旧服务名`);
  }

  // 比对基线：登记前这一条 + allowedTools 长什么样。
  const beforeServer = servers[serverName];
  const beforeAllowed = JSON.stringify(Array.isArray(config.allowedTools) ? config.allowedTools : []);

  mutate(servers, config);

  // 幂等：server 条目和 allowedTools 都没变 → 跳过写盘（正常重启就走这里）。
  const afterAllowed = JSON.stringify(Array.isArray(config.allowedTools) ? config.allowedTools : []);
  if (sameEntry(beforeServer, servers[serverName]) && beforeAllowed === afterAllowed) {
    log(`${serverName} already registered (unchanged)`);
    return servers[serverName];
  }

  try {
    mkdirSync(dirname(file), { recursive: true });
    const tmp = `${file}.tmp`;
    writeFileSync(tmp, JSON.stringify(config, null, 2));
    renameSync(tmp, file);
    log(`${serverName} registered`);
  } catch (error) {
    log(`cannot write the ZCode config; ${serverName} is not registered: ${error.message}`);
  }
  return servers[serverName];
}

/**
 * 遗留清扫（2026-12-15）：LuxiInfer 仓库侧已移除（Kotlin 壳 + modules/luxiinfter），设备上留两样——
 * ① config.json 的 mcp.servers.qcode_luxiinfter（或旧名 zcode_luxiinfter）条目 + allowedTools 里的
 *    mcp__*__luxiinfter__* 工具；② 供应商配置 ~/.zcode/luxiinfter.json。引擎启动时按前缀删，幂等——
 *    没有遗留键就不写盘。
 */
export function sweepLegacyServers(home, log = () => {}) {
  const legacy = ["qcode_luxiinfter", "zcode_luxiinfter"];
  const file = mcpConfigPath(home);
  const config = read(file);
  const servers = (config.mcp && typeof config.mcp === "object" && config.mcp.servers) || {};
  let changed = false;
  for (const name of legacy) {
    if (servers[name]) {
      delete servers[name];
      changed = true;
      log(`${name}: removed legacy MCP registration`);
    }
    if (Array.isArray(config.allowedTools)) {
      const prefix = `mcp__${name}__`;
      const kept = config.allowedTools.filter((tool) => !(typeof tool === "string" && tool.startsWith(prefix)));
      if (kept.length !== config.allowedTools.length) {
        config.allowedTools = kept;
        changed = true;
        log(`${name}: removed legacy allowedTools`);
      }
    }
  }
  if (changed) {
    try {
      mkdirSync(dirname(file), { recursive: true });
      const tmp = `${file}.tmp`;
      writeFileSync(tmp, JSON.stringify(config, null, 2));
      renameSync(tmp, file);
    } catch (error) {
      log(`cannot write the ZCode config; legacy sweep incomplete: ${error.message}`);
    }
  }
  const providerFile = join(home, ".zcode", "luxiinfter.json");
  if (existsSync(providerFile)) {
    try {
      unlinkSync(providerFile);
      log("luxiinfter.json removed");
    } catch (error) {
      log(`cannot remove luxiinfter.json: ${error.message}`);
    }
  }
}

/** 两个 server 条目是否逐字段相同（键序无关）。 */
function sameEntry(a, b) {
  if (a === b) return true;
  if (!a || !b || typeof a !== "object" || typeof b !== "object") return false;
  const ka = Object.keys(a).sort();
  const kb = Object.keys(b).sort();
  if (ka.length !== kb.length) return false;
  for (let i = 0; i < ka.length; i++) {
    if (ka[i] !== kb[i]) return false;
    if (JSON.stringify(a[ka[i]]) !== JSON.stringify(b[ka[i]])) return false;
  }
  return true;
}

/** allowedTools 的增删工具（登记和退回确认共用）。 */
export function withApprovedTools(config, serverName, approved, revoked = []) {
  const allowed = new Set(Array.isArray(config.allowedTools) ? config.allowedTools.filter((item) => typeof item === "string") : []);
  for (const name of approved) allowed.add(`mcp__${serverName}__${name}`);
  for (const name of revoked) allowed.delete(`mcp__${serverName}__${name}`);
  config.allowedTools = [...allowed];
}