//! Single-source-of-truth validator for structured quiz answers and agent actions.
use crate::json::{extract_json_object, salvage_json_objects_in_array, Json};
use std::collections::{HashMap, HashSet};

fn is_safe_https_nav_url(url: &str) -> bool {
    let Some(rest) = url.strip_prefix("https://") else { return false; };
    let authority = rest.split(['/', '?', '#']).next().unwrap_or("");
    !authority.is_empty() && !authority.contains('@') && authority.contains('.')
}

pub fn validate_quiz_answers(req: &Json) -> Json {
    let questions = req.get_arr("questions").unwrap_or(&[]);
    let raw_output = req.get_str("raw_output").unwrap_or("");

    let answers: Vec<Json> = if let Some(arr) = req.get_arr("answers") {
        arr.to_vec()
    } else if let Some(obj) = extract_json_object(raw_output) {
        if let Some(arr) = obj.get_arr("answers") {
            arr.to_vec()
        } else {
            salvage_json_objects_in_array(raw_output, "answers")
        }
    } else {
        salvage_json_objects_in_array(raw_output, "answers")
    };

    // Group answers by exact integer question id (reject duplicates).
    let mut by_id: HashMap<i64, Vec<&Json>> = HashMap::new();
    for ans in &answers {
        if let Some(id) = ans.get("id").and_then(|v| match v {
            Json::Int(n) => Some(*n),
            _ => None,
        }) {
            by_id.entry(id).or_default().push(ans);
        }
    }

    let mut valid = Vec::new();
    let mut skipped_ids = Vec::new();
    let mut rejected = Vec::new();

    for q in questions {
        let Some(id) = q.get_i64("id") else { continue; };
        let Some(entries) = by_id.get(&id) else {
            rejected.push(Json::obj(vec![("id", Json::Int(id)), ("reason", Json::str("missing"))]));
            continue;
        };
        if entries.len() != 1 {
            rejected.push(Json::obj(vec![("id", Json::Int(id)), ("reason", Json::str("duplicate_id"))]));
            continue;
        }
        let ans = entries[0];
        if let Some(skip) = ans.get("skip") {
            if *skip != Json::Bool(false) {
                skipped_ids.push(Json::Int(id));
                continue;
            }
        }
        let qtype = q.get_str("type").unwrap_or("");
        if qtype == "text" {
            let text = ans.get("text").and_then(Json::as_str).unwrap_or("").trim();
            let has_choices = ans.get_arr("choices").map(|c| !c.is_empty()).unwrap_or(false);
            if text.is_empty() || has_choices {
                rejected.push(Json::obj(vec![("id", Json::Int(id)), ("reason", Json::str("invalid_text"))]));
                continue;
            }
            valid.push(Json::obj(vec![("id", Json::Int(id)), ("text", Json::str(text))]));
        } else {
            let opt_count = q.get_arr("options").map(|a| a.len() as i64).unwrap_or(0);
            let Some(picks) = ans.get_arr("choices") else {
                rejected.push(Json::obj(vec![("id", Json::Int(id)), ("reason", Json::str("missing_choices"))]));
                continue;
            };
            let multi = matches!(qtype, "multi" | "custom_multi");
            if picks.is_empty() || (!multi && picks.len() != 1) {
                rejected.push(Json::obj(vec![("id", Json::Int(id)), ("reason", Json::str("invalid_arity"))]));
                continue;
            }
            let mut seen = HashSet::new();
            let mut parsed_picks = Vec::new();
            let mut ok = true;
            for p in picks {
                match p {
                    Json::Int(n) if *n >= 1 && *n <= opt_count && seen.insert(*n) => {
                        parsed_picks.push(Json::Int(*n));
                    }
                    _ => {
                        ok = false;
                        break;
                    }
                }
            }
            if !ok {
                rejected.push(Json::obj(vec![("id", Json::Int(id)), ("reason", Json::str("invalid_choice_index"))]));
                continue;
            }
            valid.push(Json::obj(vec![("id", Json::Int(id)), ("choices", Json::Arr(parsed_picks))]));
        }
    }

    Json::obj(vec![
        ("ok", Json::Bool(true)),
        ("valid", Json::Arr(valid)),
        ("skipped_ids", Json::Arr(skipped_ids)),
        ("rejected", Json::Arr(rejected)),
    ])
}

