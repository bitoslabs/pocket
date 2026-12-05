//! NIP-47 Nostr Wallet Connect (NWC) client for automatic Lightning payment logging.
//!
//! Connects to any NWC-compatible wallet (Alby, Mutiny, Primal, Zeus, etc.) using a
//! `nostr+walletconnect://` URI, queries `get_balance` and `list_transactions` over
//! `kind 23194` / `kind 23195`, and converts settled Lightning payments into
//! deduplicated PocketZap `Transaction` records.

use std::time::Duration;

use pocketzap_domain::{CurrencyCode, Transaction, TxType};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use thiserror::Error;

use crate::crypto::{now_secs, CryptoError, EncryptionScheme, NostrSigner};
use crate::relay::RelayPool;

pub const NWC_REQUEST_KIND: u16 = 23194;
pub const NWC_RESPONSE_KIND: u16 = 23195;

#[derive(Debug, Error)]
pub enum NwcError {
    #[error("invalid NWC URI: {0}")]
    InvalidUri(String),
    #[error("crypto error: {0}")]
    Crypto(#[from] CryptoError),
    #[error("wallet did not respond within timeout")]
    Timeout,
    #[error("wallet error ({code}): {message}")]
    WalletError { code: String, message: String },
    #[error("malformed NWC response: {0}")]
    MalformedResponse(String),
}

/// Public (non-secret) metadata parsed from a `nostr+walletconnect://` URI.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct NwcInfo {
    pub wallet_pubkey: String,
    pub relays: Vec<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub lud16: Option<String>,
}

/// Parsed NWC connection holding the ephemeral client secret.
/// Never serialize or persist this struct in plaintext SQLite or NIP-78 sync.
#[derive(Debug, Clone)]
pub struct NwcConnection {
    pub wallet_pubkey: String,
    pub relays: Vec<String>,
    secret_hex: String,
    pub lud16: Option<String>,
}

/// Single Lightning payment returned by NIP-47 `list_transactions`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct NwcTransaction {
    #[serde(rename = "type", default)]
    pub tx_type: String,
    #[serde(default)]
    pub amount: i64,
    #[serde(default)]
    pub fees_paid: i64,
    #[serde(default)]
    pub description: Option<String>,
    #[serde(default)]
    pub payment_hash: String,
    #[serde(default)]
    pub preimage: Option<String>,
    #[serde(default)]
    pub invoice: Option<String>,
    #[serde(default)]
    pub created_at: i64,
    #[serde(default)]
    pub settled_at: Option<i64>,
}

impl NwcConnection {
    /// Parse a `nostr+walletconnect://<wallet_pubkey>?relay=...&secret=...` URI.
    pub fn parse(raw_uri: &str) -> Result<Self, NwcError> {
        let trimmed = raw_uri.trim();
        let rest = trimmed
            .strip_prefix("nostr+walletconnect://")
            .ok_or_else(|| NwcError::InvalidUri("must start with nostr+walletconnect://".into()))?;

        let (pubkey_part, query_part) = rest
            .split_once('?')
            .ok_or_else(|| NwcError::InvalidUri("missing query parameters".into()))?;

        let wallet_pubkey = pubkey_part.trim().trim_end_matches('/').to_lowercase();
        if wallet_pubkey.len() != 64 || !wallet_pubkey.bytes().all(|b| b.is_ascii_hexdigit()) {
            return Err(NwcError::InvalidUri(
                "wallet pubkey must be 64-character hex".into(),
            ));
        }

        let mut relays = Vec::new();
        let mut secret_hex: Option<String> = None;
        let mut lud16: Option<String> = None;

        for pair in query_part.split('&') {
            if pair.is_empty() {
                continue;
            }
            let (k, v) = pair.split_once('=').unwrap_or((pair, ""));
            let value = percent_decode(v);
            match k {
                "relay" => {
                    let clean = value.trim().to_string();
                    if (clean.starts_with("wss://") || clean.starts_with("ws://"))
                        && !relays.contains(&clean)
                    {
                        relays.push(clean);
                    }
                }
                "secret" => {
                    let clean = value.trim().to_lowercase();
                    if !clean.is_empty() {
                        secret_hex = Some(clean);
                    }
                }
                "lud16" => {
                    let clean = value.trim().to_string();
                    if !clean.is_empty() {
                        lud16 = Some(clean);
                    }
                }
                _ => {}
            }
        }

        if relays.is_empty() {
            return Err(NwcError::InvalidUri("missing wss:// relay parameter".into()));
        }
        let secret_hex =
            secret_hex.ok_or_else(|| NwcError::InvalidUri("missing secret parameter".into()))?;
        // Validate secret key immediately.
        let _ = NostrSigner::from_secret(&secret_hex)?;

        Ok(Self {
            wallet_pubkey,
            relays,
            secret_hex,
            lud16,
        })
    }

