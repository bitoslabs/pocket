//! `pocketzap-cli`: Agent-native CLI & stdio JSON-RPC (MCP-style) interface powered by `pocketzap-ffi`.
//!
//! Usage:
//!   pocketzap-cli [--db path/to/pocketzap.db] dashboard
//!   pocketzap-cli [--db path/to/pocketzap.db] categories
//!   pocketzap-cli [--db path/to/pocketzap.db] call '{"method":"accounts.list"}'
//!   pocketzap-cli [--db path/to/pocketzap.db] mcp   # JSON-RPC stdio control loop
//!
//! In `mcp` mode every Rust-core feature is exposed as an MCP tool whose name is
//! the FFI method (e.g. `transactions.upsert`, `sync.flush`, `price.refresh`).

use std::io::{self, BufRead, Write};

use pocketzap_ffi::{CoreConfig, PocketZapCore};
use serde_json::{json, Value};

const TOOLS: &[(&str, &str)] = &[
    (
        "core.status",
        "Owner, auth state, relays, and pending sync count.",
    ),
    ("auth.info", "Current account info (owner, pubkey, npub)."),
    (
        "auth.generate",
        "Generate a new Nostr account and return nsec once.",
    ),
    (
        "auth.import",
        "Import an nsec/hex secret and optionally claim guest records.",
    ),
    (
        "auth.logout",
        "Clear the in-memory signer and return to the guest workspace.",
    ),
    (
        "data.eraseAll",
        "Permanently erase all local records, metadata, relays, and cached rates.",
    ),
    ("relays.list", "List configured Nostr relays."),
    ("relays.add", "Add and persist a relay URL."),
    ("relays.remove", "Remove a relay URL."),
    ("relays.probe", "Probe relay connectivity."),
    (
        "dashboard.snapshot",
        "Balances by currency, period totals, asset positions, sync status.",
    ),
    ("accounts.list", "List cash ledger accounts."),
    ("accounts.upsert", "Create or update a cash ledger account."),
    ("accounts.delete", "Delete a cash ledger account."),
    ("assets.list", "List investment assets."),
    ("assets.upsert", "Create or update an investment asset."),
    ("assets.delete", "Delete an investment asset."),
    ("transactions.list", "List/filter transactions."),
    (
        "transactions.upsert",
        "Create or update a transaction of any type.",
    ),
    ("transactions.delete", "Delete a transaction."),
    ("transactions.stats", "Income/expense/balance statistics."),
    (
        "transactions.spendingByCategory",
        "Spending breakdown by category.",
    ),
    (
        "transactions.categoryTrends",
        "Daily spending trend for a category.",
    ),
    (
        "transactions.spendingTrend",
        "Daily spending trend across every category.",
    ),
    ("journal.list", "List/filter private journal entries."),
    ("journal.upsert", "Create or update a journal entry."),
    ("journal.delete", "Delete a journal entry."),
    ("journal.tags", "Journal tag counts."),
    ("categories.list", "List default and custom categories."),
    ("categories.upsert", "Create or update a category."),
    ("categories.delete", "Delete a category."),
    ("budgets.list", "List budgets."),
    ("budgets.upsert", "Create or update a budget."),
    ("budgets.delete", "Delete a budget."),
    ("budgets.progress", "Progress for one budget."),
    ("budgets.allProgress", "Progress for every active budget."),
    ("budgets.alerts", "Budgets in warning/danger/over state."),
    ("recurring.list", "List recurring rules."),
    ("recurring.upsert", "Create or update a recurring rule."),
    ("recurring.delete", "Delete a recurring rule."),
    (
        "recurring.generateDue",
        "Generate transactions for all due recurring rules.",
    ),
    ("recurring.upcoming", "Upcoming recurring occurrences."),
    ("recurring.stats", "Recurring rule statistics."),
    ("sync.status", "Sync status snapshot."),
    (
        "sync.flush",
        "Publish pending outbox entries as encrypted NIP-78 events.",
    ),
    (
        "sync.pull",
        "Pull and last-write-wins merge remote NIP-78 records.",
    ),
    (
        "sync.pullZaps",
        "Pull kind 9735 zap receipts for the active account.",
    ),
    (
        "sync.retryNow",
        "Reset backoff and publish pending records now.",
    ),
    (
        "backup.export",
        "Encrypt all owned records into a portable NIP-04 backup.",
    ),
    (
        "backup.import",
        "Decrypt and restore a backup for the active account.",
    ),
    (
        "price.refresh",
        "Fetch BTC/fiat rate (Coinbase/CoinGecko x open.er-api).",
    ),
    ("price.cached", "Cached BTC/fiat rates."),
    (
        "price.satsToFiat",
        "Convert sats to fiat with a supplied BTC rate.",
    ),
    (
        "price.fiatToSats",
        "Convert fiat to sats with a supplied BTC rate.",
    ),
];

