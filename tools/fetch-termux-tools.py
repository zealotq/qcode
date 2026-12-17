#!/usr/bin/env python3
# 把 Termux 的命令行组件打进 APK（方案 B：全量基础环境），放进 android/prebuilts/：
#
#   android/prebuilts/jniLibs/arm64-v8a/   每个命令一个 libzcode-<命令>.so（multi-call 主程序 + 依赖链里的库）
#   android/prebuilts/termux-tools/termux.lock.json   用到的 Termux 包：版本、下载地址、校验值
#   android/prebuilts/termux-tools/termux-links.json  命令名 → lib*.so 的映射（EngineInstaller 据此在 files/bin 建链接）
#   android/prebuilts/termux-tools/SOURCES.txt        每个文件从哪来、什么版本
#
#   python3 -I tools/fetch-termux-tools.py               按锁文件里记下的版本生成（日常用这个）
#   python3 -I tools/fetch-termux-tools.py --update-lock 先按软件源现在的版本重写锁文件，再生成
#
# 为什么要这么麻烦（三条铁律，见 docs/02）：
#   - 铁律 1：App 不能执行自己数据目录里的程序，只能执行 nativeLibraryDir 和系统目录里的。
#     所以每个要执行的命令都以 lib*.so 的名字打进 jniLibs，安装后落在 nativeLibraryDir，
#     运行时在 files/bin 里建普通名字的链接指过去（EngineInstaller.linkTools 做）。
#   - 铁律 2：musl 静态链接的程序会调 faccessat2（439 号系统调用）被系统杀掉。Termux 的包是
#     动态链接的（bionic libc），不撞这一条；但每个命令仍要在真机 App 进程里实测（diag.flag 探针）。
#   - 铁律 3：不要 BusyBox。Termux 的 coreutils 是 multi-call 二进制（ls、cat 等都是指向
#     coreutils 的符号链接），不是 BusyBox。
#
# 命名规则：
#   - 命令 → libzcode-<命令>.so（如 ls → libzcode-ls.so，内容是 coreutils 主程序的副本）。
#     前缀 zcode- 避免和 aapt2 依赖链里的库（libgmp.so、libiconv.so 等）撞名。
#   - 依赖链里的库 → 原名（libandroid-support.so、libgmp.so 等），和 aapt2 的先例一致。
#   - 和系统库同名的（libz.so、libexpat.so 等）不带：带上了会顶替系统的那个。
#   - 和 aapt2 依赖链重名的库（libgmp.so 等）：内容相同就跳过，不同就报错（先 --update-lock 对齐版本）。
#
# 需要：python3。下载的包缓存在 ~/.zcode-p26/termux-tools-cache/，不放进仓库。
import argparse
import gzip
import hashlib
import io
import json
import os
import re
import struct
import sys
import shutil
import tarfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PREBUILT = ROOT / "android" / "prebuilts"
JNIBS = PREBUILT / "jniLibs" / "arm64-v8a"
TOOLS = PREBUILT / "termux-tools"
LOCK = TOOLS / "termux.lock.json"
LINKS = TOOLS / "termux-links.json"
SOURCES = TOOLS / "SOURCES.txt"
# EngineInstaller 在 files/bin 建命令链接时读这份（打进 APK 的 assets）。
ASSETS_LINKS = ROOT / "android" / "app" / "src" / "main" / "assets" / "termux-links.json"
# sshd 的资源（sshd-session/sshd-auth/sftp-server/ssh-keysign/sshd_config/moduli）：sshd 启动时要找它们。
# 2026-12-07 阶段 1 重构：四个 libexec ELF 从 engine/ssh/libexec/（app_data_file，Android 10+ W^X 拒 exec，
# Gentoo #941234 同款）挪进 jniLibs（nativeLibraryDir，apk_data_file 标签，可执行），改名 libzcode-*。
# ssh-bridge.mjs 起 sshd 时用 SshdSessionPath/SshdAuthPath 指到 nativeLibraryDir 里的 libzcode-*.so。
# sshd_config/moduli 是配置和数据文件（不需要执行），留在 engine/ssh/，build-engine.mjs stage 进 engine.zip。
SSH_DIR = ROOT / "engine" / "ssh"
MIRROR = "https://mirrors.ustc.edu.cn/termux/apt/termux-main/"
CACHE = Path.home() / ".zcode-p26" / "termux-tools-cache"

# sshd 的 libexec ELF → jniLibs（libzcode-* 改名，W^X 合规）。
# sshd-session/sshd-auth 是 OpenSSH 9.8+ 的会话拆分；sftp-server 在 openssh-sftp-server 包里；
# ssh-keysign 是 hostbased 认证的辅助。输出路径相对 jniLibs/arm64-v8a/。
SSH_RES = [
    ("openssh", "/libexec/sshd-session", "libzcode-sshd-session.so"),
    ("openssh", "/libexec/sshd-auth", "libzcode-sshd-auth.so"),
    ("openssh", "/libexec/ssh-keysign", "libzcode-ssh-keysign.so"),
    ("openssh-sftp-server", "/libexec/sftp-server", "libzcode-sftp-server.so"),
]
# sshd 的配置和数据文件 → engine/ssh/（不需要执行）。
SSH_CFG = [
    ("openssh", "/etc/ssh/sshd_config", "etc/ssh/sshd_config"),
    ("openssh", "/etc/ssh/moduli", "etc/ssh/moduli"),
]
# termux-auth 的库进 jniLibs（sshd-session 依赖 libtermux-auth.so）。
SSH_LIBS = [("termux-auth", "/lib/libtermux-auth.so", "libtermux-auth.so")]

