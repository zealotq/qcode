#!/usr/bin/env node
// 组装 QCode 的引擎包（engine.zip）。
//
//   node engine/build-engine.mjs            构建 ZCode 并打包
//   node engine/build-engine.mjs --skip-build 只打包，复用已有的构建产物
//
// 产物在 engine/out/：engine.zip、engine.sha256、engine-version.txt。安卓工程把它们当作 assets 打进 APK，
// App 启动时解压到 files/engine/<版本>/。
//
// 引擎包的内容（都来自 upstream/ZCode 的构建产物，外加本目录的两个脚本）：
//   server/         ZCode 服务端（packages/server 的 tsup 产物），提供界面要用的全部后端服务
//   node_modules/   服务端运行需要的外部依赖（与官方命令行发行包同一份清单）
//   agent/          ZCode 智能体（zcode.cjs，桌面版同款的压缩构建）及其内置服务商配置
//   main.mjs        引擎入口：配置并启动服务端
//   android-env.cjs 预载脚本：修正安卓进程里被 Node 忽略的环境变量；把下面的护栏装进智能体进程
//   file-guard.cjs  文件访问护栏：装在每个智能体进程里，「仅 Download 文件夹」那一档生效；启动 shell 之前先过一遍命令底线
//   hardline.cjs     命令底线：少数几类灾难性的命令永远不跑（两种范围档位下都装）
//   browser-bridge.mjs  内置浏览器的桥：回环 socket + 把工具登记进 ZCode 配置（最简可用的一档）
//   browser-mcp.mjs    内置浏览器的工具服务：一个 stdio 的 MCP 服务器，七个工具
//   mcp-config.mjs     MCP 配置幂等登记共用助手（五处登记点 import；build 的 cp 清单必须带着它）
//   diag.mjs           沙箱自检（只在诊断包里跑：files/diag.flag 存在时）
//   build-tools.mjs    「在这台手机上编安卓 App」的启动准备：shell 函数、技能说明、签名密钥
//   build-tools/       同上的命令行（cli.mjs、apkzip.mjs、signing-key.mjs、scaffold.mjs）
//   builtin-skills.mjs             内置技能的安装：把 skills/ 下的每一份装到用户的技能目录
//   documents/                     文档读取（MCP 服务 read_document）：docx/xlsx/pptx/pdf/rtf/odt/epub + GBK 文本
//   git/                           git 工具（MCP 服务，九个 git_* 工具；实现在 index.mjs，基于 isomorphic-git）
//   openviking/                    OpenViking 记忆库（MCP 服务，十四个 ov_* 工具；把 OV 的 HTTP MCP 代理成 stdio）
//   npm/ + npm-tools.mjs           pnpm 的薄封装、原生包闸门，和模型命令里的 pnpm 函数
//   python-bridge.mjs             内置 Python 的桥：MCP 工具 python_run ↔ :python 进程（Python 本身在 APK 里）
//   python-mcp.mjs                python_run 的 MCP 工具服务
//   vendor/                        第三方的单文件：pnpm 本体（vendor/pnpm）、isomorphic-git（vendor/isomorphic-git）
//   bashrc.mjs                     ~/.bashrc 里由引擎维护的那几段（build-tools 和 npm-tools 共用）
//   skills/<名字>/SKILL.md         内置技能的正文，九份（见 builtin-skills.mjs）
//
// 另外还产出一份工具包 build-tools.zip（+ build-tools.sha256），同样作为 assets 打进 APK，App 启动时解压到
// files/build-tools/<版本>/：ECJ、d8、apksigner（已转成 dex 的 jar）、android.jar、LambdaMetafactory 占位 jar。
// 内容在 android/prebuilts/build-tools/ 里，由 tools/fetch-build-tools.py 生成。aapt2 不在其中——它是要执行的程序，
// 以 libaapt2.so 的名字和它的共享库一起放在 android/prebuilts/jniLibs/。
//
// 不含网页界面（界面是原生的）和终端界面运行库（只支持桌面系统）。
//
// upstream/ 不进仓库；我们对上游源码的少量改动放在 engine/patches/ 里，构建前自动打上（幂等：已打过就跳过）。

