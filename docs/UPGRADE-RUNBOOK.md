# UPGRADE RUNBOOK —— 双主线升级操作手册

> 阶段 1A-5（G5）落地。合成四份文档的升级流程：适配层模块化方案 §3.2 六检查点 + SHIMS.md 垫片五步 +
> 模块化深挖的「追主线」哲学 + 项目总结的升级面量化。
>
> **一次升级 = 两条主线各走一遍，合成一个版本出包：**
> - 官方引擎（zai-org/ZCode，Apache-2.0）→ `:engine` 层（build-engine 重打 engine.zip）
> - 涂鸦壳层（TANGZHUO12，MIT）→ `:main` 层（45 个零改动文件覆盖 + 6 小补丁重放）
>
> 引擎 2-4 天 + 壳层 2-5 天，可并行。全程命令以 2026-12-10 的 v4.2.0 升级（1A-2）实战验证为准。

---

## 〇、两条主线与 watch 坐标

| 主线 | 仓库 | 管 QCode 哪层 | watch 坐标 |
|---|---|---|---|
| **官方 ZCode（引擎主线）** | `zai-org/ZCode`（Apache-2.0） | `:engine`（server/agent） | `api.github.com/repos/zai-org/ZCode/commits?sha=main` 的 pushed_at 变化 = 新 sync；tags（新版本若补打 tag）；`zcode.z.ai/cn/changelog`；`zai-org/zcode-plugins`（市场插件数） |
| **涂鸦（壳层主线）** | `TANGZHUO12/zcode-P26`（方屏）+ `zcode-android`（竖屏） | `:main`（Kotlin/Compose 外壳） | `zcode-android/releases.atom`（**竖屏线，活跃前沿，主 watch**）；`zcode-P26` pushed_at（方屏动作 = **两线合并信号**）；腾讯云 COS `apps/tuya-zcode{,-android}/version.json`（versionCode 变化即发版，比 GitHub release 更早） |

**节奏判断**：官方 sync 约 1-3 周一发；涂鸦竖屏几乎日更但引擎基线不动。**引擎追官方第一优先，壳层追涂鸦第二优先可搭车**——两者可并行，合成一个版本出包。

**方法论上游**：DSH-Android（jackwener，★1185）——垫片纪律/崩溃归因/追主线哲学的来源，**只学方法不追版本**（其预编译原生库是钉死副本）。

**当前钉坐标**（每次升级后更新此表 + README + 合规清单）：

| 基线 | 坐标 |
|---|---|
| 引擎 | `zai-org/ZCode@82a618d43999`（v4.2.0 sync，Source-Commit `1fef1eb9`，2026-12-07；**v4.2.0 无 tag，commit sha 是唯一坐标**） |
| 壳层 | `TANGZHUO12/zcode-P26@v1.5.7`（`30fae09`）的 **P0 cherry-pick**（RPC 水位 + 会话闸门，1B-B → QCode 1.7.0）；`zcode-android@1.6.2`（`5648554`）留作 watch 前沿 + 以后按需 cherry-pick（1B-b） |

---

## 一、升级前门禁（P0，决定升不升 + 升到哪）

> fellow99 门禁思路：升级是产物管线重跑，不是改代码。门禁不过不出包。

1. **看官方引擎增量**（决定目标 sha）：
   ```bash
   git -C upstream/ZCode fetch origin
   git -C upstream/ZCode log --oneline <当前基线>..<目标sha>    # 提交链
   git -C upstream/ZCode diff --stat <当前基线>..<目标sha> | tail -1   # 变更规模
   ```
   注意：compare API 只给 300 文件（v4.0.0→v4.2.0 实际 1,315 个，只覆盖 10%）——**全量 diff 用本地 fetch 实测**。
2. **补丁重放 dry-run**（每个在册垫片在新树上 `git apply --check`）：
   - 干净 → 重放；不干净但语义可替代 → 按撤销条件评估退役；不干净且必须 → 改补丁（hunk）。
   - t1 实测（v4.2.0）：S1 干净；0003 干净；S2 语义坑（已退役，无此问题）。
3. **撤销条件复查**（SHIMS.md 每条）：达成 → 退役该垫片（删补丁 + 记录），不重放。
   - S2 的撤销条件「设备上有 git 二进制」已于 2026-12-10 达成（双机实验）→ 退役。
4. **升级收益评估**：列「只能重建拿到」的硬货（v4.2.0 例：Gemini 协议、孤立代理项 wire 修复、memory 编辑确认、filter-driver 加固、PDF 分页引用、附件上限 8→10、MCP 共享进程开关），无硬货不升级。
5. **拍板**：引擎目标 sha、壳层同步目标版本、add-on（0003 类）采不采用、出包版本号。

---

## 二、引擎追官方主线（1A）

