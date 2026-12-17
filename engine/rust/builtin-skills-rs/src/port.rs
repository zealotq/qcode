//! The Rust port of `builtin-skills.mjs`（builtinSkills / installBuiltinSkills）。
//! 实证：排序 localeCompare('en')→case-folded 码元序（12 份真名验证）；wire read_dyn_opt 把 tag 0/1
//! （undefined/null）折成 None → None 即默认参形状；JSON 路径标记对象被 $object 逃逸（is_undef 两形状都认）；
//! 解构 null→"of 'object null'"、undefined→"of 'undefined'"、0/true/'x'/[]/{}→属性 undefined 不抛；
//! names.includes=严格相等；withFileTypes 按 d_type 不跟链接、existsSync 跟随、readFileSync utf8 lossy；
//! Node fs 错误 `CODE: desc, syscall 'path'`；install 写副作用归脚本级套件（unit diff 不比文件写）。

use serde_json::{Value, json};
use std::fs;
use std::io;
use std::path::{Component, Path};

use crate::js;

const LEGACY: [(&str, &str); 2] = [
    ("zcode-browser", "qcode-browser"),
    ("Q-zcode使用引导", "QCode使用引导"),
];

/// path.posix.normalize：components 折叠 . 与 //，.. 手动解析，尾斜杠保留一个
fn norm(p: &str) -> String {
    let abs = p.starts_with('/');
    let trail = p.len() > 1 && p.ends_with('/');
    let mut out: Vec<String> = Vec::new();
    for comp in Path::new(p).components() {
        match comp {
            Component::ParentDir => match out.last().map(String::as_str) {
                Some("..") => out.push("..".to_string()),
                Some(_) => {
                    out.pop();
                }
                None if !abs => out.push("..".to_string()),
                None => {}
            },
            Component::CurDir => {
                if out.is_empty() && !abs {
                    out.push(".".to_string());
                }
            }
            Component::Normal(s) => out.push(s.to_string_lossy().into_owned()),
            _ => {}
        }
    }
    let mut res = out.join("/");
    if abs {
        res = format!("/{res}");
    }
    if res.is_empty() {
        res = if abs {
            "/".to_string()
        } else {
            ".".to_string()
        };
    }
    if trail && res != "/" && !res.ends_with('/') {
        res.push('/');
    }
    res
}

/// path.posix.join：逐参数校验（非字符串抛 ERR_INVALID_ARG_TYPE），空串过滤，连接后 normalize
fn join_parts(parts: &[Value]) -> Result<String, String> {
    let mut segs: Vec<String> = Vec::new();
    for p in parts {
        match p {
            Value::String(s) if !s.is_empty() => segs.push(s.clone()),
            Value::String(_) => {}
            _ => {
                let d = match p {
                    Value::Null => "Received null".to_string(),
                    Value::Bool(b) => format!(
                        "Received type boolean ({})",
                        if *b { "true" } else { "false" }
                    ),
                    Value::Number(n) => format!(
                        "Received type number ({})",
                        js::number_to_string(n.as_f64().unwrap_or(0.0))
                    ),
                    Value::Array(_) => "Received an instance of Array".to_string(),
                    _ if js::is_undefined(p) => "Received undefined".to_string(),
                    _ => "Received an instance of Object".to_string(),
                };
                return Err(format!(
                    "TypeError: The \"path\" argument must be of type string. {d}"
                ));
            }
        }
    }
    if segs.is_empty() {
        return Ok(".".to_string());
    }
    Ok(norm(&segs.join("/")))
}

/// Node fs 错误消息（mkdir/scandir/open 同格式），class Error
fn fs_err(e: &io::Error, sys: &str, p: &str) -> String {
    let (c, d) = match e.raw_os_error() {
        Some(2) => ("ENOENT", "no such file or directory"),
        Some(13) => ("EACCES", "permission denied"),
        Some(20) => ("ENOTDIR", "not a directory"),
        Some(17) => ("EEXIST", "file already exists"),
        _ => {
            return format!(
                "Error: {sys} '{p}' (errno {})",
                e.raw_os_error().unwrap_or(-1)
            );
        }
    };
    format!("Error: {c}: {d}, {sys} '{p}'")
}

/// undefined 判定：精确标记或 $object 逃逸标记（JSON 路径的包装形状）
fn is_undef(v: &Value) -> bool {
    js::is_undefined(v)
        || matches!(v, Value::Object(o) if o.len() == 1 && o.get("$object").map(js::is_undefined).unwrap_or(false))
}

