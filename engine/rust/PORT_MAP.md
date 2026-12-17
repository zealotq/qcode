# Port map: engine

3 of 40 units have a Rust port; no original changed since it was recorded.

| Stage | Done | Progress |
| --- | ---: | --- |
| Ported | 3 of 40 units | `██░░░░░░░░░░░░░░░░░░` 8% |
| Recorded | 3 of 3 ports | `████████████████████` 100% |
| Matching the original | 3 of 3 ports | `████████████████████` 100% |
| Gate passed | 2 of 3 ports | `█████████████░░░░░░░` 67% |
| Switched on | 2 of 3 ports | `█████████████░░░░░░░` 67% |

**Next:** `builtin-skills.mjs` (matching): gate it with `rust-anything gate rust/builtin-skills-rs`. 2 more ports have a next step in the table below.

## Ports

| Unit | Crate | Status | Cases | Last diff | Last gate | Next step |
| --- | --- | --- | ---: | ---: | --- | --- |
| [`builtin-skills.mjs`](../builtin-skills.mjs) | [`rust/builtin-skills-rs`](../rust/builtin-skills-rs) | matching | 9 | 9/9 | failed (previous port) | gate it with `rust-anything gate rust/builtin-skills-rs` |
| [`hardline.cjs`](../hardline.cjs) | [`rust/hardline-rs`](../rust/hardline-rs) | gate passed, switched on | 842 | 842/842 | passed | measure the speedup with `rust-anything report rust/hardline-rs` |
| [`rust-file-guard-api.mjs`](../rust-file-guard-api.mjs) | [`rust/file-guard-rs`](../rust/file-guard-rs) | gate passed, switched on | 79 | 79/79 | passed | measure the speedup with `rust-anything report rust/file-guard-rs` |

## Not ported yet

In the order `analyze` suggests.

| Unit | Status | Lines | Exports | Readiness |
| --- | --- | ---: | ---: | ---: |
| [`bashrc.mjs`](../bashrc.mjs) | ready | 19 | 1 | 97 |
| [`qwen-provider.mjs`](../qwen-provider.mjs) | ready | 83 | 1 | 95 |
| [`npm-tools.mjs`](../npm-tools.mjs) | ready | 57 | 2 | 96 |
| [`mcp-config.mjs`](../mcp-config.mjs) | ready | 70 | 3 | 74 |
| [`modules-boot.mjs`](../modules-boot.mjs) | ready | 93 | 5 | 75 |
| [`build-tools/`](../build-tools/) | caution | 693 | 18 | 14 |
| [`build-tools.mjs`](../build-tools.mjs) | ready | 77 | 2 | 95 |
| [`browser-bridge.mjs`](../browser-bridge.mjs) | ready | 162 | 2 | 80 |
| [`python-bridge.mjs`](../python-bridge.mjs) | ready | 194 | 1 | 75 |
| [`modules/`](../modules/) | blocked | 15 | 1 | 86 |
| [`modules/browser/`](../modules/browser/) | ready | 23 | 0 | 96 |
| [`modules/mihomo/`](../modules/mihomo/) | ready | 23 | 0 | 95 |
| [`modules/build-tools/`](../modules/build-tools/) | ready | 13 | 0 | 96 |
| [`modules/builtin-skills/`](../modules/builtin-skills/) | ready | 14 | 0 | 96 |
| [`modules/documents/`](../modules/documents/) | ready | 15 | 0 | 96 |
| [`modules/git/`](../modules/git/) | ready | 15 | 0 | 96 |
| [`modules/npm-tools/`](../modules/npm-tools/) | ready | 13 | 0 | 96 |
| [`modules/openviking/`](../modules/openviking/) | ready | 15 | 0 | 96 |
| [`modules/python/`](../modules/python/) | ready | 15 | 0 | 96 |
| [`modules/qwen-provider/`](../modules/qwen-provider/) | ready | 14 | 0 | 96 |
| [`modules/ssh/`](../modules/ssh/) | ready | 15 | 0 | 96 |
| [`diag.mjs`](../diag.mjs) | caution | 125 | 1 | 70 |
| [`browser-mcp.mjs`](../browser-mcp.mjs) | ready | 205 | 0 | 70 |
| [`python-mcp.mjs`](../python-mcp.mjs) | ready | 193 | 0 | 69 |
| [`ssh-bridge.mjs`](../ssh-bridge.mjs) | caution | 161 | 1 | 67 |
| [`vendor/pnpm/bin/`](../vendor/pnpm/bin/) | ready | 27 | 0 | 79 |
| [`android-env.cjs`](../android-env.cjs) | ready | 132 | 0 | 61 |
| [`build-engine.mjs`](../build-engine.mjs) | blocked | 282 | 0 | 42 |
| [`npm/`](../npm/) | caution | 377 | 19 | 28 |
| [`main.mjs`](../main.mjs) | blocked | 294 | 0 | 42 |
| [`openviking/`](../openviking/) | caution | 538 | 21 | 42 |
| [`mihomo/`](../mihomo/) | caution | 505 | 6 | 31 |
| [`file-guard.cjs`](../file-guard.cjs) | blocked | 515 | 0 | 15 |
| [`git/`](../git/) | caution | 970 | 24 | 2 |
| [`documents/`](../documents/) | blocked | 1615 | 36 | 0 |
| [`documents/vendor/pdfjs/legacy/build/`](../documents/vendor/pdfjs/legacy/build/) | blocked | 91835 | 44 | 0 |
| [`vendor/isomorphic-git/`](../vendor/isomorphic-git/) | caution | 17379 | 0 | 0 |

