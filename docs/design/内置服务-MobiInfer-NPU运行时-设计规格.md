# 内置服务设计：MobiInfer NPU 运行时（QCode 端侧 35B-A3B MoE）

> **缘起（2026-12-12 秦教授第三问）**：上海交大实验室的 **MobiInfer** 开源软件，能不能做成 MCP，放进我们的 QCode。
> 本文是它的设计规格。与 [`内置服务-mihomo与MiniCPM5-设计规格.md`](内置服务-mihomo与MiniCPM5-设计规格.md) 的关系：**MobiInfer 是那份 §三「MiniCPM5 本地模型」的更强制运行时**——把 llama.cpp（Vulkan/CPU）换成 MobiInfer（**Hexagon NPU**），N5 上从「CPU mmap 勉强跑 35B」升级到「NPU 12-14 tok/s 跑 35B-A3B」。共享同一套地基（files/bin 捆绑 / 模块注册表 / MCP 包装 / 设置页 / 闲置停 / nativeLibraryDir exec）。
>
> **结论速览**：能。MobiInfer 是 llama.cpp-omni fork，构建出 `llama-cli`/`llama-server`（OpenAI 兼容），N5 的骁龙 8 Elite（Hexagon v79）正在支持列。**路 A 复用 mcp-minicpm 包它的 OpenAI 端点最省**，路 B 做 mcp-mobiinfer 包特有面（模型管理/LES·DSpark/专家缓存/NPU 后端）。**最大坎是 Hexagon SDK 6.6 构建 NPU skel + QNN runtime**，MCP 包装本身是最易一环。
>
> **同 NPU 第二运行时（2026-12-13）**：[`内置服务-LuxiInfer-NPU运行时-设计规格.md`](内置服务-LuxiInfer-NPU运行时-设计规格.md)——陆兮科技 **ExecuTorch 1.5.0 + QNN/HTP 后端**（.pte 模型，非 GGUF），N5 的 SM8750 **v1.5.0 官方适配坐实**（无本文 §1.1 的 v79 社区警告）。MoE 35B 峰值 RAM **~5GB**（本文 ≥12GB）+ Dense 快 2.17-2.35× 高通官方；代价是无 LES/DSpark 投机（MoE decode 14.26 vs 本文 ~18）。两者共享地基，按模型/快慢取舍（LuxiInfer 文档 §九.7 待拍板）。

---

## 〇、MobiInfer 是什么

**SJTU IPADS**（并行与分布式系统研究所，org `IPADS-SAI`）的**端侧 LLM 推理引擎**——「在手机上本地运行 35B 级 MoE 大模型」。

- **base = llama.cpp-omni**（fork）+ **`ggml/src/ggml-hexagon/`**（Qualcomm Hexagon NPU 后端）+ **`src/llama-moe-*`**（LES/MoE offload/专家打包）。C++，**Apache-2.0 + 商业条款**，⭐297 / 40 fork，活跃（v0.4.9，2026-12-10；created 2026-10-15）。
- **绝活**（35B 级 MoE 能在手机跑的关键）：专家权重**常驻闪存、按需流式加载进 NPU**（MG，不全驻内存）+ **LES 前瞻调度**（lookahead expert scheduling）+ **DFlash2 / DSpark 投机采样** + **弹性专家缓存**（Dynamic Window + Slab，系统内存承压时 ~10ms 瞬时回收 1.85-5.60 GiB 专家池、保持 100% 逐位一致）+ 自适应 DMA 防掉帧。
- **后端三档自动回退**：`Hexagon NPU → Vulkan 移动 GPU → ARM KleidiAI CPU`（Android 7.0+/8.0+，arm64-v8a）。骁龙走 NPU；非骁龙（天玑/Exynos/Tensor）自动切标准未重排 GGUF + Vulkan/CPU。
- **模型**：默认主线 **Qwen4-35B-A3B（Q2_K + DFlash2 `m2v13` 草稿）**、Qwen3.5-35B-A3B（Q2_K imatrix）、Qwen3-30B-A3B、**MiniCPM-V 4.7 35B-A3B**（Q2/Q3 tiled，多模态）、Qwen3-VL-4B-Instruct（非骁龙默认）、Sage-A1.5 35B-A3B、MOSS-Image 端侧文生图（9B TE + fp16 5B DiT）。
- **仓库**：`Android-App/`（端侧 App，包名 `com.mobiinfer.demo`）+ 引擎源码同仓（`src/`、`ggml/`、`tools/`、`scripts/snapdragon/`、`models/` vocab、`vendor/`）。文档 `DEPLOY.md`（部署）/ `Android-App/HANDOFF.md`（Qwen3-VL NPU 接入 handoff）/ `Android-App/HEXAGON_RUNTIME.md` / `AGENTS.llama.cpp.md`。