# 方案 B：全量基础环境。命令清单（multi-call 的每个命令名都在这）+ 依赖库包。
# 注意：bash 不列（App 已自带 libbash.so）；ripgrep 不列（已自带 librg.so）；
# xz / iputils 在 termux-main 源里没有，跳过。
COMMANDS = [
    # 文件与文本
    "coreutils", "findutils", "grep", "sed", "gawk", "tar", "gzip", "bzip2", "zstd",
    "diffutils", "patch", "which", "file", "less", "nano", "dos2unix", "iconv",
    # 网络与下载
    "curl", "wget", "openssh", "openssh-sftp-server", "socat", "net-tools", "iproute2",
    # 开发
    "git", "make", "unzip", "zip",
    # Android 平台工具（adb、fastboot 和 bootimg/lp 工具；用户 2026-12-07 要求集成 adb）
    "android-tools",
    # 进程与系统
    "procps", "tree", "htop", "ncdu", "fd", "jq", "tmux", "strace", "lsof", "psmisc",
    # shell（dash/mksh 作为 bash 的补充；bash 本身不列）
    "dash", "mksh",
]

# 依赖名 →（打进包里的文件名，要不要带）。系统自带的库不带。
# 带版本号的库名（libcrypto.so.3、libzstd.so.1 这类）要改名成不带版本号的：Android 的 jniLibs 打包
# 只认 lib*.so 结尾的文件，libcrypto.so.3 这种以 .so.3 结尾的会被 Gradle 跳过（2026-12-07 装机时查明：
# APK 里只有 Chaquopy 的 libcrypto_chaquopy.so，Termux openssl 的 libcrypto.so.3 没进去）。
# 改名后所有依赖它的文件的 NEEDED 里也原地改掉（NEEDED_RENAMES——由 RENAME 派生 旧≠新，新名字不长于旧名字，补 \0）。
RENAME = {
    "libc++_shared.so": "libzcxx.so",
    "libexpat.so.1": "libexpat.so",
    "libz.so.1": "libz.so",
    "libcrypto.so.3": "libcrypto.so",
    "libssl.so.3": "libssl.so",
    "libzstd.so.1": "libzstd.so",
    "liblzma.so.5": "liblzma.so",
    "libbz2.so.1": "libbz2.so",
    "libidn2.so.0": "libidn2.so",
    "libunistring.so.5": "libunistring.so",
    "libnghttp2.so.14": "libnghttp2.so",
    "libnghttp3.so.8": "libnghttp3.so",
    "libngtcp2.so.16": "libngtcp2.so",
    "libssh2.so.1": "libssh2.so",
    "libedit.so.0": "libedit.so",
    "libldns.so.3": "libldns.so",
    "libkrb5.so.3": "libkrb5.so",
    "libk5crypto.so.3": "libk5crypto.so",
    "libgssapi_krb5.so.2": "libgssapi_krb5.so",
    "libkrb5support.so.0": "libkrb5support.so",
    "libtirpc.so.3": "libtirpc.so",
    "libresolv_wrapper.so": "libresolv_wrapper.so",
    "libonig.so.6": "libonig.so",
    "libpcre2-8.so.0": "libpcre2-8.so",
    "libmagic.so.1": "libmagic.so",
    "libacl.so.1": "libacl.so",
    "libuuid.so.1": "libuuid.so",
    "libproc2.so.0": "libproc2.so",
    "libevent_core-2.1.so.7": "libevent_core.so",
    "libmpfr.so.6": "libmpfr.so",
    "libgmp.so.10": "libgmp.so",
    "libiconv.so.2": "libiconv.so",
    "libandroid-support.so": "libandroid-support.so",
    "libandroid-glob.so": "libandroid-glob.so",
    "libandroid-selinux.so": "libandroid-selinux.so",
    "libandroid-posix-semaphore.so": "libandroid-posix-semaphore.so",
    "libtermux-auth.so": "libtermux-auth.so",
    "libargp.so": "libargp.so",
}
SYSTEM_LIBS = {"libc.so", "libm.so", "libdl.so", "liblog.so", "libz.so", "libandroid_support.so"}
# 带版本号的库名（libfoo.so.N[.M]）——4.5 步给 outputs 改名的规则。
VERSIONED = re.compile(r"^(lib.+)\.so\.\d+(\.\d+)*$")
# 原地改写依赖名：(旧, 新) 收集表，patch_needed 消费。规则驱动（2026-12-11 r7 缺口 12，取代 31 条手写 PATCHES）：
# - 初值 = RENAME 里 旧≠新 的条目（与输出改名同源，就地派生——RENAME 是唯一事实源，不再单独维护一份清单）；
# - 4.5 步把 RENAME 没覆盖、运行序扫出来的带版本号库名 append 进来（如 libncursesw.so.6）。
# 新名字必须不长于旧名字；patch_needed 补 \0 保长（原地改写，不重排字符串表）。
NEEDED_RENAMES = {old: new for old, new in RENAME.items() if old != new}


