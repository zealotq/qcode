<div align="center" markdown="1">

# QCode

An agent engine that runs locally on your phone. The server and the agent run inside the App's own processes (Node 24); the UI is a native Android app (Kotlin / Compose).
No root needed, no PC, no WebView — models connect directly to vendor APIs, the command-line toolchain ships inside the APK, and the agent operates the phone, builds Android apps, and does the work itself.

![Version](docs/badges/version.png)
![Android](docs/badges/android.png)
![ABI](docs/badges/abi.png)
![Engine](docs/badges/engine.png)
![Root](docs/badges/root.png)
![License](docs/badges/license.png)

**[Download APK](https://github.com/zealotq/qcode/releases/tag/v31)** · **[Quick Start](#quick-start)** · **[Features](#what-it-can-do)** · **[Architecture](#architecture)** · **[Build from Source](#developer)** · **[简体中文](README.md)**

</div>

---

## Highlights

- **The phone is the server** — the Node 24 engine and the agent are embedded in the App's own processes: nothing to install, nothing to rent; models connect directly to vendor APIs and it works on the phone's own network.
- **It operates the phone itself** — the control trio: ADB self-debug, Root control, two-way SSH (next section); plus built-in browser control and a mihomo proxy for the network.
- **The agent builds Android apps on the phone** — `zc init` → `build` → `install`: aapt2/javac/d8/apksigner ship in the package (no JDK install); code changes are compiled, installed, and verified on the spot. Verified end-to-end on a real Q25.
- **Guardrails let it roam** — two file-scope levels + a command floor (catastrophic commands never run at any level, even with user consent) + **1,570 lines of guardrails ported to Rust**, every behavior pinned by a record-replay gate (46 suites + held-out + mutate acceptance), with kill switches back to JS; Root access is an optional switch — su elevation is still checked, elevation never exempts.
- **Alive on domestic ROMs** — a `:main` heartbeat blocks the OPlus Hans freezer every 20s (a five-minute freeze test on the N5 came back IDLE-ALIVE) + idle stop after 5 minutes + three-tier idle reclaim (second-accurate on the N5).
- **Config comes back** — a six-store snapshot: save / restore / delete / export to Download (**survives uninstall**) / SAF import; 12 built-in skills; six themes + 28 pixel icons.

## The control trio

What sets QCode apart from "an agent you can chat with on a phone": the agent doesn't just talk — it **operates the phone itself**, and reaches out from the phone. All three switches live in Settings → Permissions.

- **ADB self-debug** — LADB-style wireless ADB: pair once in the system's "wireless debugging" (mDNS auto-discovery) and the agent owns an adb — `dumpsys` on its own memory and battery, `am` to launch apps, install/uninstall APKs, read the activity stack. No PC, no root.
- **Root control** — a permissions-page switch (default off; toggling restarts the engine): with it on, the agent's commands run through su for elevation, beyond the file-access scope; the guardrails strip the su prefix and still check the inner command, and the catastrophic floor still blocks — **elevation never exempts a check**. On a rooted phone, this is the line between "can look" and "can manage".
- **Two-way SSH** — inbound: the engine spawns a built-in sshd on :8022 (Termux OpenSSH 10.6; a permissions-page switch, default off — it is an elevation channel, not something to open without consent), and a PC connects over tailnet/LAN to drive the phone, public-key login, scp/sftp complete; outbound: ssh/scp/sftp clients ship in the package, so the agent SSHes from the phone into a PC, a server, or another phone to do the work.

## Screenshots

P26 size (1440×1300) emulator, captured from v30. The same APK fits square screens, phones, foldables, tablets, landscape, and desktop windows.

**Main screens · light**

| New task | Projects | Settings |
|---|---|---|
| <img src="docs/screenshots/p26-newtask.png" alt="new task" width="260"> | <img src="docs/screenshots/p26-projects.png" alt="projects" width="260"> | <img src="docs/screenshots/p26-settings.png" alt="settings" width="260"> |

| Market | Workflows | Profile |
|---|---|---|
| <img src="docs/screenshots/p26-market.png" alt="market" width="260"> | <img src="docs/screenshots/p26-workflows.png" alt="workflows" width="260"> | <img src="docs/screenshots/p26-account.png" alt="profile" width="260"> |

**Main screens · dark (Terminal skin)**

| New task | Projects | Settings |
|---|---|---|
| <img src="docs/screenshots/p26-newtask-dark.png" alt="new task (dark)" width="260"> | <img src="docs/screenshots/p26-projects-dark.png" alt="projects (dark)" width="260"> | <img src="docs/screenshots/p26-settings-dark.png" alt="settings (dark)" width="260"> |

| Market | Workflows | Profile |
|---|---|---|
| <img src="docs/screenshots/p26-market-dark.png" alt="market (dark)" width="260"> | <img src="docs/screenshots/p26-workflows-dark.png" alt="workflows (dark)" width="260"> | <img src="docs/screenshots/p26-account-dark.png" alt="profile (dark)" width="260"> |

**Settings deep pages · control & personalization**

| Permissions: file scope & Root | Permissions: SSH & ADB self-debug | Model providers |
|---|---|---|
| <img src="docs/screenshots/p26-permissions.png" alt="permissions: file scope and Root" width="260"> | <img src="docs/screenshots/p26-permissions-remote.png" alt="permissions: SSH and ADB self-debug" width="260"> | <img src="docs/screenshots/p26-model-provider.png" alt="model providers" width="260"> |

| Appearance themes | Skills | Config backup |
|---|---|---|
| <img src="docs/screenshots/p26-appearance.png" alt="appearance themes" width="260"> | <img src="docs/screenshots/p26-skills.png" alt="skills" width="260"> | <img src="docs/screenshots/p26-backup.png" alt="config backup" width="260"> |

**E-Ink on a real device (AINOTE A2Turbo · Eink theme)**

| New task | Permissions: SSH · ADB · heartbeat | Appearance themes |
|---|---|---|
| <img src="docs/screenshots/ainote-newtask.png" alt="new task on e-ink" width="200"> | <img src="docs/screenshots/ainote-permissions.png" alt="permissions page on e-ink" width="200"> | <img src="docs/screenshots/ainote-appearance.png" alt="appearance themes on e-ink" width="200"> |

**Form factors**

| Q25 size (720×720, base tier) | P26 size (the 1.1× tier) |
|---|---|
| <img src="docs/screenshots/q25-newtask.png" alt="Q25 size" width="300"> | <img src="docs/screenshots/p26-newtask.png" alt="P26 size" width="300"> |

## Quick Start

1. Download the APK from [Release v31](https://github.com/zealotq/qcode/releases/tag/v31) and sideload it (arm64, Android 10+; debug-signed — an overlay install with the same key preserves data).
2. Settings → Permissions → enable "all files access" → pick the file scope (default: Download only).
3. Settings → model providers: any OpenAI-compatible endpoint (local gateway or vendor API); a local model can also be preset via env (`ZCODE_QWEN_BASE_URL / API_KEY / MODEL` — unset, the preset is skipped).
4. Put it to work. Each capability guides you to its permission when first used. The trio's switches all live on the permissions page: SSH server (:8022), ADB self-debug (pairs once in the system's "wireless debugging"), and Root access.

## What it can do

**Engine & guardrails**

- The Node 24 engine is embedded (libnode 78MB + engine.zip ~2,580 files, sha-versioned directories + an orphan guard); server ready in ~1.2s (readyMs=1155, measured on the N5), NODE_COMPILE_CACHE speeds restarts.
- File access scope: Download-only (default) / whole storage. file-guard (810 lines) is a hard wall inside the agent process (real-path whitelist, realpath resolving symlinks level by level); Bash gets a pre-execution check — out-of-scope paths are rejected with the reason stated.
- The command floor, hardline (760 lines, adapted from DSH-Android): recursive whole-store deletion / block-device writes / formatting / fork bombs / piping decoded content into a shell… **never runs at any level, even with user consent**; with root on, su-wrapped commands are prefix-stripped and still checked.
- Root access (optional): a permissions-page switch, default off (toggling restarts the engine and interrupts running tasks). With it on, the agent's commands can run through su for elevation, and su commands are no longer bound by the file-access scope — but the guardrails strip the su prefix and still check the inner command, and the catastrophic-command floor still blocks: **elevation never exempts a check**. On a device without root, su doesn't exist and the switch is just a harmless no-op.
- The Rust guardrail port: file-guard-rs (3,047-line crate) + hardline-rs (2,836) cross-compiled by NDK 28.2 into `libzcode-guard-*.so` in the APK; verification chain = content fingerprints + map --check drift gate + 46 suites + a 12-check gate + held-out + mutate + bench (offendingPath 6.4× faster).

**Tools**

- Built-in command line: Termux's 40 packages (patched bash/git/rg/curl/openssh/adb/fastboot/htop/jq/tmux/strace/nano/coreutils…) renamed `lib*.so` into jniLibs, 228 links in `files/bin`; system toybox as fallback; no BusyBox.
- Building Android apps on the phone: `zc init/build/install/run/key/doctor` + aapt2/javac(ECJ)/d8/apksigner (build-tools 30MB); the signing key is generated on first launch. Scope: pure Java 8 + XML projects; frontend tooling (vite/vitest/tsc) goes through pnpm with a native-package gate.
- Built-in Python: Chaquopy CPython 3.12 in its own `:python` process (60s default / 300s cap / killed past 512MB); preinstalled requests/PyYAML/openpyxl/dateutil/black/isort/pyflakes/pycodestyle/mccabe/Pillow.
- MCP tools: git ×9 (push confirms every time; credentials 0600 and guard-protected) / read_document (docx/xlsx/pptx/pdf/rtf/odt/epub + a GBK table; outline first, then paginate) / ov_\* ×14 (the OpenViking memory store) / browser ×7 / python_run / mihomo ×9. Idempotent registration + an auto-approval list + a legacy sweep at boot.
- Built-in browser: a system WebView + a loopback bridge. Screenshot/recording are **for the user** (saved to Download/); `browser_pdf` is for the model (whole page to PDF, paginated by paper).
- mihomo proxy: the Clash Meta kernel v1.19.35 (official release, sha-locked); switch defaults off (on demand); mixed-port 7890 feeds the HTTP-proxy settings and Clash API :9090 feeds the MCP; a generic config template, geo databases ship along.

**Remote & keep-alive**

- Two-way SSH: inbound sshd :8022 (engine-spawned, tailnet-reachable, public-key login, scp/sftp complete) + outbound ssh/scp/sftp clients; ADB self-debug (LADB-style wireless, mDNS discovery); the Root elevation switch (see [The control trio](#the-control-trio)).
- Heartbeat keep-alive: the `:main` thread hits https generate_204 every 20s to block the Hans freeze; an EngineService curl loop is the second insurance. Idle stop: keep-alive defaults off + the engine stops after 5 idle minutes (an incoming task brings it back); a PARTIAL_WAKE_LOCK is held during tasks (CPU only, no screen).
- Three-tier idle reclaim: agent processes 30min whole-tree (incl. MCP children) / session pool 5min / plugin process 10min, five envs tunable.
- Config backup: a six-store snapshot → `files/backups/`; save / restore (stop → write back → start) / delete / **export to Download/QCode/** (MediaStore — survives uninstall) / import (SAF + schemaVersion check).

**Interface**

- The dock's six entries (new task / workflows / plugin market / projects / settings / profile); the project page has three tabs (conversation / preview / files) + a Treemapping file tree + project/archive management.
- Six themes: follow system (dark=Terminal, light=OmLight) / Omarchy / Gruvbox / Terminal / OmLight / Eink (the Skin enum holds eight internal values); **28 pixel-style icons** (generated by gen-pixel-icons.py; Terminal/Eink dispatch to pixel icons untinted — a 1.7.1 improvement); Eink animations default off; UI font size 12–20px.
- Code preview: 10 code themes (GitHub/Vitesse/Minimal/high-contrast × light-dark + Catppuccin Latte/Mocha) + code font size + wrap toggle; custom conversation tables; the input field keeps the IME composing region.
- Sessions & input: fork/edit/retry + slash commands + mentions and triggers + drafts + attachment metadata + the input toolbar (thinking-tier progress / context usage).
- Workflows: saved workflows + incremental run merging (scheduled automation was dropped per docs/01 #47 — the engine has no dispatcher; workflows only).
- Settings: 17 sections + ordered-subsequence search; the model-provider page (grouped lists / form validation / plan entitlements / usage cards); management forms for commands, hooks, subagents, and MCP; usage statistics; the permissions section mirrors Tuya-edition DSH.
- Plugins: the market + live iframe panels + a plugin-management process of its own (reclaimed after 10 idle minutes — it alone costs ~200MB).
- Skills & updates: 12 built-in skills (dual-copy sync, no restart); a system notification when tasks finish (lock-screen visible); the profile page ends with an about card (app version, engine kernel, AIMI_Lab work, credits in both languages).

## Architecture

```
:main (Compose shell) ── statusFile ──:engine (Node 24: main.mjs → 11 modules → server :42626 → agent → 6 MCP children)
  │  hb-keepalive thread (20s, blocks Hans)      │ fork/exec (libdshnode.so)
  │  EngineController (backoff/breaker/orphan)   :python (Chaquopy, own process)
  └  ConfigBackup / Prefs                        tools: lib*.so (nativeLibraryDir) + 228 files/bin links
```

- The engine is embedded in the App's processes: Node 24 as an Android native shared library (DSH-Android prebuilt), started over JNI in the `:engine` foreground service; the two processes hand off through files only.
- ZCode is not forked: the source is cloned and five patches apply at build time; all Android adaptation lives shell-side (engine/ + android/ + prebuilts/ + tools/).
- Everything executable is a `lib*.so` in nativeLibraryDir (W^X), linked from `files/bin`.

Details: [docs/02-架构设计.md](docs/02-架构设计.md).

## Terminology

- **Tuya ZCode (涂鸦zcode)** — TANGZHUO12's two Android-ZCode lines (square-screen / portrait); the origin of QCode. See [Lineage & acknowledgments](#lineage--acknowledgments).
- **ZCode** — the [zai-org](https://github.com/zai-org/ZCode) upstream engine: server, agent, CLI, desktop UI (Apache-2.0). QCode doesn't fork it; the source is cloned and five patches apply at build time.
- **DSH-Android** — [jackwener](https://github.com/jackwener/DSH-Android)'s "Node in an app process" paradigm (★1,184): the process model the QCode shell follows, plus the hardline base text.
- **Termux's 40 packages** — QCode's command-line toolchain: 40 Termux packages renamed `lib*.so` into jniLibs with 228 links in `files/bin` — **no Termux app to install**.
- **Guardrails** — two layers: file-guard (file-scope hard wall; 810 JS lines / 3,047 Rust lines) and hardline (command floor; 760 JS lines / 2,836 Rust lines).
- **QCode** — this project: the control-oriented agent built on the above (the phone handed to the agent to control).

## Requirements

Android 10+, arm64-v8a; the APK is ~178MB (500MB free space recommended); model API access (direct or a local gateway).

## Current limitations

- **Debug signing**: the Release is a debug build (the formal key lives nowhere — settled in docs/04). Same-key overlays preserve data; re-keying/downgrading means uninstall + reinstall (data loss). Sideload may show "blocked by Play Protect" — verify the SHA-256, then tap "install anyway".
- **The guardrails are not a kernel wall**: no Landlock on 5.10 — the hard wall only covers the Node file interface; Bash is a pre-execution check, and a deliberate bypass is not blockable (the floor catches catastrophes, not determined workarounds).
- **What keep-alive costs**: a radio wake every 20s; keep-alive on = the engine resident; Hans freeze-busting proven on ColorOS only.
- **Cold start**: ~2–4s when the engine comes back from an idle stop.
- **On-device build scope**: pure Java 8 + XML projects (Kotlin/Compose/Gradle not supported); `.node` external native modules can't load (the launcher doesn't expose Node's module interface).
- **W^X**: files/bin links point into nativeLibraryDir — overlay installs that delete the old directory break them (fixed twice); new musl-static programs get in-process tests first.
- **Python limits**: Chaquopy has no multiprocessing (flake8 doesn't fit — its three underpinnings do); asyncio/numpy/pandas-style native extensions are limited (Pillow ships).

## Developer

<details>
<summary><b>Build from source</b></summary>

```bash
source tools/env.sh                # uname-aware macOS/Linux paths
git clone https://github.com/zai-org/ZCode upstream/ZCode
cd upstream/ZCode && git checkout 82a618d43999 && cd -

tools/dev-cycle.sh                 # patch-bash → esbuild check → build-guard-so (rust .so)
                                   # → build-engine → rust-gate (46 suites + drift gate + packaging guard)
                                   # → gradle assembleDebug → install → wait for ready
tools/dev-cycle.sh --no-engine     # Android-only changes
tools/rust-gate.sh --fast          # skip the packaging guard
```

Toolchain: JDK 21 / Android SDK + **NDK 28.2.13676358** / cargo + `rustup target add aarch64-linux-android30` + the **rust-anything CLI** / Node 24 / Python 3.12 (`ZCODE_BUILD_PYTHON`).

**A clean rebuild takes two invocations**: `gradlew :app:clean` and `:app:assembleDebug` separately — Chaquopy's configuration-time hook writes proguard rules that the clean phase wipes, and R8 fails; run assemble once more. Incremental packaging can also leave orphan holes (probe the gap before believing a size anomaly).

</details>

<details>
<summary><b>Layout</b></summary>

```text
engine/        entry, preload, patches/ ×5, rust/ guardrails, skills/
android/       Compose shell + engine service + heartbeat + settings
prebuilts/     libnode/libmihomo/esbuild/Termux tools/guard .so + build-tools
tools/         dev-cycle / rust-gate / build-guard-so / fetch-* / test-* (16 suites)
docs/          01 decisions / 02 architecture / 03 building / 04 chronicle / 05 plans / 06 toolchain / 07 version log / 08 outline
素材/          icon source material & generators
```

</details>

<details>
<summary><b>Three iron rules before adding a tool</b></summary>

1. **Programs in the App data directory cannot execute** (exit 126) — anything executable must be packaged as `lib*.so` in the APK (nativeLibraryDir) and linked from `files/bin`; read-only content may live in the data directory.
2. **The bundled bash must be the patched one** (`tools/patch-bash.py`, verified at package time) — musl-static bash calls `faccessat2` and the App syscall filter kills it on the spot: the real cause of "silent bare-command interruptions"; test any new musl-static program in-process first.
3. **No BusyBox** — it doesn't run here and takes the whole command session down.

Full tables: [docs/02](docs/02-架构设计.md).

</details>

<details>
<summary><b>Tests</b></summary>

16 tool suites (`node tools/test-*.mjs|cjs` — guardrails 46 checks + documents 26 + git 14 + openviking 21 + qwen-provider 5 + …) + 395 JVM unit tests (`gradlew :app:testDebugUnitTest`) + the 12-check rust-gate (it blocks packaging).

</details>

## Lineage & acknowledgments

**QCode is a new project; it originates from Tuya ZCode (涂鸦zcode).** The Android-ZCode ecosystem splits into two schools: remote-control (the phone drives a desktop) and local (the engine goes on-device). The local school's leaders are TANGZHUO12's two Tuya lines — the square-screen [`zcode-P26`](https://github.com/TANGZHUO12/zcode-P26) (v1.3→v1.5.7) and the portrait [`zcode-android`](https://github.com/TANGZHUO12/zcode-android) (v1.3→1.6.2) — the only ones with "native UI + no root + no developer mode + real toolchains"; toolchains the two lines carried themselves, not via Termux (the portrait line's git 2.56 was self-built). On 2026-12-08 an erhai device carried the square-screen clone into master, and QCode set out from there.

**But QCode heads a different way — a control-oriented agent.** The Tuya lines turned the phone into a development machine; QCode hands the phone to the agent to control: guardrails let it roam, sshd/ADB let it operate itself, browser and mihomo let it browse itself, heartbeat and reclaim keep it alive on domestic ROMs; the toolchain switched to repackaged Termux packages (40 packages, 228 links — no more self-building).

- **TANGZHUO12** — the author of the two Tuya ZCode lines: QCode's origin and visual starting point (the doodle-skin generation: LibTV icons, the zcool font, marker highlights); patches 0001/0002/0003 originate there.
- **AIMI_Lab** — direction and final decisions, the real-device history (Q25/P26/N5/AINOTE/Thor), distribution, and the 56 decisions in docs/01.
- **zai-org/ZCode** (Apache-2.0) — the upstream engine: server, agent, CLI, desktop UI; the Chinese language packs and lucide icons.
- **jackwener/DSH-Android** (MIT, ★1,184) — the process paradigm (android-env / EngineInstaller / boot-journal) + hardline's source text + prebuilt Node/bash.
- **MetaCubeX/mihomo** (GPL-3.0) — the Clash Meta kernel (official release v1.19.35, unmodified).
- **Chaquopy** (MIT) — CPython 3.12 on Android.
- **The Termux community** — 40 prebuilt command-line packages.
- **Alpine** — the bash-static source (GPL-3.0-or-later).
- **The Android SDK ecosystem** — aapt2 and its abseil/protobuf/fmt/libpng/expat/libc++ chain; ECJ/d8/apksigner.
- **ZCOOL QingKe HuangYou** (OFL 1.1) + **LibTV/Seedream 5.5** (the doodle icon originals).
- **rust-anything** — the record-replay / gate / bench / mutate pipeline behind the Rust port.

**Corresponding source for GPL-3.0**: bash = Alpine aports source + `tools/patch-bash.py` (a 4-byte patch, both fingerprints recorded + test-bash-patch verified); mihomo = the MetaCubeX official release, unmodified (version + sha lock point at the source). Full list: [docs/licenses/第三方程序.md](docs/licenses/第三方程序.md).

## Version history

- **1.2 → 1.5.2**: the dock UI redo + stock themes, one APK many form factors, bare-command fixes, on-device APK building, built-in Python/pnpm/git/read_document, the command floor, the frontend toolchain — [docs/07](docs/07-版本志.md).
- **1.6** (12-09~12): named QCode + full rebranding, 28 pixel icons, Eink animations, ADB multi-device, modularization + safe mode, ssh-bridge.
- **1.7.0** (12-12~14): the LuxiInfer NPU era (a seven-layer fix chain) → reverted to the mihomo-integrated build (v24).
- **1.7.1 / v30** (12-15): the Rust guardrail port + NDK cross-compilation, freeze-busting heartbeat (N5 closed loop), config backup, terminal-style pixel icons, copy normalization, and the speed/power/memory final review. Full: [docs/04](docs/04-进度日志.md).
- **1.7.2 / v31** (12-17): the emulator translation-layer env fallback (engine-env.json), the shell-side skip-login flag, and the full README rewrite (control trio, terminology, 23 captured screenshots, local badges).
- **1.7.3 / v32** (12-17, final): the settings update-check card is gone (no more accidental upgrades); the profile page gains an about card (app version, engine kernel, AIMI_Lab work, credits in both languages).

## Disclaimer

QCode is a community project built on the [ZCode](https://github.com/zai-org/ZCode) engine (Apache-2.0) and the process paradigm of [DSH-Android](https://github.com/jackwener/DSH-Android), originating from TANGZHUO12's square-screen Tuya ZCode line. It is not affiliated with, nor endorsed by, those projects or their trademark holders. "QCode", "Tuya ZCode", "涂鸦zcode", "ZCode", "DSH" and related marks belong to their respective owners.

## License

[MIT](LICENSE) (© 2026 zealotq). The bundled third-party components (Node.js, ZCode, mihomo, Chaquopy, Termux packages, bash, the aapt2 toolchain, …) follow their own licenses; full list: [docs/licenses/第三方程序.md](docs/licenses/第三方程序.md).

## Documentation

[01 decisions](docs/01-决策与对齐.md) (56 recorded) · [02 architecture](docs/02-架构设计.md) · [03 building](docs/03-构建与安装.md) · [04 chronicle](docs/04-进度日志.md) (2,100 lines) · [05 plans](docs/05-下一步工作计划.md) · [06 toolchain](docs/06-工具链.md) · [07 version log](docs/07-版本志.md) · [08 outline](docs/08-GITHUB-说明大纲.md) · docs/协议·design·research · [tools/desktop-skin](tools/desktop-skin/) (desktop skin injection)