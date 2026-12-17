// OpenViking 工具的实现：把 OpenViking（viking:// 记忆库）的 HTTP MCP 服务代理成给模型用的 ov_* 工具。
// 服务层（MCP、stdio）在 server.mjs，登记进 ZCode 配置在 register.mjs，给模型看的说明在 skills/openviking/。
//
// 为什么做成 MCP 服务：OpenViking 对外是 HTTP MCP（Streamable HTTP，无状态），zcode 引擎里没有 HTTP MCP 客户端。
// 这个模块用 Node 自带的 fetch 把 HTTP MCP 包起来，暴露成 stdio MCP 服务（和 git/documents 同一个模子），
// 智能体按 ~/.zcode/cli/config.json 里登记的命令把它起来。
//
// 连接配置：~/.zcode/openviking.json（照 git-credentials.json 的先例，不进日志、不出现在任何返回里）：
//   { "url": "http://<OV 主机>:1933/mcp", "api_key": "…", "account": "default", "user": "<用户名>" }
// 首跑由 register.mjs 的 seedOpenVikingConfig 写默认值（文件不存在时），用户可覆盖。
// 环境变量 ZCODE_OV_URL / ZCODE_OV_API_KEY / ZCODE_OV_ACCOUNT / ZCODE_OV_USER 可以覆盖（测试和排查用）。
//
// 工具面：OV 有 27 个工具，这里只暴露智能体日常用得上的 14 个（检索、读、写、改、删、规则、健康）。
// 管理类的（list_users/set_acl/privacy_*/add_resource/add_skill/find_mcp_tools/invoke_mcp_tool/
// list_watches/cancel_watch）留给用户在电脑上的 ov CLI 或 WorkBuddy 侧做，不占模型的工具位。
//
// 这个进程跑在智能体的进程树里，带着文件护栏（engine/file-guard.cjs）：ov_write/ov_edit 写的是
// viking:// 的 URI（不是本地路径），护栏管不到；ov_download 拿到的临时 URL 由模型自己用 curl 下载。

import { readFileSync, statSync } from "node:fs";
import { join } from "node:path";

const HOME = process.env.HOME || ".";
/** 连接配置：{ url, api_key, account, user }。 */
export const CONFIG_FILE = join(HOME, ".zcode", "openviking.json");
/** 单次 HTTP 调用的超时（手机网络 + OV 抽取可能慢）。 */
const CALL_TIMEOUT_MS = 120_000;
/** 返回给模型的文字上限（OV 的 search context 模式可能很长）。 */
const MAX_RESULT_CHARS = 40_000;

/** 给模型看的错：message 会原样返回给模型。 */
export class OvError extends Error {}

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
 * 连接配置：环境变量优先，其次 ~/.zcode/openviking.json。
 * 返回 { url, api_key, account, user }；缺 url 或 api_key 时返回 null（调用方给一句人话）。
 *
 * 缓存（2026-12-08 W7/P12）：每次工具调用都读一遍文件太频繁；缓存解析结果，按文件 mtime 失效——
 * 用户改了 openviking.json（mtime 变）下次调用自动重读，不用重启。
 */
let connCache = null;
let connCacheKey = "";
export function connection() {
  // 缓存键 = 文件 mtime + 四个环境变量（2026-12-08 W7/P12）：用户改了 openviking.json（mtime 变）
  // 或环境变量变了，下次调用自动重读，不用重启。环境变量在进程生命周期内基本不变，但测试里会变。
  const envKey = `${process.env.ZCODE_OV_URL || ""}|${process.env.ZCODE_OV_API_KEY || ""}|${process.env.ZCODE_OV_ACCOUNT || ""}|${process.env.ZCODE_OV_USER || ""}`;
  let mtime = 0;
  try { mtime = statSync(CONFIG_FILE).mtimeMs; } catch { mtime = 0; }
  const key = `${mtime}|${envKey}`;
  if (connCache !== null && key === connCacheKey) return connCache;
  const file = readJson(CONFIG_FILE);
  const url = String(process.env.ZCODE_OV_URL || file?.url || "").trim();
  const api_key = String(process.env.ZCODE_OV_API_KEY || file?.api_key || "").trim();
  const account = String(process.env.ZCODE_OV_ACCOUNT || file?.account || "default").trim();
  const user = String(process.env.ZCODE_OV_USER || file?.user || "").trim();
  connCacheKey = key;
  connCache = (url && api_key) ? { url, api_key, account, user } : null;
  return connCache;
}

