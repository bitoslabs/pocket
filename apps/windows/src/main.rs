//! PocketZap Windows Desktop Shell
//!
//! Links directly against `pocketzap-ffi` (`rust-core/`) for local-first SQLite WAL
//! storage, deterministic multi-currency ledger math, and Nostr Outbox sync.
//! Ready to host a WinUI 3 / Tauri / Slint desktop UI on top of this engine.

use pocketzap_ffi::{CoreConfig, PocketZapCore};

fn main() {
    let core = PocketZapCore::try_new(CoreConfig::default())
        .expect("failed to initialize PocketZapCore");
    let snapshot = core
        .dashboard_snapshot(0, i64::MAX)
        .expect("failed to load dashboard snapshot");
    println!(
        "PocketZap Windows ready — owner={}, balance={}, pending_sync={}",
        snapshot.owner, snapshot.primary_cash_balance, snapshot.sync.pending
    );
}