/// builtinSkills 主体：[{name, file, content}] 按 en 排序；dir 校验走 join_parts
fn skills_inner(dir: &Value) -> Result<Vec<Value>, String> {
    let root = join_parts(&[dir.clone(), json!("skills")])?;
    let rd = fs::read_dir(&root).map_err(|e| fs_err(&e, "scandir", &root))?;
    let mut skills = Vec::new();
    for entry in rd {
        let entry = entry.map_err(|e| fs_err(&e, "scandir", &root))?;
        let name = entry.file_name().to_string_lossy().into_owned();
        if !entry.file_type().map(|t| t.is_dir()).unwrap_or(false) {
            continue;
        }
        let file = join_parts(&[json!(root), json!(name), json!("SKILL.md")])?;
        if fs::metadata(&file).is_err() {
            continue;
        }
        let bytes = fs::read(&file).map_err(|e| fs_err(&e, "open", &file))?;
        skills
            .push(json!({"name": name, "file": file, "content": String::from_utf8_lossy(&bytes)}));
    }
    skills.sort_by(|a, b| {
        a["name"]
            .as_str()
            .unwrap_or("")
            .to_lowercase()
            .cmp(&b["name"].as_str().unwrap_or("").to_lowercase())
    });
    Ok(skills)
}

/// Port of `builtinSkills`：None（wire 的 undefined/null 折叠）或标记 → 默认 ''；其余走 join 校验
pub fn builtin_skills(engine_dir: Option<Value>) -> Result<Value, String> {
    let dir = match &engine_dir {
        None => json!(""),
        Some(v) if is_undef(v) => json!(""),
        Some(v) => v.clone(),
    };
    Ok(json!(skills_inner(&dir)?))
}

/// Port of `installBuiltinSkills`：[{name, file, changed}]；旧名迁移在前（names 过滤决定删不删）
pub fn install_builtin_skills(arg0: Value) -> Result<Value, String> {
    let (home_v, engine_v, names_v) =
        match &arg0 {
            Value::Object(m) => (
                m.get("home").cloned(),
                m.get("engineDir").cloned(),
                m.get("names").cloned(),
            ),
            Value::Null => {
                return Err(
                    "TypeError: Cannot destructure property 'home' of 'object null' as it is null."
                        .into(),
                );
            }
            _ if js::is_undefined(&arg0) => return Err(
                "TypeError: Cannot destructure property 'home' of 'undefined' as it is undefined."
                    .into(),
            ),
            _ => (None, None, None),
        };
    let names: Option<Vec<Value>> = match &names_v {
        None => None,
        Some(v) if js::is_undefined(v) => None,
        Some(v @ Value::Array(_)) => v.as_array().cloned(),
        Some(_) => return Err("TypeError: names.includes is not a function".into()),
    };
    let in_names = |n: &str| {
        names
            .as_ref()
            .is_none_or(|l| l.iter().any(|x| x == &json!(n)))
    };
    let home = home_v.clone().unwrap_or_else(js::undefined);
    let engine = match &engine_v {
        None => json!(""),
        Some(v) if is_undef(v) => json!(""),
        Some(v) => v.clone(),
    };
    let mut result = Vec::new();
    for (old, nw) in LEGACY {
        if !in_names(nw) {
            continue;
        }
        let dir = join_parts(&[home.clone(), json!(".zcode"), json!("skills"), json!(old)])?;
        if fs::metadata(&dir).is_ok() {
            fs::remove_dir_all(&dir).map_err(|e| fs_err(&e, "rmSync", &dir))?;
        }
    }
    for skill in skills_inner(&engine)? {
        let name = skill["name"].as_str().unwrap_or("").to_string();
        if !in_names(&name) {
            continue;
        }
        let content = skill["content"].as_str().unwrap_or("").to_string();
        let file = join_parts(&[
            home.clone(),
            json!(".zcode"),
            json!("skills"),
            json!(name),
            json!("SKILL.md"),
        ])?;
        let changed = match fs::read(&file) {
            Ok(b) => String::from_utf8_lossy(&b).into_owned() != content,
            Err(_) => true,
        };
        if changed {
            let parent = file
                .rsplit_once('/')
                .map(|(d, _)| d.to_string())
                .unwrap_or(".".to_string());
            fs::create_dir_all(&parent).map_err(|e| fs_err(&e, "mkdir", &parent))?;
            fs::write(&file, content.as_bytes()).map_err(|e| fs_err(&e, "open", &file))?;
        }
        result.push(json!({"name": name, "file": file, "changed": changed}));
    }
    Ok(json!(result))
}
