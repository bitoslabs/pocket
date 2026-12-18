//! Nostr-authenticated client for the Bitdigo Platform gateway
//! (`https://api.bitdigo.com`).
//!
//! The desktop UI owns the signer/core. Login happens on the UI thread, then
//! chat streaming runs on a worker thread so the egui loop stays responsive.
//! Only the refresh token and workspace id are persisted, in a `0600` file next
//! to the database. Gateway `{ status, data }` envelopes are unwrapped and
//! normalized to the flat shapes used by the desktop UI.

use std::fs;
use std::io::{BufRead, BufReader};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{SystemTime, UNIX_EPOCH};

use pocketzap_ffi::PocketZapCore;
use serde_json::{json, Map, Value};

pub const BASE_URL: &str = "https://api.bitdigo.com";
pub const APP_ID: &str = "pocketzap";
/// Set when the platform enables `REQUIRE_APP_KEYS`; inject at build time.
pub const APP_KEY: &str = "";
pub const TOOL_NAMES: [&str; 5] = [
    "get_monthly_budget_status",
    "get_spending_by_category",
    "get_zap_summary",
    "search_journal_notes",
    "propose_transaction",
];

#[derive(Clone, Debug, Default)]
struct Tokens {
    access: String,
    access_expires_at: i64,
    refresh: String,
    refresh_expires_at: i64,
    workspace: String,
}

#[derive(Clone, Debug)]
pub struct ToolCall {
    pub id: String,
    pub name: String,
    pub arguments: String,
}

#[derive(Clone, Debug, Default)]
pub struct ChatReply {
    pub text: String,
    pub tool_calls: Vec<ToolCall>,
    pub usage: Value,
}

#[derive(Clone, Debug, Default)]
pub struct ApiKeyInfo {
    pub id: String,
    pub name: String,
    pub app_id: String,
    pub app_name: String,
    pub prefix: String,
    pub created_at: String,
    pub last_used_at: Option<String>,
    pub expires_at: Option<String>,
}

#[derive(Clone, Debug, Default)]
pub struct ApiKeyApp {
    pub id: String,
    pub name: String,
}

#[derive(Clone, Debug, Default)]
pub struct ApiKeyList {
    pub keys: Vec<ApiKeyInfo>,
    pub available_apps: Vec<ApiKeyApp>,
}

#[derive(Clone, Debug, Default)]
pub struct CreatedApiKey {
    pub api_key: String,
    pub name: String,
    pub app_name: String,
}

fn app_display_name(app_id: &str) -> String {
    match app_id {
        "pocketzap" => "PocketZap".to_string(),
        "cli" => "Bitdigo CLI".to_string(),
        "" => "Bitdigo".to_string(),
        other => other.to_string(),
    }
}

fn value_string(value: &Value) -> String {
    match value {
        Value::String(text) => text.clone(),
        other => other.to_string(),
    }
}

fn unwrap_data(value: &Value) -> &Value {
    value
        .get("data")
        .filter(|_| value.get("status").and_then(Value::as_str) == Some("success"))
        .unwrap_or(value)
}

impl ApiKeyInfo {
    fn from_json(value: &Value) -> Self {
        let text = |key: &str| {
            value
                .get(key)
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string()
        };
        let app_id = text("appId");
        let app_name = value
            .get("appName")
            .and_then(Value::as_str)
            .filter(|name| !name.is_empty())
            .map(str::to_string)
            .unwrap_or_else(|| app_display_name(&app_id));
        Self {
            id: text("id"),
            name: text("name"),
            app_id,
            app_name,
            prefix: text("prefix"),
            created_at: text("createdAt"),
            last_used_at: value
                .get("lastUsedAt")
                .and_then(Value::as_str)
                .map(str::to_string),
            expires_at: value
                .get("expiresAt")
                .and_then(Value::as_str)
                .map(str::to_string),
        }
    }
}

#[derive(Clone)]
pub struct AiClient {
    tokens: Arc<Mutex<Tokens>>,
    session_path: Option<PathBuf>,
}