def sha256(data):
    return hashlib.sha256(data).hexdigest()


# ── Termux 软件源 ────────────────────────────────────────────────────────────

def fetch(url):
    with urllib.request.urlopen(url, timeout=60) as response:
        return response.read()


def read_index():
    """软件源的索引：包名 → { version, filename, sha256, depends }。"""
    CACHE.mkdir(parents=True, exist_ok=True)
    cached = CACHE / "Packages.gz"
    if not cached.exists() or "--update-lock" in sys.argv:
        cached.write_bytes(fetch(MIRROR + "dists/stable/main/binary-aarch64/Packages.gz"))
    text = gzip.decompress(cached.read_bytes()).decode("utf-8", "replace")
    index = {}
    for block in text.split("\n\n"):
        if not block.startswith("Package: "):
            continue
        fields = {}
        key = None
        for line in block.split("\n"):
            if line.startswith(" ") and key:
                fields[key] += "\n" + line
            elif ": " in line:
                key, value = line.split(": ", 1)
                fields[key] = value
        if "Package" in fields:
            index[fields["Package"]] = fields
    return index


def dependencies(entry):
    out = []
    for item in entry.get("Depends", "").split(","):
        item = item.strip()
        if item:
            out.append(item.split("|")[0].strip().split(" ")[0])
    return out


def write_lock(index):
    """记下命令清单（连同整条依赖链）的版本、下载地址、校验值。"""
    lock, todo = {}, list(COMMANDS)
    while todo:
        name = todo.pop()
        if name in lock or name in SYSTEM_LIBS:
            continue
        entry = index.get(name)
        if entry is None:
            sys.exit(f"软件源里没有 {name}")
        lock[name] = {"version": entry["Version"], "filename": entry["Filename"], "sha256": entry.get("SHA256", "")}
        todo.extend(dependencies(entry))
    LOCK.parent.mkdir(parents=True, exist_ok=True)
    LOCK.write_text(json.dumps(dict(sorted(lock.items())), indent=2, ensure_ascii=False) + "\n")
    print(f"锁文件已更新：{LOCK.relative_to(ROOT)}（{len(lock)} 个包）")
    return lock


def load_deb(name, info):
    """下载（有缓存就不下）、核对校验值、解包，返回 (files, symlinks)。

    files：路径 → 字节（只含普通文件）。
    symlinks：路径 → 目标（包内相对路径，已归一化）。multi-call 的每个命令名都是指向主程序的符号链接。
    """
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / Path(info["filename"]).name
    if not path.exists():
        print(f"下载 {name} {info['version']}")
        path.write_bytes(fetch(MIRROR + info["filename"]))
    data = path.read_bytes()
    if info["sha256"] and sha256(data) != info["sha256"]:
        sys.exit(f"{path.name} 的校验值和锁文件对不上")
    # .deb 是 ar 归档，里面有一个 data.tar.*
    assert data[:8] == b"!<arch>\n", path
    offset, files, symlinks = 8, {}, {}
    while offset + 60 <= len(data):
        header = data[offset:offset + 60]
        size = int(header[48:58].strip())
        body = data[offset + 60:offset + 60 + size]
        name_in = header[:16].decode().strip().rstrip("/")
        offset += 60 + size + (size % 2)
        if name_in.startswith("data.tar"):
            with tarfile.open(fileobj=io.BytesIO(body), mode="r:*") as tar:
                members = tar.getmembers()
                for member in members:
                    if member.isfile():
                        files["/" + member.name.split("/usr/", 1)[-1]] = tar.extractfile(member).read()
                # 符号链接：记下「链接路径 → 目标路径」（都归一化成 /usr/ 后的形式）。
                for member in members:
                    if member.issym() or member.islnk():
                        here = member.name.lstrip("./")
                        target = member.linkname.lstrip("/") if member.linkname.startswith("/") else os.path.normpath(os.path.join(os.path.dirname(here), member.linkname))
                        if "/usr/" in target:
                            symlinks["/" + here.split("/usr/", 1)[-1]] = "/" + target.split("/usr/", 1)[-1]
    return files, symlinks


# ── ELF：读依赖名、改依赖名 ──────────────────────────────────────────────────

def needed_libraries(data):
    """ELF64 小端程序或库的 DT_NEEDED 列表（按 .dynamic 段）。"""
    if data[:4] != b"\x7fELF" or data[4] != 2 or data[5] != 1:
        sys.exit("不是 64 位小端的 ELF")
    shoff = struct.unpack_from("<Q", data, 0x28)[0]
    shentsize, shnum = struct.unpack_from("<HH", data, 0x3A)
    sections = [struct.unpack_from("<IIQQQQIIQQ", data, shoff + i * shentsize) for i in range(shnum)]
    dynamic = next(s for s in sections if s[1] == 6)  # SHT_DYNAMIC
    strtab = sections[dynamic[6]]  # sh_link
    strings = data[strtab[4]:strtab[4] + strtab[5]]
    needed = []
    for pos in range(dynamic[4], dynamic[4] + dynamic[5], 16):
        tag, value = struct.unpack_from("<qQ", data, pos)
        if tag == 0:
            break
        if tag == 1:  # DT_NEEDED
            needed.append(strings[value:strings.index(b"\0", value)].decode())
    return needed


