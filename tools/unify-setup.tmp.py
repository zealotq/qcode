# -*- coding: utf-8 -*-
"""合并之后，把只属于 Q25 的工程设置改成两台通用的：设备脚本、根目录变量、工程名、应用名。只跑一次。"""
import os
import shutil
import subprocess

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
Q25 = os.path.expanduser("~/Desktop/zcode-Q25")
TOOLS = os.path.join(ROOT, "tools")


def read(p):
    return open(p, encoding="utf-8").read()


def write(p, s):
    open(p, "w", encoding="utf-8").write(s)


def rep(path, old, new, count=1):
    text = read(path)
    assert text.count(old) == count, (path, text.count(old), old[:70])
    write(path, text.replace(old, new))


def main():
    # ---- 选设备的脚本：所有调试脚本都经过它
    write(os.path.join(TOOLS, "device.sh"), '''#!/bin/bash
# 对设备执行 adb，所有调试脚本都经过它：tools/device.sh <adb 参数…>
# 用哪一台由环境变量 ZCODE_DEVICE 定：
#   p26       P26 真机（1440×1440，序列号 202611000452）
#   q25       Q25 真机（720×720，序列号 202512002912）
#   emu-q25   模拟器 zcode-q25（720×720、232dpi，端口 5558）
#   emu-p26   模拟器 p26（1440×1440、416dpi，端口 5556）
# 不指定（auto）时：两台真机里只连着哪台就用哪台；都连着或都没连，用 P26。
# 例：ZCODE_DEVICE=q25 tools/dev-cycle.sh --no-engine
ADB="${ANDROID_HOME:-/Users/tangzhuo/Library/Android/sdk}/platform-tools/adb"
if [ ! -x "$ADB" ]; then ADB=/Users/tangzhuo/Library/Android/sdk/platform-tools/adb; fi
P26=202611000452
Q25=202512002912
case "${ZCODE_DEVICE:-auto}" in
  p26) serial=$P26 ;;
  q25) serial=$Q25 ;;
  emu-q25) serial=emulator-5558 ;;
  emu-p26) serial=emulator-5556 ;;
  auto)
    present=$("$ADB" devices 2>/dev/null | awk '$2 == "device" {print $1}')
    has_p26=no; has_q25=no
    echo "$present" | grep -qx "$P26" && has_p26=yes
    echo "$present" | grep -qx "$Q25" && has_q25=yes
    if [ "$has_p26" = yes ] && [ "$has_q25" = no ]; then serial=$P26
    elif [ "$has_q25" = yes ] && [ "$has_p26" = no ]; then serial=$Q25
    else serial=$P26; fi ;;
  *) echo "不认识的 ZCODE_DEVICE：$ZCODE_DEVICE（可以是 p26 / q25 / emu-q25 / emu-p26）" >&2; exit 2 ;;
esac
exec "$ADB" -s "$serial" "$@"
''')

    def wrapper(name, device, doc):
        write(os.path.join(TOOLS, name), f'''#!/bin/bash
# {doc}
ZCODE_DEVICE={device}
exec "$(dirname "$0")/device.sh" "$@"
''')

    wrapper("p26.sh", "p26", "对 P26 真机执行 adb：tools/p26.sh <adb 参数…>（就是 ZCODE_DEVICE=p26 的 device.sh）")
    wrapper("q25.sh", "q25", "对 Q25 真机执行 adb：tools/q25.sh <adb 参数…>（就是 ZCODE_DEVICE=q25 的 device.sh）")
    wrapper("emu-p26.sh", "emu-p26", "对 1440×1440 的模拟器 p26（端口 5556）执行 adb：tools/emu-p26.sh <adb 参数…>")
    os.remove(os.path.join(TOOLS, "emu.sh"))
    wrapper("emu-q25.sh", "emu-q25", "对 720×720、232dpi 的模拟器 zcode-q25（端口 5558，显示参数和 Q25 真机一致）执行 adb：tools/emu-q25.sh <adb 参数…>")
    for name in ("device.sh", "p26.sh", "q25.sh", "emu-p26.sh", "emu-q25.sh"):
        os.chmod(os.path.join(TOOLS, name), 0o755)

    # ---- 通用脚本：根目录变量、设备脚本、临时目录
    for name in ("applog.sh", "dev-cycle.sh", "enginelog.sh", "rec.sh", "build-release.sh", "shoot-ref.sh", "guardlog.sh", "zcall.sh", "shot.sh"):
        path = os.path.join(TOOLS, name)
        s = read(path)
        s = s.replace("$ZCODE_Q25_ROOT/tools/q25.sh", "$ZCODE_ROOT/tools/device.sh").replace("tools/q25.sh", "tools/device.sh")
        s = s.replace("tools/emu.sh", "tools/device.sh")
        s = s.replace("../tools/q25.sh", "../tools/device.sh")
        s = s.replace("ZCODE_Q25_ROOT", "ZCODE_ROOT").replace("/tmp/zcode-q25", "/tmp/tuya-zcode")
        write(path, s)
    # dev-cycle 的设备写法（它是 cd 到 android 之后再调的）
    rep(os.path.join(TOOLS, "dev-cycle.sh"), "P=../tools/device.sh", "P=../tools/device.sh\n# 只连着一台真机时自动用它；两台都连着时默认 P26，要装到 Q25 就 ZCODE_DEVICE=q25")
    # shoot-ref 是给 Q25 尺寸的模拟器截参考图用的
    rep(os.path.join(TOOLS, "shoot-ref.sh"), '# 在 Q25 模拟器上给各个页面截参考图（给复刻文档用）。不碰真机。',
        '# 在 Q25 尺寸的模拟器（emu-q25）上给各个页面截参考图。不碰真机。')
    s = read(os.path.join(TOOLS, "shoot-ref.sh"))
    assert s.count('E="$(dirname "$0")/device.sh"') == 1
    s = s.replace('E="$(dirname "$0")/device.sh"', 'ZCODE_DEVICE=emu-q25\nE="$(dirname "$0")/device.sh"')
    write(os.path.join(TOOLS, "shoot-ref.sh"), s)

    env = os.path.join(TOOLS, "env.sh")
    rep(env, '''# 写死项目根目录，避免依赖「脚本自己在哪」这种各 shell 不一样的取法。
export ZCODE_Q25_ROOT="/Users/tangzhuo/Desktop/zcode-Q25"''', '''# 写死项目根目录，避免依赖「脚本自己在哪」这种各 shell 不一样的取法。
export ZCODE_ROOT="/Users/tangzhuo/Desktop/zcode-P26"''')
    s = read(env).replace("ZCODE_Q25_ROOT", "ZCODE_ROOT")
    write(env, s)

    # ---- 出正式包：钥匙还是原来那一把（~/.zcode-p26），产物的名字用新名字
    release = os.path.join(TOOLS, "build-release.sh")
    s = read(release)
    assert s.count("$HOME/.zcode-q25") == 3, s.count("$HOME/.zcode-q25")
    s = s.replace("$HOME/.zcode-q25", "$HOME/.zcode-p26")
    s = s.replace("dist/zcode-Q25-v<版本>.apk", "dist/tuya-zcode-v<版本>.apk").replace('dist/zcode-Q25-v${version}.apk', 'dist/tuya-zcode-v${version}.apk')
    write(release, s)

    # ---- 模拟模型的服务商配置：改成通用的名字
    shutil.move(os.path.join(TOOLS, "q25-mock-provider.json"), os.path.join(TOOLS, "mock-provider.json"))

    # ---- 工程名、应用名
    rep(os.path.join(ROOT, "android", "settings.gradle.kts"), 'rootProject.name = "zcode-Q25"', 'rootProject.name = "tuya-zcode"')
    strings = os.path.join(ROOT, "android", "app", "src", "main", "res", "values", "strings.xml")
    rep(strings, "<string name=\"app_name\">ZCode</string>", "<string name=\"app_name\">Q-zcode</string>")
    s = read(strings)
    for old, new in (
        ("<string name=\"engine_notification_title\">ZCode 引擎运行中</string>", "<string name=\"engine_notification_title\">Q-zcode 引擎运行中</string>"),
        ("<string name=\"engine_notification_text\">点按打开 ZCode</string>", "<string name=\"engine_notification_text\">点按打开Q-zcode</string>"),
        ("<string name=\"engine_notification_channel\">ZCode 引擎</string>", "<string name=\"engine_notification_channel\">Q-zcode 引擎</string>"),
    ):
        assert s.count(old) == 1, old
        s = s.replace(old, new)
    write(strings, s)

    # ---- Q25 那边没进 git 的素材：LibTV 的原图、字体原件、画布绑定
    for rel in ("素材/raw", "素材/fonts", ".libtv"):
        src = os.path.join(Q25, rel)
        dst = os.path.join(ROOT, rel)
        os.makedirs(dst, exist_ok=True)
        for item in os.listdir(src):
            target = os.path.join(dst, item)
            if not os.path.exists(target):
                if os.path.isdir(os.path.join(src, item)):
                    shutil.copytree(os.path.join(src, item), target)
                else:
                    shutil.copy2(os.path.join(src, item), target)
    raw = os.path.join(ROOT, "素材", "raw")
    print("完成。素材/raw:", len(os.listdir(raw)), "项；素材/fonts:", sorted(os.listdir(os.path.join(ROOT, "素材", "fonts"))))


if __name__ == "__main__":
    main()
