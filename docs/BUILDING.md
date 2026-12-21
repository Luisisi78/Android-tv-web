# Building the APK

The uploaded archives are not a complete Brave build checkout. Brave's own build
instructions require `brave-core` under `src/brave`; `pnpm run init` then fetches
Chromium and its dependencies. The APK workflow follows that model.

1. Push this bundle to a GitHub repository.
2. Provision a Linux x64 self-hosted runner with Brave/Chromium Android build
   prerequisites, Android SDK/NDK, depot_tools dependencies, and substantial
   free disk/RAM. Add labels `self-hosted`, `linux`, `x64`, `brave-android-builder`.
3. In Actions, run **Build Brave Android APK**.
4. Select the `brave_core_ref` matching the version/branch of the supplied source
   archives. `master` is only a default and may not match this older snapshot.
5. Choose architecture and Debug/Release. Download the APK from the workflow artifact.

The workflow's upstream initialization and build commands follow Brave's published
Android instructions. The full source sync can take a long time and download many
gigabytes. The GitHub-hosted `ubuntu-latest` runner is intentionally not used because
its disk and runtime limits are unsuitable for a complete Chromium Android build.

Before distributing the APK, run the wallet instrumentation tests, especially the
`BraveWalletUtilsTest` cases for `Validations`, and review the build logs for JNI Zero
registration and Rust linkage errors.
