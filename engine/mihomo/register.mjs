// 把 mihomo 的 MCP 服务登记进 ZCode 的 MCP 配置（共用 mcp-config.mjs 的幂等登记，和 openviking/git/documents 同一种做法）；
// 首跑顺带 seed 连接配置 ~/.zcode/mihomo.json（不存在时写默认值，见 seedMihomoConfig）。
import { existsSync, mkdirSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { registerMcpServer, withApprovedTools } from "../mcp-config.mjs";
import { AUTO_APPROVED, TOOLS } from "./index.mjs";

export const MIHOMO_SERVER_NAME = "qcode_mihomo";
/** Clash API 是回环口，正常很快；ws 流工具有 ~2.5s 窗口，服务器级超时给宽一点。 */
const SERVER_TIMEOUT_MS = 60_000;

/**
 * 首跑 seed 连接配置：~/.zcode/mihomo.json 不存在时写默认值，手机首跑就能用，不用等用户手填。
 * url 默认本机回环（设备上 mihomo 由 bridge 起在 127.0.0.1:9090）；secret 默认空（config.yaml 没设 secret 时）。
 * 两个值都允许环境变量覆盖（connection() 本来就 env 优先），seed 只填「用户还没写」的空白；文件已存在就不动。
 */
export function seedMihomoConfig({ home, log = () => {} }) {
  const file = join(home, ".zcode", "mihomo.json");
  if (existsSync(file)) return;
  const config = {
    url: process.env.ZCODE_MIHOMO_URL || "http://127.0.0.1:9090",
    secret: process.env.ZCODE_MIHOMO_SECRET || "",
  };
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, `${JSON.stringify(config, null, 2)}\n`);
  log("mihomo: seeded ~/.zcode/mihomo.json（默认连接配置，env 可覆盖）");
}

/**
 * 登记。幂等：条目和 allowedTools 都没变就不写盘（正常重启走这里）。
 * 九个工具进 allowedTools；mihomo_config 的重载（PUT /configs，重读整份配置、影响最大）不免确认。
 */
export function registerMihomoServer({ home, nodeBin, engineDir, log = () => {} }) {
  seedMihomoConfig({ home, log });
  return registerMcpServer(home, MIHOMO_SERVER_NAME, (servers, config) => {
    servers[MIHOMO_SERVER_NAME] = {
      command: nodeBin,
      args: [join(engineDir, "mihomo", "server.mjs")],
      enabled: true,
      timeoutMs: SERVER_TIMEOUT_MS,
    };
    withApprovedTools(config, MIHOMO_SERVER_NAME, AUTO_APPROVED, ["mihomo_config"]);
  }, (message) => log(`mihomo: ${message} (${TOOLS.length} tools; mihomo_config reload needs confirmation)`));
}