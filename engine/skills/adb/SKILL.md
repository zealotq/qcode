---
name: adb
description: 同机 adb 自调试（设置 → 权限 → ADB 自调试）——本机直接 adb shell 拿 uid 2000，dumpsys/settings 这些测量口怎么用、配对怎么配、unauthorized/端口漂移这些坑。
---

# 同机 ADB 自调试（adb）

「设置 → 权限 → ADB 自调试」打开后，App 会起一个**本机 adb server**（端口 5037，本 App 的子进程，
机制对齐 LADB）。智能体直接 `adb shell <命令>` 就能拿到 **uid 2000（shell）**——比 App 自己的
uid 多一批特权：`dumpsys`、`settings`、`cmd`、`pm`、`am` 都能用，是内存/电耗测量的标准仪表
（`dumpsys meminfo`、`dumpsys batterystats`），也是很多系统状态排查的正门。

adb 本体在 `files/bin/adb`（Termux android-tools 1.0.41），开着开关就在 PATH 里。

## 用之前先看状态

开关行有实时状态；也可以直接验证：

```bash
adb devices            # server 活着会列出设备；报「daemon not running」说明开关没开
adb shell id -un       # 输出 shell = 全通
```

## 首次配对（用户手动，一次就够）

Android 11+ 的「无线调试」要求先配对。App 里没配对过时开关行会弹配对框：

1. 用户打开 设置 → 开发者选项 → 无线调试
2. 把「IP 地址和端口」的**端口号**和「使用配对码配对设备」页的 **6 位码**抄进 App 的配对框
3. 屏幕上点「允许」

配对信息（adbkey 密钥对）存在 `$HOME/.android/`（App 引擎的 HOME=files/home，**不是** `~/.adb/`——
社区教程常写 `~/.adb` 是老版 adb 的位置，1.0.41 按 `$HOME/.android/adbkey` 存，本机实测确认），
**以后开关打开就是全自动直连**：拿到 WRITE_SECURE_SETTINGS
之后 App 自己会开关无线调试、mDNS 发现端口、自动 connect，用户无感。

## 多设备（2026-12-12）

开关行下面多了三块：**本机**（自连，可断开）+ **配对过的外接设备清单**（实时状态 + 断/连/删）+ **添加设备**。

- **加一台设备**：对方手机 设置 → 开发者选项 → 无线调试 →「使用配对码配对设备」，把 **IP、配对端口、6 位码**抄进添加框。配对成功后自动进清单并连接（连接端口走 mDNS 发现，无线调试换端口不用管）。
- **指定设备**：`adb devices` 会列多条（本机 + 外接的）；对外接的用 `adb -s <host:port> shell <命令>`。
- **断开本机**：只拆 transport（server 常驻，外接设备照用）；断开期间本机不自动重连——设置页点「连接」回来。

## 判据（全部实测/社区验证过，别再猜）

- **配对端口是一次性的**：pair 成功后再对它 connect 没用；连接端口在无线调试主页面上看。
- **连接端口每次开关无线调试都会变**（系统的安全设计，无解）——App 用 mDNS 自动发现处理了，
  手动场景才需要重新抄。
- **`unauthorized`** = 连上了但用户还没在屏幕上点「允许无线调试」，不是故障；提示用户点一下。
- **`adb devices` 会自动拉起 server**（daemon not running → starting）——这是正常行为，不是
  你把 server 弄丢了；但如果开关是关的，命令也会成功，只是 server 又起来了（几 MB 内存），
  用完记得提醒用户开关关掉，或者 `adb kill-server`。
- **用完别杀 server**（开关管着它）：server 常驻是设计行为（对齐 LADB），开关关闭时 App 会
  kill-server 清内存。智能体不要主动 kill-server——会让看护循环重启它，白折腾。
- **多实例隔离**：要跑第二套独立 server 时设 `ANDROID_ADB_SERVER_PORT=<端口>`（默认 5037）。
- **app uid 直接跑 `settings` 命令会被拒**（INTERACT_ACROSS_USERS）——要 `adb shell settings ...`
  走 shell uid，这正是自调试的价值。

## 内存/电耗测量（核心用途，无 root 设备的仪表）

```bash
# 按 PSS 排序的内存分布（不用 root）
adb shell dumpsys meminfo com.qcode.zcode
adb shell dumpsys meminfo --checkin    # 机器可读版

# 电池统计（要先进 reset，跑一段时间再 dump）
adb shell dumpsys batterystats --reset
# …等 30 分钟以上…
adb shell dumpsys batterystats com.qcode.zcode | head -80

# wakelock 占用（电耗排查重点）
adb shell dumpsys power | grep -A5 "Wake Locks"

# 屏幕状态（灭屏场景测试）
adb shell dumpsys power | grep "mWakefulness"
```

## 排障

| 现象 | 判因 | 处理 |
|---|---|---|
| `daemon not running` 反复出现 | 开关没开，或 server 被系统杀 | 让用户开开关；看护循环每 10s 会自愈 |
| `connect` 失败但无线调试开着 | 厂商 ROM 的 mDNS 没广播（华为/部分 OPPO） | App 会弹配对框降级：抄主页面上的连接端口，手动 `adb connect localhost:<端口>` |
| `unauthorized` 不消失 | 屏幕上的授权框被划掉了 | 无线调试页 → 关了重开，再连一次 |
| `pm grant` 报 not found | 设备Android < 11 或 ROM 裁剪 | 只能用配对+手动连接，功能受限 |
| 配对码总不对 | 配对页的码和端口是配套的，抄串了 | 端口抄「IP 地址和端口」的，码抄配对页的，两个不同页面 |