---

## 一、N5 适配（PKH120 / 骁龙 8 Elite）

| 项 | MobiInfer 要求 | N5（Find N5） | 判 |
|---|---|---|---|
| SoC / NPU | 高通骁龙 **Hexagon v79**（v73+ 可，v79 当前验证） | 骁龙 8 Elite（SM8750）= **Hexagon v79** | ✅ |
| 系统 | Android 8.0（API 26）+，arm64-v8a | ColorOS / Android 17 | ✅ |
| RAM | **≥ 12 GB**（4.7 35B-A3B 验证于 12GB） | 16 GB（QCode 运行时可用 ~4.3 GB） | ✅ 紧——MG 专家常驻闪存（不全驻 RAM）是关键缓解 |
| 存储 | **≥ 17 GB** 可用 + 快速 UFS（专家流式读，存储带宽直接影响解码） | /data 空闲 631 GB | ✅ |
| 网络 | 首次下载模型 ~17 GB 建议 Wi-Fi | tailnet + WiFi | ✅ |

**速度参考**（README 性能表，App 页面实测）：

| 模型 | 配置 | SoC | Decode |
|---|---|---|---|
| Qwen4-35B-A3B | Q2_K tiled + LES + DFlash2 | 8 Elite **Gen5**（v81，NPU） | **34.1 tok/s**（prefill 长上下文 253-509） |
| Qwen3.5-35B-A3B | Q2_K imatrix + LES + DFlash | 8 Elite Gen5（NPU） | 29.8 tok/s |
| MiniCPM-V 4.7 35B-A3B | Q2_K tiled + LES + DSpark | 8 Elite Gen5（NPU） | 31.1-31.2 tok/s |
| **MiniCPM-V 4.7 35B-A3B** | Q3 tiled + LES + DSpark | **8 Elite（v79，NPU）** | **17.98 tok/s**（prefill 22.02） |
| Qwen3-VL-4B-Instruct | Q4_K_M | 8 Elite（v79，NPU） | 18.13 tok/s（prefill 1013） |
| Qwen3.5-35B-A3B | Q2_K 标准 GGUF mmap | 16GB 手机（**CPU** 回退） | **0.68-1.51 tok/s** |

> **N5 是 8 Elite（v79）**，不是 Gen5（v81）——35B-A3B 档预期 **~18 tok/s**（OnePlus 13 同 v79 实测口径），比 Gen5 的 34 低一档，但仍是 **NPU 档**（CPU 回退只有 ~1 tok/s）。**NPU 是 MobiInfer 对纯 llama.cpp 的核心优势**。

### 1.1 N5 兼容性的社区实测警告（同 workspace 另一会话调研，`mobiinfer-research/`）

> DEPLOY.md 的「v79 ✓」是**纸面要求**；社区 issue/PR 实测 N5/v79 有真兼容问题，**N5 不在官方支持列**（8 Elite v79 同代列了一加13/K80 Pro/小米15… 独缺 Find N5）：

