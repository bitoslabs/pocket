# PocketZap — Linux Desktop (`apps/linux/`)

Native Linux desktop application backed by the shared **Rust Core (`rust-core/crates/pocketzap-ffi`)**.

- **Storage:** SQLite WAL under `$XDG_DATA_HOME/pocketzap/pocketzap.db`
- **Secret Keys:** Freedesktop Secret Service (`libsecret` / GNOME Keyring / KWallet)
- **UI Layer:** Ready for GTK4 + Libadwaita (`gtk4-rs`) or Tauri / Slint

## Quick Check
```sh
cargo run --manifest-path apps/linux/Cargo.toml
```