### 2.1 上游切目标 commit

```bash
cd upstream/ZCode
git checkout -f <目标完整sha>        # force：丢弃上一轮的补丁应用态（补丁由 build-engine 重放）
rm -f apps/zcode-cli/packages/adapters/src/context/isogit-fallback.ts   # 退役垫片的孤儿文件（若有）
rm -f apps/zcode-cli/packages/core/src/tool/tool-order.ts              # 0001 的孤儿（重放会重新加）
git status --short | head -3          # 应干净（无 untracked 残留，残留会让 git apply 报 already exists）
git log --oneline -1                  # 确认 HEAD = 目标
```

> **坑**：`checkout -f` 不删 untracked 文件。上一轮补丁新增的文件（tool-order.ts / isogit-fallback.ts）会残留，导致重放 `git apply` 报 already exists。

### 2.2 补丁集调整

- 在册垫片按门禁结论定：patches/ 目录只放本次要重放的补丁文件。
- 退役的垫片：补丁文件从 patches/ 移除（git 历史保留），SHIMS.md 该条加退役横幅（照 S2 的格式：撤销条件达成 + 日期 + 实验引用）。
- 2026-12-10 现状：patches/ = 0001（S1）单补丁；S2 退役、0003 未批准。

### 2.3 依赖 + 全量构建

```bash
cd <QCode根>
source tools/env.sh                                   # NODE_HOME / JAVA_HOME / ZCODE_BUILD_PYTHON
mkdir -p /tmp/pnpmfix-bin && printf '#!/bin/sh\nexec corepack pnpm "$@"\n' > /tmp/pnpmfix-bin/pnpm && chmod +x /tmp/pnpmfix-bin/pnpm
export PATH=/tmp/pnpmfix-bin:$PATH                    # pnpm wrapper（~/.local/bin/pnpm 段错误，corepack 兜底）

cd upstream/ZCode
CI=true pnpm install                                  # lock 变了必须重装；CI=true 免 TTY 确认 modules 重装
cd ../..
node engine/build-engine.mjs                          # 全量（不加 --skip-build）：applyUpstreamPatches → buildZCode → assemble
```

**期望日志**（逐条核对）：
```
upstream patch 0001-… 已应用/跳过           ← 按门禁结论
shim check: S1 toolset-order (applyToolFreeze) OK
module switch cross-check: 2 switches OK (QCODE_BROWSER_ENABLED, QCODE_SSH)
engine.zip: <大小>  sha256 <新sha>
```

### 2.4 引擎产物检查点（逐条过）

| # | 检查 | 命令/方法 |
|---|---|---|
| 1 | engine-version.txt = `<sha16> qcode <版本> <上游sha> <时间>`，且 sha16 = engine.sha256 前 16 位 | `cat engine/out/engine-version.txt && cat engine/out/engine.sha256 | cut -c1-16` |
| 2 | 在册垫片标记在 agent/zcode.cjs 里；退役垫片的标记不在 | `unzip -p engine/out/engine.zip agent/zcode.cjs \| grep -c <标记>` |
| 3 | copyRuntimeNodeModules 清单核对（node_modules 实际 vs build-engine 清单） | 对照 build-engine 的清单与 `unzip -l engine.zip \| grep node_modules` |
| 4 | 上游新特性抽查（agent/zcode.cjs grep 当版本的新特性标记） | 照 t1 ④.2 的硬货清单逐项 |
| 5 | node-pty 排除 + licenses 去重生效 | build 日志两行 |

### 2.5 引擎侧升级检查点（上游演进时逐条复查）

1. server 启动方式还是 `entry-http.js` 吗？
2. agent 入口还是 `agent/zcode.cjs` 吗？
3. MCP 配置格式（config.json 的 `mcp.servers`）变没变？
4. 插件体系（plugin.json）变没变？
5. copyRuntimeNodeModules 官方清单变没变（chokidar 补丁等）？
6. ICU / locale 排序变没变（S1 的撤销条件）？
7. **git-snapshot 的 filter 探测有没有再变**（v4.2.0 新增 readHardenedGitStatusOutput；S2 已退役——真 git 路径不受影响，但上游若给 seam 仍复查）？
8. **provider 目录 revision 是热更新还是随发版**（安卓壳是否复用官方热更新机制）？

---

## 三、壳层追涂鸦主线（1B，可与引擎并行）

### 3.1 基线更新

```bash
# android-master（涂鸦壳层基线快照）换到目标版本：
#   方屏 = TANGZHUO12/zcode-P26（稳定基线）；竖屏 = zcode-android（活跃前沿）
#   来源优先竖屏线（含方屏回灌全部内容 + 1.5.8+ 演进）
```

### 3.2 同步流程（轻触式 fork：101/173 文件字节级一致）

