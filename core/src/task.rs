//! Explicit task state machine, single-writer tab lock, stale-response rejection,
//! and secret-redacting checkpoint serialization.
use crate::json::Json;
use std::collections::HashMap;
use std::sync::{LazyLock, Mutex};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TaskStatus {
    Ready,
    Running,
    Paused,
    NeedsUser,
    Recovering,
    Completed,
    Partial,
    Failed,
    Cancelled,
}

impl TaskStatus {
    pub fn as_str(self) -> &'static str {
        match self {
            TaskStatus::Ready => "READY",
            TaskStatus::Running => "RUNNING",
            TaskStatus::Paused => "PAUSED",
            TaskStatus::NeedsUser => "NEEDS_USER",
            TaskStatus::Recovering => "RECOVERING",
            TaskStatus::Completed => "COMPLETED",
            TaskStatus::Partial => "PARTIAL",
            TaskStatus::Failed => "FAILED",
            TaskStatus::Cancelled => "CANCELLED",
        }
    }

    pub fn from_str(s: &str) -> Option<Self> {
        match s.trim().to_ascii_uppercase().as_str() {
            "READY" => Some(TaskStatus::Ready),
            "RUNNING" => Some(TaskStatus::Running),
            "PAUSED" => Some(TaskStatus::Paused),
            "NEEDS_USER" => Some(TaskStatus::NeedsUser),
            "RECOVERING" => Some(TaskStatus::Recovering),
            "COMPLETED" => Some(TaskStatus::Completed),
            "PARTIAL" => Some(TaskStatus::Partial),
            "FAILED" => Some(TaskStatus::Failed),
            "CANCELLED" => Some(TaskStatus::Cancelled),
            _ => None,
        }
    }

    pub fn is_terminal(self) -> bool {
        matches!(
            self,
            TaskStatus::Completed | TaskStatus::Partial | TaskStatus::Failed | TaskStatus::Cancelled
        )
    }
}

#[derive(Debug, Clone)]
pub struct TaskRun {
    pub run_id: String,
    pub tab_id: i64,
    pub profile_id: String,
    pub goal: String,
    pub intent: String,
    pub mode: String,
    pub allowed_scope: String,
    pub status: TaskStatus,
    pub step: i64,
    pub max_steps: i64,
    pub doc_revision: i64,
    pub cancel_generation: i64,
    pub retry_budget: i64,
    pub token_budget: i64,
    pub verified_count: i64,
    pub target_count: i64,
    pub skipped_count: i64,
    pub failed_count: i64,
    pub failure_reasons: Vec<String>,
    pub completion_criteria: String,
    pub updated_at_ms: i64,
    pub incognito: bool,
    pub requires_reobserve: bool,
}

impl TaskRun {
    fn to_json(&self) -> Json {
        Json::obj(vec![
            ("run_id", Json::str(&self.run_id)),
            ("tab_id", Json::Int(self.tab_id)),
            ("profile_id", Json::str(&self.profile_id)),
            ("goal", Json::str(&self.goal)),
            ("intent", Json::str(&self.intent)),
            ("mode", Json::str(&self.mode)),
            ("allowed_scope", Json::str(&self.allowed_scope)),
            ("status", Json::str(self.status.as_str())),
            ("step", Json::Int(self.step)),
            ("max_steps", Json::Int(self.max_steps)),
            ("doc_revision", Json::Int(self.doc_revision)),
            ("cancel_generation", Json::Int(self.cancel_generation)),
            ("retry_budget", Json::Int(self.retry_budget)),
            ("token_budget", Json::Int(self.token_budget)),
            ("verified_count", Json::Int(self.verified_count)),
            ("target_count", Json::Int(self.target_count)),
            ("skipped_count", Json::Int(self.skipped_count)),
            ("failed_count", Json::Int(self.failed_count)),
            (
                "failure_reasons",
                Json::Arr(self.failure_reasons.iter().map(|r| Json::str(r)).collect()),
            ),
            ("completion_criteria", Json::str(&self.completion_criteria)),
            ("updated_at_ms", Json::Int(self.updated_at_ms)),
            ("requires_reobserve", Json::Bool(self.requires_reobserve)),
        ])
    }
}

