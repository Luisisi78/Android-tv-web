//! Rust implementation of selected Brave Android utility logic.
//!
//! String handling intentionally follows Java UTF-16 code-unit semantics so wallet
//! message previews remain byte-for-byte compatible with the existing Android UI.

pub mod adblock;
pub mod wallet_validation;

/// True when any non-empty input contains a non-printable ASCII or non-ASCII
/// UTF-16 code unit, matching the existing Java `Validations` behavior.
pub fn has_hidden_characters(values: &[Option<&str>]) -> bool {
    values.iter().flatten().any(|value| {
        value
            .encode_utf16()
            .any(|unit| !(0x20..0x7f).contains(&unit))
    })
}

/// Display-only escaping compatible with Brave's existing Android wallet preview.
/// Non-ASCII characters are escaped as UTF-16 code units, including surrogate pairs.
pub fn unicode_escape(value: &str) -> String {
    let mut out = String::with_capacity(value.len());
    for unit in value.encode_utf16() {
        match unit {
            0x005c => out.push_str(r"\\"),
            0x0000 => out.push_str(r"\0"),
            0x000a => out.push_str("\\n\n"),
            0x000d => out.push_str("\\r\n"),
            0x000b => out.push_str("\\v\n"),
            0x000c => out.push_str("\\f\n"),
            c if !(0x20..0x7f).contains(&c) => {
                use std::fmt::Write;
                let _ = write!(out, r"\u{c:04x}");
            }
            c => out.push(char::from_u32(c as u32).expect("non-surrogate ASCII code unit")),
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn hidden_character_detection_matches_android_contract() {
        assert!(has_hidden_characters(&[Some("Sign into \u{202e} EVIL")]));
        assert!(has_hidden_characters(&[Some("a\0b")]));
        assert!(has_hidden_characters(&[Some("a\nb")]));
        assert!(has_hidden_characters(&[Some("a\rb")]));
        assert!(has_hidden_characters(&[Some("a\u{000b}b")]));
        assert!(has_hidden_characters(&[Some("a\u{000c}b")]));
        assert!(has_hidden_characters(&[Some("a\tb")]));
        assert!(has_hidden_characters(&[Some("a\u{001b}b")]));
        assert!(has_hidden_characters(&[Some("a\u{007f}b")]));
        assert!(has_hidden_characters(&[
            Some("domain"),
            None,
            Some("message\n")
        ]));
        assert!(!has_hidden_characters(&[Some("Sign into LIVE")]));
        assert!(!has_hidden_characters(&[Some(r"Hello\0world")]));
        assert!(!has_hidden_characters(&[None, Some("")]));
    }

    #[test]
    fn unicode_escape_matches_existing_android_tests() {
        assert_eq!(
            unicode_escape("Sign into \u{202e} EVIL"),
            r"Sign into \u202e EVIL"
        );
        assert_eq!(unicode_escape("hello\0world"), r"hello\0world");
        assert_eq!(unicode_escape("hello\nworld"), "hello\\n\nworld");
        assert_eq!(unicode_escape("hello\rworld"), "hello\\r\nworld");
        assert_eq!(unicode_escape("hello\u{000b}world"), "hello\\v\nworld");
        assert_eq!(unicode_escape("hello\u{000c}world"), "hello\\f\nworld");
        assert_eq!(unicode_escape("hello\tworld"), r"hello\u0009world");
        assert_eq!(unicode_escape("hello\u{007f}world"), r"hello\u007fworld");
        assert_eq!(unicode_escape(r"hello\0world"), r"hello\\0world");
    }

    #[test]
    fn supplementary_unicode_is_escaped_as_utf16_pair() {
        assert_eq!(unicode_escape("😀"), r"\ud83d\ude00");
    }
}

pub mod ffi;