def patch_needed(data):
    """NEEDED / SONAME 里的依赖名原地改写（规则驱动，消费 NEEDED_RENAMES 收集表）。
    libc++_shared.so → libzcxx.so 没有版本后缀，但它在 RENAME 里（旧≠新），派生时已收进收集表。
    """
    changed = []
    for old, new in NEEDED_RENAMES.items():
        needle, count = old.encode() + b"\0", 0
        count = data.count(needle)
        if count:
            data = data.replace(needle, new.encode() + b"\0" * (len(old) - len(new) + 1))
            changed.append(f"{old}→{new}×{count}")
    return data, changed


def patch_runpath(data):
    """把 DT_RUNPATH / DT_RPATH 原地改写成 `$ORIGIN`（新串更短，补 \0，文件大小和布局都不变）。

    Termux 的程序写的是 RUNPATH = /data/data/com.termux/files/usr/lib（35 字节），我们这儿没有这个路径，
    动态链接器找不到 NEEDED 库——靠 sshd_config 的 SetEnv LD_LIBRARY_PATH / files/bin 的 shell 函数兜底。
    改成 `$ORIGIN`（7 字节）后，链接器把它展开成「加载对象 realpath 所在目录」（= nativeLibraryDir，
    files/bin 里的命令是指向 libzcode-*.so 的符号链接），于是和 node 一样在自己那个目录里找库——
    裸符号链接就能跑、脚本里也能直接用，SetEnv 从承重墙降级成保险丝（r8 缺口 5 的根因修复）。
    """
    if data[:4] != b"\x7fELF" or data[4] != 2 or data[5] != 1:
        return data, []
    shoff = struct.unpack_from("<Q", data, 0x28)[0]
    shentsize, shnum = struct.unpack_from("<HH", data, 0x3A)
    sections = [struct.unpack_from("<IIQQQQIIQQ", data, shoff + i * shentsize) for i in range(shnum)]
    dynamic = next((s for s in sections if s[1] == 6), None)
    if dynamic is None:
        return data, []
    strtab = sections[dynamic[6]]
    strings = data[strtab[4]:strtab[4] + strtab[5]]
    origin = b"$ORIGIN"
    buffer = bytearray(data)
    changed = []
    for pos in range(dynamic[4], dynamic[4] + dynamic[5], 16):
        tag, value = struct.unpack_from("<qQ", data, pos)
        if tag == 0:
            break
        if tag not in (15, 29):  # DT_RPATH / DT_RUNPATH
            continue
        end = strings.index(b"\0", value)
        old = strings[value:end]
        if old == origin:
            continue
        if len(origin) > len(old):
            sys.exit(f"RUNPATH 太短，放不下 $ORIGIN：{old!r}")
        start = strtab[4] + value
        buffer[start:start + len(origin)] = origin
        buffer[start + len(origin):start + len(old)] = b"\0" * (len(old) - len(origin))
        changed.append(f"RUNPATH {old.decode(errors='replace')}→$ORIGIN")
    return bytes(buffer), changed


def patch_elf(data):
    """jniLibs 产物的完整 ELF 手术：依赖名改写（NEEDED/SONAME，patch_needed）+ RUNPATH→$ORIGIN（patch_runpath）。
    注意：第 4 步的 aapt2 重名对比只用 patch_needed——aapt2 那份文件没做 RUNPATH 手术，用 patch_runpath
    对比会误报差异（且 sshd-session 的两条 RUNPATH 会在这里并成一条 $ORIGIN）。
    """
    data, changed = patch_needed(data)
    data, rp_changed = patch_runpath(data)
    return data, changed + rp_changed


# sshd-session 的三条 Termux 前缀路径 → QCode 数据目录（docs/06 九.6 ⑧ 的「太 intricate 不划算脚本化」
# 半边——2026-12-12 N5 真机 agent 找到根因后脚本化）。.deb 编译时写死三条 com.termux 路径，sshd 的
# shell 检查拿它当登录 shell——指到旧 app 目录就不存在 → "not allowed because shell … does not exist"。
# 先长后短：bash 在 bin 前面，避免 /usr/bin 先吃掉 /usr/bin/bash 的前缀。
SSHD_SESSION_PATHS = [
    (b"/data/data/com.termux/files/home", b"/data/data/com.qcode.zcode/files/home"),
    (b"/data/data/com.termux/files/usr/bin/bash", b"/data/data/com.qcode.zcode/files/b"),
    (b"/data/data/com.termux/files/usr/bin", b"/data/data/com.qcode.zcode/files/bin"),
]


