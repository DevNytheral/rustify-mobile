#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
NDK_DIR="${ANDROID_NDK_HOME:-/opt/android-sdk/ndk/28.2.13676358}"
NDK_BIN="$NDK_DIR/toolchains/llvm/prebuilt/linux-x86_64/bin"
JNI_OUT="$REPO_ROOT/android/app/src/main/jniLibs"

if [ ! -d "$NDK_BIN" ]; then
    echo "NDK bin directory not found: $NDK_BIN" >&2
    exit 1
fi

mkdir -p "$JNI_OUT/arm64-v8a" "$JNI_OUT/armeabi-v7a"

echo "=== Building librustify_android.so for arm64-v8a (aarch64-linux-android) ==="
env \
    CC_aarch64_linux_android="$NDK_BIN/aarch64-linux-android27-clang" \
    CXX_aarch64_linux_android="$NDK_BIN/aarch64-linux-android27-clang++" \
    AR_aarch64_linux_android="$NDK_BIN/llvm-ar" \
    RANLIB_aarch64_linux_android="$NDK_BIN/llvm-ranlib" \
    CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$NDK_BIN/aarch64-linux-android27-clang" \
    CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384" \
    cargo build --release --manifest-path "$REPO_ROOT/Cargo.toml" -p rustify-android --target aarch64-linux-android

"$NDK_BIN/llvm-strip" --strip-unneeded \
    -o "$JNI_OUT/arm64-v8a/librustify_android.so" \
    "$REPO_ROOT/target/aarch64-linux-android/release/librustify_android.so"

echo "=== Building librustify_android.so for armeabi-v7a (armv7-linux-androideabi) ==="
env \
    CC_armv7_linux_androideabi="$NDK_BIN/armv7a-linux-androideabi27-clang" \
    CXX_armv7_linux_androideabi="$NDK_BIN/armv7a-linux-androideabi27-clang++" \
    AR_armv7_linux_androideabi="$NDK_BIN/llvm-ar" \
    RANLIB_armv7_linux_androideabi="$NDK_BIN/llvm-ranlib" \
    CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$NDK_BIN/armv7a-linux-androideabi27-clang" \
    cargo build --release --manifest-path "$REPO_ROOT/Cargo.toml" -p rustify-android --target armv7-linux-androideabi

"$NDK_BIN/llvm-strip" --strip-unneeded \
    -o "$JNI_OUT/armeabi-v7a/librustify_android.so" \
    "$REPO_ROOT/target/armv7-linux-androideabi/release/librustify_android.so"

echo "=== Built libraries ==="
ls -lh "$JNI_OUT/arm64-v8a/librustify_android.so" "$JNI_OUT/armeabi-v7a/librustify_android.so"
