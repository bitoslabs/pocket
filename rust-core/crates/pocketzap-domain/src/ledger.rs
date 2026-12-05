use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

use crate::money::CurrencyCode;
use crate::transaction::{AdjustmentDirection, LedgerAccount, Transaction, TxType};

/// Normalize a Unix timestamp that may be in seconds or milliseconds to milliseconds.
pub fn to_ms(ts: i64) -> i64 {
    if ts <= 0 {
        return 0;
    }
    if ts < 1_000_000_000_000 {
        ts * 1000
    } else {
        ts
    }
}

/// Signed cash delta of a single transaction, independent of account.
/// Transfers net to zero across all accounts. Adjustments use `direction`.
pub fn total_cash_delta(tx: &Transaction) -> f64 {
    let a = tx.amount;
    match tx.tx_type {
        TxType::Income | TxType::InvestmentReturn => a,
        TxType::Expense | TxType::Investment => -a,
        TxType::Adjustment => match tx.direction.unwrap_or(AdjustmentDirection::In) {
            AdjustmentDirection::Out => -a,
            AdjustmentDirection::In => a,
        },
        TxType::Transfer => 0.0,
    }
}

/// Signed cash delta for a specific account.
pub fn cash_delta(tx: &Transaction, account_id: &str) -> f64 {
    if tx.tx_type == TxType::Transfer {
        let mut d = 0.0;
        if tx.from_account_id.as_deref() == Some(account_id) {
            d -= tx.amount;
        }
        if tx.to_account_id.as_deref() == Some(account_id) {
            d += tx.target_amount.unwrap_or(tx.amount);
        }
        return d;
    }
    let assigned = tx
        .from_account_id
        .as_deref()
        .or(tx.to_account_id.as_deref())
        .or(tx.account_id.as_deref());
    if let Some(ref_id) = assigned {
        if ref_id != account_id {
            return 0.0;
        }
    }
    total_cash_delta(tx)
}

/// Balance of one account. Never absorbs movements in a different currency.
pub fn account_balance(
    transactions: &[Transaction],
    account: &LedgerAccount,
    attribute_unassigned: bool,
) -> f64 {
    let mut balance = account.opening_balance;
    for tx in transactions {
        if tx.tx_type == TxType::Transfer {
            if tx.from_account_id.as_deref() == Some(account.id.as_str()) {
                balance -= tx.amount;
            }
            if tx.to_account_id.as_deref() == Some(account.id.as_str()) {
                balance += tx.target_amount.unwrap_or(tx.amount);
            }
            continue;
        }

        let assigned = tx
            .from_account_id
            .as_deref()
            .or(tx.to_account_id.as_deref())
            .or(tx.account_id.as_deref());

        match assigned {
            Some(id) => {
                if id == account.id && tx.unit == account.currency {
                    balance += total_cash_delta(tx);
                }
            }
            None if attribute_unassigned && tx.unit == account.currency => {
                balance += total_cash_delta(tx);
            }
            None => {}
        }
    }
    balance
}

/// Currency-safe cash totals grouped by currency code (amounts in different currencies
/// are never summed together).
pub fn balances_by_currency(
    transactions: &[Transaction],
    accounts: &[LedgerAccount],
) -> BTreeMap<String, f64> {
    let mut buckets: BTreeMap<String, f64> = BTreeMap::new();
    let mut add = |currency: &CurrencyCode, value: f64| {
        *buckets.entry(currency.code().to_string()).or_insert(0.0) += value;
    };

    for acc in accounts {
        add(&acc.currency, acc.opening_balance);
    }

    for tx in transactions {
        if tx.tx_type == TxType::Transfer {
            let from = tx
                .from_account_id
                .as_deref()
                .and_then(|id| accounts.iter().find(|a| a.id == id));
            let to = tx
                .to_account_id
                .as_deref()
                .and_then(|id| accounts.iter().find(|a| a.id == id));
            let from_cur = from
                .or(to)
                .map(|a| a.currency.clone())
                .unwrap_or_else(|| tx.unit.clone());
            let to_cur = to
                .map(|a| a.currency.clone())
                .unwrap_or_else(|| from_cur.clone());
            add(&from_cur, -tx.amount);
            add(&to_cur, tx.target_amount.unwrap_or(tx.amount));
            continue;
        }

        let delta = total_cash_delta(tx);
        if delta == 0.0 {
            continue;
        }
        let assigned_id = tx
            .from_account_id
            .as_deref()
            .or(tx.to_account_id.as_deref())
            .or(tx.account_id.as_deref());
        let currency = assigned_id
            .and_then(|id| accounts.iter().find(|a| a.id == id))
            .map(|a| a.currency.clone())
            .unwrap_or_else(|| tx.unit.clone());
        add(&currency, delta);
    }

    buckets
}

/// Primary-currency cash balance (legacy single-unit total if no accounts exist).
pub fn cash_balance(transactions: &[Transaction], accounts: &[LedgerAccount]) -> f64 {
    if accounts.is_empty() {
        return transactions.iter().map(total_cash_delta).sum();
    }
    let primary = accounts
        .iter()
        .find(|a| a.is_default)
        .unwrap_or(&accounts[0]);
    *balances_by_currency(transactions, accounts)
        .get(primary.currency.code())
        .unwrap_or(&0.0)
}

/// Period summary separating operating income/expense from investments and adjustments.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PeriodTotals {
    pub income: f64,
    pub expenses: f64,
    pub invested: f64,
    pub returned: f64,
    pub adjustments: f64,
    pub net_cash_flow: f64,
}

