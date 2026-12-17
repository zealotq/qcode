# 内置服务设计：mihomo 外网代理 + MiniCPM5 本地模型

> **缘起（2026-12-12 秦教授两问）**：① mihomo 能否内置，放到插件或者 MCP；② MiniCPM5-15B-A2.5B 能否内置成 MCP，哪个量化版本好。
> 本文是这两条的设计规格——把「外网代理」和「本地小模型」两样 on-device 能力内置进 QCode，让智能体既能走代理出外网、又能调本地模型。仿 [`docs/06`](../06-工具链.md) §九 的梯队表收口。
>
> **结论速览**：两条都能做，且都**不是 MCP App 插件、而是「bridge 模块 + MCP 服务」**——mihomo 包 Clash RESTful API、MiniCPM5 包 llama-server 的 OpenAI 兼容 API。QCode 已有三条现成路子可抄：`qwen-provider`（供应商预置）、`openviking`（HTTP 服务包装成 stdio MCP）、`ssh`/`browser`/`python`（bridge 模块起后台进程）。

---

## 〇、定位与现有集成的关系

QCode 的模型/网络现状：

- **模型供应商**：`engine/qwen-provider.mjs`（模块 `qwen-provider`，kind=prepare，marker `QCODE_QWEN`）预置 **Qwen4-35B-A3B 去审核版**，走 Tailscale 连 v100 节点的 LiteLLM 网关（`http://100.66.84.6:8090/v1`，模型 ID `qwen4-v100`，1M 上下文）。这是**远程供应商**——智能体跑在它上面。另有 master-local `:8081`（strata）一条。
- **网络代理**：`GeneralSection.kt` 有**「网络代理三项」**（HTTP 代理 / 不使用代理的地址 / 自定义证书），服务端 `packages/services/src/node.ts` 读它决定**模型请求 + 智能体子进程的网络出口**；`docs/06:231` 记 CA/代理链 = CaBundle（AndroidCAStore 导出 PEM）→ `NODE_EXTRA_CA_CERTS` + `CURL_CA_BUNDLE` + `SSL_CERT_FILE`，系统代理走 `ConnectivityManager.defaultProxy`（PAC 当没有）。
- **MCP 服务**：`openviking` 模块「把 OV 的 HTTP MCP **代理成 stdio MCP 服务**」（`build-engine.mjs:284`）——HTTP 服务包装成 stdio MCP 的现成范式。

两个内置服务正好接上这两条线：

| 服务 | 接哪条线 | 形态 |
|---|---|---|
| **mihomo** | 网络代理线（喂 GeneralSection 的 HTTP_PROXY，agent 出外网走它） | bridge 模块起进程 + `mcp-mihomo` 包 Clash API（:9090）让 agent **管**代理 |
| **MiniCPM5** | 模型线（llama-server :8080 OpenAI 兼容） | **路 A** `mcp-minicpm` 包成 MCP 工具（agent 调用本地模型）/ **路 B** 照 `qwen-provider` 预置成本地供应商（agent 跑在本地模型上） |

---

## 一、共享架构地基

两条服务复用同一套地基，先建好再做任一条。

### 1.1 files/bin 捆绑（取二进制）

QCode 已经把 228 个 Termux 工具放进 `files/bin`（`fetch-termux-tools.py` / `fetch-build-tools.py` 取，钉版本 + sha256 + 解压 + ELF 手术）。两个新二进制同路：

- **`fetch-mihomo`**：取 `mihomo-android-arm64-v8-v1.19.35.gz`（21.8 MB gz / ~60 MB 解压，官方安卓 arm64 构建，`with_gvisor` tag）→ `files/bin/mihomo`。钉版本 + sha256 锁进 `termux.lock.json` 同款的 lock 文件。
- **`fetch-llama`**：取 llama.cpp 安卓 arm64 预构建（Vulkan 后端吃 Adreno 830；**需 `b12847+`**——`minicpm5_moe` 架构 PR #32644 于 2026-11-29 合入，`v1.1.0` 及更早的预构建没有；CPU-only 构建亦可移动，omit `GGML_CUDA`）→ `files/bin/llama-server` + `llama-cli`。

