# 内置服务设计：LuxiInfer NPU 运行时（QCode 端侧 Qwen3.5 / Qwen3.6-35B MoE）

> **缘起（2026-12-13 秦教授第四问）**：`https://github.com/LuxiTech/LuxiInfer`——**这个更快更轻量**（vs MobiInfer），能不能做成 MCP，放进我们的 QCode。本文是它的设计规格。
>
> 与 [`内置服务-MobiInfer-NPU运行时-设计规格.md`](内置服务-MobiInfer-NPU运行时-设计规格.md) 的关系：**LuxiInfer 是同一块 N5 Hexagon NPU 的第二种运行时**——MobiInfer 走 llama.cpp-omni fork + ggml-hexagon（GGUF 模型），LuxiInfer 走 **ExecuTorch 1.5.0 + Qualcomm QNN/HTP 后端 + 自研算子**（.pte 模型）。两者共享同一套地基（nativeLibraryDir 捆绑 / 模块注册表 / MCP 包装 / 设置页 / 闲置停 / FastRPC manifest）。**LuxiInfer 的优势**：MoE 35B 峰值内存 ~5GB（vs MobiInfer ≥12GB）+ Dense 小模型 prefill 快 2.17-2.35× 高通官方 + N5 的 SM8750 **v1.5.0 官方适配坐实**（无 MobiInfer 那份「N5 不在官方支持列」的社区警告）。
>
> **结论速览**：能。**路 A（AAR JNI + Kotlin 推理服务，resident 多轮）为主**——Kotlin 服务暴露 OpenAI 兼容端点（`127.0.0.1:PORT/v1`），上接 `mcp-luxiinfer` 专用工具（detect/models/load/chat/stats/stop/reset）**或** `qwen-provider` 克隆复用（baseUrl 同 strata/v100 那条路）。**最省拿库 = 路③ APK 拼装**（Maven base 后端 + APK 抽 Qwen35 native .so + 仓库 4 个 .java 编译），避开 QAIRT+Hexagon+Tools+NDK 四件套源码构建。**最大坎是模型 .pte per-SoC 导出**（要目标手机在线 + 主机 hybrid 模式 ~100GB RAM），或走 App 预编译模型下载源。

---

## 〇、LuxiInfer 是什么

**陆兮科技**（深圳 LuxiTech，org `LuxiTech`）的**端侧 LLM 推理引擎**——ExecuTorch 的高通 NPU 适配 + 一整套 Qwen3.5/3.6 导出/运行/量化管线。

- **base = ExecuTorch 1.5.0**（PyTorch 端侧运行时 fork，upstream `f7140a46ff38`）+ **Qualcomm QNN/HTP 后端** + **自研算子**（DeltaNet/GDN 线性注意力、Qwen3.5 MoE 专家路由）。C++/Kotlin/Python，⭐47，license **LicenseRef-LuxiTech-NC（源码公开非商用）+ ExecuTorch BSD-3**（created 2026，活跃，v1.5.0 = 2026-12-07）。
- **不是 llama.cpp**——是 PyTorch ExecuTorch 运行时。模型是 **.pte**（ExecuTorch 序列化包，per-SoC 导出），不是 GGUF。
- **绝活**（35B MoE 能在手机轻跑的关键）：**2-bit MoE 专家量化**（Qwen3.6-35B-A3B 峰值内存 **~5GB**，vs MobiInfer ≥12GB）+ **动态专家调度**（82% 相邻 token 专家重叠，专家缓冲复用）+ Dense **prefill 快**（Qwen3.5-0.8B/2B 比高通官方 2.17-2.35×）。
- **后端**：Qualcomm **Hexagon NPU（QNN/HTP）** 为主；APK 里另塞 **libMNN.so**（阿里 MNN，CPU/GPU 兜底/视觉预处理）。
- **模型**：**LuxiLLM-1.7B**（闭源 AAR，~1.59GB）/ **Qwen3.5-0.8B**（~767MB）/ **Qwen3.5-2B**（~1.8GB）/ **Qwen3-1.7B** / **Qwen3.6-35B-A3B（MoE，~10.9GB）**。
- **仓库**：`extension/android/`（AAR 源模块 executorch_android + JNI dense/moe）+ `examples/qualcomm/oss_scripts/`（llama Dense 导出/运行 + moe MoE 导出/运行/量化）+ `examples/qualcomm/qnn-htp-test/`（FastRPC 可行性测试 app）。文档 `examples/qualcomm/oss_scripts/llama/README.md`（662 行，Dense 导出/运行）+ `examples/qualcomm/README.md`。

---

## 一、N5 适配（PKH120 / 骁龙 8 Elite SM8750 = Hexagon v79）

| 项 | LuxiInfer 要求 | N5（Find N5） | 判 |
|---|---|---|---|
| SoC / NPU | 高通 **SM8750（8 Elite）+ SM8850（8 Elite Gen5）**，v1.5.0 新增适配 | 骁龙 8 Elite（SM8750）= **Hexagon v79** | ✅ **官方支持列**（无 MobiInfer 的 v79 社区警告） |
| 系统 | Android（untrusted_app 域 FastRPC，`uses-native-library libcdsprpc.so`，Android 12+） | ColorOS / Android 17 | ✅ |
| RAM | **MoE 35B 峰值 ~5GB**（Dense 更小） | 16 GB（QCode 运行时可用 ~4.3 GB） | ✅ **宽裕**（vs MobiInfer 12GB 紧） |
| 存储 | 模型 .pte 数 GB-10.9GB | /data 空闲 631 GB | ✅ |
| 网络 | 模型下载建议 Wi-Fi | tailnet + WiFi | ✅ |

### 1.1 N5 FastRPC 可行性铁证（qnn-htp-test）

`examples/qualcomm/qnn-htp-test/` 是专门测 **普通已装 app（`untrusted_app` SELinux 域）能否 init QNN HTP 后端 + 开 FastRPC 通道到 Hexagon cDSP** 的最小 app：

- **Galaxy S23（SM8550，SELinux enforcing，untrusted_app）实测通过** → 无签名 PD（protection domain）访问在普通 app 里可用，**不用 root**。
- **支持表**：SM8550=V73（S23）/ SM8650=V75（S24）/ **SM8750=V79/V81（S25 family）**。
- **SM8750 = 骁龙 8 Elite = N5（PKH120）** → **N5 走 QNN HTP 从 untrusted_app 可达** ✅。
- 机制：`ADSP_LIBRARY_PATH` → nativeLibraryDir；`dlopen("libQnnHtp.so")` → `dlsym("QnnInterface_getProviders")` → `backendCreate()`；manifest `<uses-native-library android:name="libcdsprpc.so"/>` 让 Android 12+ 暴露 vendor FastRPC 客户端。
- **无需 QNN SDK 头文件**（类型内联在 qnn_test.cpp）。

