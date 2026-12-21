//! Wallet-signing message validation API.
//! Kept as a module so future Android JNI bindings can call the same tested logic.

pub use crate::{has_hidden_characters, unicode_escape};
