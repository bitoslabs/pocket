.PHONY: help dev run-macos run-windows run-linux run-desktop run-ios install-ios ios-project build-ios-simulator boot-ios-simulator test-all test-web check-web check-rust test-rust clippy-rust check-layers sync-tokens sync-i18n icons build-apple build-android build-desktop check-macos check-desktop devices install-android

CARGO_BIN := $(shell command -v cargo 2>/dev/null || echo /opt/homebrew/opt/rustup/bin/cargo)
UNAME_S := $(shell uname -s)
ANDROID_SDK := $(or $(ANDROID_HOME),$(ANDROID_SDK_ROOT),$(HOME)/Library/Android/sdk)
ADB_BIN := $(shell command -v adb 2>/dev/null || echo $(ANDROID_SDK)/platform-tools/adb)
ANDROID_APP_ID := space.bitos.pocketzap
IOS_DIR := apps/ios
IOS_PROJECT := $(IOS_DIR)/PocketZapApp.xcodeproj
IOS_SCHEME := PocketZapApp
IOS_APP_ID := space.bitos.pocketzap
IOS_SIMULATOR ?= iPhone Duo
IOS_DERIVED_DATA := $(CURDIR)/$(IOS_DIR)/DerivedData
IOS_SIM_APP := $(shell xcode-select -p)/Applications/Simulator.app
IOS_APP_PATH := $(IOS_DERIVED_DATA)/Build/Products/Debug-iphonesimulator/$(IOS_SCHEME).app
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
	@echo "  make icons          Regenerate PWA, Android, iOS, macOS, desktop, and splash icons"
	@echo "  make run-ios        Build, install, and launch the iOS app on a simulator [IOS_SIMULATOR=...]"
	@echo "  make install-ios    Build and install the iOS app on a simulator without launching"
	@echo "  make build-apple    Build PocketZapCoreFFI.xcframework for iOS & macOS"
	@echo "  make build-android  Cross-compile libpocketzap_ffi.so for Android ABIs"
	@echo "  make build-desktop  Build native shared library for host desktop OS"
	@echo "  make devices        List connected Android devices"
	@echo "  make install-android Build, install, and launch Android debug app [ANDROID_SERIAL=...]"

test-all: test-web check-web test-rust clippy-rust check-layers sync-i18n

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

build-ios-simulator: ios-project build-apple
	xcodebuild \
		-project "$(IOS_PROJECT)" \
		-scheme "$(IOS_SCHEME)" \
		-configuration Debug \
		-sdk iphonesimulator \
		-destination "platform=iOS Simulator,name=$(IOS_SIMULATOR)" \
		-derivedDataPath "$(IOS_DERIVED_DATA)" \
		CODE_SIGNING_ALLOWED=NO \
		build

boot-ios-simulator:
	@xcrun simctl boot "$(IOS_SIMULATOR)" 2>/dev/null || true
	@open -a "$(IOS_SIM_APP)"
	@xcrun simctl bootstatus "$(IOS_SIMULATOR)" -b

install-ios: build-ios-simulator boot-ios-simulator
	xcrun simctl install "$(IOS_SIMULATOR)" "$(IOS_APP_PATH)"

run-ios: install-ios
	@xcrun simctl terminate "$(IOS_SIMULATOR)" "$(IOS_APP_ID)" 2>/dev/null || true
	xcrun simctl launch "$(IOS_SIMULATOR)" "$(IOS_APP_ID)"

devices:
	@echo "==> Android devices:"
	@if [ -x "$(ADB_BIN)" ]; then "$(ADB_BIN)" devices -l; else echo "  adb not found"; fi

install-android:
	@if [ ! -x "$(ADB_BIN)" ]; then echo "Error: adb not found. Install Android Platform-Tools or set ADB_BIN."; exit 1; fi
	cd apps/android && $(if $(JAVA_HOME),JAVA_HOME="$(JAVA_HOME)" )ANDROID_HOME="$(ANDROID_SDK)" $(if $(ANDROID_SERIAL),ANDROID_SERIAL=$(ANDROID_SERIAL) )./gradlew :app:installDebug
	"$(ADB_BIN)" $(if $(ANDROID_SERIAL),-s $(ANDROID_SERIAL)) shell am start -n $(ANDROID_APP_ID)/.MainActivity