- **失败模式谱系**：① v73 skel 缺 `#if __HVX_ARCH__>79` 保护（`HAP_mmap2` 等未定义符号）→ `0x80000406` dlerror（issue #22，dreamforthat 用 Hexagon SDK 6.6.0.0 重编修复，PR #25 合入）② v75 skel 链接段问题（#23，PR #25 新 skel + HTP 探测）③ v73 32 位 mmap ~2.3 GiB 会话上限 → low-VMEM 布局（vision=CPU / dspark=0 / bank≤16 / ubatch≤2，#1，v0.3.1-alpha 起 arch<75 默认）④ IOVA 耗尽 → `--no-host` / 限 `n_gpu_layers` ⑤ **v79 也有失败案例**（#23 djvokok 红米 K80 Pro 加载失败，线程内未解决）。
- **v0.4.10（2026-12-11）兜底**：欢迎页芯片/NPU 支持状态 + `0x80000406` 硬件兼容提示 + **HTP 探测失败自动回退** `Standard GGUF → Vulkan GPU → CPU`（PR #18/#24/#25）；`main` 分支另有非骁龙 Vulkan/KleidiAI CPU 回退 + 超内存模型纯 `mmap`。
- **对集成的含义**：N5 上 MobiInfer 的 **Hexagon NPU 路径可能起不来**（v79 失败案例 + N5 未列官方支持）→ 大概率走 **v0.4.10 自动回退的 Vulkan GPU / CPU**（那速度就掉到 Qwen3-VL-4B Vulkan ~19 tok/s、或 35B CPU ~1 tok/s 档）。**所以 N1 引擎构建要么啃 Hexagon SDK 6.6 重编 v79 skel（赌 N5 能上 NPU），要么先走 Vulkan/CPU 回退（稳但慢）**。实机取证（N5 上线后 `logcat` 抓 `ggml-hex`/`fastrpc`/`LlamaEngine` 错误码，判落在哪个失败模式）是 N4 的前置。

---

## 二、app 三件套（可移植到 QCode 的资产）

MobiInfer-Android 的 App 侧（`Android-App/MobiInfer-Android/app/src/main/`）三件 + 构建/清单配置，都是 QCode 集成可移植/复用的：

| 资产 | 文件 | 作用 | QCode 集成 |
|---|---|---|---|
| **模型目录** | `java/…/ModelInfo.kt` | 每模型一条目（`minicpm-v-4_7`/`qwen3-vl-4b-instruct`/Qwen4-35B-A3B…）：HF/ModelScope 下载源 + MD5 校验 + 描述 + **默认运行配置**；`hasRemoteSources` 支持单源 | 照搬目录 + 默认配置预设；或 mcp-mobiinfer 暴露 `mobiinfer_load(model, runtime_json)` |
| **下载器 + 引擎** | `java/…/LlamaEngine.kt` | App 内下载器（HF/MS 各自独立源）落 `files/models/<名字>/`；引擎加载 | 照搬下载器（fetch 模型包）；或首启拉 / 用户侧推 |
| **JNI 桥** | `cpp/llama_jni.cpp` | `init()` 设 `ADSP_LIBRARY_PATH=nativeLibDir`（FastRPC 找 skel）；`load()` 设 `model_params.n_gpu_layers=99`（HTP 对 `-ngl` 表现为 GPU device）；进程内复用 llama-cli 的 `server_context` | bridge 模块起 llama-server :8080（OpenAI）或照搬 JNI 进程内复用 |
| 构建配置 | `app/build.gradle.kts` | externalNativeBuild cmake `-DGGML_HEXAGON=ON -DPREBUILT_LIB_DIR=toolv19_v79 -DHEXAGON_SDK_ROOT/TOOLS_ROOT`；`packaging.jniLibs.keepDebugSymbols += "**/libggml-htp-*.so"`（DSP skel 不 strip）；**`useLegacyPackaging=true`**（关键，skel 才可加载） | QCode 的 gradle 同此（nativeLibraryDir 放引擎 + skel） |
| 清单 | `AndroidManifest.xml` | `<uses-native-library android:name="libcdsprpc.so" android:required="false"/>`（app linker namespace 才看得到 `/vendor/lib64/libcdsprpc.so`） | QCode manifest 同此 |

> **exec 落点**（接 mihomo/MiniCPM5 文档 §1.1 的修正）：targetSdk ≥ 29 时 App 只允许执行 **nativeLibraryDir** 里的文件——引擎二进制 + skel 以 `lib*.so` 名放 nativeLibraryDir，`files/bin` 建符号链接让 PATH 找得到（同 node 启动器 `libdshengine.so`/ripgrep 的规矩）。

---

## 三、模型默认设置 + 特有模型下载

### 3.1 模型默认设置（runtime config，App 预置无需手设）

