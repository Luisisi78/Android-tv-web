# Migration status

| Area | Status | Notes |
|---|---|---|
| Adblock engine | Already Rust | Supplied `adblock-rust` is Rust-native. |
| Wallet signing-message validation | Migrated in source | Rust implementation, C ABI, C++ wrapper, JNI Zero Java adapter. Needs full Android test run. |
| Browser UI / Activities / lifecycle | Kotlin/Java retained | Android framework integration remains native. |
| Chromium/Blink/V8 | Not rewritten | Large upstream engine; no safe mechanical Rust port. |
| Wallet transaction flows / key storage | Not migrated | Security-critical code requires domain-specific audit and tests. |
| Rewards / Sync / Leo / VPN | Not in supplied source archives | Cannot claim migration without those source trees. |
| Full APK | Not built in preparation environment | Use the included self-hosted GitHub Actions workflow. |

No source was removed. The original Java validation behavior is covered by Rust unit
cases ported from the supplied Android tests; Android integration still needs CI proof.
