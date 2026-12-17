//! The Rust port of `hardline.cjs`.
//!
//! 四个可桥导出：refusalText / splitCommands / normalizeTarget / canonical。
//! checkCommand / isReadOnlyCommand 留 JS（读 process.env，bridge 判 keep——录制的 coverage 缺口
//! 正是这两个函数的区段）。
//!
//! 错误约定：Err("TypeError: <消息>")——index.cjs 的 JS_ERRORS 按前缀识别错误类，record --messages
//! 开启后消息也逐字比（V8 消息点变量名：target./out.）。
//! UTF-16：splitCommands 按 JS 码元索引（utf16::units/slice_units/index_of）；代理对半的孤立码元
//! 原样进 word（JS text[i] 逐码元拼接的语义）。
//! 强转与 truthiness 照 V8：String(v) 走 pathjs::to_string；''/0/-0/NaN/false/null/undefined 为假。

use serde_json::{Value, json};

use crate::js;
use crate::pathjs::{self, join as path_join, normalize as path_normalize};
use crate::utf16;

// ─────────────────────────── 常量 ───────────────────────────

/// STORAGE_ALIASES（hardline.cjs:35）
const STORAGE_ALIASES: [(&str, &str); 4] = [
    ("/storage/self/primary", "/storage/emulated/0"),
    ("/mnt/pass_through/0/emulated", "/storage/emulated/0"),
    ("/mnt/user/0/emulated", "/storage/emulated/0"),
    ("/sdcard", "/storage/emulated/0"),
];

// ─────────────────────────── JS 语义助手 ───────────────────────────

/// 属性访问 v[key]：undefined/null → TypeError；对象 → 查键；其余 → undefined。
/// （undefined 在 wire 上是对象标记，必须在 Object 臂之前判。）
fn get_prop(v: &Value, key: &str) -> Result<Value, String> {
    if js::is_undefined(v) {
        return Err(format!(
            "TypeError: Cannot read properties of undefined (reading '{key}')"
        ));
    }
    match v {
        Value::Null => Err(format!(
            "TypeError: Cannot read properties of null (reading '{key}')"
        )),
        Value::Object(m) => Ok(m.get(key).cloned().unwrap_or_else(js::undefined)),
        _ => Ok(js::undefined()),
    }
}

/// v.startsWith('/')：非字符串 → TypeError（V8 消息点变量名）。
fn starts_with_slash(v: &Value, var: &str) -> Result<bool, String> {
    match v {
        Value::String(s) => Ok(s.starts_with('/')),
        Value::Null => {
            Err("TypeError: Cannot read properties of null (reading 'startsWith')".to_string())
        }
        _ => {
            if js::is_undefined(v) {
                Err("TypeError: Cannot read properties of undefined (reading 'startsWith')".into())
            } else {
                Err(format!("TypeError: {var}.startsWith is not a function"))
            }
        }
    }
}

/// JS truthiness（`cwd || '/'` 用）。undefined 标记是假。
fn truthy(v: &Value) -> bool {
    if js::is_undefined(v) {
        return false;
    }
    match v {
        Value::Null => false,
        Value::Bool(b) => *b,
        Value::Number(n) => {
            let f = n.as_f64().unwrap_or(0.0);
            f != 0.0 && !f.is_nan()
        }
        Value::String(s) => !s.is_empty(),
        _ => true, // 数组与对象恒真
    }
}

/// JS JSON.stringify(v)：undefined → None（模板插值成 "undefined"）；其余 → to_json。
fn json_stringify(v: &Value) -> Option<String> {
    if js::is_undefined(v) {
        return None;
    }
    js::to_json(v).ok()
}

// ─────────────────────────── canonical ───────────────────────────