> **安卓 exec 限制**：`files/bin` 里的二进制 QCode 已经能 exec（git/sshd/curl 都在跑），但 mihomo/llama-server 是 60 MB 级大二进制 + W^X——首装要真机验 exec 权限（Termux 工具的 precedent 在，风险低）。

### 1.2 模块注册表

`engine/modules/<id>/index.mjs`（现有 10 模块，`loadModules` 目录扫描驱动）。两个新模块各加一个目录：

- 字段：`id` / `name` / `kind`（bridge/register/prepare）/ `order` / `marker` / `reason` / `revoke` / `tools`（MCP 工具名）/ `mcpServer` / `env`（switchable 时）/ `start`。
- **`EngineModules.kt`**（安卓侧清单）加对应行（marker + prefsKey + default），`build-engine.mjs` 构建期做 **switchable ↔ 清单双向交叉校验**（对不上不出包）。
- 加模块 = 引擎 `modules/<id>/` 加目录（含 `switchable: true` + `env` 默认值）+ `EngineModules.kt` 加一行（带开关）或仅目录（纯审计）。

### 1.3 MCP 服务包装

照 `openviking`（HTTP → stdio MCP）：写一个 stdio MCP server，把后端 HTTP API 的工具映射成 MCP 工具。`mcp-mihomo` 包 Clash RESTful API、`mcp-minicpm` 包 llama-server 的 OpenAI API。登记进 `~/.zcode/cli/config.json` 的 `mcp.servers`（`registerMcpServer`，工具全名加进 `allowedTools`）。

### 1.4 设置页开关 + 状态

照 ADB 自调试 / 浏览器控制开关行：`PermissionsSection`/`GeneralSection` 加开关（switchable），状态写 `engine-status.json`（端口 + 令牌，照 `browserBridge`/`pythonBridge` 的先例）。`EngineEnv` 按 `EngineModules` 清单设 env 默认值。

### 1.5 内存预算 + 闲置停

N5（PKH120）：骁龙 8 Elite（SM8750 / Adreno 830）、**16 GB RAM 但 QCode 运行时可用 ~4.3 GB**、`/data` 空闲 631 GB。两个服务都吃内存：

- **switchable + 闲置停**：默认关（或开但闲置回收），照 `0003` 空闲回收 / `EnginePrefs.keepAlive` 的 restart-on-demand 两钩子（App 拉起 + submit 钩子）。mihomo proxy 模式常驻只占几十 MB（可常开）；llama-server 加载模型占数 GB（必须按需 + 闲置停）。
- 与 `docs/06` §九.7 稳定纪律线 / §九.2 内存线正交——这两条管「按需拉回」。

### 1.6 CA / 代理 env 对接

mihomo 起来后，agent 出外网走 `127.0.0.1:7890`：喂 `GeneralSection` 的 HTTP_PROXY（或模块自动注入 `HTTPS_PROXY`/`HTTP_PROXY` + `NO_PROXY` 含 `127.0.0.1/localhost/内网段/100.64.0.0/10` tailnet 段，避免 tailscale 被塞进代理）。CA：mihomo 的 MITM 证书（若用）进 CaBundle / `NODE_EXTRA_CA_CERTS`。

---

## 二、mihomo 内置（外网代理）

### 2.1 二进制与配置

- 二进制：`mihomo-android-arm64-v8` v1.19.35（§1.1）。
- 配置七件套（照 master/erhai 复刻，OV 记忆 `本机软件/mihomo.md` + `hermes…/mihomo-windows.md` 有现成配方）：`files/home/.config/mihomo/` 下 `config.yaml` + `geosite.dat` + `Country.mmdb` + `providers/{dasho,ncink,…}.yaml`。
- `config.yaml` 关键项：`mixed-port: 7890`、`allow-lan: false`、`mode: rule`、`external-controller: 127.0.0.1:9090`、`secret: <…>`、`dns: {enable, enhanced-mode: fake-ip, fake-ip-range: 198.18.0.1/16, nameserver: [223.5.5.5]}`、`proxies: !include providers/…`、`proxy-groups`（AUTO url-test / GITHUB selector / …）、`rules`（`GEOSITE,cn,DIRECT` + `MATCH,PROXY`，tailnet `100.64.0.0/10` 直连保护）。

