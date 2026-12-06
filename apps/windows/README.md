# PocketZap — Windows Desktop (`apps/windows/`)

Native Windows desktop application backed by the shared **Rust Core (`rust-core/crates/pocketzap-ffi`)**.

- **Storage:** SQLite WAL under `%LOCALAPPDATA%\PocketZap\pocketzap.db`
- **Secret Keys:** Windows Credential Manager / DPAPI (never plaintext in SQLite)
- **UI Layer:** Ready for WinUI 3 (via `pocketzap_ffi.h` C-ABI) or Rust desktop UI (Tauri / Slint)

## Quick Check
```sh
cargo run --manifest-path apps/windows/Cargo.toml
```
