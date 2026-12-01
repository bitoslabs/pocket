#!/usr/bin/env bash
# Build libpocketzap_ffi.a and package PocketZapCoreFFI.xcframework for macOS/iOS.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CARGO_BIN="${CARGO_BIN:-$(command -v cargo || echo /opt/homebrew/opt/rustup/bin/cargo)}"

cd "$ROOT_DIR/rust-core"
"$CARGO_BIN" build --package pocketzap-ffi --release

OUT="$ROOT_DIR/apps/ios/Artifacts/PocketZapCoreFFI.xcframework"
rm -rf "$OUT"
mkdir -p "$(dirname "$OUT")"

xcodebuild -create-xcframework \
  -library "$ROOT_DIR/rust-core/target/release/libpocketzap_ffi.a" \
  -headers "$ROOT_DIR/rust-core/crates/pocketzap-ffi/include" \
  -output "$OUT"

echo "Built $OUT"
