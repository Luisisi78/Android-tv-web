# Brave Android Rust Core

Initial Rust extraction: wallet-signing message validation and display escaping
from Brave Android's `Validations.java`.

The crate exposes tested Rust functions plus a narrow C ABI. `BUILD.gn` uses
Brave's existing `//brave/build/cargo.gni` integration and is added as a native
dependency of Chromium's `libchrome` target. The C++ wrapper is ready for the
generated JNI bridge; Java remains unchanged until that bridge is added and the
existing Android wallet tests pass.