> **与 MobiInfer §1.1 的对比**：MobiInfer 的 N5/v79 有社区失败案例（#22 dlerror 0x80000406 / #23 K80 Pro）+ N5 不在官方支持列；LuxiInfer **v1.5.0 把 SM8750 写进官方适配**（同一份双芯片 AAR），且 qnn-htp-test 独立坐实了 untrusted_app→cDSP 这条 FastRPC 路。**N5 上 LuxiInfer 的 NPU 路径确定性高于 MobiInfer**。

### 1.2 速度参考（README 性能表，一加 15/16GB，8 Elite Gen5，4K）

| 模型 | 类型 | Prefill | Decode | 备注 |
|---|---|---|---|---|
| Qwen3.5-0.8B | Dense | 5410.83 | 90.91 tok/s | v1.0→v1.5 提速 2.46× |
| Qwen3.5-2B | Dense | 3543.25 | 51.51 tok/s | |
| Qwen3-1.7B | Dense | 1945.84 | 43.24 tok/s | |
| LuxiLLM-1.7B | Dense | 3552.47 | 56.21 tok/s | 闭源 AAR |
| **Qwen3.6-35B-A3B** | **MoE** | 470.66 | 14.26 tok/s | **无 LES/DSpark 投机**；峰值 RAM ~5GB |

> **N5 是 8 Elite（v79）**，不是 Gen5（v81）——Dense 档预期与上表同量级或略低；MoE 35B 档 decode ~14 tok/s（无投机），比 MobiInfer Qwen4-35B 的 v79 ~18 tok/s 略低，**但 RAM 轻一半多 + Dense 快 + NPU 确定性高**。MoE 想再快得上 LES/DSpark（LuxiInfer 当前未带，MobiInfer 的强项）。

### 1.3 N5 真机实测（2026-12-13，L2 坐实）

> 教授「先探 N5，已经安装了 lux，并且在尝试调用」→ adb 无线调试上 N5（扫 32768-60999 找到 adbd **37735**；ssh oppo-n5 publickey 被拒＝authorized_keys 丢 master 公钥）。全程详见 [`.luxi-probe/n5/N5-实测-20261213.md`](../../.luxi-probe/n5/N5-实测-20261213.md)。

- **包**：`com.luxi.luxiinfer` **v1.1.0**（versionCode 2，targetSdk 36，arm64-v8a），**非 debuggable**。**MobiInfer `com.mobiinfer.demo` 也在 N5**（两个 NPU 运行时并存）。CDSP（Hexagon NPU）功率统计活跃。
- **harness**（`/data/local/tmp/`，教授搭的）：`luxi-libs/`（**路③ APK 抽的 25 native 库**）+ `models/qwen35-08b/`（Qwen3.5-0.8B 4 .pte + 2 tokenizer，正是 §4.2 Config 派生的 4 路径）+ **4 个 dex 探针**（probe=`QnnRuntime.detect` / genprobe=`Qwen35DenseModule.generate` / cc=`ContentCopy` / step=`StepProbe`）+ `app_process` 起（CLASSPATH=`<probe>.dex`:LuxiInfer base.apk，LD/ADSP_LIBRARY_PATH=luxi-libs，shell uid 2000）。
- **detect ✅**：`socModel=SM8750 / htpArch=v79 / runtimeVersion=1.5.0 / androidAbi=arm64-v8a / PROBE_OK`——**§一 N5 适配 + §1.1 FastRPC 可行性真机坐实**（shell uid 2000 也能探到 NPU）。
- **genprobe ✅ GEN_OK**：Qwen3.5-0.8B NPU 推理，生成连贯中文「神经网络是一种由一层层神经元通过连接和传递信息构成的智能模拟系统。」。**prefill 560 tok/s / decode 72.07 tok/s / model load 5.87s / inference 272ms（28 prompt→17 generated）/ first token 50ms / context 16384**。decode 72 vs §1.2 表 Gen5(v81) 的 90.91——v79 同代差，**稳 NPU 档**（CPU 回退会掉到个位数）。
- **两个非阻塞坑**：① .pte magic `0x5678abcd` vs 实得 `0x2000000` 不符 → QnnContextCustomProtocol **RESTORE MODE 回退 level=1 重优化** → load 5.9s 偏慢（export 带 QNN context cache 可消，非正确性问题）；② **close() 残留**（GEN_OK 后 fbjni HybridData finalizer/模型线程不退出——第一次跑 150s「挂住」的真相＝推理 ~6-15s 早完成，但 close() 残留 + stdout 块缓冲，master 没看到 GEN_OK 就被 SIGTERM）。

---

## 二、AAR 来源与构建链（「拉 AAR」的判据）

> 教授指令「拉」= 拉 LuxiInfer 的 AAR。**结论：AAR 不是一处下载来的，是构建/拼装出来的。**（详见 `.luxi-probe/LUXIINFER-AAR调研.md`）

| 渠道 | 结果 |
|---|---|
| **GitHub release** | ❌ 只有 APK：v1.5.0 `LuxiInfer-v1.5.0.apk` 166.9MB / v1.0.0 184.8MB。无 .aar。 |
| **仓库源码树**（main 11296 条目） | ❌ 零 .aar（构建产物不入库，jniLibsDir 默认 `cmake-out-android-so/` 被 gitignore）。 |
| **Maven Central** | ⚠️ `org.pytorch:executorch-android-qnn` 到 **1.5.1**，但抽开验：**只 3.5MB / 2 库**（libexecutorch + libqnn_executorch_backend），classes.jar 仅上游基线（LlmModule/ExecuTorchRuntime），**无 QnnRuntime/Qwen35 模块、零 Hexagon skel** → 是 **base QNN 后端**，非完整 Qwen35 构建。 |
| **executorch_android gradle 模块** | ✅ 完整 AAR 由此构建：`com.android.library` → `bundleReleaseAar` → `executorch_android-release.aar`。 |
| **第二仓库 LuxiInfer-test** | ❌ 404（license URL 里的 `LuxiTech/LuxiInfer-test/blob/1.5.0/` 是死链/私有仓）。 |

### 2.1 AAR 构建链（executorch_android/build.gradle）

- 关键 gradle 属性：
  - `-PexecutorchQwen35Modules=dense,moe`（或只 dense / 只 moe）→ 选打包哪些 Qwen35 模块 + `bundleReleaseAar` 的 doLast 自动跑 `check_qwen35_aar.py` 校验。
  - `-PexecutorchJniLibsDir=<dir>`（默认 `../../../cmake-out-android-so/`）→ 预编译 native 库来源（libQnn* / libet_* / libexecutorch.so），**需先用 CMake 单独构建**。
  - `-DqnnVersion=` → `com.qualcomm.qti:qnn-runtime:$qnnVersion` 依赖。
