# Store release runbook

End-to-end steps for shipping PocketZap to Google Play and the Apple App Store.
For desktop/GitHub releases see `docs/ops-release.md`.

## Quick commands

| Command | Result |
| :--- | :--- |
| `make store-check` | Validates version sync, iOS privacy/permissions, Android manifest/signing, icons, and metadata |
| `make package-android` | Signed AAB + APK in `dist/android/` (requires a release keystore) |
| `make package-android-direct` | APK/AAB for direct distribution (keeps Lightning top-up, debug signing allowed) |
| `make package-ios` | `.xcarchive` + IPA in `dist/ios/` (`IOS_TEAM_ID` required for a signed IPA) |
| `IOS_TEAM_ID=… make package-ios-upload` | Archives, exports, validates, and uploads to App Store Connect |
| `make package-macos` / `make package-linux` | Desktop artifacts in `dist/` |

## 1. One-time setup

### Google Play

1. Create the app in Play Console with package name **`space.bitos.pocketzap`**.
2. Enable **Play App Signing** (Google holds the app signing key; you upload with
   an upload key).
3. Create an upload keystore once:

   ```sh
   keytool -genkeypair -v -keystore ~/keys/pocketzap-upload.jks \
     -alias pocketzap -keyalg RSA -keysize 4096 -validity 10000
   ```

4. Create `apps/android/keystore.properties` (gitignored):

   ```properties
   storeFile=/Users/you/keys/pocketzap-upload.jks
   storePassword=…
   keyAlias=pocketzap
   keyPassword=…
   ```

   Or set `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`,
   `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` in the environment.
5. Complete **App content**: privacy policy, Data safety
   (`store/play/data-safety.md`), content rating, target audience, ads
   declaration, and app access instructions.
6. Add the store listing and graphics from `store/play/`.
7. Personal developer accounts created after 13 Nov 2023 must run a closed test
   with at least 12 testers for 14 days before applying for production access.
   Plan that lead time before the release date.

### Apple App Store

1. Enroll in the Apple Developer Program and note the **Team ID**.
2. Register the bundle ID **`com.bitdigo.pocketzap`**.
3. Create the app record in App Store Connect (name, primary language, SKU).
4. Create an **Apple Distribution** certificate and let Xcode automatic signing
   manage the App Store provisioning profile. The archive command uses
   `-allowProvisioningUpdates`, so a signed-in Xcode account is enough locally.
5. Create an App Store Connect API key for uploads (Users and Access → Keys) and
   store the `.p8` file in `~/.appstoreconnect/private_keys/`.
6. Fill in **App Privacy** (`store/appstore/app-privacy.md`), age rating, export
   compliance, review notes (`store/appstore/review-notes.md`), and screenshots.

### CI secrets (optional)

| Secret / environment variable | Purpose |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Base64 upload keystore (CI Android store build) |
| `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` | Upload key credentials |
| `IOS_TEAM_ID` | Apple team ID for a local signed archive |
| `ASC_API_KEY_ID`, `ASC_API_ISSUER_ID` | App Store Connect validate/upload (local) |

The GitHub release workflow builds an unsigned iOS `.xcarchive` for validation;
signing and upload are intentionally local so store credentials never need to
live in CI. Configure the Android secrets to get a signed AAB in GitHub
releases.

## 2. Every release

1. **Choose the version.** Update `VERSION` (`MAJOR.MINOR.PATCH`), then run:

   ```sh
   make sync-version
   ```

   This updates the web, iOS, and macOS versions and the shared build number.

2. **Run the gate.**

   ```sh
   make test-all
   make store-check
   ```

3. **Android.**

   ```sh
   make package-android
   ```

   Upload `dist/android/PocketZap-<version>-playstore.aab` to Play Console →
   Internal testing first. Install the internal build, verify login, ledger,
   journal, backup, and AI free-tier behavior, then promote to Closed testing →
   Production.