import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { chmod, cp, mkdir, readFile, readdir, rm, stat, writeFile } from "node:fs/promises";
import assert from "node:assert";
import { join, relative, resolve } from "node:path";
import { pathToFileURL } from "node:url";
import { verifyPnpmVendor } from "../tools/fetch-pnpm.mjs";
import { verifyIsogitBundle } from "../tools/build-isogit-bundle.mjs";
import { verifyEsbuildBinary } from "../tools/fetch-esbuild.mjs";

const engineDir = resolve(import.meta.dirname);
const projectRoot = resolve(engineDir, "..");
const upstream = join(projectRoot, "upstream", "ZCode");
const outDir = join(engineDir, "out");
// 暂存目录不能放在 out/ 里：out/ 整个目录会作为安卓 assets 打进 APK。
const stageDir = join(engineDir, ".build", "stage");
const logsDir = join(engineDir, "logs");

const skipBuild = process.argv.includes("--skip-build");

function log(message) {
  console.log(`[qcode:engine] ${message}`);
}

function run(command, args, options = {}) {
  log(`${command} ${args.join(" ")}`);
  const result = spawnSync(command, args, { cwd: upstream, stdio: "inherit", ...options });
  if (result.error) throw new Error(`${command} failed: ${result.error.message}`);
  if (result.status !== 0) throw new Error(`${command} ${args.join(" ")} failed with exit code ${result.status}`);
}

/**
 * 打上 engine/patches/*.patch（对上上游源码的少量改动：工具清单稳定化等）。
 * 幂等：已经打过的补丁用 `git apply --reverse --check` 认出来、跳过；两边都对不上就报错，不带着半套改动去构建。
 */
async function applyUpstreamPatches() {
  const dir = join(engineDir, "patches");
  if (!(await exists(dir))) return;
  const patches = (await readdir(dir)).filter((name) => name.endsWith(".patch")).sort();
  for (const name of patches) {
    const file = join(dir, name);
    const check = spawnSync("git", ["apply", "--check", file], { cwd: upstream, encoding: "utf8" });
    if (check.status === 0) {
      const applied = spawnSync("git", ["apply", file], { cwd: upstream, stdio: "inherit" });
      if (applied.status !== 0) throw new Error(`补丁 ${name} 打不上`);
      log(`applied upstream patch ${name}`);
      continue;
    }
    const reverse = spawnSync("git", ["apply", "--reverse", "--check", file], { cwd: upstream, encoding: "utf8" });
    if (reverse.status === 0) {
      log(`upstream patch ${name} already applied`);
      continue;
    }
    throw new Error(`补丁 ${name} 既打不上、也不像是已经打过——上游代码可能变了，先看 ${file}\n${check.stderr || ""}`);
  }
}

async function buildZCode() {
  if (skipBuild) {
    log("skipping the ZCode build; reusing existing outputs");
    return;
  }
  // 智能体：先把它依赖的各个包编译出来，再用桌面版模式打一个压缩的单文件（保留函数名）。
  run("pnpm", ["--filter", "@zcode/cli...", "build"]);
  run("pnpm", ["--filter", "@zcode/cli", "build:desktop-agent"]);
  // 服务端。包里的 build 脚本还会额外构建远程部署用的单文件，这里不需要。
  await rm(join(upstream, "packages", "server", "dist"), { force: true, recursive: true });
  run("pnpm", ["--filter", "@zcode/server", "exec", "tsup"]);
}

async function exists(path) {
  return await stat(path).then(() => true, () => false);
}

async function assertFile(file, label) {
  if (!(await exists(file))) throw new Error(`缺少 ${label}：${file}`);
}

