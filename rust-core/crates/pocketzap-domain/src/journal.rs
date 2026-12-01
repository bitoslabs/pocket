use serde::{Deserialize, Serialize};

use crate::error::DomainError;

/// Optional mood tag attached to a private journal entry.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum JournalMood {
    Great,
    Good,
    Neutral,
    Stressed,
    Reflective,
    #[serde(untagged)]
    Custom(String),
}

/// Private journal entry (local-first; synced as encrypted NIP-78 `kind 30078`
/// with `d = "zapjournal:journal:<id>"`).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct JournalEntry {
    pub id: String,
    #[serde(default)]
    pub owner: String,
    pub title: String,
    pub text: String,
    /// Primary tag (legacy compatibility: `personal`, `financial`, `goals`, etc.).
    #[serde(default = "default_tag")]
    pub tag: String,
    #[serde(default)]
    pub tags: Vec<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub mood: Option<JournalMood>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub linked_transaction: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub event_id: Option<String>,
    /// Unix timestamp in seconds (matching Nostr `created_at`).
    #[serde(alias = "created_at", default)]
    pub created_at: i64,
    /// Last-write-wins merge timestamp in milliseconds.
    #[serde(default)]
    pub updated_at: i64,
}

fn default_tag() -> String {
    "personal".to_string()
}

impl JournalEntry {
    pub fn validate(&self) -> Result<(), DomainError> {
        if self.title.trim().is_empty() && self.text.trim().is_empty() {
            return Err(DomainError::Validation(
                "journal entry requires a title or text".into(),
            ));
        }
        Ok(())
    }
}