function missingConfig() {
  return (
    `还没有配置 OpenViking 的连接。请用户把下面四个值写进 ${CONFIG_FILE}：` +
    `{"url": "http://<ov 主机>:1933/mcp", "api_key": "<OV 的 API key>", "account": "default", "user": "<用户名>"}。` +
    "（api_key 在 OV 服务端的 ~/.openviking/ov.conf 里，叫 root_api_key；也可以由用户直接告诉你，你写进这个文件，不要在对话里重复它。）"
  );
}

// ── HTTP MCP 客户端 ─────────────────────────────────────────────────────────

/**
 * 调一次 OV 的 HTTP MCP。返回 result 部分（JSON 值）。
 * 响应是 SSE（event: message + data: {...}）或纯 JSON，两种都认。
 */
export async function callTool(name, args = {}) {
  const conn = connection();
  if (!conn) throw new OvError(missingConfig());
  const body = {
    jsonrpc: "2.0",
    id: 1,
    method: "tools/call",
    params: { name, arguments: args },
  };
  let response;
  try {
    response = await fetch(conn.url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json, text/event-stream",
        Authorization: `Bearer ${conn.api_key}`,
        "X-OpenViking-Account": conn.account,
        "X-OpenViking-User": conn.user,
      },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(CALL_TIMEOUT_MS),
    });
  } catch (error) {
    const cause = error?.cause ?? error;
    if (/timeout|abort/i.test(`${cause?.name ?? ""} ${cause?.message ?? ""} ${error?.name ?? ""}`)) {
      throw new OvError(`连不上 OpenViking（${CALL_TIMEOUT_MS / 1000} 秒内没有应答）。检查 ${CONFIG_FILE} 里的 url 对不对、OV 服务端在不在线、手机能不能路由到它。`);
    }
    throw new OvError(`连不上 OpenViking：${firstLine(messageOf(cause)).slice(0, 300)}。检查 ${CONFIG_FILE} 里的 url 和手机的网络。`);
  }
  const text = await response.text();
  if (response.status === 401 || response.status === 403) {
    throw new OvError(`OpenViking 拒绝了连接（HTTP ${response.status}）：api_key 不对，或者账号/用户头不对。检查 ${CONFIG_FILE}。`);
  }
  if (response.status === 400) {
    throw new OvError(`OpenViking 说请求不对（HTTP 400）：${firstLine(text).slice(0, 300)}。常见原因：account 和 url 里的 account_id 不一致，或者参数不对。`);
  }
  if (!response.ok) {
    throw new OvError(`OpenViking 返回 HTTP ${response.status}：${firstLine(text).slice(0, 300)}`);
  }
  const payload = parseSseOrJson(text);
  if (payload?.error) {
    throw new OvError(`OpenViking 报错：${firstLine(payload.error.message ?? JSON.stringify(payload.error)).slice(0, 400)}`);
  }
  const result = payload?.result;
  if (result === undefined) throw new OvError(`OpenViking 的应答里没有 result：${firstLine(text).slice(0, 300)}`);
  // tools/call 的 result 是 { content: [{type:"text",text}], isError? }；把 text 拼起来。
  if (Array.isArray(result.content)) {
    const parts = result.content.map((part) => (part && typeof part.text === "string" ? part.text : JSON.stringify(part)));
    const joined = parts.join("\n");
    if (result.isError) throw new OvError(joined.slice(0, 2000) || "OpenViking 报错了（没有说明）。");
    return joined;
  }
  return JSON.stringify(result);
}

/** 响应可能是 SSE（event: message + data: {...}）或纯 JSON。取最后一个 data 行。 */
export function parseSseOrJson(text) {
  const trimmed = String(text).trim();
  if (trimmed.startsWith("{")) {
    try {
      return JSON.parse(trimmed);
    } catch {
      return null;
    }
  }
  let last = null;
  for (const line of trimmed.split("\n")) {
    if (line.startsWith("data:")) last = line.slice(5).trim();
  }
  if (!last) return null;
  try {
    return JSON.parse(last);
  } catch {
    return null;
  }
}

