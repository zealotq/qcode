//! path.posix 的 join/normalize + JS 字符串强转，照 hardline.cjs 用到的子集移植。
//! 语义来源：Node 22 path/posix.js + V8 ToString 规则；错误消息照 ERR_INVALID_ARG_TYPE 实录格式
//! （cases.jsonl 里 `The "path" argument must be of type string. Received type boolean (true)` 等）。
//! basename/dirname/strip_slash 是 dirsFor/checkCommand（留 JS）会用到的邻接函数，port 面暂不用——标 dead_code。

use serde_json::Value;

use crate::js;

/// JS `String(v)` 的强转（模板插值与 `word += c` 共用）。
/// undefined 在 wire 上是 `{"$undefined": true}` 的对象标记——必须在 Object 臂之前判。
pub fn to_string(v: &Value) -> String {
    if js::is_undefined(v) {
        return "undefined".to_string();
    }
    match v {
        Value::Null => "null".to_string(),
        Value::Bool(b) => if *b { "true" } else { "false" }.to_string(),
        Value::Number(n) => js::number_to_string(n.as_f64().unwrap_or(0.0)),
        Value::String(s) => s.clone(),
        Value::Array(items) => {
            // Array.prototype.toString = join(',')，元素递归强转
            let parts: Vec<String> = items.iter().map(to_string).collect();
            parts.join(",")
        }
        Value::Object(_) => "[object Object]".to_string(),
    }
}

/// path.posix.basename(p)（邻接：留 JS 的 dirsFor 面用）
#[allow(dead_code)]
pub fn basename(p: &str) -> String {
    let mut end = p.len();
    while end > 0 && p.as_bytes()[end - 1] == b'/' {
        end -= 1;
    }
    if end == 0 {
        return String::new();
    }
    let mut start = end;
    while start > 0 && p.as_bytes()[start - 1] != b'/' {
        start -= 1;
    }
    p[start..end].to_string()
}

/// path.posix.dirname(p)（邻接）
#[allow(dead_code)]
pub fn dirname(p: &str) -> String {
    if p.is_empty() {
        return ".".to_string();
    }
    let ends_sep = p.as_bytes().last() == Some(&b'/');
    let mut end = if ends_sep { p.len() - 1 } else { p.len() };
    while end > 0 && p.as_bytes()[end - 1] != b'/' {
        end -= 1;
    }
    if end == 0 {
        return if ends_sep { "/" } else { "." }.to_string();
    }
    end -= 1; // 吃掉那个 '/'
    let out = &p[..end];
    if out.is_empty() {
        "/".to_string()
    } else {
        out.to_string()
    }
}

/// stripSlash：p 长度 >1 时去掉尾部所有 '/'（hardline.cjs:84，邻接）
#[allow(dead_code)]
pub fn strip_slash(p: &str) -> String {
    if p.len() > 1 {
        p.trim_end_matches('/').to_string()
    } else {
        p.to_string()
    }
}

/// Node ERR_INVALID_ARG_TYPE 的 received 详情（cwd 非字符串时 path.join 抛的那个）。
fn received_detail(v: &Value) -> String {
    if js::is_undefined(v) {
        return "Received undefined".to_string();
    }
    match v {
        Value::Null => "Received null".to_string(),
        Value::Bool(b) => format!(
            "Received type boolean ({})",
            if *b { "true" } else { "false" }
        ),
        Value::Number(n) => format!(
            "Received type number ({})",
            js::number_to_string(n.as_f64().unwrap_or(0.0))
        ),
        Value::String(s) => format!("Received type string ('{}')", s),
        Value::Array(_) => "Received an instance of Array".to_string(),
        _ => "Received an instance of Object".to_string(),
    }
}

/// path.posix.join(...paths)：逐参数校验（非字符串抛 TypeError），空串过滤，'/' 连接，再 normalize；全空 → '.'。
pub fn join(paths: &[Value]) -> Result<String, String> {
    let mut segs: Vec<String> = Vec::new();
    for p in paths.iter() {
        match p {
            Value::String(s) => {
                if !s.is_empty() {
                    segs.push(s.clone());
                }
            }
            _ => {
                return Err(format!(
                    "TypeError: The \"path\" argument must be of type string. {}",
                    received_detail(p)
                ));
            }
        }
    }
    if segs.is_empty() {
        return Ok(".".to_string());
    }
    Ok(normalize(&segs.join("/")))
}

/// path.posix.normalize(p)：解析 . 与 ..、折叠多斜杠（Node 22 实测 //x → /x，不留前导双斜杠）、
/// 保留一个尾斜杠、相对 .. 保留。
pub fn normalize(p: &str) -> String {
    if p.is_empty() {
        return ".".to_string();
    }
    let absolute = p.starts_with('/');
    let mut body = p;
    let mut trail = 0usize;
    while body.ends_with('/') {
        trail += 1;
        body = &body[..body.len() - 1];
    }
    let mut out_parts: Vec<String> = Vec::new();
    for seg in body.split('/') {
        if seg.is_empty() || seg == "." {
            continue;
        }
        if seg == ".." {
            match out_parts.last().map(|s| s.as_str()) {
                Some("..") => out_parts.push("..".to_string()),
                Some(_) => {
                    out_parts.pop();
                }
                None => {
                    if !absolute {
                        out_parts.push("..".to_string());
                    }
                    // 绝对路径根下的 .. 还是根
                }
            }
        } else {
            out_parts.push(seg.to_string());
        }
    }
    let joined = out_parts.join("/");
    let mut res = if absolute {
        format!("/{joined}")
    } else if joined.is_empty() {
        ".".to_string()
    } else {
        joined
    };
    if trail > 0 && res != "/" && !res.ends_with('/') {
        res.push('/');
    }
    if res.is_empty() {
        res = if absolute {
            "/".to_string()
        } else {
            ".".to_string()
        };
    }
    res
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;
    #[test]
    fn posix_basics() {
        assert_eq!(normalize("/a//b/../c/"), "/a/c/");
        assert_eq!(normalize("//a/b"), "/a/b"); // Node 22 实测：不留前导双斜杠
        assert_eq!(normalize("//x"), "/x");
        assert_eq!(normalize("//"), "/");
        assert_eq!(normalize("///a"), "/a");
        assert_eq!(normalize("../a"), "../a");
        assert_eq!(normalize("/.."), "/");
        assert_eq!(normalize("a/.."), ".");
        assert_eq!(normalize(""), ".");
        assert_eq!(normalize("./"), "./");
        assert_eq!(basename("/a/b/"), "b");
        assert_eq!(dirname("/a/b"), "/a");
        assert_eq!(to_string(&serde_json::json!(["a", 1])), "a,1");
        assert_eq!(to_string(&serde_json::json!(0)), "0");
        let j = join(&[json!("/"), json!("x")]).unwrap();
        assert_eq!(j, "/x");
        let e = join(&[json!("x"), json!(true)]).unwrap_err();
        assert_eq!(
            e,
            "TypeError: The \"path\" argument must be of type string. Received type boolean (true)"
        );
    }
}
