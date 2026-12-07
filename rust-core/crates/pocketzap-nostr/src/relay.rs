//! Live Nostr WebSocket relay pool parity with `apps/web/js/services/nostr-service.js`.
//!
//! Blocking client that connects to each configured relay, publishes signed
//! events and waits for the relay `OK` acknowledgement, and fetches stored
//! events with a `REQ` / `EOSE` subscription. Uses pure-Rust `rustls` so it
//! works identically on iOS, macOS, Android, Windows, and Linux without an
//! OpenSSL dependency.

use std::io::ErrorKind;
use std::net::TcpStream;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use thiserror::Error;
use tungstenite::stream::MaybeTlsStream;
use tungstenite::{connect, Message, WebSocket};

use crate::crypto::now_ms;

#[derive(Debug, Error)]
pub enum RelayError {
    #[error("websocket error: {0}")]
    WebSocket(String),
    #[error("no relays configured")]
    NoRelays,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RelayPublishResult {
    pub url: String,
    pub ok: bool,
    pub message: String,
}

/// A relay's reported connection health for the native sync indicators.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RelayStatus {
    pub url: String,
    pub connected: bool,
    pub error: String,
}

/// Blocking relay pool. One connection per relay per operation keeps the
/// implementation portable (no async runtime) while still fanning out in
/// parallel across relays.
#[derive(Debug, Clone)]
pub struct RelayPool {
    relays: Vec<String>,
    timeout: Duration,
}

impl RelayPool {
    pub fn new(relays: Vec<String>) -> Self {
        Self {
            relays,
            timeout: Duration::from_secs(6),
        }
    }

    pub fn with_timeout(relays: Vec<String>, timeout: Duration) -> Self {
        Self { relays, timeout }
    }

    pub fn relays(&self) -> &[String] {
        &self.relays
    }

    pub fn set_relays(&mut self, relays: Vec<String>) {
        self.relays = relays;
    }

    fn ensure_crypto_provider() {
        // rustls 0.23 requires a process-wide crypto provider. This is
        // idempotent and safe to call on every connection.
        let _ = rustls::crypto::ring::default_provider().install_default();
    }

    /// Publish a signed event to all relays in parallel and collect each `OK`.
    pub fn publish_event(&self, event: &Value) -> Vec<RelayPublishResult> {
        if self.relays.is_empty() {
            return Vec::new();
        }
        let event_id = event
            .get("id")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        let payload = json!(["EVENT", event]).to_string();

        std::thread::scope(|scope| {
            let handles: Vec<_> = self
                .relays
                .iter()
                .map(|url| {
                    let payload = payload.clone();
                    let event_id = event_id.clone();
                    let timeout = self.timeout;
                    scope.spawn(move || publish_to_relay(url, &payload, &event_id, timeout))
                })
                .collect();
            handles
                .into_iter()
                .map(|handle| {
                    handle.join().unwrap_or_else(|_| RelayPublishResult {
                        url: "unknown".into(),
                        ok: false,
                        message: "relay thread panicked".into(),
                    })
                })
                .collect()
        })
    }

    /// Fetch stored events matching `filter` from all relays, de-duplicated by id.
    pub fn fetch_events(&self, filter: &Value) -> Vec<Value> {
        if self.relays.is_empty() {
            return Vec::new();
        }
        let filter = filter.clone();
        let sub_prefix = format!("pz_{}", now_ms());

        let batches: Vec<Vec<Value>> = std::thread::scope(|scope| {
            let handles: Vec<_> = self
                .relays
                .iter()
                .enumerate()
                .map(|(index, url)| {
                    let filter = filter.clone();
                    let sub_id = format!("{sub_prefix}_{index}");
                    let timeout = self.timeout;
                    scope.spawn(move || fetch_from_relay(url, &filter, &sub_id, timeout))
                })
                .collect();
            handles
                .into_iter()
                .map(|handle| handle.join().unwrap_or_default())
                .collect()
        });

        let mut seen = std::collections::HashSet::new();
        let mut out = Vec::new();
        for batch in batches {
            for event in batch {
                let id = event
                    .get("id")
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                if id.is_empty() || seen.insert(id) {
                    out.push(event);
                }
            }
        }
        out
    }

