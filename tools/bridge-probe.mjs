// 真机调试：以 MCP 角色连 python 桥，发一条 python_run，验证 :python 是否在线。
import { readFileSync } from "node:fs";
import { connect } from "node:net";

const { port, token } = JSON.parse(readFileSync("/data/data/com.qcode.zcode/files/home/.zcode/python-bridge.json", "utf8"));
console.log(`bridge ${port}`);
const socket = connect(port, "127.0.0.1", () => {
  socket.write(JSON.stringify({ kind: "hello", role: "mcp", token }) + "\n");
  socket.write(JSON.stringify({ kind: "cmd", id: "probe-1", tool: "python_run", args: { code: "print(2+3)" } }) + "\n");
});
let buf = "";
const timer = setTimeout(() => { console.log("TIMEOUT（70s 无响应）"); process.exit(2); }, 70000);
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