| 参数 | 默认值 | 备注 |
|---|---|---|
| HTP sessions | **2**（layer split） | 双 HTP0/HTP1，`--device HTP0,HTP1 --split-mode layer --tensor-split 1,1` |
| 专家常驻槽位 slot bank | **256**（4.7 条目 64） | `--moe-slot-bank` |
| decode window / prefetch depth | 64 / 4 | LES 前瞻 |
| context | **2048** | `-c 2048`（模型最高 512K，端侧默认 2048） |
| batch / ubatch | 128 / 8 | `-b` / `-ub` |
| image tokens 上限 | 64 | 多模态 |
| 投机采样 | **DSpark Q8_0 draft，n_max=3（必需）** | `--spec-type draft-dspark -md <draft> --spec-draft-n-max 3` |
| 语言模型 + 视觉编码器 | 均在 HTP（NPU） | `n_gpu_layers=99` |
| `-fit` | off | 关自动 fit |

`runtime.json`（放模型目录）可覆盖 `vision_htp`/`dspark`/`max_tokens`/`label` 做受控基准测试；正常 HTP + DSpark 运行无需该文件。

### 3.2 特有模型下载（hexagon 特调包）

- **源**：ModelScope / HF（App 内下载器，`LlamaEngine.kt`），**逐文件 SHA256 校验**（部分条目填 MD5，没填则只查存在性）。
- **特调包布局**（以 MiniCPM-V 4.7 35B-A3B 为例，整包 ~17 GB）：
  ```
  files/models/minicpm-v-4_7/
  ├── minicpm47-les-hexagon.gguf          主模型（LES 格式，不含被路由专家）
  ├── mmproj-MiniCPM-V-4_7-real-f16-pad4320.gguf   视觉编码器（F16，pad4320）
  ├── dspark-MiniCPM-V-4_7-q8_0.gguf      DSpark 草稿模型（Q8_0，必需）
  └── experts-htp-tiled/                  40 层 tiled 专家
      ├── manifest.json
      └── layer_000.bin … layer_039.bin
  ```
  **主模型与 `experts-htp-tiled/` 必须来自同一整包**（主模型自身不含被路由专家权重，必须配对，否则加载前磁盘一致性校验失败；专家文件缺失/为空 → 加载失败）。
- **「特有」在哪**：hexagon **重排/tiled 专家布局**（LES 格式）+ 配对 DSpark 草稿 + mmproj——不是标准 GGUF。非骁龙机（`main` 分支）才回退**标准未重排 GGUF** 仓库（Qwen4 / Qwen3.5 / Qwen3-VL-4B）。
- **模型清单**（App 模型管理可下）：

| 模型 | 量化/格式 | 尺寸 | 源 |
|---|---|---|---|
| MiniCPM-V 4.7 35B-A3B | Q3/Q2_K tiled（NPU） | ~17 GB | ModelScope `fengerhu1/MiniCPM-V-4.7-35B-A3B-gguf-hexagon` |
| Qwen4-35B-A3B（默认主线） | Q2_K tiled + DFlash2 `m2v13` | ~12-15 GB | App 内下载 |
| Qwen3.5-35B-A3B | Q2_K imatrix（三档精度，最小 15.1 GB） | ~15 GB | App 内下载 |
| Qwen3-VL-4B-Instruct | Q4_K_M（NPU/Vulkan/CPU） | ~3.3 GB（主 2.5 GB + mmproj 0.84 GB） | ModelScope `Qwen/Qwen3-VL-4B-Instruct-GGUF` |
| Qwen3-30B-A3B / Sage-A1.5 35B-A3B | tiled 专家 + LES | — | App 内下载 |
| MOSS-Image（文生图） | 9B TE + fp16 5B DiT（Hexagon NPU） | — | App 内下载 |

---

## 四、引擎构建与运行

### 4.1 构建（Hexagon NPU 后端）

**依赖**：Android Studio（Giraffe+）/ NDK `27.0.12077973` / CMake `≥3.22.2`（系统 3.22.1 太低）/ **Hexagon SDK `6.6.0.0`**（tools `19.0.07`）。

```bash
# 独立构建 Hexagon 引擎（命令行，DEPLOY §6.2）
cp docs/backend/snapdragon/CMakeUserPresets.json .
cmake --preset arm64-android-snapdragon-release -B build-snapdragon
cmake --build build-snapdragon -j
# 或骁龙工具链脚本（自动拉 Docker、编译、安装、可选推设备）
./scripts/snapdragon/build.py --target adb --push
```

