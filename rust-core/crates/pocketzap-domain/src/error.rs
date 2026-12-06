use serde::{Deserialize, Serialize};
use thiserror::Error;

/// Canonical domain validation & business-rule error across all platforms.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, Error)]
#[serde(tag = "code", content = "message", rename_all = "snake_case")]
pub enum DomainError {
    #[error("validation failed: {0}")]
    Validation(String),
    #[error("cross-currency transfer is not allowed ({from} -> {to})")]
    CrossCurrencyTransfer { from: String, to: String },
    #[error("insufficient asset quantity: requested {requested}, available {available}")]
    InsufficientAssetQuantity {
        requested: String,
        available: String,
    },
    #[error("record not found: {0}")]
    NotFound(String),
    #[error("invalid nostr d-tag: {0}")]
    InvalidDTag(String),
}