- `copyQnnLicenses` 任务要 **`QNN_SDK_ROOT` 环境变量**（QAIRT SDK）→ 拷 LICENSE.pdf + QNN_NOTICE.txt 进 assets/licenses/qualcomm。
- 依赖：fbjni 0.7.0、soloader/nativeloader 0.10.5、core-ktx。`packaging.jniLibs.keepDebugSymbols += libQnn*.so / libet_qnnop*.so`（别 strip，保 skel 完整）。
- mavenPublishing → `org.pytorch:executorch-android[-flavor]:<version>`（**但发的只是 base flavor**，Qwen35 定制版没走 Maven）。

### 2.2 native 库构建（moe_build.sh，`examples/qualcomm/oss_scripts/moe/`）

- 要 **4 个 SDK 根**：`QNN_SDK_ROOT`（QAIRT 2.51.200.261021 Premium）+ `HEXAGON_SDK_ROOT`（6.7.0.0）+ `HEXAGON_TOOLS_ROOT`（21.0.04）+ `ANDROID_NDK_ROOT`（r28c 28.2.13676358）。
- `MOE_SOC_MODEL`（默认占位 SM8975，**N5 应填 SM8750**）→ `target.py` 映射 dsp_arch（v79）。
- Ninja + android.toolchain.cmake，arm64-v8a / android-28 / c++_static / Release，`MOE_BUILD_TOOLS=ON`。
- 产物 `build/moe/qwen35-35B-A3B/`：MoE runner + `libet_infer.so` + `libet_qnnop.so` + TARGET.json（runtime_layout 必须 `two_libraries`、native_profile=0 release、idle_power release）。
- `jni/moe/CMakeLists.txt` 读 TARGET.json 校验上述三项再链 JNI（`et_infer_jni`）。

### 2.3 check_qwen35_aar.py（AAR 内容清单 = 集成验收判据）

AAR = zip：`jni/arm64-v8a/*.so` + `classes.jar` + `assets/licenses/qualcomm/`。**必需 native 库**：
- 公共：`libqnn_executorch_backend.so`(arm64) / `libQnnHtp.so` / `libQnnSystem.so` / `libQnnHtpPrepare.so`
- dense：`libexecutorch.so` / `libQnnDeltaNetOpPackage.so` / `libQnnDeltaNetOpPackage_HTP.so`(Hexagon)
- moe：`libet_infer.so`(Hexagon) / `libet_qnnop.so`(Hexagon)
- 每 target：`libQnnHtpV{arch}Stub.so`(arm64) + `libQnnHtpV{arch}Skel.so`(Hexagon)

**Hexagon ISA target ∈ {79, 81, 85}**；双芯片 AAR（sm8750-sm8850）必须恰为 **{79, 81}**。ELF 校验：arm64=(2,183)、Hexagon=(1,164)、**16KB 页对齐**（Android 15+）。Java API 必在：QnnChatSettings / QnnRuntime / QnnRuntime$DeviceInfo（+dense: LlmModule/Qwen35DenseModule；+moe: Qwen35MoeModule）。

---

## 三、APK 抽取验证（路③ 拼装拿库）

`LuxiInfer-v1.5.0.apk` 175009875 bytes（与 release 一致）→ `lib/arm64-v8a/` **25 库 / 170.7 MB**：

| 类别 | 库（v79 = N5） |
|---|---|
| **MoE 推理** | `libet_infer_v79.so`(2.4M) + `libet_infer_v81.so`；`libet_qnnop_v79.so`(580K) + `libet_qnnop_v81.so` |
| **DeltaNet 算子** | `libQnnDeltaNetOpPackage.so`(8.6K) + `_HTP_v79.so`(520K) + `_HTP_v81.so` |
| **QNN HTP** | `libQnnHtp.so`(4.1M) + `libQnnSystem.so`(4.1M) + **`libQnnHtpPrepare.so`(88M，最大头)** |
| **skel+stub** | `libQnnHtpV79Skel.so`(13.2M) + `V79.so`(13.6M) + `V79Stub.so`(802K)；`V81Skel/V81/V81Stub` |
| **后端桥** | `libexecutorch.so`(7.7M) + `libqnn_executorch_backend.so`(1.2M) |
| **加餐 MNN** | `libMNN.so`(7.1M) + `libmnnllmapp.so`(448K)——CPU/GPU 兜底/视觉预处理 |
| **杂项** | `libc++_shared.so` / `libfbjni.so` / `libimage_processing_util_jni.so` / `libsecurityguard.so`(342K，license 校验) / `libandroidx.graphics.path.so` |

- **Java API 在 classes3.dex + classes9.dex**：`QnnRuntime`(+$DeviceInfo+$IA) / `QnnChatSettings` / `Qwen35DenseModule`(+$Callback+$Config) / `Qwen35MoeModule`(+$Callback+$Config+$Stream) 全套。字符串常量：`hybrid_llama_qnn.pte` / `hybrid_llama_qnn_0917_18.pte`（带日期戳的模型版本）/ `model.pte` / `LuxiLLM 1.7B (NPU)` / `MoE model.pte not found:`。
- **license 资产**：`assets/licenses/qualcomm/LICENSE.pdf`(147K) + `QNN_NOTICE.txt`(130K)。
- **模型 .pte 不在 APK**（assets 只有 license，无 .pte）→ **App 运行时下载**（LuxiLLM 1.7B / Qwen3.5 / Qwen3.6-35B）。

### 3.1 路③ 最省集成（避开 4-SDK 源码构建）

```
QCode build.gradle
  ├─ Maven: org.pytorch:executorch-android-qnn:1.5.1        （base 后端 + LlmModule 基线 + libqnn_executorch_backend）
  ├─ 从 APK 抽的 Qwen35 native .so 塞 jniLibs               （libet_*_v79/v81 / DeltaNet / QnnHtpV79*/V81* / QnnHtpPrepare / QnnHtp / QnnSystem）
  └─ 仓库 4 个 .java 编译                                    （QnnRuntime / Qwen35DenseModule / Qwen35MoeModule / QnnChatSettings）
  = 完整 Qwen35 运行时（v79 N5），不用 QAIRT+Hexagon SDK+Hexagon Tools+NDK 四件套
```

> **取数**：APK 已在 `.luxi-probe/apk/LuxiInfer-v1.5.0.apk`。`unzip 'lib/arm64-v8a/*.so'` 抽 native；Java 用仓库 `extension/android/executorch_android/src/main/java/org/pytorch/executorch/extension/llm/` 的 .java（干净，不必反编译 dex）。**落点**仿 mihomo：`android/prebuilts/jniLibs/arm64-v8a/` + `tools/fetch-luxiinfter.py`（抽 APK + 记 sha256 lock）。