CMake 关键开关：`-DGGML_HEXAGON=ON -DPREBUILT_LIB_DIR=toolv19_v79 -DHEXAGON_SDK_ROOT=… -DHEXAGON_TOOLS_ROOT=…`；保留 DSP skel **`libggml-htp-v79.so`（不 strip）**。产物 `bin/llama-cli`（+ `llama-server`，llama.cpp-omni 系；App 进程内复用 llama-cli 的 `server_context`）。

> 引擎源 = `llama.cpp-omni-hexagon`（branch `hexagon-minicpm-dspark`，remote `yydhYYDH/llama.cpp-omni`）；关键提交 `3c9cfbd` Hexagon 后端移植 / `55e48ff` MiniCPM MoE offload / `7b7dccc` 专家打包工具。

### 4.2 运行（CLI，DEPLOY §6.3）

```sh
export LLAMA_MOE_HTP_PACKED_DIR=/models/experts-htp-tiled
./bin/llama-cli -m /models/model-les.gguf \
    --moe-experts /models/experts-htp-tiled --moe-slot-bank 32 \
    --device HTP0,HTP1 --split-mode layer --tensor-split 1,1 -ngl 99 \
    -fit off -c 2048 -b 4 -ub 4 -p 'Hello'
```

- 超过**单 NPU 会话地址空间（~3.5 GB）**的模型：后端自动在推理中映射/解映射权重缓冲，**单会话即可**（`--devices HTP0:0`）。
- DSpark 投机：`--spec-type draft-dspark -md <draft.gguf> --spec-draft-n-max 3`（llama-cli 原生支持，不必独立 llama-speculative）。
- 专家打包（自行备模型时）：DEPLOY §6.4 + `7b7dccc` 的打包工具。

### 4.3 非骁龙回退（`main` 分支）

Vulkan 移动 GPU → ARM KleidiAI CPU 自动回退，标准未重排 GGUF（Qwen3-VL-4B 默认，也支持 Qwen4/Qwen3.5 35B-A3B），超出物理内存比例的大模型自动走文件映射纯 `mmap` 避免 OOM。**无需 Hexagon SDK**（Vulkan/CPU 路径）。

---

## 五、QCode 集成架构

### 5.1 模块

`engine/modules/mobiinfer/index.mjs`：

```
id: "mobiinfer" · kind: "bridge"（起 llama-server）· order: 24 · marker: "QCODE_MOBIINFER"
switchable: true · env: { QCODE_MOBIINFER_ENABLED: "0"（默认关，按需）, MOBIINFER_PORT: "8080" }
tools: [mcp-mobiinfer 工具名]（路 B）/ 无 tools 走 provider（路 A 供应商）
mcpServer: "qcode_mobiinfer"
start: 拉起 nativeLibraryDir 的 llama-server（或 llama-cli server_context）
       -m <GGUF> --moe-experts <experts-htp-tiled> --device HTP0,HTP1 --split-mode layer
       -ngl 99 -fa on --min-p 0 -c 2048 --jinja（+ DSpark -md --spec-type draft-dspark）
       + 写 engine-status.json 的 mobiinferBridge{port, model, quant, backend}
```

### 5.2 两条 MCP 接法

- **路 A · 复用 mcp-minicpm**（最省）：MobiInfer 引擎当「更好的 llama.cpp」跑 MiniCPM-V 4.7 / Qwen4-35B → llama-server :8080（OpenAI 兼容）→ **现成 mcp-minicpm 直接包**（OpenAI API 同构），或照 `qwen-provider` 预置本地供应商（baseUrl `http://127.0.0.1:8080/v1`）。
- **路 B · mcp-mobiinfer 专用**：多包 MobiInfer 特有面——`mobiinfer_models`（模型管理/下载）/ `mobiinfer_load`（选模型 + runtime.json）/ `mobiinfer_proxies`·`select`（若走 NPU/Vulkan/CPU 后端切换）/ `mobiinfer_experts`（专家缓存/LES 配置）/ `mobiinfer_chat`·`complete`·`embed`。

### 5.3 模型管理（移植 app 三件套）

