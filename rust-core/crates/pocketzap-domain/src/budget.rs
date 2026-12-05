use serde::{Deserialize, Deserializer, Serialize};

use crate::error::DomainError;
use crate::money::CurrencyCode;
use crate::serde_helpers::{null_default, null_true};

pub const DEFAULT_WARNING_THRESHOLD: f64 = 0.7;
pub const DEFAULT_DANGER_GAP: f64 = 0.2;

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum BudgetPeriod {
    Daily,
    Weekly,
    #[default]
    Monthly,
    Yearly,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BudgetHealth {
    OnTrack,
    Warning,
    Danger,
    OverBudget,
}

/// Budget rule scoped to a category and period.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Budget {
    pub id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub owner: String,
    #[serde(default, deserialize_with = "null_default")]
    pub name: String,
    #[serde(default, deserialize_with = "null_default")]
    pub category_id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub amount: f64,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub currency: Option<CurrencyCode>,
    #[serde(default, deserialize_with = "null_default")]
    pub period: BudgetPeriod,
    #[serde(default, deserialize_with = "null_default")]
    pub start_date: i64,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub end_date: Option<i64>,
    #[serde(
        default = "default_alert_threshold",
        deserialize_with = "null_alert_threshold"
    )]
    pub alert_threshold: f64,
    #[serde(default, deserialize_with = "null_default")]
    pub rollover: bool,
    #[serde(default = "default_true", deserialize_with = "null_true")]
    pub is_active: bool,
    #[serde(alias = "created_at", default, deserialize_with = "null_default")]
    pub created_at: i64,
    #[serde(alias = "updated_at", default, deserialize_with = "null_default")]
    pub updated_at: i64,
}

fn default_alert_threshold() -> f64 {
    DEFAULT_WARNING_THRESHOLD
}

fn null_alert_threshold<'de, D>(deserializer: D) -> Result<f64, D::Error>
where
    D: Deserializer<'de>,
{
    Ok(Option::<f64>::deserialize(deserializer)?.unwrap_or(DEFAULT_WARNING_THRESHOLD))
}

fn default_true() -> bool {
    true
}

impl Budget {
    pub fn validate(&self) -> Result<(), DomainError> {
        if self.name.trim().is_empty() {
            return Err(DomainError::Validation("budget name is required".into()));
        }
        if !self.amount.is_finite() || self.amount <= 0.0 {
            return Err(DomainError::Validation(
                "budget amount must be positive".into(),
            ));
        }
        if !self.alert_threshold.is_finite()
            || self.alert_threshold <= 0.0
            || self.alert_threshold > 1.0
        {
            return Err(DomainError::Validation(
                "alertThreshold must be between 0 and 1".into(),
            ));
        }
        Ok(())
    }
}

/// Evaluated budget progress for UI watchlists across all platforms.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BudgetProgress {
    pub budget_id: String,
    pub spent: f64,
    pub limit: f64,
    pub remaining: f64,
    /// Real unclamped percentage (e.g. 125.0 when 25% over budget).
    pub percentage: f64,
    pub health: BudgetHealth,
}

pub fn evaluate_budget_progress(budget: &Budget, spent: f64) -> BudgetProgress {
    let limit = budget.amount.max(0.0);
    let ratio = if limit > 0.0 { spent / limit } else { 0.0 };
    let warning = budget.alert_threshold.clamp(0.01, 1.0);
    let danger = (warning + DEFAULT_DANGER_GAP).min(1.0);

    let health = if ratio >= 1.0 {
        BudgetHealth::OverBudget
    } else if ratio >= danger {
        BudgetHealth::Danger
    } else if ratio >= warning {
        BudgetHealth::Warning
    } else {
        BudgetHealth::OnTrack
    };

    BudgetProgress {
        budget_id: budget.id.clone(),
        spent,
        limit,
        remaining: limit - spent,
        percentage: ratio * 100.0,
        health,
    }
}

/// Milliseconds per UTC day.
pub const MS_PER_DAY: i64 = 86_400_000;

/// Days since 1970-01-01 -> (year, month, day) using Howard Hinnant's civil algorithm.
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

/// (year, month, day) -> days since 1970-01-01.
fn days_from_civil(year: i64, month: u32, day: u32) -> i64 {
    let y = if month <= 2 { year - 1 } else { year };
    let era = if y >= 0 { y } else { y - 399 } / 400;
    let yoe = y - era * 400;
    let mp = if month > 2 { month - 3 } else { month + 9 } as i64;
    let doy = (153 * mp + 2) / 5 + day as i64 - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    era * 146_097 + doe - 719_468
}