1. **零成本部分（101/173 文件）**：新版直接覆盖，不做任何事。
2. **B 类重构重放（~24 kt + 6 测试）**：TopicFeed（水位版）、RpcClient（callbackFlow）、ConversationSession（publishing/republish 闸门）、SessionsIndex、BrowserCapture 五件套、ToolCollapse、StorageUsage、DependencyCleanup、EngineEnv（heapMbFor）、EngineService、ProjectManagementSection——**ZCodeServices 已拆 6 service，覆盖时对照拆分层**（上游 RPC 频道/字段变化只改对应 service，376+ 单测兜底）。
3. **6 小补丁重放**：PermissionsSection（ADB UI 206 行，最大冲突候选）、AppearanceSection（皮肤 themeId）、GeneralSection（回车发送）、ImportDialog、ModelProviderSection、python `__init__`。
4. **QCode 自研 10 文件不动**：6 service + AdbController + EngineModules + EngineSafeModeBanner + OmarchyIcons + NodeRuntime。
5. **竖屏独有 cherry-pick（23 文件 + 引擎新模块）**：按当期优先级挑。

**壳层红线（不能被覆盖丢掉的 QCode 反超项）**：皮肤系统 8 套、UiScale 连续+三形态、工具链 161 个（+63MB）、自研 10 文件。**覆盖前逐一核对仍在**。

### 3.3 壳层侧升级检查点

1. 6 小补丁还打得上吗？
2. ZCodeServices 拆分层频道签名变了吗？
3. 23 个竖屏独有文件的依赖（node-pty、tools/native、nas/）带得动吗？
4. UiScale 连续版与竖屏 WindowShape 冲突吗？
5. 皮肤系统 8 套与上游 Doodle 原厂观感怎么合？
6. 真 git 退役 S2 后 EngineEnv 的 `ZCODE_GIT_BUNDLE` 注释还成立吗？
7. Termux 动态 bash 换补丁版 Alpine bash 后，铁律 2 的 patch-bash.py 能删吗？

---

## 四、构建 APK

```bash
cd android
./gradlew testDebugUnitTest assembleDebug -Pzcode.versionCode=<YYYYMMDDNN>
```

- **380 单测全过才出包**。
- **R8 keep 复核**（每次升级/新上游后）：`proguard-rules.pro` 的 JNI keep（`io.github.jackwener.dsh.engine.NodeRuntime` 整类）+ engine 包 keep + serialization 安全规则——新上游若新增 JNI/反射路径要补 keep。构建日志确认 `minifyDebugWithR8` + `convertShrunkResourcesToBinaryDebug` 都跑了。
- versionCode 规则 `YYYYMMDDNN`，必须大于三台设备已装的最大值（降级安装要先看签名——同签名只需提 versionCode，别卸载）。

---

## 五、验证门禁（逐条过才出包）

1. **单测**：380（或当时数量）全过。
2. **四组工具测试**：file-guard / hardline / ssh-bridge / builtin-skills（`node tools/test-*.mjs`）。
3. **垫片自检**：build-engine 日志 `shim check: <在册垫片> OK`（退役的不在列）。
4. **模块开关交叉校验**：`2 switches OK`（QCODE_BROWSER_ENABLED, QCODE_SSH）。
5. **真机冒烟（三台，逐台）**：
   - 引擎起得来（JNI keep 对——`:engine` 进程活、engine-status.json 就绪）
   - python_run（Chaquopy 桥拨进来，`print(2+3)→5`）
   - git 快照走真 git（分支/状态/最近提交，自动化 git 的环境信息）
   - 技能清单排序稳定（ICU → 字节序）
   - 空闲回收（若采用了 0003）/ parked 子代理不误收
   - memory 编辑确认弹窗、附件预览、PDF 分页（v4.2.0 新特性抽查）
   - ADB 配对 / 开机重开（0d 三块；重启 AINOTE/P26 后开 App，状态流自动走回 Connected）
6. **engine-status.json 核对**：safeMode.active=false、selfCheck=[]、failed=[]、version=新引擎 sha。

排障入口：`adb shell run-as com.qcode.zcode cat files/run/engine-status.json`（safeMode/failed 字段；token 打码）。

---

## 六、出包 + 推送

```bash
cp android/app/build/outputs/apk/debug/app-debug.apk dist/qcode-<versionCode>-debug.apk
sha256sum dist/qcode-<versionCode>-debug.apk          # 端到端核对基准
```

| 设备 | 路径 | 耗时（166MB 实测） |
|---|---|---|
| N5 | `adb install -r`（无线 adb 直连；serial 见 `adb devices -l`，**先 getprop ro.product.model 验明正身**） | ~18s |
| AINOTE | `ssh a2turbo 'cat > /storage/emulated/0/Download/<apk>' < <apk>`（tailscale 直连） | ~10s |
| P26 | `ssh p26-zcode 'cat > …'`（tailscale 直连） | ~19s |

