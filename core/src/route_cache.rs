//! Deterministic destination resolver, destination verifier, safe TTL route cache,
//! and per-(profile, host) TTL failure quarantine.
use crate::json::Json;
use std::collections::HashMap;
use std::sync::{LazyLock, Mutex};

const DENIED_SUFFIXES: &[&str] = &["local", "localhost", "internal", "lan", "onion", "home", "invalid"];
const SENSITIVE_QUERY_KEYS: &[&str] = &["token", "key", "session", "auth", "code", "password", "passwd", "sid"];
const UNSAFE_WORDS: &[&str] = &["submit", "checkout", "delete", "pay", "bayar", "hapus", "transfer", "login", "masuk"];

const KNOWN_REPOS: &[(&str, &str)] = &[
    ("browser use", "browser-use/browser-use"),
    ("browser-use", "browser-use/browser-use"),
    ("stagehand", "browserbase/stagehand"),
    ("playwright mcp", "microsoft/playwright-mcp"),
    ("playwright-mcp", "microsoft/playwright-mcp"),
    ("playwright", "microsoft/playwright"),
    ("skyvern", "Skyvern-AI/skyvern"),
    ("puppeteer", "puppeteer/puppeteer"),
    ("llama.cpp", "ggml-org/llama.cpp"),
    ("litert-lm", "google-ai-edge/LiteRT-LM"),
    ("litert", "google-ai-edge/LiteRT-LM"),
    ("flutter rust bridge", "fzyzcjy/flutter_rust_bridge"),
    ("flutter_rust_bridge", "fzyzcjy/flutter_rust_bridge"),
];

#[derive(Debug, Clone)]
struct CachedRoute {
    url: String,
    verified_at_ms: i64,
    ttl_ms: i64,
}

#[derive(Debug, Clone)]
struct QuarantineEntry {
    failure_class: String,
    expires_at_ms: i64,
}

#[derive(Default)]
struct RouteStore {
    routes: HashMap<(String, String, String), CachedRoute>,
    quarantine: HashMap<(String, String), QuarantineEntry>,
}

