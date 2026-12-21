#!/usr/bin/env bash
# Compila APKs sin Gradle: Rust (.so) + javac/d8/aapt2/zipalign/apksigner.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
: "${ANDROID_HOME:?ANDROID_HOME requerido}"
NDK="${ANDROID_NDK_HOME:-$(ls -d "$ANDROID_HOME"/ndk/* 2>/dev/null | sort -V | tail -1)}"
BT="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
PLATFORM="$ANDROID_HOME/platforms/android-34"
[ -f "$PLATFORM/android.jar" ] || PLATFORM="$(ls -d "$ANDROID_HOME"/platforms/android-3[0-9] | sort -V | tail -1)"
API=26
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
export PATH="$HOME/.cargo/bin:$PATH"

rustup target add armv7-linux-androideabi aarch64-linux-android >/dev/null
build_rust() {
  local target="$1" clang="$2"
  export "CC_${target//-/_}=$TOOLCHAIN/$clang"
  export "CARGO_TARGET_$(echo "$target" | tr 'a-z-' 'A-Z_')_LINKER=$TOOLCHAIN/$clang"
  cargo build --release -p brave-android-rust-core --target "$target"
}
build_rust armv7-linux-androideabi "armv7a-linux-androideabi${API}-clang"
build_rust aarch64-linux-android "aarch64-linux-android${API}-clang"

rm -rf build-apk && mkdir -p build-apk/classes build-apk/dex build-apk/res \
  build-apk/staging/lib/armeabi-v7a build-apk/staging/lib/arm64-v8a dist
cp target/armv7-linux-androideabi/release/libbrave_android_rust_core.so build-apk/staging/lib/armeabi-v7a/
cp target/aarch64-linux-android/release/libbrave_android_rust_core.so build-apk/staging/lib/arm64-v8a/

# Icono PNG generado (sin binarios en el repo)
python3 - <<'PY'
import struct, zlib, pathlib
w=h=192
raw=b"".join(b"\x00"+bytes([251,84,43,255])*w for _ in range(h))
def chunk(t,d): return struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d)&0xffffffff)
png=b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",w,h,8,6,0,0,0))+chunk(b"IDAT",zlib.compress(raw))+chunk(b"IEND",b"")
p=pathlib.Path("build-apk/res/drawable"); p.mkdir(parents=True,exist_ok=True)
(p/"ic_launcher.png").write_bytes(png)
PY
cp -r app/src/main/res/* build-apk/res/

"$BT/aapt2" compile --dir build-apk/res -o build-apk/res.zip
"$BT/aapt2" link -o build-apk/base.apk -I "$PLATFORM/android.jar" \
  --manifest app/src/main/AndroidManifest.xml build-apk/res.zip \
  --min-sdk-version 26 --target-sdk-version 34 --version-code 3 --version-name 1.2

find app/src/main/java -name '*.java' > build-apk/sources.txt
javac -source 8 -target 8 -cp "$PLATFORM/android.jar" -d build-apk/classes @build-apk/sources.txt
"$BT/d8" --min-api 26 --lib "$PLATFORM/android.jar" --output build-apk/dex \
  $(find build-apk/classes -name '*.class')

keytool -genkeypair -keystore build-apk/debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1

package() {
  local name="$1"; shift
  rm -rf build-apk/pkg && mkdir -p build-apk/pkg
  cp build-apk/base.apk build-apk/pkg/app.apk
  cp build-apk/dex/classes.dex build-apk/pkg/
  (cd build-apk/pkg && zip -q app.apk classes.dex)
  for abi in "$@"; do
    mkdir -p "build-apk/pkg/lib/$abi"
    cp "build-apk/staging/lib/$abi/libbrave_android_rust_core.so" "build-apk/pkg/lib/$abi/"
    (cd build-apk/pkg && zip -q -0 app.apk "lib/$abi/libbrave_android_rust_core.so")
  done
  "$BT/zipalign" -f -p 4 build-apk/pkg/app.apk "build-apk/${name}-aligned.apk"
  "$BT/apksigner" sign --ks build-apk/debug.keystore --ks-pass pass:android \
    --key-pass pass:android --out "dist/${name}.apk" "build-apk/${name}-aligned.apk"
  "$BT/apksigner" verify "dist/${name}.apk"
  ls -lh "dist/${name}.apk"
}
package BraveRust-armeabi-v7a armeabi-v7a
package BraveRust-arm64-v8a arm64-v8a
package BraveRust-universal armeabi-v7a arm64-v8a
