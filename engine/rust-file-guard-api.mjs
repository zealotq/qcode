// >>> rust-anything: file-guard-rs is on. `rust-anything disable ./rust/file-guard-rs` removes this block.
// @ts-ignore
const __rustAnything_file_guard_rs = ((p) => p && p.env.RUST_ANYTHING_MODE !== 'old' && p.env.RUST_ANYTHING_UNIT_FILE_GUARD !== 'original' && (() => { try { const m = p.getBuiltinModule('node:module'); const at = p.getBuiltinModule('node:path').join(import.meta.dirname, "./rust/file-guard-rs/index.cjs"); return m.createRequire(at)(at) } catch (e) { if (p.env.RUST_ANYTHING_MODE === 'new') throw e } })())(globalThis.process)
// @ts-ignore
if (__rustAnything_file_guard_rs) { create = __rustAnything_file_guard_rs.create; offendingPath = __rustAnything_file_guard_rs.offendingPath; isProtected = __rustAnything_file_guard_rs.isProtected; isProtectedFile = __rustAnything_file_guard_rs.isProtectedFile }
// <<< rust-anything: file-guard-rs
// seam：只为 rust-anything bridge/record 暴露 file-guard 的 DRY 判定 API（不改原文件）。
// 判定函数逐个导出、options 显式传参（Declared inputs only），每调用重建闭包——录制面够用，
// 阶段 2 port 时这个形状就是 Rust 侧的入参结构。测试面与 tools/test-file-guard.cjs 第 1 阶段相同。
import { createRequire } from 'node:module'
const require = createRequire(import.meta.url)
process.env.QCODE_FILE_GUARD_DRY = '1'
const fg = require('./file-guard.cjs')
export const scope = fg.scope
export function create(options) { return fg.create(options) }
export function offendingPath(options, command, cwd, variables) { return fg.create(options).offendingPath(command, cwd, variables) }
export function isProtected(options, candidate) { return fg.create(options).isProtected(candidate) }
export function isProtectedFile(options, candidate) { return fg.create(options).isProtectedFile(candidate) }