### 2.2 运行形态：proxy 先做，TUN 进阶

| 模式 | 机制 | 优劣 | 先例 |
|---|---|---|---|
| **proxy（mixed-port 7890）** | mihomo 监听回环，agent 工具经 `HTTPS_PROXY` 走它 | 无 VpnService、无 root；只接管**认代理 env 的工具**（curl/git/npm/uv），不接管全部流量 | master/erhai 现状 |
| **TUN（with_gvisor / tun2proxy 或 VpnService）** | mihomo 建 tun 接口接管全部流量（透明） | 全透明（不依赖每工具设代理）；安卓要 **VpnService**（foreground service + VPN 权限）或 gVisor tun2proxy 用户态 | **AYN Thor**（安卓掌机）tun 段 + auto-route + dns-hijack + route-exclude `100.64.0.0/10` |

> **DNS 污染坑**（memory `mihomo-windows.md`）：proxy 模式下系统 DNS 仍走本地解析器，`fake-ip` 只在 TUN 接管 DNS 时生效——凡走代理的工具必须**显式带 `HTTPS_PROXY`**（QCode 的代理设置已经这么干）。TUN 模式才透明接管 DNS。
>
> **建议**：**proxy 模式先上**（接 QCode 现成代理设置，零 VpnService），TUN 作进阶（要全透明 + 接管非代理感知的工具时）。

### 2.3 模块

`engine/modules/mihomo/index.mjs`：

```
id: "mihomo" · kind: "bridge" · order: 22 · marker: "QCODE_MIHOMO"
switchable: true · env: { QCODE_MIHOMO_ENABLED: "1", MIHOMO_PORT: "7890", MIHOMO_CTRL: "9090" }
tools: [mcp-mihomo 注册的工具名] · mcpServer: "qcode_mihomo"
start: 拉起 files/bin/mihomo -d files/home/.config/mihomo（外部 controller :9090 + secret）
       + 写 engine-status.json 的 mihomoBridge{port, ctrl, token}
```

### 2.4 MCP 服务（mcp-mihomo，包 Clash RESTful API :9090）

| 工具 | Clash API | 用途 |
|---|---|---|
| `mihomo_version` | `GET /version` | 版本/连通判活 |
| `mihomo_proxies` | `GET /proxies` | 列 proxy-groups + 节点 + 延迟（`--min-p` 式测速用 history/delay） |
| `mihomo_select` | `PUT /proxies/{group} {"name":…}` | 切某组的节点（GITHUB 组钉节点、AUTO url-test 等） |
| `mihomo_rules` | `GET /rules` / `PUT /rules` | 列/插规则（`DOMAIN-SUFFIX,x,DIRECT` 这类直连豁免） |
| `mihomo_providers` | `GET/PUT /providers/proxies/{name}` | 订阅热重载（机场 provider 刷新） |
| `mihomo_connections` | `GET /connections` / `DELETE` | 活动连接（谁在走代理） |
| `mihomo_traffic` | `GET /traffic`（ws） | 实时流量 |
| `mihomo_logs` | `GET /logs`（ws） | 日志 |
| `mihomo_config` | `PUT /configs?path=` / `GET /configs` | 重载/查配置 |

鉴权：`Authorization: Bearer <secret>`（secret 进 privacy 库 `credential/mihomo` 或状态文件，**不回显**）。

### 2.5 工作量

fetch-mihomo 半天 · mcp-mihomo（~9 工具）1 天 · 模块接线（modules + EngineModules + 设置页 + EngineEnv）半天-1 天 · 配置七件套复刻半天 · N5 真机验证（跑起来 + agent 切节点 + curl/git 走代理）半天-1 天 → **proxy 模式合计 ~3-4 天**；TUN 进阶 +1-2 天（VpnService/tun2proxy 验）。

---

## 三、MiniCPM5 内置（本地模型）

### 3.1 模型本体

OpenBMB **MiniCPM5-15B-A2.5B**（端侧 MoE，Apache 2.0，定位「on-device agents」）：

