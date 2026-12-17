# 构建环境：在 shell 里 `source tools/env.sh`（bash、zsh 都可以）。
# 项目根目录按这个文件自己的位置算：整个文件夹拷到别处（比如并行开工的「zcode分支」目录）也能直接用。
# zsh 和 bash 取「当前正在被 source 的文件」的写法不一样，分开取；取出来的不像项目根目录时，退回原来的写死路径。
if [ -n "${ZSH_VERSION:-}" ]; then _zcode_env_src="${(%):-%x}"; else _zcode_env_src="${BASH_SOURCE[0]}"; fi
ZCODE_ROOT="$(cd "$(dirname "$_zcode_env_src")/.." 2>/dev/null && pwd -P)"
if [ ! -f "$ZCODE_ROOT/tools/build-release.sh" ]; then ZCODE_ROOT="$HOME/Desktop/zcode-P26"; fi
unset _zcode_env_src
export ZCODE_ROOT
# 按平台挑工具链：macOS 是作者原来的路径，Linux 用系统 JDK + 仓库里的 Node/Python。
# 原来写死 Mac 路径，换台机器就得改文件；现在自动探测，两台都能 source 这份。
case "$(uname -s)" in
  Darwin)
    # JDK 21：与 DSH-Android 共用
    export JAVA_HOME="$HOME/.dshlauncher/tools/jdk-21.0.13.1+2/Contents/Home"
    # ZCode 要求 Node >= 24.14
    export NODE_HOME="$ZCODE_ROOT/tools/node-v24.14.0-darwin-arm64"
    # 内置 Python（Chaquopy）构建时要用同大版本的 Python 3.12：用 ZCode 自带的那一个，不往电脑上另装。
    ZCODE_PYTHON="$HOME/.zcode/preinstalled-tools/production/tools/python/versions/python-3.12.16-20261026-darwin-arm64-r1/overlay/bin/python"
    ;;
  Linux)
    # 系统 JDK 21（java/javac 已在 PATH 上）；从 javac 反推 JAVA_HOME，避免发行版路径不一致。
    _javac=$(command -v javac || true)
    if [ -n "$_javac" ]; then
      export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$_javac")")")"
    fi
    # Node 24 linux-x64：用代理从 nodejs.org 下载后解压到 tools/（见 docs 的构建说明）。
    export NODE_HOME="$ZCODE_ROOT/tools/node-v24.14.0-linux-x64"
    # Python 3.12：Chaquopy 要同大版本，本机 ~/.local/bin/python3.12 正好是 3.12.16。
    ZCODE_PYTHON="$HOME/.local/bin/python3.12"
    # Android SDK：构建脚本和 Gradle 都要用。
    export ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
    export ANDROID_SDK_ROOT="$ANDROID_HOME"
    unset _javac
    ;;
  *)
    echo "不支持的平台：$(uname -s)" >&2
    ;;
esac
if [ -x "$ZCODE_PYTHON" ]; then export ZCODE_BUILD_PYTHON="$ZCODE_PYTHON"; fi
unset ZCODE_PYTHON
export PATH="$NODE_HOME/bin:$ZCODE_ROOT/tools/bin:$JAVA_HOME/bin:$PATH"
# npm 走国内镜像
export COREPACK_NPM_REGISTRY=https://registry.npmmirror.com
export COREPACK_ENABLE_DOWNLOAD_PROMPT=0
export npm_config_registry=https://registry.npmmirror.com
# 装 ZCode 依赖时不需要的东西
export HUSKY=0
export ELECTRON_SKIP_BINARY_DOWNLOAD=1
export PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1
export PUPPETEER_SKIP_DOWNLOAD=1
export CYPRESS_INSTALL_BINARY=0
