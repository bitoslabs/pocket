//! NIP-46 remote signer transport (bunker URL / NIP-05 bootstrap).
//!
//! The user's nsec never enters the app. A disposable client key talks
//! NIP-44-encrypted JSON-RPC to the signer over kind `24133` events, and only
//! the client key + signer metadata are persisted by the native secure vault.

use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;
use std::time::{Duration, Instant};

use nostr::event::{Event, EventBuilder, FinalizeEvent, Kind, Tag};
use nostr::key::{Keys, PublicKey};
use nostr::nips::nip19::ToBech32;
use nostr::nips::nip44::{self, Version};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use url::Url;

use crate::crypto::{now_ms, now_secs, AccountInfo, CryptoError, EncryptionScheme, EventSigner};
use crate::relay::RelayPool;

const NIP46_KIND: u16 = 24133;
const CONNECT_TIMEOUT: Duration = Duration::from_secs(120);
const REQUEST_TIMEOUT: Duration = Duration::from_secs(30);

static REQUEST_SERIAL: AtomicU64 = AtomicU64::new(1);

/// Persisted NIP-46 connection state. This contains a disposable client secret,
/// never the user's nsec. Native apps must store it in Keychain/Keystore.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct RemoteSignerSession {
    pub client_secret: String,
    pub remote_pubkey: String,
    pub user_pubkey: String,
    pub relays: Vec<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub secret: Option<String>,
}

struct Nip46Transport {
    client_keys: Arc<Keys>,
    remote_pubkey: PublicKey,
    relays: Vec<String>,
}

impl Nip46Transport {
    fn new(client_keys: Keys, remote_pubkey: PublicKey, relays: Vec<String>) -> Self {
        Self {
            client_keys: Arc::new(client_keys),
            remote_pubkey,
            relays,
        }
    }

    fn new_shared(
        client_keys: Arc<Keys>,
        remote_pubkey: PublicKey,
        relays: Vec<String>,
    ) -> Self {
        Self {
            client_keys,
            remote_pubkey,
            relays,
        }
    }

    fn client_pubkey(&self) -> PublicKey {
        self.client_keys.public_key()
    }

    fn request(
        &self,
        method: &str,
        params: Value,
        timeout: Duration,
    ) -> Result<Value, CryptoError> {
        let id = format!(
            "pz-{}-{}",
            now_ms(),
            REQUEST_SERIAL.fetch_add(1, Ordering::Relaxed)
        );
        let payload = json!({
            "id": id,
            "method": method,
            "params": params,
        });
        let encrypted = nip44::encrypt(
            self.client_keys.secret_key(),
            &self.remote_pubkey,
            serde_json::to_string(&payload)?,
            Version::V2,
        )?;

        let tag = Tag::parse(vec!["p".to_string(), self.remote_pubkey.to_hex()])
            .map_err(CryptoError::from)?;
        let event = EventBuilder::new(Kind::from_u16(NIP46_KIND), encrypted)
            .tags(vec![tag])
            .finalize(self.client_keys.as_ref())
            .map_err(CryptoError::from)?;
        let event_value: Value = serde_json::from_str(&event.as_json())?;
        let pool = RelayPool::new(self.relays.clone());
        let filter = json!({
            "kinds": [NIP46_KIND],
            "authors": [self.remote_pubkey.to_hex()],
            "#p": [self.client_pubkey().to_hex()],
            "since": now_secs().saturating_sub(60),
            "limit": 50,
        });
        // Subscribe before publishing so an ephemeral NIP-46 reply cannot be
        // missed between the EVENT and the subscription.
        for response in pool.publish_and_listen(&event_value, &filter, timeout) {
            let Some(content) = response.get("content").and_then(Value::as_str) else {
                continue;
            };
            let Ok(plaintext) = nip44::decrypt(
                self.client_keys.secret_key(),
                &self.remote_pubkey,
                content,
            ) else {
                continue;
            };
            let Ok(payload) = serde_json::from_str::<Value>(&plaintext) else {
                continue;
            };
            if payload.get("id").and_then(Value::as_str) != Some(id.as_str()) {
                continue;
            }
            if let Some(error) = payload.get("error").and_then(Value::as_str) {
                if !error.trim().is_empty() {
                    return Err(CryptoError::Nostr(format!(
                        "remote signer error: {error}"
                    )));
                }
            }
            if payload.get("result").and_then(Value::as_str) == Some("auth_url") {
                let url = payload
                    .get("error")
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                return Err(CryptoError::Nostr(format!(
                    "approve this connection in your signer app: {url}"
                )));
            }
            return Ok(payload.get("result").cloned().unwrap_or(Value::Null));
        }
        Err(CryptoError::Nostr(
            "the remote signer did not respond in time".into(),
        ))
    }
}