/** 确定性的 zip：固定时间戳与顺序，同样的内容每次得到同样的包。 */
function zipDirectory(source, out) {
  const script = `
import os, sys, zipfile
stage, out = sys.argv[1], sys.argv[2]
names = []
for root, dirs, files in os.walk(stage):
    dirs.sort()
    for name in sorted(files):
        path = os.path.join(root, name)
        names.append((path, os.path.relpath(path, stage)))
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as z:
    for path, rel in names:
        mode = 0o755 if os.access(path, os.X_OK) else 0o644
        info = zipfile.ZipInfo(rel, date_time=(2026, 1, 1, 0, 0, 0))
        info.external_attr = (mode & 0xFFFF) << 16
        info.compress_type = zipfile.ZIP_DEFLATED
        with open(path, "rb") as f:
            z.writestr(info, f.read())
`;
  const result = spawnSync("python3", ["-I", "-c", script, source, out], { stdio: "inherit" });
  if (result.status !== 0) throw new Error(`zip failed: ${source}`);
  return out;
}

/** 「在手机上编安卓 App」的工具包：android/prebuilts/build-tools/ → engine/out/build-tools.zip + .sha256。 */
async function packBuildTools() {
  const source = join(projectRoot, "android", "prebuilts", "build-tools");
  await assertFile(join(source, "jars", "ecj.jar"), "在手机上编安卓 App 的工具包（先跑 tools/fetch-build-tools.py）");
  const manifest = join(source, "MANIFEST.sha256");
  await assertFile(manifest, "工具包的校验清单（先跑 tools/fetch-build-tools.py）");
  // 先核对清单：工具包里的 jar 是会被系统直接加载的，不能有一份和记录对不上的。
  for (const line of (await readFile(manifest, "utf8")).split("\n").filter(Boolean)) {
    const [expected, ...rest] = line.split(/\s+/);
    const rel = rest.join(" ");
    const actual = createHash("sha256").update(await readFile(join(source, rel))).digest("hex");
    assert.equal(actual, expected, `工具包里的 ${rel} 和 MANIFEST.sha256 对不上`);
  }
  const out = zipDirectory(source, join(outDir, "build-tools.zip"));
  const sha256 = createHash("sha256").update(await readFile(out)).digest("hex");
  await writeFile(join(outDir, "build-tools.sha256"), `${sha256}\n`);
  log(`build-tools.zip: ${((await stat(out)).size / 1e6).toFixed(1)} MB  sha256 ${sha256.slice(0, 16)}`);
}

async function walkSizes(dir) {
  const sizes = {};
  for (const entry of await readdir(dir, { withFileTypes: true })) {
    const path = join(dir, entry.name);
    if (entry.isDirectory()) {
      // 子目录的账要加进来，不能直接覆盖：以前用 Object.assign，同一个顶层目录下几个子目录互相顶掉，算出来的偏小。
      for (const [name, size] of Object.entries(await walkSizes(path))) sizes[name] = (sizes[name] || 0) + size;
    } else if (entry.isFile()) {
      const top = relative(stageDir, path).split("/")[0];
      sizes[top] = (sizes[top] || 0) + (await stat(path)).size;
    }
  }
  return sizes;
}

