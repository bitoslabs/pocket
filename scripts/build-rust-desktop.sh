#!/usr/bin/env bash
# Build native desktop cdylib (libpocketzap_ffi.{dylib,so,dll}) for macOS, Linux, or Windows.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CARGO_BIN="${CARGO_BIN:-$(command -v cargo || echo /opt/homebrew/opt/rustup/bin/cargo)}"

cd "$ROOT_DIR/rust-core"
"$CARGO_BIN" build --package pocketzap-ffi --release
echo "Built native desktop library under $ROOT_DIR/rust-core/target/release/"
