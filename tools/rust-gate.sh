#!/bin/bash
# rust-gate.sh — QCode Rust 门禁（v24 rust 化完善方案，阶段 1.4 + 2 收官 A1 仓库集成）。
#
# A1 之后**仓库即事实源**：套件/map/gate 全跑 zcode-P26 自己的 engine/ + tools/
# （护栏 crate 在 engine/rust/，seam 在 engine/rust-file-guard-api.mjs，与快照树同形——
# rust-anything.json 的 root="../.." 相对解析不变，录制指纹是内容 sha256 与落位无关）。
# GUARD_ROOT（v24 快照树）降为基线参考：打包守卫的钉死数字 + 将来上游漂移比对。
#
# 四层（外加可选的 --pilot 第四层）：
#   1) 46 组护栏套件（脚本级回归）：file-guard 16 + hardline 20 + ssh-bridge 3 + builtin-skills 7。
#      ssh-bridge 没有可桥导出（startSshBridge 读 process.env，bridge 全留 JS），它的 3 组永久住在这层；
#      file-guard 的 §2 真子进程段（install 模式 + PROBES 包装）同理只在这层被回归。
#   2) 录制可信（drift gate）：rust-anything map --check 对仓库 engine/rust/ 三护栏 crate
#      与三个试点 crate——exit 1 = 原版自录制以来变了、或录制被编辑/丢失/不可信（rollout 缺陷表第 9 行）。
#   3) 打包链路守卫：tools/test-build-engine-guard.cjs 十二项断言（v24 基线；拦 2026120917 sha 错配、
#      v24 首建缺 build-tools.zip、v24' stale merge 虚胖三起事故）。
#   4) --pilot：五 crate 全量 gate（慢，每周一次；held-out 必须带 tsx loader 的 --node-arg，
#      不带就 ERR_UNKNOWN_FILE_EXTENSION ".ts"——12-15 阶段 0.2 实测的坑）。
#
# 用法：
#   tools/rust-gate.sh          全量（1+2+3）
#   tools/rust-gate.sh --fast   跳过打包链路守卫（只改了安卓代码时）
#   tools/rust-gate.sh --pilot  1+2+3+4
# 环境：
#   GUARD_ROOT  v24 快照树（默认 $HOME/v24-rust/src-79c540d）——基线参考
#   PILOT_PORT  试点 crate 目录（默认 $HOME/WorkBuddy/2026-12-11-13-27-59/rust-port/port；目录不在就跳过试点段）
#   TSX         tsx loader 路径（--pilot 模式 gate 用；默认 $HOME/.local/lib/node_modules/tsx/dist/loader.mjs）
set -u
ROOT="$(cd "$(dirname "$0")/.." && pwd -P)"
GUARD_ROOT="${GUARD_ROOT:-$HOME/v24-rust/src-79c540d}"
PILOT="${PILOT_PORT:-$HOME/WorkBuddy/2026-12-11-13-27-59/rust-port/port}"
TSX="${TSX:-$HOME/.local/lib/node_modules/tsx/dist/loader.mjs}"
MODE="${1:-full}"
fail=0

echo "== rust-gate 1/3：46 组护栏套件（仓库 tools/）=="
for t in test-file-guard.cjs test-hardline.cjs test-ssh-bridge.mjs test-builtin-skills.cjs; do
  if out=$(node "$ROOT/tools/$t" 2>&1); then
    echo "  ok   $t — $(echo "$out" | tail -1)"
  else
    echo "  FAIL $t"; echo "$out" | tail -8; fail=1
  fi
done

echo "== rust-gate 2/3：录制可信（map --check，仓库 engine/rust/）=="
if rust-anything map "$ROOT/engine" --check >/dev/null 2>&1; then
  echo "  ok   护栏 crate（hardline-rs / builtin-skills-rs / file-guard-rs）"
else
  echo "  FAIL 护栏 crate——原版自录制以来变了或录制不可信；跑 rust-anything map $ROOT/engine 看详情"; fail=1
fi
if [ -d "$PILOT" ]; then
  for d in public-egress-ip-rs git-bash-path-rs commands-rs; do
    if rust-anything map "$PILOT/$d" --check >/dev/null 2>&1; then
      echo "  ok   pilot $d"
    else
      echo "  FAIL pilot $d"; fail=1
    fi
  done
else
  echo "  skip pilot（$PILOT 不在——开发机的试点 crate 目录，PILOT_PORT 可指）"
fi

if [ "$MODE" != "--fast" ]; then
  echo "== rust-gate 3/3：打包链路守卫 =="
  if node "$ROOT/tools/test-build-engine-guard.cjs"; then :; else fail=1; fi
fi

if [ "$MODE" = "--pilot" ]; then
  echo "== rust-gate 4/4：全量 gate（仓库 hardline/file-guard + 3 试点；builtin-skills-rs stage 1 资产不进 gate）=="
  # env 前缀（A2）：file-guard.cjs/hardline.cjs 顶部有 rust-anything enable 块（生产重绑 Rust），
  # gate 的 held-out/bench 原版侧在 scratch copy 里会加载块 → Rust-vs-Rust 循环。UNIT_*=original
  # 让块跳过 → 原版侧 = 纯 JS → held-out 恢复 JS-vs-Rust 语义。试点 crate 无块，env 是 no-op。
  gateTargets=("$ROOT/engine/rust/hardline-rs" "$ROOT/engine/rust/file-guard-rs")
  if [ -d "$PILOT" ]; then
    gateTargets=("$PILOT/public-egress-ip-rs" "$PILOT/git-bash-path-rs" "$PILOT/commands-rs" "${gateTargets[@]}")
  fi
  for d in "${gateTargets[@]}"; do
    name=$(basename "$d")
    if RUST_ANYTHING_UNIT_HARDLINE=original RUST_ANYTHING_UNIT_FILE_GUARD=original \
       rust-anything gate "$d" --node-arg="--import=$TSX" >/dev/null 2>&1; then
      echo "  ok   gate $name"
    else
      echo "  FAIL gate $name — 跑 RUST_ANYTHING_UNIT_HARDLINE=original RUST_ANYTHING_UNIT_FILE_GUARD=original rust-anything gate $d --node-arg=--import=$TSX 看详情"; fail=1
    fi
  done
fi

if [ "$fail" = 0 ]; then echo "rust-gate：全过"; else echo "rust-gate：FAILED（gate 不过不出包）"; fi
exit $fail