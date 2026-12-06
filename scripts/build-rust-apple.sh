#!/usr/bin/env bash
# Build libpocketzap_ffi static libraries and package a multi-platform
# PocketZapCoreFFI.xcframework (macOS + iOS device + iOS simulator) for the
# Apple apps. Slices are only built for Rust targets that are installed, so the
# script keeps working on a macOS-only toolchain.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# Homebrew installs rustup keg-only, so its cargo/rustc proxies may be missing
# from PATH. Prefer them when no Rust toolchain is already available.
if ! command -v cargo >/dev/null 2>&1 && [ -d /opt/homebrew/opt/rustup/bin ]; then
  export PATH="/opt/homebrew/opt/rustup/bin:$PATH"
fi

CARGO_BIN="${CARGO_BIN:-$(command -v cargo || echo /opt/homebrew/opt/rustup/bin/cargo)}"
RUSTUP_BIN="${RUSTUP_BIN:-$(command -v rustup || echo /opt/homebrew/opt/rustup/bin/rustup)}"

HEADERS="$ROOT_DIR/rust-core/crates/pocketzap-ffi/include"
OUT="$ROOT_DIR/apps/ios/Artifacts/PocketZapCoreFFI.xcframework"
TARGET_DIR="$ROOT_DIR/rust-core/target"

installed_targets="$("$RUSTUP_BIN" target list --installed 2>/dev/null || true)"
slices=()

is_installed() {
  grep -qx "$1" <<<"$installed_targets"
}

build_target() {
  local target="$1" sdk="$2" deployment="$3" sdk_root
  if ! is_installed "$target"; then
    echo "Skipping $target (not installed: rustup target add $target)"
    return 1
  fi
  sdk_root="$(xcrun --sdk "$sdk" --show-sdk-path)"
  echo "Building $target ($sdk)..."
  (cd "$ROOT_DIR/rust-core" && \
    SDKROOT="$sdk_root" \
    IPHONEOS_DEPLOYMENT_TARGET="$deployment" \
    MACOSX_DEPLOYMENT_TARGET="$deployment" \
    "$CARGO_BIN" build --package pocketzap-ffi --release --target "$target")
  return 0
}

add_slice() {
  slices+=(-library "$1" -headers "$HEADERS")
}

# macOS
if build_target aarch64-apple-darwin macosx 14.0; then
  add_slice "$TARGET_DIR/aarch64-apple-darwin/release/libpocketzap_ffi.a"
fi

# iOS device
if build_target aarch64-apple-ios iphoneos 17.0; then
  add_slice "$TARGET_DIR/aarch64-apple-ios/release/libpocketzap_ffi.a"
fi

# iOS simulator (arm64 + optional x86_64, combined into one universal archive
# because Xcode treats them as a single library definition).
sim_libs=()
if build_target aarch64-apple-ios-sim iphonesimulator 17.0; then
  sim_libs+=("$TARGET_DIR/aarch64-apple-ios-sim/release/libpocketzap_ffi.a")
fi
if build_target x86_64-apple-ios iphonesimulator 17.0; then
  sim_libs+=("$TARGET_DIR/x86_64-apple-ios/release/libpocketzap_ffi.a")
fi
if [ ${#sim_libs[@]} -eq 1 ]; then
  add_slice "${sim_libs[0]}"
elif [ ${#sim_libs[@]} -gt 1 ]; then
  UNIVERSAL_DIR="$TARGET_DIR/universal-ios-simulator/release"
  mkdir -p "$UNIVERSAL_DIR"
  echo "Creating universal iOS simulator archive..."
  lipo -create "${sim_libs[@]}" -output "$UNIVERSAL_DIR/libpocketzap_ffi.a"
  add_slice "$UNIVERSAL_DIR/libpocketzap_ffi.a"
fi

if [ ${#slices[@]} -eq 0 ]; then
  echo "Error: no Apple Rust targets are installed." >&2
  echo "Install one or more with:" >&2
  echo "  rustup target add aarch64-apple-darwin aarch64-apple-ios aarch64-apple-ios-sim x86_64-apple-ios" >&2
  exit 1
fi

rm -rf "$OUT"
mkdir -p "$(dirname "$OUT")"
xcodebuild -create-xcframework "${slices[@]}" -output "$OUT"
echo "Built $OUT"