/// A connected NIP-46 signer. All signing and encryption is delegated.
pub struct RemoteSigner {
    transport: Nip46Transport,
    user_pubkey: PublicKey,
    secret: Option<String>,
}

impl RemoteSigner {
    /// Connect using a `bunker://` URL or a NIP-05 identifier such as
    /// `name@example.com`.
    pub fn connect_bunker(input: &str) -> Result<Self, CryptoError> {
        let target = parse_bunker_input(input)?;
        let client_keys = Keys::generate();
        let transport = Nip46Transport::new(client_keys, target.pubkey, target.relays);
        let metadata = json!({
            "name": "PocketZap",
            "url": "",
            "image": "",
        })
        .to_string();
        let result = transport.request(
            "connect",
            json!([
                target.pubkey.to_hex(),
                target.secret.clone().unwrap_or_default(),
                "",
                metadata
            ]),
            CONNECT_TIMEOUT,
        )?;
        let acknowledged = match result.as_str() {
            Some("ack") => true,
            Some(value) => target.secret.as_deref() == Some(value),
            None => false,
        };
        if !acknowledged {
            return Err(CryptoError::Nostr(
                "the remote signer rejected the connection".into(),
            ));
        }
        let user_pubkey = parse_remote_pubkey(
            transport
                .request("get_public_key", json!([]), REQUEST_TIMEOUT)?
                .as_str()
                .unwrap_or_default(),
        )?;
        Ok(Self {
            transport,
            user_pubkey,
            secret: target.secret,
        })
    }

    pub fn from_session(session: &RemoteSignerSession) -> Result<Self, CryptoError> {
        let client_keys = Keys::parse(&session.client_secret)
            .map_err(|e| CryptoError::InvalidSecretKey(e.to_string()))?;
        let remote_pubkey = parse_remote_pubkey(&session.remote_pubkey)?;
        let user_pubkey = parse_remote_pubkey(&session.user_pubkey)?;
        let relays = normalize_relays(&session.relays);
        if relays.is_empty() {
            return Err(CryptoError::Nostr(
                "the saved remote signer has no relays".into(),
            ));
        }
        Ok(Self {
            transport: Nip46Transport::new(client_keys, remote_pubkey, relays),
            user_pubkey,
            secret: session.secret.clone(),
        })
    }

    pub fn from_session_json(json: &str) -> Result<Self, CryptoError> {
        let session: RemoteSignerSession = serde_json::from_str(json)?;
        Self::from_session(&session)
    }

    pub fn session(&self) -> RemoteSignerSession {
        RemoteSignerSession {
            client_secret: self.transport.client_keys.secret_key().to_secret_hex(),
            remote_pubkey: self.transport.remote_pubkey.to_hex(),
            user_pubkey: self.user_pubkey.to_hex(),
            relays: self.transport.relays.clone(),
            secret: self.secret.clone(),
        }
    }

    pub fn session_json(&self) -> Result<String, CryptoError> {
        Ok(serde_json::to_string(&self.session())?)
    }

    fn request(&self, method: &str, params: Value) -> Result<Value, CryptoError> {
        self.transport.request(method, params, REQUEST_TIMEOUT)
    }
}


/// A pending `nostrconnect://` handshake. The QR carries the client pubkey and
/// a one-time secret; the signer responds with that secret.
pub struct NostrConnectPending {
    client_keys: Arc<Keys>,
    relays: Vec<String>,
    secret: String,
    started: Instant,
}

impl NostrConnectPending {
    pub fn start(relays: Vec<String>) -> Result<(Self, String), CryptoError> {
        let relays = normalize_relays(&relays);
        if relays.is_empty() {
            return Err(CryptoError::Nostr(
                "no relay is available for the signer connection".into(),
            ));
        }
        let client_keys = Arc::new(Keys::generate());
        let secret = Keys::generate().secret_key().to_secret_hex();
        let client_pubkey = client_keys.public_key().to_hex();
        let mut query = url::form_urlencoded::Serializer::new(String::new());
        for relay in &relays {
            query.append_pair("relay", relay);
        }
        query.append_pair("secret", &secret);
        query.append_pair("name", "PocketZap");
        query.append_pair(
            "perms",
            "get_public_key,sign_event,nip04_encrypt,nip04_decrypt,nip44_encrypt,nip44_decrypt",
        );
        let uri = format!("nostrconnect://{client_pubkey}?{}", query.finish());
        Ok((
            Self {
                client_keys,
                relays,
                secret,
                started: Instant::now(),
            },
            uri,
        ))
    }

    pub fn is_expired(&self) -> bool {
        self.started.elapsed() > Duration::from_secs(180)
    }

