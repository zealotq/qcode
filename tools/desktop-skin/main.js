// QCode 皮肤注入壳（桌面版 4.2.0 没有自定义 CSS 入口，用 Electron 的 app 目录入口挂一层）。
// 真正的应用仍是 ../orig/app.asar，这里只往每个窗口注入主题 CSS。
//
// 皮肤选择（localStorage 键 qcode-skin）：
//   omarchy（默认）——Zai Dark 槽 = Omarchy，Zai Light 槽 = Omarchy 浅色，跟随设置里的 深色/浅色/跟随系统
//   gruvbox        ——深浅两个槽都显示 Gruvbox（选择器 .qcode-gruvbox，盖在两个类之上）
//   off            ——不注入，原样
// 切换：DevTools 控制台执行 qcodeSkin('gruvbox') / qcodeSkin('omarchy') / qcodeSkin('off')，自动重载。
//
// 注入方式实测注记：
//   webContents.insertCSS 会成功返回 key，但插进去的 <style> 会被应用启动流程清掉（实测 3 次注入 0 残留），
//   而页面内手动 append 的 <style> 能活下来。所以走 executeJavaScript 注入，并在页面里放一个守卫，
//   每 1.5s 检查一次，被删就补回。
'use strict';

const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { app } = require('electron');

const SKINS = { omarchy: 'omarchy.css', gruvbox: 'gruvbox.css' };
const KEY = 'qcode-skin';
const STYLE_ID = 'qcode-skin-style';

function cssFor(wc) {
  // 皮肤存在页面自己的 localStorage 里，主进程不缓存，切换后重载自然生效
  return wc
    .executeJavaScript(`localStorage.getItem(${JSON.stringify(KEY)}) || 'omarchy'`, true)
    .then((skin) => ({ skin: Object.hasOwn(SKINS, skin) ? skin : 'off', file: SKINS[skin] }))
    .catch(() => ({ skin: 'off', file: null }));
}

// 页面端：注入/刷新样式 + 守卫。css 以字符串字面量嵌入（25KB，JSON 转义安全）。
function injectScript(css) {
  return `(async () => {
  const ID = ${JSON.stringify(STYLE_ID)};
  const cssText = ${JSON.stringify(css)};
  const gruvbox = cssText.includes('.qcode-gruvbox');
  const ensure = () => {
    let el = document.getElementById(ID);
    if (!el) { el = document.createElement('style'); el.id = ID; document.head.appendChild(el); }
    if (el.textContent !== cssText) el.textContent = cssText;
    document.documentElement.classList.toggle('qcode-gruvbox', gruvbox);
    return el.id;
  };
  ensure();
  if (!window.__qcodeSkinGuard) {
    window.__qcodeSkinGuard = setInterval(ensure, 1500);
  }
  window.qcodeSkin ??= (name) => { localStorage.setItem('qcode-skin', String(name)); location.reload(); };
  return ensure();
})()`;
}

function attach(wc) {
  const apply = async () => {
    if (wc.isDestroyed()) return;
    const url = wc.getURL();
    if (!url.startsWith('file:')) return; // 只管应用自己的页面；内嵌浏览器、外链页面不动
    const { skin, file } = await cssFor(wc);
    if (skin === 'off') {
      await wc
        .executeJavaScript(
          `document.getElementById(${JSON.stringify(STYLE_ID)})?.remove(); clearInterval(window.__qcodeSkinGuard); window.__qcodeSkinGuard = null; void 0`,
          true,
        )
        .catch(() => {});
      return;
    }
    const css = readFileSync(join(__dirname, file), 'utf8');
    await wc.executeJavaScript(injectScript(css), true).catch(() => {});
  };

  wc.on('dom-ready', () => void apply());
  // 守卫只防样式被删；皮肤切换走重载，重载会再次触发 dom-ready
}

app.on('web-contents-created', (_e, wc) => attach(wc));

require('../orig/app.asar/out/main/index.js');
