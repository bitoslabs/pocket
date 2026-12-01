//! Shared PocketZap desktop UI built on `egui`/`eframe`.
//!
//! One implementation is reused by every desktop shell (Windows, Linux, and any
//! other native launcher) so the ledger UX stays identical while the Rust core
//! (`pocketzap-ffi`) remains the single source of truth for money math and
//! validation.

#![forbid(unsafe_code)]

use std::path::PathBuf;
use std::time::{SystemTime, UNIX_EPOCH};

use eframe::egui;
use egui::{Color32, RichText};

use pocketzap_domain::{
    AdjustmentDirection, AssetSubtype, Budget, BudgetHealth, BudgetPeriod, BudgetProgress,
    Category, CategoryType, CurrencyCode, InvestmentAsset, JournalEntry, JournalMood,
    LedgerAccount, RecurringFrequency, RecurringRule, Transaction, TxType,
};
use pocketzap_ffi::{
    CategorySpending, ContractError, CoreConfig, DashboardSnapshot, JournalFilter, PocketZapCore,
    RecurringStats,
    SyncStatus, TransactionFilter, TransactionStats,
};

const MS_PER_DAY: i64 = 86_400_000;

const TX_TYPES: [TxType; 6] = [
    TxType::Income,
    TxType::Expense,
    TxType::Transfer,
    TxType::Investment,
    TxType::InvestmentReturn,
    TxType::Adjustment,
];

const ASSET_SUBTYPES: [AssetSubtype; 7] = [
    AssetSubtype::Stock,
    AssetSubtype::Bitcoin,
    AssetSubtype::Crypto,
    AssetSubtype::Fund,
    AssetSubtype::Gold,
    AssetSubtype::Business,
    AssetSubtype::Property,
];

const BUDGET_PERIODS: [BudgetPeriod; 4] = [
    BudgetPeriod::Daily,
    BudgetPeriod::Weekly,
    BudgetPeriod::Monthly,
    BudgetPeriod::Yearly,
];

const RECURRING_FREQUENCIES: [RecurringFrequency; 4] = [
    RecurringFrequency::Daily,
    RecurringFrequency::Weekly,
    RecurringFrequency::Monthly,
    RecurringFrequency::Yearly,
];

const CURRENCIES: [&str; 7] = ["SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY"];
const MOODS: [&str; 6] = ["none", "great", "good", "neutral", "stressed", "reflective"];

// ---------------------------------------------------------------------------
// Time helpers (UTC, dependency-free)
// ---------------------------------------------------------------------------

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn civil_from_days(days: i64) -> (i64, u32, u32) {
    let z = days + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = (doy - (153 * mp + 2) / 5 + 1) as u32;
    let m = if mp < 10 { mp + 3 } else { mp - 9 } as u32;
    (if m <= 2 { y + 1 } else { y }, m, d)
}

fn days_from_civil(year: i64, month: u32, day: u32) -> i64 {
    let y = if month <= 2 { year - 1 } else { year };
    let era = if y >= 0 { y } else { y - 399 } / 400;
    let yoe = y - era * 400;
    let mp = if month > 2 { month - 3 } else { month + 9 } as i64;
    let doy = (153 * mp + 2) / 5 + day as i64 - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    era * 146_097 + doe - 719_468
}

fn format_ms(ms: i64) -> String {
    if ms <= 0 {
        return "—".to_string();
    }
    let day = ms.div_euclid(MS_PER_DAY);
    let rem = ms.rem_euclid(MS_PER_DAY);
    let (y, m, d) = civil_from_days(day);
    let hour = rem / 3_600_000;
    let minute = (rem % 3_600_000) / 60_000;
    format!("{y:04}-{m:02}-{d:02} {hour:02}:{minute:02}")
}

fn format_date(ms: i64) -> String {
    if ms <= 0 {
        return today_text();
    }
    let (y, m, d) = civil_from_days(ms.div_euclid(MS_PER_DAY));
    format!("{y:04}-{m:02}-{d:02}")
}

fn format_secs(secs: i64) -> String {
    if secs <= 0 {
        "—".to_string()
    } else {
        format_ms(secs.saturating_mul(1000))
    }
}

fn today_text() -> String {
    format_date(now_ms())
}

fn parse_date_ms(text: &str) -> Option<i64> {
    let trimmed = text.trim();
    if trimmed.is_empty() {
        return None;
    }
    let mut parts = trimmed.split('-');
    let year: i64 = parts.next()?.trim().parse().ok()?;
    let month: u32 = parts.next()?.trim().parse().ok()?;
    let day: u32 = parts.next()?.trim().parse().ok()?;
    if parts.next().is_some() || !(1..=12).contains(&month) || !(1..=31).contains(&day) {
        return None;
    }
    Some(days_from_civil(year, month, day) * MS_PER_DAY)
}

fn month_bounds(at_ms: i64) -> (i64, i64) {
    let day = at_ms.div_euclid(MS_PER_DAY);
    let (year, month, _) = civil_from_days(day);
    let start = days_from_civil(year, month, 1) * MS_PER_DAY;
    let (next_year, next_month) = if month == 12 {
        (year + 1, 1)
    } else {
        (year, month + 1)
    };
    let end = days_from_civil(next_year, next_month, 1) * MS_PER_DAY;
    (start, end)
}

// ---------------------------------------------------------------------------
// Small formatting helpers
// ---------------------------------------------------------------------------

fn fmt_num(value: f64) -> String {
    if !value.is_finite() {
        return "0".to_string();
    }
    if value.fract().abs() < f64::EPSILON {
        format!("{value:.0}")
    } else {
        format!("{value}")
    }
}

fn nonempty(value: &str) -> Option<String> {
    let trimmed = value.trim();
    if trimmed.is_empty() {
        None
    } else {
        Some(trimmed.to_string())
    }
}

fn tx_type_label(tx_type: TxType) -> &'static str {
    match tx_type {
        TxType::Income => "income",
        TxType::Expense => "expense",
        TxType::Transfer => "transfer",
        TxType::Investment => "investment",
        TxType::InvestmentReturn => "investment_return",
        TxType::Adjustment => "adjustment",
    }
}

fn asset_subtype_label(subtype: AssetSubtype) -> &'static str {
    match subtype {
        AssetSubtype::Stock => "stock",
        AssetSubtype::Bitcoin => "bitcoin",
        AssetSubtype::Crypto => "crypto",
        AssetSubtype::Fund => "fund",
        AssetSubtype::Gold => "gold",
        AssetSubtype::Business => "business",
        AssetSubtype::Property => "property",
    }
}

fn budget_period_label(period: BudgetPeriod) -> &'static str {
    match period {
        BudgetPeriod::Daily => "daily",
        BudgetPeriod::Weekly => "weekly",
        BudgetPeriod::Monthly => "monthly",
        BudgetPeriod::Yearly => "yearly",
    }
}

fn frequency_label(frequency: RecurringFrequency) -> &'static str {
    match frequency {
        RecurringFrequency::Daily => "daily",
        RecurringFrequency::Weekly => "weekly",
        RecurringFrequency::Monthly => "monthly",
        RecurringFrequency::Yearly => "yearly",
    }
}

fn health_label(health: BudgetHealth) -> &'static str {
    match health {
        BudgetHealth::OnTrack => "on track",
        BudgetHealth::Warning => "warning",
        BudgetHealth::Danger => "danger",
        BudgetHealth::OverBudget => "over budget",
    }
}

fn health_color(health: BudgetHealth) -> Color32 {
    match health {
        BudgetHealth::OnTrack => Color32::from_rgb(76, 175, 80),
        BudgetHealth::Warning => Color32::from_rgb(255, 193, 7),
        BudgetHealth::Danger => Color32::from_rgb(255, 112, 67),
        BudgetHealth::OverBudget => Color32::from_rgb(229, 57, 53),
    }
}

fn account_label(accounts: &[LedgerAccount], id: &str) -> String {
    if id.is_empty() {
        return "—".to_string();
    }
    accounts
        .iter()
        .find(|a| a.id == id)
        .map(|a| format!("{} ({})", a.name, a.currency.code()))
        .unwrap_or_else(|| id.to_string())
}

fn parse_category_type(raw: &str) -> CategoryType {
    match raw.trim().to_lowercase().as_str() {
        "income" => CategoryType::Income,
        "both" => CategoryType::Both,
        _ => CategoryType::Expense,
    }
}

fn category_label(categories: &[Category], id: &str) -> String {
    if id.is_empty() {
        return "—".to_string();
    }
    categories
        .iter()
        .find(|c| c.id == id)
        .map(|c| format!("{} {}", c.icon, c.name))
        .unwrap_or_else(|| id.to_string())
}

fn asset_label(assets: &[InvestmentAsset], id: &str) -> String {
    if id.is_empty() {
        return "—".to_string();
    }
    assets
        .iter()
        .find(|a| a.id == id)
        .map(|a| {
            if a.symbol.is_empty() {
                a.name.clone()
            } else {
                format!("{} ({})", a.name, a.symbol)
            }
        })
        .unwrap_or_else(|| id.to_string())
}

fn parse_mood(raw: &str) -> Option<JournalMood> {
    match raw.trim().to_lowercase().as_str() {
        "" | "none" => None,
        "great" => Some(JournalMood::Great),
        "good" => Some(JournalMood::Good),
        "neutral" => Some(JournalMood::Neutral),
        "stressed" => Some(JournalMood::Stressed),
        "reflective" => Some(JournalMood::Reflective),
        other => Some(JournalMood::Custom(other.to_string())),
    }
}

// ---------------------------------------------------------------------------
// UI state
// ---------------------------------------------------------------------------

#[derive(Clone, Copy, PartialEq, Eq)]
enum Tab {
    Dashboard,
    Transactions,
    Journal,
    Budgets,
    Recurring,
    Settings,
}

impl Tab {
    const ALL: [Tab; 6] = [
        Tab::Dashboard,
        Tab::Transactions,
        Tab::Journal,
        Tab::Budgets,
        Tab::Recurring,
        Tab::Settings,
    ];

    fn label(self) -> &'static str {
        match self {
            Tab::Dashboard => "Dashboard",
            Tab::Transactions => "Transactions",
            Tab::Journal => "Journal",
            Tab::Budgets => "Budgets",
            Tab::Recurring => "Recurring",
            Tab::Settings => "Settings",
        }
    }
}

#[derive(Clone)]
struct TxForm {
    editing_id: Option<String>,
    tx_type: TxType,
    amount: String,
    unit: String,
    date: String,
    description: String,
    category: String,
    account_id: String,
    from_account_id: String,
    to_account_id: String,
    asset_id: String,
    asset_quantity: String,
    direction_in: bool,
    created_at: i64,
}

impl Default for TxForm {
    fn default() -> Self {
        Self {
            editing_id: None,
            tx_type: TxType::Expense,
            amount: String::new(),
            unit: "SATS".to_string(),
            date: today_text(),
            description: String::new(),
            category: String::new(),
            account_id: String::new(),
            from_account_id: String::new(),
            to_account_id: String::new(),
            asset_id: String::new(),
            asset_quantity: String::new(),
            direction_in: true,
            created_at: 0,
        }
    }
}

