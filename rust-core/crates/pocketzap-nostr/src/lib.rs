//! `pocketzap-nostr`: Nostr event codec (NIP-78 replaceable app-data, kind 9735 Zap receipt
//! parsing, BOLT11 sats extraction), real Schnorr/NIP-04/NIP-44 crypto, a live
//! WebSocket relay pool, and the BTC ⇄ fiat price service.

pub mod crypto;
pub mod nip46;
pub mod nwc;
pub mod price;
pub mod relay;

pub use crypto::{
    now_ms, now_secs, AccountInfo, CryptoError, EncryptionScheme, EventSigner, NostrSigner,
};
pub use nip46::{NostrConnectPending, RemoteSigner, RemoteSignerSession};
pub use nwc::{nwc_tx_to_transaction, NwcConnection, NwcError, NwcInfo, NwcTransaction};
pub use price::{fetch_btc_rate, fetch_btc_usd, fetch_usd_fx, PriceError, PriceQuote};
pub use relay::{RelayError, RelayPool, RelayPublishResult, RelayStatus};

use pocketzap_domain::{
    build_d_tag, CurrencyCode, NostrKind, OutboxEntry, OutboxOp, SyncEntity, SyncEnvelope,
    Transaction, TxType, APP_TAG,
};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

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
        tags: vec![vec!["d".into(), d_tag], vec!["app".into(), APP_TAG.into()]],
        content: encrypted_content,
    }
}

/// Signer backend used by the shared engine. Local keys sign in-process; the
/// NIP-46 backend delegates every operation to the user's remote signer.
pub enum SignerBackend {
    Local(NostrSigner),
    Remote(RemoteSigner),
}

impl SignerBackend {
    pub fn account_info(&self) -> AccountInfo {
        match self {
            Self::Local(signer) => signer.account_info(),
            Self::Remote(signer) => signer.account_info(),
        }
    }

    pub fn remote_session(&self) -> Option<RemoteSignerSession> {
        match self {
            Self::Local(_) => None,
            Self::Remote(signer) => Some(signer.session()),
        }
    }

    pub fn is_remote(&self) -> bool {
        matches!(self, Self::Remote(_))
    }
}

impl EventSigner for SignerBackend {
    fn public_key_hex(&self) -> String {
        match self {
            Self::Local(signer) => signer.public_key_hex(),
            Self::Remote(signer) => signer.public_key_hex(),
        }
    }

    fn npub(&self) -> String {
        match self {
            Self::Local(signer) => signer.npub(),
            Self::Remote(signer) => signer.npub(),
        }
    }

    fn sign_event(
        &self,
        kind: u16,
        created_at: i64,
        tags: Vec<Vec<String>>,
        content: String,
    ) -> Result<nostr::event::Event, CryptoError> {
        match self {
            Self::Local(signer) => signer.sign_event(kind, created_at, tags, content),
            Self::Remote(signer) => signer.sign_event(kind, created_at, tags, content),
        }
    }

    fn encrypt(
        &self,
        recipient_hex: &str,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        match self {
            Self::Local(signer) => signer.encrypt(recipient_hex, plaintext, scheme),
            Self::Remote(signer) => signer.encrypt(recipient_hex, plaintext, scheme),
        }
    }

    fn decrypt(
        &self,
        sender_hex: &str,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        match self {
            Self::Local(signer) => signer.decrypt(sender_hex, ciphertext, scheme),
            Self::Remote(signer) => signer.decrypt(sender_hex, ciphertext, scheme),
        }
    }

    fn encrypt_to_self(
        &self,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        match self {
            Self::Local(signer) => signer.encrypt_to_self(plaintext, scheme),
            Self::Remote(signer) => signer.encrypt_to_self(plaintext, scheme),
        }
    }

    fn decrypt_from_self(
        &self,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        match self {
            Self::Local(signer) => signer.decrypt_from_self(ciphertext, scheme),
            Self::Remote(signer) => signer.decrypt_from_self(ciphertext, scheme),
        }
    }

    fn account_info(&self) -> AccountInfo {
        SignerBackend::account_info(self)
    }
}

/// Build, encrypt-to-self, and sign the canonical NIP-78 replaceable event for
/// an outbox entry. Returns the signed event JSON ready for `["EVENT", ...]`.
pub fn build_signed_sync_event<S: EventSigner + ?Sized>(
    entry: &OutboxEntry,
    signer: &S,
    now_secs: i64,
) -> Result<String, CryptoError> {
    let envelope = build_sync_envelope(entry);
    let plaintext = serde_json::to_string(&envelope)?;
    let content = signer.encrypt_to_self(&plaintext, EncryptionScheme::Nip04)?;
    let d_tag = build_d_tag(entry.entity, &entry.entity_id);
    let event = signer.sign_event(
        NostrKind::AppData.as_u16(),
        now_secs,
        vec![vec!["d".into(), d_tag], vec!["app".into(), APP_TAG.into()]],
        content,
    )?;
    Ok(event.as_json())
}

