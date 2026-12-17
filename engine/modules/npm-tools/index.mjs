// npm 包管理（pnpm）：模型命令里的 shell 函数（见 npm-tools.mjs）。
// 同样要在服务端启动之前做——智能体第一次执行命令时生成的那份快照里就得有这个函数。
export const module = {
  id: "npm-tools",
  name: "npm 包管理",
  kind: "prepare",
  order: 42,
  marker: "QCODE_NPM",
  reason: "pnpm 的 shell 函数（npm/install/run），智能体第一次执行命令时的快照里就得有",
  revoke: "删 modules/npm-tools/ + build-engine 的 npm-tools.mjs + npm/ + vendor/pnpm",
  start: async ({ home, log }) => {
    const { prepareNpmTools } = await import("../../npm-tools.mjs");
    prepareNpmTools({ home, log });
  },
};