#!/usr/bin/env node
// 内置 Python 的桥（和 browser-bridge.mjs 同一套思路，专门给 Python 用）。
//
//   python-mcp.mjs（stdio 的 MCP 服务器，一个工具 python_run）
//        → 本模块监听的回环 socket（只转发）
//        → App 的界面进程里绑着的 :python 服务（PythonHost 连上来，role = "python"）
//
// 为什么 Python 要有单独的桥：Python 跑在独立的 :python 进程里（卡死能杀、崩溃不连累界面），它和引擎之间需要一条
// 通道；浏览器那条桥只认 UI 和 MCP 两种角色，混在一起会让协议变复杂。
//
// 消息一行一个 JSON：
//   python 进程连上： {"kind":"hello","role":"python","token":"…"} → {"kind":"welcome"}
//   MCP 连上：       {"kind":"hello","role":"mcp","token":"…"}    → {"kind":"welcome"}
//   MCP → python：   {"kind":"cmd","id":"…","tool":"python_run","args":{…}}
//   python → MCP：   {"kind":"result","id":"…","ok":true,"result":{…}}
//
// 超时：MCP 那边有自己的超时（比这里长一点）；这里到点先给 MCP 回一个超时结果。
import { createServer } from "node:net";
import { randomBytes, timingSafeEqual } from "node:crypto";
import { existsSync, mkdirSync, renameSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { installBuiltinSkills } from "./builtin-skills.mjs";
import { registerMcpServer as writeMcpConfig } from "./mcp-config.mjs";

const HOST = "127.0.0.1";
export const MCP_SERVER_NAME = "qcode_python";
export const PYTHON_TOOLS = ["python_run"];
/** python_run 默认等多久：模型可以传 timeoutMs（上限 300 秒），这里在它的基础上再多留 30 秒。 */
const DEFAULT_TIMEOUT_MS = 60_000;
const MAX_TIMEOUT_MS = 300_000;
const TIMEOUT_MARGIN_MS = 30_000;
/** ZCode 调 MCP 工具默认 30 秒就放弃：要盖过最长的那个（300 秒 + 余量）。 */
export const MCP_SERVER_TIMEOUT_MS = 360_000;

function sameToken(a, b) {
  const left = Buffer.from(String(a));
  const right = Buffer.from(String(b));
  return left.length === right.length && timingSafeEqual(left, right);
}

function writeJson(file, value) {
  mkdirSync(dirname(file), { recursive: true });
  const tmp = `${file}.tmp`;
  writeFileSync(tmp, JSON.stringify(value, null, 2));
  renameSync(tmp, file);
}

/**
 * 把 Python 的 MCP 服务器登记进 ZCode 的配置。python_run 不进 allowedTools：它执行的是任意代码，
 * 交给 ZCode 自己的审批（用户点一次「始终允许」之后就不弹了）。
 */
function registerMcpServer({ home, nodeBin, engineDir, port, token, log }) {
  // 幂等登记共用 mcp-config.mjs。python token 每次启动随机（见 startPythonBridge），所以这一条总会真写盘。
  // python_run 不进 allowedTools（执行任意代码，交给 ZCode 自己的审批），所以 mutate 只写 server 条目。
  writeMcpConfig(home, MCP_SERVER_NAME, (servers) => {
    servers[MCP_SERVER_NAME] = {
      command: nodeBin,
      args: [join(engineDir, "python-mcp.mjs")],
      env: { ZCODE_PYTHON_BRIDGE_PORT: String(port), ZCODE_PYTHON_BRIDGE_TOKEN: token },
      enabled: true,
      timeoutMs: MCP_SERVER_TIMEOUT_MS,
    };
  }, (message) => log(`python: ${message} (${PYTHON_TOOLS.length} tool; needs approval)`));
}

/** 技能说明是 engine/skills/python-run/SKILL.md，装进用户的技能目录（做法见 builtin-skills.mjs）。 */
function writeSkill(home, log) {
  try {
    installBuiltinSkills({ home, names: ["python-run"] });
  } catch (error) {
    log(`cannot write the python skill: ${error.message}`);
  }
}

/** 一次命令等多久：看模型给的 timeoutMs（上限 300 秒），再留一点余量。 */
function commandTimeoutMs(tool, args) {
  if (tool !== "python_run") return TIMEOUT_MARGIN_MS + DEFAULT_TIMEOUT_MS;
  const wanted = Number(args && args.timeoutMs);
  const base = Number.isFinite(wanted) && wanted > 0 ? Math.min(wanted, MAX_TIMEOUT_MS) : DEFAULT_TIMEOUT_MS;
  return base + TIMEOUT_MARGIN_MS;
}

/**
 * 起桥。返回 `{ port, token, close }`：连接信息写进状态文件给界面进程，close 只给验证脚本用。
 */
export function startPythonBridge({ home, nodeBin, engineDir, log }) {
  const token = randomBytes(32).toString("hex");
  /** python 进程的连接；同一时刻只留一个。 */
  let python = null;
  const pending = new Map();
  // B 懒起（2026-12-11）：:python 进程不再随引擎 ready 就起，改首次 python_run 才起（省 ~184MB 常驻）。
  // 桥收到 cmd 却没有 :python 连接时，写这个 flag 让界面进程（AppModel 的 poll）把 :python 拉起来，
  // cmd 挂进 held 等它连上再转发；App 消费 flag 后删掉。App 拉不起来就靠 pending 超时兜底回错。
  const wantedFlag = join(home, ".zcode", "python-wanted");
  const held = new Map();
  const markPythonWanted = () => {
    try { mkdirSync(dirname(wantedFlag), { recursive: true }); writeFileSync(wantedFlag, String(Date.now())); } catch { /* 写不动就算了，超时兜底 */ }
  };
  const flushHeld = () => {
    if (!python || python.destroyed) return;
    for (const [id, entry] of held) send(python, { kind: "cmd", id, tool: entry.tool, args: entry.args });
    held.clear();
  };

  const send = (socket, message) => {
    if (socket.destroyed) return;
    socket.write(`${JSON.stringify(message)}\n`);
  };

  function reply(socket, id, message) {
    const entry = pending.get(id);
    if (entry) clearTimeout(entry.timer);
    pending.delete(id);
    send(socket, { kind: "result", id, ...message });
  }

  function failAll(reason) {
    for (const [id, entry] of pending) {
      clearTimeout(entry.timer);
      pending.delete(id);
      send(entry.socket, { kind: "result", id, ok: false, error: { code: "python_unreachable", message: reason } });
    }
  }

  const server = createServer((socket) => {
    socket.setEncoding("utf8");
    socket.setNoDelay(true);
    let buffer = "";
    let role = null;
    socket.on("data", (chunk) => {
      buffer += chunk;
      let newline;
      while ((newline = buffer.indexOf("\n")) !== -1) {
        const line = buffer.slice(0, newline).trim();
        buffer = buffer.slice(newline + 1);
        if (line === "") continue;
        let message;
        try {
          message = JSON.parse(line);
        } catch {
          continue;
        }
        if (role === null) {
          if (message.kind !== "hello" || !sameToken(message.token, token) || !["python", "mcp"].includes(message.role)) {
            log(`python bridge: rejected a connection (${message.kind}/${message.role})`);
            socket.destroy();
            return;
          }
          role = message.role;
          if (role === "python") {
            if (python && python !== socket) python.destroy();
            python = socket;
            flushHeld(); // B：:python 连上了，把挂起的 cmd 转发过去
          }
          send(socket, { kind: "welcome" });
          // 2026-12-08 根因修复：这里原来是 return（退出整个 data 回调）。客户端把 hello 和 cmd
          // 合在一个 chunk 里发时（TCP 合并很常见），hello 处理完 return 就把 buffer 里的 cmd 吞了——
          // cmd 永远不被处理，客户端表现为 welcome ✓ 但永远等不到 result（真机 OPPO/P26 探针 70s 超时实锤）。
          // 改成 continue：hello 处理完继续处理 buffer 里的下一行（cmd）。被拒的分支仍然 return（连接都销毁了）。
          continue;
        }
        if (role === "mcp" && message.kind === "cmd" && typeof message.id === "string") {
          if (!python || python.destroyed) {
            // B 懒起：没有 :python——写 flag 让 App 起它，cmd 挂起等连上再转发（pending 超时兜底）。
            if (!held.has(message.id)) {
              held.set(message.id, { tool: message.tool, args: message.args ?? {} });
              markPythonWanted();
              const timeoutMs = commandTimeoutMs(message.tool, message.args);
              pending.set(message.id, {
                socket,
                timer: setTimeout(() => {
                  held.delete(message.id);
                  pending.delete(message.id);
                  send(socket, { kind: "result", id: message.id, ok: false, error: { code: "python_unreachable", message: `Python 进程没有在运行，App 也没把它拉起来（${message.tool} 等了 ${Math.round(timeoutMs / 1000)} 秒）` } });
                }, timeoutMs),
              });
            }
            return;
          }
          if (pending.has(message.id)) {
            // id 冲突（MCP 客户端发了重复 id）：不静默丢弃，记一笔（Keva §5.1「不能指名关账的信号不得关账」）。
            log(`python bridge: duplicate command id ${message.id} from the MCP side; the second one is dropped`);
            continue;
          }
          const timeoutMs = commandTimeoutMs(message.tool, message.args);
          pending.set(message.id, {
            socket,
            timer: setTimeout(() => {
              pending.delete(message.id);
              send(socket, { kind: "result", id: message.id, ok: false, error: { code: "timeout", message: `${message.tool} 超过 ${Math.round(timeoutMs / 1000)} 秒没有结果`, sideEffect: "uncertain" } });
            }, timeoutMs),
          });
          send(python, { kind: "cmd", id: message.id, tool: message.tool, args: message.args ?? {} });
          return;
        }
        if (role === "python" && message.kind === "result" && typeof message.id === "string") {
          const entry = pending.get(message.id);
          if (!entry) continue;
          reply(entry.socket, message.id, {
            ok: message.ok === true,
            ...(message.ok === true ? { result: message.result ?? {} } : { error: message.error ?? { code: "execution_error", message: "unknown error" } }),
          });
        }
      }
    });
    socket.on("close", () => {
      if (role === "python") {
        if (python === socket) python = null;
        failAll("Python 进程断开了（可能被杀掉或者 App 关了）");
      } else if (role === "mcp") {
        for (const [id, entry] of pending) {
          if (entry.socket !== socket) continue;
          clearTimeout(entry.timer);
          pending.delete(id);
        }
      }
    });
    socket.on("error", () => {});
  });

  return new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(0, HOST, () => {
      const { port } = server.address();
      log(`python bridge listening on ${HOST}:${port}`);
      // 再写一份到 HOME 下：files/run/engine-status.json 在护栏的受保护目录里，调试用的脚本读不到。
      try {
        writeJson(join(home, ".zcode", "python-bridge.json"), { port, token });
      } catch (error) {
        log(`cannot write ~/.zcode/python-bridge.json: ${error.message}`);
      }
      registerMcpServer({ home, nodeBin, engineDir, port, token, log });
      writeSkill(home, log);
      resolve({
        port,
        token,
        close: () => {
          if (python) python.destroy();
          for (const entry of pending.values()) clearTimeout(entry.timer);
          pending.clear();
          server.close();
        },
      });
    });
  });
}
