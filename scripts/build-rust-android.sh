#!/usr/bin/env bash
# Cross-compile pocketzap-ffi shared libraries (.so) for Android ABIs using cargo-ndk.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JNI_OUT="$ROOT_DIR/apps/android/core/rust-bridge/src/main/jniLibs"

if ! command -v cargo-ndk >/dev/null 2>&1; then
  echo "Error: cargo-ndk not found. Install with: cargo install cargo-ndk"
  exit 1
fi

mkdir -p "$JNI_OUT"
cd "$ROOT_DIR/rust-core"
# Google Play requires 16 KB page-size compatible native libraries for apps
# targeting Android 15+. Keep the linker flag explicit so the requirement does
# not depend on the installed NDK default.
export RUSTFLAGS="${RUSTFLAGS:-} -C link-arg=-Wl,-z,max-page-size=16384"
cargo ndk -t arm64-v8a -t x86_64 -o "$JNI_OUT" build --package pocketzap-ffi --release
echo "Built Android JNI libraries into $JNI_OUT"