    /// Check once for the signer's response. Returns `None` while still waiting.
    pub fn poll_once(&self) -> Result<Option<RemoteSigner>, CryptoError> {
        if self.is_expired() {
            return Err(CryptoError::Nostr(
                "timed out waiting for the signer app to scan the QR code".into(),
            ));
        }
        let client_pubkey = self.client_keys.public_key();
        let pool = RelayPool::new(self.relays.clone());
        let filter = json!({
            "kinds": [NIP46_KIND],
            "#p": [client_pubkey.to_hex()],
            "since": now_secs().saturating_sub(180),
            "limit": 50,
        });
        for event in pool.listen_for_events(&filter, Duration::from_secs(8)) {
            let Some(content) = event.get("content").and_then(Value::as_str) else {
                continue;
            };
            let Some(signer_hex) = event.get("pubkey").and_then(Value::as_str) else {
                continue;
            };
            let Ok(signer_pubkey) = parse_remote_pubkey(signer_hex) else {
                continue;
            };
            let Ok(plaintext) =
                nip44::decrypt(self.client_keys.secret_key(), &signer_pubkey, content)
            else {
                continue;
            };
            let Ok(payload) = serde_json::from_str::<Value>(&plaintext) else {
                continue;
            };
            if payload.get("result").and_then(Value::as_str) != Some(self.secret.as_str()) {
                continue;
            }
            let transport = Nip46Transport::new_shared(
                self.client_keys.clone(),
                signer_pubkey,
                self.relays.clone(),
            );
            let user_pubkey = parse_remote_pubkey(
                transport
                    .request("get_public_key", json!([]), REQUEST_TIMEOUT)?
                    .as_str()
                    .unwrap_or_default(),
            )?;
            return Ok(Some(RemoteSigner {
                transport,
                user_pubkey,
                secret: Some(self.secret.clone()),
            }));
        }
        Ok(None)
    }
}

impl EventSigner for RemoteSigner {
    fn public_key_hex(&self) -> String {
        self.user_pubkey.to_hex()
    }

    fn npub(&self) -> String {
        self.user_pubkey
            .to_bech32()
            .unwrap_or_else(|_| self.user_pubkey.to_hex())
    }

    fn sign_event(
        &self,
        kind: u16,
        created_at: i64,
        tags: Vec<Vec<String>>,
        content: String,
    ) -> Result<Event, CryptoError> {
        let template = json!({
            "kind": kind,
            "created_at": created_at,
            "tags": tags,
            "content": content,
        });
        let result = self.request("sign_event", json!([template.to_string()]))?;
        let raw = result.as_str().ok_or_else(|| {
            CryptoError::Nostr("remote signer returned an invalid signed event".into())
        })?;
        Event::from_json(raw).map_err(CryptoError::from)
    }

    fn encrypt(
        &self,
        recipient_hex: &str,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        let method = match scheme {
            EncryptionScheme::Nip04 => "nip04_encrypt",
            EncryptionScheme::Nip44 => "nip44_encrypt",
        };
        let result = self.request(method, json!([recipient_hex, plaintext]))?;
        result.as_str().map(str::to_string).ok_or_else(|| {
            CryptoError::Nostr("remote signer returned invalid ciphertext".into())
        })
    }

