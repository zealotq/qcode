// mihomo（Clash Meta 内核）的代理控制工具：把它的 Clash RESTful API（external-controller，默认 127.0.0.1:9090）
// 包成给模型用的 mihomo_* 工具。服务层（MCP、stdio）在 server.mjs，登记进 ZCode 配置在 register.mjs。
//
// 为什么做成 MCP 服务：mihomo 对外是 Clash RESTful API（HTTP + 一个 ws 流），zcode 引擎里没有现成客户端。
// 这个模块用 Node 自带的 fetch / WebSocket 把 API 包起来，暴露成 stdio MCP 服务（和 openviking 同一个模子），
// 智能体按 ~/.zcode/cli/config.json 里登记的命令把它起来。智能体由此能：看代理状态、列分组节点、切节点、
// 看规则命中、重载订阅、看连接和流量、重载配置。
//
// 连接配置：~/.zcode/mihomo.json（照 openviking.json 的先例，secret 不进日志、不出现在任何返回里）：
//   { "url": "http://127.0.0.1:9090", "secret": "<external-controller 的 secret，可空>" }
// 首跑由 register.mjs 的 seedMihomoConfig 写默认值（文件不存在时），用户可覆盖。
// 环境变量 ZCODE_MIHOMO_URL / ZCODE_MIHOMO_SECRET 可以覆盖（测试和排查用）。
//
// 设备上 mihomo 由 modules/mihomo 的 bridge 起（mixed-port 7890 喂 GeneralSection 的 HTTP_PROXY，
// external-controller 127.0.0.1:9090 仅回环）；开发机直接对着本机跑着的 mihomo 测。

import { statSync, readFileSync } from "node:fs";
import { join } from "node:path";

const HOME = process.env.HOME || ".";
/** 连接配置：{ url, secret }。 */
export const CONFIG_FILE = join(HOME, ".zcode", "mihomo.json");
/** 单次 REST 调用的超时（回环口，正常很快；ws 流单独给窗口）。 */
const CALL_TIMEOUT_MS = 20_000;
/** ws 流（traffic/logs）读多久关（毫秒）。 */
const WS_WINDOW_MS = 2_500;
/** 返回给模型的文字上限（/proxies 全量节点可能很长）。 */
const MAX_RESULT_CHARS = 40_000;

/** 给模型看的错：message 会原样返回给模型。 */
export class MihomoError extends Error {}

const given = (value) => value !== undefined && value !== null && String(value).trim() !== "";
const messageOf = (error) => String(error?.message ?? error);
const firstLine = (text) => String(text ?? "").split("\n")[0];

// ── 连接配置 ────────────────────────────────────────────────────────────────

function readJson(file) {
  try {
    const value = JSON.parse(readFileSync(file, "utf8"));
    return value && typeof value === "object" && !Array.isArray(value) ? value : null;
  } catch {
    return null;
  }
}

/**
 * 连接配置：环境变量优先，其次 ~/.zcode/mihomo.json。返回 { url, secret }；缺 url 时返回 null。
 * 缓存按文件 mtime + 环境变量失效（用户改了文件下次调用自动重读，不用重启）。
 */
let connCache = null;
let connCacheKey = "";
export function connection() {
  const envKey = `${process.env.ZCODE_MIHOMO_URL || ""}|${process.env.ZCODE_MIHOMO_SECRET || ""}`;
  let mtime = 0;
  try { mtime = statSync(CONFIG_FILE).mtimeMs; } catch { mtime = 0; }
  const key = `${mtime}|${envKey}`;
  if (connCache !== null && key === connCacheKey) return connCache;
  const file = readJson(CONFIG_FILE);
  const url = String(process.env.ZCODE_MIHOMO_URL || file?.url || "").trim();
  const secret = String(process.env.ZCODE_MIHOMO_SECRET || file?.secret || "").trim();
  connCacheKey = key;
  connCache = url ? { url: url.replace(/\/+$/, ""), secret } : null;
  return connCache;
}

function missingConfig() {
  return (
    `还没有配置 mihomo 的连接。请用户把下面写进 ${CONFIG_FILE}：` +
    `{"url": "http://127.0.0.1:9090", "secret": "<external-controller 的 secret，可空>"}` +
    "。url 是 mihomo 的 external-controller（设备上由 bridge 起在本机回环），secret 对应 config.yaml 的 secret 字段。"
  );
}