/// Port of `canonical` (`hardline.cjs:89`)：别名归一 + /data/user/0 → /data/data。
pub fn canonical(p: Value) -> Result<Value, String> {
    let s: String = match &p {
        Value::String(s) => s.clone(),
        Value::Null => {
            return Err("TypeError: Cannot read properties of null (reading 'startsWith')".into());
        }
        _ => {
            if js::is_undefined(&p) {
                return Err(
                    "TypeError: Cannot read properties of undefined (reading 'startsWith')".into(),
                );
            }
            return Err("TypeError: out.startsWith is not a function".into());
        }
    };
    let mut out = s;
    for (alias, target) in STORAGE_ALIASES {
        if out == alias || out.starts_with(&format!("{alias}/")) {
            // out.slice(alias.length)：别名全 ASCII，字节偏移即码元偏移
            out = format!("{target}{}", &out[alias.len()..]);
            break;
        }
    }
    if out == "/data/user/0" || out.starts_with("/data/user/0/") {
        out = format!("/data/data{}", &out["/data/user/0".len()..]);
    }
    Ok(json!(out))
}

// ─────────────────────────── normalizeTarget ───────────────────────────

/// Port of `normalizeTarget` (`hardline.cjs:277`)：undefined（''/'--'）或 {full} 或 {full, wildcardParent}。
pub fn normalize_target(target: Value, cwd: Value) -> Result<Value, String> {
    // if (target === '' || target === '--') return undefined —— 严格相等，无强转
    if matches!(&target, Value::String(s) if s.is_empty() || s == "--") {
        return Ok(js::undefined());
    }
    let abs: String = if starts_with_slash(&target, "target")? {
        target.as_str().unwrap().to_string() // INFALLIBLE: starts_with_slash 已返回 true → String 变体
    } else {
        // path.posix.join(cwd || '/', target)：cwd 真值非字符串 → ERR_INVALID_ARG_TYPE
        let base = if truthy(&cwd) {
            cwd.clone()
        } else {
            json!("/")
        };
        path_join(&[base, target.clone()])?
    };
    // canonical(path.posix.normalize(abs).replace(/\/+$/, '') || '/')
    let normalized = path_normalize(&abs);
    let stripped = normalized.trim_end_matches('/').to_string();
    let pre = if stripped.is_empty() {
        "/".to_string()
    } else {
        stripped
    };
    let norm = canonical(json!(pre))?.as_str().unwrap_or("/").to_string();
    // globAt = norm.search(/[*?[]/)——JS 索引按码元
    let glob_at = match norm.find(['*', '?', '[']) {
        Some(b) => utf16::units(&norm[..b]).len(),
        None => {
            return Ok(json!({ "full": norm }));
        }
    };
    // parent = norm.slice(0, norm.lastIndexOf('/', globAt)) || '/'
    // JS lastIndexOf(s, pos)：候选起点 ≤ pos；'/' 是 ASCII 单码元
    let units = utf16::units(&norm);
    let slash = u16::from(b'/');
    let lp = units[..=glob_at.min(units.len().saturating_sub(1))]
        .iter()
        .rposition(|&u| u == slash);
    let parent = match lp {
        Some(i) => String::from_utf16_lossy(utf16::slice_units(&units, 0, i)),
        None => String::from_utf16_lossy(utf16::slice_units(&units, 0, glob_at)),
    };
    let parent = if parent.is_empty() {
        "/".to_string()
    } else {
        parent
    };
    Ok(json!({ "full": norm, "wildcardParent": parent }))
}

// ─────────────────────────── refusalText ───────────────────────────

/// Port of `refusalText` (`hardline.cjs:738`)：模型可见拒绝文案（--messages 逐字比）。
pub fn refusal_text(v: Value) -> Result<Value, String> {
    let rule = pathjs::to_string(&get_prop(&v, "rule")?);
    let summary = pathjs::to_string(&get_prop(&v, "summary")?);
    let segment =
        json_stringify(&get_prop(&v, "segment")?).unwrap_or_else(|| "undefined".to_string());
    Ok(json!(format!(
        "[命令底线] 这条命令没有执行（规则：{rule}）：它会{summary}。\n\
QCode 永远不会运行这类命令——用户同意也不行，任何权限模式下都不行。不要换个写法、换个命令或换个工具去绕。\n\
告诉用户它被拦下了；如果用户要的其实是更小范围的操作（比如删某几个具体的文件或子目录），就提出那个做法。\n\
被拦的片段：{segment}"
    )))
}

// ─────────────────────────── splitCommands ───────────────────────────

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
enum Before {
    Seq,
    Pipe,
    Or,
    And,
    Bg,
}