/// Decrypt a remote NIP-78 event's content into a `SyncEnvelope`.
pub fn decrypt_sync_envelope<S: EventSigner + ?Sized>(
    signer: &S,
    content: &str,
    scheme: EncryptionScheme,
) -> Result<SyncEnvelope, CryptoError> {
    let plaintext = signer.decrypt_from_self(content, scheme)?;
    Ok(serde_json::from_str(&plaintext)?)
}

/// Decrypt a remote NIP-78 event's content into a `SyncEnvelope` (trying NIP-04
/// then NIP-44) and fill in `entity`, `id`, `updatedAt`, and `eventId` from the
/// outer Nostr event metadata when omitted by legacy web payloads.
pub fn decrypt_sync_envelope_for_event<S: EventSigner + ?Sized>(
    signer: &S,
    content: &str,
    d_entity: SyncEntity,
    d_id: &str,
    event_created_at: i64,
    event_id: Option<&str>,
) -> Result<SyncEnvelope, CryptoError> {
    let plaintext = signer
        .decrypt_from_self(content, EncryptionScheme::Nip04)
        .or_else(|_| signer.decrypt_from_self(content, EncryptionScheme::Nip44))?;
    let raw: Value = serde_json::from_str(&plaintext)?;

    let v = raw
        .get("v")
        .and_then(Value::as_u64)
        .map(|n| n as u32)
        .unwrap_or(SyncEnvelope::VERSION);
    let entity = raw
        .get("entity")
        .and_then(Value::as_str)
        .and_then(SyncEntity::parse)
        .unwrap_or(d_entity);
    let id = raw
        .get("id")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(d_id)
        .to_string();
    let deleted = raw.get("deleted").and_then(Value::as_bool).unwrap_or(false);
    let updated_at = raw
        .get("updatedAt")
        .or_else(|| raw.get("updated_at"))
        .and_then(Value::as_i64)
        .filter(|&ts| ts > 0)
        .unwrap_or_else(|| event_created_at.saturating_mul(1000));

    let mut data = if deleted {
        None
    } else {
        raw.get("data").cloned()
    };
    if let (Some(Value::Object(map)), Some(ev_id)) = (data.as_mut(), event_id) {
        if !ev_id.is_empty() && !map.contains_key("eventId") {
            map.insert("eventId".into(), Value::String(ev_id.to_string()));
        }
    }

    Ok(SyncEnvelope {
        v,
        entity,
        id,
        deleted,
        updated_at,
        data,
    })
}

/// Extract all event IDs referenced by `["e", ...]` tags in kind 5 deletion events.
pub fn extract_deleted_event_ids(events: &[Value]) -> std::collections::HashSet<String> {
    let mut ids = std::collections::HashSet::new();
    for event in events {
        if event.get("kind").and_then(Value::as_u64) != Some(u64::from(NostrKind::Delete.as_u16())) {
            continue;
        }
        if let Some(tags) = event.get("tags").and_then(Value::as_array) {
            for tag in tags {
                if let Some(row) = tag.as_array() {
                    if row.first().and_then(Value::as_str) == Some("e") {
                        if let Some(id) = row.get(1).and_then(Value::as_str).filter(|s| !s.is_empty())
                        {
                            ids.insert(id.to_string());
                        }
                    }
                }
            }
        }
    }
    ids
}

