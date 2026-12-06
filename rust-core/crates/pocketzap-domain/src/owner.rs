use serde::{Deserialize, Serialize};

/// Owner identifier used for local-only unauthenticated workspaces.
pub const GUEST_OWNER: &str = "guest";

/// Workspace ownership scope. Every synced entity is partitioned by owner so
/// a guest workspace and multiple Nostr accounts can share one device safely.
#[derive(Debug, Clone, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(tag = "kind", content = "value", rename_all = "snake_case")]
pub enum OwnerScope {
    Guest,
    Account(String),
}

impl OwnerScope {
    pub fn as_str(&self) -> &str {
        match self {
            Self::Guest => GUEST_OWNER,
            Self::Account(pubkey) => pubkey.as_str(),
        }
    }

    pub fn from_owner_str(owner: &str) -> Self {
        let trimmed = owner.trim();
        if trimmed.is_empty() || trimmed == GUEST_OWNER {
            Self::Guest
        } else {
            Self::Account(trimmed.to_string())
        }
    }

    pub fn is_guest(&self) -> bool {
        matches!(self, Self::Guest)
    }
}

/// Owner visibility rule matching `apps/web/js/core/account.js`:
/// - Guest sees ONLY `owner == "guest"`.
/// - Logged-in account sees its own records PLUS legacy records with `None`/empty owner.
pub fn owner_visible(record_owner: Option<&str>, active_owner: &str) -> bool {
    let normalized = record_owner.map(str::trim).filter(|s| !s.is_empty());
    if active_owner == GUEST_OWNER {
        return normalized == Some(GUEST_OWNER);
    }
    match normalized {
        None => true, // Legacy unowned record belongs to the logged-in account, never guest
        Some(owner) => owner == active_owner,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn guest_sees_only_guest_records() {
        assert!(owner_visible(Some(GUEST_OWNER), GUEST_OWNER));
        assert!(!owner_visible(None, GUEST_OWNER));
        assert!(!owner_visible(Some("npub_alice"), GUEST_OWNER));
    }

    #[test]
    fn account_sees_own_and_legacy_records() {
        assert!(owner_visible(Some("pubkey_a"), "pubkey_a"));
        assert!(owner_visible(None, "pubkey_a"));
        assert!(owner_visible(Some(""), "pubkey_a"));
        assert!(!owner_visible(Some(GUEST_OWNER), "pubkey_a"));
        assert!(!owner_visible(Some("pubkey_b"), "pubkey_a"));
    }
}
