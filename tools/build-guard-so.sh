#!/bin/bash
# build-guard-so.sh — QCode 护栏 Rust 交叉编译（v24 rust 化完善方案 §7.5 路线 A2）。
#
# 两个 crate（hardline-rs / file-guard-rs）→ aarch64-linux-android .so → strip →
# 改名 libzcode-guard-*.so（W^X：nativeLibraryDir 是 apk_data_file 可执行，照 libzcode-sshd-*.so
# 先例；aapt2 的 dlopen 先例见 EngineEnv.kt:91）→ android/prebuilts/jniLibs/arm64-v8a/ +
# SHA256SUMS.txt（与 fetch-termux-tools.py 同格式，按名排序插入）。
#
# 引擎侧解析（engine/rust/*/index.cjs，A2 已改成设备感知）：
#   ZCODE_NATIVE_DIR/libzcode-guard-*.so 优先（真机，EngineEnv.kt:86 注入）
#   → 回落 crate 目录的 <crate>.node（master 开发，rust-anything build 的产物）。
#   file-guard.cjs / hardline.cjs 顶部的 rust-anything enable 块负责把判定函数重绑进来；
#   .so 缺失/加载失败 → 块内 try/catch 回落 JS（kill switch：RUST_ANYTHING_UNIT_FILE_GUARD=original
#   / RUST_ANYTHING_UNIT_HARDLINE=original / RUST_ANYTHING_MODE=old）。
#
# 注意：`rust-anything build --profile android` 只认 JNI crate（Java/Kotlin），napi/TS-JS 被拒
# （12-15 实测）——所以这里是手动 cargo + NDK 五件套（~/.bashrc 的 ANDROID_* 只对交互 shell 生效）。
#
# 用法：
#   tools/build-guard-so.sh          两个 crate，API 30
#   tools/build-guard-so.sh 35       指定 API level（NDK 28.2 提供 android24-35 clang wrapper）
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd -P)"
API="${1:-30}"
NDK="${ANDROID_NDK_HOME:-$HOME/android-sdk/ndk/28.2.13676358}"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64"
[ -x "$TC/bin/aarch64-linux-android${API}-clang" ] || { echo "FAIL: NDK clang wrapper 缺（API $API，NDK $NDK）"; exit 1; }
export CC_aarch64_linux_android="$TC/bin/aarch64-linux-android${API}-clang"
export CXX_aarch64_linux_android="$TC/bin/aarch64-linux-android${API}-clang++"
export AR_aarch64_linux_android="$TC/bin/llvm-ar"
export RANLIB_aarch64_linux_android="$TC/bin/llvm-ranlib"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TC/bin/aarch64-linux-android${API}-clang"

JNI="$ROOT/android/prebuilts/jniLibs"
SUMS="$JNI/SHA256SUMS.txt"
mkdir -p "$JNI/arm64-v8a"

for pair in "hardline-rs:libhardline_rs.so:libzcode-guard-hardline.so" "file-guard-rs:libfile_guard_rs.so:libzcode-guard-file.so"; do
  IFS=: read -r crate so lib <<< "$pair"
  echo "== $crate → $lib（aarch64-linux-android$API）=="
  (cd "$ROOT/engine/rust/$crate" && cargo build --release --target aarch64-linux-android 2>&1 | tail -1)
  src="$ROOT/engine/rust/$crate/target/aarch64-linux-android/release/$so"
  [ -f "$src" ] || { echo "FAIL: $src 不存在"; exit 1; }
  "$TC/bin/llvm-strip" -o "$JNI/arm64-v8a/$lib" "$src"
  sha=$(sha256sum "$JNI/arm64-v8a/$lib" | cut -d' ' -f1)
  # SHA256SUMS.txt：删旧行 → 按名排序插入新行（sha256sum 两空格格式）
  grep -v "  $lib\$" "$SUMS" > "$SUMS.tmp" 2>/dev/null || true
  echo "$sha  $lib" >> "$SUMS.tmp"
  sort -k2 "$SUMS.tmp" -o "$SUMS"
  rm -f "$SUMS.tmp"
  size=$(stat -c%s "$JNI/arm64-v8a/$lib")
  echo "  ok $lib — $size B（strip 后），sha256 ${sha:0:16}…"
done
echo "build-guard-so：两个 .so 落位 jniLibs/arm64-v8a + SHA256SUMS 已更新"