#[derive(Default)]
pub struct TaskRegistry {
    runs: HashMap<String, TaskRun>,
    tab_owner: HashMap<i64, String>,
}

fn contains_secret(text: &str) -> bool {
    let lower = text.to_ascii_lowercase();
    const PATTERNS: &[&str] = &[
        "password",
        "passwd",
        "sandi",
        "bearer ",
        "sk-",
        "aiza",
        "otp",
        "cvv",
        "cookie:",
        "set-cookie",
        "authorization:",
    ];
    PATTERNS.iter().any(|p| lower.contains(p))
}

fn scrub_for_checkpoint(text: &str) -> String {
    if contains_secret(text) {
        "[redacted]".into()
    } else {
        text.chars().take(500).collect()
    }
}

impl TaskRegistry {
    pub fn start(&mut self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id").filter(|s| !s.is_empty()) else {
            return err("missing_run_id");
        };
        let Some(tab_id) = req.get_i64("tab_id") else {
            return err("missing_tab_id");
        };
        if let Some(existing_id) = self.tab_owner.get(&tab_id) {
            if let Some(existing) = self.runs.get(existing_id) {
                if !existing.status.is_terminal() && existing_id != run_id {
                    return Json::obj(vec![
                        ("ok", Json::Bool(false)),
                        ("error", Json::str("tab_busy")),
                        ("owner_run_id", Json::str(existing_id)),
                    ]);
                }
            }
        }
        let run = TaskRun {
            run_id: run_id.to_string(),
            tab_id,
            profile_id: req.get_str("profile_id").unwrap_or("").to_string(),
            goal: req.get_str("goal").unwrap_or("").chars().take(1000).collect(),
            intent: req.get_str("intent").unwrap_or("NAVIGATE").to_string(),
            mode: req.get_str("mode").unwrap_or("AUTO").to_string(),
            allowed_scope: req.get_str("allowed_scope").unwrap_or("ACTIVE_TAB").to_string(),
            status: TaskStatus::Running,
            step: 0,
            max_steps: req.get_i64("max_steps").unwrap_or(15).clamp(1, 100),
            doc_revision: req.get_i64("doc_revision").unwrap_or(0),
            cancel_generation: 0,
            retry_budget: req.get_i64("retry_budget").unwrap_or(2).clamp(0, 10),
            token_budget: req.get_i64("token_budget").unwrap_or(2048).clamp(256, 128000),
            verified_count: 0,
            target_count: req.get_i64("target_count").unwrap_or(0).max(0),
            skipped_count: 0,
            failed_count: 0,
            failure_reasons: Vec::new(),
            completion_criteria: req.get_str("completion_criteria").unwrap_or("").to_string(),
            updated_at_ms: req.get_i64("now_ms").unwrap_or(0),
            incognito: req.get_bool("incognito").unwrap_or(false),
            requires_reobserve: false,
        };
        let snap = run.to_json();
        self.tab_owner.insert(tab_id, run.run_id.clone());
        self.runs.insert(run.run_id.clone(), run);
        Json::obj(vec![("ok", Json::Bool(true)), ("task", snap)])
    }

    pub fn transition(&mut self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id") else { return err("missing_run_id"); };
        let Some(target) = req.get_str("status").and_then(TaskStatus::from_str) else {
            return err("invalid_status");
        };
        let Some(run) = self.runs.get_mut(run_id) else { return err("not_found"); };
        if run.status.is_terminal() {
            return err("already_terminal");
        }
        run.status = target;
        if let Some(now) = req.get_i64("now_ms") {
            run.updated_at_ms = now;
        }
        if let Some(step) = req.get_i64("step") {
            run.step = step.max(0);
        }
        if let Some(reason) = req.get_str("reason").filter(|s| !s.is_empty()) {
            push_reason(&mut run.failure_reasons, reason);
        }
        if target.is_terminal() && self.tab_owner.get(&run.tab_id).map(String::as_str) == Some(run_id) {
            self.tab_owner.remove(&run.tab_id);
        }
        Json::obj(vec![("ok", Json::Bool(true)), ("task", run.to_json())])
    }

    pub fn correct(&mut self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id") else { return err("missing_run_id"); };
        let Some(run) = self.runs.get_mut(run_id) else { return err("not_found"); };
        if run.status.is_terminal() {
            return err("already_terminal");
        }
        run.cancel_generation = run.cancel_generation.saturating_add(1);
        run.doc_revision = run.doc_revision.saturating_add(1);
        run.retry_budget = run.retry_budget.max(2);
        run.status = TaskStatus::Running;
        run.requires_reobserve = true;
        if let Some(goal) = req.get_str("goal").filter(|s| !s.trim().is_empty()) {
            run.goal = goal.trim().chars().take(1000).collect();
        }
        if let Some(now) = req.get_i64("now_ms") {
            run.updated_at_ms = now;
        }
        Json::obj(vec![("ok", Json::Bool(true)), ("task", run.to_json())])
    }

    pub fn bump_revision(&mut self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id") else { return err("missing_run_id"); };
        let Some(run) = self.runs.get_mut(run_id) else { return err("not_found"); };
        run.doc_revision = run.doc_revision.saturating_add(1);
        run.requires_reobserve = false;
        if let Some(now) = req.get_i64("now_ms") {
            run.updated_at_ms = now;
        }
        Json::obj(vec![
            ("ok", Json::Bool(true)),
            ("doc_revision", Json::Int(run.doc_revision)),
            ("cancel_generation", Json::Int(run.cancel_generation)),
        ])
    }

    pub fn commit(&mut self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id") else { return err("missing_run_id"); };
        let expected_rev = req.get_i64("expected_doc_revision").unwrap_or(-1);
        let expected_gen = req.get_i64("expected_cancel_generation").unwrap_or(-1);
        let Some(run) = self.runs.get_mut(run_id) else { return err("not_found"); };
        if run.status.is_terminal() {
            return Json::obj(vec![
                ("ok", Json::Bool(false)),
                ("stale", Json::Bool(true)),
                ("error", Json::str("terminal")),
            ]);
        }
        if run.doc_revision != expected_rev || run.cancel_generation != expected_gen {
            return Json::obj(vec![
                ("ok", Json::Bool(false)),
                ("stale", Json::Bool(true)),
                ("error", Json::str("stale_revision_or_generation")),
                ("doc_revision", Json::Int(run.doc_revision)),
                ("cancel_generation", Json::Int(run.cancel_generation)),
            ]);
        }
        if let Some(step) = req.get_i64("step") {
            run.step = step.max(run.step);
        }
        if let Some(v) = req.get_i64("verified_count") {
            run.verified_count = v.max(0);
        }
        if let Some(t) = req.get_i64("target_count") {
            run.target_count = t.max(0);
        }
        if let Some(s) = req.get_i64("skipped_count") {
            run.skipped_count = s.max(0);
        }
        if let Some(f) = req.get_i64("failed_count") {
            run.failed_count = f.max(0);
        }
        if let Some(now) = req.get_i64("now_ms") {
            run.updated_at_ms = now;
        }
        Json::obj(vec![("ok", Json::Bool(true)), ("task", run.to_json())])
    }

    pub fn finish(&mut self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id") else { return err("missing_run_id"); };
        let Some(run) = self.runs.get_mut(run_id) else { return err("not_found"); };
        if let Some(v) = req.get_i64("verified_count") {
            run.verified_count = v.max(0);
        }
        if let Some(t) = req.get_i64("target_count") {
            run.target_count = t.max(0);
        }
        if let Some(s) = req.get_i64("skipped_count") {
            run.skipped_count = s.max(0);
        }
        if let Some(f) = req.get_i64("failed_count") {
            run.failed_count = f.max(0);
        }
        if let Some(reason) = req.get_str("reason").filter(|s| !s.is_empty()) {
            push_reason(&mut run.failure_reasons, reason);
        }
        let explicitly_failed = req.get_bool("failed").unwrap_or(false);
        let explicitly_cancelled = req.get_bool("cancelled").unwrap_or(false);
        run.status = if explicitly_cancelled {
            TaskStatus::Cancelled
        } else if explicitly_failed {
            if run.verified_count > 0 { TaskStatus::Partial } else { TaskStatus::Failed }
        } else if run.target_count > 0 && run.verified_count < run.target_count {
            if run.verified_count > 0 { TaskStatus::Partial } else { TaskStatus::Failed }
        } else {
            TaskStatus::Completed
        };
        if let Some(now) = req.get_i64("now_ms") {
            run.updated_at_ms = now;
        }
        if self.tab_owner.get(&run.tab_id).map(String::as_str) == Some(run_id) {
            self.tab_owner.remove(&run.tab_id);
        }
        Json::obj(vec![("ok", Json::Bool(true)), ("task", run.to_json())])
    }

    pub fn cancel(&mut self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id") else { return err("missing_run_id"); };
        let Some(run) = self.runs.get_mut(run_id) else { return err("not_found"); };
        run.cancel_generation = run.cancel_generation.saturating_add(1);
        run.status = TaskStatus::Cancelled;
        if let Some(now) = req.get_i64("now_ms") {
            run.updated_at_ms = now;
        }
        if self.tab_owner.get(&run.tab_id).map(String::as_str) == Some(run_id) {
            self.tab_owner.remove(&run.tab_id);
        }
        Json::obj(vec![("ok", Json::Bool(true)), ("task", run.to_json())])
    }

    pub fn get(&self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id") else { return err("missing_run_id"); };
        match self.runs.get(run_id) {
            Some(run) => Json::obj(vec![("ok", Json::Bool(true)), ("task", run.to_json())]),
            None => err("not_found"),
        }
    }

    pub fn export_checkpoint(&self, req: &Json) -> Json {
        let Some(run_id) = req.get_str("run_id") else { return err("missing_run_id"); };
        let Some(run) = self.runs.get(run_id) else { return err("not_found"); };
        if run.incognito {
            return err("incognito");
        }
        let cp = Json::obj(vec![
            ("version", Json::Int(1)),
            ("run_id", Json::str(&run.run_id)),
            ("tab_id", Json::Int(run.tab_id)),
            ("profile_id", Json::str(scrub_for_checkpoint(&run.profile_id))),
            ("goal", Json::str(scrub_for_checkpoint(&run.goal))),
            ("intent", Json::str(&run.intent)),
            ("mode", Json::str(&run.mode)),
            ("allowed_scope", Json::str(&run.allowed_scope)),
            ("status", Json::str(TaskStatus::Paused.as_str())),
            ("step", Json::Int(run.step)),
            ("max_steps", Json::Int(run.max_steps)),
            ("doc_revision", Json::Int(run.doc_revision)),
            ("verified_count", Json::Int(run.verified_count)),
            ("target_count", Json::Int(run.target_count)),
            ("skipped_count", Json::Int(run.skipped_count)),
            ("failed_count", Json::Int(run.failed_count)),
            (
                "failure_reasons",
                Json::Arr(
                    run.failure_reasons
                        .iter()
                        .take(10)
                        .map(|r| Json::str(scrub_for_checkpoint(r)))
                        .collect(),
                ),
            ),
            ("completion_criteria", Json::str(scrub_for_checkpoint(&run.completion_criteria))),
            ("updated_at_ms", Json::Int(run.updated_at_ms)),
            ("requires_reobserve", Json::Bool(true)),
        ]);
        Json::obj(vec![("ok", Json::Bool(true)), ("checkpoint", cp)])
    }

    pub fn import_checkpoint(&mut self, req: &Json) -> Json {
        let cp = req.get("checkpoint").unwrap_or(req);
        let Some(run_id) = cp.get_str("run_id").filter(|s| !s.is_empty()) else {
            return err("missing_run_id");
        };
        let Some(tab_id) = cp.get_i64("tab_id") else {
            return err("missing_tab_id");
        };
        let next_gen = self
            .runs
            .get(run_id)
            .map(|r| r.cancel_generation.saturating_add(1))
            .unwrap_or(1);
        let run = TaskRun {
            run_id: run_id.to_string(),
            tab_id,
            profile_id: cp.get_str("profile_id").unwrap_or("").to_string(),
            goal: scrub_for_checkpoint(cp.get_str("goal").unwrap_or("")),
            intent: cp.get_str("intent").unwrap_or("NAVIGATE").to_string(),
            mode: cp.get_str("mode").unwrap_or("AUTO").to_string(),
            allowed_scope: cp.get_str("allowed_scope").unwrap_or("ACTIVE_TAB").to_string(),
            // Always restore as PAUSED with requires_reobserve=true so actions are never blindly replayed.
            status: TaskStatus::Paused,
            step: cp.get_i64("step").unwrap_or(0).max(0),
            max_steps: cp.get_i64("max_steps").unwrap_or(15).clamp(1, 100),
            doc_revision: cp.get_i64("doc_revision").unwrap_or(0).saturating_add(1),
            cancel_generation: next_gen,
            retry_budget: 2,
            token_budget: 2048,
            verified_count: cp.get_i64("verified_count").unwrap_or(0).max(0),
            target_count: cp.get_i64("target_count").unwrap_or(0).max(0),
            skipped_count: cp.get_i64("skipped_count").unwrap_or(0).max(0),
            failed_count: cp.get_i64("failed_count").unwrap_or(0).max(0),
            failure_reasons: cp
                .get_arr("failure_reasons")
                .map(|arr| {
                    arr.iter()
                        .filter_map(Json::as_str)
                        .take(10)
                        .map(scrub_for_checkpoint)
                        .collect()
                })
                .unwrap_or_default(),
            completion_criteria: scrub_for_checkpoint(cp.get_str("completion_criteria").unwrap_or("")),
            updated_at_ms: cp.get_i64("updated_at_ms").unwrap_or(0),
            incognito: false,
            requires_reobserve: true,
        };
        let snap = run.to_json();
        self.runs.insert(run.run_id.clone(), run);
        Json::obj(vec![("ok", Json::Bool(true)), ("task", snap)])
    }
}