- **15B 总参 / 2.5B 激活**；28 层（第 0 层 dense MLP，1-27 层 MoE：160 routed experts，每 token 激活 16 routed + 1 shared，expert intermediate 512）；GQA 32Q/2KV heads，head dim 128；**512K 上下文**；hybrid thinking + tool calling。
- 能力密度超 Qwen3.6-35B-A3B，AA-Index <20B 第一，CMO 2026 金牌。
- 官方速度：iPhone 18 Pro Max 全驻留 **52 t/s**；LES 1.0 专家稀疏（~3 GB 内存）**30 t/s**；prefetch-routing 专家预取命中率 +11%。
- KV cache 极小（2 KV heads，~28 KB/token）：8K ctx ≈ 0.23 GB，128K ctx ≈ 3.5 GB。

### 3.2 推理运行时

**llama.cpp**（`b12847+`，§1.1）跑 `llama-server`，OpenAI 兼容 API 在 `:8080`（同 strata :8081 的形态）。官方命令：

```bash
llama-server -m <GGUF> -a MiniCPM5-15B-A2.5B --port 8080 \
  -ngl 99 -fa on --min-p 0 -c 8192 --jinja
```

- `-ngl 99` 全层 offload（Vulkan→Adreno 830；VRAM 不够就降）· `-fa on` flash attention · **`--min-p 0`**（官方强调，默认 0.05 触发重复循环）· `-c 8192` 上下文（最高 524288）· `--jinja` 用 GGUF 内嵌 chat 模板。
- 安卓构建：Vulkan 后端（Adreno 830）或 CPU-only；无官方安卓交叉编译指引，用预构建或 NDK 自编。

> **NPU 运行时选项（MobiInfer）**：骁龙端侧跑 35B-A3B 级 MoE 的最优解不是纯 llama.cpp，是 **MobiInfer**（SJTU IPADS，llama.cpp-omni fork + `ggml-hexagon` NPU 后端 + LES 前瞻调度 + DSpark 投机 + MG 专家常驻闪存流式 + 弹性专家缓存）。N5 骁龙 8 Elite（Hexagon v79）在支持列——MiniCPM-V 4.7 35B-A3B **~12-18 tok/s（NPU）** vs 纯 llama.cpp CPU 回退 ~0.68-1.51 tok/s。MobiInfer 还自带**模型默认设置 + 特有模型下载**（app 三件套 ModelInfo.kt/LlamaEngine.kt/llama_jni.cpp 可移植）。详见 [`内置服务-MobiInfer-NPU运行时-设计规格.md`](内置服务-MobiInfer-NPU运行时-设计规格.md)——本文 §三 的运行时可换成它，梯队接它的 N1-N7。

### 3.3 量化选择（核心）

| 量化 | 仓库 | 尺寸 | 适用 | 评 |
|---|---|---|---|---|
| **Q4_K_M** | 官方 `openbmb/…-GGUF` | 8.49 GiB | 关后台 + mmap | 质量/体积甜点；+KV+buffer >8.5 GiB，与 QCode 并存吃紧 |
| **Q3_gud-LCO** | 官方（+ `expert_prefetch_predictor.safetensors`） | 6.35 GiB | **与 QCode 并存** | 官方手机向（配 llama.cpp-omni / MiniCPM-V-Apps iOS），带专家预取预测器 |
| **IQ3_XXS** | `bartowski/…-GGUF` | 6.38 GiB | 与 QCode 并存 | 社区 3-bit 档 |
| **RTorney Tarkh-Mobile**（Q4Core-Q2SymExp hybrid） | `RTorney/…-Tarkh-Mobile-GGUF` | 5.1 / 5.74 GiB | **手机向 hybrid** | 最贴 4.3 GB：核心 Q4 + 专家 Q2Sym 混合 |
| **MiniCPM5-2B / 1B**（小杯） | OpenBMB | ~1.2-1.5 / ~0.7 GiB | 全驻留 | 轻松进 4.3 GB、最快，能力低于 15B-A2.5B |
| IQ2_M | bartowski | 5.41 GiB | 极限压缩 | 质量损较多 |
| **DSpark-GGUF**（投机 draft） | 官方 | 0.8 GiB | 加速 | 非独立模型，配 draft 投机解码 |

