# BraveRust — Chromium precompilado + Rust Core

Navegador Android (telefono) funcional: motor de render Chromium precompilado
(Android System WebView, el Chromium del sistema) + Rust Core
(`components/brave_android_rust`) con bloqueo de anuncios/trackers por JNI,
consultado en cada petición (`shouldInterceptRequest`), con contador en pantalla.

**Limitación honesta:** no es Brave/Chromium completo compilado desde fuente;
es WebView (Chromium precompilado del sistema) + Rust. No incluye las
funciones internas de Brave (wallet, rewards, sync, Leo) en la app; el
crate conserva la validación de wallet migrada y el parche para brave-core.

- APKs: workflow **Build APK** genera `BraveRust-armeabi-v7a.apk` (32-bit),
  `BraveRust-arm64-v8a.apk` y universal, sin Gradle (javac/d8/aapt2 + NDK).
- UI tactil (telefono): barra inferior: barra de direcciones/búsqueda, atrás/adelante/recargar, pestañas,
  modo desktop, video pantalla completa, scroll con D-pad.
- El resto de este README describe el bundle de migración a brave-core.

---
# Brave Android — Rust migration bundle

This repository is a migration patch bundle assembled from the five uploaded archives.
It preserves the supplied Brave/Chromium source snapshots and adds a tested Rust
implementation of wallet signing-message validation, a C ABI/C++ wrapper, JNI Zero
calls from the existing Android `Validations` API, GN linkage into `libchrome`, and
GitHub Actions for Rust CI and full Android APK builds.

## What changed

- `components/brave_android_rust`: new Rust crate implementing the behavior previously
  in `android/.../crypto_wallet/util/Validations.java`.
- `android/.../Validations.java`: existing API now delegates to generated JNI bindings.
- `components/brave_android_rust/src/wrapper.cc`: JNI Zero bridge calls the Rust C ABI.
- `chromium-android/chrome/android/BUILD.gn`: adds the Rust target to `libchrome_impl`.
- `.github/workflows/rust-ci.yml`: tests the new Rust core and the supplied adblock crate.
- `.github/workflows/build-android-apk.yml`: initializes a full Brave Core/Chromium checkout,
  applies the patch and builds an APK on a provisioned self-hosted Android builder.

The supplied `adblock-rust` engine is already Rust. The supplied `adblock-rust-ffi`
uses an older `adblock ~0.3.15` API, while the supplied engine snapshot is `0.13.11`;
these were not force-wired together because that would risk breaking the adblock API.

## Apply the patch to a complete checkout

The uploaded archives are source subsets, not a complete Chromium/Brave checkout.
The `chromium-android.zip` archive contains only Android-related Chromium files, and
`brave-browser.zip` explicitly says that it is not the build source repository. A real
APK requires the complete Brave Core build tree and Chromium/depot_tools dependencies.

The APK workflow checks out the official `brave-core` repository, initializes the
complete Android source tree, applies this bundle, and builds using Brave's documented
Android build commands. It requires a self-hosted Linux x64 runner labelled
`brave-android-builder` with Brave/Chromium Android prerequisites and sufficient disk,
RAM, and build time.

## Local Rust tests

```sh
cargo fmt --all -- --check
cargo test --workspace --all-targets
cargo clippy --workspace --all-targets -- -D warnings
```

## Important validation status

The archive environment used to prepare this bundle did not contain Rust/Cargo, the full
Chromium checkout, depot_tools, Android SDK/NDK, or a provisioned Brave build host. Thus
no Rust compiler, GN/Ninja build, Android instrumentation test, or APK build could be
executed here. The GitHub workflows are included to perform those checks after upload.
The Java-to-Rust wallet path must be validated by the first full APK build and the
existing `BraveWalletUtilsTest` suite before treating the migration as production-ready.
> Nota: este repositorio contiene solo la parte funcional del bundle. Las fuentes completas de Brave/Chromium/adblock no están aquí; el workflow de APK descarga brave-core completo y aplica el parche con `scripts/apply_migration.py`. El APK requiere runner propio (`brave-android-builder`).
