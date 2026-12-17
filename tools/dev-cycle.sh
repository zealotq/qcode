#!/bin/bash
# 开发循环（只在开发时用，产出的是调试包）：
#   重新打包引擎（不重新构建 ZCode）→ 编调试 APK → 装到 P26 → 启动 → 等引擎就绪并打印结果
# 用法：tools/dev-cycle.sh            全流程
#       tools/dev-cycle.sh --no-engine 跳过引擎打包（只改了安卓代码时）
#       tools/dev-cycle.sh --no-install 只编译，不装机
set -u
source "$(dirname "$0")/env.sh"
cd "$ZCODE_ROOT"
# 打进 APK 的 bash 必须是补丁版（见 tools/patch-bash.py），没打过就先打。
python3 -I tools/patch-bash.py || exit 1
# 自带的 esbuild 程序：对不上就不出包（见 tools/fetch-esbuild.mjs）。
node tools/fetch-esbuild.mjs --check || exit 1
# 护栏 Rust 交叉编译（A2）：hardline-rs/file-guard-rs → aarch64 .so → libzcode-guard-*.so（W^X）
# → prebuilts/jniLibs/arm64-v8a + SHA256SUMS。cargo 增量，没改 port 时 ~1-2s no-op。
# 必须在 build-engine 之前：engine-version.txt 的 guard-rust 标记读 .so 的 sha。
bash tools/build-guard-so.sh || exit 1
if [ "${1:-}" != "--no-engine" ] && [ "${1:-}" != "--no-install" ]; then
  node engine/build-engine.mjs --skip-build > engine/logs/build-engine.log 2>&1 || { tail -20 engine/logs/build-engine.log; exit 1; }
fi
# Rust 门禁（v24 rust 化完善方案阶段 1.4）：46 组护栏套件 + 录制可信（map --check）+ 打包链路守卫，
# 不过不出包。只改安卓代码时传 --fast 给 rust-gate.sh 可跳过打包守卫（把下一行改成 bash tools/rust-gate.sh --fast）。
bash tools/rust-gate.sh || exit 1
cd android
./gradlew :app:assembleDebug --console=plain > /tmp/tuya-zcode-gradle.log 2>&1 || {
  grep -E '^e: |What went wrong|error:' -A3 /tmp/tuya-zcode-gradle.log | head -40; exit 1; }
ls -la app/build/outputs/apk/debug/app-debug.apk | awk '{print "APK:", $5, "bytes"}'
[ "${1:-}" = "--no-install" ] && exit 0
P=../tools/device.sh
# 只连着一台真机时自动用它；两台都连着时默认 P26，要装到 Q25 就 ZCODE_DEVICE=q25
$P install -r app/build/outputs/apk/debug/app-debug.apk 2>&1 | tail -1
$P shell am force-stop com.qcode.zcode
$P logcat -c
$P shell am start -n com.qcode.zcode/.ui.MainActivity > /dev/null
for i in $(seq 1 40); do
  if $P shell run-as com.qcode.zcode cat files/run/engine-status.json 2>/dev/null | grep -q '"port"'; then
    echo "引擎就绪，用时约 $((i*2)) 秒"; break
  fi
  if $P logcat -d 2>/dev/null | grep -qE 'node exited with'; then echo "引擎已退出"; break; fi
  sleep 2
done
$P logcat -d -v brief 2>/dev/null | grep -E 'EngineService|EngineController|zcode-p26:engine|FATAL|AndroidRuntime' | tail -12
echo "--- engine.log 末尾 ---"
$P shell run-as com.qcode.zcode tail -n 15 files/logs/engine.log 2>&1