def patch_paths(data):
    """sshd-session 的三条路径串原地改写（文件大小和布局不变）。
    HOME +5 字节装不进原槽——牺牲紧邻其后的格式串 key %d: %s %s（14 字节）→ %s %s（6 字节）+ NUL 补长，
    腾出 8 字节。bin +1 溢出吃进邻接串首字节（subsystem → ystem，日志格式串，无碍）。shell -6 缩回填 NUL。
    其余 ~17 条 usr/... fallback 不 patch（HOME/PATH env + -f/-o 标志覆盖，SetEnv 是保险丝）。
    """
    buf = bytearray(data)
    changed = []
    # 1. 牺牲邻接格式串（HOME 路径 +5 装不进原槽）。
    fmt_old = b"key %d: %s %s\x00"
    fmt_new = b"%s %s\x00" + b"\x00" * (len(fmt_old) - len(b"%s %s\x00"))
    fmt_idx = buf.find(fmt_old)
    if fmt_idx != -1:
        buf[fmt_idx:fmt_idx + len(fmt_old)] = fmt_new
        changed.append("key %d: %s %s→%s")
    # 2. 三条路径原地改写。
    for old, new in SSHD_SESSION_PATHS:
        idx = buf.find(old + b"\x00")
        if idx == -1:
            continue
        end = buf.index(b"\x00", idx)
        slot_len = end - idx
        n = len(new)
        buf[idx:idx + n] = new
        for j in range(idx + n, end):
            buf[j] = 0
        changed.append(f"{old.decode()}→{new.decode()}")
    return bytes(buf), changed


def customize_sshd_config(data):
    """openssh 包默认 sshd_config 之上的 QCode 定制（build_ssh_resources 写盘后打，重跑可复现）：
    - AuthorizedKeysFile 绝对路径：包默认 `.ssh/authorized_keys` 相对登录用户的 home 解析，而 Bionic
      合成的 pw_dir="/data"（app_id_to_passwd）会把它指到 /data/.ssh——改指 App 目录下的
      files/home/.ssh/authorized_keys（和 ssh-bridge 设的 HOME 双保险）。
    - StrictModes no：单 uid 安卓，/data/data 挑不出 700/600；safe_path walk 被 Bionic 的 pw_dir="/data"
      截短到只查 app 目录 + /data/data + /data（r8 缺口 6——真翻 yes 要核 /data/data 的 mode，收口在
      ssh-bridge 的启动期 chmod）。
    - SetEnv 尾注：说明 LD_LIBRARY_PATH/PATH 为什么不写死在这里（nativeLibraryDir 每次覆盖安装变，
      ssh-bridge 运行时生成 files/run/sshd_config 时追加）。
    """
    text = data.decode()
    text = text.replace(
        "AuthorizedKeysFile\t.ssh/authorized_keys",
        "AuthorizedKeysFile\t/data/data/com.qcode.zcode/files/home/.ssh/authorized_keys\nStrictModes\tno",
    )
    if not text.endswith("\n"):
        text += "\n"
    return (
        text
        + "# SetEnv LD_LIBRARY_PATH / PATH 不在这里写死：nativeLibraryDir 每次覆盖安装变，\n"
        + "# 由 ssh-bridge.mjs 运行时生成 files/run/sshd_config 时追加（见 ssh-bridge.mjs 的阶段 2 注释）。\n"
        + "# 这里写死旧路径会和运行时追加的那组重复（sshd 取最后一组，旧的冗余）。\n"
    ).encode()


# ── 生成 ─────────────────────────────────────────────────────────────────────

