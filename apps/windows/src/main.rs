//! PocketZap Windows Desktop Shell
//!
//! Links directly against `pocketzap-ffi` (`rust-core/`) through the shared
//! `pocketzap-desktop-ui` crate, which hosts the egui desktop interface for
//! local-first SQLite storage, deterministic ledger math, and Nostr sync.

fn main() {
    if let Err(error) = pocketzap_desktop_ui::run_desktop_app() {
        eprintln!("PocketZap Windows failed to start: {error}");
        std::process::exit(1);
    }
}
