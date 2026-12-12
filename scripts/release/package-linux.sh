#!/usr/bin/env bash
# Build and package PocketZap for Linux (.tar.gz and .deb).
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
VERSION="${1:-$(tr -d '[:space:]' < "$ROOT_DIR/VERSION" 2>/dev/null || echo "1.0.0")}"
OUT_DIR="${2:-$ROOT_DIR/dist/linux}"
ARCH="$(uname -m)"

echo "==> Building PocketZap Linux desktop binary (release)..."
POCKETZAP_VERSION="$VERSION" \
  CARGO_TARGET_DIR="$ROOT_DIR/.desktop-target" \
  cargo build --release --manifest-path "$ROOT_DIR/apps/linux/Cargo.toml"

BIN_PATH="$ROOT_DIR/.desktop-target/release/pocketzap-linux"
if [[ ! -f "$BIN_PATH" ]]; then
  echo "Error: missing $BIN_PATH" >&2
  exit 1
fi
strip "$BIN_PATH" 2>/dev/null || true

mkdir -p "$OUT_DIR"

# 1. Portable tar.gz bundle
BUNDLE_NAME="PocketZap-${VERSION}-linux-${ARCH}"
STAGE_DIR="$OUT_DIR/$BUNDLE_NAME"
rm -rf "$STAGE_DIR"
mkdir -p "$STAGE_DIR"

cp "$BIN_PATH" "$STAGE_DIR/pocketzap"
chmod +x "$STAGE_DIR/pocketzap"
if [[ -f "$ROOT_DIR/shared-resources/icons/icon-512.png" ]]; then
  cp "$ROOT_DIR/shared-resources/icons/icon-512.png" "$STAGE_DIR/pocketzap.png"
fi

cat > "$STAGE_DIR/pocketzap.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=PocketZap
Comment=Private journal and Lightning sats tracker on Nostr
Exec=pocketzap
Icon=pocketzap
Terminal=false
Categories=Finance;Utility;
EOF

cat > "$STAGE_DIR/README.txt" <<EOF
PocketZap ${VERSION} (Linux ${ARCH})
=====================================

Run directly:
  ./pocketzap

System requirements:
  - X11 or Wayland display server with OpenGL support
  - ALSA audio libraries (for voice input)
EOF

TAR_PATH="$OUT_DIR/${BUNDLE_NAME}.tar.gz"
rm -f "$TAR_PATH"
tar -C "$OUT_DIR" -czf "$TAR_PATH" "$BUNDLE_NAME"
rm -rf "$STAGE_DIR"

# 2. Debian package (.deb) when dpkg-deb is available
if command -v dpkg-deb >/dev/null 2>&1; then
  DEB_ARCH="amd64"
  if [[ "$ARCH" == "aarch64" ]]; then
    DEB_ARCH="arm64"
  fi
  DEB_ROOT="$OUT_DIR/deb-root"
  rm -rf "$DEB_ROOT"
  mkdir -p \
    "$DEB_ROOT/DEBIAN" \
    "$DEB_ROOT/usr/bin" \
    "$DEB_ROOT/usr/share/applications" \
    "$DEB_ROOT/usr/share/icons/hicolor/512x512/apps"

  cp "$BIN_PATH" "$DEB_ROOT/usr/bin/pocketzap"
  chmod 755 "$DEB_ROOT/usr/bin/pocketzap"

  if [[ -f "$ROOT_DIR/shared-resources/icons/icon-512.png" ]]; then
    cp "$ROOT_DIR/shared-resources/icons/icon-512.png" \
      "$DEB_ROOT/usr/share/icons/hicolor/512x512/apps/pocketzap.png"
  fi

  cat > "$DEB_ROOT/usr/share/applications/pocketzap.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=PocketZap
Comment=Private journal and Lightning sats tracker on Nostr
Exec=/usr/bin/pocketzap
Icon=pocketzap
Terminal=false
Categories=Finance;Utility;
EOF

  cat > "$DEB_ROOT/DEBIAN/control" <<EOF
Package: pocketzap
Version: ${VERSION}
Section: utils
Priority: optional
Architecture: ${DEB_ARCH}
Maintainer: BitOS Labs <ops@bitos.space>
Description: PocketZap - Private journal and Lightning sats tracker on Nostr
 Local-first multi-platform journal and Lightning sats ledger powered by Rust and Nostr.
EOF

  DEB_PATH="$OUT_DIR/PocketZap-${VERSION}-linux-${DEB_ARCH}.deb"
  rm -f "$DEB_PATH"
  dpkg-deb --build --root-owner-group "$DEB_ROOT" "$DEB_PATH"
  rm -rf "$DEB_ROOT"
fi

echo "==> Linux artifacts ready:"
ls -lh "$OUT_DIR"
