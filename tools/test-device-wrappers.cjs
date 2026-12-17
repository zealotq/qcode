#!/usr/bin/env node
// 验证 tools/device.sh 和四个包装脚本把命令发给哪台设备（用假的 adb 记录参数，不碰任何真机）。
//
//   node tools/test-device-wrappers.cjs
//
// 背景：2026-12-05 包装脚本设了 ZCODE_DEVICE 却没 export，device.sh 收不到、退回 auto 挑了唯一连着的真机，
// 一整轮「模拟器实验」做到了 Q25 真机上（装了可调试的实验包、往 App 私有目录里推了测试文件）。
// 所以这里守住两件事：每个包装脚本发到它名字对应的那一台；指定的是模拟器而对方不是模拟器时必须拒绝执行。
'use strict'
const assert = require('node:assert/strict')
const fs = require('node:fs')
const os = require('node:os')
const path = require('node:path')
const { spawnSync } = require('node:child_process')

const tools = __dirname
const root = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'zcode-p26-device-')))
const log = path.join(root, 'args.txt')
// 假的 adb：记下收到的参数；被问「是不是模拟器」时按 FAKE_ADB_QEMU 回答；devices 报告没有任何真机。
const adbDir = path.join(root, 'platform-tools')
fs.mkdirSync(adbDir)
fs.writeFileSync(path.join(adbDir, 'adb'), [
  '#!/bin/sh',
  'echo "$@" >> "$FAKE_ADB_LOG"',
  '[ "$1" = "-s" ] && [ "$3" = "shell" ] && [ "$4" = "getprop" ] && [ "$5" = "ro.kernel.qemu" ] && echo "${FAKE_ADB_QEMU:-0}"',
  'exit 0',
].join('\n'))
fs.chmodSync(path.join(adbDir, 'adb'), 0o755)

/** 跑一个脚本。环境里默认不带 ZCODE_DEVICE，模拟「调用方没有导出这个变量」的情况。 */
function run(args, { qemu = '1', device } = {}) {
  fs.writeFileSync(log, '')
  const result = spawnSync('bash', args, {
    cwd: tools,
    env: { PATH: process.env.PATH, ANDROID_HOME: root, FAKE_ADB_LOG: log, FAKE_ADB_QEMU: qemu, ...(device ? { ZCODE_DEVICE: device } : {}) },
    encoding: 'utf8',
  })
  if (result.error) throw result.error
  const sent = fs.readFileSync(log, 'utf8').trim().split('\n').filter(Boolean)
  return { ...result, sent, last: sent.at(-1) ?? '' }
}

try {
  const P26 = '202611000452'
  const Q25 = '202512002912'
  let passed = 0

  // 1. 每个包装脚本发到它名字对应的那一台。模拟器那两个会先问一句「是不是模拟器」，所以看最后一条。
  for (const [script, target] of [['p26.sh', P26], ['q25.sh', Q25], ['emu-p26.sh', 'emulator-5556'], ['emu-q25.sh', 'emulator-5558']]) {
    const result = run([path.join(tools, script), 'shell', 'echo', 'hi'])
    assert.equal(result.status, 0, result.stderr)
    assert.equal(result.last, `-s ${target} shell echo hi`, `${script} 没有发到它名字对应的那台设备`)
    passed++
  }

  // 2. 直接用 device.sh、显式指定模拟器：同样先确认再执行。
  const direct = run([path.join(tools, 'device.sh'), 'shell', 'echo', 'hi'], { device: 'emu-q25' })
  assert.equal(direct.status, 0, direct.stderr)
  assert.equal(direct.last, '-s emulator-5558 shell echo hi')
  passed++

  // 3. 指定模拟器、对方却不是模拟器（或者根本没连上）：必须拒绝，命令一个字都不能发出去。
  for (const [script, target] of [['emu-p26.sh', 'emulator-5556'], ['emu-q25.sh', 'emulator-5558']]) {
    for (const qemu of ['0', '']) {
      const result = run([path.join(tools, script), 'install', '-r', 'x.apk'], { qemu })
      assert.equal(result.status, 2, `${script}：对方不是模拟器时应当退出码 2，实际 ${result.status}`)
      assert.match(result.stderr, /不是模拟器/)
      assert.deepEqual(result.sent, [`-s ${target} shell getprop ro.kernel.qemu`], `${script}：除了确认身份，不该再发任何命令`)
      passed++
    }
  }
  console.log(`ok：${passed} 组检查全部通过（包装脚本各发各的，模拟器通道遇到非模拟器会拒绝）`)
} finally {
  fs.rmSync(root, { recursive: true, force: true })
}
