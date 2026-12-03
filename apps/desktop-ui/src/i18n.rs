//! Canonical i18n runtime for PocketZap desktop shells (Windows & Linux).
//!
//! Reads directly from `shared-resources/i18n/{en,th,lo}.json` at compile time
//! so desktop shells share the exact same single source of truth as Web, iOS,
//! macOS, and Android.

use std::collections::HashMap;
use std::sync::OnceLock;

use serde_json::Value;

#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub(crate) enum PzLang {
    Lo,
    Th,
    #[default]
    En,
}

impl PzLang {
    pub(crate) const ALL: [PzLang; 3] = [PzLang::Lo, PzLang::Th, PzLang::En];

    pub(crate) fn key(self) -> &'static str {
        match self {
            PzLang::Lo => "lo",
            PzLang::Th => "th",
            PzLang::En => "en",
        }
    }

    pub(crate) fn from_key(value: &str) -> Self {
        match value.trim().to_ascii_lowercase().as_str() {
            "lo" | "lo-la" => PzLang::Lo,
            "th" | "th-th" => PzLang::Th,
            _ => PzLang::En,
        }
    }

    pub(crate) fn flag(self) -> &'static str {
        match self {
            PzLang::Lo => "🇱🇦",
            PzLang::Th => "🇹🇭",
            PzLang::En => "🇺🇸",
        }
    }

    pub(crate) fn native_label(self) -> &'static str {
        match self {
            PzLang::Lo => "ລາວ",
            PzLang::Th => "ไทย",
            PzLang::En => "English",
        }
    }
}

struct Catalogs {
    en: HashMap<String, String>,
    th: HashMap<String, String>,
    lo: HashMap<String, String>,
}

fn flatten(value: &Value, prefix: &str, out: &mut HashMap<String, String>) {
    if let Value::Object(map) = value {
        for (k, v) in map {
            let full = if prefix.is_empty() {
                k.clone()
            } else {
                format!("{prefix}.{k}")
            };
            if v.is_object() {
                flatten(v, &full, out);
            } else if let Some(s) = v.as_str() {
                out.insert(full, s.to_string());
            }
        }
    }
}

fn parse_catalog(raw: &str) -> HashMap<String, String> {
    let mut out = HashMap::new();
    if let Ok(value) = serde_json::from_str::<Value>(raw) {
        flatten(&value, "", &mut out);
    }
    out
}

fn catalogs() -> &'static Catalogs {
    static CATALOGS: OnceLock<Catalogs> = OnceLock::new();
    CATALOGS.get_or_init(|| Catalogs {
        en: parse_catalog(include_str!("../../../shared-resources/i18n/en.json")),
        th: parse_catalog(include_str!("../../../shared-resources/i18n/th.json")),
        lo: parse_catalog(include_str!("../../../shared-resources/i18n/lo.json")),
    })
}

pub(crate) fn t(lang: PzLang, key: &str) -> String {
    let cats = catalogs();
    let table = match lang {
        PzLang::Lo => &cats.lo,
        PzLang::Th => &cats.th,
        PzLang::En => &cats.en,
    };
    table
        .get(key)
        .or_else(|| cats.en.get(key))
        .cloned()
        .unwrap_or_else(|| key.to_string())
}