    pub fn info(&self) -> NwcInfo {
        NwcInfo {
            wallet_pubkey: self.wallet_pubkey.clone(),
            relays: self.relays.clone(),
            lud16: self.lud16.clone(),
        }
    }

    /// Execute a NIP-47 RPC request (`kind 23194`) and await the `kind 23195` reply.
    pub fn request(
        &self,
        method: &str,
        params: Value,
        timeout: Duration,
    ) -> Result<Value, NwcError> {
        let signer = NostrSigner::from_secret(&self.secret_hex)?;
        let body = json!({
            "method": method,
            "params": params,
        })
        .to_string();
        let encrypted = signer.encrypt(&self.wallet_pubkey, &body, EncryptionScheme::Nip04)?;
        let req_event = signer.sign_event(
            NWC_REQUEST_KIND,
            now_secs(),
            vec![vec!["p".into(), self.wallet_pubkey.clone()]],
            encrypted,
        )?;
        let req_id = req_event.id.to_hex();
        let req_json: Value = serde_json::from_str(&req_event.as_json())
            .map_err(|e| NwcError::MalformedResponse(e.to_string()))?;

        let filter = json!({
            "kinds": [NWC_RESPONSE_KIND],
            "authors": [self.wallet_pubkey],
            "#p": [signer.public_key_hex()],
            "#e": [req_id],
        });

        let pool = RelayPool::with_timeout(self.relays.clone(), timeout);
        let replies = pool.publish_and_listen(&req_json, &filter, timeout);
        let Some(reply) = replies.into_iter().next() else {
            return Err(NwcError::Timeout);
        };
        let content = reply
            .get("content")
            .and_then(Value::as_str)
            .ok_or_else(|| NwcError::MalformedResponse("missing content".into()))?;
        let plaintext = signer
            .decrypt(&self.wallet_pubkey, content, EncryptionScheme::Nip04)
            .or_else(|_| signer.decrypt(&self.wallet_pubkey, content, EncryptionScheme::Nip44))?;
        let parsed: Value = serde_json::from_str(&plaintext)
            .map_err(|e| NwcError::MalformedResponse(e.to_string()))?;

        if let Some(err) = parsed.get("error").filter(|v| !v.is_null()) {
            return Err(NwcError::WalletError {
                code: err
                    .get("code")
                    .and_then(Value::as_str)
                    .unwrap_or("OTHER")
                    .to_string(),
                message: err
                    .get("message")
                    .and_then(Value::as_str)
                    .unwrap_or("wallet rejected request")
                    .to_string(),
            });
        }

        Ok(parsed.get("result").cloned().unwrap_or(Value::Null))
    }

    /// Fetch the wallet's Lightning balance in whole satoshis.
    pub fn get_balance_sats(&self) -> Result<i64, NwcError> {
        let result = self.request("get_balance", json!({}), Duration::from_secs(10))?;
        let msats = result.get("balance").and_then(Value::as_i64).unwrap_or(0);
        Ok(msats / 1000)
    }

    /// Fetch recent settled Lightning payments via NIP-47 `list_transactions`.
    pub fn list_transactions(
        &self,
        limit: u32,
        from: Option<i64>,
    ) -> Result<Vec<NwcTransaction>, NwcError> {
        let mut params = json!({
            "limit": limit.clamp(1, 100),
            "unpaid": false,
        });
        if let Some(from_ts) = from.filter(|&ts| ts > 0) {
            params["from"] = json!(from_ts);
        }
        let result = self.request("list_transactions", params, Duration::from_secs(12))?;
        let Some(rows) = result.get("transactions").and_then(Value::as_array) else {
            return Ok(Vec::new());
        };
        let mut out = Vec::with_capacity(rows.len());
        for row in rows {
            if let Ok(tx) = serde_json::from_value::<NwcTransaction>(row.clone()) {
                out.push(tx);
            }
        }
        Ok(out)
    }
}