/// Parse a legacy kind 4 self-DM journal event (pre-NIP-78 web format, matching
/// `apps/web/js/services/journal-service.js`) into a canonical `SyncEnvelope`.
pub fn parse_legacy_journal_dm<S: EventSigner + ?Sized>(
    signer: &S,
    event: &Value,
) -> Option<SyncEnvelope> {
    if event.get("kind").and_then(Value::as_u64) != Some(u64::from(NostrKind::EncryptedDm.as_u16()))
    {
        return None;
    }
    let event_id = event
        .get("id")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())?;
    let created_at = event.get("created_at").and_then(Value::as_i64).unwrap_or(0);
    let content = event.get("content").and_then(Value::as_str)?;

    let tags = event.get("tags").and_then(Value::as_array)?;
    let mut has_app_tag = false;
    let mut tag_list: Vec<String> = Vec::new();
    let mut linked_tx: Option<String> = None;
    let mut client_id: Option<String> = None;

    for tag in tags {
        let Some(row) = tag.as_array() else { continue };
        let key = row.first().and_then(Value::as_str).unwrap_or_default();
        let val = row.get(1).and_then(Value::as_str).unwrap_or_default();
        if val.is_empty() {
            continue;
        }
        match key {
            "app" if val == APP_TAG => has_app_tag = true,
            "t" => {
                if !tag_list.iter().any(|existing| existing == val) {
                    tag_list.push(val.to_string());
                }
            }
            "e" if linked_tx.is_none() => linked_tx = Some(val.to_string()),
            "client" if client_id.is_none() => client_id = Some(val.to_string()),
            _ => {}
        }
    }
    if !has_app_tag {
        return None;
    }

    let plaintext = signer
        .decrypt_from_self(content, EncryptionScheme::Nip04)
        .or_else(|_| signer.decrypt_from_self(content, EncryptionScheme::Nip44))
        .ok()?;

    let parsed: Value =
        serde_json::from_str(&plaintext).unwrap_or_else(|_| json!({ "text": plaintext }));

    let title = parsed
        .get("title")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .unwrap_or("Untitled")
        .to_string();
    let text = parsed
        .get("text")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let mood = parsed.get("mood").cloned().filter(|v| !v.is_null());
    let updated_at_secs = parsed
        .get("updated_at")
        .and_then(Value::as_i64)
        .filter(|&ts| ts > 0)
        .unwrap_or(created_at);
    let updated_at_ms = if updated_at_secs > 10_000_000_000 {
        updated_at_secs
    } else {
        updated_at_secs.saturating_mul(1000)
    };

    let primary_tag = tag_list
        .first()
        .cloned()
        .unwrap_or_else(|| "personal".to_string());
    let entry_id = client_id.unwrap_or_else(|| event_id.to_string());

    let mut data = json!({
        "id": entry_id,
        "title": title,
        "text": text,
        "tag": primary_tag,
        "tags": tag_list,
        "linkedTransaction": linked_tx,
        "eventId": event_id,
        "created_at": created_at,
        "updatedAt": updated_at_ms,
    });
    if let (Some(map), Some(mood_val)) = (data.as_object_mut(), mood) {
        map.insert("mood".into(), mood_val);
    }

    Some(SyncEnvelope::upsert(
        SyncEntity::Journal,
        entry_id,
        updated_at_ms,
        data,
    ))
}

/// Extract WebSocket relay URLs (`wss://` / `ws://`) from a NIP-65 (`kind 10002`)
/// relay list metadata event.
pub fn parse_nip65_relay_list(event: &Value) -> Vec<String> {
    if event.get("kind").and_then(Value::as_u64) != Some(u64::from(NostrKind::RelayList.as_u16())) {
        return Vec::new();
    }
    let Some(tags) = event.get("tags").and_then(Value::as_array) else {
        return Vec::new();
    };
    let mut relays = Vec::new();
    for tag in tags {
        let Some(row) = tag.as_array() else { continue };
        if row.first().and_then(Value::as_str) != Some("r") {
            continue;
        }
        if let Some(url) = row.get(1).and_then(Value::as_str).map(str::trim) {
            if (url.starts_with("wss://") || url.starts_with("ws://"))
                && !relays.iter().any(|existing: &String| existing == url)
            {
                relays.push(url.to_string());
            }
        }
    }
    relays
}

