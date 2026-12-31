//! Batched ByteArray JNI bridge and C-ABI desktop FFI entrypoint.
//! Vtable indices verified against JDK 17 include/jni.h:
//!   171 = GetArrayLength
//!   176 = NewByteArray
//!   200 = GetByteArrayRegion
//!   208 = SetByteArrayRegion
use std::ffi::c_void;
use std::panic::{catch_unwind, AssertUnwindSafe};

const MAX_BYTES: usize = 2 * 1024 * 1024;
const IDX_GET_ARRAY_LENGTH: usize = 171;
const IDX_NEW_BYTE_ARRAY: usize = 176;
const IDX_GET_BYTE_ARRAY_REGION: usize = 200;
const IDX_SET_BYTE_ARRAY_REGION: usize = 208;

type GetArrayLengthFn = unsafe extern "system" fn(*mut c_void, *mut c_void) -> i32;
type NewByteArrayFn = unsafe extern "system" fn(*mut c_void, i32) -> *mut c_void;
type GetByteArrayRegionFn = unsafe extern "system" fn(*mut c_void, *mut c_void, i32, i32, *mut i8);
type SetByteArrayRegionFn = unsafe extern "system" fn(*mut c_void, *mut c_void, i32, i32, *const i8);

unsafe fn fn_at<T: Copy>(env: *mut c_void, index: usize) -> T {
    let table = *(env as *const *const *const c_void);
    let ptr = *table.add(index);
    std::mem::transmute_copy(&ptr)
}

unsafe fn read_byte_array(env: *mut c_void, arr: *mut c_void) -> Option<Vec<u8>> {
    if env.is_null() || arr.is_null() {
        return None;
    }
    let get_len: GetArrayLengthFn = fn_at(env, IDX_GET_ARRAY_LENGTH);
    let len = get_len(env, arr);
    if len < 0 || len as usize > MAX_BYTES {
        return None;
    }
    let mut buf = vec![0u8; len as usize];
    if len > 0 {
        let get_region: GetByteArrayRegionFn = fn_at(env, IDX_GET_BYTE_ARRAY_REGION);
        get_region(env, arr, 0, len, buf.as_mut_ptr() as *mut i8);
    }
    Some(buf)
}

unsafe fn write_byte_array(env: *mut c_void, bytes: &[u8]) -> *mut c_void {
    if env.is_null() || bytes.len() > MAX_BYTES {
        return std::ptr::null_mut();
    }
    let new_arr: NewByteArrayFn = fn_at(env, IDX_NEW_BYTE_ARRAY);
    let arr = new_arr(env, bytes.len() as i32);
    if arr.is_null() {
        return std::ptr::null_mut();
    }
    if !bytes.is_empty() {
        let set_region: SetByteArrayRegionFn = fn_at(env, IDX_SET_BYTE_ARRAY_REGION);
        set_region(env, arr, 0, bytes.len() as i32, bytes.as_ptr() as *const i8);
    }
    arr
}

#[no_mangle]
pub extern "system" fn Java_id_browtic_mobile_agent_NativePolicy_dispatch(
    env: *mut c_void,
    _class: *mut c_void,
    cmd_arr: *mut c_void,
    payload_arr: *mut c_void,
) -> *mut c_void {
    let result = catch_unwind(AssertUnwindSafe(|| unsafe {
        let (Some(cmd_bytes), Some(payload_bytes)) =
            (read_byte_array(env, cmd_arr), read_byte_array(env, payload_arr))
        else {
            return write_byte_array(env, br#"{"ok":false,"error":"invalid_input"}"#);
        };
        let (Ok(cmd), Ok(payload)) =
            (std::str::from_utf8(&cmd_bytes), std::str::from_utf8(&payload_bytes))
        else {
            return write_byte_array(env, br#"{"ok":false,"error":"invalid_utf8"}"#);
        };
        let out = crate::dispatch_command(cmd, payload);
        write_byte_array(env, out.as_bytes())
    }));
    result.unwrap_or(std::ptr::null_mut())
}

/// C-ABI buffer returned to desktop hosts (Flutter dart:ffi on Windows/Linux/macOS).
#[repr(C)]
pub struct BrowticBytes {
    pub ptr: *mut u8,
    pub len: usize,
    pub cap: usize,
}

#[no_mangle]
pub extern "C" fn browtic_dispatch_json(
    cmd_ptr: *const u8,
    cmd_len: usize,
    payload_ptr: *const u8,
    payload_len: usize,
) -> BrowticBytes {
    let empty = BrowticBytes { ptr: std::ptr::null_mut(), len: 0, cap: 0 };
    if cmd_ptr.is_null() || payload_ptr.is_null() || cmd_len > 1024 || payload_len > MAX_BYTES {
        return empty;
    }
    let result = catch_unwind(AssertUnwindSafe(|| unsafe {
        let cmd_slice = std::slice::from_raw_parts(cmd_ptr, cmd_len);
        let payload_slice = std::slice::from_raw_parts(payload_ptr, payload_len);
        let out = match (std::str::from_utf8(cmd_slice), std::str::from_utf8(payload_slice)) {
            (Ok(cmd), Ok(payload)) => crate::dispatch_command(cmd, payload),
            _ => r#"{"ok":false,"error":"invalid_utf8"}"#.to_string(),
        };
        let mut bytes = out.into_bytes();
        let out_struct = BrowticBytes {
            ptr: bytes.as_mut_ptr(),
            len: bytes.len(),
            cap: bytes.capacity(),
        };
        std::mem::forget(bytes);
        out_struct
    }));
    result.unwrap_or(empty)
}

#[no_mangle]
pub extern "C" fn browtic_free_bytes(buf: BrowticBytes) {
    if !buf.ptr.is_null() && buf.cap > 0 && buf.len <= buf.cap {
        unsafe {
            let _ = Vec::from_raw_parts(buf.ptr, buf.len, buf.cap);
        }
    }
}