fn normalize_goal(goal: &str) -> String {
    goal.to_ascii_lowercase()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

fn extract_host(url: &str) -> Option<String> {
    let rest = url.strip_prefix("https://")?;
    let authority = rest.split(['/', '?', '#']).next()?;
    if authority.is_empty() || authority.contains('@') {
        return None;
    }
    let host = authority.split(':').next()?.trim_end_matches('.').to_ascii_lowercase();
    Some(host.strip_prefix("www.").unwrap_or(&host).to_string())
}

fn is_public_https_url(url: &str) -> bool {
    let Some(host) = extract_host(url) else { return false; };
    if !host.contains('.') || host.contains("xn--") {
        return false;
    }
    if host.chars().all(|c| c.is_ascii_digit() || c == '.') {
        return false;
    }
    let Some(tld) = host.rsplit('.').next() else { return false; };
    if tld.len() < 2 || !tld.chars().all(|c| c.is_ascii_alphabetic()) {
        return false;
    }
    if DENIED_SUFFIXES.contains(&tld) {
        return false;
    }
    if let Some(q_idx) = url.find('?') {
        let query = url[q_idx + 1..].split('#').next().unwrap_or("");
        for pair in query.split('&') {
            if let Some(key) = pair.split('=').next() {
                let lk = key.to_ascii_lowercase();
                if SENSITIVE_QUERY_KEYS.iter().any(|s| lk == *s || lk.ends_with(&format!("_{s}"))) {
                    return false;
                }
            }
        }
    }
    true
}

fn extract_version(lower: &str) -> Option<String> {
    for raw in lower.split(|c: char| !c.is_ascii_alphanumeric() && c != '.' && c != '-') {
        let trimmed = raw.strip_prefix('v').unwrap_or(raw).trim_matches(['.', '-']);
        let parts: Vec<&str> = trimmed.split('.').collect();
        if (parts.len() == 2 || parts.len() == 3)
            && parts.iter().all(|p| !p.is_empty() && p.chars().all(|c| c.is_ascii_digit()))
        {
            return Some(trimmed.to_string());
        }
    }
    None
}

fn extract_owner_repo(raw: &str) -> Option<String> {
    for token in raw.split_whitespace() {
        let clean = token.trim_matches(|c: char| matches!(c, ',' | '.' | ';' | ':' | '(' | ')' | '"' | '\''));
        if let Some((owner, repo)) = clean.split_once('/') {
            let valid = |s: &str| {
                !s.is_empty()
                    && s.len() <= 80
                    && s.chars().all(|c| c.is_ascii_alphanumeric() || matches!(c, '-' | '_' | '.'))
            };
            if valid(owner) && valid(repo) && !owner.contains("http") {
                return Some(format!("{owner}/{repo}"));
            }
        }
    }
    None
}

pub fn resolve_goal(goal: &str) -> Json {
    let trimmed = goal.trim();
    let lower = trimmed.to_ascii_lowercase();

    // 1. GitHub release/tag/repo deterministic resolution
    if lower.contains("github") {
        let repo = extract_owner_repo(trimmed).or_else(|| {
            KNOWN_REPOS
                .iter()
                .find(|(alias, _)| lower.contains(alias))
                .map(|(_, repo)| (*repo).to_string())
        });
        if let Some(repo) = repo {
            let wants_release = lower.contains("release") || lower.contains("rilis") || lower.contains("tag");
            if wants_release {
                if let Some(ver) = extract_version(&lower) {
                    let url = format!("https://github.com/{repo}/releases/tag/v{ver}");
                    let fallback = format!("https://github.com/{repo}/releases/tag/{ver}");
                    return Json::obj(vec![
                        ("ok", Json::Bool(true)),
                        ("resolved", Json::Bool(true)),
                        ("kind", Json::str("github_release")),
                        ("url", Json::str(url)),
                        ("fallback_url", Json::str(fallback)),
                        (
                            "verify",
                            Json::obj(vec![
                                ("host", Json::str("github.com")),
                                (
                                    "path_tokens",
                                    Json::Arr(vec![
                                        Json::str(repo.to_ascii_lowercase()),
                                        Json::str("releases"),
                                    ]),
                                ),
                                ("version", Json::str(ver)),
                            ]),
                        ),
                    ]);
                }
                let url = format!("https://github.com/{repo}/releases");
                return Json::obj(vec![
                    ("ok", Json::Bool(true)),
                    ("resolved", Json::Bool(true)),
                    ("kind", Json::str("github_releases")),
                    ("url", Json::str(url)),
                    (
                        "verify",
                        Json::obj(vec![
                            ("host", Json::str("github.com")),
                            (
                                "path_tokens",
                                Json::Arr(vec![Json::str(repo.to_ascii_lowercase()), Json::str("releases")]),
                            ),
                        ]),
                    ),
                ]);
            }
            if lower.contains("issues") || lower.contains("issue") {
                return Json::obj(vec![
                    ("ok", Json::Bool(true)),
                    ("resolved", Json::Bool(true)),
                    ("kind", Json::str("github_repo")),
                    ("url", Json::str(format!("https://github.com/{repo}/issues"))),
                ]);
            }
            return Json::obj(vec![
                ("ok", Json::Bool(true)),
                ("resolved", Json::Bool(true)),
                ("kind", Json::str("github_repo")),
                ("url", Json::str(format!("https://github.com/{repo}"))),
            ]);
        }
    }

    // 2. Explicit direct URL or domain
    let candidate = trimmed
        .strip_prefix("buka ")
        .or_else(|| trimmed.strip_prefix("Buka "))
        .or_else(|| trimmed.strip_prefix("open "))
        .or_else(|| trimmed.strip_prefix("Open "))
        .or_else(|| trimmed.strip_prefix("kunjungi "))
        .unwrap_or(trimmed)
        .trim();
    if !candidate.contains(' ') && candidate.contains('.') {
        let url = if candidate.starts_with("https://") {
            candidate.to_string()
        } else if candidate.starts_with("http://") {
            format!("https://{}", &candidate["http://".len()..])
        } else if !candidate.contains("://") {
            format!("https://{candidate}")
        } else {
            return Json::obj(vec![("ok", Json::Bool(true)), ("resolved", Json::Bool(false))]);
        };
        if is_public_https_url(&url) {
            let host = extract_host(&url).unwrap_or_default();
            return Json::obj(vec![
                ("ok", Json::Bool(true)),
                ("resolved", Json::Bool(true)),
                ("kind", Json::str("direct_url")),
                ("url", Json::str(url)),
                ("verify", Json::obj(vec![("host", Json::str(host))])),
            ]);
        }
    }

    Json::obj(vec![("ok", Json::Bool(true)), ("resolved", Json::Bool(false))])
}

pub fn verify_destination(req: &Json) -> Json {
    let url = req.get_str("url").unwrap_or("");
    let title = req.get_str("title").unwrap_or("");
    let text = req.get_str("text").unwrap_or("");
    let expected_host = req.get_str("expected_host").unwrap_or("").to_ascii_lowercase();
    let expected_version = req.get_str("expected_version").unwrap_or("").to_ascii_lowercase();

    let Some(actual_host) = extract_host(url) else {
        return Json::obj(vec![
            ("ok", Json::Bool(true)),
            ("verified", Json::Bool(false)),
            ("reason", Json::str("invalid_url")),
        ]);
    };
    if !expected_host.is_empty() && actual_host != expected_host.strip_prefix("www.").unwrap_or(&expected_host) {
        return Json::obj(vec![
            ("ok", Json::Bool(true)),
            ("verified", Json::Bool(false)),
            ("reason", Json::str("host_mismatch")),
        ]);
    }
    let lower_url = url.to_ascii_lowercase();
    let lower_title = title.to_ascii_lowercase();
    let lower_text = text.to_ascii_lowercase();

    if lower_title.contains("404") || lower_title.contains("page not found") || lower_text.contains("this is not the web page you are looking for") {
        return Json::obj(vec![
            ("ok", Json::Bool(true)),
            ("verified", Json::Bool(false)),
            ("reason", Json::str("error_page")),
        ]);
    }
    if lower_title.contains("sign in") && !expected_host.contains("login") && lower_url.contains("/login") {
        return Json::obj(vec![
            ("ok", Json::Bool(true)),
            ("verified", Json::Bool(false)),
            ("reason", Json::str("login_wall")),
        ]);
    }
    if let Some(tokens) = req.get_arr("expected_tokens") {
        for tok in tokens.iter().filter_map(Json::as_str) {
            let lt = tok.to_ascii_lowercase();
            if !lower_url.contains(&lt) && !lower_title.contains(&lt) && !lower_text.contains(&lt) {
                return Json::obj(vec![
                    ("ok", Json::Bool(true)),
                    ("verified", Json::Bool(false)),
                    ("reason", Json::str(format!("missing_token:{lt}"))),
                ]);
            }
        }
    }
    if !expected_version.is_empty()
        && !lower_url.contains(&expected_version)
        && !lower_title.contains(&expected_version)
        && !lower_text.contains(&expected_version)
    {
        return Json::obj(vec![
            ("ok", Json::Bool(true)),
            ("verified", Json::Bool(false)),
            ("reason", Json::str("version_mismatch")),
        ]);
    }
    Json::obj(vec![("ok", Json::Bool(true)), ("verified", Json::Bool(true))])
}

fn should_quarantine_for_fallback(failure_class: &str) -> bool {
    matches!(failure_class, "dns" | "http_5xx" | "timeout" | "redirect_loop")
}

impl RouteStore {
    fn put(&mut self, req: &Json) -> Json {
        let profile = req.get_str("profile_id").unwrap_or("").to_string();
        let origin = req.get_str("origin_host").unwrap_or("").to_ascii_lowercase();
        let goal = normalize_goal(req.get_str("goal").unwrap_or(""));
        let url = req.get_str("url").unwrap_or("");
        let now_ms = req.get_i64("now_ms").unwrap_or(0);
        let ttl_ms = req.get_i64("ttl_ms").unwrap_or(86_400_000).clamp(1_000, 7 * 86_400_000);
        if goal.is_empty() || !is_public_https_url(url) {
            return Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("unsafe_route"))]);
        }
        if UNSAFE_WORDS.iter().any(|w| goal.contains(w)) {
            return Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("unsafe_goal"))]);
        }
        self.routes.insert(
            (profile, origin, goal),
            CachedRoute { url: url.to_string(), verified_at_ms: now_ms, ttl_ms },
        );
        Json::obj(vec![("ok", Json::Bool(true))])
    }

    fn get(&mut self, req: &Json) -> Json {
        let key = (
            req.get_str("profile_id").unwrap_or("").to_string(),
            req.get_str("origin_host").unwrap_or("").to_ascii_lowercase(),
            normalize_goal(req.get_str("goal").unwrap_or("")),
        );
        let now_ms = req.get_i64("now_ms").unwrap_or(0);
        match self.routes.get(&key) {
            Some(entry) if now_ms.saturating_sub(entry.verified_at_ms) <= entry.ttl_ms => Json::obj(vec![
                ("ok", Json::Bool(true)),
                ("hit", Json::Bool(true)),
                ("url", Json::str(&entry.url)),
            ]),
            Some(_) => {
                self.routes.remove(&key);
                Json::obj(vec![("ok", Json::Bool(true)), ("hit", Json::Bool(false))])
            }
            None => Json::obj(vec![("ok", Json::Bool(true)), ("hit", Json::Bool(false))]),
        }
    }

    fn invalidate(&mut self, req: &Json) -> Json {
        let profile = req.get_str("profile_id").unwrap_or("");
        let host = req.get_str("host").unwrap_or("").to_ascii_lowercase();
        let before = self.routes.len();
        self.routes.retain(|(p, o, _), v| {
            !(p == profile && (o == &host || extract_host(&v.url).as_deref() == Some(host.as_str())))
        });
        Json::obj(vec![
            ("ok", Json::Bool(true)),
            ("removed", Json::Int((before - self.routes.len()) as i64)),
        ])
    }

    fn mark_failure(&mut self, req: &Json) -> Json {
        let profile = req.get_str("profile_id").unwrap_or("").to_string();
        let host = req.get_str("host").unwrap_or("").to_ascii_lowercase();
        let class = req.get_str("failure_class").unwrap_or("dns").to_ascii_lowercase();
        let now_ms = req.get_i64("now_ms").unwrap_or(0);
        let ttl_ms = req.get_i64("ttl_ms").unwrap_or(600_000).clamp(1_000, 86_400_000);
        let quarantined = should_quarantine_for_fallback(&class);
        if quarantined && !host.is_empty() {
            self.quarantine.insert(
                (profile, host),
                QuarantineEntry {
                    failure_class: class.clone(),
                    expires_at_ms: now_ms.saturating_add(ttl_ms),
                },
            );
        }
        Json::obj(vec![
            ("ok", Json::Bool(true)),
            ("quarantined", Json::Bool(quarantined)),
            ("requires_manual", Json::Bool(!quarantined && class != "http_404")),
            ("failure_class", Json::str(class)),
        ])
    }

    fn check_quarantine(&mut self, req: &Json) -> Json {
        let key = (
            req.get_str("profile_id").unwrap_or("").to_string(),
            req.get_str("host").unwrap_or("").to_ascii_lowercase(),
        );
        let now_ms = req.get_i64("now_ms").unwrap_or(0);
        match self.quarantine.get(&key) {
            Some(entry) if now_ms < entry.expires_at_ms => Json::obj(vec![
                ("ok", Json::Bool(true)),
                ("quarantined", Json::Bool(true)),
                ("failure_class", Json::str(&entry.failure_class)),
                ("expires_at_ms", Json::Int(entry.expires_at_ms)),
            ]),
            Some(_) => {
                self.quarantine.remove(&key);
                Json::obj(vec![("ok", Json::Bool(true)), ("quarantined", Json::Bool(false))])
            }
            None => Json::obj(vec![("ok", Json::Bool(true)), ("quarantined", Json::Bool(false))]),
        }
    }
}

