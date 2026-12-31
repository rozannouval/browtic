//! Per-run reservations. Only opaque question numbers and flags cross the ABI.
//! A rejected answer never frees a slot, including when moving between pages.
use std::collections::{HashMap, HashSet};
use std::sync::{LazyLock, Mutex};

const ANSWERED: i32 = 1;
const MEDIA: i32 = 2;
const CODE: i32 = 4;
const BATCH_SIZE: i32 = 5;
const INVALID: i32 = -1;

#[derive(Default)]
struct Page {
    number: i32,
    batch: i32,
    width: i32,
    seen: HashSet<i32>,
    pending: HashSet<i32>,
    retryable: HashSet<i32>,
}

struct Quiz {
    limit: i32,
    local: bool,
    reserved: i32,
    verified: i32,
    page: Page,
}

impl Quiz {
    fn new(limit: i32, local: bool) -> Self {
        Self { limit, local, reserved: 0, verified: 0, page: Page::default() }
    }

    fn begin(&mut self, number: i32) -> i32 {
        if self.page.number.checked_add(1) != Some(number) || self.limit == self.reserved {
            return INVALID;
        }
        self.page = Page { number, ..Page::default() };
        1
    }

    /// Return 0 for a skipped item, otherwise the one-based batch number.
    fn reserve(&mut self, id: i32, flags: i32) -> i32 {
        let page = &mut self.page;
        if id <= 0 || page.number == 0 || !page.seen.insert(id) {
            return INVALID;
        }
        if flags & ANSWERED != 0 || self.reserved == self.limit { return 0; }
        self.reserved += 1;
        page.pending.insert(id);
        if flags & MEDIA == 0 { page.retryable.insert(id); }
        let isolated = self.local || flags & (MEDIA | CODE) != 0;
        if isolated || page.width == 0 || page.width >= BATCH_SIZE {
            page.batch += 1;
            page.width = 0;
        }
        if !isolated { page.width += 1; }
        page.batch
    }

    fn retry(&mut self, id: i32, declined: bool) -> bool {
        self.page.retryable.remove(&id) && !declined && self.page.pending.contains(&id)
    }

    fn verify(&mut self, id: i32) -> bool {
        if !self.page.pending.remove(&id) { return false; }
        self.verified += 1;
        true
    }
}

static QUIZZES: LazyLock<Mutex<HashMap<i64, Quiz>>> = LazyLock::new(|| Mutex::new(HashMap::new()));

// Keep wire IDs synchronized with QuizPlanner.kt. No raw memory or JVM objects are dereferenced.
#[no_mangle]
pub extern "system" fn Java_id_browtic_mobile_agent_NativePolicy_quiz(
    _env: *mut std::ffi::c_void, _object: *mut std::ffi::c_void,
    handle: i64, op: i32, id: i32, flags: i32,
) -> i32 {
    let Ok(mut runs) = QUIZZES.lock() else { return INVALID };
    if op == 0 && id > 0 && !runs.contains_key(&handle) {
        runs.insert(handle, Quiz::new(id, flags != 0));
        return 1;
    }
    if op == 9 { return i32::from(runs.remove(&handle).is_some()); }
    let Some(q) = runs.get_mut(&handle) else { return INVALID };
    match op {
        1 => q.begin(id),
        2 => q.reserve(id, flags),
        3 => i32::from(q.retry(id, flags != 0)),
        4 => i32::from(q.verify(id)),
        5 => q.reserved,
        6 => q.verified,
        7 => i32::from(q.reserved == q.limit),
        _ => INVALID,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reservations_survive_failed_writes_and_page_local_ids() {
        let mut q = Quiz::new(3, false);
        assert_eq!(q.reserve(1, 0), INVALID);
        assert_eq!(q.begin(1), 1);
        assert_eq!(q.reserve(1, ANSWERED), 0);
        assert_eq!(q.reserve(2, 0), 1);
        assert_eq!(q.reserve(2, 0), INVALID);
        assert_eq!(q.reserve(3, 0), 1);
        assert!(!q.verify(1));
        assert!(q.verify(2));
        assert!(!q.verify(2));
        assert_eq!(q.begin(1), INVALID);
        assert_eq!(q.begin(2), 1);
        assert!(!q.verify(3));
        assert_eq!(q.reserve(2, 0), 1);
        assert!(q.verify(2));
        assert_eq!(q.reserve(3, 0), 0);
        assert_eq!((q.verified, q.reserved), (2, 3));
        assert_eq!(q.begin(3), INVALID);
    }

    #[test]
    fn cloud_groups_text_and_keeps_code_and_images_separate() {
        let mut q = Quiz::new(i32::MAX, false);
        q.begin(1);
        let flags = [0,0,0,0,0,0,CODE,0,MEDIA,0,0];
        let groups: Vec<_> = flags.iter().enumerate().map(|(i,f)|q.reserve(i as i32 + 1,*f)).collect();
        assert_eq!(groups, [1,1,1,1,1,2,3,4,5,6,6]);
        assert!(!q.retry(9,false));
        assert!(!q.retry(8,true));
        assert!(!q.retry(8,false));
        assert!(q.retry(6,false));
        assert!(!q.retry(6,false));
    }

    #[test]
    fn local_isolation_and_independent_runs() {
        let mut a = Quiz::new(2,true);
        let mut b = Quiz::new(1,false);
        a.begin(1);
        b.begin(1);
        assert_eq!(a.reserve(1,0),1);
        assert_eq!(a.reserve(2,0),2);
        assert!(!b.verify(1));
        assert_eq!(b.reserved,0);
    }
}
