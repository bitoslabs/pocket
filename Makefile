.PHONY: help dev run-macos run-windows run-linux run-desktop run-ios install-ios ios-project build-ios-simulator boot-ios-simulator ios-devices android-devices run-android test-all test-web check-web check-rust test-rust clippy-rust check-layers sync-tokens sync-i18n sync-version check-version icons build-apple build-android build-desktop check-macos check-desktop check-ios devices install-android release-version package-macos package-linux package-android package-android-direct package-ios package-ios-upload store-check

# Homebrew installs rustup keg-only; put its cargo/rustc proxies on PATH when no
# system Rust is present so the CARGO_BIN fallback can resolve rustc.
ifeq ($(shell command -v cargo 2>/dev/null),)
export PATH := /opt/homebrew/opt/rustup/bin:$(PATH)
endif

CARGO_BIN := $(shell command -v cargo 2>/dev/null || echo /opt/homebrew/opt/rustup/bin/cargo)
UNAME_S := $(shell uname -s)
ANDROID_SDK := $(or $(ANDROID_HOME),$(ANDROID_SDK_ROOT),$(HOME)/Library/Android/sdk)
ADB_BIN := $(shell command -v adb 2>/dev/null || echo $(ANDROID_SDK)/platform-tools/adb)
ANDROID_APP_ID := space.bitos.pocketzap
ANDROID_SERIAL ?=
ANDROID_DEV_ENV := ADB_BIN="$(ADB_BIN)" ANDROID_SDK="$(ANDROID_SDK)" ANDROID_APP_ID="$(ANDROID_APP_ID)" JAVA_HOME="$(JAVA_HOME)" ANDROID_SERIAL="$(ANDROID_SERIAL)"
IOS_DIR := apps/ios
IOS_PROJECT := $(IOS_DIR)/PocketZapApp.xcodeproj
IOS_SCHEME := PocketZapApp
IOS_APP_ID := com.bitdigo.pocketzap
IOS_SIMULATOR ?=
IOS_DERIVED_DATA := $(CURDIR)/$(IOS_DIR)/DerivedData
IOS_APP_PATH := $(IOS_DERIVED_DATA)/Build/Products/Debug-iphonesimulator/$(IOS_SCHEME).app
IOS_SIM_ENV := IOS_DIR="$(IOS_DIR)" IOS_PROJECT="$(IOS_PROJECT)" IOS_SCHEME="$(IOS_SCHEME)" IOS_APP_ID="$(IOS_APP_ID)" IOS_DERIVED_DATA="$(IOS_DERIVED_DATA)" IOS_APP_PATH="$(IOS_APP_PATH)" IOS_SIMULATOR="$(IOS_SIMULATOR)"
JAVA_HOME ?= $(shell if [ -d "/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home" ]; then echo "/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"; elif [ -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]; then echo "/Applications/Android Studio.app/Contents/jbr/Contents/Home"; fi)

help:
	@echo "PocketZap Multi-Platform Monorepo — Developer Commands"
	@echo "  make dev            Serve the web PWA locally (npm run dev:web)"
	@echo "  make run-desktop    Build & run the native desktop shell for the host OS"
	@echo "  make run-macos      Build core dylib & run the macOS SwiftUI app"
	@echo "  make run-windows    Run the Windows desktop shell"
	@echo "  make run-linux      Run the Linux desktop shell"
	@echo "  make test-all       Run Web tests, Rust workspace tests, i18n parity, and deploy checks"
	@echo "  make test-web       Run pure web precache check + Node test suite (apps/web)"
	@echo "  make check-web      Run web build & deploy integrity checks"
	@echo "  make check-rust     Compile-check all crates in rust-core/"
	@echo "  make test-rust      Run all unit & integration tests in rust-core/"
	@echo "  make clippy-rust    Run strict Rust lints (-D warnings)"
	@echo "  make check-macos    Build macOS SwiftUI package (apps/macos)"
	@echo "  make check-desktop  Compile-check Windows & Linux desktop shells"
	@echo "  make sync-i18n      Validate en/th/lo key parity in shared-resources/i18n"
	@echo "  make sync-version   Update app versions from the root VERSION file"
	@echo "  make check-version  Verify app versions match the root VERSION file"
	@echo "  make icons          Regenerate PWA, Android, iOS, macOS, desktop, and splash icons"
	@echo "  make run-ios        Build, install, and launch the iOS app (prompts if multiple simulators) [IOS_SIMULATOR=...]"
	@echo "  make install-ios    Build and install the iOS app on a simulator without launching [IOS_SIMULATOR=...]"
	@echo "  make ios-devices    List available iOS simulators"
	@echo "  make build-apple    Build PocketZapCoreFFI.xcframework for iOS & macOS"
	@echo "  make build-android  Cross-compile libpocketzap_ffi.so for Android ABIs"
	@echo "  make build-desktop  Build native shared library for host desktop OS"
	@echo "  make devices        List connected Android devices and available iOS simulators"
	@echo "  make android-devices List connected Android devices and emulators"
	@echo "  make install-android Build, install, and launch Android debug app (prompts if multiple devices) [ANDROID_SERIAL=...]"
	@echo "  make run-android    Alias for make install-android"
	@echo "  make release-version Print the next auto-resolved release version & tag"
	@echo "  make package-macos  Build & package macOS .dmg and .zip into dist/macos/"
	@echo "  make package-linux  Build & package Linux .tar.gz and .deb into dist/linux/"
	@echo "  make package-android Build signed Play AAB + APK into dist/android/ (needs a keystore)"
	@echo "  make package-android-direct Build an APK/AAB for direct distribution (keeps AI top-up)"
	@echo "  make package-ios    Archive + export the App Store IPA into dist/ios/ (needs IOS_TEAM_ID)"
	@echo "  make package-ios-upload Archive, export, validate, and upload the IPA"
	@echo "  make store-check    Validate store metadata, permissions, icons, and versioning"
	@echo "  make check-ios      Compile the iOS app for the simulator (needs make build-apple)"