// ── 各个操作 ────────────────────────────────────────────────────────────────

export async function ovFind({ query, targetUri, limit, minScore, contextType, readContent }) {
  if (!given(query)) throw new OvError("检索要给查询词（query）。");
  const args = { query: String(query) };
  if (given(targetUri)) args.target_uri = String(targetUri);
  if (Number.isFinite(limit)) args.limit = Math.min(Math.max(Math.round(limit), 1), 50);
  if (Number.isFinite(minScore)) args.min_score = minScore;
  if (Array.isArray(contextType) && contextType.length > 0) args.context_type = contextType.map(String);
  if (readContent === true) args.read_content = true;
  return callTool("find", args);
}

export async function ovSearch({ query, searchType, targetUri, limit, mode, maxTokens, readContent }) {
  if (!given(query)) throw new OvError("检索要给查询词（query）。");
  const args = { query: String(query) };
  if (searchType === "semantic" || searchType === "keywords") args.search_type = searchType;
  if (given(targetUri)) args.target_uri = String(targetUri);
  if (Number.isFinite(limit)) args.limit = Math.min(Math.max(Math.round(limit), 1), 50);
  if (mode === "list" || mode === "context") args.mode = mode;
  if (Number.isFinite(maxTokens)) args.max_tokens = Math.min(Math.max(Math.round(maxTokens), 1), 200_000);
  if (readContent === true) args.read_content = true;
  return callTool("search", args);
}

export async function ovRuleSearch({ taskContext, threshold }) {
  if (!given(taskContext)) throw new OvError("规则检索要给任务上下文（taskContext）：任务目标、对象、打算做什么、已知事实。");
  const args = { task_context: String(taskContext) };
  if (Number.isFinite(threshold)) args.rule_probability_threshold = Math.min(Math.max(threshold, 0), 1);
  return callTool("rule_search", args);
}

export async function ovRead({ uri, uris, offset, limit }) {
  const list = [];
  if (given(uri)) list.push(String(uri));
  if (Array.isArray(uris)) for (const item of uris) if (given(item)) list.push(String(item));
  if (list.length === 0) throw new OvError("读文件要给 uri（一个）或 uris（多个）。");
  const args = list.length === 1 ? { uri: list[0] } : { uris: list };
  if (Number.isFinite(offset)) args.offset = Math.max(Math.round(offset), 0);
  if (Number.isFinite(limit)) args.limit = Math.round(limit);
  return callTool("read", args);
}

export async function ovList({ uri, recursive, offset, limit, sortBy, sortOrder }) {
  const args = {};
  if (given(uri)) args.uri = String(uri);
  if (recursive === true) args.recursive = true;
  if (Number.isFinite(offset)) args.offset = Math.max(Math.round(offset), 0);
  if (Number.isFinite(limit)) args.limit = Math.round(limit);
  if (sortBy === "name" || sortBy === "mtime") args.sort_by = sortBy;
  if (sortOrder === "asc" || sortOrder === "desc") args.sort_order = sortOrder;
  return callTool("list", args);
}

export async function ovTree({ uri, levelLimit, nodeLimit, includeAbstract }) {
  const args = {};
  if (given(uri)) args.uri = String(uri);
  if (Number.isFinite(levelLimit)) args.level_limit = Math.min(Math.max(Math.round(levelLimit), 1), 20);
  if (Number.isFinite(nodeLimit)) args.node_limit = Math.min(Math.max(Math.round(nodeLimit), 1), 5000);
  if (includeAbstract === true) args.include_abstract = true;
  return callTool("tree", args);
}

export async function ovGrep({ uri, pattern, caseInsensitive, nodeLimit }) {
  if (!given(uri)) throw new OvError("grep 要给目录或文件的 uri。");
  const patterns = Array.isArray(pattern) ? pattern.map(String) : given(pattern) ? [String(pattern)] : [];
  if (patterns.length === 0) throw new OvError("grep 要给正则（pattern）。");
  const args = { uri: String(uri), pattern: patterns };
  if (caseInsensitive === true) args.case_insensitive = true;
  if (Number.isFinite(nodeLimit)) args.node_limit = Math.min(Math.max(Math.round(nodeLimit), 1), 1000);
  return callTool("grep", args);
}