fn push_reason(list: &mut Vec<String>, reason: &str) {
    let clean = scrub_for_checkpoint(reason);
    if !clean.is_empty() && list.len() < 16 {
        list.push(clean);
    }
}

fn err(code: &str) -> Json {
    Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str(code))])
}

static TASKS: LazyLock<Mutex<TaskRegistry>> = LazyLock::new(|| Mutex::new(TaskRegistry::default()));

pub fn dispatch(cmd: &str, req: &Json) -> Option<String> {
    let Ok(mut reg) = TASKS.lock() else {
        return Some(err("lock_poisoned").stringify());
    };
    let out = match cmd {
        "task_start" => reg.start(req),
        "task_transition" => reg.transition(req),
        "task_correct" => reg.correct(req),
        "task_bump_revision" => reg.bump_revision(req),
        "task_commit" => reg.commit(req),
        "task_finish" => reg.finish(req),
        "task_cancel" => reg.cancel(req),
        "task_get" => reg.get(req),
        "task_export_checkpoint" => reg.export_checkpoint(req),
        "task_import_checkpoint" => reg.import_checkpoint(req),
        _ => return None,
    };
    Some(out.stringify())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::json::parse;

    #[test]
    fn single_writer_lock_blocks_second_task_on_same_tab() {
        let mut reg = TaskRegistry::default();
        let a = reg.start(&parse(r#"{"run_id":"r1","tab_id":7,"goal":"buka a"}"#).unwrap());
        assert_eq!(a.get_bool("ok"), Some(true));
        let b = reg.start(&parse(r#"{"run_id":"r2","tab_id":7,"goal":"buka b"}"#).unwrap());
        assert_eq!(b.get_bool("ok"), Some(false));
        assert_eq!(b.get_str("error"), Some("tab_busy"));
        let c = reg.start(&parse(r#"{"run_id":"r3","tab_id":8,"goal":"buka c"}"#).unwrap());
        assert_eq!(c.get_bool("ok"), Some(true));
        reg.finish(&parse(r#"{"run_id":"r1","target_count":1,"verified_count":1}"#).unwrap());
        let d = reg.start(&parse(r#"{"run_id":"r4","tab_id":7,"goal":"buka d"}"#).unwrap());
        assert_eq!(d.get_bool("ok"), Some(true));
    }

    #[test]
    fn correction_invalidates_stale_model_response() {
        let mut reg = TaskRegistry::default();
        reg.start(&parse(r#"{"run_id":"nav1","tab_id":1,"goal":"otakudesu.cloud","doc_revision":2}"#).unwrap());
        let corr = reg.correct(&parse(r#"{"run_id":"nav1","goal":"otakudesu.host"}"#).unwrap());
        assert_eq!(corr.get("task").and_then(|t| t.get_i64("cancel_generation")), Some(1));
        let stale = reg.commit(&parse(r#"{"run_id":"nav1","expected_doc_revision":2,"expected_cancel_generation":0}"#).unwrap());
        assert_eq!(stale.get_bool("ok"), Some(false));
        assert_eq!(stale.get_bool("stale"), Some(true));
        let fresh = reg.commit(&parse(r#"{"run_id":"nav1","expected_doc_revision":3,"expected_cancel_generation":1,"step":1}"#).unwrap());
        assert_eq!(fresh.get_bool("ok"), Some(true));
    }

    #[test]
    fn partial_completion_is_never_reported_completed() {
        let mut reg = TaskRegistry::default();
        reg.start(&parse(r#"{"run_id":"q1","tab_id":2,"target_count":5}"#).unwrap());
        let res = reg.finish(&parse(r#"{"run_id":"q1","target_count":5,"verified_count":3}"#).unwrap());
        assert_eq!(res.get("task").and_then(|t| t.get_str("status")), Some("PARTIAL"));
        reg.start(&parse(r#"{"run_id":"q2","tab_id":2,"target_count":5}"#).unwrap());
        let failed = reg.finish(&parse(r#"{"run_id":"q2","target_count":5,"verified_count":0}"#).unwrap());
        assert_eq!(failed.get("task").and_then(|t| t.get_str("status")), Some("FAILED"));
    }

    #[test]
    fn checkpoint_refuses_incognito_and_redacts_secrets_and_pauses_on_import() {
        let mut reg = TaskRegistry::default();
        reg.start(&parse(r#"{"run_id":"inc","tab_id":3,"goal":"test","incognito":true}"#).unwrap());
        assert_eq!(reg.export_checkpoint(&parse(r#"{"run_id":"inc"}"#).unwrap()).get_str("error"), Some("incognito"));

        reg.start(&parse(r#"{"run_id":"sec","tab_id":4,"goal":"pakai sk-secret123 dan sandi rahasia"}"#).unwrap());
        let exp = reg.export_checkpoint(&parse(r#"{"run_id":"sec"}"#).unwrap());
        let cp = exp.get("checkpoint").unwrap();
        assert_eq!(cp.get_str("goal"), Some("[redacted]"));

        let mut fresh = TaskRegistry::default();
        let imp = fresh.import_checkpoint(&exp);
        assert_eq!(imp.get_bool("ok"), Some(true));
        let restored = imp.get("task").unwrap();
        assert_eq!(restored.get_str("status"), Some("PAUSED"));
        assert_eq!(restored.get_bool("requires_reobserve"), Some(true));
        assert_eq!(restored.get_str("goal"), Some("[redacted]"));
    }
}