    fn decrypt(
        &self,
        sender_hex: &str,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, CryptoError> {
        let method = match scheme {
            EncryptionScheme::Nip04 => "nip04_decrypt",
            EncryptionScheme::Nip44 => "nip44_decrypt",
        };
        let result = self.request(method, json!([sender_hex, ciphertext]))?;
        result.as_str().map(str::to_string).ok_or_else(|| {
            CryptoError::Nostr("remote signer returned invalid plaintext".into())
        })
    }

    fn account_info(&self) -> AccountInfo {
        AccountInfo {
            pubkey: self.public_key_hex(),
            npub: self.npub(),
            nsec: None,
        }
    }
}

struct BunkerInput {
    pubkey: PublicKey,
    relays: Vec<String>,
    secret: Option<String>,
}

fn parse_remote_pubkey(value: &str) -> Result<PublicKey, CryptoError> {
    let trimmed = value.trim();
    if trimmed.len() != 64 || !trimmed.chars().all(|c| c.is_ascii_hexdigit()) {
        return Err(CryptoError::InvalidPublicKey(trimmed.to_string()));
    }
    PublicKey::parse(trimmed).map_err(|e| CryptoError::InvalidPublicKey(e.to_string()))
}

fn normalize_relays(relays: &[String]) -> Vec<String> {
    let mut out = Vec::new();
    for raw in relays {
        let Ok(url) = Url::parse(raw.trim()) else {
            continue;
        };
        if url.scheme() != "wss" && url.scheme() != "ws" {
            continue;
        }
        let normalized = url.to_string();
        if !out.contains(&normalized) {
            out.push(normalized);
        }
    }
    out
}

fn parse_bunker_input(input: &str) -> Result<BunkerInput, CryptoError> {
    let trimmed = input.trim();
    if trimmed.is_empty() {
        return Err(CryptoError::Nostr("enter a bunker URL or NIP-05 address".into()));
    }
    if trimmed.to_ascii_lowercase().starts_with("bunker://") {
        let url = Url::parse(trimmed)
            .map_err(|e| CryptoError::Nostr(format!("invalid bunker URL: {e}")))?;
        let raw_pubkey = url
            .host_str()
            .map(str::to_string)
            .unwrap_or_else(|| url.path().trim_start_matches('/').to_string());
        let pubkey = parse_remote_pubkey(&raw_pubkey)?;
        let mut relays = Vec::new();
        let mut secret = None;
        for (key, value) in url.query_pairs() {
            match key.as_ref() {
                "relay" => relays.push(value.into_owned()),
                "secret" => secret = Some(value.into_owned()),
                _ => {}
            }
        }
        let relays = normalize_relays(&relays);
        if relays.is_empty() {
            return Err(CryptoError::Nostr(
                "that bunker URL has no wss:// relay".into(),
            ));
        }
        return Ok(BunkerInput {
            pubkey,
            relays,
            secret,
        });
    }

    resolve_nip05(trimmed)
}

fn resolve_nip05(input: &str) -> Result<BunkerInput, CryptoError> {
    let (name, domain) = match input.rsplit_once('@') {
        Some((name, domain)) => (name, domain),
        None => ("_", input),
    };
    if name.is_empty() || domain.is_empty() || domain.contains('/') {
        return Err(CryptoError::Nostr(
            "enter a valid NIP-05 address such as name@example.com".into(),
        ));
    }
    let encoded_name: String =
        url::form_urlencoded::byte_serialize(name.as_bytes()).collect();
    let endpoint = format!(
        "https://{domain}/.well-known/nostr.json?name={encoded_name}"
    );
    let agent = ureq::AgentBuilder::new()
        .timeout(Duration::from_secs(10))
        .build();
    let response: Value = agent
        .get(&endpoint)
        .call()
        .map_err(|e| CryptoError::Nostr(format!("NIP-05 lookup failed: {e}")))?
        .into_json()
        .map_err(|e| CryptoError::Nostr(format!("NIP-05 response was invalid: {e}")))?;
    let raw_pubkey = response
        .get("names")
        .and_then(|names| names.get(name))
        .and_then(Value::as_str)
        .ok_or_else(|| CryptoError::Nostr("NIP-05 name was not found".into()))?;
    let pubkey = parse_remote_pubkey(raw_pubkey)?;
    let relays = response
        .get("nip46")
        .and_then(|map| map.get(pubkey.to_hex()))
        .and_then(Value::as_array)
        .map(|rows| {
            rows.iter()
                .filter_map(Value::as_str)
                .map(str::to_string)
                .collect::<Vec<String>>()
        })
        .unwrap_or_default();
    let relays = normalize_relays(&relays);
    if relays.is_empty() {
        return Err(CryptoError::Nostr(
            "that NIP-05 identity has no NIP-46 relay hint".into(),
        ));
    }
    Ok(BunkerInput {
        pubkey,
        relays,
        secret: None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_bunker_url_and_normalizes_relays() {
        let remote = Keys::generate().public_key();
        let input = format!(
            "bunker://{}?relay=wss%3A%2F%2Frelay.example.com&secret=abc",
            remote.to_hex()
        );
        let parsed = parse_bunker_input(&input).unwrap();
        assert_eq!(parsed.pubkey, remote);
        assert_eq!(parsed.relays, vec!["wss://relay.example.com/"]);
        assert_eq!(parsed.secret.as_deref(), Some("abc"));
    }

    #[test]
    fn remote_session_roundtrips_without_the_user_nsec() {
        let client = Keys::generate();
        let remote = Keys::generate().public_key();
        let user = Keys::generate().public_key();
        let session = RemoteSignerSession {
            client_secret: client.secret_key().to_secret_hex(),
            remote_pubkey: remote.to_hex(),
            user_pubkey: user.to_hex(),
            relays: vec!["wss://relay.example.com/".into()],
            secret: Some("abc".into()),
        };
        let signer = RemoteSigner::from_session(&session).unwrap();
        assert_eq!(signer.public_key_hex(), user.to_hex());
        assert_eq!(signer.session(), session);
        assert!(signer.account_info().nsec.is_none());
    }
}