impl AiClient {
    pub fn new(session_path: Option<PathBuf>) -> Self {
        let mut tokens = Tokens::default();
        if let Some(path) = session_path.as_ref() {
            if let Ok(raw) = fs::read_to_string(path) {
                if let Ok(value) = serde_json::from_str::<Value>(&raw) {
                    tokens.refresh = value
                        .get("refreshToken")
                        .and_then(Value::as_str)
                        .unwrap_or_default()
                        .to_string();
                    tokens.refresh_expires_at = value
                        .get("refreshExpiresAt")
                        .and_then(Value::as_i64)
                        .unwrap_or(0);
                    tokens.workspace = value
                        .get("workspaceId")
                        .and_then(Value::as_str)
                        .unwrap_or_default()
                        .to_string();
                }
            }
        }
        Self {
            tokens: Arc::new(Mutex::new(tokens)),
            session_path,
        }
    }

    pub fn has_session(&self) -> bool {
        let tokens = self.tokens.lock().ok();
        tokens
            .map(|t| {
                (!t.access.is_empty() && now_secs() < t.access_expires_at)
                    || (!t.refresh.is_empty() && now_secs() < t.refresh_expires_at)
            })
            .unwrap_or(false)
    }

    pub fn clear(&self) {
        if let Ok(mut tokens) = self.tokens.lock() {
            *tokens = Tokens::default();
        }
        if let Some(path) = self.session_path.as_ref() {
            let _ = fs::remove_file(path);
        }
    }

    /// Revoke the refresh session server-side (best effort, off-thread), then
    /// clear local credentials.
    pub fn logout(&self) {
        let refresh = self
            .tokens
            .lock()
            .ok()
            .map(|tokens| tokens.refresh.clone())
            .unwrap_or_default();
        if !refresh.is_empty() {
            std::thread::spawn(move || {
                let body = json!({ "refreshToken": refresh });
                let _ = call("POST", "/v1/auth/logout", Some(body), None, None);
            });
        }
        self.clear();
    }

    fn current_workspace(&self) -> Option<String> {
        self.tokens
            .lock()
            .ok()
            .map(|tokens| tokens.workspace.clone())
            .filter(|workspace| !workspace.is_empty())
    }

    /// Return a valid access token, refreshing or signing in when needed.
    pub fn ensure_access(&self, core: &PocketZapCore) -> Result<String, String> {
        {
            let tokens = self
                .tokens
                .lock()
                .map_err(|_| "AI session lock poisoned".to_string())?;
            if !tokens.access.is_empty() && now_secs() < tokens.access_expires_at {
                return Ok(tokens.access.clone());
            }
        }
        if let Ok(Some(tokens)) = self.refresh_tokens() {
            return Ok(tokens);
        }
        self.login(core)
    }

    // -- Personal API keys (CLI tools) -------------------------------------

    /// OpenAI-compatible base URL for external CLI configuration.
    pub fn api_key_base_url(&self) -> String {
        let base = BASE_URL.trim_end_matches('/');
        if base.ends_with("/v1") {
            base.to_string()
        } else {
            format!("{base}/v1")
        }
    }

    /// Resolve (or create) the workspace that owns PocketZap API keys.
    fn ensure_workspace(&self, access: &str) -> Result<String, String> {
        if let Some(existing) = self.current_workspace() {
            return Ok(existing);
        }
        let (status, text) = call("GET", "/v1/workspaces", None, Some(access), None)?;
        if !(200..300).contains(&status) {
            return Err(error_message(&text, status));
        }
        let value = serde_json::from_str::<Value>(&text).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        let list = data
            .as_array()
            .cloned()
            .or_else(|| data.get("workspaces").and_then(Value::as_array).cloned())
            .unwrap_or_default();
        let owned: Vec<&Value> = list
            .iter()
            .filter(|workspace| {
                workspace
                    .get("role")
                    .and_then(Value::as_str)
                    .map(|role| role == "owner")
                    .unwrap_or(true)
            })
            .collect();
        let chosen = if let Some(found) = owned
            .iter()
            .find(|workspace| {
                workspace
                    .get("slug")
                    .and_then(Value::as_str)
                    .map(|slug| slug.starts_with("personal-"))
                    .unwrap_or(false)
            })
            .copied()
            .or_else(|| owned.first().copied())
        {
            found.clone()
        } else {
            let (status, text) = call(
                "POST",
                "/v1/workspaces",
                Some(json!({ "name": "Personal" })),
                Some(access),
                None,
            )?;
            if !(200..300).contains(&status) {
                return Err(error_message(&text, status));
            }
            let value = serde_json::from_str::<Value>(&text).map_err(|e| e.to_string())?;
            unwrap_data(&value).clone()
        };
        let id = chosen
            .get("id")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        if id.is_empty() {
            return Err("AI service returned no workspace".to_string());
        }
        if let Ok(mut tokens) = self.tokens.lock() {
            tokens.workspace = id.clone();
        }
        self.persist();
        Ok(id)
    }