test-all: test-web check-web test-rust clippy-rust check-layers sync-i18n check-version store-check

check-layers:
	cd rust-core && $(CARGO_BIN) run --quiet -p xtask -- layers

sync-tokens:
	node scripts/sync-design-tokens.mjs

test-web:
	npm test

check-web:
	npm run build:check
	npm run deploy:check

check-rust:
	cd rust-core && $(CARGO_BIN) check --workspace

test-rust:
	cd rust-core && $(CARGO_BIN) test --workspace

clippy-rust:
	cd rust-core && $(CARGO_BIN) clippy --workspace --all-targets -- -D warnings

check-macos:
	cd apps/macos && swift build

check-desktop:
	CARGO_TARGET_DIR=$(CURDIR)/.desktop-target $(CARGO_BIN) check --manifest-path apps/windows/Cargo.toml
	CARGO_TARGET_DIR=$(CURDIR)/.desktop-target $(CARGO_BIN) check --manifest-path apps/linux/Cargo.toml

sync-i18n:
	node scripts/sync-i18n.mjs --check

sync-version:
	node scripts/sync-version.mjs

check-version:
	node scripts/sync-version.mjs --check

icons:
	node scripts/generate-icons.mjs

build-apple:
	./scripts/build-rust-apple.sh

build-android:
	./scripts/build-rust-android.sh

build-desktop:
	./scripts/build-rust-desktop.sh

dev:
	npm run dev:web

run-macos: build-desktop
	cd apps/macos && POCKETZAP_CORE_LIB="$(CURDIR)/rust-core/target/release/libpocketzap_ffi.dylib" swift run

run-windows:
	CARGO_TARGET_DIR=$(CURDIR)/.desktop-target $(CARGO_BIN) run --manifest-path apps/windows/Cargo.toml

run-linux:
	CARGO_TARGET_DIR=$(CURDIR)/.desktop-target $(CARGO_BIN) run --manifest-path apps/linux/Cargo.toml

run-desktop:
	@case "$(UNAME_S)" in \
		Darwin) $(MAKE) run-macos ;; \
		Linux) $(MAKE) run-linux ;; \
		MINGW*|MSYS*|CYGWIN*) $(MAKE) run-windows ;; \
		*) echo "Unsupported host OS: $(UNAME_S)"; exit 1 ;; \
	esac

ios-project:
	cd $(IOS_DIR) && xcodegen generate

ios-devices:
	@node scripts/ios-simulator.mjs list

build-ios-simulator:
	@$(IOS_SIM_ENV) node scripts/ios-simulator.mjs build

boot-ios-simulator:
	@$(IOS_SIM_ENV) node scripts/ios-simulator.mjs boot

install-ios:
	@$(IOS_SIM_ENV) node scripts/ios-simulator.mjs install

run-ios:
	@$(IOS_SIM_ENV) node scripts/ios-simulator.mjs run

android-devices:
	@$(ANDROID_DEV_ENV) node scripts/android-device.mjs list

devices:
	@echo "==> Android devices:"
	@if [ -x "$(ADB_BIN)" ]; then $(ANDROID_DEV_ENV) node scripts/android-device.mjs list; else echo "  adb not found"; fi
	@if [ "$(UNAME_S)" = "Darwin" ] && command -v xcrun >/dev/null 2>&1; then \
		echo ""; \
		echo "==> iOS simulators:"; \
		node scripts/ios-simulator.mjs list; \
	fi

install-android:
	@$(ANDROID_DEV_ENV) node scripts/android-device.mjs install

run-android: install-android

release-version:
	@./scripts/release/resolve-version.sh

package-macos:
	@./scripts/release/package-macos.sh

package-linux:
	@./scripts/release/package-linux.sh

package-android:
	@./scripts/release/package-android.sh

package-android-direct:
	@./scripts/release/package-android.sh --direct

package-ios:
	@./scripts/release/package-ios.sh

package-ios-upload:
	@./scripts/release/package-ios.sh --upload

store-check:
	@node scripts/release/store-preflight.mjs

check-ios:
	@test -d apps/ios/Artifacts/PocketZapCoreFFI.xcframework || (echo "Run 'make build-apple' first."; exit 1)
	cd $(IOS_DIR) && xcodegen generate
	xcodebuild -project $(IOS_PROJECT) -scheme $(IOS_SCHEME) -configuration Debug \
		-destination 'generic/platform=iOS Simulator' \
		CODE_SIGNING_ALLOWED=NO build