#[derive(Clone, Default)]
struct QuickAccountForm {
    name: String,
    currency: String,
    opening_balance: String,
}

#[derive(Clone)]
struct QuickAssetForm {
    name: String,
    subtype: AssetSubtype,
    symbol: String,
}

impl Default for QuickAssetForm {
    fn default() -> Self {
        Self {
            name: String::new(),
            subtype: AssetSubtype::Bitcoin,
            symbol: String::new(),
        }
    }
}

#[derive(Clone, Default)]
struct AccountForm {
    editing_id: Option<String>,
    name: String,
    currency: String,
    opening_balance: String,
    is_default: bool,
    created_at: i64,
}

#[derive(Clone)]
struct AssetForm {
    editing_id: Option<String>,
    name: String,
    subtype: AssetSubtype,
    symbol: String,
    created_at: i64,
}

impl Default for AssetForm {
    fn default() -> Self {
        Self {
            editing_id: None,
            name: String::new(),
            subtype: AssetSubtype::Bitcoin,
            symbol: String::new(),
            created_at: 0,
        }
    }
}

#[derive(Clone, Default)]
struct JournalForm {
    editing_id: Option<String>,
    title: String,
    text: String,
    tags: String,
    mood: String,
    created_at: i64,
}

#[derive(Clone)]
struct BudgetForm {
    editing_id: Option<String>,
    name: String,
    category_id: String,
    amount: String,
    period: BudgetPeriod,
    alert_threshold: String,
    rollover: bool,
    is_active: bool,
    start_date: String,
    end_date: String,
    created_at: i64,
}

impl Default for BudgetForm {
    fn default() -> Self {
        Self {
            editing_id: None,
            name: String::new(),
            category_id: String::new(),
            amount: String::new(),
            period: BudgetPeriod::Monthly,
            alert_threshold: "0.7".to_string(),
            rollover: false,
            is_active: true,
            start_date: today_text(),
            end_date: String::new(),
            created_at: 0,
        }
    }
}

#[derive(Clone)]
struct RecurringForm {
    editing_id: Option<String>,
    name: String,
    description: String,
    amount: String,
    tx_type: TxType,
    category_id: String,
    frequency: RecurringFrequency,
    interval: String,
    start_date: String,
    end_date: String,
    count: String,
    is_active: bool,
    generated_count: u32,
    last_generated: Option<i64>,
    next_due: i64,
    created_at: i64,
}

impl Default for RecurringForm {
    fn default() -> Self {
        Self {
            editing_id: None,
            name: String::new(),
            description: String::new(),
            amount: String::new(),
            tx_type: TxType::Expense,
            category_id: String::new(),
            frequency: RecurringFrequency::Monthly,
            interval: "1".to_string(),
            start_date: today_text(),
            end_date: String::new(),
            count: String::new(),
            is_active: true,
            generated_count: 0,
            last_generated: None,
            next_due: 0,
            created_at: 0,
        }
    }
}

#[derive(Clone)]
struct RateRow {
    currency: String,
    btc_rate: f64,
    btc_usd: f64,
    updated_at_ms: i64,
}

struct DesktopApp {
    core: PocketZapCore,
    db_label: String,
    tab: Tab,
    error: String,
    status: String,

    accounts: Vec<LedgerAccount>,
    assets: Vec<InvestmentAsset>,
    categories: Vec<Category>,
    transactions: Vec<Transaction>,
    journal: Vec<JournalEntry>,
    journal_tags: Vec<(String, usize)>,
    budgets: Vec<Budget>,
    budget_progress: Vec<BudgetProgress>,
    budget_alerts: Vec<BudgetProgress>,
    recurring: Vec<RecurringRule>,
    upcoming: Vec<RecurringRule>,
    recurring_stats: Option<RecurringStats>,
    dashboard: Option<DashboardSnapshot>,
    stats: Option<TransactionStats>,
    spending: Vec<CategorySpending>,
    sync: Option<SyncStatus>,
    relays: Vec<String>,
    relay_statuses: Vec<(String, bool, String)>,
    rates: Vec<RateRow>,
    account_info: Option<serde_json::Value>,

    tx_filter_type: String,
    tx_filter_category: String,
    journal_search: String,
    journal_tag: String,

    tx_form: TxForm,
    quick_account: QuickAccountForm,
    quick_asset: QuickAssetForm,
    account_form: AccountForm,
    asset_form: AssetForm,
    journal_form: JournalForm,
    budget_form: BudgetForm,
    recurring_form: RecurringForm,

    import_secret: String,
    import_claim_guest: bool,
    new_relay: String,
    price_currency: String,
    generated_nsec: Option<String>,
    sync_report: String,
    backup_text: String,
    restore_text: String,
    new_category_name: String,
    new_category_icon: String,
    new_category_color: String,
    new_category_type: String,
    id_seq: u64,
}

impl DesktopApp {
    fn new(core: PocketZapCore, db_label: String) -> Self {
        let mut app = Self {
            core,
            db_label,
            tab: Tab::Dashboard,
            error: String::new(),
            status: "Ready".to_string(),
            accounts: Vec::new(),
            assets: Vec::new(),
            categories: Vec::new(),
            transactions: Vec::new(),
            journal: Vec::new(),
            journal_tags: Vec::new(),
            budgets: Vec::new(),
            budget_progress: Vec::new(),
            budget_alerts: Vec::new(),
            recurring: Vec::new(),
            upcoming: Vec::new(),
            recurring_stats: None,
            dashboard: None,
            stats: None,
            spending: Vec::new(),
            sync: None,
            relays: Vec::new(),
            relay_statuses: Vec::new(),
            rates: Vec::new(),
            account_info: None,
            tx_filter_type: "all".to_string(),
            tx_filter_category: String::new(),
            journal_search: String::new(),
            journal_tag: String::new(),
            tx_form: TxForm::default(),
            quick_account: QuickAccountForm {
                currency: "SATS".to_string(),
                ..QuickAccountForm::default()
            },
            quick_asset: QuickAssetForm::default(),
            account_form: AccountForm::default(),
            asset_form: AssetForm::default(),
            journal_form: JournalForm::default(),
            budget_form: BudgetForm::default(),
            recurring_form: RecurringForm::default(),
            import_secret: String::new(),
            import_claim_guest: true,
            new_relay: String::new(),
            price_currency: "USD".to_string(),
            generated_nsec: None,
            sync_report: String::new(),
            backup_text: String::new(),
            restore_text: String::new(),
            new_category_name: String::new(),
            new_category_icon: "🏷️".to_string(),
            new_category_color: "#8C8C8C".to_string(),
            new_category_type: "expense".to_string(),
            id_seq: 0,
        };
        app.refresh_all();
        app
    }

    // -- Shared helpers ----------------------------------------------------

    fn capture<T>(&mut self, result: Result<T, ContractError>) -> Option<T> {
        match result {
            Ok(value) => Some(value),
            Err(error) => {
                self.error = error.to_string();
                None
            }
        }
    }

    fn set_ok(&mut self, message: impl Into<String>) {
        self.status = message.into();
        self.error.clear();
    }

    fn next_id(&mut self, prefix: &str) -> String {
        self.id_seq = self.id_seq.wrapping_add(1);
        format!("{prefix}_{}_{}", now_ms(), self.id_seq)
    }

    fn info_str(&self, key: &str) -> String {
        self.account_info
            .as_ref()
            .and_then(|value| value.get(key))
            .and_then(|value| value.as_str())
            .unwrap_or("")
            .to_string()
    }

    fn info_bool(&self, key: &str) -> bool {
        self.account_info
            .as_ref()
            .and_then(|value| value.get(key))
            .and_then(|value| value.as_bool())
            .unwrap_or(false)
    }

    // -- Refresh -----------------------------------------------------------

    fn refresh_all(&mut self) {
        self.refresh_accounts();
        self.refresh_assets();
        self.refresh_categories();
        self.refresh_transactions();
        self.refresh_journal();
        self.refresh_budgets();
        self.refresh_recurring();
        self.refresh_dashboard();
        self.refresh_relays();
        self.refresh_rates();
        self.refresh_account_info();
    }

    fn refresh_accounts(&mut self) {
        let result = self.core.list_accounts();
        if let Some(value) = self.capture(result) {
            self.accounts = value;
        }
    }

    fn refresh_assets(&mut self) {
        let result = self.core.list_assets();
        if let Some(value) = self.capture(result) {
            self.assets = value;
        }
    }

    fn refresh_categories(&mut self) {
        let result = self.core.list_categories();
        if let Some(value) = self.capture(result) {
            self.categories = value;
        }
    }

    fn refresh_transactions(&mut self) {
        let filter = TransactionFilter {
            tx_type: if self.tx_filter_type == "all" {
                None
            } else {
                Some(self.tx_filter_type.clone())
            },
            category: nonempty(&self.tx_filter_category),
            start_date: None,
            end_date: None,
            limit: Some(500),
        };
        let result = self.core.filter_transactions(&filter);
        if let Some(value) = self.capture(result) {
            self.transactions = value;
        }
    }

    fn refresh_journal(&mut self) {
        let filter = JournalFilter {
            tag: nonempty(&self.journal_tag),
            search: nonempty(&self.journal_search),
            start_date: None,
            end_date: None,
            limit: Some(500),
        };
        let result = self.core.filter_journal(&filter);
        if let Some(value) = self.capture(result) {
            self.journal = value;
        }
        let tags = self.core.journal_tags();
        if let Some(value) = self.capture(tags) {
            self.journal_tags = value.into_iter().collect();
        }
    }

    fn refresh_budgets(&mut self) {
        let now = now_ms();
        let result = self.core.list_budgets();
        if let Some(value) = self.capture(result) {
            self.budgets = value;
        }
        let progress = self.core.all_budget_progress(now);
        if let Some(value) = self.capture(progress) {
            self.budget_progress = value;
        }
        let alerts = self.core.budget_alerts(now);
        if let Some(value) = self.capture(alerts) {
            self.budget_alerts = value;
        }
    }

    fn refresh_recurring(&mut self) {
        let now = now_ms();
        let result = self.core.list_recurring();
        if let Some(value) = self.capture(result) {
            self.recurring = value;
        }
        let upcoming = self.core.upcoming_recurring(30, now);
        if let Some(value) = self.capture(upcoming) {
            self.upcoming = value;
        }
        let stats = self.core.recurring_stats(now);
        if let Some(value) = self.capture(stats) {
            self.recurring_stats = Some(value);
        }
    }

    fn refresh_dashboard(&mut self) {
        let now = now_ms();
        let (start, end) = month_bounds(now);
        let snapshot = self.core.dashboard_snapshot(start, end);
        if let Some(value) = self.capture(snapshot) {
            self.dashboard = Some(value);
        }
        let stats = self.core.transaction_stats(now);
        if let Some(value) = self.capture(stats) {
            self.stats = Some(value);
        }
        let sync = self.core.sync_status();
        if let Some(value) = self.capture(sync) {
            self.sync = Some(value);
        }
        let alerts = self.core.budget_alerts(now);
        if let Some(value) = self.capture(alerts) {
            self.budget_alerts = value;
        }
        let spending = self.core.spending_by_category(30, now);
        if let Some(value) = self.capture(spending) {
            self.spending = value;
        }
    }

