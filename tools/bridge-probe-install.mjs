// 真机调试：以 MCP 角色连浏览器桥，发一条 install_apk，让界面进程给一个现成的 APK 开系统安装会话。
// 和 bridge-probe.mjs（python 桥）同思路，这条打的是浏览器桥的 install_apk 通道——也就是
// engine/build-tools/cli.mjs 的 `zc install` 发请求安装的那条路（BrowserSession.kt / ApkInstaller.kt）。
//
// 用法（在设备上跑）：
//   node bridge-probe-install.mjs <browserBridgePort> <browserBridgeToken> <apkPath> [launch]
//   launch 缺省 true：用户在确认框点「安装」后，InstallResultReceiver 顺手拉起新 App。
//   port/token 从引擎状态文件 files/run/engine-status.json 的 browserBridge 段拿。
//
// 注意：result 是「安装请求发出去了」立刻回的（ApkInstaller.request 不等确认框），
// 最终结果要轮询 install-status（`zc install-status` 读的那个文件）。
import { connect } from "node:net";

const [port, token, apkPath, launchArg] = process.argv.slice(2);
if (!port || !token || !apkPath) {
  console.error("usage: bridge-probe-install.mjs <port> <token> <apkPath> [launch]");
  process.exit(64);
}
const launch = launchArg !== "false";
console.log(`bridge ${port} → install_apk ${apkPath} (launch=${launch})`);

const socket = connect(Number(port), "127.0.0.1", () => {
  socket.write(JSON.stringify({ kind: "hello", role: "mcp", token }) + "\n");
  socket.write(JSON.stringify({ kind: "cmd", id: "probe-install-1", tool: "install_apk", args: { path: apkPath, launch } }) + "\n");
});

let buf = "";
const timer = setTimeout(() => { console.log("TIMEOUT（60s 无响应）"); process.exit(2); }, 60000);
socket.on("data", (d) => {
  buf += d.toString();
  for (const line of buf.split("\n")) {
    if (!line.trim()) continue;
    try {
      const m = JSON.parse(line);
      if (m.kind === "welcome") console.log("welcome ✓");
      if (m.kind === "result") {
        clearTimeout(timer);
        console.log("result:", JSON.stringify(m));
        process.exit(m.ok ? 0 : 1);
      }
    } catch {}
  }
});
socket.on("error", (e) => { console.log("socket error:", e.message); process.exit(3); });