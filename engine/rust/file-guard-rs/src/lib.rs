//! JS bindings for `rust-file-guard-api.mjs`: generated from the signatures in `port.rs` by rust-anything.
//! Regenerate with `rust-anything refresh` after changing them.

use napi_derive::napi;

pub mod js;
pub mod pathjs;
pub mod port;
pub mod wire;

#[allow(unused_imports)]
use serde_json::Value;

/// mimalloc: faster than the system allocator per call, and batches on all cores do not
/// serialize on it.
#[cfg(feature = "global-allocator")]
#[global_allocator]
static GLOBAL: mimalloc::MiMalloc = mimalloc::MiMalloc;

fn panic_message(payload: &(dyn std::any::Any + Send)) -> String {
    payload
        .downcast_ref::<&str>()
        .map(|s| (*s).to_string())
        .or_else(|| payload.downcast_ref::<String>().cloned())
        .unwrap_or_else(|| "unknown panic".into())
}

#[allow(dead_code)]
fn run<T>(f: impl FnOnce() -> Result<T, String>) -> napi::Result<T> {
    match std::panic::catch_unwind(std::panic::AssertUnwindSafe(f)) {
        Ok(result) => result.map_err(napi::Error::from_reason),
        Err(payload) => Err(napi::Error::from_reason(format!(
            "Rust panic: {}",
            panic_message(&*payload)
        ))),
    }
}

/// `create`.
#[napi(js_name = "create")]
pub fn create(options: String) -> napi::Result<String> {
    crate::run(move || {
        let options = crate::js::from_json(&options)?;
        let out = port::create(options)?;
        crate::js::to_json(&out)
    })
}

/// `offendingPath`.
#[napi(js_name = "offendingPath")]
pub fn offending_path(
    options: String,
    command: String,
    cwd: String,
    variables: String,
) -> napi::Result<String> {
    crate::run(move || {
        let options = crate::js::from_json(&options)?;
        let command = crate::js::from_json(&command)?;
        let cwd = crate::js::from_json(&cwd)?;
        let variables = crate::js::from_json(&variables)?;
        let out = port::offending_path(options, command, cwd, variables)?;
        crate::js::to_json(&out)
    })
}

/// `isProtected`.
#[napi(js_name = "isProtected")]
pub fn is_protected(options: String, candidate: String) -> napi::Result<String> {
    crate::run(move || {
        let options = crate::js::from_json(&options)?;
        let candidate = crate::js::from_json(&candidate)?;
        let out = port::is_protected(options, candidate)?;
        crate::js::to_json(&out)
    })
}

/// `isProtectedFile`.
#[napi(js_name = "isProtectedFile")]
pub fn is_protected_file(options: String, candidate: String) -> napi::Result<String> {
    crate::run(move || {
        let options = crate::js::from_json(&options)?;
        let candidate = crate::js::from_json(&candidate)?;
        let out = port::is_protected_file(options, candidate)?;
        crate::js::to_json(&out)
    })
}

// ---- the binary wire ------------------------------------------------------------------------

type WireBuffers = (
    napi::bindgen_prelude::Uint8Array,
    napi::bindgen_prelude::Uint8Array,
    napi::bindgen_prelude::Uint32Array,
);

thread_local! {
    static WIRE: std::cell::RefCell<Option<WireBuffers>> = const { std::cell::RefCell::new(None) };
    static PENDING: std::cell::RefCell<Vec<u8>> = const { std::cell::RefCell::new(Vec::new()) };
    static SCRATCH: std::cell::RefCell<Vec<u8>> = const { std::cell::RefCell::new(Vec::new()) };
}

/// Registers the argument, result and argument-length buffers `index.cjs` uses.
#[napi(js_name = "rustAnythingWireInit")]
pub fn rust_anything_wire_init(
    input: napi::bindgen_prelude::Uint8Array,
    output: napi::bindgen_prelude::Uint8Array,
    mut len: napi::bindgen_prelude::Uint32Array,
) {
    WIRE.with(|w| {
        let mut w = w.borrow_mut();
        if let Some((_, _, old)) = w.as_mut() {
            // SAFETY: the call is synchronous; JS does not touch `wLen` until it returns.
            let old = unsafe { old.as_mut() };
            if let Some(owner) = old.get_mut(1) {
                *owner = 0;
            }
        }
        // SAFETY: the call is synchronous; JS does not touch `wLen` until it returns.
        if let Some(owner) = unsafe { len.as_mut() }.get_mut(1) {
            *owner = 1;
        }
        *w = Some((input, output, len));
    });
}

/// Copies a result that did not fit into the (now larger) result buffer.
#[napi(js_name = "rustAnythingWireFlush")]
pub fn rust_anything_wire_flush() -> f64 {
    let bytes = PENDING.with(|p| std::mem::take(&mut *p.borrow_mut()));
    WIRE.with(|w| {
        let mut w = w.borrow_mut();
        let Some((_, output, _)) = w.as_mut() else {
            return -1.0;
        };
        // SAFETY: the call is synchronous; JS does not touch `output` until it returns.
        let out = unsafe { output.as_mut() };
        let n = bytes.len().min(out.len());
        out[..n].copy_from_slice(&bytes[..n]);
        n as f64
    })
}