---

## 四、JNI API（QCode 路 A 要包的）

### 4.1 QnnRuntime（探测 + 库解析）

```java
static { System.loadLibrary("qnn_executorch_backend"); }
QnnRuntime.detect() → DeviceInfo { socModel, htpArch, androidAbi, runtimeVersion }  // 下载模型前就能调（先探 SoC 再选 .pte 版本）
QnnRuntime.moeLibraryNative(dir)  // static native，解析 MoE 库路径
```

### 4.2 Qwen35DenseModule（Dense 0.8B/2B/1.7B，fbjni HybridData）

```java
Config(modelDirectory, nativeLibraryDirectory)  // 自动派生 4 路径：
  // hybrid_llama_qnn.pte(decoder) / tok_embedding_qnn.pte(embedding) / vision_encoder_qnn.pte(encoder) / tokenizer.json
// Config 字段：systemPrompt(默认「你是一个有帮助的人工智能助手。」) / contextLength(0=逻辑 prefill 容量) / repetitionPenalty(1.0) / imageHeight/Width(448)
new Qwen35DenseModule(config[, QnnChatSettings])  // 构造：ExecuTorchRuntime.getRuntime() + isAvailableNative() + 4 路径 validateFilePath + initHybrid(...)
generate(prompt, count, temperature, thinking, Callback) → stats JSON
generateWithImage(image, prompt, count, temperature, thinking, Callback)
stop() / resetContext()  // 清 KV/GDN 历史留缓冲 / close()
// Callback { onResult(String text); onStats(String json) }
```

### 4.3 Qwen35MoeModule（MoE Qwen3.6-35B-A3B，handle-based long）

```java
Config 两形态：
  // 全量 (modelDirectory, sharedWeightsDirectory, tokenizerPath, workspaceDirectory, nativeLibraryDirectory)
  //       systemPrompt(null=继承/""=覆盖) / contextLength(0=继承) / expertsPerLayer(0=派生) / enableVision(默认 true)
  // 单 PTE (modelPte, workspaceDirectory, nativeLibraryDirectory)  // 从元数据推 context/expert 槽
new Qwen35MoeModule(config[, QnnChatSettings])  // System.load(QnnRuntime.moeLibraryNative(nativeLibDir)) + createWithSamplingNative(...)
load()            // 两阶段：加载 QNN 图 + 专家缓冲（不耗 token）
generate(prompt, maxNewTokens, temperature, thinking, Callback) → stats  // 复用 context/KV/experts 直到 close()
generateWithImage(...)  // 内部跑常驻视觉编码器
stop()  // 线程安全，decode 步间检查 / resetContext() / close()  // 幂等，join 模型线程
// Stream 内部类做 UTF-8 字节流（BPE 可跨 token 切 UTF-8 字符，JNI 传字节不用 NewStringUTF → 中文/增补字符存活）
```

### 4.4 线程模型（铁律）

- **构造 / generate 在后台线程，回调在调用线程**；`generate` 期间不许重入（`running != null` 抛 "Generation is already running"）。
- **一进程一实例**；**不许并发跑另一个 QNN 模型**（Dense 和 MoE 不能同进程并存）。
- MoE 的 `workspaceDirectory` 用 **app 私有 cache 目录**（bundled PTE 内部解包缓存）。

---

## 五、模型（.pte 包 + 下载/导出）

### 5.1 模型清单

| 模型 | 类型 | 尺寸 | 源 | 备注 |
|---|---|---|---|---|
| **LuxiLLM-1.7B** | Dense | ~1.59 GB | **闭源 AAR**（App 内置下载） | decode 56.21 |
| Qwen3.5-0.8B | Dense | ~767 MB | App 下载 / HF | decode 90.91（最快） |
| Qwen3.5-2B | Dense | ~1.8 GB | App 下载 / HF | decode 51.51 |
| Qwen3-1.7B | Dense | — | App 下载 | decode 43.24 |
| **Qwen3.6-35B-A3B** | **MoE** | ~10.9 GB | App 下载 | decode 14.26（无投机），峰值 RAM ~5GB |

### 5.2 .pte 包布局

- **Dense**（Qwen35DenseModule 要 4 文件）：`hybrid_llama_qnn.pte` + `tok_embedding_qnn.pte` + `vision_encoder_qnn.pte` + `tokenizer.json`。
- **MoE**（Qwen35MoeModule 单文件）：`model.pte`（内含 plans/ + shared-model/ + banks/indices/ 的 2-bit 专家，打开时解包进 workspaceDirectory 缓存）。
- 仓库里 `oss_scripts/llama/artifacts/stories260k_hybrid_llama_qnn.pte`（1.35MB）是 **tinyllamas demo 件**（导出验证用），非真模型。

### 5.3 导出（per-SoC，要设备在线）

> **关键约束**：.pte 是 **per-SoC 导出**（HTP 捕获门控查找表绑硬件），**导出时目标手机必须在线**（`--device ${SERIAL_NUM}`）+ 主机 RAM 大（hybrid 模式 LLAMA3.2-1B 要 **80-100GB** 内存+swap；内存紧改 `--model_mode kv` 去 `--prefill_ar_len`）。

```sh
# Dense 导出（examples/qualcomm/oss_scripts/llama/llama.py）
python examples/qualcomm/oss_scripts/llama/llama.py \
  --build_folder build-android --device <N5_SERIAL> --soc_model SM8750 \
  --checkpoint <consolidated.pth> --params params.json --tokenizer_model <tok> \
  --decoder_model qwen3.5-2b --model_mode hybrid --prefill_ar_len 128 \
  --max_seq_len 1024 --calib_tasks wikitext --calib_limit 1
# MoE 导出（examples/qualcomm/oss_scripts/moe/）→ model.pte（plans/ + shared-model/ + banks/indices/ 2-bit 专家）
```

- **QCode 侧不自导出**（工具链重 + 主机 100GB + 设备在线）——模型走 **App 预编译下载源**（luxiinfer.cn / ModelScope / HF），或 **master 上导好推 N5**（`files/models/`）。导出是 L 梯队的进阶验证项（备一个自导出模型做基准）。

---

## 六、QCode 集成架构

### 6.0 跨进程关键点（LuxiInfer vs mihomo/MobiInfer 的本质区别）

