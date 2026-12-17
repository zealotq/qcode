// mihomo 守护进程的桥：起 files/bin/mihomo（-d 配置目录）+ 验证 external-controller 起来 +
// 返回 { started, port, ctrl, pid }，main.mjs 收进 engine-status.json 的 mihomoBridge 给界面进程读。
//
// 路径（照 ssh-bridge 的规矩）：engineDir 是 filesDir/engine/<版本>，filesDir = dirname(dirname(engineDir))；
// 二进制 files/bin/mihomo（符号链接 → nativeLibraryDir/libmihomo.so，targetSdk≥29 的 W^X exec 约束，同 sshd）；
// 配置 files/home/.config/mihomo/（config.yaml + providers/ + geosite.dat + Country.mmdb）。
//
// mihomo 监听：mixed-port 7890（HTTP+SOCKS 代理出口，喂 GeneralSection 的 HTTP_PROXY）+
// external-controller 127.0.0.1:9090（Clash RESTful API，mcp-mihomo 包它）。两个端口都在 config.yaml 里。
import { spawn } from "node:child_process";
import { cpSync, existsSync } from "node:fs";
import { dirname, join } from "node:path";

export const MIHOMO_MIXED_PORT = 7890;
export const MIHOMO_CTRL_PORT = 9090;
const CTRL_URL = `http://127.0.0.1:${MIHOMO_CTRL_PORT}`;
const STARTUP_TIMEOUT_MS = 8_000;

/** 轮询 external-controller 起来没有（GET /version，最多等 STARTUP_TIMEOUT_MS）。 */
async function waitCtrl(log) {
  const deadline = Date.now() + STARTUP_TIMEOUT_MS;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(`${CTRL_URL}/version`, { signal: AbortSignal.timeout(1500) });
      if (res.ok) {
        const d = await res.json();
        log(`mihomo bridge: controller up（${d.version ?? "?"}）`);
        return true;
      }
    } catch { /* 还没起 */ }
    await new Promise((r) => setTimeout(r, 400));
  }
  return false;
}

/**
 * 首跑 seed 配置：引擎包里的 engine/mihomo/config/（config.yaml + geosite.dat + Country.mmdb + providers/）
 * 拷到 files/home/.config/mihomo/。config.yaml 已存在（seed 过 / 用户改过 / 用户推过）就不动——不覆盖用户的。
 * 地理库 ~12MB 随引擎包走（bundle 方案，设置页一开即用，不用单独推配置）。
 */
function seedConfig({ engineDir, home, log }) {
  const src = join(engineDir, "mihomo", "config");
  const dst = join(home, ".config", "mihomo");
  if (existsSync(join(dst, "config.yaml"))) return;
  if (!existsSync(join(src, "config.yaml"))) {
    log(`mihomo bridge: 配置源 ${src}/config.yaml 不在（引擎包没带上 mihomo/config/？）`);
    return;
  }
  try {
    cpSync(src, dst, { recursive: true });
    log(`mihomo bridge: seeded ${dst}（config.yaml + 地理库 + providers，来自引擎包）`);
  } catch (error) {
    log(`mihomo bridge: seed 配置失败 ${error && error.message ? error.message : error}`);
  }
}

/**
 * 起 mihomo 守护。返回 { started, port, ctrl, pid }：
 * - 二进制缺（files/bin/mihomo 没建链接）→ started:false，不 spawn。
 * - spawn 后轮询 :9090/version，起来 → started:true + port/ctrl；超时 → started:false 但 pid 照报（守护可能慢）。
 */
export async function startMihomo({ home, engineDir, log = () => {} }) {
  const filesDir = dirname(dirname(engineDir));
  const mihomoBin = join(filesDir, "bin", "mihomo");
  const configDir = join(home, ".config", "mihomo");
  if (!existsSync(mihomoBin)) {
    log(`mihomo bridge: ${mihomoBin} missing（files/bin/mihomo 链接没建？fetch-mihomo 没跑？）`);
    return { started: false, port: 0, ctrl: 0, pid: 0 };
  }
  seedConfig({ engineDir, home, log });
  let child;
  try {
    child = spawn(mihomoBin, ["-d", configDir], { detached: true, stdio: "ignore" });
  } catch (error) {
    log(`mihomo bridge: spawn 失败 ${error && error.message ? error.message : error}`);
    return { started: false, port: 0, ctrl: 0, pid: 0 };
  }
  child.unref();
  log(`mihomo bridge: spawned pid ${child.pid}（-d ${configDir}）`);
  const up = await waitCtrl(log);
  if (!up) log("mihomo bridge: controller 没在窗口内起来（守护可能慢，或配置/端口不对）");
  return { started: up, port: up ? MIHOMO_MIXED_PORT : 0, ctrl: up ? MIHOMO_CTRL_PORT : 0, pid: child.pid };
}