export async function ovGlob({ pattern, uri, nodeLimit }) {
  if (!given(pattern)) throw new OvError("glob 要给模式（pattern），比如 **/*.md。");
  const args = { pattern: String(pattern) };
  if (given(uri)) args.uri = String(uri);
  if (Number.isFinite(nodeLimit)) args.node_limit = Math.min(Math.max(Math.round(nodeLimit), 1), 5000);
  return callTool("glob", args);
}

export async function ovRemember({ messages }) {
  const list = Array.isArray(messages) ? messages : [];
  const clean = [];
  for (const item of list) {
    if (!item || typeof item !== "object") continue;
    const role = item.role === "assistant" ? "assistant" : item.role === "user" ? "user" : null;
    if (!role || !given(item.content)) continue;
    clean.push({ role, content: String(item.content) });
  }
  if (clean.length === 0) throw new OvError("remember 要给 messages：[{role: \"user\"|\"assistant\", content: \"…\"}]，至少一条。");
  return callTool("remember", { messages: clean });
}

export async function ovWrite({ uri, content, mode }) {
  if (!given(uri)) throw new OvError("写文件要给 uri（viking:// 开头的地址）。");
  if (content === undefined || content === null) throw new OvError("写文件要给 content。");
  const args = { uri: String(uri), content: String(content) };
  if (mode === "replace" || mode === "append" || mode === "create") args.mode = mode;
  return callTool("write", args);
}

export async function ovEdit({ uri, oldString, newString, replaceAll }) {
  if (!given(uri)) throw new OvError("改文件要给 uri。");
  if (oldString === undefined || oldString === null || newString === undefined || newString === null) {
    throw new OvError("改文件要给 oldString 和 newString（oldString 必须和文件里的内容一字不差，先 ov_read 看一眼）。");
  }
  const args = { uri: String(uri), old_string: String(oldString), new_string: String(newString) };
  if (replaceAll === true) args.replace_all = true;
  return callTool("edit", args);
}

export async function ovForget({ uri, recursive }) {
  if (!given(uri)) throw new OvError("删文件要给 uri。");
  const args = { uri: String(uri) };
  if (recursive === true) args.recursive = true;
  return callTool("forget", args);
}

export async function ovDownload({ uri }) {
  if (!given(uri)) throw new OvError("下载要给 uri。");
  return callTool("download", { uri: String(uri) });
}

export async function ovHealth() {
  return callTool("health", {});
}

// ── 工具清单 ───────────────────────────────────────────────────────────────

const URI = { type: "string", description: "viking:// 开头的地址（比如 viking://user/<用户名>/memories/…）" };

