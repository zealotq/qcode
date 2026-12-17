// 把文档读取服务登记进 ZCode 的 MCP 配置（共用 mcp-config.mjs 的幂等登记，和 git/openviking 同一种做法）。
import { join } from "node:path";
import { registerMcpServer, withApprovedTools } from "../mcp-config.mjs";

export const DOCUMENTS_SERVER_NAME = "qcode_documents";
export const DOCUMENT_TOOLS = ["read_document"];
/** ZCode 调 MCP 工具默认 30 秒就放弃；读大文档要更久。 */
const SERVER_TIMEOUT_MS = 120_000;

/** 登记（enabled 固定为 true：文档读取没有开关，它是基础能力）。幂等：条目没变就不写盘。返回 server 配置。 */
export function registerDocumentsServer({ home, nodeBin, engineDir, log = () => {} }) {
  return registerMcpServer(home, DOCUMENTS_SERVER_NAME, (servers, config) => {
    servers[DOCUMENTS_SERVER_NAME] = {
      command: nodeBin,
      args: [join(engineDir, "documents", "server.mjs")],
      enabled: true,
      timeoutMs: SERVER_TIMEOUT_MS,
    };
    withApprovedTools(config, DOCUMENTS_SERVER_NAME, DOCUMENT_TOOLS);
  }, (message) => log(`documents: ${message} (${DOCUMENT_TOOLS.length} tool)`));
}