4. **iOS.**

   ```sh
   IOS_TEAM_ID=ABCDE12345 make package-ios
   # or, with ASC API credentials:
   IOS_TEAM_ID=ABCDE12345 make package-ios-upload
   ```

   The IPA lands in `dist/ios/`. Upload it with Transporter, or run
   `IOS_TEAM_ID=ABCDE12345 make package-ios-upload` to validate and upload with
   `xcrun altool`. Wait for processing, test through TestFlight, then submit for
   review.

5. **Desktop / GitHub release.** Run `make package-macos` and
   `make package-linux` if the release includes desktop builds; the GitHub
   workflow publishes them on `main`.

6. **Tag.** Create `v<version>` on the release commit so the next automatic
   version resolves correctly.

## 3. Versioning rules

- `VERSION` is the single source of truth and **must never move backwards**.
  Play and App Store Connect reject builds whose build number decreased.
- Android `versionCode` and iOS `CFBundleVersion` are the same number:
  `100000 + MAJOR*10000 + MINOR*100 + PATCH` (e.g. `0.1.5` → `100105`).
  The `100000` base keeps current builds above the legacy `1.0.x` builds
  (`1.0.1` → `10101`).
- A rebuild of the same version must still increase the build number. Bump
  `VERSION` (even the patch digit) before uploading again.

## 4. Store builds and the AI top-up flow

Google Play and the App Store require their own billing for in-app digital
goods. Lightning credit top-ups **and the About → Donate Lightning tip card**
are therefore hidden in store builds:

- Android: `package-android.sh` passes `-PstoreBuild=true`; the assistant hides
  the top-up button, handles `402` without opening the payment sheet, and the
  About page hides the donate card.
- iOS: `package-ios.sh` passes `PZ_STORE_BUILD=YES`; `AIConfig.isStoreBuild`
  hides the top-up button, the payment sheet, and the donate card.
- Direct/GitHub builds keep the existing Lightning flows (`--direct` or a debug
  build).

To sell AI credits inside the mobile apps later, implement StoreKit 2 and Google
Play Billing, verify purchases server-side, then remove the store-build guards.

## 5. Privacy and data safety

- Policy: https://pocket.bitos.space/privacy.html (update it whenever data
  handling changes; the AI section must stay accurate).
- Play Data safety: `store/play/data-safety.md`.
- App Privacy: `store/appstore/app-privacy.md`.
- iOS privacy manifest: `apps/ios/PocketZapApp/PrivacyInfo.xcprivacy`.
- The app has no ads, analytics, or third-party tracking SDKs.
- The app has no registration or password account; the Nostr key is created on
  device. If App Review treats the optional AI npub as an account, add an
  in-app "Delete AI account" action backed by a service endpoint before
  submission (Guideline 5.1.1(v)).

## 6. Troubleshooting

| Symptom | Fix |
| :--- | :--- |
| Play: "Version code has already been used" | Bump `VERSION` and rerun `make sync-version`; never reuse a code. |
| Play: "App bundle was signed with the wrong key" | Use the upload key registered with Play App Signing, not the debug key. |
| Play: 16 KB page-size warning | `scripts/build-rust-android.sh` sets `-Wl,-z,max-page-size=16384`; rebuild the `.so` files. |
| App Store: missing compliance | Set `ITSAppUsesNonExemptEncryption` correctly, or answer the questionnaire in App Store Connect. |
| App Store: crash on voice input | `NSMicrophoneUsageDescription` / `NSSpeechRecognitionUsageDescription` must be present in `project.yml`. |
| App Store: "Invalid privacy manifest" | Keep `PrivacyInfo.xcprivacy` in the app target and declare every required-reason API. |
| iOS archive has no signing identity | Set `IOS_TEAM_ID` and sign in to Xcode with the team account; rerun with `-allowProvisioningUpdates`. |
| IPA export fails | Confirm the bundle ID and App Store provisioning profile match `com.bitdigo.pocketzap`. |
| `xcodegen: command not found` | `brew install xcodegen`. |

## 7. Manual submission links

- Play Console: https://play.google.com/console
- App Store Connect: https://appstoreconnect.apple.com
- Transporter: https://apps.apple.com/app/transporter/id1450874784
