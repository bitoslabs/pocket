#!/usr/bin/env bash
# Generate SHA256SUMS.txt for all release artifacts in a directory.
set -euo pipefail

ARTIFACTS_DIR="${1:-dist}"
if [[ ! -d "$ARTIFACTS_DIR" ]]; then
  echo "Error: directory not found: $ARTIFACTS_DIR" >&2
  exit 1
fi

cd "$ARTIFACTS_DIR"
rm -f SHA256SUMS.txt

if command -v sha256sum >/dev/null 2>&1; then
  HASH_CMD=(sha256sum)
elif command -v shasum >/dev/null 2>&1; then
  HASH_CMD=(shasum -a 256)
else
  echo "Error: neither sha256sum nor shasum found" >&2
  exit 1
fi

shopt -s nullglob
files=()
for f in *; do
  [[ -f "$f" && "$f" != "SHA256SUMS.txt" ]] && files+=("$f")
done
shopt -u nullglob

if [[ ${#files[@]} -eq 0 ]]; then
  echo "Error: no files found in $ARTIFACTS_DIR" >&2
  exit 1
fi

"${HASH_CMD[@]}" "${files[@]}" > SHA256SUMS.txt
cat SHA256SUMS.txt