    pub fn list_api_keys(&self, core: &PocketZapCore) -> Result<ApiKeyList, String> {
        let access = self.ensure_access(core)?;
        let workspace = self.ensure_workspace(&access)?;
        let (status, body) = call(
            "GET",
            "/v1/keys",
            None,
            Some(&access),
            Some(&workspace),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&body, status));
        }
        let value = serde_json::from_str::<Value>(&body).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        let items = data
            .as_array()
            .cloned()
            .or_else(|| data.get("keys").and_then(Value::as_array).cloned())
            .unwrap_or_default();
        let keys = items.iter().map(ApiKeyInfo::from_json).collect();
        Ok(ApiKeyList {
            keys,
            available_apps: vec![ApiKeyApp {
                id: APP_ID.to_string(),
                name: "PocketZap".to_string(),
            }],
        })
    }

    pub fn create_api_key(
        &self,
        core: &PocketZapCore,
        name: &str,
        _app_id: &str,
        expires_in_days: Option<u32>,
    ) -> Result<CreatedApiKey, String> {
        let access = self.ensure_access(core)?;
        let workspace = self.ensure_workspace(&access)?;
        let mut payload = json!({
            "name": name.trim(),
            "scopes": ["ai:read", "ai:agents"],
            "env": "live",
        });
        if let Some(days) = expires_in_days {
            if days > 0 {
                let expires_at = iso8601_utc(now_secs() + i64::from(days) * 86_400);
                payload["expiresAt"] = json!(expires_at);
            }
        }
        let (status, body) = call(
            "POST",
            "/v1/keys",
            Some(payload),
            Some(&access),
            Some(&workspace),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&body, status));
        }
        let value = serde_json::from_str::<Value>(&body).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        let info = ApiKeyInfo::from_json(data);
        Ok(CreatedApiKey {
            api_key: data
                .get("key")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string(),
            name: if info.name.is_empty() {
                name.trim().to_string()
            } else {
                info.name
            },
            app_name: info.app_name,
        })
    }

    pub fn revoke_api_key(&self, core: &PocketZapCore, id: &str) -> Result<(), String> {
        let access = self.ensure_access(core)?;
        let workspace = self.ensure_workspace(&access)?;
        let (status, body) = call(
            "DELETE",
            &format!("/v1/keys/{id}"),
            None,
            Some(&access),
            Some(&workspace),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&body, status));
        }
        Ok(())
    }

    fn login(&self, core: &PocketZapCore) -> Result<String, String> {
        let (status, body) = call(
            "POST",
            "/v1/auth/challenge",
            Some(json!({ "appId": APP_ID })),
            None,
            None,
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&body, status));
        }
        let value = serde_json::from_str::<Value>(&body).map_err(|e| e.to_string())?;
        let challenge = unwrap_data(&value)
            .get("challenge")
            .and_then(Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| "AI service returned no challenge".to_string())?;

        let template = json!({
            "kind": 22242,
            "created_at": now_secs(),
            "tags": [
                ["challenge", challenge],
                ["domain", "api.bitdigo.com"],
            ],
            "content": "Sign in to Bitdigo AI",
        });
        let signed = core
            .sign_event(&template)
            .map_err(|e| format!("Could not sign AI login: {e}"))?;
        let body = json!({
            "event": signed,
            "appId": APP_ID,
        });
        let (status, text) = call("POST", "/v1/auth/verify", Some(body), None, None)?;
        if !(200..300).contains(&status) {
            return Err(error_message(&text, status));
        }
        self.accept_tokens(&text)
    }

    fn refresh_tokens(&self) -> Result<Option<String>, String> {
        let refresh = self
            .tokens
            .lock()
            .map_err(|_| "AI session lock poisoned".to_string())?
            .refresh
            .clone();
        if refresh.is_empty() {
            return Ok(None);
        }
        let (status, text) = call(
            "POST",
            "/v1/auth/refresh",
            Some(json!({ "refreshToken": refresh })),
            None,
            None,
        )?;
        if !(200..300).contains(&status) {
            return Ok(None);
        }
        self.accept_tokens(&text).map(Some)
    }

    fn accept_tokens(&self, text: &str) -> Result<String, String> {
        let root = serde_json::from_str::<Value>(text).map_err(|e| e.to_string())?;
        let data = unwrap_data(&root);
        let tokens = data.get("tokens").cloned().unwrap_or_else(|| data.clone());
        let access = tokens
            .get("accessToken")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        if access.is_empty() {
            return Err("AI service returned no access token".to_string());
        }
        let access_ttl = tokens
            .get("accessExpiresIn")
            .and_then(Value::as_i64)
            .unwrap_or(900);
        let refresh = tokens
            .get("refreshToken")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        let refresh_ttl = tokens
            .get("refreshExpiresIn")
            .and_then(Value::as_i64)
            .unwrap_or(2_592_000);
        let now = now_secs();
        let mut state = self
            .tokens
            .lock()
            .map_err(|_| "AI session lock poisoned".to_string())?;
        state.access = access.clone();
        state.access_expires_at = now + (access_ttl - 30).max(0);
        state.refresh = refresh.clone();
        state.refresh_expires_at = now + refresh_ttl;
        drop(state);
        self.persist();
        Ok(access)
    }

    fn persist(&self) {
        let Some(path) = self.session_path.as_ref() else {
            return;
        };
        let Ok(tokens) = self.tokens.lock() else {
            return;
        };
        if tokens.refresh.is_empty() {
            return;
        }
        if let Some(parent) = path.parent() {
            let _ = fs::create_dir_all(parent);
        }
        let mut payload = json!({
            "refreshToken": tokens.refresh,
            "refreshExpiresAt": tokens.refresh_expires_at,
        });
        if !tokens.workspace.is_empty() {
            payload["workspaceId"] = json!(tokens.workspace);
        }
        if fs::write(path, payload.to_string()).is_ok() {
            #[cfg(unix)]
            {
                use std::os::unix::fs::PermissionsExt;
                let _ = fs::set_permissions(path, fs::Permissions::from_mode(0o600));
            }
        }
    }

    pub fn balance(&self, access: &str) -> Result<String, String> {
        let workspace = self.current_workspace();
        let (status, text) = call(
            "GET",
            "/v1/credits/balance",
            None,
            Some(access),
            workspace.as_deref(),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&text, status));
        }
        let value = serde_json::from_str::<Value>(&text).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        Ok(data
            .get("balanceUnits")
            .or_else(|| data.get("available"))
            .map(value_string)
            .unwrap_or_else(|| "0".to_string()))
    }

    pub fn packs(&self, access: &str) -> Result<Vec<Value>, String> {
        let workspace = self.current_workspace();
        let (status, text) = call(
            "GET",
            "/v1/billing/packs",
            None,
            Some(access),
            workspace.as_deref(),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&text, status));
        }
        let value = serde_json::from_str::<Value>(&text).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        let list = data
            .as_array()
            .cloned()
            .or_else(|| data.get("packs").and_then(Value::as_array).cloned())
            .unwrap_or_default();
        Ok(list
            .iter()
            .map(|pack| {
                let mut prices = Map::new();
                if let Some(source) = pack.get("prices").and_then(Value::as_object) {
                    for (currency, price) in source {
                        prices.insert(currency.clone(), Value::String(value_string(price)));
                    }
                }
                json!({
                    "id": pack.get("id").cloned().unwrap_or(Value::Null),
                    "label": pack.get("label").cloned().unwrap_or(Value::Null),
                    "credits": pack
                        .get("credits")
                        .map(value_string)
                        .unwrap_or_else(|| "0".to_string()),
                    "prices": Value::Object(prices),
                })
            })
            .collect())
    }

    /// Claimable gifts for this user/app.
    pub fn gifts(&self, access: &str) -> Result<Vec<Value>, String> {
        let workspace = self.current_workspace();
        let (status, text) = call(
            "GET",
            "/v1/billing/gifts",
            None,
            Some(access),
            workspace.as_deref(),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&text, status));
        }
        let value = serde_json::from_str::<Value>(&text).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        let list = data
            .as_array()
            .cloned()
            .or_else(|| data.get("gifts").and_then(Value::as_array).cloned())
            .unwrap_or_default();
        Ok(list.iter().map(normalize_gift).collect())
    }

    /// Claim one gift. Returns the new personal balance and whether credits
    /// were actually granted (`false` means this was an idempotent retry).
    pub fn claim_gift(&self, access: &str, gift_id: &str) -> Result<(String, bool), String> {
        let workspace = self.current_workspace();
        let path = format!("/v1/billing/gifts/{gift_id}/claim");
        let (status, text) = call(
            "POST",
            &path,
            None,
            Some(access),
            workspace.as_deref(),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&text, status));
        }
        let value = serde_json::from_str::<Value>(&text).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        let balance = data
            .get("balanceUnits")
            .map(value_string)
            .or_else(|| self.balance(access).ok())
            .unwrap_or_else(|| "0".to_string());
        let applied = data
            .get("applied")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        Ok((balance, applied))
    }

    pub fn create_topup(&self, access: &str, pack_id: &str) -> Result<(String, String), String> {
        let workspace = self.current_workspace();
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|duration| duration.as_nanos())
            .unwrap_or(0);
        let idempotency_key = format!("pocketzap-{}-{nanos}", now_secs());
        let (status, text) = call(
            "POST",
            "/v1/billing/checkout",
            Some(json!({
                "rail": "bitos_pay",
                "currency": "SAT",
                "packId": pack_id,
                "idempotencyKey": idempotency_key,
            })),
            Some(access),
            workspace.as_deref(),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&text, status));
        }
        let value = serde_json::from_str::<Value>(&text).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        let invoice = data.get("invoice");
        let session = data.get("session");
        let invoice_text = session
            .and_then(|s| s.get("qrString"))
            .or_else(|| invoice.and_then(|i| i.get("qrString")))
            .or_else(|| invoice.and_then(|i| i.get("paymentUrl")))
            .or_else(|| session.and_then(|s| s.get("paymentUrl")))
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        let order = invoice
            .and_then(|i| i.get("id"))
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        Ok((order, invoice_text))
    }

    pub fn order_status(&self, access: &str, order_id: &str) -> Result<String, String> {
        let workspace = self.current_workspace();
        let path = format!("/v1/billing/invoices/{order_id}");
        let (status, text) = call(
            "GET",
            &path,
            None,
            Some(access),
            workspace.as_deref(),
        )?;
        if !(200..300).contains(&status) {
            return Err(error_message(&text, status));
        }
        let value = serde_json::from_str::<Value>(&text).map_err(|e| e.to_string())?;
        let data = unwrap_data(&value);
        let status = data
            .get("status")
            .and_then(Value::as_str)
            .unwrap_or("pending");
        Ok(normalize_status(status).to_string())
    }

    pub fn wait_for_payment(&self, access: &str, order_id: &str, cancel: &AtomicBool) -> Result<String, String> {
        for _ in 0..300 {
            if cancel.load(Ordering::Relaxed) {
                return Err("Stopped".to_string());
            }
            if let Ok(status) = self.order_status(access, order_id) {
                if matches!(status.as_str(), "paid" | "expired" | "failed") {
                    return Ok(status);
                }
            }
            std::thread::sleep(std::time::Duration::from_secs(3));
        }
        Err("Timed out waiting for payment".to_string())
    }

    /// Stream one chat completion. Tool calls are returned to the caller, which
    /// executes them locally and starts the next round.
    pub fn chat_stream(
        &self,
        access: &str,
        messages: &[Value],
        context: &str,
        cancel: &AtomicBool,
        mut on_delta: impl FnMut(&str),
    ) -> Result<ChatReply, String> {
        let payload = json!({
            "messages": messages,
            "lang": "en",
            "toolNames": TOOL_NAMES,
            "context": context,
            "zeroRetention": true,
            "saveSession": false,
        });
        let url = format!("{BASE_URL}/v1/ai/chat");
        let mut request = ureq::post(&url)
            .set("X-App-Id", APP_ID)
            .set("Content-Type", "application/json")
            .set("Accept", "text/event-stream")
            .set("Authorization", &format!("Bearer {access}"));
        if !APP_KEY.is_empty() {
            request = request.set("X-App-Key", APP_KEY);
        }
        if let Some(workspace) = self.current_workspace() {
            request = request.set("X-Workspace-Id", &workspace);
        }
        let result = request.send_string(&payload.to_string());

        let response = match result {
            Ok(response) => response,
            Err(ureq::Error::Status(status, response)) => {
                let text = response.into_string().unwrap_or_default();
                return Err(error_message(&text, status));
            }
            Err(error) => return Err(error.to_string()),
        };

        let mut reply = ChatReply::default();
        let mut event = String::from("message");
        let mut data: Vec<String> = Vec::new();
        let reader = BufReader::new(response.into_reader());

        for line in reader.lines() {
            if cancel.load(Ordering::Relaxed) {
                return Err("Stopped".to_string());
            }
            let line = line.map_err(|e| e.to_string())?;
            if line.is_empty() {
                consume_event(&mut event, &mut data, &mut reply, &mut on_delta)?;
            } else if let Some(rest) = line.strip_prefix("event:") {
                event = rest.trim().to_string();
            } else if let Some(rest) = line.strip_prefix("data:") {
                data.push(rest.trim_start().to_string());
            }
        }
        consume_event(&mut event, &mut data, &mut reply, &mut on_delta)?;
        Ok(reply)
    }
}

