// mihomo（Clash Meta 代理内核）：起 mihomo 守护进程（mixed-port 7890 当外网代理出口 + external-controller
// 127.0.0.1:9090 给 MCP 控制）+ 登记 qcode_mihomo MCP 服务（九个 mihomo_* 工具，Clash API 包成 stdio MCP）。
// 开关（设置 → 代理 → mihomo）在引擎启动时由环境变量给出，换开关要重启引擎。
//
// mihomo 二进制在 nativeLibraryDir（libmihomo.so 名 + files/bin 符号链接，targetSdk≥29 的 exec 约束，
// 同 node 启动器/ripgrep 的规矩）；配置在 files/home/.config/mihomo/（config.yaml + providers + 地理库）。
// 默认关（按需拉，省内存——mihomo 守护常驻几十 MB，比 MiniCPM 的数 GB 轻，可常开也可闲置停）。
export const module = {
  id: "mihomo",
  name: "mihomo 代理",
  kind: "bridge",
  order: 25,
  marker: "QCODE_MIHOMO",
  // 开关由 App 侧接线（EngineEnv 按 EngineModules 清单设值）：main.mjs 装配前自检这个变量必须已定义。
  switchable: true,
  reason: "给智能体用的 mihomo 代理控制（Clash API 包成 stdio MCP）+ 外网代理出口（mixed-port 7890 喂 GeneralSection 的 HTTP_PROXY）",
  revoke: "删 modules/mihomo/ + build-engine 的 mihomo/",
  // 实际九工具（对齐 mihomo/index.mjs 的 TOOLS）。
  tools: ["mihomo_version", "mihomo_proxies", "mihomo_select", "mihomo_rules", "mihomo_providers", "mihomo_connections", "mihomo_traffic", "mihomo_logs", "mihomo_config"],
  mcpServer: "qcode_mihomo",
  // env 声明这个模块读的变量与「引擎侧默认值」：必须和 Kotlin EngineModules 的 default 一致（build-engine 构建期交叉校验）。
  // 两个键都声明：:main 按 marker 设的是 QCODE_MIHOMO，gate 双收兼容 QCODE_MIHOMO_ENABLED。
  env: { QCODE_MIHOMO: "0", QCODE_MIHOMO_ENABLED: "0" },
  start: async ({ home, nodeBin, engineDir, env, log }) => {
    const { registerMihomoServer } = await import("../../mihomo/register.mjs");
    registerMihomoServer({ home, nodeBin, engineDir, log });
    // 开关名双收：Kotlin 按 marker 设 QCODE_MIHOMO（EngineModules 清单），gate 兼容读
    // QCODE_MIHOMO_ENABLED——历史错层留下的潜伏 bug（开关开着 gate 读不到），一并修。
    if (env.QCODE_MIHOMO !== "1" && env.QCODE_MIHOMO_ENABLED !== "1") {
      log("mihomo: 开关关着（QCODE_MIHOMO≠1），只登记 MCP 不起守护——设置页打开后重启引擎生效");
      return { started: false, port: null, ctrl: null };
    }
    const { startMihomo } = await import("../../mihomo/bridge.mjs");
    return startMihomo({ home, nodeBin, engineDir, log });
  },
};