QCode 侧模型管理器照搬 `ModelInfo.kt`（目录 + 默认配置）+ `LlamaEngine.kt`（ModelScope/HF 下载器 + SHA256）——模型包落 `files/home/.cache/mobiinfer/models/<名字>/`（或 `files/models/`），**不进 APK**（数 GB-17 GB）。下载源国内走 **hf-mirror.com / ModelScope**。设置页加「MobiInfer 模型管理」（照 ADB 自调试 / 浏览器控制开关行 + 模型下载进度）。

### 5.4 内存预算 + 闲置停

- llama-server 加载模型占数 GB（挤 QCode ~4.3 GB 可用）→ **switchable + 闲置停**（照 §1.5 / 0003 空闲回收 / keepAlive restart-on-demand 两钩子）。
- MG 专家常驻闪存（不全驻 RAM）是关键缓解——RAM 里是主模型 + buffers + 专家槽位（slot bank），专家按需流式。
- 弹性专家缓存：系统内存承压时 ~10ms 回收 1.85-5.60 GiB 专家池。

---

## 六、梯队与路线（仿 §九，接 mihomo/MiniCPM5 文档的 M/L 梯队）

| 梯队 | 工作项 | 落点 | 代价 | 依赖 |
|---|---|---|---|---|
| **🔴 N1** | fetch-mobiinfer 引擎（Hexagon NPU 构建，`arm64-android-snapdragon-release` preset + skel `libggml-htp-v79.so`）进 nativeLibraryDir | tools/fetch-mobiinfer + gradle（GGML_HEXAGON/useLegacyPackaging/keepDebugSymbols）+ Manifest uses-native-library | 1-2 天 | **Hexagon SDK 6.6**（最大坎） |
| **🟡 N2** | 模型下载器移植（ModelInfo.kt 目录 + LlamaEngine.kt ModelScope/HF + SHA256）+ 设置页模型管理 | engine/mobiinfer/ + 设置页 | 1 天 | N1 |
| **🔴 N3** | mobiinfer bridge 模块 + **路 A llama-server :8080 + 复用 mcp-minicpm**（MiniCPM-V 4.7 35B 或 Qwen4-35B-A3B） | engine/modules/mobiinfer + mcp-minicpm | 1-2 天 | N1 + 模型包 |
| **🟢 N4** | N5 真机 Hexagon NPU 实测（tok/s + RAM 真账 + 与 QCode 并存） | N5（8 Elite v79） | 1-2 天 | N3 |
| **🟢 N5** | 路 B mcp-mobiinfer 专用（模型管理/LES·DSpark/专家缓存/后端切换） | engine/mobiinfer/ | 1 天 | N3 |
| **🟢 N6** | 非骁龙回退（Vulkan/CPU，`main` 分支标准 GGUF）——给天玑/Exynos 设备 | fetch-mobiinfer Vulkan preset | 0.5 天 | N1 |
| **🟢 N7** | DSpark 投机加速调优（n_max / 草稿档）+ 弹性专家缓存 | runtime.json + llama-server flags | 0.5 天 | N3 |

**建议顺序**：**N1（引擎构建，Hexagon SDK 是最大坎，先啃）→ N4（N5 真机实测坐实 NPU tok/s + RAM 真账，定模型档）→ N3（路 A MCP，复用 mcp-minicpm）→ N2（模型下载器）→ N5/N6/N7 进阶**。若 N1 的 Hexagon SDK 太硬，**先走 N6（Vulkan/CPU 回退，无需 Hexagon SDK）** 把链路跑通，NPU 作进阶。

---

## 七、风险与待确认