pub fn validate_agent_action(req: &Json) -> Json {
    let raw = req.get_str("raw_output").unwrap_or("");
    let Some(obj) = extract_json_object(raw) else {
        return Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("invalid_json"))]);
    };
    let thought = obj.get_str("thought").or_else(|| obj.get_str("reason")).unwrap_or("").trim();
    let action = obj.get_str("action").unwrap_or("").trim().to_ascii_lowercase();
    let out = match action.as_str() {
        "navigate" | "goto" | "open" => {
            let url = obj.get_str("url").unwrap_or("").trim();
            if !is_safe_https_nav_url(url) {
                return Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("unsafe_url"))]);
            }
            Json::obj(vec![("action", Json::str("navigate")), ("thought", Json::str(thought)), ("url", Json::str(url))])
        }
        "click" | "tap" => {
            let id = obj.get_i64("id").unwrap_or(-1);
            if id <= 0 {
                return Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("invalid_id"))]);
            }
            Json::obj(vec![
                ("action", Json::str("click")),
                ("thought", Json::str(thought)),
                ("id", Json::Int(id)),
                ("label", Json::str(obj.get_str("label").unwrap_or(""))),
            ])
        }
        "type" | "input" | "fill" => {
            let id = obj.get_i64("id").unwrap_or(-1);
            let text = obj.get_str("text").or_else(|| obj.get_str("value")).unwrap_or("");
            if id <= 0 || text.is_empty() {
                return Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("invalid_type"))]);
            }
            Json::obj(vec![
                ("action", Json::str("type")),
                ("thought", Json::str(thought)),
                ("id", Json::Int(id)),
                ("text", Json::str(text)),
                ("submit", Json::Bool(obj.get_bool("submit").unwrap_or(true))),
            ])
        }
        "select" => {
            let id = obj.get_i64("id").unwrap_or(-1);
            let value = obj.get_str("value").unwrap_or("");
            if id <= 0 || value.is_empty() {
                return Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("invalid_select"))]);
            }
            Json::obj(vec![
                ("action", Json::str("select")),
                ("thought", Json::str(thought)),
                ("id", Json::Int(id)),
                ("value", Json::str(value)),
            ])
        }
        "scroll" => Json::obj(vec![
            ("action", Json::str("scroll")),
            ("thought", Json::str(thought)),
            ("direction", Json::str(obj.get_str("direction").unwrap_or("down").to_ascii_lowercase())),
        ]),
        "back" => Json::obj(vec![("action", Json::str("back")), ("thought", Json::str(thought))]),
        "wait" => Json::obj(vec![
            ("action", Json::str("wait")),
            ("thought", Json::str(thought)),
            ("ms", Json::Int(obj.get_i64("ms").unwrap_or(1500).clamp(300, 4000))),
        ]),
        "extract" | "read" => Json::obj(vec![("action", Json::str("extract")), ("thought", Json::str(thought))]),
        "ask_user" | "pause" => Json::obj(vec![
            ("action", Json::str("ask_user")),
            ("thought", Json::str(thought)),
            ("reason", Json::str(obj.get_str("reason").unwrap_or(if thought.is_empty() { "Perlu konfirmasi pengguna." } else { thought }))),
        ]),
        "done" | "finish" | "complete" => Json::obj(vec![
            ("action", Json::str("done")),
            ("thought", Json::str(thought)),
            ("summary", Json::str(obj.get_str("summary").unwrap_or(if thought.is_empty() { "Tugas selesai." } else { thought }))),
        ]),
        _ => return Json::obj(vec![("ok", Json::Bool(false)), ("error", Json::str("unknown_action"))]),
    };
    Json::obj(vec![("ok", Json::Bool(true)), ("parsed", out)])
}

pub fn dispatch(cmd: &str, req: &Json) -> Option<String> {
    let out = match cmd {
        "validate_quiz_answers" => validate_quiz_answers(req),
        "validate_agent_action" => validate_agent_action(req),
        _ => return None,
    };
    Some(out.stringify())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::json::parse;

    #[test]
    fn validates_100_questions_and_rejects_duplicates_and_bad_indices() {
        let qs: Vec<Json> = (1..=100)
            .map(|i| {
                Json::obj(vec![
                    ("id", Json::Int(i)),
                    ("type", Json::str(if i % 10 == 0 { "text" } else { "radio" })),
                    ("options", Json::Arr(vec![Json::str("A"), Json::str("B")])),
                ])
            })
            .collect();
        let mut answers: Vec<Json> = (1..=100)
            .map(|i| {
                if i % 10 == 0 {
                    Json::obj(vec![("id", Json::Int(i)), ("text", Json::str("ok"))])
                } else if i == 5 {
                    Json::obj(vec![("id", Json::Int(i)), ("choices", Json::Arr(vec![Json::Int(9)]))])
                } else if i == 7 {
                    Json::obj(vec![("id", Json::Int(i)), ("skip", Json::Bool(true))])
                } else {
                    Json::obj(vec![("id", Json::Int(i)), ("choices", Json::Arr(vec![Json::Int(2)]))])
                }
            })
            .collect();
        // Duplicate question 3
        answers.push(Json::obj(vec![("id", Json::Int(3)), ("choices", Json::Arr(vec![Json::Int(1)]))]));
        let req = Json::obj(vec![("questions", Json::Arr(qs)), ("answers", Json::Arr(answers))]);
        let res = validate_quiz_answers(&req);
        assert_eq!(res.get_arr("valid").unwrap().len(), 97);
        assert_eq!(res.get_arr("skipped_ids").unwrap().len(), 1);
        assert_eq!(res.get_arr("rejected").unwrap().len(), 2);
    }

    #[test]
    fn salvages_truncated_raw_output_and_validates_action_safety() {
        let req = parse(r#"{"questions":[{"id":1,"type":"radio","options":["A","B"]},{"id":2,"type":"text","options":[]}],"raw_output":"{\"answers\":[{\"id\":1,\"choices\":[2]},{\"id\":2,\"te"}"#).unwrap();
        let res = validate_quiz_answers(&req);
        assert_eq!(res.get_arr("valid").unwrap().len(), 1);
        assert_eq!(res.get_arr("rejected").unwrap().len(), 1);

        let unsafe_nav = parse(r#"{"raw_output":"{\"action\":\"navigate\",\"url\":\"http://evil.example\"}"}"#).unwrap();
        assert_eq!(validate_agent_action(&unsafe_nav).get_bool("ok"), Some(false));
        let userinfo_nav = parse(r#"{"raw_output":"{\"action\":\"navigate\",\"url\":\"https://user@evil.example\"}"}"#).unwrap();
        assert_eq!(validate_agent_action(&userinfo_nav).get_bool("ok"), Some(false));
        let safe_wait = parse(r#"{"raw_output":"{\"action\":\"wait\",\"ms\":99999}"}"#).unwrap();
        assert_eq!(
            validate_agent_action(&safe_wait).get("parsed").and_then(|p| p.get_i64("ms")),
            Some(4000)
        );
    }
}
