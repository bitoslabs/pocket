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
cargo ndk -t arm64-v8a -t x86_64 -o "$JNI_OUT" build --package pocketzap-ffi --release
echo "Built Android JNI libraries into $JNI_OUT"
