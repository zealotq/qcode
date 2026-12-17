# QCode

> **An agent engine that runs locally on your phone**: the server and the agent run inside the App's own processes (Node 24); the UI is a native Android app (Kotlin / Jetpack Compose). No root, no Termux / proot, no WebView carrying the interface — models connect directly to vendor APIs.

- Version: **1.7.1** (tag `v30` — the final mainline release). App name: **QCode** (`com.qcode.zcode`). License: **MIT** ([LICENSE](LICENSE), © 2026 TANGZHUO12).
- Package: [Release v30](https://github.com/zealotq/qcode/releases/tag/v30) (APK attached; debug-signed, arm64 / Android 10+).
- 中文: [README.md](README.md) · Architecture: [docs/02](docs/02-架构设计.md) · Building: [docs/03](docs/03-构建与安装.md)

## Motivation

It started with two phones: the Zinwa **Q25** (720×720) and the Xelex **P26** (1440×1440) — 3.5-inch square screens, physical full keyboards, Android 14. The question: can a "phone that also develops" run a complete agent?

Three "no"s: **not remote-controlling a desktop** (the remote-control school), **not a WebView wrapper**, **not Termux/proot side-loading** — the server and the agent run inside the App's own processes, the UI is native Compose, models connect directly to vendor APIs.

One step further — **the phone as a development machine**: the agent compiles an Android project from source into an APK *on the phone itself* and installs it (`zc init/build/install` + aapt2/javac/d8/apksigner shipped in the package, no JDK install). Verified end-to-end on a real Q25 on 2026-12-05.

Every constraint was hit on real hardware, not designed up front: **W^X** — the App may only execute binaries inside nativeLibraryDir (so every tool is shipped as `lib*.so`); **no Landlock on kernel 5.10** (file guardrails can only be built at the Node file-interface layer); **musl-static bash killed by the faccessat2 syscall filter** (a 4-byte patch); the **OPlus Hans freezer** cgroup-freezing the whole process tree on background (the `:main` heartbeat thread is the countermeasure).

Lineage: see [Lineage](#lineage) — QCode descends from the square-screen line of Tuya ZCode (涂鸦zcode, by TANGZHUO12) via an erhai-device handoff, then evolves onward: Rust-ported guardrails, the mihomo proxy, heartbeat keep-alive, config backup, full QCode rebranding.

## Design

Ten principles:

1. **Three-process model** — `:main` (Compose UI + engine management) / `:engine` (Node 24 server + agent) / `:python` (Chaquopy in its own process: killable when hung, crash-isolated from the UI).
2. **File-based handoff** — the two processes talk only through a status file (host/port/token) and a last-exit record; EngineController binds without BIND_AUTOCREATE — restarts are fully shell-driven (exponential backoff + circuit breaker + an orphan-engine guard with quadruple verification, fail-closed).
3. **Upstream + patches, not a fork** — the ZCode source is cloned into `upstream/` (not shipped in the repo); five patches in `engine/patches/` are `git apply`ed at build time (reverse-check idempotent); a front-door anchor (zcode.cjs, 16,068,989 B ±5%) is enforced by the packaging guard. Upgrading = re-clone + re-apply.
4. **W^X toolchain** — everything that must execute lives in nativeLibraryDir as `lib*.so`, with symlinks in `files/bin` (Termux's 40 packages / patched bash / the node launcher / mihomo / esbuild / the guard .so — 228 links in total); LD_LIBRARY_PATH resolves dependencies; multi-call dedup (the coreutils precedent: 197→47.9MB).
5. **Dual guardrails with honest disclosure** — file-guard governs files (three scope levels + realpath walking symlinks level by level); hardline governs commands (recursive whole-store deletion / block-device writes / fork bombs / piping decoded content straight into a shell — **never runs at any level, even with user consent**). The user-facing text states plainly that *a deliberate Bash bypass is not blockable* (docs/01 item 41: the Bash layer is a pre-execution check, not hard isolation — honesty beats polish).
6. **Rust port with record-replay** — the rust-anything pipeline: port.rs in pure Rust behind a napi-rs bridge; content-fingerprinted cases.jsonl (map --check drift gate) + 46 test suites + a 12-check gate + held-out fresh inputs + bench (offendingPath 6.4× faster) + a kill switch (`RUST_ANYTHING_UNIT_*=original` falls back to JS at any time).
7. **One APK, many form factors** — UiScale interpolates continuously by the window's short edge (0.9–1.25) + layoutFormFor picks one of three layouts (dock left / bottom / width-capped): square screens, phones, foldable covers and inner screens, tablets, landscape, desktop windows; unfold/fold never rebuilds.
8. **Phone-grade lifecycle** — the keep-alive toggle defaults off and the engine idle-stops after 5 minutes without tasks (cold start 2–4s brings it back); patch 0003 adds three-tier idle reclaim (agent processes: 30min whole-tree including MCP children / session resident pool: 2·4·5min / plugin-management process: 10min), five envs tunable — reclaim accuracy verified to the second on an N5.
9. **Heartbeat keep-alive** — a `:main` thread hits https `generate_204` every 20s → the uid's traffic stays fresh → Hans checks importance before freezing → traffic importance blocks the freeze (a five-minute freeze test on the N5 came back IDLE-ALIVE; https, not http — the cleartext policy blocks plaintext, proven on device).
10. **Module system + safe mode** — 11 modules in three kinds (bridge: loopback bridges ×4 / register: MCP registrations ×3 / prepare: presets ×4) + 3 real switches (browser/ssh/mihomo) + crash attribution (boot journal — two consecutive crashes enter safe mode with core modules only; a banner in the App restores with one tap).

## Lineage

- **zai-org/ZCode** (Apache-2.0, v4.2.0 @ `82a618d4`) = **the upstream engine**: server, agent, CLI, desktop UI. **QCode = the ZCode engine (five build-time patches, source tree untouched) + a native Android shell** — the shell reimplements the desktop UI in Kotlin/Compose and connects over loopback HTTP/WS. The engine belongs to upstream; the shell and toolchain belong to QCode.
- **The two Tuya ZCode lines** (涂鸦zcode, by **TANGZHUO12**, MIT) = the leaders of the Android-ZCode "local school" (engine on-device): the square-screen line [`TANGZHUO12/zcode-P26`](https://github.com/TANGZHUO12/zcode-P26) (v1.3→v1.5.7, engine v4.0.0 + patches 0001/0002) and the portrait line [`TANGZHUO12/zcode-android`](https://github.com/TANGZHUO12/zcode-android) (v1.3→1.6.2, patches 0001/0003). The upstream survey (docs/research/t1) verified: **of the whole local school, only the two Tuya lines achieved "native UI + no root + no developer mode + real toolchains (Python/Go/JDK/git/browser/APK building)"**; the remote-control school (Zemote/ZGo/zcode-go) and hbgdjb/Yhoanes/Leoid/zcodea each own one side.
- **The erhai handoff** (2026-12-08) = **the lineage entry**: an erhai device (one of five tailnet nodes) carried the square-screen zcode-P26 clone into master — this repo's name (`zcode-P26`), the LICENSE copyright holder (TANGZHUO12), and `zcode-p26-erhai.bundle` all date from it. QCode evolved onward from the square-screen line: the 1.2 merge of two development lines → the Tuya ZCode brand → stock themes → full QCode rebranding → v1.3–v1.7.1/v30.
- **DSH-Android** (jackwener, ★1,184, MIT) = **the source of the process paradigm and the prebuilt artifacts**: android-env.cjs (restoring NODE_OPTIONS under AT_SECURE), EngineInstaller, EngineRuntimeEnv (argv assembly), the boot-journal safe mode, **hardline.cjs's source text** (adapted from it), and the prebuilt Node 24 / patched bash. The permissions section mirrors "Tuya-edition DSH" (docs/01 items 9/38).
- **qcode-lite** (sister project) = **the Rust-port track**: the rpi kernel replaces the node `:engine` runtime (libzcode-rpi, 51.5MB unpacked), five MCP servers become cdylib Rust plugins, and the Chaquopy stack leaves the APK entirely. Split out of this repo's `qcode-lite` branch on 2026-12-16 (applicationId `com.qcode.lite`, side-by-side install with QCode). **Mainline = the node-engine generation (this repo, concluded at v30); lite = the Rust-engine generation (its own repo).**

## Features in detail

### Engine & agent

The Node 24 engine is embedded: libnode.so (78MB unpacked, DSH-Android prebuilt) + engine.zip (~2,580 files / 80MB unpacked: the agent bundle zcode.cjs 15.3MB + server + vendor/pnpm + mihomo + documents + licenses + the rust seam). EngineInstaller unpacks it into `files/engine/<sha>/` (sha-versioned); an orphan guard (quadruple verification, fail-closed) clears leftovers. Sessions spawn agent processes (zcode-cli), reclaimed by the three-tier idle reclaim. Startup: server ready in ~340ms; readyMs measured via `process.uptime()`; NODE_COMPILE_CACHE speeds up restarts.

### File access scope (levels)

Settings → Permissions → "file access scope": **Download folder only** (default) / **whole storage**, gated by the "all files access" system permission. file-guard.cjs (810 lines) is a hard wall inside the agent process: read/write/edit/search tools go through the Node file interface with a real-path whitelist (realpath resolves symlinks level by level); Bash commands get a **pre-execution check** — an out-of-scope path is rejected with the reason stated in the conversation. The disclosure is honest: a deliberate bypass is not blockable (docs/01 item 41). The Python side uses audit hooks with the same rules; rejections log to `files/logs/file-guard.log`; changing scope restarts the engine.

### Command floor (hardline)

hardline.cjs (760 lines, adapted from DSH-Android, MIT): recursive deletion of a whole store/workspace/Download, deletion of engine/key/credential directories, writes to block devices, formatting, reboot, factory reset, fork bombs, piping downloaded or decoded content straight into a shell… **never runs at any privilege level — even with user consent**. Upstream defines command snapshots with base64 + eval, so the floor decodes the literals and inspects the content. With the root switch on, su-wrapped commands have the prefix stripped and are still checked — elevation exempts nothing.

### Rust guardrail port (rust-anything)

file-guard-rs (3,047-line crate) + hardline-rs (2,836 lines) + builtin-skills-rs: port.rs in pure Rust behind a napi-rs bridge; NDK 28.2 cross-compiles (aarch64-linux-android30, five-piece toolchain) → llvm-strip → `libzcode-guard-{file,hardline}.so` into jniLibs (W^X). The verification chain: content-fingerprinted cases.jsonl + map --check drift gate + 46 suites (16+20+3+7) + a 12-check gate + held-out fresh inputs + mutate acceptance + bench (offendingPath 6.4×; the port alone 74×). Kill switches fall back to JS; on-device the loader prefers `ZCODE_NATIVE_DIR` and falls back to the `.node` build.

### Built-in command line (Termux, 40 packages)

`tools/fetch-termux-tools.py` pulls 40 debs from Termux → binaries renamed `lib*.so` into jniLibs (237 files) → EngineInstaller creates **228 symlinks** in `files/bin` from termux-links.json: bash (patched) / git / rg / curl / wget / openssh (sshd, ssh-keygen, …) / adb / fastboot / htop / jq / tmux / strace / nano / coreutils (multi-call dedup 197→47.9MB) / e2fsprogs… with system toybox as the fallback; `LD_LIBRARY_PATH=nativeLibraryDir` resolves dependencies. Iron rule: no BusyBox.

### Building Android apps on the phone

`zc init` → `zc build` → `zc install` (plus run/key/doctor/install-status) and the single steps aapt2 / javac (ECJ) / d8 / apksigner — borrowing the system Java runtime plus a native aapt2, all shipped in the package (build-tools.zip 30MB, of which android.jar is 86%). The signing key is generated on first launch (`files/signing`); "install apps you built" is its own permission. Scope: pure Java 8 + XML-resource projects (Kotlin/Compose/Gradle projects are not supported); frontend tooling (vite/vitest/tsc) goes through pnpm with a native-package gate (esbuild pinned to 0.28.2 / rollup-wasm / TS 6.0.3).

### Built-in Python (Chaquopy)

CPython 3.12 runs in its own `:python` process: hung or memory-hungry, it gets killed; the next call restarts it. The `python_run` tool: 60s default / 300s cap / killed past 512MB / output truncated at 100KB each. Preinstalled: requests, PyYAML (a hand-built wheel), openpyxl, python-dateutil, black, isort, pyflakes/pycodestyle/mccabe (flake8's three underpinnings — flake8 itself needs multiprocessing, which Chaquopy lacks), Pillow (natively compiled in the chaquopy repo). File access uses the same guardrails (Python-side audit hooks). The qcode-lite track has removed the whole stack (Rust python plugins replace it).

### MCP tool suites

The agent spawns each MCP service as a child process per the registrations in `~/.zcode/cli/config.json` (idempotent registration + an allowedTools auto-approval list + a legacy sweep at boot):

- **git ×9**: `git_init/status/diff/log/commit/branch/clone/pull/push` (push confirms every time) — the real Termux git 2.56 (the isogit patch retired 12-10) + the isomorphic-git bundle as fallback; credentials live in `~/.zcode/git-credentials.json` (0600, guard-protected, never logged, never echoed in tool results).
- **read_document**: docx/xlsx/pptx/pdf/rtf/odt/epub + GBK/GB18030 txt/csv (Android's Node ships small ICU without GB decoding → a 47KB mapping table rides along); large documents first return `mode="outline"`, then paginate; zip-bomb caps, parse timeouts, result length caps.
- **ov_\* ×14**: the OpenViking memory store (HTTP MCP proxied to stdio) — search/read/write/edit/delete/rules/health; `ov_forget` is not auto-approved; connection config in `~/.zcode/openviking.json` (env `ZCODE_OV_*` overrides; when unconfigured the tools answer in plain language).
- **browser_\* ×7**: the built-in browser (next section).
- **python_run**: above.
- **mihomo_\* ×9**: version/proxies/select/rules/providers/connections/traffic/logs/config (config reload confirms) — the Clash RESTful API on :9090 wrapped as a stdio MCP.

### Built-in browser

A system WebView + a browser-bridge (loopback port + token, reported through the status file); the browser-control switch defaults on. **Screenshot and screen-recording are for the user** (toolbar buttons; only what's inside the browser; saved to Download/); `browser_pdf` is for the model (whole page to PDF, paginated by paper, parameters mirroring Chrome's print dialog). UI-bearing plugins render live in the panel (1.2 fixed two shared-layer issues: zero-height iframes and the 4096 texture cap).

### mihomo proxy

The Clash Meta kernel v1.19.35 (MetaCubeX official release; `tools/fetch-mihomo.py` pins the version + a sha256 lock) → `libmihomo.so`, 61MB unpacked. The module switch **defaults off** (on demand — the daemon costs tens of MB resident); when on, mixed-port 7890 feeds the HTTP-proxy settings and external-controller :9090 feeds the MCP. config.yaml is a generic template (subscriptions are yours; the authoritative source lives with the deployer); the geo databases Country.mmdb 7.3MB + geosite.dat 4.2MB ride along. Tailnet/LAN DIRECT protection sits in the template rules.

### sshd :8022 + ADB self-debugging

**The sshd bridge**: a permissions-page switch (default off) → the engine spawns sshd as a child process (libzcode-sshd-session.so, W^X) listening on :8022; reachable over tailnet; passwordless = your computer's public key in authorized_keys. ssh-bridge (282 lines: watchdog + sftp fixes) is Rust-ported too. **ADB self-debugging**: LADB-style wireless self-debug — the adb server stays resident, paired once in the system's "wireless debugging"; the agent inspects its own memory and battery with dumpsys/settings.

### Heartbeat keep-alive + idle stop

The `:main` hb-keepalive thread hits https `generate_204` every 20s (https, not http — the cleartext policy blocks plaintext, proven on device) → the uid's traffic stays fresh → the OPlus Hans freezer checks importance before freezing → traffic importance blocks it. A five-minute freeze test on the N5 came back IDLE-ALIVE. EngineService also runs a curl child loop as a second insurance layer. The `engine_heartbeat_keepalive` toggle defaults on and takes effect immediately when Ready. Idle stop: keep-alive defaults off + the engine stops after 5 idle minutes; an incoming task brings it back (setTaskRunning does double duty). During tasks a PARTIAL_WAKE_LOCK is held (CPU only, no screen).

### Config backup

Settings → General → config backup: a **six-store snapshot** (EnginePrefs / UiPrefs SharedPreferences + setting.json / provider_config.json / cli/config.json + module configs) → `files/backups/config-<timestamp>.json`. Save / restore (stop engine → await exit → write back → reload UI flows → start engine) / delete / **export to Download/QCode/** (via MediaStore — survives uninstall) / **import** (SAF picker, schemaVersion-validated).

### UI & themes

The dock has six entries: new task / workflows / plugin market / projects / settings / profile; the project page has a two-dropdown top bar + three tabs (conversation / preview / files). **Six themes**: follow system (dark=Terminal, light=OmLight) / Omarchy / Gruvbox / Terminal / OmLight / Eink — the Skin enum internally holds eight values (Zai/Tokyo/QWatermark are not in the picker). **28 pixel-style icons** (`tools/gen-pixel-icons.py` generates them from the source material, a 16×16 grid on the omarchy palette; Eink/Terminal dispatch to pixelVector untinted; Eink animations default off — e-ink ghosting). Conversation tables use a custom component (content-sized columns, wrap first, horizontal scroll as the last resort). The input field keeps the IME composing region (the Chinese-input fix).

### Plugins

A plugin-market page + UI-bearing plugins (live iframe panels) + a plugin-management process of its own (used only for install/remove/list, reclaimed after 10 idle minutes — it alone costs ~200MB).

### Skills & updates

**12 built-in skills** (`engine/skills/`, installed and on by default): QCode guide / adb / android-build / android-cli / documents / git / mihomo / npm-packages / openviking / python-run / qcode-browser / sshd — dual-copy sync (engine source → installed copy; rewritten only when content differs, no engine restart needed). **Check for updates**: bottom of Settings → General (a manifest on Tencent COS, compared by internal version number) → download (sha256 computed while streaming, kept only on match) → the system installer (the user taps Install; an overlay install preserves data).

### Long tasks & notifications

When tasks go from running to all-done, a system notification fires (visible on the lock screen, its own channel); task-notification and notification-sound toggles; the login-done notification follows the task toggle.

## Differences & trade-offs

| Dimension | QCode mainline | Contrast |
|---|---|---|
| Engine | **node engine** (libnode 78MB + engine.zip) | Upstream desktop: same engine, different shell; lite track: the rpi Rust kernel |
| UI | **Native Compose** (not WebView) | Remote-control school (Zemote/ZGo): phone drives a desktop; the rest of the local school: engine baselines mostly stuck at v4.0.0 |
| Tool execution | **W^X lib\*.so everything** (228 links + the APK-building toolchain) | The Tuya lines already had real toolchains; QCode adds sshd / ADB self-debug / guardrails |
| Guardrails | **Dual guardrails + Rust record-replay** (1,570 JS lines + ~5,900 crate lines) | Desktop ZCode has no such layer; the t1 survey calls QCode "the deepest engineering in the local school" |
| Keep-alive | **Heartbeat blocks the Hans freezer** (domestic-ROM specialization) | Desktops don't have this problem; DSH's RomKeepAlive is a vendor settings-jump page |
| Lifecycle | **Three-tier idle reclaim + idle stop** (second-accurate on N5) | Desktops stay resident anyway |

**Strengths**: ① truly local (models connect directly; no server) ② no root, no Termux (a system-App shape; W^X throughout) ③ builds Android apps on the phone ④ the guardrails are **verified** (record-replay + 46 suites + gate + held-out + mutate — not bare regexes) ⑤ polished on domestic ROMs (Hans freeze-busting / wireless self-debug / sshd over tailnet / config backup) ⑥ documentation density (docs/01–08 + a 2,100-line chronicle + upstream/ecosystem surveys).

**Weaknesses/costs**: ① a 178MB APK (node+mihomo+build-tools+chaquopy all shipped; a trimming menu T1–T7 ≈ −45MB exists but is unexecuted — on-demand build-tools is the ready plan) ② 2–4s cold start (the engine starts on demand) ③ arm64 + Android 10+ only ④ the guardrails are not a hard wall against a deliberate Bash bypass (disclosed on purpose) ⑤ the build chain needs private tooling (rust-anything CLI / NDK 28.2 / Chaquopy Python 3.12) ⑥ Chinese-first (English docs follow).

**vs qcode-lite**: mainline = the mature, stable surface (full node-engine compatibility + concluded at v30); lite = tiny footprint / fast cold start (Rust kernel) with the plugin rewrite surface still evolving.

## Usage

### Install & permissions

Sideload the Release APK (debug-signed, arm64, Android 10+). First run: Settings → Permissions → enable "all files access" → pick the file scope (default: Download only).

### Models

Settings → model providers: any OpenAI-compatible endpoint (local gateway or vendor API). Or preset a local model via env (the qwen-provider module): `ZCODE_QWEN_BASE_URL` / `ZCODE_QWEN_API_KEY` / `ZCODE_QWEN_MODEL` — with BASE_URL unset the preset is skipped (add your own in settings).

### Tools for the model

git ×9 (push confirms) / read_document (outline first for big documents) / ov_\* ×14 (OpenViking connection in `~/.zcode/openviking.json` or env `ZCODE_OV_*`) / browser ×7 (screenshot/recording are user buttons) / python_run / mihomo ×9 (proxy switch defaults off).

### Remote & debugging

sshd :8022 (permissions-page switch + public-key login); ADB self-debug (pair once in wireless debugging).

### Backup

Settings → General → save / restore / delete / export to Download/QCode/ (survives uninstall) / import (SAF). **An exported snapshot contains provider API keys — the file is the key.**

### Screenshots

Taken on a P26-size (1440×1440) emulator with a mock model. Light:

| New task | Projects | Settings |
|---|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="new task" width="260"> | <img src="docs/screenshots/p26-projects.png" alt="projects" width="260"> | <img src="docs/screenshots/p26-settings.png" alt="settings" width="260"> |
| **Market** | **Workflows** | **Profile** |
| <img src="docs/screenshots/p26-market.png" alt="market" width="260"> | <img src="docs/screenshots/p26-workflows.png" alt="workflows" width="260"> | <img src="docs/screenshots/p26-account.png" alt="profile" width="260"> |

**The same APK** at Q25 size (720×720) and P26 size:

| P26 (the 1.1× tier) | Q25 (the base tier) |
|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="P26 size" width="300"> | <img src="docs/screenshots/q25-newtask.png" alt="Q25 size" width="300"> |

## Building from source

```bash
source tools/env.sh                # uname-aware: macOS/Linux paths
git clone https://github.com/zai-org/ZCode upstream/ZCode
cd upstream/ZCode && git checkout 82a618d43999 && cd -
# upstream isn't shipped (gitignored); the five patches in engine/patches/ apply at build time

tools/dev-cycle.sh                 # full: patch-bash → esbuild check → build-guard-so (rust .so)
                                   #   → build-engine (engine.zip) → rust-gate (46 suites + map --check + packaging guard)
                                   #   → gradle assembleDebug → install → wait for engine ready
tools/dev-cycle.sh --no-engine     # Android-only changes
tools/rust-gate.sh --fast          # skip the packaging guard
```

**A clean rebuild takes two invocations**: `gradlew :app:clean` and `:app:assembleDebug` separately — Chaquopy's configuration-time hook writes its proguard rules into `build/python/`; in a single invocation the clean (execution phase) wipes the file the configuration phase just wrote, and R8 fails with "Supplied proguard configuration does not exist". Running assemble once more heals it.

Toolchain: JDK 21 / Android SDK + **NDK 28.2.13676358** (build-guard-so cross-compilation) / cargo + `rustup target add aarch64-linux-android30` + the **rust-anything CLI** (gating) / Node 24 / Python 3.12 (`ZCODE_BUILD_PYTHON`). Full environment table: [docs/03](docs/03-构建与安装.md).

### Layout

```
zcode-P26/
├── README.md / README.en.md       ← this file (CN/EN)
├── LICENSE                        ← MIT
├── docs/                          ← 01 decisions / 02 architecture / 03 building / 04 chronicle / 05 plans / 06 toolchain / 07 version log / 08 outline
├── upstream/ZCode/                ← upstream source (not shipped; clone before building)
├── engine/                        ← engine entry, preload, packaging; patches/; rust/; skills/
├── android/                       ← the Android project (Compose shell + engine service + heartbeat)
├── prebuilts/                     ← native libs (libnode/libmihomo/esbuild/Termux tools/guard .so) + build-tools
├── 素材/                          ← icon source material & generators (raw/ and font originals gitignored)
├── dist/                          ← built APKs (gitignored)
└── tools/                         ← dev-cycle / rust-gate / build-guard-so / fetch-* / test-*
```

### Three iron rules before adding a tool

Three rules, earned on device; breaking any one of them shows up as "the command produced no output and the session ended":

1. **Programs in the App data directory cannot execute** (`Permission denied`, exit 126). Anything that executes must be packaged as `lib*.so` in the APK (landing in nativeLibraryDir) and linked from `files/bin`. Read-only content (jars, scripts, data) may live in the data directory.
2. **The bundled bash must be the patched one** (`tools/patch-bash.py`, verified at package time). Alpine's bash-static (musl) calls `faccessat2` when checking executability, and Android's syscall filter for Apps kills bash on the spot — the real cause of "silent bare-command interruptions". Any new musl-static program must be tested inside the App's own process first (docs/02's comparison table).
3. **No BusyBox** — it doesn't run in this environment and takes the whole command session down with it.

Full tables and self-checks: the "three iron rules" section at the top of [docs/02](docs/02-架构设计.md).

## Risks & caveats

- **Debug signing**: the Release APK is a debug build (the formal key lives nowhere on the build machine — docs/04). An overlay install with the same key preserves data; **re-keying or downgrading means uninstall + reinstall (data loss)**.
- **The guardrails are not a kernel wall**: no Landlock on 5.10 — file-guard's hard wall only covers the agent process's Node file interface; **Bash is a pre-execution check, and a deliberate bypass is not blockable** (the command floor catches catastrophes, not determined workarounds); with the root switch on, su-wrapped commands are prefix-stripped and still checked.
- **What keep-alive costs**: one radio wake every 20s; keep-alive on = the engine stays resident (memory); Hans freeze-busting is proven on OPlus/ColorOS only — other ROMs untested.
- **W^X fragility**: `files/bin` symlinks point into nativeLibraryDir — an overlay install that deletes the old directory breaks the links (fixed twice in 1.2/1.3); new musl-static programs must be tested in-process first.
- **Modules/engine**: safe mode is the degraded state after two consecutive crashes (banner-restore); engine directories are sha-versioned, leftovers cleared by the orphan guard.
- **Build**: rust-gate blocks packaging on fingerprint drift; Chaquopy needs the same minor Python 3.12; clean rebuilds take two invocations; incremental packaging can leave orphan holes (probe the gap before believing a size anomaly — 21.19MB measured on v30).
- **Privacy**: openviking.json / git-credentials.json / mihomo.json all live in the App's private directory (never logged, never echoed in tool results); **an exported config snapshot contains provider API keys — the file is the key**; manage your own copies in netdisks/Download.

## Version history

- **1.2 → 1.5.2**: the UI redo (dock + stock themes), one APK many form factors, bare-command fixes (the bash patch + toybox), building Android apps on the phone, built-in Python / pnpm / git / read_document, the command floor, the frontend toolchain — [docs/07-版本志.md](docs/07-版本志.md).
- **1.6** (2026-12-09~12): named QCode, full rebranding (probe identity / MCP tool renames zcode_\*→qcode_\* / skill directories), 28 pixel icons, Eink animations default off, ADB multi-device & remote install chains, modularization + safe mode, the ssh-bridge watchdog.
- **1.7.0** (2026-12-12~14): the LuxiInfer NPU era (a seven-layer bug-fix chain, v4–v17) → reverted to the mihomo-integrated build (v24, 200.5MB).
- **1.7.1 / v30** (2026-12-15, the final mainline): the rust-anything guardrail port (NDK-cross-compiled .so in the APK + a 12-check gate + record-replay), Hans freeze-busting heartbeat (a five-minute freeze test closed on the N5), config backup (six stores + export/import), terminal-style pixel icons, settings-copy normalization, and the speed/power/memory final review (readyMs measurement fixed + keep-alive default off + three-tier reclaim verified). Full chronicle: [docs/04-进度日志.md](docs/04-进度日志.md).

## Acknowledgments

### The Tuya ZCode author: TANGZHUO12

The founder of the two lines — [`TANGZHUO12/zcode-P26`](https://github.com/TANGZHUO12/zcode-P26) (MIT, v1.3→v1.5.7) and [`TANGZHUO12/zcode-android`](https://github.com/TANGZHUO12/zcode-android) (MIT, v1.3→1.6.2). Of the whole Android-ZCode local school, **only the two Tuya lines achieved "native UI + no root + no developer mode + real toolchains"** (verified by the upstream survey); patches 0001 toolset-order / 0002 git-snapshot / 0003 idle-reclaim originate there; **QCode's lineage entry** — an erhai device carried the square-screen clone into master, and this repo's name, the LICENSE copyright holder, and the erhai bundle all date from it. The doodle-skin generation (LibTV icons, the zcool font, marker highlights) is this project's visual origin.

### AIMI_Lab

Direction and final decisions, the real-device history (Q25 / P26 / N5 / AINOTE / Thor), distribution, and the 56 decisions in docs/01 — the product side and the device side all the way.

### Upstream & third parties

- **zai-org/ZCode** (Apache-2.0): the upstream engine — server, agent, CLI, desktop UI; the Chinese language packs and the lucide icon library.
- **jackwener/DSH-Android** (★1,184, MIT): the Android process paradigm (android-env / EngineInstaller / EngineRuntimeEnv / boot-journal safe mode), hardline.cjs's source text, and the prebuilt Node 24 / patched bash.
- **MetaCubeX/mihomo** (GPL-3.0): the Clash Meta proxy kernel (official release v1.19.35, unmodified).
- **Chaquopy** (MIT): CPython 3.12 on Android.
- **The Termux community**: 40 prebuilt command-line packages.
- **Alpine**: the bash-static source (GPL-3.0-or-later).
- **The Android SDK ecosystem**: aapt2 and its abseil/protobuf/fmt/libpng/expat/libc++ chain; ECJ / d8 / apksigner.
- **ZCOOL QingKe HuangYou** (SIL OFL 1.1) + **LibTV / Seedream 5.5** (the doodle icon originals).
- **rust-anything**: the record-replay / gate / bench / mutate pipeline behind the Rust port.

### Sources & licenses

This project's own code is **MIT** ([LICENSE](LICENSE)). The third-party parts it carries have their own licenses:

| Part | Source | License |
|---|---|---|
| Engine runtime (Node 24 Android native libs etc.), ripgrep | DSH-Android prebuilds | Node.js license / Apache-2.0 |
| bash 5.2.15 | Alpine `bash-static` (via DSH-Android); **patched by this project** (`tools/patch-bash.py`) | GPL-3.0-or-later |
| Command-line tools | 40 Termux packages (`tools/fetch-termux-tools.py`) + system toybox | Their own |
| mihomo kernel | MetaCubeX/mihomo release `mihomo-android-arm64-v8a` v1.19.35 (pinned + sha-locked) | GPL-3.0 |
| Built-in Python | Chaquopy CPython 3.12 + pip packages (requests/PyYAML/openpyxl/dateutil/black/isort/pyflakes/pycodestyle/mccabe/Pillow) | Their own |
| aapt2 & shared libs | Termux prebuilds (`tools/fetch-build-tools.py`, locked in termux.lock.json); **modified by this project**: dependency names rewritten in place, libc++ renamed libzcxx.so | Apache-2.0 / BSD-3-Clause / MIT / libpng |
| ECJ, d8, apksigner, android.jar | Termux `ecj`; Android SDK build-tools & platforms | EPL-2.0 / BSD-3-Clause / Apache-2.0 / Android SDK license |
| Agent & server; the UI reimplemented natively | zai-org/ZCode v4.2.0 (`82a618d4`; changes ride the five `engine/patches/`) | Apache-2.0 |
| UI copy, icons | ZCode Chinese language packs; lucide | Apache-2.0; ISC |
| Doodle icon originals | Generated with LibTV (Seedream 5.5) | This project |
| Handwritten font | ZCOOL QingKe HuangYou | SIL OFL 1.1 |
| Rust guardrail port | This project (rust-anything pipeline, NDK cross-compilation) | MIT |

**Corresponding source for the GPL-3.0 components**: bash 5.2.15 = Alpine aports' bash-static 5.2.15 source + this repo's `tools/patch-bash.py` (a 4-byte patch to a single instruction; both the original and patched fingerprints are recorded in the script and verified by `tools/test-bash-patch.cjs` before packaging); mihomo = the MetaCubeX official release, **unmodified** (the pinned version + sha256 lock point at the corresponding source). Full third-party list: [docs/licenses/第三方程序.md](docs/licenses/第三方程序.md).

## Documentation

- [docs/01-决策与对齐.md](docs/01-决策与对齐.md): the 56 settled requirements (P26 era, Q25 era, post-merge)
- [docs/02-架构设计.md](docs/02-架构设计.md): process model, UI structure, skins, engine, data layer, settings pages, the three iron rules
- [docs/03-构建与安装.md](docs/03-构建与安装.md): environment, building, installing, debugging, emulators, the Rust gate
- [docs/04-进度日志.md](docs/04-进度日志.md): the full chronicle (through v30)
- [docs/05-下一步工作计划.md](docs/05-下一步工作计划.md): upgrade cadence, community surveys, stage plans
- [docs/06-工具链.md](docs/06-工具链.md): toolchain relationships + six-angle deep dives + the gap table + elegant-solutions table
- [docs/07-版本志.md](docs/07-版本志.md): the complete 1.2 → 1.5.2 version notes
- [docs/08-GITHUB-说明大纲.md](docs/08-GITHUB-说明大纲.md): the CN/EN writing outline for these pages
- docs/协议/ · docs/design/ · docs/research/: the client protocol spec, UI inventories, surveys (t1–t5 six angles + r6–r8 community-wide)
- [tools/desktop-skin/](tools/desktop-skin/): the desktop skin-injection shell (three skins for desktop ZCode)