/// Build and sign a NIP-65 (`kind 10002`) relay list metadata event.
pub fn build_signed_nip65_relay_list<S: EventSigner + ?Sized>(
    signer: &S,
    relays: &[String],
    now_secs: i64,
) -> Result<String, CryptoError> {
    let tags: Vec<Vec<String>> = relays
        .iter()
        .map(|r| r.trim())
        .filter(|r| r.starts_with("wss://") || r.starts_with("ws://"))
        .map(|r| vec!["r".to_string(), r.to_string()])
        .collect();
    let event = signer.sign_event(
        NostrKind::RelayList.as_u16(),
        now_secs,
        tags,
        String::new(),
    )?;
    Ok(event.as_json())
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
        target_amount: None,
        asset_id: None,
        asset_quantity: None,
        tags: Vec::new(),
        attachment_url: None,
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
    fn signed_sync_event_roundtrips_through_encryption() {
        use pocketzap_domain::{OutboxEntry, OutboxOp, OutboxState, SyncEntity};

        let signer = NostrSigner::generate();
        let entry = OutboxEntry {
            id: "out_1".into(),
            entity: SyncEntity::Journal,
            entity_id: "j1".into(),
            op: OutboxOp::Upsert,
            owner: signer.public_key_hex(),
            payload: Some(serde_json::json!({"title": "Morning", "text": "hi"})),
            updated_at: 1_700_000_000_000,
            state: OutboxState::Pending,
            attempts: 0,
            next_attempt_at: None,
            last_error: None,
            event_id: None,
            created_at: 1_700_000_000_000,
        };

        let event_json = build_signed_sync_event(&entry, &signer, 1_700_000_000).unwrap();
        let event: Value = serde_json::from_str(&event_json).unwrap();
        assert_eq!(event["kind"], Value::from(30078));
        assert_eq!(event["tags"][0][0], Value::from("d"));
        assert_eq!(event["tags"][0][1], Value::from("zapjournal:journal:j1"));

        let content = event["content"].as_str().unwrap();
        let envelope = decrypt_sync_envelope(&signer, content, EncryptionScheme::Nip04).unwrap();
        assert_eq!(envelope.id, "j1");
        assert_eq!(envelope.entity, SyncEntity::Journal);
        assert!(!envelope.deleted);
        assert_eq!(envelope.updated_at, 1_700_000_000_000);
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

    #[test]
    fn decrypt_sync_envelope_falls_back_to_event_metadata() {
        let signer = NostrSigner::generate();
        // Legacy web payload omitting `v`, `entity`, `id`, `deleted`, `updatedAt`.
        let plaintext = serde_json::json!({
            "data": {
                "title": "Old Note",
                "text": "Synced from web",
                "created_at": 1_700_000_000
            }
        })
        .to_string();
        let ciphertext = signer
            .encrypt_to_self(&plaintext, EncryptionScheme::Nip04)
            .unwrap();

        let envelope = decrypt_sync_envelope_for_event(
            &signer,
            &ciphertext,
            SyncEntity::Journal,
            "journal_from_d_tag",
            1_700_000_123,
            Some("evt_abc"),
        )
        .unwrap();
        assert_eq!(envelope.v, 1);
        assert_eq!(envelope.entity, SyncEntity::Journal);
        assert_eq!(envelope.id, "journal_from_d_tag");
        assert!(!envelope.deleted);
        assert_eq!(envelope.updated_at, 1_700_000_123_000);
        assert_eq!(
            envelope.data.as_ref().unwrap()["eventId"],
            Value::from("evt_abc")
        );
    }

    #[test]
    fn parses_legacy_kind4_journal_dm_and_kind5_deletes() {
        let signer = NostrSigner::generate();
        let body = serde_json::json!({
            "title": "Early Web Entry",
            "text": "Stored as kind 4 DM",
            "mood": "good",
            "updated_at": 1_700_000_050
        })
        .to_string();
        let encrypted = signer
            .encrypt_to_self(&body, EncryptionScheme::Nip04)
            .unwrap();

        let dm_event = serde_json::json!({
            "id": "ev_dm_1",
            "kind": 4,
            "created_at": 1_700_000_000,
            "tags": [
                ["p", signer.public_key_hex()],
                ["app", APP_TAG],
                ["t", "financial"],
                ["t", "goals"],
                ["e", "tx_linked_1"]
            ],
            "content": encrypted
        });
        let envelope = parse_legacy_journal_dm(&signer, &dm_event).unwrap();
        assert_eq!(envelope.entity, SyncEntity::Journal);
        assert_eq!(envelope.id, "ev_dm_1");
        assert_eq!(envelope.updated_at, 1_700_000_050_000);
        let data = envelope.data.unwrap();
        assert_eq!(data["title"], Value::from("Early Web Entry"));
        assert_eq!(data["tag"], Value::from("financial"));
        assert_eq!(data["linkedTransaction"], Value::from("tx_linked_1"));

        let del_event = serde_json::json!({
            "id": "ev_del_1",
            "kind": 5,
            "created_at": 1_700_000_100,
            "tags": [["e", "ev_dm_1"]],
            "content": ""
        });
        let deleted = extract_deleted_event_ids(&[dm_event, del_event]);
        assert!(deleted.contains("ev_dm_1"));
    }

    #[test]
    fn nip65_relay_list_roundtrips() {
        let signer = NostrSigner::generate();
        let relays = vec![
            "wss://relay.bitos.space".to_string(),
            "wss://relay.damus.io".to_string(),
        ];
        let signed_json = build_signed_nip65_relay_list(&signer, &relays, 1_700_000_000).unwrap();
        let event: Value = serde_json::from_str(&signed_json).unwrap();
        assert_eq!(event["kind"], Value::from(10002));
        let parsed = parse_nip65_relay_list(&event);
        assert_eq!(parsed, relays);
    }
}