- **pm install 被 SELinux 拦（AINOTE/P26）→ 用户手点安装**：文件管理器 → Download → 点 APK。同 debug 签名 + versionCode 更高 = 干净覆盖、数据保留。
- N5 adb 装完 `am start` 拉起 + `run-as` 读 engine-status 冒烟。
- **跨机大文件优先 105 中转**（master→105 LAN 秒传 → 105→目标 relay）；例外 = 直连路径（同 LAN / USB / 直连 sshd 管道）。tailscale relay 质量按节点位置差异极大（0.013~15.7MB/s 都实测过），推送前先 `tailscale ping` 看直连还是 relay。

---

## 七、回滚

| 场景 | 动作 |
|---|---|
| 新 APK 有问题（引擎起不来等） | 三台重装上一个 `dist/qcode-<旧>-debug.apk`（同签名覆盖，数据保留）；**别降级 versionCode**——重编旧版提 versionCode |
| 只换 engine.zip 的回退 | **换 zip 必须同步 engine.sha256**（EngineInstaller 按 sha16 命名目录 + marker 判定，不同步 = 复用旧目录、新 zip 不生效——2026120917 的教训） |
| git 侧回退 | `git revert` 出包提交 → 重跑 build-engine + gradle → 重推 |
| 设备端降级 | 避免卸载重装（丢数据）；同签名提 versionCode 重编是唯一正解 |

---

## 八、升级后收尾

1. **钉坐标更新**：本文件〇表 + README + 合规清单 + docs/05 的基线行。
2. **SHIMS.md 复查**：每条的撤销条件 + 上游 seam 检查（上游 CONTRACT.md 四件套模式在扩散，seam 在长出来——轮到工具排序/git 可执行文件解析时，补丁转 seam）。
3. **boot-journal 抽查**：新构建首 boot 的 engineVersion 已记录 + `boot: 新构建…已清除 safe-mode.json` 日志在（G3 生效）。
4. **跨设备日志抽查**：AINOTE 的 engine.log 不收 android-env 的 stderr（P26 收）——android-env 注记以 P26 为准核对。

---

## 九、垫片/补丁纪律（add · change · retire）

照 SHIMS.md：每条垫片 = **唯一标记字符串 + 构建期/运行期自检 + 登记理由与撤销条件**。

- **加**：上游改源码 → `git diff` 出补丁 → patches/ 按序号登记 → SHIMS.md 登记（标记/文件/理由/撤销/自检）→ build-engine shim check 加标记项。
- **改**：升级后补丁打不上 → 看新树语义 → 能等上游 seam 就挂 upstreaming（draft PR 要点记 SHIMS.md）→ 不能等就改 hunk 重放。
- **退役**：撤销条件达成 → 删补丁文件 + SHIMS.md 加退役横幅（达成理由 + 日期 + 实验引用）+ shim check 移除标记项 + 相关孤儿文件清理。
- **总则**：垫片/补丁的终极归宿是上游代码或上游 seam；每条登记 draft PR 要点，每次升级复查撤销条件。上游 CONTRACT.md 四件套模式在扩散（seam 在长出来）——每次升级扫一遍有没有轮到在册垫片。

**现役垫片**：S1（toolset-order，ICU locale → 字节序，等上游 seam）+ S3（android-env preload，AT_SECURE 恢复，等上游修 SafeGetenv 或给 env seam；平台标识伪装 darwin-arm64 是其中最该单独标注的一条）。
**已退役**：S2（git-snapshot isogit 兜底，2026-12-10，撤销条件「设备上有 git 二进制」达成）。

---

## 十、升级历史

| 日期 | 引擎基线 | 壳层基线 | 出包 | 备注 |
|---|---|---|---|---|
| 2026-12-10 | v4.0.0 → **v4.2.0**（`82a618d43999`，首次追官方主线） | 竖屏 1.6.2（真 git 路径验证，未全量同步） | qcode-2026121002（151MB） | S2 退役、R8 首开、瘦身回收；1A-3 service opt-in 未做、1B 未做 |
| 2026-12-10 | v4.2.0（`82a618d43999`） | 方屏 v1.5.7 **P0 cherry-pick**（RPC 水位 + 会话闸门，1B-B） | **qcode-2026121005 / versionName 1.7.0**（151MB，sha256 `b459814b`） | 1A-3 service opt-in（附件 10/parked/Gemini/MCP isolation）+ 1B-B P0；392 单测 + 17/17 工具测试；三台冒烟 + **锁屏断档实测已解决**；git tag `v1.7.0` |

（后续升级在此表追加。）
