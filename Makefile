.PHONY: help test-all test-web check-web check-rust test-rust clippy-rust check-layers sync-tokens sync-i18n build-apple build-android build-desktop check-macos check-desktop

CARGO_BIN := $(shell command -v cargo 2>/dev/null || echo /opt/homebrew/opt/rustup/bin/cargo)

help:
	@echo "PocketZap Multi-Platform Monorepo — Developer Commands"
	@echo "  make test-all       Run Web tests, Rust workspace tests, i18n parity, and deploy checks"
	@echo "  make test-web       Run pure web precache check + Node test suite (apps/web)"
	@echo "  make check-web      Run web build & deploy integrity checks"
	@echo "  make check-rust     Compile-check all crates in rust-core/"
	@echo "  make test-rust      Run all unit & integration tests in rust-core/"
	@echo "  make clippy-rust    Run strict Rust lints (-D warnings)"
	@echo "  make check-macos    Build macOS SwiftUI package (apps/macos)"
	@echo "  make check-desktop  Compile-check Windows & Linux desktop shells"
	@echo "  make sync-i18n      Validate en/th/lo key parity in shared-resources/i18n"
	@echo "  make build-apple    Build PocketZapCoreFFI.xcframework for iOS & macOS"
	@echo "  make build-android  Cross-compile libpocketzap_ffi.so for Android ABIs"
	@echo "  make build-desktop  Build native shared library for host desktop OS"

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

build-apple:
	./scripts/build-rust-apple.sh

build-android:
	./scripts/build-rust-android.sh

build-desktop:
	./scripts/build-rust-desktop.sh
