---
name: mihomo
description: mihomo 代理控制（设置 → 权限 → mihomo 代理）——Clash Meta 内核包成的九个 mihomo_* 工具怎么用：看代理状态、列分组节点、切节点、看规则命中、重载订阅、看连接和流量、重载配置。外网代理出口 mixed-port 7890，控制 API 9090。
---

# mihomo 代理（mihomo）

「设置 → 权限 → mihomo 代理」打开后，引擎里起一个 **mihomo 守护进程**（Clash Meta 内核）。它干两件事：

- **外网代理出口**：`mixed-port 7890`（HTTP + SOCKS 混合）——配合「常规 → HTTP 代理」三项，智能体的 curl / git / npm / uv 等出外网走它，绕开 GitHub 直连断流。
- **代理控制**：`external-controller 127.0.0.1:9090`（Clash RESTful API）——被 `mcp-mihomo` 包成九个 `mihomo_*` 工具，智能体据此管代理。

mihomo 本体在 `files/bin/mihomo`（符号链接 → nativeLibraryDir 的 `libmihomo.so`，W^X exec 约束，同 sshd）；配置在 `~/.config/mihomo/`（config.yaml + providers/ + geosite.dat + Country.mmdb）。

## 用之前先看状态

```
mihomo_version          # 连得上 controller 吗、内核版本
```

回 `mihomo v1.19.x（meta=true）` = 全通；回「连不上 mihomo」= 守护没起（开关关着 / bridge 没拉起来 / 配置不对），先让用户开开关重启引擎。

## 九个工具

| 工具 | 干什么 | 典型场合 |
|---|---|---|
| `mihomo_version` | 版本 + 连通判活 | 排查代理起没起 |
| `mihomo_proxies` | 列代理分组（类型 / 当前选中 / 候选数）；给 `group` 看一组候选节点 | 切节点前先看候选 |
| `mihomo_select` | 把某组切到指定节点（PUT /proxies/{group}） | **GitHub 被墙 → GITHUB 组切到能用的港/日节点** |
| `mihomo_rules` | 列分流规则（类型/载荷/目标组 + 命中次数） | 看某域名走哪条规则、命中没有 |
| `mihomo_providers` | 列订阅 provider（节点数/更新时间）；`reload=<名>` 热重载 | 机场节点更新了重载订阅 |
| `mihomo_connections` | 活动连接（目标/链路/流量）+ 累计上下行；`close=true` 全关 | 看谁在走代理、切完节点重连 |
| `mihomo_traffic` | 实时流量（ws 读 ~2.5s 窗口，上行/下行速率） | 看代理有没有在跑流量 |
| `mihomo_logs` | mihomo 日志（ws 窗口，可按 level 过滤） | 排查连接/分流问题 |
| `mihomo_config` | 看当前配置（mode/mixed-port/TUN）；`reload=<路径>` 重载 config.yaml | 改完配置重载（要用户确认） |

## 典型用法

**GitHub 直连断流 / 卡死**——切节点：
```
mihomo_proxies(group="GITHUB")        # 看 GITHUB 组的候选节点 + 当前选中
mihomo_select(group="GITHUB", name="🇭🇰港02-BGP|IEPL中继")   # 切到一个能用的
mihomo_connections(close=true)        # （可选）关掉旧连接，让新请求走新节点
```

**机场订阅更新**——重载 provider：
```
mihomo_providers                      # 看有哪些订阅 + 节点数
mihomo_providers(reload="example")    # 热重载一条订阅（名字 = proxy-providers 的键）
```

**某域名没走代理 / 走了直连**——查规则：
```
mihomo_rules(limit=80)                # 看分流规则 + 命中次数
mihomo_logs(level="info", limit=30)   # 看 mihomo 日志里这个域名的决策
```

**改了 config.yaml**——重载（这个要用户确认，影响最大）：
```
mihomo_config                         # 先看当前配置
mihomo_config(reload="~/.config/mihomo/config.yaml")   # 重载
```

## 判据（实测/社区验证过）

- **`AUTO` / `STEAM-CLOUD` 是 URLTest**（自动选低延迟节点），**`GITHUB` / `GOOGLE` 是 Selector**（手选）。url-test 组每 ~600s 自动切；selector 组钉死直到你 `mihomo_select`。
- **切节点用 `mihomo_select`，不是改 config**——selector 组的选中持久化在 mihomo 内存（`profile.store-selected`），重启引擎可能回默认；要长期钉住写进 config.yaml 的 `proxy-groups.<组>.now` 或靠 store-selected。
- **`GLOBAL` 组**是把所有流量走一个节点的总开关（一般不动，排查时用）。
- **DNS 污染坑**：proxy 模式（非 TUN）下系统 DNS 仍走本地解析器，`fake-ip` 只在 TUN 接管 DNS 时生效——所以走代理的工具要显式带 `HTTPS_PROXY=http://127.0.0.1:7890`（QCode 的 HTTP 代理三项已经这么干），别指望系统解析器变聪明。
- **tailnet 段要直连保护**：config.yaml 的 rules 里 `100.64.0.0/10`（Tailscale）走 DIRECT，否则连 P910/master 也被塞进代理。
- **`mihomo_config` 重载要确认**：PUT /configs 重读整份 config.yaml，影响最大（所有分组/规则/订阅重置），所以九个工具里只有它不免确认。
- **ws 工具（traffic/logs）读一个窗口**（~2.5s）：不是持续流，是开 ws 收几秒关掉报快照。logs 窗口内没新日志回「没有日志」是正常的（mihomo 空闲）。

## 排障

| 现象 | 判因 | 处理 |
|---|---|---|
| `mihomo_version` 回「连不上 mihomo」 | 守护没起（开关关 / bridge 没拉 / 配置错） | 设置页开开关 + 重启引擎；看 `~/.config/mihomo/config.yaml` 在不在 |
| 回「HTTP 401/403」 | secret 不对 | `~/.zcode/mihomo.json` 的 secret 与 config.yaml 的 `secret` 一致 |
| 代理出口不通（curl 走 7890 仍断） | 节点劣化 / 规则没命中 | `mihomo_proxies(group=GITHUB)` 看选中 → `mihomo_select` 切节点 → `mihomo_logs` 看决策 |
| 订阅节点旧了 | provider 没重载 | `mihomo_providers(reload="<名>")` |
| 切了节点不生效 | 旧连接还走老节点 | `mihomo_connections(close=true)` 关旧连接重连 |
| TUN 段 enable=false | 只 proxy 模式（正常） | TUN 是进阶（全透明接管），proxy 模式够用 |