    /// Fetch stored events matching `base_filter`, paginating backward via `until`
    /// so accounts with more than `page_limit` historical events are never truncated.
    pub fn fetch_events_paginated(
        &self,
        base_filter: &Value,
        page_limit: usize,
        max_pages: usize,
    ) -> Vec<Value> {
        let limit = page_limit.max(1);
        let pages = max_pages.max(1);
        let mut seen = std::collections::HashSet::new();
        let mut out = Vec::new();
        let mut until: Option<i64> = None;

        for _ in 0..pages {
            let mut filter = base_filter.clone();
            if let Some(obj) = filter.as_object_mut() {
                obj.insert("limit".into(), json!(limit));
                if let Some(u) = until {
                    obj.insert("until".into(), json!(u));
                }
            }
            let batch = self.fetch_events(&filter);
            if batch.is_empty() {
                break;
            }
            let mut oldest: Option<i64> = None;
            let mut added = 0usize;
            for event in batch {
                if let Some(ts) = event.get("created_at").and_then(Value::as_i64) {
                    oldest = Some(oldest.map_or(ts, |cur| cur.min(ts)));
                }
                let id = event
                    .get("id")
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                if id.is_empty() || seen.insert(id) {
                    out.push(event);
                    added += 1;
                }
            }
            if added < limit {
                break;
            }
            match oldest {
                Some(ts) if ts > 0 => until = Some(ts - 1),
                _ => break,
            }
        }
        out
    }


    /// Open a live subscription on every relay, publish `event` after the
    /// subscription is active, and return the first matched value produced by
    /// `matcher` within `timeout`. Unrelated or stale events are skipped so
    /// the subscription stays open until the exact matching reply arrives.
    pub fn publish_and_listen_matching<F, T>(
        &self,
        event: &Value,
        filter: &Value,
        timeout: Duration,
        matcher: F,
    ) -> Option<T>
    where
        F: Fn(&Value) -> Option<T> + Sync,
        T: Send,
    {
        if self.relays.is_empty() {
            return None;
        }
        let payload = json!(["EVENT", event]).to_string();
        let filter = filter.clone();
        let found = Arc::new(AtomicBool::new(false));
        let matched: Arc<Mutex<Option<T>>> = Arc::new(Mutex::new(None));
        let matcher_ref = &matcher;
        std::thread::scope(|scope| {
            let handles: Vec<_> = self
                .relays
                .iter()
                .enumerate()
                .map(|(index, url)| {
                    let payload = payload.clone();
                    let filter = filter.clone();
                    let sub_id = format!("pz46_{}_{}", now_ms(), index);
                    let found = found.clone();
                    let matched = matched.clone();
                    scope.spawn(move || {
                        publish_and_listen_matching_on_relay(
                            url,
                            &payload,
                            &filter,
                            &sub_id,
                            timeout,
                            &found,
                            &matched,
                            matcher_ref,
                        );
                    })
                })
                .collect();
            for handle in handles {
                let _ = handle.join();
            }
        });
        matched.lock().ok().and_then(|mut guard| guard.take())
    }

    /// Spawn persistent background listener threads (one per relay) that keep
    /// a live `REQ` subscription open until `stop` becomes `true` or `on_event`
    /// returns `true`. Automatically reconnects if a relay drops (e.g. when a
    /// mobile app switches to a signer app and returns).
    pub fn subscribe_background<F>(
        &self,
        filter: Value,
        stop: Arc<AtomicBool>,
        on_event: Arc<F>,
    ) where
        F: Fn(Value) -> bool + Send + Sync + 'static,
    {
        for (index, url) in self.relays.iter().enumerate() {
            let url = url.clone();
            let filter = filter.clone();
            let stop = stop.clone();
            let on_event = on_event.clone();
            std::thread::spawn(move || {
                subscribe_relay_loop(&url, &filter, index, &stop, &*on_event);
            });
        }
    }

    /// Open a live subscription on every relay, publish `event` after the
    /// subscription is active, then collect events arriving within `timeout`.
    /// This is required for NIP-46 kind `24133` replies, which are ephemeral on
    /// many relays and therefore cannot be fetched from storage later.
    pub fn publish_and_listen(
        &self,
        event: &Value,
        filter: &Value,
        timeout: Duration,
    ) -> Vec<Value> {
        if self.relays.is_empty() {
            return Vec::new();
        }
        let payload = json!(["EVENT", event]).to_string();
        let filter = filter.clone();
        let found = Arc::new(AtomicBool::new(false));
        let batches: Vec<Vec<Value>> = std::thread::scope(|scope| {
            let handles: Vec<_> = self
                .relays
                .iter()
                .enumerate()
                .map(|(index, url)| {
                    let payload = payload.clone();
                    let filter = filter.clone();
                    let sub_id = format!("pz46_{}_{}", now_ms(), index);
                    let found = found.clone();
                    scope.spawn(move || {
                        publish_and_listen_to_relay(
                            url,
                            &payload,
                            &filter,
                            &sub_id,
                            timeout,
                            &found,
                        )
                    })
                })
                .collect();
            handles
                .into_iter()
                .map(|handle| handle.join().unwrap_or_default())
                .collect()
        });
        dedupe_events(batches)
    }