async function main() {
  await applyUpstreamPatches();
  // 自带的 esbuild 程序（打进 APK 的原生库目录，不在这个引擎包里；Vite、vitest 要用）：先核对一遍，
  // 省得构建到最后才发现对不上。tools/build-release.sh --no-engine 时不走这里，那个脚本里另有一步同样的核对。
  const esbuildProblem = await verifyEsbuildBinary();
  if (esbuildProblem) throw new Error(esbuildProblem);
  await mkdir(outDir, { recursive: true });
  await mkdir(logsDir, { recursive: true });
  await buildZCode();

  const serverDist = join(upstream, "packages", "server", "dist");
  const cliDist = join(upstream, "apps", "zcode-cli", "packages", "cli", "dist");
  await assertFile(join(serverDist, "entry-http.js"), "服务端入口");
  await assertFile(join(cliDist, "zcode.cjs"), "智能体");
  await assertFile(join(cliDist, "provider", "zcode-builtin.json"), "智能体内置服务商配置");

  await rm(stageDir, { force: true, recursive: true });
  await mkdir(join(stageDir, "licenses"), { recursive: true });

  // 服务端。许可声明放在 licenses/ 下，不混在代码目录里。
  await cp(serverDist, join(stageDir, "server"), {
    recursive: true,
    filter: (source) => !source.endsWith("THIRD-PARTY-NOTICES.md"),
  });
  await cp(join(serverDist, "THIRD-PARTY-NOTICES.md"), join(stageDir, "licenses", "ZCode-server-THIRD-PARTY-NOTICES.md"));

  // 智能体。
  await mkdir(join(stageDir, "agent"), { recursive: true });
  await cp(join(cliDist, "zcode.cjs"), join(stageDir, "agent", "zcode.cjs"));
  await chmod(join(stageDir, "agent", "zcode.cjs"), 0o755);
  await cp(join(cliDist, "provider"), join(stageDir, "agent", "provider"), { recursive: true });
  await cp(join(cliDist, "THIRD-PARTY-NOTICES.md"), join(stageDir, "licenses", "ZCode-agent-THIRD-PARTY-NOTICES.md"));

  // 服务端运行需要的外部依赖：直接用官方发行脚本里的函数，清单与官方命令行发行包一致。
  const { copyRuntimeNodeModules } = await import(
    pathToFileURL(join(upstream, "scripts", "zcode-distribution", "assets.mjs")).href
  );
  await copyRuntimeNodeModules(stageDir);
  // 官方清单还给智能体带了一份 playwright-core，只用于桌面版 Chrome 自动化，安卓上用不到。
  await rm(join(stageDir, "agent", "node_modules"), { force: true, recursive: true });

  // 安卓侧瘦身（2026-12-09，stage 级清理，不动上游 assets.mjs——升级上游后自动跟随）：
  //   ① node-pty 整个目录：上游只有 darwin/win32 平台包（win32 是 57.6MB 的 Windows 调试符号），
  //      而 node-pty 没有安卓版——服务端只在用到终端时才加载（docs/02 架构设计），安卓上永远加载不到；
  //      残留的 third_party/conpty Windows 二进制与 winpty 源码（3.6MB）一并排除；
  //   ② 两份 THIRD-PARTY-NOTICES.md 实测 md5 相同（各 3.4MB），去重留一份。
  // 目录不存在就跳过（上游哪天不发了也不报错）；存在就整目录排——将来上游加 linux prebuild 时
  // 安卓终端要用它，到时重新评估（排除规则在 stage 级，改这里即可）。
  {
    const nodePtyDir = join(stageDir, "node_modules", "node-pty");
    if (await exists(nodePtyDir)) {
      await rm(nodePtyDir, { force: true, recursive: true });
      log("node-pty: 整目录排除（无安卓版，服务端按需加载）");
    }
    const noticesDir = join(stageDir, "licenses");
    const [serverNotice, agentNotice] = await Promise.all([
      readFile(join(noticesDir, "ZCode-server-THIRD-PARTY-NOTICES.md")).catch(() => null),
      readFile(join(noticesDir, "ZCode-agent-THIRD-PARTY-NOTICES.md")).catch(() => null),
    ]);
    if (serverNotice && agentNotice && serverNotice.equals(agentNotice)) {
      await rm(join(noticesDir, "ZCode-agent-THIRD-PARTY-NOTICES.md"));
      log("licenses: 两份 THIRD-PARTY-NOTICES 相同，去重留 server 版");
    }
  }

  // 本项目的五个脚本。
  await cp(join(engineDir, "main.mjs"), join(stageDir, "main.mjs"));
  await cp(join(engineDir, "android-env.cjs"), join(stageDir, "android-env.cjs"));
  await cp(join(engineDir, "file-guard.cjs"), join(stageDir, "file-guard.cjs"));
  // 命令底线：file-guard.cjs 在启动 shell 之前调用它（两种范围档位下都装）。少了它护栏照常，只是底线不拦，所以必须一起带上。
  await cp(join(engineDir, "hardline.cjs"), join(stageDir, "hardline.cjs"));
  // Rust 护栏（A2，2026-12-15）：seam + 两个 crate 加载器。.so 本体不进 engine.zip——
  // tools/build-guard-so.sh 交叉编译 aarch64-linux-android → 改名 libzcode-guard-*.so（W^X，照
  // libzcode-sshd-*.so 先例）→ prebuilts/jniLibs/arm64-v8a（gradle srcDirs）；index.cjs 先解析
  // ZCODE_NATIVE_DIR、回落 ./<crate>.node（master 开发）。file-guard.cjs/hardline.cjs 顶部的
  // enable 块做重绑（RUST_ANYTHING_UNIT_* kill switch；加载失败回落 JS）。
  await cp(join(engineDir, "rust-file-guard-api.mjs"), join(stageDir, "rust-file-guard-api.mjs"));
  await mkdir(join(stageDir, "rust", "file-guard-rs"), { recursive: true });
  await mkdir(join(stageDir, "rust", "hardline-rs"), { recursive: true });
  await cp(join(engineDir, "rust", "file-guard-rs", "index.cjs"), join(stageDir, "rust", "file-guard-rs", "index.cjs"));
  await cp(join(engineDir, "rust", "hardline-rs", "index.cjs"), join(stageDir, "rust", "hardline-rs", "index.cjs"));
  // MCP 配置幂等登记的共用助手（D，2026-12-11）：browser/python 桥和 git/documents/openviking 的 register 都 import 它。
  // N5 真机首跑暴露过漏拷：四个模块全 ERR_MODULE_NOT_FOUND、桥全 0。cp 清单是显式的——引擎根目录加文件必须同步加行。
  await cp(join(engineDir, "mcp-config.mjs"), join(stageDir, "mcp-config.mjs"));
  await cp(join(engineDir, "browser-bridge.mjs"), join(stageDir, "browser-bridge.mjs"));
  await cp(join(engineDir, "browser-mcp.mjs"), join(stageDir, "browser-mcp.mjs"));
  // 内置 SSH 服务器（sshd）的桥和它的配置（sshd_config/moduli，tools/fetch-termux-tools.py 从 Termux 的
  // openssh 包里抽出来的）。2026-12-07 阶段 1：sshd-session/sshd-auth/sftp-server/ssh-keysign 四个 libexec
  // ELF 挪进了 jniLibs（libzcode-*.so，W^X 合规），engine/ssh/ 只剩配置和数据文件。
  // sshd 用 SshdSessionPath/SshdAuthPath 指到 nativeLibraryDir 里的 libzcode-*.so（ssh-bridge.mjs 拼路径）。
  await cp(join(engineDir, "ssh-bridge.mjs"), join(stageDir, "ssh-bridge.mjs"));
  await cp(join(engineDir, "ssh"), join(stageDir, "ssh"), { recursive: true });
  // 内置 Python 的桥和工具服务（Python 本身在 APK 里，由 Chaquopy 加载；引擎这边只有这条通道）。
  await cp(join(engineDir, "python-bridge.mjs"), join(stageDir, "python-bridge.mjs"));
  await cp(join(engineDir, "python-mcp.mjs"), join(stageDir, "python-mcp.mjs"));
  await cp(join(engineDir, "diag.mjs"), join(stageDir, "diag.mjs"));
  await cp(join(engineDir, "builtin-skills.mjs"), join(stageDir, "builtin-skills.mjs"));
  // 预置本地模型供应商（Qwen4-35B-A3B 去审核版，走 Tailscale）：引擎启动时写进 provider_config.json。
  await cp(join(engineDir, "qwen-provider.mjs"), join(stageDir, "qwen-provider.mjs"));
  await cp(join(engineDir, "build-tools.mjs"), join(stageDir, "build-tools.mjs"));
  await cp(join(engineDir, "bashrc.mjs"), join(stageDir, "bashrc.mjs"));
  await cp(join(engineDir, "npm-tools.mjs"), join(stageDir, "npm-tools.mjs"));
  await cp(join(engineDir, "build-tools"), join(stageDir, "build-tools"), { recursive: true });
  // npm 包管理：pnpm 本体（engine/vendor/pnpm，tools/fetch-pnpm.mjs 生成，先核对清单）、薄封装和原生包闸门（engine/npm）。
  const pnpmProblem = await verifyPnpmVendor();
  if (pnpmProblem) throw new Error(pnpmProblem);
  await cp(join(engineDir, "vendor"), join(stageDir, "vendor"), { recursive: true });
  await cp(join(engineDir, "npm"), join(stageDir, "npm"), { recursive: true });
  // git：isomorphic-git 的单文件（engine/vendor/isomorphic-git，tools/build-isogit-bundle.mjs 生成，上面已经整个拷过来）
  // 和包着它的 MCP 服务（engine/git）。单文件的 sha256 是钉死的，对不上就不出包。
  const bundleProblem = verifyIsogitBundle();
  if (bundleProblem) throw new Error(bundleProblem);
  await cp(join(engineDir, "git"), join(stageDir, "git"), { recursive: true });
  // OpenViking 记忆库（viking://）：把 OV 的 HTTP MCP 代理成 stdio MCP 服务（engine/openviking）。
  await cp(join(engineDir, "openviking"), join(stageDir, "openviking"), { recursive: true });
  // mihomo 代理（Clash Meta 内核）：起守护进程（mixed-port 7890 + external-controller 9090）+ 把 Clash
  // RESTful API 包成 stdio MCP 服务（engine/mihomo：index/server/register/bridge）。modules/mihomo/ 由下面
  // 整目录拷的 modules/ 带上，这里只拷引擎根目录的 mihomo/（cp 清单显式——漏拷会 ERR_MODULE_NOT_FOUND）。
  await cp(join(engineDir, "mihomo"), join(stageDir, "mihomo"), { recursive: true });
  // 文档读取服务：server + 各格式解析 + 随包带的 pdfjs 最小集（vendor/pdfjs，约 4 MB）。
  await cp(join(engineDir, "documents"), join(stageDir, "documents"), { recursive: true });
  // 内置技能（九份，名单见 builtin-skills.mjs）：正文是项目里的正式文件，引擎启动时原样装到用户的技能目录。
  await cp(join(engineDir, "skills"), join(stageDir, "skills"), { recursive: true });
  // 适配层模块清单（2026-12-09 A 档）：engine/modules/ 下每个子目录是一个能力模块（index.mjs 导出 module）。
  // 整个目录拷进 stage——模块的 index.mjs 用 `import("../../xxx.mjs")` 引用上面拷进来的桥/register/prepare 文件，
  // 路径在 stage 里正好对上（modules/browser/index.mjs 的 ../../ 就是 stage 根目录）。
  // main.mjs 的 loadModules 扫这个目录按 order 装配；加一个能力 = 加一个 modules/xxx/ 目录，这里不用改。
  await cp(join(engineDir, "modules"), join(stageDir, "modules"), { recursive: true });
  // 崩溃归因 + 安全模式（B 档）：main.mjs 的装配循环用它的 prepareBoot/selectModules/markBoot/recordStartCrash。
  await cp(join(engineDir, "modules-boot.mjs"), join(stageDir, "modules-boot.mjs"));

  const rootPackage = JSON.parse(await readFile(join(upstream, "package.json"), "utf8"));
  const commit = spawnSync("git", ["rev-parse", "--short=12", "HEAD"], { cwd: upstream, encoding: "utf8" }).stdout.trim();
  const upstreamDirty = spawnSync("git", ["status", "--porcelain"], { cwd: upstream, encoding: "utf8" }).stdout.trim() !== "";
  const builtAt = new Date().toISOString();
  await writeFile(
    join(stageDir, "engine-version.txt"),
    [
      `qcode ${rootPackage.version}`,
      `upstream zai-org/ZCode@${commit}${upstreamDirty ? " (with local changes)" : ""}`,
      `engine built ${builtAt}`,
      "",
    ].join("\n"),
  );

  // 不能有符号链接：引擎包会被解压到 App 的私有目录，符号链接指向的 pnpm 存储在那里不存在。
  const scan = async (dir) => {
    for (const entry of await readdir(dir, { withFileTypes: true })) {
      const path = join(dir, entry.name);
      if (entry.isSymbolicLink()) throw new Error(`引擎包里有符号链接：${relative(stageDir, path)}`);
      if (entry.isDirectory()) await scan(path);
    }
  };
  await scan(stageDir);

  // 垫片自检（2026-12-09 垫片审计，照 DSH-Android 的「零补丁」纪律）：
  // 上游源码的垫片（engine/patches/SHIMS.md 登记）打进 agent/zcode.cjs 后，检查标记字符串在不在——
  //   S1 工具清单稳定排序+冻结+探针：标记 applyToolFreeze（tool-order.ts 的导出，压缩后函数名保留）。
  //   S2 git 快照 isogit 兜底：2026-12-10 退役（撤销条件达成——设备上有 git 二进制，Termux git 2.56.1
  //   在 AINOTE/P26 双机真机实验跑通快照命令），0002 补丁移除、快照走真 git；runIsogit 标记随之消失，检查项移除。
  //   S7 智能体自述产品名：标记 "You are QCode"（cli-prefix.ts 的字符串字面量，压缩后保留；
  //   同补丁的 env-info.ts 归属行一起验）。
  // 标记不在 = 补丁没打上（升级上游后 rebase 漏了），明确报错，不带着半套改动出包。
  {
    const agentFile = join(stageDir, "agent", "zcode.cjs");
    const agentSrc = await readFile(agentFile, "utf8");
    const shims = [
      { id: "S1 toolset-order", marker: "applyToolFreeze" },
      { id: "S7 agent-identity", marker: "You are QCode" },
    ];
    for (const shim of shims) {
      if (!agentSrc.includes(shim.marker)) {
        throw new Error(`垫片自检失败：${shim.id} 的标记 "${shim.marker}" 不在 agent/zcode.cjs 里——补丁可能没打上（升级上游后看 engine/patches/SHIMS.md 重做）`);
      }
      log(`shim check: ${shim.id} (${shim.marker}) OK`);
    }
  }

  // 模块开关交叉校验（2026-12-09 清单驱动化，照上面垫片自检的模式）：
  // 引擎侧标 switchable 的模块开关，必须和 App 侧的 EngineModules.kt 清单一一对应——
  //   引擎标了、Kotlin 没接 = 开关不生效（模块永远按清单默认值跑）；
  //   Kotlin 接了、引擎没标 = 环境变量没人读（静默无效）。
  // 默认值也必须一致（第二轮审核 R1：ssh 的 env 曾写 "1" 而 Kotlin 默认 false——
  // 一旦有人实现 env 兜底，sshd 会默认打开，安全姿态翻转）。
  // 两边对不上就报错不出包；运行期 main.mjs 还有「开关没设」的自检日志兜底。
  {
    const kotlinFile = resolve(engineDir, "..", "android/app/src/main/java/com/qcode/zcode/engine/EngineModules.kt");
    const kotlinSrc = await readFile(kotlinFile, "utf8");
    const engineSwitches = [];
    for (const entry of await readdir(join(stageDir, "modules"), { withFileTypes: true })) {
      if (!entry.isDirectory()) continue;
      const src = await readFile(join(stageDir, "modules", entry.name, "index.mjs"), "utf8");
      const marker = src.match(/marker:\s*"([^"]+)"/)?.[1];
      if (!marker || !/switchable:\s*true/.test(src)) continue;
      // 引擎侧声明的默认值（env: { KEY: "0"/"1" }）；没声明就是 undefined，不参与比较。
      const envDefault = src.match(/env:\s*\{[^}]*:\s*"([01])"/)?.[1];
      engineSwitches.push({ id: entry.name, marker, envDefault });
    }
    const kotlinSwitches = [...kotlinSrc.matchAll(/id\s*=\s*"([^"]+)".*?marker\s*=\s*"([^"]+)".*?default\s*=\s*(true|false)/g)].map((m) => ({
      id: m[1], marker: m[2], default: m[3] === "true",
    }));
    for (const sw of engineSwitches) {
      if (!kotlinSwitches.some((k) => k.marker === sw.marker)) {
        throw new Error(`模块开关交叉校验失败：引擎侧 switchable 的 "${sw.marker}" 不在 App 侧 EngineModules.kt 清单里（加开关 = 引擎 modules/ 加 switchable + 清单各一处）`);
      }
    }
    for (const sw of kotlinSwitches) {
      const engine = engineSwitches.find((e) => e.marker === sw.marker);
      if (!engine) {
        throw new Error(`模块开关交叉校验失败：App 侧 EngineModules.kt 里的 "${sw.marker}" 在引擎侧没有 switchable 模块（清单 stale？删掉，或给对应的引擎模块加 switchable: true）`);
      }
      if (engine.envDefault !== undefined && (engine.envDefault === "1") !== sw.default) {
        throw new Error(`模块开关默认值不一致：${sw.marker} 引擎侧 env 默认 ${engine.envDefault}，App 侧 default=${sw.default}——两边必须一致（默认值是单一事实源）`);
      }
    }
    log(`module switch cross-check: ${engineSwitches.length} switches OK (${engineSwitches.map((s) => s.marker).join(", ")})`);
  }

  await packBuildTools();
  const zip = zipDirectory(stageDir, join(outDir, "engine.zip"));
  const sha256 = createHash("sha256").update(await readFile(zip)).digest("hex");
  await writeFile(join(outDir, "engine.sha256"), `${sha256}\n`);
  // rust 标记（A2）：护栏 .so 落位状态——jniLibs/arm64-v8a 两件 libzcode-guard-*.so 的 sha256 前 16
  //（tools/build-guard-so.sh 落位，dev-cycle/build-release 在本脚本之前跑它）。无 .so = JS 回落
  //（file-guard.cjs/hardline.cjs 顶部 enable 块 + index.cjs 的 try/catch 接住）。
  const jni = resolve(engineDir, "..", "android", "prebuilts", "jniLibs", "arm64-v8a");
  const guardMarks = [];
  for (const [lib, name] of [["libzcode-guard-file.so", "file-guard-rs"], ["libzcode-guard-hardline.so", "hardline-rs"]]) {
    try {
      guardMarks.push(`${name}=${createHash("sha256").update(await readFile(join(jni, lib))).digest("hex").slice(0, 16)}`);
    } catch {
      guardMarks.push(`${name}=off(JS)`);
    }
  }
  await writeFile(
    join(outDir, "engine-version.txt"),
    `${sha256.slice(0, 16)}  qcode ${rootPackage.version}  ${commit}  ${builtAt}\nguard-rust: ${guardMarks.join("  ")}\n`,
  );

  const sizes = await walkSizes(stageDir);
  const total = Object.values(sizes).reduce((a, b) => a + b, 0);
  log(`engine.zip: ${((await stat(zip)).size / 1e6).toFixed(1)} MB (解压后 ${(total / 1e6).toFixed(1)} MB)`);
  for (const [name, size] of Object.entries(sizes).sort((a, b) => b[1] - a[1])) {
    if (size > 200_000) log(`  ${(size / 1e6).toFixed(1).padStart(7)} MB  ${name}`);
  }
  log(`sha256 ${sha256}`);
}

main().catch((error) => {
  console.error(`[qcode:engine] ${error && error.stack ? error.stack : error}`);
  process.exit(1);
});