/// Aggregate transactions falling inside `[start_ms, end_ms)`.
pub fn period_totals_in_range(
    transactions: &[Transaction],
    start_ms: i64,
    end_ms: i64,
) -> PeriodTotals {
    let mut totals = PeriodTotals::default();
    for tx in transactions {
        let ts = to_ms(tx.created_at);
        if ts < start_ms || ts >= end_ms {
            continue;
        }
        match tx.tx_type {
            TxType::Income => totals.income += tx.amount,
            TxType::Expense => totals.expenses += tx.amount,
            TxType::Investment => totals.invested += tx.amount,
            TxType::InvestmentReturn => totals.returned += tx.amount,
            TxType::Adjustment => totals.adjustments += total_cash_delta(tx),
            TxType::Transfer => {}
        }
    }
    totals.net_cash_flow =
        totals.income - totals.expenses - totals.invested + totals.returned + totals.adjustments;
    totals
}

/// Spending per category in `[start_ms, end_ms)`. Only `TxType::Expense` counts.
pub fn spent_by_category_in_range(
    transactions: &[Transaction],
    start_ms: i64,
    end_ms: i64,
) -> BTreeMap<String, f64> {
    let mut out = BTreeMap::new();
    for tx in transactions {
        if tx.tx_type != TxType::Expense {
            continue;
        }
        let ts = to_ms(tx.created_at);
        if ts < start_ms || ts >= end_ms {
            continue;
        }
        let key = tx
            .category
            .as_deref()
            .filter(|s| !s.trim().is_empty())
            .unwrap_or("uncategorized")
            .to_string();
        *out.entry(key).or_insert(0.0) += tx.amount;
    }
    out
}

/// Net asset position derived from investment purchases and returns of principal.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AssetPosition {
    pub asset_id: String,
    pub quantity: f64,
    pub cost_basis: f64,
    pub invested: f64,
    pub returned: f64,
    pub invested_cost: f64,
    pub returned_cost: f64,
}

pub fn asset_positions(transactions: &[Transaction]) -> BTreeMap<String, AssetPosition> {
    let mut out: BTreeMap<String, AssetPosition> = BTreeMap::new();
    for tx in transactions {
        let Some(asset_id) = tx.asset_id.as_deref().filter(|s| !s.is_empty()) else {
            continue;
        };
        match tx.tx_type {
            TxType::Investment => {
                let entry = out
                    .entry(asset_id.to_string())
                    .or_insert_with(|| AssetPosition {
                        asset_id: asset_id.to_string(),
                        ..Default::default()
                    });
                let q = tx.asset_quantity.unwrap_or(0.0);
                entry.quantity += q;
                entry.cost_basis += tx.amount;
                entry.invested += q;
                entry.invested_cost += tx.amount;
            }
            TxType::InvestmentReturn => {
                let entry = out
                    .entry(asset_id.to_string())
                    .or_insert_with(|| AssetPosition {
                        asset_id: asset_id.to_string(),
                        ..Default::default()
                    });
                let q = tx.asset_quantity.unwrap_or(0.0);
                entry.quantity -= q;
                entry.cost_basis -= tx.amount;
                entry.returned += q;
                entry.returned_cost += tx.amount;
            }
            _ => {}
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_tx(id: &str, tx_type: TxType, amount: f64, unit: CurrencyCode) -> Transaction {
        Transaction {
            id: id.into(),
            owner: "guest".into(),
            tx_type,
            amount,
            unit,
            fiat_amount: None,
            fiat_currency: None,
            sats_amount: None,
            description: None,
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
            sender: None,
            sender_pubkey: None,
            recipient: None,
            bolt11: None,
            preimage: None,
            event_id: None,
            relay: None,
            is_manual: true,
            created_at: 1_700_000_000_000,
            updated_at: 1_700_000_000_000,
        }
    }

    #[test]
    fn currency_buckets_never_mix() {
        let accounts = vec![
            LedgerAccount {
                id: "acc_lak".into(),
                owner: "guest".into(),
                name: "BCEL".into(),
                currency: CurrencyCode::Lak,
                opening_balance: 2_000_000.0,
                is_default: true,
                created_at: 1,
                updated_at: 1,
            },
            LedgerAccount {
                id: "acc_sats".into(),
                owner: "guest".into(),
                name: "Lightning".into(),
                currency: CurrencyCode::Sats,
                opening_balance: 10_000.0,
                is_default: false,
                created_at: 1,
                updated_at: 1,
            },
        ];

        let mut spend_lak = sample_tx("t1", TxType::Expense, 150_000.0, CurrencyCode::Lak);
        spend_lak.account_id = Some("acc_lak".into());
        let mut zap_in = sample_tx("t2", TxType::Income, 500.0, CurrencyCode::Sats);
        zap_in.account_id = Some("acc_sats".into());

        let buckets = balances_by_currency(&[spend_lak, zap_in], &accounts);
        assert_eq!(buckets.get("LAK"), Some(&1_850_000.0));
        assert_eq!(buckets.get("SATS"), Some(&10_500.0));
    }

    #[test]
    fn asset_positions_track_cost_basis_and_quantity() {
        let mut buy = sample_tx("t1", TxType::Investment, 1_000_000.0, CurrencyCode::Lak);
        buy.asset_id = Some("ast_btc".into());
        buy.asset_quantity = Some(0.001);

        let mut ret = sample_tx("t2", TxType::InvestmentReturn, 400_000.0, CurrencyCode::Lak);
        ret.asset_id = Some("ast_btc".into());
        ret.asset_quantity = Some(0.0004);

        let pos = asset_positions(&[buy, ret]);
        let btc = pos.get("ast_btc").unwrap();
        assert!((btc.quantity - 0.0006).abs() < 1e-9);
        assert!((btc.cost_basis - 600_000.0).abs() < 1e-6);
    }
}
