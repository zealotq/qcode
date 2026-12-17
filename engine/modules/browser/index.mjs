// 内置浏览器的桥：回环端口 + 令牌，连接信息一起写进状态文件。
// 桥要在加载服务端之前起来——它先把工具登记进 ZCode 的配置，智能体启动时才看得到。
// 开关（「设置 → 浏览器控制」）在引擎启动时由环境变量给出，所以换开关要重启引擎。
export const module = {
  id: "browser",
  name: "内置浏览器",
  kind: "bridge",
  order: 20,
  marker: "QCODE_BROWSER_ENABLED",
  // 开关由 App 侧接线（EngineEnv 按 EngineModules 清单设值）：main.mjs 装配前自检这个变量必须已定义。
  switchable: true,
  reason: "给智能体用的内置浏览器（Kotlin WebView 经回环桥收命令），桥在服务端加载前起来",
  revoke: "删 modules/browser/ + build-engine 的 browser-bridge.mjs + browser-mcp.mjs",
  // 实际七工具（对齐 browser-mcp.mjs 的 TOOLS）。browser_screenshot 是「将来要有」——等 1B P1 的截图工具
  // 落桥后再加（声明面等实现面，不写梦想工具；r6 缺口 11）。
  tools: ["browser_open", "browser_read", "browser_click", "browser_type", "browser_scroll", "browser_state", "browser_pdf"],
  mcpServer: "qcode_browser",
  // env 声明这个模块读的变量与「引擎侧默认值」：必须和 Kotlin EngineModules 的 default 一致
  // （build-engine 构建期交叉校验）。浏览器控制默认开：内置 qcode-browser 技能靠它。
  env: { QCODE_BROWSER_ENABLED: "1" },
  start: async ({ home, nodeBin, engineDir, env, log }) => {
    const { startBrowserBridge } = await import("../../browser-bridge.mjs");
    return startBrowserBridge({
      home,
      nodeBin,
      engineDir,
      enabled: env.QCODE_BROWSER_ENABLED === "1",
      log,
    });
  },
};