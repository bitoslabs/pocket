# PocketZap Ops & Auto-Release Runbook

This repository uses GitHub Actions to run continuous verification and automatically build and publish multi-platform releases whenever code is pushed or merged into `main`.

## Workflows

| Workflow | File | Trigger | Purpose |
| --- | --- | --- | --- |
| **CI** | `.github/workflows/ci.yml` | PRs to `main`/`develop`, pushes to `develop`, manual dispatch | Runs `make test-all` (including store preflight) plus compile checks for Android, iOS, macOS, Linux, and Windows. |
| **Release** | `.github/workflows/release.yml` | Pushes to `main`, manual dispatch | Runs quality gate (`make test-all`), builds Android AAB/APK, macOS, iOS validation archive, Windows, and Linux in parallel, generates `SHA256SUMS.txt`, tags `vX.Y.Z`, and publishes a GitHub Release. |

Store submission (Play Console / App Store Connect) is a separate manual step:
see [`store-release.md`](store-release.md).

## Release Artifacts

Every release on `main` builds and attaches:

- **Android:** `PocketZap-<version>-android.apk` and, when an upload keystore is configured, `PocketZap-<version>-playstore.aab` (bundled with `arm64-v8a` and `x86_64` `libpocketzap_ffi.so`)
- **macOS (Apple Silicon):** `PocketZap-<version>-macos-arm64.dmg` and `PocketZap-<version>-macos-arm64.zip` (self-contained `PocketZap.app` with bundled `libpocketzap_ffi.dylib` and SwiftPM resources)
- **iOS:** `PocketZap-<version>-unsigned.xcarchive.zip` for CI validation; create the signed IPA locally with `make package-ios`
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
3. Android `versionCode` and iOS `CFBundleVersion` share `100000 + MAJOR * 10000 + MINOR * 100 + PATCH`. The `100000` base stays above the legacy `1.0.x` store builds. **`VERSION` must never move backwards.**
4. You can also trigger `.github/workflows/release.yml` manually via **Actions -> Release -> Run workflow** with an optional explicit `version`.

## Optional Signing Secrets

Releases work out of the box without any secrets (Android APKs fall back to debug signing so they are immediately installable; macOS apps use ad-hoc signing; the iOS job builds an unsigned validation archive). For production store/notarized signing, configure these GitHub Repository Secrets (iOS signing and App Store upload are done locally; see `store-release.md`):

### Android Release Keystore
- `ANDROID_KEYSTORE_BASE64`: Base64-encoded `.jks`/`.keystore` file (`base64 -i release.jks | pbcopy`)
- `ANDROID_KEYSTORE_PASSWORD`: Keystore password
- `ANDROID_KEY_ALIAS`: Signing key alias
- `ANDROID_KEY_PASSWORD`: Signing key password

### iOS App Store Signing (local archive/export)
- `IOS_TEAM_ID` (environment) or `security find-identity` to confirm the distribution certificate
- `ASC_API_KEY_ID`, `ASC_API_ISSUER_ID` for `--upload`/`--validate`
- `APPLE_ID`, `APPLE_APP_PASSWORD` as an alternative upload path

### macOS Developer ID Signing
- `APPLE_CERTIFICATE_BASE64`: Base64-encoded Developer ID Application `.p12` certificate
- `APPLE_CERTIFICATE_PASSWORD`: `.p12` export password
- `APPLE_SIGNING_IDENTITY`: Full signing identity string (e.g. `Developer ID Application: BitOS Labs (TEAMID)`)
- `APPLE_KEYCHAIN_PASSWORD`: Temporary CI keychain password (optional)

## Local Packaging Commands

```sh
make release-version      # Preview next version, tag, and Android versionCode
make store-check          # Validate store metadata, permissions, icons, and versioning
make package-android      # Signed Play AAB + APK into dist/android/
make package-ios          # Signed App Store .xcarchive + IPA into dist/ios/ (IOS_TEAM_ID)
make package-macos        # Build macOS .dmg and .zip into dist/macos/
make package-linux        # Build Linux .tar.gz and .deb into dist/linux/
```

On Windows PowerShell:
```powershell
.\scripts\release\package-windows.ps1
```