1. **Hexagon SDK 6.6 构建 NPU skel（最大坎）**：`libggml-htp-v79.so`（v79 for 8 Elite）+ DSP 签名 + `useLegacyPackaging=true` + `ADSP_LIBRARY_PATH` + `uses-native-library libcdsprpc.so`。或用 MobiInfer 预构建 `toolv19_v79` skel。
2. **QNN/SNPE runtime**：设备侧 NPU 访问库（骁龙机 `/vendor/lib64/libcdsprpc.so` 有，非系统 App 调 NPU 要 manifest `uses-native-library` + FastRPC）。
3. **RAM 真账**：≥12 GB 要求 vs N5 16 GB 与 QCode 并存 ~4.3 GB——MG 专家流式 + 弹性专家缓存是关键缓解，但 35B-A3B 主模型 + buffers + 专家槽位的真实峰值要实测。
4. **模型包 ~17 GB**：ModelScope `fengerhu1/MiniCPM-V-4.7-35B-A3B-gguf-hexagon`（国内 hf-mirror/ModelScope）+ 主模型与 experts-htp-tiled 配对（缺了校验失败）。
5. **llama-server vs JNI 进程内**：App 用 llama-cli 的 server_context 进程内复用（JNI）；QCode 走 llama-server（OpenAI :8080）更干净（mcp 包装同构），但要确认 llama.cpp-omni 构建出 llama-server。
6. **连续多轮可靠性**：HANDOFF 记「连续多轮请求稳定性仍在评估，偶发中断可重启 App」+ 多模态不支持 SLOT_ERASE（清空改下一请求禁缓存前缀复用）——端侧长会话的稳定性要验。
7. **与 qwen-provider/strata 的关系**：MobiInfer 路 B 本地供应商 vs 现有 qwen-local（v100 strata）/ master-local（:8081）共存——模型选择优先级 + 离线/在线切换。
8. **license**：Apache-2.0 **+ 商业条款**（不是纯 Apache）——内置进 QCode 要核商业条款边界（分发/商用）。

---

## 八、待拍板（秦教授）

| # | 决策点 | 选项 |
|---|---|---|
| 1 | 先啃哪条 | **N1 Hexagon NPU 引擎（最优但 SDK 硬）** / N6 Vulkan/CPU 回退先跑通链路（无需 SDK） |
| 2 | MCP 接法 | **路 A 复用 mcp-minicpm（最省）** / 路 B mcp-mobiinfer 专用（包特有面） |
| 3 | 模型档 | MiniCPM-V 4.7 35B-A3B（多模态，~17GB） / Qwen4-35B-A3B（默认主线，同 v100 strata 模型） / Qwen3-VL-4B（小，~3.3GB，先验链路） |
| 4 | 模型管理 | 移植 app 三件套（ModelInfo+LlamaEngine 下载器） / 首启拉 / 用户侧推 Download/ |
| 5 | 常驻 vs 按需 | 默认关按需拉（省内存，推荐） / 常开 |
| 6 | 与 strata 关系 | MobiInfer 离线本地 vs qwen-local 在线——切换策略 / 并存 |
| 7 | 设计文档归属 | 本文独立 / 并入 mihomo+MiniCPM5 文档作 §三 bis |

---

## 附：先例与依据索引

- **上游仓库**：`IPADS-SAI/Mobiinfer-Android`（v0.4.9，README/DEPLOY.md/Android-App/HANDOFF.md/HEXAGON_RUNTIME.md/AGENTS.llama.cpp.md）· 引擎 `llama.cpp-omni-hexagon`（branch `hexagon-minicpm-dspark`，提交 3c9cfbd/55e48ff/7b7dccc）· `Mobiinfer-HarmonyOS`（鸿蒙 + 麒麟 NPU，Qwen3-VL 多模态，在线/离线 NPU 编译）。
- **模型源**：ModelScope `fengerhu1/MiniCPM-V-4.7-35B-A3B-gguf-hexagon` / `Qwen/Qwen3-VL-4B-Instruct-GGUF`；国内 hf-mirror.com。
- **OV 记忆**：`模型产品/minicpm5_15b_a2p5b.md`（MiniCPM5 架构/GGUF/LES/DSpark/N5 适配）· `软件产品/qwen4_35b_a3b.md`（Qwen4-35B-A3B 几何/Unsloth 量化/端侧甜点）· `软件产品/llamaperf.md`（端侧推理性能实测站）。
- **项目内**：`内置服务-mihomo与MiniCPM5-设计规格.md`（共享地基 §一 + MiniCPM5 §三）· `engine/qwen-provider.mjs`（供应商预置模板）· `engine/openviking/`（HTTP→stdio MCP 包装）· `engine/modules/{ssh,browser,python}/`（bridge 模块）· `docs/02:302`（nativeLibraryDir exec 约束）· `GeneralSection.kt`（设置页开关行）。