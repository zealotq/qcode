// git（isomorphic-git，纯 JS 的 git 子集）：登记成一个 MCP 服务，九个工具；git_push 不免确认（推到远端要用户确认）。
export const module = {
  id: "git",
  name: "git",
  kind: "register",
  order: 31,
  marker: "ZCODE_GIT_BUNDLE",
  reason: "九个 git_ 工具（isomorphic-git 纯 JS 子集），git_push 不免确认",
  revoke: "删 modules/git/ + build-engine 的 git/ + vendor/isomorphic-git",
  tools: ["git_init", "git_status", "git_diff", "git_log", "git_commit", "git_branch", "git_clone", "git_pull", "git_push"],
  mcpServer: "qcode_git",
  start: async ({ home, nodeBin, engineDir, log }) => {
    const { registerGitServer } = await import("../../git/register.mjs");
    registerGitServer({ home, nodeBin, engineDir, log });
  },
};