    /// Listen for live events without publishing anything. Like
    /// [`Self::publish_and_listen`], this keeps the subscription open after
    /// `EOSE` so ephemeral NIP-46 responses are observed.
    pub fn listen_for_events(&self, filter: &Value, timeout: Duration) -> Vec<Value> {
        if self.relays.is_empty() {
            return Vec::new();
        }
        let filter = filter.clone();
        let batches: Vec<Vec<Value>> = std::thread::scope(|scope| {
            let handles: Vec<_> = self
                .relays
                .iter()
                .enumerate()
                .map(|(index, url)| {
                    let filter = filter.clone();
                    let sub_id = format!("pz46_{}_{}", now_ms(), index);
                    scope.spawn(move || listen_to_relay(url, &filter, &sub_id, timeout))
                })
                .collect();
            handles
                .into_iter()
                .map(|handle| handle.join().unwrap_or_default())
                .collect()
        });
        dedupe_events(batches)
    }

    /// Probe every relay by opening a WebSocket and closing it.
    pub fn probe(&self) -> Vec<RelayStatus> {
        if self.relays.is_empty() {
            return Vec::new();
        }
        std::thread::scope(|scope| {
            let handles: Vec<_> = self
                .relays
                .iter()
                .map(|url| {
                    let url = url.clone();
                    let timeout = self.timeout;
                    scope.spawn(move || {
                        Self::ensure_crypto_provider();
                        match connect_ws(&url, timeout) {
                            Ok((mut ws, _)) => {
                                let _ = ws.close(None);
                                RelayStatus {
                                    url,
                                    connected: true,
                                    error: String::new(),
                                }
                            }
                            Err(err) => RelayStatus {
                                url,
                                connected: false,
                                error: err,
                            },
                        }
                    })
                })
                .collect();
            handles
                .into_iter()
                .map(|handle| {
                    handle.join().unwrap_or_else(|_| RelayStatus {
                        url: "unknown".into(),
                        connected: false,
                        error: "relay thread panicked".into(),
                    })
                })
                .collect()
        })
    }
}

fn dedupe_events(batches: Vec<Vec<Value>>) -> Vec<Value> {
    let mut seen = std::collections::HashSet::new();
    let mut out = Vec::new();
    for batch in batches {
        for event in batch {
            let id = event
                .get("id")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            if !id.is_empty() && seen.insert(id) {
                out.push(event);
            }
        }
    }
    out
}

fn is_timeout_error(err: &tungstenite::Error) -> bool {
    matches!(
        err,
        tungstenite::Error::Io(io_err)
            if matches!(io_err.kind(), ErrorKind::WouldBlock | ErrorKind::TimedOut)
    )
}

#[allow(clippy::too_many_arguments)]
fn publish_and_listen_matching_on_relay<F, T>(
    url: &str,
    payload: &str,
    filter: &Value,
    sub_id: &str,
    timeout: Duration,
    found: &AtomicBool,
    matched: &Mutex<Option<T>>,
    matcher: &F,
) where
    F: Fn(&Value) -> Option<T>,
{
    let read_slice = Duration::from_millis(500).min(timeout);
    let Ok((mut ws, _)) = connect_ws(url, read_slice) else {
        return;
    };
    let request = json!(["REQ", sub_id, filter]).to_string();
    if ws.send(Message::Text(request)).is_err() {
        return;
    }
    if ws.send(Message::Text(payload.to_string())).is_err() {
        return;
    }
    let deadline = Instant::now() + timeout;
    while Instant::now() < deadline && !found.load(Ordering::Acquire) {
        match ws.read() {
            Ok(Message::Ping(ping)) => {
                let _ = ws.send(Message::Pong(ping));
            }
            Ok(Message::Close(_)) => break,
            Ok(message) => {
                let Ok(text) = message.to_text() else { continue };
                let Ok(arr) = serde_json::from_str::<Vec<Value>>(text) else { continue };
                match arr.first().and_then(Value::as_str) {
                    Some("EVENT") => {
                        if let Some(event) = arr.get(2) {
                            if let Some(value) = matcher(event) {
                                if let Ok(mut guard) = matched.lock() {
                                    if guard.is_none() {
                                        *guard = Some(value);
                                    }
                                }
                                found.store(true, Ordering::Release);
                                break;
                            }
                        }
                    }
                    Some("CLOSED") => break,
                    _ => {}
                }
            }
            Err(err) if is_timeout_error(&err) => continue,
            Err(_) => break,
        }
    }
    let _ = ws.send(Message::Text(json!(["CLOSE", sub_id]).to_string()));
    let _ = ws.close(None);
}

