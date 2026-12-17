// 连调试口，列出页面并取指定变量的计算值；第三个参数可选：一段要执行的 JS
const [,, port, vars, js] = process.argv;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let targets;
for (let i = 0; i < 40; i++) {
  try { targets = await (await fetch(`http://127.0.0.1:${port}/json`)).json(); if (targets.length) break; } catch {}
  await sleep(500);
}
if (!targets) { console.log('debug port unreachable'); process.exit(1); }
const expr = `(async()=>{await new Promise(r=>setTimeout(r,1500));${js ?? ''};const cs=getComputedStyle(document.documentElement);const out={href:location.href.split('/').pop(),cls:document.documentElement.className,skin:typeof qcodeSkin,stored:localStorage.getItem('qcode-skin')};for(const v of ${JSON.stringify(vars.split(','))})out[v]=cs.getPropertyValue(v).trim();return JSON.stringify(out)})()`;
for (const t of targets) {
  if (t.type !== 'page') continue;
  const ws = new WebSocket(t.webSocketDebuggerUrl);
  await new Promise((r, j) => { ws.onopen = r; ws.onerror = j; });
  ws.send(JSON.stringify({ id: 1, method: 'Runtime.evaluate', params: { expression: expr, awaitPromise: true, returnByValue: true } }));
  const res = await new Promise((r) => { ws.onmessage = (m) => r(JSON.parse(m.data)); });
  console.log(t.title, '→', res.result?.result?.value ?? JSON.stringify(res.result ?? res));
  ws.close();
}
