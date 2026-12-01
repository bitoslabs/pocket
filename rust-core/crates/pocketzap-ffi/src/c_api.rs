//! Thin C-ABI boundary for Swift (iOS/macOS), Kotlin/JNI (Android), C/C++/C# (Windows), and C/GTK (Linux).

use std::ffi::{CStr, CString};
use std::os::raw::c_char;

use crate::{CoreConfig, PocketZapCore};

fn into_c_string(s: String) -> *mut c_char {
    CString::new(s)
        .unwrap_or_else(|_| CString::new("{\"error\":\"nul byte in response\"}").unwrap())
        .into_raw()
}

fn c_str_to_str<'a>(ptr: *const c_char) -> Result<&'a str, String> {
    if ptr.is_null() {
        return Err("null string pointer".into());
    }
    unsafe { CStr::from_ptr(ptr) }
        .to_str()
        .map_err(|e| format!("invalid utf-8: {e}"))
}

#[no_mangle]
pub extern "C" fn pocketzap_core_new(config_json: *const c_char) -> *mut PocketZapCore {
    let config = if config_json.is_null() {
        CoreConfig::default()
    } else {
        match c_str_to_str(config_json)
            .and_then(|s| serde_json::from_str::<CoreConfig>(s).map_err(|e| e.to_string()))
        {
            Ok(cfg) => cfg,
            Err(_) => return std::ptr::null_mut(),
        }
    };
    match PocketZapCore::try_new(config) {
        Ok(core) => Box::into_raw(Box::new(core)),
        Err(_) => std::ptr::null_mut(),
    }
}

/// # Safety
/// `handle` must be a valid pointer returned by `pocketzap_core_new` or null.
#[no_mangle]
pub unsafe extern "C" fn pocketzap_core_free(handle: *mut PocketZapCore) {
    if !handle.is_null() {
        drop(Box::from_raw(handle));
    }
}

/// # Safety
/// `ptr` must be a valid pointer returned by a `pocketzap_*` function or null.
#[no_mangle]
pub unsafe extern "C" fn pocketzap_string_free(ptr: *mut c_char) {
    if !ptr.is_null() {
        drop(CString::from_raw(ptr));
    }
}

/// # Safety
/// `handle` must be a valid pointer returned by `pocketzap_core_new` or null.
#[no_mangle]
pub unsafe extern "C" fn pocketzap_dashboard_snapshot(
    handle: *const PocketZapCore,
    period_start_ms: i64,
    period_end_ms: i64,
) -> *mut c_char {
    if handle.is_null() {
        return into_c_string("{\"error\":\"null core handle\"}".into());
    }
    let core = &*handle;
    match core.dashboard_snapshot(period_start_ms, period_end_ms) {
        Ok(snap) => into_c_string(serde_json::to_string(&snap).unwrap_or_default()),
        Err(err) => into_c_string(format!(
            "{{\"error\":{}}}",
            serde_json::to_string(&err.to_string()).unwrap_or_else(|_| "\"unknown\"".into())
        )),
    }
}

/// Single stable JSON dispatcher for every PocketZap feature.
///
/// Request:  `{"method":"transactions.upsert","params":{...}}`
/// Response: `{"ok":true,"data":...}` or `{"ok":false,"error":"..."}`.
/// The returned string is owned by the caller and must be released with
/// `pocketzap_string_free`.
///
/// # Safety
/// `handle` must be a valid pointer returned by `pocketzap_core_new` or null;
/// `request_json` must be a valid NUL-terminated UTF-8 string or null.
#[no_mangle]
pub unsafe extern "C" fn pocketzap_invoke(
    handle: *const PocketZapCore,
    request_json: *const c_char,
) -> *mut c_char {
    if handle.is_null() {
        return into_c_string("{\"ok\":false,\"error\":\"null core handle\"}".into());
    }
    let request = match c_str_to_str(request_json) {
        Ok(value) => value,
        Err(err) => {
            return into_c_string(format!(
                "{{\"ok\":false,\"error\":{}}}",
                serde_json::to_string(&err).unwrap_or_else(|_| "\"invalid request\"".into())
            ))
        }
    };
    let core = &*handle;
    into_c_string(core.invoke_json(request))
}

/// Returns the ABI version so native bridges can assert compatibility.
#[no_mangle]
pub extern "C" fn pocketzap_abi_version() -> u32 {
    2
}
