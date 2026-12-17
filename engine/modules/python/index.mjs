// 内置 Python 的桥：和浏览器那条一样，先起来、先把 python_run 登记进 ZCode 的配置。
// 真正的 Python 进程由界面进程绑着（:python），它连上这条桥来收命令。起不来就跳过（不影响 ZCode 本身启动）。
export const module = {
  id: "python",
  name: "内置 Python",
  kind: "bridge",
  order: 21,
  marker: "QCODE_PYTHON",
  reason: "给智能体用的 python_run（Chaquopy :python 进程经回环桥收命令），起不来就跳过",
  revoke: "删 modules/python/ + build-engine 的 python-bridge.mjs + python-mcp.mjs",
  tools: ["python_run"],
  mcpServer: "qcode_python",
  start: async ({ home, nodeBin, engineDir, log }) => {
    const { startPythonBridge } = await import("../../python-bridge.mjs");
    return startPythonBridge({ home, nodeBin, engineDir, log });
  },
};