**推荐**：
- **与 QCode 并存做 MCP 工具**（路 A，QCode 还在跑）→ **RTorney Tarkh-Mobile 5.1 GiB** 或官方 **Q3_gud-LCO 6.35 GiB**（带专家预取），mmap 兜底。调研记忆结论：「与 QCode 并存选 Q3_gud-LCO 6.35 或 IQ3_XXS 6.38」。
- **追质量 + 愿意关后台/专用** → **Q4_K_M 8.49 GiB**（官方甜点）。
- **追速度 + 小** → **MiniCPM5-2B** 全驻留（但不是 15B-A2.5B 了）。
- 加速可叠 **DSpark 0.8 GiB** draft（`--spec-type draft-dspark --spec-draft-n-max 7 --spec-draft-p-min 0 --n-gpu-layers-draft 99`；量化基权接受率可能降，不涨就调到 2）。

### 3.4 两条集成路

**路 A · MCP 工具（教授说的「内置成mcp」，先做）**：`mcp-minicpm` 包 llama-server 的 OpenAI API → stdio MCP，agent 把本地模型当**工具**调（摘要/分类/起草/离线查询/embedding），主 agent 仍跑远程 provider（qwen4-v100/strata）。改动小、闭环快。

**路 B · 本地供应商（离线 agent，终态）**：照 `qwen-provider.mjs` 预置 provider_config 指向 `http://127.0.0.1:8080/v1`（`api: openai-chat-completions`，`personalModelIds` + `modelConfigRules.providerModelRules` + `manualProviderModelRules` 严格 schema，幂等 tmp+rename）。agent **跑在本地 MiniCPM 上** = 完全离线 agent。改动大（UI 模型选择 + provider 层 + 与 qwen-local 共存）。

### 3.5 模块

`engine/modules/minicpm/index.mjs`：

```
id: "minicpm" · kind: "bridge"（起 llama-server）· order: 23 · marker: "QCODE_MINICPM"
switchable: true · env: { QCODE_MINICPM_ENABLED: "0"（默认关，按需）, MINICPM_PORT: "8080" }
tools: [mcp-minicpm 工具名]（路 A）/ 无 tools 走 provider（路 B，kind 偏 prepare）
mcpServer: "qcode_minicpm"
start: 拉起 files/bin/llama-server -m <GGUF> -a MiniCPM5-15B-A2.5B --port 8080 -ngl 99 -fa on --min-p 0 -c 8192 --jinja
       + 写 engine-status.json 的 minicpmBridge{port, model, quant}
```

GGUF 模型文件**不进 APK**（数 GB）——首启用时从 `hf-mirror.com` / ModelScope 下载到 `files/home/.cache/mihomo` 同款的模型目录，或用户侧推（照 AINOTE/P26 推 Download/ 的先例）。lock 文件钉 GGUF 的 sha256。

### 3.6 tool calling 特需

MiniCPM5 的 tool calling 要**单独的 llama.cpp 构建**（`xcy/minicpm5-xml-tool-parser` 分支，PR 合入前）；server 从 GGUF 内嵌 chat 模板自动识别 MiniCPM5 XML tool 格式（`--jinja`）。`/v1/chat/completions` 的 `tools` 字段传函数定义、`choices[0].message.tool_calls` 读结果。

> 路 A 若只做 **chat/completion 工具**（不需要本地模型自己 call tools）→ 标准构建即可；若要本地模型 **agentic tool calling** → 用 tool-parser 分支构建。**先做标准构建的 chat 工具**，tool-parser 分支作进阶。

### 3.7 内存真账（最硬的一环，要实测）

N5 QCode 运行时可用 **~4.3 GB**：

