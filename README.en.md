# QCode

> **An agent engine that runs locally on your phone**: the server and the agent run inside the App's own processes (Node 24); the UI is a native Android app (Kotlin / Jetpack Compose). No root, no Termux / proot, no WebView carrying the interface — models connect directly to vendor APIs.

- **1.7.1** (tag `v30`, the final mainline release) · `com.qcode.zcode` · **MIT** ([LICENSE](LICENSE), © 2026 TANGZHUO12)
- Package: [Release v30](https://github.com/zealotq/qcode/releases/tag/v30) (APK attached; debug-signed, arm64 / Android 10+)
- 中文: [README.md](README.md) · Architecture [docs/02](docs/02-架构设计.md) · Building [docs/03](docs/03-构建与安装.md)

## Motivation

It started with two phones: the Zinwa **Q25** (720×720) and the Xelex **P26** (1440×1440) — 3.5-inch square screens, physical full keyboards, Android 14. The question: can a "phone that also develops" run a complete agent? Three "no"s — **not remote-controlling a desktop** (the remote-control school), **not a WebView wrapper**, **not Termux/proot side-loading**: the server and agent run inside the App's own processes, the UI is native, models connect directly to vendor APIs.

One step further — **the phone as a development machine**: the agent compiles an Android project from source into an APK *on the phone itself* and installs it (no JDK install), verified end-to-end on a real Q25 on 2026-12-05.

Every constraint was hit on real hardware: **W^X** (the App may only execute binaries inside nativeLibraryDir — every tool ships as `lib*.so`); **no Landlock on kernel 5.10** (guardrails can only be built at the Node file-interface layer); **musl-static bash killed by the faccessat2 filter** (a 4-byte patch); the **OPlus Hans freezer** cgroup-freezing the whole tree on background (the `:main` heartbeat thread is the countermeasure). Lineage: see [Lineage](#lineage).

## Design

1. **Three processes** — `:main` (Compose shell + engine management) / `:engine` (Node 24 server + agent) / `:python` (Chaquopy, killable when hung, crash-isolated from the UI).
2. **File-based handoff** — the processes talk only through a status file (host/port/token) and a last-exit record; restarts are fully shell-driven (backoff + circuit breaker + an orphan-engine guard, fail-closed with quadruple verification).
3. **Upstream + patches, not a fork** — the ZCode source is cloned into `upstream/` (not shipped); five patches in `engine/patches/` apply at build time (idempotent); a front-door size anchor (zcode.cjs) is enforced by the packaging guard. Upgrading = re-clone + re-apply.
4. **W^X toolchain** — everything executable lives in nativeLibraryDir as `lib*.so`, with 228 symlinks in `files/bin`; LD_LIBRARY_PATH resolves dependencies.
5. **Dual guardrails, honestly disclosed** — file-guard governs files (three scope levels + realpath walking symlinks level by level); hardline is the command floor (recursive whole-store deletion / block-device writes / fork bombs / piping decoded content into a shell — **never runs at any level, even with user consent**). The user-facing text states plainly that *a deliberate Bash bypass is not blockable* (docs/01 item 41 — the Bash layer is a pre-execution check, not hard isolation).
6. **Rust port with record-replay** — the rust-anything pipeline: port.rs in pure Rust behind a napi bridge; content-fingerprinted cases (drift gate) + 46 suites + a 12-check gate + held-out inputs + mutate acceptance + bench (offendingPath 6.4×) + a kill switch back to JS.
7. **One APK, many form factors** — UiScale interpolates by the window's short edge + three layout classes: square screens / phones / foldables / tablets / landscape / desktop windows; unfold never rebuilds.
8. **Phone-grade lifecycle** — keep-alive defaults off + idle stop after 5 minutes (cold start 2–4s); three-tier idle reclaim (agent 30min whole-tree incl. MCP children / session pool 5min / plugin process 10min), second-accurate on an N5.
9. **Heartbeat keep-alive** — a `:main` thread hits https `generate_204` every 20s → fresh uid traffic → Hans checks importance before freezing → the freeze is blocked (a five-minute freeze test on the N5 came back IDLE-ALIVE).
10. **Modules + safe mode** — 11 modules in three kinds (bridges 4 / registrations 3 / presets 4) + 3 real switches (browser/ssh/mihomo) + crash attribution (two consecutive crashes enter safe mode, core modules only; a banner restores).

## Lineage

- **zai-org/ZCode** (Apache-2.0, v4.2.0 @ `82a618d4`) = the upstream engine. **QCode = the ZCode engine (five build-time patches) + a native Android shell** — the engine belongs to upstream; the shell and toolchain belong to QCode.
- **The two Tuya ZCode lines** (涂鸦zcode, by **TANGZHUO12**, MIT) = the leaders of the Android-ZCode "local school": the square-screen line [`zcode-P26`](https://github.com/TANGZHUO12/zcode-P26) (v1.3→v1.5.7) + the portrait line [`zcode-android`](https://github.com/TANGZHUO12/zcode-android) (v1.3→1.6.2). The survey verified: **of the local school, only the two Tuya lines achieved native UI + no root + no developer mode + real toolchains** — toolchains the two lines brought themselves, not via Termux (the portrait line's git 2.56 was self-built with `build-git.py`).
- **The erhai handoff** (2026-12-08) = the lineage entry: an erhai device carried the square-screen clone into master — this repo's name, the LICENSE copyright holder, and the erhai bundle all date from it. QCode evolved onward: the 1.2 merge → the Tuya ZCode brand → stock themes → full QCode rebranding → v30. **It inherits the Tuya lineage but heads a different way — a control-oriented agent**: the Tuya lines turned the phone into a development machine (self-carried toolchains); QCode hands the phone to the agent to control — guardrails let it roam (three file scopes + the command floor + Rust record-replay), sshd/ADB self-debug let it operate itself, browser control and the mihomo proxy let it browse itself, heartbeat keep-alive and three-tier reclaim keep it alive on domestic ROMs; the toolchain switched to repackaged Termux packages (40 packages, 228 links — no more self-building).
- **DSH-Android** (jackwener, ★1,184, MIT) = the source of the process paradigm and prebuilts (android-env / EngineInstaller / boot-journal safe mode / **hardline's source text** / prebuilt Node+bash). The permissions section mirrors "Tuya-edition DSH".
- **qcode-lite** (sister project) = the Rust-port track: the rpi kernel replaces the node engine, five MCPs become cdylib plugins, Chaquopy leaves. Split into its own repo on 2026-12-16 (`com.qcode.lite`, side-by-side install). **Mainline = the node-engine generation; lite = the Rust-engine generation.**

## Features

### Engine & guardrails

- **Engine & agent** — libnode.so (78MB) + engine.zip (~2,580 files), sha-versioned into `files/engine/<sha>/` with an orphan guard. Server ready in ~340ms; NODE_COMPILE_CACHE speeds restarts; sessions spawn agent processes (zcode-cli), reclaimed by the three-tier idle reclaim.
- **File access scope** — Download-only (default) / whole storage. file-guard.cjs (810 lines) is a hard wall inside the agent process (real-path whitelist, realpath resolving symlinks level by level); Bash gets a pre-execution check — out-of-scope paths are rejected with the reason stated; Python-side audit hooks mirror it; rejections log to `file-guard.log`.
- **Command floor** — hardline.cjs (760 lines, adapted from DSH-Android): catastrophic commands **never run at any level, even with user consent**; upstream snapshots are base64+eval, so the floor decodes literals and inspects content; with root on, su-wrapped commands are prefix-stripped and still checked.
- **Rust guardrail port** — file-guard-rs (3,047-line crate) + hardline-rs (2,836) + builtin-skills-rs: NDK 28.2 cross-compiles to `libzcode-guard-*.so` in the APK. Verification chain = content fingerprints + map --check drift gate + 46 suites + a 12-check gate + held-out + mutate + bench; kill switches fall back to JS.
- **Built-in command line** — Termux's 40 packages (patched bash/git/rg/curl/openssh+sshd/adb/fastboot/htop/jq/tmux/strace/nano/coreutils…) renamed `lib*.so` into jniLibs, 228 links in `files/bin` — the Tuya era self-built its toolchains; QCode repackages Termux packages directly; system toybox as fallback; no BusyBox.
- **Building Android apps on the phone** — `zc init/build/install` + aapt2/javac(ECJ)/d8/apksigner shipped (30MB); the signing key is generated on first launch; "install apps you built" is its own permission. Scope: pure Java 8 + XML projects; frontend tooling (vite/vitest/tsc) goes through pnpm with a native-package gate.
- **Built-in Python** — Chaquopy CPython 3.12 in its own `:python` process (60s default / 300s cap / killed past 512MB). Preinstalled: requests/PyYAML/openpyxl/dateutil/black/isort/pyflakes/pycodestyle/mccabe/Pillow.

### Tools & modules

- **MCP suites** — git ×9 (push confirms every time; the real Termux git 2.56 + isogit fallback; credentials 0600 and guard-protected) / read_document (docx/xlsx/pptx/pdf/rtf/odt/epub + a 47KB GBK table; outline first, then paginate; zip-bomb and timeout caps) / ov_\* ×14 (the OpenViking memory store; connection via env or file; unconfigured, the tools answer in plain language) / browser ×7 / python_run / mihomo ×9. Idempotent registration + an auto-approval list + a legacy sweep at boot.
- **Built-in browser** — a system WebView + a loopback bridge (port/token through the status file). Screenshot/recording are **for the user** (panel buttons; only what's inside the browser; saved to Download/); `browser_pdf` is for the model (whole page to PDF, paginated by paper).
- **mihomo proxy** — the Clash Meta kernel v1.19.35 (official release, sha-locked); switch defaults off (on demand); mixed-port 7890 feeds the HTTP-proxy settings and Clash API :9090 feeds the MCP; config.yaml is a generic template (your own subscriptions), geo databases ship along.
- **sshd + ADB self-debug** — a permissions-page switch runs sshd on :8022 (tailnet-reachable, public-key login); LADB-style wireless self-debug (pair once; the agent inspects its own memory and battery with dumpsys/settings).

### Keep-alive & data

- **Heartbeat + idle stop** — the `:main` thread's 20s https generate_204 blocks the Hans freeze (N5 closed loop); an EngineService curl loop is the second insurance; keep-alive defaults off + 5-minute idle stop; a PARTIAL_WAKE_LOCK is held during tasks (CPU only, no screen).
- **Config backup** — a six-store snapshot (two SharedPreferences books + four engine-side JSONs) → `files/backups/`; save / restore (stop → write back → start) / delete / **export to Download/QCode/** (MediaStore — survives uninstall) / import (SAF + schemaVersion check). **An exported snapshot contains provider API keys — the file is the key.**

### Interface

- **Layout & projects** — the dock's six entries (new task / workflows / plugin market / projects / settings / profile); the project page has a two-dropdown top bar + three tabs (conversation / preview / files); a Treemapping file tree; project management + archive management.
- **Themes & icons** — **six themes**: follow system (dark=Terminal, light=OmLight) / Omarchy / Gruvbox / Terminal / OmLight / Eink; the Skin enum dispatches eight internal values (Zai/Tokyo/QWatermark aren't in the picker). **28 pixel-style icons** (`tools/gen-pixel-icons.py` generates them: a 16×16 grid on the omarchy palette; **the Terminal and Eink themes dispatch to pixel icons untinted** — converting the terminal theme's icons to the eink pixel style is a 1.7.1 improvement); Eink animations default off (e-ink ghosting). UI font size 12–20px.
- **Code preview** — **10 code themes** (GitHub / Vitesse / Minimal / high-contrast × light-dark + Catppuccin Latte/Mocha) + code font size + long-line wrap toggle; conversation tables use a custom component (content-sized columns, wrap first, horizontal scroll as the last resort); the input field keeps the IME composing region (the Chinese-input fix).
- **Sessions & input** — session fork/edit/retry (upstream ZCode capabilities kept as-is); slash commands; mentions and triggers (scored candidates); a draft text model; attachment metadata; the input toolbar: collapse tier, thinking-tier progress, context usage.
- **Workflows** — saved workflows (create/run, with incremental run merging); scheduled automation was dropped wholesale per docs/01 item 47 (the engine has no dispatcher; lock-screen punctuality costs battery) — workflows only.
- **Settings** — 17 sections (a scrolling top bar + search: ordered-subsequence name matching) + breadcrumbs; the model-provider page (grouped lists / form validation / plan entitlements / usage cards); management forms for commands, hooks, subagents, and MCP; usage statistics; the permissions section mirrors Tuya-edition DSH.
- **Plugins** — the plugin market + UI-bearing plugins (live iframe panels) + a plugin-management process of its own (reclaimed after 10 idle minutes — it alone costs ~200MB).
- **Skills & updates** — 12 built-in skills (guide/adb/android-build/android-cli/documents/git/mihomo/npm-packages/openviking/python-run/qcode-browser/sshd; dual-copy sync, no restart needed); check-for-updates (a COS manifest compared by internal version → sha256 while streaming → the system installer, overlay-preserving data); a system notification when tasks finish (lock-screen visible) + task-notification/sound toggles.

## Differences & trade-offs

| Dimension | QCode mainline | Contrast |
|---|---|---|
| Engine | node engine (libnode 78MB + engine.zip) | Upstream desktop: same engine, different shell; lite: the rpi Rust kernel |
| UI | Native Compose (not WebView) | Remote-control school: phone drives a desktop; the rest of the local school: engine baselines stuck at v4.0.0 |
| Tool execution | W^X lib\*.so everything (228 links + the APK-building toolchain) | The Tuya lines had real toolchains; QCode adds sshd / ADB self-debug / guardrails |
| Guardrails | Dual guardrails + Rust record-replay (1,570 JS lines + ~5,900 crate lines) | Desktop ZCode has no such layer; the t1 survey: "the deepest engineering in the local school" |
| Keep-alive | Heartbeat blocks the Hans freezer (domestic-ROM specialization) | Desktops don't have this; DSH's RomKeepAlive is a vendor settings-jump page |
| Lifecycle | Three-tier idle reclaim + idle stop (second-accurate on N5) | Desktops stay resident anyway |

**Strengths** (each = claim + why it matters):

1. **Truly local** — models connect directly to vendor APIs; the phone *is* the server: nothing to install, nothing to rent — airplane mode plus its own network and it works; sessions/credentials/config all live in the App's private directory.
2. **No root, no Termux** — a system-App shape, W^X throughout (228 lib\*.so links + the patched bash + the on-device toolchain): no rooted-phone vendor kills, no Termux battery-optimization exemptions — a normal phone installs and runs.
3. **Builds Android apps on the phone** — the agent `zc build`s an APK and `zc install`s it: the phone as a development machine, code changes compiled, installed, and verified on the spot — a closed loop unique in the ecosystem (the Tuya lines had the toolchains; QCode wired them to the agent and the guardrails into a self-bootstrapping ring).
4. **The guardrails are verified, not bare regexes** — after the 1,570-line JS port to Rust, every behavior is pinned by a record-replay gate (content fingerprints + 46 suites + held-out + mutate acceptance): touch the original code and the fingerprint drift blocks packaging; kill switches fall back to JS — **the security layer has its own regression net**.
5. **Polished on domestic ROMs** — Hans freeze-busting (heartbeat, five-minute proof on the N5), LADB-style wireless self-debug, sshd over tailnet, three-tier idle reclaim + idle stop, config backup export: every countermeasure earned on ColorOS hardware, not ported from a desktop.
6. **Documentation density** — docs/01–08 (56 recorded decisions / architecture / building / a 2,100-line chronicle / version log / toolchain / outline) + upstream and ecosystem surveys (t1–t5, r6–r8): every "why we did it this way" has a source.

**Weaknesses**: ① a 178MB APK (node+mihomo+build-tools+chaquopy all shipped; a trimming menu T1–T7 ≈ −45MB exists, unexecuted) ② 2–4s cold start (the engine starts on demand) ③ arm64 + Android 10+ only ④ not a hard wall against a deliberate Bash bypass (disclosed on purpose) ⑤ the build chain needs private tooling (rust-anything CLI / NDK 28.2 / Python 3.12) ⑥ Chinese-first.

**vs qcode-lite**: mainline = the mature, stable surface (full node-engine compatibility, concluded at v30); lite = tiny footprint / fast cold start, plugin rewrite surface still evolving.

## Usage

- **Install**: sideload the Release APK → Settings → Permissions → "all files access" → pick the scope (default: Download only).
- **Models**: Settings → model providers (any OpenAI-compatible endpoint); or preset via env: `ZCODE_QWEN_BASE_URL / API_KEY / MODEL` (BASE_URL unset → the preset is skipped).
- **OpenViking**: `~/.zcode/openviking.json` or env `ZCODE_OV_*` (unconfigured, the tools answer in plain language).
- **Remote**: sshd :8022 (permissions switch + public-key login); ADB self-debug (pair once in wireless debugging).
- **Backup**: Settings → General → save / restore / delete / export to Download/QCode/ (survives uninstall) / import.

### Screenshots

P26 size (1440×1440) emulator, mock model. Light:

| New task | Projects | Settings |
|---|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="new task" width="260"> | <img src="docs/screenshots/p26-projects.png" alt="projects" width="260"> | <img src="docs/screenshots/p26-settings.png" alt="settings" width="260"> |
| **Market** | **Workflows** | **Profile** |
| <img src="docs/screenshots/p26-market.png" alt="market" width="260"> | <img src="docs/screenshots/p26-workflows.png" alt="workflows" width="260"> | <img src="docs/screenshots/p26-account.png" alt="profile" width="260"> |

| P26 (the 1.1× tier) | Q25 (the base tier) |
|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="P26 size" width="300"> | <img src="docs/screenshots/q25-newtask.png" alt="Q25 size" width="300"> |

## Building from source

```bash
source tools/env.sh                # uname-aware macOS/Linux paths
git clone https://github.com/zai-org/ZCode upstream/ZCode
cd upstream/ZCode && git checkout 82a618d43999 && cd -

tools/dev-cycle.sh                 # patch-bash → esbuild check → build-guard-so (rust .so)
                                   # → build-engine → rust-gate (46 suites + drift gate + packaging guard)
                                   # → gradle assembleDebug → install → wait for ready
tools/dev-cycle.sh --no-engine     # Android-only changes
```

**A clean rebuild takes two invocations** (Chaquopy's configuration-time hook writes proguard rules that the clean phase wipes — R8 fails; run assemble once more). Toolchain: JDK 21 / Android SDK + **NDK 28.2** / cargo + rustup target aarch64-linux-android30 + the **rust-anything CLI** / Node 24 / Python 3.12 (`ZCODE_BUILD_PYTHON`). Details: [docs/03](docs/03-构建与安装.md).

```
engine/        entry, patches/ ×5, rust/ guardrails, skills/
android/       Compose shell + engine service + heartbeat
prebuilts/     libnode/libmihomo/esbuild/Termux tools/guard .so + build-tools
tools/         dev-cycle / rust-gate / build-guard-so / fetch-* / test-*
docs/          01 decisions / 02 architecture / 03 building / 04 chronicle / 05 plans / 06 toolchain / 07 version log / 08 outline
```

### Three iron rules before adding a tool

1. **Programs in the App data directory cannot execute** (exit 126) — anything executable must be packaged as `lib*.so` in the APK (nativeLibraryDir) and linked from `files/bin`; read-only content (jars/scripts/data) may live in the data directory.
2. **The bundled bash must be the patched one** (`tools/patch-bash.py`, verified at package time) — musl-static bash calls `faccessat2` and the App syscall filter kills it on the spot: the real cause of "silent bare-command interruptions"; test any new musl-static program in-process first.
3. **No BusyBox** — it doesn't run here and takes the whole command session down.

Full tables: [docs/02](docs/02-架构设计.md).

## Risks

- **Debug signing** — same-key overlay preserves data; re-keying/downgrading means uninstall + reinstall (data loss).
- **The guardrails are not a kernel wall** — the hard wall only covers the Node file interface; Bash is a pre-execution check, a deliberate bypass isn't blockable; the root switch strips su prefixes but keeps checks.
- **What keep-alive costs** — a radio wake every 20s; keep-alive on = the engine resident; Hans freeze-busting proven on ColorOS only.
- **W^X fragility** — overlay installs that delete the old directory break the files/bin links (fixed twice); new musl-static programs get in-process tests first.
- **Build** — rust-gate blocks packaging on fingerprint drift; Chaquopy needs the same minor Python 3.12; incremental packaging can leave orphan holes (probe the gap before believing a size anomaly).
- **Privacy** — credential files live in the private directory (never logged, never echoed); **an exported config snapshot contains API keys — the file is the key**.

## Version history

- **1.2 → 1.5.2**: the dock UI redo + stock themes, one APK many form factors, bare-command fixes, on-device APK building, built-in Python/pnpm/git/read_document, the command floor, the frontend toolchain — [docs/07](docs/07-版本志.md).
- **1.6** (12-09~12): named QCode + full rebranding (tool names/skills/identity), 28 pixel icons, Eink animations, ADB multi-device, modularization + safe mode, ssh-bridge.
- **1.7.0** (12-12~14): the LuxiInfer NPU era (a seven-layer fix chain) → reverted to the mihomo-integrated build (v24).
- **1.7.1 / v30** (12-15, final): the Rust guardrail port + NDK cross-compilation, freeze-busting heartbeat (N5 closed loop), config backup, terminal-style pixel icons, copy normalization, and the speed/power/memory final review (readyMs fixed + keep-alive default off + reclaim verified). Full: [docs/04](docs/04-进度日志.md).

## Acknowledgments

**The Tuya ZCode author, TANGZHUO12** — the founder of the two lines ([`zcode-P26`](https://github.com/TANGZHUO12/zcode-P26) v1.3→v1.5.7 + [`zcode-android`](https://github.com/TANGZHUO12/zcode-android) v1.3→1.6.2, MIT): of the local school, only the two Tuya lines achieved native UI + no root + real toolchains; patches 0001/0002/0003 originate there; **QCode's lineage entry** (the erhai handoff carried the square-screen clone in — the repo name, the LICENSE copyright holder, and the bundle all date from it); the doodle-skin generation (LibTV icons, the zcool font, marker highlights) is this project's visual origin.

**AIMI_Lab** — direction and final decisions, the real-device history (Q25/P26/N5/AINOTE/Thor), distribution, and the 56 decisions in docs/01.

**Upstream & third parties** — zai-org/ZCode (Apache-2.0: engine + language packs + lucide) · jackwener/DSH-Android (MIT: process paradigm + hardline's source + prebuilts) · MetaCubeX/mihomo (GPL-3.0: official release v1.19.35, unmodified) · Chaquopy (MIT: CPython 3.12) · the Termux community (40 packages) · Alpine (bash-static, GPL-3.0-or-later) · the Android SDK ecosystem (aapt2/abseil/protobuf/ECJ/d8/apksigner) · ZCOOL QingKe HuangYou (OFL 1.1) · LibTV/Seedream (icon originals) · rust-anything (the record-replay pipeline). **Corresponding source for GPL-3.0**: bash = Alpine aports source + `tools/patch-bash.py` (a 4-byte patch, both fingerprints recorded + test-bash-patch verified); mihomo = the official release, unmodified (version + sha lock point at the source). Full list: [docs/licenses/第三方程序.md](docs/licenses/第三方程序.md).

## Documentation

[01 decisions](docs/01-决策与对齐.md) (56 recorded) · [02 architecture](docs/02-架构设计.md) · [03 building](docs/03-构建与安装.md) · [04 chronicle](docs/04-进度日志.md) (2,100 lines) · [05 plans](docs/05-下一步工作计划.md) · [06 toolchain](docs/06-工具链.md) · [07 version log](docs/07-版本志.md) · [08 outline](docs/08-GITHUB-说明大纲.md) · docs/协议·design·research (protocol spec / UI inventories / surveys t1–t5 + r6–r8) · [tools/desktop-skin](tools/desktop-skin/) (desktop skin injection)