export const TOOLS = [
  {
    name: "ov_find",
    description:
      "在 OpenViking 记忆库里做语义检索（不带会话上下文）：返回按相关度排序的记忆、资源、技能，每条带 URI、摘要和分数。" +
      "开工先查历史经验、用户拍板过的事、以前踩过的坑时用这个。",
    inputSchema: {
      type: "object",
      properties: {
        query: { type: "string", description: "查询词（任务主题）" },
        targetUri: { type: "string", description: "只搜这个目录之下（不给就全库搜）" },
        limit: { type: "number", description: "最多返回几条，默认 10" },
        minScore: { type: "number", description: "最低相关度分数，默认 0.35" },
        contextType: { type: "array", items: { type: "string" }, description: "只要某几类上下文，比如 [\"skill\"]" },
        readContent: { type: "boolean", description: "true：连内容一起返回（慢一些）" },
      },
      required: ["query"],
    },
  },
  {
    name: "ov_search",
    description:
      "OpenViking 检索（带会话上下文和意图分析）：mode=list 返回排序列表；mode=context 返回一段可以直接注入的上下文块" +
      "（带 token 预算）。比 ov_find 重，适合「把相关背景一次性捞出来」的场合。",
    inputSchema: {
      type: "object",
      properties: {
        query: { type: "string", description: "查询词" },
        searchType: { type: "string", enum: ["semantic", "keywords"], description: "语义（默认）还是关键词" },
        targetUri: { type: "string", description: "只搜这个目录之下" },
        limit: { type: "number", description: "最多返回几条，默认 10" },
        mode: { type: "string", enum: ["list", "context"], description: "list（默认）或 context" },
        maxTokens: { type: "number", description: "context 模式的 token 预算" },
        readContent: { type: "boolean", description: "true：连内容一起返回" },
      },
      required: ["query"],
    },
  },
  {
    name: "ov_rule_search",
    description:
      "按任务上下文检索 OpenViking 里生效的规则（Rules）：把任务目标、对象、打算做什么、已知事实写进 taskContext。" +
      "返回的规则是约束，不是证据——用之前核对每条的 applies_when 和 exception。",
    inputSchema: {
      type: "object",
      properties: {
        taskContext: { type: "string", description: "任务上下文（目标、对象、计划、已知事实、未知项）" },
        threshold: { type: "number", description: "规则概率阈值，默认 0.65" },
      },
      required: ["taskContext"],
    },
  },
  {
    name: "ov_read",
    description: "读一个或几个 viking:// 文件的内容（文本按行分页；图片等二进制给的是描述）。",
    inputSchema: {
      type: "object",
      properties: {
        uri: URI,
        uris: { type: "array", items: { type: "string" }, description: "一次读多个文件" },
        offset: { type: "number", description: "从第几行开始读，默认 0" },
        limit: { type: "number", description: "最多读几行，-1 是全部" },
      },
    },
  },
  {
    name: "ov_list",
    description: "列一个 viking:// 目录下的条目（一页，可排序、可递归）。",
    inputSchema: {
      type: "object",
      properties: {
        uri: { type: "string", description: "目录地址，默认 viking://" },
        recursive: { type: "boolean", description: "true：递归列出所有后代" },
        offset: { type: "number", description: "跳过前几条" },
        limit: { type: "number", description: "最多几条" },
        sortBy: { type: "string", enum: ["name", "mtime"], description: "按名字还是修改时间排" },
        sortOrder: { type: "string", enum: ["asc", "desc"], description: "升序还是降序" },
      },
    },
  },
  {
    name: "ov_tree",
    description: "看一个 viking:// 目录的递归树（一页）。",
    inputSchema: {
      type: "object",
      properties: {
        uri: { type: "string", description: "目录地址，默认 viking://" },
        levelLimit: { type: "number", description: "最多几层，默认 3" },
        nodeLimit: { type: "number", description: "最多几个节点，默认 1000" },
        includeAbstract: { type: "boolean", description: "true：带目录摘要" },
      },
    },
  },
  {
    name: "ov_grep",
    description: "在 viking:// 文件里按正则搜内容（像 grep）。要精确文本匹配用这个；语义检索用 ov_find/ov_search。",
    inputSchema: {
      type: "object",
      properties: {
        uri: { type: "string", description: "在哪个目录或文件下搜" },
        pattern: { type: "array", items: { type: "string" }, description: "正则（可以多个）" },
        caseInsensitive: { type: "boolean", description: "忽略大小写" },
        nodeLimit: { type: "number", description: "最多几个节点，默认 10" },
      },
      required: ["uri", "pattern"],
    },
  },
  {
    name: "ov_glob",
    description: "按文件名模式找 viking:// 文件（比如 **/*.md）。按内容找用 ov_grep 或 ov_find。",
    inputSchema: {
      type: "object",
      properties: {
        pattern: { type: "string", description: "glob 模式" },
        uri: { type: "string", description: "从哪个目录开始，默认 viking://" },
        nodeLimit: { type: "number", description: "最多几个结果，默认 100" },
      },
      required: ["pattern"],
    },
  },
  {
    name: "ov_remember",
    description:
      "把信息提交给 OpenViking 做长期记忆抽取（用户说「记住这个」、分享了偏好、重要事实或值得留存的决策时用）。" +
      "抽取在后台跑，由它决定建哪些记忆、更新哪些。一条就够，不灌水。",
    inputSchema: {
      type: "object",
      properties: {
        messages: {
          type: "array",
          items: { type: "object", properties: { role: { type: "string", enum: ["user", "assistant"] }, content: { type: "string" } }, required: ["role", "content"] },
          description: "对话消息（至少一条）",
        },
      },
      required: ["messages"],
    },
  },
  {
    name: "ov_write",
    description: "往 viking:// 文件写文本（自己写的笔记、档案、状态）。改已有文件的一小段用 ov_edit；存用户给的文件用 ov_download 的 URL 或电脑侧的 ov CLI。",
    inputSchema: {
      type: "object",
      properties: {
        uri: URI,
        content: { type: "string", description: "要写的内容" },
        mode: { type: "string", enum: ["replace", "append", "create"], description: "替换（默认）、追加还是新建" },
      },
      required: ["uri", "content"],
    },
  },
  {
    name: "ov_edit",
    description: "改 viking:// 文件里的一段：oldString 必须和文件内容一字不差（先 ov_read 看一眼），替换成 newString。",
    inputSchema: {
      type: "object",
      properties: {
        uri: URI,
        oldString: { type: "string", description: "要替换的原文（一字不差）" },
        newString: { type: "string", description: "替换成的内容" },
        replaceAll: { type: "boolean", description: "true：全部替换" },
      },
      required: ["uri", "oldString", "newString"],
    },
  },
  {
    name: "ov_forget",
    description: "永久删除一个 viking:// 地址（不可逆——删之前先问用户）。",
    inputSchema: {
      type: "object",
      properties: { uri: URI, recursive: { type: "boolean", description: "true：连子节点一起删" } },
      required: ["uri"],
    },
  },
  {
    name: "ov_download",
    description: "拿一个 viking:// 文件（PDF、图片、压缩包等）的临时下载 URL（一次性，不用带 key）。拿到后用 curl -fL -o <本地路径> <url> 下载。",
    inputSchema: { type: "object", properties: { uri: URI }, required: ["uri"] },
  },
  {
    name: "ov_health",
    description: "看 OpenViking 服务端健不健康（版本、鉴权模式）。",
    inputSchema: { type: "object", properties: {} },
  },
];