> mihomo/ssh/browser/python 的 bridge 都是 **:engine Node spawn 独立可执行子进程**（files/bin 符号链接）。**LuxiInfer 路 A 的 AAR JNI 不是子进程——是 `System.loadLibrary` 进 Android app 进程的 Java 库**。而 MCP server（mcp-luxiinfer）跑在 :engine Node 里。**所以推理服务必须在 Kotlin/Java 进程（:main 或新 :luxiinfer），:engine 的 bridge 通过本地端点（127.0.0.1:PORT）调它**——像 mcp-mihomo 包 Clash API :9090 那样，只是「daemon」从 Go 二进制换成 Kotlin 服务。

```
:main (Kotlin/Compose UI)
  └─ LuxiInfer 推理服务（持 resident Qwen35DenseModule/Qwen35MoeModule）
       └─ 暴露 OpenAI 兼容端点 127.0.0.1:PORT/v1（chat/completions + /v1/models）
            ▲                                    │
            │ 本地 HTTP                          │ AAR JNI（QnnRuntime.detect + generate）
            │                                    ▼
:engine (Node 前台服务) ── mcp-luxiinfer bridge ── Hexagon NPU (v79, FastRPC→cDSP)
  └─ MCP server.mjs（stdio，包推理服务端点）
```

### 6.1 模块 `engine/modules/luxiinfter/index.mjs`（marker `QCODE_LUXIINFER`）

照 mihomo 模块模子（`engine/modules/mihomo/index.mjs`）：

```js
export const module = {
  id: "luxiinfter",
  name: "LuxiInfer NPU 推理",
  kind: "bridge",            // 起 Kotlin 推理服务 + 登记 MCP（bridge 是 thin client，不调 NPU）
  order: 26,                 // mihomo 25 之后
  marker: "QCODE_LUXIINFER",
  switchable: true,
  reason: "端侧 Qwen3.5/3.6 NPU 推理（ExecuTorch+QNN，Hexagon v79）——agent 的本地模型后端",
  revoke: "删 modules/luxiinfter/ + build-engine 的 luxiinfter/ + gradle 的 Qwen35 native .so",
  tools: ["luxiinfer_detect", "luxiinfer_models", "luxiinfer_load", "luxiinfer_chat", "luxiinfer_generate", "luxiinfer_stats", "luxiinfer_stop", "luxiinfer_reset"],
  mcpServer: "qcode_luxiinfter",
  env: { QCODE_LUXIINFER_ENABLED: "0", LUXIINFER_PORT: "<PORT>" },
  start: async ({ home, nodeBin, engineDir, env, log }) => {
    const { registerLuxiInferServer } = await import("../../luxiinfter/register.mjs");
    registerLuxiInferServer({ home, nodeBin, engineDir, log });   // 登记 MCP（幂等）
    if (env.QCODE_LUXIINFER_ENABLED !== "1") {
      log("luxiinfter: 开关关着，只登记 MCP——设置页打开后重启引擎生效");
      return { started: false, port: null };
    }
    // 通知 :main 侧 Kotlin 推理服务起（AAR JNI load 模型 + 暴露 :PORT/v1），轮询就绪
    const { startLuxiInfer } = await import("../../luxiinfter/bridge.mjs");
    return startLuxiInfer({ home, engineDir, log });
  },
};
```

> **Kotlin 侧对应**：`EngineModules.kt` 加 `LUXIINFER = EngineModuleSwitch(id="luxiinfter", marker="QCODE_LUXIINFER", prefsKey="luxiinfter_enabled", default=false)` 进 switches（真开关 3→4）；`PermissionsSection.kt` 加 LuxiInfer 开关行（照 mihomo/SSH 范式）；:main 侧一个 `LuxiInferService`（Kotlin，持 Qwen35 模块 + 暴露 :PORT/v1）。

### 6.2 mcp-luxiinfer 四件套（照 mihomo 模子）

| 文件 | 作用 |
|---|---|
| `engine/luxiinfter/index.mjs` | server 逻辑：`connection()`（env `ZCODE_LUXIINFER_URL`/`PORT` 优先 + 默认 `127.0.0.1:<PORT>`）+ OpenAI 兼容客户端（fetch :PORT/v1）+ 8 工具 + `run()` 派发 + `export TOOLS` + `AUTO_APPROVED`（免确认列表，`luxiinfer_load` 重载模型要确认） |
| `engine/luxiinfter/server.mjs` | stdio MCP 壳（readline + JSON-RPC initialize/ping/tools/list/tools/call，serverInfo name `qcode-luxiinfter`）——**逐字照 mihomo/server.mjs** |
| `engine/luxiinfter/register.mjs` | `registerLuxiInferServer`（registerMcpServer + `seedLuxiInferConfig` 写 `~/.zcode/luxiinfter.json` + `withApprovedTools` 免确认）——照 mihomo/register.mjs |
| `engine/luxiinfter/bridge.mjs` | `startLuxiInfer`：通知 :main Kotlin 服务起（或经 engine-status/WS 握手）+ `waitReady(log)` 轮询 :PORT/v1/models + 返回 `{started, port, model, backend}`——照 mihomo/bridge.mjs 的 waitCtrl |

### 6.3 八个工具

| 工具 | 干什么 | 典型场合 |
|---|---|---|
| `luxiinfer_detect` | `QnnRuntime.detect()` → socModel/htpArch/runtimeVersion | 探 N5 是不是 v79、NPU 可不可达（**下载模型前先探**） |
| `luxiinfer_models` | 列已下载模型（files/models/）+ 尺寸/类型 | 看有哪些 .pte |
| `luxiinfer_load` | 选模型（Dense 4 文件 / MoE model.pte）+ contextLength/systemPrompt | 切模型（**重载，要确认**） |
| `luxiinfer_chat` | 多轮对话（resident，复用 context/KV/experts） | agent 当本地模型后端 |
| `luxiinfer_generate` | 单轮 generate（prompt + maxNewTokens + temperature） | 一次性补全 |
| `luxiinfer_stats` | prefill/decode tok/s + RAM 峰值 | 基准/调优 |
| `luxiinfer_stop` | 停当前 generate（线程安全，decode 步间检查） | 打断长生成 |
| `luxiinfer_reset` | `resetContext()` 清历史留缓冲 | 新会话不重载模型 |

### 6.4 三条 MCP 接法（仿 MobiInfer 路 A/B）

- **路 A · mcp-luxiinfer 专用（推荐）**：包上表 8 工具（detect/models/load/chat/stats/stop/reset）——LuxiInfer 特有面全暴露（SoC 探测 / Dense·MoE 切换 / 专家缓冲 reset）。
- **路 B · OpenAI provider 复用（最省）**：Kotlin 推理服务暴露 **OpenAI 兼容** `:PORT/v1/chat/completions` → 克隆 `qwen-provider.mjs`（baseUrl `http://127.0.0.1:PORT/v1`，api type `openai-chat-completions`）预置本地供应商，模型进 `personalModelIds` + `providerModelRules`——**agent 在模型列表里直接选 LuxiInfer 的 Qwen3.5/3.6**（同 strata/v100 那条路，离线本地后端）。
- **路 C · CLI runner（export/benchmark 验证）**：bundle `multimodal_runner`/MoE runner + QNN libs 进 nativeLibraryDir，:engine spawn（照 startMihomo）——**一次性 CLI**（每 turn 重载 NPU，延迟差），只用于**导出验证/基准测试**，不作常驻 chat。