/// Convert a settled NIP-47 transaction into a deduplicated PocketZap `Transaction`.
pub fn nwc_tx_to_transaction(
    nwc_tx: &NwcTransaction,
    owner: &str,
    account_id: Option<&str>,
) -> Option<Transaction> {
    let sats = nwc_tx.amount / 1000;
    if sats <= 0 {
        return None;
    }
    let hash = nwc_tx.payment_hash.trim();
    if hash.is_empty() {
        return None;
    }
    let tx_type = if nwc_tx.tx_type.eq_ignore_ascii_case("incoming") {
        TxType::Income
    } else {
        TxType::Expense
    };
    let ts_secs = nwc_tx.settled_at.unwrap_or(nwc_tx.created_at);
    let ts_ms = if ts_secs > 10_000_000_000 {
        ts_secs
    } else {
        ts_secs.saturating_mul(1000)
    };

    Some(Transaction {
        id: format!("nwc_{hash}"),
        owner: owner.to_string(),
        tx_type,
        amount: sats as f64,
        unit: CurrencyCode::Sats,
        fiat_amount: None,
        fiat_currency: None,
        sats_amount: Some(sats),
        description: nwc_tx
            .description
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(String::from),
        category: None,
        direction: None,
        account_id: account_id.filter(|s| !s.trim().is_empty()).map(String::from),
        from_account_id: None,
        to_account_id: None,
        target_amount: None,
        asset_id: None,
        asset_quantity: None,
        tags: vec!["nwc".to_string()],
        attachment_url: None,
        sender: None,
        sender_pubkey: None,
        recipient: None,
        bolt11: nwc_tx.invoice.clone(),
        preimage: nwc_tx.preimage.clone(),
        event_id: None,
        relay: None,
        is_manual: false,
        created_at: ts_ms,
        updated_at: ts_ms,
    })
}

fn percent_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            if let (Some(hi), Some(lo)) = (hex_val(bytes[i + 1]), hex_val(bytes[i + 2])) {
                out.push((hi << 4) | lo);
                i += 3;
                continue;
            }
        } else if bytes[i] == b'+' {
            out.push(b' ');
            i += 1;
            continue;
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

fn hex_val(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_nwc_uri_and_converts_transaction() {
        let signer = NostrSigner::generate();
        let wallet_pk = "a".repeat(64);
        let secret = "1".repeat(64);
        let uri = format!(
            "nostr+walletconnect://{wallet_pk}?relay=wss%3A%2F%2Frelay.getalby.com%2Fv1&secret={secret}&lud16=jan%40getalby.com"
        );
        let conn = NwcConnection::parse(&uri).unwrap();
        let info = conn.info();
        assert_eq!(info.wallet_pubkey, wallet_pk);
        assert_eq!(info.relays, vec!["wss://relay.getalby.com/v1"]);
        assert_eq!(info.lud16.as_deref(), Some("jan@getalby.com"));

        let nwc_tx = NwcTransaction {
            tx_type: "incoming".into(),
            amount: 21_000,
            fees_paid: 0,
            description: Some("Coffee zap".into()),
            payment_hash: "deadbeef1234".into(),
            preimage: Some("pre_abc".into()),
            invoice: Some("lnbc210n1...".into()),
            created_at: 1_700_000_000,
            settled_at: Some(1_700_000_005),
        };
        let tx = nwc_tx_to_transaction(&nwc_tx, &signer.public_key_hex(), Some("acc_ln")).unwrap();
        assert_eq!(tx.id, "nwc_deadbeef1234");
        assert_eq!(tx.tx_type, TxType::Income);
        assert_eq!(tx.amount, 21.0);
        assert_eq!(tx.sats_amount, Some(21));
        assert_eq!(tx.account_id.as_deref(), Some("acc_ln"));
        assert_eq!(tx.tags, vec!["nwc"]);
    }
}
