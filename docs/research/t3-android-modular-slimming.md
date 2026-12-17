# 线程 3/4：Android 模块化 + 应用瘦身（Qcode-lite / C7）社区调研

> 调研日期：2026-12-10。对象：`zcode-P26`（QCode，v1.6.1，单 Gradle 模块 `:app`，Kotlin 49,131 行）。
> 两个方向：① Kotlin 侧模块化（C7 core/ 包级拆分要不要做、怎么做）② Qcode-lite 轻量化（APK 199.6MB → ~80-150MB）。
> 方法：WebFetch/curl（GFW 波动，走 developer.android.google.cn 镜像 + GitHub raw + gh api）+ **真机 APK 一手解剖**（`dist/qcode-2026120914-debug.apk`）+ 项目构建脚本实读。
> 标注约定：**【实证】**= 一手证据（APK 解剖 / build.gradle.kts / commit / 官方文档原文 / V8 源码）；**【推测】**= 量化估算。

---

## ① 一句话结论

**QCode 的 199.6MB 里有三刀最狠，且全部有一手证据**：
1. **R8 现在完全没开**（`isMinifyEnabled=false` + `proguard-rules.pro` 空文件 + AGP 9.4.1），dex 41.1MB 还是 Stored 不压缩——开启 R8 full mode 预计省 **~13-21MB**【实证配置 + 推测幅度】；
2. **node-pty 引擎瘦身已经造好并验证过**（commit `e2ff4c6`：engine.zip 32.36→16.39MB，APK 199.6→~148MB，380 测试全过），只因 sshd 桥/sha256 同步问题回滚——修好同步即省 **~16MB**【实证】；
3. **lite 变体砍 assets+lib**（build-tools.zip 30MB + Chaquopy ~16MB + esbuild ~4.5MB + Termux 便利工具 ~11MB）——省 **~50-60MB**【实证构成 + 推测合计】。

**ABI split 已经做过**（`abiFilters += "arm64-v8a"`，和 DSH-Android 一样），`useLegacyPackaging=true` 已让 lib 压缩进 APK（201.4→82.9MB）——这两刀**没有空间**【实证】。

**C7 包级拆分「值得做但不急」**：官方指南 + NiA + AndroidProject-Compose + DSH-Android 四个先例都确认「单 :app + core/feature 包级分层是合法形态」；QCode 是单人/小团队、49K 行（不算巨型），**拆 Gradle 模块的条件（全量编译超几分钟 / 多人频繁冲突）不满足**。C7 内部真正的价值排序是 **ZCodeServices 按频道拆（C1-C6）> core/ 包搬移（C7）**——C7 的收益是「边界好看」，C1-C6 才是「改一个频道不动全身」【实证文档 + 推测判断】。

**锚点**：DSH-Android（jackwener，1185★，同架构：libnode Node 24 内嵌 + arm64-only + R8 off + useLegacyPackaging=true）的 release APK 只有 **101.1MB**（v0.3.11）。QCode 199.6MB = DSH 101MB + ~98MB 的 build-tools/Chaquopy/esbuild/Termux 工具链/adb/更多 Kotlin 代码。**Qcode-lite 的合理落点是 ~105-130MB**（DSH 基线 + 必要增量），不是 80MB【实证】。

---

## ② Android 模块化指南要点（单模块包级 vs 多模块的取舍，对 C7 的判断）

### 2.1 官方指南原文要点【实证：developer.android.com/topic/modularization + /patterns，走 google.cn 镜像】

**模块化的优势分两档**：
- **只有模块化才能实现**（=「有必要采用」的硬理由）：① 可重用性（同一基础构建多个应用，`:feature:news` 可进完整版和 Wear 版但不进演示版）② 严格控制可见性（模块外全标 `internal`/`private`）③ 自定义分发（Play Feature Delivery 按条件/按需分发）。
- **模块化能强化**（=「值得考虑」的软理由）：可伸缩性、所有权、封装、可测试性、构建时间。

**「我是否适合采用模块化方法？」**（原文）：「如果您需要实现可重用性、严格控制可见性或使用 Play Feature Delivery，则**有必要**采用模块化方法。如果您尚未采用，但希望改善可扩缩性、所有权、封装或构建时间，那么模块化是一种**值得考虑**的方法。」

**常见误区（粒度三坑）**：
- **过于精细**：每个模块都有开销（构建复杂度 + 样板代码），复杂 build 配置难以保持一致；「如果开销抵消了可伸缩性方面的改进，则应考虑整合某些模块」。
- **过于粗略**：模块过大又成单体；「小项目中数据层放单一模块没问题，但变大后可能要拆」。
- **过于复杂**：「代码库的大小是一项决定因素。如果您预计项目不会变大到超过某个特定阈值，则不必考虑可伸缩性和构建时间。」

**模块类型**：数据模块（repository 公开为 API，数据源隐藏）/ 功能模块（一个屏幕或一组相关屏幕，底部导航每个目标=一个功能）/ 应用模块（入口，依赖 feature，提供根导航，**支持 build 变体→单应用模块可编译多个二进制**）/ 通用模块（core：界面/分析/网络/实用程序）/ 测试模块。

**依赖方向与通信**：app → feature → core；feature 之间互不可见（NiA 用 `feature:x:api` 只放导航 key，`impl` 放其余；**feature 的 impl 只能依赖另一 feature 的 api**）。模块间传**基元 ID 不传对象**（避免循环依赖 + 保持单一信息源）。

**依赖项反转（api/impl 拆分）何时做**：多样功能 / 多个应用 / 独立团队 / **大型代码库**。

**常见最佳实践**：① 版本目录 + **惯例插件（convention plugins）**集中配置 ② 尽可能少公开（`internal`、`implementation` 优先于 `api`）③ **首选 Kotlin/Java 库模块而非 Android 库模块**（「Android 模块会产生开销，应当优先尽可能多地使用 Kotlin 或 Java 库」）。

### 2.2 三个社区先例【实证：GitHub raw / gh api】

| 项目 | 形态 | 模块数 | 关键证据 |
|---|---|---|---|
| **Now in Android**（android/nowinandroid） | 多 Gradle 模块 | **~30 个**（`core:*` 16 个 + `feature:*:api/impl` 10 个 + app/lint/sync/benchmarks） | settings.gradle.kts 全量 include；`build-logic` 惯例插件；每模块 README 带依赖图（CI 自动更新）；官方定位「**fully modularized**」 |
| **AndroidProject-Compose**（Joker-x-dev，118★） | **单 :app + 包级分层** | **1 个**（settings.gradle.kts 只有 `include(":app")`） | 自称「Jetpack Compose **单模块脚手架**」；`core/` 13 包（annotation/base/data/database/datastore/designsystem/model/navigation/network/result/state/ui/util）+ `feature/` 4 包（main/auth/user/demo） |
| **DSH-Android**（jackwener，1185★） | **单 :app + 包级分层** | **1 个** | C7 文档记录其 Kotlin 侧 `core/engine、core/session、core/capability、core/model、core/platform、core/trigger、core/provider、core/data + feature/ + 根包`；release APK 101.1MB |