> **推荐**：**路 A 为主 + 路 B 作端点形态**——Kotlin 推理服务暴露 OpenAI 兼容端点，则 mcp-luxiinfer（专用工具）和 qwen-provider（模型列表复用）**两条都能接同一端点**。路 C 留作 export/benchmark。

### 6.5 模型管理 + 内存预算 + 闲置停

- 模型 .pte 落 `files/home/.cache/luxiinfter/models/<名字>/`（或 `files/models/`），**不进 APK**（数 GB-10.9GB）。下载源国内走 hf-mirror.com / ModelScope / luxiinfer.cn。设置页加「LuxiInfer 模型管理」（照 mihomo 开关行 + 模型下载进度）。
- **内存**：MoE 35B 峰值 ~5GB（2-bit 专家量化 + 动态专家调度）——N5 16GB 与 QCode ~4.3GB 并存**宽裕**（vs MobiInfer 12GB 紧）。Dense 0.8B/2B 更轻（<2GB）。
- **闲置停**：switchable + 闲置停（照 mihomo/MiniCPM5 §1.5 / 0003 空闲回收）——默认关按需拉（省 NPU + 内存），开则 Kotlin 服务 load 模型常驻。`close()` 释放（join 模型线程）。

---

## 七、梯队与路线（仿 MobiInfer N1-N7，接 mihomo/MiniCPM5 文档的 M/L 梯队）

| 梯队 | 工作项 | 落点 | 代价 | 依赖 |
|---|---|---|---|---|
| **🔴 L1** | fetch-luxiinfter 拿库（APK 抽 Qwen35 native .so + Maven base + 仓库 4 .java）进 nativeLibraryDir + gradle（useLegacyPackaging/keepDebugSymbols/abiFilters arm64-v8a）+ Manifest `uses-native-library libcdsprpc.so` | tools/fetch-luxiinfter + android/prebuilts/jniLibs + build.gradle.kts + AndroidManifest | 1 天 | APK（已下） |
| **🟡 L2** | **N5 真机 FastRPC 探测**：装 APK 或抽库，`QnnRuntime.detect()` 看 socModel/htpArch 回不回 SM8750/v79，坐实 untrusted_app→cDSP 可达 | N5（8 Elite v79） | 0.5 天 | L1 |
| **🔴 L3** | **Kotlin 推理服务**（:main 或 :luxiinfer 进程）：持 Qwen35DenseModule/Qwen35MoeModule + 暴露 OpenAI 兼容 `:PORT/v1`（chat/completions + /v1/models） | android/.../luxiinfter/LuxiInferService.kt | 1-2 天 | L1 + 模型 |
| **🔴 L4** | **mcp-luxiinfer 四件套**（index/server/register/bridge）+ 模块 `engine/modules/luxiinfter`（marker QCODE_LUXIINFER）+ EngineModules.kt 开关 + PermissionsSection 开关行 + SKILL.md | engine/luxiinfter/ + engine/modules/luxiinfter/ + Kotlin | 1-2 天 | L3 |
| **🟡 L5** | 模型下载器（照 ModelInfo 目录 + 下载源 + SHA256）+ 设置页模型管理 | engine/luxiinfter/ + 设置页 | 1 天 | L3 |
| **🟢 L6** | 路 B qwen-provider 克隆（baseUrl :PORT/v1，模型进 personalModelIds）——agent 模型列表直接选 LuxiInfer | engine/qwen-provider.mjs 克隆 | 0.5 天 | L3 |
| **🟢 L7** | 路 C CLI runner（export/benchmark 验证）+ 自导出一个 Dense .pte 做基准 | tools/ + N5 | 1 天 | L1 |

**建议顺序**：**L1（拿库，APK 已下最省）→ L2（N5 FastRPC 探测坐实 v79，半天）→ L3（Kotlin 推理服务，OpenAI 端点）→ L4（mcp-luxiinfer 四件套 + 模块 + 开关）→ L5（模型下载）→ L6（provider 复用）→ L7（runner 基准）**。若 L3 的 Kotlin 服务太硬，**先走 L7（CLI runner spawn，照 mihomo bridge 模子最熟）** 把链路跑通，resident JNI 作进阶。

---

## 八、风险与待确认

1. **模型 .pte 下载源（最大坎）**：.pte per-SoC 导出要设备在线 + 主机 ~100GB RAM——QCode 侧不自导出，**靠 App 预编译下载源**（luxiinfer.cn / ModelScope / HF）。**待确认**：App 的模型下载 URL 形态（一键下载落到哪、能否直链拉 SM8750 版 .pte）。
2. **跨进程 IPC 形态**：Kotlin 推理服务（:main）↔ :engine mcp-luxiinfer bridge 怎么通信——本地 HTTP（:PORT/v1，最简，OpenAI 兼容顺便喂 provider）/ Unix socket / AIDL / ContentProvider。**推荐本地 HTTP**（与路 B provider 复用同端点）。
3. **NPU 库挤哪个进程**：AAR JNI 的 libet_*/libQnnHtp*（170MB）加载进 :main（UI 进程，内存挤界面）还是新起 :luxiinfer 进程（隔离，但多一进程）。**待确认**：QCode 现有进程模型 + 是否值得为 NPU 单开进程。
4. **Dense vs MoE 不能同进程并存**：JNI 铁律「一进程一实例，不并发跑两个 QNN 模型」——Qwen35DenseModule 和 Qwen35MoeModule 要切换得 close 一个再 load 另一个（luxiinfer_load 重载，免确认列表里要它）。
5. **MoE decode 14.26 无投机**：比 MobiInfer Qwen4-35B v79 ~18 tok/s 略低（LuxiInfer 当前无 LES/DSpark）——想要 35B 更快得等 LuxiInfer 加投机，或选 MobiInfer。**Dense 小模型 LuxiInfer 明显快**（0.8B/2B decode 51-90）。
6. **license LicenseRef-LuxiTech-NC 非商用**：每文件头 SPDX + 「商用须书面授权 luxitech.cn」——QCode 个人用 OK；商用集成须授权。executorch_android 本体 Meta BSD-3。AAR 内带 license 资产（qualcomm LICENSE.pdf + LuxiTech-NC.txt）。
7. **APK 抽库的 Java 层**：native .so 能干净抽（路③），但 Java API 在 classes.dex（要反编译）——**用仓库 4 个 .java 源码编译更干净**（QnnRuntime/Qwen35DenseModule/Qwen35MoeModule/QnnChatSettings，已确认在 extension/android/executorch_android/src/main/java/.../llm/）。
8. **MNN 兜底**：APK 塞了 libMNN.so——非骁龙/无 NPU 设备可能走 MNN CPU/GPU 回退（N5 有 v79 用不上，但跨设备分发是加分项）。
9. **与 strata/qwen-provider 的关系**：LuxiInfer 离线本地 NPU vs qwen-local（v100 strata :8090）/ master-local（:8081）在线——模型选择优先级 + 离线/在线切换（路 B provider 复用要理清三家共存）。