def build(lock):
    """命令 → libzcode-<命令>.so（multi-call 主程序只存一份，命令链接指向它）；依赖链里的库 → 原名。

    返回 (outputs, origin, links)。links：命令名 → lib*.so（EngineInstaller 据此在 files/bin 建链接）。
    """
    JNIBS.mkdir(parents=True, exist_ok=True)
    # 清掉上一次生成留下的文件（libzcode-* 和依赖链里的库），免得和 aapt2 依赖链的重名检查打架。
    # aapt2 依赖链里的库（libaapt2.so、libabsl_*、libbash.so、libnode.so 等）由 fetch-build-tools.py 管，
    # 这里只清 libzcode-* 和「本次依赖链会重新生成的库」。最稳妥：清掉所有非 aapt2 链的 .so。
    # aapt2 链的判定：fetch-build-tools.py 的 build_aapt2 生成的那批（libaapt2/libabsl_*/libzcxx/libexpat/libfmt/libpng16/libprotobuf/libutf8_validity/libz）
    # 加上 App 自带的（libbash/libnode/librg/libdshnode/libdshengine/libc++_shared/libesbuild）。
    AAPT2_KEEP = {"libaapt2.so", "libzcxx.so", "libexpat.so", "libfmt.so", "libpng16.so", "libprotobuf.so", "libutf8_validity.so", "libz.so",
                  "libbash.so", "libnode.so", "librg.so", "libdshnode.so", "libdshengine.so", "libc++_shared.so", "libesbuild.so"}
    # 清掉上次生成留下的文件（libzcode-* 和依赖链里的库，含带版本号的 *.so.N），免得和 aapt2 依赖链的重名检查打架。
    # aapt2 依赖链里的库（libaapt2.so、libabsl_*、libbash.so、libnode.so 等）由 fetch-build-tools.py 管，
    # 这里只清 libzcode-* 和「本次依赖链会重新生成的库」。最稳妥：清掉所有非 aapt2 链的 .so（含 *.so.N）。
    for stale in list(JNIBS.glob("*.so")) + list(JNIBS.glob("*.so.*")):
        if stale.name.startswith("libabsl_") or stale.name in AAPT2_KEEP:
            continue
        stale.unlink()

    packages = {}
    for name, info in lock.items():
        packages[name] = load_deb(name, info)

    def provider(lib):
        for name, (files, symlinks) in packages.items():
            if "/lib/" + lib in files:
                return name, files["/lib/" + lib]
            # 符号链接（libncursesw.so.6 → libncursesw.so.6.5）：解析到真实文件。
            if "/lib/" + lib in symlinks:
                target = symlinks["/lib/" + lib]
                seen = set()
                while target in symlinks and target not in seen:
                    seen.add(target)
                    target = symlinks[target]
                if target in files:
                    return name, files[target]
        return None, None

    outputs, origin, links = {}, {}, {}

    # 1. 命令：每个包里的 /bin/* ELF 程序 → libzcode-<命令>.so。
    #    multi-call 的符号链接（ls → coreutils）解析到主程序：主程序只存一份（libzcode-<主程序>.so），
    #    命令链接指向它。只认 ELF：有些包里有 shell 脚本（bzgrep、zcat、curl-config 这类），跳过。
    for name in COMMANDS:
        entry = packages.get(name)
        if entry is None:
            continue
        files, symlinks = entry
        # 普通文件里的 ELF 程序（主程序本身）。
        for path, data in files.items():
            if not path.startswith("/bin/"):
                continue
            cmd = path[len("/bin/"):]
            if not cmd or cmd.startswith("."):
                continue
            if data[:4] != b"\x7fELF":
                continue  # shell 脚本，不是 ELF 程序
            real = path
            seen = set()
            while real in symlinks and real not in seen:
                seen.add(real)
                real = symlinks[real]
            main_cmd = real[len("/bin/"):]
            main_lib = f"libzcode-{main_cmd}.so"
            if main_lib not in outputs:
                outputs[main_lib], origin[main_lib] = data, name
            links[cmd] = main_lib
        # 符号链接里的命令（ls → coreutils 这类 multi-call 命令名）。
        for path, target in symlinks.items():
            if not path.startswith("/bin/"):
                continue
            cmd = path[len("/bin/"):]
            if not cmd or cmd.startswith("."):
                continue
            # 解析到主程序。
            real = path
            seen = set()
            while real in symlinks and real not in seen:
                seen.add(real)
                real = symlinks[real]
            if not real.startswith("/bin/"):
                continue
            main_cmd = real[len("/bin/"):]
            main_lib = f"libzcode-{main_cmd}.so"
            if main_lib not in outputs:
                # 主程序还没见过：从 files 里找。
                if real in files and files[real][:4] == b"\x7fELF":
                    outputs[main_lib], origin[main_lib] = files[real], name
                else:
                    continue
            links[cmd] = main_lib

    # 2. 依赖链：从每个命令的 DT_NEEDED 一级一级追，库 → 原名
    pending = []
    for out_name in list(outputs):
        pending.extend(needed_libraries(outputs[out_name]))
    while pending:
        lib = pending.pop()
        if lib in SYSTEM_LIBS:
            continue
        out_name = RENAME.get(lib, lib)
        if out_name in outputs:
            continue
        package, data = provider(lib)
        if data is None:
            sys.exit(f"依赖 {lib}，锁文件里的包都不带它（先 --update-lock）")
        outputs[out_name], origin[out_name] = data, package
        pending.extend(needed_libraries(data))

    # 3. 和系统库同名的不能带（会顶替系统的）
    for out_name in [name for name in outputs if name in SYSTEM_LIBS]:
        del outputs[out_name]
        links.pop(out_name.removeprefix("lib").removesuffix(".so"), None)

    # 4. 和 aapt2 依赖链重名的库：内容相同跳过，不同报错。
    #    aapt2 链的库由 fetch-build-tools.py 生成（libaapt2/libabsl_*/libzcxx/libexpat/libfmt/libpng16/libprotobuf/libutf8_validity/libz），
    #    加上 App 自带的（libbash/libnode/librg/libdshnode/libdshengine/libc++_shared/libesbuild）。
    #    只对比这批：本次依赖链生成的库（libdw/libelf/libcurl 等）不在 aapt2 链里，不算冲突。
    #    注意：libzcxx.so 是 aapt2 链里 libc++_shared.so 改名 + 依赖名原地改写后的产物，
    #    对比时要先把本次的 libc++_shared.so 也 patch 一遍再比（否则原始名和改名后的内容当然不同）。
    AAPT2_CHAIN = {"libaapt2.so", "libzcxx.so", "libexpat.so", "libfmt.so", "libpng16.so", "libprotobuf.so", "libutf8_validity.so", "libz.so",
                   "libbash.so", "libnode.so", "librg.so", "libdshnode.so", "libdshengine.so", "libc++_shared.so", "libesbuild.so"}
    for out_name in list(outputs):
        if out_name.startswith("libzcode-"):
            continue
        if out_name not in AAPT2_CHAIN and not out_name.startswith("libabsl_"):
            continue  # 不是 aapt2 链里的库，不检查
        target = JNIBS / out_name
        if target.exists():
            existing = target.read_bytes()
            candidate, _ = patch_needed(outputs[out_name])
            if existing == candidate:
                del outputs[out_name]  # 内容相同（patch 后），aapt2 那份已经在
            else:
                sys.exit(f"{out_name} 和 aapt2 依赖链里的重名但内容不同（先 --update-lock 对齐版本）")

    # 4.5 带版本号的库名自动改名：Android 的 jniLibs 打包只认 lib*.so 结尾的文件，
    #     libcrypto.so.3、libncursesw.so.6 这种以 .so.N 结尾的会被 Gradle 跳过（2026-12-07 装机时查明）。
    #     扫描 outputs 里所有带版本号的库名（非 libzcode-*），改名成不带版本号的，并把 (旧, 新) 收进 NEEDED_RENAMES，
    #     这样第 5 步 patch_needed 会把所有文件 NEEDED 里的旧名字原地改成新名字。
    for out_name in list(outputs):
        if out_name.startswith("libzcode-"):
            continue
        m = VERSIONED.match(out_name)
        if not m:
            continue
        base = m.group(1) + ".so"  # libcrypto.so.3 → libcrypto.so
        if base in outputs:
            # 无版本号的已经在（比如 openssl 包里同时有 libcrypto.so 和 libcrypto.so.3）：内容相同就删带版本号的。
            if outputs[base] == outputs[out_name]:
                del outputs[out_name]
            else:
                sys.exit(f"{out_name} 和 {base} 重名但内容不同")
            continue
        outputs[base] = outputs.pop(out_name)
        origin[base] = origin.pop(out_name)
        NEEDED_RENAMES[out_name] = base
        print(f"  自动改名：{out_name} → {base}")

    # 5. 写文件
    total = 0
    for out_name in sorted(outputs):
        data, changed = patch_elf(outputs[out_name])
        target = JNIBS / out_name
        target.write_bytes(data)
        os.chmod(target, 0o755)
        total += len(data)
        print(f"  {out_name:40s} {len(data) // 1024:6d} KB  来自 {origin[out_name]}  {' '.join(changed)}")

    # 6. 检查：剩下的依赖要么在同目录里，要么是系统自带的
    for out_name in outputs:
        for lib in needed_libraries((JNIBS / out_name).read_bytes()):
            if lib not in SYSTEM_LIBS and not (JNIBS / lib).exists():
                sys.exit(f"{out_name} 依赖 {lib}，但包里没有它")

    # 7. 链接映射
    LINKS.parent.mkdir(parents=True, exist_ok=True)
    LINKS.write_text(json.dumps(dict(sorted(links.items())), indent=2, ensure_ascii=False) + "\n")
    # 同一份放进 APK 的 assets（EngineInstaller 据此在 files/bin 建命令链接）。
    ASSETS_LINKS.parent.mkdir(parents=True, exist_ok=True)
    ASSETS_LINKS.write_text(json.dumps(dict(sorted(links.items())), indent=2, ensure_ascii=False) + "\n")
    print(f"  共 {len(outputs)} 个文件，{total / 1e6:.1f} MB；{len(links)} 个命令链接")
    return outputs, origin, links


