#!/usr/bin/env bash
# Build and package PocketZap for macOS (.app, .dmg, .zip).
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
VERSION="${1:-$(tr -d '[:space:]' < "$ROOT_DIR/VERSION" 2>/dev/null || echo "1.0.0")}"
BUILD_NUMBER="${2:-1}"
OUT_DIR="${3:-$ROOT_DIR/dist/macos}"
ARCH="$(uname -m)"
if [[ "$ARCH" == "arm64" ]]; then
  ARCH_LABEL="arm64"
else
  ARCH_LABEL="$ARCH"
fi

if ! command -v cargo >/dev/null 2>&1 && [ -d /opt/homebrew/opt/rustup/bin ]; then
  export PATH="/opt/homebrew/opt/rustup/bin:$PATH"
fi

echo "==> Building Rust core cdylib (release)..."
"$ROOT_DIR/scripts/build-rust-desktop.sh"
DYLIB_PATH="$ROOT_DIR/rust-core/target/release/libpocketzap_ffi.dylib"
if [[ ! -f "$DYLIB_PATH" ]]; then
  echo "Error: missing $DYLIB_PATH" >&2
  exit 1
fi

echo "==> Building PocketZapMacOS (SwiftPM release)..."
(cd "$ROOT_DIR/apps/macos" && swift build -c release)

BIN_DIR="$(cd "$ROOT_DIR/apps/macos" && swift build -c release --show-bin-path)"
EXECUTABLE="$BIN_DIR/PocketZapMacOS"
if [[ ! -f "$EXECUTABLE" ]]; then
  echo "Error: missing $EXECUTABLE" >&2
  exit 1
fi

APP_NAME="PocketZap.app"
STAGE_DIR="$OUT_DIR/stage"
APP_BUNDLE="$STAGE_DIR/$APP_NAME"
rm -rf "$STAGE_DIR"
mkdir -p \
  "$APP_BUNDLE/Contents/MacOS" \
  "$APP_BUNDLE/Contents/Frameworks" \
  "$APP_BUNDLE/Contents/Resources"

cp "$EXECUTABLE" "$APP_BUNDLE/Contents/MacOS/PocketZapMacOS"
chmod +x "$APP_BUNDLE/Contents/MacOS/PocketZapMacOS"

cp "$DYLIB_PATH" "$APP_BUNDLE/Contents/Frameworks/libpocketzap_ffi.dylib"

# Copy SwiftPM resource bundles (required for Bundle.module)
shopt -s nullglob
for bundle in "$BIN_DIR"/*.bundle; do
  cp -R "$bundle" "$APP_BUNDLE/Contents/Resources/"
done
shopt -u nullglob

# Copy app icon into Contents/Resources for Finder/Dock
ICON_SRC="$ROOT_DIR/apps/macos/Sources/PocketZapMacOS/Resources/AppIcon.icns"
if [[ -f "$ICON_SRC" ]]; then
  cp "$ICON_SRC" "$APP_BUNDLE/Contents/Resources/AppIcon.icns"
fi

# Generate Info.plist with version and icon metadata
cp "$ROOT_DIR/apps/macos/Info.plist" "$APP_BUNDLE/Contents/Info.plist"
/usr/libexec/PlistBuddy -c "Set :CFBundleShortVersionString ${VERSION}" "$APP_BUNDLE/Contents/Info.plist"
/usr/libexec/PlistBuddy -c "Set :CFBundleVersion ${BUILD_NUMBER}" "$APP_BUNDLE/Contents/Info.plist"
/usr/libexec/PlistBuddy -c "Add :CFBundleIconFile string AppIcon" "$APP_BUNDLE/Contents/Info.plist" 2>/dev/null \
  || /usr/libexec/PlistBuddy -c "Set :CFBundleIconFile AppIcon" "$APP_BUNDLE/Contents/Info.plist"

# Codesign (Developer ID if APPLE_SIGNING_IDENTITY is set, otherwise ad-hoc)
SIGN_IDENTITY="${APPLE_SIGNING_IDENTITY:--}"
echo "==> Signing $APP_NAME with identity: $SIGN_IDENTITY"
if [[ "$SIGN_IDENTITY" == "-" ]]; then
  codesign --force --deep --sign - "$APP_BUNDLE"
else
  codesign --force --deep --options runtime --timestamp --sign "$SIGN_IDENTITY" "$APP_BUNDLE"
fi

mkdir -p "$OUT_DIR"
ZIP_PATH="$OUT_DIR/PocketZap-${VERSION}-macos-${ARCH_LABEL}.zip"
DMG_PATH="$OUT_DIR/PocketZap-${VERSION}-macos-${ARCH_LABEL}.dmg"
rm -f "$ZIP_PATH" "$DMG_PATH"

echo "==> Creating ZIP archive: $ZIP_PATH"
ditto -c -k --sequesterRsrc --keepParent "$APP_BUNDLE" "$ZIP_PATH"

echo "==> Creating DMG image: $DMG_PATH"
DMG_STAGE="$OUT_DIR/dmg-root"
rm -rf "$DMG_STAGE"
mkdir -p "$DMG_STAGE"
cp -R "$APP_BUNDLE" "$DMG_STAGE/"
ln -s /Applications "$DMG_STAGE/Applications"
hdiutil create \
  -volname "PocketZap ${VERSION}" \
  -srcfolder "$DMG_STAGE" \
  -ov \
  -format UDZO \
  "$DMG_PATH"

rm -rf "$DMG_STAGE" "$STAGE_DIR"
echo "==> macOS artifacts ready:"
ls -lh "$ZIP_PATH" "$DMG_PATH"
