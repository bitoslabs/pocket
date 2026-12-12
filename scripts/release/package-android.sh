#!/usr/bin/env bash
# Build a signed Google Play App Bundle (.aab) and a universal test APK.
#
# Store builds hide the Lightning AI-credit top-up flow (Play Payments policy)
# and require a release keystore. Use --direct for GitHub/direct-distribution
# builds that keep the top-up flow and may fall back to debug signing.
#
# Usage:
#   ./scripts/release/package-android.sh [--skip-rust] [--direct]
#       [--output DIR] [--version X.Y.Z] [--version-code N]
#
# Signing (one of):
#   apps/android/keystore.properties  (local, gitignored)
#   ANDROID_KEYSTORE_PATH + ANDROID_KEYSTORE_PASSWORD + ANDROID_KEY_ALIAS + ANDROID_KEY_PASSWORD
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ANDROID_DIR="$ROOT_DIR/apps/android"
OUT_DIR="$ROOT_DIR/dist/android"
VERSION="$(tr -d '[:space:]' < "$ROOT_DIR/VERSION")"
VERSION_CODE=""
SKIP_RUST=0
DIRECT_BUILD=0

log() { printf '\033[1;36m==>\033[0m %s\n' "$1"; }
warn() { printf '\033[1;33mwarning:\033[0m %s\n' "$1" >&2; }
die() { printf '\033[1;31merror:\033[0m %s\n' "$1" >&2; exit 1; }

while [[ $# -gt 0 ]]; do
  case "$1" in
    --skip-rust) SKIP_RUST=1; shift ;;
    --direct) DIRECT_BUILD=1; shift ;;
    --output) OUT_DIR="$2"; shift 2 ;;
    --version) VERSION="$2"; shift 2 ;;
    --version-code) VERSION_CODE="$2"; shift 2 ;;
    -h|--help) sed -n '2,20p' "$0"; exit 0 ;;
    *) die "Unknown argument: $1" ;;
  esac
done

[[ "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "VERSION must be MAJOR.MINOR.PATCH (got '$VERSION')"

if [[ -z "$VERSION_CODE" ]]; then
  IFS='.' read -r V_MAJOR V_MINOR V_PATCH <<< "$VERSION"
  VERSION_CODE=$(( 100000 + V_MAJOR * 10000 + V_MINOR * 100 + V_PATCH ))
fi

STORE_BUILD="true"
REQUIRE_SIGNING=1
if [[ "$DIRECT_BUILD" -eq 1 ]]; then
  STORE_BUILD="false"
  REQUIRE_SIGNING=0
fi

# Prefer the JDK used by the Android build docs when JAVA_HOME is unset.
if [[ -z "${JAVA_HOME:-}" ]]; then
  if [[ -d "/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home" ]]; then
    export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
  elif [[ -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]]; then
    export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  fi
fi
command -v java >/dev/null 2>&1 || [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]] \
  || die "Java 21 is required (set JAVA_HOME)."

if [[ "$SKIP_RUST" -eq 0 ]]; then
  log "Building Android Rust FFI (.so)"
  "$ROOT_DIR/scripts/build-rust-android.sh"
else
  log "Skipping Rust build (--skip-rust)"
fi

JNI_DIR="$ANDROID_DIR/core/rust-bridge/src/main/jniLibs"
for abi in arm64-v8a x86_64; do
  [[ -f "$JNI_DIR/$abi/libpocketzap_ffi.so" ]] \
    || die "Missing $JNI_DIR/$abi/libpocketzap_ffi.so (run without --skip-rust)"
done

# Google Play requires 16 KB page-size compatible native libraries.
NDK_ROOT="${ANDROID_NDK_HOME:-${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}/ndk}"
READELF="$(ls "$NDK_ROOT"/*/toolchains/llvm/prebuilt/darwin-*/bin/llvm-readelf 2>/dev/null | tail -n 1 || true)"
if [[ -z "$READELF" ]]; then
  READELF="$(ls "$NDK_ROOT"/toolchains/llvm/prebuilt/darwin-*/bin/llvm-readelf 2>/dev/null | tail -n 1 || true)"
fi
if [[ -n "$READELF" && -x "$READELF" ]]; then
  for lib in "$JNI_DIR"/arm64-v8a/*.so "$JNI_DIR"/x86_64/*.so; do
    align="$("$READELF" -l "$lib" | awk '/LOAD/ { value=$NF } END { print value }')"
    case "$align" in
      0x4000|0x10000|0x20000|0x40000|0x80000|0x100000) ;;
      *) die "$(basename "$lib") is not 16 KB page aligned (LOAD align $align)" ;;
    esac
  done
  log "Native libraries are 16 KB page aligned"
else
  warn "llvm-readelf not found; skipped the 16 KB page-size check"
fi

if [[ "$REQUIRE_SIGNING" -eq 1 ]]; then
  if [[ -n "${ANDROID_KEYSTORE_PATH:-}" || -f "$ANDROID_DIR/keystore.properties" ]]; then
    log "Release signing configured"
  else
    die "No release keystore. Set ANDROID_KEYSTORE_PATH or create apps/android/keystore.properties (see docs/store-release.md), or pass --direct."
  fi
fi

log "Building AAB + APK (version $VERSION, code $VERSION_CODE, store=$STORE_BUILD)"
(
  cd "$ANDROID_DIR"
  ./gradlew :app:bundleRelease :app:assembleRelease --no-daemon \
    -PversionName="$VERSION" \
    -PversionCode="$VERSION_CODE" \
    -PstoreBuild="$STORE_BUILD" \
    -PrequireSigning="$([[ "$REQUIRE_SIGNING" -eq 1 ]] && echo true || echo false)"
)

AAB_SRC="$ANDROID_DIR/app/build/outputs/bundle/release/app-release.aab"
APK_SRC="$ANDROID_DIR/app/build/outputs/apk/release/app-release.apk"
[[ -f "$AAB_SRC" ]] || die "Missing $AAB_SRC"
[[ -f "$APK_SRC" ]] || die "Missing $APK_SRC"

mkdir -p "$OUT_DIR"
AAB_OUT="$OUT_DIR/PocketZap-${VERSION}-playstore.aab"
APK_OUT="$OUT_DIR/PocketZap-${VERSION}-android.apk"
cp "$AAB_SRC" "$AAB_OUT"
cp "$APK_SRC" "$APK_OUT"

# Hash the artifacts so the Play Console upload can be verified later.
(
  cd "$OUT_DIR"
  shasum -a 256 "$(basename "$AAB_OUT")" "$(basename "$APK_OUT")" > SHA256SUMS.txt
)

log "Artifacts ready:"
ls -lh "$AAB_OUT" "$APK_OUT" "$OUT_DIR/SHA256SUMS.txt"
echo
echo "Next: Play Console -> Testing -> Internal testing -> Upload the .aab,"
echo "then promote to Closed/Open testing and Production. See docs/store-release.md."
