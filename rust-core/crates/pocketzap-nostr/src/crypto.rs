//! Real Nostr cryptography shared by every native app: BIP-340 Schnorr signing,
//! NIP-19 key encoding (`nsec` / `npub`), NIP-04 (legacy DM) and NIP-44 v2
//! encryption. Web parity: the PWA signs through NIP-07 / NIP-46; native apps
//! use this module with the key held in the platform Keychain / Keystore.

use nostr::error::Error as NostrError;
use nostr::event::{Event, EventBuilder, FinalizeEvent, Kind, Tag};
use nostr::key::{Keys, PublicKey};
use nostr::nips::nip04;
use nostr::nips::nip19::ToBech32;
use nostr::nips::nip44::{self, Version};
use nostr::types::Timestamp;
use serde::{Deserialize, Serialize};
use thiserror::Error;

#[derive(Debug, Error)]
pub enum CryptoError {
    #[error("nostr error: {0}")]
    Nostr(String),
    #[error("invalid public key: {0}")]
    InvalidPublicKey(String),
    #[error("invalid secret key: {0}")]
    InvalidSecretKey(String),
    #[error("serialization error: {0}")]
    Serde(#[from] serde_json::Error),
}

impl From<NostrError> for CryptoError {
    fn from(err: NostrError) -> Self {
        Self::Nostr(err.to_string())
    }
}

/// Public account descriptor handed back to native UI layers. `nsec` is only
/// populated by [`NostrSigner::generate`] so a freshly generated key can be
/// shown once and stored in the platform secure vault.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountInfo {
    pub pubkey: String,
    pub npub: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub nsec: Option<String>,
}

/// Encryption scheme selector exposed across the FFI boundary.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EncryptionScheme {
    /// Matches `apps/web/js/services/auth-service.js` (NIP-04).
    #[default]
    Nip04,
    Nip44,
}


