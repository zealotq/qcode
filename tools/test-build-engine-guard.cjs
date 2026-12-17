#!/usr/bin/env node
// test-build-engine-guard.cjs — 打包链路守卫（v24 rust 调研 §1.3 / 完善方案阶段 1.3）。
//
// 为什么需要：build-engine.mjs 410 行、零测试、analyze 判 blocked（dynamic code）、且自身不进 engine.zip——
// 打包链路就是回归面。三起真事故：
//   ① 2026120917：只换 engine.zip 没换 engine.sha256 → EngineInstaller 复用旧引擎目录（sha 错配）；
//   ② v24 首建：210.5MB 缺 assets/build-tools.zip（30MB）→ 3s 重建找回；
//   ③ v24'：240.5MB stale merge 重复 zip 的虚胖中间产物（弃）。
// 本脚本对 engine/out/ 的产物做九项断言；rust-gate.sh 与 dev-cycle/build-release 挂载点调用它。
//
// 用法：node tools/test-build-engine-guard.cjs [--rebuild]
//   默认     只断言现有 engine/out/ 产物（调用方已先跑过 build-engine --skip-build）
//   --rebuild 先跑 build-engine.mjs --skip-build 再断言
'use strict'
const { readFileSync, existsSync, statSync } = require('node:fs')
const { spawnSync } = require('node:child_process')
const { createHash } = require('node:crypto')
const path = require('node:path')

const ROOT = path.resolve(__dirname, '..')
const OUT = path.join(ROOT, 'engine', 'out')

// v24 基线数字（2026-12-15 调研实测：网盘 qcode-1.7.0-20261214-21a02fd2-v24.apk 解包）
const BASE = {
  engineZipBytes: 21935336,      // assets/engine.zip 实物
  engineZipTol: 0.10,            // ±10%（v24' 虚胖级事故要能被拦下）
  engineFiles: 2580,
  engineFilesTol: 0.05,
  engineUncompBytes: 80384720,   // 解压总量实算 80,384,720 B（du 的 86M 是 4K 块对齐虚数），±8%
  engineUncompTol: 0.08,
  zcodeCjsBytes: 16068989,       // agent/zcode.cjs（front-door 账的锚，12-12 与 v24 字节同）
  zcodeCjsTol: 0.05,
  buildToolsZipBytes: 30037374,
  buildToolsTol: 0.10,
  requiredEntries: [
    'agent/zcode.cjs', 'mihomo/index.mjs', 'mihomo/bridge.mjs', 'mihomo/register.mjs', 'mihomo/server.mjs',
    'file-guard.cjs', 'hardline.cjs', 'main.mjs', 'builtin-skills.mjs', 'android-env.cjs',
    'server/entry-http.js', 'ssh-bridge.mjs',
  ],
}

let failed = 0
function check(name, cond, detail) {
  if (cond) console.log(`  ok   ${name}${detail ? ' — ' + detail : ''}`)
  else { console.log(`  FAIL ${name}${detail ? ' — ' + detail : ''}`); failed++ }
}
const sha256 = p => createHash('sha256').update(readFileSync(p)).digest('hex')
const shaFile = p => readFileSync(p, 'utf8').trim().split(/\s+/)[0]
const range = (v, base, tol) => Math.abs(v - base) <= base * tol

if (process.argv.includes('--rebuild')) {
  console.log('== rebuild：node engine/build-engine.mjs --skip-build ==')
  const r = spawnSync(process.execPath, [path.join(ROOT, 'engine', 'build-engine.mjs'), '--skip-build'], { cwd: ROOT, encoding: 'utf8' })
  if (r.status !== 0) {
    console.log('  FAIL rebuild — build-engine 退出码 ' + r.status)
    console.log((r.stdout || '').slice(-400) + (r.stderr || '').slice(-400))
    process.exit(1)
  }
}

