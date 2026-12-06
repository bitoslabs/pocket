use serde::{Deserialize, Serialize};
use serde_json::Value;

use crate::serde_helpers::{null_default, null_one_u32};

/// Every entity synced through the durable Outbox and NIP-78 replaceable events.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SyncEntity {
    Transaction,
    Budget,
    Category,
    Recurring,
    Journal,
    Account,
    Asset,
    Preferences,
    Goal,
}

impl SyncEntity {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Transaction => "transaction",
            Self::Budget => "budget",
            Self::Category => "category",
            Self::Recurring => "recurring",
            Self::Journal => "journal",
            Self::Account => "account",
            Self::Asset => "asset",
            Self::Preferences => "preferences",
            Self::Goal => "goal",
        }
    }

    pub fn parse(raw: &str) -> Option<Self> {
        match raw.trim().to_lowercase().as_str() {
            "transaction" => Some(Self::Transaction),
            "budget" => Some(Self::Budget),
            "category" => Some(Self::Category),
            "recurring" => Some(Self::Recurring),
            "journal" => Some(Self::Journal),
            "account" => Some(Self::Account),
            "asset" => Some(Self::Asset),
            "preferences" => Some(Self::Preferences),
            "goal" => Some(Self::Goal),
            _ => None,
        }
    }
}

/// Cross-device synced user preferences (language, privacy, currency, theme, auto-lock).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct SyncedPreferences {
    #[serde(default, deserialize_with = "null_default")]
    pub id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub owner: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub app_lang: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub hide_balances: Option<bool>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub price_currency: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub show_fiat: Option<bool>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub default_unit: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub theme: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub auto_lock_seconds: Option<u32>,
    #[serde(alias = "updated_at", default, deserialize_with = "null_default")]
    pub updated_at: i64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum OutboxOp {
    Upsert,
    Delete,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum OutboxState {
    Pending,
    Done,
    Failed,
}

/// Durable local mutation waiting to be published to Nostr relays.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OutboxEntry {
    pub id: String,
    pub entity: SyncEntity,
    pub entity_id: String,
    pub op: OutboxOp,
    pub owner: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub payload: Option<Value>,
    pub updated_at: i64,
    pub state: OutboxState,
    pub attempts: u32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub next_attempt_at: Option<i64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub last_error: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub event_id: Option<String>,
    pub created_at: i64,
}

/// Version 1 encrypted NIP-78 wire payload matching `apps/web/js/services/sync-service.js`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncEnvelope {
    #[serde(default = "default_envelope_version", deserialize_with = "null_one_u32")]
    pub v: u32,
    pub entity: SyncEntity,
    #[serde(default, deserialize_with = "null_default")]
    pub id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub deleted: bool,
    #[serde(alias = "updated_at", default, deserialize_with = "null_default")]
    pub updated_at: i64,
    #[serde(default)]
    pub data: Option<Value>,
}

fn default_envelope_version() -> u32 {
    SyncEnvelope::VERSION
}

impl SyncEnvelope {
    pub const VERSION: u32 = 1;

    pub fn upsert(entity: SyncEntity, id: String, updated_at: i64, data: Value) -> Self {
        Self {
            v: Self::VERSION,
            entity,
            id,
            deleted: false,
            updated_at,
            data: Some(data),
        }
    }

    pub fn tombstone(entity: SyncEntity, id: String, updated_at: i64) -> Self {
        Self {
            v: Self::VERSION,
            entity,
            id,
            deleted: true,
            updated_at,
            data: None,
        }
    }
}

/// Live sync indicator snapshot exposed to UI layers across all platforms.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncStatusSnapshot {
    pub online: bool,
    pub status: String,
    pub pending: usize,
    #[serde(default)]
    pub failed: usize,
    pub last_synced_at: i64,
    pub error: String,
}
