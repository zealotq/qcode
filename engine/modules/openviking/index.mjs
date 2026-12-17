// OpenViking 记忆库（viking://）：登记成一个 MCP 服务，十四个 ov_* 工具；ov_forget 不免确认（删除不可逆）。
// 连接配置在 ~/.zcode/openviking.json（用户自己写，照 git-credentials.json 的先例）。
export const module = {
  id: "openviking",
  name: "OpenViking 记忆库",
  kind: "register",
  order: 32,
  marker: "QCODE_OPENVIKING",
  reason: "十四个 ov_* 工具（viking:// 记忆库），ov_forget 不免确认",
  revoke: "删 modules/openviking/ + build-engine 的 openviking/",
  tools: ["ov_remember", "ov_find", "ov_read", "ov_forget", "ov_list", "ov_tree", "ov_search", "ov_write", "ov_edit", "ov_glob", "ov_grep", "ov_rule_search", "ov_download", "ov_health"],
  mcpServer: "qcode_openviking",
  start: async ({ home, nodeBin, engineDir, log }) => {
    const { registerOpenVikingServer } = await import("../../openviking/register.mjs");
    registerOpenVikingServer({ home, nodeBin, engineDir, log });
  },
};