---

## 九、待拍板（秦教授）

> 2026-12-13 补：**L2（N5 FastRPC 探测）已被探针 harness 做掉**（detect PROBE_OK SM8750/v79 + genprobe GEN_OK decode 72，见 §1.3）；①-④ 四个非阻塞坑逐项调查完（见 `.luxi-probe/n5/N5-实测-20261213.md` §十）。下表「推荐」列据此填。

| # | 决策点 | 选项 | 推荐（据 N5 实测 + ①-④） |
|---|---|---|---|
| 1 | 先啃哪条 | L1 拿库 + L2 N5 探测 / L7 CLI runner 先跑通 | **L1 拿库**——L2 已被探针 harness 做掉（detect+genprobe 真机验过），路 A 成立；L1 把 luxi-libs 25 库 + Maven base + 4 .java 正式落进 nativeLibraryDir |
| 2 | MCP 接法 | 路 A 专用（8 工具） / 路 B provider 复用 / A+B 同端点 | **A+B 同端点**——Kotlin 推理服务暴露 OpenAI 兼容 `:PORT/v1`，mcp-luxiinfer 专用工具 + qwen-provider 克隆都接同一端点 |
| 3 | 推理服务进程 | :main（挤 UI 内存） / 新 :luxiinfer 进程 | **:luxiinfer 新进程**——NPU 库 170MB + 模型 GB 级（0.8B ~1GB / 35B ~5GB），隔离 :main UI；照 :engine/:python 的进程范式 |
| 4 | 模型档 | Qwen3.5-2B（先验链路） / LuxiLLM-1.7B / Qwen3.6-35B MoE | **Qwen3.5-0.8B 先验链路（N5 已 staged，decode 72）→ 2B/35B MoE 进阶**——0.8B 已在 N5 跑通 GEN_OK，最省 |
| 5 | 模型来源 | App 预编译下载源 / master 导好推 / 自导出 | **App 预编译下载源**——N5 上 `aliyun.sh` 带 HTTPS_PROXY=18080 暗示从 OSS 下；待确认下载 URL 形态 |
| 6 | 常驻 vs 按需 | 默认关按需 / 常开 | **默认关按需**（照 mihomo，省 NPU + 内存；开则 :luxiinfer 进程 load 模型常驻） |
| 7 | LuxiInfer vs MobiInfer | LuxiInfer 先做 / MobiInfer 先做 / 并存 | **LuxiInfer 先做**——N5 官方适配（无 MobiInfer v79 社区警告）+ GEN_OK 真机已验 + RAM 轻（5GB）+ Dense 快；MobiInfer 作 MoE 35B 投机（LES/DSpark ~18 vs 14.26）备选 |
| 8 | 设计文档归属 | 独立 / 并入 MobiInfer 作 §bis | **独立**（已成文，MobiInfer 文档加了交叉引用指针） |

> **①-④ 修复落点**（fold 进 L 梯队）：① .pte context cache = 导出侧（模型源 ship cached .pte，消 5.9s 重优化）；② close() = Kotlin 服务 shutdown `close()` + `System.exit(0)`（fbjni HybridData Dest 非 daemon）；③ ContentCopy = Android 17 attribution 修正或绕过 FileProvider（adb push / aliyun 下载）；④ authorized_keys = `ssh-bridge.mjs` 像 seed host keys 一样 **seed authorized_keys**（从持久化公钥源，扛住 QCode 更新重置；推荐设置页管公钥 → 存配置 → ssh-bridge 启动 seed）。

---

## 十、下一步实施计划（L1/L2 已收关 → L3-L7）

> **L1 拿库**（commit be0e76e：fetch-luxiinfter.py 抽 21 库 + 5 .java + gradle keepDebugSymbols/deps + Manifest uses-native-library，assembleDebug 266.9MB 验过）+ **L2 N5 探测**（commit e16f457/4318b26：detect PROBE_OK SM8750/v79 + genprobe GEN_OK decode 72）已完成。模板 = QCode 现有 **Python bridge**（`:python` 独立进程 + `python-bridge.mjs` relay socket + `AppModel.bindPythonService` **B 懒起**）。**L3 桥法定 (a) OpenAI HTTP `:PORT/v1`**——路 A mcp-luxiinfer 与路 B qwen-provider 调同一端点（比 relay socket 省、路 B 直用）。

### L3 · Kotlin 推理服务（`:luxiinfer` 进程）

| 件 | 照搬模板 | 内容 |
|---|---|---|
| `LuxiInferService.kt` | `PythonService.kt` | `process=":luxiinfer"`，onBind/onStartCommand 收 EXTRA_PORT/TOKEN → `LuxiInferHost.start()`。:main 绑着（BIND_AUTO_CREATE），**引擎重启换端口靠 onStartCommand 接住**（python-bridge 2026-12-08 实锤：只 onBind 不够） |
| `LuxiInferHost.kt` | `PythonHost.kt` | 持 `Qwen35DenseModule`/`Qwen35MoeModule`（JNI 模块已在 app 源码 `org.pytorch.executorch.extension.llm`）+ 加载模型 .pte（`files/models/<name>/`）+ **暴露 OpenAI 兼容 HTTP `:PORT/v1`**（`/chat/completions` + `/v1/models`）。HTTP server 用 NanoHTTPD（或 raw ServerSocket）。**JNI generate 在 worker thread**（线程铁律：构造/generate 后台线程、回调调用线程、一进程一实例） |
| 模型 .pte | — | `files/models/qwen35-08b/`（N5 已 staged 的 4 .pte 经 ssh/adb 推过去，或 App 下载源） |
| `AppModel.bindLuxiInferService` | `bindPythonService` | **B 懒起**：首次 `luxiinfer_chat`（桥写 `files/home/.zcode/luxiinfter-wanted`）才绑，省 NPU 库 170MB + 模型内存常驻 |
| `EngineModules.kt` LUXIINFER + `EngineEnv.kt` | SSH/MIHOMO switch | marker `QCODE_LUXIINFER` / prefsKey `luxiinfter_enabled` / default false / env `QCODE_LUXIINFER_ENABLED` |

