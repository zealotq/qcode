#!/usr/bin/env python3
# 取 mihomo（Clash Meta 代理内核）的安卓 arm64 构建，放进 prebuilts/jniLibs/arm64-v8a/libmihomo.so。
#
# mihomo 是静态 Go 二进制（with_gvisor，无 NEEDED 动态库）——比 fetch-termux-tools.py 那套简单：
# 不用 ELF 依赖名手术、不用 RUNPATH→$ORIGIN、不用 LD_LIBRARY_PATH 兜底，只要 下载 gz → 解压 → 改名
# libmihomo.so → chmod +x → 记 sha256。改名 lib*.so 是为了 targetSdk≥29 的 W^X exec 约束
#（App 只允许执行 nativeLibraryDir 里的文件），EngineInstaller 按 termux-links.json 建 files/bin/mihomo
# 符号链接指向它（同 node/rg/bash/sshd 的规矩）。
#
#   python3 tools/fetch-mihomo.py                 下载 + 落盘 + 写 lock（已存在且 sha256 对得上就跳过）
#   python3 tools/fetch-mihomo.py --check         只核对现有 libmihomo.so 的 sha256 与 lock 一致（出包前校验）
#   python3 tools/fetch-mihomo.py --proxy URL     走代理下载（直连 GitHub 慢/被断时，如 http://127.0.0.1:7890）
#
# 源：MetaCubeX/mihomo release 的 mihomo-android-arm64-v8-<版本>.gz。版本钉死在下面 + lock 文件，
# 升级时改 VERSION 重跑、lock 跟着更新（sha256 对不上 build-engine 不出包，照 isogit bundle 的纪律）。
import gzip
import hashlib
import json
import shutil
import subprocess
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JNIBS = ROOT / "android" / "prebuilts" / "jniLibs" / "arm64-v8a"
LOCK = ROOT / "android" / "prebuilts" / "mihomo.lock.json"
OUT = JNIBS / "libmihomo.so"

VERSION = "v1.19.35"
ASSET = f"mihomo-android-arm64-v8-{VERSION}.gz"
URL = f"https://github.com/MetaCubeX/mihomo/releases/download/{VERSION}/{ASSET}"


def sha256_of(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def is_elf_arm64(path: Path) -> bool:
    with path.open("rb") as f:
        magic = f.read(20)
    # ELF 64-bit LSB ... e_machine @ offset 18 = 0xB7 (183 = AArch64)
    return magic[:4] == b"\x7fELF" and magic[4] == 2 and int.from_bytes(magic[18:20], "little") == 183


def download(url: str, dest: Path, proxy: str | None) -> None:
    # 一律走 curl：urllib 的 per-read timeout 在直连 GitHub 慢链路（~25KB/s）上会 read timed out，
    # curl 的 --retry + 长 -m 扛得住（直连和代理同一条命令，代理只多 -x）。
    cmd = ["curl", "-fL", "--retry", "6", "--retry-delay", "3", "-m", "1800", "-o", str(dest)]
    if proxy:
        cmd += ["-x", proxy]
    cmd.append(url)
    rc = subprocess.run(cmd).returncode
    if rc != 0:
        raise SystemExit(f"curl 下载失败（exit {rc}）：{url}")


def main() -> int:
    args = sys.argv[1:]
    check = "--check" in args
    proxy = None
    if "--proxy" in args:
        proxy = args[args.index("--proxy") + 1]

    lock_sha = None
    if LOCK.exists():
        try:
            lock_sha = json.loads(LOCK.read_text()).get("sha256")
        except Exception:
            lock_sha = None

    if check:
        if not OUT.exists():
            print(f"✗ {OUT} 不存在（先跑 fetch-mihomo）")
            return 1
        actual = sha256_of(OUT)
        if lock_sha and actual != lock_sha:
            print(f"✗ sha256 不符：lock {lock_sha[:16]}… 实际 {actual[:16]}…")
            return 1
        print(f"✓ libmihomo.so sha256 与 lock 一致（{actual[:16]}…，{VERSION}）")
        return 0

    if OUT.exists() and lock_sha:
        actual = sha256_of(OUT)
        if actual == lock_sha:
            print(f"✓ 已存在且 sha256 对得上，跳过（{VERSION}）")
            return 0

    JNIBS.mkdir(parents=True, exist_ok=True)
    gz = OUT.with_suffix(".so.gz.tmp")
    print(f"↓ 下载 {ASSET}（{VERSION}）{f' 经代理 {proxy}' if proxy else ''}")
    download(URL, gz, proxy)

    print("· 解压 gz → libmihomo.so")
    with gzip.open(gz, "rb") as src, OUT.open("wb") as dst:
        shutil.copyfileobj(src, dst)
    gz.unlink(missing_ok=True)
    OUT.chmod(0o755)

    if not is_elf_arm64(OUT):
        print(f"✗ 落盘的不是 ELF arm64（AArch64）：{OUT}")
        return 1

    digest = sha256_of(OUT)
    LOCK.write_text(json.dumps({
        "version": VERSION,
        "asset": ASSET,
        "url": URL,
        "sha256": digest,
        "bytes": OUT.stat().st_size,
        "out": "jniLibs/arm64-v8a/libmihomo.so",
    }, indent=2) + "\n")
    print(f"✓ {OUT.name} 落盘（ELF arm64，{OUT.stat().st_size / 1e6:.1f} MB，sha256 {digest[:16]}…）")
    print(f"✓ lock 写入 {LOCK.relative_to(ROOT)}")
    print("  下一步：termux-links.json 里要有 \"mihomo\": \"libmihomo.so\"（EngineInstaller 据此建 files/bin/mihomo 链接）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())