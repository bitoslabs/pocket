//! ArtCraft-style workspace architecture checker (`cargo run -p xtask -- layers`).
//!
//! Enforces strict downward layer boundaries so lower crates never depend on
//! higher crates or UI toolkits:
//!   L0: pocketzap-domain
//!   L1: pocketzap-storage, pocketzap-nostr
//!   L2: pocketzap-sync
//!   L3: pocketzap-ffi, pocketzap-cli

use std::collections::HashMap;
use std::fs;
use std::path::Path;
use std::process;

const FORBIDDEN_UI_CRATES: &[&str] = &[
    "egui", "eframe", "winit", "wgpu", "iced", "slint", "gtk4", "tauri",
];

fn layer_of(name: &str) -> Option<u8> {
    match name {
        "pocketzap-domain" => Some(0),
        "pocketzap-storage" | "pocketzap-nostr" => Some(1),
        "pocketzap-sync" => Some(2),
        "pocketzap-ffi" => Some(3),
        "pocketzap-cli" => Some(4),
        _ => None,
    }
}

fn parse_dependencies(cargo_toml: &str) -> Vec<String> {
    let mut deps = Vec::new();
    let mut in_deps = false;
    for raw_line in cargo_toml.lines() {
        let line = raw_line.trim();
        if line.is_empty() || line.starts_with('#') {
            continue;
        }
        if line.starts_with('[') {
            in_deps = line == "[dependencies]"
                || line == "[dev-dependencies]"
                || line == "[build-dependencies]";
            continue;
        }
        if in_deps {
            if let Some((key, _)) = line.split_once('=') {
                let crate_name = key.trim().split('.').next().unwrap_or("").trim();
                if !crate_name.is_empty() {
                    deps.push(crate_name.to_string());
                }
            }
        }
    }
    deps
}

fn check_layers() -> Result<(), Vec<String>> {
    let crates_dir = Path::new(env!("CARGO_MANIFEST_DIR"))
        .parent()
        .expect("crates dir");
    let mut violations = Vec::new();
    let mut checked: HashMap<String, u8> = HashMap::new();

    for entry in fs::read_dir(crates_dir).expect("read crates dir") {
        let path = entry.expect("dir entry").path();
        if !path.is_dir() {
            continue;
        }
        let manifest_path = path.join("Cargo.toml");
        if !manifest_path.exists() {
            continue;
        }
        let name = path.file_name().unwrap().to_string_lossy().to_string();
        let Some(src_layer) = layer_of(&name) else {
            continue;
        };
        checked.insert(name.clone(), src_layer);

        let content = fs::read_to_string(&manifest_path).expect("read Cargo.toml");
        for dep in parse_dependencies(&content) {
            if FORBIDDEN_UI_CRATES.contains(&dep.as_str()) {
                violations.push(format!(
                    "{name} (L{src_layer}) depends on UI crate `{dep}` — UI crates are forbidden in rust-core"
                ));
            }
            if let Some(dep_layer) = layer_of(&dep) {
                if dep_layer >= src_layer {
                    violations.push(format!(
                        "{name} (L{src_layer}) must not depend on {dep} (L{dep_layer}) — dependencies must flow strictly downward"
                    ));
                }
            }
        }
    }

    if violations.is_empty() {
        println!(
            "Layer check OK — verified {} crates (L0 -> L3 strict downward flow, 0 UI deps).",
            checked.len()
        );
        Ok(())
    } else {
        Err(violations)
    }
}

fn main() {
    let cmd = std::env::args()
        .nth(1)
        .unwrap_or_else(|| "layers".to_string());
    match cmd.as_str() {
        "layers" => {
            if let Err(errors) = check_layers() {
                eprintln!("Layer check FAILED ({} violations):", errors.len());
                for err in errors {
                    eprintln!("  - {err}");
                }
                process::exit(1);
            }
        }
        other => {
            eprintln!("Unknown xtask command: {other}. Supported: layers");
            process::exit(2);
        }
    }
}
