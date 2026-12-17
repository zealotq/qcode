// 把 OpenViking 服务登记进 ZCode 的 MCP 配置（共用 mcp-config.mjs 的幂等登记，和 git/documents 同一种做法）；
// 首跑顺带 seed 连接配置 ~/.zcode/openviking.json（不存在时写默认值，见 seedOpenVikingConfig）。
import { existsSync, mkdirSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { registerMcpServer, withApprovedTools } from "../mcp-config.mjs";
import { AUTO_APPROVED, TOOLS } from "./index.mjs";

export const OPENVIKING_SERVER_NAME = "qcode_openviking";
/** OV 的检索和抽取可能慢（手机网络 + 服务端抽取）：服务器级的超时要盖过最慢的那个操作。 */
const SERVER_TIMEOUT_MS = 180_000;

/**
 * 首跑 seed 连接配置：~/.zcode/openviking.json 不存在时写一份模板。N5 真机首跑暴露过：MCP 服务登记了、
 * 十四个工具也在，但连接文件不存在，ov_* 全回 missingConfig——登记和连接配置是两回事，登记不替用户写连接。
 *
 * 四个值都允许环境变量覆盖（connection() 本来就 env 优先），seed 只填「用户还没写」的空白；
 * 文件已存在（用户写过/改过）就不动，不覆盖用户的值。
 *
 * v30 开源清理：seed 默认值从部署便利值（tailnet IP + root_api_key + 用户名）改成空串——首跑种出
 * 模板，用户填四个值或设 ZCODE_OV_* 环境变量；url 空着时工具回「还没有配置 OpenViking 的连接」。
 * api_key 是 OV 服务端的 root_api_key（在服务端 ~/.openviking/ov.conf 里）。
 */
export function seedOpenVikingConfig({ home, log = () => {} }) {
  const file = join(home, ".zcode", "openviking.json");
  if (existsSync(file)) return;
  const config = {
    url: process.env.ZCODE_OV_URL || "",
    api_key: process.env.ZCODE_OV_API_KEY || "",
    account: process.env.ZCODE_OV_ACCOUNT || "default",
    user: process.env.ZCODE_OV_USER || "",
  };
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, `${JSON.stringify(config, null, 2)}\n`);
  log("openviking: seeded ~/.zcode/openviking.json（连接模板，env 可覆盖）");
}

/**
 * 登记。幂等：条目和 allowedTools 都没变就不写盘（正常重启走这里）。
 * 十四个工具进 allowedTools（免确认）；ov_forget 不进——删除不可逆，每次都要用户确认。
 */
export function registerOpenVikingServer({ home, nodeBin, engineDir, log = () => {} }) {
  seedOpenVikingConfig({ home, log });
  return registerMcpServer(home, OPENVIKING_SERVER_NAME, (servers, config) => {
    servers[OPENVIKING_SERVER_NAME] = {
      command: nodeBin,
      args: [join(engineDir, "openviking", "server.mjs")],
      enabled: true,
      timeoutMs: SERVER_TIMEOUT_MS,
    };
    withApprovedTools(config, OPENVIKING_SERVER_NAME, AUTO_APPROVED, ["ov_forget"]);
  }, (message) => log(`openviking: ${message} (${TOOLS.length} tools; ov_forget needs confirmation)`));
}