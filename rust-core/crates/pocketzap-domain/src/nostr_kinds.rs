use serde::{Deserialize, Serialize};

use crate::error::DomainError;
use crate::sync_model::SyncEntity;

/// Canonical Nostr `app` tag matching `apps/web/js/services/sync-service.js`.
pub const APP_TAG: &str = "nostr-zap-journal";

/// Canonical NIP-78 `d`-tag namespace prefix (`zapjournal:<entity>:<id>`).
pub const D_TAG_PREFIX: &str = "zapjournal";

/// Nostr event kinds used by PocketZap across all platforms.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[repr(u16)]
pub enum NostrKind {
    Metadata = 0,
    TextNote = 1,
    EncryptedDm = 4,
    Delete = 5,
    ZapRequest = 9734,
    ZapReceipt = 9735,
    RelayList = 10002,
    AppData = 30078,
}

impl NostrKind {
    pub fn as_u16(self) -> u16 {
        self as u16
    }
}

/// Build canonical NIP-78 `d` tag: `zapjournal:<entity>:<id>`.
pub fn build_d_tag(entity: SyncEntity, id: &str) -> String {
    format!("{D_TAG_PREFIX}:{}:{id}", entity.as_str())
}

/// Parse a NIP-78 `d` tag back into `(SyncEntity, id)`.
pub fn parse_d_tag(d_tag: &str) -> Result<(SyncEntity, String), DomainError> {
    let mut parts = d_tag.splitn(3, ':');
    let prefix = parts.next().unwrap_or("");
    let entity_str = parts.next().unwrap_or("");
    let id = parts.next().unwrap_or("");

    if prefix != D_TAG_PREFIX || id.trim().is_empty() {
        return Err(DomainError::InvalidDTag(d_tag.to_string()));
    }
    let entity =
        SyncEntity::parse(entity_str).ok_or_else(|| DomainError::InvalidDTag(d_tag.to_string()))?;
    Ok((entity, id.to_string()))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn d_tag_roundtrip_matches_web() {
        let d = build_d_tag(SyncEntity::Journal, "journal_abc123");
        assert_eq!(d, "zapjournal:journal:journal_abc123");
        let (entity, id) = parse_d_tag(&d).unwrap();
        assert_eq!(entity, SyncEntity::Journal);
        assert_eq!(id, "journal_abc123");
    }

    #[test]
    fn invalid_d_tag_rejected() {
        assert!(parse_d_tag("other:journal:1").is_err());
        assert!(parse_d_tag("zapjournal:unknown:1").is_err());
        assert!(parse_d_tag("zapjournal:journal:").is_err());
    }
}