console.log('== 打包链路守卫（v24 基线）==')
// ① engine.zip 存在 + sha256 错配断言（事故 ①：2026120917）
const ez = path.join(OUT, 'engine.zip')
check('engine/out/engine.zip 存在', existsSync(ez))
if (!existsSync(ez)) process.exit(1)
if (existsSync(path.join(OUT, 'engine.sha256'))) {
  const want = shaFile(path.join(OUT, 'engine.sha256'))
  const got = sha256(ez)
  check('engine.sha256 与 engine.zip 实算一致（事故① 2026120917 错配）', want === got,
    want === got ? got.slice(0, 12) + '…' : `sha 文件 ${want.slice(0, 12)}… vs 实算 ${got.slice(0, 12)}…`)
} else {
  check('engine.sha256 存在', false, 'out/ 里没有 engine.sha256')
}
// ② build-tools.zip 存在 + sha 一致 + 体积区间（事故 ②：v24 首建缺包）
const bt = path.join(OUT, 'build-tools.zip')
check('build-tools.zip 存在（事故② v24 首建缺 assets）', existsSync(bt))
if (existsSync(bt)) {
  if (existsSync(path.join(OUT, 'build-tools.sha256'))) {
    check('build-tools.sha256 一致', shaFile(path.join(OUT, 'build-tools.sha256')) === sha256(bt))
  } else check('build-tools.sha256 存在', false)
  check('build-tools.zip 体积在基线 ±10%', range(statSync(bt).size, BASE.buildToolsZipBytes, BASE.buildToolsTol), statSync(bt).size + ' B')
}
// ③④⑤⑥⑦⑧ engine.zip 内容断言
const list = spawnSync('unzip', ['-l', ez], { encoding: 'utf8' })
check('unzip -l engine.zip 可解析', list.status === 0, '退出码 ' + list.status)
if (list.status !== 0) process.exit(1)
const entries = new Map()
let totalFiles = 0, totalBytes = 0
for (const ln of list.stdout.split('\n')) {
  const m = ln.match(/^\s*(\d+)\s+\S+\s+\S+\s+(.+?)\s*$/)
  if (m && !m[2].startsWith('Name') && !m[2].endsWith('/')) entries.set(m[2], parseInt(m[1], 10))
  const tot = ln.match(/^\s*(\d+)\s+(\d+) files?$/)
  if (tot) { totalBytes = parseInt(tot[1], 10); totalFiles = parseInt(tot[2], 10) }
}
check('agent/zcode.cjs 在清单里', entries.has('agent/zcode.cjs'))
const missing = BASE.requiredEntries.filter(e => !entries.has(e))
check('必需条目全在（mihomo 四件/护栏/server/ssh-bridge）', missing.length === 0,
  missing.length === 0 ? entries.size + ' 文件条目' : '缺: ' + missing.join(', '))
if (entries.has('agent/zcode.cjs')) {
  check('agent/zcode.cjs 体积 = 16,068,989 ±5%（front-door 锚）',
    range(entries.get('agent/zcode.cjs'), BASE.zcodeCjsBytes, BASE.zcodeCjsTol), entries.get('agent/zcode.cjs') + ' B')
}
check('engine.zip 文件数 2580 ±5%', range(totalFiles, BASE.engineFiles, BASE.engineFilesTol), totalFiles + ' files')
check('engine.zip 解压总量 80,384,720 B ±8%', range(totalBytes, BASE.engineUncompBytes, BASE.engineUncompTol), (totalBytes / 1048576).toFixed(1) + ' MiB')
check('engine.zip 包体积 21,935,336 ±10%（事故③ v24\' 虚胖要落区间）',
  range(statSync(ez).size, BASE.engineZipBytes, BASE.engineZipTol), statSync(ez).size + ' B')

console.log(failed === 0 ? 'ok：打包链路守卫全过' : `FAIL：${failed} 项不过`)
process.exit(failed === 0 ? 0 : 1)