- Q4_K_M 8.49 GiB → 远超 4.3 GB，靠 **mmap 分页**（/data 631 GB 空闲）+ MoE 2.5B 激活（每 token 只算激活专家）撑着，吞吐会掉。
- Tarkh-Mobile 5.1 GiB / Q3_gud-LCO 6.35 GiB → 仍 >4.3 GB，mmap + 专家预取（官方 LES 1.0 ~3 GB 驻留 / 30 t/s 是希望）。
- **2B 小杯 ~1.2-1.5 GiB** → 全驻留 4.3 GB 内、最快，但能力低。
- KV cache 小（8K ctx ≈ 0.23 GB）不是瓶颈。

> **待实测**：mmap 下各档的真实 tok/s + 内存峰值（关后台 vs 与 QCode 并存两组）。这是选档的最终依据——调研记忆给的是官方参考（iPhone 52 t/s / LES 30 t/s），N5 实跑要自己量。

### 3.8 工作量

fetch-llama（钉 b12847+ 安卓构建）半天-1 天 · GGUF 下载通道（hf-mirror/ModelScope + sha256 lock）半天 · mcp-minicpm（路 A，chat/complete/embed）1 天 · 模块接线半天-1 天 · **N5 真机量化 A/B + mmap 吞吐实测 1-2 天** → **路 A 合计 ~4-5 天**；路 B（本地供应商）+1 天（照 qwen-provider 改 baseUrl + 严格 schema）；tool-parser 分支构建 +0.5 天；DSpark 投机 +0.5 天。

---

## 四、梯队与路线（仿 §九）

| 梯队 | 工作项 | 落点 | 代价 | 依赖 |
|---|---|---|---|---|
| **🔴 M1** | fetch-mihomo + mihomo bridge 模块 + **proxy 模式**（喂 GeneralSection HTTP_PROXY） | tools/fetch-mihomo + engine/modules/mihomo + EngineModules.kt + 设置页 | 2-3 天 | §1.1-1.6 地基 |
| **🟡 M2** | mcp-mihomo（Clash API ~9 工具，agent 管代理） | engine/mihomo/ + modules/mihomo tools | 1 天 | M1 |
| **🟢 M3** | mihomo TUN 模式（VpnService/tun2proxy，全透明） | modules/mihomo tun 段 + 权限 | 1-2 天 | M1（安卓 VpnService 验） |
| **🔴 L1** | fetch-llama（b12847+ 安卓构建）+ GGUF 下载通道 + minicpm bridge 模块 + **路 A MCP 工具**（Tarkh-Mobile/Q3_gud-LCO） | tools/fetch-llama + engine/modules/minicpm + mcp-minicpm | 3-4 天 | §1 地基 + 量化实测定档 |
| **🟡 L2** | 量化 A/B + mmap 吞吐实测（关后台 vs 并存，选档） | N5 真机 | 1-2 天 | L1 |
| **🟢 L3** | 路 B 本地供应商（agent 跑在 MiniCPM，离线） | qwen-provider 式预置 localhost:8080 | 1 天 | L1 |
| **🟢 L4** | tool-parser 分支构建（本地模型 agentic tool calling） | fetch-llama 换分支构建 | 0.5 天 | L1 |
| **🟢 L5** | DSpark 投机解码加速（0.8 GiB draft） | llama-server `-md --spec-type draft-dspark` | 0.5 天 | L1 |

**建议顺序**：地基（§1，半共建好两条共用）→ **M1（mihomo proxy）** 与 **L1（MiniCPM 路 A）** 可并行（不同二进制/模块）→ M2/L2 收口 → M3/L3/L4/L5 进阶。若只能先做一条：**mihomo proxy（M1）风险最低**（二进制现成、无 RAM 悬念、接 QCode 现成代理设置）；MiniCPM 的 RAM 真账（§3.7）是最大不确定项，先 L2 实测定档再铺 L1。

---

## 五、风险与待确认