    fn refresh_relays(&mut self) {
        let result = self.core.relays();
        if let Some(value) = self.capture(result) {
            self.relays = value;
        }
    }

    fn refresh_rates(&mut self) {
        let result = self.core.cached_rates();
        if let Some(value) = self.capture(result) {
            self.rates = value
                .into_iter()
                .map(|quote| RateRow {
                    currency: quote.currency,
                    btc_rate: quote.btc_rate,
                    btc_usd: quote.btc_usd,
                    updated_at_ms: quote.updated_at_ms,
                })
                .collect();
        }
    }

    fn refresh_sync(&mut self) {
        let result = self.core.sync_status();
        if let Some(value) = self.capture(result) {
            self.sync = Some(value);
        }
    }

    fn refresh_account_info(&mut self) {
        let result = self.core.account_info();
        if let Some(value) = self.capture(result) {
            self.account_info = Some(value);
        }
    }

    // -- Mutation actions --------------------------------------------------

    fn save_quick_account(&mut self) {
        let form = self.quick_account.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Account name is required".to_string();
            return;
        }
        let opening_balance = match form.opening_balance.trim() {
            "" => 0.0,
            raw => match raw.parse::<f64>() {
                Ok(value) if value.is_finite() => value,
                _ => {
                    self.error = "Opening balance must be a number".to_string();
                    return;
                }
            },
        };
        let id = self.next_id("acc");
        let account = LedgerAccount {
            id,
            owner: String::new(),
            name,
            currency: CurrencyCode::parse(&form.currency),
            opening_balance,
            is_default: false,
            created_at: 0,
            updated_at: 0,
        };
        let result = self.core.upsert_account(account, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Account {} created", saved.name));
                self.quick_account = QuickAccountForm {
                    currency: "SATS".to_string(),
                    ..QuickAccountForm::default()
                };
                self.refresh_accounts();
                self.refresh_dashboard();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn save_quick_asset(&mut self) {
        let form = self.quick_asset.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Asset name is required".to_string();
            return;
        }
        let id = self.next_id("ast");
        let asset = InvestmentAsset {
            id,
            owner: String::new(),
            name,
            subtype: form.subtype,
            symbol: form.symbol.trim().to_string(),
            created_at: 0,
            updated_at: 0,
        };
        let result = self.core.upsert_asset(asset, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Asset {} created", saved.name));
                self.quick_asset = QuickAssetForm::default();
                self.refresh_assets();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn save_account_form(&mut self) {
        let form = self.account_form.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Account name is required".to_string();
            return;
        }
        let opening_balance = match form.opening_balance.trim() {
            "" => 0.0,
            raw => match raw.parse::<f64>() {
                Ok(value) if value.is_finite() => value,
                _ => {
                    self.error = "Opening balance must be a number".to_string();
                    return;
                }
            },
        };
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("acc"));
        let account = LedgerAccount {
            id,
            owner: String::new(),
            name,
            currency: CurrencyCode::parse(&form.currency),
            opening_balance,
            is_default: form.is_default,
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_account(account, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Account {} saved", saved.name));
                self.account_form = AccountForm::default();
                self.refresh_accounts();
                self.refresh_dashboard();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn save_asset_form(&mut self) {
        let form = self.asset_form.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Asset name is required".to_string();
            return;
        }
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("ast"));
        let asset = InvestmentAsset {
            id,
            owner: String::new(),
            name,
            subtype: form.subtype,
            symbol: form.symbol.trim().to_string(),
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_asset(asset, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Asset {} saved", saved.name));
                self.asset_form = AssetForm::default();
                self.refresh_assets();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn edit_account(&mut self, account: &LedgerAccount) {
        self.account_form = AccountForm {
            editing_id: Some(account.id.clone()),
            name: account.name.clone(),
            currency: account.currency.code().to_string(),
            opening_balance: fmt_num(account.opening_balance),
            is_default: account.is_default,
            created_at: account.created_at,
        };
    }

    fn edit_asset(&mut self, asset: &InvestmentAsset) {
        self.asset_form = AssetForm {
            editing_id: Some(asset.id.clone()),
            name: asset.name.clone(),
            subtype: asset.subtype,
            symbol: asset.symbol.clone(),
            created_at: asset.created_at,
        };
    }

    fn edit_transaction(&mut self, tx: &Transaction) {
        self.tx_form = TxForm {
            editing_id: Some(tx.id.clone()),
            tx_type: tx.tx_type,
            amount: fmt_num(tx.amount),
            unit: tx.unit.code().to_string(),
            date: format_date(tx.created_at),
            description: tx.description.clone().unwrap_or_default(),
            category: tx.category.clone().unwrap_or_default(),
            account_id: tx.account_id.clone().unwrap_or_default(),
            from_account_id: tx.from_account_id.clone().unwrap_or_default(),
            to_account_id: tx.to_account_id.clone().unwrap_or_default(),
            asset_id: tx.asset_id.clone().unwrap_or_default(),
            asset_quantity: tx.asset_quantity.map(fmt_num).unwrap_or_else(String::new),
            direction_in: tx.direction != Some(AdjustmentDirection::Out),
            created_at: tx.created_at,
        };
    }

    fn save_tx_form(&mut self) {
        let form = self.tx_form.clone();
        let amount = match form.amount.trim().parse::<f64>() {
            Ok(value) if value.is_finite() && value > 0.0 => value,
            _ => {
                self.error = "Amount must be a positive number".to_string();
                return;
            }
        };
        let created_at = if form.date.trim().is_empty() {
            if form.created_at > 0 {
                form.created_at
            } else {
                now_ms()
            }
        } else {
            match parse_date_ms(&form.date) {
                Some(value) => value,
                None => {
                    self.error = "Invalid date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let asset_quantity = match form.asset_quantity.trim() {
            "" => None,
            raw => match raw.parse::<f64>() {
                Ok(value) if value.is_finite() => Some(value),
                _ => {
                    self.error = "Asset quantity must be a number".to_string();
                    return;
                }
            },
        };
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("tx"));
        let mut tx = Transaction {
            id,
            owner: String::new(),
            tx_type: form.tx_type,
            amount,
            unit: CurrencyCode::parse(&form.unit),
            fiat_amount: None,
            fiat_currency: None,
            sats_amount: None,
            description: nonempty(&form.description),
            category: nonempty(&form.category),
            direction: None,
            account_id: None,
            from_account_id: None,
            to_account_id: None,
            asset_id: None,
            asset_quantity: None,
            sender: None,
            sender_pubkey: None,
            recipient: None,
            bolt11: None,
            preimage: None,
            event_id: None,
            relay: None,
            is_manual: true,
            created_at,
            updated_at: 0,
        };
        match form.tx_type {
            TxType::Income | TxType::Expense | TxType::Adjustment => {
                tx.account_id = nonempty(&form.account_id);
                if form.tx_type == TxType::Adjustment {
                    tx.direction = Some(if form.direction_in {
                        AdjustmentDirection::In
                    } else {
                        AdjustmentDirection::Out
                    });
                }
            }
            TxType::Transfer => {
                tx.from_account_id = nonempty(&form.from_account_id);
                tx.to_account_id = nonempty(&form.to_account_id);
            }
            TxType::Investment => {
                tx.from_account_id = nonempty(&form.from_account_id);
                tx.asset_id = nonempty(&form.asset_id);
                tx.asset_quantity = asset_quantity;
            }
            TxType::InvestmentReturn => {
                tx.to_account_id = nonempty(&form.to_account_id);
                tx.asset_id = nonempty(&form.asset_id);
                tx.asset_quantity = asset_quantity;
            }
        }
        let result = self.core.upsert_transaction(tx, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!(
                    "{} transaction saved",
                    tx_type_label(saved.tx_type)
                ));
                self.tx_form = TxForm::default();
                self.refresh_transactions();
                self.refresh_dashboard();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn edit_journal(&mut self, entry: &JournalEntry) {
        self.journal_form = JournalForm {
            editing_id: Some(entry.id.clone()),
            title: entry.title.clone(),
            text: entry.text.clone(),
            tags: entry.tags.join(", "),
            mood: entry
                .mood
                .as_ref()
                .map(|mood| match mood {
                    JournalMood::Great => "great".to_string(),
                    JournalMood::Good => "good".to_string(),
                    JournalMood::Neutral => "neutral".to_string(),
                    JournalMood::Stressed => "stressed".to_string(),
                    JournalMood::Reflective => "reflective".to_string(),
                    JournalMood::Custom(value) => value.clone(),
                })
                .unwrap_or_else(|| "none".to_string()),
            created_at: entry.created_at,
        };
    }

    fn save_journal_form(&mut self) {
        let form = self.journal_form.clone();
        if form.title.trim().is_empty() && form.text.trim().is_empty() {
            self.error = "Journal needs a title or text".to_string();
            return;
        }
        let tags: Vec<String> = form
            .tags
            .split(',')
            .map(str::trim)
            .filter(|tag| !tag.is_empty())
            .map(str::to_string)
            .collect();
        let tag = tags
            .first()
            .cloned()
            .unwrap_or_else(|| "personal".to_string());
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("journal"));
        let entry = JournalEntry {
            id,
            owner: String::new(),
            title: form.title.trim().to_string(),
            text: form.text.clone(),
            tag,
            tags,
            mood: parse_mood(&form.mood),
            linked_transaction: None,
            event_id: None,
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_journal(entry, now_ms());
        match result {
            Ok(_) => {
                self.set_ok("Journal entry saved");
                self.journal_form = JournalForm::default();
                self.refresh_journal();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn edit_budget(&mut self, budget: &Budget) {
        self.budget_form = BudgetForm {
            editing_id: Some(budget.id.clone()),
            name: budget.name.clone(),
            category_id: budget.category_id.clone(),
            amount: fmt_num(budget.amount),
            period: budget.period,
            alert_threshold: fmt_num(budget.alert_threshold),
            rollover: budget.rollover,
            is_active: budget.is_active,
            start_date: format_date(budget.start_date),
            end_date: budget.end_date.map(format_date).unwrap_or_else(String::new),
            created_at: budget.created_at,
        };
    }

    fn save_budget_form(&mut self) {
        let form = self.budget_form.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Budget name is required".to_string();
            return;
        }
        let amount = match form.amount.trim().parse::<f64>() {
            Ok(value) if value.is_finite() && value > 0.0 => value,
            _ => {
                self.error = "Budget amount must be positive".to_string();
                return;
            }
        };
        let alert_threshold = match form.alert_threshold.trim() {
            "" => 0.7,
            raw => match raw.parse::<f64>() {
                Ok(value) if value.is_finite() => value,
                _ => {
                    self.error = "Alert threshold must be a number".to_string();
                    return;
                }
            },
        };
        let start_date = if form.start_date.trim().is_empty() {
            now_ms()
        } else {
            match parse_date_ms(&form.start_date) {
                Some(value) => value,
                None => {
                    self.error = "Invalid start date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let end_date = if form.end_date.trim().is_empty() {
            None
        } else {
            match parse_date_ms(&form.end_date) {
                Some(value) => Some(value),
                None => {
                    self.error = "Invalid end date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("budget"));
        let budget = Budget {
            id,
            owner: String::new(),
            name,
            category_id: form.category_id.clone(),
            amount,
            period: form.period,
            start_date,
            end_date,
            alert_threshold,
            rollover: form.rollover,
            is_active: form.is_active,
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_budget(budget, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Budget {} saved", saved.name));
                self.budget_form = BudgetForm::default();
                self.refresh_budgets();
                self.refresh_dashboard();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn edit_recurring(&mut self, rule: &RecurringRule) {
        self.recurring_form = RecurringForm {
            editing_id: Some(rule.id.clone()),
            name: rule.name.clone(),
            description: rule.description.clone(),
            amount: fmt_num(rule.amount),
            tx_type: rule.tx_type,
            category_id: rule.category_id.clone().unwrap_or_default(),
            frequency: rule.frequency,
            interval: rule.interval.to_string(),
            start_date: format_date(rule.start_date),
            end_date: rule.end_date.map(format_date).unwrap_or_default(),
            count: rule.count.map(|c| c.to_string()).unwrap_or_default(),
            is_active: rule.is_active,
            generated_count: rule.generated_count,
            last_generated: rule.last_generated,
            next_due: rule.next_due,
            created_at: rule.created_at,
        };
    }

    fn save_recurring_form(&mut self) {
        let form = self.recurring_form.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Recurring rule name is required".to_string();
            return;
        }
        let amount = match form.amount.trim().parse::<f64>() {
            Ok(value) if value.is_finite() && value > 0.0 => value,
            _ => {
                self.error = "Recurring amount must be positive".to_string();
                return;
            }
        };
        let interval = match form.interval.trim() {
            "" => 1,
            raw => match raw.parse::<u32>() {
                Ok(value) if value >= 1 => value,
                _ => {
                    self.error = "Interval must be a whole number >= 1".to_string();
                    return;
                }
            },
        };
        let start_date = if form.start_date.trim().is_empty() {
            now_ms()
        } else {
            match parse_date_ms(&form.start_date) {
                Some(value) => value,
                None => {
                    self.error = "Invalid start date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let end_date = if form.end_date.trim().is_empty() {
            None
        } else {
            match parse_date_ms(&form.end_date) {
                Some(value) => Some(value),
                None => {
                    self.error = "Invalid end date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let count = match form.count.trim() {
            "" => None,
            raw => match raw.parse::<u32>() {
                Ok(value) => Some(value),
                Err(_) => {
                    self.error = "Count must be a whole number".to_string();
                    return;
                }
            },
        };
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("recurring"));
        let rule = RecurringRule {
            id,
            owner: String::new(),
            name,
            description: form.description.trim().to_string(),
            amount,
            tx_type: form.tx_type,
            category_id: nonempty(&form.category_id),
            frequency: form.frequency,
            interval,
            start_date,
            end_date,
            count,
            day_of_week: None,
            day_of_month: None,
            month_of_year: None,
            is_active: form.is_active,
            last_generated: form.last_generated,
            next_due: form.next_due,
            generated_count: form.generated_count,
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_recurring(rule, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Recurring rule {} saved", saved.name));
                self.recurring_form = RecurringForm::default();
                self.refresh_recurring();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    // -- UI: shell ---------------------------------------------------------

    fn top_bar(&mut self, ctx: &egui::Context) {
        egui::TopBottomPanel::top("pocketzap_top").show(ctx, |ui| {
            ui.horizontal_wrapped(|ui| {
                ui.heading("PocketZap");
                ui.separator();
                ui.label(format!("DB: {}", self.db_label));
                ui.separator();
                if !self.error.is_empty() {
                    ui.colored_label(
                        Color32::from_rgb(229, 57, 53),
                        format!("Error: {}", self.error),
                    );
                } else if !self.status.is_empty() {
                    ui.colored_label(Color32::from_rgb(76, 175, 80), &self.status);
                }
            });
        });
    }

    fn side_bar(&mut self, ctx: &egui::Context) {
        egui::SidePanel::left("pocketzap_nav")
            .resizable(false)
            .default_width(170.0)
            .show(ctx, |ui| {
                ui.add_space(8.0);
                ui.heading("Navigate");
                ui.separator();
                for tab in Tab::ALL {
                    if ui.selectable_label(self.tab == tab, tab.label()).clicked()
                        && self.tab != tab
                    {
                        self.tab = tab;
                        self.refresh_all();
                    }
                }
                ui.add_space(12.0);
                if ui.button("Refresh all").clicked() {
                    self.refresh_all();
                }
                ui.add_space(12.0);
                ui.separator();
                if let Some(sync) = self.sync.clone() {
                    ui.label(format!("Pending: {}", sync.pending));
                    ui.label(if sync.authenticated {
                        "Signed in"
                    } else {
                        "Guest mode"
                    });
                }
            });
    }

    fn central(&mut self, ctx: &egui::Context) {
        egui::CentralPanel::default().show(ctx, |ui| {
            egui::ScrollArea::vertical()
                .auto_shrink([false, false])
                .show(ui, |ui| match self.tab {
                    Tab::Dashboard => self.tab_dashboard(ui),
                    Tab::Transactions => self.tab_transactions(ui),
                    Tab::Journal => self.tab_journal(ui),
                    Tab::Budgets => self.tab_budgets(ui),
                    Tab::Recurring => self.tab_recurring(ui),
                    Tab::Settings => self.tab_settings(ui),
                });
        });
    }

    // -- UI: Dashboard -----------------------------------------------------

    fn tab_dashboard(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            ui.heading("Dashboard");
            if ui.button("Refresh").clicked() {
                self.refresh_dashboard();
                self.refresh_transactions();
            }
        });
        ui.separator();

        if let Some(snapshot) = self.dashboard.clone() {
            ui.horizontal(|ui| {
                ui.vertical(|ui| {
                    ui.label(RichText::new("Primary cash balance").weak());
                    ui.heading(format!("{:.2}", snapshot.primary_cash_balance));
                });
                ui.separator();
                ui.vertical(|ui| {
                    ui.label(RichText::new("Owner").weak());
                    ui.label(&snapshot.owner);
                });
            });

            ui.add_space(8.0);
            ui.heading("Balances by currency");
            egui::Grid::new("dashboard_balances")
                .num_columns(2)
                .striped(true)
                .show(ui, |ui| {
                    for (currency, amount) in &snapshot.balances_by_currency {
                        ui.label(currency);
                        ui.monospace(format!("{amount:.2}"));
                        ui.end_row();
                    }
                    if snapshot.balances_by_currency.is_empty() {
                        ui.label("No accounts yet");
                        ui.end_row();
                    }
                });

            ui.add_space(8.0);
            ui.heading("Current month");
            egui::Grid::new("dashboard_totals")
                .num_columns(2)
                .striped(true)
                .show(ui, |ui| {
                    let totals = &snapshot.period_totals;
                    for (label, value) in [
                        ("Income", totals.income),
                        ("Expenses", totals.expenses),
                        ("Invested", totals.invested),
                        ("Returned", totals.returned),
                        ("Adjustments", totals.adjustments),
                        ("Net cash flow", totals.net_cash_flow),
                    ] {
                        ui.label(label);
                        ui.monospace(format!("{value:.2}"));
                        ui.end_row();
                    }
                });

            ui.add_space(8.0);
            ui.heading("Spending by category (30 days)");
            if self.spending.is_empty() {
                ui.label("No spending in the last 30 days");
            } else {
                for item in self.spending.iter().take(6) {
                    ui.horizontal(|ui| {
                        ui.label(format!("{} {}", item.icon, item.name));
                        ui.monospace(format!("{:.2}", item.amount));
                        ui.weak(format!("{:.0}%", item.percentage));
                    });
                    ui.add(
                        egui::ProgressBar::new((item.percentage / 100.0) as f32)
                            .desired_width(320.0),
                    );
                }
            }

            ui.add_space(8.0);
            ui.heading("Asset positions");
            egui::Grid::new("dashboard_assets")
                .num_columns(4)
                .striped(true)
                .show(ui, |ui| {
                    ui.label(RichText::new("Asset").strong());
                    ui.label(RichText::new("Quantity").strong());
                    ui.label(RichText::new("Cost basis").strong());
                    ui.label(RichText::new("Returned").strong());
                    ui.end_row();
                    for (asset_id, position) in &snapshot.asset_positions {
                        ui.label(asset_label(&self.assets, asset_id));
                        ui.monospace(fmt_num(position.quantity));
                        ui.monospace(format!("{:.2}", position.cost_basis));
                        ui.monospace(format!("{:.2}", position.returned_cost));
                        ui.end_row();
                    }
                    if snapshot.asset_positions.is_empty() {
                        ui.label("No investment positions");
                        ui.end_row();
                    }
                });
        } else {
            ui.colored_label(Color32::from_rgb(229, 57, 53), "Dashboard unavailable");
        }

        ui.add_space(8.0);
        ui.heading("Sync status");
        if let Some(sync) = self.sync.clone() {
            ui.label(format!(
                "{} · {} · pending {} · last synced {}",
                if sync.online { "online" } else { "offline" },
                if sync.authenticated {
                    "authenticated"
                } else {
                    "guest"
                },
                sync.pending,
                format_ms(sync.last_synced_at)
            ));
            if !sync.error.is_empty() {
                ui.colored_label(Color32::from_rgb(229, 57, 53), &sync.error);
            }
        } else {
            ui.label("Unavailable");
        }

        ui.add_space(8.0);
        ui.heading("Budget alerts");
        if self.budget_alerts.is_empty() {
            ui.label("No budget alerts");
        } else {
            for alert in self.budget_alerts.clone() {
                let name = self
                    .budgets
                    .iter()
                    .find(|b| b.id == alert.budget_id)
                    .map(|b| b.name.clone())
                    .unwrap_or_else(|| alert.budget_id.clone());
                ui.colored_label(
                    health_color(alert.health),
                    format!(
                        "{} · {} · {:.0}% ({:.2}/{:.2})",
                        name,
                        health_label(alert.health),
                        alert.percentage,
                        alert.spent,
                        alert.limit
                    ),
                );
            }
        }

        ui.add_space(8.0);
        ui.heading("Recent transactions");
        egui::Grid::new("dashboard_recent")
            .num_columns(5)
            .striped(true)
            .show(ui, |ui| {
                ui.label(RichText::new("Date").strong());
                ui.label(RichText::new("Type").strong());
                ui.label(RichText::new("Amount").strong());
                ui.label(RichText::new("Category").strong());
                ui.label(RichText::new("Description").strong());
                ui.end_row();
                for tx in self.transactions.iter().take(5) {
                    ui.label(format_date(tx.created_at));
                    ui.label(tx_type_label(tx.tx_type));
                    ui.monospace(format!("{} {}", fmt_num(tx.amount), tx.unit.code()));
                    ui.label(
                        tx.category
                            .as_deref()
                            .map(|id| category_label(&self.categories, id))
                            .unwrap_or_else(|| "—".to_string()),
                    );
                    ui.label(tx.description.clone().unwrap_or_default());
                    ui.end_row();
                }
                if self.transactions.is_empty() {
                    ui.label("No transactions yet");
                    ui.end_row();
                }
            });
    }

    // -- UI: Transactions --------------------------------------------------

    fn tab_transactions(&mut self, ui: &mut egui::Ui) {
        ui.heading("Transactions");
        ui.separator();
        self.tx_filters(ui);

        let txs = self.transactions.clone();
        let accounts = self.accounts.clone();
        let assets = self.assets.clone();
        let categories = self.categories.clone();
        let mut edit: Option<Transaction> = None;
        let mut delete: Option<String> = None;

        egui::Grid::new("tx_table")
            .num_columns(8)
            .striped(true)
            .show(ui, |ui| {
                for header in [
                    "Date",
                    "Type",
                    "Amount",
                    "Account",
                    "Category",
                    "Asset",
                    "Description",
                    "Actions",
                ] {
                    ui.label(RichText::new(header).strong());
                }
                ui.end_row();
                for tx in &txs {
                    ui.label(format_date(tx.created_at));
                    ui.label(tx_type_label(tx.tx_type));
                    ui.monospace(format!("{} {}", fmt_num(tx.amount), tx.unit.code()));
                    let account_id = tx
                        .account_id
                        .clone()
                        .or_else(|| tx.from_account_id.clone())
                        .or_else(|| tx.to_account_id.clone())
                        .unwrap_or_default();
                    ui.label(account_label(&accounts, &account_id));
                    ui.label(
                        tx.category
                            .as_deref()
                            .map(|id| category_label(&categories, id))
                            .unwrap_or_else(|| "—".to_string()),
                    );
                    ui.label(
                        tx.asset_id
                            .as_deref()
                            .map(|id| asset_label(&assets, id))
                            .unwrap_or_else(|| "—".to_string()),
                    );
                    ui.label(tx.description.clone().unwrap_or_default());
                    ui.horizontal(|ui| {
                        if ui.small_button("Edit").clicked() {
                            edit = Some(tx.clone());
                        }
                        if ui.small_button("Delete").clicked() {
                            delete = Some(tx.id.clone());
                        }
                    });
                    ui.end_row();
                }
                if txs.is_empty() {
                    ui.label("No transactions match the current filters");
                    ui.end_row();
                }
            });

        if let Some(tx) = edit {
            self.edit_transaction(&tx);
        }
        if let Some(id) = delete {
            let result = self.core.delete_transaction(&id, now_ms());
            match result {
                Ok(()) => {
                    self.set_ok("Transaction deleted");
                    self.refresh_transactions();
                    self.refresh_dashboard();
                }
                Err(error) => self.error = error.to_string(),
            }
        }

        self.tx_form_ui(ui);

        ui.add_space(8.0);
        ui.collapsing("Create account", |ui| self.quick_account_ui(ui));
        ui.collapsing("Create asset", |ui| self.quick_asset_ui(ui));
    }

    fn tx_filters(&mut self, ui: &mut egui::Ui) {
        let categories = self.categories.clone();
        let mut changed = false;
        ui.horizontal_wrapped(|ui| {
            ui.label("Type:");
            egui::ComboBox::from_id_salt("tx_filter_type")
                .selected_text(if self.tx_filter_type == "all" {
                    "All".to_string()
                } else {
                    self.tx_filter_type.clone()
                })
                .show_ui(ui, |ui| {
                    for option in [
                        "all",
                        "income",
                        "expense",
                        "transfer",
                        "investment",
                        "investment_return",
                        "adjustment",
                    ] {
                        if ui
                            .selectable_value(&mut self.tx_filter_type, option.to_string(), option)
                            .changed()
                        {
                            changed = true;
                        }
                    }
                });
            ui.separator();
            ui.label("Category:");
            let selected = if self.tx_filter_category.is_empty() {
                "All".to_string()
            } else {
                category_label(&categories, &self.tx_filter_category)
            };
            egui::ComboBox::from_id_salt("tx_filter_category")
                .selected_text(selected)
                .show_ui(ui, |ui| {
                    if ui
                        .selectable_value(
                            &mut self.tx_filter_category,
                            String::new(),
                            "All categories",
                        )
                        .changed()
                    {
                        changed = true;
                    }
                    for category in &categories {
                        if ui
                            .selectable_value(
                                &mut self.tx_filter_category,
                                category.id.clone(),
                                format!("{} {}", category.icon, category.name),
                            )
                            .changed()
                        {
                            changed = true;
                        }
                    }
                });
        });
        if changed {
            self.refresh_transactions();
        }
    }

    fn tx_form_ui(&mut self, ui: &mut egui::Ui) {
        ui.add_space(8.0);
        ui.separator();
        let editing = self.tx_form.editing_id.is_some();
        ui.heading(if editing {
            "Edit transaction"
        } else {
            "New transaction"
        });

        let accounts = self.accounts.clone();
        let assets = self.assets.clone();
        let categories = self.categories.clone();
        let form = &mut self.tx_form;
        egui::Grid::new("tx_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Type");
                egui::ComboBox::from_id_salt("tx_form_type")
                    .selected_text(tx_type_label(form.tx_type))
                    .show_ui(ui, |ui| {
                        for option in TX_TYPES {
                            ui.selectable_value(&mut form.tx_type, option, tx_type_label(option));
                        }
                    });
                ui.end_row();

                ui.label("Amount");
                ui.text_edit_singleline(&mut form.amount);
                ui.end_row();

                ui.label("Unit");
                egui::ComboBox::from_id_salt("tx_form_unit")
                    .selected_text(form.unit.clone())
                    .show_ui(ui, |ui| {
                        for currency in CURRENCIES {
                            ui.selectable_value(&mut form.unit, currency.to_string(), currency);
                        }
                    });
                ui.end_row();

                ui.label("Date (YYYY-MM-DD)");
                ui.text_edit_singleline(&mut form.date);
                ui.end_row();

                ui.label("Description");
                ui.text_edit_singleline(&mut form.description);
                ui.end_row();

                ui.label("Category");
                egui::ComboBox::from_id_salt("tx_form_category")
                    .selected_text(category_label(&categories, &form.category))
                    .show_ui(ui, |ui| {
                        ui.selectable_value(&mut form.category, String::new(), "—");
                        for category in &categories {
                            ui.selectable_value(
                                &mut form.category,
                                category.id.clone(),
                                format!("{} {}", category.icon, category.name),
                            );
                        }
                    });
                ui.end_row();

                match form.tx_type {
                    TxType::Income | TxType::Expense | TxType::Adjustment => {
                        ui.label("Account");
                        egui::ComboBox::from_id_salt("tx_form_account")
                            .selected_text(account_label(&accounts, &form.account_id))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(&mut form.account_id, String::new(), "—");
                                for account in &accounts {
                                    ui.selectable_value(
                                        &mut form.account_id,
                                        account.id.clone(),
                                        format!("{} ({})", account.name, account.currency.code()),
                                    );
                                }
                            });
                        ui.end_row();
                        if form.tx_type == TxType::Adjustment {
                            ui.label("Direction");
                            ui.checkbox(&mut form.direction_in, "Cash in");
                            ui.end_row();
                        }
                    }
                    TxType::Transfer => {
                        ui.label("From account");
                        egui::ComboBox::from_id_salt("tx_form_from")
                            .selected_text(account_label(&accounts, &form.from_account_id))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(&mut form.from_account_id, String::new(), "—");
                                for account in &accounts {
                                    ui.selectable_value(
                                        &mut form.from_account_id,
                                        account.id.clone(),
                                        format!("{} ({})", account.name, account.currency.code()),
                                    );
                                }
                            });
                        ui.end_row();
                        ui.label("To account");
                        egui::ComboBox::from_id_salt("tx_form_to")
                            .selected_text(account_label(&accounts, &form.to_account_id))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(&mut form.to_account_id, String::new(), "—");
                                for account in &accounts {
                                    ui.selectable_value(
                                        &mut form.to_account_id,
                                        account.id.clone(),
                                        format!("{} ({})", account.name, account.currency.code()),
                                    );
                                }
                            });
                        ui.end_row();
                    }
                    TxType::Investment | TxType::InvestmentReturn => {
                        let account_field = if form.tx_type == TxType::Investment {
                            "From account"
                        } else {
                            "To account"
                        };
                        ui.label(account_field);
                        let target = if form.tx_type == TxType::Investment {
                            &mut form.from_account_id
                        } else {
                            &mut form.to_account_id
                        };
                        egui::ComboBox::from_id_salt("tx_form_investment_account")
                            .selected_text(account_label(&accounts, target))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(target, String::new(), "—");
                                for account in &accounts {
                                    ui.selectable_value(
                                        target,
                                        account.id.clone(),
                                        format!("{} ({})", account.name, account.currency.code()),
                                    );
                                }
                            });
                        ui.end_row();
                        ui.label("Asset");
                        egui::ComboBox::from_id_salt("tx_form_asset")
                            .selected_text(asset_label(&assets, &form.asset_id))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(&mut form.asset_id, String::new(), "—");
                                for asset in &assets {
                                    let label = if asset.symbol.is_empty() {
                                        asset.name.clone()
                                    } else {
                                        format!("{} ({})", asset.name, asset.symbol)
                                    };
                                    ui.selectable_value(
                                        &mut form.asset_id,
                                        asset.id.clone(),
                                        label,
                                    );
                                }
                            });
                        ui.end_row();
                        ui.label("Asset quantity");
                        ui.text_edit_singleline(&mut form.asset_quantity);
                        ui.end_row();
                    }
                }
            });

        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save changes"
                } else {
                    "Add transaction"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.tx_form = TxForm::default();
        }
        if save {
            self.save_tx_form();
        }
    }

    fn quick_account_ui(&mut self, ui: &mut egui::Ui) {
        let form = &mut self.quick_account;
        egui::Grid::new("quick_account_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Currency");
                egui::ComboBox::from_id_salt("quick_account_currency")
                    .selected_text(form.currency.clone())
                    .show_ui(ui, |ui| {
                        for currency in CURRENCIES {
                            ui.selectable_value(&mut form.currency, currency.to_string(), currency);
                        }
                    });
                ui.end_row();
                ui.label("Opening balance");
                ui.text_edit_singleline(&mut form.opening_balance);
                ui.end_row();
            });
        if ui.button("Create account").clicked() {
            self.save_quick_account();
        }
    }

    fn quick_asset_ui(&mut self, ui: &mut egui::Ui) {
        let form = &mut self.quick_asset;
        egui::Grid::new("quick_asset_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Subtype");
                egui::ComboBox::from_id_salt("quick_asset_subtype")
                    .selected_text(asset_subtype_label(form.subtype))
                    .show_ui(ui, |ui| {
                        for subtype in ASSET_SUBTYPES {
                            ui.selectable_value(
                                &mut form.subtype,
                                subtype,
                                asset_subtype_label(subtype),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Symbol");
                ui.text_edit_singleline(&mut form.symbol);
                ui.end_row();
            });
        if ui.button("Create asset").clicked() {
            self.save_quick_asset();
        }
    }

    // -- UI: Journal -------------------------------------------------------

    fn tab_journal(&mut self, ui: &mut egui::Ui) {
        ui.heading("Journal");
        ui.separator();
        let tags = self.journal_tags.clone();
        let mut search_changed = false;
        let mut tag_changed = false;
        ui.horizontal_wrapped(|ui| {
            ui.label("Search:");
            if ui.text_edit_singleline(&mut self.journal_search).changed() {
                search_changed = true;
            }
            ui.separator();
            ui.label("Tag:");
            egui::ComboBox::from_id_salt("journal_tag_filter")
                .selected_text(if self.journal_tag.is_empty() {
                    "All".to_string()
                } else {
                    self.journal_tag.clone()
                })
                .show_ui(ui, |ui| {
                    if ui
                        .selectable_value(&mut self.journal_tag, String::new(), "All tags")
                        .changed()
                    {
                        tag_changed = true;
                    }
                    for (tag, count) in &tags {
                        if ui
                            .selectable_value(
                                &mut self.journal_tag,
                                tag.clone(),
                                format!("{tag} ({count})"),
                            )
                            .changed()
                        {
                            tag_changed = true;
                        }
                    }
                });
            if ui.button("Clear").clicked() {
                self.journal_search.clear();
                self.journal_tag.clear();
                search_changed = true;
            }
        });
        if search_changed || tag_changed {
            self.refresh_journal();
        }

        let entries = self.journal.clone();
        let mut edit: Option<JournalEntry> = None;
        let mut delete: Option<String> = None;
        egui::Grid::new("journal_table")
            .num_columns(5)
            .striped(true)
            .show(ui, |ui| {
                for header in ["Date", "Title", "Tags", "Mood", "Actions"] {
                    ui.label(RichText::new(header).strong());
                }
                ui.end_row();
                for entry in &entries {
                    ui.label(format_secs(entry.created_at));
                    ui.label(if entry.title.is_empty() {
                        entry.text.chars().take(60).collect::<String>()
                    } else {
                        entry.title.clone()
                    });
                    ui.label(entry.tags.join(", "));
                    ui.label(
                        entry
                            .mood
                            .as_ref()
                            .map(|mood| format!("{mood:?}"))
                            .unwrap_or_else(|| "—".to_string()),
                    );
                    ui.horizontal(|ui| {
                        if ui.small_button("Edit").clicked() {
                            edit = Some(entry.clone());
                        }
                        if ui.small_button("Delete").clicked() {
                            delete = Some(entry.id.clone());
                        }
                    });
                    ui.end_row();
                }
                if entries.is_empty() {
                    ui.label("No journal entries");
                    ui.end_row();
                }
            });

        if let Some(entry) = edit {
            self.edit_journal(&entry);
        }
        if let Some(id) = delete {
            let result = self.core.delete_journal(&id, now_ms());
            match result {
                Ok(()) => {
                    self.set_ok("Journal entry deleted");
                    self.refresh_journal();
                }
                Err(error) => self.error = error.to_string(),
            }
        }

        self.journal_form_ui(ui);
    }

    fn journal_form_ui(&mut self, ui: &mut egui::Ui) {
        ui.add_space(8.0);
        ui.separator();
        let editing = self.journal_form.editing_id.is_some();
        ui.heading(if editing {
            "Edit journal entry"
        } else {
            "New journal entry"
        });
        let form = &mut self.journal_form;
        egui::Grid::new("journal_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Title");
                ui.text_edit_singleline(&mut form.title);
                ui.end_row();
                ui.label("Text");
                ui.add(
                    egui::TextEdit::multiline(&mut form.text)
                        .desired_rows(5)
                        .desired_width(420.0),
                );
                ui.end_row();
                ui.label("Tags (comma separated)");
                ui.text_edit_singleline(&mut form.tags);
                ui.end_row();
                ui.label("Mood");
                egui::ComboBox::from_id_salt("journal_form_mood")
                    .selected_text(form.mood.clone())
                    .show_ui(ui, |ui| {
                        for mood in MOODS {
                            ui.selectable_value(&mut form.mood, mood.to_string(), mood);
                        }
                    });
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save changes"
                } else {
                    "Add journal entry"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.journal_form = JournalForm::default();
        }
        if save {
            self.save_journal_form();
        }
    }

    // -- UI: Budgets -------------------------------------------------------

    fn tab_budgets(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            ui.heading("Budgets");
            if ui.button("Refresh").clicked() {
                self.refresh_budgets();
            }
        });
        ui.separator();

        let budgets = self.budgets.clone();
        let progress = self.budget_progress.clone();
        let mut edit: Option<Budget> = None;
        let mut delete: Option<String> = None;
        egui::Grid::new("budget_table")
            .num_columns(6)
            .striped(true)
            .show(ui, |ui| {
                for header in [
                    "Name", "Category", "Period", "Amount", "Progress", "Actions",
                ] {
                    ui.label(RichText::new(header).strong());
                }
                ui.end_row();
                for budget in &budgets {
                    ui.label(&budget.name);
                    ui.label(category_label(&self.categories, &budget.category_id));
                    ui.label(budget_period_label(budget.period));
                    ui.monospace(format!("{:.2}", budget.amount));
                    if let Some(state) = progress.iter().find(|p| p.budget_id == budget.id) {
                        ui.vertical(|ui| {
                            let fraction = (state.percentage / 100.0).clamp(0.0, 1.0) as f32;
                            ui.add(
                                egui::ProgressBar::new(fraction)
                                    .fill(health_color(state.health))
                                    .text(format!(
                                        "{:.0}% · {:.2}/{:.2} ({})",
                                        state.percentage,
                                        state.spent,
                                        state.limit,
                                        health_label(state.health)
                                    )),
                            );
                        });
                    } else {
                        ui.label("inactive");
                    }
                    ui.horizontal(|ui| {
                        if ui.small_button("Edit").clicked() {
                            edit = Some(budget.clone());
                        }
                        if ui.small_button("Delete").clicked() {
                            delete = Some(budget.id.clone());
                        }
                    });
                    ui.end_row();
                }
                if budgets.is_empty() {
                    ui.label("No budgets yet");
                    ui.end_row();
                }
            });

        if let Some(budget) = edit {
            self.edit_budget(&budget);
        }
        if let Some(id) = delete {
            let result = self.core.delete_budget(&id, now_ms());
            match result {
                Ok(()) => {
                    self.set_ok("Budget deleted");
                    self.refresh_budgets();
                    self.refresh_dashboard();
                }
                Err(error) => self.error = error.to_string(),
            }
        }

        if !self.budget_alerts.is_empty() {
            ui.add_space(8.0);
            ui.heading("Alerts");
            for alert in self.budget_alerts.clone() {
                let name = self
                    .budgets
                    .iter()
                    .find(|b| b.id == alert.budget_id)
                    .map(|b| b.name.clone())
                    .unwrap_or_else(|| alert.budget_id.clone());
                ui.colored_label(
                    health_color(alert.health),
                    format!(
                        "{} · {} · {:.0}%",
                        name,
                        health_label(alert.health),
                        alert.percentage
                    ),
                );
            }
        }

        self.budget_form_ui(ui);
    }

    fn budget_form_ui(&mut self, ui: &mut egui::Ui) {
        ui.add_space(8.0);
        ui.separator();
        let editing = self.budget_form.editing_id.is_some();
        ui.heading(if editing { "Edit budget" } else { "New budget" });
        let categories = self.categories.clone();
        let form = &mut self.budget_form;
        egui::Grid::new("budget_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Category");
                egui::ComboBox::from_id_salt("budget_form_category")
                    .selected_text(category_label(&categories, &form.category_id))
                    .show_ui(ui, |ui| {
                        ui.selectable_value(&mut form.category_id, String::new(), "—");
                        for category in &categories {
                            ui.selectable_value(
                                &mut form.category_id,
                                category.id.clone(),
                                format!("{} {}", category.icon, category.name),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Amount");
                ui.text_edit_singleline(&mut form.amount);
                ui.end_row();
                ui.label("Period");
                egui::ComboBox::from_id_salt("budget_form_period")
                    .selected_text(budget_period_label(form.period))
                    .show_ui(ui, |ui| {
                        for period in BUDGET_PERIODS {
                            ui.selectable_value(
                                &mut form.period,
                                period,
                                budget_period_label(period),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Alert threshold (0-1)");
                ui.text_edit_singleline(&mut form.alert_threshold);
                ui.end_row();
                ui.label("Start date");
                ui.text_edit_singleline(&mut form.start_date);
                ui.end_row();
                ui.label("End date (optional)");
                ui.text_edit_singleline(&mut form.end_date);
                ui.end_row();
                ui.label("Rollover");
                ui.checkbox(&mut form.rollover, "Carry unspent amount");
                ui.end_row();
                ui.label("Active");
                ui.checkbox(&mut form.is_active, "Enabled");
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save changes"
                } else {
                    "Add budget"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.budget_form = BudgetForm::default();
        }
        if save {
            self.save_budget_form();
        }
    }

    // -- UI: Recurring -----------------------------------------------------

    fn tab_recurring(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            ui.heading("Recurring");
            if ui.button("Refresh").clicked() {
                self.refresh_recurring();
            }
            if ui.button("Generate due now").clicked() {
                let result = self.core.generate_due_recurring(now_ms());
                match result {
                    Ok(count) => {
                        self.set_ok(format!("Generated {count} due transaction(s)"));
                        self.refresh_recurring();
                        self.refresh_transactions();
                        self.refresh_dashboard();
                    }
                    Err(error) => self.error = error.to_string(),
                }
            }
        });
        ui.separator();

        if let Some(stats) = self.recurring_stats.clone() {
            ui.horizontal_wrapped(|ui| {
                ui.label(format!("Total: {}", stats.total));
                ui.separator();
                ui.label(format!("Active: {}", stats.active));
                ui.separator();
                ui.label(format!("Inactive: {}", stats.inactive));
                ui.separator();
                ui.label(format!("Upcoming (30d): {}", stats.upcoming30_days));
                ui.separator();
                ui.label(format!("Generated: {}", stats.total_generated));
                ui.separator();
                ui.label(format!("Monthly: {:.2}", stats.monthly_total));
                ui.separator();
                ui.label(format!("Yearly: {:.2}", stats.yearly_total));
            });
        }

        if !self.upcoming.is_empty() {
            ui.add_space(8.0);
            ui.heading("Upcoming (30 days)");
            for rule in self.upcoming.clone() {
                ui.label(format!(
                    "{} · {} · {} {}",
                    format_ms(rule.next_due),
                    rule.name,
                    fmt_num(rule.amount),
                    tx_type_label(rule.tx_type)
                ));
            }
        }

        ui.add_space(8.0);
        let rules = self.recurring.clone();
        let mut edit: Option<RecurringRule> = None;
        let mut delete: Option<String> = None;
        egui::Grid::new("recurring_table")
            .num_columns(7)
            .striped(true)
            .show(ui, |ui| {
                for header in [
                    "Name",
                    "Type",
                    "Amount",
                    "Frequency",
                    "Next due",
                    "Active",
                    "Actions",
                ] {
                    ui.label(RichText::new(header).strong());
                }
                ui.end_row();
                for rule in &rules {
                    ui.label(&rule.name);
                    ui.label(tx_type_label(rule.tx_type));
                    ui.monospace(fmt_num(rule.amount));
                    ui.label(format!(
                        "{}/{}",
                        frequency_label(rule.frequency),
                        rule.interval
                    ));
                    ui.label(format_ms(rule.next_due));
                    ui.label(if rule.is_active { "yes" } else { "no" });
                    ui.horizontal(|ui| {
                        if ui.small_button("Edit").clicked() {
                            edit = Some(rule.clone());
                        }
                        if ui.small_button("Delete").clicked() {
                            delete = Some(rule.id.clone());
                        }
                    });
                    ui.end_row();
                }
                if rules.is_empty() {
                    ui.label("No recurring rules");
                    ui.end_row();
                }
            });

        if let Some(rule) = edit {
            self.edit_recurring(&rule);
        }
        if let Some(id) = delete {
            let result = self.core.delete_recurring(&id, now_ms());
            match result {
                Ok(()) => {
                    self.set_ok("Recurring rule deleted");
                    self.refresh_recurring();
                }
                Err(error) => self.error = error.to_string(),
            }
        }

        self.recurring_form_ui(ui);
    }

    fn recurring_form_ui(&mut self, ui: &mut egui::Ui) {
        ui.add_space(8.0);
        ui.separator();
        let editing = self.recurring_form.editing_id.is_some();
        ui.heading(if editing {
            "Edit recurring rule"
        } else {
            "New recurring rule"
        });
        let categories = self.categories.clone();
        let form = &mut self.recurring_form;
        egui::Grid::new("recurring_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Description");
                ui.text_edit_singleline(&mut form.description);
                ui.end_row();
                ui.label("Amount");
                ui.text_edit_singleline(&mut form.amount);
                ui.end_row();
                ui.label("Type");
                egui::ComboBox::from_id_salt("recurring_form_type")
                    .selected_text(tx_type_label(form.tx_type))
                    .show_ui(ui, |ui| {
                        for option in [TxType::Income, TxType::Expense] {
                            ui.selectable_value(&mut form.tx_type, option, tx_type_label(option));
                        }
                    });
                ui.end_row();
                ui.label("Category");
                egui::ComboBox::from_id_salt("recurring_form_category")
                    .selected_text(category_label(&categories, &form.category_id))
                    .show_ui(ui, |ui| {
                        ui.selectable_value(&mut form.category_id, String::new(), "—");
                        for category in &categories {
                            ui.selectable_value(
                                &mut form.category_id,
                                category.id.clone(),
                                format!("{} {}", category.icon, category.name),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Frequency");
                egui::ComboBox::from_id_salt("recurring_form_frequency")
                    .selected_text(frequency_label(form.frequency))
                    .show_ui(ui, |ui| {
                        for frequency in RECURRING_FREQUENCIES {
                            ui.selectable_value(
                                &mut form.frequency,
                                frequency,
                                frequency_label(frequency),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Interval");
                ui.text_edit_singleline(&mut form.interval);
                ui.end_row();
                ui.label("Start date");
                ui.text_edit_singleline(&mut form.start_date);
                ui.end_row();
                ui.label("End date (optional)");
                ui.text_edit_singleline(&mut form.end_date);
                ui.end_row();
                ui.label("Count (optional)");
                ui.text_edit_singleline(&mut form.count);
                ui.end_row();
                ui.label("Active");
                ui.checkbox(&mut form.is_active, "Enabled");
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save changes"
                } else {
                    "Add recurring rule"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.recurring_form = RecurringForm::default();
        }
        if save {
            self.save_recurring_form();
        }
    }

    // -- UI: Settings ------------------------------------------------------

    fn tab_settings(&mut self, ui: &mut egui::Ui) {
        ui.heading("Settings");
        ui.separator();

        ui.group(|ui| {
            ui.heading("Identity");
            ui.label(format!("Owner: {}", self.info_str("owner")));
            if self.info_bool("authenticated") {
                ui.label(format!("npub: {}", self.info_str("npub")));
                ui.label(format!("pubkey: {}", self.info_str("pubkey")));
            } else {
                ui.label("Not authenticated (guest mode)");
            }
            ui.horizontal(|ui| {
                ui.label("nsec / hex secret:");
                ui.add(
                    egui::TextEdit::singleline(&mut self.import_secret)
                        .password(true)
                        .desired_width(320.0),
                );
                ui.checkbox(&mut self.import_claim_guest, "Claim guest records");
                if ui.button("Import").clicked() {
                    let secret = self.import_secret.trim().to_string();
                    if secret.is_empty() {
                        self.error = "Paste an nsec or 64-char hex secret key".to_string();
                    } else {
                        let result =
                            self.core
                                .import_account(&secret, self.import_claim_guest, now_ms());
                        match result {
                            Ok(info) => {
                                self.import_secret.clear();
                                self.set_ok(format!("Imported account {}", info.npub));
                                self.refresh_all();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                }
            });
            ui.horizontal(|ui| {
                if ui.button("Generate account").clicked() {
                    let result = self.core.generate_account(now_ms());
                    match result {
                        Ok(info) => {
                            self.generated_nsec = info.nsec.clone();
                            self.set_ok(format!(
                                "Generated {}. Store the nsec below now.",
                                info.npub
                            ));
                            self.refresh_all();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Log out").clicked() {
                    let result = self.core.logout(now_ms());
                    match result {
                        Ok(()) => {
                            self.generated_nsec = None;
                            self.set_ok("Logged out; guest mode restored");
                            self.refresh_all();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
            });
            if let Some(nsec) = self.generated_nsec.clone() {
                ui.colored_label(
                    Color32::from_rgb(255, 193, 7),
                    "Store this nsec in your OS secret vault. It will not be shown again.",
                );
                ui.monospace(nsec);
                if ui.button("Hide nsec").clicked() {
                    self.generated_nsec = None;
                }
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Relays");
            let relays = self.relays.clone();
            for url in relays {
                ui.horizontal(|ui| {
                    let status = self
                        .relay_statuses
                        .iter()
                        .find(|(candidate, _, _)| candidate == &url);
                    match status {
                        Some((_, true, _)) => {
                            ui.colored_label(Color32::from_rgb(76, 175, 80), "●");
                        }
                        Some((_, false, error)) => {
                            ui.colored_label(Color32::from_rgb(229, 57, 53), "●");
                            ui.label(error);
                        }
                        None => {
                            ui.label("○");
                        }
                    }
                    ui.monospace(&url);
                    if ui.small_button("Remove").clicked() {
                        let result = self.core.remove_relay(&url);
                        match result {
                            Ok(_) => {
                                self.set_ok("Relay removed");
                                self.refresh_relays();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                });
            }
            ui.horizontal(|ui| {
                ui.label("Add relay:");
                ui.add(
                    egui::TextEdit::singleline(&mut self.new_relay)
                        .desired_width(320.0)
                        .hint_text("wss://relay.example.com"),
                );
                if ui.button("Add").clicked() {
                    let url = self.new_relay.trim().to_string();
                    if url.is_empty() {
                        self.error = "Relay URL is required".to_string();
                    } else {
                        let result = self.core.add_relay(&url);
                        match result {
                            Ok(_) => {
                                self.new_relay.clear();
                                self.set_ok("Relay added");
                                self.refresh_relays();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                }
                if ui.button("Probe relays").clicked() {
                    let result = self.core.probe_relays();
                    match result {
                        Ok(statuses) => {
                            self.relay_statuses = statuses
                                .into_iter()
                                .map(|status| (status.url, status.connected, status.error))
                                .collect();
                            self.set_ok("Relay probe complete");
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
            });
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("BTC price");
            ui.horizontal(|ui| {
                ui.label("Currency:");
                ui.add(egui::TextEdit::singleline(&mut self.price_currency).desired_width(100.0));
                if ui.button("Refresh price").clicked() {
                    let currency = self.price_currency.trim().to_uppercase();
                    if currency.is_empty() {
                        self.error = "Currency code is required".to_string();
                    } else {
                        let result = self.core.refresh_price(&currency);
                        match result {
                            Ok(quote) => {
                                self.set_ok(format!(
                                    "BTC/{} = {:.2}",
                                    quote.currency, quote.btc_rate
                                ));
                                self.refresh_rates();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                }
            });
            if self.rates.is_empty() {
                ui.label("No cached rates");
            } else {
                egui::Grid::new("rates_table")
                    .num_columns(4)
                    .striped(true)
                    .show(ui, |ui| {
                        ui.label(RichText::new("Currency").strong());
                        ui.label(RichText::new("BTC rate").strong());
                        ui.label(RichText::new("BTC/USD").strong());
                        ui.label(RichText::new("Updated").strong());
                        ui.end_row();
                        for rate in &self.rates {
                            ui.label(&rate.currency);
                            ui.monospace(format!("{:.2}", rate.btc_rate));
                            ui.monospace(format!("{:.2}", rate.btc_usd));
                            ui.label(format_ms(rate.updated_at_ms));
                            ui.end_row();
                        }
                    });
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Sync");
            if let Some(sync) = self.sync.clone() {
                ui.label(format!(
                    "{} · {} · pending {} · last synced {}",
                    if sync.online { "online" } else { "offline" },
                    if sync.authenticated {
                        "authenticated"
                    } else {
                        "guest"
                    },
                    sync.pending,
                    format_ms(sync.last_synced_at)
                ));
                if !sync.error.is_empty() {
                    ui.colored_label(Color32::from_rgb(229, 57, 53), &sync.error);
                }
            } else {
                ui.label("Status unavailable");
            }
            ui.horizontal_wrapped(|ui| {
                if ui.button("Flush outbox").clicked() {
                    let result = self.core.sync_flush(now_ms());
                    match result {
                        Ok(report) => {
                            self.sync_report = format!(
                                "Flush: published {}, failed {}, pending {} · {}",
                                report.published, report.failed, report.pending, report.error
                            );
                            self.refresh_sync();
                            self.refresh_dashboard();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Pull records").clicked() {
                    let result = self.core.sync_pull(now_ms());
                    match result {
                        Ok(report) => {
                            self.sync_report = format!(
                                "Pull: fetched {}, merged {} · {}",
                                report.fetched, report.merged, report.error
                            );
                            self.refresh_all();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Pull zaps").clicked() {
                    let result = self.core.sync_pull_zaps(now_ms());
                    match result {
                        Ok(report) => {
                            self.sync_report = format!(
                                "Zaps: fetched {}, merged {} · {}",
                                report.fetched, report.merged, report.error
                            );
                            self.refresh_transactions();
                            self.refresh_dashboard();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Retry now").clicked() {
                    let result = self.core.sync_retry_now(now_ms());
                    match result {
                        Ok(report) => {
                            self.sync_report = format!(
                                "Retry: published {}, failed {}, pending {} · {}",
                                report.published, report.failed, report.pending, report.error
                            );
                            self.refresh_sync();
                            self.refresh_dashboard();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
            });
            if !self.sync_report.is_empty() {
                ui.label(&self.sync_report);
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Encrypted backup");
            ui.label("Export every owned record as a NIP-04 document encrypted to your Nostr key.");
            ui.horizontal(|ui| {
                if ui.button("Export backup").clicked() {
                    match self.core.export_backup(now_ms()) {
                        Ok(export) => {
                            let total: usize = export.counts.values().sum();
                            self.backup_text = export.ciphertext;
                            self.set_ok(format!("Exported {total} records"));
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Clear export").clicked() {
                    self.backup_text.clear();
                }
            });
            if !self.backup_text.is_empty() {
                ui.add(
                    egui::TextEdit::multiline(&mut self.backup_text)
                        .desired_rows(4)
                        .desired_width(f32::INFINITY),
                );
            }
            ui.separator();
            ui.label("Paste a backup document to restore:");
            ui.add(
                egui::TextEdit::multiline(&mut self.restore_text)
                    .desired_rows(3)
                    .desired_width(f32::INFINITY),
            );
            if ui
                .add_enabled(
                    !self.restore_text.trim().is_empty(),
                    egui::Button::new("Restore backup"),
                )
                .clicked()
            {
                let payload = self.restore_text.trim().to_string();
                match self.core.import_backup(&payload, now_ms()) {
                    Ok(report) => {
                        self.restore_text.clear();
                        self.set_ok(format!("Restored {} records", report.imported));
                        self.refresh_all();
                    }
                    Err(error) => self.error = error.to_string(),
                }
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Categories");
            ui.label("Built-in categories are read-only. Custom categories sync with your account.");
            let categories = self.categories.clone();
            let mut delete: Option<String> = None;
            for category in &categories {
                ui.horizontal(|ui| {
                    ui.label(format!("{} {}", category.icon, category.name));
                    ui.label(format!("{:?}", category.category_type).to_lowercase());
                    if category.is_custom {
                        if ui.small_button("Delete").clicked() {
                            delete = Some(category.id.clone());
                        }
                    } else {
                        ui.label("built-in");
                    }
                });
            }
            if let Some(id) = delete {
                match self.core.delete_category(&id, now_ms()) {
                    Ok(()) => {
                        self.set_ok("Category deleted");
                        self.refresh_categories();
                    }
                    Err(error) => self.error = error.to_string(),
                }
            }
            ui.horizontal(|ui| {
                ui.add(
                    egui::TextEdit::singleline(&mut self.new_category_icon).desired_width(40.0),
                );
                ui.add(
                    egui::TextEdit::singleline(&mut self.new_category_name)
                        .desired_width(160.0)
                        .hint_text("Name"),
                );
                ui.add(
                    egui::TextEdit::singleline(&mut self.new_category_color).desired_width(90.0),
                );
                egui::ComboBox::from_id_salt("new_category_type")
                    .selected_text(&self.new_category_type)
                    .show_ui(ui, |ui| {
                        for option in ["expense", "income", "both"] {
                            ui.selectable_value(
                                &mut self.new_category_type,
                                option.to_string(),
                                option,
                            );
                        }
                    });
                if ui.button("Add category").clicked() {
                    let name = self.new_category_name.trim().to_string();
                    if name.is_empty() {
                        self.error = "Category name is required".to_string();
                    } else {
                        let at = now_ms();
                        let id = self.next_id("custom");
                        let icon = if self.new_category_icon.trim().is_empty() {
                            "🏷️".to_string()
                        } else {
                            self.new_category_icon.clone()
                        };
                        let color = if self.new_category_color.trim().is_empty() {
                            "#8C8C8C".to_string()
                        } else {
                            self.new_category_color.clone()
                        };
                        let category = Category {
                            id,
                            owner: String::new(),
                            name,
                            icon,
                            color,
                            category_type: parse_category_type(&self.new_category_type),
                            is_custom: true,
                            created_at: at,
                            updated_at: at,
                        };
                        match self.core.upsert_category(category, at) {
                            Ok(_) => {
                                self.new_category_name.clear();
                                self.set_ok("Category created");
                                self.refresh_categories();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                }
            });
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Accounts");
            let accounts = self.accounts.clone();
            let mut edit: Option<LedgerAccount> = None;
            let mut delete: Option<String> = None;
            for account in &accounts {
                ui.horizontal(|ui| {
                    ui.label(format!(
                        "{} · {} · opening {:.2}{}",
                        account.name,
                        account.currency.code(),
                        account.opening_balance,
                        if account.is_default {
                            " · default"
                        } else {
                            ""
                        }
                    ));
                    if ui.small_button("Edit").clicked() {
                        edit = Some(account.clone());
                    }
                    if ui.small_button("Delete").clicked() {
                        delete = Some(account.id.clone());
                    }
                });
            }
            if accounts.is_empty() {
                ui.label("No accounts");
            }
            if let Some(account) = edit {
                self.edit_account(&account);
            }
            if let Some(id) = delete {
                let result = self.core.delete_account(&id, now_ms());
                match result {
                    Ok(()) => {
                        self.set_ok("Account deleted");
                        self.refresh_accounts();
                        self.refresh_dashboard();
                    }
                    Err(error) => self.error = error.to_string(),
                }
            }
            self.account_form_ui(ui);
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Assets");
            let assets = self.assets.clone();
            let mut edit: Option<InvestmentAsset> = None;
            let mut delete: Option<String> = None;
            for asset in &assets {
                ui.horizontal(|ui| {
                    ui.label(format!(
                        "{} · {} · {}",
                        asset.name,
                        asset_subtype_label(asset.subtype),
                        asset.symbol
                    ));
                    if ui.small_button("Edit").clicked() {
                        edit = Some(asset.clone());
                    }
                    if ui.small_button("Delete").clicked() {
                        delete = Some(asset.id.clone());
                    }
                });
            }
            if assets.is_empty() {
                ui.label("No assets");
            }
            if let Some(asset) = edit {
                self.edit_asset(&asset);
            }
            if let Some(id) = delete {
                let result = self.core.delete_asset(&id, now_ms());
                match result {
                    Ok(()) => {
                        self.set_ok("Asset deleted");
                        self.refresh_assets();
                    }
                    Err(error) => self.error = error.to_string(),
                }
            }
            self.asset_form_ui(ui);
        });
    }

    fn account_form_ui(&mut self, ui: &mut egui::Ui) {
        let editing = self.account_form.editing_id.is_some();
        ui.add_space(6.0);
        ui.label(if editing {
            "Edit account"
        } else {
            "Add account"
        });
        let form = &mut self.account_form;
        egui::Grid::new("account_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Currency");
                egui::ComboBox::from_id_salt("account_form_currency")
                    .selected_text(form.currency.clone())
                    .show_ui(ui, |ui| {
                        for currency in CURRENCIES {
                            ui.selectable_value(&mut form.currency, currency.to_string(), currency);
                        }
                    });
                ui.end_row();
                ui.label("Opening balance");
                ui.text_edit_singleline(&mut form.opening_balance);
                ui.end_row();
                ui.label("Default account");
                ui.checkbox(&mut form.is_default, "Use as primary");
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save account"
                } else {
                    "Add account"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.account_form = AccountForm::default();
        }
        if save {
            self.save_account_form();
        }
    }

    fn asset_form_ui(&mut self, ui: &mut egui::Ui) {
        let editing = self.asset_form.editing_id.is_some();
        ui.add_space(6.0);
        ui.label(if editing { "Edit asset" } else { "Add asset" });
        let form = &mut self.asset_form;
        egui::Grid::new("asset_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Subtype");
                egui::ComboBox::from_id_salt("asset_form_subtype")
                    .selected_text(asset_subtype_label(form.subtype))
                    .show_ui(ui, |ui| {
                        for subtype in ASSET_SUBTYPES {
                            ui.selectable_value(
                                &mut form.subtype,
                                subtype,
                                asset_subtype_label(subtype),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Symbol");
                ui.text_edit_singleline(&mut form.symbol);
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing { "Save asset" } else { "Add asset" })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.asset_form = AssetForm::default();
        }
        if save {
            self.save_asset_form();
        }
    }
}

impl eframe::App for DesktopApp {
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        self.top_bar(ctx);
        self.side_bar(ctx);
        self.central(ctx);
    }
}

// ---------------------------------------------------------------------------
// Entry point
// ---------------------------------------------------------------------------

fn default_db_path() -> Option<PathBuf> {
    if cfg!(target_os = "windows") {
        std::env::var_os("LOCALAPPDATA")
            .map(PathBuf::from)
            .map(|base| base.join("PocketZap").join("pocketzap.db"))
    } else {
        let base = std::env::var_os("XDG_DATA_HOME")
            .map(PathBuf::from)
            .or_else(|| {
                std::env::var_os("HOME")
                    .map(|home| PathBuf::from(home).join(".local").join("share"))
            });
        base.map(|path| path.join("pocketzap").join("pocketzap.db"))
    }
}

fn open_core() -> Result<(PocketZapCore, String), String> {
    if let Some(path) = default_db_path() {
        if let Some(parent) = path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let db_path = path.to_string_lossy().to_string();
        let config = CoreConfig {
            db_path: Some(db_path),
            relay_urls: Vec::new(),
        };
        match PocketZapCore::try_new(config) {
            Ok(core) => return Ok((core, path.display().to_string())),
            Err(error) => {
                let config = CoreConfig::default();
                return match PocketZapCore::try_new(config) {
                    Ok(core) => Ok((core, format!("in-memory (SQLite open failed: {error})"))),
                    Err(fallback_error) => Err(format!(
                        "could not open SQLite ({error}) or in-memory fallback ({fallback_error})"
                    )),
                };
            }
        }
    }

    let config = CoreConfig::default();
    match PocketZapCore::try_new(config) {
        Ok(core) => Ok((core, "in-memory".to_string())),
        Err(error) => Err(format!("could not initialize in-memory core: {error}")),
    }
}

/// Launch the shared PocketZap desktop application.
///
/// Opens (or creates) the platform SQLite database, falls back to in-memory
/// storage when the file cannot be opened, and runs the egui event loop.
pub fn run_desktop_app() -> Result<(), String> {
    let (core, db_label) = open_core()?;
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_inner_size([1200.0, 820.0])
            .with_min_inner_size([900.0, 600.0])
            .with_title("PocketZap"),
        ..Default::default()
    };
    eframe::run_native(
        "PocketZap",
        options,
        Box::new(move |_cc| Ok(Box::new(DesktopApp::new(core, db_label)))),
    )
    .map_err(|error| error.to_string())
}
