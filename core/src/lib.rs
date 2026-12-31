//! Cross-platform Browtic agent core.
//! Zero external crates so host and Android ARM64 builds remain reproducible offline.
mod context;
mod jni;
mod json;
mod quiz;
mod route_cache;
mod task;
mod validate;

use std::collections::{HashMap, HashSet};
use std::sync::{LazyLock, Mutex};

const ALLOW: i32 = 1;
const BLOCK: i32 = 0;
const PAUSE: i32 = 2;
const ALTERNATE: i32 = 3;
const ROOT: i32 = 4;

/// Unified command dispatcher shared by Android JNI (`NativePolicy.dispatch`)
/// and desktop C-ABI (`browtic_dispatch_json`).
pub fn dispatch_command(cmd: &str, payload: &str) -> String {
    let req = if payload.trim().is_empty() {
        json::Json::Obj(Vec::new())
    } else {
        match json::parse(payload) {
            Ok(v) => v,
            Err(_) => {
                return r#"{"ok":false,"error":"invalid_json_payload"}"#.to_string();
            }
        }
    };
    if let Some(res) = task::dispatch(cmd, &req) {
        return res;
    }
    if let Some(res) = context::dispatch(cmd, &req) {
        return res;
    }
    if let Some(res) = route_cache::dispatch(cmd, &req) {
        return res;
    }
    if let Some(res) = validate::dispatch(cmd, &req) {
        return res;
    }
    if cmd == "core_info" {
        return json::Json::obj(vec![
            ("ok", json::Json::Bool(true)),
            ("version", json::Json::str(env!("CARGO_PKG_VERSION"))),
            ("abi", json::Json::Int(2)),
        ])
        .stringify();
    }
    r#"{"ok":false,"error":"unknown_command"}"#.to_string()
}

#[derive(Default)]
struct Run {
    failed: HashSet<i32>,
    attempted: HashSet<i32>,
    actions: HashMap<i32, u8>,
    alternates: usize,
    consecutive_rejections: u8,
}

impl Run {
    fn event(&mut self, op: i32, id: i32, value: i32) -> i32 {
        match op {
            // Repeated decisions include intervening steps (A, B, A, B, A).
            1 => {
                let count = self.actions.entry(id).or_default();
                *count = count.saturating_add(1);
                if *count > 2 { PAUSE } else { ALLOW }
            }
            // Failure class: 1 unreachable, 2 missing path, 3 access/TLS, 4 offline.
            2 => match value {
                1 => {
                    self.failed.insert(id);
                    if self.alternates < 2 { ALTERNATE } else { PAUSE }
                }
                2 if self.attempted.insert(id) => ROOT,
                _ => PAUSE,
            },
            3 => if self.failed.contains(&id) { BLOCK } else { ALLOW },
            // A correction is the only event allowed to restore a quarantined host.
            4 => {
                if value != 0 && id != value { self.failed.insert(value); }
                self.failed.remove(&id);
                self.actions.clear();
                self.alternates = 0;
                self.consecutive_rejections = 0;
                ALLOW
            }
            // A new candidate must never be the failing domain or a previous attempt.
            5 => {
                if self.alternates >= 2 || self.failed.contains(&id) || !self.attempted.insert(id) {
                    return BLOCK;
                }
                self.alternates += 1;
                ALLOW
            }
            6 => {
                self.consecutive_rejections = self.consecutive_rejections.saturating_add(1);
                if self.consecutive_rejections >= 2 { PAUSE } else { BLOCK }
            }
            7 => { self.consecutive_rejections = 0; ALLOW }
            8 => { self.actions.clear(); self.consecutive_rejections = 0; ALLOW }
            _ => BLOCK,
        }
    }
}

static RUNS: LazyLock<Mutex<HashMap<i64, Run>>> = LazyLock::new(|| Mutex::new(HashMap::new()));

// No raw references, JNI strings, ownership transfers or device identifiers.
#[no_mangle]
pub extern "system" fn Java_id_browtic_mobile_agent_NativePolicy_event(
    _env: *mut std::ffi::c_void, _class: *mut std::ffi::c_void,
    run: i64, op: i32, id: i32, value: i32,
) -> i32 {
    let Ok(mut runs) = RUNS.lock() else { return BLOCK };
    match op {
        0 => { runs.insert(run, Run::default()); ALLOW }
        9 => { runs.remove(&run); ALLOW }
        _ => runs.get_mut(&run).map_or(BLOCK, |state| state.event(op, id, value)),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn alternating_actions_stop() {
        let mut r = Run::default();
        for action in [1, 2, 1, 2] { assert_eq!(r.event(1, action, 0), ALLOW); }
        assert_eq!(r.event(1, 1, 0), PAUSE);
    }
    #[test]
    fn root_retry_is_bounded_and_tls_is_manual() {
        let mut r = Run::default();
        assert_eq!(r.event(2, 1, 2), ROOT);
        assert_eq!(r.event(2, 1, 2), PAUSE);
        assert_eq!(r.event(2, 1, 3), PAUSE);
        assert_eq!(r.event(2, 1, 4), PAUSE);
    }
    #[test]
    fn correction_overrides_seo() {
        let mut r = Run::default();
        assert_eq!(r.event(2, 1, 1), ALTERNATE);
        assert_eq!(r.event(5, 1, 0), BLOCK);
        assert_eq!(r.event(5, 2, 0), ALLOW);
        assert_eq!(r.event(5, 2, 0), BLOCK);
        assert_eq!(r.event(5, 3, 0), ALLOW);
        assert_eq!(r.event(5, 4, 0), BLOCK);
        r.event(4, 4, 2);
        for old in [1, 2] { assert_eq!(r.event(3, old, 0), BLOCK); }
        assert_eq!(r.event(3, 4, 0), ALLOW);
    }
    #[test]
    fn dispatcher_routes_core_info_and_rejects_bad_commands() {
        let info = dispatch_command("core_info", "{}");
        assert!(info.contains("\"abi\":2"));
        assert!(dispatch_command("nope", "{}").contains("unknown_command"));
        assert!(dispatch_command("core_info", "{broken").contains("invalid_json_payload"));
    }
}