/** 不用用户确认就可以调的 ov 工具；ov_forget 不在其中（删除不可逆，要用户确认）。 */
export const AUTO_APPROVED = TOOLS.map((tool) => tool.name).filter((name) => name !== "ov_forget");

const HANDLERS = {
  ov_find: ovFind,
  ov_search: ovSearch,
  ov_rule_search: ovRuleSearch,
  ov_read: ovRead,
  ov_list: ovList,
  ov_tree: ovTree,
  ov_grep: ovGrep,
  ov_glob: ovGlob,
  ov_remember: ovRemember,
  ov_write: ovWrite,
  ov_edit: ovEdit,
  ov_forget: ovForget,
  ov_download: ovDownload,
  ov_health: ovHealth,
};

/** 执行一个工具，返回给模型看的文字。出错抛 OvError。 */
export async function run(name, args = {}) {
  const handler = HANDLERS[name];
  if (!handler) throw new OvError(`没有叫「${name}」的 ov 工具。`);
  // ZCODE_OV_TRACE=1：把每次调用的参数和结果写到标准错误（排查用；手机上标准错误没人收，所以平时没有任何输出）。
  if (process.env.ZCODE_OV_TRACE === "1") process.stderr.write(`ov ${name} ${JSON.stringify(args)}\n`);
  const text = await Promise.resolve()
    .then(() => handler(args))
    .then((value) => {
      const out = typeof value === "string" ? value : JSON.stringify(value, null, 2);
      if (process.env.ZCODE_OV_TRACE === "1") process.stderr.write(`  -> ${out.slice(0, 200)}\n`);
      return out.length > MAX_RESULT_CHARS ? `${out.slice(0, MAX_RESULT_CHARS)}\n…（结果太长，截断了；要完整内容用 ov_read 按行读）` : out;
    })
    .catch((error) => {
      if (process.env.ZCODE_OV_TRACE === "1") process.stderr.write(`  !! ${error && error.message}\n`);
      throw error instanceof OvError ? error : new OvError(firstLine(messageOf(error)).slice(0, 400));
    });
  return text;
}