static STORE: LazyLock<Mutex<RouteStore>> = LazyLock::new(|| Mutex::new(RouteStore::default()));

pub fn dispatch(cmd: &str, req: &Json) -> Option<String> {
    let out = match cmd {
        "resolve_goal" => resolve_goal(req.get_str("goal").unwrap_or("")),
        "verify_destination" => verify_destination(req),
        "route_cache_put" | "route_cache_get" | "route_cache_invalidate" | "host_quarantine_mark" | "host_quarantine_check" => {
            let Ok(mut store) = STORE.lock() else {
                return Some(Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("lock_poisoned"))]).stringify());
            };
            match cmd {
                "route_cache_put" => store.put(req),
                "route_cache_get" => store.get(req),
                "route_cache_invalidate" => store.invalidate(req),
                "host_quarantine_mark" => store.mark_failure(req),
                "host_quarantine_check" => store.check_quarantine(req),
                _ => unreachable!(),
            }
        }
        _ => return None,
    };
    Some(out.stringify())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::json::parse;

    #[test]
    fn resolves_and_verifies_browser_use_github_release() {
        let r = resolve_goal("Buka halaman release Browser Use versi 1.0.12 di GitHub.");
        assert_eq!(r.get_bool("resolved"), Some(true));
        assert_eq!(r.get_str("url"), Some("https://github.com/browser-use/browser-use/releases/tag/v1.0.12"));
        assert_eq!(r.get_str("fallback_url"), Some("https://github.com/browser-use/browser-use/releases/tag/1.0.12"));

        let ok = verify_destination(&parse(r#"{
            "url":"https://github.com/browser-use/browser-use/releases/tag/v1.0.12",
            "title":"Release v1.0.12 · browser-use/browser-use",
            "text":"Assets and changelog",
            "expected_host":"github.com",
            "expected_tokens":["browser-use/browser-use","releases"],
            "expected_version":"1.0.12"
        }"#).unwrap());
        assert_eq!(ok.get_bool("verified"), Some(true));

        let wrong = verify_destination(&parse(r#"{
            "url":"https://github.com/browser-use/browser-use/releases/tag/v1.0.11",
            "title":"Release v1.0.11",
            "expected_host":"github.com",
            "expected_version":"1.0.12"
        }"#).unwrap());
        assert_eq!(wrong.get_bool("verified"), Some(false));
        assert_eq!(wrong.get_str("reason"), Some("version_mismatch"));
    }

    #[test]
    fn route_cache_rejects_sensitive_queries_and_honors_ttl() {
        let mut s = RouteStore::default();
        assert_eq!(
            s.put(&parse(r#"{"profile_id":"p","origin_host":"","goal":"docs","url":"https://example.org/?token=secret","now_ms":10}"#).unwrap()).get_bool("ok"),
            Some(false)
        );
        assert_eq!(
            s.put(&parse(r#"{"profile_id":"p","origin_host":"","goal":"checkout","url":"https://example.org/cart","now_ms":10}"#).unwrap()).get_bool("ok"),
            Some(false)
        );
        assert_eq!(
            s.put(&parse(r#"{"profile_id":"p","origin_host":"","goal":"buka docs","url":"https://example.org/docs","now_ms":100,"ttl_ms":1000}"#).unwrap()).get_bool("ok"),
            Some(true)
        );
        assert_eq!(
            s.get(&parse(r#"{"profile_id":"p","origin_host":"","goal":"buka   docs","now_ms":500}"#).unwrap()).get_bool("hit"),
            Some(true)
        );
        assert_eq!(
            s.get(&parse(r#"{"profile_id":"p","origin_host":"","goal":"buka docs","now_ms":2000}"#).unwrap()).get_bool("hit"),
            Some(false)
        );
    }

    #[test]
    fn host_quarantine_separates_dns_from_tls_and_403_and_expires() {
        let mut s = RouteStore::default();
        let tls = s.mark_failure(&parse(r#"{"profile_id":"p","host":"bank.example","failure_class":"tls","now_ms":100}"#).unwrap());
        assert_eq!(tls.get_bool("quarantined"), Some(false));
        assert_eq!(tls.get_bool("requires_manual"), Some(true));

        let forbidden = s.mark_failure(&parse(r#"{"profile_id":"p","host":"api.example","failure_class":"http_403","now_ms":100}"#).unwrap());
        assert_eq!(forbidden.get_bool("quarantined"), Some(false));

        let dns = s.mark_failure(&parse(r#"{"profile_id":"p","host":"otakudesu.cloud","failure_class":"dns","now_ms":100,"ttl_ms":5000}"#).unwrap());
        assert_eq!(dns.get_bool("quarantined"), Some(true));
        assert_eq!(s.check_quarantine(&parse(r#"{"profile_id":"p","host":"otakudesu.cloud","now_ms":1000}"#).unwrap()).get_bool("quarantined"), Some(true));
        assert_eq!(s.check_quarantine(&parse(r#"{"profile_id":"p","host":"otakudesu.cloud","now_ms":6000}"#).unwrap()).get_bool("quarantined"), Some(false));
    }
}