### L4 · mcp-luxiinfer 四件套（`:engine` 侧）

| 件 | 照搬模板 | 内容 |
|---|---|---|
| `engine/luxiinfter/index.mjs` | `mihomo/index.mjs` | connection（env ZCODE_LUXIINFER_URL/PORT）+ OpenAI 客户端（fetch :PORT/v1）+ **8 工具**（detect/models/load/chat/generate/stats/stop/reset）+ run 派发 + export TOOLS/AUTO_APPROVED（`luxiinfer_load` 重载要确认） |
| `engine/luxiinfter/server.mjs` | `mihomo/server.mjs` | stdio MCP 壳（JSON-RPC initialize/ping/tools/list/tools/call，serverInfo `qcode-luxiinfter`） |
| `engine/luxiinfter/register.mjs` | `mihomo/register.mjs` | registerLuxiInferServer（registerMcpServer `qcode_luxiinfter` + seedLuxiInferConfig + withApprovedTools） |
| `engine/luxiinfter/bridge.mjs` | `mihomo/bridge.mjs` | startLuxiInfer——writeStatus `luxiinferBridge{port,token}` 通知 :main 起服务 + 轮询 :PORT/v1/models 验证就绪 |
| `engine/modules/luxiinfter/index.mjs` | `modules/mihomo` | kind=bridge order=26 marker QCODE_LUXIINFER switchable tools=[8] mcpServer=qcode_luxiinfter |
| Kotlin 接线 | mihomo 开关行 | `EngineModules.kt` LUXIINFER（真开关 3→4）+ `PermissionsSection.kt` LuxiInfer 开关行（照 mihomo/SSH 范式）+ `Texts.kt` PERMISSION_LUXIINFER_* + `main.mjs` writeStatus += luxiinferBridge |
| 守卫 + 技能 | mihomo 那次 | `engine/skills/luxiinfter/SKILL.md`（8 工具用法 + 判据 + 排障）+ `build-engine.mjs` cp luxiinfter/ + `test-modules.mjs`（断言 1 模块 11→12 / 断言 5 bridge 4→5 / 断言 6 tools）+ `test-builtin-skills.cjs` EXPECTED 12→13 |

### L5-L7

- **L5 模型下载器**：照 ModelInfo 目录 + 下载源（App 预编译 .pte，aliyun OSS / hf-mirror / ModelScope）+ SHA256 校验 + 设置页模型管理（下载进度），落 `files/models/<name>/`。
- **L6 qwen-provider 复用（路 B）**：克隆 `engine/qwen-provider.mjs`（baseUrl `http://127.0.0.1:PORT/v1`，api openai-chat-completions）→ 预置 LuxiInfer 本地供应商，模型进 personalModelIds + providerModelRules——agent 模型列表直接选 Qwen3.5/3.6（同 strata/v100 那条路，离线本地 NPU 后端）。
- **L7 CLI runner（export/benchmark）**：bundle `multimodal_runner`/MoE runner + 自导出一个 Dense .pte 做基准（per-SoC SM8750，设备在线 + 主机工具链）。一次性 CLI（非 resident），只验证/基准。

### 顺序 + 验证 + 风险

- **顺序**：**L3 → L4 → L5 → L6 → L7**。L3（Kotlin 服务 :luxiinfer + OpenAI HTTP）是地基；L4（mcp 四件套 + 模块 + 开关）包它；L5 模型下载；L6 provider 复用；L7 runner 基准。
- **每步验证**：L3 `compileDebugKotlin` + :luxiinfer 进程起 + `curl :PORT/v1/models`；L4 `test-modules` + `assembleDebug` + N5 推 APK + 设置页开开关 + mcp 8 工具；L5 模型下载落 files/models；L6 agent 模型列表选 LuxiInfer；L7 runner benchmark。
- **风险**（接 §八）：L3 的 Kotlin HTTP server 选型（NanoHTTPD vs raw）+ JNI generate 的 worker thread 接线 + 模型 .pte 路径；L4 的 bridge 跨进程（:engine 通知 :main 起 :luxiinfer 服务，照 python-wanted 懒起）；**Dense/MoE 不能同进程并存**（load 切换得 close 一个再 load 另一个，luxiinfer_load 重载免确认列表里要它）。

---

## 附：先例与依据索引

- **上游仓库**：`LuxiTech/LuxiInfer`（main，⭐47）· `extension/android/executorch_android/`（AAR 源模块：QnnRuntime.java / Qwen35DenseModule.java / Qwen35MoeModule.java / check_qwen35_aar.py / build.gradle）· `extension/android/jni/{dense,moe}/`（JNI：session.cpp / jni_layer.cpp / CMakeLists）· `examples/qualcomm/oss_scripts/{llama,moe}/`（导出/运行/量化管线，llama README 662 行）· `examples/qualcomm/qnn-htp-test/`（FastRPC 可行性 app，S23 实测）· `examples/models/qwen3_5_moe/`（qwen35_moe_engine）。
- **Maven**：`org.pytorch:executorch-android-qnn:1.5.1`（base QNN 后端）· `com.qualcomm.qti:qnn-runtime:2.44.0`（QNN 运行库，含 V68-V81 skel）。
- **release**：`LuxiInfer-v1.5.0.apk` 175009875 bytes（25 native 库 / 170.7MB，v79+v81 双芯片）→ `.luxi-probe/apk/`。
- **调研档案**：`.luxi-probe/LUXIINFER-AAR调研.md`（153 行，AAR 三处渠道 + JNI API + APK 抽取验证 + 路③ 清单）。
- **OV 记忆**：`events/2026-12-12/MobiInfer 内置服务设计规格定稿.md`（路 A/B + N1-N7 梯队）· `entities/程序/qcode_mihomo_mcp.md`（四件套架构模板）· `events/2026-12-12/MiniCPM5 内置文档加 MobiInfer 交叉引用.md`（共享地基）。
- **项目内**：`内置服务-MobiInfer-NPU运行时-设计规格.md`（同 NPU 第二运行时，结构模板）· `内置服务-mihomo与MiniCPM5-设计规格.md`（共享地基 §一）· `engine/qwen-provider.mjs`（133 行，OpenAI provider 预置模板，路 B）· `engine/mihomo/{index,server,register,bridge}.mjs` + `engine/modules/mihomo/index.mjs`（四件套代码模板）· `EngineModules.kt`（开关三类表）· `docs/02:302`（nativeLibraryDir exec 约束）· `tools/fetch-mihomo.py`（fetch 脚本模板，路③ 抽 APK 改造）。