//! `pocketzap-nostr`: Nostr event codec (NIP-78 replaceable app-data, kind 9735 Zap receipt
//! parsing, BOLT11 sats extraction, and canonical relay defaults).

use pocketzap_domain::{
    build_d_tag, CurrencyCode, NostrKind, OutboxEntry, OutboxOp, SyncEnvelope, Transaction, TxType,
    APP_TAG,
};
use serde::{Deserialize, Serialize};
use serde_json::Value;

/// Default PocketZap Nostr relays matching `apps/web/js/config.js`.
pub const DEFAULT_RELAYS: &[&str] = &[
    "wss://nostr-01.yakihonne.com",
    "wss://relay.bitos.space",
    "wss://relay.damus.io",
    "wss://nos.lol",
];

/// Unsigned Nostr event ready for signing by local key, NIP-07, or NIP-46 remote signer.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct UnsignedNostrEvent {
    pub kind: u16,
    pub pubkey: String,
    pub created_at: i64,
    pub tags: Vec<Vec<String>>,
    pub content: String,
}

/// Build the canonical v1 `SyncEnvelope` from an `OutboxEntry`.
pub fn build_sync_envelope(entry: &OutboxEntry) -> SyncEnvelope {
    match entry.op {
        OutboxOp::Delete => {
            SyncEnvelope::tombstone(entry.entity, entry.entity_id.clone(), entry.updated_at)
        }
        OutboxOp::Upsert => SyncEnvelope::upsert(
            entry.entity,
            entry.entity_id.clone(),
            entry.updated_at,
            entry.payload.clone().unwrap_or(Value::Null),
        ),
    }
}

/// Build a NIP-78 (`kind 30078`) parameterized-replaceable app-data event using
/// pre-encrypted content (NIP-04 / NIP-44).
pub fn build_app_data_event(
    entry: &OutboxEntry,
    owner_pubkey: &str,
    encrypted_content: String,
    now_secs: i64,
) -> UnsignedNostrEvent {
    let d_tag = build_d_tag(entry.entity, &entry.entity_id);
    UnsignedNostrEvent {
        kind: NostrKind::AppData.as_u16(),
        pubkey: owner_pubkey.to_string(),
        created_at: now_secs,
        tags: vec![
            vec!["d".into(), d_tag],
            vec!["app".into(), APP_TAG.into()],
        ],
        content: encrypted_content,
    }
}

/// Extract whole satoshis from a BOLT11 Lightning invoice string (e.g. `lnbc100n1...` -> `10`).
pub fn parse_bolt11_sats(bolt11: &str) -> Option<i64> {
    let lower = bolt11.trim().to_lowercase();
    let rest = lower.strip_prefix("lnbc")?;
    let digits_len = rest.bytes().take_while(|b| b.is_ascii_digit()).count();
    if digits_len == 0 {
        return None;
    }
    let raw_amount: f64 = rest[..digits_len].parse().ok()?;
    let multiplier = rest.as_bytes().get(digits_len).copied().map(char::from);

    let millisats = match multiplier {
        Some('m') => raw_amount * 100_000_000.0,
        Some('u') => raw_amount * 100_000.0,
        Some('n') => raw_amount * 100.0,
        Some('p') => raw_amount * 0.1,
        Some('1') | None => raw_amount * 100_000_000_000.0,
        _ => return None,
    };
    Some((millisats / 1000.0).floor() as i64)
}

/// Parse an inbound Nostr kind 9735 Zap receipt into a PocketZap `Transaction`.
pub fn parse_zap_receipt(
    event_id: &str,
    created_at: i64,
    tags: &[Vec<String>],
    user_pubkey: &str,
) -> Option<Transaction> {
    let mut recipient: Option<String> = None;
    let mut bolt11: Option<String> = None;
    let mut preimage: Option<String> = None;
    let mut description_raw: Option<String> = None;
    let mut linked_event_id: Option<String> = None;
    let mut relay: Option<String> = None;

    for tag in tags {
        if tag.len() < 2 {
            continue;
        }
        match tag[0].as_str() {
            "p" if recipient.is_none() => recipient = Some(tag[1].clone()),
            "bolt11" => bolt11 = Some(tag[1].clone()),
            "preimage" => preimage = Some(tag[1].clone()),
            "description" => description_raw = Some(tag[1].clone()),
            "e" if linked_event_id.is_none() => linked_event_id = Some(tag[1].clone()),
            "relay" => relay = Some(tag[1].clone()),
            _ => {}
        }
    }

    let sats = parse_bolt11_sats(bolt11.as_deref()?)?;
    if sats <= 0 {
        return None;
    }

    let (sender_pubkey, description) = description_raw
        .as_deref()
        .and_then(|raw| serde_json::from_str::<Value>(raw).ok())
        .map(|v| {
            let sp = v.get("pubkey").and_then(Value::as_str).map(String::from);
            let content = v
                .get("content")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
                .map(String::from);
            (sp, content)
        })
        .unwrap_or((None, None));

    let tx_type = if recipient.as_deref() == Some(user_pubkey) {
        TxType::Income
    } else {
        TxType::Expense
    };

    Some(Transaction {
        id: event_id.to_string(),
        owner: user_pubkey.to_string(),
        tx_type,
        amount: sats as f64,
        unit: CurrencyCode::Sats,
        fiat_amount: None,
        fiat_currency: None,
        sats_amount: Some(sats),
        description,
        category: None,
        direction: None,
        account_id: None,
        from_account_id: None,
        to_account_id: None,
        asset_id: None,
        asset_quantity: None,
        sender: Some(sender_pubkey.clone().unwrap_or_else(|| "Anonymous".into())),
        sender_pubkey,
        recipient,
        bolt11,
        preimage,
        event_id: linked_event_id,
        relay,
        is_manual: false,
        created_at,
        updated_at: created_at * 1000,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_bolt11_multipliers() {
        assert_eq!(parse_bolt11_sats("lnbc10u1p0..."), Some(1_000));
        assert_eq!(parse_bolt11_sats("lnbc250n1p0..."), Some(25));
        assert_eq!(parse_bolt11_sats("lnbc1m1p0..."), Some(100_000));
        assert_eq!(parse_bolt11_sats("invalid"), None);
    }

    #[test]
    fn parses_inbound_zap_receipt() {
        let tags = vec![
            vec!["p".into(), "alice_pk".into()],
            vec!["bolt11".into(), "lnbc210n1p0xyz".into()],
            vec![
                "description".into(),
                r#"{"pubkey":"bob_pk","content":"Great journal!"}"#.into(),
            ],
        ];
        let tx = parse_zap_receipt("ev_9735", 1_700_000_000, &tags, "alice_pk").unwrap();
        assert_eq!(tx.tx_type, TxType::Income);
        assert_eq!(tx.amount, 21.0);
        assert_eq!(tx.sats_amount, Some(21));
        assert_eq!(tx.description.as_deref(), Some("Great journal!"));
        assert_eq!(tx.sender_pubkey.as_deref(), Some("bob_pk"));
    }
}
