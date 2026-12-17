// 把 git 服务登记进 ZCode 的 MCP 配置（共用 mcp-config.mjs 的幂等登记，和 documents/openviking 同一种做法）。
import { join } from "node:path";
import { registerMcpServer, withApprovedTools } from "../mcp-config.mjs";
import { AUTO_APPROVED, TOOLS } from "./index.mjs";

export const GIT_SERVER_NAME = "qcode_git";
/** 克隆、拉、推可能很慢（手机网络）：服务器级的超时要盖过最慢的那个操作。 */
const SERVER_TIMEOUT_MS = 420_000;

/**
 * 登记。幂等：git 服务条目和 allowedTools 都没变就不写盘（正常重启走这里——node 启动器和引擎目录的路径没变）。
 * 八个工具进 allowedTools（免确认）；git_push 不进——推到远端是对外的动作，每次都要用户确认。
 */
export function registerGitServer({ home, nodeBin, engineDir, log = () => {} }) {
  return registerMcpServer(home, GIT_SERVER_NAME, (servers, config) => {
    servers[GIT_SERVER_NAME] = {
      command: nodeBin,
      args: [join(engineDir, "git", "server.mjs")],
      enabled: true,
      timeoutMs: SERVER_TIMEOUT_MS,
    };
    withApprovedTools(config, GIT_SERVER_NAME, AUTO_APPROVED, ["git_push"]);
  }, (message) => log(`git: ${message} (${TOOLS.length} tools; git_push needs confirmation)`));
}