use serde::{Deserialize, Serialize};

use crate::error::DomainError;

pub const DEFAULT_WARNING_THRESHOLD: f64 = 0.7;
pub const DEFAULT_DANGER_GAP: f64 = 0.2;

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BudgetPeriod {
    Daily,
    Weekly,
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
    pub owner: String,
    pub name: String,
    pub category_id: String,
    pub amount: f64,
    pub period: BudgetPeriod,
    pub start_date: i64,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub end_date: Option<i64>,
    #[serde(default = "default_alert_threshold")]
    pub alert_threshold: f64,
    #[serde(default)]
    pub rollover: bool,
    #[serde(default = "default_true")]
    pub is_active: bool,
    pub created_at: i64,
    pub updated_at: i64,
}

fn default_alert_threshold() -> f64 {
    DEFAULT_WARNING_THRESHOLD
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
            period: BudgetPeriod::Monthly,
            start_date: 0,
            end_date: None,
            alert_threshold: 0.7,
            rollover: false,
            is_active: true,
            created_at: 0,
            updated_at: 0,
        };
        assert_eq!(evaluate_budget_progress(&budget, 500.0).health, BudgetHealth::OnTrack);
        assert_eq!(evaluate_budget_progress(&budget, 750.0).health, BudgetHealth::Warning);
        assert_eq!(evaluate_budget_progress(&budget, 920.0).health, BudgetHealth::Danger);
        let over = evaluate_budget_progress(&budget, 1250.0);
        assert_eq!(over.health, BudgetHealth::OverBudget);
        assert!((over.percentage - 125.0).abs() < 1e-6);
    }
}