fn normalize_gift(raw: &Value) -> Value {
    let credits = raw
        .get("amountUnits")
        .or_else(|| raw.get("credits"))
        .map(value_string)
        .unwrap_or_else(|| "0".to_string());
    let claimed = raw
        .get("claimedCount")
        .or_else(|| raw.get("claimsCount"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let max_claims = raw.get("maxClaims").and_then(Value::as_i64);
    let remaining = raw
        .get("remainingClaims")
        .and_then(Value::as_i64)
        .or_else(|| max_claims.map(|max| (max - claimed).max(0)));
    let message = raw
        .get("message")
        .cloned()
        .or_else(|| raw.get("description").cloned())
        .unwrap_or(Value::Null);
    let app_id = raw
        .get("appId")
        .cloned()
        .or_else(|| raw.get("targetAppId").cloned())
        .unwrap_or(Value::Null);
    let status = raw
        .get("status")
        .cloned()
        .or_else(|| {
            raw.get("revokedAt")
                .filter(|value| !value.is_null())
                .map(|_| json!("revoked"))
        })
        .unwrap_or(json!("active"));
    json!({
        "id": raw.get("id").cloned().unwrap_or(Value::Null),
        "title": raw.get("title").cloned().unwrap_or(Value::Null),
        "message": message,
        "amountUnits": credits,
        "audience": raw
            .get("audience")
            .cloned()
            .or_else(|| raw.get("targetType").cloned())
            .unwrap_or(json!("all")),
        "appId": app_id,
        "maxClaims": max_claims,
        "claimedCount": claimed,
        "remainingClaims": remaining,
        "startsAt": raw.get("startsAt").cloned().unwrap_or(Value::Null),
        "expiresAt": raw.get("expiresAt").cloned().unwrap_or(Value::Null),
        "status": status,
        "claimable": raw.get("claimable").cloned().unwrap_or(json!(true)),
    })
}

fn normalize_status(status: &str) -> &'static str {
    match status.to_ascii_lowercase().as_str() {
        "paid" => "paid",
        "failed" => "failed",
        "expired" => "expired",
        "pending" | "manual_review" => "pending",
        _ => "pending",
    }
}

fn iso8601_utc(epoch_secs: i64) -> String {
    let days = epoch_secs.div_euclid(86_400);
    let secs = epoch_secs.rem_euclid(86_400);
    let hour = secs / 3_600;
    let minute = (secs % 3_600) / 60;
    let second = secs % 60;
    let z = days + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365;
    let year = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let day = doy - (153 * mp + 2) / 5 + 1;
    let month = if mp < 10 { mp + 3 } else { mp - 9 };
    let year = if month <= 2 { year + 1 } else { year };
    format!("{year:04}-{month:02}-{day:02}T{hour:02}:{minute:02}:{second:02}Z")
}

fn consume_event(
    event: &mut String,
    data: &mut Vec<String>,
    reply: &mut ChatReply,
    on_delta: &mut impl FnMut(&str),
) -> Result<(), String> {
    if data.is_empty() {
        *event = "message".to_string();
        return Ok(());
    }
    let raw = data.join("\n");
    data.clear();
    let current = std::mem::replace(event, "message".to_string());
    let Ok(object) = serde_json::from_str::<Value>(&raw) else {
        return Ok(());
    };
    match current.as_str() {
        "delta" => {
            let text = object.get("text").and_then(Value::as_str).unwrap_or_default();
            reply.text.push_str(text);
            on_delta(text);
        }
        "tool_call" => reply.tool_calls.push(ToolCall {
            id: object.get("id").and_then(Value::as_str).unwrap_or_default().to_string(),
            name: object
                .get("name")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string(),
            arguments: object
                .get("arguments")
                .and_then(Value::as_str)
                .unwrap_or("{}")
                .to_string(),
        }),
        "usage" => reply.usage = object,
        "error" => {
            return Err(object
                .get("message")
                .and_then(Value::as_str)
                .unwrap_or("AI chat failed")
                .to_string())
        }
        _ => {}
    }
    Ok(())
}

fn call(
    method: &str,
    path: &str,
    body: Option<Value>,
    access: Option<&str>,
    workspace: Option<&str>,
) -> Result<(u16, String), String> {
    let url = format!("{BASE_URL}{path}");
    let mut request = ureq::request(method, &url).set("X-App-Id", APP_ID);
    if !APP_KEY.is_empty() {
        request = request.set("X-App-Key", APP_KEY);
    }
    if let Some(token) = access {
        request = request.set("Authorization", &format!("Bearer {token}"));
    }
    if let Some(workspace) = workspace.filter(|value| !value.is_empty()) {
        request = request.set("X-Workspace-Id", workspace);
    }
    let result = match body {
        Some(value) => {
            let payload = value.to_string();
            request
                .set("Content-Type", "application/json")
                .send_string(&payload)
        }
        None => request.call(),
    };
    match result {
        Ok(response) => {
            let status = response.status();
            let text = response.into_string().unwrap_or_default();
            Ok((status, text))
        }
        Err(ureq::Error::Status(status, response)) => {
            Ok((status, response.into_string().unwrap_or_default()))
        }
        Err(error) => Err(error.to_string()),
    }
}

fn error_message(body: &str, status: u16) -> String {
    serde_json::from_str::<Value>(body)
        .ok()
        .and_then(|v| {
            v.get("error")
                .and_then(|e| e.get("message"))
                .and_then(Value::as_str)
                .map(str::to_string)
        })
        .unwrap_or_else(|| format!("AI request failed ({status})"))
}

fn now_secs() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

pub fn default_ai_session_path() -> Option<PathBuf> {
    if cfg!(target_os = "windows") {
        std::env::var_os("LOCALAPPDATA")
            .map(PathBuf::from)
            .map(|base| base.join("PocketZap").join("ai_session.json"))
    } else {
        let base = std::env::var_os("XDG_DATA_HOME")
            .map(PathBuf::from)
            .or_else(|| {
                std::env::var_os("HOME")
                    .map(|home| PathBuf::from(home).join(".local").join("share"))
            });
        base.map(|path| path.join("pocketzap").join("ai_session.json"))
    }
}