/// Common signing/encryption interface implemented by local keys and NIP-46
/// remote signers. Keeping this in one trait lets sync, journal, and backup
/// code use either backend without duplicating logic.
pub trait EventSigner {
    fn public_key_hex(&self) -> String;
    fn npub(&self) -> String;
    fn sign_event(
        &self,
        kind: u16,
        created_at: i64,
        tags: Vec<Vec<String>>,
        content: String,
    ) -> Result<Event, CryptoError>;
    fn encrypt(
        &self,
        recipient_hex: &str,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError>;
    fn decrypt(
        &self,
        sender_hex: &str,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError>;
    fn encrypt_to_self(
        &self,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        self.encrypt(&self.public_key_hex(), plaintext, scheme)
    }
    fn decrypt_from_self(
        &self,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        self.decrypt(&self.public_key_hex(), ciphertext, scheme)
    }
    fn account_info(&self) -> AccountInfo;

    fn sign_event_json(&self, template: &serde_json::Value) -> Result<String, CryptoError> {
        let kind = template
            .get("kind")
            .and_then(serde_json::Value::as_u64)
            .unwrap_or(30078) as u16;
        let created_at = template
            .get("created_at")
            .and_then(serde_json::Value::as_i64)
            .unwrap_or_else(now_secs);
        let content = template
            .get("content")
            .and_then(serde_json::Value::as_str)
            .unwrap_or_default()
            .to_string();
        let tags = template
            .get("tags")
            .and_then(serde_json::Value::as_array)
            .map(|rows| {
                rows.iter()
                    .filter_map(|row| row.as_array())
                    .map(|row| {
                        row.iter()
                            .filter_map(|v| v.as_str().map(str::to_string))
                            .collect::<Vec<String>>()
                    })
                    .filter(|row| !row.is_empty())
                    .collect::<Vec<Vec<String>>>()
            })
            .unwrap_or_default();
        let event = self.sign_event(kind, created_at, tags, content)?;
        Ok(event.as_json())
    }
}

/// In-process Nostr identity. Never written to SQLite; callers persist the
/// secret in Keychain / Keystore / Credential Manager / Secret Service.
pub struct NostrSigner {
    keys: Keys,
}

impl NostrSigner {
    /// Generate a brand new BIP-340 keypair.
    pub fn generate() -> Self {
        Self {
            keys: Keys::generate(),
        }
    }

    /// Parse a secret key from either hex (`64` chars) or NIP-19 `nsec`.
    pub fn from_secret(secret: &str) -> Result<Self, CryptoError> {
        let trimmed = secret.trim();
        let keys =
            Keys::parse(trimmed).map_err(|e| CryptoError::InvalidSecretKey(e.to_string()))?;
        Ok(Self { keys })
    }

    pub fn public_key_hex(&self) -> String {
        self.keys.public_key().to_hex()
    }

    pub fn npub(&self) -> String {
        self.keys
            .public_key()
            .to_bech32()
            .unwrap_or_else(|_| self.keys.public_key().to_hex())
    }

    pub fn nsec(&self) -> String {
        self.keys
            .secret_key()
            .to_bech32()
            .unwrap_or_else(|_| self.keys.secret_key().to_secret_hex())
    }

    pub fn account_info(&self) -> AccountInfo {
        AccountInfo {
            pubkey: self.public_key_hex(),
            npub: self.npub(),
            nsec: None,
        }
    }

    pub fn generated_account_info(&self) -> AccountInfo {
        AccountInfo {
            pubkey: self.public_key_hex(),
            npub: self.npub(),
            nsec: Some(self.nsec()),
        }
    }

    fn recipient(&self, hex: &str) -> Result<PublicKey, CryptoError> {
        PublicKey::parse(hex.trim()).map_err(|e| CryptoError::InvalidPublicKey(e.to_string()))
    }

    pub fn encrypt(
        &self,
        recipient_hex: &str,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        let recipient = self.recipient(recipient_hex)?;
        match scheme {
            EncryptionScheme::Nip04 => Ok(nip04::encrypt(
                self.keys.secret_key(),
                &recipient,
                plaintext,
            )?),
            EncryptionScheme::Nip44 => Ok(nip44::encrypt(
                self.keys.secret_key(),
                &recipient,
                plaintext,
                Version::V2,
            )?),
        }
    }

    pub fn decrypt(
        &self,
        sender_hex: &str,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        let sender = self.recipient(sender_hex)?;
        match scheme {
            EncryptionScheme::Nip04 => {
                Ok(nip04::decrypt(self.keys.secret_key(), &sender, ciphertext)?)
            }
            EncryptionScheme::Nip44 => {
                Ok(nip44::decrypt(self.keys.secret_key(), &sender, ciphertext)?)
            }
        }
    }

    /// Encrypt to self (used for NIP-78 private records and the journal).
    pub fn encrypt_to_self(
        &self,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        self.encrypt(&self.public_key_hex(), plaintext, scheme)
    }

    pub fn decrypt_from_self(
        &self,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        self.decrypt(&self.public_key_hex(), ciphertext, scheme)
    }

    /// Build and sign a Nostr event (BIP-340 Schnorr). Tags are `[["d","..."], ...]`.
    pub fn sign_event(
        &self,
        kind: u16,
        created_at: i64,
        tags: Vec<Vec<String>>,
        content: String,
    ) -> Result<Event, CryptoError> {
        let parsed_tags = tags
            .into_iter()
            .filter(|t| !t.is_empty())
            .map(|t| Tag::parse(t).map_err(CryptoError::from))
            .collect::<Result<Vec<Tag>, CryptoError>>()?;

        let created = Timestamp::from(created_at.max(0) as u64);
        EventBuilder::new(Kind::from_u16(kind), content)
            .custom_created_at(created)
            .tags(parsed_tags)
            .finalize(&self.keys)
            .map_err(CryptoError::from)
    }

    /// Sign a JSON event template (`{kind, created_at, tags, content}`).
    pub fn sign_event_json(&self, template: &serde_json::Value) -> Result<String, CryptoError> {
        let kind = template
            .get("kind")
            .and_then(serde_json::Value::as_u64)
            .unwrap_or(30078) as u16;
        let created_at = template
            .get("created_at")
            .and_then(serde_json::Value::as_i64)
            .unwrap_or_else(now_secs);
        let content = template
            .get("content")
            .and_then(serde_json::Value::as_str)
            .unwrap_or_default()
            .to_string();
        let tags = template
            .get("tags")
            .and_then(serde_json::Value::as_array)
            .map(|rows| {
                rows.iter()
                    .filter_map(|row| row.as_array())
                    .map(|row| {
                        row.iter()
                            .filter_map(|v| v.as_str().map(str::to_string))
                            .collect::<Vec<String>>()
                    })
                    .filter(|row| !row.is_empty())
                    .collect::<Vec<Vec<String>>>()
            })
            .unwrap_or_default();

        let event = self.sign_event(kind, created_at, tags, content)?;
        Ok(event.as_json())
    }
}


impl EventSigner for NostrSigner {
    fn public_key_hex(&self) -> String {
        NostrSigner::public_key_hex(self)
    }

    fn npub(&self) -> String {
        NostrSigner::npub(self)
    }

    fn sign_event(
        &self,
        kind: u16,
        created_at: i64,
        tags: Vec<Vec<String>>,
        content: String,
    ) -> Result<Event, CryptoError> {
        NostrSigner::sign_event(self, kind, created_at, tags, content)
    }

    fn encrypt(
        &self,
        recipient_hex: &str,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        NostrSigner::encrypt(self, recipient_hex, plaintext, scheme)
    }

    fn decrypt(
        &self,
        sender_hex: &str,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        NostrSigner::decrypt(self, sender_hex, ciphertext, scheme)
    }

    fn encrypt_to_self(
        &self,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        NostrSigner::encrypt_to_self(self, plaintext, scheme)
    }

    fn decrypt_from_self(
        &self,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        NostrSigner::decrypt_from_self(self, ciphertext, scheme)
    }

    fn account_info(&self) -> AccountInfo {
        NostrSigner::account_info(self)
    }
}

/// Current Unix time in seconds (Nostr `created_at`).
pub fn now_secs() -> i64 {
    use std::time::{SystemTime, UNIX_EPOCH};
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

/// Current Unix time in milliseconds (record `updatedAt`).
pub fn now_ms() -> i64 {
    use std::time::{SystemTime, UNIX_EPOCH};
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn generates_keys_and_roundtrips_nip04() {
        let alice = NostrSigner::generate();
        let bob = NostrSigner::generate();
        let nsec = alice.nsec();
        let restored = NostrSigner::from_secret(&nsec).unwrap();
        assert_eq!(restored.public_key_hex(), alice.public_key_hex());

        let cipher = alice
            .encrypt(&bob.public_key_hex(), "hello zap", EncryptionScheme::Nip04)
            .unwrap();
        let plain = bob
            .decrypt(&alice.public_key_hex(), &cipher, EncryptionScheme::Nip04)
            .unwrap();
        assert_eq!(plain, "hello zap");
    }

    #[test]
    fn roundtrips_nip44() {
        let alice = NostrSigner::generate();
        let bob = NostrSigner::generate();
        let cipher = alice
            .encrypt(
                &bob.public_key_hex(),
                "nip44 secret",
                EncryptionScheme::Nip44,
            )
            .unwrap();
        let plain = bob
            .decrypt(&alice.public_key_hex(), &cipher, EncryptionScheme::Nip44)
            .unwrap();
        assert_eq!(plain, "nip44 secret");
    }

    #[test]
    fn signs_verifiable_event() {
        let signer = NostrSigner::generate();
        let event = signer
            .sign_event(
                30078,
                1_700_000_000,
                vec![vec!["d".into(), "zapjournal:journal:1".into()]],
                "{}".into(),
            )
            .unwrap();
        assert_eq!(event.kind, Kind::from_u16(30078));
        assert!(event.verify().is_ok());
        assert_eq!(event.pubkey.to_hex(), signer.public_key_hex());
    }
}