1. **安卓 exec / W^X**：files/bin 里 60 MB 级 mihomo/llama-server 能否 exec（Termux 工具 precedent 在，低风险但要验）。
2. **llama.cpp 安卓构建 + MiniCPM5 arch**：`b12847+`（PR #32644）；Vulkan（Adreno 830）vs CPU-only；tool-parser 分支（`xcy/minicpm5-xml-tool-parser`）要不要进捆绑。
3. **RAM 真账（最大不确定项）**：4.3 GB 可用 vs 模型 5-8.5 GiB → mmap 分页吞吐实测（MoE 2.5B 激活 + 专家预取是关键；官方 LES ~3 GB/30 t/s 是希望，N5 实跑要量）。
4. **GGUF/订阅下载源**：HF 国内直连超时 → **hf-mirror.com / ModelScope**（openbmb 两边都发）；mihomo 机场订阅 URL（proxy-providers）+ 地理库 geosite.dat/Country.mmdb（~10-20 MB）。
5. **secret 管理**：Clash API secret + （路 B）本地供应商 apiKey → privacy 库 `credential/mihomo` / `credential/minicpm`，不回显（凭据纪律）。
6. **双代理 / 双模型与现有线打架**：mihomo 7890 喂 GeneralSection HTTP_PROXY vs 模块自注入 env（对齐，避免双代理）；MiniCPM 路 B 本地供应商 vs qwen-local/strata 共存（模型选择优先级）。
7. **常驻 vs 按需**：llama-server 加载模型占数 GB（挤 QCode）→ 必须 switchable + 闲置停（§1.5）；mihomo proxy 常驻几十 MB 可常开。
8. **TUN 在 app sandbox**：VpnService（foreground + VPN 权限）vs tun2proxy 用户态 gVisor——proxy 模式先绕开。

---

## 六、待拍板（秦教授）

| # | 决策点 | 选项 |
|---|---|---|
| 1 | mihomo 先做哪个模式 | **proxy（推荐先做，零 VpnService）** / TUN（全透明，+1-2 天） |
| 2 | MiniCPM 先做哪条路 | **路 A MCP 工具（推荐先做，改动小）** / 路 B 本地供应商（离线 agent，终态） |
| 3 | MiniCPM 量化档 | **并存：Tarkh-Mobile 5.1 GiB 或 Q3_gud-LCO 6.35 GiB（带专家预取）** / 质量：Q4_K_M 8.49 GiB（关后台） / 速度：2B 小杯全驻留 |
| 4 | 两条先做哪条 | **mihomo proxy（风险最低）** / MiniCPM（先 L2 实测定档） / 并行（地基共用） |
| 5 | mihomo 订阅/配置来源 | 用户机场订阅（proxy-providers URL） / 内置默认配置 / 从 master/erhai 七件套复刻 |
| 6 | GGUF 分发 | 首启 hf-mirror/ModelScope 下载 / 用户侧推 Download/ / 随 APK（数 GB，不推荐） |
| 7 | 闲置停策略 | 默认关按需拉（省内存） / mihomo 常开 + MiniCPM 按需 |

---

## 附：先例与依据索引

- **OV 记忆**：`模型产品/minicpm5_15b_a2p5b.md`（架构/GGUF/运行要求/N5 适配）· `本机软件/mihomo.md`（master/erhai/oneplus 部署 + 配置分流）· `hermes技能/…/mihomo-windows.md`（配置配方 + DNS 污染坑）· `运维经验/ayn_thor_mihomo_proxy_install.md`（安卓 TUN 先例）· `preferences/github 访问代理.md`（外网走 mihomo 全局规则）。
- **项目内**：`engine/qwen-provider.mjs`（供应商预置模板）· `engine/openviking/`（HTTP→stdio MCP 包装）· `engine/modules/{ssh,browser,python}/`（bridge 模块）· `engine/ssh-bridge.mjs`/`browser-bridge.mjs`（桥 + engine-status.json）· `GeneralSection.kt`（网络代理三项）· `tools/fetch-termux-tools.py`/`fetch-build-tools.py`（二进制取 + lock + ELF 手术）· `EngineModules.kt`（模块清单 + 双向交叉校验）· `docs/06:231`（CA/代理链）。
- **上游**：mihomo `MetaCubeX/mihomo` v1.19.35（`mihomo-android-arm64-v8` 21.8 MB）· llama.cpp `ggml-org/llama.cpp` b12847+（MiniCPM5 arch PR #32644）· OpenBMB/MiniCPM `docs/deployment/minicpm5-15b-a2.5b/`（llama_cpp.md / litert.md / dspark.md / tool_usage.md）。