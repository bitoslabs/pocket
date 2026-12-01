//! `pocketzap-cli`: Agent-native CLI & stdio JSON-RPC (MCP-style) interface powered by `pocketzap-ffi`.
//!
//! Usage:
//!   pocketzap-cli [--db path/to/pocketzap.db] dashboard
//!   pocketzap-cli [--db path/to/pocketzap.db] categories
//!   pocketzap-cli [--db path/to/pocketzap.db] mcp   # JSON-RPC stdio control loop

use std::io::{self, BufRead, Write};

use pocketzap_ffi::{CoreConfig, PocketZapCore};
use serde_json::{json, Value};

fn handle_rpc(core: &PocketZapCore, req: &Value) -> Value {
    let id = req.get("id").cloned().unwrap_or(Value::Null);
    let method = req.get("method").and_then(Value::as_str).unwrap_or("");

    let result = match method {
        "initialize" => Ok(json!({
            "protocolVersion": "2024-11-05",
            "serverInfo": { "name": "pocketzap-cli", "version": env!("CARGO_PKG_VERSION") },
            "capabilities": { "tools": {} }
        })),
        "tools/list" => Ok(json!({
            "tools": [
                { "name": "dashboard_snapshot", "description": "Get balances by currency, period totals, asset positions, and sync status." },
                { "name": "list_categories", "description": "List default and custom transaction categories." },
                { "name": "list_relays", "description": "List configured Nostr relays." }
            ]
        })),
        "tools/call" => {
            let name = req.pointer("/params/name").and_then(Value::as_str).unwrap_or("");
            match name {
                "dashboard_snapshot" => core
                    .dashboard_snapshot(0, i64::MAX)
                    .map(|snap| json!({ "content": [{ "type": "text", "text": serde_json::to_string_pretty(&snap).unwrap_or_default() }] }))
                    .map_err(|e| e.to_string()),
                "list_categories" => core
                    .list_categories()
                    .map(|cats| json!({ "content": [{ "type": "text", "text": serde_json::to_string_pretty(&cats).unwrap_or_default() }] }))
                    .map_err(|e| e.to_string()),
                "list_relays" => core
                    .relays()
                    .map(|relays| json!({ "content": [{ "type": "text", "text": serde_json::to_string_pretty(&relays).unwrap_or_default() }] }))
                    .map_err(|e| e.to_string()),
                _ => Err(format!("unknown tool: {name}")),
            }
        }
        _ => Err(format!("unsupported method: {method}")),
    };

    match result {
        Ok(val) => json!({ "jsonrpc": "2.0", "id": id, "result": val }),
        Err(msg) => json!({ "jsonrpc": "2.0", "id": id, "error": { "code": -32601, "message": msg } }),
    }
}

fn main() {
    let mut args = std::env::args().skip(1);
    let mut db_path: Option<String> = None;
    let mut command = String::from("dashboard");

    while let Some(arg) = args.next() {
        if arg == "--db" {
            db_path = args.next();
        } else {
            command = arg;
            break;
        }
    }

    let core = PocketZapCore::try_new(CoreConfig {
        db_path,
        relay_urls: Vec::new(),
    })
    .expect("failed to initialize PocketZapCore");

    match command.as_str() {
        "dashboard" => {
            let snap = core.dashboard_snapshot(0, i64::MAX).expect("dashboard snapshot");
            println!("{}", serde_json::to_string_pretty(&snap).unwrap());
        }
        "categories" => {
            let cats = core.list_categories().expect("list categories");
            println!("{}", serde_json::to_string_pretty(&cats).unwrap());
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
                    Err(e) => json!({ "jsonrpc": "2.0", "id": null, "error": { "code": -32700, "message": e.to_string() } }),
                };
                let _ = writeln!(stdout, "{resp}");
                let _ = stdout.flush();
            }
        }
        other => {
            eprintln!("Unknown command: {other}. Supported: dashboard, categories, mcp");
            std::process::exit(2);
        }
    }
}
