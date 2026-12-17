# 对上游源码的补丁

`upstream/`（ZCode 源码）不进仓库，构建前要自己 clone。我们对它的改动放这里，**构建时自动打上**：

- `engine/build-engine.mjs` 开头的 `applyUpstreamPatches()`：按文件名顺序逐个 `git apply`；
  已经打过的（`git apply --reverse --check` 能过）跳过；两边都对不上就报错，不带着半套改动去构建。
- 补丁只改少量、集中的文件。现在有五个（0002 已退役，见下）：
  - `0001-toolset-order-and-probe.patch`：工具清单稳定排序、指纹探针、可选会话冻结（见 `docs/02` 的「工具清单与缓存」）。
  - `0003-agent-and-session-idle-reclaim.patch`：智能体/会话/插件进程空闲回收（常驻池 2/4/5 分钟 + 智能体进程 30 分钟整棵回收 + 插件进程 10 分钟，五个 `ZCODE_*` 环境变量可调）。见 `SHIMS.md` S4。
  - `0004-mcp-stdio-env-strip-guard.patch`：MCP 服务子进程剥掉 `NODE_OPTIONS` 里的文件护栏预载（MCP 不跑模型命令、不需要护栏；别处继承的 `NODE_OPTIONS` 原样不动）。见 `SHIMS.md` S5。
  - `0005-android-shell-path-bootstrap.patch`：安卓 shell 的 PATH 引导串（快照 / sshd 登录 shell）降到末尾兜底，通用默认串首位是 `files/bin`。见 `SHIMS.md` S6。
  - `0006-agent-identity-qcode.patch`：智能体自述产品名跟着客户端品牌走——QCode 而不是上游 ZCode（cli-prefix / env-info 归属行 / Explore 与 general-purpose 两个内置子智能体 / 连通性探针，共五处）。见 `SHIMS.md` S7。
- 退役的补丁（撤销条件达成、从 `patches/` 移除，登记在 `SHIMS.md`）：
  - `0002-git-snapshot-isomorphic-git.patch`：智能体写进模型环境信息的 git 快照，在没有 git 程序的机器上用引擎带的
    isomorphic-git 来答。**2026-12-10 退役**——撤销条件「设备上有 git 二进制」达成：Termux git 2.56.1（files/bin/git →
    libzcode-git.so）在 AINOTE/P26 双机真机跑通全部快照命令，快照走真 git；补丁移除、配套测试 `tools/test-git-snapshot.mjs`
    随退役删除（被测对象 `isogit-fallback.ts` 随补丁移除，git MCP 九工具仍由 `tools/test-git.mjs` 覆盖）。
    `vendor/isomorphic-git/` bundle 保留——modules/git 的九个 git_* 工具仍基于它。详见 `SHIMS.md` S2 + docs/04 阶段 1A-1。

## 加/改补丁的步骤

1. 在 `upstream/ZCode` 里改源码；
2. 从仓库根目录生成：
   ```bash
   cd upstream/ZCode
   git add -N <新文件…>          # 新增的文件要先登记意图，diff 里才有
   git diff -- <文件…> > ../../engine/patches/0007-xxx.patch
   git reset -q -- <新文件…>
   ```
3. 验证正反向都能应用（改完补丁后跑一次）：
   ```bash
   cd upstream/ZCode
   git apply --reverse --check ../../engine/patches/0007-xxx.patch && git apply --reverse ../../engine/patches/0007-xxx.patch
   git apply --check ../../engine/patches/0007-xxx.patch && git apply ../../engine/patches/0007-xxx.patch
   ```
4. 升级上游后先跑一次构建：补丁打不上会明确报错，按提示重做补丁。