/// Resolve the `[start, end)` UTC millisecond window a budget measures, matching
/// `apps/web/js/services/budget-service.js::_getPeriodRange`. Recurring budgets
/// always measure the *current* period; explicit `end_date` budgets use their
/// configured range. The window is lower-bounded by `start_date`.
pub fn period_range_ms(
    period: BudgetPeriod,
    start_date: i64,
    end_date: Option<i64>,
    now_ms: i64,
) -> (i64, i64) {
    if let Some(end) = end_date {
        return (start_date, end);
    }

    let day = now_ms.div_euclid(MS_PER_DAY);
    let (start, end) = match period {
        BudgetPeriod::Daily => (day, day + 1),
        BudgetPeriod::Weekly => {
            // 1970-01-01 was a Thursday, so Sunday is offset 4.
            let weekday = (day + 4).rem_euclid(7);
            let start_day = day - weekday;
            (start_day, start_day + 7)
        }
        BudgetPeriod::Monthly => {
            let (year, month, _) = civil_from_days(day);
            let (next_year, next_month) = if month == 12 {
                (year + 1, 1)
            } else {
                (year, month + 1)
            };
            (
                days_from_civil(year, month, 1),
                days_from_civil(next_year, next_month, 1),
            )
        }
        BudgetPeriod::Yearly => {
            let (year, _, _) = civil_from_days(day);
            (days_from_civil(year, 1, 1), days_from_civil(year + 1, 1, 1))
        }
    };

    let window_start = start * MS_PER_DAY;
    let end_ms = end * MS_PER_DAY;
    let lower = if start_date > 0 {
        window_start.max(start_date)
    } else {
        window_start
    };
    (lower, end_ms)
}

/// Evaluate a budget against transactions at `now_ms`: only operating expenses in
/// the budget's category and current period count toward spending.
pub fn budget_progress_at(
    budget: &Budget,
    transactions: &[crate::transaction::Transaction],
    now_ms: i64,
) -> BudgetProgress {
    let (start, end) = period_range_ms(budget.period, budget.start_date, budget.end_date, now_ms);
    let mut spent = 0.0;
    for tx in transactions {
        if tx.tx_type != crate::transaction::TxType::Expense {
            continue;
        }
        let ts = crate::ledger::to_ms(tx.created_at);
        if ts < start || ts >= end {
            continue;
        }
        if !budget.category_id.trim().is_empty()
            && tx.category.as_deref() != Some(budget.category_id.as_str())
        {
            continue;
        }
        if let Some(ref cur) = budget.currency {
            if &tx.unit != cur {
                continue;
            }
        }
        spent += tx.amount;
    }
    evaluate_budget_progress(budget, spent)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn evaluates_thresholds_and_over_budget() {
        let budget = Budget {
            id: "b1".into(),
            owner: "guest".into(),
            name: "Food".into(),
            category_id: "food".into(),
            amount: 1000.0,
            currency: None,
            period: BudgetPeriod::Monthly,
            start_date: 0,
            end_date: None,
            alert_threshold: 0.7,
            rollover: false,
            is_active: true,
            created_at: 0,
            updated_at: 0,
        };
        assert_eq!(
            evaluate_budget_progress(&budget, 500.0).health,
            BudgetHealth::OnTrack
        );
        assert_eq!(
            evaluate_budget_progress(&budget, 750.0).health,
            BudgetHealth::Warning
        );
        assert_eq!(
            evaluate_budget_progress(&budget, 920.0).health,
            BudgetHealth::Danger
        );
        let over = evaluate_budget_progress(&budget, 1250.0);
        assert_eq!(over.health, BudgetHealth::OverBudget);
        assert!((over.percentage - 125.0).abs() < 1e-6);
    }

    #[test]
    fn monthly_window_matches_calendar() {
        // 2023-11-15T12:00:00Z
        let now = 1_700_000_000_000i64;
        let (start, end) = period_range_ms(BudgetPeriod::Monthly, 0, None, now);
        // 2023-11-01T00:00:00Z .. 2023-12-01T00:00:00Z
        assert_eq!(start, 1_698_796_800_000);
        assert_eq!(end, 1_701_388_800_000);
    }

    #[test]
    fn daily_window_is_utc_midnight() {
        let now = 1_700_000_000_000i64;
        let (start, end) = period_range_ms(BudgetPeriod::Daily, 0, None, now);
        assert_eq!(start % MS_PER_DAY, 0);
        assert_eq!(end - start, MS_PER_DAY);
    }
}