/// Reads the argument bytes (`wLen[0]` of them), runs `f`, and writes its result; a negative
/// return is the size of a result that did not fit, kept for `rustAnythingWireFlush`.
fn wire_io(
    f: impl FnOnce(&mut wire::Reader, &mut wire::Writer) -> Result<(), String>,
) -> napi::Result<f64> {
    WIRE.with(|cell| {
        let mut guard = cell.borrow_mut();
        let Some((input, output, len)) = guard.as_mut() else {
            return Err(napi::Error::from_reason(
                "rust-anything: the wire buffers are not registered",
            ));
        };
        let len = (len.first().copied().unwrap_or(0) as usize).min(input.len());
        let mut w = wire::Writer(SCRATCH.with(|s| std::mem::take(&mut *s.borrow_mut())));
        w.0.clear();
        let result = run(|| f(&mut wire::Reader::new(&input[..len]), &mut w));
        let keep = |w: wire::Writer| SCRATCH.with(|s| *s.borrow_mut() = w.0);
        match result {
            // A result of another shape than the TS type: JS runs the call through JSON.
            Err(e) if e.reason.starts_with(wire::MISMATCH) => {
                keep(w);
                return Ok(f64::NAN);
            }
            Err(e) => {
                keep(w);
                let mut m = wire::Writer::default();
                m.string16(&e.reason);
                // SAFETY: the call is synchronous; JS does not touch `output` until it returns.
                let out = unsafe { output.as_mut() };
                if m.0.len() > out.len() {
                    return Err(e);
                }
                out[..m.0.len()].copy_from_slice(&m.0);
                return Ok(f64::INFINITY);
            }
            Ok(()) => {}
        }
        // SAFETY: the call is synchronous; JS does not touch `output` until it returns.
        let out = unsafe { output.as_mut() };
        let n = w.0.len();
        if n > out.len() {
            PENDING.with(|p| *p.borrow_mut() = w.0);
            return Ok(-(n as f64));
        }
        out[..n].copy_from_slice(&w.0);
        keep(w);
        Ok(n as f64)
    })
}

static S_CREATE_0: wire::Schema = wire::Schema::Dyn;
static S_CREATE_OUT: wire::Schema = wire::Schema::Dyn;

/// `create` over the binary wire.
#[napi(js_name = "createWire")]
pub fn create_wire() -> napi::Result<f64> {
    wire_io(|r, w| {
        let options: serde_json::Value = wire::read_value(r, &S_CREATE_0)?;
        let out = &port::create(options)?;
        wire::write_value(w, out, &S_CREATE_OUT)?;
        Ok(())
    })
}

static S_OFFENDING_PATH_0: wire::Schema = wire::Schema::Dyn;
static S_OFFENDING_PATH_1: wire::Schema = wire::Schema::Dyn;
static S_OFFENDING_PATH_2: wire::Schema = wire::Schema::Dyn;
static S_OFFENDING_PATH_3: wire::Schema = wire::Schema::Dyn;
static S_OFFENDING_PATH_OUT: wire::Schema = wire::Schema::Dyn;

/// `offendingPath` over the binary wire.
#[napi(js_name = "offendingPathWire")]
pub fn offending_path_wire() -> napi::Result<f64> {
    wire_io(|r, w| {
        let options: serde_json::Value = wire::read_value(r, &S_OFFENDING_PATH_0)?;
        let command: serde_json::Value = wire::read_value(r, &S_OFFENDING_PATH_1)?;
        let cwd: serde_json::Value = wire::read_value(r, &S_OFFENDING_PATH_2)?;
        let variables: serde_json::Value = wire::read_value(r, &S_OFFENDING_PATH_3)?;
        let out = &port::offending_path(options, command, cwd, variables)?;
        wire::write_value(w, out, &S_OFFENDING_PATH_OUT)?;
        Ok(())
    })
}

static S_IS_PROTECTED_0: wire::Schema = wire::Schema::Dyn;
static S_IS_PROTECTED_1: wire::Schema = wire::Schema::Dyn;
static S_IS_PROTECTED_OUT: wire::Schema = wire::Schema::Dyn;

/// `isProtected` over the binary wire.
#[napi(js_name = "isProtectedWire")]
pub fn is_protected_wire() -> napi::Result<f64> {
    wire_io(|r, w| {
        let options: serde_json::Value = wire::read_value(r, &S_IS_PROTECTED_0)?;
        let candidate: serde_json::Value = wire::read_value(r, &S_IS_PROTECTED_1)?;
        let out = &port::is_protected(options, candidate)?;
        wire::write_value(w, out, &S_IS_PROTECTED_OUT)?;
        Ok(())
    })
}

static S_IS_PROTECTED_FILE_0: wire::Schema = wire::Schema::Dyn;
static S_IS_PROTECTED_FILE_1: wire::Schema = wire::Schema::Dyn;
static S_IS_PROTECTED_FILE_OUT: wire::Schema = wire::Schema::Dyn;

/// `isProtectedFile` over the binary wire.
#[napi(js_name = "isProtectedFileWire")]
pub fn is_protected_file_wire() -> napi::Result<f64> {
    wire_io(|r, w| {
        let options: serde_json::Value = wire::read_value(r, &S_IS_PROTECTED_FILE_0)?;
        let candidate: serde_json::Value = wire::read_value(r, &S_IS_PROTECTED_FILE_1)?;
        let out = &port::is_protected_file(options, candidate)?;
        wire::write_value(w, out, &S_IS_PROTECTED_FILE_OUT)?;
        Ok(())
    })
}