def refresh_jni_manifest():
    lines = [f"{sha256(p.read_bytes())}  {p.name}" for p in sorted(JNIBS.glob("*.so"))]
    (JNIBS.parent / "SHA256SUMS.txt").write_text("\n".join(lines) + "\n")


def build_ssh_resources(lock):
    """sshd 的资源：四个 libexec ELF → jniLibs（libzcode-* 改名，W^X 合规）；
    sshd_config/moduli → engine/ssh/（配置和数据文件）；libtermux-auth.so → jniLibs。

    2026-12-07 阶段 1 重构：libexec ELF 原来在 engine/ssh/libexec/（app_data_file，Android 10+ W^X 拒 exec），
    挪进 jniLibs（nativeLibraryDir，apk_data_file 标签，可执行）。sshd 启动时用 SshdSessionPath/SshdAuthPath
    指到 nativeLibraryDir 里的 libzcode-*.so（ssh-bridge.mjs 拼路径）。
    """
    packages = {}
    for name, info in lock.items():
        packages[name] = load_deb(name, info)

    # 1. sshd 的 libexec ELF → jniLibs（libzcode-* 改名，W^X 合规）。
    for package, src, dst in SSH_RES:
        entry = packages.get(package)
        if entry is None:
            print(f"  警告：{package} 不在锁文件里，跳过 {src}")
            continue
        files, _ = entry
        data = files.get(src)
        if data is None:
            print(f"  警告：{package} 里没有 {src}")
            continue
        # ELF 的 NEEDED 里写的是带版本号的库名（libcrypto.so.3 等），jniLibs 里被 build 的 4.5 步
        # 改名成了无版本号的（libcrypto.so）。patch_needed 把 NEEDED 里的旧名字原地改成新名字。
        if data[:4] == b"\x7fELF":
            data, changed = patch_elf(data)
            if changed:
                print(f"  patch：{dst} {' '.join(changed)}")
            # sshd-session 的路径串手术（docs/06 九.6 ⑧ 的脚本化——2026-12-12 N5 真机 agent 找到根因：
            # .so 里写死的 com.termux 前缀路径被 sshd 当登录 shell，指到旧 app 目录就不存在 → 拒登录）。
            if dst == "libzcode-sshd-session.so":
                data, path_changed = patch_paths(data)
                if path_changed:
                    print(f"  patch：{dst} paths {' '.join(path_changed)}")
        target = JNIBS / dst
        target.write_bytes(data)
        os.chmod(target, 0o755)
        print(f"  jniLibs/{dst:32s} {len(data) // 1024:6d} KB  来自 {package}")

    # 2. sshd 的配置和数据文件 → engine/ssh/（不需要执行）。
    SSH_DIR.mkdir(parents=True, exist_ok=True)
    for package, src, dst in SSH_CFG:
        entry = packages.get(package)
        if entry is None:
            print(f"  警告：{package} 不在锁文件里，跳过 {src}")
            continue
        files, _ = entry
        data = files.get(src)
        if data is None:
            print(f"  警告：{package} 里没有 {src}")
            continue
        # sshd_config：包默认之上打 QCode 定制（AuthorizedKeysFile 绝对路径 + StrictModes no + SetEnv 尾注），
        # 重跑可复现（r8 缺口 5/6 可复现性缺口的文本半边；sshd-session 的路径串手工手术还差一步，见 docs/06 九.6）。
        if dst.endswith("sshd_config"):
            data = customize_sshd_config(data)
        out = SSH_DIR / dst
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_bytes(data)
        os.chmod(out, 0o644)
        print(f"  ssh/{dst:32s} {len(data) // 1024:6d} KB  来自 {package}")

    # 3. libtermux-auth.so → jniLibs（sshd-session 依赖）。它也是 ELF，NEEDED 里写的是带版本号的库名
    #    （libcrypto.so.3 等），jniLibs 里被 build 的 4.5 步改名成了无版本号的，这里同样要 patch_needed。
    for package, src, dst in SSH_LIBS:
        entry = packages.get(package)
        if entry is None:
            print(f"  警告：{package} 不在锁文件里，跳过 {src}")
            continue
        files, _ = entry
        data = files.get(src)
        if data is None:
            print(f"  警告：{package} 里没有 {src}")
            continue
        if data[:4] == b"\x7fELF":
            data, changed = patch_elf(data)
            if changed:
                print(f"  patch：{dst} {' '.join(changed)}")
        target = JNIBS / dst
        target.write_bytes(data)
        os.chmod(target, 0o755)
        print(f"  jniLibs/{dst:28s} {len(data) // 1024:6d} KB  来自 {package}")