6 of these units have no port on purpose (6 blocked, 0 kept in the original), so 31 units are left to port:

- `modules/`: blocked, Uses dynamic code (eval, code built at runtime or computed imports)
- `build-engine.mjs`: blocked, Uses dynamic code (eval, code built at runtime or computed imports)
- `main.mjs`: blocked, Uses dynamic code (eval, code built at runtime or computed imports)
- `file-guard.cjs`: blocked, Uses dynamic code (eval, code built at runtime or computed imports)
- `documents/`: blocked, Uses dynamic code (eval, code built at runtime or computed imports)
- `documents/vendor/pdfjs/legacy/build/`: blocked, Uses dynamic code (eval, code built at runtime or computed imports)

## Port details

### `builtin-skills.mjs` in `rust/builtin-skills-rs`

- **Status:** matching
- **Next step:** gate it with `rust-anything gate rust/builtin-skills-rs`
- **Source:** [`builtin-skills.mjs`](../builtin-skills.mjs)
- **Crate:** [`rust/builtin-skills-rs`](../rust/builtin-skills-rs), TypeScript/JavaScript (`napi`): [`src/port.rs`](../rust/builtin-skills-rs/src/port.rs), [`cases.jsonl`](../rust/builtin-skills-rs/cases.jsonl), [`rust-anything.json`](../rust/builtin-skills-rs/rust-anything.json)
- **Recording:** 9 cases, 145.7 KB
- **Original:** unchanged
- **Last diff:** 9/9 cases match, 2026-12-15
- **Last gate:** failed (`size`, `held-out`), 9/9 cases match, 2026-12-15 (previous port)
- **Speed:** not measured (`rust-anything report` measures it)
- **In Rust:** `builtinSkills`, `installBuiltinSkills`
- **Kept in the original:** -
- **Switched on:** no
- **Last change:** none

### `hardline.cjs` in `rust/hardline-rs`

- **Status:** gate passed, switched on
- **Next step:** measure the speedup with `rust-anything report rust/hardline-rs`
- **Source:** [`hardline.cjs`](../hardline.cjs)
- **Crate:** [`rust/hardline-rs`](../rust/hardline-rs), TypeScript/JavaScript (`napi`): [`src/port.rs`](../rust/hardline-rs/src/port.rs), [`cases.jsonl`](../rust/hardline-rs/cases.jsonl), [`rust-anything.json`](../rust/hardline-rs/rust-anything.json)
- **Recording:** 842 cases, 391.8 KB
- **Original:** unchanged
- **Last diff:** 842/842 cases match, 2026-12-15
- **Last gate:** passed, 842/842 cases match, 2026-12-15
- **Speed:** not measured (`rust-anything report` measures it)
- **In Rust:** `refusalText`, `splitCommands`, `normalizeTarget`, `canonical`
- **Kept in the original:** `checkCommand`, `isReadOnlyCommand`
- **Switched on:** yes
- **Last change:** none

### `rust-file-guard-api.mjs` in `rust/file-guard-rs`

- **Status:** gate passed, switched on
- **Next step:** measure the speedup with `rust-anything report rust/file-guard-rs`
- **Source:** [`rust-file-guard-api.mjs`](../rust-file-guard-api.mjs)
- **Crate:** [`rust/file-guard-rs`](../rust/file-guard-rs), TypeScript/JavaScript (`napi`): [`src/port.rs`](../rust/file-guard-rs/src/port.rs), [`cases.jsonl`](../rust/file-guard-rs/cases.jsonl), [`rust-anything.json`](../rust/file-guard-rs/rust-anything.json)
- **Recording:** 79 cases, 54.2 KB
- **Original:** unchanged
- **Last diff:** 79/79 cases match, 2026-12-15
- **Last gate:** passed, 79/79 cases match, 2026-12-15
- **Speed:** not measured (`rust-anything report` measures it)
- **In Rust:** `create`, `offendingPath`, `isProtected`, `isProtectedFile`
- **Kept in the original:** -
- **Switched on:** yes
- **Last change:** 2026-12-15: switched on, 79/79 cases match

Regenerate with `rust-anything map engine --write`. Commit this file: when the original changes upstream, the next map marks every port whose recording it outdated.