fn subscribe_relay_loop<F>(
    url: &str,
    filter: &Value,
    index: usize,
    stop: &AtomicBool,
    on_event: &F,
) where
    F: Fn(Value) -> bool,
{
    let read_slice = Duration::from_millis(500);
    let mut attempt: u64 = 0;
    while !stop.load(Ordering::Acquire) {
        attempt = attempt.saturating_add(1);
        let sub_id = format!("pz46s_{}_{}_{}", now_ms(), index, attempt);
        let Ok((mut ws, _)) = connect_ws(url, read_slice) else {
            sleep_interruptible(Duration::from_millis(800), stop);
            continue;
        };
        let request = json!(["REQ", sub_id, filter]).to_string();
        if ws.send(Message::Text(request)).is_err() {
            sleep_interruptible(Duration::from_millis(800), stop);
            continue;
        }
        while !stop.load(Ordering::Acquire) {
            match ws.read() {
                Ok(Message::Ping(ping)) => {
                    let _ = ws.send(Message::Pong(ping));
                }
                Ok(Message::Close(_)) => break,
                Ok(message) => {
                    let Ok(text) = message.to_text() else { continue };
                    let Ok(arr) = serde_json::from_str::<Vec<Value>>(text) else { continue };
                    match arr.first().and_then(Value::as_str) {
                        Some("EVENT") => {
                            if let Some(event) = arr.get(2) {
                                if on_event(event.clone()) {
                                    stop.store(true, Ordering::Release);
                                    break;
                                }
                            }
                        }
                        Some("CLOSED") => break,
                        _ => {}
                    }
                }
                Err(err) if is_timeout_error(&err) => continue,
                Err(_) => break,
            }
        }
        let _ = ws.send(Message::Text(json!(["CLOSE", sub_id]).to_string()));
        let _ = ws.close(None);
        if !stop.load(Ordering::Acquire) {
            sleep_interruptible(Duration::from_millis(600), stop);
        }
    }
}

fn sleep_interruptible(duration: Duration, stop: &AtomicBool) {
    let deadline = Instant::now() + duration;
    while Instant::now() < deadline && !stop.load(Ordering::Acquire) {
        std::thread::sleep(Duration::from_millis(100));
    }
}

fn publish_and_listen_to_relay(
    url: &str,
    payload: &str,
    filter: &Value,
    sub_id: &str,
    timeout: Duration,
    found: &AtomicBool,
) -> Vec<Value> {
    // Use a short read slice so one slow relay cannot delay a reply already
    // received from another relay. The outer deadline is still the full
    // connect/sign timeout.
    let read_slice = Duration::from_millis(500).min(timeout);
    let Ok((mut ws, _)) = connect_ws(url, read_slice) else {
        return Vec::new();
    };
    let request = json!(["REQ", sub_id, filter]).to_string();
    if ws.send(Message::Text(request)).is_err() {
        return Vec::new();
    }
    if ws.send(Message::Text(payload.to_string())).is_err() {
        return Vec::new();
    }
    let deadline = Instant::now() + timeout;
    let mut out = Vec::new();
    while Instant::now() < deadline && !found.load(Ordering::Acquire) {
        match ws.read() {
            Ok(Message::Ping(ping)) => {
                let _ = ws.send(Message::Pong(ping));
            }
            Ok(Message::Close(_)) => break,
            Ok(message) => {
                let Ok(text) = message.to_text() else { continue };
                let Ok(arr) = serde_json::from_str::<Vec<Value>>(text) else { continue };
                match arr.first().and_then(Value::as_str) {
                    Some("EVENT") => {
                        if let Some(event) = arr.get(2) {
                            out.push(event.clone());
                            found.store(true, Ordering::Release);
                            break;
                        }
                    }
                    Some("CLOSED") => break,
                    _ => {}
                }
            }
            Err(err) if is_timeout_error(&err) => continue,
            Err(_) => break,
        }
    }
    let _ = ws.send(Message::Text(json!(["CLOSE", sub_id]).to_string()));
    let _ = ws.close(None);
    out
}

