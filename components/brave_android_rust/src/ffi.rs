//! Narrow C ABI for Chromium native callers.
use std::ffi::{CStr, CString};
use std::os::raw::c_char;

use crate::{adblock, has_hidden_characters, unicode_escape};

/// Checks one UTF-8 message for hidden/non-printable characters.
/// Null pointers are treated as empty input.
///
/// # Safety
/// `value` must be null or point to a valid NUL-terminated C string.
#[no_mangle]
pub unsafe extern "C" fn brave_wallet_has_hidden_characters(value: *const c_char) -> bool {
    if value.is_null() {
        return false;
    }
    let Ok(value) = CStr::from_ptr(value).to_str() else {
        return true;
    };
    has_hidden_characters(&[Some(value)])
}

/// Escapes one UTF-8 message for display. Caller owns the returned buffer and
/// must release it with `brave_android_rust_string_free`.
///
/// # Safety
/// `value` must be null or point to a valid NUL-terminated C string.
#[no_mangle]
pub unsafe extern "C" fn brave_wallet_unicode_escape(value: *const c_char) -> *mut c_char {
    if value.is_null() {
        return std::ptr::null_mut();
    }
    let Ok(value) = CStr::from_ptr(value).to_str() else {
        return std::ptr::null_mut();
    };
    CString::new(unicode_escape(value))
        .map(CString::into_raw)
        .unwrap_or(std::ptr::null_mut())
}

/// Releases a string returned by this library.
///
/// # Safety
/// `value` must be null or a pointer returned by `brave_wallet_unicode_escape`, freed once.
#[no_mangle]
pub unsafe extern "C" fn brave_android_rust_string_free(value: *mut c_char) {
    if !value.is_null() {
        drop(CString::from_raw(value));
    }
}

/// JNI: com.rusttv.brave.RustCore.nativeShouldBlock(url, pageUrl)
#[no_mangle]
pub extern "system" fn Java_com_rusttv_brave_RustCore_nativeShouldBlock(
    mut env: jni::JNIEnv,
    _class: jni::objects::JClass,
    url: jni::objects::JString,
    page_url: jni::objects::JString,
) -> jni::sys::jboolean {
    let url: String = env.get_string(&url).map(Into::into).unwrap_or_default();
    let page: String = env
        .get_string(&page_url)
        .map(Into::into)
        .unwrap_or_default();
    adblock::should_block(&url, &page) as jni::sys::jboolean
}

/// JNI: com.rusttv.brave.RustCore.nativeBlockedDomainCount()
#[no_mangle]
pub extern "system" fn Java_com_rusttv_brave_RustCore_nativeBlockedDomainCount(
    _env: jni::JNIEnv,
    _class: jni::objects::JClass,
) -> jni::sys::jint {
    adblock::blocked_domain_count() as jni::sys::jint
}
