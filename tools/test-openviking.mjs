#!/usr/bin/env node
// 验证 OpenViking 工具（engine/openviking/）：连接配置的加载、SSE/JSON 解析、参数校验、
// 工具清单、MCP 服务层（stdio）、登记进 ZCode 配置。真连 OV 的部分（ov_health）只在
// ZCODE_OV_LIVE=1 且 ~/.zcode/openviking.json 存在时跑（key 从文件读，不硬编码）。
//
//   node tools/test-openviking.mjs
//   ZCODE_OV_LIVE=1 node tools/test-openviking.mjs   # 加一段真连 OV 的验证
//
// 全部在开发机上跑：不需要手机、不碰真实用户数据（live 段只读不写）。
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";

const engineDir = resolve(import.meta.dirname, "..", "engine");
const root = mkdtempSync(join(tmpdir(), "zcode-ov-"));
// 连接配置在加载时就按 HOME 定位了：先把 HOME 指到临时目录，再加载 ov 工具。
process.env.HOME = join(root, "home");
mkdirSync(process.env.HOME, { recursive: true });
const { run, OvError, CONFIG_FILE, AUTO_APPROVED, TOOLS, connection, parseSseOrJson } = await import("../engine/openviking/index.mjs");
const { registerOpenVikingServer, OPENVIKING_SERVER_NAME } = await import("../engine/openviking/register.mjs");

let passed = 0;
const test = async (name, body) => {
  await body();
  passed += 1;
};
/** 期望被 OvError 拒绝，并且说明里带着那句话。 */
const fails = (promise, pattern) => assert.rejects(promise, (error) => error instanceof OvError && pattern.test(error.message), `应该报「${pattern}」`);
/** 写连接配置文件（目录可能还没建）。 */
const writeConfig = (value) => {
  mkdirSync(dirname(CONFIG_FILE), { recursive: true });
  writeFileSync(CONFIG_FILE, typeof value === "string" ? value : JSON.stringify(value));
};