fn listen_to_relay(
    url: &str,
    filter: &Value,
    sub_id: &str,
    timeout: Duration,
) -> Vec<Value> {
    let Ok((mut ws, _)) = connect_ws(url, timeout) else {
        return Vec::new();
    };
    let request = json!(["REQ", sub_id, filter]).to_string();
    if ws.send(Message::Text(request)).is_err() {
        return Vec::new();
    }
    let deadline = Instant::now() + timeout;
    let mut out = Vec::new();
    while Instant::now() < deadline {
        match ws.read() {
            Ok(message) => {
                let Ok(text) = message.to_text() else { continue };
                let Ok(arr) = serde_json::from_str::<Vec<Value>>(text) else { continue };
                match arr.first().and_then(Value::as_str) {
                    Some("EVENT") => {
                        if let Some(event) = arr.get(2) {
                            out.push(event.clone());
                        }
                    }
                    Some("CLOSED") | Some("NOTICE") => break,
                    _ => {}
                }
            }
            Err(_) => break,
        }
    }
    let _ = ws.send(Message::Text(json!(["CLOSE", sub_id]).to_string()));
    let _ = ws.close(None);
    out
}

fn connect_ws(
    url: &str,
    timeout: Duration,
) -> Result<(WebSocket<MaybeTlsStream<TcpStream>>, Duration), String> {
    RelayPool::ensure_crypto_provider();
    let (mut ws, _response) = connect(url).map_err(|e| e.to_string())?;
    apply_read_timeout(&mut ws, timeout);
    Ok((ws, timeout))
}

fn apply_read_timeout(ws: &mut WebSocket<MaybeTlsStream<TcpStream>>, timeout: Duration) {
    match ws.get_mut() {
        MaybeTlsStream::Plain(stream) => {
            let _ = stream.set_read_timeout(Some(timeout));
        }
        MaybeTlsStream::Rustls(stream) => {
            let _ = stream.sock.set_read_timeout(Some(timeout));
            let _ = stream.sock.set_write_timeout(Some(timeout));
        }
        _ => {}
    }
}

fn publish_to_relay(
    url: &str,
    payload: &str,
    expected_id: &str,
    timeout: Duration,
) -> RelayPublishResult {
    let failure = |message: String| RelayPublishResult {
        url: url.to_string(),
        ok: false,
        message,
    };

    let (mut ws, _) = match connect_ws(url, timeout) {
        Ok(ws) => ws,
        Err(err) => return failure(err),
    };

    if let Err(err) = ws.send(Message::Text(payload.to_string())) {
        return failure(err.to_string());
    }

    let deadline = Instant::now() + timeout;
    while Instant::now() < deadline {
        match ws.read() {
            Ok(message) => {
                let Ok(text) = message.to_text() else {
                    continue;
                };
                let Ok(arr) = serde_json::from_str::<Vec<Value>>(text) else {
                    continue;
                };
                if arr.first().and_then(Value::as_str) != Some("OK") {
                    continue;
                }
                let id = arr.get(1).and_then(Value::as_str).unwrap_or_default();
                if !id.is_empty() && id != expected_id {
                    continue;
                }
                let ok = arr.get(2).and_then(Value::as_bool).unwrap_or(false);
                let message = arr
                    .get(3)
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                let _ = ws.close(None);
                return RelayPublishResult {
                    url: url.to_string(),
                    ok,
                    message,
                };
            }
            Err(err) => {
                let _ = ws.close(None);
                return failure(err.to_string());
            }
        }
    }

    let _ = ws.close(None);
    failure("timeout waiting for relay OK".into())
}

fn fetch_from_relay(url: &str, filter: &Value, sub_id: &str, timeout: Duration) -> Vec<Value> {
    let mut out = Vec::new();
    let Ok((mut ws, _)) = connect_ws(url, timeout) else {
        return out;
    };
    let request = json!(["REQ", sub_id, filter]).to_string();
    if ws.send(Message::Text(request)).is_err() {
        return out;
    }

    let deadline = Instant::now() + timeout;
    while Instant::now() < deadline {
        match ws.read() {
            Ok(message) => {
                let Ok(text) = message.to_text() else {
                    continue;
                };
                let Ok(arr) = serde_json::from_str::<Vec<Value>>(text) else {
                    continue;
                };
                match arr.first().and_then(Value::as_str) {
                    Some("EVENT") => {
                        if let Some(event) = arr.get(2) {
                            out.push(event.clone());
                        }
                    }
                    Some("EOSE") => break,
                    Some("CLOSED") | Some("NOTICE") => break,
                    _ => {}
                }
            }
            Err(_) => break,
        }
    }
    let _ = ws.send(Message::Text(json!(["CLOSE", sub_id]).to_string()));
    let _ = ws.close(None);
    out
}