def build_git_templates(lock):
    """git 的模板（init/clone 时复制 hooks 样板、info/exclude、description）。

    Termux git 编译进程序里的默认模板路径指向 Termux 前缀（/data/data/com.termux/...，本机不存在），
    不给模板的话每次 git init/clone 都警告 "templates not found"（2026-12-08 体检报告跟进项 ①）。
    抽出来放进 engine/git/templates/（数据文件，不需要执行；build-engine.mjs 已把 engine/git/
    整目录打进 engine.zip），EngineEnv 在目录存在时设 GIT_TEMPLATE_DIR 指过去。
    """
    package, src = "git", "/share/git-core/templates"
    entry = lock.get(package)
    if entry is None:
        print("  警告：git 不在锁文件里，跳过 git 模板")
        return
    files, _ = load_deb(package, entry)
    out_root = ROOT / "engine" / "git" / "templates"
    # 先清掉上一次的，免得 git 包升级删掉的模板残留。
    shutil.rmtree(out_root, ignore_errors=True)
    count = 0
    for path, data in files.items():
        if not path.startswith(src + "/"):
            continue
        out = out_root / path[len(src) + 1:]
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_bytes(data)
        os.chmod(out, 0o644)
        count += 1
    if count == 0:
        print(f"  警告：{package} 里没有 {src}（git 模板缺失，EngineEnv 不会设 GIT_TEMPLATE_DIR）")
    else:
        print(f"  git 模板 → engine/git/templates/（{count} 个文件）")


def write_sources(lock, links):
    lines = [
        "Termux 命令行组件（由 tools/fetch-termux-tools.py 生成）：\n",
        "每个命令一个 libzcode-<命令>.so（multi-call 主程序的副本），依赖链里的库用原名。\n",
        "EngineInstaller.linkTools 据 termux-links.json 在 files/bin 建命令名链接。\n",
        "命令清单：\n",
    ]
    for cmd in sorted(links):
        lines.append(f"  {cmd:20s} → {links[cmd]}")
    lines.append("\nTermux 软件源的包（版本和校验值见 termux.lock.json）：\n")
    for name, info in sorted(lock.items()):
        lines.append(f"  {name} {info['version']}")
    SOURCES.write_text("\n".join(lines) + "\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--update-lock", action="store_true", help="先按软件源现在的版本重写锁文件")
    args = parser.parse_args()
    TOOLS.mkdir(parents=True, exist_ok=True)
    if args.update_lock:
        lock = write_lock(read_index())
    else:
        if not LOCK.exists():
            sys.exit(f"没有锁文件 {LOCK}：先跑一次 --update-lock")
        lock = json.loads(LOCK.read_text())
    print("Termux 命令组件 → android/prebuilts/jniLibs/arm64-v8a/")
    outputs, origin, links = build(lock)
    refresh_jni_manifest()
    write_sources(lock, links)
    print("sshd 资源 → jniLibs（libzcode-sshd-session/sshd-auth/ssh-keysign/sftp-server）+ engine/ssh/（sshd_config/moduli）")
    build_ssh_resources(lock)
    print("git 模板 → engine/git/templates/（GIT_TEMPLATE_DIR，消 init/clone 的 templates not found 警告）")
    build_git_templates(lock)
    print("完成。")


if __name__ == "__main__":
    main()
