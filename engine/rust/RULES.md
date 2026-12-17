# Port rules

Behavior the port must keep exactly, learned from corrections. Every agent prompt rust-anything writes includes these rules. Edit them by hand, or add one with `rust-anything rules --add`.

- 正则 lookaround：Rust regex crate 不支持 lookbehind/lookahead——用显式捕获组拼回（先例 commands-rs 的 (?<=\s) 与 (?![A-Za-z0-9_])）或换 fancy-regex；不要悄悄改写模式语义（file-guard:376 ABSOLUTE 扫描器的 (?<![\w.\\/$&~}]) 是同类）。
- JS \s 匹配 \u{feff} 不匹配 \u{85}，Rust 相反——凡碰空白的 port 用 is_js_whitespace 显式列表 + js_trim；录制用例必含非 ASCII 输入（BOM、U+0085、CJK、lone surrogate）。
- 错误保 cause：Err("TypeName: message") 原样抛出，不套 anyhow/map_err 除非原版也套；TS/JS 报错文只比 class——护栏录制用 --messages（refusalText 与 denied 的 EACCES 文案是用户可见行为，逐字比）。
- format! 的 {{vars}} 是字面不插值——占位用 %VARS% replace；unclosed (?: 分组报错用二分定位（commands-rs 坑）。
- 读 process.env 的导出留 JS（checkCommand/isReadOnlyCommand/startSshBridge），或把状态显式传参（file-guard seam 的 options 形状）——录制不能持有本机的值。
- UTF-16 偏移：JS slice 可能切断代理对时，返回 js::utf16_string(utf16::slice_units(..)) 的 Value 而非 String（bridge 生成的 src/utf16.rs 有现成 helper；改签名后跑 refresh）。
