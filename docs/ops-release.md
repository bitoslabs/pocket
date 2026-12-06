# PocketZap Ops & Auto-Release Runbook

This repository uses GitHub Actions to run continuous verification and automatically build and publish multi-platform releases whenever code is pushed or merged into `main`.

## Workflows

| Workflow | File | Trigger | Purpose |
| --- | --- | --- | --- |
| **CI** | `.github/workflows/ci.yml` | PRs to `main`/`develop`, pushes to `develop`, manual dispatch | Runs `make test-all` plus compile checks for Android, macOS, Linux, and Windows. |
| **Release** | `.github/workflows/release.yml` | Pushes to `main`, manual dispatch | Runs quality gate (`make test-all`), builds all 4 platforms in parallel, generates `SHA256SUMS.txt`, tags `vX.Y.Z`, and publishes a GitHub Release. |

## Release Artifacts

Every release on `main` builds and attaches:

- **Android:** `PocketZap-<version>-android.apk` (bundled with `arm64-v8a` and `x86_64` `libpocketzap_ffi.so`)
- **macOS (Apple Silicon):** `PocketZap-<version>-macos-arm64.dmg` and `PocketZap-<version>-macos-arm64.zip` (self-contained `PocketZap.app` with bundled `libpocketzap_ffi.dylib` and SwiftPM resources)
- **Windows (x86_64):** `PocketZap-<version>-windows-x86_64.zip` (`PocketZap.exe`)
- **Linux (x86_64):** `PocketZap-<version>-linux-x86_64.tar.gz` and `PocketZap-<version>-linux-amd64.deb`
- **Checksums:** `SHA256SUMS.txt`

## Automatic Versioning

Versioning is controlled by the root `VERSION` file and `scripts/release/resolve-version.sh`:

1. Set a base `MAJOR.MINOR.PATCH` in `VERSION` (e.g. `1.0.0`).
2. On each push to `main`:
   - If tag `v1.0.0` does not exist yet, it releases `v1.0.0`.
   - On subsequent pushes to `main` while `VERSION` is still `1.0.0`, it automatically bumps the patch version (`v1.0.1`, `v1.0.2`, ...).
   - To start a new minor or major series, update `VERSION` (e.g. `1.1.0`) and merge to `main`.
3. Android `versionCode` is derived monotonically as `MAJOR * 10000 + MINOR * 100 + PATCH`.
4. You can also trigger `.github/workflows/release.yml` manually via **Actions -> Release -> Run workflow** with an optional explicit `version`.

## Optional Signing Secrets

Releases work out of the box without any secrets (Android APKs fall back to debug signing so they are immediately installable; macOS apps use ad-hoc signing). For production store/notarized signing, configure these GitHub Repository Secrets:

### Android Release Keystore
- `ANDROID_KEYSTORE_BASE64`: Base64-encoded `.jks`/`.keystore` file (`base64 -i release.jks | pbcopy`)
- `ANDROID_KEYSTORE_PASSWORD`: Keystore password
- `ANDROID_KEY_ALIAS`: Signing key alias
- `ANDROID_KEY_PASSWORD`: Signing key password

### macOS Developer ID Signing
- `APPLE_CERTIFICATE_BASE64`: Base64-encoded Developer ID Application `.p12` certificate
- `APPLE_CERTIFICATE_PASSWORD`: `.p12` export password
- `APPLE_SIGNING_IDENTITY`: Full signing identity string (e.g. `Developer ID Application: BitOS Labs (TEAMID)`)
- `APPLE_KEYCHAIN_PASSWORD`: Temporary CI keychain password (optional)

## Local Packaging Commands

```sh
make release-version   # Preview next version, tag, and Android versionCode
make package-macos     # Build macOS .dmg and .zip into dist/macos/
make package-linux     # Build Linux .tar.gz and .deb into dist/linux/
```

On Windows PowerShell:
```powershell
.\scripts\release\package-windows.ps1
```