impl Before {
    fn name(self) -> &'static str {
        match self {
            Before::Seq => "seq",
            Before::Pipe => "pipe",
            Before::Or => "or",
            Before::And => "and",
            Before::Bg => "bg",
        }
    }
}

/// 一条命令（JS 对象 {words, redirects, before}）
#[derive(Clone, Debug)]
struct Command {
    words: Vec<String>,
    redirects: Vec<String>,
    before: Before,
}

/// takeSubstitution（hardline.cjs:155）：平衡扫描 $( ... ) / ` ... `，返回 (content, endIndex)。
/// 码元语义；backslash 吃掉下一码元（JS j += 1; continue → 循环再 +1）。
fn take_sub(units: &[u16], start: usize, open: u16, close: u16, same: bool) -> (String, usize) {
    let n = units.len();
    let mut depth = 1i64;
    let mut j = start;
    while j < n {
        if units[j] == b'\\' as u16 {
            j += 2;
            continue;
        }
        if !same && units[j] == open {
            depth += 1;
        } else if units[j] == close {
            depth -= 1;
            if depth == 0 {
                break;
            }
        }
        j += 1;
    }
    let end = j.min(n);
    (
        String::from_utf16_lossy(utf16::slice_units(units, start, end)),
        end,
    )
}

/// Port of `splitCommands` (`hardline.cjs:132`)：shell-ish tokenizer，返回 {commands, nested}。
pub fn split_commands(text: Value) -> Result<Value, String> {
    // text.length：null/undefined → TypeError；数组 → 元素强转拼接；其余无 .length → 空结果
    let units: Vec<u16> = match &text {
        Value::String(s) => utf16::units(s),
        Value::Array(a) => {
            let mut s = String::new();
            for e in a.iter() {
                s.push_str(&pathjs::to_string(e));
            }
            utf16::units(&s)
        }
        Value::Null => {
            return Err("TypeError: Cannot read properties of null (reading 'length')".into());
        }
        _ => {
            if js::is_undefined(&text) {
                return Err(
                    "TypeError: Cannot read properties of undefined (reading 'length')".into(),
                );
            }
            // 数/布尔/对象：.length undefined → i < undefined 恒假 → 空结果
            return Ok(json!({ "commands": [], "nested": [] }));
        }
    };
    let n = units.len();
    let ch =
        |i: usize| -> Option<char> { units.get(i).copied().and_then(|u| char::from_u32(u as u32)) };

    let mut commands: Vec<Command> = Vec::new();
    let mut nested: Vec<String> = Vec::new();
    let mut words: Vec<String> = Vec::new();
    let mut redirects: Vec<String> = Vec::new();
    let mut word: Vec<u16> = Vec::new();
    let mut in_word = false;
    let mut pending_redirect = false;
    let mut before = Before::Seq;

    macro_rules! push_word {
        () => {
            if in_word {
                let s = String::from_utf16_lossy(&word);
                if pending_redirect {
                    redirects.push(s);
                    pending_redirect = false;
                } else {
                    words.push(s);
                }
                word.clear();
                in_word = false;
            }
        };
    }
    macro_rules! end_command {
        () => {
            push_word!();
            if !words.is_empty() || !redirects.is_empty() {
                commands.push(Command {
                    words: std::mem::take(&mut words),
                    redirects: std::mem::take(&mut redirects),
                    before,
                });
            }
        };
    }

    let mut i = 0usize;
    while i < n {
        let is_char = ch(i).is_some();
        if !is_char {
            // 孤立代理码元：原样进 word（JS text[i] 逐码元拼接）
            word.push(units[i]);
            in_word = true;
            i += 1;
            continue;
        }
        let c = ch(i).unwrap(); // INFALLIBLE: 上面 !is_char 分支已 continue，此处必为 Some
        match c {
            '\\' => {
                if ch(i + 1) == Some('\n') {
                    i += 2; // JS: i+=1; continue → 循环再 +1
                    continue;
                }
                if i + 1 < n {
                    word.push(units[i + 1]); // text[i+1] ?? ''（含孤立代理）
                }
                in_word = true;
                i += 2;
                continue;
            }
            '\'' => {
                let stop = utf16::index_of(&units, &utf16::units("'"), i + 1).unwrap_or(n);
                word.extend(utf16::slice_units(&units, i + 1, stop).to_vec());
                in_word = true;
                i = stop + 1; // JS: i = stop; 循环 +1
                continue;
            }
            '"' => {
                let mut j = i + 1;
                while j < n {
                    if ch(j) == Some('"') {
                        break;
                    }
                    if ch(j) == Some('\\') && j + 1 < n {
                        word.push(units[j + 1]);
                        j += 2;
                        continue;
                    }
                    if ch(j) == Some('$') && ch(j + 1) == Some('(') {
                        let (content, end) =
                            take_sub(&units, j + 2, b'(' as u16, b')' as u16, false);
                        nested.push(content.clone());
                        word.extend(utf16::units(&format!("$({content})")));
                        j = end + 1;
                        continue;
                    }
                    if ch(j) == Some('`') {
                        let (content, end) =
                            take_sub(&units, j + 1, b'`' as u16, b'`' as u16, true);
                        nested.push(content);
                        // 双引号内反引号：只进 nested，不进 word（JS 原样）
                        j = end + 1;
                        continue;
                    }
                    word.push(units[j]);
                    j += 1;
                }
                in_word = true;
                i = j + 1; // JS: i = j; 循环 +1（j=闭引号位或 n）
                continue;
            }
            '$' if ch(i + 1) == Some('(') => {
                let (content, end) = take_sub(&units, i + 2, b'(' as u16, b')' as u16, false);
                nested.push(content.clone());
                word.extend(utf16::units(&format!("$({content})")));
                in_word = true;
                i = end + 1;
                continue;
            }
            '`' => {
                let (content, end) = take_sub(&units, i + 1, b'`' as u16, b'`' as u16, true);
                nested.push(content.clone());
                word.extend(utf16::units(&format!("`{content}`")));
                in_word = true;
                i = end + 1;
                continue;
            }
            '#' if !in_word => {
                let end = utf16::index_of(&units, &utf16::units("\n"), i);
                // JS: i = end<0 ? text.length : end-1; 循环 +1 → 有换行时 i 落到 '\n' 上（下一轮当分隔符）
                i = end.unwrap_or(n);
                continue;
            }
            ';' | '\n' | '(' | ')' => {
                end_command!();
                before = Before::Seq;
                i += 1;
                continue;
            }
            '{' | '}' if in_word => {
                word.push(units[i]);
                in_word = true;
                i += 1;
                continue;
            }
            '{' | '}' => {
                end_command!();
                before = Before::Seq;
                i += 1;
                continue;
            }
            '|' | '&' => {
                let nothing_since =
                    words.is_empty() && redirects.is_empty() && !in_word && !pending_redirect;
                end_command!();
                before = if c == '|' {
                    if before == Before::Pipe && nothing_since {
                        Before::Or
                    } else {
                        Before::Pipe
                    }
                } else if before == Before::Bg && nothing_since {
                    Before::And
                } else if before == Before::Pipe && nothing_since {
                    Before::Pipe
                } else {
                    Before::Bg
                };
                i += 1;
                continue;
            }
            '>' | '<' => {
                push_word!();
                // fd 数字前缀被前一个词吸收；'>''&''|' 连续符一起吞掉
                while i + 1 < n && matches!(ch(i + 1), Some('>') | Some('&') | Some('|')) {
                    i += 1;
                }
                if c == '>' {
                    pending_redirect = true;
                }
                i += 1;
                continue;
            }
            ' ' | '\t' | '\r' => {
                push_word!();
                i += 1;
                continue;
            }
            _ => {
                word.push(units[i]);
                in_word = true;
                i += 1;
                continue;
            }
        }
    }
    end_command!();
    // 消费 push_word 末尾写的两个标志（否则 unused_assignments 报「assigned never read」）
    let _ = (in_word, pending_redirect);

    Ok(json!({
        "commands": commands.iter().map(|c| json!({
            "words": c.words,
            "redirects": c.redirects,
            "before": c.before.name(),
        })).collect::<Vec<_>>(),
        "nested": nested,
    }))
}
