#!/usr/bin/env bash
# Resolve the next semantic version, git tag, and Android versionCode.
#
# Rules:
#   1. If an explicit version is passed as $1 (e.g. from workflow_dispatch), use it.
#   2. Otherwise read the base X.Y.Z from the repo root VERSION file.
#   3. If tag vX.Y.Z does not exist yet, use X.Y.Z.
#   4. If tag vX.Y.Z already exists, find the highest vX.Y.<patch> tag and bump patch by 1.
#
# Outputs KEY=VALUE lines suitable for eval or $GITHUB_OUTPUT.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
EXPLICIT_VERSION="${1:-}"

strip_v() {
  echo "${1#v}"
}

validate_semver() {
  if [[ ! "$1" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "Error: version '$1' must match MAJOR.MINOR.PATCH (e.g. 1.0.0)" >&2
    exit 1
  fi
}

if [[ -n "$EXPLICIT_VERSION" ]]; then
  VERSION="$(strip_v "$EXPLICIT_VERSION")"
  validate_semver "$VERSION"
else
  if [[ -f "$ROOT_DIR/VERSION" ]]; then
    BASE_VERSION="$(tr -d '[:space:]' < "$ROOT_DIR/VERSION")"
  else
    BASE_VERSION="1.0.0"
  fi
  BASE_VERSION="$(strip_v "$BASE_VERSION")"
  validate_semver "$BASE_VERSION"

  IFS='.' read -r MAJOR MINOR PATCH <<< "$BASE_VERSION"

  # Check existing tags matching vMAJOR.MINOR.*
  EXISTING_TAGS="$(git -C "$ROOT_DIR" tag -l "v${MAJOR}.${MINOR}.*" 2>/dev/null || true)"
  if [[ -z "$EXISTING_TAGS" ]]; then
    VERSION="$BASE_VERSION"
  else
    MAX_PATCH=-1
    while IFS= read -r tag; do
      [[ -z "$tag" ]] && continue
      clean="$(strip_v "$tag")"
      if [[ "$clean" =~ ^${MAJOR}\.${MINOR}\.([0-9]+)$ ]]; then
        p="${BASH_REMATCH[1]}"
        if (( p > MAX_PATCH )); then
          MAX_PATCH=$p
        fi
      fi
    done <<< "$EXISTING_TAGS"

    if (( MAX_PATCH < PATCH )); then
      VERSION="$BASE_VERSION"
    else
      VERSION="${MAJOR}.${MINOR}.$((MAX_PATCH + 1))"
    fi
  fi
fi

IFS='.' read -r V_MAJOR V_MINOR V_PATCH <<< "$VERSION"
# Monotonic Android versionCode / iOS CFBundleVersion. The 100000 base keeps
# new builds above the legacy 1.0.x store builds (1.0.1 -> 10101); VERSION must
# never move backwards. Keep in sync with scripts/sync-version.mjs.
VERSION_CODE=$(( 100000 + V_MAJOR * 10000 + V_MINOR * 100 + V_PATCH ))
if (( VERSION_CODE < 1 )); then
  VERSION_CODE=1
fi

TAG="v${VERSION}"

echo "version=${VERSION}"
echo "tag=${TAG}"
echo "version_code=${VERSION_CODE}"
