#!/usr/bin/env python3
"""Apply this migration bundle to a complete Brave Core + Chromium checkout."""
from __future__ import annotations
import argparse
import shutil
from pathlib import Path


def copy_tree(src: Path, dst: Path) -> None:
    if not src.is_dir():
        raise SystemExit(f"Required migration directory missing: {src}")
    shutil.copytree(src, dst, dirs_exist_ok=True)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--bundle", type=Path, required=True)
    parser.add_argument("--brave-core", type=Path, required=True)
    parser.add_argument("--chromium", type=Path, required=True)
    args = parser.parse_args()

    bundle = args.bundle.resolve()
    brave = args.brave_core.resolve()
    chromium = args.chromium.resolve()
    if not (brave / "android" / "brave_java_sources.gni").is_file():
        raise SystemExit(f"Not a Brave Core checkout: {brave}")
    build_gn = chromium / "chrome/android/BUILD.gn"
    if not build_gn.is_file():
        raise SystemExit(f"Not a Chromium source checkout: {chromium}")

    copy_tree(bundle / "components/brave_android_rust", brave / "components/brave_android_rust")
    validations_src = bundle / "android/java/org/chromium/chrome/browser/crypto_wallet/util/Validations.java"
    validations_dst = brave / "android/java/org/chromium/chrome/browser/crypto_wallet/util/Validations.java"
    if not validations_src.is_file() or not validations_dst.is_file():
        raise SystemExit("Expected Validations.java in both bundle and Brave Core")
    shutil.copy2(validations_src, validations_dst)

    text = build_gn.read_text()
    dep = '    deps += [ "//brave/components/brave_android_rust:brave_android_rust_core" ]'
    if dep not in text:
        needle = '''    if (defined(invoker.deps)) {
      deps += invoker.deps
    }

    java_targets = [ "//chrome/android:chrome_public_apk" ]'''
        if needle not in text:
            raise SystemExit("Could not locate libchrome_impl dependency insertion point; refusing a fuzzy BUILD.gn edit")
        text = text.replace(needle, '''    if (defined(invoker.deps)) {
      deps += invoker.deps
    }

    # Brave Android Rust utility core (linked into libchrome).
'''+dep+'''

    java_targets = [ "//chrome/android:chrome_public_apk" ]''', 1)
        build_gn.write_text(text)

    print("Applied Rust wallet validation migration to Brave Core and Chromium.")

if __name__ == "__main__":
    main()