**NiA 的「粒度」自述**（ModularizationLearningJourney.md 原文）：「我们的目标是**在一个相对小的应用过度模块化**和**展示一个适合大得多的代码库的模式**之间找到平衡……如果数据层小，放单一模块没问题；但 repository 和数据源开始增长时，就值得拆。」——即 NiA 的 ~30 模块是**为教学/大型代码库展示模式**，不是小应用的必需。

### 2.3 对 QCode C7 的判断

| 维度 | QCode 现状 | 对照 | 判断 |
|---|---|---|---|
| Gradle 模块 | 单 `:app`（settings 只 include :app） | APC / DSH 同形态 | **单 :app 合法**，不必拆模块 |
| 代码规模 | 49,131 行 / 182 kt 文件 | NiA 自述「相对小的应用」 | 未到「全量编译超几分钟」阈值【推测：需实测 build 时间确认】 |
| 团队 | 单人/小团队（秦教授 + 代理） | 官方「独立团队」才需 api/impl 拆 | **多人冲突条件不满足** |
| 分层现状 | `ui/ + data/ + engine/ + rpc/`（按技术分） | DSH/APC 按 `core/ + feature/`（按职责分） | **要改成 core/ + feature/**（C7 文档已定） |
| 可见性控制 | 包级（无 Gradle 边界） | 官方「包之间没有 Gradle 依赖边界，靠目录规范 + 审查维护」 | 接受「软边界」即可 |

**结论**：
1. **C7 做包级拆分（core/ + feature/），不拆 Gradle 模块**——APC + DSH 双先例 + 官方「单应用模块支持 build 变体」确认。拆 Gradle 模块是「过于精细」坑。
2. **粒度照 C7 文档的 7+6 包**（core/engine、capability、session、provider、plugin、settings、data + feature/shell、settings、conversation、panel、account、components），**不再细拆**（避免样板开销坑）。
3. **convention plugins / build-logic 不需要**——那是多 Gradle 模块才需要的（NiA 用 build-logic 管 30 个模块的配置一致性）。单 :app 包级拆分用不上。
4. **C7 与 C1-C6 的价值排序**（C7 文档自己的判断，本次调研认可）：**ZCodeServices 按频道拆成 6 个 service 类（C1-C6，~5-6 天）是真价值**（改一个频道不动全身）；**core/ 包搬移（C7，~2-3 天）是机械劳动**（改几百 import，收益是「好看」）。推荐顺序 **C1→C6→C7**。
5. **C7 对 lite 的支撑**：core/feature 拆完后，lite 的「入口隐藏」更干净（feature/ 是 UI 层，lite 在 feature 级过滤；SettingsSection 加 `lite: Boolean` 标记）。**但 C7 不是 lite 的前置条件**——BuildConfig.LITE 不拆包也能隐藏入口（C7 文档 + lite 方案都确认）。**顺序建议：lite 先做（C 档 BuildConfig 开关），C7 包拆分跟着 lite 的 feature/ 整理一起做**（一次搬移，别搬两回）。

---

## ③ APK 瘦身最佳实践（按「哪几刀最狠」排序，针对 QCode 的体积构成）

### 3.0 真机 APK 一手解剖【实证：`unzip -v dist/qcode-2026120914-debug.apk`，199.59MB】

| 类别 | 文件数 | **APK 内（压缩后）** | 解压后 | 说明 |
|---|---|---|---|---|
| **lib/arm64-v8a** | 236 | **82.9MB** | 201.4MB | Deflate 压缩（省 59%） |
| **assets** | 26 | **73.8MB** | 75.4MB | engine.zip 31.90 + build-tools.zip 30.05 + Chaquopy ~11.2（已是 zip，几乎不再压缩） |
| **dex** | 14 | **41.1MB** | 41.1MB | **Stored（不压缩！）** classes.dex 18.64 + classes14.dex 13.79 + 12 个小 |
| res | 144 | 1.1MB | 1.1MB | 资源极少 |
| other | 76 | 0.6MB | 0.7MB | META-INF 等 |
| **合计** | 498 | **199.6MB** | 319.7MB | |

**dex 构成**（strings 解剖）：classes.dex 18.6MB 几乎全是 Compose（ui 2915 + runtime 2292 + foundation 1778 + material3 1098 + animation 342）；classes14.dex 13.8MB = Compose ui 1336 + coroutines + markdown（org/intellij 115 + mikepenz 104）+ kotlinx-serialization + okhttp3。**41MB dex 里 Compose 占 ~32MB**。

**构建配置实读**（`android/app/build.gradle.kts`）【实证】：
- `ndk { abiFilters += "arm64-v8a" }`（第 25 行）→ **已 arm64-only**
- `isMinifyEnabled = false` + `isShrinkResources = false`（第 51-52 行）→ **R8 完全关**
- `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")` 但 **proguard-rules.pro 是空文件**（全注释）→ R8 从未配置
- `packaging.jniLibs.useLegacyPackaging = true`（第 82 行）→ lib 压缩进 APK（对体积最优）
- AGP **9.4.1** / Kotlin 2.4.21 / Chaquopy **17.2.0** / configuration-cache + parallel + caching 全开
- 依赖很瘦：core-ktx、activity、lifecycle、coroutines、serialization、okhttp、compose、markdown-m3、highlights（**无 Hilt、无 Room**）

### 3.1 七刀排序（最狠 → 最没空间）

#### 刀 1：R8 full mode + 资源缩减（当前完全没开）——省 ~13-21MB【实证配置 + 推测幅度】

**官方依据**（developer.android.google.cn/studio/build/shrink-code，即 /topic/performance/app-optimization/enable-app-optimization）【实证】：
- R8 三阶段：代码缩减（摇树）+ 逻辑优化（内联/类合并）+ 混淆（缩短名）。
- **R8 full mode 自 AGP 8.0 默认启用**（`android.enableR8.fullMode=false` 才关）。
- **优化型资源缩减**（AGP 8.12 引入、9.0 默认）：「资源被视为程序代码的一部分形成引用图……**应用大小可缩减 50% 以上**」（原文，针对多设备类型共享资源的应用）。
- AGP 9.1 默认 repack classes（移顶层未命名包，进一步压 dex）；AGP 9.3 新 `optimization {}` DSL + `keepRules` 源集。
- 最佳实践原文：「完整模式启用 R8 + 混淆/优化/缩减全开 + 资源缩减 + 优化保留规则 + Jetpack Keep 注解」。

**QCode 的账**：dex 41.1MB **Stored 不压缩**（R8 省多少 APK 就省多少，1:1）。Compose 为主的应用，R8 full mode 典型缩 30-50%【推测】→ 41.1 → **~20-28MB，省 ~13-21MB**。

**风险与工作量**【推测 + 实证配置】：
- `proguard-rules.pro` 空 → 要写 keep 规则 + 回归。重点：kotlinx-serialization（`@Serializable` 插件多自动处理，但反射路径要验）、okhttp（自带 consumer 规则）、**Chaquopy 17.2 的 Java bootstrap**（Chaquopy 14+ 自带 consumer keep 规则，需实测确认）、Compose（R8 友好）。
- 诊断包（`isDebuggable`）与 R8 的堆栈还原（AGP 8.6+ 默认带文件名/行号）。
- **这是社区第一刀，QCode 没用**——单 :app、依赖瘦、无 Hilt，R8 接入成本相对低。

#### 刀 2：engine.zip node-pty 瘦身（已造好验证过，被回滚）——省 ~16MB【实证】

**一手证据**（commit `e2ff4c6` + `engine/out/` 两个 zip 对比）【实证】：
- full engine.zip：32.36MB（盘）/ 134.4MB（解压）/ 2801 文件 / **node-pty 286 条目**。
- slim engine.zip（`.slim-900a0798.bak`）：16.39MB（盘）/ 66.6MB（解压）/ 2514 文件 / **node-pty 0 条目**。
- commit 原文：「node-pty 无安卓版（服务端只在用到终端时加载），上游 prebuilds 只有 darwin/win32（**win32 是 57.6MB 的 Windows 调试符号**），third_party/conpty 的 Windows 二进制与 winpty 源码（3.6MB）一并排除……**engine.zip 128MB → 16.4MB（解压 66.6MB），APK 预计 199.6 → ~148MB**。stage 级清理，不动上游 assets.mjs。**验证：380 测试全过；shim S1/S2 + 模块开关交叉校验 2 switches OK**。」
- **回滚原因**（任务背景）：sshd 桥/sha256 同步问题，最终 APK 2026120918 用回旧 engine.zip（含 node-pty）。**瘦身本身验证过能跑**。

**账**：node-pty 61.4MB 解压（prebuilds 57.8 + conpty/winpty 3.6）→ engine.zip 盘上省 **~16MB**（32.36→16.39）。**修好 sha256/sshd 同步即回收**。
**唯一小心点**：node-forge 1.6MB 必须留（`ensureAppCaCert` 静态 import 链，砍了模块加载期崩，try/catch 接不住）。

#### 刀 3：lite 变体砍 assets+lib——省 ~50-60MB【实证构成 + 推测合计】

| 砍项 | 盘上省 | 依据 |
|---|---|---|
| **build-tools.zip**（assets 30.05MB，已压缩） | **~30MB** | lite 不带安卓构建（BuildToolsInstaller 跳过）【实证大小】 |
| **Chaquopy Python**（assets ~11.2MB：requirements-common.imy 4.59 + stdlib-common.imy 4.33 + stdlib-arm64 1.50 + bootstrap 0.60 + …；lib ~12.8MB：libpython3.12 6.39 + libcrypto_python 4.33 + libsqlite3/ssl_python…） | **~11MB assets + ~5MB lib ≈ 16MB** | lite 不带 Python（gradle 去 Chaquopy 插件）【实证大小】 |
| **libesbuild.so**（10.9MB 解压，Vite/vitest 用） | **~4.5MB** | lite 砍前端工具链【实证大小】 |
| **Termux 便利工具**（tmux/strace/lsof/psmisc/htop/ncdu/less/nano/dos2unix/wget/socat/net-tools/iproute2 + 依赖链 ~25MB 解压） | **~10-12MB** | lite 228→~60 命令【实证清单 + 推测盘上】 |
| （可选）**adb/fastboot/bootimg/lp 工具**（libzcode-adb 3.4 + fastboot 2.3 + scalar/lpdump/lpmake/lpadd/lpflash/lpunpack ~9 + absl ~3 ≈ 17.7MB 解压） | **~7MB** | lite 方案**保留** adb（刚做完的功能）；若再砍则 +7MB |

**刀 3 合计**：~50-60MB（保留 adb/sshd/git/fd 的口径）。

#### 刀 4：ABI split——**已经做过，0 空间**【实证】

- `abiFilters += "arm64-v8a"`（build.gradle.kts:25）→ APK 已只含 arm64。DSH-Android 同（`abiFilters += "arm64-v8a"`）。
- **Chaquopy FAQ 原文**（chaquo.com/chaquopy/doc/current/faq.html「How can I make my app smaller?」）【实证】：「You can also try reducing the number of ABIs……**Because of the way Chaquopy packages its native components, the APK splits and app bundle features won't help much.** Instead, use a product flavor dimension」——即 Chaquopy 场景下 splits/bundle 对 ABI 帮助不大，要用 flavor。QCode 已 arm64-only，**这刀已收**。
- 反向：除非要支持 armeabi-v7a/x86_64（会**变大** 2-3 倍 lib），否则无空间。

#### 刀 5：useLegacyPackaging / 压缩——**已最优，0 空间**【实证】

- `useLegacyPackaging = true`（extractNativeLibs=true）→ lib **Deflate 压缩**进 APK（201.4→82.9MB，省 59%）。
- 若改 `false`（默认，extractNativeLibs=false）→ lib **Stored 不压缩**（201.4MB 盘上！）→ APK 变大但安装快/mmap 直读。**对体积而言当前设置已最优**，别动。
- 注：node 启动器/ripgrep 要作为可执行文件落 nativeLibraryDir，所以必须 extractNativeLibs=true（build.gradle.kts:81 注释）。

#### 刀 6：Play App Bundle / dynamic delivery——**sideload 场景不适用**【实证 + 推测】

- QCode + DSH 都**不在 Google Play**（sideload，SHA-256 核对，DSH README 原文「不在 Google Play 上分发……核对 SHA-256」）。
- App Bundle 的 per-ABI/per-density 拆分、**Play Feature Delivery 的按需/条件分发**（featdel 指南：安装时分发/按需分发/条件分发/免安装分发四种）都**需要 Play 商店**。
- **唯一例外**：若 QCode 将来上 Play，可把 build-tools（30MB）/Chaquopy（16MB）做成 **on-demand feature module** → base APK ~140MB，用到时再下。**但这是远期选项，不是 lite 第一刀**。
- 结论：**sideload 口径下，flavor + BuildConfig.LITE 才是对的路**（不是 DFM）。

#### 刀 7：dex 14 文件 / multidex / baseline profile——R8 顺带解决

- 14 个 dex（classes.dex 18.6 + classes14 13.8 + 12 小）是 R8 关 + multidex 的产物。R8 开启后合并/缩减，dex 文件数也会降。
- baseline profile **不省体积**（省启动时间），与瘦身无关。

### 3.2 lite 总账【推测，基于实证构成】

```
199.6MB（现状）
 - R8 full mode            ~17MB（41.1→~24，取中值）
 - node-pty 引擎瘦身       ~16MB（实证 32.36→16.39）
 - build-tools.zip         ~30MB（lite 砍）
 - Chaquopy（assets+lib）  ~16MB（lite 砍）
 - esbuild                 ~4.5MB（lite 砍）
 - Termux 便利工具         ~11MB（lite 228→60）
────────────────────────────────
 ≈ 105MB（保留 adb/sshd/git/fd/documents 的口径）
```
**落点 ~105MB**，与 lite 方案「~150MB（保守）/ ~80-100MB（激进）」区间吻合；若 lite 再砍 adb（-7）+ sshd（-2）+ documents（-2）→ **~92MB**。**DSH 基线 101MB 佐证 ~105MB 是合理落点**（QCode-lite ≈ DSH + 必要增量）。

---

## ④ Node / V8 / Chaquopy / Termux 瘦身与调优

### 4.1 libnode.so 78.25MB 能不能裁【实证解剖 + 推测】

**一手解剖**（`readelf -SW` + `file`）【实证】：
- **已 stripped**（`file` 报 stripped，无 `.debug_*` 段）——strip 这刀已收。
- 段构成：**.text 48.27MB**（V8 JIT+解释器+Node C++ builtins 代码）+ **.rodata 18.44MB**（ICU 数据？V8 表）+ .eh_frame 6.11MB + .rela.dyn 2.79 + .dynstr 2.40 + .data.rel.ro 1.31 + .dynsym 1.04 + .eh_frame_hdr 1.03 + … = **82.2MB**。
- 来源：Node **24.22.1**，复用 DSH 的 libnode.so（docs/02 架构设计第 528 行），NDK r29 构建，DSH 以 GitHub Release 预编译产物分发（`native/prebuilt.sh fetch`，含 unstripped symbols 单独发）。

**对照**【实证】：**Termux nodejs 26.14.0 aarch64 deb 只有 10.6MB（压缩）**（mirrors.ustc.edu.cn 实测 content-length）→ 其 libnode.so 解压后远小于 78MB（估 ~25-35MB）。说明 **DSH/QCode 的 libnode 是「全量构建」**（full ICU + 全 builtins），Termux 是裁剪构建。

**裁 libnode 的选项**（全需**重编 Node**，高风险）【推测】：
- `--with-intl=small-icu`（或 system-icu）→ .rodata 省 ~5-10MB（若内嵌 full ICU）。
- `-fvisibility=hidden` + version script → .dynsym/.dynstr 省 ~3MB（Node 导出符号极多）。
- .eh_frame 6MB（异常展开表，V8 用，难去）。
- .text 48MB 是 V8+Node 本体，**不关功能裁不动**。

**判断**：libnode 是**引擎本体（产品核心）**，裁它是「重编 Node」领域，**中期选项、不是 lite 第一刀**。DSH-Android（1185★）带着同一份 78MB libnode 出 101MB APK → **libnode 不是异常，QCode 的增量才是**。**lite 阶段不动 libnode**；若将来要冲 ~90MB，再评估 small-icu 重编（省 ~5-10MB，风险中）。

### 4.2 V8 flags（内存调优，非体积）【实证：V8 源码 + nodejs.org + dmcquay blog】

**V8 flag-definitions.h 原文**（raw.githubusercontent.com/v8/v8/main）【实证】：
- `max_semi_space_size`（默认 0=auto）：「max size of a semi-space (in MBytes), **the new space consists of two semi-spaces**」。
- `max_old_space_size`（默认 0=auto）：「max size of the old space (in Mbytes)」。
- `max_heap_size`：「both max_semi_space_size and max_old_space_size take precedence. **All three flags cannot be specified at the same time**」。
- `optimize_for_size` 蕴含 `max_semi_space_size=1`；`predictable_gc_schedule` 蕴含 `max_semi_space_size=4`。

**`--max-executable-size`**（dmcquay.github.io 2017「nodejs-memory-allocation」原文，即内部内存文档引的「V8 经典」源）【实证】：「**the maximum size of heap reserved for executable code (the native code result of just-in-time compiled JavaScript)**」——限 JIT 代码保留区（code range）。在 v8.h（V8 C++ API）里有对应概念（gh code search 2104 命中）。

**nodejs.org/api/cli.html**「Useful V8 options」段列出 `--max-heap-size / --max-old-space-size / --max-semi-space-size`【实证】。

**QCode 的账**（内部内存基线 + 电耗方案）【实证基线】：
- 现状只设 `--max-old-space-size=1536`（1M 上下文会话需要，不动）。
- 加 `--max-semi-space-size=8` → 省 **~24MB RSS**（:engine 80MB PSS 的大头是 young gen）。
- 加 `--max-executable-size=128` → 省 JIT 保留区（默认可达 512MB 保留）。
- **风险**：semi-space 太小 → GC 频繁 → CPU 升。上线前 P26 跑长会话 A/B（heapUsed 峰值 + CPU 时间）。
- 这三刀是**内存/电耗**线（省 Swap/RSS），与**体积**线（APK MB）正交——但同属「Qcode-lite 下一步计划」的两个方向，报告里都列。

### 4.3 Chaquopy Python 9.5MB（assets）+ 12.8MB（lib）取舍【实证】

**Chaquopy FAQ「How can I make my app smaller?」原文**【实证】：检查 ① Python 源码目录（全打进 app）② pip requirements ③ ABI 数量；「**APK splits and app bundle features won't help much**，用 product flavor dimension」。

**QCode 的 Chaquopy 账**（build.gradle.kts pip 块 + APK assets 解剖）【实证】：
- assets：requirements-common.imy **4.59MB**（pip 包：requests/tzdata/PyYAML/openpyxl/python-dateutil/black/isort/pyflakes/pycodestyle/mccabe/Pillow）+ stdlib-common.imy **4.33MB** + stdlib-arm64-v8a.imy **1.50MB** + bootstrap.imy 0.60 + cacert.pem 0.14 + bootstrap-native/*.so ~0.6 ≈ **11.2MB**。
- lib：libpython3.12 6.39 + libcrypto_python 4.33 + libsqlite3/ssl_python… ≈ **12.8MB**。
- **取舍**：lite 方案**保留** Python crypto（sshd/adb 链）→ 但 **pip 包可裁**：black/isort/pyflakes/pycodestyle/mccabe（代码格式化/lint，~2-3MB）+ openpyxl/Pillow（若 lite 不要 Excel/图片处理）→ requirements-common.imy 可省 ~3-5MB【推测】。
- **stdlib 裁剪**（社区先例，内部电耗方案 P3 提过「Chaquopy 标准库裁剪省 APK 不省 RSS，收益错位」）：stdlib-common.imy 4.33MB 含全标准库，lite 可裁掉不用的模块（tkinter/test/unicodedata 大数据等）省 ~1-2MB【推测】。
- **lite 大裁**：整个 Chaquopy 去掉（gradle 去插件）→ 省 ~11MB assets + ~5MB lib 盘上 ≈ **16MB**（刀 3 已计）。

### 4.4 esbuild 11MB 能不能砍【实证】

**一手**（tools/fetch-esbuild.mjs + build-engine.mjs）【实证】：
- libesbuild.so 10.9MB = `@esbuild/android-arm64` **0.28.2** 的 Go 二进制（独立程序，非 JS）。
- 用途：**Vite、vitest 都要 esbuild**（前端工具链——agent 给手机上的 web 项目跑构建/测试时用）。EngineEnv.kt 设 `ESBUILD_BINARY_PATH` 指它。
- build-engine.mjs 第 184 行 `verifyEsbuildBinary()` 校验（版本/SHA256 不符不出包）。

**判断**：esbuild 是**「agent 在手机上构建 web 项目」的能力**。Qcode-lite 若砍「前端工具链」场景（agent 不跑 Vite/vitest）→ **esbuild 10.9MB 解压 / ~4.5MB 盘上可砍**【实证大小 + 推测取舍】。lite 方案已列「砍 libesbuild」。**这是 lite 的一个明确取舍点**：保留 = agent 能构建 web 项目；砍 = 省 4.5MB。

### 4.5 Termux 工具链「按需子集」打包先例【实证】

**QCode 现状**（tools/fetch-termux-tools.py 实读）【实证】：
- **方案 B「全量基础环境」**：COMMANDS 清单 **~37 个包名**（coreutils/findutils/grep/sed/gawk/tar/gzip/bzip2/zstd/diffutils/patch/which/file/less/nano/dos2unix/iconv/curl/wget/openssh/openssh-sftp-server/socat/net-tools/iproute2/git/make/unzip/zip/android-tools/procps/tree/htop/ncdu/fd/jq/tmux/strace/lsof/psmisc/dash/mksh）→ 展开 **228 命令 / 89 包 / ~25MB+依赖链**。
- 机制：每命令一个 `libzcode-<命令>.so`（multi-call 主程序副本）+ 依赖链库原名；`termux.lock.json`（版本/地址/校验）+ `termux-links.json`（命令→lib 映射，EngineInstaller 据此在 files/bin 建链接）；USTC 镜像下载；RENAME 表处理 `.so.3` 版本号（Gradle jniLibs 只认 `lib*.so` 结尾）+ PATCHES 原地改 NEEDED。
- 三条铁律：① App 只能执行 nativeLibraryDir/系统目录的程序（所以命令都叫 lib*.so）② musl 静态链接调 faccessat2 被杀（Termux 是 bionic 动态链接，不撞）③ 不用 BusyBox（Termux coreutils 是 multi-call）。

**社区先例：saturn-agent `runtime/import_termux.py`**（gh code search「termux.lock.json」命中，gouravraghuwanshi/saturn-agent）【实证】：
- **同款机制**：「Termux is only a source of Bionic-compiled binaries; the app never needs Termux installed」——解析包索引 + 依赖闭包（减 SKIP）+ 下 .deb 验 SHA-256 + 解包 + 拷可执行文件和依赖库进 `jniLibs/arm64-v8a`（**可执行文件变 `libx_<name>.so`，版本 soname `libfoo.so.3` 变 `libfoo3.so`，DT_NEEDED/DT_SONAME 原地改写**）+ 重写硬编码 `/data/data/com.termux/files/usr/bin/sh` → `/system/bin/sh` + 数据文件（CA bundle/git templates）进 `assets/usr-data.zip`。
- **关键差异——子集裁剪**：saturn-agent 的 `WANT` 只有 **9 个包**（nodejs-lts/bash/git/ripgrep/fd/curl/ca-certificates/gh/openssh）+ `SKIP` 5 个（termux-tools/resolv-conf/less/perl/openssh-sftp-server）。**即「按需工具子集」的社区实证**：不是全量 89 包，而是按 agent 实际要跑的命令挑 9 个包。

**对 QCode 的判断**【实证 + 推测】：
- QCode 的 fetch-termux-tools.py **已经有 COMMANDS 清单 + lock 文件**，裁子集 = **改 COMMANDS 清单**（228→~60 命令，砍 tmux/strace/lsof/psmisc/htop/ncdu/less/nano/dos2unix/wget/socat/net-tools/iproute2 + 依赖链）——**机制现成，只改清单**，省 ~10-12MB 盘上（刀 3 已计）。
- saturn-agent 证明「9 包子集」是 agent 类应用的合理粒度；QCode lite 的 ~60 命令（25 包）比 saturn-agent 宽（多了安卓构建/文件处理），但同范式。
- **进一步**：saturn-agent 的 `usr-data.zip`（CA bundle/git templates 进 assets）是 QCode 可借鉴的「数据文件与可执行文件分离」做法（QCode 的 sshd_config/moduli 已在 engine/ssh/）。

---

## ⑤ lite 变体先例（BuildConfig 开关 + flavor 双轨 lite）

### 5.1 FadCam（anonfaded/FadCam）——BuildConfig.LITE + flavor 双轨的完整先例【实证：gh api contents】

**一手**（app/build.gradle.kts）【实证】：
- `buildConfigField("boolean", "LITE_EDITION", "false")`（defaultConfig）+ `buildConfigField("String", "TIER", "\"FREE\"")` + `ENABLE_PRO_REMINDER`——**per-variant 覆盖**。
- `productFlavors`：`notesPro`/`calcPro`/`weatherPro`（dimension="pro"，各带 `applicationIdSuffix` + `resValue("string","app_name",…)` + `manifestPlaceholders["appLabel"]`）+ **Lite line**（「Lite tiers are flavors of their own」）。
- **ABI split 策略按 tier 分**：「arm64-only ABI policy applies to **Full Pro-tier** builds only. The **LITE line ships UNIVERSAL**（all ABIs + universal APK）so every device can install——**Lite has ~no native code, so universal costs ~0 MB extra**」。
- 注释里的实战坑：Lite 的 beta 版本号住在 `liteVersionName` 里（不继承 Full 的 DEBUG_VERSION_SUFFIX，否则 in-app updater 解析出 `1.0.0-beta1-beta10.7.2`）。

**对 QCode 的映射**【推测】：
- QCode lite = **FadCam 的「Lite line」范式**：`flavorDimensions += "edition"` + `create("full"){LITE=false}` + `create("lite"){LITE=true}` + `applicationIdSuffix`（可选，让 lite 与 full 共存）+ `resValue app_name`（Qcode-lite 标签）。
- **但 QCode 与 FadCam 相反**：FadCam 是「Lite 无原生代码→universal ABI 免费」；QCode 是「**lite 砍原生代码（lib/assets）→ lite 更小**」。QCode 的 lite 体积收益全在 lib/assets 裁剪（刀 3），不在 dex。
- FadCam 证明「**BuildConfig 字段 + flavor + applicationIdSuffix + resValue**」是社区成熟双轨做法——lite 方案「先 C（BuildConfig 开关）后 A（flavor）」的路径有先例背书。

### 5.2 社区规模【实证：gh code search】

- **`BuildConfig.LITE`**：全 GitHub **318 命中**（FadCam 等）。
- **`create("lite")` in build.gradle.kts**：**161 命中**（aaa1115910/bv、anonvector/SlipNet、zly2006/zhihu-plus-plus、leekleak/traffic-light、knoop7/Ava-Pro、zzyoxml/md3Music 等）。
- 即「lite flavor」是**常见社区模式**，不是 QCode 独创。

### 5.3 dynamic feature module 做 lite 的可行性【实证 + 推测】

- **机制**（featdel 指南）【实证】：DFM 四种分发——安装时（默认）/ 按需（`SplitInstallManager` 请求下载）/ 条件（硬件/区域/API）/ 免安装。**需要 Play App Bundle**。
- **QCode 可行性**【推测】：
  - QCode **sideload**（不在 Play）→ DFM 的按需下载**走不通**（SplitInstall 要 Play 商店服务）。
  - **除非上 Play**：可把 build-tools（30MB）/Chaquopy（16MB）/Termux 工具做成 on-demand feature module → base APK ~105MB，用到再下。**远期选项**。
  - **sideload 口径下的替代**：flavor + BuildConfig.LITE（lite 变体直接不打那些 lib/assets）——**这就是 lite 方案「先 C 后 A」的路径**，不需要 DFM。
- **结论**：**DFM 做 lite 仅在上 Play 时可行**；sideload 用 flavor 即可。**QCode 当前 sideload → flavor 是对的路，DFM 是远期**。

### 5.4 DSH-Android 的「引擎按需运行」先例（内存线，非体积）【实证】

- DSH README 原文：「**引擎按需运行**：默认任务结束 **5 分钟后引擎就停止**，App 退到后台后插件的定时器、机器人连接也会随之停止，这是**有意的省电设计**。用心跳/QQ 机器人这类要一直在线的插件时，在 设置→关于→后台保活 打开「引擎常驻」。」
- **对 QCode 的映射**：内部内存基线「zcode-cli ×2 Swap 296MB（全家 46%）+ 闲置还页/优雅退出」正是 DSH 已做的范式——**DSH 1185★ 证明「引擎闲置 5 分钟停止 + 保活开关」是 agent 类应用的成熟做法**。QCode 的「zcode-cli 闲置还页/优雅退出」（内存线最狠一刀）有 DSH 先例背书。

---

## ⑥ 对「下一步工作计划」的建议

### 6.1 C7（Kotlin 侧模块化）取舍

| 问题 | 建议 | 依据 |
|---|---|---|
| **拆 Gradle 模块还是包级？** | **包级（core/ + feature/），不拆 Gradle 模块** | 官方「单应用模块支持 build 变体」+ APC/DSH 双先例 + QCode 单人小团队 49K 行（多人冲突/编译超时条件不满足）【实证】 |
| **C7 做不做？** | **做，但排在 C1-C6 之后** | C7 文档自己的判断（C1-C6 真价值 / C7 机械劳动）+ 本次调研认可【实证文档】 |
| **拆到什么粒度？** | core/ 7-8 包 + feature/ 6 包，**不再细** | 官方「过于精细」坑 + NiA「数据层小放单模块没问题」【实证】 |
| **convention plugins / build-logic？** | **不需要**（单 :app 用不上） | 官方「惯例插件解决多模块配置一致」——单模块无此问题【实证】 |
| **C7 与 lite 的顺序？** | **lite 先（BuildConfig 开关），C7 包搬移跟着 lite 的 feature/ 整理一起做**（一次搬移别搬两回） | lite 方案「先 C 后 A」+ C7 文档「core/ 包重构可和服务拆分并行」【推测】 |
| **真正该先做的** | **ZCodeServices 按频道拆 6 个 service 类（C1-C6，~5-6 天）** | C7 文档：969 行全频道混在一起，拆完「改一个频道不动全身」，15+ 调用方走委托兼容期【实证文档】 |

**一句话**：**C7 值得做（包级、不拆模块、7+6 包粒度），但它不是 lite 的前置条件，也不是体积/内存的收益来源——它是「维护性」投资。体积和内存的大头在 ③④ 的 lib/assets/dex 三刀。计划里 C7 排 lite 之后、C1-C6 排 C7 之前。**

### 6.2 Qcode-lite 实现路径与预期收益

**路径（lite 方案「先 C 后 A」+ 本次调研背书）**：

| 阶段 | 内容 | 省 | 先例 |
|---|---|---|---|
| **第 0 步（独立于 lite，最狠）** | **开 R8 full mode + 资源缩减**（写 proguard-rules.pro：serialization/okhttp/Chaquopy keep + 回归） | **~13-21MB** | 官方 shrink-code 指南；AGP 9.4.1 默认 full mode【实证】 |
| **第 0 步（独立于 lite）** | **修 sha256/sshd 同步，回收 node-pty 瘦身**（e2ff4c6 已验证 380 测试过） | **~16MB** | commit e2ff4c6【实证】 |
| **C 档（功能 lite）** | `BuildConfig.LITE` 开关：设置页 18→4 分区、页面 6→3、面板 5→1、引擎模块 10→3-4、砍开机登录 | dex ~7-10MB + 运行时 22-62MB RSS | FadCam LITE_EDITION + 318 命中【实证】 |
| **A 档（体积 lite）** | flavor `edition`（full/lite）：lite 变体砍 build-tools.zip（30）+ Chaquopy（16）+ esbuild（4.5）+ Termux 便利工具（11） | **~50-60MB** | FadCam flavor 双轨 + Chaquopy FAQ flavor dimension【实证】 |
| **内存线（与体积正交）** | V8 三件套（semi-space=8 省 24MB RSS + executable-size=128）+ MCP 进程收敛（22-55MB RSS）+ zcode-cli 闲置还页（Swap 296MB）+ loop-watch 放宽 + 灭屏策略 | RSS/Swap 大头 | DSH「引擎按需运行 5 分钟停止」先例【实证】 |

**预期收益总账**【推测，基于实证构成】：

| 项 | 现状 | lite 后 | 省 |
|---|---|---|---|
| **APK** | 199.6MB | **~105MB**（保留 adb/sshd/git/fd/documents）/ ~92MB（再砍 adb/sshd/documents） | **~50%** |
| dex | 41.1MB | ~24MB（R8）| ~17MB |
| assets | 73.8MB | ~28MB（engine slim 16 + 无 build-tools/chaquopy）| ~46MB |
| lib | 82.9MB | ~52MB（砍 esbuild/termux 便利/chaquopy lib）| ~31MB |
| Kotlin 代码 | 49,131 行 | ~35,000 行 | 28.7% |
| 设置分区 / 页面 / 面板 / 引擎模块 | 18/6/5/10 | 4/3/1/3-4 | 78%/50%/80%/65% |
| Termux 命令 | 228 | ~60 | 74% |
| 运行时 PSS / Swap | 195MB / 643MB | ~133-173MB / ~609MB（14 项）+ V8/MCP/闲置三刀另省 | 11-32% / ~5% + |

**落点校验**：~105MB ≈ **DSH-Android 101MB 基线 + QCode 必要增量**（agent 16MB + server 10.4MB + documents 5.1MB 等）——**合理，不是拍脑袋**【实证锚点】。

### 6.3 三个「待拍板」的调研补充意见

1. **node-pty 砍不砍**（lite 问题 3）：**砍**——e2ff4c6 已验证（380 测试过 + 0 linux prebuild + win32 .pdb 52.8MB 纯浪费），只需修 sha256/sshd 同步。node-forge 1.6MB 留（ensureAppCaCert 静态 import 链）。【实证】
2. **pnpm 砍不砍**（lite 问题 5）：**lite 砍**（vendor/pnpm 15.6MB，「在手机上装包」基础版不需要）；saturn-agent 先例证明 agent 类应用工具子集可以很窄。【实证 + 推测】
3. **Chaquopy 砍不砍**（lite 问题 6）：**lite 大裁砍**（省 ~16MB）；若保留 Python crypto 则**裁 pip 包**（black/isort/flake8 三件套/openpyxl/Pillow，省 ~3-5MB）+ **裁 stdlib**（省 ~1-2MB）。Chaquopy FAQ 原文「splits/bundle 帮助不大，用 flavor」。【实证】
4. **esbuild 砍不砍**（lite 隐含）：**lite 砍**（省 ~4.5MB）——代价是 agent 不能在手机上跑 Vite/vitest 构建 web 项目。这是 lite 的一个明确功能取舍点。【实证】
5. **R8 开不开**（本次调研新发现，lite 方案未列）：**开，且是第 0 步**（独立于 lite，full 版也受益 ~13-21MB）。AGP 9.4.1 默认 full mode，proguard-rules.pro 空文件是唯一的坑。**这是社区第一刀，QCode 没用**。【实证配置 + 推测幅度】

---

## ⑦ 来源清单

### 官方文档（developer.android.google.cn 镜像，GFW 波动走 CN 镜像）
- Android 模块化指南（landing）：https://developer.android.com/topic/modularization （镜像 https://developer.android.google.cn/topic/modularization?hl=zh-cn）【实证：优势两档/粒度三坑/「我是否适合」原文】
- 模块化模式（patterns）：https://developer.android.com/topic/modularization/patterns （镜像 …/topic/modularization/patterns?hl=zh-cn）【实证：模块类型/依赖方向/通信/依赖反转/最佳实践/「首选 Kotlin-Java 模块」原文】
- R8 与资源缩减（shrink-code = app-optimization/enable-app-optimization）：https://developer.android.com/studio/build/shrink-code （镜像 …/studio/build/shrink-code?hl=zh-cn 与 …/topic/performance/app-optimization/enable-app-optimization?hl=zh-cn）【实证：full mode 默认/优化型资源缩减「50%+」/AGP 版本表】
- Play App Bundle：https://developer.android.com/guide/app-bundle （镜像 …/guide/app-bundle?hl=zh-cn）
- Play Feature Delivery（动态分发）：https://developer.android.com/guide/playcore/feature-delivery （镜像 …/guide/playcore/feature-delivery?hl=zh-cn）【实证：安装时/按需/条件/免安装四种分发】
- 优化构建：https://developer.android.com/studio/build/optimize-your-build （镜像 …/studio/build/optimize-your-build?hl=zh-cn）

### GitHub 先例（raw / gh api）
- Now in Android（~30 模块 + build-logic）：https://github.com/android/nowinandroid ；settings.gradle.kts + docs/ModularizationLearningJourney.md（raw.githubusercontent.com/android/nowinandroid/main/…）【实证：模块清单/粒度自述】
- AndroidProject-Compose（单 :app + core/feature 包级）：https://github.com/Joker-x-dev/AndroidProject-Compose ；settings.gradle.kts + README.md【实证：include(":app")/13+4 包结构】
- **DSH-Android（1185★，APK 101.1MB，同架构）**：https://github.com/jackwener/DSH-Android ；app/build.gradle.kts + README.md + native/prebuilt.sh + releases/latest（v0.3.11，DSH-Android-v0.3.11-arm64.apk 101,079,945 bytes）【实证：abiFilters/minify=false/useLegacyPackaging/引擎按需运行 5 分钟/libnode 预编译】
- **FadCam（BuildConfig.LITE + flavor 双轨）**：https://github.com/anonfaded/FadCam ；app/build.gradle.kts（gh api contents）【实证：LITE_EDITION/TIER/productFlavors/ABI 按 tier 分】
- **saturn-agent（Termux 子集打包先例）**：https://github.com/gouravraghuwanshi/saturn-agent ；runtime/import_termux.py（raw）【实证：WANT 9 包/SKIP 5/libx_<name>.so/DT_NEEDED 改写/usr-data.zip】
- V8 flag 定义：https://github.com/v8/v8 ；src/flags/flag-definitions.h（raw）【实证：max_semi_space_size/max_old_space_size/max_heap_size 原文】
- termux-packages：https://github.com/termux/termux-packages ；nodejs 包（mirrors.ustc.edu.cn/termux/apt/termux-main/pool/main/n/nodejs/nodejs_26.14.0_aarch64.deb 10.6MB）【实证：Termux node 体积对照】
- gh code search：`BuildConfig.LITE`（318 命中）、`create("lite")` build.gradle.kts（161 命中）、`termux.lock.json`（15 命中）、`max_executable_size` v8.h（2104 命中）

### Node / V8 / Chaquopy
- Node.js CLI（V8 options）：https://nodejs.org/api/cli.html【实证：--max-semi-space-size/--max-old-space-size 列出】
- dmcquay「nodejs-memory-allocation」（2017，V8 三件套经典源）：https://dmcquay.github.io/_posts/2017-05-12-nodejs-memory-allocation.md（raw.githubusercontent.com/dmcquay/dmcquay.github.io/…）【实证：--max-executable-size「heap reserved for executable code (JIT native code)」原文】
- Chaquopy 文档：https://chaquo.com/chaquopy/doc/current/android.html （abiFilters/extractPackages/pyc）+ …/faq.html （**「How can I make my app smaller?」：源码目录/pip/ABI，splits+bundle 帮助不大用 flavor**）【实证】

### 项目一手（zcode-P26，/home/zealotq/WorkBuddy/2026-12-08-07-54-45/erhai-inherit/zcode-P26）
- `android/app/build.gradle.kts`（abiFilters arm64/minify=false/shrinkResources=false/useLegacyPackaging=true/Chaquopy 17.2.0 pip 块）【实证】
- `android/settings.gradle.kts`（include(":app")）+ `android/gradle.properties`（parallel/caching/configuration-cache）+ `gradle/libs.versions.toml`（AGP 9.4.1/Kotlin 2.4.21）【实证】
- `android/app/proguard-rules.pro`（**空文件**）【实证】
- `dist/qcode-2026120914-debug.apk`（199.59MB，`unzip -v` 解剖：lib 82.9/assets 73.8/dex 41.1 Stored/res 1.1）【实证】
- `engine/out/engine.zip`（32.36MB，2801 文件，node-pty 286 条目）vs `engine.zip.slim-900a0798.bak`（16.39MB，2514 文件，node-pty 0）【实证】
- commit `e2ff4c6`（build-engine: node-pty 整目录排除 + licenses 去重，APK 199.6→~148MB，380 测试过）【实证】
- `tools/fetch-termux-tools.py`（COMMANDS ~37 包/RENAME/PATCHES/三铁律）+ `tools/fetch-esbuild.mjs`（@esbuild/android-arm64 0.28.2）+ `tools/fetch-build-tools.py`（aapt2 依赖链）+ `tools/build-release.sh`【实证】
- `android/prebuilts/jniLibs/arm64-v8a/`（226 文件 180MB；libnode.so 78.1MB stripped，readelf 段解剖 .text 48.27/.rodata 18.44/.eh_frame 6.11）【实证】
- `docs/02-架构设计.md`（libnode 复用 DSH 24.22.1 / libc++_shared 隐性依赖 / .node 加载 RTLD_GLOBAL）+ `docs/04-进度日志.md`（libnode 78.25MB 进仓库 GitHub 50MB 警告）【实证】

### 内部文档（WorkBuddy outputs）
- q-zcode-Qcode-lite完整方案-20261209.md（lite 定义/14 项核算/实现路径 A-B-C/预期收益）
- q-zcode-Qcode-lite轻量化调研-20261209.md（体积构成/lib 大头/引擎包构成/三方案）
- q-zcode-C档-Kotlin侧模块拆分方案-20261209.md（DSH 分层/官方指南判断/C1-C7 路径）
- q-zcode-内存基线-P0-1-20261209.md（22 进程 PSS 195MB/Swap 643MB）
- q-zcode-内存电耗改善方案-20261208.md（V8 三件套/闲置还页/进程收敛/P3 不做清单）

---

## 附：实证 vs 推测 速查

| 结论 | 性质 |
|---|---|
| APK 199.59MB = lib 82.9 + assets 73.8 + dex 41.1(Stored) + res 1.1 | **实证**（unzip -v） |
| R8 关 + proguard-rules.pro 空 + AGP 9.4.1 + abiFilters arm64 + useLegacyPackaging=true | **实证**（build.gradle.kts） |
| node-pty 瘦身 engine.zip 32.36→16.39，380 测试过，APK→~148MB | **实证**（commit e2ff4c6 + 两 zip 对比） |
| libnode 78.25MB stripped，.text 48.27/.rodata 18.44 | **实证**（readelf） |
| Termux nodejs 26 deb 10.6MB（libnode 对照） | **实证**（USTC 镜像 content-length） |
| DSH-Android APK 101.1MB，同 arm64/R8-off/legacy 配置 | **实证**（gh release + build.gradle.kts） |
| V8 三 flag 原文（semi/old/executable-size） | **实证**（flag-definitions.h + dmcquay blog） |
| Chaquopy「splits/bundle 帮助不大用 flavor」 | **实证**（FAQ 原文） |
| saturn-agent Termux 9 包子集 + libx_<name>.so 机制 | **实证**（import_termux.py） |
| FadCam BuildConfig.LITE + flavor 双轨 + ABI 按 tier | **实证**（build.gradle.kts） |
| BuildConfig.LITE 318 / lite flavor 161 命中 | **实证**（gh code search） |
| 官方模块化「单应用模块支持 build 变体」/粒度三坑/依赖方向 | **实证**（patterns 原文） |
| **R8 省 ~13-21MB（dex 41→~24）** | **推测**（Compose 应用典型缩 30-50%） |
| **lite 总省 ~50-60MB（assets+lib）/ APK 落点 ~105MB** | **推测**（基于实证构成累加） |
| **Chaquopy pip 裁 black/isort 等省 ~3-5MB / stdlib 裁 ~1-2MB** | **推测** |
| **libnode small-icu 重编省 ~5-10MB** | **推测**（需重编 Node 验证） |
| **C7 包级不拆模块 / C1-C6 先于 C7 / lite 先于 C7** | **实证文档 + 推测判断** |