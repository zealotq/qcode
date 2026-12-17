// 内置 SSH 服务器（sshd）：引擎里起一个 sshd 子进程，让电脑能 ssh 进 P26。
// 开关（「设置 → 权限 → SSH 服务器」）在引擎启动时由环境变量给出，所以换开关要重启引擎。
// 起不来就跳过（不影响 ZCode 本身启动）。
export const module = {
  id: "ssh",
  name: "SSH 服务器",
  kind: "bridge",
  order: 22,
  marker: "QCODE_SSH",
  // 开关由 App 侧接线（EngineEnv 按 EngineModules 清单设值）：main.mjs 装配前自检这个变量必须已定义。
  switchable: true,
  reason: "sshd 子进程让电脑能 ssh 进手机（用户 2026-12-07 要求），起不来就跳过",
  revoke: "删 modules/ssh/ + build-engine 的 ssh-bridge.mjs + ssh/",
  // env 声明这个模块读的变量与「引擎侧默认值」：必须和 Kotlin EngineModules 的 default 一致
  // （build-engine 构建期交叉校验）。sshd 默认关——它是提权通道，默认开等于未经同意开 ssh。
  env: { QCODE_SSH: "0" },
  start: async ({ home, engineDir, env, log }) => {
    const { startSshBridge } = await import("../../ssh-bridge.mjs");
    return startSshBridge({ home, engineDir, enabled: env.QCODE_SSH === "1", log });
  },
};