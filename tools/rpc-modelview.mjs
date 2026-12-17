// 真机调试：连 ZCode 引擎的 ws/host RPC，调 model-selection/getView，看模型目录里有什么。
// 用法（手机上）：files/bin/node rpc-modelview.mjs
import { readFileSync } from "node:fs";

const status = JSON.parse(readFileSync("/data/data/com.qcode.zcode/files/run/engine-status.json", "utf8"));
const { host, port, token } = status;
console.log(`engine ${host}:${port} pid=${status.pid}`);

function writeVql(value) {
  if (value === 0) return [0];
  const out = [];
  for (let v = value; v !== 0; v = v >>> 7) {
    let b = v & 0x7f;
    v = v >>> 7;
    if (v > 0) b |= 0x80;
    out.push(b);
  }
  return out;
}

function serialize(value) {
  if (value === undefined) return [0];
  if (typeof value === "string") {
    const bytes = [...Buffer.from(value, "utf8")];
    return [1, ...writeVql(bytes.length), ...bytes];
  }
  if (Array.isArray(value)) {
    const out = [4, ...writeVql(value.length)];
    for (const el of value) out.push(...serialize(el));
    return out;
  }
  if (typeof value === "number" && (value | 0) === value) return [6, ...writeVql(value)];
  const json = Buffer.from(JSON.stringify(value), "utf8");
  return [5, ...writeVql(json.length), ...json];
}

function readVql(buf, pos) {
  let value = 0;
  for (let n = 0; ; n += 7) {
    const b = buf[pos];
    pos += 1;
    value |= (b & 0x7f) << n;
    if (!(b & 0x80)) return [value, pos];
  }
}

function deserialize(buf, pos = 0) {
  const tag = buf[pos];
  pos += 1;
  switch (tag) {
    case 0: return [undefined, pos];
    case 1: {
      const [len, p1] = readVql(buf, pos);
      return [buf.slice(p1, p1 + len).toString("utf8"), p1 + len];
    }
    case 4: {
      const [len, p1] = readVql(buf, pos);
      const arr = [];
      let p = p1;
      for (let i = 0; i < len; i++) {
        const [v, np] = deserialize(buf, p);
        arr.push(v);
        p = np;
      }
      return [arr, p];
    }
    case 5: {
      const [len, p1] = readVql(buf, pos);
      return [JSON.parse(buf.slice(p1, p1 + len).toString("utf8")), p1 + len];
    }
    case 6: return readVql(buf, pos);
    default: throw new Error(`unknown tag ${tag} at ${pos - 1}`);
  }
}

function frame(payload) {
  const head = Buffer.alloc(13);
  head[0] = 1;
  head.writeUInt32BE(0, 1);
  head.writeUInt32BE(0, 5);
  head.writeUInt32BE(payload.length, 9);
  return Buffer.concat([head, Buffer.from(payload)]);
}

const url = `http://${host}:${port}`;
const capRes = await fetch(`${url}/api/rpc-host-capability`, {
  method: "POST",
  headers: { Authorization: `Bearer ${token}` },
  body: "",
});
const capJson = await capRes.json();
const capability = capJson.capability;
if (!capability) throw new Error(`no capability: ${JSON.stringify(capJson).slice(0, 200)}`);
console.log(`capability ok`);

const ws = new WebSocket(`ws://${host}:${port}/ws/host`, {
  headers: {
    Authorization: `Bearer ${token}`,
    "x-zcode-rpc-host-capability": capability,
  },
});

let nextId = 1;
let initialized = false;
let viewResult = null;
let viewResolve = null;

ws.addEventListener("message", async (event) => {
  let buf;
  if (event.data instanceof Blob) buf = Buffer.from(await event.data.arrayBuffer());
  else buf = Buffer.from(event.data);
  let off = 0;
  while (off + 13 <= buf.length) {
    const type = buf[off];
    const length = buf.readUInt32BE(off + 9);
    if (off + 13 + length > buf.length) break;
    const payload = buf.slice(off + 13, off + 13 + length);
    off += 13 + length;
    if (type !== 1) continue;
    const [header, p1] = deserialize(payload, 0);
    const [body] = deserialize(payload, p1);
    const [respType, id] = header;
    if (respType === 200) {
      initialized = true;
      console.log("initialized");
      // Initialize 后发请求
      const rid = nextId++;
      const hdr = serialize([100, rid, "model-selection", "getView"]);
      const bdy = serialize([null]);
      ws.send(frame(Buffer.concat([Buffer.from(hdr), Buffer.from(bdy)])));
    } else if (respType === 201 || respType === 202 || respType === 203) {
      console.log(`response type=${respType} id=${id}`);
      viewResult = { respType, body };
      if (viewResolve) viewResolve(viewResult);
    }
  }
});

await new Promise((resolve, reject) => {
  ws.addEventListener("open", resolve);
  ws.addEventListener("error", reject);
  setTimeout(() => reject(new Error("ws open timeout")), 10000);
});
console.log("ws connected");

const result = await new Promise((resolve) => {
  viewResolve = resolve;
  setTimeout(() => resolve({ respType: -1, body: null }), 20000);
});

console.log(`\n=== model-selection/getView (type=${result.respType}) ===`);
const view = result.body;
if (view && view.providers) {
  console.log(`providers: ${view.providers.length}`);
  for (const p of view.providers) {
    console.log(`\n  provider: ${p.providerId} (${p.providerName})`);
    console.log(`    config.enabled: ${JSON.stringify(p.config?.enabled)}`);
    console.log(`    models: ${p.models?.length ?? 0}`);
    for (const m of p.models ?? []) {
      console.log(`      model: ${m.modelId}`);
      console.log(`        config.enabled: ${JSON.stringify(m.config?.enabled)}`);
      console.log(`        contextWindow: ${m.config?.properties?.contextWindow}`);
      console.log(`        optionSpecs: ${JSON.stringify(m.config?.optionSpecs)}`);
    }
  }
  console.log(`\n  preferredSelection: ${JSON.stringify(view.preferredSelection)}`);
} else {
  console.log(JSON.stringify(view).slice(0, 3000));
}
ws.close();
process.exit(0);