// ── Clash RESTful API 客户端 ────────────────────────────────────────────────

/** 调一次 Clash API。path 以 / 开头（如 /proxies、/configs?path=…）。返回解析后的 JSON。 */
async function clash(method, path, body) {
  const conn = connection();
  if (!conn) throw new MihomoError(missingConfig());
  const headers = { Accept: "application/json" };
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (conn.secret) headers["Authorization"] = `Bearer ${conn.secret}`;
  let response;
  try {
    response = await fetch(`${conn.url}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: AbortSignal.timeout(CALL_TIMEOUT_MS),
    });
  } catch (error) {
    const cause = error?.cause ?? error;
    const msg = `${cause?.name ?? ""} ${cause?.message ?? ""} ${error?.name ?? ""}`;
    if (/timeout|abort/i.test(msg)) {
      throw new MihomoError(`连不上 mihomo（${CALL_TIMEOUT_MS / 1000} 秒内没有应答）。检查 ${CONFIG_FILE} 的 url、mihomo 在不在线（bridge 起没起）。`);
    }
    throw new MihomoError(`连不上 mihomo：${firstLine(messageOf(cause)).slice(0, 300)}。检查 ${CONFIG_FILE} 的 url 和 mihomo 进程。`);
  }
  const text = await response.text();
  if (response.status === 401 || response.status === 403) {
    throw new MihomoError(`mihomo 拒绝了连接（HTTP ${response.status}）：secret 不对。检查 ${CONFIG_FILE} 的 secret 与 config.yaml 的 secret 是否一致。`);
  }
  if (!response.ok) {
    throw new MihomoError(`mihomo 返回 HTTP ${response.status}：${firstLine(text).slice(0, 300)}`);
  }
  if (text.trim() === "") return {};
  try {
    return JSON.parse(text);
  } catch {
    throw new MihomoError(`mihomo 的应答不是 JSON：${firstLine(text).slice(0, 300)}`);
  }
}

/** ws 流读一个窗口（traffic/logs）：开 ws、收 WS_WINDOW_MS 内的消息、关掉。返回收到的行数组。 */
async function clashWs(path, maxLines = 400) {
  const conn = connection();
  if (!conn) throw new MihomoError(missingConfig());
  const wsUrl = `${conn.url.replace(/^http/, "ws")}${path}`;
  const lines = [];
  await new Promise((resolve) => {
    let socket;
    try {
      socket = new WebSocket(wsUrl);
    } catch {
      return resolve();
    }
    const finish = () => { try { socket.close(); } catch { /* 已关 */ } resolve(); };
    const timer = setTimeout(finish, WS_WINDOW_MS);
    socket.onopen = () => {
      if (conn.secret) {
        try { socket.send(JSON.stringify({ cmd: "" })); } catch { /* 部分实现靠 header */ }
      }
    };
    socket.onmessage = (event) => {
      const data = event?.data;
      const text = typeof data === "string" ? data : "";
      for (const line of text.split("\n")) {
        const trimmed = line.trim();
        if (trimmed) lines.push(trimmed);
      }
      if (lines.length >= maxLines) { clearTimeout(timer); finish(); }
    };
    socket.onerror = () => { clearTimeout(timer); finish(); };
    socket.onclose = () => { clearTimeout(timer); resolve(); };
  });
  return lines;
}

// ── 各个工具 ────────────────────────────────────────────────────────────────

async function mihomoVersion() {
  const d = await clash("GET", "/version");
  return `mihomo ${d.version ?? "?"}（meta=${d.meta ?? "?"}）`;
}

/** /proxies 全量可能上百节点——按组聚合：类型、当前选中、候选数、可选时列前若干节点名 + 延迟。 */
async function mihomoProxies(args = {}) {
  const d = await clash("GET", "/proxies");
  const proxies = d.proxies || {};
  const only = given(args.group) ? String(args.group) : null;
  const withDelay = args.delays !== false;
  const lines = [];
  const names = Object.keys(proxies).sort((a, b) => a.localeCompare(b));
  for (const name of names) {
    const p = proxies[name] || {};
    if (only && name !== only) continue;
    const type = p.type || "?";
    // Selector/URLTest/Fallback/LoadBalance 是组（有 all）；其余是叶子节点。
    if (Array.isArray(p.all)) {
      const now = p.now ? ` → ${p.now}` : "";
      lines.push(`[组] ${name}（${type}，${p.all.length} 候选）${now}`);
      if (only || args.verbose) {
        const show = p.all.slice(0, args.limit ? Number(args.limit) : 30);
        for (const node of show) {
          let delay = "";
          if (withDelay && Array.isArray(p.history) && p.history.length) {
            // history 是 {name, ...} 数组的旧式；延迟多在 node 维度，拿不到就略
          }
          lines.push(`    · ${node}${delay}`);
        }
        if (p.all.length > show.length) lines.push(`    …（共 ${p.all.length} 候选）`);
      }
    } else {
      // 叶子节点：只在 verbose 或单组过滤时列（不然太长）
      if (only || args.verbose) {
        const hist = Array.isArray(p.history) && p.history.length ? p.history[p.history.length - 1] : null;
        const dly = typeof hist === "number" ? ` ${hist}ms` : "";
        lines.push(`[节点] ${name}（${type}）${dly}`);
      }
    }
  }
  const out = lines.length ? lines.join("\n") : "（没有代理）";
  return out.length > MAX_RESULT_CHARS ? `${out.slice(0, MAX_RESULT_CHARS)}\n…（截断；用 group 参数只看一组）` : out;
}

async function mihomoSelect(args = {}) {
  if (!given(args.group)) throw new MihomoError("缺 group：要切哪个代理组。");
  if (!given(args.name)) throw new MihomoError("缺 name：切到哪个节点。先用 mihomo_proxies（group=…）看候选。");
  const group = String(args.group);
  const name = String(args.name);
  await clash("PUT", `/proxies/${encodeURIComponent(group)}`, { name });
  return `已把组「${group}」切到节点「${name}」。`;
}

async function mihomoRules(args = {}) {
  const d = await clash("GET", "/rules");
  const rules = d.rules || [];
  const limit = args.limit ? Number(args.limit) : 60;
  const lines = rules.slice(0, limit).map((r) => {
    const hit = r.extra && typeof r.extra.hitCount === "number" ? ` hit=${r.extra.hitCount}` : "";
    return `  ${r.index ?? "?"}. ${r.type},${r.payload} → ${r.proxy}${hit}`;
  });
  const head = `共 ${rules.length} 条规则${rules.length > limit ? `（显示前 ${limit}）` : ""}：`;
  return [head, ...lines].join("\n");
}

async function mihomoProviders(args = {}) {
  const d = await clash("GET", "/providers/proxies");
  const providers = d.providers || {};
  const names = Object.keys(providers).sort();
  if (given(args.reload)) {
    const target = String(args.reload);
    await clash("PUT", `/providers/proxies/${encodeURIComponent(target)}`);
    return `已重载订阅 provider「${target}」。`;
  }
  const lines = names.map((name) => {
    const p = providers[name] || {};
    const cnt = Array.isArray(p.proxies) ? p.proxies.length : "?";
    const veh = p.vehicleType || "?";
    const updated = p.subscriptionInfo?.updatedAt || "";
    return `  ${name}（${veh}，${cnt} 节点）${updated ? ` 更新 ${updated}` : ""}`;
  });
  return lines.length ? [`订阅 provider（${names.length}）：`, ...lines].join("\n") : "（没有 provider）";
}

async function mihomoConnections(args = {}) {
  const d = await clash("GET", "/connections");
  const conns = d.connections || [];
  const mb = (n) => `${((Number(n) || 0) / 1048576).toFixed(1)}MB`;
  const head = `累计 下载 ${mb(d.downloadTotal)} / 上传 ${mb(d.uploadTotal)}，活动连接 ${conns.length} 条：`;
  if (args.close) {
    await clash("DELETE", "/connections");
    return `${head}\n已关闭全部活动连接。`;
  }
  const show = conns.slice(0, args.limit ? Number(args.limit) : 15);
  const lines = show.map((c) => {
    const meta = c.metadata || {};
    const chain = Array.isArray(c.chains) && c.chains.length ? c.chains.join(" ← ") : "?";
    return `  ${meta.host || meta.destinationIP || "?"}:${meta.port || ""} → ${chain}  ${mb(c.upload)}/${mb(c.download)}`;
  });
  if (conns.length > show.length) lines.push(`  …（共 ${conns.length} 条）`);
  return [head, ...lines].join("\n");
}

async function mihomoTraffic() {
  // /traffic 是 ws 流（每 ~1s 推 up/down）。读一个窗口，报最近的速率。
  const lines = await clashWs("/traffic");
  if (!lines.length) return "（/traffic 窗口内没有数据——mihomo 可能没流量或 ws 没连上）";
  const recent = lines.slice(-5);
  const parsed = recent.map((l) => { try { return JSON.parse(l); } catch { return null; } }).filter(Boolean);
  if (!parsed.length) return recent.join("\n");
  const last = parsed[parsed.length - 1];
  const bps = (n) => `${((Number(n) || 0)).toLocaleString()} B/s`;
  return `最近流量（${parsed.length} 个采样，窗口 ${WS_WINDOW_MS / 1000}s）：上行 ${bps(last.up)}，下行 ${bps(last.down)}`;
}

async function mihomoLogs(args = {}) {
  // /logs 是 ws 流。读一个窗口，报最近的日志行（level 过滤可选）。
  const lines = await clashWs("/logs", 600);
  if (!lines.length) return "（/logs 窗口内没有日志）";
  let out = lines;
  if (given(args.level)) {
    const lv = String(args.level).toLowerCase();
    out = lines.filter((l) => l.toLowerCase().includes(`[${lv}]`) || l.toLowerCase().includes(lv));
  }
  const tail = out.slice(-(args.limit ? Number(args.limit) : 30));
  return [`最近日志（${out.length} 行，显示 ${tail.length}）：`, ...tail.map((l) => `  ${l}`)].join("\n");
}

async function mihomoConfig(args = {}) {
  if (given(args.reload)) {
    const path = String(args.reload);
    // Clash API 重载：PUT /configs?path=<路径>&force=true（path 在 query，body 空）。
    await clash("PUT", `/configs?force=true&path=${encodeURIComponent(path)}`);
    return `已重载配置：${path}`;
  }
  const d = await clash("GET", "/configs");
  const tun = d.tun || {};
  const lines = [
    `mode: ${d.mode ?? "?"} · mixed-port: ${d["mixed-port"] ?? d.port ?? "?"} · log-level: ${d["log-level"] ?? "?"}`,
    `TUN: enable=${tun.enable ?? false} stack=${tun.stack ?? "?"} auto-route=${tun["auto-route"] ?? "?"}`,
  ];
  if (given(args.raw)) lines.push(JSON.stringify(d, null, 2));
  return lines.join("\n");
}

// ── 工具面（给模型看的定义） ────────────────────────────────────────────────

export const TOOLS = [
  {
    name: "mihomo_version",
    description: "看 mihomo 代理内核的版本与连通性（GET /version）。排查「代理起没起、连不连得上 controller」时第一个用。",
    inputSchema: { type: "object", properties: {} },
  },
  {
    name: "mihomo_proxies",
    description:
      "列 mihomo 的代理分组和节点（GET /proxies）：每组的类型（Selector/URLTest/Fallback/LoadBalance）、当前选中节点、候选数。" +
      "给 group 只看一组（列候选节点），给 verbose 连叶子节点一起列。切节点前先用这个看候选。",
    inputSchema: {
      type: "object",
      properties: {
        group: { type: "string", description: "只看这个代理组（列它的候选节点）" },
        verbose: { type: "boolean", description: "true：连叶子节点一起列（默认只列组）" },
        limit: { type: "number", description: "每组最多列几个候选节点，默认 30" },
        delays: { type: "boolean", description: "是否带延迟（默认 true）" },
      },
    },
  },
  {
    name: "mihomo_select",
    description: "把某个代理组切到指定节点（PUT /proxies/{group}）。比如 GitHub 被墙时把 GITHUB 组切到一个能用的港/日节点。节点名从 mihomo_proxies(group=…) 拿。",
    inputSchema: {
      type: "object",
      properties: {
        group: { type: "string", description: "代理组名（如 GITHUB / AUTO / GOOGLE）" },
        name: { type: "string", description: "目标节点名" },
      },
      required: ["group", "name"],
    },
  },
  {
    name: "mihomo_rules",
    description: "列分流规则（GET /rules）：每条 类型/载荷/目标组 + 命中次数。看「某个域名走哪条规则、命中没有」。",
    inputSchema: {
      type: "object",
      properties: { limit: { type: "number", description: "最多显示几条，默认 60" } },
    },
  },
  {
    name: "mihomo_providers",
    description: "列/重载订阅 provider（GET·PUT /providers/proxies）。不给 reload 列所有 provider（节点数/更新时间）；给 reload=<名字> 热重载那个订阅（机场节点更新后用）。",
    inputSchema: {
      type: "object",
      properties: { reload: { type: "string", description: "要热重载的 provider 名（不给就只列）" } },
    },
  },
  {
    name: "mihomo_connections",
    description: "看活动连接（GET /connections）：累计上下行 + 每条连接的目标/链路/流量。给 close=true 关掉全部活动连接（重连用新节点）。",
    inputSchema: {
      type: "object",
      properties: {
        close: { type: "boolean", description: "true：关闭全部活动连接" },
        limit: { type: "number", description: "最多显示几条连接，默认 15" },
      },
    },
  },
  {
    name: "mihomo_traffic",
    description: "看实时流量（GET /traffic，ws 流读 ~2.5s 窗口）：最近的上行/下行速率。",
    inputSchema: { type: "object", properties: {} },
  },
  {
    name: "mihomo_logs",
    description: "看 mihomo 日志（GET /logs，ws 流读一个窗口）：最近的日志行，可按 level 过滤（debug/info/warning/error）。排查连接/分流问题时用。",
    inputSchema: {
      type: "object",
      properties: {
        level: { type: "string", description: "只含这个级别的行（debug/info/warning/error）" },
        limit: { type: "number", description: "最多显示几行，默认 30" },
      },
    },
  },
  {
    name: "mihomo_config",
    description: "看/重载配置（GET·PUT /configs）。不给 reload 看当前配置（mode/mixed-port/TUN/log-level）；给 reload=<路径> 重载指定 config.yaml。raw=true 返回完整 JSON。",
    inputSchema: {
      type: "object",
      properties: {
        reload: { type: "string", description: "要重载的配置文件路径（不给就只读）" },
        raw: { type: "boolean", description: "true：返回完整配置 JSON" },
      },
    },
  },
];

/** 不用用户确认就可以调的 mihomo 工具。读类全免确认；写类里 select（切节点，可逆）/providers（重载订阅）/connections（关连接）也免确认；
 *  只有 config 重载（PUT /configs，重读整份配置、影响最大）留给用户确认。 */
export const AUTO_APPROVED = TOOLS.map((tool) => tool.name).filter((name) => name !== "mihomo_config");

const HANDLERS = {
  mihomo_version: mihomoVersion,
  mihomo_proxies: mihomoProxies,
  mihomo_select: mihomoSelect,
  mihomo_rules: mihomoRules,
  mihomo_providers: mihomoProviders,
  mihomo_connections: mihomoConnections,
  mihomo_traffic: mihomoTraffic,
  mihomo_logs: mihomoLogs,
  mihomo_config: mihomoConfig,
};

/** 执行一个工具，返回给模型看的文字。出错抛 MihomoError。 */
export async function run(name, args = {}) {
  const handler = HANDLERS[name];
  if (!handler) throw new MihomoError(`没有叫「${name}」的 mihomo 工具。`);
  if (process.env.ZCODE_MIHOMO_TRACE === "1") process.stderr.write(`mihomo ${name} ${JSON.stringify(args)}\n`);
  const text = await Promise.resolve()
    .then(() => handler(args))
    .then((value) => {
      const out = typeof value === "string" ? value : JSON.stringify(value, null, 2);
      if (process.env.ZCODE_MIHOMO_TRACE === "1") process.stderr.write(`  -> ${out.slice(0, 200)}\n`);
      return out.length > MAX_RESULT_CHARS ? `${out.slice(0, MAX_RESULT_CHARS)}\n…（结果太长，截断了；用 group/limit 参数收窄）` : out;
    })
    .catch((error) => {
      if (process.env.ZCODE_MIHOMO_TRACE === "1") process.stderr.write(`  !! ${error && error.message}\n`);
      throw error instanceof MihomoError ? error : new MihomoError(firstLine(messageOf(error)).slice(0, 400));
    });
  return text;
}