fn tools_json() -> Value {
    Value::Array(
        TOOLS
            .iter()
            .map(|(name, description)| {
                json!({
                    "name": name,
                    "description": description,
                    "inputSchema": { "type": "object", "additionalProperties": true }
                })
            })
            .collect(),
    )
}

fn rpc_result(core: &PocketZapCore, method: &str, params: Value) -> Value {
    let request = json!({ "method": method, "params": params });
    let response = core.invoke_json(&request.to_string());
    let parsed: Value = serde_json::from_str(&response)
        .unwrap_or_else(|_| json!({ "ok": false, "error": "invalid core response" }));
    if parsed.get("ok").and_then(Value::as_bool) == Some(true) {
        let data = parsed.get("data").cloned().unwrap_or(Value::Null);
        json!({ "content": [{ "type": "text", "text": serde_json::to_string_pretty(&data).unwrap_or_default() }] })
    } else {
        let message = parsed
            .get("error")
            .and_then(Value::as_str)
            .unwrap_or("unknown error");
        json!({ "isError": true, "content": [{ "type": "text", "text": message }] })
    }
}

fn handle_rpc(core: &PocketZapCore, req: &Value) -> Value {
    let id = req.get("id").cloned().unwrap_or(Value::Null);
    let method = req.get("method").and_then(Value::as_str).unwrap_or("");

    let result = match method {
        "initialize" => Ok(json!({
            "protocolVersion": "2024-11-05",
            "serverInfo": { "name": "pocketzap-cli", "version": env!("CARGO_PKG_VERSION") },
            "capabilities": { "tools": {} }
        })),
        "tools/list" => Ok(json!({ "tools": tools_json() })),
        "tools/call" => {
            let name = req
                .pointer("/params/name")
                .and_then(Value::as_str)
                .unwrap_or("");
            let arguments = req
                .pointer("/params/arguments")
                .cloned()
                .unwrap_or_else(|| json!({}));
            if name.is_empty() {
                Err("missing tool name".to_string())
            } else {
                Ok(rpc_result(core, name, arguments))
            }
        }
        _ => Err(format!("unsupported method: {method}")),
    };

    match result {
        Ok(val) => json!({ "jsonrpc": "2.0", "id": id, "result": val }),
        Err(msg) => {
            json!({ "jsonrpc": "2.0", "id": id, "error": { "code": -32601, "message": msg } })
        }
    }
}

fn print_pretty(core: &PocketZapCore, method: &str, params: Value) {
    let request = json!({ "method": method, "params": params });
    println!("{}", core.invoke_json(&request.to_string()));
}

fn main() {
    let mut args = std::env::args().skip(1);
    let mut db_path: Option<String> = None;
    let mut command = String::from("dashboard");
    let mut rest: Vec<String> = Vec::new();

    while let Some(arg) = args.next() {
        if arg == "--db" {
            db_path = args.next();
        } else if command == "dashboard" && rest.is_empty() {
            command = arg;
        } else {
            rest.push(arg);
        }
    }

    let core = PocketZapCore::try_new(CoreConfig {
        db_path,
        relay_urls: Vec::new(),
    })
    .expect("failed to initialize PocketZapCore");

    match command.as_str() {
        "dashboard" => print_pretty(&core, "dashboard.snapshot", json!({})),
        "categories" => print_pretty(&core, "categories.list", json!({})),
        "accounts" => print_pretty(&core, "accounts.list", json!({})),
        "transactions" => print_pretty(&core, "transactions.list", json!({})),
        "journal" => print_pretty(&core, "journal.list", json!({})),
        "budgets" => print_pretty(&core, "budgets.list", json!({})),
        "recurring" => print_pretty(&core, "recurring.list", json!({})),
        "sync" => print_pretty(&core, "sync.status", json!({})),
        "call" => {
            let payload = rest.join(" ");
            if payload.trim().is_empty() {
                eprintln!("Usage: pocketzap-cli call '<json request>'");
                std::process::exit(2);
            }
            println!("{}", core.invoke_json(&payload));
        }
        "mcp" => {
            let stdin = io::stdin();
            let mut stdout = io::stdout();
            for line in stdin.lock().lines().map_while(Result::ok) {
                let trimmed = line.trim();
                if trimmed.is_empty() {
                    continue;
                }
                let resp = match serde_json::from_str::<Value>(trimmed) {
                    Ok(req) => handle_rpc(&core, &req),
                    Err(e) => {
                        json!({ "jsonrpc": "2.0", "id": null, "error": { "code": -32700, "message": e.to_string() } })
                    }
                };
                let _ = writeln!(stdout, "{resp}");
                let _ = stdout.flush();
            }
        }
        other => {
            eprintln!(
                "Unknown command: {other}. Supported: dashboard, categories, accounts, transactions, journal, budgets, recurring, sync, call, mcp"
            );
            std::process::exit(2);
        }
    }
}