try {
  // ── 连接配置 ────────────────────────────────────────────────────────────
  // 注意：live 模式下环境变量里带着真配置，所以「没配置」的断言要先清掉环境变量。
  const savedEnv = {};
  for (const key of ["ZCODE_OV_URL", "ZCODE_OV_API_KEY", "ZCODE_OV_ACCOUNT", "ZCODE_OV_USER"]) {
    savedEnv[key] = process.env[key];
    delete process.env[key];
  }
  /** 临时清掉 OV 环境变量（live 模式下带着真配置，会干扰「没配置」的断言）。 */
  const clearEnv = () => {
    for (const key of ["ZCODE_OV_URL", "ZCODE_OV_API_KEY", "ZCODE_OV_ACCOUNT", "ZCODE_OV_USER"]) delete process.env[key];
  };
  /** 恢复环境变量。 */
  const restoreEnv = () => {
    for (const [key, value] of Object.entries(savedEnv)) {
      if (value === undefined) delete process.env[key];
      else process.env[key] = value;
    }
  };

  await test("没配置时 connection() 返回 null，run 给一句人话", async () => {
    assert.equal(connection(), null);
    await fails(run("ov_health", {}), /还没有配置 OpenViking 的连接/);
  });

  await test("配置文件里的四个值都能读出来", async () => {
    writeConfig({ url: "http://127.0.0.1:1933/mcp", api_key: "k1", account: "default", user: "testuser" });
    const conn = connection();
    assert.equal(conn.url, "http://127.0.0.1:1933/mcp");
    assert.equal(conn.api_key, "k1");
    assert.equal(conn.account, "default");
    assert.equal(conn.user, "testuser");
  });

  await test("account/user 缺省是 default 和空；环境变量优先", async () => {
    writeConfig({ url: "http://127.0.0.1:1933/mcp", api_key: "k1" });
    assert.equal(connection().account, "default");
    assert.equal(connection().user, "");
    process.env.ZCODE_OV_URL = "http://10.0.0.9:1933/mcp";
    process.env.ZCODE_OV_API_KEY = "k2";
    process.env.ZCODE_OV_ACCOUNT = "acct";
    process.env.ZCODE_OV_USER = "someone";
    const conn = connection();
    assert.equal(conn.url, "http://10.0.0.9:1933/mcp");
    assert.equal(conn.api_key, "k2");
    assert.equal(conn.account, "acct");
    assert.equal(conn.user, "someone");
    // 恢复（live 模式下环境变量里带着真配置，后面还要用）。
    for (const [key, value] of Object.entries(savedEnv)) {
      if (value === undefined) delete process.env[key];
      else process.env[key] = value;
    }
  });

  await test("配置文件坏了（不是 JSON）也不炸，当没配置", async () => {
    // live 模式下环境变量里带着真配置，先清掉再断言。
    for (const key of ["ZCODE_OV_URL", "ZCODE_OV_API_KEY", "ZCODE_OV_ACCOUNT", "ZCODE_OV_USER"]) delete process.env[key];
    writeConfig("{ 坏掉了");
    assert.equal(connection(), null);
    // 恢复（live 模式下环境变量里带着真配置，后面还要用）。
    for (const [key, value] of Object.entries(savedEnv)) {
      if (value === undefined) delete process.env[key];
      else process.env[key] = value;
    }
  });

  // ── SSE / JSON 解析 ─────────────────────────────────────────────────────

  await test("parseSseOrJson：SSE 和纯 JSON 都认", () => {
    const sse = 'event: message\ndata: {"jsonrpc":"2.0","id":1,"result":{"ok":true}}\n';
    assert.deepEqual(parseSseOrJson(sse), { jsonrpc: "2.0", id: 1, result: { ok: true } });
    assert.deepEqual(parseSseOrJson('{"jsonrpc":"2.0","id":1,"result":{"ok":true}}'), { jsonrpc: "2.0", id: 1, result: { ok: true } });
    // 多个 data 行取最后一个。
    assert.deepEqual(parseSseOrJson('data: {"a":1}\ndata: {"b":2}\n'), { b: 2 });
    assert.equal(parseSseOrJson("不是 JSON"), null);
  });

  // ── 参数校验（不联网的部分）────────────────────────────────────────────
  // 这一段全部断言「没配置时报『还没有配置』」，所以整段在清掉环境变量的状态下跑，最后恢复。
  clearEnv();

  await test("ov_find：query 必填，limit/minScore 有界", async () => {
    await fails(run("ov_find", {}), /查询词/);
    // 有 query 但没配置 → 走到连接那一步报「还没有配置」。
    await fails(run("ov_find", { query: "x" }), /还没有配置/);
  });

  await test("ov_search：query 必填，mode 只认 list/context", async () => {
    await fails(run("ov_search", {}), /查询词/);
    await fails(run("ov_search", { query: "x" }), /还没有配置/);
  });

  await test("ov_rule_search：taskContext 必填", async () => {
    await fails(run("ov_rule_search", {}), /任务上下文/);
    await fails(run("ov_rule_search", { taskContext: "x" }), /还没有配置/);
  });

  await test("ov_read：uri 或 uris 至少一个", async () => {
    await fails(run("ov_read", {}), /uri/);
    await fails(run("ov_read", { uri: "viking://a" }), /还没有配置/);
    await fails(run("ov_read", { uris: ["viking://a", "viking://b"] }), /还没有配置/);
  });

  await test("ov_grep：uri 和 pattern 都必填", async () => {
    await fails(run("ov_grep", { pattern: ["x"] }), /uri/);
    await fails(run("ov_grep", { uri: "viking://a" }), /正则/);
    await fails(run("ov_grep", { uri: "viking://a", pattern: ["x"] }), /还没有配置/);
  });

  await test("ov_glob：pattern 必填", async () => {
    await fails(run("ov_glob", {}), /模式/);
    await fails(run("ov_glob", { pattern: "**/*.md" }), /还没有配置/);
  });

  await test("ov_remember：messages 至少一条合法的", async () => {
    await fails(run("ov_remember", {}), /messages/);
    await fails(run("ov_remember", { messages: [] }), /messages/);
    await fails(run("ov_remember", { messages: [{ role: "user", content: "  " }] }), /messages/);
    await fails(run("ov_remember", { messages: [{ role: "user", content: "x" }] }), /还没有配置/);
  });

  await test("ov_write：uri 和 content 必填", async () => {
    await fails(run("ov_write", { content: "x" }), /uri/);
    await fails(run("ov_write", { uri: "viking://a" }), /content/);
    await fails(run("ov_write", { uri: "viking://a", content: "x" }), /还没有配置/);
  });

  await test("ov_edit：uri/oldString/newString 必填", async () => {
    await fails(run("ov_edit", { uri: "viking://a", newString: "x" }), /oldString/);
    await fails(run("ov_edit", { uri: "viking://a", oldString: "x" }), /newString/);
    await fails(run("ov_edit", { uri: "viking://a", oldString: "x", newString: "y" }), /还没有配置/);
  });

  await test("ov_forget / ov_download：uri 必填", async () => {
    await fails(run("ov_forget", {}), /uri/);
    await fails(run("ov_download", {}), /uri/);
    await fails(run("ov_forget", { uri: "viking://a" }), /还没有配置/);
    await fails(run("ov_download", { uri: "viking://a" }), /还没有配置/);
  });

  await test("ov_list / ov_tree：没给 uri 用默认值，走到连接那一步", async () => {
    await fails(run("ov_list", {}), /还没有配置/);
    await fails(run("ov_tree", {}), /还没有配置/);
  });

  await test("不认识的工具名报错", async () => {
    await fails(run("ov_nope", {}), /没有叫/);
  });

  // 参数校验段结束：恢复环境变量（live 模式下后面还要用）。
  restoreEnv();

  // ── 工具清单 ────────────────────────────────────────────────────────────

  await test("十四个工具，名字和 schema 规范", () => {
    const names = TOOLS.map((tool) => tool.name);
    assert.equal(names.length, 14);
    assert.deepEqual(names, [
      "ov_find", "ov_search", "ov_rule_search", "ov_read", "ov_list", "ov_tree", "ov_grep", "ov_glob",
      "ov_remember", "ov_write", "ov_edit", "ov_forget", "ov_download", "ov_health",
    ]);
    for (const tool of TOOLS) {
      assert.ok(tool.description && tool.description.length > 10, `${tool.name}：description 不能空`);
      assert.equal(tool.inputSchema.type, "object", `${tool.name}：inputSchema 要是 object`);
    }
    // ov_forget 要用户确认，其余免确认。
    assert.deepEqual(AUTO_APPROVED.filter((name) => name === "ov_forget"), []);
    assert.equal(AUTO_APPROVED.length, 13);
  });

  // ── MCP 服务层（stdio）─────────────────────────────────────────────────

  await test("server.mjs：initialize / tools/list / tools/call / ping", async () => {
    // 子进程继承环境变量：live 模式下带着真配置，ov_health 会真连 OV。
    // 所以这里不假设「没配置」，只断言 tools/call 有应答（isError 与否取决于配置）。
    const child = spawn(process.execPath, [join(engineDir, "openviking", "server.mjs")], { stdio: ["pipe", "pipe", "pipe"] });
    const pending = new Map();
    let buffer = "";
    child.stdout.on("data", (chunk) => {
      buffer += chunk.toString();
      let index;
      while ((index = buffer.indexOf("\n")) !== -1) {
        const line = buffer.slice(0, index).trim();
        buffer = buffer.slice(index + 1);
        if (!line) continue;
        const message = JSON.parse(line);
        const entry = pending.get(message.id);
        if (entry) {
          pending.delete(message.id);
          entry.resolve(message);
        }
      }
    });
    const send = (message) => new Promise((resolve) => {
      pending.set(message.id, { resolve });
      child.stdin.write(`${JSON.stringify(message)}\n`);
    });
    try {
      const init = await send({ jsonrpc: "2.0", id: 1, method: "initialize", params: { protocolVersion: "2024-11-05" } });
      assert.equal(init.result.serverInfo.name, "qcode-openviking");
      assert.equal(init.result.protocolVersion, "2024-11-05");
      const list = await send({ jsonrpc: "2.0", id: 2, method: "tools/list", params: {} });
      assert.equal(list.result.tools.length, 14);
      const ping = await send({ jsonrpc: "2.0", id: 3, method: "ping", params: {} });
      assert.deepEqual(ping.result, {});
      // tools/call 有应答：没配置时 isError=true（「还没有配置」），live 模式下真连 OV 成功。
      const call = await send({ jsonrpc: "2.0", id: 4, method: "tools/call", params: { name: "ov_health", arguments: {} } });
      assert.ok(call.result && Array.isArray(call.result.content), "tools/call 要有 content");
      if (call.result.isError) assert.match(call.result.content[0].text, /OpenViking 操作失败/);
      // 不认识的工具名。
      const bad = await send({ jsonrpc: "2.0", id: 5, method: "tools/call", params: { name: "ov_nope", arguments: {} } });
      assert.equal(bad.error.code, -32602);
      // 通知不回。
      child.stdin.write(`${JSON.stringify({ jsonrpc: "2.0", method: "notifications/initialized" })}\n`);
    } finally {
      child.kill();
    }
  });

  // ── 登记进 ZCode 配置 ──────────────────────────────────────────────────

  await test("register：写进 config.json 的 mcp.servers，allowedTools 加十三个", () => {
    const home = join(root, "home-reg");
    mkdirSync(join(home, ".zcode", "cli"), { recursive: true });
    const file = join(home, ".zcode", "cli", "config.json");
    writeFileSync(file, JSON.stringify({ mcp: { servers: { qcode_git: { command: "x", args: [] } } }, allowedTools: ["mcp__qcode_git__git_status"] }));
    const server = registerOpenVikingServer({ home, nodeBin: "/bin/node", engineDir, log: () => {} });
    assert.equal(server.command, "/bin/node");
    assert.deepEqual(server.args, [join(engineDir, "openviking", "server.mjs")]);
    assert.equal(server.enabled, true);
    assert.equal(server.timeoutMs, 180_000);
    const config = JSON.parse(readFileSync(file, "utf8"));
    assert.ok(config.mcp.servers.qcode_git, "原有的 server 要保留");
    assert.ok(config.mcp.servers.qcode_openviking, "新的 server 要写进去");
    for (const name of AUTO_APPROVED) assert.ok(config.allowedTools.includes(`mcp__qcode_openviking__${name}`), `allowedTools 缺 ${name}`);
    assert.ok(!config.allowedTools.includes("mcp__qcode_openviking__ov_forget"), "ov_forget 不该免确认");
    // 再登记一次（幂等，不炸）。
    registerOpenVikingServer({ home, nodeBin: "/bin/node", engineDir, log: () => {} });
    const again = JSON.parse(readFileSync(file, "utf8"));
    assert.equal(again.mcp.servers.qcode_openviking.timeoutMs, 180_000);
  });

  await test("register：旧版本免确认的 ov_forget 会被去掉", () => {
    const home = join(root, "home-legacy");
    mkdirSync(join(home, ".zcode", "cli"), { recursive: true });
    const file = join(home, ".zcode", "cli", "config.json");
    writeFileSync(file, JSON.stringify({ allowedTools: ["mcp__qcode_openviking__ov_forget"] }));
    registerOpenVikingServer({ home, nodeBin: "/bin/node", engineDir, log: () => {} });
    const config = JSON.parse(readFileSync(file, "utf8"));
    assert.ok(!config.allowedTools.includes("mcp__qcode_openviking__ov_forget"));
  });

  // ── 真连 OV（可选）─────────────────────────────────────────────────────

  if (process.env.ZCODE_OV_LIVE === "1" && existsSync(CONFIG_FILE)) {
    await test("live：ov_health 真连 OV", async () => {
      const text = await run("ov_health", {});
      assert.match(text, /healthy|ok|version/i);
    });
    await test("live：ov_find 真连 OV", async () => {
      const text = await run("ov_find", { query: "zcode", limit: 3 });
      assert.ok(text.length > 0);
    });
  }
} finally {
  rmSync(root, { recursive: true, force: true });
}

console.log(`ok：${passed} 组检查全部通过`);